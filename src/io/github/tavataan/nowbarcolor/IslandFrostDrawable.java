package io.github.tavataan.nowbarcolor;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Pure vector Drawable rendering translucent frost and settled organic snow
 * along the rounded upper edge of an island card without overlapping interior content.
 */
public class IslandFrostDrawable extends Drawable {

    private final float density;
    private final float cornerRadiusPx;
    private final boolean isDark;

    private final Paint frostGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint snowFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint snowShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iciclePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path upperClipPath = new Path();
    private final Path frostGlowPath = new Path();
    private final Path snowAccumPath = new Path();
    private final Path snowLowerLipPath = new Path();
    private final Path iciclesPath = new Path();
    private final Path rimStrokePath = new Path();
    private final Path sparklesPath = new Path();

    private int cachedW = -1;
    private int cachedH = -1;
    private int masterAlpha = 255;

    public IslandFrostDrawable(float density, float cornerRadiusPx) {
        this(density, cornerRadiusPx, true);
    }

    public IslandFrostDrawable(float density, float cornerRadiusPx, boolean isDark) {
        this.density = density > 0f ? density : 3f;
        this.cornerRadiusPx = Math.max(0f, cornerRadiusPx);
        this.isDark = isDark;

        frostGlowPaint.setStyle(Paint.Style.FILL);
        snowFillPaint.setStyle(Paint.Style.FILL);
        snowShadowPaint.setStyle(Paint.Style.STROKE);
        snowShadowPaint.setStrokeCap(Paint.Cap.ROUND);
        snowShadowPaint.setStrokeWidth(Math.max(1f, dp(1.1f)));

        iciclePaint.setStyle(Paint.Style.FILL);
        rimStrokePaint.setStyle(Paint.Style.STROKE);
        rimStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        rimStrokePaint.setStrokeWidth(Math.max(1f, dp(1.15f)));

        sparklePaint.setStyle(Paint.Style.FILL);
        sparklePaint.setColor(isDark ? 0xD8FFFFFF : 0xCC7EB6E8);
    }

    private float dp(float v) {
        return v * density;
    }

    static float computeEffectiveRadius(int width, int height, float requestedRadius) {
        if (width <= 0 || height <= 0) return 0f;
        return Math.max(0f, Math.min(requestedRadius, Math.min(width * 0.45f, height * 0.48f)));
    }

    static float sampleSnowDepthDp(float xNorm) {
        // Thicker drifts around curved corner shoulders, gently thinner across flat top center
        float u = Math.max(0f, Math.min(1f, xNorm));
        float shoulderWeight = (float) Math.pow(Math.abs(2f * u - 1f), 1.85);
        float base = 2.6f + shoulderWeight * 4.2f;
        float wave = 0.75f * (float) Math.sin(u * Math.PI * 5.0 + 0.4)
                + 0.40f * (float) Math.cos(u * Math.PI * 9.0);
        return Math.max(1.8f, base + wave);
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        int w = bounds.width();
        int h = bounds.height();
        if (w <= 0 || h <= 0) {
            cachedW = w;
            cachedH = h;
            return;
        }
        if (w == cachedW && h == cachedH) {
            return;
        }
        cachedW = w;
        cachedH = h;
        rebuildGeometry(w, h);
    }

    private void rebuildGeometry(int w, int h) {
        float r = computeEffectiveRadius(w, h, cornerRadiusPx);
        float inset = Math.max(0.5f, dp(0.55f));
        float ri = Math.max(0f, r - inset);
        float maxBandY = Math.min(h, Math.max(r + dp(6), dp(20)));
        float glowBottomY = Math.min(h, Math.max(r * 0.65f + dp(10), dp(16)));

        // 1. Exact rounded upper contour clip mask (follows top-left & top-right corner arcs)
        upperClipPath.reset();
        upperClipPath.moveTo(0f, maxBandY);
        if (r > 0.5f) {
            upperClipPath.lineTo(0f, r);
            upperClipPath.arcTo(0f, 0f, 2f * r, 2f * r, 180f, 90f, false);
            upperClipPath.lineTo(w - r, 0f);
            upperClipPath.arcTo(w - 2f * r, 0f, w, 2f * r, 270f, 90f, false);
        } else {
            upperClipPath.lineTo(0f, 0f);
            upperClipPath.lineTo(w, 0f);
        }
        upperClipPath.lineTo(w, maxBandY);
        upperClipPath.close();

        // 2. Translucent icy frost sheen under top border
        frostGlowPath.reset();
        frostGlowPath.moveTo(0f, glowBottomY);
        if (r > 0.5f) {
            frostGlowPath.lineTo(0f, r);
            frostGlowPath.arcTo(0f, 0f, 2f * r, 2f * r, 180f, 90f, false);
            frostGlowPath.lineTo(w - r, 0f);
            frostGlowPath.arcTo(w - 2f * r, 0f, w, 2f * r, 270f, 90f, false);
        } else {
            frostGlowPath.lineTo(0f, 0f);
            frostGlowPath.lineTo(w, 0f);
        }
        frostGlowPath.lineTo(w, glowBottomY);
        frostGlowPath.close();

        frostGlowPaint.setShader(new LinearGradient(
                0f, 0f, 0f, glowBottomY,
                isDark
                        ? new int[]{0x42E6F4FF, 0x16BFE3FF, 0x00E6F4FF}
                        : new int[]{0x55B8DCFA, 0x227EB6E8, 0x00B8DCFA},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));

        // 3. Organic settled snow rim hugging the curved upper edge (clipped cleanly by upperClipPath)
        float snowCornerReachY = Math.min(h * 0.5f, Math.max(dp(12), r * 0.62f));
        snowAccumPath.reset();
        snowAccumPath.moveTo(-dp(2), snowCornerReachY);
        snowAccumPath.lineTo(-dp(2), -dp(2));
        snowAccumPath.lineTo(w + dp(2), -dp(2));
        snowAccumPath.lineTo(w + dp(2), snowCornerReachY);

        snowLowerLipPath.reset();
        int steps = 28;
        for (int i = steps; i >= 0; i--) {
            float u = i / (float) steps;
            float x = u * w;
            float edgeDrop = 0f;
            if (r > 0.5f) {
                if (x < r) {
                    float dx = r - x;
                    edgeDrop = r - (float) Math.sqrt(Math.max(0f, r * r - dx * dx));
                } else if (x > (w - r)) {
                    float dx = x - (w - r);
                    edgeDrop = r - (float) Math.sqrt(Math.max(0f, r * r - dx * dx));
                }
            }
            float y = Math.min(maxBandY - dp(2), edgeDrop + dp(sampleSnowDepthDp(u)));
            snowAccumPath.lineTo(x, y);
            if (i == steps) {
                snowLowerLipPath.moveTo(x, y);
            } else {
                snowLowerLipPath.lineTo(x, y);
            }
        }
        snowAccumPath.close();

        float maxSnowY = Math.min(maxBandY, dp(14));
        snowFillPaint.setShader(new LinearGradient(
                0f, 0f, 0f, maxSnowY,
                isDark
                        ? new int[]{0xF7FFFFFF, 0xE6EDF6FF, 0xBFD4E8FA}
                        : new int[]{0xFFE6F1FC, 0xE6D2E6FA, 0xCCB0D3F5},
                new float[]{0f, 0.58f, 1f},
                Shader.TileMode.CLAMP));

        snowShadowPaint.setColor(isDark ? 0x52B8D8F5 : 0x777EB6E8);

        // 4. Micro-frost crystals / short delicate icicle tips (2dp - 4.5dp)
        iciclesPath.reset();
        float[] icicleFracs = new float[]{0.14f, 0.29f, 0.44f, 0.63f, 0.78f, 0.89f};
        float[] icicleHeightsDp = new float[]{3.6f, 2.5f, 3.2f, 2.2f, 3.9f, 2.8f};
        for (int i = 0; i < icicleFracs.length; i++) {
            float u = icicleFracs[i];
            float cx = u * w;
            float baseEdgeDrop = 0f;
            if (r > 0.5f) {
                if (cx < r) {
                    float dx = r - cx;
                    baseEdgeDrop = r - (float) Math.sqrt(Math.max(0f, r * r - dx * dx));
                } else if (cx > (w - r)) {
                    float dx = cx - (w - r);
                    baseEdgeDrop = r - (float) Math.sqrt(Math.max(0f, r * r - dx * dx));
                }
            }
            float topY = baseEdgeDrop + dp(sampleSnowDepthDp(u)) - dp(0.6f);
            float tipH = dp(icicleHeightsDp[i]);
            float halfW = dp(1.55f);
            iciclesPath.moveTo(cx - halfW, topY);
            iciclesPath.quadTo(cx - halfW * 0.25f, topY + tipH * 0.7f, cx, topY + tipH);
            iciclesPath.quadTo(cx + halfW * 0.25f, topY + tipH * 0.7f, cx + halfW, topY);
            iciclesPath.close();
        }
        iciclePaint.setShader(new LinearGradient(
                0f, 0f, 0f, dp(14),
                isDark
                        ? new int[]{0xDCEAF6FF, 0x80C8E6FF, 0x00FFFFFF}
                        : new int[]{0xCC8CC2F0, 0x777EB6E8, 0x007EB6E8},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));

        // 5. Crisp specular ice rim stroke along top curved perimeter
        rimStrokePath.reset();
        float strokeEndY = Math.min(h * 0.5f, inset + Math.max(dp(12), ri));
        rimStrokePath.moveTo(inset, strokeEndY);
        if (ri > 0.5f) {
            rimStrokePath.lineTo(inset, inset + ri);
            rimStrokePath.arcTo(
                    inset, inset, inset + 2f * ri, inset + 2f * ri,
                    180f, 90f, false);
            rimStrokePath.lineTo(w - inset - ri, inset);
            rimStrokePath.arcTo(
                    w - inset - 2f * ri, inset, w - inset, inset + 2f * ri,
                    270f, 90f, false);
        } else {
            rimStrokePath.lineTo(inset, inset);
            rimStrokePath.lineTo(w - inset, inset);
        }
        rimStrokePath.lineTo(w - inset, strokeEndY);
        rimStrokePaint.setShader(new LinearGradient(
                0f, 0f, 0f, Math.max(dp(8), strokeEndY),
                isDark
                        ? new int[]{0xCCFFFFFF, 0x4CE6F4FF, 0x00B8E2FF}
                        : new int[]{0xAA7EB6E8, 0x447EB6E8, 0x007EB6E8},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));

        // 6. Subtle 4-point frost glints on snow shoulders
        sparklesPath.reset();
        float[] sxFracs = new float[]{0.085f, 0.21f, 0.76f, 0.915f};
        float[] srDp = new float[]{2.0f, 1.4f, 1.5f, 2.1f};
        for (int i = 0; i < sxFracs.length; i++) {
            float u = sxFracs[i];
            float sx = u * w;
            float edgeDrop = 0f;
            if (r > 0.5f) {
                if (sx < r) {
                    float dx = r - sx;
                    edgeDrop = r - (float) Math.sqrt(Math.max(0f, r * r - dx * dx));
                } else if (sx > (w - r)) {
                    float dx = sx - (w - r);
                    edgeDrop = r - (float) Math.sqrt(Math.max(0f, r * r - dx * dx));
                }
            }
            float sy = edgeDrop + dp(sampleSnowDepthDp(u) * 0.48f);
            float arm = dp(srDp[i]);
            float inner = arm * 0.28f;
            sparklesPath.moveTo(sx, sy - arm);
            sparklesPath.lineTo(sx + inner, sy - inner);
            sparklesPath.lineTo(sx + arm, sy);
            sparklesPath.lineTo(sx + inner, sy + inner);
            sparklesPath.lineTo(sx, sy + arm);
            sparklesPath.lineTo(sx - inner, sy + inner);
            sparklesPath.lineTo(sx - arm, sy);
            sparklesPath.lineTo(sx - inner, sy - inner);
            sparklesPath.close();
        }
    }

    @Override
    public void draw(Canvas canvas) {
        if (cachedW <= 0 || cachedH <= 0 || masterAlpha <= 0) {
            return;
        }
        int saveCount = canvas.save();
        canvas.clipPath(upperClipPath);
        canvas.drawPath(frostGlowPath, frostGlowPaint);
        canvas.drawPath(snowAccumPath, snowFillPaint);
        canvas.drawPath(snowLowerLipPath, snowShadowPaint);
        canvas.drawPath(iciclesPath, iciclePaint);
        canvas.restoreToCount(saveCount);

        canvas.drawPath(rimStrokePath, rimStrokePaint);
        canvas.drawPath(sparklesPath, sparklePaint);
    }

    @Override
    public void setAlpha(int alpha) {
        masterAlpha = Math.max(0, Math.min(255, alpha));
        frostGlowPaint.setAlpha(masterAlpha);
        snowFillPaint.setAlpha(masterAlpha);
        snowShadowPaint.setAlpha(Math.round(masterAlpha * (82f / 255f)));
        iciclePaint.setAlpha(masterAlpha);
        rimStrokePaint.setAlpha(masterAlpha);
        sparklePaint.setAlpha(Math.round(masterAlpha * (216f / 255f)));
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        frostGlowPaint.setColorFilter(colorFilter);
        snowFillPaint.setColorFilter(colorFilter);
        iciclePaint.setColorFilter(colorFilter);
        rimStrokePaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
