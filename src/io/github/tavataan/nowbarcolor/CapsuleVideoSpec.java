package io.github.tavataan.nowbarcolor;

/**
 * Pure-Java specification for Shorts (MP4 -> Animated WebP 480x120) limits,
 * FPS cadence, trim clamping, and 4:1 normalized UV crop calculations.
 */
final class CapsuleVideoSpec {
    static final long MIN_DURATION_MS = 1_000L;
    static final long DEFAULT_DURATION_MS = 6_000L;
    static final long MAX_DURATION_MS = 10_000L;

    static final int FPS_STANDARD = 15;
    static final int FPS_SMOOTH = 20;
    static final int FPS_MAX = 24;
    static final int DEFAULT_FPS = FPS_STANDARD;

    static final int TARGET_WIDTH = 480;
    static final int TARGET_HEIGHT = 120;
    static final int FRAME0_WIDTH = 640;
    static final int FRAME0_HEIGHT = 160;

    static final int MAX_OUTPUT_BYTES = 4 * 1024 * 1024;
    static final int MAX_OUTPUT_FRAMES = 240;

    static final int[] QUALITY_LADDER = new int[]{75, 62, 50};

    private CapsuleVideoSpec() {
    }

    static int clampFps(int fps) {
        if (fps <= 17) return FPS_STANDARD;
        if (fps <= 22) return FPS_SMOOTH;
        return FPS_MAX;
    }

    static int frameDelayMsForFps(int fps) {
        switch (clampFps(fps)) {
            case FPS_MAX:
                return 42;
            case FPS_SMOOTH:
                return 50;
            case FPS_STANDARD:
            default:
                return 67;
        }
    }

    static int fallbackFps(int fps) {
        int clamped = clampFps(fps);
        if (clamped == FPS_MAX) return FPS_SMOOTH;
        if (clamped == FPS_SMOOTH) return FPS_STANDARD;
        return FPS_STANDARD;
    }

    static long[] clampTrimRange(long startMs, long endMs, long videoDurationMs) {
        if (videoDurationMs <= 0L) {
            return new long[]{0L, 0L};
        }
        long minSpan = Math.min(MIN_DURATION_MS, videoDurationMs);
        long maxSpan = Math.min(MAX_DURATION_MS, videoDurationMs);

        long s = Math.max(0L, startMs);
        if (s > videoDurationMs - minSpan) {
            s = Math.max(0L, videoDurationMs - minSpan);
        }
        long e = endMs;
        if (e <= s) {
            e = s + Math.min(DEFAULT_DURATION_MS, maxSpan);
        }
        if (e > videoDurationMs) {
            e = videoDurationMs;
        }
        long span = e - s;
        if (span < minSpan) {
            e = Math.min(videoDurationMs, s + minSpan);
            if (e - s < minSpan) {
                s = Math.max(0L, e - minSpan);
            }
        } else if (span > maxSpan) {
            e = s + maxSpan;
        }
        return new long[]{s, e};
    }

    static int expectedFrameCount(long durationMs, int fps) {
        if (durationMs <= 0L) return 1;
        int f = clampFps(fps);
        int count = (int) Math.round((durationMs / 1000.0) * f);
        return Math.max(1, Math.min(MAX_OUTPUT_FRAMES, count));
    }

    /**
     * Computes normalized [u0, v0, u1, v1] inside [0, 1] for a 4:1 (TARGET_WIDTH:TARGET_HEIGHT)
     * center-crop window at the given zoom and [0..1] pan offsets.
     */
    static float[] computeCenterCropUvRect(int videoW, int videoH, float zoom, float panX, float panY) {
        if (videoW <= 0 || videoH <= 0) {
            return new float[]{0f, 0f, 1f, 1f};
        }
        float z = ConfigManager.clampCropZoom(zoom);
        float px = ConfigManager.clampCropPan(panX);
        float py = ConfigManager.clampCropPan(panY);

        float targetAspect = (float) TARGET_WIDTH / (float) TARGET_HEIGHT; // 4.0f
        float srcAspect = (float) videoW / (float) videoH;

        float baseSpanU;
        float baseSpanV;
        if (srcAspect >= targetAspect) {
            baseSpanV = 1.0f;
            baseSpanU = targetAspect / srcAspect;
        } else {
            baseSpanU = 1.0f;
            baseSpanV = srcAspect / targetAspect;
        }

        float spanU = Math.min(1.0f, baseSpanU / z);
        float spanV = Math.min(1.0f, baseSpanV / z);

        float slackU = Math.max(0.0f, 1.0f - spanU);
        float slackV = Math.max(0.0f, 1.0f - spanV);

        float u0 = slackU * px;
        float v0 = slackV * py;
        float u1 = u0 + spanU;
        float v1 = v0 + spanV;

        return new float[]{u0, v0, u1, v1};
    }
}
