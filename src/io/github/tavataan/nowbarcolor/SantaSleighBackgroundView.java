package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/**
 * Pure Java background View rendering Santa's articulated sleigh (loaded from modular
 * VectorDrawables converted from gemini-svg.svg) flying across random quadratic Bezier paths
 * strictly behind the scroll/island layers, complete with stardust trail.
 */
public class SantaSleighBackgroundView extends View {

    static final float SCENE_WIDTH = 760f;
    static final float SCENE_HEIGHT = 250f;
    static final long INITIAL_DELAY_MS = 3_000L;
    static final long MIN_INTERVAL_MS = 12_000L;
    static final long MAX_INTERVAL_MS = 22_000L;
    static final long MIN_DURATION_MS = 5_500L;
    static final long MAX_DURATION_MS = 8_500L;
    static final long STARDUST_LIFETIME_MS = 800L;
    static final long MAX_DELTA_MS = 50L;

    private static final int STARDUST_POOL_SIZE = 48;
    private static final float[] REINDEER_X = new float[]{30f, 175f, 320f};
    private static final float[] REINDEER_Y = new float[]{50f, 55f, 60f};
    private static final float[] REINDEER_PHASE_OFFSET_S = new float[]{0f, 0.25f, 0.50f};
    private static final int[] STARDUST_COLORS = new int[]{0x00FFFFFF, 0x00FFE9AD, 0x00C2EBFF};

    static final class FlightPlan {
        final float p0x;
        final float p0y;
        final float cx;
        final float cy;
        final float p1x;
        final float p1y;
        final long durationMs;
        final float scale;
        final float alpha;

        FlightPlan(
                float p0x, float p0y,
                float cx, float cy,
                float p1x, float p1y,
                long durationMs, float scale, float alpha) {
            this.p0x = p0x;
            this.p0y = p0y;
            this.cx = cx;
            this.cy = cy;
            this.p1x = p1x;
            this.p1y = p1y;
            this.durationMs = durationMs;
            this.scale = scale;
            this.alpha = alpha;
        }
    }

    static final class SleighTransform {
        final float angleDeg;
        final boolean flipY;

        SleighTransform(float angleDeg, boolean flipY) {
            this.angleDeg = angleDeg;
            this.flipY = flipY;
        }
    }

    private static final class Stardust {
        boolean active;
        float x;
        float y;
        float vx;
        float vy;
        float ageMs;
        float radiusPx;
        int colorRgb;
        boolean star;
    }

    private final float density;
    private final Random random = new Random();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Drawable sledDrawable;
    private final Drawable reinsDrawable;
    private final Drawable reindeerBodyDrawable;
    private final Drawable frontLegFarDrawable;
    private final Drawable frontLegNearDrawable;
    private final Drawable hindLegFarDrawable;
    private final Drawable hindLegNearDrawable;

    private final Paint dustPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path starUnitPath = new Path();
    private final Stardust[] dustPool = new Stardust[STARDUST_POOL_SIZE];
    private int dustCursor = 0;

    private final float[] bezierOut = new float[4];

    private FlightPlan activeFlight;
    private long flightElapsedMs = 0L;
    private long animClockMs = 0L;
    private long lastFrameElapsedMs = 0L;
    private long dustSpawnAccumMs = 0L;
    private boolean attached = false;
    private boolean waitingFlightScheduled = false;

    private final Runnable launchFlightRunnable = new Runnable() {
        @Override
        public void run() {
            waitingFlightScheduled = false;
            if (!isAnimationAllowed()) {
                return;
            }
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                scheduleNextFlight(800L);
                return;
            }
            float margin = dp(125f);
            activeFlight = generateFlightPlan(w, h, margin, random);
            flightElapsedMs = 0L;
            dustSpawnAccumMs = 0L;
            lastFrameElapsedMs = SystemClock.elapsedRealtime();
            postInvalidateOnAnimation();
        }
    };

    public SantaSleighBackgroundView(Context context) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;

        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

        sledDrawable = loadDrawable(context, "ic_santa_sleigh_sled", 760, 250);
        reinsDrawable = loadDrawable(context, "ic_santa_reins", 760, 250);
        reindeerBodyDrawable = loadDrawable(context, "ic_santa_reindeer_body", 180, 165);
        frontLegFarDrawable = loadDrawable(context, "ic_santa_reindeer_leg_front_far", 180, 165);
        frontLegNearDrawable = loadDrawable(context, "ic_santa_reindeer_leg_front_near", 180, 165);
        hindLegFarDrawable = loadDrawable(context, "ic_santa_reindeer_leg_hind_far", 180, 165);
        hindLegNearDrawable = loadDrawable(context, "ic_santa_reindeer_leg_hind_near", 180, 165);

        dustPaint.setStyle(Paint.Style.FILL);
        buildUnitStarPath(starUnitPath);
        for (int i = 0; i < STARDUST_POOL_SIZE; i++) {
            dustPool[i] = new Stardust();
        }
    }

    private float dp(float v) {
        return v * (density > 0f ? density : 3f);
    }

    private static Drawable loadDrawable(Context ctx, String name, int w, int h) {
        int resId = ctx.getResources().getIdentifier(name, "drawable", ctx.getPackageName());
        if (resId == 0) {
            resId = ctx.getResources().getIdentifier(
                    name, "drawable", ProcessRestartGuard.MODULE_PACKAGE);
        }
        if (resId == 0) {
            return null;
        }
        Drawable d = ctx.getResources().getDrawable(resId, ctx.getTheme());
        if (d == null) {
            return null;
        }
        Drawable m = d.mutate();
        OneUiThemePalette p = OneUiThemePalette.of(ctx);
        if (!p.isDark && p.winterSleighTint != 0) {
            m.setTint(p.winterSleighTint);
        }
        m.setBounds(0, 0, w, h);
        return m;
    }

    private static void buildUnitStarPath(Path out) {
        out.reset();
        out.moveTo(0f, -1f);
        out.lineTo(0.28f, -0.28f);
        out.lineTo(1f, 0f);
        out.lineTo(0.28f, 0.28f);
        out.lineTo(0f, 1f);
        out.lineTo(-0.28f, 0.28f);
        out.lineTo(-1f, 0f);
        out.lineTo(-0.28f, -0.28f);
        out.close();
    }

    static FlightPlan generateFlightPlan(int width, int height, float marginPx, Random rnd) {
        int entryEdge = rnd.nextInt(4); // 0=left, 1=top, 2=right, 3=bottom
        int exitEdge;
        if (rnd.nextFloat() < 0.72f) {
            exitEdge = (entryEdge + 2) % 4; // opposite edge
        } else {
            exitEdge = (entryEdge + (rnd.nextBoolean() ? 1 : 3)) % 4; // adjacent diagonal
        }

        float[] p0 = edgePoint(entryEdge, width, height, marginPx, rnd);
        float[] p1 = edgePoint(exitEdge, width, height, marginPx, rnd);

        float midX = (p0[0] + p1[0]) * 0.5f;
        float midY = (p0[1] + p1[1]) * 0.5f;
        float cx = midX + (rnd.nextFloat() - 0.5f) * width * 0.45f;
        float cy = midY + (rnd.nextFloat() - 0.5f) * height * 0.42f;
        // Bias curved trajectory across the visible sky / screen space cleanly
        cx = Math.max(width * 0.14f, Math.min(width * 0.86f, cx));
        cy = Math.max(height * 0.10f, Math.min(height * 0.78f, cy));

        long dur = MIN_DURATION_MS + Math.round(rnd.nextFloat() * (MAX_DURATION_MS - MIN_DURATION_MS));
        float scale = 0.75f + rnd.nextFloat() * 0.40f;
        float alpha = 0.45f + rnd.nextFloat() * 0.30f;
        return new FlightPlan(p0[0], p0[1], cx, cy, p1[0], p1[1], dur, scale, alpha);
    }

    private static float[] edgePoint(int edge, int width, int height, float marginPx, Random rnd) {
        switch (edge) {
            case 0: // left
                return new float[]{-marginPx, height * (0.12f + rnd.nextFloat() * 0.66f)};
            case 1: // top
                return new float[]{width * (0.14f + rnd.nextFloat() * 0.72f), -marginPx};
            case 2: // right
                return new float[]{width + marginPx, height * (0.12f + rnd.nextFloat() * 0.66f)};
            default: // bottom
                return new float[]{width * (0.14f + rnd.nextFloat() * 0.72f), height + marginPx};
        }
    }

    static void evaluateBezierPoint(FlightPlan p, float t, float[] outXYDxy) {
        float clampedT = Math.max(0f, Math.min(1f, t));
        float u = 1f - clampedT;
        outXYDxy[0] = u * u * p.p0x + 2f * u * clampedT * p.cx + clampedT * clampedT * p.p1x;
        outXYDxy[1] = u * u * p.p0y + 2f * u * clampedT * p.cy + clampedT * clampedT * p.p1y;
        outXYDxy[2] = 2f * u * (p.cx - p.p0x) + 2f * clampedT * (p.p1x - p.cx);
        outXYDxy[3] = 2f * u * (p.cy - p.p0y) + 2f * clampedT * (p.p1y - p.cy);
    }

    /**
     * Computes upright orientation along flight tangent (dx, dy) for canonical right-facing (+X) sleigh.
     */
    static SleighTransform computeSleighDrawTransform(float dx, float dy) {
        float angleDeg = (float) Math.toDegrees(Math.atan2(dy, dx));
        boolean flipY = (dx < 0f);
        return new SleighTransform(angleDeg, flipY);
    }

    static float smoothPingPong(float norm) {
        float t = norm - (float) Math.floor(norm);
        return 0.5f * (1f - (float) Math.cos(t * Math.PI * 2.0));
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
        resumeOrSchedule();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        pauseAnimations();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            resumeOrSchedule();
        } else {
            pauseAnimations();
        }
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            resumeOrSchedule();
        } else {
            pauseAnimations();
        }
    }

    private boolean isAnimationAllowed() {
        return attached
                && WinterThemeManager.isSantaSleighActive(getContext())
                && getVisibility() == VISIBLE
                && getWindowVisibility() == VISIBLE;
    }

    private void pauseAnimations() {
        handler.removeCallbacks(launchFlightRunnable);
        waitingFlightScheduled = false;
        lastFrameElapsedMs = 0L;
    }

    private void resumeOrSchedule() {
        if (!isAnimationAllowed()) {
            pauseAnimations();
            return;
        }
        lastFrameElapsedMs = SystemClock.elapsedRealtime();
        if (activeFlight != null || hasActiveDust()) {
            postInvalidateOnAnimation();
        } else if (!waitingFlightScheduled) {
            scheduleNextFlight(INITIAL_DELAY_MS);
        }
    }

    private void scheduleNextFlight(long delayMs) {
        handler.removeCallbacks(launchFlightRunnable);
        waitingFlightScheduled = true;
        handler.postDelayed(launchFlightRunnable, delayMs);
    }

    private boolean hasActiveDust() {
        for (int i = 0; i < STARDUST_POOL_SIZE; i++) {
            if (dustPool[i].active) return true;
        }
        return false;
    }

    private void spawnStardust(float tailX, float tailY, float dirX, float dirY) {
        Stardust p = dustPool[dustCursor];
        dustCursor = (dustCursor + 1) % STARDUST_POOL_SIZE;
        p.active = true;
        p.ageMs = 0f;
        float spread = dp(9f);
        p.x = tailX + (random.nextFloat() - 0.5f) * spread;
        p.y = tailY + (random.nextFloat() - 0.5f) * spread;
        float drift = dp(18f);
        p.vx = -dirX * drift * 0.45f + (random.nextFloat() - 0.5f) * drift;
        p.vy = -dirY * drift * 0.45f + (random.nextFloat() - 0.3f) * drift;
        p.radiusPx = dp(1.4f + random.nextFloat() * 1.9f);
        p.colorRgb = STARDUST_COLORS[random.nextInt(STARDUST_COLORS.length)];
        p.star = (random.nextFloat() < 0.42f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!WinterThemeManager.isSantaSleighActive(getContext())) {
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
        long dtMs = Math.max(0L, Math.min(MAX_DELTA_MS, nowMs - lastFrameElapsedMs));
        lastFrameElapsedMs = nowMs;

        boolean allowed = isAnimationAllowed();
        if (allowed && dtMs > 0L) {
            animClockMs += dtMs;
            stepDust(dtMs);
            if (activeFlight != null) {
                flightElapsedMs += dtMs;
                if (flightElapsedMs >= activeFlight.durationMs) {
                    activeFlight = null;
                    long nextWait = MIN_INTERVAL_MS
                            + Math.round(random.nextFloat() * (MAX_INTERVAL_MS - MIN_INTERVAL_MS));
                    scheduleNextFlight(nextWait);
                }
            }
        }

        drawDust(canvas);

        if (activeFlight != null) {
            float t = activeFlight.durationMs > 0L
                    ? Math.max(0f, Math.min(1f, flightElapsedMs / (float) activeFlight.durationMs))
                    : 1f;
            evaluateBezierPoint(activeFlight, t, bezierOut);
            float posX = bezierOut[0];
            float posY = bezierOut[1];
            float dx = bezierOut[2];
            float dy = bezierOut[3];

            SleighTransform xf = computeSleighDrawTransform(dx, dy);
            float uniformScale = (dp(168f) * activeFlight.scale) / SCENE_WIDTH;

            float mag = (float) Math.hypot(dx, dy);
            float ux = (mag > 0.001f) ? (dx / mag) : 1f;
            float uy = (mag > 0.001f) ? (dy / mag) : 0f;

            if (allowed && dtMs > 0L) {
                dustSpawnAccumMs += dtMs;
                if (dustSpawnAccumMs >= 32L) {
                    dustSpawnAccumMs = 0L;
                    float tailDist = SCENE_WIDTH * 0.36f * uniformScale;
                    spawnStardust(posX - ux * tailDist, posY - uy * tailDist, ux, uy);
                }
            }

            float fadeEnv = 1f;
            if (t < 0.06f) fadeEnv = t / 0.06f;
            else if (t > 0.94f) fadeEnv = (1f - t) / 0.06f;
            int alpha255 = Math.max(0, Math.min(255, Math.round(activeFlight.alpha * fadeEnv * 255f)));

            if (alpha255 > 0) {
                canvas.save();
                canvas.translate(posX, posY);
                canvas.rotate(xf.angleDeg);
                if (xf.flipY) {
                    canvas.scale(1f, -1f);
                }
                // Raw VectorDrawables natively face LEFT (-X); mirror around X to canonical right-facing (+X)
                canvas.scale(-uniformScale, uniformScale);
                canvas.translate(-SCENE_WIDTH * 0.5f, -SCENE_HEIGHT * 0.5f);
                drawArticulatedScene(canvas, animClockMs / 1000f, alpha255);
                canvas.restore();
            }
        }

        if (allowed && (activeFlight != null || hasActiveDust())) {
            postInvalidateOnAnimation();
        }
    }

    private void stepDust(long dtMs) {
        float dtSec = dtMs / 1000f;
        for (int i = 0; i < STARDUST_POOL_SIZE; i++) {
            Stardust p = dustPool[i];
            if (!p.active) continue;
            p.ageMs += dtMs;
            if (p.ageMs >= STARDUST_LIFETIME_MS) {
                p.active = false;
                continue;
            }
            p.x += p.vx * dtSec;
            p.y += p.vy * dtSec;
        }
    }

    private void drawDust(Canvas canvas) {
        float flightAlpha = (activeFlight != null) ? activeFlight.alpha : 0.65f;
        boolean dark = OneUiThemePalette.of(getContext()).isDark;
        int lightTintRgb = OneUiThemePalette.light().winterSleighTint & 0x00FFFFFF;
        for (int i = 0; i < STARDUST_POOL_SIZE; i++) {
            Stardust p = dustPool[i];
            if (!p.active) continue;
            float life = Math.max(0f, 1f - (p.ageMs / (float) STARDUST_LIFETIME_MS));
            int a = Math.max(0, Math.min(255, Math.round(life * life * flightAlpha * 210f)));
            if (a <= 1) continue;
            dustPaint.setColor((a << 24) | (dark ? p.colorRgb : lightTintRgb));
            if (p.star) {
                float r = p.radiusPx * (0.85f + 0.35f * life);
                canvas.save();
                canvas.translate(p.x, p.y);
                canvas.scale(r, r);
                canvas.drawPath(starUnitPath, dustPaint);
                canvas.restore();
            } else {
                canvas.drawCircle(p.x, p.y, p.radiusPx * (0.6f + 0.4f * life), dustPaint);
            }
        }
    }

    private void drawArticulatedScene(Canvas canvas, float animTimeSec, int alpha255) {
        float reinsBob = -3f * smoothPingPong((animTimeSec % 0.75f) / 0.75f);
        if (reinsDrawable != null) {
            reinsDrawable.setAlpha(alpha255);
            canvas.save();
            canvas.translate(0f, reinsBob);
            reinsDrawable.draw(canvas);
            canvas.restore();
        }

        if (frontLegFarDrawable != null) frontLegFarDrawable.setAlpha(alpha255);
        if (hindLegFarDrawable != null) hindLegFarDrawable.setAlpha(alpha255);
        if (reindeerBodyDrawable != null) reindeerBodyDrawable.setAlpha(alpha255);
        if (frontLegNearDrawable != null) frontLegNearDrawable.setAlpha(alpha255);
        if (hindLegNearDrawable != null) hindLegNearDrawable.setAlpha(alpha255);

        for (int i = 0; i < 3; i++) {
            float p = ((animTimeSec + REINDEER_PHASE_OFFSET_S[i]) % 0.75f) / 0.75f;
            float u = smoothPingPong(p);
            float bobY = -6f * u;
            float frontFarRot = 18f - 40f * u;
            float hindFarRot = -18f + 42f * u;
            float frontNearRot = -20f + 42f * u;
            float hindNearRot = 22f - 42f * u;

            canvas.save();
            canvas.translate(REINDEER_X[i], REINDEER_Y[i] + bobY);

            drawRotatedPart(canvas, frontLegFarDrawable, frontFarRot, 52f, 95f);
            drawRotatedPart(canvas, hindLegFarDrawable, hindFarRot, 114f, 96f);
            if (reindeerBodyDrawable != null) {
                reindeerBodyDrawable.draw(canvas);
            }
            drawRotatedPart(canvas, frontLegNearDrawable, frontNearRot, 56f, 96f);
            drawRotatedPart(canvas, hindLegNearDrawable, hindNearRot, 118f, 96f);

            canvas.restore();
        }

        float sleighBob = -4f * smoothPingPong((animTimeSec % 1.5f) / 1.5f);
        if (sledDrawable != null) {
            sledDrawable.setAlpha(alpha255);
            canvas.save();
            canvas.translate(0f, sleighBob);
            sledDrawable.draw(canvas);
            canvas.restore();
        }
    }

    private static void drawRotatedPart(Canvas canvas, Drawable part, float rotDeg, float px, float py) {
        if (part == null) return;
        canvas.save();
        canvas.rotate(rotDeg, px, py);
        part.draw(canvas);
        canvas.restore();
    }
}
