package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;

/**
 * Shared UI helper for the "Shorts" mode panel (MP4 picker, Re-edit button,
 * status badge, and single Video Darkening slider — no artistic filters).
 */
final class CapsuleShortsPanelHelper {

    interface HostCallbacks {
        boolean hasShort();
        long getDurationMs();
        int getFps();
        int getScrimPercent();
        void onPickVideoRequested();
        void onReeditVideoRequested();
        void onScrimChanged(int scrimPercent, boolean fromUser);
        void onScrimStopTracking();
    }

    static final class PanelHandles {
        final LinearLayout root;
        final Button pickBtn;
        final Button reeditBtn;
        final TextView badgeView;
        final TextView scrimValueView;
        final SeekBar scrimSeek;
        final OneUiThemePalette theme;
        final float density;

        PanelHandles(
                LinearLayout root, Button pickBtn, Button reeditBtn,
                TextView badgeView, TextView scrimValueView, SeekBar scrimSeek,
                OneUiThemePalette theme, float density) {
            this.root = root;
            this.pickBtn = pickBtn;
            this.reeditBtn = reeditBtn;
            this.badgeView = badgeView;
            this.scrimValueView = scrimValueView;
            this.scrimSeek = scrimSeek;
            this.theme = theme;
            this.density = density;
        }

        void syncFrom(Context ctx, HostCallbacks cb) {
            boolean has = cb.hasShort();
            reeditBtn.setVisibility(has ? View.VISIBLE : View.GONE);
            if (has) {
                float sec = Math.max(0.1f, cb.getDurationMs() / 1000f);
                int fps = CapsuleVideoSpec.clampFps(cb.getFps());
                badgeView.setVisibility(View.VISIBLE);
                badgeView.setText(String.format(Locale.US, I18n.get(ctx, "shorts_badge_fmt"), sec, fps));
            } else {
                badgeView.setVisibility(View.GONE);
            }
            int scrim = ConfigManager.clampImageScrimPercent(cb.getScrimPercent());
            if (scrimSeek.getProgress() != scrim) {
                scrimSeek.setProgress(scrim);
            }
            scrimValueView.setText(scrim + "%");
        }
    }

    private CapsuleShortsPanelHelper() {
    }

    static PanelHandles buildPanel(
            final Context ctx,
            final OneUiThemePalette theme,
            final HostCallbacks cb) {
        final float d = ctx.getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);

        TextView desc = new TextView(ctx);
        desc.setText(I18n.get(ctx, "shorts_desc"));
        desc.setTextColor(theme.textSecondary);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        desc.setPadding(0, 0, 0, Math.round(12 * d));
        root.addView(desc);

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        Button pickBtn = new Button(ctx);
        pickBtn.setAllCaps(false);
        pickBtn.setText(I18n.get(ctx, "shorts_pick_btn"));
        pickBtn.setTextColor(Color.WHITE);
        pickBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        pickBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        GradientDrawable pickBg = new GradientDrawable();
        pickBg.setColor(theme.accentBlue);
        pickBg.setCornerRadius(20 * d);
        pickBtn.setBackground(pickBg);
        pickBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cb.onPickVideoRequested();
            }
        });

        Button reeditBtn = new Button(ctx);
        reeditBtn.setAllCaps(false);
        reeditBtn.setText(I18n.get(ctx, "shorts_reedit_btn"));
        reeditBtn.setTextColor(theme.textPrimary);
        reeditBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        GradientDrawable reeditBg = new GradientDrawable();
        reeditBg.setColor(theme.secondarySurface);
        reeditBg.setCornerRadius(20 * d);
        reeditBg.setStroke(Math.max(1, Math.round(1 * d)), theme.secondaryStroke);
        reeditBtn.setBackground(reeditBg);
        reeditBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cb.onReeditVideoRequested();
            }
        });

        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(0, Math.round(44 * d), 1.3f);
        btnRow.addView(pickBtn, pickLp);

        LinearLayout.LayoutParams reeditLp = new LinearLayout.LayoutParams(0, Math.round(44 * d), 1f);
        reeditLp.leftMargin = Math.round(8 * d);
        btnRow.addView(reeditBtn, reeditLp);

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = Math.round(10 * d);
        root.addView(btnRow, rowLp);

        TextView badgeView = new TextView(ctx);
        badgeView.setTextColor(theme.accentBlue);
        badgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        badgeView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badgeView.setPadding(0, 0, 0, Math.round(10 * d));
        root.addView(badgeView);

        // Single Video Darkening slider
        LinearLayout scrimHeader = new LinearLayout(ctx);
        scrimHeader.setOrientation(LinearLayout.HORIZONTAL);
        scrimHeader.setGravity(Gravity.CENTER_VERTICAL);

        TextView scrimLbl = new TextView(ctx);
        scrimLbl.setText(I18n.get(ctx, "shorts_darken_label"));
        scrimLbl.setTextColor(theme.textPrimary);
        scrimLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        scrimLbl.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        scrimHeader.addView(scrimLbl, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView scrimValue = new TextView(ctx);
        scrimValue.setTextColor(theme.accentBlue);
        scrimValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        scrimValue.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        scrimHeader.addView(scrimValue);

        LinearLayout.LayoutParams shLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        shLp.topMargin = Math.round(4 * d);
        shLp.bottomMargin = Math.round(4 * d);
        root.addView(scrimHeader, shLp);

        SeekBar scrimSeek = new SeekBar(ctx);
        scrimSeek.setMax(ConfigManager.MAX_IMAGE_SCRIM);
        scrimSeek.setProgress(ConfigManager.clampImageScrimPercent(cb.getScrimPercent()));
        scrimSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                scrimValue.setText(progress + "%");
                if (fromUser) {
                    cb.onScrimChanged(progress, true);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                cb.onScrimStopTracking();
            }
        });
        root.addView(scrimSeek, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        PanelHandles handles = new PanelHandles(
                root, pickBtn, reeditBtn, badgeView, scrimValue, scrimSeek, theme, d);
        handles.syncFrom(ctx, cb);
        return handles;
    }
}
