package io.github.tavataan.nowbarcolor;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Streaming pure-Java GIF87a/GIF89a decoder with LZW decompression, interlacing,
 * transparency, all 4 disposal methods, and strict bounds/dimension-bomb guards.
 * Decodes frame-by-frame into a single reusable ARGB canvas so large GIFs never OOM.
 */
final class GifFrameDecoder {
    static final long MAX_GIF_INPUT_BYTES = 30L * 1024L * 1024L;
    static final int MAX_CANVAS_DIM = 4096;
    static final long MAX_CANVAS_PIXELS = 16_000_000L;
    static final int MIN_VALID_DELAY_MS = 20;
    static final int DEFAULT_DELAY_MS = 100;

    private static final int MAX_LZW_STACK = 4096;

    interface FrameConsumer {
        /** Return false to stop decoding early. */
        boolean onFrame(int frameIndex, int width, int height, int[] argbCanvas, int delayMs);
    }

    static final class DecodeResult {
        final int width;
        final int height;
        final int frameCount;
        final boolean cancelled;
        final String error;

        DecodeResult(int width, int height, int frameCount, boolean cancelled, String error) {
            this.width = width;
            this.height = height;
            this.frameCount = frameCount;
            this.cancelled = cancelled;
            this.error = error;
        }

        boolean isSuccess() {
            return error == null && !cancelled && frameCount > 0;
        }
    }

    private GifFrameDecoder() {}

    static boolean isGifHeader(byte[] header, int len) {
        if (header == null || len < 6) return false;
        return header[0] == 'G' && header[1] == 'I' && header[2] == 'F'
                && header[3] == '8' && (header[4] == '7' || header[4] == '9')
                && header[5] == 'a';
    }

    static boolean isGifFile(File file) {
        if (file == null || !file.isFile() || file.length() < 6L) return false;
        byte[] hdr = new byte[6];
        try (FileInputStream in = new FileInputStream(file)) {
            int n = in.read(hdr);
            return isGifHeader(hdr, n);
        } catch (Throwable ignored) {
            return false;
        }
    }

    static DecodeResult decode(File file, FrameConsumer consumer, AtomicBoolean cancelled) {
        if (file == null || !file.isFile()) {
            return new DecodeResult(0, 0, 0, false, "Missing GIF file");
        }
        if (file.length() <= 0L || file.length() > MAX_GIF_INPUT_BYTES) {
            return new DecodeResult(0, 0, 0, false, "GIF size out of bounds");
        }
        try (InputStream in = new BufferedInputStream(new FileInputStream(file), 32768)) {
            return decode(in, consumer, cancelled);
        } catch (Throwable t) {
            return new DecodeResult(0, 0, 0, false, "IO error: " + t.getMessage());
        }
    }

    static DecodeResult decode(InputStream rawIn, FrameConsumer consumer, AtomicBoolean cancelled) {
        if (rawIn == null || consumer == null) {
            return new DecodeResult(0, 0, 0, false, "Invalid arguments");
        }
        InputStream in = (rawIn instanceof BufferedInputStream)
                ? rawIn
                : new BufferedInputStream(rawIn, 32768);
        try {
            byte[] header = new byte[6];
            if (!readFully(in, header, 6) || !isGifHeader(header, 6)) {
                return new DecodeResult(0, 0, 0, false, "Invalid GIF header");
            }
            int logicalW = readU16LE(in);
            int logicalH = readU16LE(in);
            int lsdPacked = in.read();
            int bgIndex = in.read();
            int pixelAspect = in.read();
            if (logicalW < 1 || logicalH < 1 || lsdPacked < 0 || bgIndex < 0 || pixelAspect < 0) {
                return new DecodeResult(0, 0, 0, false, "Truncated logical screen descriptor");
            }
            if (logicalW > MAX_CANVAS_DIM || logicalH > MAX_CANVAS_DIM
                    || ((long) logicalW * logicalH) > MAX_CANVAS_PIXELS) {
                return new DecodeResult(logicalW, logicalH, 0, false, "GIF dimensions exceed safe limit");
            }

            int[] gct = null;
            if ((lsdPacked & 0x80) != 0) {
                int gctCount = 1 << ((lsdPacked & 0x07) + 1);
                gct = readColorTable(in, gctCount);
                if (gct == null) {
                    return new DecodeResult(logicalW, logicalH, 0, false, "Truncated global color table");
                }
            }

            int[] canvas = new int[logicalW * logicalH];
            Arrays.fill(canvas, 0xFF000000);
            int[] prevCanvas = null;

            int disposal = 0;
            int prevDisposal = 0;
            int prevX = 0, prevY = 0, prevW = 0, prevH = 0;
            boolean hasTransparency = false;
            int transparentIndex = 0;
            int delayMs = DEFAULT_DELAY_MS;
            int frameCount = 0;

            final int[] lzwPrefix = new int[MAX_LZW_STACK];
            final byte[] lzwSuffix = new byte[MAX_LZW_STACK];
            final byte[] lzwStack = new byte[MAX_LZW_STACK + 1];
            final byte[] subBlock = new byte[256];

            while (true) {
                if (cancelled != null && cancelled.get()) {
                    return new DecodeResult(logicalW, logicalH, frameCount, true, null);
                }
                int block = in.read();
                if (block < 0 || block == 0x3B) {
                    break;
                }
                if (block == 0x21) {
                    int label = in.read();
                    if (label < 0) break;
                    if (label == 0xF9) {
                        int gceSize = in.read();
                        if (gceSize != 4) {
                            if (gceSize > 0) skipBytes(in, gceSize);
                            skipSubBlocks(in, subBlock);
                            continue;
                        }
                        int gcePacked = in.read();
                        int delayCs = readU16LE(in);
                        int transIdx = in.read();
                        int terminator = in.read();
                        if (gcePacked < 0 || delayCs < 0 || transIdx < 0 || terminator < 0) break;
                        disposal = (gcePacked >> 2) & 0x07;
                        hasTransparency = (gcePacked & 0x01) != 0;
                        transparentIndex = transIdx & 0xFF;
                        int rawMs = delayCs * 10;
                        delayMs = rawMs < MIN_VALID_DELAY_MS ? DEFAULT_DELAY_MS : rawMs;
                    } else {
                        skipSubBlocks(in, subBlock);
                    }
                } else if (block == 0x2C) {
                    int fx = readU16LE(in);
                    int fy = readU16LE(in);
                    int fw = readU16LE(in);
                    int fh = readU16LE(in);
                    int imgPacked = in.read();
                    if (fx < 0 || fy < 0 || fw < 1 || fh < 1 || imgPacked < 0) {
                        break;
                    }
                    boolean interlaced = (imgPacked & 0x40) != 0;
                    int[] activeTable = gct;
                    if ((imgPacked & 0x80) != 0) {
                        int lctCount = 1 << ((imgPacked & 0x07) + 1);
                        activeTable = readColorTable(in, lctCount);
                        if (activeTable == null) break;
                    }
                    if (activeTable == null) {
                        skipLzwAndSubBlocks(in, subBlock);
                        continue;
                    }

                    // Apply disposal of previous frame before rendering current frame
                    if (frameCount > 0) {
                        if (prevDisposal == 2) {
                            fillRect(canvas, logicalW, logicalH, prevX, prevY, prevW, prevH, 0xFF000000);
                        } else if (prevDisposal == 3 && prevCanvas != null) {
                            restoreRect(canvas, prevCanvas, logicalW, logicalH, prevX, prevY, prevW, prevH);
                        }
                    }
                    if (disposal == 3) {
                        if (prevCanvas == null) {
                            prevCanvas = new int[logicalW * logicalH];
                        }
                        System.arraycopy(canvas, 0, prevCanvas, 0, canvas.length);
                    }

                    boolean decodedOk = decodeLzwFrame(
                            in, canvas, logicalW, logicalH, fx, fy, fw, fh,
                            interlaced, activeTable, hasTransparency, transparentIndex,
                            lzwPrefix, lzwSuffix, lzwStack, subBlock);
                    if (!decodedOk) {
                        break;
                    }

                    boolean keepGoing = consumer.onFrame(frameCount, logicalW, logicalH, canvas, delayMs);
                    frameCount++;

                    prevDisposal = disposal;
                    prevX = fx;
                    prevY = fy;
                    prevW = fw;
                    prevH = fh;
                    disposal = 0;
                    hasTransparency = false;
                    transparentIndex = 0;
                    delayMs = DEFAULT_DELAY_MS;

                    if (!keepGoing) {
                        boolean wasCancelled = cancelled != null && cancelled.get();
                        return new DecodeResult(logicalW, logicalH, frameCount, wasCancelled, null);
                    }
                } else {
                    // Unknown/padding byte; stop gracefully if we already have frames
                    if (frameCount > 0) break;
                }
            }

            if (frameCount <= 0) {
                return new DecodeResult(logicalW, logicalH, 0, false, "No valid GIF frames found");
            }
            return new DecodeResult(logicalW, logicalH, frameCount, false, null);
        } catch (Throwable t) {
            return new DecodeResult(0, 0, 0, false, "Malformed GIF: " + t.getMessage());
        }
    }

    private static boolean decodeLzwFrame(
            InputStream in,
            int[] canvas, int canvasW, int canvasH,
            int fx, int fy, int fw, int fh,
            boolean interlaced,
            int[] colorTable,
            boolean hasTransparency, int transparentIndex,
            int[] prefix, byte[] suffix, byte[] pixelStack, byte[] blockBuf) throws IOException {
        int minCodeSize = in.read();
        if (minCodeSize < 2 || minCodeSize > 11) {
            skipSubBlocks(in, blockBuf);
            return false;
        }
        int clearCode = 1 << minCodeSize;
        int endCode = clearCode + 1;
        int available = clearCode + 2;
        int oldCode = -1;
        int codeSize = minCodeSize + 1;
        int codeMask = (1 << codeSize) - 1;
        for (int code = 0; code < clearCode; code++) {
            prefix[code] = 0;
            suffix[code] = (byte) code;
        }

        int datum = 0;
        int bits = 0;
        int blockCount = 0;
        int blockPos = 0;
        int stackTop = 0;
        int first = 0;

        int totalPixels = fw * fh;
        if ((long) fw * fh != totalPixels) {
            skipSubBlocks(in, blockBuf);
            return false;
        }
        int pass = 0;
        int rowInPass = 0;
        int py = 0;
        int px = 0;

        int i = 0;
        while (i < totalPixels) {
            if (stackTop == 0) {
                if (bits < codeSize) {
                    if (blockCount == 0) {
                        blockCount = in.read();
                        if (blockCount <= 0) break;
                        if (!readFully(in, blockBuf, blockCount)) break;
                        blockPos = 0;
                    }
                    datum += (blockBuf[blockPos] & 0xFF) << bits;
                    bits += 8;
                    blockPos++;
                    blockCount--;
                    continue;
                }
                int code = datum & codeMask;
                datum >>= codeSize;
                bits -= codeSize;

                if (code > available || code == endCode) {
                    break;
                }
                if (code == clearCode) {
                    codeSize = minCodeSize + 1;
                    codeMask = (1 << codeSize) - 1;
                    available = clearCode + 2;
                    oldCode = -1;
                    continue;
                }
                if (oldCode == -1) {
                    pixelStack[stackTop++] = suffix[code];
                    oldCode = code;
                    first = code & 0xFF;
                    continue;
                }
                int inCode = code;
                if (code == available) {
                    pixelStack[stackTop++] = (byte) first;
                    code = oldCode;
                }
                while (code >= clearCode) {
                    if (code < 0 || code >= MAX_LZW_STACK || stackTop >= MAX_LZW_STACK) {
                        break;
                    }
                    pixelStack[stackTop++] = suffix[code];
                    code = prefix[code];
                }
                if (code < 0 || code >= MAX_LZW_STACK) break;
                first = suffix[code] & 0xFF;
                if (stackTop < MAX_LZW_STACK) {
                    pixelStack[stackTop++] = (byte) first;
                }
                if (available < MAX_LZW_STACK) {
                    prefix[available] = oldCode;
                    suffix[available] = (byte) first;
                    available++;
                    if ((available & codeMask) == 0 && available < MAX_LZW_STACK) {
                        codeSize++;
                        codeMask += available;
                    }
                }
                oldCode = inCode;
            }

            if (stackTop <= 0) break;
            stackTop--;
            int colorIdx = pixelStack[stackTop] & 0xFF;

            int destX = fx + px;
            int destY = fy + py;
            if (destX >= 0 && destX < canvasW && destY >= 0 && destY < canvasH) {
                if (!hasTransparency || colorIdx != transparentIndex) {
                    if (colorIdx < colorTable.length) {
                        canvas[destY * canvasW + destX] = colorTable[colorIdx];
                    }
                }
            }

            i++;
            px++;
            if (px >= fw) {
                px = 0;
                if (!interlaced) {
                    py++;
                } else {
                    int inc;
                    switch (pass) {
                        case 0:
                        case 1:
                            inc = 8;
                            break;
                        case 2:
                            inc = 4;
                            break;
                        default:
                            inc = 2;
                            break;
                    }
                    py += inc;
                    while (py >= fh && pass < 3) {
                        pass++;
                        if (pass == 1) py = 4;
                        else if (pass == 2) py = 2;
                        else py = 1;
                    }
                    rowInPass++;
                }
            }
        }

        // Drain any remaining LZW sub-blocks cleanly
        if (blockCount > 0 || i < totalPixels) {
            skipSubBlocks(in, blockBuf);
        } else {
            // Ensure block terminator (0x00) is consumed
            int rem = in.read();
            while (rem > 0) {
                if (!readFully(in, blockBuf, rem)) break;
                rem = in.read();
            }
        }
        return true;
    }

    private static void fillRect(int[] canvas, int cw, int ch, int x, int y, int w, int h, int color) {
        int x0 = Math.max(0, x);
        int y0 = Math.max(0, y);
        int x1 = Math.min(cw, x + w);
        int y1 = Math.min(ch, y + h);
        for (int row = y0; row < y1; row++) {
            int offset = row * cw;
            for (int col = x0; col < x1; col++) {
                canvas[offset + col] = color;
            }
        }
    }

    private static void restoreRect(int[] canvas, int[] backup, int cw, int ch, int x, int y, int w, int h) {
        int x0 = Math.max(0, x);
        int y0 = Math.max(0, y);
        int x1 = Math.min(cw, x + w);
        int y1 = Math.min(ch, y + h);
        for (int row = y0; row < y1; row++) {
            int offset = row * cw;
            System.arraycopy(backup, offset + x0, canvas, offset + x0, x1 - x0);
        }
    }

    private static int[] readColorTable(InputStream in, int count) throws IOException {
        int byteLen = count * 3;
        byte[] buf = new byte[byteLen];
        if (!readFully(in, buf, byteLen)) return null;
        int[] table = new int[256];
        for (int i = 0; i < count && i < 256; i++) {
            int r = buf[i * 3] & 0xFF;
            int g = buf[i * 3 + 1] & 0xFF;
            int b = buf[i * 3 + 2] & 0xFF;
            table[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
        return table;
    }

    private static boolean readFully(InputStream in, byte[] buf, int len) throws IOException {
        int off = 0;
        while (off < len) {
            int n = in.read(buf, off, len - off);
            if (n < 0) return false;
            off += n;
        }
        return true;
    }

    private static int readU16LE(InputStream in) throws IOException {
        int lo = in.read();
        int hi = in.read();
        if (lo < 0 || hi < 0) return -1;
        return (lo & 0xFF) | ((hi & 0xFF) << 8);
    }

    private static void skipBytes(InputStream in, int count) throws IOException {
        byte[] tmp = new byte[Math.min(256, Math.max(1, count))];
        int rem = count;
        while (rem > 0) {
            int n = in.read(tmp, 0, Math.min(tmp.length, rem));
            if (n < 0) break;
            rem -= n;
        }
    }

    private static void skipLzwAndSubBlocks(InputStream in, byte[] buf) throws IOException {
        in.read();
        skipSubBlocks(in, buf);
    }

    private static void skipSubBlocks(InputStream in, byte[] buf) throws IOException {
        while (true) {
            int len = in.read();
            if (len <= 0) break;
            if (!readFully(in, buf, len)) break;
        }
    }
}
