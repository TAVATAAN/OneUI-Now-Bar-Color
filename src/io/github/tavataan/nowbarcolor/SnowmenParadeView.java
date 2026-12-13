package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/**
 * Pure Java, procedural vector parade of 5 walking snowmen along the bottom screen edge
 * leaving a settled frost/snow trail that holds briefly and melts away every 10 seconds.
 */
public class SnowmenParadeView extends View {

    static final int SNOWMAN_COUNT = 5;
    static final long INITIAL_WAIT_MS = 4_000L;
    static final long CYCLE_WAIT_MS = 10_000L;
    static final long FROST_HOLD_MS = 1_500L;
    static final long FROST_FADE_MS = 2_500L;
    static final long MAX_DELTA_MS = 50L;

    static final float WALK_SPEED_DP_S = 36f;
    static final float SPACING_DP = 30f;

    static final int PHASE_WAITING = 0;
    static final int PHASE_WALKING = 1;
    static final int PHASE_HOLD = 2;
    static final int PHASE_FADE = 3;

    static final int[] SCARF_COLORS = new int[]{
            0xFFE53935, // Red
            0xFF29B6F6, // Cyan
            0xFF43A047, // Emerald
            0xFFFFCA28, // Gold
            0xFF2979FF  // Cobalt Blue
    };

    private static final float[] PHASE_OFFSETS = new float[]{0f, 1.25f, 2.45f, 0.70f, 1.95f};

    static final class ParadeState {
        int phase = PHASE_WAITING;
        float leaderXDp = -18f;
        float walkClockSec = 0f;
        float frostEndXDp = 0f;
        float frostAlpha = 0f;
        long stateTimerMs = 0L;
    }

    private final float density;
    private final ParadeState state = new ParadeState();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bodyStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean isDark;
    private final Paint darkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scarfPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint nosePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frostPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frostSparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path nosePath = new Path();
    private final Path scarfTailPath = new Path();
    private final Path frostPath = new Path();
    private final Path sparkleUnitPath = new Path();

    private int bottomInsetPx = 0;
    private float cachedFrostGroundY = -1f;
    private long lastFrameElapsedMs = 0L;
    private boolean attached = false;
    private boolean nextWaitScheduled = false;

    private final Runnable startParadeRunnable = new Runnable() {
        @Override
        public void run() {
            nextWaitScheduled = false;
            if (!isAnimationAllowed()) {
                return;
            }
            state.phase = PHASE_WALKING;
            state.leaderXDp = -16f;
            state.walkClockSec = 0f;
            state.frostEndXDp = 0f;
            state.frostAlpha = 1f;
            state.stateTimerMs = 0L;
            lastFrameElapsedMs = SystemClock.elapsedRealtime();
            postInvalidateOnAnimation();
        }
    };

    public SnowmenParadeView(Context context) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        this.isDark = OneUiThemePalette.of(context).isDark;

        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

        bodyPaint.setStyle(Paint.Style.FILL);
        bodyPaint.setColor(isDark ? 0xFFF6FAFF : 0xFFFFFFFF);

        bodyStrokePaint.setStyle(Paint.Style.STROKE);
        bodyStrokePaint.setColor(0x555A7896);
        bodyStrokePaint.setStrokeWidth(Math.max(1f, dp(1.0f)));

        shadePaint.setStyle(Paint.Style.FILL);
        shadePaint.setColor(0xFFCDE2FA);

        darkPaint.setStyle(Paint.Style.FILL);
        darkPaint.setColor(0xFF1E2430);

        scarfPaint.setStyle(Paint.Style.FILL);
        nosePaint.setStyle(Paint.Style.FILL);
        nosePaint.setColor(0xFFFF8A2B);

        hatPaint.setStyle(Paint.Style.FILL);
        frostPaint.setStyle(Paint.Style.FILL);
        frostSparklePaint.setStyle(Paint.Style.FILL);

        buildSparkleUnitPath(sparkleUnitPath);
    }

    private float dp(float v) {
        return v * (density > 0f ? density : 3f);
    }

    private static void buildSparkleUnitPath(Path out) {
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

    public void setBottomInsetPx(int insetBottomPx) {
        int clamped = Math.max(0, insetBottomPx);
        if (this.bottomInsetPx != clamped) {
            this.bottomInsetPx = clamped;
            cachedFrostGroundY = -1f;
            invalidate();
        }
    }

    /**
     * Advances parade state machine cleanly in dp/ms units (returns true if rest timer should start).
     */
    static boolean stepState(ParadeState st, long dtMs, float widthDp) {
        if (st == null || dtMs <= 0L || widthDp <= 1f) {
            return false;
        }
        float dtSec = dtMs / 1000f;
        switch (st.phase) {
            case PHASE_WALKING: {
                st.walkClockSec += dtSec;
                st.leaderXDp += WALK_SPEED_DP_S * dtSec;
                st.frostEndXDp = Math.min(widthDp, Math.max(0f, st.leaderXDp + 4f));
                st.frostAlpha = 1f;
                float lastSnowmanXDp = st.leaderXDp - (SNOWMAN_COUNT - 1) * SPACING_DP;
                if (lastSnowmanXDp > (widthDp + 24f)) {
                    st.phase = PHASE_HOLD;
                    st.stateTimerMs = 0L;
                    st.frostEndXDp = widthDp;
                }
                return false;
            }
            case PHASE_HOLD: {
                st.stateTimerMs += dtMs;
                st.frostAlpha = 1f;
                if (st.stateTimerMs >= FROST_HOLD_MS) {
                    st.phase = PHASE_FADE;
                    st.stateTimerMs = 0L;
                }
                return false;
            }
            case PHASE_FADE: {
                st.stateTimerMs += dtMs;
                float f = Math.max(0f, Math.min(1f, st.stateTimerMs / (float) FROST_FADE_MS));
                st.frostAlpha = 1f - f;
                if (st.stateTimerMs >= FROST_FADE_MS) {
                    st.phase = PHASE_WAITING;
                    st.frostAlpha = 0f;
                    st.frostEndXDp = 0f;
                    st.stateTimerMs = 0L;
                    return true;
                }
                return false;
            }
            default:
                return false;
        }
    }

    static float sampleFrostHeightDp(float xDp) {
        return 4.3f
                + 1.15f * (float) Math.sin(xDp * 0.14f + 0.3f)
                + 0.45f * (float) Math.cos(xDp * 0.31f);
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
                && WinterThemeManager.isSnowmenParadeActive(getContext())
                && getVisibility() == VISIBLE
                && getWindowVisibility() == VISIBLE;
    }

    private void pauseAnimations() {
        handler.removeCallbacks(startParadeRunnable);
        nextWaitScheduled = false;
        lastFrameElapsedMs = 0L;
    }

    private void resumeOrSchedule() {
        if (!isAnimationAllowed()) {
            pauseAnimations();
            return;
        }
        lastFrameElapsedMs = SystemClock.elapsedRealtime();
        if (state.phase != PHASE_WAITING) {
            postInvalidateOnAnimation();
        } else if (!nextWaitScheduled) {
            scheduleNextParade(INITIAL_WAIT_MS);
        }
    }

    private void scheduleNextParade(long waitMs) {
        handler.removeCallbacks(startParadeRunnable);
        nextWaitScheduled = true;
        handler.postDelayed(startParadeRunnable, waitMs);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        cachedFrostGroundY = -1f;
        float d = density > 0f ? density : 3f;
        float maxWidthDp = w / d;
        if (w > 0 && state.frostEndXDp > maxWidthDp) {
            state.frostEndXDp = maxWidthDp;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!WinterThemeManager.isSnowmenParadeActive(getContext())) {
            return;
        }
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        float d = density > 0f ? density : 3f;
        float widthDp = w / d;
        float groundY = Math.max(dp(28f), h - bottomInsetPx);

        long nowMs = SystemClock.elapsedRealtime();
        if (lastFrameElapsedMs <= 0L) {
            lastFrameElapsedMs = nowMs;
        }
        long dtMs = Math.max(0L, Math.min(MAX_DELTA_MS, nowMs - lastFrameElapsedMs));
        lastFrameElapsedMs = nowMs;

        boolean allowed = isAnimationAllowed();
        if (allowed && dtMs > 0L && state.phase != PHASE_WAITING) {
            boolean finishedCycle = stepState(state, dtMs, widthDp);
            if (finishedCycle) {
                scheduleNextParade(CYCLE_WAIT_MS);
            }
        }

        if (state.frostAlpha > 0.005f && state.frostEndXDp > 0.5f) {
            drawFrostTrail(canvas, groundY, state.frostEndXDp * d, d, state.frostAlpha);
        }

        if (state.phase == PHASE_WALKING) {
            for (int i = 0; i < SNOWMAN_COUNT; i++) {
                float sx = (state.leaderXDp - i * SPACING_DP) * d;
                if (sx < -dp(24f) || sx > w + dp(24f)) {
                    continue;
                }
                float walkPhase = state.walkClockSec * 7.2f + PHASE_OFFSETS[i];
                float wobbleDeg = (float) Math.sin(walkPhase) * 7.5f;
                float hopPx = Math.abs((float) Math.sin(walkPhase)) * dp(2.5f);
                drawSnowman(canvas, sx, groundY - dp(1.5f) - hopPx, wobbleDeg, i);
            }
        }

        if (allowed && state.phase != PHASE_WAITING) {
            postInvalidateOnAnimation();
        }
    }

    private void drawFrostTrail(Canvas canvas, float groundY, float endXPx, float d, float alpha) {
        float topBoundY = groundY - dp(6.2f);
        if (Math.abs(groundY - cachedFrostGroundY) > 0.5f) {
            cachedFrostGroundY = groundY;
            frostPaint.setShader(new LinearGradient(
                    0f, topBoundY, 0f, groundY,
                    isDark
                            ? new int[]{0xCCFFFFFF, 0x66CFE8FF}
                            : new int[]{0xBB7EB6E8, 0x55A8CBE8},
                    null,
                    Shader.TileMode.CLAMP));
        }
        int a255 = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        frostPaint.setAlpha(a255);

        frostPath.reset();
        frostPath.moveTo(0f, groundY);
        float stepPx = Math.max(4f, dp(5f));
        for (float x = 0f; x <= endXPx; x += stepPx) {
            float sampleX = Math.min(x, endXPx);
            float crest = dp(sampleFrostHeightDp(sampleX / d));
            // Taper leading right tip gently down to floor
            float tipDist = endXPx - sampleX;
            if (tipDist < dp(12f)) {
                crest *= Math.max(0.15f, tipDist / dp(12f));
            }
            frostPath.lineTo(sampleX, groundY - crest);
        }
        frostPath.lineTo(endXPx, groundY);
        frostPath.close();
        canvas.drawPath(frostPath, frostPaint);

        // Subtle ice sparkles along accumulated frost strip
        int sparkA = Math.max(0, Math.min(255, Math.round(alpha * 195f)));
        frostSparklePaint.setColor((sparkA << 24) | (isDark ? 0x00FFFFFF : 0x005A7896));
        float sparkStep = dp(42f);
        for (float sx = dp(18f); sx < endXPx - dp(10f); sx += sparkStep) {
            float sy = groundY - dp(sampleFrostHeightDp(sx / d) * 0.55f);
            float sr = dp(1.7f);
            canvas.save();
            canvas.translate(sx, sy);
            canvas.scale(sr, sr);
            canvas.drawPath(sparkleUnitPath, frostSparklePaint);
            canvas.restore();
        }
    }

    private void drawSnowman(Canvas canvas, float baseX, float baseY, float wobbleDeg, int index) {
        int scarfColor = SCARF_COLORS[index % SCARF_COLORS.length];
        float lowerR = dp(6.4f);
        float upperR = dp(4.5f);
        float lowerCy = -lowerR;
        float upperCy = -(lowerR * 1.72f + upperR * 0.85f);

        canvas.save();
        canvas.translate(baseX, baseY);
        canvas.rotate(wobbleDeg, 0f, 0f);

        // Lower body sphere with soft icy lower shade
        canvas.drawCircle(0f, lowerCy, lowerR, bodyPaint);
        canvas.save();
        canvas.clipRect(-lowerR, lowerCy + lowerR * 0.25f, lowerR, lowerCy + lowerR);
        canvas.drawCircle(0f, lowerCy, lowerR, shadePaint);
        canvas.restore();
        if (!isDark) {
            canvas.drawCircle(0f, lowerCy, lowerR, bodyStrokePaint);
        }

        // Upper head sphere
        canvas.drawCircle(0f, upperCy, upperR, bodyPaint);
        canvas.save();
        canvas.clipRect(-upperR, upperCy + upperR * 0.35f, upperR, upperCy + upperR);
        canvas.drawCircle(0f, upperCy, upperR, shadePaint);
        canvas.restore();
        if (!isDark) {
            canvas.drawCircle(0f, upperCy, upperR, bodyStrokePaint);
        }

        // Scarf around neck + trailing tail to left (-X)
        float neckY = upperCy + upperR * 0.82f;
        scarfPaint.setColor(scarfColor);
        canvas.drawRoundRect(
                -upperR * 0.95f, neckY - dp(1.1f),
                upperR * 0.95f, neckY + dp(1.3f),
                dp(1.1f), dp(1.1f), scarfPaint);
        scarfTailPath.reset();
        scarfTailPath.moveTo(-upperR * 0.45f, neckY + dp(0.6f));
        scarfTailPath.lineTo(-upperR * 1.35f, neckY + dp(3.4f));
        scarfTailPath.lineTo(-upperR * 0.95f, neckY + dp(4.3f));
        scarfTailPath.lineTo(-upperR * 0.10f, neckY + dp(1.2f));
        scarfTailPath.close();
        canvas.drawPath(scarfTailPath, scarfPaint);

        // Charcoal dot eyes facing slightly right
        float eyeY = upperCy - upperR * 0.18f;
        canvas.drawCircle(upperR * 0.16f, eyeY, dp(0.70f), darkPaint);
        canvas.drawCircle(upperR * 0.62f, eyeY, dp(0.70f), darkPaint);

        // Tiny carrot triangle nose pointing forward (+X)
        float noseY = upperCy + upperR * 0.08f;
        nosePath.reset();
        nosePath.moveTo(upperR * 0.42f, noseY - dp(0.75f));
        nosePath.lineTo(upperR * 1.35f, noseY + dp(0.15f));
        nosePath.lineTo(upperR * 0.42f, noseY + dp(0.85f));
        nosePath.close();
        canvas.drawPath(nosePath, nosePaint);

        // Hat: alternating crisp dark top hat (even) & red Santa beanie (odd)
        float hatBaseY = upperCy - upperR * 0.78f;
        if ((index & 1) == 0) {
            hatPaint.setColor(0xFF202530);
            canvas.drawRoundRect(
                    -upperR * 1.05f, hatBaseY - dp(1.2f),
                    upperR * 1.05f, hatBaseY + dp(0.6f),
                    dp(0.6f), dp(0.6f), hatPaint);
            canvas.drawRoundRect(
                    -upperR * 0.68f, hatBaseY - dp(5.2f),
                    upperR * 0.68f, hatBaseY - dp(0.8f),
                    dp(0.9f), dp(0.9f), hatPaint);
            scarfPaint.setColor(scarfColor);
            canvas.drawRect(
                    -upperR * 0.68f, hatBaseY - dp(2.1f),
                    upperR * 0.68f, hatBaseY - dp(1.1f), scarfPaint);
        } else {
            hatPaint.setColor(0xFFE53935);
            nosePath.reset();
            nosePath.moveTo(-upperR * 0.85f, hatBaseY);
            nosePath.quadTo(-upperR * 0.15f, hatBaseY - dp(6.0f), upperR * 0.90f, hatBaseY - dp(2.2f));
            nosePath.lineTo(upperR * 0.85f, hatBaseY);
            nosePath.close();
            canvas.drawPath(nosePath, hatPaint);
            canvas.drawRoundRect(
                    -upperR * 0.95f, hatBaseY - dp(1.3f),
                    upperR * 0.95f, hatBaseY + dp(0.5f),
                    dp(0.8f), dp(0.8f), bodyPaint);
            canvas.drawCircle(upperR * 0.95f, hatBaseY - dp(2.2f), dp(1.25f), bodyPaint);
        }

        canvas.restore();
    }
}
