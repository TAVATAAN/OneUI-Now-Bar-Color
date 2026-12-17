package io.github.tavataan.nowbarcolor;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;

/**
 * Hardware-accelerated Neon Border drawable shared 1:1 between the Xposed hook
 * and the companion app preview.
 *
 * <p>Primary engine (API 33+): AGSL {@link RuntimeShader} with rounded-box SDF,
 * exact arc-length perimeter parameterization for constant linear speed along
 * straights and corners, inward exponential bloom (never clipped harshly by
 * {@code clipToOutline}), and 2-5 color circular palette without dynamic array
 * indexing.</p>
 *
 * <p>Fallback engine: 100% HW-accelerated {@link PathMeasure} + 3-pass stroke
 * rendering (zero {@code BlurMaskFilter}, zero {@code setShadowLayer}, zero
 * {@code LAYER_TYPE_SOFTWARE}).</p>
 */
public final class NeonBorderDrawable extends Drawable {

    private static final String AGSL_NEON_SHADER = ""
            + "uniform float2 uResolution;\n"
            + "uniform float uRadius;\n"
            + "uniform float uPhase;\n"
            + "uniform float uMode;\n"
            + "uniform float uDirection;\n"
            + "uniform float uThickness;\n"
            + "uniform float uGlow;\n"
            + "uniform float uTail;\n"
            + "uniform float uSaturation;\n"
            + "uniform float uOpacity;\n"
            + "uniform float uColorCount;\n"
            + "uniform float4 uColor0;\n"
            + "uniform float4 uColor1;\n"
            + "uniform float4 uColor2;\n"
            + "uniform float4 uColor3;\n"
            + "uniform float4 uColor4;\n"
            + "\n"
            + "float4 colorAt(int idx) {\n"
            + "    if (idx <= 0) return uColor0;\n"
            + "    if (idx == 1) return uColor1;\n"
            + "    if (idx == 2) return uColor2;\n"
            + "    if (idx == 3) return uColor3;\n"
            + "    return uColor4;\n"
            + "}\n"
            + "\n"
            + "float3 samplePalette(float t) {\n"
            + "    float n = clamp(uColorCount, 2.0, 5.0);\n"
            + "    float x = fract(t) * n;\n"
            + "    int i0 = int(floor(x));\n"
            + "    int cnt = int(n + 0.5);\n"
            + "    int i1 = i0 + 1;\n"
            + "    if (i1 >= cnt) i1 = 0;\n"
            + "    float f = fract(x);\n"
            + "    f = f * f * (3.0 - 2.0 * f);\n"
            + "    return mix(colorAt(i0).rgb, colorAt(i1).rgb, f);\n"
            + "}\n"
            + "\n"
            + "float sdRoundedBox(float2 p, float2 halfSize, float r) {\n"
            + "    float2 q = abs(p) - (halfSize - float2(r));\n"
            + "    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;\n"
            + "}\n"
            + "\n"
            + "float perimeterT(float2 p, float2 halfSize, float r) {\n"
            + "    float straightW = max(0.0, uResolution.x - 2.0 * r);\n"
            + "    float straightH = max(0.0, uResolution.y - 2.0 * r);\n"
            + "    float arcLen = 1.5707963 * r;\n"
            + "    float perim = max(1.0, 2.0 * straightW + 2.0 * straightH + 4.0 * arcLen);\n"
            + "    float ix = max(0.0, halfSize.x - r);\n"
            + "    float iy = max(0.0, halfSize.y - r);\n"
            + "    float s = 0.0;\n"
            + "    if (p.x > ix && p.y < -iy) {\n"
            + "        float ang = atan(p.x - ix, -(p.y + iy));\n"
            + "        s = straightW + (ang / 1.5707963) * arcLen;\n"
            + "    } else if (p.x > ix && p.y > iy) {\n"
            + "        float ang = atan(p.y - iy, p.x - ix);\n"
            + "        s = straightW + arcLen + straightH + (ang / 1.5707963) * arcLen;\n"
            + "    } else if (p.x < -ix && p.y > iy) {\n"
            + "        float ang = atan(-(p.x + ix), p.y - iy);\n"
            + "        s = 2.0 * straightW + 2.0 * arcLen + straightH + (ang / 1.5707963) * arcLen;\n"
            + "    } else if (p.x < -ix && p.y < -iy) {\n"
            + "        float ang = atan(-(p.y + iy), -(p.x + ix));\n"
            + "        s = 2.0 * straightW + 3.0 * arcLen + 2.0 * straightH + (ang / 1.5707963) * arcLen;\n"
            + "    } else if (p.y <= 0.0 && abs(p.x) <= ix) {\n"
            + "        s = p.x + ix;\n"
            + "    } else if (p.x > 0.0 && abs(p.y) <= iy) {\n"
            + "        s = straightW + arcLen + (p.y + iy);\n"
            + "    } else if (p.y > 0.0 && abs(p.x) <= ix) {\n"
            + "        s = straightW + 2.0 * arcLen + straightH + (ix - p.x);\n"
            + "    } else {\n"
            + "        s = 2.0 * straightW + 3.0 * arcLen + straightH + (iy - p.y);\n"
            + "    }\n"
            + "    return fract(s / perim);\n"
            + "}\n"
            + "\n"
            + "half4 main(float2 fragCoord) {\n"
            + "    if (uOpacity <= 0.001) return half4(0.0);\n"
            + "    float2 halfSize = uResolution * 0.5;\n"
            + "    float r = clamp(uRadius, 0.0, min(halfSize.x, halfSize.y));\n"
            + "    float2 p = fragCoord - halfSize;\n"
            + "    float sdf = sdRoundedBox(p, halfSize, r);\n"
            + "    float maxBand = uThickness + 4.0 + uGlow * 28.0;\n"
            + "    if (sdf > 1.5 || sdf < -maxBand) {\n"
            + "        return half4(0.0);\n"
            + "    }\n"
            + "\n"
            + "    float t = perimeterT(p, halfSize, r);\n"
            + "    float coord = t;\n"
            + "    if (uDirection > 0.5 && uDirection < 1.5) {\n"
            + "        coord = fract(1.0 - t);\n"
            + "    } else if (uDirection >= 1.5) {\n"
            + "        coord = abs(fract(t + 0.5) - 0.5) * 2.0;\n"
            + "    }\n"
            + "\n"
            + "    float tail = clamp(uTail, 0.2, 1.0);\n"
            + "    float intensity = 1.0;\n"
            + "    float hotHead = 0.0;\n"
            + "    float3 rgb;\n"
            + "\n"
            + "    if (uMode < 0.5) {\n"
            + "        rgb = samplePalette(coord - uPhase);\n"
            + "        intensity = 1.0;\n"
            + "        hotHead = 0.28;\n"
            + "    } else if (uMode < 1.5) {\n"
            + "        float dist = fract(uPhase - coord);\n"
            + "        float span = tail * 0.85;\n"
            + "        intensity = clamp(1.0 - dist / max(0.05, span), 0.0, 1.0);\n"
            + "        intensity = pow(intensity, 1.85);\n"
            + "        hotHead = smoothstep(0.08, 0.0, dist);\n"
            + "        rgb = samplePalette(coord - uPhase * 0.35);\n"
            + "    } else if (uMode < 2.5) {\n"
            + "        float d1 = fract(uPhase - coord);\n"
            + "        float d2 = fract(uPhase + 0.5 - coord);\n"
            + "        float span = tail * 0.45;\n"
            + "        float i1 = pow(clamp(1.0 - d1 / max(0.04, span), 0.0, 1.0), 1.8);\n"
            + "        float i2 = pow(clamp(1.0 - d2 / max(0.04, span), 0.0, 1.0), 1.8);\n"
            + "        intensity = max(i1, i2);\n"
            + "        hotHead = max(smoothstep(0.06, 0.0, d1), smoothstep(0.06, 0.0, d2));\n"
            + "        rgb = samplePalette(coord - uPhase * 0.35);\n"
            + "    } else if (uMode < 3.5) {\n"
            + "        float w = 0.5 + 0.5 * cos((coord - uPhase) * 18.849556);\n"
            + "        float sharp = mix(2.6, 0.9, tail);\n"
            + "        intensity = pow(w, sharp);\n"
            + "        hotHead = smoothstep(0.82, 1.0, w) * 0.55;\n"
            + "        rgb = samplePalette(coord - uPhase * 0.5);\n"
            + "    } else {\n"
            + "        float pulse = 0.40 + 0.60 * (0.5 + 0.5 * sin(uPhase * 6.2831853));\n"
            + "        intensity = pulse;\n"
            + "        hotHead = 0.25 * pulse;\n"
            + "        rgb = samplePalette(coord - uPhase * 0.4);\n"
            + "    }\n"
            + "\n"
            + "    float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));\n"
            + "    rgb = clamp(mix(float3(luma), rgb, uSaturation), 0.0, 1.0);\n"
            + "\n"
            + "    float innerDist = max(0.0, -sdf);\n"
            + "    float outerEdge = smoothstep(0.75, -0.75, sdf);\n"
            + "    float coreMask = smoothstep(uThickness + 0.6, max(0.0, uThickness * 0.15), innerDist);\n"
            + "    float bloomFalloff = mix(0.65, 0.12, clamp(uGlow, 0.0, 1.0));\n"
            + "    float bloom = exp(-innerDist * bloomFalloff) * uGlow * 0.85;\n"
            + "\n"
            + "    float alpha = outerEdge * intensity * clamp(coreMask + bloom, 0.0, 1.0) * uOpacity;\n"
            + "    float coreWhiten = clamp(coreMask * (0.35 + 0.55 * hotHead), 0.0, 0.88);\n"
            + "    float3 finalRgb = mix(rgb, float3(1.0), coreWhiten);\n"
            + "    return half4(half3(finalRgb * alpha), half(alpha));\n"
            + "}\n";

    private static volatile boolean sShaderCompileFailed = false;
    private static volatile String sLastBackend = "uninit";
    private static volatile String sLastShaderError = "none";

    public static String getBackendDiagnosticsSummary() {
        return "backend=" + sLastBackend + " | shaderErr=" + sLastShaderError;
    }

    private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF shaderRect = new RectF();
    private RuntimeShader runtimeShader;

    // Fallback HW-accelerated Canvas + PathMeasure state (0 allocations in draw)
    private final Paint fallbackHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackBodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path fallbackPath = new Path();
    private final Path fallbackSegmentPath = new Path();
    private final PathMeasure fallbackMeasure = new PathMeasure();
    private final RectF fallbackRect = new RectF();
    private float fallbackPathLength = 0f;
    private int cachedW = -1;
    private int cachedH = -1;
    private float cachedRadius = -1f;
    private boolean fallbackGradientDirty = true;

    private float cornerRadiusPx = 100f;
    private float phase = 0f;
    private int mode = NeonBorderSpec.MODE_CONTINUOUS;
    private int direction = NeonBorderSpec.DIR_CW;
    private float thicknessPx = 7.5f;
    private float glowNorm = 0.65f;
    private float tailNorm = 1.0f;
    private float saturationNorm = 1.10f;
    private float visibility = 1.0f;
    private int alphaByte = 255;
    private final int[] palette = new int[NeonBorderSpec.MAX_COLORS];
    private int colorCount = 4;

    private final float[][] colorFloats = new float[NeonBorderSpec.MAX_COLORS][4];

    public NeonBorderDrawable() {
        int[] def = NeonBorderSpec.getPreset(0).colors;
        setColors(def);
        fallbackHaloPaint.setStyle(Paint.Style.STROKE);
        fallbackHaloPaint.setStrokeCap(Paint.Cap.ROUND);
        fallbackHaloPaint.setStrokeJoin(Paint.Join.ROUND);
        fallbackBodyPaint.setStyle(Paint.Style.STROKE);
        fallbackBodyPaint.setStrokeCap(Paint.Cap.ROUND);
        fallbackBodyPaint.setStrokeJoin(Paint.Join.ROUND);
        fallbackCorePaint.setStyle(Paint.Style.STROKE);
        fallbackCorePaint.setStrokeCap(Paint.Cap.ROUND);
        fallbackCorePaint.setStrokeJoin(Paint.Join.ROUND);
        initShaderIfSupported();
    }

    private void initShaderIfSupported() {
        if (Build.VERSION.SDK_INT < 33 || sShaderCompileFailed) {
            sLastBackend = "Canvas";
            return;
        }
        try {
            runtimeShader = new RuntimeShader(AGSL_NEON_SHADER);
            shaderPaint.setShader(runtimeShader);
            sLastBackend = "AGSL";
        } catch (Throwable t) {
            sShaderCompileFailed = true;
            runtimeShader = null;
            shaderPaint.setShader(null);
            sLastBackend = "Canvas";
            sLastShaderError = t.getClass().getSimpleName();
        }
    }

    public boolean isUsingAgslShader() {
        return runtimeShader != null;
    }

    public float getCornerRadiusPx() {
        return cornerRadiusPx;
    }

    public float getPhase() {
        return phase;
    }

    public void setCornerRadiusPx(float radiusPx) {
        float next = Math.max(0f, radiusPx);
        if (Math.abs(cornerRadiusPx - next) > 0.1f) {
            cornerRadiusPx = next;
            cachedRadius = -1f;
            invalidateSelf();
        }
    }

    public void setPhase(float phase01) {
        float wrapped = phase01 - (float) Math.floor(phase01);
        if (Math.abs(phase - wrapped) > 0.0005f) {
            phase = wrapped;
            invalidateSelf();
        }
    }

    public boolean setColors(int[] colors) {
        boolean changed = applyColorsInternal(NeonBorderSpec.sanitizePalette(colors));
        if (changed) {
            invalidateSelf();
        }
        return changed;
    }

    private boolean applyColorsInternal(int[] safe) {
        boolean changed = (colorCount != safe.length);
        colorCount = safe.length;
        for (int i = 0; i < NeonBorderSpec.MAX_COLORS; i++) {
            int c = safe[Math.min(i, safe.length - 1)];
            if (palette[i] != c) changed = true;
            palette[i] = c;
            colorFloats[i][0] = ((c >> 16) & 0xFF) / 255.0f;
            colorFloats[i][1] = ((c >> 8) & 0xFF) / 255.0f;
            colorFloats[i][2] = (c & 0xFF) / 255.0f;
            colorFloats[i][3] = 1.0f;
        }
        if (changed) {
            fallbackGradientDirty = true;
        }
        return changed;
    }

    public boolean configure(
            int mode, int direction, int[] colors,
            float thicknessPx, int glowPercent, int tailPercent, int saturationPercent, float visibility) {
        int nextMode = NeonBorderSpec.clampMode(mode);
        int nextDir = NeonBorderSpec.clampDirection(direction);
        float nextThickness = Math.max(1.5f, thicknessPx);
        float nextGlow = NeonBorderSpec.clampGlow(glowPercent) / 100.0f;
        float nextTail = NeonBorderSpec.clampTail(tailPercent) / 100.0f;
        float nextSat = NeonBorderSpec.clampSaturation(saturationPercent) / 100.0f;
        float nextVis = Math.max(0.0f, Math.min(1.0f, visibility));

        boolean scalarChanged = this.mode != nextMode
                || this.direction != nextDir
                || Math.abs(this.thicknessPx - nextThickness) > 0.01f
                || Math.abs(this.glowNorm - nextGlow) > 0.001f
                || Math.abs(this.tailNorm - nextTail) > 0.001f
                || Math.abs(this.saturationNorm - nextSat) > 0.001f
                || Math.abs(this.visibility - nextVis) > 0.001f;

        this.mode = nextMode;
        this.direction = nextDir;
        this.thicknessPx = nextThickness;
        this.glowNorm = nextGlow;
        this.tailNorm = nextTail;
        this.saturationNorm = nextSat;
        this.visibility = nextVis;

        boolean paletteChanged = applyColorsInternal(NeonBorderSpec.sanitizePalette(colors));
        if (scalarChanged || paletteChanged) {
            invalidateSelf();
            return true;
        }
        return false;
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        cachedW = -1;
        cachedH = -1;
        fallbackGradientDirty = true;
    }

    @Override
    public void draw(Canvas canvas) {
        float effectiveOpacity = visibility * (alphaByte / 255.0f);
        if (effectiveOpacity <= 0.005f) return;
        Rect b = getBounds();
        int w = b.width();
        int h = b.height();
        if (w <= 0 || h <= 0) return;

        float maxR = Math.min(w, h) * 0.5f;
        float clampedRadius = cornerRadiusPx > 0f ? Math.min(cornerRadiusPx, maxR) : maxR;

        if (Build.VERSION.SDK_INT >= 33 && runtimeShader != null) {
            drawAgsl(canvas, b, w, h, clampedRadius, effectiveOpacity);
        } else {
            drawFallbackPathMeasure(canvas, b, w, h, clampedRadius, effectiveOpacity);
        }
    }

    private void drawAgsl(Canvas canvas, Rect b, int w, int h, float r, float opacity) {
        RuntimeShader s = runtimeShader;
        s.setFloatUniform("uResolution", (float) w, (float) h);
        s.setFloatUniform("uRadius", r);
        s.setFloatUniform("uPhase", phase);
        s.setFloatUniform("uMode", (float) mode);
        s.setFloatUniform("uDirection", (float) direction);
        s.setFloatUniform("uThickness", thicknessPx);
        s.setFloatUniform("uGlow", glowNorm);
        s.setFloatUniform("uTail", tailNorm);
        s.setFloatUniform("uSaturation", saturationNorm);
        s.setFloatUniform("uOpacity", opacity);
        s.setFloatUniform("uColorCount", (float) colorCount);
        s.setFloatUniform("uColor0", colorFloats[0][0], colorFloats[0][1], colorFloats[0][2], colorFloats[0][3]);
        s.setFloatUniform("uColor1", colorFloats[1][0], colorFloats[1][1], colorFloats[1][2], colorFloats[1][3]);
        s.setFloatUniform("uColor2", colorFloats[2][0], colorFloats[2][1], colorFloats[2][2], colorFloats[2][3]);
        s.setFloatUniform("uColor3", colorFloats[3][0], colorFloats[3][1], colorFloats[3][2], colorFloats[3][3]);
        s.setFloatUniform("uColor4", colorFloats[4][0], colorFloats[4][1], colorFloats[4][2], colorFloats[4][3]);

        shaderRect.set(0f, 0f, w, h);
        if (b.left != 0 || b.top != 0) {
            int save = canvas.save();
            canvas.translate(b.left, b.top);
            canvas.drawRect(shaderRect, shaderPaint);
            canvas.restoreToCount(save);
        } else {
            canvas.drawRect(shaderRect, shaderPaint);
        }
    }

    private void drawFallbackPathMeasure(Canvas canvas, Rect b, int w, int h, float r, float opacity) {
        if (cachedW != w || cachedH != h || Math.abs(cachedRadius - r) > 0.1f) {
            cachedW = w;
            cachedH = h;
            cachedRadius = r;
            float inset = thicknessPx * 0.5f;
            fallbackRect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            float innerR = Math.max(0f, r - inset);
            fallbackPath.reset();
            fallbackPath.addRoundRect(fallbackRect, innerR, innerR, Path.Direction.CW);
            fallbackMeasure.setPath(fallbackPath, true);
            fallbackPathLength = fallbackMeasure.getLength();
            fallbackGradientDirty = true;
        }
        if (fallbackPathLength <= 0.5f) return;

        if (fallbackGradientDirty) {
            fallbackGradientDirty = false;
            int[] gradColors = new int[colorCount + 1];
            System.arraycopy(palette, 0, gradColors, 0, colorCount);
            gradColors[colorCount] = palette[0];
            LinearGradient lg = new LinearGradient(
                    b.left, b.top, b.right, b.bottom, gradColors, null, Shader.TileMode.MIRROR);
            fallbackHaloPaint.setShader(lg);
            fallbackBodyPaint.setShader(lg);
            fallbackCorePaint.setShader(null);
            fallbackCorePaint.setColor(0xFFFFFFFF);
        }

        int haloAlpha = Math.round(opacity * glowNorm * 95.0f);
        int bodyAlpha = Math.round(opacity * 235.0f);
        int coreAlpha = Math.round(opacity * 170.0f);
        if (mode == NeonBorderSpec.MODE_BREATHING) {
            float pulse = 0.40f + 0.60f * (0.5f + 0.5f * (float) Math.sin(phase * 6.2831853));
            haloAlpha = Math.round(haloAlpha * pulse);
            bodyAlpha = Math.round(bodyAlpha * pulse);
            coreAlpha = Math.round(coreAlpha * pulse);
        }

        fallbackHaloPaint.setStrokeWidth(thicknessPx * (1.8f + glowNorm * 1.4f));
        fallbackHaloPaint.setAlpha(haloAlpha);
        fallbackBodyPaint.setStrokeWidth(thicknessPx);
        fallbackBodyPaint.setAlpha(bodyAlpha);
        fallbackCorePaint.setStrokeWidth(Math.max(1.2f, thicknessPx * 0.35f));
        fallbackCorePaint.setAlpha(coreAlpha);

        if (mode == NeonBorderSpec.MODE_CONTINUOUS || mode == NeonBorderSpec.MODE_BREATHING) {
            if (haloAlpha > 0) canvas.drawPath(fallbackPath, fallbackHaloPaint);
            canvas.drawPath(fallbackPath, fallbackBodyPaint);
            canvas.drawPath(fallbackPath, fallbackCorePaint);
            return;
        }

        float p = (direction == NeonBorderSpec.DIR_CCW) ? (1.0f - phase) : phase;
        float segFrac = (mode == NeonBorderSpec.MODE_DUAL_COMET)
                ? (tailNorm * 0.42f)
                : (mode == NeonBorderSpec.MODE_MULTI_WAVE ? 0.18f : tailNorm * 0.80f);
        int count = (mode == NeonBorderSpec.MODE_DUAL_COMET) ? 2 : (mode == NeonBorderSpec.MODE_MULTI_WAVE ? 3 : 1);
        float step = 1.0f / count;
        float segLen = fallbackPathLength * segFrac;

        for (int i = 0; i < count; i++) {
            float endFrac = (p + i * step) % 1.0f;
            float endD = endFrac * fallbackPathLength;
            float startD = endD - segLen;
            fallbackSegmentPath.reset();
            if (startD >= 0f) {
                fallbackMeasure.getSegment(startD, endD, fallbackSegmentPath, true);
            } else {
                fallbackMeasure.getSegment(fallbackPathLength + startD, fallbackPathLength, fallbackSegmentPath, true);
                fallbackMeasure.getSegment(0f, endD, fallbackSegmentPath, true);
            }
            if (haloAlpha > 0) canvas.drawPath(fallbackSegmentPath, fallbackHaloPaint);
            canvas.drawPath(fallbackSegmentPath, fallbackBodyPaint);
            canvas.drawPath(fallbackSegmentPath, fallbackCorePaint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        if (alphaByte != clamped) {
            alphaByte = clamped;
            invalidateSelf();
        }
    }

    @Override
    public int getAlpha() {
        return alphaByte;
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        shaderPaint.setColorFilter(colorFilter);
        fallbackBodyPaint.setColorFilter(colorFilter);
        fallbackHaloPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
