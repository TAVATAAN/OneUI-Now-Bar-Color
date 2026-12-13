package io.github.tavataan.nowbarcolor;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Interactive One UI pan & pinch-zoom pill cropper modal with optional ghosted capsule guide
 * (showing album circle, title, and media controls layout) that bakes an 800x200 WebP safely off the UI thread.
 */
final class CapsuleCropDialog {

    interface Callback {
        void onBaked(CapsuleImageProcessor.BakeResult result);
    }

    private CapsuleCropDialog() {}

    static void showForUri(
            final Context ctx,
            final Uri uri,
            final String slot,
            final int style,
            final int blurPercent,
            final int duotonePreset,
            final int wallPrimary,
            final int wallAccent,
            final ExecutorService executor,
            final Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        executor.execute(new Runnable() {
            @Override
            public void run() {
                final CapsuleImageProcessor.MediaInspection insp =
                        CapsuleImageProcessor.inspectUriForCrop(ctx, uri);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (insp.gifTooLarge) {
                            Toast.makeText(ctx, I18n.get(ctx, "img_gif_too_large"), Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (insp.gifCorrupt) {
                            Toast.makeText(ctx, I18n.get(ctx, "img_gif_corrupt"), Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (insp.tooLarge) {
                            Toast.makeText(ctx, I18n.get(ctx, "img_anim_too_large"), Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (insp.animated && insp.tempAnimatedFile != null) {
                            showWithAnimated(ctx, insp.tempAnimatedFile, insp.isGif, true, slot,
                                    style, blurPercent, duotonePreset, wallPrimary, wallAccent,
                                    1.0f, 0.5f, 0.5f, executor, callback);
                            return;
                        }
                        if (insp.staticBitmap == null) {
                            Toast.makeText(ctx, I18n.get(ctx, "crop_decoding_err"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        showWithBitmap(ctx, insp.staticBitmap, slot, style, blurPercent, duotonePreset,
                                wallPrimary, wallAccent, executor, callback);
                    }
                });
            }
        });
    }

    static void showForExistingCrop(
            final Context ctx,
            final String slot,
            final int style,
            final int blurPercent,
            final int duotonePreset,
            final int wallPrimary,
            final int wallAccent,
            final ExecutorService executor,
            final Callback callback) {
        showForExistingCrop(ctx, slot, style, blurPercent, duotonePreset, wallPrimary, wallAccent,
                1.0f, 0.5f, 0.5f, executor, callback);
    }

    static void showForExistingCrop(
            final Context ctx,
            final String slot,
            final int style,
            final int blurPercent,
            final int duotonePreset,
            final int wallPrimary,
            final int wallAccent,
            final float initZoom,
            final float initPanX,
            final float initPanY,
            final ExecutorService executor,
            final Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        executor.execute(new Runnable() {
            @Override
            public void run() {
                if (CapsuleImageProcessor.hasGifSource(ctx, slot)) {
                    final File gifFile = CapsuleImageProcessor.getGifSourceFile(ctx, slot);
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (gifFile == null || !gifFile.isFile()) {
                                Toast.makeText(ctx, I18n.get(ctx, "crop_decoding_err"), Toast.LENGTH_SHORT).show();
                                return;
                            }
                            showWithAnimated(ctx, gifFile, true, false, slot,
                                    style, blurPercent, duotonePreset, wallPrimary, wallAccent,
                                    initZoom, initPanX, initPanY, executor, callback);
                        }
                    });
                    return;
                }
                if (CapsuleImageProcessor.hasAnimatedSource(ctx, slot)) {
                    final File animFile = CapsuleImageProcessor.getAnimatedImageFile(ctx, slot);
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (animFile == null || !animFile.isFile()) {
                                Toast.makeText(ctx, I18n.get(ctx, "crop_decoding_err"), Toast.LENGTH_SHORT).show();
                                return;
                            }
                            showWithAnimated(ctx, animFile, false, false, slot,
                                    style, blurPercent, duotonePreset, wallPrimary, wallAccent,
                                    initZoom, initPanX, initPanY, executor, callback);
                        }
                    });
                    return;
                }
                final Bitmap existing = CapsuleImageProcessor.loadCropBitmap(ctx, slot);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (existing == null) {
                            Toast.makeText(ctx, I18n.get(ctx, "crop_decoding_err"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        showWithBitmap(ctx, existing, slot, style, blurPercent, duotonePreset,
                                wallPrimary, wallAccent, executor, callback);
                    }
                });
            }
        });
    }

    private static void showWithAnimated(
            final Context ctx,
            final File animFile,
            final boolean isGif,
            final boolean deleteOnDismiss,
            final String slot,
            final int style,
            final int blurPercent,
            final int duotonePreset,
            final int wallPrimary,
            final int wallAccent,
            final float initZoom,
            final float initPanX,
            final float initPanY,
            final ExecutorService executor,
            final Callback callback) {
        final AnimatedImageDrawable anim = CapsuleImageProcessor.decodeAnimatedPreviewForCrop(animFile);
        if (anim == null) {
            if (deleteOnDismiss && animFile != null && animFile.exists()) animFile.delete();
            Toast.makeText(ctx, I18n.get(ctx, "crop_decoding_err"), Toast.LENGTH_SHORT).show();
            return;
        }
        showDialogInternal(ctx, null, anim, animFile, isGif, deleteOnDismiss, slot,
                style, blurPercent, duotonePreset, wallPrimary, wallAccent,
                initZoom, initPanX, initPanY, executor, callback);
    }

    private static void showWithBitmap(
            final Context ctx,
            final Bitmap sourceBitmap,
            final String slot,
            final int style,
            final int blurPercent,
            final int duotonePreset,
            final int wallPrimary,
            final int wallAccent,
            final ExecutorService executor,
            final Callback callback) {
        showDialogInternal(ctx, sourceBitmap, null, null, false, false, slot,
                style, blurPercent, duotonePreset, wallPrimary, wallAccent,
                1.0f, 0.5f, 0.5f, executor, callback);
    }

    private static void showDialogInternal(
            final Context ctx,
            final Bitmap sourceBitmap,
            final AnimatedImageDrawable animDrawable,
            final File animFile,
            final boolean isGifSource,
            final boolean deleteAnimOnDismiss,
            final String slot,
            final int style,
            final int blurPercent,
            final int duotonePreset,
            final int wallPrimary,
            final int wallAccent,
            final float initZoom,
            final float initPanX,
            final float initPanY,
            final ExecutorService executor,
            final Callback callback) {
        final float d = ctx.getResources().getDisplayMetrics().density;
        final Handler main = new Handler(Looper.getMainLooper());

        final AlertDialog dialog = new AlertDialog.Builder(ctx).create();
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        OneUiThemePalette p = OneUiThemePalette.of(ctx);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(p.elevatedSurface);
        cardBg.setCornerRadius(26f * d);
        cardBg.setStroke(Math.max(1, Math.round(d)), p.elevatedStroke);
        card.setBackground(cardBg);
        int pad = Math.round(16f * d);
        card.setPadding(pad, pad, pad, pad);

        TextView titleTv = new TextView(ctx);
        titleTv.setText(I18n.get(ctx, "crop_dialog_title"));
        titleTv.setTextColor(p.textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(titleTv);

        final TextView hintTv = new TextView(ctx);
        hintTv.setText(I18n.get(ctx, "crop_hint"));
        hintTv.setTextColor(0xFF9AA0B4);
        hintTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        hintTv.setPadding(0, Math.round(4f * d), 0, Math.round(12f * d));
        card.addView(hintTv);

        final CropStageView stageView = new CropStageView(ctx, sourceBitmap, animDrawable, initZoom, initPanX, initPanY);
        OneUiWindowLayoutSpec winSpec = OneUiWindowLayoutSpec.fromContext(ctx);
        int windowH = Math.max(Math.round(winSpec.windowHeightDp * d), Math.round(280f * d));
        int stageH = Math.min(Math.round(240f * d), Math.max(Math.round(130f * d), Math.round(windowH * 0.36f)));
        int btnH = Math.round(42f * d);
        LinearLayout.LayoutParams stageLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, stageH);
        card.addView(stageView, stageLp);

        LinearLayout toolsRow = new LinearLayout(ctx);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        toolsRow.setBaselineAligned(false);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, btnH);
        trLp.topMargin = Math.round(12f * d);
        trLp.bottomMargin = Math.round(8f * d);

        final Button btnReset = makePillButton(ctx, I18n.get(ctx, "crop_reset"), false, d);
        btnReset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stageView.resetFit();
            }
        });

        final Button btnGuide = makePillButton(ctx, I18n.get(ctx, "crop_guide"), true, d);
        btnGuide.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !stageView.isShowGuide();
                stageView.setShowGuide(next);
                styleButton(btnGuide, next, d);
            }
        });

        toolsRow.addView(btnReset, new LinearLayout.LayoutParams(0, btnH, 1f));
        View tGap = new View(ctx);
        toolsRow.addView(tGap, new LinearLayout.LayoutParams(Math.round(8f * d), btnH));
        toolsRow.addView(btnGuide, new LinearLayout.LayoutParams(0, btnH, 1f));
        card.addView(toolsRow, trLp);

        LinearLayout actionsRow = new LinearLayout(ctx);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setBaselineAligned(false);

        final AtomicBoolean transcodeCancelled = new AtomicBoolean(false);
        final Button btnCancel = makePillButton(ctx, I18n.get(ctx, "cancel"), false, d);
        btnCancel.setTextColor(p.textSecondary);
        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                transcodeCancelled.set(true);
                dialog.dismiss();
            }
        });

        final Button btnSave = makePillButton(ctx, I18n.get(ctx, "crop_save"), true, d);
        btnSave.setTypeface(Typeface.DEFAULT_BOLD);
        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                btnSave.setEnabled(false);
                btnReset.setEnabled(false);
                if (animDrawable != null && animFile != null) {
                    final float zoom = stageView.extractNormalizedZoom();
                    final float panX = stageView.extractNormalizedPanX();
                    final float panY = stageView.extractNormalizedPanY();
                    if (isGifSource) {
                        btnSave.setText(I18n.get(ctx, "img_gif_optimizing"));
                        btnGuide.setEnabled(false);
                        executor.execute(new Runnable() {
                            @Override
                            public void run() {
                                final CapsuleImageProcessor.BakeResult result =
                                        CapsuleImageProcessor.saveGifAndTranscode(
                                                ctx, slot, animFile, zoom, panX, panY,
                                                style, blurPercent, duotonePreset,
                                                wallPrimary, wallAccent, transcodeCancelled,
                                                new CapsuleImageProcessor.TranscodeProgress() {
                                                    @Override
                                                    public void onProgress(final int percent, int currentFrame, int maxFrames) {
                                                        main.post(new Runnable() {
                                                            @Override
                                                            public void run() {
                                                                if (!transcodeCancelled.get()) {
                                                                    hintTv.setText(I18n.get(ctx, "img_gif_optimizing") + " " + percent + "%");
                                                                }
                                                            }
                                                        });
                                                    }
                                                });
                                main.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (transcodeCancelled.get()) {
                                            Toast.makeText(ctx, I18n.get(ctx, "img_gif_cancelled"), Toast.LENGTH_SHORT).show();
                                            dialog.dismiss();
                                            return;
                                        }
                                        dialog.dismiss();
                                        if (result == null) {
                                            Toast.makeText(ctx, I18n.get(ctx, "img_gif_corrupt"), Toast.LENGTH_SHORT).show();
                                        } else if (callback != null) {
                                            callback.onBaked(result);
                                        }
                                    }
                                });
                            }
                        });
                    } else {
                        btnCancel.setEnabled(false);
                        btnSave.setText(I18n.get(ctx, "crop_baking"));
                        executor.execute(new Runnable() {
                            @Override
                            public void run() {
                                final CapsuleImageProcessor.BakeResult result =
                                        CapsuleImageProcessor.saveAnimatedAndBakeFrame0(
                                                ctx, slot, animFile, zoom, panX, panY,
                                                style, duotonePreset, wallPrimary, wallAccent);
                                main.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        dialog.dismiss();
                                        if (result == null) {
                                            Toast.makeText(ctx, I18n.get(ctx, "crop_decoding_err"), Toast.LENGTH_SHORT).show();
                                        } else if (callback != null) {
                                            callback.onBaked(result);
                                        }
                                    }
                                });
                            }
                        });
                    }
                    return;
                }
                btnCancel.setEnabled(false);
                btnSave.setText(I18n.get(ctx, "crop_baking"));
                final Bitmap cropped = stageView.renderFramedPillBitmap();
                if (cropped == null) {
                    Toast.makeText(ctx, I18n.get(ctx, "crop_decoding_err"), Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                    return;
                }
                executor.execute(new Runnable() {
                    @Override
                    public void run() {
                        final CapsuleImageProcessor.BakeResult result;
                        try {
                            result = CapsuleImageProcessor.saveCropAndBake(
                                    ctx, slot, cropped, style, blurPercent, duotonePreset,
                                    wallPrimary, wallAccent);
                        } finally {
                            cropped.recycle();
                        }
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                dialog.dismiss();
                                if (result == null) {
                                    Toast.makeText(ctx, I18n.get(ctx, "crop_decoding_err"), Toast.LENGTH_SHORT).show();
                                } else if (callback != null) {
                                    callback.onBaked(result);
                                }
                            }
                        });
                    }
                });
            }
        });

        actionsRow.addView(btnCancel, new LinearLayout.LayoutParams(0, btnH, 1f));
        View aGap = new View(ctx);
        actionsRow.addView(aGap, new LinearLayout.LayoutParams(Math.round(8f * d), btnH));
        actionsRow.addView(btnSave, new LinearLayout.LayoutParams(0, btnH, 1.3f));
        LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, btnH);
        card.addView(actionsRow, arLp);

        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dInt) {
                transcodeCancelled.set(true);
                if (Build.VERSION.SDK_INT >= 28 && animDrawable != null) {
                    try {
                        if (animDrawable.isRunning()) animDrawable.stop();
                    } catch (Throwable ignored) {}
                    try {
                        animDrawable.setCallback(null);
                    } catch (Throwable ignored) {}
                }
                if (deleteAnimOnDismiss && animFile != null && animFile.exists()) {
                    animFile.delete();
                }
                if (sourceBitmap != null && !sourceBitmap.isRecycled()) {
                    sourceBitmap.recycle();
                }
            }
        });
        dialog.setView(card);
        dialog.show();
        Window dialogWin = dialog.getWindow();
        OneUiThemePalette.applyDialogSystemBarAppearance(dialogWin, OneUiThemePalette.of(ctx));
        if (dialogWin != null && OneUiWindowLayoutSpec.fromContext(ctx).dialogMaxWidthDp > 0) {
            dialogWin.setLayout(
                    OneUiWindowLayoutSpec.resolveDialogWidthPx(ctx, 0),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static Button makePillButton(Context ctx, String text, boolean accent, float d) {
        Button b = new Button(ctx);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(Math.round(8f * d), 0, Math.round(8f * d), 0);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        styleButton(b, accent, d);
        return b;
    }

    private static void styleButton(Button b, boolean accent, float d) {
        OneUiThemePalette p = OneUiThemePalette.of(b.getContext());
        b.setTextColor(accent ? 0xFFFFFFFF : p.textPrimary);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(14f * d);
        bg.setColor(accent ? 0xFF1477FF : p.secondarySurface);
        bg.setStroke(Math.max(1, Math.round(d)), accent ? 0xFF3367B8 : p.secondaryStroke);
        b.setBackground(bg);
    }

    /** Interactive pan/pinch canvas enforcing pill boundary coverage with optional ghosted guide overlay. */
    private static final class CropStageView extends View {
        private final Bitmap source;
        private final AnimatedImageDrawable animSource;
        private final float initZoom;
        private final float initPanX;
        private final float initPanY;
        private final float density;
        private final Matrix imageMatrix = new Matrix();
        private final float[] mValues = new float[9];

        private final RectF stageRect = new RectF();
        private final RectF pillRect = new RectF();
        private final Path maskPath = new Path();
        private final Path pillPath = new Path();

        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint guidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint guideFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private float minScale = 1.0f;
        private float maxScale = 6.0f;
        private float lastX, lastY;
        private int activePointerId = MotionEvent.INVALID_POINTER_ID;
        private boolean showGuide = true;

        private final ScaleGestureDetector scaleDetector;
        private final GestureDetector tapDetector;

        CropStageView(Context ctx, Bitmap src, AnimatedImageDrawable animSrc,
                      float initZoom, float initPanX, float initPanY) {
            super(ctx);
            this.source = src;
            this.animSource = animSrc;
            this.initZoom = ConfigManager.clampCropZoom(initZoom);
            this.initPanX = ConfigManager.clampCropPan(initPanX);
            this.initPanY = ConfigManager.clampCropPan(initPanY);
            this.density = ctx.getResources().getDisplayMetrics().density;
            if (Build.VERSION.SDK_INT >= 28 && this.animSource != null) {
                this.animSource.setCallback(this);
                this.animSource.start();
            }

            maskPaint.setColor(0xC2000000);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1.6f * density);
            borderPaint.setColor(0xE682B1FF);

            guidePaint.setStyle(Paint.Style.STROKE);
            guidePaint.setStrokeWidth(1.1f * density);
            guidePaint.setColor(0x99FFFFFF);
            guidePaint.setPathEffect(new DashPathEffect(new float[]{4f * density, 3f * density}, 0f));

            guideFillPaint.setStyle(Paint.Style.FILL);
            guideFillPaint.setColor(0x28FFFFFF);

            setLayerType(LAYER_TYPE_SOFTWARE, null); // ensures crisp DIFFERENCE/mask Path rendering across all GPUs

            scaleDetector = new ScaleGestureDetector(ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector detector) {
                    float factor = detector.getScaleFactor();
                    float cur = currentScale();
                    float next = Math.max(minScale, Math.min(maxScale, cur * factor));
                    float applied = cur > 0f ? next / cur : 1.0f;
                    imageMatrix.postScale(applied, applied, detector.getFocusX(), detector.getFocusY());
                    clampTranslationToPill();
                    invalidate();
                    return true;
                }
            });

            tapDetector = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDoubleTap(MotionEvent e) {
                    resetFit();
                    return true;
                }
            });
        }

        boolean isShowGuide() {
            return showGuide;
        }

        void setShowGuide(boolean show) {
            this.showGuide = show;
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            stageRect.set(0, 0, w, h);
            float pillW = Math.max(40f, w - 16f * density);
            float pillH = pillW / 4.0f; // matches 800x200 4:1 capsule aspect ratio
            if (pillH > h * 0.72f) {
                pillH = h * 0.72f;
                pillW = pillH * 4.0f;
            }
            float left = (w - pillW) * 0.5f;
            float top = (h - pillH) * 0.5f;
            pillRect.set(left, top, left + pillW, top + pillH);

            float pillR = pillH * 0.5f;
            pillPath.reset();
            pillPath.addRoundRect(pillRect, pillR, pillR, Path.Direction.CW);

            maskPath.reset();
            maskPath.setFillType(Path.FillType.EVEN_ODD);
            maskPath.addRect(stageRect, Path.Direction.CW);
            maskPath.addRoundRect(pillRect, pillR, pillR, Path.Direction.CCW);

            resetFit(true);
        }

        private int sourceWidth() {
            if (Build.VERSION.SDK_INT >= 28 && animSource != null) {
                return Math.max(1, animSource.getIntrinsicWidth());
            }
            return source != null ? Math.max(1, source.getWidth()) : 1;
        }

        private int sourceHeight() {
            if (Build.VERSION.SDK_INT >= 28 && animSource != null) {
                return Math.max(1, animSource.getIntrinsicHeight());
            }
            return source != null ? Math.max(1, source.getHeight()) : 1;
        }

        void resetFit() {
            resetFit(false);
        }

        private void resetFit(boolean useInitialNormalized) {
            if (pillRect.width() <= 0f || pillRect.height() <= 0f) return;
            if (source == null && animSource == null) return;
            int bw = sourceWidth();
            int bh = sourceHeight();
            minScale = Math.max(pillRect.width() / bw, pillRect.height() / bh);
            maxScale = minScale * 6.0f;
            imageMatrix.reset();
            if (useInitialNormalized && (initZoom > 1.001f || Math.abs(initPanX - 0.5f) > 0.005f || Math.abs(initPanY - 0.5f) > 0.005f)) {
                Matrix m = CapsuleImageProcessor.computeCropMatrix(
                        bw, bh, Math.round(pillRect.width()), Math.round(pillRect.height()),
                        initZoom, initPanX, initPanY);
                m.postTranslate(pillRect.left, pillRect.top);
                imageMatrix.set(m);
            } else {
                imageMatrix.setScale(minScale, minScale);
                float dx = pillRect.centerX() - (bw * minScale) * 0.5f;
                float dy = pillRect.centerY() - (bh * minScale) * 0.5f;
                imageMatrix.postTranslate(dx, dy);
            }
            invalidate();
        }

        float extractNormalizedZoom() {
            if (minScale <= 0f) return 1.0f;
            return ConfigManager.clampCropZoom(currentScale() / minScale);
        }

        float extractNormalizedPanX() {
            imageMatrix.getValues(mValues);
            float sc = mValues[Matrix.MSCALE_X];
            float overflowX = Math.max(0f, sourceWidth() * sc - pillRect.width());
            if (overflowX <= 0.5f) return 0.5f;
            return ConfigManager.clampCropPan((pillRect.left - mValues[Matrix.MTRANS_X]) / overflowX);
        }

        float extractNormalizedPanY() {
            imageMatrix.getValues(mValues);
            float sc = mValues[Matrix.MSCALE_X];
            float overflowY = Math.max(0f, sourceHeight() * sc - pillRect.height());
            if (overflowY <= 0.5f) return 0.5f;
            return ConfigManager.clampCropPan((pillRect.top - mValues[Matrix.MTRANS_Y]) / overflowY);
        }

        private float currentScale() {
            imageMatrix.getValues(mValues);
            return mValues[Matrix.MSCALE_X];
        }

        private void clampTranslationToPill() {
            if ((source == null && animSource == null) || pillRect.width() <= 0f) return;
            imageMatrix.getValues(mValues);
            float sc = mValues[Matrix.MSCALE_X];
            if (sc < minScale) {
                float fix = minScale / Math.max(0.0001f, sc);
                imageMatrix.postScale(fix, fix, pillRect.centerX(), pillRect.centerY());
                imageMatrix.getValues(mValues);
                sc = mValues[Matrix.MSCALE_X];
            }
            float bw = sourceWidth() * sc;
            float bh = sourceHeight() * sc;
            float tx = mValues[Matrix.MTRANS_X];
            float ty = mValues[Matrix.MTRANS_Y];

            float minTx = pillRect.right - bw;
            float maxTx = pillRect.left;
            float minTy = pillRect.bottom - bh;
            float maxTy = pillRect.top;

            float clampedTx = Math.max(minTx, Math.min(maxTx, tx));
            float clampedTy = Math.max(minTy, Math.min(maxTy, ty));
            if (Math.abs(clampedTx - tx) > 0.01f || Math.abs(clampedTy - ty) > 0.01f) {
                imageMatrix.postTranslate(clampedTx - tx, clampedTy - ty);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            tapDetector.onTouchEvent(event);
            scaleDetector.onTouchEvent(event);

            int action = event.getActionMasked();
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    activePointerId = event.getPointerId(0);
                    lastX = event.getX();
                    lastY = event.getY();
                    return true;
                case MotionEvent.ACTION_POINTER_UP: {
                    int idx = event.getActionIndex();
                    if (event.getPointerId(idx) == activePointerId) {
                        int newIdx = idx == 0 ? 1 : 0;
                        if (newIdx < event.getPointerCount()) {
                            activePointerId = event.getPointerId(newIdx);
                            lastX = event.getX(newIdx);
                            lastY = event.getY(newIdx);
                        }
                    }
                    return true;
                }
                case MotionEvent.ACTION_MOVE:
                    if (!scaleDetector.isInProgress()) {
                        int idx = event.findPointerIndex(activePointerId);
                        if (idx >= 0) {
                            float x = event.getX(idx);
                            float y = event.getY(idx);
                            imageMatrix.postTranslate(x - lastX, y - lastY);
                            clampTranslationToPill();
                            lastX = x;
                            lastY = y;
                            invalidate();
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    activePointerId = MotionEvent.INVALID_POINTER_ID;
                    return true;
                default:
                    return true;
            }
        }

        @Override
        protected boolean verifyDrawable(Drawable who) {
            return who == animSource || super.verifyDrawable(who);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawColor(0xFF141416);
            if (Build.VERSION.SDK_INT >= 28 && animSource != null) {
                int save = canvas.save();
                try {
                    canvas.concat(imageMatrix);
                    animSource.setBounds(0, 0, sourceWidth(), sourceHeight());
                    animSource.draw(canvas);
                } finally {
                    canvas.restoreToCount(save);
                }
            } else if (source != null && !source.isRecycled()) {
                canvas.drawBitmap(source, imageMatrix, bmpPaint);
            }
            canvas.drawPath(maskPath, maskPaint);
            float pillR = pillRect.height() * 0.5f;
            canvas.drawRoundRect(pillRect, pillR, pillR, borderPaint);

            if (showGuide && pillRect.height() > 0f) {
                float h = pillRect.height();
                float albumSize = h * (56f / 84f);
                float albumMargin = h * (14f / 84f);
                float albumCx = pillRect.left + albumMargin + albumSize * 0.5f;
                float albumCy = pillRect.centerY();
                canvas.drawCircle(albumCx, albumCy, albumSize * 0.5f, guideFillPaint);
                canvas.drawCircle(albumCx, albumCy, albumSize * 0.5f, guidePaint);

                float rightLeft = pillRect.left + albumMargin + albumSize + h * (14f / 84f);
                float rightRight = pillRect.right - h * (18f / 84f);
                if (rightRight > rightLeft + h * 0.4f) {
                    float titleH = h * 0.14f;
                    float titleTop = pillRect.top + h * 0.20f;
                    RectF titleBar = new RectF(rightLeft + h * 0.15f, titleTop, rightRight - h * 0.15f, titleTop + titleH);
                    canvas.drawRoundRect(titleBar, titleH * 0.5f, titleH * 0.5f, guideFillPaint);

                    float btnR = h * 0.11f;
                    float btnCy = pillRect.top + h * 0.60f;
                    float cx = (rightLeft + rightRight) * 0.5f;
                    float step = Math.min(h * 0.46f, (rightRight - rightLeft) * 0.30f);
                    canvas.drawCircle(cx - step, btnCy, btnR, guideFillPaint);
                    canvas.drawCircle(cx, btnCy, btnR * 1.15f, guideFillPaint);
                    canvas.drawCircle(cx + step, btnCy, btnR, guideFillPaint);
                }
            }
        }

        Bitmap renderFramedPillBitmap() {
            return CapsuleImageProcessor.renderCroppedBase(
                    source, imageMatrix,
                    pillRect.left, pillRect.top, pillRect.width(), pillRect.height());
        }
    }
}
