package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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

import java.util.Locale;

/**
 * Two-tier UI panel for the Neon Border effect:
 * - Level 1: Master Neon switch + horizontal carousel of 8 multicolor presets (+ Custom badge).
 * - Level 2: Collapsible "Advanced" accordion (closed by default) with 5 wave modes,
 *   2-5 editable color chips + Adaptive toggle, 3 directions, speed, thickness, glow,
 *   tail length, saturation, and FPS battery mode.
 */
final class NeonBorderPanelHelper {

    interface HostCallbacks {
        ConfigManager.Config getConfig();
        void onLivePreviewChanged();
        void onCommitChanged();
        void pickColor(String title, int initialColor, ColorPickedCallback callback);
    }

    interface ColorPickedCallback {
        void onColorPicked(int color);
    }

    private final Context ctx;
    private final HostCallbacks host;
    private final float density;
    private final OneUiThemePalette palette;

    private LockableCardLayout rootCard;
    private OneUISwitch enableSwitch;
    private LinearLayout bodyContainer;
    private LinearLayout presetsRow;
    private TextView customBadge;

    private LinearLayout advancedHeader;
    private TextView advancedChevron;
    private LinearLayout advancedBody;
    private boolean advancedExpanded = false;

    private final Button[] modeButtons = new Button[NeonBorderSpec.MODE_COUNT];
    private LinearLayout paletteRow;
    private Button adaptiveChip;
    private final Button[] dirButtons = new Button[NeonBorderSpec.DIR_COUNT];
    private final Button[] fpsButtons = new Button[3];

    private SeekBar speedSeek;
    private TextView speedValue;
    private SeekBar thicknessSeek;
    private TextView thicknessValue;
    private SeekBar glowSeek;
    private TextView glowValue;
    private LinearLayout tailContainer;
    private SeekBar tailSeek;
    private TextView tailValue;
    private SeekBar satSeek;
    private TextView satValue;

    private boolean updatingUi = false;

    NeonBorderPanelHelper(Context ctx, HostCallbacks host) {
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
        secTitle.setText(I18n.get(ctx, "sec_neon_border"));
        secTitle.setTextColor(palette.isDark ? 0xFF82B1FF : palette.accentBlue);
        secTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        secTitle.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(secTitle);

        // Master Neon Switch Row
        LinearLayout headerRow = new LinearLayout(ctx);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hrLp.topMargin = dp(8);
        headerRow.setLayoutParams(hrLp);

        TextView title = new TextView(ctx);
        title.setText(I18n.get(ctx, "neon_enable_title"));
        title.setTextColor(palette.textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setPadding(0, 0, dp(12), 0);

        headerRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        enableSwitch = new OneUISwitch(ctx);
        enableSwitch.setOnCheckedChangeListener(new OneUISwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                if (updatingUi) return;
                host.getConfig().neonEnabled = isChecked;
                syncFromConfig();
                host.onCommitChanged();
            }
        });
        headerRow.addView(enableSwitch);
        headerRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ConfigManager.Config cfg = host.getConfig();
                cfg.neonEnabled = !cfg.neonEnabled;
                syncFromConfig();
                host.onCommitChanged();
            }
        });
        card.addView(headerRow);

        // Collapsible Body (shown when neonEnabled == true)
        bodyContainer = new LinearLayout(ctx);
        bodyContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(12);
        card.addView(bodyContainer, bodyLp);

        // Level 1: Presets Header + Custom Badge
        LinearLayout presetHeader = new LinearLayout(ctx);
        presetHeader.setOrientation(LinearLayout.HORIZONTAL);
        presetHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView presetTitle = new TextView(ctx);
        presetTitle.setText(I18n.get(ctx, "neon_presets_title"));
        presetTitle.setTextColor(palette.textPrimary);
        presetTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        presetTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        presetHeader.addView(presetTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        customBadge = new TextView(ctx);
        customBadge.setText(I18n.get(ctx, "neon_preset_custom"));
        customBadge.setTextColor(palette.isDark ? 0xFF82B1FF : palette.accentBlue);
        customBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        customBadge.setTypeface(Typeface.DEFAULT_BOLD);
        customBadge.setPadding(dp(10), dp(3), dp(10), dp(3));
        customBadge.setBackground(roundRect(palette.accentBlueSoftBg, 12, 1,
                palette.isDark ? 0x55448AFF : 0x330381FE));
        presetHeader.addView(customBadge);
        bodyContainer.addView(presetHeader);

        HorizontalScrollView hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hsvLp.topMargin = dp(8);
        hsvLp.bottomMargin = dp(10);
        presetsRow = new LinearLayout(ctx);
        presetsRow.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(presetsRow);
        bodyContainer.addView(hsv, hsvLp);

        // Level 2: Collapsible "Advanced" Accordion
        advancedHeader = new LinearLayout(ctx);
        advancedHeader.setOrientation(LinearLayout.HORIZONTAL);
        advancedHeader.setGravity(Gravity.CENTER_VERTICAL);
        advancedHeader.setPadding(dp(12), dp(10), dp(12), dp(10));
        advancedHeader.setBackground(roundRect(palette.secondarySurface, 14, 1, palette.secondaryStroke));

        TextView advLabel = new TextView(ctx);
        advLabel.setText(I18n.get(ctx, "neon_advanced_toggle"));
        advLabel.setTextColor(palette.textPrimary);
        advLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        advLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        advancedHeader.addView(advLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        advancedChevron = new TextView(ctx);
        advancedChevron.setText("▼");
        advancedChevron.setTextColor(palette.textSecondary);
        advancedChevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        advancedHeader.addView(advancedChevron);

        advancedHeader.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                advancedExpanded = !advancedExpanded;
                advancedBody.setVisibility(advancedExpanded ? View.VISIBLE : View.GONE);
                advancedChevron.setText(advancedExpanded ? "▲" : "▼");
            }
        });
        bodyContainer.addView(advancedHeader);

        advancedBody = new LinearLayout(ctx);
        advancedBody.setOrientation(LinearLayout.VERTICAL);
        advancedBody.setVisibility(View.GONE);
        LinearLayout.LayoutParams advBodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        advBodyLp.topMargin = dp(12);
        bodyContainer.addView(advancedBody, advBodyLp);

        buildAdvancedControls(advancedBody);
        syncFromConfig();
        return card;
    }

    private void buildAdvancedControls(LinearLayout parent) {
        // 1. Wave Style (5 modes)
        parent.addView(makeSubLabel(I18n.get(ctx, "neon_mode_title")));
        HorizontalScrollView modeScroll = new HorizontalScrollView(ctx);
        modeScroll.setHorizontalScrollBarEnabled(false);
        modeScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout modeRow = new LinearLayout(ctx);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] modeKeys = {
                "neon_mode_continuous", "neon_mode_single_comet", "neon_mode_dual_comet",
                "neon_mode_multi_wave", "neon_mode_breathing"
        };
        for (int i = 0; i < NeonBorderSpec.MODE_COUNT; i++) {
            final int modeId = i;
            Button btn = makeChipButton(I18n.get(ctx, modeKeys[i]));
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ConfigManager.Config cfg = host.getConfig();
                    cfg.neonMode = modeId;
                    cfg.neonPreset = NeonBorderSpec.PRESET_CUSTOM;
                    syncFromConfig();
                    host.onCommitChanged();
                }
            });
            modeButtons[i] = btn;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            if (i > 0) lp.leftMargin = dp(6);
            modeRow.addView(btn, lp);
        }
        modeScroll.addView(modeRow);
        LinearLayout.LayoutParams msLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        msLp.topMargin = dp(6);
        msLp.bottomMargin = dp(12);
        parent.addView(modeScroll, msLp);

        // 2. Custom Palette (2..5 colors + Adaptive chip)
        LinearLayout palHeader = new LinearLayout(ctx);
        palHeader.setOrientation(LinearLayout.HORIZONTAL);
        palHeader.setGravity(Gravity.CENTER_VERTICAL);
        palHeader.addView(makeSubLabel(I18n.get(ctx, "neon_palette_title")),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        adaptiveChip = makeChipButton(I18n.get(ctx, "neon_adaptive_chip"));
        adaptiveChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ConfigManager.Config cfg = host.getConfig();
                cfg.neonAdaptive = !cfg.neonAdaptive;
                cfg.neonPreset = cfg.neonAdaptive ? NeonBorderSpec.PRESET_ADAPTIVE : NeonBorderSpec.PRESET_CUSTOM;
                syncFromConfig();
                host.onCommitChanged();
            }
        });
        palHeader.addView(adaptiveChip, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)));
        parent.addView(palHeader);

        paletteRow = new LinearLayout(ctx);
        paletteRow.setOrientation(LinearLayout.HORIZONTAL);
        paletteRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.topMargin = dp(8);
        prLp.bottomMargin = dp(12);
        parent.addView(paletteRow, prLp);

        // 3. Direction (3 chips)
        parent.addView(makeSubLabel(I18n.get(ctx, "neon_dir_title")));
        LinearLayout dirRow = new LinearLayout(ctx);
        dirRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] dirKeys = {"neon_dir_cw", "neon_dir_ccw", "neon_dir_sym"};
        for (int i = 0; i < NeonBorderSpec.DIR_COUNT; i++) {
            final int dirId = i;
            Button btn = makeChipButton(I18n.get(ctx, dirKeys[i]));
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ConfigManager.Config cfg = host.getConfig();
                    cfg.neonDirection = dirId;
                    cfg.neonPreset = NeonBorderSpec.PRESET_CUSTOM;
                    syncFromConfig();
                    host.onCommitChanged();
                }
            });
            dirButtons[i] = btn;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
            if (i > 0) lp.leftMargin = dp(6);
            dirRow.addView(btn, lp);
        }
        LinearLayout.LayoutParams drLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        drLp.topMargin = dp(6);
        drLp.bottomMargin = dp(12);
        parent.addView(dirRow, drLp);

        // 4. Speed (0.2x .. 3.0x)
        speedValue = addSliderRow(parent, I18n.get(ctx, "neon_speed_title"), 28, new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingUi) return;
                ConfigManager.Config cfg = host.getConfig();
                cfg.neonSpeed = NeonBorderSpec.clampSpeed(0.2f + progress * 0.1f);
                speedValue.setText(String.format(Locale.US, "%.1fx", cfg.neonSpeed));
                if (fromUser) {
                    cfg.neonPreset = NeonBorderSpec.PRESET_CUSTOM;
                    updateCustomBadgeAndPresets();
                    host.onLivePreviewChanged();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { host.onCommitChanged(); }
        });
        speedSeek = (SeekBar) ((ViewGroup) speedValue.getParent().getParent()).getChildAt(1);

        // 5. Thickness (1.5dp .. 6.0dp)
        thicknessValue = addSliderRow(parent, I18n.get(ctx, "neon_thickness_title"), 45, new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingUi) return;
                ConfigManager.Config cfg = host.getConfig();
                cfg.neonThicknessDp = NeonBorderSpec.clampThicknessDp(1.5f + progress * 0.1f);
                thicknessValue.setText(String.format(Locale.US, "%.1fdp", cfg.neonThicknessDp));
                if (fromUser) {
                    cfg.neonPreset = NeonBorderSpec.PRESET_CUSTOM;
                    updateCustomBadgeAndPresets();
                    host.onLivePreviewChanged();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { host.onCommitChanged(); }
        });
        thicknessSeek = (SeekBar) ((ViewGroup) thicknessValue.getParent().getParent()).getChildAt(1);

        // 6. Glow (0% .. 100%)
        glowValue = addSliderRow(parent, I18n.get(ctx, "neon_glow_title"), 100, new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingUi) return;
                ConfigManager.Config cfg = host.getConfig();
                cfg.neonGlow = NeonBorderSpec.clampGlow(progress);
                glowValue.setText(cfg.neonGlow + "%");
                if (fromUser) {
                    cfg.neonPreset = NeonBorderSpec.PRESET_CUSTOM;
                    updateCustomBadgeAndPresets();
                    host.onLivePreviewChanged();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { host.onCommitChanged(); }
        });
        glowSeek = (SeekBar) ((ViewGroup) glowValue.getParent().getParent()).getChildAt(1);

        // 7. Tail Length (20% .. 100%)
        tailContainer = new LinearLayout(ctx);
        tailContainer.setOrientation(LinearLayout.VERTICAL);
        parent.addView(tailContainer);
        tailValue = addSliderRow(tailContainer, I18n.get(ctx, "neon_tail_title"), 80, new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingUi) return;
                ConfigManager.Config cfg = host.getConfig();
                cfg.neonTail = NeonBorderSpec.clampTail(20 + progress);
                tailValue.setText(cfg.neonTail + "%");
                if (fromUser) {
                    cfg.neonPreset = NeonBorderSpec.PRESET_CUSTOM;
                    updateCustomBadgeAndPresets();
                    host.onLivePreviewChanged();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { host.onCommitChanged(); }
        });
        tailSeek = (SeekBar) ((ViewGroup) tailValue.getParent().getParent()).getChildAt(1);

        // 8. Saturation (0% .. 150%)
        satValue = addSliderRow(parent, I18n.get(ctx, "neon_saturation_title"), 150, new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingUi) return;
                ConfigManager.Config cfg = host.getConfig();
                cfg.neonSaturation = NeonBorderSpec.clampSaturation(progress);
                satValue.setText(cfg.neonSaturation + "%");
                if (fromUser) {
                    cfg.neonPreset = NeonBorderSpec.PRESET_CUSTOM;
                    updateCustomBadgeAndPresets();
                    host.onLivePreviewChanged();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { host.onCommitChanged(); }
        });
        satSeek = (SeekBar) ((ViewGroup) satValue.getParent().getParent()).getChildAt(1);

        // 9. FPS / Battery selector
        parent.addView(makeSubLabel(I18n.get(ctx, "neon_fps_title")));
        LinearLayout fpsRow = new LinearLayout(ctx);
        fpsRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[] fpsValues = {NeonBorderSpec.FPS_30, NeonBorderSpec.FPS_45, NeonBorderSpec.FPS_60};
        String[] fpsKeys = {"neon_fps_30", "neon_fps_45", "neon_fps_60"};
        for (int i = 0; i < 3; i++) {
            final int fpsVal = fpsValues[i];
            Button btn = makeChipButton(I18n.get(ctx, fpsKeys[i]));
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    host.getConfig().neonFps = fpsVal;
                    syncFromConfig();
                    host.onCommitChanged();
                }
            });
            fpsButtons[i] = btn;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
            if (i > 0) lp.leftMargin = dp(6);
            fpsRow.addView(btn, lp);
        }
        LinearLayout.LayoutParams frLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        frLp.topMargin = dp(6);
        parent.addView(fpsRow, frLp);
    }

    private TextView addSliderRow(LinearLayout parent, String titleText, int max, SeekBar.OnSeekBarChangeListener listener) {
        LinearLayout block = new LinearLayout(ctx);
        block.setOrientation(LinearLayout.VERTICAL);

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.addView(makeSubLabel(titleText), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valTv = new TextView(ctx);
        valTv.setTextColor(palette.isDark ? 0xFF82B1FF : palette.accentBlue);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        valTv.setTypeface(Typeface.DEFAULT_BOLD);
        hdr.addView(valTv);
        block.addView(hdr);

        SeekBar sb = new SeekBar(ctx);
        sb.setMax(max);
        sb.setOnSeekBarChangeListener(listener);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(4);
        sbLp.bottomMargin = dp(10);
        block.addView(sb, sbLp);

        parent.addView(block);
        return valTv;
    }

    private TextView makeSubLabel(String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(palette.textPrimary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return tv;
    }

    private Button makeChipButton(String text) {
        Button b = new Button(ctx);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        b.setPadding(dp(10), dp(4), dp(10), dp(4));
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

    private void rebuildPresetsCarousel() {
        presetsRow.removeAllViews();
        ConfigManager.Config cfg = host.getConfig();
        for (int i = 0; i < NeonBorderSpec.PRESET_COUNT; i++) {
            final NeonBorderSpec.Preset p = NeonBorderSpec.getPreset(i);
            boolean selected = (cfg.neonPreset == p.id);

            LinearLayout item = new LinearLayout(ctx);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(dp(10), dp(8), dp(10), dp(8));
            item.setBackground(roundRect(
                    selected ? (palette.isDark ? 0xFF1A2A4A : palette.accentBlueSoftBg) : palette.secondarySurface,
                    14,
                    selected ? dp(2) : 1,
                    selected ? palette.accentBlue : palette.secondaryStroke));

            // Multicolor gradient swatch pill
            View swatch = new View(ctx);
            int[] swatchColors = p.adaptive
                    ? NeonBorderSpec.buildAdaptivePalette(
                            cfg.cachedWallpaperPrimary, cfg.cachedWallpaperSecondary,
                            cfg.cachedWallpaperAccent, cfg.cachedWallpaperBottom, cfg.globalColor)
                    : p.colors;
            GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, swatchColors);
            gd.setCornerRadius(dp(10));
            gd.setStroke(1, 0x44FFFFFF);
            swatch.setBackground(gd);
            item.addView(swatch, new LinearLayout.LayoutParams(dp(54), dp(18)));

            TextView name = new TextView(ctx);
            name.setText(I18n.get(ctx, p.i18nKey));
            name.setTextColor(selected ? palette.textPrimary : palette.textSecondary);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            name.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
            name.setMaxLines(1);
            name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = dp(6);
            item.addView(name, nlp);

            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    host.getConfig().applyNeonPreset(p.id);
                    syncFromConfig();
                    host.onCommitChanged();
                }
            });

            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) ilp.leftMargin = dp(8);
            presetsRow.addView(item, ilp);
        }
    }

    private void rebuildPaletteRow() {
        paletteRow.removeAllViews();
        final ConfigManager.Config cfg = host.getConfig();
        final int[] colors = NeonBorderSpec.sanitizePalette(cfg.neonColors);
        cfg.neonColors = colors;

        for (int i = 0; i < colors.length; i++) {
            final int idx = i;
            View chip = new View(ctx);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(colors[i] | 0xFF000000);
            circle.setStroke(dp(2), cfg.neonAdaptive ? 0x44FFFFFF : 0xAAFFFFFF);
            chip.setBackground(circle);
            chip.setAlpha(cfg.neonAdaptive ? 0.55f : 1.0f);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    host.pickColor(I18n.get(ctx, "neon_palette_title") + " #" + (idx + 1),
                            colors[idx], new ColorPickedCallback() {
                                @Override
                                public void onColorPicked(int color) {
                                    int[] updated = NeonBorderSpec.sanitizePalette(cfg.neonColors);
                                    if (idx < updated.length) {
                                        updated[idx] = color | 0xFF000000;
                                    }
                                    cfg.neonColors = updated;
                                    cfg.neonAdaptive = false;
                                    cfg.neonPreset = NeonBorderSpec.PRESET_CUSTOM;
                                    syncFromConfig();
                                    host.onCommitChanged();
                                }
                            });
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(34), dp(34));
            if (i > 0) clp.leftMargin = dp(8);
            paletteRow.addView(chip, clp);
        }

        if (colors.length < NeonBorderSpec.MAX_COLORS) {
            Button addBtn = makeChipButton("+");
            addBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            styleChip(addBtn, false);
            addBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int[] cur = NeonBorderSpec.sanitizePalette(cfg.neonColors);
                    if (cur.length >= NeonBorderSpec.MAX_COLORS) return;
                    int[] next = new int[cur.length + 1];
                    System.arraycopy(cur, 0, next, 0, cur.length);
                    next[cur.length] = cur[cur.length - 1];
                    cfg.neonColors = next;
                    cfg.neonAdaptive = false;
                    cfg.neonPreset = NeonBorderSpec.PRESET_CUSTOM;
                    syncFromConfig();
                    host.onCommitChanged();
                }
            });
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(34), dp(34));
            alp.leftMargin = dp(10);
            paletteRow.addView(addBtn, alp);
        }

        if (colors.length > NeonBorderSpec.MIN_COLORS) {
            Button remBtn = makeChipButton("−");
            remBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            styleChip(remBtn, false);
            remBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int[] cur = NeonBorderSpec.sanitizePalette(cfg.neonColors);
                    if (cur.length <= NeonBorderSpec.MIN_COLORS) return;
                    int[] next = new int[cur.length - 1];
                    System.arraycopy(cur, 0, next, 0, next.length);
                    cfg.neonColors = next;
                    cfg.neonAdaptive = false;
                    cfg.neonPreset = NeonBorderSpec.PRESET_CUSTOM;
                    syncFromConfig();
                    host.onCommitChanged();
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(34), dp(34));
            rlp.leftMargin = dp(6);
            paletteRow.addView(remBtn, rlp);
        }
    }

    private void updateCustomBadgeAndPresets() {
        ConfigManager.Config cfg = host.getConfig();
        if (customBadge != null) {
            customBadge.setVisibility(cfg.neonPreset == NeonBorderSpec.PRESET_CUSTOM ? View.VISIBLE : View.GONE);
        }
        rebuildPresetsCarousel();
    }

    void syncFromConfig() {
        ConfigManager.Config cfg = host.getConfig();
        updatingUi = true;
        try {
            if (enableSwitch != null && enableSwitch.isChecked() != cfg.neonEnabled) {
                enableSwitch.setChecked(cfg.neonEnabled, false);
            }
            if (bodyContainer != null) {
                bodyContainer.setVisibility(cfg.neonEnabled ? View.VISIBLE : View.GONE);
            }
            updateCustomBadgeAndPresets();

            for (int i = 0; i < modeButtons.length; i++) {
                styleChip(modeButtons[i], cfg.neonMode == i);
            }
            rebuildPaletteRow();
            styleChip(adaptiveChip, cfg.neonAdaptive);
            for (int i = 0; i < dirButtons.length; i++) {
                styleChip(dirButtons[i], cfg.neonDirection == i);
            }
            int normFps = NeonBorderSpec.normalizeFps(cfg.neonFps);
            styleChip(fpsButtons[0], normFps == NeonBorderSpec.FPS_30);
            styleChip(fpsButtons[1], normFps == NeonBorderSpec.FPS_45);
            styleChip(fpsButtons[2], normFps == NeonBorderSpec.FPS_60);

            float speed = NeonBorderSpec.clampSpeed(cfg.neonSpeed);
            if (speedSeek != null) speedSeek.setProgress(Math.round((speed - 0.2f) * 10f));
            if (speedValue != null) speedValue.setText(String.format(Locale.US, "%.1fx", speed));

            float thick = NeonBorderSpec.clampThicknessDp(cfg.neonThicknessDp);
            if (thicknessSeek != null) thicknessSeek.setProgress(Math.round((thick - 1.5f) * 10f));
            if (thicknessValue != null) thicknessValue.setText(String.format(Locale.US, "%.1fdp", thick));

            int glow = NeonBorderSpec.clampGlow(cfg.neonGlow);
            if (glowSeek != null) glowSeek.setProgress(glow);
            if (glowValue != null) glowValue.setText(glow + "%");

            boolean usesTail = NeonBorderSpec.modeUsesTail(cfg.neonMode);
            if (tailContainer != null) {
                tailContainer.setVisibility(usesTail ? View.VISIBLE : View.GONE);
            }
            int tail = NeonBorderSpec.clampTail(cfg.neonTail);
            if (tailSeek != null) tailSeek.setProgress(tail - 20);
            if (tailValue != null) tailValue.setText(tail + "%");

            int sat = NeonBorderSpec.clampSaturation(cfg.neonSaturation);
            if (satSeek != null) satSeek.setProgress(sat);
            if (satValue != null) satValue.setText(sat + "%");
        } finally {
            updatingUi = false;
        }
    }
}
