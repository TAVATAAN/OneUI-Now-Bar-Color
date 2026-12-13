package io.github.tavataan.nowbarcolor;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * Drawable wrapper around {@link LyricsBackgroundRenderer} attached to the
 * collapsed Media capsule surface via {@code View.getOverlay()}.
 */
public final class LyricsBackgroundDrawable extends Drawable {

    private final LyricsBackgroundRenderer renderer = new LyricsBackgroundRenderer();

    private float cornerRadiusPx = 100f;
    private float contentLeftPx = 0f;
    private float neonInsetPx = 0f;

    private LyricsSyncEngine.ChunkSnapshot snapshot = null;
    private int preset = LyricsBackgroundRenderer.PRESET_KINETIC_3D_TUNNEL;
    private int baseColor = Color.WHITE;
    private int accentColor = 0xFF00E5FF;
    private int bgOpacityPercent = LyricsBackgroundRenderer.DEFAULT_BG_OPACITY;
    private boolean animateTransitions = true;
    private float visibility = 0f;
    private int alphaByte = 255;

    public void setGeometry(float cornerRadiusPx, float contentLeftPx, float neonInsetPx) {
        this.cornerRadiusPx = Math.max(0f, cornerRadiusPx);
        this.contentLeftPx = Math.max(0f, contentLeftPx);
        this.neonInsetPx = Math.max(0f, neonInsetPx);
    }

    public void updateFrame(
            LyricsSyncEngine.ChunkSnapshot snapshot,
            int preset,
            int baseColor,
            int accentColor,
            int bgOpacityPercent,
            boolean animateTransitions,
            float visibility) {
        this.snapshot = snapshot;
        this.preset = LyricsBackgroundRenderer.clampPreset(preset);
        this.baseColor = baseColor;
        this.accentColor = accentColor;
        this.bgOpacityPercent = LyricsBackgroundRenderer.clampBgOpacity(bgOpacityPercent);
        this.animateTransitions = animateTransitions;
        this.visibility = Math.max(0f, Math.min(1f, visibility));
        invalidateSelf();
    }

    public void clearFrame() {
        this.snapshot = null;
        this.visibility = 0f;
        invalidateSelf();
    }

    @Override
    public void draw(Canvas canvas) {
        float vis = visibility * (alphaByte / 255.0f);
        if (snapshot == null || vis <= 0.005f) return;
        Rect b = getBounds();
        if (b.width() <= 0 || b.height() <= 0) return;
        renderer.draw(
                canvas,
                b,
                cornerRadiusPx,
                contentLeftPx,
                neonInsetPx,
                snapshot,
                preset,
                baseColor,
                accentColor,
                bgOpacityPercent,
                animateTransitions,
                vis);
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
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
