package io.github.tavataan.nowbarcolor;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Unified One UI mini video editor for Shorts:
 * - Live 4:1 pill TextureView preview with 1-finger pan and 2-finger pinch zoom
 * - Interactive thumbnail trim timeline (1s - 10s, default 6s)
 * - 15 / 20 / 24 FPS selector
 * - Transcodes to Animated WebP 480x120 on Apply
 */
final class CapsuleVideoTrimDialog {

    interface Callback {
        void onBaked(CapsuleVideoProcessor.ShortBakeResult result);
    }

    private CapsuleVideoTrimDialog() {
    }

    static void showForUri(
            final Context ctx,
            final Uri uri,
            final String slot,
            final long initialStartMs,
            final long initialEndMs,
            final int initialFps,
            final float initialZoom,
            final float initialPanX,
            final float initialPanY,
            final ExecutorService executor,
            final Callback callback) {
        if (ctx == null || uri == null || executor == null) return;

        final OneUiThemePalette theme = OneUiThemePalette.of(ctx);
        final float density = ctx.getResources().getDisplayMetrics().density;

        final Dialog dialog = new Dialog(ctx);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * density);
        root.setPadding(pad, pad, pad, pad);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.elevatedSurface);
        bg.setCornerRadius(28 * density);
        bg.setStroke(Math.max(1, Math.round(1 * density)), theme.elevatedStroke);
        root.setBackground(bg);

        TextView titleView = new TextView(ctx);
        titleView.setText(I18n.get(ctx, "shorts_editor_title"));
        titleView.setTextColor(theme.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        root.addView(titleView);

        TextView hintView = new TextView(ctx);
        hintView.setText(I18n.get(ctx, "shorts_trim_hint"));
        hintView.setTextColor(theme.textSecondary);
        hintView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        hintView.setPadding(0, Math.round(4 * density), 0, Math.round(12 * density));
        root.addView(hintView);

        // 4:1 Pill preview container
        final FrameLayout previewWrap = new FrameLayout(ctx);
        previewWrap.setClipToOutline(true);
        previewWrap.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int w = view.getWidth();
                int h = view.getHeight();
                outline.setRoundRect(0, 0, w, h, h / 2f);
            }
        });
        GradientDrawable previewBg = new GradientDrawable();
        previewBg.setColor(Color.BLACK);
        previewWrap.setBackground(previewBg);

        final TextureView textureView = new TextureView(ctx);
        previewWrap.addView(textureView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(76 * density));
        previewLp.bottomMargin = Math.round(12 * density);
        root.addView(previewWrap, previewLp);

        // Time range label
        final TextView rangeLabel = new TextView(ctx);
        rangeLabel.setTextColor(theme.textPrimary);
        rangeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        rangeLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        rangeLabel.setGravity(Gravity.CENTER_HORIZONTAL);
        rangeLabel.setPadding(0, 0, 0, Math.round(8 * density));
        root.addView(rangeLabel);

        // Timeline view
        final VideoTrimTimelineView timelineView = new VideoTrimTimelineView(ctx, theme);
        LinearLayout.LayoutParams tlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(58 * density));
        tlLp.bottomMargin = Math.round(14 * density);
        root.addView(timelineView, tlLp);

        // FPS selector row
        LinearLayout fpsRow = new LinearLayout(ctx);
        fpsRow.setOrientation(LinearLayout.HORIZONTAL);
        fpsRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams fpsRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fpsRowLp.bottomMargin = Math.round(14 * density);

        TextView fpsLbl = new TextView(ctx);
        fpsLbl.setText(I18n.get(ctx, "shorts_fps_label"));
        fpsLbl.setTextColor(theme.textSecondary);
        fpsLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        fpsLbl.setPadding(0, 0, Math.round(10 * density), 0);
        fpsRow.addView(fpsLbl);

        final int[] selectedFps = new int[]{CapsuleVideoSpec.clampFps(initialFps)};
        final int[] fpsOptions = new int[]{
                CapsuleVideoSpec.FPS_STANDARD,
                CapsuleVideoSpec.FPS_SMOOTH,
                CapsuleVideoSpec.FPS_MAX
        };
        final Button[] fpsButtons = new Button[fpsOptions.length];
        final Runnable refreshFpsButtons = new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < fpsOptions.length; i++) {
                    boolean active = (fpsOptions[i] == selectedFps[0]);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setCornerRadius(16 * density);
                    gd.setColor(active ? theme.accentBlue : theme.secondarySurface);
                    if (!active) gd.setStroke(Math.max(1, Math.round(1 * density)), theme.secondaryStroke);
                    fpsButtons[i].setBackground(gd);
                    fpsButtons[i].setTextColor(active ? Color.WHITE : theme.textPrimary);
                }
            }
        };
        for (int i = 0; i < fpsOptions.length; i++) {
            final int fpsVal = fpsOptions[i];
            Button b = new Button(ctx);
            b.setAllCaps(false);
            b.setText(fpsVal + " fps");
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            b.setPadding(Math.round(8 * density), 0, Math.round(8 * density), 0);
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedFps[0] = fpsVal;
                    refreshFpsButtons.run();
                }
            });
            fpsButtons[i] = b;
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, Math.round(34 * density), 1f);
            if (i > 0) bLp.leftMargin = Math.round(6 * density);
            fpsRow.addView(b, bLp);
        }
        refreshFpsButtons.run();
        root.addView(fpsRow, fpsRowLp);

        // Baking progress row (hidden until Apply)
        final LinearLayout progressRow = new LinearLayout(ctx);
        progressRow.setOrientation(LinearLayout.VERTICAL);
        progressRow.setVisibility(View.GONE);
        final ProgressBar progressBar = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressRow.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextView progressText = new TextView(ctx);
        progressText.setText(I18n.get(ctx, "shorts_baking_progress"));
        progressText.setTextColor(theme.textSecondary);
        progressText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        progressText.setGravity(Gravity.CENTER_HORIZONTAL);
        progressText.setPadding(0, Math.round(4 * density), 0, Math.round(8 * density));
        progressRow.addView(progressText);
        root.addView(progressRow);

        // Bottom Cancel / Apply buttons
        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        final Button cancelBtn = new Button(ctx);
        cancelBtn.setAllCaps(false);
        cancelBtn.setText(I18n.get(ctx, "cancel"));
        cancelBtn.setTextColor(theme.textPrimary);
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        GradientDrawable cancelBg = new GradientDrawable();
        cancelBg.setColor(theme.secondarySurface);
        cancelBg.setCornerRadius(22 * density);
        cancelBtn.setBackground(cancelBg);

        final Button applyBtn = new Button(ctx);
        applyBtn.setAllCaps(false);
        applyBtn.setText(I18n.get(ctx, "apply"));
        applyBtn.setTextColor(Color.WHITE);
        applyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        applyBtn.setEnabled(false);
        GradientDrawable applyBg = new GradientDrawable();
        applyBg.setColor(theme.accentBlue);
        applyBg.setCornerRadius(22 * density);
        applyBtn.setBackground(applyBg);

        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, Math.round(44 * density), 1f);
        cLp.rightMargin = Math.round(8 * density);
        btnRow.addView(cancelBtn, cLp);
        btnRow.addView(applyBtn, new LinearLayout.LayoutParams(0, Math.round(44 * density), 1f));
        root.addView(btnRow);

        dialog.setContentView(root);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            OneUiWindowLayoutSpec layoutSpec = OneUiWindowLayoutSpec.fromContext(ctx);
            int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
            int dialogW = layoutSpec.dialogMaxWidthDp > 0
                    ? Math.min(Math.round(layoutSpec.dialogMaxWidthDp * density), Math.round(screenW * 0.94f))
                    : Math.round(screenW * 0.94f);
            dialog.getWindow().setLayout(dialogW, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        // Mutable editor state
        final float[] cropZoom = new float[]{ConfigManager.clampCropZoom(initialZoom)};
        final float[] cropPanX = new float[]{ConfigManager.clampCropPan(initialPanX)};
        final float[] cropPanY = new float[]{ConfigManager.clampCropPan(initialPanY)};
        final long[] trimStart = new long[]{Math.max(0L, initialStartMs)};
        final long[] trimEnd = new long[]{Math.max(0L, initialEndMs)};
        final long[] videoDur = new long[]{0L};
        final int[] videoW = new int[]{0};
        final int[] videoH = new int[]{0};
        final AtomicBoolean closed = new AtomicBoolean(false);
        final AtomicBoolean bakingCancel = new AtomicBoolean(false);
        final MediaPlayer[] playerHolder = new MediaPlayer[1];
        final Surface[] surfaceHolder = new Surface[1];
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final boolean[] isDraggingTimeline = new boolean[]{false};
        final boolean[] isSeeking = new boolean[]{false};
        final long[] seekStartedAtMs = new long[]{0L};
        final long[] lastScrubSeekMs = new long[]{0L};

        final Runnable updateRangeLabel = new Runnable() {
            @Override
            public void run() {
                long s = trimStart[0];
                long e = trimEnd[0];
                float durSec = Math.max(0.1f, (e - s) / 1000f);
                rangeLabel.setText(String.format(Locale.US, "%s  –  %s  ·  %.1fs",
                        formatTimeTenths(s), formatTimeTenths(e), durSec));
            }
        };

        final Runnable updateTextureTransform = new Runnable() {
            @Override
            public void run() {
                int vw = textureView.getWidth();
                int vh = textureView.getHeight();
                if (vw <= 0 || vh <= 0 || videoW[0] <= 0 || videoH[0] <= 0) return;

                float[] uv = CapsuleVideoSpec.computeCenterCropUvRect(
                        videoW[0], videoH[0], cropZoom[0], cropPanX[0], cropPanY[0]);
                float spanU = Math.max(0.01f, uv[2] - uv[0]);
                float spanV = Math.max(0.01f, uv[3] - uv[1]);

                float scaleX = 1f / spanU;
                float scaleY = 1f / spanV;
                float transX = -uv[0] * vw * scaleX;
                float transY = -uv[1] * vh * scaleY;

                Matrix m = new Matrix();
                m.setScale(scaleX, scaleY);
                m.postTranslate(transX, transY);
                textureView.setTransform(m);
            }
        };

        // Pan & pinch-zoom gesture on preview
        final ScaleGestureDetector scaleDetector = new ScaleGestureDetector(
                ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                cropZoom[0] = ConfigManager.clampCropZoom(cropZoom[0] * detector.getScaleFactor());
                updateTextureTransform.run();
                return true;
            }
        });
        final float[] lastTouch = new float[2];
        final boolean[] draggingPreview = new boolean[1];
        previewWrap.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                scaleDetector.onTouchEvent(event);
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    lastTouch[0] = event.getX();
                    lastTouch[1] = event.getY();
                    draggingPreview[0] = true;
                } else if (action == MotionEvent.ACTION_MOVE && draggingPreview[0]
                        && !scaleDetector.isInProgress() && event.getPointerCount() == 1) {
                    float dx = event.getX() - lastTouch[0];
                    float dy = event.getY() - lastTouch[1];
                    lastTouch[0] = event.getX();
                    lastTouch[1] = event.getY();
                    float w = Math.max(1f, v.getWidth());
                    float h = Math.max(1f, v.getHeight());
                    cropPanX[0] = ConfigManager.clampCropPan(cropPanX[0] - (dx / (w * cropZoom[0])));
                    cropPanY[0] = ConfigManager.clampCropPan(cropPanY[0] - (dy / (h * cropZoom[0])));
                    updateTextureTransform.run();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    draggingPreview[0] = false;
                }
                return true;
            }
        });

        timelineView.setListener(new VideoTrimTimelineView.Listener() {
            @Override
            public void onRangeChanged(long startMs, long endMs, boolean fromUser) {
                trimStart[0] = startMs;
                trimEnd[0] = endMs;
                updateRangeLabel.run();
                if (fromUser) {
                    isDraggingTimeline[0] = true;
                    MediaPlayer mp = playerHolder[0];
                    if (mp != null) {
                        long now = SystemClock.uptimeMillis();
                        if ((!isSeeking[0] || (now - seekStartedAtMs[0]) >= 600L)
                                && (now - lastScrubSeekMs[0]) >= 120L) {
                            lastScrubSeekMs[0] = now;
                            seekPlayerExact(mp, startMs, isSeeking, seekStartedAtMs);
                        }
                    }
                }
            }

            @Override
            public void onDragEnd() {
                isDraggingTimeline[0] = false;
                MediaPlayer mp = playerHolder[0];
                if (mp != null && !closed.get()) {
                    seekPlayerExact(mp, trimStart[0], isSeeking, seekStartedAtMs);
                }
            }
        });

        final Runnable loopTicker = new Runnable() {
            @Override
            public void run() {
                if (closed.get()) return;
                MediaPlayer mp = playerHolder[0];
                if (mp != null && !isDraggingTimeline[0]) {
                    long now = SystemClock.uptimeMillis();
                    if (!isSeeking[0] || (now - seekStartedAtMs[0]) >= 1500L) {
                        isSeeking[0] = false;
                        try {
                            if (mp.isPlaying()) {
                                int pos = mp.getCurrentPosition();
                                if (pos >= trimEnd[0]) {
                                    seekPlayerExact(mp, trimStart[0], isSeeking, seekStartedAtMs);
                                    pos = (int) trimStart[0];
                                }
                                long clampedPlayhead = Math.max(trimStart[0], Math.min(trimEnd[0], pos));
                                timelineView.setPlayheadMs(clampedPlayhead);
                            }
                        } catch (Throwable ignored) {}
                    }
                }
                mainHandler.postDelayed(this, 60L);
            }
        };

        textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture st, int width, int height) {
                if (closed.get()) return;
                surfaceHolder[0] = new Surface(st);
                MediaPlayer mp = new MediaPlayer();
                playerHolder[0] = mp;
                try {
                    mp.setDataSource(ctx, uri);
                    mp.setSurface(surfaceHolder[0]);
                    mp.setVolume(0f, 0f);
                    mp.setLooping(false);
                    mp.setOnSeekCompleteListener(new MediaPlayer.OnSeekCompleteListener() {
                        @Override
                        public void onSeekComplete(MediaPlayer player) {
                            isSeeking[0] = false;
                            if (!closed.get() && !isDraggingTimeline[0]) {
                                try {
                                    if (!player.isPlaying()) {
                                        player.start();
                                    }
                                } catch (Throwable ignored) {}
                            }
                        }
                    });
                    mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                        @Override
                        public void onPrepared(MediaPlayer player) {
                            if (closed.get()) return;
                            try {
                                seekPlayerExact(player, trimStart[0], isSeeking, seekStartedAtMs);
                                player.start();
                                updateTextureTransform.run();
                                mainHandler.post(loopTicker);
                            } catch (Throwable ignored) {}
                        }
                    });
                    mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                        @Override
                        public void onCompletion(MediaPlayer player) {
                            if (closed.get()) return;
                            try {
                                seekPlayerExact(player, trimStart[0], isSeeking, seekStartedAtMs);
                                player.start();
                            } catch (Throwable ignored) {}
                        }
                    });
                    mp.prepareAsync();
                } catch (Throwable ignored) {}
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture st, int width, int height) {
                updateTextureTransform.run();
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                if (playerHolder[0] != null) {
                    try { playerHolder[0].release(); } catch (Throwable ignored) {}
                    playerHolder[0] = null;
                }
                if (surfaceHolder[0] != null) {
                    try { surfaceHolder[0].release(); } catch (Throwable ignored) {}
                    surfaceHolder[0] = null;
                }
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture st) {
            }
        });

        // Probe video + load timeline thumbnails in background
        executor.execute(new Runnable() {
            @Override
            public void run() {
                final CapsuleVideoProcessor.VideoProbe probe = CapsuleVideoProcessor.probeVideo(ctx, uri);
                final List<Bitmap> thumbs = probe.valid
                        ? CapsuleVideoProcessor.extractTimelineThumbnails(ctx, uri, 7, 96, 96)
                        : null;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (closed.get()) {
                            if (thumbs != null) {
                                for (Bitmap b : thumbs) if (b != null && !b.isRecycled()) b.recycle();
                            }
                            return;
                        }
                        if (!probe.valid) {
                            Toast.makeText(ctx, I18n.get(ctx, "shorts_error_decode"), Toast.LENGTH_SHORT).show();
                            dialog.dismiss();
                            return;
                        }
                        videoDur[0] = probe.durationMs;
                        videoW[0] = probe.displayWidth;
                        videoH[0] = probe.displayHeight;
                        long[] clamped = CapsuleVideoSpec.clampTrimRange(
                                trimStart[0], trimEnd[0], probe.durationMs);
                        trimStart[0] = clamped[0];
                        trimEnd[0] = clamped[1];
                        timelineView.setData(probe.durationMs, clamped[0], clamped[1], thumbs);
                        updateRangeLabel.run();
                        updateTextureTransform.run();
                        applyBtn.setEnabled(true);
                    }
                });
            }
        });

        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bakingCancel.set(true);
                dialog.dismiss();
            }
        });

        applyBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                applyBtn.setEnabled(false);
                timelineView.setEnabled(false);
                previewWrap.setEnabled(false);
                progressRow.setVisibility(View.VISIBLE);
                if (playerHolder[0] != null) {
                    try { playerHolder[0].pause(); } catch (Throwable ignored) {}
                }
                final long sMs = trimStart[0];
                final long eMs = trimEnd[0];
                final int fps = selectedFps[0];
                final float z = cropZoom[0];
                final float px = cropPanX[0];
                final float py = cropPanY[0];

                executor.execute(new Runnable() {
                    @Override
                    public void run() {
                        final CapsuleVideoProcessor.ShortBakeResult res = CapsuleVideoProcessor.bakeShortToSlot(
                                ctx, uri, slot, sMs, eMs, fps, z, px, py, bakingCancel,
                                new CapsuleVideoProcessor.ProgressListener() {
                                    @Override
                                    public void onProgress(final int percent) {
                                        mainHandler.post(new Runnable() {
                                            @Override
                                            public void run() {
                                                if (!closed.get()) {
                                                    progressBar.setProgress(percent);
                                                }
                                            }
                                        });
                                    }
                                });
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (closed.get() || bakingCancel.get()) return;
                                if (res == null) {
                                    progressRow.setVisibility(View.GONE);
                                    applyBtn.setEnabled(true);
                                    timelineView.setEnabled(true);
                                    previewWrap.setEnabled(true);
                                    Toast.makeText(ctx, I18n.get(ctx, "shorts_error_decode"), Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                dialog.dismiss();
                                if (callback != null) {
                                    callback.onBaked(res);
                                }
                            }
                        });
                    }
                });
            }
        });

        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                closed.set(true);
                bakingCancel.set(true);
                mainHandler.removeCallbacks(loopTicker);
                if (playerHolder[0] != null) {
                    try { playerHolder[0].release(); } catch (Throwable ignored) {}
                    playerHolder[0] = null;
                }
                if (surfaceHolder[0] != null) {
                    try { surfaceHolder[0].release(); } catch (Throwable ignored) {}
                    surfaceHolder[0] = null;
                }
                timelineView.recycleThumbnails();
            }
        });

        dialog.show();
    }

    private static void seekPlayerExact(
            MediaPlayer mp, long targetMs, boolean[] isSeeking, long[] seekStartedAtMs) {
        if (mp == null) return;
        try {
            isSeeking[0] = true;
            seekStartedAtMs[0] = SystemClock.uptimeMillis();
            mp.seekTo(Math.max(0L, targetMs), MediaPlayer.SEEK_CLOSEST);
        } catch (Throwable t) {
            isSeeking[0] = false;
        }
    }

    private static String formatTimeTenths(long ms) {
        long clamped = Math.max(0L, ms);
        long totalSec = clamped / 1000L;
        long tenths = (clamped % 1000L) / 100L;
        long mins = totalSec / 60L;
        long secs = totalSec % 60L;
        return String.format(Locale.US, "%d:%02d.%d", mins, secs, tenths);
    }

    /**
     * Single-Canvas trim timeline with async thumbnail strip, draggable handles,
     * draggable range window (1s - 10s), and live playhead indicator.
     */
    private static final class VideoTrimTimelineView extends View {
        interface Listener {
            void onRangeChanged(long startMs, long endMs, boolean fromUser);
            void onDragEnd();
        }

        private static final int MODE_NONE = 0;
        private static final int MODE_LEFT = 1;
        private static final int MODE_RIGHT = 2;
        private static final int MODE_WINDOW = 3;

        private final OneUiThemePalette theme;
        private final float density;
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint dimPaint = new Paint();
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint playheadPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect srcRect = new Rect();
        private final RectF dstRect = new RectF();
        private final RectF selRect = new RectF();

        private List<Bitmap> thumbnails;
        private long durationMs = 0L;
        private long startMs = 0L;
        private long endMs = 0L;
        private long playheadMs = 0L;
        private Listener listener;
        private int dragMode = MODE_NONE;
        private float downX = 0f;
        private long downStartMs = 0L;
        private long downEndMs = 0L;

        VideoTrimTimelineView(Context ctx, OneUiThemePalette theme) {
            super(ctx);
            this.theme = theme;
            this.density = ctx.getResources().getDisplayMetrics().density;
            dimPaint.setColor(0x99000000);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(2.5f * density);
            borderPaint.setColor(theme.accentBlue);
            handlePaint.setColor(theme.accentBlue);
            playheadPaint.setColor(Color.WHITE);
            playheadPaint.setStrokeWidth(2f * density);
        }

        void setListener(Listener listener) {
            this.listener = listener;
        }

        void setData(long durationMs, long startMs, long endMs, List<Bitmap> thumbs) {
            recycleThumbnails();
            this.durationMs = Math.max(1L, durationMs);
            this.startMs = startMs;
            this.endMs = endMs;
            this.playheadMs = startMs;
            this.thumbnails = thumbs;
            invalidate();
        }

        void setPlayheadMs(long posMs) {
            this.playheadMs = posMs;
            invalidate();
        }

        void recycleThumbnails() {
            if (thumbnails != null) {
                for (Bitmap b : thumbnails) {
                    if (b != null && !b.isRecycled()) b.recycle();
                }
                thumbnails = null;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float padX = 12 * density;
            float trackL = padX;
            float trackR = w - padX;
            float trackW = Math.max(1f, trackR - trackL);
            float trackT = 4 * density;
            float trackB = h - 4 * density;

            if (thumbnails != null && !thumbnails.isEmpty()) {
                int count = thumbnails.size();
                float cellW = trackW / count;
                for (int i = 0; i < count; i++) {
                    Bitmap b = thumbnails.get(i);
                    if (b == null || b.isRecycled()) continue;
                    srcRect.set(0, 0, b.getWidth(), b.getHeight());
                    dstRect.set(trackL + i * cellW, trackT, trackL + (i + 1) * cellW, trackB);
                    canvas.drawBitmap(b, srcRect, dstRect, thumbPaint);
                }
            } else {
                dimPaint.setColor(theme.secondarySurface);
                canvas.drawRoundRect(trackL, trackT, trackR, trackB, 8 * density, 8 * density, dimPaint);
                dimPaint.setColor(0x99000000);
            }

            if (durationMs <= 0L) return;

            float selL = trackL + (startMs / (float) durationMs) * trackW;
            float selR = trackL + (endMs / (float) durationMs) * trackW;

            if (selL > trackL) {
                canvas.drawRect(trackL, trackT, selL, trackB, dimPaint);
            }
            if (selR < trackR) {
                canvas.drawRect(selR, trackT, trackR, trackB, dimPaint);
            }

            selRect.set(selL, trackT, selR, trackB);
            canvas.drawRect(selRect, borderPaint);

            float handleW = 10 * density;
            canvas.drawRoundRect(selL - handleW / 2f, trackT, selL + handleW / 2f, trackB,
                    4 * density, 4 * density, handlePaint);
            canvas.drawRoundRect(selR - handleW / 2f, trackT, selR + handleW / 2f, trackB,
                    4 * density, 4 * density, handlePaint);

            if (playheadMs >= startMs && playheadMs <= endMs) {
                float px = trackL + (playheadMs / (float) durationMs) * trackW;
                canvas.drawLine(px, trackT, px, trackB, playheadPaint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!isEnabled() || durationMs <= 0L) return false;
            float padX = 12 * density;
            float trackL = padX;
            float trackR = getWidth() - padX;
            float trackW = Math.max(1f, trackR - trackL);
            float selL = trackL + (startMs / (float) durationMs) * trackW;
            float selR = trackL + (endMs / (float) durationMs) * trackW;

            int action = event.getActionMasked();
            float x = event.getX();

            if (action == MotionEvent.ACTION_DOWN) {
                float hitSlop = 22 * density;
                downX = x;
                downStartMs = startMs;
                downEndMs = endMs;
                if (Math.abs(x - selL) <= hitSlop) {
                    dragMode = MODE_LEFT;
                } else if (Math.abs(x - selR) <= hitSlop) {
                    dragMode = MODE_RIGHT;
                } else if (x > selL && x < selR) {
                    dragMode = MODE_WINDOW;
                } else {
                    dragMode = MODE_NONE;
                }
                return dragMode != MODE_NONE;
            } else if (action == MotionEvent.ACTION_MOVE && dragMode != MODE_NONE) {
                long deltaMs = Math.round(((x - downX) / trackW) * durationMs);
                long minSpan = Math.min(CapsuleVideoSpec.MIN_DURATION_MS, durationMs);
                long maxSpan = Math.min(CapsuleVideoSpec.MAX_DURATION_MS, durationMs);
                long newS = downStartMs;
                long newE = downEndMs;

                if (dragMode == MODE_LEFT) {
                    newS = Math.max(0L, Math.min(downEndMs - minSpan, downStartMs + deltaMs));
                    if (newE - newS > maxSpan) {
                        newE = newS + maxSpan;
                    }
                } else if (dragMode == MODE_RIGHT) {
                    newE = Math.min(durationMs, Math.max(downStartMs + minSpan, downEndMs + deltaMs));
                    if (newE - newS > maxSpan) {
                        newS = newE - maxSpan;
                    }
                } else if (dragMode == MODE_WINDOW) {
                    long span = downEndMs - downStartMs;
                    newS = Math.max(0L, Math.min(durationMs - span, downStartMs + deltaMs));
                    newE = newS + span;
                }
                if (newS != startMs || newE != endMs) {
                    startMs = newS;
                    endMs = newE;
                    invalidate();
                    if (listener != null) {
                        listener.onRangeChanged(startMs, endMs, true);
                    }
                }
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                boolean wasDragging = (dragMode != MODE_NONE);
                dragMode = MODE_NONE;
                if (wasDragging && listener != null) {
                    listener.onDragEnd();
                }
                return true;
            }
            return super.onTouchEvent(event);
        }
    }
}
