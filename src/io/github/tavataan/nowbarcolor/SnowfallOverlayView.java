package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/**
 * Pure Java, bitmap-free Telegram-style snowfall overlay View.
 * Non-interactive, 60Hz/120Hz delta-time driven, 3-layer parallax, zero per-frame allocations.
 */
public class SnowfallOverlayView extends View {

    static final int DEFAULT_FLAKE_COUNT = 46;
    static final long MAX_DELTA_MS = 50L;

    static final class Flake {
        int layer;          // 0 = far, 1 = mid, 2 = near
        boolean crystal;    // true = minimalist 6-point vector crystal
        float xNorm;        // [0..1] base horizontal anchor
        float yNorm;        // [0..1] normalized vertical position
        float radiusDp;     // core radius in dp
        float speedDpPerS;  // vertical fall speed in dp/s
        float baseAlpha;    // [0..1] layer peak opacity
        float swayAmpDp;    // horizontal sinusoidal amplitude in dp
        float swayFreqRad;  // angular frequency (rad/s)
        float swayPhase;    // initial phase (rad)
        float rotDeg;       // current crystal rotation (deg)
        float rotSpeedDegS; // crystal rotation speed (deg/s)
    }

    private final float density;
    private final Flake[] flakes;
    private final Paint corePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint crystalPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path crystalUnitPath = new Path();

    private long lastFrameElapsedMs = 0L;
    private double totalTimeSec = 0d;
    private boolean attached = false;

    public SnowfallOverlayView(Context context) {
        this(context, DEFAULT_FLAKE_COUNT);
    }

    public SnowfallOverlayView(Context context, int flakeCount) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        this.flakes = createFlakes(Math.max(1, flakeCount), 20261225L);

        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

        corePaint.setStyle(Paint.Style.FILL);
        haloPaint.setStyle(Paint.Style.FILL);

        crystalPaint.setStyle(Paint.Style.STROKE);
        crystalPaint.setStrokeCap(Paint.Cap.ROUND);
        crystalPaint.setStrokeJoin(Paint.Join.ROUND);

        buildUnitCrystalPath(crystalUnitPath);
    }

    static void buildUnitCrystalPath(Path out) {
        out.reset();
        // Minimalist 6-arm star crystal within unit radius [-1..1]
        for (int i = 0; i < 3; i++) {
            double angle = Math.toRadians(i * 60.0);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            out.moveTo(-cos, -sin);
            out.lineTo(cos, sin);

            // Tiny side chevron prongs at 62% radius for delicate snowflake silhouette
            float px = cos * 0.62f;
            float py = sin * 0.62f;
            float nx = -sin * 0.24f;
            float ny = cos * 0.24f;
            float tipX = cos * 0.86f;
            float tipY = sin * 0.86f;

            out.moveTo(px + nx, py + ny);
            out.lineTo(tipX, tipY);
            out.lineTo(px - nx, py - ny);

            out.moveTo(-px + nx, -py + ny);
            out.lineTo(-tipX, -tipY);
            out.lineTo(-px - nx, -py - ny);
        }
    }

    static Flake[] createFlakes(int count, long seed) {
        Flake[] arr = new Flake[count];
        Random rnd = new Random(seed);
        for (int i = 0; i < count; i++) {
            Flake f = new Flake();
            float p = (float) i / Math.max(1, count);
            if (p < 0.45f) {
                // Far background layer: small, slow, faint
                f.layer = 0;
                f.crystal = false;
                f.radiusDp = 1.4f + rnd.nextFloat() * 0.6f;
                f.speedDpPerS = 18f + rnd.nextFloat() * 10f;
                f.baseAlpha = 0.25f + rnd.nextFloat() * 0.20f;
                f.swayAmpDp = 6f + rnd.nextFloat() * 6f;
                f.swayFreqRad = 0.7f + rnd.nextFloat() * 0.5f;
            } else if (p < 0.80f) {
                // Mid layer: medium size & opacity
                f.layer = 1;
                f.crystal = false;
                f.radiusDp = 2.1f + rnd.nextFloat() * 0.8f;
                f.speedDpPerS = 28f + rnd.nextFloat() * 14f;
                f.baseAlpha = 0.40f + rnd.nextFloat() * 0.20f;
                f.swayAmpDp = 9f + rnd.nextFloat() * 8f;
                f.swayFreqRad = 0.9f + rnd.nextFloat() * 0.6f;
            } else {
                // Foreground layer: crisp, slightly faster, ~35% minimalist crystals
                f.layer = 2;
                f.crystal = (rnd.nextFloat() < 0.36f);
                f.radiusDp = f.crystal
                        ? (2.9f + rnd.nextFloat() * 1.1f)
                        : (2.7f + rnd.nextFloat() * 1.1f);
                f.speedDpPerS = 42f + rnd.nextFloat() * 18f;
                f.baseAlpha = 0.55f + rnd.nextFloat() * 0.30f;
                f.swayAmpDp = 12f + rnd.nextFloat() * 10f;
                f.swayFreqRad = 1.0f + rnd.nextFloat() * 0.7f;
            }
            f.xNorm = rnd.nextFloat();
            f.yNorm = rnd.nextFloat();
            f.swayPhase = rnd.nextFloat() * (float) (Math.PI * 2.0);
            f.rotDeg = rnd.nextFloat() * 360f;
            f.rotSpeedDegS = (rnd.nextBoolean() ? 1f : -1f) * (16f + rnd.nextFloat() * 26f);
            arr[i] = f;
        }
        return arr;
    }

    static long clampDeltaMs(long rawDeltaMs) {
        if (rawDeltaMs <= 0L) return 0L;
        return Math.min(MAX_DELTA_MS, rawDeltaMs);
    }

    static float computeEdgeFadeAlpha(float yNorm) {
        if (yNorm <= 0f || yNorm >= 1f) return 0f;
        if (yNorm < 0.08f) {
            return yNorm / 0.08f;
        }
        if (yNorm > 0.88f) {
            return Math.max(0f, (1f - yNorm) / 0.12f);
        }
        return 1f;
    }

    static void stepFlakes(Flake[] flakes, float dtSec, float heightDp) {
        if (flakes == null || dtSec <= 0f || heightDp <= 1f) {
            return;
        }
        for (int i = 0; i < flakes.length; i++) {
            Flake f = flakes[i];
            f.yNorm += (f.speedDpPerS * dtSec) / heightDp;
            if (f.yNorm > 1.02f) {
                f.yNorm -= 1.04f;
                if (f.yNorm < -0.02f) {
                    f.yNorm = 0f;
                }
            }
            if (f.crystal) {
                f.rotDeg = (f.rotDeg + f.rotSpeedDegS * dtSec) % 360f;
            }
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        lastFrameElapsedMs = SystemClock.elapsedRealtime();
        scheduleNextFrameIfActive();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        lastFrameElapsedMs = 0L;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            lastFrameElapsedMs = SystemClock.elapsedRealtime();
            scheduleNextFrameIfActive();
        } else {
            lastFrameElapsedMs = 0L;
        }
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            lastFrameElapsedMs = SystemClock.elapsedRealtime();
            scheduleNextFrameIfActive();
        } else {
            lastFrameElapsedMs = 0L;
        }
    }

    private boolean isRunningAllowed() {
        return attached
                && WinterThemeManager.IS_WINTER_EFFECT_ENABLED
                && getVisibility() == VISIBLE
                && getWindowVisibility() == VISIBLE
                && WinterThemeManager.areSystemAnimationsEnabled(getContext());
    }

    private void scheduleNextFrameIfActive() {
        if (isRunningAllowed()) {
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!WinterThemeManager.IS_WINTER_EFFECT_ENABLED) {
            return;
        }
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        long nowMs = SystemClock.elapsedRealtime();
        if (lastFrameElapsedMs <= 0L) {
            lastFrameElapsedMs = nowMs;
        }
        long dtMs = clampDeltaMs(nowMs - lastFrameElapsedMs);
        lastFrameElapsedMs = nowMs;

        boolean animating = isRunningAllowed();
        if (animating && dtMs > 0L) {
            float dtSec = dtMs / 1000f;
            totalTimeSec += dtSec;
            float heightDp = Math.max(1f, h / (density > 0f ? density : 3f));
            stepFlakes(flakes, dtSec, heightDp);
        }

        float d = density > 0f ? density : 3f;
        for (int i = 0; i < flakes.length; i++) {
            Flake f = flakes[i];
            float edgeFade = computeEdgeFadeAlpha(f.yNorm);
            if (edgeFade <= 0.005f) {
                continue;
            }
            float alphaFactor = f.baseAlpha * edgeFade;
            float cx = f.xNorm * w
                    + (float) Math.sin(totalTimeSec * f.swayFreqRad + f.swayPhase) * (f.swayAmpDp * d);
            float cy = f.yNorm * h;
            float rPx = f.radiusDp * d;
            boolean dark = OneUiThemePalette.of(getContext()).isDark;
            int coreRgb = dark ? 0x00FFFFFF : (OneUiThemePalette.light().winterSnowColor & 0x00FFFFFF);
            int haloRgb = dark ? 0x00E6F4FF : (OneUiThemePalette.light().winterFrostFill & 0x00FFFFFF);

            if (f.crystal) {
                int cAlpha = Math.max(0, Math.min(255, Math.round(alphaFactor * (dark ? 255f : 210f))));
                int hAlpha = Math.max(0, Math.min(255, Math.round(alphaFactor * 60f)));
                haloPaint.setColor((hAlpha << 24) | haloRgb);
                canvas.drawCircle(cx, cy, rPx * 1.45f, haloPaint);

                crystalPaint.setColor((cAlpha << 24) | coreRgb);
                crystalPaint.setStrokeWidth(Math.max(1.1f, rPx * 0.24f));
                canvas.save();
                canvas.translate(cx, cy);
                canvas.rotate(f.rotDeg);
                canvas.scale(rPx, rPx);
                canvas.drawPath(crystalUnitPath, crystalPaint);
                canvas.restore();
            } else {
                int haloAlpha = Math.max(0, Math.min(255, Math.round(alphaFactor * 72f)));
                int coreAlpha = Math.max(0, Math.min(255, Math.round(alphaFactor * (dark ? 255f : 210f))));
                haloPaint.setColor((haloAlpha << 24) | haloRgb);
                canvas.drawCircle(cx, cy, rPx * 1.75f, haloPaint);
                corePaint.setColor((coreAlpha << 24) | coreRgb);
                canvas.drawCircle(cx, cy, rPx, corePaint);
            }
        }

        if (animating) {
            postInvalidateOnAnimation();
        }
    }
}
