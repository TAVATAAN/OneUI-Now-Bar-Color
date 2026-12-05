package io.github.tavataan.nowbarcolor;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Pure-Java RIFF/WebP animated container muxer and FPS/duration decimator.
 * Walks RIFF chunks cleanly to extract only VP8 / VP8L bitstream payloads,
 * enforces strict 2-byte even chunk padding, and caps output size adaptively.
 */
final class AnimatedWebpMuxer {
    static final int MIN_FRAME_DELAY_MS = 67; // ~15 FPS target
    static final int MAX_OUTPUT_FRAMES = 60;
    static final int MAX_OUTPUT_DURATION_MS = 5000;
    static final int MAX_OUTPUT_BYTES = 2_621_440; // 2.5 MB

    static final class DecimatedFrame {
        final int sourceIndex;
        int delayMs;

        DecimatedFrame(int sourceIndex, int delayMs) {
            this.sourceIndex = sourceIndex;
            this.delayMs = delayMs;
        }
    }

    /**
     * Computes which raw frames to keep for <= 15 FPS, <= 60 frames, and <= 5000 ms,
     * accumulating discarded frame delays into the preceding kept frame.
     */
    static List<DecimatedFrame> decimateSchedule(int[] rawDelaysMs) {
        List<DecimatedFrame> out = new ArrayList<>();
        if (rawDelaysMs == null || rawDelaysMs.length == 0) return out;

        int totalMs = 0;
        for (int i = 0; i < rawDelaysMs.length; i++) {
            int d = rawDelaysMs[i] < GifFrameDecoder.MIN_VALID_DELAY_MS
                    ? GifFrameDecoder.DEFAULT_DELAY_MS
                    : rawDelaysMs[i];
            if (out.isEmpty()) {
                int clamped = Math.min(d, MAX_OUTPUT_DURATION_MS);
                out.add(new DecimatedFrame(i, clamped));
                totalMs += clamped;
                if (totalMs >= MAX_OUTPUT_DURATION_MS || out.size() >= MAX_OUTPUT_FRAMES) break;
                continue;
            }
            DecimatedFrame last = out.get(out.size() - 1);
            if (last.delayMs < MIN_FRAME_DELAY_MS) {
                int add = Math.min(d, MAX_OUTPUT_DURATION_MS - totalMs);
                last.delayMs += add;
                totalMs += add;
                if (totalMs >= MAX_OUTPUT_DURATION_MS) break;
            } else {
                if (out.size() >= MAX_OUTPUT_FRAMES || totalMs >= MAX_OUTPUT_DURATION_MS) break;
                int add = Math.min(d, MAX_OUTPUT_DURATION_MS - totalMs);
                if (add <= 0) break;
                out.add(new DecimatedFrame(i, add));
                totalMs += add;
            }
        }
        if (out.size() >= 2) {
            DecimatedFrame last = out.get(out.size() - 1);
            if (last.delayMs < MIN_FRAME_DELAY_MS) {
                out.get(out.size() - 2).delayMs += last.delayMs;
                out.remove(out.size() - 1);
            }
        }
        return out;
    }

    /**
     * Walks a single-frame WebP RIFF container and returns the raw VP8 or VP8L chunk
     * (8-byte chunk header + payload), skipping any VP8X/EXIF/ICCP/XMP/ALPH chunks.
     */
    static byte[] extractVp8PayloadChunk(byte[] singleWebp) {
        if (singleWebp == null || singleWebp.length < 20) return null;
        if (singleWebp[0] != 'R' || singleWebp[1] != 'I' || singleWebp[2] != 'F' || singleWebp[3] != 'F') {
            return null;
        }
        if (singleWebp[8] != 'W' || singleWebp[9] != 'E' || singleWebp[10] != 'B' || singleWebp[11] != 'P') {
            return null;
        }
        int pos = 12;
        while (pos + 8 <= singleWebp.length) {
            int chunkSize = readLe32(singleWebp, pos + 4);
            if (chunkSize < 0 || pos + 8L + chunkSize > singleWebp.length) {
                return null;
            }
            boolean isVp8 = singleWebp[pos] == 'V' && singleWebp[pos + 1] == 'P'
                    && singleWebp[pos + 2] == '8'
                    && (singleWebp[pos + 3] == ' ' || singleWebp[pos + 3] == 'L');
            if (isVp8) {
                return Arrays.copyOfRange(singleWebp, pos, pos + 8 + chunkSize);
            }
            int padded = chunkSize + (chunkSize & 1);
            pos += 8 + padded;
        }
        return null;
    }

    private final int canvasWidth;
    private final int canvasHeight;
    private final int maxBytes;
    private final ByteArrayOutputStream framesOut = new ByteArrayOutputStream();
    private int frameCount = 0;

    AnimatedWebpMuxer(int canvasWidth, int canvasHeight, int maxBytes) {
        if (canvasWidth < 1 || canvasHeight < 1 || canvasWidth > 16777215 || canvasHeight > 16777215) {
            throw new IllegalArgumentException("Invalid WebP canvas dimensions");
        }
        this.canvasWidth = canvasWidth;
        this.canvasHeight = canvasHeight;
        this.maxBytes = maxBytes > 0 ? maxBytes : MAX_OUTPUT_BYTES;
    }

    int getFrameCount() {
        return frameCount;
    }

    int estimatedTotalBytes() {
        // 12 (RIFF..WEBP) + 18 (VP8X) + 14 (ANIM) + framesOut
        return 12 + 18 + 14 + framesOut.size();
    }

    /**
     * Appends one compressed WebP frame inside an ANMF chunk.
     * Returns false immediately if the container exceeds maxBytes or payload is invalid.
     */
    boolean addFrame(byte[] singleFrameWebp, int durationMs) {
        byte[] vp8Chunk = extractVp8PayloadChunk(singleFrameWebp);
        if (vp8Chunk == null) return false;

        int vp8Pad = vp8Chunk.length & 1;
        int anmfPayloadSize = 16 + vp8Chunk.length + vp8Pad;
        int anmfPad = anmfPayloadSize & 1;
        int totalAfter = estimatedTotalBytes() + 8 + anmfPayloadSize + anmfPad;
        if (totalAfter > maxBytes) {
            return false;
        }

        int clampedDur = Math.max(1, Math.min(0xFFFFFF, durationMs));
        // 'ANMF' chunk header
        framesOut.write('A');
        framesOut.write('N');
        framesOut.write('M');
        framesOut.write('F');
        writeLe32(framesOut, anmfPayloadSize);

        // 16-byte ANMF frame metadata
        writeLe24(framesOut, 0); // frame X / 2
        writeLe24(framesOut, 0); // frame Y / 2
        writeLe24(framesOut, canvasWidth - 1);
        writeLe24(framesOut, canvasHeight - 1);
        writeLe24(framesOut, clampedDur);
        framesOut.write(0x02); // do not blend, dispose to background disabled (opaque frames)

        // VP8 / VP8L sub-chunk + even padding
        framesOut.write(vp8Chunk, 0, vp8Chunk.length);
        if (vp8Pad != 0) framesOut.write(0x00);
        if (anmfPad != 0) framesOut.write(0x00);

        frameCount++;
        return true;
    }

    byte[] finish() {
        if (frameCount <= 0) return null;
        int bodySize = 4 + 18 + 14 + framesOut.size(); // "WEBP" + VP8X + ANIM + ANMFs
        ByteArrayOutputStream out = new ByteArrayOutputStream(8 + bodySize);

        // RIFF header
        out.write('R');
        out.write('I');
        out.write('F');
        out.write('F');
        writeLe32(out, bodySize);
        out.write('W');
        out.write('E');
        out.write('B');
        out.write('P');

        // VP8X chunk (10-byte payload, Animation flag 0x02)
        out.write('V');
        out.write('P');
        out.write('8');
        out.write('X');
        writeLe32(out, 10);
        out.write(0x02);
        out.write(0x00);
        out.write(0x00);
        out.write(0x00);
        writeLe24(out, canvasWidth - 1);
        writeLe24(out, canvasHeight - 1);

        // ANIM chunk (6-byte payload: opaque black ARGB + loopCount=0 infinite)
        out.write('A');
        out.write('N');
        out.write('I');
        out.write('M');
        writeLe32(out, 6);
        writeLe32(out, 0xFF000000);
        writeLe16(out, 0);

        byte[] frames = framesOut.toByteArray();
        out.write(frames, 0, frames.length);
        return out.toByteArray();
    }

    private static int readLe32(byte[] buf, int off) {
        return (buf[off] & 0xFF)
                | ((buf[off + 1] & 0xFF) << 8)
                | ((buf[off + 2] & 0xFF) << 16)
                | ((buf[off + 3] & 0xFF) << 24);
    }

    private static void writeLe16(ByteArrayOutputStream out, int val) {
        out.write(val & 0xFF);
        out.write((val >> 8) & 0xFF);
    }

    private static void writeLe24(ByteArrayOutputStream out, int val) {
        out.write(val & 0xFF);
        out.write((val >> 8) & 0xFF);
        out.write((val >> 16) & 0xFF);
    }

    private static void writeLe32(ByteArrayOutputStream out, int val) {
        out.write(val & 0xFF);
        out.write((val >> 8) & 0xFF);
        out.write((val >> 16) & 0xFF);
        out.write((val >> 24) & 0xFF);
    }
}
