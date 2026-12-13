package io.github.tavataan.nowbarcolor;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Hardware-accelerated capsule image drawable using BitmapShader + drawRoundRect (never clipPath)
 * for static photos / frame_0, and AnimatedImageDrawable + clipPath/Matrix for live GIF/WebP.
 * Recomputes CENTER_CROP Matrix dynamically on bounds changes so Samsung expand/width animations
 * never stretch or deform the media. Draws live legibility scrim and dominant-tinted 1dp rim.
 */
final class CapsuleImageDrawable extends Drawable implements Drawable.Callback {
    private static final AtomicLong NEXT_OWNER_ID = new AtomicLong(1L);
    final long ownerId = NEXT_OWNER_ID.getAndIncrement();

    private boolean damaged = true;
    private boolean configuring;

    private Bitmap bitmap;
    private BitmapShader bitmapShader;
    private int bitmapW = -1;
    private int bitmapH = -1;
    private final Matrix shaderMatrix = new Matrix();

    private AnimatedImageDrawable animDrawable;
    private boolean animationActive;
    private boolean animPrebaked;
    private float cropZoom = 1.0f;
    private float cropPanX = 0.5f;
    private float cropPanY = 0.5f;
    private int animStyle = ConfigManager.IMG_STYLE_ORIGINAL;
    private int animDuotonePreset = ConfigManager.DUOTONE_MONET;
    private int animWallPrimary = 0xFF1E88E5;
    private int animWallAccent = 0xFF9D4EDD;
    private final Path pillPath = new Path();
    private final Paint vignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int cachedVigW = -1;
    private int cachedVigH = -1;

    private int fallbackDomColor = 0xFF1E88E5;
    private float corner = 100f;
    private int scrimPercent = ConfigManager.DEFAULT_IMAGE_SCRIM;
    private int scrimMode = ConfigManager.SCRIM_UNIFORM;
    private boolean drawBorder;
    private float strokeWidthPx = 3f;
    private float visibility = 1.0f;

    private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rectF = new RectF();
    private final RectF strokeRectF = new RectF();

    private int cachedW = -1;
    private int cachedH = -1;
    private int cachedScrimPercent = -1;
    private int cachedScrimMode = -1;
    private float cachedVis = -1.0f;
    private int cachedDomColor = 0;
    private boolean cachedBorder = false;

    private int alpha = 255;
    private ColorStateList tint;
    private ColorFilter filter;

    CapsuleImageDrawable() {
        borderPaint.setStyle(Paint.Style.STROKE);
    }

    boolean needsRepair() {
        return damaged;
    }

    private void changed() {
        if (!configuring) damaged = true;
    }

    void configure(
            Bitmap bmp, int domColor, float radius,
            int scrimPct, int scrimModeVal,
            boolean withBorder, float borderStrokePx, float vis) {
        detachAnimated();
        configureInternal(bmp, domColor, radius, scrimPct, scrimModeVal, withBorder, borderStrokePx, vis);
    }

    void configureAnimated(
            Bitmap frame0, AnimatedImageDrawable anim, int domColor, float radius,
            int scrimPct, int scrimModeVal,
            boolean withBorder, float borderStrokePx, float vis,
            float zoom, float panX, float panY,
            int style, int duotonePreset, int wallPrimary, int wallAccent,
            boolean animateNow, boolean prebaked) {
        animPrebaked = prebaked;
        float clampedZoom = prebaked ? 1.0f : ConfigManager.clampCropZoom(zoom);
        float clampedPanX = prebaked ? 0.5f : ConfigManager.clampCropPan(panX);
        float clampedPanY = prebaked ? 0.5f : ConfigManager.clampCropPan(panY);
        int normalizedStyle = prebaked
                ? ConfigManager.clampImageStyle(style)
                : ConfigManager.normalizeAnimatedStyle(style);
        int clampedDuotone = ConfigManager.clampDuotonePreset(duotonePreset);

        if (Build.VERSION.SDK_INT >= 28 && anim != animDrawable) {
            detachAnimated();
            animDrawable = anim;
            if (animDrawable != null) {
                animDrawable.setCallback(this);
                animDrawable.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
            }
        }
        cropZoom = clampedZoom;
        cropPanX = clampedPanX;
        cropPanY = clampedPanY;
        animStyle = normalizedStyle;
        animDuotonePreset = clampedDuotone;
        animWallPrimary = wallPrimary;
        animWallAccent = wallAccent;
        if (Build.VERSION.SDK_INT >= 28 && animDrawable != null) {
            boolean filterPrebaked = prebaked && CapsuleImageProcessor.requiresGifFilterBake(normalizedStyle);
            animDrawable.setColorFilter(filterPrebaked
                    ? null
                    : CapsuleImageProcessor.buildRealtimeStyleColorFilter(
                            normalizedStyle, clampedDuotone, wallPrimary, wallAccent));
        }
        configureInternal(frame0, domColor, radius, scrimPct, scrimModeVal, withBorder, borderStrokePx, vis);
        setAnimationActive(animateNow);
    }

    void setAnimationActive(boolean active) {
        boolean shouldRun = active && visibility > 0.005f;
        if (animationActive != shouldRun) {
            animationActive = shouldRun;
            invalidateSelf();
        }
        if (Build.VERSION.SDK_INT >= 28 && animDrawable != null) {
            if (shouldRun) {
                if (!animDrawable.isRunning()) {
                    animDrawable.start();
                }
            } else {
                if (animDrawable.isRunning()) {
                    animDrawable.stop();
                }
            }
        }
    }

    void stopAnimation() {
        setAnimationActive(false);
    }

    boolean hasAttachedAnimated() {
        return animDrawable != null;
    }

    void detachAnimated() {
        animationActive = false;
        if (Build.VERSION.SDK_INT >= 28 && animDrawable != null) {
            try {
                if (animDrawable.isRunning()) animDrawable.stop();
            } catch (Throwable ignored) {}
            try {
                animDrawable.setCallback(null);
            } catch (Throwable ignored) {}
            animDrawable = null;
        }
    }

    private void configureInternal(
            Bitmap bmp, int domColor, float radius,
            int scrimPct, int scrimModeVal,
            boolean withBorder, float borderStrokePx, float vis) {
        int clampedScrim = ConfigManager.clampImageScrimPercent(scrimPct);
        int clampedMode = ConfigManager.clampScrimMode(scrimModeVal);
        float clampedVis = Math.max(0.0f, Math.min(1.0f, vis));
        float resolvedStroke = borderStrokePx > 0f ? borderStrokePx : 3.0f;
        int opaqueDom = domColor | 0xFF000000;

        if (!damaged && bitmap == bmp && fallbackDomColor == opaqueDom
                && Math.abs(corner - radius) < 0.05f
                && scrimPercent == clampedScrim
                && scrimMode == clampedMode
                && drawBorder == withBorder
                && Math.abs(strokeWidthPx - resolvedStroke) < 0.05f
                && Math.abs(visibility - clampedVis) < 0.005f) {
            return;
        }

        configuring = true;
        try {
            setAlpha(255);
            setVisible(true, false);
            setTintList(null);
            clearColorFilter();

            boolean bmpChanged = (bitmap != bmp);
            bitmap = bmp;
            if (bmpChanged) {
                if (bmp != null && bmp.getWidth() > 0 && bmp.getHeight() > 0) {
                    bitmapShader = new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    imagePaint.setShader(bitmapShader);
                    bitmapW = bmp.getWidth();
                    bitmapH = bmp.getHeight();
                } else {
                    bitmapShader = null;
                    imagePaint.setShader(null);
                    bitmapW = -1;
                    bitmapH = -1;
                }
                cachedW = -1;
            }
            fallbackDomColor = opaqueDom;
            corner = radius;
            scrimPercent = clampedScrim;
            scrimMode = clampedMode;
            drawBorder = withBorder;
            strokeWidthPx = resolvedStroke;
            visibility = clampedVis;
            cachedW = -1;
            damaged = false;
            updateBoundsGeometry(getBounds());
            invalidateSelf();
        } finally {
            configuring = false;
        }
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        cachedW = -1;
        updateBoundsGeometry(bounds);
    }

    private void updateBoundsGeometry(Rect bounds) {
        if (bounds == null) return;
        int w = bounds.width();
        int h = bounds.height();
        if (w <= 0 || h <= 0) return;

        if (cachedW == w && cachedH == h
                && cachedScrimPercent == scrimPercent
                && cachedScrimMode == scrimMode
                && Math.abs(cachedVis - visibility) < 0.005f
                && cachedDomColor == fallbackDomColor
                && cachedBorder == drawBorder) {
            return;
        }
        cachedW = w;
        cachedH = h;
        cachedScrimPercent = scrimPercent;
        cachedScrimMode = scrimMode;
        cachedVis = visibility;
        cachedDomColor = fallbackDomColor;
        cachedBorder = drawBorder;

        if (bitmapShader != null && bitmapW > 0 && bitmapH > 0) {
            float scale = Math.max(w / (float) bitmapW, h / (float) bitmapH);
            float dx = bounds.left + (w - bitmapW * scale) * 0.5f;
            float dy = bounds.top + (h - bitmapH * scale) * 0.5f;
            shaderMatrix.setScale(scale, scale);
            shaderMatrix.postTranslate(dx, dy);
            bitmapShader.setLocalMatrix(shaderMatrix);
        } else {
            imagePaint.setShader(null);
        }

        if (scrimPercent > 0 && visibility > 0.005f) {
            if (scrimMode == ConfigManager.SCRIM_GRADIENT) {
                float baseA = (scrimPercent / 100.0f) * visibility;
                int aPhoto = clampByte(Math.round(Math.min(0.92f, baseA * 0.08f) * 255.0f));
                int aText = clampByte(Math.round(Math.min(0.92f, baseA * 0.85f) * 255.0f));
                int aRight = clampByte(Math.round(Math.min(0.92f, baseA * 1.20f) * 255.0f));
                scrimPaint.setAlpha(255);
                scrimPaint.setShader(new LinearGradient(
                        bounds.left, 0f, bounds.right, 0f,
                        new int[]{0x00000000, aPhoto << 24, aText << 24, aRight << 24},
                        new float[]{0.0f, 0.30f, 0.68f, 1.0f},
                        Shader.TileMode.CLAMP));
            } else {
                scrimPaint.setShader(null);
                int a = clampByte(Math.round((scrimPercent / 100.0f) * visibility * 255.0f));
                scrimPaint.setColor(a << 24);
            }
        } else {
            scrimPaint.setShader(null);
            scrimPaint.setColor(0);
        }

        if (drawBorder && strokeWidthPx > 0.0f && visibility > 0.005f) {
            borderPaint.setStrokeWidth(strokeWidthPx);
            borderPaint.setShader(OneUiBlurSpec.createTintedSpecularBorderShader(
                    bounds.left, bounds.top, bounds.right, bounds.bottom,
                    fallbackDomColor, visibility));
        }
    }

    private static int clampByte(int v) {
        return Math.max(0, Math.min(255, v));
    }

    @Override
    public void draw(Canvas canvas) {
        if (visibility <= 0.005f) return;
        Rect b = getBounds();
        int w = b.width();
        int h = b.height();
        if (w <= 0 || h <= 0) return;

        updateBoundsGeometry(b);
        rectF.set(b);
        float maxR = Math.min(w, h) * 0.5f;
        float r = corner > 0.0f ? Math.min(corner, maxR) : maxR;

        boolean drewLiveAnim = false;
        if (Build.VERSION.SDK_INT >= 28 && animationActive && animDrawable != null) {
            int aw = animDrawable.getIntrinsicWidth();
            int ah = animDrawable.getIntrinsicHeight();
            if (aw > 0 && ah > 0) {
                pillPath.reset();
                pillPath.addRoundRect(rectF, r, r, Path.Direction.CW);
                Matrix cropMat = CapsuleImageProcessor.computeCropMatrix(aw, ah, w, h, cropZoom, cropPanX, cropPanY);
                cropMat.postTranslate(b.left, b.top);
                int save = canvas.save();
                try {
                    canvas.clipPath(pillPath);
                    canvas.concat(cropMat);
                    animDrawable.setBounds(0, 0, aw, ah);
                    animDrawable.setAlpha(clampByte(Math.round(visibility * 255.0f)));
                    animDrawable.draw(canvas);
                    drewLiveAnim = true;
                } finally {
                    canvas.restoreToCount(save);
                }
                if (animStyle == ConfigManager.IMG_STYLE_VIGNETTE) {
                    if (cachedVigW != w || cachedVigH != h) {
                        cachedVigW = w;
                        cachedVigH = h;
                        float cx = b.left + w * 0.5f;
                        float cy = b.top + h * 0.5f;
                        RadialGradient grad = new RadialGradient(
                                cx, cy, Math.max(1f, w * 0.58f),
                                new int[]{0x00000000, 0x26000000, 0xB8000000},
                                new float[]{0.35f, 0.72f, 1.0f},
                                Shader.TileMode.CLAMP);
                        Matrix scaleY = new Matrix();
                        scaleY.setScale(1.0f, (h * 1.15f) / Math.max(1.0f, w), cx, cy);
                        grad.setLocalMatrix(scaleY);
                        vignettePaint.setShader(grad);
                    }
                    vignettePaint.setAlpha(clampByte(Math.round(visibility * 255.0f)));
                    canvas.drawRoundRect(rectF, r, r, vignettePaint);
                }
            }
        }

        if (!drewLiveAnim) {
            if (bitmapShader != null) {
                imagePaint.setShader(bitmapShader);
                imagePaint.setAlpha(clampByte(Math.round(visibility * 255.0f)));
            } else {
                imagePaint.setShader(null);
                imagePaint.setColor(ConfigManager.scaleAlpha(fallbackDomColor, visibility));
            }
            canvas.drawRoundRect(rectF, r, r, imagePaint);
        }

        if (scrimPercent > 0) {
            canvas.drawRoundRect(rectF, r, r, scrimPaint);
        }

        if (drawBorder && strokeWidthPx > 0.0f) {
            float half = strokeWidthPx * 0.5f;
            strokeRectF.set(b.left + half, b.top + half, b.right - half, b.bottom - half);
            float sr = Math.max(0.0f, r - half);
            canvas.drawRoundRect(strokeRectF, sr, sr, borderPaint);
        }
    }

    @Override public int getAlpha() {
        return alpha;
    }

    @Override public void setAlpha(int value) {
        int clamped = clampByte(value);
        if (alpha != clamped) changed();
        alpha = clamped;
        invalidateSelf();
    }

    @Override public void setTintList(ColorStateList value) {
        if (tint != value) changed();
        super.setTintList(value);
        tint = value;
    }

    @Override public void setTintMode(PorterDuff.Mode mode) { changed(); super.setTintMode(mode); }
    @Override public void setTintBlendMode(BlendMode mode) { changed(); super.setTintBlendMode(mode); }

    @Override public ColorFilter getColorFilter() {
        return filter;
    }

    @Override public void setColorFilter(ColorFilter value) {
        if (filter != value) changed();
        filter = value;
        imagePaint.setColorFilter(value);
        invalidateSelf();
    }

    @Override public boolean setVisible(boolean visible, boolean restart) {
        if (isVisible() != visible) changed();
        if (!visible) stopAnimation();
        return super.setVisible(visible, restart);
    }

    @Override
    public void invalidateDrawable(Drawable who) {
        invalidateSelf();
        Drawable.Callback cb = getCallback();
        if (cb != null) cb.invalidateDrawable(this);
    }

    @Override
    public void scheduleDrawable(Drawable who, Runnable what, long when) {
        Drawable.Callback cb = getCallback();
        if (cb != null) cb.scheduleDrawable(this, what, when);
    }

    @Override
    public void unscheduleDrawable(Drawable who, Runnable what) {
        Drawable.Callback cb = getCallback();
        if (cb != null) cb.unscheduleDrawable(this, what);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
