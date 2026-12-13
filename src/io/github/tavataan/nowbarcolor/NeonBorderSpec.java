package io.github.tavataan.nowbarcolor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure Java specification, presets, palette clamping, and adaptive color derivation
 * for the Neon Border effect. Zero Android/Xposed runtime dependencies so host tests
 * can exercise all presets and bounds directly.
 */
public final class NeonBorderSpec {
    public static final int PRESET_CUSTOM = -1;
    public static final int PRESET_GALAXY_AI = 0;
    public static final int PRESET_RAINBOW = 1;
    public static final int PRESET_CYBERPUNK = 2;
    public static final int PRESET_AURORA = 3;
    public static final int PRESET_LAVA = 4;
    public static final int PRESET_ARCTIC_ICE = 5;
    public static final int PRESET_VAPORWAVE = 6;
    public static final int PRESET_ADAPTIVE = 7;
    public static final int PRESET_COUNT = 8;

    public static final int MODE_CONTINUOUS = 0;
    public static final int MODE_SINGLE_COMET = 1;
    public static final int MODE_DUAL_COMET = 2;
    public static final int MODE_MULTI_WAVE = 3;
    public static final int MODE_BREATHING = 4;
    public static final int MODE_COUNT = 5;

    public static final int DIR_CW = 0;
    public static final int DIR_CCW = 1;
    public static final int DIR_SYMMETRIC = 2;
    public static final int DIR_COUNT = 3;

    public static final int FPS_30 = 30;
    public static final int FPS_45 = 45;
    public static final int FPS_60 = 60;

    public static final int MIN_COLORS = 2;
    public static final int MAX_COLORS = 5;

    public static final float MIN_SPEED = 0.2f;
    public static final float MAX_SPEED = 3.0f;
    public static final float MIN_THICKNESS_DP = 1.5f;
    public static final float MAX_THICKNESS_DP = 6.0f;
    public static final int MIN_GLOW = 0;
    public static final int MAX_GLOW = 100;
    public static final int MIN_TAIL = 20;
    public static final int MAX_TAIL = 100;
    public static final int MIN_SATURATION = 0;
    public static final int MAX_SATURATION = 150;

    public static final class Preset {
        public final int id;
        public final String i18nKey;
        public final int mode;
        public final int direction;
        public final int[] colors;
        public final float speed;
        public final float thicknessDp;
        public final int glow;
        public final int tail;
        public final int saturation;
        public final boolean adaptive;

        Preset(int id, String i18nKey, int mode, int direction, int[] colors,
               float speed, float thicknessDp, int glow, int tail, int saturation, boolean adaptive) {
            this.id = id;
            this.i18nKey = i18nKey;
            this.mode = mode;
            this.direction = direction;
            this.colors = colors;
            this.speed = speed;
            this.thicknessDp = thicknessDp;
            this.glow = glow;
            this.tail = tail;
            this.saturation = saturation;
            this.adaptive = adaptive;
        }

        public int[] copyColors() {
            int[] out = new int[colors.length];
            System.arraycopy(colors, 0, out, 0, colors.length);
            return out;
        }
    }

    private static final Preset[] PRESETS = new Preset[]{
            new Preset(
                    PRESET_GALAXY_AI, "neon_preset_galaxy_ai",
                    MODE_CONTINUOUS, DIR_CW,
                    new int[]{0xFF00E5FF, 0xFF2979FF, 0xFF7C4DFF, 0xFF1DE9B6},
                    1.0f, 2.5f, 65, 100, 110, false),
            new Preset(
                    PRESET_RAINBOW, "neon_preset_rainbow",
                    MODE_CONTINUOUS, DIR_CW,
                    new int[]{0xFFFF1744, 0xFFFFC400, 0xFF00E676, 0xFF00E5FF, 0xFFD500F9},
                    1.2f, 2.8f, 70, 100, 115, false),
            new Preset(
                    PRESET_CYBERPUNK, "neon_preset_cyberpunk",
                    MODE_DUAL_COMET, DIR_CW,
                    new int[]{0xFFFF007F, 0xFF00F0FF, 0xFF9D00FF},
                    1.5f, 2.5f, 80, 45, 125, false),
            new Preset(
                    PRESET_AURORA, "neon_preset_aurora",
                    MODE_CONTINUOUS, DIR_CCW,
                    new int[]{0xFF00FFA3, 0xFF00E5FF, 0xFF3D5AFE, 0xFFB388FF},
                    0.6f, 3.2f, 85, 100, 100, false),
            new Preset(
                    PRESET_LAVA, "neon_preset_lava",
                    MODE_SINGLE_COMET, DIR_CW,
                    new int[]{0xFFFFD600, 0xFFFF6D00, 0xFFFF1744, 0xFFB71C1C},
                    1.3f, 3.0f, 75, 60, 120, false),
            new Preset(
                    PRESET_ARCTIC_ICE, "neon_preset_arctic",
                    MODE_DUAL_COMET, DIR_CW,
                    new int[]{0xFFFFFFFF, 0xFF80F0FF, 0xFF0080FF},
                    0.9f, 2.0f, 60, 40, 95, false),
            new Preset(
                    PRESET_VAPORWAVE, "neon_preset_vaporwave",
                    MODE_CONTINUOUS, DIR_SYMMETRIC,
                    new int[]{0xFFFF9E80, 0xFFFF4081, 0xFFE040FB, 0xFF536DFE},
                    0.85f, 2.8f, 75, 100, 110, false),
            new Preset(
                    PRESET_ADAPTIVE, "neon_preset_adaptive",
                    MODE_CONTINUOUS, DIR_CW,
                    new int[]{0xFF00E5FF, 0xFF2979FF, 0xFF7C4DFF, 0xFF1DE9B6},
                    1.0f, 2.5f, 65, 100, 110, true)
    };

    private NeonBorderSpec() {}

    public static Preset getPreset(int id) {
        if (id < 0 || id >= PRESETS.length) return PRESETS[0];
        return PRESETS[id];
    }

    public static int clampPreset(int id) {
        if (id == PRESET_CUSTOM) return PRESET_CUSTOM;
        return (id >= 0 && id < PRESET_COUNT) ? id : PRESET_GALAXY_AI;
    }

    public static int clampMode(int mode) {
        return (mode >= 0 && mode < MODE_COUNT) ? mode : MODE_CONTINUOUS;
    }

    public static int clampDirection(int dir) {
        return (dir >= 0 && dir < DIR_COUNT) ? dir : DIR_CW;
    }

    public static float clampSpeed(float speed) {
        if (Float.isNaN(speed) || Float.isInfinite(speed)) return 1.0f;
        return Math.max(MIN_SPEED, Math.min(MAX_SPEED, speed));
    }

    public static float clampThicknessDp(float dp) {
        if (Float.isNaN(dp) || Float.isInfinite(dp)) return 2.5f;
        return Math.max(MIN_THICKNESS_DP, Math.min(MAX_THICKNESS_DP, dp));
    }

    public static int clampGlow(int glow) {
        return Math.max(MIN_GLOW, Math.min(MAX_GLOW, glow));
    }

    public static int clampTail(int tail) {
        return Math.max(MIN_TAIL, Math.min(MAX_TAIL, tail));
    }

    public static int clampSaturation(int sat) {
        return Math.max(MIN_SATURATION, Math.min(MAX_SATURATION, sat));
    }

    public static int normalizeFps(int fps) {
        if (fps >= 55) return FPS_60;
        if (fps >= 40) return FPS_45;
        return FPS_30;
    }

    public static boolean modeUsesTail(int mode) {
        int m = clampMode(mode);
        return m == MODE_SINGLE_COMET || m == MODE_DUAL_COMET || m == MODE_MULTI_WAVE;
    }

    public static int[] sanitizePalette(int[] raw) {
        if (raw == null || raw.length < MIN_COLORS) {
            return PRESETS[0].copyColors();
        }
        int len = Math.min(MAX_COLORS, raw.length);
        int[] out = new int[len];
        for (int i = 0; i < len; i++) {
            out[i] = raw[i] | 0xFF000000;
        }
        return out;
    }

    public static String encodeColorsCsv(int[] colors) {
        int[] safe = sanitizePalette(colors);
        StringBuilder sb = new StringBuilder(safe.length * 8);
        for (int i = 0; i < safe.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(String.format(Locale.US, "#%06X", safe[i] & 0x00FFFFFF));
        }
        return sb.toString();
    }

    public static int[] decodeColorsCsv(String csv) {
        if (csv == null || csv.trim().isEmpty()) {
            return PRESETS[0].copyColors();
        }
        String[] parts = csv.split(",");
        List<Integer> parsed = new ArrayList<>();
        for (String part : parts) {
            if (parsed.size() >= MAX_COLORS) break;
            String s = part.trim();
            if (s.startsWith("#")) s = s.substring(1);
            if (s.length() == 8) s = s.substring(2);
            if (s.length() != 6) continue;
            try {
                int rgb = Integer.parseInt(s, 16);
                parsed.add(0xFF000000 | rgb);
            } catch (NumberFormatException ignored) {}
        }
        if (parsed.size() < MIN_COLORS) {
            return PRESETS[0].copyColors();
        }
        int[] out = new int[parsed.size()];
        for (int i = 0; i < parsed.size(); i++) {
            out[i] = parsed.get(i);
        }
        return out;
    }

    /**
     * Builds an adaptive 2..5 color neon palette from Wallpaper/Monet and current capsule colors,
     * boosting dim colors so the neon edge remains luminous and distinct.
     */
    public static int[] buildAdaptivePalette(
            int wallPrimary, int wallSecondary, int wallAccent, int wallBottom, int capsuleColor) {
        int[] candidates = new int[]{capsuleColor, wallAccent, wallPrimary, wallSecondary, wallBottom};
        List<Integer> distinct = new ArrayList<>();
        for (int c : candidates) {
            int opaque = c | 0xFF000000;
            if ((opaque & 0x00FFFFFF) == 0) continue;
            int boosted = boostForNeon(opaque);
            boolean duplicate = false;
            for (int existing : distinct) {
                if (colorDistanceSq(existing, boosted) < 900) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                distinct.add(boosted);
                if (distinct.size() >= MAX_COLORS) break;
            }
        }
        if (distinct.isEmpty()) {
            return PRESETS[0].copyColors();
        }
        if (distinct.size() == 1) {
            int base = distinct.get(0);
            distinct.add(shiftCompanionColor(base));
        }
        int[] out = new int[distinct.size()];
        for (int i = 0; i < distinct.size(); i++) {
            out[i] = distinct.get(i);
        }
        return out;
    }

    private static int boostForNeon(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        if (max < 110) {
            if (max == 0) return 0xFF00E5FF;
            float scale = 190.0f / max;
            r = Math.min(255, Math.round(r * scale));
            g = Math.min(255, Math.round(g * scale));
            b = Math.min(255, Math.round(b * scale));
        } else if (max - min < 28 && max < 200) {
            r = Math.min(255, r + 40);
            g = Math.min(255, g + 55);
            b = Math.min(255, b + 70);
        }
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int shiftCompanionColor(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        // Rotate channels gently for a luminous harmonic partner
        return 0xFF000000 | (Math.min(255, (g + 48)) << 16) | (Math.min(255, (b + 48)) << 8) | Math.min(255, (r + 48));
    }

    private static int colorDistanceSq(int a, int b) {
        int dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF);
        int dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF);
        int db = (a & 0xFF) - (b & 0xFF);
        return dr * dr + dg * dg + db * db;
    }
}
