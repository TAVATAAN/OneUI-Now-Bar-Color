package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Companion app UI card for background Synced Lyrics on the Media Now Bar capsule.
 */
final class LyricsPanelHelper {

    interface HostCallbacks {
        ConfigManager.Config getConfig();
        void onLivePreviewChanged();
        void onCommitChanged();
        void onOpenIgnoredApps();
    }

    private final Context ctx;
    private final HostCallbacks host;
    private final float density;
    private final OneUiThemePalette palette;

    private LockableCardLayout rootCard;
    private OneUISwitch enableSwitch;
    private OneUISwitch hideTitleSwitch;
    private OneUISwitch hideControlsSwitch;
    private LinearLayout bodyContainer;
    private final Button[] styleButtons = new Button[LyricsBackgroundRenderer.PRESET_COUNT];
    private SeekBar bgOpacitySeek;
    private TextView bgOpacityValue;
    private SeekBar offsetSeek;
    private TextView offsetValue;
    private Button pauseShowTitleBtn;
    private Button pauseKeepLyricBtn;
    private OneUISwitch instrumentalSwitch;
    private OneUISwitch animSwitch;
    private OneUISwitch plainFallbackSwitch;
    private TextView ignoredAppsSubTv;
    private Button clearCacheBtn;
    private TextView cacheStatsTv;

    private boolean updatingUi = false;

    LyricsPanelHelper(Context ctx, HostCallbacks host) {
        this.ctx = ctx;
        this.host = host;
        this.density = ctx.getResources().getDisplayMetrics().density;
        this.palette = OneUiThemePalette.of(ctx);
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private GradientDrawable roundRect(int fill, int radiusDp, int strokeWidthPx, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        if (strokeWidthPx > 0) {
            d.setStroke(strokeWidthPx, strokeColor);
        }
        return d;
    }

    void setLocked(boolean locked) {
        if (rootCard != null) {
            rootCard.setLocked(locked, palette, dp(22));
        }
    }

    View buildCard() {
        LockableCardLayout card = new LockableCardLayout(ctx);
        rootCard = card;
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setLocked(false, palette, dp(22));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(14);
        card.setLayoutParams(cardLp);

        TextView secTitle = new TextView(ctx);
        secTitle.setText(I18n.get(ctx, "sec_synced_lyrics"));
        secTitle.setTextColor(palette.isDark ? 0xFF82B1FF : palette.accentBlue);
        secTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        secTitle.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(secTitle);

        // Master Switch Row
        LinearLayout headerRow = new LinearLayout(ctx);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hrLp.topMargin = dp(8);
        headerRow.setLayoutParams(hrLp);

        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPadding(0, 0, dp(12), 0);

        TextView title = new TextView(ctx);
        title.setText(I18n.get(ctx, "lyrics_enable_title"));
        title.setTextColor(palette.textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleCol.addView(title);

        TextView sub = new TextView(ctx);
        sub.setText(I18n.get(ctx, "lyrics_enable_sub"));
        sub.setTextColor(palette.textSecondary);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setPadding(0, dp(2), 0, 0);
        titleCol.addView(sub);

        headerRow.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        enableSwitch = new OneUISwitch(ctx);
        enableSwitch.setOnCheckedChangeListener(new OneUISwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                if (updatingUi) return;
                ConfigManager.Config cfg = host.getConfig();
                cfg.lyricsEnabled = isChecked;
                if (!isChecked) {
                    cfg.hideMediaTitle = false;
                    cfg.hideMediaControls = false;
                }
                syncFromConfig();
                host.onCommitChanged();
            }
        });
        headerRow.addView(enableSwitch);
        headerRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ConfigManager.Config cfg = host.getConfig();
                cfg.lyricsEnabled = !cfg.lyricsEnabled;
                if (!cfg.lyricsEnabled) {
                    cfg.hideMediaTitle = false;
                    cfg.hideMediaControls = false;
                }
                syncFromConfig();
                host.onCommitChanged();
            }
        });
        card.addView(headerRow);

        bodyContainer = new LinearLayout(ctx);
        bodyContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(12);
        card.addView(bodyContainer, bodyLp);

        // Foreground Visibility Switches (only visible when Synced Lyrics is enabled)
        hideTitleSwitch = addToggleRow(
                bodyContainer,
                I18n.get(ctx, "hide_media_title_title"),
                I18n.get(ctx, "hide_media_title_sub"),
                new OneUISwitch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                        if (updatingUi) return;
                        host.getConfig().hideMediaTitle = isChecked;
                        host.onCommitChanged();
                    }
                });
        hideControlsSwitch = addToggleRow(
                bodyContainer,
                I18n.get(ctx, "hide_media_controls_title"),
                I18n.get(ctx, "hide_media_controls_sub"),
                new OneUISwitch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                        if (updatingUi) return;
                        host.getConfig().hideMediaControls = isChecked;
                        host.onCommitChanged();
                    }
                });

        // 1. Background Style Preset Carousel (6 presets)
        bodyContainer.addView(makeLabel(I18n.get(ctx, "lyrics_style_title")));
        HorizontalScrollView styleScroll = new HorizontalScrollView(ctx);
        styleScroll.setHorizontalScrollBarEnabled(false);
        styleScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout styleRow = new LinearLayout(ctx);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < LyricsBackgroundRenderer.PRESET_COUNT; i++) {
            final int presetId = i;
            Button btn = makeChipButton(I18n.get(ctx, LyricsBackgroundRenderer.i18nKeyForPreset(i)));
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    host.getConfig().lyricsStylePreset = presetId;
                    syncFromConfig();
                    host.onCommitChanged();
                }
            });
            styleButtons[i] = btn;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            if (i > 0) lp.leftMargin = dp(6);
            styleRow.addView(btn, lp);
        }
        styleScroll.addView(styleRow);
        LinearLayout.LayoutParams ssLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ssLp.topMargin = dp(6);
        ssLp.bottomMargin = dp(12);
        bodyContainer.addView(styleScroll, ssLp);

        // 2. Background Lyrics Opacity (10% .. 75%, default 32%)
        LinearLayout opHdr = new LinearLayout(ctx);
        opHdr.setOrientation(LinearLayout.HORIZONTAL);
        opHdr.setGravity(Gravity.CENTER_VERTICAL);
        opHdr.addView(makeLabel(I18n.get(ctx, "lyrics_bg_opacity_title")),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bgOpacityValue = new TextView(ctx);
        bgOpacityValue.setTextColor(palette.isDark ? 0xFF82B1FF : palette.accentBlue);
        bgOpacityValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        bgOpacityValue.setTypeface(Typeface.DEFAULT_BOLD);
        opHdr.addView(bgOpacityValue);
        bodyContainer.addView(opHdr);

        bgOpacitySeek = new SeekBar(ctx);
        bgOpacitySeek.setMax(LyricsBackgroundRenderer.MAX_BG_OPACITY - LyricsBackgroundRenderer.MIN_BG_OPACITY);
        bgOpacitySeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingUi) return;
                int op = LyricsBackgroundRenderer.clampBgOpacity(LyricsBackgroundRenderer.MIN_BG_OPACITY + progress);
                host.getConfig().lyricsBgOpacity = op;
                bgOpacityValue.setText(op + "%");
                if (fromUser) host.onLivePreviewChanged();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { host.onCommitChanged(); }
        });
        LinearLayout.LayoutParams bosLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bosLp.topMargin = dp(4);
        bosLp.bottomMargin = dp(12);
        bodyContainer.addView(bgOpacitySeek, bosLp);

        // 3. Sync Offset (-2.0s .. +2.0s, step 0.1s)
        LinearLayout offHdr = new LinearLayout(ctx);
        offHdr.setOrientation(LinearLayout.HORIZONTAL);
        offHdr.setGravity(Gravity.CENTER_VERTICAL);
        offHdr.addView(makeLabel(I18n.get(ctx, "lyrics_offset_title")),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        offsetValue = new TextView(ctx);
        offsetValue.setTextColor(palette.isDark ? 0xFF82B1FF : palette.accentBlue);
        offsetValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        offsetValue.setTypeface(Typeface.DEFAULT_BOLD);
        offHdr.addView(offsetValue);
        bodyContainer.addView(offHdr);

        offsetSeek = new SeekBar(ctx);
        offsetSeek.setMax(40);
        offsetSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingUi) return;
                int offsetMs = (progress - 20) * 100;
                host.getConfig().lyricsOffsetMs = offsetMs;
                offsetValue.setText(formatOffset(offsetMs));
                if (fromUser) host.onLivePreviewChanged();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { host.onCommitChanged(); }
        });
        LinearLayout.LayoutParams osLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        osLp.topMargin = dp(4);
        osLp.bottomMargin = dp(12);
        bodyContainer.addView(offsetSeek, osLp);

        // 4. Pause Behavior
        bodyContainer.addView(makeLabel(I18n.get(ctx, "lyrics_pause_title")));
        LinearLayout pauseRow = new LinearLayout(ctx);
        pauseRow.setOrientation(LinearLayout.HORIZONTAL);
        pauseShowTitleBtn = makeChipButton(I18n.get(ctx, "lyrics_pause_show_title"));
        pauseShowTitleBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.getConfig().lyricsPauseBehavior = 0;
                syncFromConfig();
                host.onCommitChanged();
            }
        });
        pauseKeepLyricBtn = makeChipButton(I18n.get(ctx, "lyrics_pause_keep_lyric"));
        pauseKeepLyricBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.getConfig().lyricsPauseBehavior = 1;
                syncFromConfig();
                host.onCommitChanged();
            }
        });
        pauseRow.addView(pauseShowTitleBtn, new LinearLayout.LayoutParams(0, dp(38), 1f));
        LinearLayout.LayoutParams pkLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        pkLp.leftMargin = dp(8);
        pauseRow.addView(pauseKeepLyricBtn, pkLp);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.topMargin = dp(6);
        prLp.bottomMargin = dp(12);
        bodyContainer.addView(pauseRow, prLp);

        // 5. Instrumental Switch
        instrumentalSwitch = addToggleRow(
                bodyContainer,
                I18n.get(ctx, "lyrics_instrumental_title"),
                I18n.get(ctx, "lyrics_instrumental_sub"),
                new OneUISwitch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                        if (updatingUi) return;
                        host.getConfig().lyricsShowTitleOnInstrumental = isChecked;
                        host.onCommitChanged();
                    }
                });

        // 6. Animate Transitions Switch
        animSwitch = addToggleRow(
                bodyContainer,
                I18n.get(ctx, "lyrics_anim_title"),
                I18n.get(ctx, "lyrics_anim_sub"),
                new OneUISwitch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                        if (updatingUi) return;
                        host.getConfig().lyricsAnimateTransitions = isChecked;
                        host.onCommitChanged();
                    }
                });

        // 6b. Plain Lyrics Fallback Switch
        plainFallbackSwitch = addToggleRow(
                bodyContainer,
                I18n.get(ctx, "lyrics_plain_fallback_title"),
                I18n.get(ctx, "lyrics_plain_fallback_desc"),
                new OneUISwitch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                        if (updatingUi) return;
                        host.getConfig().allowPlainLyricsFallback = isChecked;
                        host.onCommitChanged();
                    }
                });

        // 6c. Ignored Apps Sub-screen Navigation Row
        LinearLayout ignoredRow = new LinearLayout(ctx);
        ignoredRow.setOrientation(LinearLayout.HORIZONTAL);
        ignoredRow.setGravity(Gravity.CENTER_VERTICAL);
        ignoredRow.setPadding(dp(12), dp(11), dp(12), dp(11));
        GradientDrawable ignoredBg = roundRect(
                palette.isDark ? 0xFF1E1E22 : palette.secondarySurface,
                16, 1,
                palette.isDark ? 0xFF303036 : palette.secondaryStroke);
        ignoredRow.setBackground(new RippleDrawable(
                ColorStateList.valueOf(palette.rippleColor),
                ignoredBg,
                roundRect(0xFFFFFFFF, 16, 0, 0)));

        LinearLayout ignoredCol = new LinearLayout(ctx);
        ignoredCol.setOrientation(LinearLayout.VERTICAL);
        ignoredCol.setPadding(0, 0, dp(10), 0);

        TextView ignoredTitleTv = new TextView(ctx);
        ignoredTitleTv.setText(I18n.get(ctx, "lyrics_ignored_apps_title"));
        ignoredTitleTv.setTextColor(palette.textPrimary);
        ignoredTitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        ignoredTitleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        ignoredCol.addView(ignoredTitleTv);

        ignoredAppsSubTv = new TextView(ctx);
        ignoredAppsSubTv.setTextColor(palette.textSecondary);
        ignoredAppsSubTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        ignoredAppsSubTv.setPadding(0, dp(2), 0, 0);
        ignoredCol.addView(ignoredAppsSubTv);

        ignoredRow.addView(ignoredCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View navChevron = new View(ctx);
        navChevron.setBackground(new ForwardChevronDrawable(density, palette.textSecondary));
        ignoredRow.addView(navChevron, new LinearLayout.LayoutParams(dp(18), dp(18)));

        ignoredRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (host != null) {
                    host.onOpenIgnoredApps();
                }
            }
        });
        LinearLayout.LayoutParams igLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        igLp.topMargin = dp(8);
        igLp.bottomMargin = dp(4);
        bodyContainer.addView(ignoredRow, igLp);

        // 7. Cache Clear Row + Stats
        LinearLayout cacheRow = new LinearLayout(ctx);
        cacheRow.setOrientation(LinearLayout.HORIZONTAL);
        cacheRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crLp.topMargin = dp(10);

        cacheStatsTv = new TextView(ctx);
        cacheStatsTv.setTextColor(palette.textSecondary);
        cacheStatsTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        cacheRow.addView(cacheStatsTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        clearCacheBtn = makeChipButton(I18n.get(ctx, "lyrics_clear_cache_btn"));
        styleChip(clearCacheBtn, false);
        clearCacheBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                LyricsCache.clearAll(ctx);
                refreshCacheStats();
                Toast.makeText(ctx, I18n.get(ctx, "lyrics_cache_cleared"), Toast.LENGTH_SHORT).show();
            }
        });
        cacheRow.addView(clearCacheBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)));
        bodyContainer.addView(cacheRow, crLp);

        syncFromConfig();
        return card;
    }

    private OneUISwitch addToggleRow(
            LinearLayout parent, String titleText, String subText,
            OneUISwitch.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(6);
        rlp.bottomMargin = dp(6);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 0, dp(10), 0);

        TextView t = new TextView(ctx);
        t.setText(titleText);
        t.setTextColor(palette.textPrimary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        col.addView(t);

        TextView s = new TextView(ctx);
        s.setText(subText);
        s.setTextColor(palette.textSecondary);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        col.addView(s);

        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final OneUISwitch sw = new OneUISwitch(ctx);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.toggleFromUser();
            }
        });
        parent.addView(row, rlp);
        return sw;
    }

    private TextView makeLabel(String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(palette.textPrimary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        return tv;
    }

    private Button makeChipButton(String text) {
        Button b = new Button(ctx);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        b.setPadding(dp(12), dp(4), dp(12), dp(4));
        b.setMinimumHeight(0);
        b.setMinHeight(0);
        b.setMinWidth(0);
        b.setMaxLines(1);
        b.setEllipsize(TextUtils.TruncateAt.END);
        return b;
    }

    private void styleChip(Button btn, boolean selected) {
        if (btn == null) return;
        btn.setTextColor(selected ? 0xFFFFFFFF : palette.textSecondary);
        btn.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
        btn.setBackground(roundRect(
                selected ? 0xFF1477FF : palette.secondarySurface,
                12,
                1,
                selected ? 0xFF3367B8 : palette.secondaryStroke));
    }

    private static String formatOffset(int offsetMs) {
        float sec = offsetMs / 1000.0f;
        if (offsetMs > 0) return String.format(Locale.US, "+%.1f s", sec);
        return String.format(Locale.US, "%.1f s", sec);
    }

    private void refreshCacheStats() {
        if (cacheStatsTv == null) return;
        LyricsCache.CacheStats stats = LyricsCache.getStats(ctx);
        String sizeStr = stats.bytes >= 1024L * 1024L
                ? String.format(Locale.US, "%.1f MB", stats.bytes / (1024.0 * 1024.0))
                : Math.max(0L, stats.bytes / 1024L) + " KB";
        cacheStatsTv.setText(String.format(Locale.US, I18n.get(ctx, "lyrics_cache_stats"), stats.count, sizeStr));
    }

    void syncFromConfig() {
        ConfigManager.Config cfg = host.getConfig();
        updatingUi = true;
        try {
            if (enableSwitch != null && enableSwitch.isChecked() != cfg.lyricsEnabled) {
                enableSwitch.setChecked(cfg.lyricsEnabled, false);
            }
            if (hideTitleSwitch != null && hideTitleSwitch.isChecked() != cfg.hideMediaTitle) {
                hideTitleSwitch.setChecked(cfg.hideMediaTitle, false);
            }
            if (hideControlsSwitch != null && hideControlsSwitch.isChecked() != cfg.hideMediaControls) {
                hideControlsSwitch.setChecked(cfg.hideMediaControls, false);
            }
            if (bodyContainer != null) {
                bodyContainer.setVisibility(cfg.lyricsEnabled ? View.VISIBLE : View.GONE);
            }
            int preset = LyricsBackgroundRenderer.clampPreset(cfg.lyricsStylePreset);
            for (int i = 0; i < styleButtons.length; i++) {
                styleChip(styleButtons[i], preset == i);
            }
            int bgOp = LyricsBackgroundRenderer.clampBgOpacity(cfg.lyricsBgOpacity);
            if (bgOpacitySeek != null) {
                bgOpacitySeek.setProgress(bgOp - LyricsBackgroundRenderer.MIN_BG_OPACITY);
            }
            if (bgOpacityValue != null) {
                bgOpacityValue.setText(bgOp + "%");
            }
            int clampedOff = Math.max(-2000, Math.min(2000, cfg.lyricsOffsetMs));
            if (offsetSeek != null) {
                offsetSeek.setProgress((clampedOff / 100) + 20);
            }
            if (offsetValue != null) {
                offsetValue.setText(formatOffset(clampedOff));
            }
            styleChip(pauseShowTitleBtn, cfg.lyricsPauseBehavior == 0);
            styleChip(pauseKeepLyricBtn, cfg.lyricsPauseBehavior == 1);
            if (instrumentalSwitch != null && instrumentalSwitch.isChecked() != cfg.lyricsShowTitleOnInstrumental) {
                instrumentalSwitch.setChecked(cfg.lyricsShowTitleOnInstrumental, false);
            }
            if (animSwitch != null && animSwitch.isChecked() != cfg.lyricsAnimateTransitions) {
                animSwitch.setChecked(cfg.lyricsAnimateTransitions, false);
            }
            if (plainFallbackSwitch != null && plainFallbackSwitch.isChecked() != cfg.allowPlainLyricsFallback) {
                plainFallbackSwitch.setChecked(cfg.allowPlainLyricsFallback, false);
            }
            if (ignoredAppsSubTv != null) {
                int ignoredCount = (cfg.ignoredLyricsPackages != null) ? cfg.ignoredLyricsPackages.size() : 0;
                ignoredAppsSubTv.setText(String.format(
                        Locale.getDefault(), I18n.get(ctx, "lyrics_ignored_apps_count"), ignoredCount));
            }
            refreshCacheStats();
        } finally {
            updatingUi = false;
        }
    }

    private static final class ForwardChevronDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        ForwardChevronDrawable(float density, int color) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * density);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float w = b.width();
            float h = b.height();
            path.rewind();
            path.moveTo(b.left + w * 0.36f, b.top + h * 0.24f);
            path.lineTo(b.left + w * 0.64f, b.top + h * 0.50f);
            path.lineTo(b.left + w * 0.36f, b.top + h * 0.76f);
            canvas.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
