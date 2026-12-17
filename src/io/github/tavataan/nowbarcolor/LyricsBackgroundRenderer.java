package io.github.tavataan.nowbarcolor;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.Locale;

/**
 * Pure Canvas background lyric-video renderer shared 1:1 between
 * {@link LyricsBackgroundDrawable} (NowBarMediaCardView overlay) and
 * {@link OneUIMediaCapsuleView} (live companion preview).
 *
 * <p>Draws strictly inside the rounded capsule bounds, centered in the right free zone
 * (to the right of the circular album art) with zero per-frame object allocations.</p>
 */
public final class LyricsBackgroundRenderer {

    public static final int PRESET_KINETIC_3D_TUNNEL = 0;
    public static final int PRESET_EDITORIAL_MARQUEE = 1;
    public static final int PRESET_APPLE_BLUR_FLOW = 2;
    public static final int PRESET_KARAOKE_AMBIENT = 3;
    public static final int PRESET_NEON_PULSE = 4;
    public static final int PRESET_MINIMAL_AMBIENT = 5;
    public static final int PRESET_COUNT = 6;

    public static final int MIN_BG_OPACITY = 10;
    public static final int MAX_BG_OPACITY = 100;
    public static final int DEFAULT_BG_OPACITY = 32;

    private static final int WARP_RAY_COUNT = 12;
    private static final float[] WARP_COS = new float[WARP_RAY_COUNT];
    private static final float[] WARP_SIN = new float[WARP_RAY_COUNT];

    static {
        for (int i = 0; i < WARP_RAY_COUNT; i++) {
            double ang = (i / (double) WARP_RAY_COUNT) * Math.PI * 2.0 + 0.18;
            WARP_COS[i] = (float) Math.cos(ang);
            WARP_SIN[i] = (float) Math.sin(ang);
        }
    }

    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint secondaryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint warpPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF clipRect = new RectF();
    private final int[] karaokeColors = new int[4];
    private final float[] karaokeStops = new float[4];

    private int cachedClipW = -1;
    private int cachedClipH = -1;
    private float cachedClipR = -1f;
    private float cachedInset = -1f;

    private String cachedKaraokeText = "";
    private int cachedKaraokeWidth = -1;
    private int cachedKaraokeColor = 0;
    private int cachedKaraokeAlpha = -1;
    private int cachedKaraokeBucket = -1;
    private LinearGradient cachedKaraokeShader = null;

    public LyricsBackgroundRenderer() {
        Typeface boldTf = Typeface.create("sans-serif-black", Typeface.BOLD);
        Typeface medTf = Typeface.create("sans-serif-medium", Typeface.BOLD);

        textPaint.setTypeface(boldTf);
        textPaint.setTextAlign(Paint.Align.CENTER);

        secondaryPaint.setTypeface(medTf);
        secondaryPaint.setTextAlign(Paint.Align.CENTER);

        glowStrokePaint.setTypeface(boldTf);
        glowStrokePaint.setTextAlign(Paint.Align.CENTER);
        glowStrokePaint.setStyle(Paint.Style.STROKE);

        warpPaint.setStyle(Paint.Style.STROKE);
        warpPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    public static int clampPreset(int preset) {
        return (preset >= 0 && preset < PRESET_COUNT) ? preset : PRESET_KINETIC_3D_TUNNEL;
    }

    public static int clampBgOpacity(int percent) {
        return Math.max(MIN_BG_OPACITY, Math.min(MAX_BG_OPACITY, percent));
    }

    public static boolean isWordByWordPreset(int preset) {
        return clampPreset(preset) == PRESET_KINETIC_3D_TUNNEL;
    }

    public static boolean isTransitionSettled(int preset, float chunkProgress) {
        int p = clampPreset(preset);
        if (p == PRESET_APPLE_BLUR_FLOW) {
            return chunkProgress >= 0.45f;
        }
        if (p == PRESET_MINIMAL_AMBIENT) {
            return chunkProgress >= 0.38f;
        }
        return false;
    }

    public static String i18nKeyForPreset(int preset) {
        switch (clampPreset(preset)) {
            case PRESET_KINETIC_3D_TUNNEL: return "lyrics_style_kinetic_tunnel";
            case PRESET_EDITORIAL_MARQUEE: return "lyrics_style_editorial_marquee";
            case PRESET_APPLE_BLUR_FLOW: return "lyrics_style_apple_blur";
            case PRESET_KARAOKE_AMBIENT: return "lyrics_style_karaoke_ambient";
            case PRESET_NEON_PULSE: return "lyrics_style_neon_pulse";
            case PRESET_MINIMAL_AMBIENT: return "lyrics_style_minimal_ambient";
            default: return "lyrics_style_kinetic_tunnel";
        }
    }

    public void draw(
            Canvas canvas,
            Rect bounds,
            float cornerRadiusPx,
            float contentLeftPx,
            float neonInsetPx,
            LyricsSyncEngine.ChunkSnapshot snapshot,
            int preset,
            int baseColor,
            int accentColor,
            int bgOpacityPercent,
            boolean animateTransitions,
            float visibility) {
        if (canvas == null || bounds == null || snapshot == null || visibility <= 0.005f) return;
        if (snapshot.currentChunk.isEmpty() && snapshot.nextChunk.isEmpty() && snapshot.prevChunk.isEmpty()) {
            return;
        }
        int w = bounds.width();
        int h = bounds.height();
        if (w <= 0 || h <= 0) return;

        float inset = Math.max(0f, neonInsetPx);
        float maxR = Math.min(w, h) * 0.5f;
        float r = cornerRadiusPx > 0f ? Math.min(cornerRadiusPx, maxR) : maxR;

        if (cachedClipW != w || cachedClipH != h || Math.abs(cachedClipR - r) > 0.2f || Math.abs(cachedInset - inset) > 0.2f) {
            cachedClipW = w;
            cachedClipH = h;
            cachedClipR = r;
            cachedInset = inset;
            clipRect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset);
            float innerR = Math.max(0f, r - inset);
            clipPath.reset();
            clipPath.addRoundRect(clipRect, innerR, innerR, Path.Direction.CW);
        }

        float zoneLeft = bounds.left + (contentLeftPx > 0f ? contentLeftPx : h * 0.85f);
        float zoneRight = bounds.right - inset - h * 0.08f;
        if (zoneRight - zoneLeft < w * 0.25f) {
            zoneLeft = bounds.left + w * 0.25f;
            zoneRight = bounds.right - inset;
        }
        float zoneW = Math.max(40f, zoneRight - zoneLeft);
        float centerX = (zoneLeft + zoneRight) * 0.5f;
        float centerY = bounds.top + h * 0.5f;

        float masterAlpha = (clampBgOpacity(bgOpacityPercent) / 100.0f) * Math.max(0f, Math.min(1f, visibility));
        int p = clampPreset(preset);
        float prog = animateTransitions ? snapshot.chunkProgress : 1.0f;

        int save = canvas.save();
        try {
            canvas.clipPath(clipPath);
            switch (p) {
                case PRESET_KINETIC_3D_TUNNEL:
                    drawKinetic3dTunnel(canvas, bounds, centerX, centerY, zoneW, h, snapshot, prog, baseColor, accentColor, masterAlpha);
                    break;
                case PRESET_EDITORIAL_MARQUEE:
                    drawEditorialMarquee(canvas, centerX, centerY, zoneW, h, snapshot.currentChunk, prog, baseColor, masterAlpha);
                    break;
                case PRESET_APPLE_BLUR_FLOW:
                    drawAppleBlurFlow(canvas, centerX, centerY, zoneW, h, snapshot, prog, baseColor, masterAlpha);
                    break;
                case PRESET_KARAOKE_AMBIENT:
                    drawKaraokeAmbient(canvas, centerX, centerY, zoneW, h, snapshot.currentChunk, prog, baseColor, masterAlpha);
                    break;
                case PRESET_NEON_PULSE:
                    drawNeonPulse(canvas, centerX, centerY, zoneW, h, snapshot.currentChunk, prog, baseColor, accentColor, masterAlpha);
                    break;
                case PRESET_MINIMAL_AMBIENT:
                default:
                    drawMinimalAmbient(canvas, centerX, centerY, zoneW, h, snapshot, prog, baseColor, masterAlpha);
                    break;
            }
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private void drawKinetic3dTunnel(
            Canvas canvas, Rect bounds, float cx, float cy, float zoneW, int h,
            LyricsSyncEngine.ChunkSnapshot snap, float prog, int baseColor, int accentColor, float alphaNorm) {
        // 1. Subtle radial warp-speed rays
        int rayColor = (accentColor != 0 ? accentColor : baseColor);
        int rayAlpha = clampByte(Math.round(alphaNorm * 58f));
        if (rayAlpha > 2) {
            warpPaint.setColor((rayColor & 0x00FFFFFF) | (rayAlpha << 24));
            warpPaint.setStrokeWidth(Math.max(1.2f, h * 0.015f));
            float maxDist = Math.max(zoneW, h) * 0.72f;
            float innerOff = h * 0.14f;
            for (int i = 0; i < WARP_RAY_COUNT; i++) {
                float phase = ((i * 0.23f) + prog) % 1.0f;
                float r0 = innerOff + phase * maxDist * 0.55f;
                float r1 = r0 + maxDist * 0.28f;
                canvas.drawLine(
                        cx + WARP_COS[i] * r0, cy + WARP_SIN[i] * r0,
                        cx + WARP_COS[i] * r1, cy + WARP_SIN[i] * r1,
                        warpPaint);
            }
        }

        // 2. Incoming word (small in Z-background, approaching)
        if (!snap.nextChunk.isEmpty()) {
            String nextUp = snap.nextChunk.toUpperCase(Locale.ROOT);
            float scale = 0.36f + 0.44f * easeOut(prog);
            int nextA = clampByte(Math.round(alphaNorm * (0.18f + 0.36f * prog) * 255f));
            drawScaledWord(canvas, nextUp, cx, cy, zoneW, h * 0.44f, scale, baseColor, nextA, 0f);
        }

        // 3. Outgoing word (accelerates toward camera 1.0 -> 1.75 and fades out)
        if (!snap.prevChunk.isEmpty() && prog < 0.58f) {
            String prevUp = snap.prevChunk.toUpperCase(Locale.ROOT);
            float outT = prog / 0.58f;
            float scale = 1.0f + 0.75f * easeIn(outT);
            int prevA = clampByte(Math.round(alphaNorm * (1.0f - easeOut(outT)) * 0.72f * 255f));
            if (prevA > 2) {
                drawScaledWord(canvas, prevUp, cx, cy, zoneW, h * 0.44f, scale, baseColor, prevA, 0f);
            }
        }

        // 4. Current active word (centered, bold, crisp with subtle glow)
        if (!snap.currentChunk.isEmpty()) {
            String curUp = snap.currentChunk.toUpperCase(Locale.ROOT);
            float scale = 0.86f + 0.18f * easeOut(Math.min(1f, prog * 1.6f));
            int curA = clampByte(Math.round(alphaNorm * 255f));
            drawScaledWord(canvas, curUp, cx, cy, zoneW, h * 0.46f, scale, baseColor, curA, h * 0.08f);
        }
    }

    private void drawEditorialMarquee(
            Canvas canvas, float cx, float cy, float zoneW, int h,
            String text, float prog, int baseColor, float alphaNorm) {
        if (text.isEmpty()) return;
        String upper = text.toUpperCase(Locale.ROOT);
        float textSize = h * 0.62f;
        textPaint.setShader(null);
        textPaint.clearShadowLayer();
        textPaint.setTextSize(textSize);
        textPaint.setLetterSpacing(0.06f);
        textPaint.setColor((baseColor & 0x00FFFFFF) | (clampByte(Math.round(alphaNorm * 230f)) << 24));

        float slideX = (0.5f - prog) * zoneW * 0.36f;
        int save = canvas.save();
        canvas.translate(cx + slideX, cy + textSize * 0.34f);
        canvas.rotate(-6.0f);
        canvas.drawText(upper, 0f, 0f, textPaint);
        canvas.restoreToCount(save);
        textPaint.setLetterSpacing(0f);
    }

    private void drawAppleBlurFlow(
            Canvas canvas, float cx, float cy, float zoneW, int h,
            LyricsSyncEngine.ChunkSnapshot snap, float prog, int baseColor, float alphaNorm) {
        float enterT = Math.min(1f, prog * 2.4f);
        float spring = easeOutBack(enterT);
        float driftY = (1f - spring) * h * 0.18f;

        if (!snap.currentChunk.isEmpty()) {
            float size = fitTextSize(secondaryPaint, snap.currentChunk, zoneW * 0.90f, h * 0.34f);
            secondaryPaint.setShader(null);
            secondaryPaint.clearShadowLayer();
            secondaryPaint.setTextSize(size);
            secondaryPaint.setColor((baseColor & 0x00FFFFFF) | (clampByte(Math.round(alphaNorm * (0.45f + 0.55f * enterT) * 255f)) << 24));
            canvas.drawText(snap.currentChunk, cx, cy + size * 0.22f + driftY, secondaryPaint);
        }

        if (!snap.nextChunk.isEmpty()) {
            float nextSize = fitTextSize(secondaryPaint, snap.nextChunk, zoneW * 0.80f, h * 0.24f);
            secondaryPaint.setTextSize(nextSize);
            secondaryPaint.setColor((baseColor & 0x00FFFFFF) | (clampByte(Math.round(alphaNorm * 0.42f * 255f)) << 24));
            canvas.drawText(snap.nextChunk, cx, cy + h * 0.34f + driftY * 0.5f, secondaryPaint);
        }
    }

    private void drawKaraokeAmbient(
            Canvas canvas, float cx, float cy, float zoneW, int h,
            String text, float prog, int baseColor, float alphaNorm) {
        if (text.isEmpty()) return;
        float size = fitTextSize(textPaint, text, zoneW * 0.92f, h * 0.42f);
        textPaint.clearShadowLayer();
        textPaint.setTextSize(size);
        float tw = Math.max(20f, textPaint.measureText(text));
        int fullA = clampByte(Math.round(alphaNorm * 255f));
        int dimA = clampByte(Math.round(alphaNorm * 0.34f * 255f));
        int rgb = baseColor & 0x00FFFFFF;
        int bucket = Math.round(prog * 48f);
        int widthInt = Math.round(tw);

        if (cachedKaraokeShader == null || !text.equals(cachedKaraokeText)
                || cachedKaraokeWidth != widthInt || cachedKaraokeColor != rgb
                || cachedKaraokeAlpha != fullA || cachedKaraokeBucket != bucket) {
            cachedKaraokeText = text;
            cachedKaraokeWidth = widthInt;
            cachedKaraokeColor = rgb;
            cachedKaraokeAlpha = fullA;
            cachedKaraokeBucket = bucket;

            float p = Math.max(0.001f, Math.min(0.999f, prog));
            float edge = Math.min(0.9995f, p + 0.06f);
            karaokeColors[0] = rgb | (fullA << 24);
            karaokeColors[1] = karaokeColors[0];
            karaokeColors[2] = rgb | (dimA << 24);
            karaokeColors[3] = karaokeColors[2];
            karaokeStops[0] = 0f;
            karaokeStops[1] = p;
            karaokeStops[2] = edge;
            karaokeStops[3] = 1f;
            float leftX = cx - tw * 0.5f;
            cachedKaraokeShader = new LinearGradient(
                    leftX, 0f, leftX + tw, 0f, karaokeColors, karaokeStops, Shader.TileMode.CLAMP);
        }
        textPaint.setShader(cachedKaraokeShader);
        canvas.drawText(text, cx, cy + size * 0.34f, textPaint);
        textPaint.setShader(null);
    }

    public static int resolveContrastingNeonTint(int accentColor, int bgColor, int contrastColor) {
        int cand = (accentColor != 0) ? (accentColor | 0xFF000000) : 0xFF00E5FF;
        int r = (cand >> 16) & 0xFF;
        int g = (cand >> 8) & 0xFF;
        int b = cand & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));

        boolean darkBg = (contrastColor & 0x00FFFFFF) == 0x00FFFFFF;
        // Boost dim or near-gray colors to luminous neon
        if (max < 120 || (max - min) < 28) {
            cand = darkBg ? 0xFF00E5FF : 0xFF2962FF;
            r = (cand >> 16) & 0xFF;
            g = (cand >> 8) & 0xFF;
            b = cand & 0xFF;
        } else if (max < 210) {
            float scale = 235.0f / max;
            r = Math.min(255, Math.round(r * scale));
            g = Math.min(255, Math.round(g * scale));
            b = Math.min(255, Math.round(b * scale));
            cand = 0xFF000000 | (r << 16) | (g << 8) | b;
        }

        // Ensure neon tint never blends into the capsule background color
        int bgOpaque = bgColor | 0xFF000000;
        int dr = r - ((bgOpaque >> 16) & 0xFF);
        int dg = g - ((bgOpaque >> 8) & 0xFF);
        int db = b - (bgOpaque & 0xFF);
        if ((dr * dr + dg * dg + db * db) < 4500) {
            cand = darkBg ? 0xFF00E5FF : 0xFF2962FF;
            int dr2 = ((cand >> 16) & 0xFF) - ((bgOpaque >> 16) & 0xFF);
            int dg2 = ((cand >> 8) & 0xFF) - ((bgOpaque >> 8) & 0xFF);
            int db2 = (cand & 0xFF) - (bgOpaque & 0xFF);
            if ((dr2 * dr2 + dg2 * dg2 + db2 * db2) < 4500) {
                cand = darkBg ? 0xFFFF2A85 : 0xFF6200EA;
            }
        }
        return cand;
    }

    private void drawNeonPulse(
            Canvas canvas, float cx, float cy, float zoneW, int h,
            String text, float prog, int baseColor, int accentColor, float alphaNorm) {
        if (text.isEmpty()) return;
        int tintRgb = resolveContrastingNeonTint(accentColor, accentColor, baseColor) & 0x00FFFFFF;
        int coreRgb = ConfigManager.midpointRgb(baseColor | 0xFF000000, tintRgb | 0xFF000000) & 0x00FFFFFF;
        coreRgb = OneUiBlurSpec.blendRgb(baseColor | 0xFF000000, tintRgb | 0xFF000000, 0.35f) & 0x00FFFFFF;

        float enterT = Math.min(1f, prog * 2.2f);
        float breathe = (float) Math.sin(prog * Math.PI * 2.0) * 0.03f;
        float pulse = 1.0f + 0.14f * (1.0f - easeOut(enterT)) + breathe;
        float size = fitTextSize(textPaint, text, zoneW * 0.90f, h * 0.42f);

        int outerHaloA = clampByte(Math.round(alphaNorm * 0.34f * 255f));
        int innerHaloA = clampByte(Math.round(alphaNorm * 0.56f * 255f));
        int coreA = clampByte(Math.round(alphaNorm * (0.72f + 0.28f * enterT) * 255f));

        int save = canvas.save();
        canvas.scale(pulse, pulse, cx, cy);

        // Pass 1: Wide soft neon halo
        glowStrokePaint.setTextSize(size);
        glowStrokePaint.setStrokeWidth(Math.max(4f, h * 0.11f));
        glowStrokePaint.setColor(tintRgb | (outerHaloA << 24));
        canvas.drawText(text, cx, cy + size * 0.34f, glowStrokePaint);

        // Pass 2: Tighter bright neon aura
        glowStrokePaint.setStrokeWidth(Math.max(2f, h * 0.05f));
        glowStrokePaint.setColor(tintRgb | (innerHaloA << 24));
        canvas.drawText(text, cx, cy + size * 0.34f, glowStrokePaint);

        // Pass 3: Incandescent core + HW shadow glow
        textPaint.setShader(null);
        textPaint.setTextSize(size);
        textPaint.setShadowLayer(Math.max(3f, h * 0.10f), 0f, 0f,
                tintRgb | (clampByte(Math.round(alphaNorm * 235f)) << 24));
        textPaint.setColor(coreRgb | (coreA << 24));
        canvas.drawText(text, cx, cy + size * 0.34f, textPaint);
        textPaint.clearShadowLayer();
        canvas.restoreToCount(save);
    }

    private void drawMinimalAmbient(
            Canvas canvas, float cx, float cy, float zoneW, int h,
            LyricsSyncEngine.ChunkSnapshot snap, float prog, int baseColor, float alphaNorm) {
        float fadeIn = Math.min(1f, prog * 2.8f);
        if (!snap.prevChunk.isEmpty() && prog < 0.32f) {
            float outT = prog / 0.32f;
            float sizePrev = fitTextSize(secondaryPaint, snap.prevChunk, zoneW * 0.88f, h * 0.34f);
            secondaryPaint.setShader(null);
            secondaryPaint.clearShadowLayer();
            secondaryPaint.setTextSize(sizePrev);
            secondaryPaint.setColor((baseColor & 0x00FFFFFF) | (clampByte(Math.round(alphaNorm * (1f - outT) * 255f)) << 24));
            canvas.drawText(snap.prevChunk, cx, cy + sizePrev * 0.34f - outT * h * 0.08f, secondaryPaint);
        }
        if (!snap.currentChunk.isEmpty()) {
            float size = fitTextSize(secondaryPaint, snap.currentChunk, zoneW * 0.90f, h * 0.36f);
            secondaryPaint.setShader(null);
            secondaryPaint.clearShadowLayer();
            secondaryPaint.setTextSize(size);
            secondaryPaint.setColor((baseColor & 0x00FFFFFF) | (clampByte(Math.round(alphaNorm * fadeIn * 255f)) << 24));
            canvas.drawText(snap.currentChunk, cx, cy + size * 0.34f + (1f - fadeIn) * h * 0.08f, secondaryPaint);
        }
    }

    private void drawScaledWord(
            Canvas canvas, String word, float cx, float cy, float maxW, float maxSize,
            float scale, int baseColor, int alphaByte, float shadowRadius) {
        if (alphaByte <= 1 || word.isEmpty()) return;
        float size = fitTextSize(textPaint, word, maxW * 0.90f, maxSize);
        textPaint.setShader(null);
        textPaint.setTextSize(size);
        textPaint.setColor((baseColor & 0x00FFFFFF) | (alphaByte << 24));
        if (shadowRadius > 0.5f) {
            textPaint.setShadowLayer(shadowRadius, 0f, 0f, (baseColor & 0x00FFFFFF) | (clampByte(alphaByte / 2) << 24));
        } else {
            textPaint.clearShadowLayer();
        }
        int save = canvas.save();
        canvas.scale(scale, scale, cx, cy);
        canvas.drawText(word, cx, cy + size * 0.34f, textPaint);
        canvas.restoreToCount(save);
        textPaint.clearShadowLayer();
    }

    private static float fitTextSize(Paint paint, String text, float maxW, float targetSize) {
        paint.setTextSize(targetSize);
        float w = paint.measureText(text);
        if (w <= maxW || w <= 1f) return targetSize;
        return Math.max(12f, targetSize * (maxW / w));
    }

    private static float easeOut(float t) {
        float inv = 1f - Math.max(0f, Math.min(1f, t));
        return 1f - inv * inv * inv;
    }

    private static float easeIn(float t) {
        float c = Math.max(0f, Math.min(1f, t));
        return c * c;
    }

    private static float easeOutBack(float t) {
        float c = Math.max(0f, Math.min(1f, t)) - 1f;
        float s = 1.35f;
        return 1f + c * c * ((s + 1f) * c + s);
    }

    private static int clampByte(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
