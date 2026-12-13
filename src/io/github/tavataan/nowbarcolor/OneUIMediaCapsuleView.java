package io.github.tavataan.nowbarcolor;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.CornerPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.io.InputStream;

/**
 * Illustrative Now Bar preview; actual lockscreen blur uses Samsung's compositor.
 *
 * Visual Specifications:
 * - Proportions: 84dp height with 42dp corner radius (perfect 50% pill shape)
 * - Stacked Depth: Characteristic One UI 7 double-bevel secondary curved shadow contour at bottom (+3dp)
 * - Album Art: 56dp x 56dp circular crop of HN.jpg with 14dp left margin and 14dp vertical margins
 * - Song Title: "Greenpath • TAVATAAN" in 13.5sp semi-bold white, centered above controls
 * - Playback Controls: Solid vector Skip Previous, Pause (parallel rounded pills), Skip Next with 42dp spacing
 * - Acoustic Music Waves: 3-layer fluid undulating audio wave at the bottom base with harmonic luminous glow
 * - Dynamic Live Color: Updates background, borders, and wave harmonics in real-time as colors change
 */
public class OneUIMediaCapsuleView extends View {

    // Geometry constants (dp)
    private static final float CAPSULE_HEIGHT_DP = 84f;
    private static final float CAPSULE_RADIUS_DP = 42f;
    private static final float ALBUM_ART_SIZE_DP = 56f;
    private static final float ALBUM_ART_LEFT_MARGIN_DP = 14f;
    private static final float BEVEL_OFFSET_DP = 3f;
    private static final float CONTROLS_SPACING_DP = 42f;

    // Samsung One UI AODService (jm4 / im4 / c69 / d69 / e69) Wave Specifications:
    // Vibrant Green Wave Palette and Tuning (NOWBAR_LARGE)
    private static final int NUM_WAVE_LAYERS = 5;

    // Vibrant Green Palette with luminous crest overlay
    private static final int[] WAVE_COLORS = new int[]{
            0xFF00E676, // Layer 0: Vibrant spring green (base)
            0xFFFFFFFF, // Layer 1: Luminous overlay white (highlight crest)
            0xFFB9F6CA, // Layer 2: Soft mint pastel
            0xFF00C853, // Layer 3: Vivid emerald green
            0xFF1B5E20  // Layer 4: Deep forest pine green
    };

    // Opacities: hm8.a(90) = 229, hm8.a(100) = 255
    private static final int[] WAVE_ALPHAS = new int[]{
            229, // Layer 0: 90%
            255, // Layer 1: 100%
            229, // Layer 2: 90%
            229, // Layer 3: 90%
            229  // Layer 4: 90%
    };

    // PorterDuff Blend Modes from c69.PURPLE
    private static final PorterDuff.Mode[] WAVE_BLEND_MODES = new PorterDuff.Mode[]{
            PorterDuff.Mode.SCREEN,
            PorterDuff.Mode.OVERLAY,
            PorterDuff.Mode.SCREEN,
            PorterDuff.Mode.SCREEN,
            PorterDuff.Mode.SCREEN
    };

    // Harmonic Tuning from e69.a[b69.NOWBAR_LARGE] & d69:
    private static final float[] WAVE_AMP_SCALES = new float[]{
            1.0f, 0.85f, 0.70f, 0.55f, 0.40f
    };

    private static final float[] WAVE_FREQ_MULTS = new float[]{
            0.35f, 0.45f, 0.65f, 0.85f, 1.0f
    };

    private static final float[] WAVE_PHASE_OFFSETS = new float[]{
            0.0f, 1.26f, 2.51f, 3.77f, 5.03f
    };

    private static final float[] WAVE_SPEED_MULTS = new float[]{
            0.50f, 0.48f, 0.46f, 0.42f, 0.40f
    };

    private static final float BASE_CYCLES = 3.0f; // jm4.f = 3
    private static final float ANGULAR_VELOCITY = -9.0f; // jm4.g = -9.0 rad/sec

    // Paints
    private final Paint mNotePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGlassSheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBevelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mAlbumPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mAlbumBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mControlsPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // 5-Layer Wave Paints & Paths
    private final Paint[] mWavePaints = new Paint[NUM_WAVE_LAYERS];
    private final Path[] mWavePaths = new Path[NUM_WAVE_LAYERS];

    // Geometry Rects & Paths (reused to guarantee 0 allocations on draw)
    private final RectF mCapsuleRect = new RectF();
    private final RectF mBevelRect = new RectF();
    private final RectF mStrokeRect = new RectF();
    private final RectF mWaveLayerRect = new RectF();
    private final Path mClipPath = new Path();

    // Icon Vector Paths
    private final Path mPrevTrianglePath = new Path();
    private final Path mNextTrianglePath = new Path();
    private final RectF mPrevBarRect = new RectF();
    private final RectF mNextBarRect = new RectF();
    private final RectF mPauseBar1Rect = new RectF();
    private final RectF mPauseBar2Rect = new RectF();

    // Album art bitmap & shader
    private Bitmap mAlbumBitmap;
    private BitmapShader mAlbumShader;
    private final Matrix mAlbumMatrix = new Matrix();

    // Capsule appearance state
    private int mCapsuleColor = 0xFF1E88E5;
    private int mStrokeColor = 0x26FFFFFF;
    private boolean mIsBlur = false;
    private int mBlurRadiusPx = OneUiBlurSpec.radiusPxFromPercent(OneUiBlurSpec.DEFAULT_BLUR_INTENSITY);
    private float mGlassSheenHeight = -1f;
    private float mSpecularStrokeWidthCached = -1f;

    // Wave animation state (Samsung nanoTime physics)
    private long mWaveStartTime = 0;
    private ValueAnimator mWaveAnimator;
    private boolean mIsAnimating = false;
    private NeonBorderController mNeonController;
    private boolean mNeonEnabled = false;
    private float mNeonInsetPx = 0f;
    private final LyricsBackgroundRenderer mLyricsRenderer = new LyricsBackgroundRenderer();
    private final android.graphics.Rect mLyricsBounds = new android.graphics.Rect();
    private boolean mLyricsPreviewEnabled = false;
    private int mLyricsPreviewPreset = LyricsBackgroundRenderer.PRESET_KINETIC_3D_TUNNEL;
    private int mLyricsBgOpacity = LyricsBackgroundRenderer.DEFAULT_BG_OPACITY;
    private boolean mLyricsPreviewAnimate = true;
    private boolean mLyricsShowTitleOnInstrumental = true;
    private int mLyricsAccentColor = 0xFF00E5FF;
    private long mLyricsPreviewStartMs = 0L;
    private boolean mHideTitle = false;
    private boolean mHideControls = false;
    private static final long[] SAMPLE_TIMESTAMPS = new long[]{0L, 2600L, 5200L, 7800L};
    private static final String[] SAMPLE_LYRICS = new String[]{
            "Soft winds blow through emerald leaves",
            "Echoes fade into the midnight glow",
            "Dancing shadows on the silver glass",
            "Hold the rhythm till the morning comes"
    };
    private static final long SAMPLE_LOOP_MS = 14800L; // includes 11.8s..14.8s instrumental outro gap

    // Cached density values
    private float mDensity;
    private float mCapsuleHeight;
    private float mCapsuleRadius;
    private float mAlbumSize;
    private float mAlbumLeftMargin;
    private float mBevelOffset;
    private float mControlsSpacing;

    public OneUIMediaCapsuleView(Context context) {
        super(context);
        init(context);
    }

    public OneUIMediaCapsuleView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public OneUIMediaCapsuleView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        mDensity = context.getResources().getDisplayMetrics().density;
        mCapsuleHeight = dp(CAPSULE_HEIGHT_DP);
        mCapsuleRadius = dp(CAPSULE_RADIUS_DP);
        mAlbumSize = dp(ALBUM_ART_SIZE_DP);
        mAlbumLeftMargin = dp(ALBUM_ART_LEFT_MARGIN_DP);
        mBevelOffset = dp(BEVEL_OFFSET_DP);
        mControlsSpacing = dp(CONTROLS_SPACING_DP);

        // Paints configuration
        mStrokePaint.setStyle(Paint.Style.STROKE);
        mStrokePaint.setStrokeWidth(dp(1f));

        mBevelPaint.setStyle(Paint.Style.FILL);
        mBevelPaint.setColor(0x28000000);

        mAlbumBorderPaint.setStyle(Paint.Style.STROKE);
        mAlbumBorderPaint.setStrokeWidth(dp(1f));
        mAlbumBorderPaint.setColor(0x33FFFFFF);

        mTextPaint.setColor(0xFFFFFFFF);
        mTextPaint.setTextSize(sp(13.5f));
        mTextPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        mTextPaint.setTextAlign(Paint.Align.CENTER);

        mControlsPaint.setStyle(Paint.Style.FILL);
        mControlsPaint.setColor(0xFFFFFFFF);
        mControlsPaint.setPathEffect(new CornerPathEffect(dp(1.2f)));

        // Initialize 5 static purple wave layers strictly per Samsung AODService
        for (int i = 0; i < NUM_WAVE_LAYERS; i++) {
            Paint waveP = new Paint(Paint.ANTI_ALIAS_FLAG);
            waveP.setStyle(Paint.Style.FILL);
            waveP.setColor((WAVE_ALPHAS[i] << 24) | (WAVE_COLORS[i] & 0x00FFFFFF));
            if (WAVE_BLEND_MODES[i] != null) {
                waveP.setXfermode(new PorterDuffXfermode(WAVE_BLEND_MODES[i]));
            }
            mWavePaints[i] = waveP;
            mWavePaths[i] = new Path();
        }

        loadAlbumArt(context);
        updateColors();
    }

    private void loadAlbumArt(Context context) {
        try {
            // 1. Try loading optimized WebP from assets
            InputStream is = context.getAssets().open("album_preview_hn.webp");
            mAlbumBitmap = BitmapFactory.decodeStream(is);
            is.close();
        } catch (Throwable ignored) {
            try {
                // 2. Try loading PNG from assets
                InputStream is = context.getAssets().open("album_preview_hn.png");
                mAlbumBitmap = BitmapFactory.decodeStream(is);
                is.close();
            } catch (Throwable ignored2) {
                try {
                    // 3. Fallback to /storage/emulated/0/Download/HN.jpg with inSampleSize
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = 16;
                    mAlbumBitmap = BitmapFactory.decodeFile("/storage/emulated/0/Download/HN.jpg", opts);
                } catch (Throwable ignored3) {
                    mAlbumBitmap = null;
                }
            }
        }

        if (mAlbumBitmap != null) {
            mAlbumShader = new BitmapShader(mAlbumBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            mAlbumPaint.setShader(mAlbumShader);
        }
    }

    /**
     * Updates the capsule color, stroke, and acoustic wave harmonics dynamically.
     */
    public void setCapsuleColor(int color, boolean isBlur, int strokeColor) {
        setCapsuleColor(color, isBlur,
                isBlur ? OneUiBlurSpec.radiusPxFromPercent(OneUiBlurSpec.DEFAULT_BLUR_INTENSITY) : 0,
                strokeColor);
    }

    public void setCapsuleColor(int color, boolean isBlur, int blurRadiusPx, int strokeColor) {
        mCapsuleColor = color;
        mIsBlur = isBlur;
        mBlurRadiusPx = isBlur
                ? Math.max(OneUiBlurSpec.MIN_RADIUS_PX, Math.min(OneUiBlurSpec.MAX_RADIUS_PX, blurRadiusPx))
                : 0;
        mStrokeColor = strokeColor;
        mIsGradient = false;
        mIsImage = false;
        stopAndDetachCapsuleAnim();
        mCapsuleImage = null;
        mCapsuleImageShader = null;
        updateColors();
        invalidate();
    }

    /**
     * Two-stop linear gradient: horizontal (left to right) or vertical (top to bottom).
     */
    public void setCapsuleGradient(int startArgb, int endArgb, boolean isBlur, int strokeColor) {
        setCapsuleGradient(startArgb, endArgb, false, isBlur,
                isBlur ? OneUiBlurSpec.radiusPxFromPercent(OneUiBlurSpec.DEFAULT_BLUR_INTENSITY) : 0,
                strokeColor);
    }

    public void setCapsuleGradient(int startArgb, int endArgb, boolean isBlur, int blurRadiusPx, int strokeColor) {
        setCapsuleGradient(startArgb, endArgb, false, isBlur, blurRadiusPx, strokeColor);
    }

    public void setCapsuleGradient(
            int startArgb, int endArgb, boolean vertical,
            boolean isBlur, int blurRadiusPx, int strokeColor) {
        mGradStart = startArgb;
        mGradEnd = endArgb;
        mGradVertical = vertical;
        mIsGradient = true;
        mIsImage = false;
        stopAndDetachCapsuleAnim();
        mCapsuleImage = null;
        mCapsuleImageShader = null;
        mIsBlur = isBlur;
        mBlurRadiusPx = isBlur
                ? Math.max(OneUiBlurSpec.MIN_RADIUS_PX, Math.min(OneUiBlurSpec.MAX_RADIUS_PX, blurRadiusPx))
                : 0;
        mStrokeColor = strokeColor;
        mCapsuleColor = startArgb;
        mGradShaderWidth = -1f; // force shader rebuild
        mGradShaderHeight = -1f;
        updateColors();
        invalidate();
    }

    public void setCapsuleImage(Bitmap bmp, int domColor, int luma0to255, int scrimPercent, int scrimMode) {
        stopAndDetachCapsuleAnim();
        applyImageState(bmp, domColor, luma0to255, scrimPercent, scrimMode);
    }

    public void setCapsuleAnimatedImage(
            Bitmap frame0, AnimatedImageDrawable anim, int domColor, int luma0to255,
            int scrimPercent, int scrimMode,
            float zoom, float panX, float panY,
            int style, int duotonePreset, int wallPrimary, int wallAccent, boolean prebaked) {
        mAnimPrebaked = prebaked;
        mAnimZoom = prebaked ? 1.0f : ConfigManager.clampCropZoom(zoom);
        mAnimPanX = prebaked ? 0.5f : ConfigManager.clampCropPan(panX);
        mAnimPanY = prebaked ? 0.5f : ConfigManager.clampCropPan(panY);
        mAnimStyle = prebaked
                ? ConfigManager.clampImageStyle(style)
                : ConfigManager.normalizeAnimatedStyle(style);
        if (Build.VERSION.SDK_INT >= 28 && anim != mCapsuleAnim) {
            stopAndDetachCapsuleAnim();
            mCapsuleAnim = anim;
            if (mCapsuleAnim != null) {
                mCapsuleAnim.setCallback(this);
                mCapsuleAnim.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
            }
        }
        if (Build.VERSION.SDK_INT >= 28 && mCapsuleAnim != null) {
            boolean filterPrebaked = prebaked && CapsuleImageProcessor.requiresGifFilterBake(mAnimStyle);
            mCapsuleAnim.setColorFilter(filterPrebaked
                    ? null
                    : CapsuleImageProcessor.buildRealtimeStyleColorFilter(
                            mAnimStyle, duotonePreset, wallPrimary, wallAccent));
        }
        applyImageState(frame0, domColor, luma0to255, scrimPercent, scrimMode);
        syncCapsuleAnimPlayback();
    }

    private void applyImageState(Bitmap bmp, int domColor, int luma0to255, int scrimPercent, int scrimMode) {
        mIsImage = true;
        mIsGradient = false;
        mIsBlur = false;
        mBlurRadiusPx = 0;
        mImageDomColor = domColor | 0xFF000000;
        mImageLuma = Math.max(0, Math.min(255, luma0to255));
        mImageScrimPercent = ConfigManager.clampImageScrimPercent(scrimPercent);
        mImageScrimMode = ConfigManager.clampScrimMode(scrimMode);
        mCapsuleColor = mImageDomColor;
        if (mCapsuleImage != bmp) {
            mCapsuleImage = bmp;
            mCapsuleImageShader = (bmp != null && bmp.getWidth() > 0 && bmp.getHeight() > 0)
                    ? new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    : null;
        }
        mImageGeomWidth = -1f;
        mSpecularStrokeWidthCached = -1f;
        updateColors();
        invalidate();
    }

    private void stopAndDetachCapsuleAnim() {
        if (Build.VERSION.SDK_INT >= 28 && mCapsuleAnim != null) {
            try {
                if (mCapsuleAnim.isRunning()) mCapsuleAnim.stop();
            } catch (Throwable ignored) {}
            try {
                mCapsuleAnim.setCallback(null);
            } catch (Throwable ignored) {}
            mCapsuleAnim = null;
        }
    }

    private void syncCapsuleAnimPlayback() {
        if (Build.VERSION.SDK_INT < 28 || mCapsuleAnim == null) return;
        boolean shouldRun = mIsImage && isAttachedToWindow() && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE;
        if (shouldRun) {
            if (!mCapsuleAnim.isRunning()) mCapsuleAnim.start();
        } else {
            if (mCapsuleAnim.isRunning()) mCapsuleAnim.stop();
        }
    }

    @Override
    protected boolean verifyDrawable(Drawable who) {
        return who == mCapsuleAnim || super.verifyDrawable(who);
    }

    private boolean mIsGradient = false;
    private boolean mGradVertical = false;
    private int mGradStart = 0xFF1477FF;
    private int mGradEnd = 0xFF9D4EDD;
    private float mGradShaderWidth = -1f;
    private float mGradShaderHeight = -1f;

    private boolean mIsImage = false;
    private Bitmap mCapsuleImage = null;
    private BitmapShader mCapsuleImageShader = null;
    private final Matrix mCapsuleImageMatrix = new Matrix();
    private final Paint mImagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mImageScrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int mImageDomColor = 0xFF1E88E5;
    private int mImageLuma = 128;
    private int mImageScrimPercent = ConfigManager.DEFAULT_IMAGE_SCRIM;
    private int mImageScrimMode = ConfigManager.SCRIM_UNIFORM;
    private float mImageGeomWidth = -1f;
    private AnimatedImageDrawable mCapsuleAnim = null;
    private boolean mAnimPrebaked = false;
    private float mAnimZoom = 1.0f;
    private float mAnimPanX = 0.5f;
    private float mAnimPanY = 0.5f;
    private int mAnimStyle = ConfigManager.IMG_STYLE_ORIGINAL;
    private final Paint mAnimVignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float mAnimVigWidth = -1f;

    private void updateColors() {
        if (mIsImage) {
            mBgPaint.setShader(null);
            mBgPaint.setColor(mImageDomColor);
            mStrokePaint.setColor(0xFFFFFFFF);
            mSpecularStrokeWidthCached = -1f;
        } else if (!mIsGradient) {
            mBgPaint.setShader(null);
            mBgPaint.setColor(mCapsuleColor);
        } else {
            mBgPaint.setColor(0xFFFFFFFF);
        }
        if (mIsBlur || mIsImage) {
            mStrokePaint.setColor(0xFFFFFFFF);
            mSpecularStrokeWidthCached = -1f;
        } else {
            mStrokePaint.setShader(null);
            mStrokePaint.setColor(mStrokeColor);
            mSpecularStrokeWidthCached = -1f;
        }

        int effStart = mIsImage
                ? OneUiBlurSpec.computeImageContrastArgb(mImageLuma, mImageScrimPercent, mImageScrimMode)
                : (mIsGradient ? mGradStart : mCapsuleColor);
        int effEnd = mIsImage ? effStart : (mIsGradient ? mGradEnd : mCapsuleColor);
        boolean darkFg = OneUiBlurSpec.needsDarkForeground(effStart, effEnd, mIsBlur);
        boolean shadowFg = !darkFg && OneUiBlurSpec.needsContrastShadow(effStart, effEnd, mIsBlur);
        int fgColor = darkFg ? OneUiBlurSpec.DARK_CONTENT_COLOR : 0xFFFFFFFF;
        mTextPaint.setColor(fgColor);
        mControlsPaint.setColor(fgColor);
        if (shadowFg) {
            float sr = dp(2.2f);
            float sdy = dp(0.7f);
            mTextPaint.setShadowLayer(sr, 0f, sdy, OneUiBlurSpec.CONTRAST_SHADOW_COLOR);
            mControlsPaint.setShadowLayer(sr, 0f, sdy, OneUiBlurSpec.CONTRAST_SHADOW_COLOR);
        } else {
            mTextPaint.clearShadowLayer();
            mControlsPaint.clearShadowLayer();
        }
        // The 5 wave layers strictly retain their fixed palette (isolated from background color picker)
    }

    public void startWaveAnimation() {
        if (mIsAnimating && mWaveAnimator != null && mWaveAnimator.isRunning()) {
            return;
        }
        mIsAnimating = true;
        if (mWaveAnimator != null) {
            mWaveAnimator.cancel();
        }
        // Smooth 60 FPS continuous animation loop
        mWaveAnimator = ValueAnimator.ofFloat(0f, 1f);
        mWaveAnimator.setDuration(1000);
        mWaveAnimator.setRepeatCount(ValueAnimator.INFINITE);
        mWaveAnimator.setInterpolator(new LinearInterpolator());
        mWaveAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                invalidate();
            }
        });
        mWaveAnimator.start();
    }

    public void stopWaveAnimation() {
        mIsAnimating = false;
        if (mWaveAnimator != null) {
            mWaveAnimator.cancel();
            mWaveAnimator = null;
        }
        mWaveStartTime = 0;
    }

    public void setMediaForegroundVisibility(boolean hideTitle, boolean hideControls) {
        if (mHideTitle != hideTitle || mHideControls != hideControls) {
            mHideTitle = hideTitle;
            mHideControls = hideControls;
            invalidate();
        }
    }

    public void setLyricsPreview(
            boolean enabled, int stylePreset, int bgOpacityPercent,
            boolean animateTransitions, boolean showTitleOnInstrumental, int accentColor) {
        int clampedPreset = LyricsBackgroundRenderer.clampPreset(stylePreset);
        int clampedOp = LyricsBackgroundRenderer.clampBgOpacity(bgOpacityPercent);
        boolean changed = (mLyricsPreviewEnabled != enabled
                || mLyricsPreviewPreset != clampedPreset
                || mLyricsBgOpacity != clampedOp
                || mLyricsPreviewAnimate != animateTransitions
                || mLyricsShowTitleOnInstrumental != showTitleOnInstrumental
                || mLyricsAccentColor != accentColor);
        mLyricsPreviewEnabled = enabled;
        mLyricsPreviewPreset = clampedPreset;
        mLyricsBgOpacity = clampedOp;
        mLyricsPreviewAnimate = animateTransitions;
        mLyricsShowTitleOnInstrumental = showTitleOnInstrumental;
        mLyricsAccentColor = accentColor;
        if (enabled && mLyricsPreviewStartMs == 0L) {
            mLyricsPreviewStartMs = android.os.SystemClock.uptimeMillis();
        } else if (!enabled) {
            mLyricsPreviewStartMs = 0L;
        }
        if (changed) {
            invalidate();
        }
    }

    public void setNeonBorder(
            boolean enabled, int mode, int direction, int[] colors,
            float speed, float thicknessDp, int glow, int tail, int saturation, int fps) {
        mNeonEnabled = enabled;
        mNeonInsetPx = enabled ? dp(NeonBorderSpec.clampThicknessDp(thicknessDp)) : 0f;
        if (!enabled) {
            if (mNeonController != null) {
                NeonBorderController.detach(this);
                mNeonController = null;
            }
            invalidate();
            return;
        }
        float thicknessPx = dp(NeonBorderSpec.clampThicknessDp(thicknessDp));
        mNeonController = NeonBorderController.attachOrUpdate(
                this,
                true,
                mCapsuleRadius,
                Math.round(mCapsuleHeight),
                mode,
                direction,
                colors,
                speed,
                thicknessPx,
                glow,
                tail,
                saturation,
                fps,
                1.0f,
                null);
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getVisibility() == VISIBLE) {
            startWaveAnimation();
        }
        syncCapsuleAnimPlayback();
        if (mNeonController != null) {
            mNeonController.syncPlayback();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopWaveAnimation();
        syncCapsuleAnimPlayback();
        if (mNeonController != null) {
            mNeonController.stopLoop();
        }
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && isAttachedToWindow()) {
            startWaveAnimation();
        } else {
            stopWaveAnimation();
        }
        syncCapsuleAnimPlayback();
        if (mNeonController != null) {
            mNeonController.syncPlayback();
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            startWaveAnimation();
        } else {
            stopWaveAnimation();
        }
        syncCapsuleAnimPlayback();
        if (mNeonController != null) {
            mNeonController.syncPlayback();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int totalHeight = Math.round(mCapsuleHeight + mBevelOffset + dp(4f));
        int resolvedH = resolveSize(totalHeight, heightMeasureSpec);
        int resolvedW = getDefaultSize(getSuggestedMinimumWidth(), widthMeasureSpec);
        setMeasuredDimension(resolvedW, resolvedH);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float width = getWidth();
        if (width <= 0) return;

        // 1. Stacked Depth: Secondary Curved Bevel Contour (+3dp below)
        float radius = mCapsuleHeight / 2f;
        mBevelRect.set(dp(3f), mBevelOffset, width - dp(3f), mCapsuleHeight + mBevelOffset);
        if (!mIsBlur) canvas.drawRoundRect(mBevelRect, radius, radius, mBevelPaint);

        // 2. Main Capsule Pill Body
        mCapsuleRect.set(0, 0, width, mCapsuleHeight);
        if (mIsImage) {
            if (mImageGeomWidth != width) {
                mImageGeomWidth = width;
                if (mCapsuleImageShader != null && mCapsuleImage != null && mCapsuleImage.getWidth() > 0 && mCapsuleImage.getHeight() > 0) {
                    float bw = mCapsuleImage.getWidth();
                    float bh = mCapsuleImage.getHeight();
                    float sc = Math.max(width / bw, mCapsuleHeight / bh);
                    mCapsuleImageMatrix.setScale(sc, sc);
                    mCapsuleImageMatrix.postTranslate((width - bw * sc) * 0.5f, (mCapsuleHeight - bh * sc) * 0.5f);
                    mCapsuleImageShader.setLocalMatrix(mCapsuleImageMatrix);
                    mImagePaint.setShader(mCapsuleImageShader);
                } else {
                    mImagePaint.setShader(null);
                    mImagePaint.setColor(mImageDomColor);
                }
                if (mImageScrimPercent > 0) {
                    if (mImageScrimMode == ConfigManager.SCRIM_GRADIENT) {
                        float baseA = mImageScrimPercent / 100.0f;
                        int aPhoto = Math.min(235, Math.round(baseA * 0.08f * 255f));
                        int aText = Math.min(235, Math.round(baseA * 0.85f * 255f));
                        int aRight = Math.min(235, Math.round(baseA * 1.20f * 255f));
                        mImageScrimPaint.setAlpha(255);
                        mImageScrimPaint.setShader(new LinearGradient(
                                0f, 0f, width, 0f,
                                new int[]{0x00000000, aPhoto << 24, aText << 24, aRight << 24},
                                new float[]{0f, 0.30f, 0.68f, 1f},
                                Shader.TileMode.CLAMP));
                    } else {
                        mImageScrimPaint.setShader(null);
                        mImageScrimPaint.setColor(Math.min(217, Math.round((mImageScrimPercent / 100.0f) * 255f)) << 24);
                    }
                } else {
                    mImageScrimPaint.setShader(null);
                    mImageScrimPaint.setColor(0);
                }
            }
            boolean drewLiveAnim = false;
            if (Build.VERSION.SDK_INT >= 28 && mCapsuleAnim != null) {
                int aw = mCapsuleAnim.getIntrinsicWidth();
                int ah = mCapsuleAnim.getIntrinsicHeight();
                if (aw > 0 && ah > 0) {
                    mClipPath.reset();
                    mClipPath.addRoundRect(mCapsuleRect, radius, radius, Path.Direction.CW);
                    Matrix cropMat = CapsuleImageProcessor.computeCropMatrix(
                            aw, ah, Math.round(width), Math.round(mCapsuleHeight),
                            mAnimZoom, mAnimPanX, mAnimPanY);
                    int save = canvas.save();
                    try {
                        canvas.clipPath(mClipPath);
                        canvas.concat(cropMat);
                        mCapsuleAnim.setBounds(0, 0, aw, ah);
                        mCapsuleAnim.draw(canvas);
                        drewLiveAnim = true;
                    } finally {
                        canvas.restoreToCount(save);
                    }
                    if (mAnimStyle == ConfigManager.IMG_STYLE_VIGNETTE) {
                        if (mAnimVigWidth != width) {
                            mAnimVigWidth = width;
                            float cx = width * 0.5f;
                            float cy = mCapsuleHeight * 0.5f;
                            RadialGradient grad = new RadialGradient(
                                    cx, cy, Math.max(1f, width * 0.58f),
                                    new int[]{0x00000000, 0x26000000, 0xB8000000},
                                    new float[]{0.35f, 0.72f, 1.0f},
                                    Shader.TileMode.CLAMP);
                            Matrix scaleY = new Matrix();
                            scaleY.setScale(1.0f, (mCapsuleHeight * 1.15f) / Math.max(1.0f, width), cx, cy);
                            grad.setLocalMatrix(scaleY);
                            mAnimVignettePaint.setShader(grad);
                        }
                        canvas.drawRoundRect(mCapsuleRect, radius, radius, mAnimVignettePaint);
                    }
                }
            }
            if (!drewLiveAnim) {
                if (mCapsuleImageShader != null) {
                    mImagePaint.setShader(mCapsuleImageShader);
                } else {
                    mImagePaint.setShader(null);
                    mImagePaint.setColor(mImageDomColor);
                }
                canvas.drawRoundRect(mCapsuleRect, radius, radius, mImagePaint);
            }
            if (mImageScrimPercent > 0) {
                canvas.drawRoundRect(mCapsuleRect, radius, radius, mImageScrimPaint);
            }
        } else {
            if (mIsBlur && getParent() instanceof CapsulePreviewStage) {
                int backdropSave = canvas.save();
                mClipPath.reset();
                mClipPath.addRoundRect(mCapsuleRect, radius, radius, Path.Direction.CW);
                canvas.clipPath(mClipPath);
                ((CapsulePreviewStage) getParent()).drawBlurredBackdrop(canvas, this, mBlurRadiusPx);
                canvas.restoreToCount(backdropSave);
            }
            if (mIsGradient && (mGradShaderWidth != width || mGradShaderHeight != mCapsuleHeight)) {
                mGradShaderWidth = width;
                mGradShaderHeight = mCapsuleHeight;
                mBgPaint.setShader(mGradVertical
                        ? new LinearGradient(0, 0, 0, mCapsuleHeight, mGradStart, mGradEnd, Shader.TileMode.CLAMP)
                        : new LinearGradient(0, 0, width, 0, mGradStart, mGradEnd, Shader.TileMode.CLAMP));
            }
            canvas.drawRoundRect(mCapsuleRect, radius, radius, mBgPaint);

            if (mIsBlur) {
                if (mGlassSheenHeight != mCapsuleHeight) {
                    mGlassSheenHeight = mCapsuleHeight;
                    mGlassSheenPaint.setShader(OneUiBlurSpec.createTopSheenShader(0f, mCapsuleHeight, 1.0f));
                }
                canvas.drawRoundRect(mCapsuleRect, radius, radius, mGlassSheenPaint);
            }
        }

        // 2.5 Synced Lyrics Background Layer (behind album art, native title, waves & controls)
        boolean previewInstrumentalGap = false;
        if (mLyricsPreviewEnabled) {
            if (mLyricsPreviewStartMs == 0L) {
                mLyricsPreviewStartMs = android.os.SystemClock.uptimeMillis();
            }
            long posMs = (android.os.SystemClock.uptimeMillis() - mLyricsPreviewStartMs) % SAMPLE_LOOP_MS;
            int lineIdx = LyricsSyncEngine.findActiveLineIndex(SAMPLE_TIMESTAMPS, posMs);
            previewInstrumentalGap = LyricsSyncEngine.isInstrumentalGap(
                    SAMPLE_TIMESTAMPS, SAMPLE_LYRICS, lineIdx, posMs);
            if (!(previewInstrumentalGap && mLyricsShowTitleOnInstrumental)) {
                boolean wordByWord = LyricsBackgroundRenderer.isWordByWordPreset(mLyricsPreviewPreset);
                LyricsSyncEngine.ChunkSnapshot snap = LyricsSyncEngine.computeChunkSnapshot(
                        SAMPLE_TIMESTAMPS, SAMPLE_LYRICS, null, lineIdx, posMs, wordByWord);
                mLyricsBounds.set(0, 0, Math.round(width), Math.round(mCapsuleHeight));
                float contentLeft = mAlbumLeftMargin + mAlbumSize + dp(8f);
                mLyricsRenderer.draw(
                        canvas,
                        mLyricsBounds,
                        radius,
                        contentLeft,
                        mNeonInsetPx,
                        snap,
                        mLyricsPreviewPreset,
                        mTextPaint.getColor(),
                        mLyricsAccentColor,
                        mLyricsBgOpacity,
                        mLyricsPreviewAnimate,
                        1.0f);
            }
        }

        // 3. Subtle Inner Stroke / Specular Diagonal Glass Border (1dp) - skipped when Neon Border is active
        if (!mNeonEnabled) {
            float halfStroke = dp(0.5f);
            mStrokeRect.set(halfStroke, halfStroke, width - halfStroke, mCapsuleHeight - halfStroke);
            if ((mIsBlur || mIsImage) && mSpecularStrokeWidthCached != width) {
                mSpecularStrokeWidthCached = width;
                mStrokePaint.setShader(mIsImage
                        ? OneUiBlurSpec.createTintedSpecularBorderShader(
                                halfStroke, halfStroke, width - halfStroke, mCapsuleHeight - halfStroke, mImageDomColor, 1.0f)
                        : OneUiBlurSpec.createSpecularBorderShader(
                                halfStroke, halfStroke, width - halfStroke, mCapsuleHeight - halfStroke, 1.0f));
            }
            canvas.drawRoundRect(mStrokeRect, radius - halfStroke, radius - halfStroke, mStrokePaint);
        }

        // 4. Album Art (56dp circle, 14dp left margin, 14dp top margin)
        float albumLeft = mAlbumLeftMargin;
        float albumTop = (mCapsuleHeight - mAlbumSize) / 2f;
        float albumRadius = mAlbumSize / 2f;
        float albumCenterX = albumLeft + albumRadius;
        float albumCenterY = albumTop + albumRadius;

        if (mAlbumBitmap != null && mAlbumShader != null) {
            mAlbumMatrix.reset();
            float scale = mAlbumSize / (float) Math.min(mAlbumBitmap.getWidth(), mAlbumBitmap.getHeight());
            mAlbumMatrix.setScale(scale, scale);
            mAlbumMatrix.postTranslate(
                    albumCenterX - (mAlbumBitmap.getWidth() * scale) / 2f,
                    albumCenterY - (mAlbumBitmap.getHeight() * scale) / 2f
            );
            mAlbumShader.setLocalMatrix(mAlbumMatrix);
            canvas.drawCircle(albumCenterX, albumCenterY, albumRadius, mAlbumPaint);
        } else {
            // Decorative fallback circle with musical note
            mAlbumPaint.setShader(null);
            mAlbumPaint.setColor(0xFF263238);
            canvas.drawCircle(albumCenterX, albumCenterY, albumRadius, mAlbumPaint);
            Paint noteP = mNotePaint;
            noteP.setColor(0xFFFFFFFF);
            noteP.setTextSize(sp(20));
            noteP.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("♪", albumCenterX, albumCenterY + dp(7), noteP);
        }
        canvas.drawCircle(albumCenterX, albumCenterY, albumRadius, mAlbumBorderPaint);

        // 5. Right Area Geometry (Text, Controls & Fluid Waves)
        float rightAreaLeft = albumLeft + mAlbumSize + dp(12f);
        float rightAreaRight = width - dp(18f);
        float controlsCenterX = (rightAreaLeft + rightAreaRight) / 2f;
        float rightWidth = Math.max(0, rightAreaRight - rightAreaLeft);

        // Clip canvas to the capsule pill so waves never bleed outside
        int saveCount = canvas.save();
        mClipPath.reset();
        mClipPath.addRoundRect(mCapsuleRect, radius, radius, Path.Direction.CW);
        canvas.clipPath(mClipPath);

        // 6. Fluid Acoustic Waves Visualizer (Docked at base per Samsung AODService)
        drawSamsungNowBarWaves(canvas, rightAreaLeft, width, mCapsuleHeight);

        canvas.restoreToCount(saveCount);

        // 7. Song Title: "Greenpath • TAVATAAN" (always 100% native on top unless hidden by user)
        if (!mHideTitle || (mLyricsPreviewEnabled && previewInstrumentalGap && mLyricsShowTitleOnInstrumental)) {
            float textY = dp(23f);
            mTextPaint.setTextSize(rightWidth < dp(140f) ? sp(11.5f) : sp(13.5f));
            canvas.drawText("Greenpath • TAVATAAN", controlsCenterX, textY, mTextPaint);
        }

        // 8. Playback Controls (Previous, Pause, Next)
        if (!mHideControls) {
            float controlsCenterY = dp(49.0f);
            float adaptiveSpacing = Math.min(mControlsSpacing, rightWidth * 0.28f);
            drawPlaybackControls(canvas, controlsCenterX, controlsCenterY, adaptiveSpacing);
        }
    }

    private void drawPlaybackControls(Canvas canvas, float centerX, float centerY, float spacing) {
        // Center: Pause Button (Two thick parallel rounded bars)
        float barW = dp(4.6f);
        float barH = dp(17.5f);
        float barGap = dp(4.6f);
        float barRadius = barW / 2f;

        float pauseLeft1 = centerX - barGap / 2f - barW;
        float pauseTop = centerY - barH / 2f;
        float pauseLeft2 = centerX + barGap / 2f;

        mPauseBar1Rect.set(pauseLeft1, pauseTop, pauseLeft1 + barW, pauseTop + barH);
        mPauseBar2Rect.set(pauseLeft2, pauseTop, pauseLeft2 + barW, pauseTop + barH);
        canvas.drawRoundRect(mPauseBar1Rect, barRadius, barRadius, mControlsPaint);
        canvas.drawRoundRect(mPauseBar2Rect, barRadius, barRadius, mControlsPaint);

        // Left: Skip Previous Button (Vertical bar on left + triangle pointing left)
        float prevCenterX = centerX - spacing;
        float prevBarW = dp(2.4f);
        float prevBarH = dp(14f);
        float prevTriangleW = dp(10.5f);
        float prevTriangleH = dp(14f);
        float prevGap = dp(2.2f);
        float prevTotalW = prevBarW + prevGap + prevTriangleW;
        float prevStartX = prevCenterX - prevTotalW / 2f;

        mPrevBarRect.set(prevStartX, centerY - prevBarH / 2f, prevStartX + prevBarW, centerY + prevBarH / 2f);
        canvas.drawRoundRect(mPrevBarRect, prevBarW / 2f, prevBarW / 2f, mControlsPaint);

        mPrevTrianglePath.reset();
        mPrevTrianglePath.moveTo(prevStartX + prevBarW + prevGap + prevTriangleW, centerY - prevTriangleH / 2f);
        mPrevTrianglePath.lineTo(prevStartX + prevBarW + prevGap, centerY);
        mPrevTrianglePath.lineTo(prevStartX + prevBarW + prevGap + prevTriangleW, centerY + prevTriangleH / 2f);
        mPrevTrianglePath.close();
        canvas.drawPath(mPrevTrianglePath, mControlsPaint);

        // Right: Skip Next Button (Triangle pointing right + vertical bar on right)
        float nextCenterX = centerX + spacing;
        float nextBarW = dp(2.4f);
        float nextBarH = dp(14f);
        float nextTriangleW = dp(10.5f);
        float nextTriangleH = dp(14f);
        float nextGap = dp(2.2f);
        float nextTotalW = nextTriangleW + nextGap + nextBarW;
        float nextStartX = nextCenterX - nextTotalW / 2f;

        mNextTrianglePath.reset();
        mNextTrianglePath.moveTo(nextStartX, centerY - nextTriangleH / 2f);
        mNextTrianglePath.lineTo(nextStartX + nextTriangleW, centerY);
        mNextTrianglePath.lineTo(nextStartX, centerY + nextTriangleH / 2f);
        mNextTrianglePath.close();
        canvas.drawPath(mNextTrianglePath, mControlsPaint);

        mNextBarRect.set(
                nextStartX + nextTriangleW + nextGap,
                centerY - nextBarH / 2f,
                nextStartX + nextTriangleW + nextGap + nextBarW,
                centerY + nextBarH / 2f
        );
        canvas.drawRoundRect(mNextBarRect, nextBarW / 2f, nextBarW / 2f, mControlsPaint);
    }

    /**
     * Exact Samsung One UI AODService / SystemUI Now Bar collapsed capsule wave renderer.
     * Replicates the 5-layer physical wave simulation, -9.0 rad/s angular velocity,
     * quadratic Bézier attenuation envelope, and static vibrant purple palette (c69.PURPLE).
     */
    private void drawSamsungNowBarWaves(Canvas canvas, float rightAreaLeft, float width, float capsuleBottom) {
        float startX = rightAreaLeft - dp(8f);
        float endX = width - dp(14f);
        float waveWidth = endX - startX;
        if (waveWidth <= 0) return;

        float baseY = capsuleBottom;
        float baseAmp = dp(7.5f);
        float stepX = dp(2f);

        long nanoTime = System.nanoTime();
        if (mWaveStartTime == 0) {
            mWaveStartTime = nanoTime;
        }
        double dt = (nanoTime - mWaveStartTime) / 1.0e9;
        float baseTime = (float) (dt * ANGULAR_VELOCITY);

        // Isolated layer compositing so blend modes (SCREEN & OVERLAY) blend among the 5 wave layers
        // and cleanly composite onto any capsule background color chosen by the user
        mWaveLayerRect.set(startX, baseY - dp(18f), endX, baseY + dp(2f));
        int saveLayer = canvas.saveLayer(mWaveLayerRect, null);

        for (int i = 0; i < NUM_WAVE_LAYERS; i++) {
            Path path = mWavePaths[i];
            path.reset();

            float speed = WAVE_SPEED_MULTS[i];
            float phaseOffset = WAVE_PHASE_OFFSETS[i];
            float layerPhase = baseTime * speed + phaseOffset;
            float freqMult = WAVE_FREQ_MULTS[i];
            float amp = baseAmp * WAVE_AMP_SCALES[i];

            boolean first = true;
            for (float x = startX; x <= endX; x += stepX) {
                float u = (x - startX) / waveWidth;
                if (u > 1.0f) u = 1.0f;

                // Exact quadratic Bézier envelope from AODService: 0 at edges, 1 at center
                float t = 2.0f * (u <= 0.5f ? u : 1.0f - u);
                float envelope = 2.0f * t - t * t;

                // 3 full cycles modulated by layer frequency multiplier and speed phase
                float angle = (float) (u * (2.0 * Math.PI * BASE_CYCLES * freqMult) + layerPhase);
                float sinVal = (float) Math.sin(angle);

                // Exact Samsung displacement math from AODService jm4:
                // yDisp = (amp * envelope * sinVal - amp) * envelope
                float yDisp = (amp * envelope * sinVal - amp) * envelope;
                float y = baseY + yDisp;

                if (first) {
                    path.moveTo(x, y);
                    first = false;
                } else {
                    path.lineTo(x, y);
                }
            }

            path.lineTo(endX, baseY);
            path.lineTo(startX, baseY);
            path.close();

            canvas.drawPath(path, mWavePaints[i]);
        }

        canvas.restoreToCount(saveLayer);
    }

    private float dp(float v) {
        return v * mDensity;
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
