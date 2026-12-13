package io.github.tavataan.nowbarcolor;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reusable One UI 8.5 sub-screen controller (mounted on {@link OneUiCollapsingScreen})
 * allowing users to search, inspect, toggle, manually add, or reset packages excluded from
 * Now Bar Synced Lyrics lookups.
 */
final class IgnoredAppsScreenController {

    interface Host {
        ConfigManager.Config getConfig();
        void onIgnoredPackagesChanged();
        void onScreenVisibilityWillChange(boolean opening, boolean animate);
        View getUnderlayScreenView();
        int getRootWidthPx();
    }

    private static final class AppEntry {
        final String packageName;
        final String label;
        final String lowerLabel;
        final String lowerPkg;
        final boolean installed;
        final boolean sortIgnoredFirst;

        AppEntry(String packageName, String label, boolean installed, boolean sortIgnoredFirst) {
            this.packageName = packageName;
            this.label = label;
            this.lowerLabel = label.toLowerCase(Locale.ROOT);
            this.lowerPkg = packageName.toLowerCase(Locale.ROOT);
            this.installed = installed;
            this.sortIgnoredFirst = sortIgnoredFirst;
        }
    }

    private static final PathInterpolator ONE_UI_PAGE_EASING =
            new PathInterpolator(0.22f, 0.25f, 0.0f, 1.0f);

    private final Activity activity;
    private final Host host;
    private final float density;
    private final OneUiThemePalette palette;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private final Map<String, Drawable> iconCache = new ConcurrentHashMap<>();

    private final OneUiCollapsingScreen screen;
    private final LinearLayout contentContainer;
    private TextView descTv;
    private TextView resetBtn;
    private TextView addBtn;
    private EditText searchInput;
    private ImageView clearSearchBtn;
    private TextView statusLabel;
    private LinearLayout installedListContainer;
    private LinearLayout uninstalledSectionCard;
    private LinearLayout uninstalledHeaderRow;
    private TextView uninstalledHeaderTv;
    private View uninstalledChevronView;
    private LinearLayout uninstalledListContainer;

    private final List<AppEntry> allInstalledEntries = new ArrayList<>();
    private final List<AppEntry> allUninstalledEntries = new ArrayList<>();
    private String currentQuery = "";
    private boolean isOpen = false;
    private boolean isTransitioning = false;
    private boolean isLoadingApps = false;
    private boolean uninstalledExpanded = false;
    private boolean updatingUi = false;
    private int loadGeneration = 0;

    IgnoredAppsScreenController(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
        this.density = activity.getResources().getDisplayMetrics().density;
        this.palette = OneUiThemePalette.of(activity);

        this.screen = new OneUiCollapsingScreen(activity);
        this.screen.setTitle(I18n.get(activity, "lyrics_ignored_apps_title"));
        this.screen.setBackContentDescription(I18n.get(activity, "nav_back_cd"));
        this.screen.setExtraBottomPaddingPx(dp(28));
        this.screen.setOnBackClickListener(new Runnable() {
            @Override
            public void run() {
                close(true);
            }
        });
        this.screen.setVisibility(View.GONE);
        this.contentContainer = this.screen.getContentContainer();

        buildScreenLayout();
    }

    OneUiCollapsingScreen getRootView() {
        return screen;
    }

    boolean isOpen() {
        return isOpen;
    }

    void applySystemInsets(int left, int top, int right, int bottom) {
        screen.applySystemInsets(left, top, right, bottom);
    }

    void setContentMaxWidthPx(int maxWidthPx) {
        screen.setContentMaxWidthPx(maxWidthPx);
    }

    void refreshLanguage() {
        screen.setTitle(I18n.get(activity, "lyrics_ignored_apps_title"));
        screen.setBackContentDescription(I18n.get(activity, "nav_back_cd"));
        if (descTv != null) descTv.setText(I18n.get(activity, "lyrics_ignored_screen_desc"));
        if (resetBtn != null) resetBtn.setText(I18n.get(activity, "lyrics_ignored_reset_btn"));
        if (addBtn != null) addBtn.setText(I18n.get(activity, "lyrics_ignored_add_btn"));
        if (searchInput != null) searchInput.setHint(I18n.get(activity, "lyrics_ignored_search_hint"));
        if (clearSearchBtn != null) {
            clearSearchBtn.setContentDescription(I18n.get(activity, "lyrics_ignored_search_clear_cd"));
        }
        if (isOpen) {
            renderFilteredLists();
        }
    }

    void open() {
        if (isOpen || isTransitioning) {
            return;
        }
        isOpen = true;
        isTransitioning = true;
        uninstalledExpanded = false;
        currentQuery = "";
        updatingUi = true;
        if (searchInput != null) {
            searchInput.setText("");
        }
        if (clearSearchBtn != null) {
            clearSearchBtn.setVisibility(View.GONE);
        }
        updatingUi = false;

        refreshLanguage();
        screen.resetScrollToTop();
        reloadAppsAsync(true);

        int w = Math.max(320, host.getRootWidthPx());
        host.onScreenVisibilityWillChange(true, true);

        screen.animate().setListener(null);
        screen.animate().cancel();
        screen.setVisibility(View.VISIBLE);
        screen.setTranslationX(w);
        screen.setAlpha(0.88f);
        screen.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(280L)
                .setInterpolator(ONE_UI_PAGE_EASING)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        isTransitioning = false;
                        View underlay = host.getUnderlayScreenView();
                        if (underlay != null && isOpen) {
                            underlay.setTranslationX(0f);
                        }
                    }
                })
                .start();

        View underlay = host.getUnderlayScreenView();
        if (underlay != null) {
            underlay.animate().setListener(null);
            underlay.animate().cancel();
            underlay.animate()
                    .translationX(-w * 0.16f)
                    .setDuration(280L)
                    .setInterpolator(ONE_UI_PAGE_EASING)
                    .start();
        }
    }

    void close(boolean animate) {
        if (!isOpen) {
            return;
        }
        if (animate && isTransitioning) {
            return;
        }
        hideSoftKeyboard();
        isOpen = false;
        loadGeneration++;

        View underlay = host.getUnderlayScreenView();
        if (!animate) {
            screen.animate().setListener(null);
            screen.animate().cancel();
            screen.setVisibility(View.GONE);
            screen.setTranslationX(0f);
            screen.setAlpha(1f);
            if (underlay != null) {
                underlay.animate().cancel();
                underlay.setTranslationX(0f);
            }
            isTransitioning = false;
            host.onScreenVisibilityWillChange(false, false);
            return;
        }

        isTransitioning = true;
        int w = Math.max(320, host.getRootWidthPx());
        host.onScreenVisibilityWillChange(false, true);

        if (underlay != null) {
            underlay.animate().setListener(null);
            underlay.animate().cancel();
            underlay.setTranslationX(-w * 0.16f);
            underlay.animate()
                    .translationX(0f)
                    .setDuration(260L)
                    .setInterpolator(ONE_UI_PAGE_EASING)
                    .start();
        }

        screen.animate().setListener(null);
        screen.animate().cancel();
        screen.animate()
                .translationX(w)
                .alpha(0.88f)
                .setDuration(260L)
                .setInterpolator(ONE_UI_PAGE_EASING)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        screen.setVisibility(View.GONE);
                        screen.setTranslationX(0f);
                        screen.setAlpha(1f);
                        if (underlay != null) {
                            underlay.setTranslationX(0f);
                        }
                        isTransitioning = false;
                    }
                })
                .start();
    }

    void destroy() {
        loadGeneration++;
        uiHandler.removeCallbacksAndMessages(null);
        bgExecutor.shutdownNow();
        iconCache.clear();
    }

    private void buildScreenLayout() {
        contentContainer.setPadding(dp(14), dp(4), dp(14), dp(8));

        // 1. First Island: Description + Reset & Add Manual Package Actions
        LinearLayout introCard = new LinearLayout(activity);
        introCard.setOrientation(LinearLayout.VERTICAL);
        introCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        introCard.setBackground(roundRect(palette.cardSurface, dp(26), 1, palette.cardStroke));
        LinearLayout.LayoutParams introLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        introLp.bottomMargin = dp(12);
        introCard.setLayoutParams(introLp);
        WinterThemeManager.applyFrostToFirstIsland(introCard, dp(26));

        descTv = new TextView(activity);
        descTv.setText(I18n.get(activity, "lyrics_ignored_screen_desc"));
        descTv.setTextColor(palette.textSecondary);
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        descTv.setLineSpacing(dp(2), 1.0f);
        introCard.addView(descTv);

        LinearLayout actionsRow = new LinearLayout(activity);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = dp(12);

        resetBtn = buildActionPill(
                I18n.get(activity, "lyrics_ignored_reset_btn"),
                palette.secondarySurface,
                palette.secondaryStroke,
                palette.textPrimary);
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showResetDefaultsDialog();
            }
        });
        actionsRow.addView(resetBtn, new LinearLayout.LayoutParams(0, dp(40), 1f));

        addBtn = buildActionPill(
                I18n.get(activity, "lyrics_ignored_add_btn"),
                palette.isDark ? 0xFF192A46 : palette.accentBlueSoftBg,
                palette.isDark ? 0xFF2E5894 : 0x330381FE,
                palette.isDark ? 0xFF8EC0FF : palette.accentBlue);
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAddPackageDialog();
            }
        });
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        addLp.leftMargin = dp(8);
        actionsRow.addView(addBtn, addLp);

        introCard.addView(actionsRow, actionsLp);
        contentContainer.addView(introCard);

        // 2. Search Bar Pill (#17171A)
        LinearLayout searchBar = new LinearLayout(activity);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setPadding(dp(14), dp(4), dp(8), dp(4));
        searchBar.setBackground(roundRect(palette.cardSurface, dp(24), 1, palette.cardStroke));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        searchLp.bottomMargin = dp(12);
        searchBar.setLayoutParams(searchLp);

        ImageView searchIcon = new ImageView(activity);
        searchIcon.setImageDrawable(new MagnifierDrawable(density, palette.textSecondary));
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        siLp.rightMargin = dp(10);
        searchBar.addView(searchIcon, siLp);

        searchInput = new EditText(activity);
        searchInput.setBackground(null);
        searchInput.setTextColor(palette.textPrimary);
        searchInput.setHintTextColor(palette.textTertiary);
        searchInput.setHint(I18n.get(activity, "lyrics_ignored_search_hint"));
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchInput.setPadding(0, dp(6), dp(4), dp(6));
        searchInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    hideSoftKeyboard();
                    return true;
                }
                return false;
            }
        });
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (updatingUi) return;
                currentQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                if (clearSearchBtn != null) {
                    clearSearchBtn.setVisibility(currentQuery.isEmpty() ? View.GONE : View.VISIBLE);
                }
                renderFilteredLists();
            }
        });
        searchBar.addView(searchInput, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        clearSearchBtn = new ImageView(activity);
        clearSearchBtn.setContentDescription(I18n.get(activity, "lyrics_ignored_search_clear_cd"));
        clearSearchBtn.setScaleType(ImageView.ScaleType.CENTER);
        clearSearchBtn.setImageDrawable(new CloseDrawable(density, palette.textSecondary));
        clearSearchBtn.setVisibility(View.GONE);
        clearSearchBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(palette.rippleColor),
                null,
                ovalMask()));
        clearSearchBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (searchInput != null) {
                    searchInput.setText("");
                }
            }
        });
        searchBar.addView(clearSearchBtn, new LinearLayout.LayoutParams(dp(36), dp(36)));
        contentContainer.addView(searchBar);

        // 3. Loading / Empty state label
        statusLabel = new TextView(activity);
        statusLabel.setTextColor(palette.textSecondary);
        statusLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        statusLabel.setGravity(Gravity.CENTER_HORIZONTAL);
        statusLabel.setPadding(dp(12), dp(24), dp(12), dp(24));
        statusLabel.setVisibility(View.GONE);
        contentContainer.addView(statusLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 4. Installed apps list container
        installedListContainer = new LinearLayout(activity);
        installedListContainer.setOrientation(LinearLayout.VERTICAL);
        contentContainer.addView(installedListContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 5. Collapsible uninstalled / manual packages container
        uninstalledSectionCard = new LinearLayout(activity);
        uninstalledSectionCard.setOrientation(LinearLayout.VERTICAL);
        uninstalledSectionCard.setBackground(roundRect(palette.cardSurface, dp(22), 1, palette.cardStroke));
        uninstalledSectionCard.setClipToOutline(true);
        LinearLayout.LayoutParams uCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uCardLp.topMargin = dp(8);
        uninstalledSectionCard.setLayoutParams(uCardLp);
        uninstalledSectionCard.setVisibility(View.GONE);

        uninstalledHeaderRow = new LinearLayout(activity);
        uninstalledHeaderRow.setOrientation(LinearLayout.HORIZONTAL);
        uninstalledHeaderRow.setGravity(Gravity.CENTER_VERTICAL);
        uninstalledHeaderRow.setPadding(dp(16), dp(14), dp(16), dp(14));
        uninstalledHeaderRow.setBackground(new RippleDrawable(
                ColorStateList.valueOf(palette.rippleColor),
                null,
                roundRect(0xFFFFFFFF, dp(22), 0, 0)));
        uninstalledHeaderRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                uninstalledExpanded = !uninstalledExpanded;
                updateUninstalledSectionExpansion();
            }
        });

        uninstalledHeaderTv = new TextView(activity);
        uninstalledHeaderTv.setTextColor(0xFFC8CFDF);
        uninstalledHeaderTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        uninstalledHeaderTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        uninstalledHeaderRow.addView(uninstalledHeaderTv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        uninstalledChevronView = new View(activity);
        uninstalledChevronView.setBackground(new DownChevronDrawable(density));
        uninstalledHeaderRow.addView(uninstalledChevronView, new LinearLayout.LayoutParams(dp(18), dp(18)));
        uninstalledSectionCard.addView(uninstalledHeaderRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        uninstalledListContainer = new LinearLayout(activity);
        uninstalledListContainer.setOrientation(LinearLayout.VERTICAL);
        uninstalledListContainer.setPadding(dp(10), 0, dp(10), dp(10));
        uninstalledListContainer.setVisibility(View.GONE);
        uninstalledSectionCard.addView(uninstalledListContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        contentContainer.addView(uninstalledSectionCard);
    }

    private void reloadAppsAsync(boolean showLoadingIfEmpty) {
        final int gen = ++loadGeneration;
        if (showLoadingIfEmpty && allInstalledEntries.isEmpty() && statusLabel != null) {
            isLoadingApps = true;
            statusLabel.setText(I18n.get(activity, "lyrics_ignored_loading"));
            statusLabel.setVisibility(View.VISIBLE);
            installedListContainer.removeAllViews();
            uninstalledSectionCard.setVisibility(View.GONE);
        }

        final ConfigManager.Config cfgSnapshot = host.getConfig();
        final Set<String> ignoredSnapshot = (cfgSnapshot != null)
                ? new HashSet<>(cfgSnapshot.ignoredLyricsPackages)
                : LyricsPackageFilter.createDefaultIgnoredPackages();
        final String selfPkg = activity.getPackageName();

        bgExecutor.execute(new Runnable() {
            @Override
            public void run() {
                PackageManager pm = activity.getPackageManager();
                Map<String, AppEntry> installedMap = new HashMap<>();

                if (pm != null) {
                    try {
                        Intent launcherIntent = new Intent(Intent.ACTION_MAIN);
                        launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);
                        List<ResolveInfo> resolved = pm.queryIntentActivities(launcherIntent, 0);
                        if (resolved != null) {
                            for (ResolveInfo ri : resolved) {
                                if (ri == null || ri.activityInfo == null) continue;
                                String rawPkg = ri.activityInfo.packageName;
                                String pkg = LyricsPackageFilter.normalizePackage(rawPkg);
                                if (pkg.isEmpty() || pkg.equals(LyricsPackageFilter.normalizePackage(selfPkg))) {
                                    continue;
                                }
                                if (installedMap.containsKey(pkg)) continue;
                                CharSequence labelCs = ri.loadLabel(pm);
                                String label = (labelCs != null && labelCs.toString().trim().length() > 0)
                                        ? labelCs.toString().trim() : rawPkg;
                                installedMap.put(pkg, new AppEntry(
                                        pkg,
                                        label,
                                        true,
                                        LyricsPackageFilter.isPackageIgnored(pkg, ignoredSnapshot)));
                            }
                        }
                    } catch (Throwable ignored) {}

                    // Check non-launcher installed packages that happen to be in ignoredSnapshot
                    for (String pkg : ignoredSnapshot) {
                        String norm = LyricsPackageFilter.normalizePackage(pkg);
                        if (norm.isEmpty() || installedMap.containsKey(norm)) {
                            continue;
                        }
                        try {
                            ApplicationInfo ai = pm.getApplicationInfo(norm, 0);
                            if (ai != null) {
                                CharSequence cs = ai.loadLabel(pm);
                                String label = (cs != null && cs.toString().trim().length() > 0)
                                        ? cs.toString().trim() : norm;
                                installedMap.put(norm, new AppEntry(norm, label, true, true));
                            }
                        } catch (Throwable ignored) {}
                    }
                }

                List<AppEntry> installed = new ArrayList<>(installedMap.values());
                Collections.sort(installed, new Comparator<AppEntry>() {
                    @Override
                    public int compare(AppEntry a, AppEntry b) {
                        if (a.sortIgnoredFirst != b.sortIgnoredFirst) {
                            return a.sortIgnoredFirst ? -1 : 1;
                        }
                        int cmp = a.label.compareToIgnoreCase(b.label);
                        return cmp != 0 ? cmp : a.packageName.compareTo(b.packageName);
                    }
                });

                List<AppEntry> uninstalled = new ArrayList<>();
                for (String pkg : ignoredSnapshot) {
                    String norm = LyricsPackageFilter.normalizePackage(pkg);
                    if (norm.isEmpty() || installedMap.containsKey(norm)) {
                        continue;
                    }
                    uninstalled.add(new AppEntry(norm, norm, false, true));
                }
                Collections.sort(uninstalled, new Comparator<AppEntry>() {
                    @Override
                    public int compare(AppEntry a, AppEntry b) {
                        return a.packageName.compareTo(b.packageName);
                    }
                });

                // Warm icon cache for initial ignored + top screenfuls off main thread
                if (pm != null) {
                    int warmLimit = Math.min(installed.size(), 40);
                    for (int i = 0; i < warmLimit; i++) {
                        if (gen != loadGeneration) return;
                        String pkg = installed.get(i).packageName;
                        if (!iconCache.containsKey(pkg)) {
                            try {
                                Drawable d = pm.getApplicationIcon(pkg);
                                if (d != null) {
                                    iconCache.put(pkg, d);
                                }
                            } catch (Throwable ignored) {}
                        }
                    }
                }

                uiHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != loadGeneration || !isOpen) {
                            return;
                        }
                        isLoadingApps = false;
                        allInstalledEntries.clear();
                        allInstalledEntries.addAll(installed);
                        allUninstalledEntries.clear();
                        allUninstalledEntries.addAll(uninstalled);
                        renderFilteredLists();
                    }
                });
            }
        });
    }

    private void renderFilteredLists() {
        if (installedListContainer == null || uninstalledListContainer == null) {
            return;
        }
        installedListContainer.removeAllViews();
        uninstalledListContainer.removeAllViews();

        if (isLoadingApps) {
            return;
        }

        ConfigManager.Config cfg = host.getConfig();
        Set<String> ignoredSet = (cfg != null) ? cfg.ignoredLyricsPackages : null;
        String q = currentQuery;

        List<AppEntry> matchedInstalled = new ArrayList<>();
        for (AppEntry e : allInstalledEntries) {
            if (q.isEmpty() || e.lowerLabel.contains(q) || e.lowerPkg.contains(q)) {
                matchedInstalled.add(e);
            }
        }

        List<AppEntry> matchedUninstalled = new ArrayList<>();
        for (AppEntry e : allUninstalledEntries) {
            if (q.isEmpty() || e.lowerPkg.contains(q)) {
                matchedUninstalled.add(e);
            }
        }

        for (int i = 0; i < matchedInstalled.size(); i++) {
            AppEntry entry = matchedInstalled.get(i);
            boolean isIgnored = LyricsPackageFilter.isPackageIgnored(entry.packageName, ignoredSet);
            View row = buildAppRow(entry, isIgnored, true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            installedListContainer.addView(row, lp);
        }

        if (matchedUninstalled.isEmpty()) {
            uninstalledSectionCard.setVisibility(View.GONE);
        } else {
            uninstalledSectionCard.setVisibility(View.VISIBLE);
            uninstalledHeaderTv.setText(String.format(
                    Locale.getDefault(),
                    I18n.get(activity, "lyrics_ignored_uninstalled_header"),
                    matchedUninstalled.size()));
            for (int i = 0; i < matchedUninstalled.size(); i++) {
                AppEntry entry = matchedUninstalled.get(i);
                boolean isIgnored = LyricsPackageFilter.isPackageIgnored(entry.packageName, ignoredSet);
                View row = buildAppRow(entry, isIgnored, false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i < matchedUninstalled.size() - 1) {
                    lp.bottomMargin = dp(6);
                }
                uninstalledListContainer.addView(row, lp);
            }
            if (!q.isEmpty()) {
                uninstalledExpanded = true;
            }
            updateUninstalledSectionExpansion();
        }

        if (matchedInstalled.isEmpty() && matchedUninstalled.isEmpty()) {
            statusLabel.setText(I18n.get(activity, "lyrics_ignored_empty_search"));
            statusLabel.setVisibility(View.VISIBLE);
        } else {
            statusLabel.setVisibility(View.GONE);
        }
    }

    private void updateUninstalledSectionExpansion() {
        if (uninstalledListContainer != null) {
            uninstalledListContainer.setVisibility(uninstalledExpanded ? View.VISIBLE : View.GONE);
        }
        if (uninstalledChevronView != null) {
            uninstalledChevronView.animate()
                    .rotation(uninstalledExpanded ? 180f : 0f)
                    .setDuration(180L)
                    .start();
        }
    }

    private View buildAppRow(final AppEntry entry, boolean isIgnored, boolean standaloneCard) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        int fill = standaloneCard
                ? palette.cardSurface
                : (palette.isDark ? 0xFF1F1F24 : palette.secondarySurface);
        int stroke = standaloneCard
                ? palette.cardStroke
                : (palette.isDark ? 0xFF313137 : palette.secondaryStroke);
        int radius = dp(standaloneCard ? 22 : 16);
        GradientDrawable bg = roundRect(fill, radius, 1, stroke);
        row.setBackground(new RippleDrawable(
                ColorStateList.valueOf(palette.rippleColor),
                bg,
                roundRect(0xFFFFFFFF, radius, 0, 0)));

        ImageView iconView = new ImageView(activity);
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconView.setTag(entry.packageName);
        if (entry.installed) {
            Drawable cached = iconCache.get(entry.packageName);
            if (cached != null) {
                iconView.setImageDrawable(cached);
            } else {
                iconView.setImageDrawable(new PackagePlaceholderDrawable(
                        density, palette.iconContainerBg, palette.textSecondary));
                bindIconAsync(entry.packageName, iconView);
            }
        } else {
            iconView.setImageDrawable(new PackagePlaceholderDrawable(
                    density, palette.iconContainerBg, palette.textSecondary));
        }
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        iconLp.rightMargin = dp(12);
        row.addView(iconView, iconLp);

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setPadding(0, 0, dp(10), 0);

        TextView titleTv = new TextView(activity);
        titleTv.setText(entry.label);
        titleTv.setTextColor(palette.textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setMaxLines(1);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(titleTv);

        TextView pkgTv = new TextView(activity);
        pkgTv.setText(entry.installed
                ? entry.packageName
                : I18n.get(activity, "lyrics_ignored_uninstalled_sub"));
        pkgTv.setTextColor(palette.textSecondary);
        pkgTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        pkgTv.setMaxLines(1);
        pkgTv.setEllipsize(TextUtils.TruncateAt.END);
        pkgTv.setPadding(0, dp(2), 0, 0);
        textCol.addView(pkgTv);

        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final OneUISwitch sw = new OneUISwitch(activity);
        sw.setChecked(isIgnored, false);
        sw.setOnCheckedChangeListener(new OneUISwitch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(OneUISwitch view, boolean isChecked) {
                if (updatingUi) return;
                ConfigManager.Config cfg = host.getConfig();
                if (cfg != null) {
                    cfg.setIgnoredLyricsPackage(entry.packageName, isChecked);
                    host.onIgnoredPackagesChanged();
                }
            }
        });
        row.addView(sw);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.toggleFromUser();
            }
        });
        return row;
    }

    private void bindIconAsync(final String packageName, ImageView imageView) {
        final WeakReference<ImageView> ref = new WeakReference<>(imageView);
        final int gen = loadGeneration;
        bgExecutor.execute(new Runnable() {
            @Override
            public void run() {
                if (gen != loadGeneration || !isOpen) return;
                Drawable loaded = iconCache.get(packageName);
                if (loaded == null) {
                    try {
                        PackageManager pm = activity.getPackageManager();
                        if (pm != null) {
                            loaded = pm.getApplicationIcon(packageName);
                            if (loaded != null) {
                                iconCache.put(packageName, loaded);
                            }
                        }
                    } catch (Throwable ignored) {}
                }
                if (loaded == null) return;
                final Drawable finalDrawable = loaded;
                uiHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != loadGeneration || !isOpen) return;
                        ImageView iv = ref.get();
                        if (iv != null && packageName.equals(iv.getTag())) {
                            iv.setImageDrawable(finalDrawable);
                        }
                    }
                });
            }
        });
    }

    private void showResetDefaultsDialog() {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(palette.elevatedSurface, dp(28), 1, palette.elevatedStroke));
        card.setPadding(dp(24), dp(22), dp(24), dp(14));

        TextView titleView = new TextView(activity);
        titleView.setText(I18n.get(activity, "lyrics_ignored_reset_title"));
        titleView.setTextColor(palette.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.bottomMargin = dp(10);
        card.addView(titleView, titleLp);

        TextView msgView = new TextView(activity);
        msgView.setText(I18n.get(activity, "lyrics_ignored_reset_msg"));
        msgView.setTextColor(palette.textSecondary);
        msgView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        msgView.setLineSpacing(dp(2), 1.0f);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        msgLp.bottomMargin = dp(18);
        card.addView(msgView, msgLp);

        LinearLayout actionsRow = buildDialogActionBar(
                I18n.get(activity, "cancel"),
                I18n.get(activity, "lyrics_ignored_reset_confirm"),
                new View.OnClickListener() {
                    @Override public void onClick(View v) { dialog.dismiss(); }
                },
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        ConfigManager.Config cfg = host.getConfig();
                        if (cfg != null) {
                            cfg.resetIgnoredLyricsPackagesToDefault();
                            host.onIgnoredPackagesChanged();
                            uninstalledExpanded = false;
                            reloadAppsAsync(false);
                            Toast.makeText(activity, I18n.get(activity, "lyrics_ignored_reset_toast"),
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                });
        card.addView(actionsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout wrapper = new FrameLayout(activity);
        wrapper.setPadding(dp(16), dp(16), dp(16), dp(16));
        wrapper.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(wrapper);
        dialog.show();
        if (win != null) {
            win.setLayout(
                    OneUiWindowLayoutSpec.resolveDialogWidthPx(activity, 0),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            OneUiThemePalette.applyDialogSystemBarAppearance(win, palette);
        }
    }

    private void showAddPackageDialog() {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(palette.elevatedSurface, dp(28), 1, palette.elevatedStroke));
        card.setPadding(dp(24), dp(22), dp(24), dp(14));

        TextView titleView = new TextView(activity);
        titleView.setText(I18n.get(activity, "lyrics_ignored_add_title"));
        titleView.setTextColor(palette.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.bottomMargin = dp(8);
        card.addView(titleView, titleLp);

        TextView msgView = new TextView(activity);
        msgView.setText(I18n.get(activity, "lyrics_ignored_add_desc"));
        msgView.setTextColor(palette.textSecondary);
        msgView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        msgView.setLineSpacing(dp(2), 1.0f);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        msgLp.bottomMargin = dp(12);
        card.addView(msgView, msgLp);

        final EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setHint(I18n.get(activity, "lyrics_ignored_add_hint"));
        input.setHintTextColor(palette.textTertiary);
        input.setTextColor(palette.textPrimary);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setBackground(roundRect(palette.inputBg, dp(14), 1, palette.inputStroke));
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inLp.bottomMargin = dp(18);
        card.addView(input, inLp);

        LinearLayout actionsRow = buildDialogActionBar(
                I18n.get(activity, "cancel"),
                I18n.get(activity, "lyrics_ignored_add_confirm"),
                new View.OnClickListener() {
                    @Override public void onClick(View v) { dialog.dismiss(); }
                },
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String raw = input.getText() != null ? input.getText().toString() : "";
                        String pkg = LyricsPackageFilter.normalizePackage(raw);
                        if (!LyricsPackageFilter.isValidPackageName(pkg)) {
                            Toast.makeText(activity, I18n.get(activity, "lyrics_ignored_add_invalid"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        dialog.dismiss();
                        ConfigManager.Config cfg = host.getConfig();
                        if (cfg != null) {
                            cfg.setIgnoredLyricsPackage(pkg, true);
                            host.onIgnoredPackagesChanged();
                            uninstalledExpanded = true;
                            reloadAppsAsync(false);
                            Toast.makeText(
                                    activity,
                                    String.format(Locale.getDefault(),
                                            I18n.get(activity, "lyrics_ignored_added_toast"), pkg),
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                });
        card.addView(actionsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout wrapper = new FrameLayout(activity);
        wrapper.setPadding(dp(16), dp(16), dp(16), dp(16));
        wrapper.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(wrapper);
        dialog.show();
        if (win != null) {
            win.setLayout(
                    OneUiWindowLayoutSpec.resolveDialogWidthPx(activity, 0),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            OneUiThemePalette.applyDialogSystemBarAppearance(win, palette);
        }
        input.requestFocus();
    }

    private LinearLayout buildDialogActionBar(
            String cancelText,
            String confirmText,
            View.OnClickListener onCancel,
            View.OnClickListener onConfirm) {
        LinearLayout actionsRow = new LinearLayout(activity);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView cancelBtn = new TextView(activity);
        cancelBtn.setText(cancelText);
        cancelBtn.setTextColor(palette.textSecondary);
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        cancelBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setMinimumHeight(dp(44));
        cancelBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(palette.rippleColor),
                null,
                roundRect(0xFFFFFFFF, dp(22), 0, 0)));
        cancelBtn.setOnClickListener(onCancel);
        actionsRow.addView(cancelBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View divider = new View(activity);
        divider.setBackgroundColor(palette.divider);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(dp(1), dp(20));
        divLp.leftMargin = dp(6);
        divLp.rightMargin = dp(6);
        actionsRow.addView(divider, divLp);

        TextView confirmBtn = new TextView(activity);
        confirmBtn.setText(confirmText);
        confirmBtn.setTextColor(0xFF3E91FF);
        confirmBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        confirmBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        confirmBtn.setGravity(Gravity.CENTER);
        confirmBtn.setMinimumHeight(dp(44));
        confirmBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x333E91FF),
                null,
                roundRect(0xFFFFFFFF, dp(22), 0, 0)));
        confirmBtn.setOnClickListener(onConfirm);
        actionsRow.addView(confirmBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        return actionsRow;
    }

    private TextView buildActionPill(String label, int fillColor, int strokeColor, int textColor) {
        TextView tv = new TextView(activity);
        tv.setText(label);
        tv.setTextColor(textColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(dp(10), 0, dp(10), 0);
        GradientDrawable bg = roundRect(fillColor, dp(20), 1, strokeColor);
        tv.setBackground(new RippleDrawable(
                ColorStateList.valueOf(palette.rippleColor),
                bg,
                roundRect(0xFFFFFFFF, dp(20), 0, 0)));
        return tv;
    }

    private void hideSoftKeyboard() {
        try {
            if (searchInput != null) {
                searchInput.clearFocus();
            }
            InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && screen.getWindowToken() != null) {
                imm.hideSoftInputFromWindow(screen.getWindowToken(), 0);
            }
        } catch (Throwable ignored) {}
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private GradientDrawable roundRect(int fillColor, int radiusPx, int strokeWidthPx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0) {
            gd.setStroke(strokeWidthPx, strokeColor);
        }
        return gd;
    }

    private GradientDrawable ovalMask() {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(0xFFFFFFFF);
        return gd;
    }

    private static final class MagnifierDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;

        MagnifierDrawable(float density, int color) {
            this.density = density;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * density);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float s = Math.min(b.width(), b.height());
            float cx = b.left + s * 0.43f;
            float cy = b.top + s * 0.43f;
            float r = s * 0.27f;
            canvas.drawCircle(cx, cy, r, paint);
            canvas.drawLine(cx + r * 0.72f, cy + r * 0.72f, b.left + s * 0.85f, b.top + s * 0.85f, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class CloseDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        CloseDrawable(float density, int color) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * density);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float inset = Math.min(b.width(), b.height()) * 0.34f;
            canvas.drawLine(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset, paint);
            canvas.drawLine(b.right - inset, b.top + inset, b.left + inset, b.bottom - inset, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class DownChevronDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        DownChevronDrawable(float density) {
            paint.setColor(0xFF9AA0B4);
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
            path.moveTo(b.left + w * 0.24f, b.top + h * 0.38f);
            path.lineTo(b.left + w * 0.50f, b.top + h * 0.64f);
            path.lineTo(b.left + w * 0.76f, b.top + h * 0.38f);
            canvas.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class PackagePlaceholderDrawable extends Drawable {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float radius;
        private final Path boxPath = new Path();

        PackagePlaceholderDrawable(float density, int bgColor, int fgColor) {
            this.radius = 12f * density;
            bgPaint.setColor(bgColor);
            fgPaint.setColor(fgColor);
            fgPaint.setStyle(Paint.Style.STROKE);
            fgPaint.setStrokeWidth(1.6f * density);
            fgPaint.setStrokeJoin(Paint.Join.ROUND);
            fgPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, bgPaint);
            float w = b.width();
            float h = b.height();
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float r = Math.min(w, h) * 0.26f;
            boxPath.rewind();
            boxPath.moveTo(cx, cy - r);
            boxPath.lineTo(cx + r * 0.88f, cy - r * 0.45f);
            boxPath.lineTo(cx + r * 0.88f, cy + r * 0.45f);
            boxPath.lineTo(cx, cy + r);
            boxPath.lineTo(cx - r * 0.88f, cy + r * 0.45f);
            boxPath.lineTo(cx - r * 0.88f, cy - r * 0.45f);
            boxPath.close();
            canvas.drawPath(boxPath, fgPaint);
            canvas.drawLine(cx - r * 0.88f, cy - r * 0.45f, cx, cy, fgPaint);
            canvas.drawLine(cx + r * 0.88f, cy - r * 0.45f, cx, cy, fgPaint);
            canvas.drawLine(cx, cy, cx, cy + r, fgPaint);
        }

        @Override public void setAlpha(int alpha) { bgPaint.setAlpha(alpha); fgPaint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { bgPaint.setColorFilter(cf); fgPaint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
