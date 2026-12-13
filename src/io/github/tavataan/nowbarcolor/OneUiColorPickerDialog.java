package io.github.tavataan.nowbarcolor;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Samsung One UI 8 styled color picker dialog in pure Java Views.
 * Zero external dependencies, 120 Hz zero-allocation onDraw(), and isolated MRU recent colors.
 */
public class OneUiColorPickerDialog extends Dialog {

    public interface OnColorSelectedListener {
        void onColorSelected(int color, int opacityPercent);
    }

    static final int RECENT_LIMIT = 6;
    private static final String UI_PREFS_NAME = "nowbar_ui_prefs";
    private static final String KEY_RECENT_COLORS = "recent_picker_colors";

    /** Official Samsung One UI 11x10 swatch matrix (11 columns x 10 rows). */
    static final int[][] SAMSUNG_SWATCHES = {
            {0xFFFFFFFF, 0xFFCCCCCC, 0xFFB3B3B3, 0xFF999999, 0xFF828282, 0xFF666666, 0xFF4D4D4D, 0xFF333333, 0xFF1A1A1A, 0xFF000000},
            {0xFFFFA8A8, 0xFFFF6B6B, 0xFFFF3D3D, 0xFFFF1414, 0xFFFF0000, 0xFFFA0000, 0xFFDB0000, 0xFFA80000, 0xFF5C0000, 0xFF330000},
            {0xFFFFD4A8, 0xFFFFB56B, 0xFFFF9C38, 0xFFFF880F, 0xFFFF8000, 0xFFFA7D00, 0xFFDB6E00, 0xFFA85400, 0xFF5C2E00, 0xFF331A00},
            {0xFFFFFFA8, 0xFFFFFF66, 0xFFFFFF38, 0xFFFFFF00, 0xFFFAFC00, 0xFFFAFA00, 0xFFDBDB00, 0xFFA3A300, 0xFF5C5C00, 0xFF333300},
            {0xFFA8FFA8, 0xFF66FF66, 0xFF38FF38, 0xFF0AFF0A, 0xFF00FF00, 0xFF00FA00, 0xFF00DB00, 0xFF00A300, 0xFF005C00, 0xFF003300},
            {0xFFA8FFCB, 0xFF66FFA3, 0xFF38FF88, 0xFF0FFF6F, 0xFF00FF66, 0xFF00F562, 0xFF00DB58, 0xFF00A341, 0xFF005C25, 0xFF003314},
            {0xFFA8FFFF, 0xFF66FFFF, 0xFF3DFFFF, 0xFF0AFFFF, 0xFF00FFFF, 0xFF00F5F5, 0xFF00DBDB, 0xFF00A3A3, 0xFF005C5C, 0xFF003333},
            {0xFFA8D4FF, 0xFF6BB5FF, 0xFF389CFF, 0xFF148AFF, 0xFF0080FF, 0xFF007DFA, 0xFF006EDB, 0xFF0054A8, 0xFF003161, 0xFF001A33},
            {0xFFA8A8FF, 0xFF6B6BFF, 0xFF3838FF, 0xFF0A0AFF, 0xFF0000FF, 0xFF0000FA, 0xFF0000DB, 0xFF0000A8, 0xFF000061, 0xFF000033},
            {0xFFCBA8FF, 0xFFA66BFF, 0xFF8838FF, 0xFF6F0FFF, 0xFF6600FF, 0xFF6400FA, 0xFF5800DB, 0xFF4300A8, 0xFF25005C, 0xFF140033},
            {0xFFFFA8FF, 0xFFFF66FF, 0xFFFF38FF, 0xFFFF0FFF, 0xFFFF00FF, 0xFFFA00FA, 0xFFDB00DB, 0xFFA800A8, 0xFF610061, 0xFF330033}
    };

    private final float density;
    private OneUiThemePalette palette;
    private final PathInterpolator tabEasing = new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);

    private final int initialColor;
    private final int initialOpacity;
    private final boolean showAlphaSlider;
    private final OnColorSelectedListener listener;

    private final float[] hsv = new float[]{0f, 1f, 1f};
    private int currentColor;
    private int currentOpacity;
    private int activeTab = 0;
    private boolean isUpdatingInputs = false;

    private View tabIndicator;
    private TextView tabSwatchesText;
    private TextView tabSpectrumText;
    private ValueAnimator tabSlideAnim;

    private SwatchGridView swatchGridView;
    private LinearLayout spectrumSection;
    private SpectrumPadView spectrumPadView;
    private BrightnessSliderView brightnessSliderView;
    private TextView brightnessPercentTv;
    private OpacitySliderView opacitySliderView;
    private TextView opacityPercentTv;
    private SplitColorPreviewView splitPreviewView;

    private EditText hexInput;
    private EditText rInput;
    private EditText gInput;
    private EditText bInput;
    private int[] recentColors;
    private final View[] recentSlots = new View[RECENT_LIMIT];

    public OneUiColorPickerDialog(
            Context context,
            String title,
            int initialColor,
            int initialOpacity,
            boolean showAlphaSlider,
            OnColorSelectedListener listener) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        this.initialColor = 0xFF000000 | (initialColor & 0x00FFFFFF);
        this.currentColor = this.initialColor;
        this.initialOpacity = Math.max(0, Math.min(100, initialOpacity));
        this.currentOpacity = this.initialOpacity;
        this.showAlphaSlider = showAlphaSlider;
        this.listener = listener;
        rgbToHsv(this.currentColor, this.hsv);
        this.recentColors = loadRecentColors(context);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        buildContent(context, title);
    }

    static String formatHexRgb(int color) {
        int rgb = color & 0x00FFFFFF;
        StringBuilder sb = new StringBuilder(7);
        sb.append('#');
        String hex = Integer.toHexString(rgb);
        for (int i = hex.length(); i < 6; i++) {
            sb.append('0');
        }
        for (int i = 0; i < hex.length(); i++) {
            char c = hex.charAt(i);
            sb.append((c >= 'a' && c <= 'f') ? (char) (c - 32) : c);
        }
        return sb.toString();
    }

    static Integer parseHexRgbSafe(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        }
        if (s.length() != 6) return null;
        int val = 0;
        for (int i = 0; i < 6; i++) {
            char c = s.charAt(i);
            int d;
            if (c >= '0' && c <= '9') d = c - '0';
            else if (c >= 'a' && c <= 'f') d = 10 + (c - 'a');
            else if (c >= 'A' && c <= 'F') d = 10 + (c - 'A');
            else return null;
            val = (val << 4) | d;
        }
        return 0xFF000000 | val;
    }

    static int clampChannel(String raw, int fallback) {
        if (raw == null) return Math.max(0, Math.min(255, fallback));
        String s = raw.trim();
        if (s.isEmpty()) return Math.max(0, Math.min(255, fallback));
        try {
            int parsed = Integer.parseInt(s);
            return Math.max(0, Math.min(255, parsed));
        } catch (NumberFormatException ignored) {
            return Math.max(0, Math.min(255, fallback));
        }
    }

    static void rgbToHsv(int rgb, float[] outHsv) {
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;

        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;

        float h;
        if (delta == 0f) {
            h = 0f;
        } else if (max == r) {
            h = 60f * (((g - b) / delta) % 6f);
        } else if (max == g) {
            h = 60f * (((b - r) / delta) + 2f);
        } else {
            h = 60f * (((r - g) / delta) + 4f);
        }
        if (h < 0f) h += 360f;

        float s = (max == 0f) ? 0f : (delta / max);
        outHsv[0] = h;
        outHsv[1] = s;
        outHsv[2] = max;
    }

    static int hsvToRgb(float h, float s, float v) {
        float hh = ((h % 360f) + 360f) % 360f;
        float ss = Math.max(0f, Math.min(1f, s));
        float vv = Math.max(0f, Math.min(1f, v));

        float c = vv * ss;
        float x = c * (1f - Math.abs(((hh / 60f) % 2f) - 1f));
        float m = vv - c;

        float r1, g1, b1;
        if (hh < 60f) { r1 = c; g1 = x; b1 = 0f; }
        else if (hh < 120f) { r1 = x; g1 = c; b1 = 0f; }
        else if (hh < 180f) { r1 = 0f; g1 = c; b1 = x; }
        else if (hh < 240f) { r1 = 0f; g1 = x; b1 = c; }
        else if (hh < 300f) { r1 = x; g1 = 0f; b1 = c; }
        else { r1 = c; g1 = 0f; b1 = x; }

        int r = Math.max(0, Math.min(255, Math.round((r1 + m) * 255f)));
        int g = Math.max(0, Math.min(255, Math.round((g1 + m) * 255f)));
        int b = Math.max(0, Math.min(255, Math.round((b1 + m) * 255f)));
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    static int[] pushRecentColor(int[] existing, int newColor) {
        int normalized = 0xFF000000 | (newColor & 0x00FFFFFF);
        int[] tmp = new int[RECENT_LIMIT];
        tmp[0] = normalized;
        int count = 1;
        if (existing != null) {
            for (int c : existing) {
                if (count >= RECENT_LIMIT) break;
                int norm = 0xFF000000 | (c & 0x00FFFFFF);
                if (norm != normalized) {
                    boolean dup = false;
                    for (int k = 0; k < count; k++) {
                        if (tmp[k] == norm) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) {
                        tmp[count++] = norm;
                    }
                }
            }
        }
        int[] out = new int[count];
        System.arraycopy(tmp, 0, out, 0, count);
        return out;
    }

    static String serializeRecentColors(int[] colors) {
        if (colors == null || colors.length == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(RECENT_LIMIT, colors.length); i++) {
            if (i > 0) sb.append(',');
            sb.append(formatHexRgb(colors[i]));
        }
        return sb.toString();
    }

    static int[] deserializeRecentColors(String csv) {
        if (csv == null || csv.trim().isEmpty()) return new int[0];
        String[] parts = csv.split(",");
        int[] tmp = new int[RECENT_LIMIT];
        int count = 0;
        for (String part : parts) {
            if (count >= RECENT_LIMIT) break;
            Integer parsed = parseHexRgbSafe(part);
            if (parsed != null) {
                boolean dup = false;
                for (int k = 0; k < count; k++) {
                    if (tmp[k] == parsed) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) {
                    tmp[count++] = parsed;
                }
            }
        }
        int[] out = new int[count];
        System.arraycopy(tmp, 0, out, 0, count);
        return out;
    }

    private static int[] loadRecentColors(Context ctx) {
        if (ctx == null) return new int[0];
        try {
            SharedPreferences sp = ctx.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE);
            return deserializeRecentColors(sp.getString(KEY_RECENT_COLORS, ""));
        } catch (Throwable ignored) {
            return new int[0];
        }
    }

    private static void saveRecentColors(Context ctx, int[] colors) {
        if (ctx == null) return;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE);
            sp.edit().putString(KEY_RECENT_COLORS, serializeRecentColors(colors)).apply();
        } catch (Throwable ignored) {}
    }

    private void buildContent(Context ctx, String title) {
        this.palette = OneUiThemePalette.of(ctx);
        int dialogW = OneUiWindowLayoutSpec.resolveDialogWidthPx(ctx, 360);

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(palette.elevatedSurface, dp(28), dp(1), palette.elevatedStroke));
        card.setPadding(dp(18), dp(20), dp(18), dp(10));

        // 1. Compact Header Title
        TextView titleTv = new TextView(ctx);
        titleTv.setText(title != null ? title : "");
        titleTv.setTextColor(palette.textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setPadding(dp(2), 0, dp(2), dp(14));
        card.addView(titleTv);

        // 2. Pill Tab Switcher ("Muestras" | "Espectro")
        final FrameLayout tabPill = new FrameLayout(ctx);
        tabPill.setBackground(roundRect(
                palette.isDark ? 0xFF141418 : palette.secondarySurface,
                dp(999), dp(1),
                palette.isDark ? 0xFF2A2A2F : palette.secondaryStroke));
        tabPill.setPadding(dp(3), dp(3), dp(3), dp(3));

        final int innerTabW = (dialogW - dp(36) - dp(6)) / 2;
        tabIndicator = new View(ctx);
        tabIndicator.setBackground(roundRect(
                palette.isDark ? 0xFF2D2D32 : palette.cardSurface,
                dp(999), 0, 0));
        tabPill.addView(tabIndicator, new FrameLayout.LayoutParams(innerTabW, dp(36)));

        LinearLayout tabRow = new LinearLayout(ctx);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);

        tabSwatchesText = createTabLabel(ctx, I18n.get(ctx, "picker_tab_swatches"), true);
        tabSpectrumText = createTabLabel(ctx, I18n.get(ctx, "picker_tab_spectrum"), false);
        tabRow.addView(tabSwatchesText, new LinearLayout.LayoutParams(0, dp(36), 1f));
        tabRow.addView(tabSpectrumText, new LinearLayout.LayoutParams(0, dp(36), 1f));
        tabPill.addView(tabRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        tabSwatchesText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(0, true, innerTabW);
            }
        });
        tabSpectrumText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(1, true, innerTabW);
            }
        });

        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.bottomMargin = dp(14);
        card.addView(tabPill, pillLp);

        // 3. Swatch Grid (Tab 0)
        swatchGridView = new SwatchGridView(ctx, density);
        swatchGridView.setSelectedColor(currentColor);
        swatchGridView.setOnSwatchListener(new SwatchGridView.OnSwatchListener() {
            @Override
            public void onSwatchSelected(int color) {
                currentColor = color;
                rgbToHsv(currentColor, hsv);
                syncAllViews(true);
            }
        });
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(228));
        gridLp.bottomMargin = dp(14);
        card.addView(swatchGridView, gridLp);

        // 4. Spectrum Pad + Brightness Slider (Tab 1)
        spectrumSection = new LinearLayout(ctx);
        spectrumSection.setOrientation(LinearLayout.VERTICAL);
        spectrumSection.setVisibility(View.GONE);

        spectrumPadView = new SpectrumPadView(ctx, density);
        spectrumPadView.setHueSat(hsv[0], hsv[1]);
        spectrumPadView.setOnHueSatListener(new SpectrumPadView.OnHueSatListener() {
            @Override
            public void onHueSatChanged(float hue, float sat) {
                hsv[0] = hue;
                hsv[1] = sat;
                currentColor = hsvToRgb(hsv[0], hsv[1], hsv[2]);
                syncAllViews(true);
            }
        });
        LinearLayout.LayoutParams padLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(196));
        padLp.bottomMargin = dp(12);
        spectrumSection.addView(spectrumPadView, padLp);

        TextView brightLabel = new TextView(ctx);
        brightLabel.setText(I18n.get(ctx, "picker_brightness"));
        brightLabel.setTextColor(0xFF9AA0B4);
        brightLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        brightLabel.setPadding(0, 0, 0, dp(4));
        spectrumSection.addView(brightLabel);

        LinearLayout brightRow = new LinearLayout(ctx);
        brightRow.setOrientation(LinearLayout.HORIZONTAL);
        brightRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brightRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brightRowLp.bottomMargin = dp(12);

        brightnessSliderView = new BrightnessSliderView(ctx, density);
        brightnessSliderView.setOnValueChangedListener(new BrightnessSliderView.OnValueChangedListener() {
            @Override
            public void onValueChanged(float value) {
                hsv[2] = value;
                currentColor = hsvToRgb(hsv[0], hsv[1], hsv[2]);
                syncAllViews(true);
            }
        });
        brightRow.addView(brightnessSliderView, new LinearLayout.LayoutParams(0, dp(28), 1f));

        brightnessPercentTv = new TextView(ctx);
        brightnessPercentTv.setTextColor(0xFFE0E0E5);
        brightnessPercentTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        brightnessPercentTv.setGravity(Gravity.END);
        LinearLayout.LayoutParams bpLp = new LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.WRAP_CONTENT);
        bpLp.leftMargin = dp(8);
        brightRow.addView(brightnessPercentTv, bpLp);
        spectrumSection.addView(brightRow, brightRowLp);

        card.addView(spectrumSection);

        // 5. Optional Opacity Slider
        if (showAlphaSlider) {
            TextView opLabel = new TextView(ctx);
            opLabel.setText(I18n.get(ctx, "picker_opacity"));
            opLabel.setTextColor(0xFF9AA0B4);
            opLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            opLabel.setPadding(0, 0, 0, dp(4));
            card.addView(opLabel);

            LinearLayout opRow = new LinearLayout(ctx);
            opRow.setOrientation(LinearLayout.HORIZONTAL);
            opRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams opRowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            opRowLp.bottomMargin = dp(14);

            opacitySliderView = new OpacitySliderView(ctx, density);
            opacitySliderView.setOnOpacityChangedListener(new OpacitySliderView.OnOpacityChangedListener() {
                @Override
                public void onOpacityChanged(int opacityPercent) {
                    currentOpacity = opacityPercent;
                    syncOpacityLabel();
                }
            });
            opRow.addView(opacitySliderView, new LinearLayout.LayoutParams(0, dp(28), 1f));

            opacityPercentTv = new TextView(ctx);
            opacityPercentTv.setTextColor(0xFFE0E0E5);
            opacityPercentTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            opacityPercentTv.setGravity(Gravity.END);
            LinearLayout.LayoutParams opPctLp = new LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.WRAP_CONTENT);
            opPctLp.leftMargin = dp(8);
            opRow.addView(opacityPercentTv, opPctLp);
            card.addView(opRow, opRowLp);
        }

        // 6. Preview Split Pill + Hex / R / G / B Inputs
        LinearLayout previewInputsRow = new LinearLayout(ctx);
        previewInputsRow.setOrientation(LinearLayout.HORIZONTAL);
        previewInputsRow.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams piLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        piLp.bottomMargin = dp(16);

        splitPreviewView = new SplitColorPreviewView(ctx, density, initialColor);
        splitPreviewView.setOnRestoreInitialListener(new Runnable() {
            @Override
            public void run() {
                currentColor = initialColor;
                currentOpacity = initialOpacity;
                rgbToHsv(currentColor, hsv);
                syncAllViews(true);
            }
        });
        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(dp(84), dp(42));
        prevLp.rightMargin = dp(10);
        previewInputsRow.addView(splitPreviewView, prevLp);

        hexInput = addChannelColumn(ctx, previewInputsRow, I18n.get(ctx, "picker_hex"), 1.55f, true);
        rInput = addChannelColumn(ctx, previewInputsRow, I18n.get(ctx, "picker_red"), 1.0f, false);
        gInput = addChannelColumn(ctx, previewInputsRow, I18n.get(ctx, "picker_green"), 1.0f, false);
        bInput = addChannelColumn(ctx, previewInputsRow, I18n.get(ctx, "picker_blue"), 1.0f, false);

        wireInputWatchers();
        card.addView(previewInputsRow, piLp);

        // 7. Recently Used Colors Header + Dashed Line
        LinearLayout recentHeader = new LinearLayout(ctx);
        recentHeader.setOrientation(LinearLayout.HORIZONTAL);
        recentHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rhLp.bottomMargin = dp(10);

        TextView recentTv = new TextView(ctx);
        recentTv.setText(I18n.get(ctx, "picker_recent_colors"));
        recentTv.setTextColor(0xFF9AA0B4);
        recentTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        recentHeader.addView(recentTv);

        DashedDividerView dashed = new DashedDividerView(ctx, density);
        LinearLayout.LayoutParams dashLp = new LinearLayout.LayoutParams(0, dp(2), 1f);
        dashLp.leftMargin = dp(10);
        recentHeader.addView(dashed, dashLp);
        card.addView(recentHeader, rhLp);

        // 6 MRU Circles
        LinearLayout recentRow = new LinearLayout(ctx);
        recentRow.setOrientation(LinearLayout.HORIZONTAL);
        recentRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rrLp.bottomMargin = dp(14);

        for (int i = 0; i < RECENT_LIMIT; i++) {
            FrameLayout slotWrap = new FrameLayout(ctx);
            View circle = new View(ctx);
            recentSlots[i] = circle;
            slotWrap.addView(circle, new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER));
            recentRow.addView(slotWrap, new LinearLayout.LayoutParams(0, dp(38), 1f));
        }
        refreshRecentSlots();
        card.addView(recentRow, rrLp);

        // 8. One UI Bottom Bar: Cancel | Apply
        LinearLayout bottomBar = new LinearLayout(ctx);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);

        Button btnCancel = createDialogActionButton(ctx, I18n.get(ctx, "cancel"), palette.textSecondary, false);
        Button btnApply = createDialogActionButton(ctx, I18n.get(ctx, "apply"),
                palette.isDark ? 0xFF82B1FF : palette.accentBlue, true);

        View barDiv = new View(ctx);
        barDiv.setBackgroundColor(palette.divider);

        bottomBar.addView(btnCancel, new LinearLayout.LayoutParams(0, dp(44), 1f));
        bottomBar.addView(barDiv, new LinearLayout.LayoutParams(dp(1), dp(18)));
        bottomBar.addView(btnApply, new LinearLayout.LayoutParams(0, dp(44), 1f));
        card.addView(bottomBar);

        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        btnApply.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                recentColors = pushRecentColor(recentColors, currentColor);
                saveRecentColors(getContext(), recentColors);
                if (listener != null) {
                    listener.onColorSelected(currentColor, currentOpacity);
                }
                dismiss();
            }
        });

        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(card, new FrameLayout.LayoutParams(
                dialogW, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(scroll);
        Window win = getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.setLayout(dialogW, ViewGroup.LayoutParams.WRAP_CONTENT);
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        syncAllViews(true);
    }

    @Override
    protected void onStart() {
        super.onStart();
        OneUiThemePalette.applyDialogSystemBarAppearance(getWindow(), palette);
    }

    private TextView createTabLabel(Context ctx, String text, boolean selected) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(selected ? palette.textPrimary : palette.textSecondary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    private EditText addChannelColumn(Context ctx, LinearLayout parent, String label, float weight, boolean isHex) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView lbl = new TextView(ctx);
        lbl.setText(label);
        lbl.setTextColor(palette.textSecondary);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        lbl.setGravity(Gravity.CENTER);
        lbl.setPadding(0, 0, 0, dp(3));
        col.addView(lbl);

        EditText et = new EditText(ctx);
        et.setTextColor(palette.textPrimary);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        et.setGravity(Gravity.CENTER);
        et.setSingleLine(true);
        et.setPadding(dp(4), dp(4), dp(4), dp(4));
        et.setBackground(roundRect(
                palette.isDark ? 0xFF141418 : palette.inputBg,
                dp(10), dp(1),
                palette.isDark ? 0xFF34343A : palette.inputStroke));
        if (isHex) {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        } else {
            et.setInputType(InputType.TYPE_CLASS_NUMBER);
            et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        }
        col.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));

        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        colLp.leftMargin = dp(4);
        parent.addView(col, colLp);
        return et;
    }

    private Button createDialogActionButton(Context ctx, String text, int color, boolean bold) {
        Button btn = new Button(ctx);
        btn.setAllCaps(false);
        btn.setText(text);
        btn.setTextColor(color);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        btn.setTypeface(Typeface.create("sans-serif-medium", bold ? Typeface.BOLD : Typeface.NORMAL));
        btn.setBackgroundColor(Color.TRANSPARENT);
        btn.setStateListAnimator(null);
        return btn;
    }

    private void selectTab(int tabIndex, boolean animate, int innerTabW) {
        int next = (tabIndex == 1) ? 1 : 0;
        if (activeTab == next) return;
        activeTab = next;

        swatchGridView.setVisibility(next == 0 ? View.VISIBLE : View.GONE);
        spectrumSection.setVisibility(next == 1 ? View.VISIBLE : View.GONE);

        tabSwatchesText.setTextColor(next == 0 ? palette.textPrimary : palette.textSecondary);
        tabSwatchesText.setTypeface(Typeface.create("sans-serif-medium", next == 0 ? Typeface.BOLD : Typeface.NORMAL));
        tabSpectrumText.setTextColor(next == 1 ? palette.textPrimary : palette.textSecondary);
        tabSpectrumText.setTypeface(Typeface.create("sans-serif-medium", next == 1 ? Typeface.BOLD : Typeface.NORMAL));

        if (tabSlideAnim != null) tabSlideAnim.cancel();
        final float startX = tabIndicator.getTranslationX();
        final float targetX = (next == 1) ? innerTabW : 0f;
        if (!animate) {
            tabIndicator.setTranslationX(targetX);
            return;
        }
        tabSlideAnim = ValueAnimator.ofFloat(0f, 1f);
        tabSlideAnim.setDuration(180L);
        tabSlideAnim.setInterpolator(tabEasing);
        tabSlideAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator anim) {
                float f = (float) anim.getAnimatedValue();
                tabIndicator.setTranslationX(startX + (targetX - startX) * f);
            }
        });
        tabSlideAnim.start();
    }

    private void wireInputWatchers() {
        hexInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (isUpdatingInputs) return;
                Integer parsed = parseHexRgbSafe(s.toString());
                if (parsed != null) {
                    currentColor = parsed;
                    rgbToHsv(currentColor, hsv);
                    syncAllViews(false);
                }
            }
        });

        TextWatcher rgbWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (isUpdatingInputs) return;
                int r = clampChannel(rInput.getText().toString(), Color.red(currentColor));
                int g = clampChannel(gInput.getText().toString(), Color.green(currentColor));
                int b = clampChannel(bInput.getText().toString(), Color.blue(currentColor));
                currentColor = Color.rgb(r, g, b);
                rgbToHsv(currentColor, hsv);
                syncAllViews(false);
            }
        };
        rInput.addTextChangedListener(rgbWatcher);
        gInput.addTextChangedListener(rgbWatcher);
        bInput.addTextChangedListener(rgbWatcher);
    }

    private void syncAllViews(boolean updateEditTexts) {
        swatchGridView.setSelectedColor(currentColor);
        spectrumPadView.setHueSat(hsv[0], hsv[1]);
        brightnessSliderView.setHueSatValue(hsv[0], hsv[1], hsv[2]);
        brightnessPercentTv.setText(Math.round(hsv[2] * 100f) + "%");
        splitPreviewView.setCurrentColor(currentColor);
        if (opacitySliderView != null) {
            opacitySliderView.setColorAndOpacity(currentColor, currentOpacity);
            syncOpacityLabel();
        }
        if (updateEditTexts) {
            isUpdatingInputs = true;
            hexInput.setText(formatHexRgb(currentColor));
            rInput.setText(String.valueOf(Color.red(currentColor)));
            gInput.setText(String.valueOf(Color.green(currentColor)));
            bInput.setText(String.valueOf(Color.blue(currentColor)));
            isUpdatingInputs = false;
        } else {
            isUpdatingInputs = true;
            if (!hexInput.hasFocus()) {
                hexInput.setText(formatHexRgb(currentColor));
            }
            if (!rInput.hasFocus()) {
                rInput.setText(String.valueOf(Color.red(currentColor)));
            }
            if (!gInput.hasFocus()) {
                gInput.setText(String.valueOf(Color.green(currentColor)));
            }
            if (!bInput.hasFocus()) {
                bInput.setText(String.valueOf(Color.blue(currentColor)));
            }
            isUpdatingInputs = false;
        }
    }

    private void syncOpacityLabel() {
        if (opacityPercentTv != null) {
            opacityPercentTv.setText(currentOpacity + "%");
        }
    }

    private void refreshRecentSlots() {
        for (int i = 0; i < RECENT_LIMIT; i++) {
            View slot = recentSlots[i];
            View wrap = (View) slot.getParent();
            if (recentColors != null && i < recentColors.length) {
                final int c = recentColors[i];
                slot.setBackground(roundRect(c, dp(17), dp(1), 0x44FFFFFF));
                wrap.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        currentColor = c;
                        rgbToHsv(currentColor, hsv);
                        syncAllViews(true);
                    }
                });
            } else {
                slot.setBackground(roundRect(
                        palette.isDark ? 0xFF2B2B30 : palette.secondarySurface,
                        dp(17), dp(1),
                        palette.isDark ? 0x22FFFFFF : palette.secondaryStroke));
                wrap.setOnClickListener(null);
            }
        }
    }

    private GradientDrawable roundRect(int fill, int radiusPx, int strokePx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fill);
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0) {
            gd.setStroke(strokePx, strokeColor);
        }
        return gd;
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    // --- Inner Custom Views (Zero allocations in onDraw) ---

    private static final class SwatchGridView extends View {
        interface OnSwatchListener {
            void onSwatchSelected(int color);
        }

        private final float density;
        private final Paint cellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint selStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint selShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF clipRect = new RectF();
        private final RectF cellRect = new RectF();
        private final float cornerRadius;

        private int selCol = -1;
        private int selRow = -1;
        private OnSwatchListener listener;

        SwatchGridView(Context ctx, float density) {
            super(ctx);
            this.density = density;
            this.cornerRadius = 12f * density;
            selStrokePaint.setStyle(Paint.Style.STROKE);
            selStrokePaint.setStrokeWidth(2.2f * density);
            selShadowPaint.setStyle(Paint.Style.STROKE);
            selShadowPaint.setStrokeWidth(3.6f * density);
            selShadowPaint.setColor(0x55000000);
        }

        void setOnSwatchListener(OnSwatchListener listener) {
            this.listener = listener;
        }

        void setSelectedColor(int color) {
            int rgb = 0xFF000000 | (color & 0x00FFFFFF);
            int nextCol = -1;
            int nextRow = -1;
            for (int c = 0; c < SAMSUNG_SWATCHES.length; c++) {
                for (int r = 0; r < SAMSUNG_SWATCHES[c].length; r++) {
                    if (SAMSUNG_SWATCHES[c][r] == rgb) {
                        nextCol = c;
                        nextRow = r;
                        break;
                    }
                }
                if (nextCol >= 0) break;
            }
            if (selCol != nextCol || selRow != nextRow) {
                selCol = nextCol;
                selRow = nextRow;
                invalidate();
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            clipPath.reset();
            clipRect.set(0f, 0f, w, h);
            clipPath.addRoundRect(clipRect, cornerRadius, cornerRadius, Path.Direction.CW);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            int cols = SAMSUNG_SWATCHES.length;
            int rows = SAMSUNG_SWATCHES[0].length;
            float cw = w / (float) cols;
            float ch = h / (float) rows;

            int save = canvas.save();
            canvas.clipPath(clipPath);
            for (int c = 0; c < cols; c++) {
                float left = c * cw;
                float right = (c == cols - 1) ? w : (left + cw);
                for (int r = 0; r < rows; r++) {
                    float top = r * ch;
                    float bottom = (r == rows - 1) ? h : (top + ch);
                    cellPaint.setColor(SAMSUNG_SWATCHES[c][r]);
                    cellRect.set(left, top, right, bottom);
                    canvas.drawRect(cellRect, cellPaint);
                }
            }
            canvas.restoreToCount(save);

            if (selCol >= 0 && selRow >= 0) {
                float outset = 1.5f * density;
                float left = selCol * cw - outset;
                float top = selRow * ch - outset;
                float right = (selCol + 1) * cw + outset;
                float bottom = (selRow + 1) * ch + outset;
                int selColor = SAMSUNG_SWATCHES[selCol][selRow];
                cellRect.set(left, top, right, bottom);
                canvas.drawRoundRect(cellRect, 4f * density, 4f * density, selShadowPaint);
                cellPaint.setColor(selColor);
                canvas.drawRoundRect(cellRect, 4f * density, 4f * density, cellPaint);
                boolean light = ((selColor >> 16) & 0xFF) * 0.299f
                        + ((selColor >> 8) & 0xFF) * 0.587f
                        + (selColor & 0xFF) * 0.114f > 205f;
                selStrokePaint.setColor(light ? 0xAA000000 : 0xFFFFFFFF);
                canvas.drawRoundRect(cellRect, 4f * density, 4f * density, selStrokePaint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                int cols = SAMSUNG_SWATCHES.length;
                int rows = SAMSUNG_SWATCHES[0].length;
                int w = getWidth();
                int h = getHeight();
                if (w > 0 && h > 0) {
                    int c = Math.max(0, Math.min(cols - 1, (int) (event.getX() / w * cols)));
                    int r = Math.max(0, Math.min(rows - 1, (int) (event.getY() / h * rows)));
                    if (c != selCol || r != selRow) {
                        selCol = c;
                        selRow = r;
                        invalidate();
                        if (listener != null) {
                            listener.onSwatchSelected(SAMSUNG_SWATCHES[c][r]);
                        }
                    }
                }
                return true;
            }
            return super.onTouchEvent(event);
        }
    }

    private static final class SpectrumPadView extends View {
        interface OnHueSatListener {
            void onHueSatChanged(float hue, float sat);
        }

        private final float density;
        private final float cornerRadius;
        private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint cursorFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cursorWhite = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cursorDark = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF clipRect = new RectF();

        private Bitmap cachedBitmap;
        private float hue = 0f;
        private float sat = 1f;
        private OnHueSatListener listener;

        SpectrumPadView(Context ctx, float density) {
            super(ctx);
            this.density = density;
            this.cornerRadius = 12f * density;
            cursorWhite.setStyle(Paint.Style.STROKE);
            cursorWhite.setStrokeWidth(2.4f * density);
            cursorWhite.setColor(0xFFFFFFFF);
            cursorDark.setStyle(Paint.Style.STROKE);
            cursorDark.setStrokeWidth(1.0f * density);
            cursorDark.setColor(0x88000000);
        }

        void setOnHueSatListener(OnHueSatListener listener) {
            this.listener = listener;
        }

        void setHueSat(float h, float s) {
            float nh = ((h % 360f) + 360f) % 360f;
            float ns = Math.max(0f, Math.min(1f, s));
            if (Math.abs(hue - nh) > 0.05f || Math.abs(sat - ns) > 0.001f) {
                hue = nh;
                sat = ns;
                invalidate();
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            clipPath.reset();
            clipRect.set(0f, 0f, w, h);
            clipPath.addRoundRect(clipRect, cornerRadius, cornerRadius, Path.Direction.CW);
            recycleBitmap();
            if (w > 0 && h > 0) {
                int bw = Math.min(w, 240);
                int bh = Math.min(h, 160);
                cachedBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                int[] pixels = new int[bw * bh];
                for (int y = 0; y < bh; y++) {
                    float sy = y / (float) Math.max(1, bh - 1);
                    for (int x = 0; x < bw; x++) {
                        float hx = (x / (float) Math.max(1, bw - 1)) * 360f;
                        pixels[y * bw + x] = hsvToRgb(hx, sy, 1f);
                    }
                }
                cachedBitmap.setPixels(pixels, 0, bw, 0, 0, bw, bh);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (cachedBitmap != null && !cachedBitmap.isRecycled()) {
                int save = canvas.save();
                canvas.clipPath(clipPath);
                canvas.drawBitmap(cachedBitmap, null, clipRect, bitmapPaint);
                canvas.restoreToCount(save);
            }
            float cx = (hue / 360f) * w;
            float cy = sat * h;
            float r = 10f * density;
            cursorFill.setColor(hsvToRgb(hue, sat, 1f));
            canvas.drawCircle(cx, cy, r, cursorFill);
            canvas.drawCircle(cx, cy, r, cursorWhite);
            canvas.drawCircle(cx, cy, r + 1.2f * density, cursorDark);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                int w = getWidth();
                int h = getHeight();
                if (w > 0 && h > 0) {
                    hue = Math.max(0f, Math.min(360f, (event.getX() / w) * 360f));
                    sat = Math.max(0f, Math.min(1f, event.getY() / h));
                    invalidate();
                    if (listener != null) {
                        listener.onHueSatChanged(hue, sat);
                    }
                }
                return true;
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onDetachedFromWindow() {
            recycleBitmap();
            super.onDetachedFromWindow();
        }

        private void recycleBitmap() {
            if (cachedBitmap != null) {
                if (!cachedBitmap.isRecycled()) cachedBitmap.recycle();
                cachedBitmap = null;
            }
        }
    }

    private static final class BrightnessSliderView extends View {
        interface OnValueChangedListener {
            void onValueChanged(float value);
        }

        private final float density;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();

        private int maxColor = Color.WHITE;
        private float value = 1f;
        private boolean shaderDirty = true;
        private OnValueChangedListener listener;

        BrightnessSliderView(Context ctx, float density) {
            super(ctx);
            this.density = density;
            thumbFill.setColor(0xFFFFFFFF);
            thumbStroke.setStyle(Paint.Style.STROKE);
            thumbStroke.setStrokeWidth(1.2f * density);
            thumbStroke.setColor(0x55000000);
        }

        void setOnValueChangedListener(OnValueChangedListener listener) {
            this.listener = listener;
        }

        void setHueSatValue(float h, float s, float v) {
            int nextMax = hsvToRgb(h, s, 1f);
            float nv = Math.max(0f, Math.min(1f, v));
            if (nextMax != maxColor) {
                maxColor = nextMax;
                shaderDirty = true;
            }
            if (Math.abs(value - nv) > 0.001f || shaderDirty) {
                value = nv;
                invalidate();
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            shaderDirty = true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float pad = 10f * density;
            float trackH = 18f * density;
            float top = (h - trackH) * 0.5f;
            trackRect.set(pad, top, w - pad, top + trackH);
            if (shaderDirty) {
                trackPaint.setShader(new LinearGradient(
                        trackRect.left, 0f, trackRect.right, 0f,
                        0xFF000000, maxColor, Shader.TileMode.CLAMP));
                shaderDirty = false;
            }
            canvas.drawRoundRect(trackRect, trackH * 0.5f, trackH * 0.5f, trackPaint);

            float cx = trackRect.left + value * trackRect.width();
            float cy = h * 0.5f;
            float r = 9f * density;
            canvas.drawCircle(cx, cy, r, thumbFill);
            canvas.drawCircle(cx, cy, r, thumbStroke);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                float pad = 10f * density;
                float usable = Math.max(1f, getWidth() - pad * 2f);
                value = Math.max(0f, Math.min(1f, (event.getX() - pad) / usable));
                invalidate();
                if (listener != null) {
                    listener.onValueChanged(value);
                }
                return true;
            }
            return super.onTouchEvent(event);
        }
    }

    private static final class OpacitySliderView extends View {
        interface OnOpacityChangedListener {
            void onOpacityChanged(int opacityPercent);
        }

        private final float density;
        private final Paint gradPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF trackRect = new RectF();

        private Bitmap checkerBitmap;
        private int opaqueColor = Color.WHITE;
        private int opacity = 100;
        private boolean shaderDirty = true;
        private OnOpacityChangedListener listener;

        OpacitySliderView(Context ctx, float density) {
            super(ctx);
            this.density = density;
            thumbFill.setColor(0xFFFFFFFF);
            thumbStroke.setStyle(Paint.Style.STROKE);
            thumbStroke.setStrokeWidth(1.2f * density);
            thumbStroke.setColor(0x55000000);
        }

        void setOnOpacityChangedListener(OnOpacityChangedListener listener) {
            this.listener = listener;
        }

        void setColorAndOpacity(int color, int op) {
            int nextOpaque = 0xFF000000 | (color & 0x00FFFFFF);
            int nextOp = Math.max(0, Math.min(100, op));
            if (nextOpaque != opaqueColor) {
                opaqueColor = nextOpaque;
                shaderDirty = true;
            }
            if (opacity != nextOp || shaderDirty) {
                opacity = nextOp;
                invalidate();
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            shaderDirty = true;
            recycleChecker();
            float pad = 10f * density;
            float trackH = 18f * density;
            int bw = Math.max(1, Math.round(w - pad * 2f));
            int bh = Math.max(1, Math.round(trackH));
            checkerBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            int cell = Math.max(4, Math.round(4f * density));
            int[] px = new int[bw * bh];
            for (int y = 0; y < bh; y++) {
                for (int x = 0; x < bw; x++) {
                    boolean dark = ((x / cell) + (y / cell)) % 2 == 0;
                    px[y * bw + x] = dark ? 0xFF424247 : 0xFF686870;
                }
            }
            checkerBitmap.setPixels(px, 0, bw, 0, 0, bw, bh);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float pad = 10f * density;
            float trackH = 18f * density;
            float top = (h - trackH) * 0.5f;
            trackRect.set(pad, top, w - pad, top + trackH);
            clipPath.reset();
            clipPath.addRoundRect(trackRect, trackH * 0.5f, trackH * 0.5f, Path.Direction.CW);

            if (checkerBitmap != null && !checkerBitmap.isRecycled()) {
                int save = canvas.save();
                canvas.clipPath(clipPath);
                canvas.drawBitmap(checkerBitmap, null, trackRect, bmpPaint);
                canvas.restoreToCount(save);
            }

            if (shaderDirty) {
                gradPaint.setShader(new LinearGradient(
                        trackRect.left, 0f, trackRect.right, 0f,
                        opaqueColor & 0x00FFFFFF, opaqueColor, Shader.TileMode.CLAMP));
                shaderDirty = false;
            }
            canvas.drawRoundRect(trackRect, trackH * 0.5f, trackH * 0.5f, gradPaint);

            float cx = trackRect.left + (opacity / 100f) * trackRect.width();
            float cy = h * 0.5f;
            float r = 9f * density;
            canvas.drawCircle(cx, cy, r, thumbFill);
            canvas.drawCircle(cx, cy, r, thumbStroke);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                float pad = 10f * density;
                float usable = Math.max(1f, getWidth() - pad * 2f);
                opacity = Math.max(0, Math.min(100, Math.round(((event.getX() - pad) / usable) * 100f)));
                invalidate();
                if (listener != null) {
                    listener.onOpacityChanged(opacity);
                }
                return true;
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onDetachedFromWindow() {
            recycleChecker();
            super.onDetachedFromWindow();
        }

        private void recycleChecker() {
            if (checkerBitmap != null) {
                if (!checkerBitmap.isRecycled()) checkerBitmap.recycle();
                checkerBitmap = null;
            }
        }
    }

    private static final class SplitColorPreviewView extends View {
        private final float density;
        private final int initialColor;
        private int currentColor;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint divPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF rect = new RectF();
        private Runnable onRestoreInitial;

        SplitColorPreviewView(Context ctx, float density, int initialColor) {
            super(ctx);
            this.density = density;
            this.initialColor = initialColor;
            this.currentColor = initialColor;
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1f * density);
            borderPaint.setColor(0x33FFFFFF);
            divPaint.setColor(0x33FFFFFF);
            divPaint.setStrokeWidth(1f * density);
        }

        void setOnRestoreInitialListener(Runnable listener) {
            this.onRestoreInitial = listener;
        }

        void setCurrentColor(int color) {
            int next = 0xFF000000 | (color & 0x00FFFFFF);
            if (currentColor != next) {
                currentColor = next;
                invalidate();
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            clipPath.reset();
            rect.set(0f, 0f, w, h);
            float r = 12f * density;
            clipPath.addRoundRect(rect, r, r, Path.Direction.CW);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float half = w * 0.5f;
            int save = canvas.save();
            canvas.clipPath(clipPath);
            fillPaint.setColor(initialColor);
            canvas.drawRect(0f, 0f, half, h, fillPaint);
            fillPaint.setColor(currentColor);
            canvas.drawRect(half, 0f, w, h, fillPaint);
            canvas.drawLine(half, 0f, half, h, divPaint);
            canvas.restoreToCount(save);

            float r = 12f * density;
            rect.set(0.5f * density, 0.5f * density, w - 0.5f * density, h - 0.5f * density);
            canvas.drawRoundRect(rect, r, r, borderPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                if (event.getX() <= getWidth() * 0.5f && onRestoreInitial != null) {
                    onRestoreInitial.run();
                }
                return true;
            }
            return event.getActionMasked() == MotionEvent.ACTION_DOWN || super.onTouchEvent(event);
        }
    }

    private static final class DashedDividerView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        DashedDividerView(Context ctx, float density) {
            super(ctx);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f * density);
            paint.setColor(0x33FFFFFF);
            paint.setPathEffect(new DashPathEffect(new float[]{4f * density, 4f * density}, 0f));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float y = getHeight() * 0.5f;
            canvas.drawLine(0f, y, getWidth(), y, paint);
        }
    }
}
