package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Build;
import android.util.Log;
import android.view.Surface;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Companion-side MP4 -> Animated WebP (480x120) transcoder for "Shorts" mode.
 * Uses MediaExtractor + MediaCodec -> SurfaceTexture/GLES20 FBO (with SDR tone-mapping
 * request on API 35+) for fast GPU crop/scale without allocating 4K Bitmaps in Java heap,
 * plus a MediaMetadataRetriever fallback and automatic quality/FPS degradation to stay <= 4 MB.
 */
final class CapsuleVideoProcessor {
    private static final String TAG = ConfigManager.TAG;

    static final class VideoProbe {
        final long durationMs;
        final int displayWidth;
        final int displayHeight;
        final int rotationDegrees;
        final boolean valid;

        VideoProbe(long durationMs, int displayWidth, int displayHeight, int rotationDegrees, boolean valid) {
            this.durationMs = durationMs;
            this.displayWidth = displayWidth;
            this.displayHeight = displayHeight;
            this.rotationDegrees = rotationDegrees;
            this.valid = valid;
        }
    }

    static final class ShortBakeResult {
        final Bitmap frame0Bitmap;
        final int dominantColor;
        final int avgLuma;
        final long revision;
        final int actualFps;
        final long durationMs;
        final long startMs;
        final long endMs;
        final float cropZoom;
        final float cropPanX;
        final float cropPanY;
        final int fileBytes;

        ShortBakeResult(
                Bitmap frame0Bitmap, int dominantColor, int avgLuma, long revision,
                int actualFps, long durationMs, long startMs, long endMs,
                float cropZoom, float cropPanX, float cropPanY, int fileBytes) {
            this.frame0Bitmap = frame0Bitmap;
            this.dominantColor = dominantColor;
            this.avgLuma = avgLuma;
            this.revision = revision;
            this.actualFps = actualFps;
            this.durationMs = durationMs;
            this.startMs = startMs;
            this.endMs = endMs;
            this.cropZoom = cropZoom;
            this.cropPanX = cropPanX;
            this.cropPanY = cropPanY;
            this.fileBytes = fileBytes;
        }
    }

    interface ProgressListener {
        void onProgress(int percent);
    }

    private CapsuleVideoProcessor() {
    }

    static VideoProbe probeVideo(Context ctx, Uri uri) {
        if (ctx == null || uri == null) {
            return new VideoProbe(0L, 0, 0, 0, false);
        }
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(ctx, uri);
            String durStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            String wStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String hStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            String rotStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            long dur = durStr != null ? Math.max(0L, Long.parseLong(durStr)) : 0L;
            int w = wStr != null ? Math.max(0, Integer.parseInt(wStr)) : 0;
            int h = hStr != null ? Math.max(0, Integer.parseInt(hStr)) : 0;
            int rot = rotStr != null ? Integer.parseInt(rotStr) : 0;
            int dispW = (rot == 90 || rot == 270) ? h : w;
            int dispH = (rot == 90 || rot == 270) ? w : h;
            boolean ok = dur > 0L && dispW > 0 && dispH > 0;
            return new VideoProbe(dur, dispW, dispH, rot, ok);
        } catch (Throwable t) {
            Log.w(TAG, "probeVideo failed", t);
            return new VideoProbe(0L, 0, 0, 0, false);
        } finally {
            try { mmr.release(); } catch (Throwable ignored) {}
        }
    }

    static List<Bitmap> extractTimelineThumbnails(Context ctx, Uri uri, int count, int thumbW, int thumbH) {
        List<Bitmap> thumbs = new ArrayList<>();
        if (ctx == null || uri == null || count <= 0) return thumbs;
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(ctx, uri);
            String durStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long durMs = durStr != null ? Math.max(1L, Long.parseLong(durStr)) : 1L;
            for (int i = 0; i < count; i++) {
                long tUs = ((durMs * 1000L) * i) / Math.max(1, count - 1);
                if (i == count - 1 && durMs > 100L) {
                    tUs = Math.max(0L, (durMs - 80L) * 1000L);
                }
                Bitmap bmp = mmr.getScaledFrameAtTime(
                        tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, thumbW, thumbH);
                if (bmp != null) {
                    thumbs.add(bmp);
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "extractTimelineThumbnails failed", t);
        } finally {
            try { mmr.release(); } catch (Throwable ignored) {}
        }
        return thumbs;
    }

    static ShortBakeResult bakeShortToSlot(
            Context ctx,
            Uri uri,
            String rawSlot,
            long reqStartMs,
            long reqEndMs,
            int requestedFps,
            float zoom,
            float panX,
            float panY,
            AtomicBoolean cancelFlag,
            ProgressListener listener) {
        String slot = CapsuleImageProcessor.sanitizeSlot(rawSlot);
        if (ctx == null || uri == null || slot == null) return null;

        VideoProbe probe = probeVideo(ctx, uri);
        if (!probe.valid) return null;

        long[] range = CapsuleVideoSpec.clampTrimRange(reqStartMs, reqEndMs, probe.durationMs);
        long startMs = range[0];
        long endMs = range[1];
        long clipDurMs = Math.max(1L, endMs - startMs);
        float z = ConfigManager.clampCropZoom(zoom);
        float px = ConfigManager.clampCropPan(panX);
        float py = ConfigManager.clampCropPan(panY);
        float[] uvRect = CapsuleVideoSpec.computeCenterCropUvRect(
                probe.displayWidth, probe.displayHeight, z, px, py);

        int fpsCandidate = CapsuleVideoSpec.clampFps(requestedFps);
        List<Bitmap> rawFrames = extractFramesFast(
                ctx, uri, startMs, endMs, fpsCandidate, uvRect, cancelFlag, listener);
        if (rawFrames == null || rawFrames.isEmpty()) {
            if (cancelFlag != null && cancelFlag.get()) return null;
            rawFrames = extractFramesFallback(
                    ctx, uri, startMs, endMs, fpsCandidate, uvRect, cancelFlag, listener);
        }
        if (rawFrames == null || rawFrames.isEmpty()) return null;

        try {
            if (cancelFlag != null && cancelFlag.get()) return null;

            byte[] muxedBytes = null;
            int actualFps = fpsCandidate;

            int tryFps = fpsCandidate;
            while (muxedBytes == null) {
                if (cancelFlag != null && cancelFlag.get()) return null;
                List<Bitmap> sampled = resampleFrames(rawFrames, fpsCandidate, tryFps);
                int delayMs = CapsuleVideoSpec.frameDelayMsForFps(tryFps);
                for (int q : CapsuleVideoSpec.QUALITY_LADDER) {
                    if (cancelFlag != null && cancelFlag.get()) return null;
                    muxedBytes = encodeAndMuxFrames(sampled, delayMs, q, cancelFlag, listener);
                    if (muxedBytes != null) {
                        actualFps = tryFps;
                        break;
                    }
                }
                if (muxedBytes != null || tryFps == CapsuleVideoSpec.FPS_STANDARD) {
                    break;
                }
                tryFps = CapsuleVideoSpec.fallbackFps(tryFps);
            }

            if (muxedBytes == null) return null;

            File ceAnim = CapsuleImageProcessor.getAnimatedImageFile(ctx, slot);
            File deAnim = CapsuleImageProcessor.getDeAnimatedImageFile(ctx, slot);
            File ceFrame0 = CapsuleImageProcessor.getBakedImageFile(ctx, slot);
            File deFrame0 = CapsuleImageProcessor.getDeBakedImageFile(ctx, slot);
            if (ceAnim == null || ceFrame0 == null) return null;

            if (!writeBytesAtomic(ceAnim, muxedBytes)) return null;
            if (deAnim != null) CapsuleImageProcessor.copyFileAtomic(ceAnim, deAnim);

            Bitmap firstRaw = rawFrames.get(0);
            Bitmap frame0Scaled = Bitmap.createScaledBitmap(
                    firstRaw, CapsuleVideoSpec.FRAME0_WIDTH, CapsuleVideoSpec.FRAME0_HEIGHT, true);
            if (!saveBitmapWebpAtomic(ceFrame0, frame0Scaled, 88)) {
                if (frame0Scaled != firstRaw && !frame0Scaled.isRecycled()) frame0Scaled.recycle();
                return null;
            }
            if (deFrame0 != null) CapsuleImageProcessor.copyFileAtomic(ceFrame0, deFrame0);

            CapsuleImageProcessor.ImageStats stats = CapsuleImageProcessor.analyzeBitmap(frame0Scaled);
            long rev = System.currentTimeMillis();
            if (listener != null) listener.onProgress(100);
            return new ShortBakeResult(
                    frame0Scaled, stats.dominantColor, stats.avgLuma, rev,
                    actualFps, clipDurMs, startMs, endMs, z, px, py, muxedBytes.length);
        } finally {
            for (int i = 0; i < rawFrames.size(); i++) {
                Bitmap b = rawFrames.get(i);
                if (b != null && !b.isRecycled()) {
                    b.recycle();
                }
            }
        }
    }

    private static List<Bitmap> resampleFrames(List<Bitmap> src, int srcFps, int targetFps) {
        if (targetFps >= srcFps || src.size() <= 2) {
            return src;
        }
        int targetCount = Math.max(1, (int) Math.round(src.size() * (targetFps / (double) srcFps)));
        List<Bitmap> out = new ArrayList<>(targetCount);
        for (int i = 0; i < targetCount; i++) {
            int idx = Math.min(src.size() - 1, (int) Math.floor((i * (double) src.size()) / targetCount));
            out.add(src.get(idx));
        }
        return out;
    }

    private static byte[] encodeAndMuxFrames(
            List<Bitmap> frames,
            int delayMs,
            int quality,
            AtomicBoolean cancelFlag,
            ProgressListener listener) {
        AnimatedWebpMuxer muxer = new AnimatedWebpMuxer(
                CapsuleVideoSpec.TARGET_WIDTH,
                CapsuleVideoSpec.TARGET_HEIGHT,
                CapsuleVideoSpec.MAX_OUTPUT_BYTES);
        ByteArrayOutputStream baos = new ByteArrayOutputStream(16384);
        int total = frames.size();
        for (int i = 0; i < total; i++) {
            if (cancelFlag != null && cancelFlag.get()) return null;
            baos.reset();
            Bitmap frame = frames.get(i);
            if (frame == null || frame.isRecycled()) return null;
            if (!frame.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, baos)) {
                return null;
            }
            if (!muxer.addFrame(baos.toByteArray(), delayMs)) {
                return null;
            }
            if (listener != null && (i % 5 == 0 || i == total - 1)) {
                int pct = 60 + Math.round(((i + 1) / (float) total) * 35f);
                listener.onProgress(Math.min(95, pct));
            }
        }
        return muxer.finish();
    }

    private static List<Bitmap> extractFramesFast(
            Context ctx,
            Uri uri,
            long startMs,
            long endMs,
            int fps,
            float[] uvRect,
            AtomicBoolean cancelFlag,
            ProgressListener listener) {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        GlFrameRenderer glRenderer = null;
        try {
            extractor.setDataSource(ctx, uri, null);
            int videoTrack = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    videoTrack = i;
                    format = f;
                    break;
                }
            }
            if (videoTrack < 0 || format == null) return null;

            extractor.selectTrack(videoTrack);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (Build.VERSION.SDK_INT >= 31) {
                format.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO);
            }

            glRenderer = new GlFrameRenderer(CapsuleVideoSpec.TARGET_WIDTH, CapsuleVideoSpec.TARGET_HEIGHT, uvRect);
            decoder = MediaCodec.createDecoderByType(mime);
            decoder.configure(format, glRenderer.getSurface(), null, 0);
            decoder.start();

            long startUs = startMs * 1000L;
            long endUs = endMs * 1000L;
            long stepUs = 1_000_000L / Math.max(1, fps);
            long nextSampleUs = startUs;
            int maxFrames = CapsuleVideoSpec.expectedFrameCount(endMs - startMs, fps);

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);

            List<Bitmap> frames = new ArrayList<>(maxFrames);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;
            long timeoutUs = 10_000L;

            while (!outputDone) {
                if (cancelFlag != null && cancelFlag.get()) return null;

                if (!inputDone) {
                    int inIdx = decoder.dequeueInputBuffer(timeoutUs);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = decoder.getInputBuffer(inIdx);
                        int sampleSize = inBuf != null ? extractor.readSampleData(inBuf, 0) : -1;
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            long ptsUs = extractor.getSampleTime();
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0);
                            extractor.advance();
                            if (ptsUs > endUs + 500_000L) {
                                int eosIdx = decoder.dequeueInputBuffer(timeoutUs);
                                if (eosIdx >= 0) {
                                    decoder.queueInputBuffer(eosIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                    inputDone = true;
                                }
                            }
                        }
                    }
                }

                int outIdx = decoder.dequeueOutputBuffer(info, timeoutUs);
                if (outIdx >= 0) {
                    boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    boolean shouldRender = info.size > 0 && info.presentationTimeUs >= nextSampleUs
                            && info.presentationTimeUs <= endUs + (stepUs / 2L)
                            && frames.size() < CapsuleVideoSpec.MAX_OUTPUT_FRAMES;

                    decoder.releaseOutputBuffer(outIdx, shouldRender);
                    if (shouldRender) {
                        if (glRenderer.awaitNewImage()) {
                            Bitmap frameBmp = glRenderer.drawAndReadBitmap();
                            if (frameBmp != null) {
                                frames.add(frameBmp);
                                if (listener != null) {
                                    int pct = Math.min(58, Math.round((frames.size() / (float) Math.max(1, maxFrames)) * 58f));
                                    listener.onProgress(pct);
                                }
                            }
                        }
                        while (nextSampleUs <= info.presentationTimeUs) {
                            nextSampleUs += stepUs;
                        }
                    }

                    if (eos || info.presentationTimeUs >= endUs || frames.size() >= CapsuleVideoSpec.MAX_OUTPUT_FRAMES) {
                        outputDone = true;
                    }
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    // Continue draining until EOS
                }
            }
            return frames.isEmpty() ? null : frames;
        } catch (Throwable t) {
            Log.w(TAG, "extractFramesFast failed, falling back", t);
            return null;
        } finally {
            if (decoder != null) {
                try { decoder.stop(); } catch (Throwable ignored) {}
                try { decoder.release(); } catch (Throwable ignored) {}
            }
            if (glRenderer != null) {
                glRenderer.release();
            }
            try { extractor.release(); } catch (Throwable ignored) {}
        }
    }

    private static List<Bitmap> extractFramesFallback(
            Context ctx,
            Uri uri,
            long startMs,
            long endMs,
            int fps,
            float[] uvRect,
            AtomicBoolean cancelFlag,
            ProgressListener listener) {
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        List<Bitmap> frames = new ArrayList<>();
        try {
            mmr.setDataSource(ctx, uri);
            int total = CapsuleVideoSpec.expectedFrameCount(endMs - startMs, fps);
            long spanMs = Math.max(1L, endMs - startMs);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            for (int i = 0; i < total; i++) {
                if (cancelFlag != null && cancelFlag.get()) return null;
                long tMs = startMs + ((spanMs * i) / Math.max(1, total));
                Bitmap scaled = mmr.getScaledFrameAtTime(
                        tMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                        CapsuleVideoSpec.TARGET_WIDTH * 2,
                        CapsuleVideoSpec.TARGET_WIDTH * 2);
                if (scaled == null) continue;
                try {
                    Bitmap out = Bitmap.createBitmap(
                            CapsuleVideoSpec.TARGET_WIDTH, CapsuleVideoSpec.TARGET_HEIGHT, Bitmap.Config.ARGB_8888);
                    Canvas c = new Canvas(out);
                    int sw = scaled.getWidth();
                    int sh = scaled.getHeight();
                    android.graphics.Rect srcRect = new android.graphics.Rect(
                            Math.round(uvRect[0] * sw),
                            Math.round(uvRect[1] * sh),
                            Math.round(uvRect[2] * sw),
                            Math.round(uvRect[3] * sh));
                    RectF dstRect = new RectF(0f, 0f, CapsuleVideoSpec.TARGET_WIDTH, CapsuleVideoSpec.TARGET_HEIGHT);
                    c.drawBitmap(scaled, srcRect, dstRect, paint);
                    frames.add(out);
                    if (listener != null) {
                        int pct = Math.min(58, Math.round(((i + 1) / (float) Math.max(1, total)) * 58f));
                        listener.onProgress(pct);
                    }
                } finally {
                    if (!scaled.isRecycled()) scaled.recycle();
                }
            }
            return frames.isEmpty() ? null : frames;
        } catch (Throwable t) {
            Log.e(TAG, "extractFramesFallback failed", t);
            return null;
        } finally {
            try { mmr.release(); } catch (Throwable ignored) {}
        }
    }

    private static boolean writeBytesAtomic(File dst, byte[] data) {
        if (dst == null || data == null) return false;
        File parent = dst.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File tmp = new File(dst.getAbsolutePath() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(data);
            fos.flush();
        } catch (Throwable t) {
            tmp.delete();
            return false;
        }
        if (dst.exists()) dst.delete();
        return tmp.renameTo(dst);
    }

    private static boolean saveBitmapWebpAtomic(File dst, Bitmap bmp, int quality) {
        if (dst == null || bmp == null) return false;
        File parent = dst.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File tmp = new File(dst.getAbsolutePath() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            if (!bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, fos)) {
                tmp.delete();
                return false;
            }
            fos.flush();
        } catch (Throwable t) {
            tmp.delete();
            return false;
        }
        if (dst.exists()) dst.delete();
        return tmp.renameTo(dst);
    }

    /**
     * Offscreen EGL14 + GLES20 renderer that converts SurfaceTexture (OES) frames
     * directly to a 480x120 Bitmap with GPU rotation/crop/scale in one pass.
     */
    private static final class GlFrameRenderer implements SurfaceTexture.OnFrameAvailableListener {
        private static final String VERTEX_SHADER =
                "attribute vec4 aPosition;\n"
                        + "attribute vec4 aTexCoord;\n"
                        + "uniform mat4 uTexMatrix;\n"
                        + "varying vec2 vTexCoord;\n"
                        + "void main() {\n"
                        + "  gl_Position = aPosition;\n"
                        + "  vTexCoord = (uTexMatrix * aTexCoord).xy;\n"
                        + "}\n";

        private static final String FRAGMENT_SHADER =
                "#extension GL_OES_EGL_image_external : require\n"
                        + "precision mediump float;\n"
                        + "varying vec2 vTexCoord;\n"
                        + "uniform samplerExternalOES sTexture;\n"
                        + "void main() {\n"
                        + "  gl_FragColor = texture2D(sTexture, vTexCoord);\n"
                        + "}\n";

        private final int width;
        private final int height;
        private final Object frameSync = new Object();
        private boolean frameAvailable = false;

        private EGLDisplay eglDisplay = EGL14.EGL_NO_DISPLAY;
        private EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
        private EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;
        private int oesTexId = 0;
        private int program = 0;
        private int aPositionLoc;
        private int aTexCoordLoc;
        private int uTexMatrixLoc;
        private SurfaceTexture surfaceTexture;
        private Surface surface;
        private final float[] stMatrix = new float[16];
        private final FloatBuffer vertexBuf;
        private final FloatBuffer texCoordBuf;
        private final ByteBuffer pixelBuf;

        GlFrameRenderer(int width, int height, float[] uvRect) {
            this.width = width;
            this.height = height;
            this.pixelBuf = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder());

            // Flip vertically in quad vs tex coords so glReadPixels matches top-down Bitmap
            float[] quad = {
                    -1f, -1f,
                     1f, -1f,
                    -1f,  1f,
                     1f,  1f
            };
            float u0 = uvRect[0];
            float v0 = uvRect[1];
            float u1 = uvRect[2];
            float v1 = uvRect[3];
            // SurfaceTexture coordinates have (0,0) at bottom-left before uTexMatrix,
            // and glReadPixels reads bottom-to-top. Mapping top-of-video (1 - v0) to bottom GL Y (-1)
            // produces a directly top-down Bitmap without CPU flipping.
            float tvTop = 1f - v0;
            float tvBot = 1f - v1;
            float[] tex = {
                    u0, tvTop,
                    u1, tvTop,
                    u0, tvBot,
                    u1, tvBot
            };
            vertexBuf = ByteBuffer.allocateDirect(quad.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            vertexBuf.put(quad).position(0);
            texCoordBuf = ByteBuffer.allocateDirect(tex.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            texCoordBuf.put(tex).position(0);

            initEgl();
            initGl();

            surfaceTexture = new SurfaceTexture(oesTexId);
            surfaceTexture.setOnFrameAvailableListener(this);
            surface = new Surface(surfaceTexture);
        }

        Surface getSurface() {
            return surface;
        }

        @Override
        public void onFrameAvailable(SurfaceTexture st) {
            synchronized (frameSync) {
                frameAvailable = true;
                frameSync.notifyAll();
            }
        }

        boolean awaitNewImage() {
            synchronized (frameSync) {
                long deadline = System.currentTimeMillis() + 2500L;
                while (!frameAvailable) {
                    long rem = deadline - System.currentTimeMillis();
                    if (rem <= 0L) return false;
                    try {
                        frameSync.wait(rem);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }
                frameAvailable = false;
            }
            surfaceTexture.updateTexImage();
            return true;
        }

        Bitmap drawAndReadBitmap() {
            surfaceTexture.getTransformMatrix(stMatrix);
            GLES20.glViewport(0, 0, width, height);
            GLES20.glClearColor(0f, 0f, 0f, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);

            GLES20.glUseProgram(program);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
            GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, stMatrix, 0);

            GLES20.glEnableVertexAttribArray(aPositionLoc);
            GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuf);
            GLES20.glEnableVertexAttribArray(aTexCoordLoc);
            GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 0, texCoordBuf);

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            GLES20.glFinish();

            pixelBuf.rewind();
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuf);
            pixelBuf.rewind();
            Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bmp.copyPixelsFromBuffer(pixelBuf);
            return bmp;
        }

        private void initEgl() {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] version = new int[2];
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                throw new RuntimeException("eglInitialize failed");
            }
            int[] attribList = {
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] numConfigs = new int[1];
            if (!EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] == 0) {
                throw new RuntimeException("eglChooseConfig failed");
            }
            int[] ctxAttribs = { EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE };
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0);
            int[] surfAttribs = { EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE };
            eglSurface = EGL14.eglCreatePbufferSurface(eglDisplay, configs[0], surfAttribs, 0);
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                throw new RuntimeException("eglMakeCurrent failed");
            }
        }

        private void initGl() {
            int[] tex = new int[1];
            GLES20.glGenTextures(1, tex, 0);
            oesTexId = tex[0];
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

            int vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
            int fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
            program = GLES20.glCreateProgram();
            GLES20.glAttachShader(program, vs);
            GLES20.glAttachShader(program, fs);
            GLES20.glLinkProgram(program);
            aPositionLoc = GLES20.glGetAttribLocation(program, "aPosition");
            aTexCoordLoc = GLES20.glGetAttribLocation(program, "aTexCoord");
            uTexMatrixLoc = GLES20.glGetUniformLocation(program, "uTexMatrix");
        }

        private static int compileShader(int type, String src) {
            int s = GLES20.glCreateShader(type);
            GLES20.glShaderSource(s, src);
            GLES20.glCompileShader(s);
            return s;
        }

        void release() {
            if (surface != null) {
                try { surface.release(); } catch (Throwable ignored) {}
                surface = null;
            }
            if (surfaceTexture != null) {
                try { surfaceTexture.release(); } catch (Throwable ignored) {}
                surfaceTexture = null;
            }
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface);
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext);
                EGL14.eglTerminate(eglDisplay);
            }
            eglDisplay = EGL14.EGL_NO_DISPLAY;
            eglContext = EGL14.EGL_NO_CONTEXT;
            eglSurface = EGL14.EGL_NO_SURFACE;
        }
    }
}
