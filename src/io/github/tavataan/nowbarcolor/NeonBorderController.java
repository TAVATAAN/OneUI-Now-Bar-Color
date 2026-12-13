package io.github.tavataan.nowbarcolor;

import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewOutlineProvider;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * Manages deduplicated {@link NeonBorderDrawable} overlay attachment, exact geometry &amp;
 * cornerRadius tracking, and 3-state visibility-driven {@link Choreographer} scheduling per View:
 *
 * <ul>
 *   <li>{@code DISABLED}: removed from overlay / invisible (disabled, expanded, AOD-hidden, detached).</li>
 *   <li>{@code STATIC}: attached &amp; drawn once at {@link #mFrozenPhase} with 0 Choreographer frames.</li>
 *   <li>{@code ANIMATING}: advancing smoothly from {@link #mFrozenPhase} without phase jumps.</li>
 * </ul>
 */
public final class NeonBorderController {

    public interface AnimationGate {
        boolean canAnimate(View surface);
    }

    public interface StateResolver {
        NeonStackVisibilityEvaluator.NeonRenderState resolveState(View surface);
    }

    private static final float BASE_CYCLES_PER_SEC = 0.35f;
    private static final long MAX_FRAME_DT_NS = 100_000_000L;
    private static final long EPOCH_MISMATCH_NS = 2_000_000_000L;
    private static final WeakHashMap<View, NeonBorderController> CONTROLLERS = new WeakHashMap<>();

    private final WeakReference<View> surfaceRef;
    private final NeonBorderDrawable drawable = new NeonBorderDrawable();
    private final Outline tmpOutline = new Outline();

    private boolean previewMode;
    private AnimationGate gate;
    private StateResolver stateResolver;
    private float explicitRadiusPx = -1f;
    private int boundsHeightOverridePx = -1;
    private boolean enabled;
    private float speed = 1.0f;
    private long minFrameIntervalNs = 32_000_000L;

    private NeonStackVisibilityEvaluator.NeonRenderState renderState =
            NeonStackVisibilityEvaluator.NeonRenderState.DISABLED;
    private float phase = 0f;
    private float mFrozenPhase = 0f;
    private long lastFrameNanos = 0L;
    private long lastDrawNanos = 0L;
    private boolean callbackScheduled = false;
    private boolean overlayAdded = false;
    private boolean listenersRegistered = false;
    private boolean disposed = false;

    private final View.OnLayoutChangeListener layoutListener = new View.OnLayoutChangeListener() {
        @Override
        public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                   int oldLeft, int oldTop, int oldRight, int oldBottom) {
            if (disposed) return;
            boolean geomChanged = syncGeometry(v);
            applyResolvedState(v, geomChanged);
        }
    };

    private final View.OnAttachStateChangeListener attachListener = new View.OnAttachStateChangeListener() {
        @Override
        public void onViewAttachedToWindow(View v) {
            if (disposed) return;
            boolean geomChanged = syncGeometry(v);
            applyResolvedState(v, geomChanged);
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            if (disposed) return;
            // Enter DISABLED on detach while stopping Choreographer immediately (keep mFrozenPhase if reattached).
            applyState(NeonStackVisibilityEvaluator.NeonRenderState.DISABLED, v, false);
        }
    };

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            callbackScheduled = false;
            if (disposed) {
                stopChoreographerLoop();
                return;
            }
            View s = surfaceRef.get();
            NeonStackVisibilityEvaluator.NeonRenderState desired = resolveDesiredState(s);
            if (desired != NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING) {
                applyState(desired, s, false);
                return;
            }

            long nowNs = frameTimeNanos > 0L ? frameTimeNanos : System.nanoTime();
            if (lastFrameNanos == 0L || nowNs < lastFrameNanos || (nowNs - lastFrameNanos) > EPOCH_MISMATCH_NS) {
                // First frame or external clock domain: establish base timestamp cleanly without phase jump.
                lastFrameNanos = nowNs;
                lastDrawNanos = nowNs - minFrameIntervalNs;
            }

            if (lastDrawNanos == 0L || (nowNs - lastDrawNanos) >= minFrameIntervalNs) {
                long dtNs = Math.min(MAX_FRAME_DT_NS, Math.max(0L, nowNs - lastFrameNanos));
                lastFrameNanos = nowNs;
                lastDrawNanos = nowNs;
                if (dtNs > 0L) {
                    phase = (phase + (dtNs / 1_000_000_000.0f) * speed * BASE_CYCLES_PER_SEC) % 1.0f;
                    mFrozenPhase = phase;
                    drawable.setPhase(phase);
                }
                if (s != null) {
                    s.invalidate();
                }
            }

            if (!disposed && renderState == NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING) {
                scheduleNextFrame();
            }
        }
    };

    private NeonBorderController(View surface) {
        this.surfaceRef = new WeakReference<>(surface);
    }

    public static NeonBorderController attachOrUpdate(
            View surface,
            boolean previewMode,
            float explicitRadiusPx,
            int boundsHeightOverridePx,
            int mode,
            int direction,
            int[] colors,
            float speed,
            float thicknessPx,
            int glowPercent,
            int tailPercent,
            int saturationPercent,
            int fps,
            float visibility,
            AnimationGate gate) {
        return attachOrUpdate(
                surface, previewMode, explicitRadiusPx, boundsHeightOverridePx,
                mode, direction, colors, speed, thicknessPx,
                glowPercent, tailPercent, saturationPercent, fps, visibility, gate, null);
    }

    public static NeonBorderController attachOrUpdateWithResolver(
            View surface,
            boolean previewMode,
            float explicitRadiusPx,
            int boundsHeightOverridePx,
            int mode,
            int direction,
            int[] colors,
            float speed,
            float thicknessPx,
            int glowPercent,
            int tailPercent,
            int saturationPercent,
            int fps,
            float visibility,
            StateResolver stateResolver) {
        return attachOrUpdate(
                surface, previewMode, explicitRadiusPx, boundsHeightOverridePx,
                mode, direction, colors, speed, thicknessPx,
                glowPercent, tailPercent, saturationPercent, fps, visibility, null, stateResolver);
    }

    private static NeonBorderController attachOrUpdate(
            View surface,
            boolean previewMode,
            float explicitRadiusPx,
            int boundsHeightOverridePx,
            int mode,
            int direction,
            int[] colors,
            float speed,
            float thicknessPx,
            int glowPercent,
            int tailPercent,
            int saturationPercent,
            int fps,
            float visibility,
            AnimationGate gate,
            StateResolver stateResolver) {
        if (surface == null) return null;
        NeonBorderController controller;
        synchronized (CONTROLLERS) {
            controller = CONTROLLERS.get(surface);
            if (controller == null || controller.disposed) {
                controller = new NeonBorderController(surface);
                CONTROLLERS.put(surface, controller);
            }
        }
        controller.update(
                previewMode, explicitRadiusPx, boundsHeightOverridePx,
                mode, direction, colors, speed, thicknessPx,
                glowPercent, tailPercent, saturationPercent, fps, visibility, gate, stateResolver);
        return controller;
    }

    public static void detach(View surface) {
        if (surface == null) return;
        NeonBorderController controller;
        synchronized (CONTROLLERS) {
            controller = CONTROLLERS.remove(surface);
        }
        if (controller != null) {
            controller.dispose();
        }
    }

    public static void pause(View surface) {
        if (surface == null) return;
        NeonBorderController controller;
        synchronized (CONTROLLERS) {
            controller = CONTROLLERS.get(surface);
        }
        if (controller != null) {
            controller.freezeToStaticIfAttached();
        }
    }

    public static void pauseAll() {
        ArrayList<NeonBorderController> list;
        synchronized (CONTROLLERS) {
            list = new ArrayList<>(CONTROLLERS.values());
        }
        for (NeonBorderController c : list) {
            if (c != null) c.freezeToStaticIfAttached();
        }
    }

    public static void syncAll() {
        ArrayList<NeonBorderController> list;
        synchronized (CONTROLLERS) {
            list = new ArrayList<>(CONTROLLERS.values());
        }
        for (NeonBorderController c : list) {
            if (c != null && !c.disposed) {
                c.syncPlayback();
            }
        }
    }

    /**
     * Directly pushes an externally evaluated {@link NeonStackVisibilityEvaluator.NeonRenderState}
     * (for batch stack refreshes so all children transition cleanly in one pass).
     */
    public static void syncSurfaceState(
            View surface, NeonStackVisibilityEvaluator.NeonRenderState state) {
        if (surface == null || state == null) return;
        NeonBorderController controller;
        synchronized (CONTROLLERS) {
            controller = CONTROLLERS.get(surface);
        }
        if (controller != null && !controller.disposed) {
            controller.applyState(state, surface, false);
        }
    }

    public static NeonBorderController getController(View surface) {
        if (surface == null) return null;
        synchronized (CONTROLLERS) {
            return CONTROLLERS.get(surface);
        }
    }

    public static int getActiveControllerCount() {
        synchronized (CONTROLLERS) {
            return CONTROLLERS.size();
        }
    }

    private void update(
            boolean previewMode,
            float explicitRadiusPx,
            int boundsHeightOverridePx,
            int mode,
            int direction,
            int[] colors,
            float speed,
            float thicknessPx,
            int glowPercent,
            int tailPercent,
            int saturationPercent,
            int fps,
            float visibility,
            AnimationGate gate,
            StateResolver stateResolver) {
        if (disposed) return;
        boolean radiusChanged = Math.abs(this.explicitRadiusPx - explicitRadiusPx) > 0.1f
                || this.boundsHeightOverridePx != boundsHeightOverridePx;
        this.previewMode = previewMode;
        this.explicitRadiusPx = explicitRadiusPx;
        this.boundsHeightOverridePx = boundsHeightOverridePx;
        this.gate = gate;
        this.stateResolver = stateResolver;
        this.speed = NeonBorderSpec.clampSpeed(speed);
        int normFps = NeonBorderSpec.normalizeFps(fps);
        this.minFrameIntervalNs = (normFps >= 60) ? 14_000_000L : (normFps >= 45 ? 21_000_000L : 32_000_000L);
        this.enabled = visibility > 0.005f;

        boolean drawableChanged = drawable.configure(
                mode, direction, colors, thicknessPx,
                glowPercent, tailPercent, saturationPercent, visibility);

        View surface = surfaceRef.get();
        if (surface == null) {
            dispose();
            return;
        }
        registerListenersIfNeeded(surface);
        boolean geomChanged = syncGeometry(surface);
        applyResolvedState(surface, drawableChanged || radiusChanged || geomChanged);
    }

    private void registerListenersIfNeeded(View surface) {
        if (!listenersRegistered && surface != null) {
            surface.addOnLayoutChangeListener(layoutListener);
            surface.addOnAttachStateChangeListener(attachListener);
            listenersRegistered = true;
        }
    }

    private boolean ensureAttached(View surface) {
        if (surface == null) return false;
        registerListenersIfNeeded(surface);
        boolean delegateToFg = !previewMode && CapsuleStyle.isForegroundGradientActive(surface);
        boolean changed = false;
        if (delegateToFg) {
            if (overlayAdded) {
                try {
                    surface.getOverlay().remove(drawable);
                } catch (Throwable ignored) {}
                overlayAdded = false;
                changed = true;
            }
            CapsuleStyle.setNeonOverlay(surface, drawable);
        } else {
            CapsuleStyle.setNeonOverlay(surface, null);
            if (!overlayAdded) {
                try {
                    surface.getOverlay().add(drawable);
                    overlayAdded = true;
                    changed = true;
                } catch (Throwable ignored) {}
            }
        }
        return changed;
    }

    private void detachDrawableVisuals(View surface) {
        if (surface != null) {
            if (!previewMode) {
                CapsuleStyle.setNeonOverlay(surface, null);
            }
            if (overlayAdded) {
                try {
                    surface.getOverlay().remove(drawable);
                } catch (Throwable ignored) {}
                overlayAdded = false;
            }
        }
    }

    private boolean syncGeometry(View surface) {
        if (surface == null) return false;
        int w = surface.getWidth();
        int h = boundsHeightOverridePx > 0
                ? Math.min(boundsHeightOverridePx, surface.getHeight() > 0 ? surface.getHeight() : boundsHeightOverridePx)
                : surface.getHeight();
        if (w <= 0 || h <= 0) return false;

        Rect b = drawable.getBounds();
        boolean boundsChanged = b.left != 0 || b.top != 0 || b.right != w || b.bottom != h;
        if (boundsChanged) {
            drawable.setBounds(0, 0, w, h);
        }
        float radius = resolveCornerRadiusPx(surface, w, h);
        boolean radiusChanged = Math.abs(drawable.getCornerRadiusPx() - radius) > 0.1f;
        if (radiusChanged) {
            drawable.setCornerRadiusPx(radius);
        }
        return boundsChanged || radiusChanged;
    }

    private float resolveCornerRadiusPx(View surface, int w, int h) {
        float maxR = Math.min(w, h) * 0.5f;
        if (explicitRadiusPx > 0f) {
            return Math.min(explicitRadiusPx, maxR);
        }
        try {
            ViewOutlineProvider provider = surface.getOutlineProvider();
            if (provider != null) {
                tmpOutline.setEmpty();
                provider.getOutline(surface, tmpOutline);
                float outlineR = tmpOutline.getRadius();
                if (outlineR > 0f) {
                    return Math.min(outlineR, maxR);
                }
            }
        } catch (Throwable ignored) {}
        try {
            Drawable bg = surface.getBackground();
            if (bg instanceof GradientDrawable && Build.VERSION.SDK_INT >= 24) {
                float gradR = ((GradientDrawable) bg).getCornerRadius();
                if (gradR > 0f) {
                    return Math.min(gradR, maxR);
                }
            }
        } catch (Throwable ignored) {}
        return maxR;
    }

    public NeonStackVisibilityEvaluator.NeonRenderState getRenderState() {
        return renderState;
    }

    public float getFrozenPhase() {
        return mFrozenPhase;
    }

    public boolean isCallbackScheduled() {
        return callbackScheduled;
    }

    public NeonBorderDrawable getDrawable() {
        return drawable;
    }

    public NeonStackVisibilityEvaluator.NeonRenderState resolveDesiredState(View s) {
        if (disposed || !enabled || s == null || !s.isAttachedToWindow()) {
            return NeonStackVisibilityEvaluator.NeonRenderState.DISABLED;
        }
        if (!previewMode && stateResolver != null) {
            NeonStackVisibilityEvaluator.NeonRenderState resolved = stateResolver.resolveState(s);
            return resolved != null ? resolved : NeonStackVisibilityEvaluator.NeonRenderState.STATIC;
        }
        int w = s.getWidth();
        int h = boundsHeightOverridePx > 0
                ? Math.min(boundsHeightOverridePx, s.getHeight() > 0 ? s.getHeight() : boundsHeightOverridePx)
                : s.getHeight();
        boolean viewVisible = s.isShown() && s.getWindowVisibility() == View.VISIBLE;
        if (previewMode) {
            return (viewVisible && s.getAlpha() > NeonStackVisibilityEvaluator.MIN_VISIBLE_ALPHA && w > 0 && h > 0)
                    ? NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING
                    : NeonStackVisibilityEvaluator.NeonRenderState.STATIC;
        }
        boolean gateOk = (gate == null) || gate.canAnimate(s);
        return (gateOk && viewVisible && s.getAlpha() > NeonStackVisibilityEvaluator.MIN_VISIBLE_ALPHA && w > 0 && h > 0)
                ? NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING
                : NeonStackVisibilityEvaluator.NeonRenderState.STATIC;
    }

    public boolean shouldAnimate() {
        return resolveDesiredState(surfaceRef.get()) == NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING;
    }

    public void syncPlayback() {
        if (disposed) return;
        View s = surfaceRef.get();
        if (s == null) {
            dispose();
            return;
        }
        applyResolvedState(s, false);
    }

    private void applyResolvedState(View surface, boolean forceRedraw) {
        NeonStackVisibilityEvaluator.NeonRenderState desired = resolveDesiredState(surface);
        applyState(desired, surface, forceRedraw);
    }

    private void applyState(
            NeonStackVisibilityEvaluator.NeonRenderState nextState, View s, boolean forceRedraw) {
        if (disposed) return;
        if (s == null) {
            stopChoreographerLoop();
            renderState = NeonStackVisibilityEvaluator.NeonRenderState.DISABLED;
            return;
        }
        if (nextState == null) {
            nextState = NeonStackVisibilityEvaluator.NeonRenderState.DISABLED;
        }

        NeonStackVisibilityEvaluator.NeonRenderState prevState = this.renderState;

        if (nextState == NeonStackVisibilityEvaluator.NeonRenderState.DISABLED || !enabled) {
            stopChoreographerLoop();
            mFrozenPhase = phase;
            boolean wasActive = (prevState != NeonStackVisibilityEvaluator.NeonRenderState.DISABLED)
                    || overlayAdded || drawable.isVisible() || drawable.getAlpha() > 0;
            drawable.setVisible(false, false);
            drawable.setAlpha(0);
            detachDrawableVisuals(s);
            renderState = NeonStackVisibilityEvaluator.NeonRenderState.DISABLED;
            if (wasActive) {
                s.invalidate();
            }
            return;
        }

        if (nextState == NeonStackVisibilityEvaluator.NeonRenderState.STATIC) {
            if (prevState == NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING) {
                mFrozenPhase = phase;
            }
            stopChoreographerLoop();
            boolean attachChanged = ensureAttached(s);
            boolean geomChanged = syncGeometry(s);
            phase = mFrozenPhase;
            boolean visChanged = !drawable.isVisible() || drawable.getAlpha() != 255;
            drawable.setPhase(mFrozenPhase);
            if (!drawable.isVisible()) {
                drawable.setVisible(true, false);
            }
            if (drawable.getAlpha() != 255) {
                drawable.setAlpha(255);
            }
            renderState = NeonStackVisibilityEvaluator.NeonRenderState.STATIC;
            // Draw exactly once upon entering STATIC or changing geometry/visuals; 0 redundant invalidations in steady STATIC.
            if (prevState != NeonStackVisibilityEvaluator.NeonRenderState.STATIC
                    || attachChanged || geomChanged || visChanged || forceRedraw) {
                s.invalidate();
            }
            return;
        }

        // ANIMATING state
        boolean attachChanged = ensureAttached(s);
        boolean geomChanged = syncGeometry(s);
        if (prevState != NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING) {
            phase = mFrozenPhase;
            drawable.setPhase(mFrozenPhase);
            long nowNs = System.nanoTime();
            lastFrameNanos = nowNs;
            lastDrawNanos = nowNs;
        }
        boolean visChanged = !drawable.isVisible() || drawable.getAlpha() != 255;
        if (!drawable.isVisible()) {
            drawable.setVisible(true, false);
        }
        if (drawable.getAlpha() != 255) {
            drawable.setAlpha(255);
        }
        renderState = NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING;
        if (prevState != NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING
                || attachChanged || geomChanged || visChanged || forceRedraw) {
            s.invalidate();
        }
        scheduleNextFrame();
    }

    private void freezeToStaticIfAttached() {
        if (disposed) return;
        View s = surfaceRef.get();
        if (!enabled || s == null || !s.isAttachedToWindow()) {
            applyState(NeonStackVisibilityEvaluator.NeonRenderState.DISABLED, s, false);
        } else {
            applyState(NeonStackVisibilityEvaluator.NeonRenderState.STATIC, s, false);
        }
    }

    private void scheduleNextFrame() {
        if (callbackScheduled || disposed) return;
        try {
            Choreographer.getInstance().postFrameCallback(frameCallback);
            callbackScheduled = true;
        } catch (Throwable ignored) {}
    }

    private void stopChoreographerLoop() {
        if (callbackScheduled) {
            try {
                Choreographer.getInstance().removeFrameCallback(frameCallback);
            } catch (Throwable ignored) {}
            callbackScheduled = false;
        }
        lastFrameNanos = 0L;
        lastDrawNanos = 0L;
    }

    public void stopLoop() {
        if (disposed) return;
        if (renderState == NeonStackVisibilityEvaluator.NeonRenderState.ANIMATING) {
            mFrozenPhase = phase;
        }
        stopChoreographerLoop();
        drawable.setVisible(false, false);
        drawable.setAlpha(0);
        renderState = NeonStackVisibilityEvaluator.NeonRenderState.DISABLED;
        View s = surfaceRef.get();
        if (s != null) {
            s.invalidate();
        }
    }

    public void dispose() {
        if (disposed) return;
        disposed = true;
        stopChoreographerLoop();
        drawable.setVisible(false, false);
        drawable.setAlpha(0);
        renderState = NeonStackVisibilityEvaluator.NeonRenderState.DISABLED;
        gate = null;
        stateResolver = null;
        View s = surfaceRef.get();
        surfaceRef.clear();
        if (s != null) {
            detachDrawableVisuals(s);
            if (listenersRegistered) {
                try {
                    s.removeOnLayoutChangeListener(layoutListener);
                } catch (Throwable ignored) {}
                try {
                    s.removeOnAttachStateChangeListener(attachListener);
                } catch (Throwable ignored) {}
                listenersRegistered = false;
            }
            s.invalidate();
        }
    }
}
