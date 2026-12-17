package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ConfigManager {
    public static final String TAG = "NowBarColor";
    public static final String PREFS_NAME = "nowbar_color_prefs";
    public static final String SETTINGS_KEY = "nowbar_color_config_json";
    public static final String ACTION_CONFIG_UPDATED = "io.github.tavataan.nowbarcolor.ACTION_CONFIG_UPDATED";

    public static final int MODE_FIXED_COLOR = 0;
    public static final int MODE_LOCK_WALLPAPER = 1;
    public static final int MODE_GRADIENT = 2;
    public static final int MODE_IMAGE = 3;
    public static final int MODE_SHORTS = 4;

    public static final int IMG_STYLE_ORIGINAL = 0;
    public static final int IMG_STYLE_BLUR = 1;
    public static final int IMG_STYLE_DUOTONE = 2;
    public static final int IMG_STYLE_NOIR = 3;
    public static final int IMG_STYLE_PIXEL = 4;
    public static final int IMG_STYLE_VIGNETTE = 5;
    public static final int IMG_STYLE_COUNT = 6;

    public static final int SCRIM_UNIFORM = 0;
    public static final int SCRIM_GRADIENT = 1;

    public static final int DUOTONE_MONET = 0;
    public static final int DUOTONE_MINT = 1;
    public static final int DUOTONE_SUNSET = 2;
    public static final int DUOTONE_CYBER = 3;
    public static final int DUOTONE_FUCHSIA = 4;
    public static final int DUOTONE_OCEAN = 5;
    public static final int DUOTONE_AMBER = 6;
    public static final int DUOTONE_CRIMSON = 7;
    public static final int DUOTONE_NOIR = 8;
    public static final int DUOTONE_COUNT = 9;

    public static final int DEFAULT_IMAGE_SCRIM = 40;
    public static final int MAX_IMAGE_SCRIM = 80;
    public static final int DEFAULT_IMAGE_BLUR = 45;
    public static final float AOD_IMAGE_DIM_VISIBILITY = 0.45f;
    public static final float MIN_CROP_ZOOM = 1.0f;
    public static final float MAX_CROP_ZOOM = 6.0f;

    public static final int WALLPAPER_PRIMARY = 0;
    public static final int WALLPAPER_SECONDARY = 1;
    public static final int WALLPAPER_MONET_ACCENT = 2;
    public static final int WALLPAPER_BOTTOM_AREA = 3;

    public static final int STYLE_SOLID = 0;
    public static final int STYLE_BLUR = 1;

    public static int clampImageStyle(int v) {
        return Math.max(0, Math.min(IMG_STYLE_COUNT - 1, v));
    }

    public static int clampImageScrimPercent(int v) {
        return Math.max(0, Math.min(MAX_IMAGE_SCRIM, v));
    }

    public static int clampImageBlurPercent(int v) {
        return Math.max(0, Math.min(100, v));
    }

    public static int clampScrimMode(int v) {
        return v == SCRIM_GRADIENT ? SCRIM_GRADIENT : SCRIM_UNIFORM;
    }

    public static int clampDuotonePreset(int v) {
        return (v >= 0 && v < DUOTONE_COUNT) ? v : DUOTONE_MONET;
    }

    public static float clampCropZoom(float z) {
        if (Float.isNaN(z) || Float.isInfinite(z)) return MIN_CROP_ZOOM;
        return Math.max(MIN_CROP_ZOOM, Math.min(MAX_CROP_ZOOM, z));
    }

    public static float clampCropPan(float p) {
        if (Float.isNaN(p) || Float.isInfinite(p)) return 0.5f;
        return Math.max(0.0f, Math.min(1.0f, p));
    }

    public static boolean isStyleCompatibleWithAnimated(int style) {
        int s = clampImageStyle(style);
        return s == IMG_STYLE_ORIGINAL || s == IMG_STYLE_DUOTONE
                || s == IMG_STYLE_NOIR || s == IMG_STYLE_VIGNETTE;
    }

    public static int normalizeAnimatedStyle(int style) {
        int s = clampImageStyle(style);
        return isStyleCompatibleWithAnimated(s) ? s : IMG_STYLE_ORIGINAL;
    }

    public static final String CAT_MEDIA = "media";
    public static final String CAT_TIMER_CLOCK = "timer_clock";
    public static final String CAT_RECORDER = "recorder";
    public static final String CAT_FLASHLIGHT = "flashlight";
    public static final String CAT_BATTERY = "battery";
    public static final String CAT_BRIEF = "brief";
    public static final String CAT_CALL = "call";
    public static final String CAT_MODES = "modes";
    public static final String CAT_SPORTS_MAPS_HEALTH = "sports_maps_health";
    public static final String CAT_OTHER_ONGOING = "other_ongoing";

    private static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor();

    public static class CategoryMeta {
        public final String id;
        public final String title;
        public final String subtitle;
        public final String iconName;
        public final String badgeText;
        public final int accentColor;

        public CategoryMeta(String id, String title, String subtitle, String iconName, int accentColor) {
            this.id = id;
            this.title = title;
            this.subtitle = subtitle;
            this.iconName = iconName;
            this.badgeText = "";
            this.accentColor = accentColor;
        }

        public int getIconResId(Context ctx) {
            if (ctx == null || iconName == null || iconName.isEmpty()) return 0;
            return ctx.getResources().getIdentifier(iconName, "drawable", ctx.getPackageName());
        }

        public String getTitle(Context ctx) {
            if (ctx == null) return this.title;
            String res = I18n.get(ctx, "cat_" + id + "_title");
            if (res == null || res.equals("cat_" + id + "_title")) {
                return this.title;
            }
            return res;
        }

        public String getSubtitle(Context ctx) {
            if (ctx == null) return this.subtitle;
            String res = I18n.get(ctx, "cat_" + id + "_desc");
            if (res == null || res.equals("cat_" + id + "_desc")) {
                return this.subtitle;
            }
            return res;
        }
    }

    public static final List<CategoryMeta> ALL_CATEGORIES = new ArrayList<>();

    static {
        ALL_CATEGORIES.add(new CategoryMeta(
                CAT_MEDIA,
                "Música y Multimedia",
                "Spotify, YouTube Music, Samsung Music y reproductores de audio/video",
                "ic_cat_media",
                0xFFEC407A
        ));
        ALL_CATEGORIES.add(new CategoryMeta(
                CAT_TIMER_CLOCK,
                "Reloj, Temporizador y Cronómetro",
                "Temporizadores en cuenta regresiva, cronómetro y alarmas de Reloj",
                "ic_cat_timer",
                0xFF42A5F5
        ));
        ALL_CATEGORIES.add(new CategoryMeta(
                CAT_RECORDER,
                "Grabadora de Voz",
                "Notas de voz y grabaciones de audio en curso en pantalla de bloqueo",
                "ic_cat_recorder",
                0xFFEF5350
        ));
        ALL_CATEGORIES.add(new CategoryMeta(
                CAT_FLASHLIGHT,
                "Linterna",
                "Cápsula de linterna activa y controles rápidos en pantalla de bloqueo",
                "ic_cat_flashlight",
                0xFFFFB300
        ));
        ALL_CATEGORIES.add(new CategoryMeta(
                CAT_BATTERY,
                "Batería y Carga",
                "Cápsula de estado de batería y animación de carga rápida",
                "ic_cat_battery",
                0xFF66BB6A
        ));
        ALL_CATEGORIES.add(new CategoryMeta(
                CAT_BRIEF,
                "Now Brief e Inteligencia Artificial",
                "Resumen diario inteligente de Samsung, clima y sugerencias Galaxy AI",
                "ic_cat_brief",
                0xFFAB47BC
        ));
        ALL_CATEGORIES.add(new CategoryMeta(
                CAT_CALL,
                "Llamadas en Curso",
                "Cápsula de llamada activa, teléfono y llamadas VoIP en segundo plano",
                "ic_cat_call",
                0xFF26A69A
        ));
        ALL_CATEGORIES.add(new CategoryMeta(
                CAT_MODES,
                "Modos y Rutinas",
                "Modo Sueño, Conducción, Ejercicio, Trabajo y Rutinas de Bixby",
                "ic_cat_modes",
                0xFF5C6BC0
        ));
        ALL_CATEGORIES.add(new CategoryMeta(
                CAT_SPORTS_MAPS_HEALTH,
                "Deportes, Mapas y Salud",
                "Marcadores deportivos de Google, navegación en vivo y Samsung Health",
                "ic_cat_sports",
                0xFFFFA726
        ));
        ALL_CATEGORIES.add(new CategoryMeta(
                CAT_OTHER_ONGOING,
                "Otras Actividades en Vivo",
                "Intérprete, Smart View, compartición en vivo, contactos y apps de terceros",
                "ic_cat_other",
                0xFF78909C
        ));
    }

    public static class CategoryConfig {
        public boolean enabled = true;
        public boolean useCustomColor = false;
        public int customColor = 0xFF1E88E5;
        public boolean useCustomOpacity = false;
        public int customOpacity = 92;
        public int customColorMode = MODE_FIXED_COLOR;
        public int customGradientStart = 0xFF1477FF;
        public int customGradientEnd = 0xFF9D4EDD;
        public boolean customGradientVertical = false;
        public long customImageRev = 0L;
        public int customImageStyle = IMG_STYLE_ORIGINAL;
        public int customImageBlurPercent = DEFAULT_IMAGE_BLUR;
        public int customImageScrimPercent = DEFAULT_IMAGE_SCRIM;
        public int customImageScrimMode = SCRIM_UNIFORM;
        public int customImageDuotonePreset = DUOTONE_MONET;
        public int customImageDomColor = 0xFF1E88E5;
        public int customImageLuma = 128;
        public boolean customImageAnimated = false;
        public boolean customImageAnimPrebaked = false;
        public float customImageCropZoom = 1.0f;
        public float customImageCropPanX = 0.5f;
        public float customImageCropPanY = 0.5f;
        public long customShortRev = 0L;
        public int customShortDomColor = 0xFF1A1D24;
        public int customShortLuma = 64;
        public int customShortScrimPercent = DEFAULT_IMAGE_SCRIM;
        public int customShortFps = CapsuleVideoSpec.DEFAULT_FPS;
        public long customShortDurationMs = 0L;
        public long customShortStartMs = 0L;
        public long customShortEndMs = 0L;
        public float customShortCropZoom = 1.0f;
        public float customShortCropPanX = 0.5f;
        public float customShortCropPanY = 0.5f;
        public String customShortSourceUri = "";
        public boolean keepChargingCapsuleVisible = false;

        public CategoryConfig() {}

        public CategoryConfig(boolean enabled, boolean useCustomColor, int customColor) {
            this.enabled = enabled;
            this.useCustomColor = useCustomColor;
            this.customColor = customColor;
            this.useCustomOpacity = false;
            this.customOpacity = 92;
        }

        public CategoryConfig(boolean enabled, boolean useCustomColor, int customColor, boolean useCustomOpacity, int customOpacity) {
            this.enabled = enabled;
            this.useCustomColor = useCustomColor;
            this.customColor = customColor;
            this.useCustomOpacity = useCustomOpacity;
            this.customOpacity = customOpacity;
        }
    }

    /** Linear RGB interpolation at the middle of two colors (opaque). */
    public static int midpointRgb(int a, int b) {
        int r = (((a >> 16) & 0xFF) + ((b >> 16) & 0xFF)) / 2;
        int g = (((a >> 8) & 0xFF) + ((b >> 8) & 0xFF)) / 2;
        int bl = ((a & 0xFF) + (b & 0xFF)) / 2;
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    public static int applyOpacity(int rgb, int opacityPercent) {
        int clamped = Math.max(0, Math.min(100, opacityPercent));
        int alpha = Math.round((clamped / 100.0f) * 255.0f);
        return (alpha << 24) | (rgb & 0x00FFFFFF);
    }

    /** Scales an ARGB color's alpha channel by a normalized visibility factor (0.0..1.0). */
    public static int scaleAlpha(int argb, float factor) {
        if (factor >= 0.999f) return argb;
        if (factor <= 0.005f) return argb & 0x00FFFFFF;
        int alpha = Math.max(0, Math.min(255, Math.round(((argb >>> 24) & 0xFF) * factor)));
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }

    public static class Config {
        public boolean masterEnabled = true;
        public int colorMode = MODE_FIXED_COLOR;
        public int wallpaperVariant = WALLPAPER_PRIMARY;
        public int styleMode = STYLE_SOLID;
        public boolean hideBgOnAod = false;
        public int opacity = 92; // Solid fill opacity 0..100
        public int blurIntensity = OneUiBlurSpec.DEFAULT_BLUR_INTENSITY; // 0..100 -> 16px..100px
        public int blurTintOpacity = OneUiBlurSpec.DEFAULT_TINT_OPACITY; // 25..85
        public int globalColor = 0xFF1E88E5;
        public int gradientStartColor = 0xFF1477FF;
        public int gradientEndColor = 0xFF9D4EDD;
        public boolean gradientVertical = false;
        public long imageRev = 0L;
        public int imageStyle = IMG_STYLE_ORIGINAL;
        public int imageBlurPercent = DEFAULT_IMAGE_BLUR;
        public int imageScrimPercent = DEFAULT_IMAGE_SCRIM;
        public int imageScrimMode = SCRIM_UNIFORM;
        public int imageDuotonePreset = DUOTONE_MONET;
        public int imageDomColor = 0xFF1E88E5;
        public int imageLuma = 128;
        public boolean imageAnimated = false;
        public boolean imageAnimPrebaked = false;
        public float imageCropZoom = 1.0f;
        public float imageCropPanX = 0.5f;
        public float imageCropPanY = 0.5f;
        public long shortRev = 0L;
        public int shortDomColor = 0xFF1A1D24;
        public int shortLuma = 64;
        public int shortScrimPercent = DEFAULT_IMAGE_SCRIM;
        public int shortFps = CapsuleVideoSpec.DEFAULT_FPS;
        public long shortDurationMs = 0L;
        public long shortStartMs = 0L;
        public long shortEndMs = 0L;
        public float shortCropZoom = 1.0f;
        public float shortCropPanX = 0.5f;
        public float shortCropPanY = 0.5f;
        public String shortSourceUri = "";
        public int cachedWallpaperPrimary = 0xFF1E88E5;
        public int cachedWallpaperSecondary = 0xFF3949AB;
        public int cachedWallpaperAccent = 0xFF00ACC1;
        public int cachedWallpaperBottom = 0xFF1565C0;

        // Neon Border (combinable overlay layer, disabled by default)
        public boolean neonEnabled = false;
        public int neonPreset = NeonBorderSpec.PRESET_GALAXY_AI;
        public int neonMode = NeonBorderSpec.MODE_CONTINUOUS;
        public int neonDirection = NeonBorderSpec.DIR_CW;
        public float neonSpeed = 1.0f;
        public float neonThicknessDp = 2.5f;
        public int neonGlow = 65;
        public int neonTail = 100;
        public int neonSaturation = 110;
        public int neonFps = NeonBorderSpec.FPS_30;
        public boolean neonAdaptive = false;
        public int[] neonColors = NeonBorderSpec.getPreset(NeonBorderSpec.PRESET_GALAXY_AI).copyColors();

        // Synced Lyrics on Media capsule (disabled by default)
        public boolean lyricsEnabled = false;
        public int lyricsStylePreset = LyricsBackgroundRenderer.PRESET_KINETIC_3D_TUNNEL;
        public int lyricsBgOpacity = LyricsBackgroundRenderer.DEFAULT_BG_OPACITY; // 10..75
        public int lyricsOffsetMs = 0; // -2000..+2000
        public int lyricsPauseBehavior = 0; // 0 = hide on pause, 1 = freeze current line
        public boolean lyricsShowTitleOnInstrumental = true;
        public boolean lyricsAnimateTransitions = true;
        public boolean allowPlainLyricsFallback = true;
        public boolean hideMediaTitle = false;
        public boolean hideMediaControls = false;
        public boolean ignoredLyricsPackagesCustomized = false;
        public final Set<String> ignoredLyricsPackages = LyricsPackageFilter.createDefaultIgnoredPackages();

        // Lockscreen screen-off timeout extension (+10s)
        public boolean extendLockscreenTimeout = false;
        public boolean extendLockscreenTimeoutOnlyWithMedia = true;

        public final Map<String, CategoryConfig> categories = new LinkedHashMap<>();

        public Config() {
            for (CategoryMeta meta : ALL_CATEGORIES) {
                categories.put(meta.id, new CategoryConfig(true, false, globalColor));
            }
        }

        public CategoryConfig getCategory(String id) {
            CategoryConfig cc = categories.get(id);
            if (cc == null) {
                cc = new CategoryConfig(true, false, globalColor);
                categories.put(id, cc);
            }
            return cc;
        }

        public void setIgnoredLyricsPackage(String packageName, boolean ignored) {
            String norm = LyricsPackageFilter.normalizePackage(packageName);
            if (norm.isEmpty()) {
                return;
            }
            ignoredLyricsPackagesCustomized = true;
            if (ignored) {
                ignoredLyricsPackages.add(norm);
            } else {
                ignoredLyricsPackages.remove(norm);
            }
        }

        public void clearIgnoredLyricsPackages() {
            ignoredLyricsPackagesCustomized = true;
            ignoredLyricsPackages.clear();
        }

        public void resetIgnoredLyricsPackagesToDefault() {
            ignoredLyricsPackagesCustomized = false;
            ignoredLyricsPackages.clear();
            ignoredLyricsPackages.addAll(LyricsPackageFilter.DEFAULT_IGNORED_PACKAGES);
        }

        public int resolveGlobalBaseRgb(Integer liveWallpaperColor) {
            if (colorMode == MODE_SHORTS) {
                return shortDomColor | 0xFF000000;
            }
            if (colorMode == MODE_IMAGE) {
                return imageDomColor | 0xFF000000;
            }
            if (colorMode == MODE_GRADIENT) {
                // Solid fallback (e.g. blur tint / GenUI views): midpoint of the gradient
                return midpointRgb(gradientStartColor, gradientEndColor);
            }
            if (colorMode == MODE_LOCK_WALLPAPER) {
                if (liveWallpaperColor != null && liveWallpaperColor != 0) {
                    return liveWallpaperColor | 0xFF000000;
                }
                switch (wallpaperVariant) {
                    case WALLPAPER_SECONDARY:
                        return cachedWallpaperSecondary | 0xFF000000;
                    case WALLPAPER_MONET_ACCENT:
                        return cachedWallpaperAccent | 0xFF000000;
                    case WALLPAPER_BOTTOM_AREA:
                        return cachedWallpaperBottom | 0xFF000000;
                    case WALLPAPER_PRIMARY:
                    default:
                        return cachedWallpaperPrimary | 0xFF000000;
                }
            }
            return globalColor | 0xFF000000;
        }

        public int resolveBaseRgbForCategory(String categoryId, Integer liveWallpaperColor) {
            CategoryConfig cc = getCategory(categoryId);
            if (cc.useCustomColor) {
                if (cc.customColorMode == MODE_SHORTS) {
                    return cc.customShortDomColor | 0xFF000000;
                }
                if (cc.customColorMode == MODE_IMAGE) {
                    return cc.customImageDomColor | 0xFF000000;
                }
                if (cc.customColorMode == MODE_GRADIENT) {
                    return midpointRgb(cc.customGradientStart, cc.customGradientEnd);
                }
                return cc.customColor | 0xFF000000;
            }
            return resolveGlobalBaseRgb(liveWallpaperColor);
        }

        public boolean isImageActiveForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            if (cc.useCustomColor) {
                if (cc.customColorMode == MODE_SHORTS) return cc.customShortRev > 0L;
                return cc.customColorMode == MODE_IMAGE && cc.customImageRev > 0L;
            }
            if (colorMode == MODE_SHORTS) return shortRev > 0L;
            return colorMode == MODE_IMAGE && imageRev > 0L;
        }

        public String resolveImageSlotForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            if (cc.useCustomColor) {
                if (cc.customColorMode == MODE_SHORTS && cc.customShortRev > 0L) {
                    return "short_cat_" + categoryId;
                }
                return (cc.customColorMode == MODE_IMAGE && cc.customImageRev > 0L)
                        ? ("cat_" + categoryId)
                        : null;
            }
            if (colorMode == MODE_SHORTS && shortRev > 0L) return "short_global";
            return (colorMode == MODE_IMAGE && imageRev > 0L) ? "global" : null;
        }

        public long resolveImageRevForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            if (cc.useCustomColor) {
                if (cc.customColorMode == MODE_SHORTS) return cc.customShortRev;
                if (cc.customColorMode == MODE_IMAGE) return cc.customImageRev;
                return 0L;
            }
            if (colorMode == MODE_SHORTS) return shortRev;
            return colorMode == MODE_IMAGE ? imageRev : 0L;
        }

        public boolean isImageAnimatedForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            if (cc.useCustomColor) {
                if (cc.customColorMode == MODE_SHORTS) return cc.customShortRev > 0L;
                if (cc.customColorMode == MODE_IMAGE) return cc.customImageAnimated;
                return false;
            }
            if (colorMode == MODE_SHORTS) return shortRev > 0L;
            return colorMode == MODE_IMAGE && imageAnimated;
        }

        public boolean isImageAnimPrebakedForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            if (cc.useCustomColor) {
                if (cc.customColorMode == MODE_SHORTS) return cc.customShortRev > 0L;
                if (cc.customColorMode == MODE_IMAGE) return cc.customImageAnimated && cc.customImageAnimPrebaked;
                return false;
            }
            if (colorMode == MODE_SHORTS) return shortRev > 0L;
            return colorMode == MODE_IMAGE && imageAnimated && imageAnimPrebaked;
        }

        public int resolveImageStyleForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            if (cc.useCustomColor) {
                if (cc.customColorMode == MODE_SHORTS) return IMG_STYLE_ORIGINAL;
                int raw = (cc.customColorMode == MODE_IMAGE) ? cc.customImageStyle : imageStyle;
                return (isImageAnimatedForCategory(categoryId) && !isImageAnimPrebakedForCategory(categoryId))
                        ? normalizeAnimatedStyle(raw)
                        : clampImageStyle(raw);
            }
            if (colorMode == MODE_SHORTS) return IMG_STYLE_ORIGINAL;
            return (isImageAnimatedForCategory(categoryId) && !isImageAnimPrebakedForCategory(categoryId))
                    ? normalizeAnimatedStyle(imageStyle)
                    : clampImageStyle(imageStyle);
        }

        public int resolveImageDuotonePresetForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            int raw = (cc.useCustomColor && cc.customColorMode == MODE_IMAGE)
                    ? cc.customImageDuotonePreset
                    : imageDuotonePreset;
            return clampDuotonePreset(raw);
        }

        public float resolveImageCropZoomForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            float raw;
            if (cc.useCustomColor) {
                raw = (cc.customColorMode == MODE_SHORTS) ? cc.customShortCropZoom
                        : (cc.customColorMode == MODE_IMAGE ? cc.customImageCropZoom : imageCropZoom);
            } else {
                raw = (colorMode == MODE_SHORTS) ? shortCropZoom : imageCropZoom;
            }
            return clampCropZoom(raw);
        }

        public float resolveImageCropPanXForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            float raw;
            if (cc.useCustomColor) {
                raw = (cc.customColorMode == MODE_SHORTS) ? cc.customShortCropPanX
                        : (cc.customColorMode == MODE_IMAGE ? cc.customImageCropPanX : imageCropPanX);
            } else {
                raw = (colorMode == MODE_SHORTS) ? shortCropPanX : imageCropPanX;
            }
            return clampCropPan(raw);
        }

        public float resolveImageCropPanYForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            float raw;
            if (cc.useCustomColor) {
                raw = (cc.customColorMode == MODE_SHORTS) ? cc.customShortCropPanY
                        : (cc.customColorMode == MODE_IMAGE ? cc.customImageCropPanY : imageCropPanY);
            } else {
                raw = (colorMode == MODE_SHORTS) ? shortCropPanY : imageCropPanY;
            }
            return clampCropPan(raw);
        }

        public int resolveImageScrimPercentForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            int raw;
            if (cc.useCustomColor) {
                raw = (cc.customColorMode == MODE_SHORTS) ? cc.customShortScrimPercent
                        : (cc.customColorMode == MODE_IMAGE ? cc.customImageScrimPercent : imageScrimPercent);
            } else {
                raw = (colorMode == MODE_SHORTS) ? shortScrimPercent : imageScrimPercent;
            }
            return clampImageScrimPercent(raw);
        }

        public int resolveImageScrimModeForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            if (cc.useCustomColor) {
                if (cc.customColorMode == MODE_SHORTS) return SCRIM_UNIFORM;
                int raw = (cc.customColorMode == MODE_IMAGE) ? cc.customImageScrimMode : imageScrimMode;
                return clampScrimMode(raw);
            }
            if (colorMode == MODE_SHORTS) return SCRIM_UNIFORM;
            return clampScrimMode(imageScrimMode);
        }

        public int resolveImageDomColorForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            int raw;
            if (cc.useCustomColor) {
                raw = (cc.customColorMode == MODE_SHORTS) ? cc.customShortDomColor
                        : (cc.customColorMode == MODE_IMAGE ? cc.customImageDomColor : imageDomColor);
            } else {
                raw = (colorMode == MODE_SHORTS) ? shortDomColor : imageDomColor;
            }
            return raw | 0xFF000000;
        }

        public int resolveImageLumaForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            int raw;
            if (cc.useCustomColor) {
                raw = (cc.customColorMode == MODE_SHORTS) ? cc.customShortLuma
                        : (cc.customColorMode == MODE_IMAGE ? cc.customImageLuma : imageLuma);
            } else {
                raw = (colorMode == MODE_SHORTS) ? shortLuma : imageLuma;
            }
            return Math.max(0, Math.min(255, raw));
        }

        public int resolveImageContrastArgbForCategory(String categoryId) {
            return OneUiBlurSpec.computeImageContrastArgb(
                    resolveImageLumaForCategory(categoryId),
                    resolveImageScrimPercentForCategory(categoryId),
                    resolveImageScrimModeForCategory(categoryId));
        }

        public int resolveGlobalFinalArgb(Integer liveWallpaperColor) {
            return applyOpacity(resolveGlobalBaseRgb(liveWallpaperColor), opacity);
        }

        public int resolveOpacityForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            return (cc != null && cc.useCustomColor && cc.useCustomOpacity) ? cc.customOpacity : opacity;
        }

        public int resolveFinalArgbForCategory(String categoryId, Integer liveWallpaperColor) {
            return applyOpacity(resolveBaseRgbForCategory(categoryId, liveWallpaperColor),
                    resolveOpacityForCategory(categoryId));
        }

        /** Returns {startArgb, endArgb} with opacity applied, or null if the global mode is not a gradient. */
        public int[] resolveGlobalGradientArgb() {
            if (colorMode != MODE_GRADIENT) return null;
            return new int[]{
                    applyOpacity(gradientStartColor, opacity),
                    applyOpacity(gradientEndColor, opacity)
            };
        }

        /** Returns {startArgb, endArgb} with effective opacity applied, or null if this category is not a gradient. */
        public int[] resolveGradientArgbForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            if (cc.useCustomColor) {
                if (cc.customColorMode != MODE_GRADIENT) return null;
                int op = resolveOpacityForCategory(categoryId);
                return new int[]{
                        applyOpacity(cc.customGradientStart, op),
                        applyOpacity(cc.customGradientEnd, op)
                };
            }
            return resolveGlobalGradientArgb();
        }

        public boolean resolveGradientVerticalForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            if (cc != null && cc.useCustomColor) {
                return cc.customColorMode == MODE_GRADIENT && cc.customGradientVertical;
            }
            return colorMode == MODE_GRADIENT && gradientVertical;
        }

        public int resolveBlurRadiusPx() {
            return OneUiBlurSpec.radiusPxFromPercent(blurIntensity);
        }

        public int resolveBlurTintOpacityForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            int raw = (cc != null && cc.useCustomColor && cc.useCustomOpacity) ? cc.customOpacity : blurTintOpacity;
            return OneUiBlurSpec.clampTintOpacity(raw);
        }

        public int resolveGlobalBlurFinalArgb(Integer liveWallpaperColor) {
            return OneUiBlurSpec.applyTintOpacity(resolveGlobalBaseRgb(liveWallpaperColor), blurTintOpacity);
        }

        public int resolveBlurFinalArgbForCategory(String categoryId, Integer liveWallpaperColor) {
            return OneUiBlurSpec.applyTintOpacity(
                    resolveBaseRgbForCategory(categoryId, liveWallpaperColor),
                    resolveBlurTintOpacityForCategory(categoryId));
        }

        public int[] resolveGlobalBlurGradientArgb() {
            if (colorMode != MODE_GRADIENT) return null;
            return new int[]{
                    OneUiBlurSpec.applyTintOpacity(gradientStartColor, blurTintOpacity),
                    OneUiBlurSpec.applyTintOpacity(gradientEndColor, blurTintOpacity)
            };
        }

        public int[] resolveBlurGradientArgbForCategory(String categoryId) {
            CategoryConfig cc = getCategory(categoryId);
            if (cc.useCustomColor) {
                if (cc.customColorMode != MODE_GRADIENT) return null;
                int tintOp = resolveBlurTintOpacityForCategory(categoryId);
                return new int[]{
                        OneUiBlurSpec.applyTintOpacity(cc.customGradientStart, tintOp),
                        OneUiBlurSpec.applyTintOpacity(cc.customGradientEnd, tintOp)
                };
            }
            return resolveGlobalBlurGradientArgb();
        }

        public void applyNeonPreset(int presetId) {
            int clamped = NeonBorderSpec.clampPreset(presetId);
            if (clamped == NeonBorderSpec.PRESET_CUSTOM) {
                neonPreset = NeonBorderSpec.PRESET_CUSTOM;
                return;
            }
            NeonBorderSpec.Preset p = NeonBorderSpec.getPreset(clamped);
            neonPreset = p.id;
            neonMode = p.mode;
            neonDirection = p.direction;
            neonSpeed = p.speed;
            neonThicknessDp = p.thicknessDp;
            neonGlow = p.glow;
            neonTail = p.tail;
            neonSaturation = p.saturation;
            neonAdaptive = p.adaptive;
            neonColors = p.copyColors();
        }

        public int[] resolveNeonPalette(int fallbackCapsuleColor) {
            if (neonAdaptive) {
                return NeonBorderSpec.buildAdaptivePalette(
                        cachedWallpaperPrimary,
                        cachedWallpaperSecondary,
                        cachedWallpaperAccent,
                        cachedWallpaperBottom,
                        fallbackCapsuleColor);
            }
            return NeonBorderSpec.sanitizePalette(neonColors);
        }

        public String toJsonString() {
            try {
                JSONObject root = new JSONObject();
                root.put("masterEnabled", masterEnabled);
                root.put("colorMode", colorMode);
                root.put("wallpaperVariant", wallpaperVariant);
                root.put("styleMode", styleMode);
                root.put("hideBgOnAod", hideBgOnAod);
                root.put("opacity", opacity);
                root.put("blurIntensity", blurIntensity);
                root.put("blurTintOpacity", blurTintOpacity);
                root.put("globalColor", globalColor);
                root.put("gradientStartColor", gradientStartColor);
                root.put("gradientEndColor", gradientEndColor);
                root.put("gradientVertical", gradientVertical);
                root.put("imageRev", imageRev);
                root.put("imageStyle", imageStyle);
                root.put("imageBlurPercent", imageBlurPercent);
                root.put("imageScrimPercent", imageScrimPercent);
                root.put("imageScrimMode", imageScrimMode);
                root.put("imageDuotonePreset", imageDuotonePreset);
                root.put("imageDomColor", imageDomColor);
                root.put("imageLuma", imageLuma);
                root.put("imageAnimated", imageAnimated);
                root.put("imageAnimPrebaked", imageAnimPrebaked);
                root.put("imageCropZoom", clampCropZoom(imageCropZoom));
                root.put("imageCropPanX", clampCropPan(imageCropPanX));
                root.put("imageCropPanY", clampCropPan(imageCropPanY));
                root.put("shortRev", shortRev);
                root.put("shortDomColor", shortDomColor);
                root.put("shortLuma", shortLuma);
                root.put("shortScrimPercent", clampImageScrimPercent(shortScrimPercent));
                root.put("shortFps", CapsuleVideoSpec.clampFps(shortFps));
                root.put("shortDurationMs", Math.max(0L, shortDurationMs));
                root.put("shortStartMs", Math.max(0L, shortStartMs));
                root.put("shortEndMs", Math.max(0L, shortEndMs));
                root.put("shortCropZoom", clampCropZoom(shortCropZoom));
                root.put("shortCropPanX", clampCropPan(shortCropPanX));
                root.put("shortCropPanY", clampCropPan(shortCropPanY));
                root.put("shortSourceUri", shortSourceUri != null ? shortSourceUri : "");
                root.put("cachedWallpaperPrimary", cachedWallpaperPrimary);
                root.put("cachedWallpaperSecondary", cachedWallpaperSecondary);
                root.put("cachedWallpaperAccent", cachedWallpaperAccent);
                root.put("cachedWallpaperBottom", cachedWallpaperBottom);

                root.put("neonEnabled", neonEnabled);
                root.put("neonPreset", NeonBorderSpec.clampPreset(neonPreset));
                root.put("neonMode", NeonBorderSpec.clampMode(neonMode));
                root.put("neonDirection", NeonBorderSpec.clampDirection(neonDirection));
                root.put("neonSpeed", NeonBorderSpec.clampSpeed(neonSpeed));
                root.put("neonThicknessDp", NeonBorderSpec.clampThicknessDp(neonThicknessDp));
                root.put("neonGlow", NeonBorderSpec.clampGlow(neonGlow));
                root.put("neonTail", NeonBorderSpec.clampTail(neonTail));
                root.put("neonSaturation", NeonBorderSpec.clampSaturation(neonSaturation));
                root.put("neonFps", NeonBorderSpec.normalizeFps(neonFps));
                root.put("neonAdaptive", neonAdaptive);
                root.put("neonColors", NeonBorderSpec.encodeColorsCsv(neonColors));

                root.put("lyricsEnabled", lyricsEnabled);
                root.put("lyricsStylePreset", LyricsBackgroundRenderer.clampPreset(lyricsStylePreset));
                root.put("lyricsBgOpacity", LyricsBackgroundRenderer.clampBgOpacity(lyricsBgOpacity));
                root.put("lyricsOffsetMs", Math.max(-2000, Math.min(2000, lyricsOffsetMs)));
                root.put("lyricsPauseBehavior", lyricsPauseBehavior == 1 ? 1 : 0);
                root.put("lyricsShowTitleOnInstrumental", lyricsShowTitleOnInstrumental);
                root.put("lyricsAnimateTransitions", lyricsAnimateTransitions);
                root.put("allowPlainLyricsFallback", allowPlainLyricsFallback);
                root.put("hideMediaTitle", hideMediaTitle);
                root.put("hideMediaControls", hideMediaControls);
                root.put("ignoredLyricsPackagesCustomized", ignoredLyricsPackagesCustomized);
                JSONArray ignoredArr = new JSONArray();
                for (String pkg : ignoredLyricsPackages) {
                    String norm = LyricsPackageFilter.normalizePackage(pkg);
                    if (!norm.isEmpty()) {
                        ignoredArr.put(norm);
                    }
                }
                root.put("ignoredLyricsPackages", ignoredArr);
                root.put("extendLockscreenTimeout", extendLockscreenTimeout);
                root.put("extendLockscreenTimeoutOnlyWithMedia", extendLockscreenTimeoutOnlyWithMedia);

                JSONObject catsObj = new JSONObject();
                for (Map.Entry<String, CategoryConfig> entry : categories.entrySet()) {
                    JSONObject cObj = new JSONObject();
                    CategoryConfig cc = entry.getValue();
                    cObj.put("enabled", cc.enabled);
                    cObj.put("useCustomColor", cc.useCustomColor);
                    cObj.put("customColor", cc.customColor);
                    cObj.put("useCustomOpacity", cc.useCustomOpacity);
                    cObj.put("customOpacity", cc.customOpacity);
                    cObj.put("customColorMode", cc.customColorMode);
                    cObj.put("customGradientStart", cc.customGradientStart);
                    cObj.put("customGradientEnd", cc.customGradientEnd);
                    cObj.put("customGradientVertical", cc.customGradientVertical);
                    cObj.put("customImageRev", cc.customImageRev);
                    cObj.put("customImageStyle", cc.customImageStyle);
                    cObj.put("customImageBlurPercent", cc.customImageBlurPercent);
                    cObj.put("customImageScrimPercent", cc.customImageScrimPercent);
                    cObj.put("customImageScrimMode", cc.customImageScrimMode);
                    cObj.put("customImageDuotonePreset", cc.customImageDuotonePreset);
                    cObj.put("customImageDomColor", cc.customImageDomColor);
                    cObj.put("customImageLuma", cc.customImageLuma);
                    cObj.put("customImageAnimated", cc.customImageAnimated);
                    cObj.put("customImageAnimPrebaked", cc.customImageAnimPrebaked);
                    cObj.put("customImageCropZoom", clampCropZoom(cc.customImageCropZoom));
                    cObj.put("customImageCropPanX", clampCropPan(cc.customImageCropPanX));
                    cObj.put("customImageCropPanY", clampCropPan(cc.customImageCropPanY));
                    cObj.put("customShortRev", cc.customShortRev);
                    cObj.put("customShortDomColor", cc.customShortDomColor);
                    cObj.put("customShortLuma", cc.customShortLuma);
                    cObj.put("customShortScrimPercent", clampImageScrimPercent(cc.customShortScrimPercent));
                    cObj.put("customShortFps", CapsuleVideoSpec.clampFps(cc.customShortFps));
                    cObj.put("customShortDurationMs", Math.max(0L, cc.customShortDurationMs));
                    cObj.put("customShortStartMs", Math.max(0L, cc.customShortStartMs));
                    cObj.put("customShortEndMs", Math.max(0L, cc.customShortEndMs));
                    cObj.put("customShortCropZoom", clampCropZoom(cc.customShortCropZoom));
                    cObj.put("customShortCropPanX", clampCropPan(cc.customShortCropPanX));
                    cObj.put("customShortCropPanY", clampCropPan(cc.customShortCropPanY));
                    cObj.put("customShortSourceUri", cc.customShortSourceUri != null ? cc.customShortSourceUri : "");
                    cObj.put("keepChargingCapsuleVisible", cc.keepChargingCapsuleVisible);
                    catsObj.put(entry.getKey(), cObj);
                }
                root.put("categories", catsObj);
                return root.toString();
            } catch (Exception e) {
                Log.e(TAG, "Error serializing config", e);
                return "{}";
            }
        }

        public static Config fromJsonString(String jsonStr) {
            Config cfg = new Config();
            if (jsonStr == null || jsonStr.trim().isEmpty()) {
                return cfg;
            }
            try {
                JSONObject root = new JSONObject(jsonStr);
                cfg.masterEnabled = root.optBoolean("masterEnabled", true);
                cfg.colorMode = root.optInt("colorMode", MODE_FIXED_COLOR);
                cfg.wallpaperVariant = root.optInt("wallpaperVariant", WALLPAPER_PRIMARY);
                cfg.styleMode = root.optInt("styleMode", STYLE_SOLID);
                cfg.hideBgOnAod = root.optBoolean("hideBgOnAod", false);
                cfg.opacity = root.optInt("opacity", 92);
                cfg.blurIntensity = OneUiBlurSpec.clampBlurIntensity(
                        root.optInt("blurIntensity", OneUiBlurSpec.DEFAULT_BLUR_INTENSITY));
                cfg.blurTintOpacity = OneUiBlurSpec.clampTintOpacity(
                        root.optInt("blurTintOpacity", OneUiBlurSpec.DEFAULT_TINT_OPACITY));
                cfg.globalColor = root.optInt("globalColor", 0xFF1E88E5);
                cfg.gradientStartColor = root.optInt("gradientStartColor", 0xFF1477FF);
                cfg.gradientEndColor = root.optInt("gradientEndColor", 0xFF9D4EDD);
                cfg.gradientVertical = root.optBoolean("gradientVertical", false);
                cfg.imageRev = Math.max(0L, root.optLong("imageRev", 0L));
                cfg.imageStyle = clampImageStyle(root.optInt("imageStyle", IMG_STYLE_ORIGINAL));
                cfg.imageBlurPercent = clampImageBlurPercent(root.optInt("imageBlurPercent", DEFAULT_IMAGE_BLUR));
                cfg.imageScrimPercent = clampImageScrimPercent(root.optInt("imageScrimPercent", DEFAULT_IMAGE_SCRIM));
                cfg.imageScrimMode = clampScrimMode(root.optInt("imageScrimMode", SCRIM_UNIFORM));
                cfg.imageDuotonePreset = clampDuotonePreset(root.optInt("imageDuotonePreset", DUOTONE_MONET));
                cfg.imageDomColor = root.optInt("imageDomColor", 0xFF1E88E5) | 0xFF000000;
                cfg.imageLuma = Math.max(0, Math.min(255, root.optInt("imageLuma", 128)));
                cfg.imageAnimated = root.optBoolean("imageAnimated", false);
                cfg.imageAnimPrebaked = root.optBoolean("imageAnimPrebaked", false);
                cfg.imageCropZoom = clampCropZoom((float) root.optDouble("imageCropZoom", 1.0));
                cfg.imageCropPanX = clampCropPan((float) root.optDouble("imageCropPanX", 0.5));
                cfg.imageCropPanY = clampCropPan((float) root.optDouble("imageCropPanY", 0.5));
                cfg.shortRev = Math.max(0L, root.optLong("shortRev", 0L));
                cfg.shortDomColor = root.optInt("shortDomColor", 0xFF1A1D24) | 0xFF000000;
                cfg.shortLuma = Math.max(0, Math.min(255, root.optInt("shortLuma", 64)));
                cfg.shortScrimPercent = clampImageScrimPercent(root.optInt("shortScrimPercent", DEFAULT_IMAGE_SCRIM));
                cfg.shortFps = CapsuleVideoSpec.clampFps(root.optInt("shortFps", CapsuleVideoSpec.DEFAULT_FPS));
                cfg.shortDurationMs = Math.max(0L, root.optLong("shortDurationMs", 0L));
                cfg.shortStartMs = Math.max(0L, root.optLong("shortStartMs", 0L));
                cfg.shortEndMs = Math.max(0L, root.optLong("shortEndMs", 0L));
                cfg.shortCropZoom = clampCropZoom((float) root.optDouble("shortCropZoom", 1.0));
                cfg.shortCropPanX = clampCropPan((float) root.optDouble("shortCropPanX", 0.5));
                cfg.shortCropPanY = clampCropPan((float) root.optDouble("shortCropPanY", 0.5));
                cfg.shortSourceUri = root.optString("shortSourceUri", "");
                cfg.cachedWallpaperPrimary = root.optInt("cachedWallpaperPrimary", 0xFF1E88E5);
                cfg.cachedWallpaperSecondary = root.optInt("cachedWallpaperSecondary", 0xFF3949AB);
                cfg.cachedWallpaperAccent = root.optInt("cachedWallpaperAccent", 0xFF00ACC1);
                cfg.cachedWallpaperBottom = root.optInt("cachedWallpaperBottom", 0xFF1565C0);

                cfg.neonEnabled = root.optBoolean("neonEnabled", false);
                cfg.neonPreset = NeonBorderSpec.clampPreset(root.optInt("neonPreset", NeonBorderSpec.PRESET_GALAXY_AI));
                cfg.neonMode = NeonBorderSpec.clampMode(root.optInt("neonMode", NeonBorderSpec.MODE_CONTINUOUS));
                cfg.neonDirection = NeonBorderSpec.clampDirection(root.optInt("neonDirection", NeonBorderSpec.DIR_CW));
                cfg.neonSpeed = NeonBorderSpec.clampSpeed((float) root.optDouble("neonSpeed", 1.0));
                cfg.neonThicknessDp = NeonBorderSpec.clampThicknessDp((float) root.optDouble("neonThicknessDp", 2.5));
                cfg.neonGlow = NeonBorderSpec.clampGlow(root.optInt("neonGlow", 65));
                cfg.neonTail = NeonBorderSpec.clampTail(root.optInt("neonTail", 100));
                cfg.neonSaturation = NeonBorderSpec.clampSaturation(root.optInt("neonSaturation", 110));
                cfg.neonFps = NeonBorderSpec.normalizeFps(root.optInt("neonFps", NeonBorderSpec.FPS_30));
                cfg.neonAdaptive = root.optBoolean("neonAdaptive", false);
                cfg.neonColors = NeonBorderSpec.decodeColorsCsv(root.optString("neonColors", ""));

                cfg.lyricsEnabled = root.optBoolean("lyricsEnabled", false);
                cfg.lyricsStylePreset = LyricsBackgroundRenderer.clampPreset(
                        root.optInt("lyricsStylePreset", LyricsBackgroundRenderer.PRESET_KINETIC_3D_TUNNEL));
                cfg.lyricsBgOpacity = LyricsBackgroundRenderer.clampBgOpacity(
                        root.optInt("lyricsBgOpacity", LyricsBackgroundRenderer.DEFAULT_BG_OPACITY));
                cfg.lyricsOffsetMs = Math.max(-2000, Math.min(2000, root.optInt("lyricsOffsetMs", 0)));
                cfg.lyricsPauseBehavior = root.optInt("lyricsPauseBehavior", 0) == 1 ? 1 : 0;
                cfg.lyricsShowTitleOnInstrumental = root.optBoolean("lyricsShowTitleOnInstrumental", true);
                cfg.lyricsAnimateTransitions = root.optBoolean("lyricsAnimateTransitions", true);
                cfg.allowPlainLyricsFallback = root.optBoolean("allowPlainLyricsFallback", true);
                cfg.hideMediaTitle = root.optBoolean("hideMediaTitle", false);
                cfg.hideMediaControls = root.optBoolean("hideMediaControls", false);
                cfg.ignoredLyricsPackagesCustomized = root.optBoolean(
                        "ignoredLyricsPackagesCustomized", root.has("ignoredLyricsPackages"));
                if (cfg.ignoredLyricsPackagesCustomized || root.has("ignoredLyricsPackages")) {
                    cfg.ignoredLyricsPackages.clear();
                    JSONArray ignoredArr = root.optJSONArray("ignoredLyricsPackages");
                    if (ignoredArr != null) {
                        for (int i = 0; i < ignoredArr.length(); i++) {
                            String norm = LyricsPackageFilter.normalizePackage(ignoredArr.optString(i, ""));
                            if (!norm.isEmpty()) {
                                cfg.ignoredLyricsPackages.add(norm);
                            }
                        }
                    }
                }
                cfg.extendLockscreenTimeout = root.optBoolean("extendLockscreenTimeout", false);
                cfg.extendLockscreenTimeoutOnlyWithMedia = root.optBoolean("extendLockscreenTimeoutOnlyWithMedia", true);

                JSONObject catsObj = root.optJSONObject("categories");
                if (catsObj != null) {
                    for (CategoryMeta meta : ALL_CATEGORIES) {
                        JSONObject cObj = catsObj.optJSONObject(meta.id);
                        if (cObj != null) {
                            CategoryConfig cc = new CategoryConfig();
                            cc.enabled = cObj.optBoolean("enabled", true);
                            cc.useCustomColor = cObj.optBoolean("useCustomColor", false);
                            cc.customColor = cObj.optInt("customColor", cfg.globalColor);
                            cc.useCustomOpacity = cObj.optBoolean("useCustomOpacity", false);
                            cc.customOpacity = cObj.optInt("customOpacity", cfg.opacity);
                            cc.customColorMode = cObj.optInt("customColorMode", MODE_FIXED_COLOR);
                            cc.customGradientStart = cObj.optInt("customGradientStart", 0xFF1477FF);
                            cc.customGradientEnd = cObj.optInt("customGradientEnd", 0xFF9D4EDD);
                            cc.customGradientVertical = cObj.optBoolean("customGradientVertical", false);
                            cc.customImageRev = Math.max(0L, cObj.optLong("customImageRev", 0L));
                            cc.customImageStyle = clampImageStyle(cObj.optInt("customImageStyle", IMG_STYLE_ORIGINAL));
                            cc.customImageBlurPercent = clampImageBlurPercent(cObj.optInt("customImageBlurPercent", DEFAULT_IMAGE_BLUR));
                            cc.customImageScrimPercent = clampImageScrimPercent(cObj.optInt("customImageScrimPercent", DEFAULT_IMAGE_SCRIM));
                            cc.customImageScrimMode = clampScrimMode(cObj.optInt("customImageScrimMode", SCRIM_UNIFORM));
                            cc.customImageDuotonePreset = clampDuotonePreset(cObj.optInt("customImageDuotonePreset", DUOTONE_MONET));
                            cc.customImageDomColor = cObj.optInt("customImageDomColor", 0xFF1E88E5) | 0xFF000000;
                            cc.customImageLuma = Math.max(0, Math.min(255, cObj.optInt("customImageLuma", 128)));
                            cc.customImageAnimated = cObj.optBoolean("customImageAnimated", false);
                            cc.customImageAnimPrebaked = cObj.optBoolean("customImageAnimPrebaked", false);
                            cc.customImageCropZoom = clampCropZoom((float) cObj.optDouble("customImageCropZoom", 1.0));
                            cc.customImageCropPanX = clampCropPan((float) cObj.optDouble("customImageCropPanX", 0.5));
                            cc.customImageCropPanY = clampCropPan((float) cObj.optDouble("customImageCropPanY", 0.5));
                            cc.customShortRev = Math.max(0L, cObj.optLong("customShortRev", 0L));
                            cc.customShortDomColor = cObj.optInt("customShortDomColor", 0xFF1A1D24) | 0xFF000000;
                            cc.customShortLuma = Math.max(0, Math.min(255, cObj.optInt("customShortLuma", 64)));
                            cc.customShortScrimPercent = clampImageScrimPercent(cObj.optInt("customShortScrimPercent", DEFAULT_IMAGE_SCRIM));
                            cc.customShortFps = CapsuleVideoSpec.clampFps(cObj.optInt("customShortFps", CapsuleVideoSpec.DEFAULT_FPS));
                            cc.customShortDurationMs = Math.max(0L, cObj.optLong("customShortDurationMs", 0L));
                            cc.customShortStartMs = Math.max(0L, cObj.optLong("customShortStartMs", 0L));
                            cc.customShortEndMs = Math.max(0L, cObj.optLong("customShortEndMs", 0L));
                            cc.customShortCropZoom = clampCropZoom((float) cObj.optDouble("customShortCropZoom", 1.0));
                            cc.customShortCropPanX = clampCropPan((float) cObj.optDouble("customShortCropPanX", 0.5));
                            cc.customShortCropPanY = clampCropPan((float) cObj.optDouble("customShortCropPanY", 0.5));
                            cc.customShortSourceUri = cObj.optString("customShortSourceUri", "");
                            cc.keepChargingCapsuleVisible = cObj.optBoolean("keepChargingCapsuleVisible", false);
                            cfg.categories.put(meta.id, cc);
                        }
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Error parsing config JSON", e);
            }
            return cfg;
        }
    }

    public static Config loadFromAppPrefs(Context context) {
        if (context != null && NowBarApp.isUserUnlocked(context)) {
            try {
                SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                String json = prefs.getString(SETTINGS_KEY, null);
                if (json != null && !json.isEmpty()) {
                    return Config.fromJsonString(json);
                }
            } catch (Throwable ignored) {}
        }
        return loadFromSystemSettings(context);
    }

    public static Config loadFromRemotePreferences(SharedPreferences remotePrefs, Context fallbackContext) {
        if (remotePrefs != null) {
            try {
                String json = remotePrefs.getString(SETTINGS_KEY, null);
                if (json != null && !json.isEmpty()) {
                    return Config.fromJsonString(json);
                }
            } catch (Throwable ignored) {}
        }
        return loadFromSystemSettings(fallbackContext);
    }

    public static Config loadFromSystemSettings(Context context) {
        if (context == null) return new Config();
        // 1. Query NowBarConfigProvider first
        try {
            android.os.Bundle b = context.getContentResolver().call(
                    NowBarConfigProvider.CONTENT_URI, "get_config", null, null);
            if (b != null) {
                String json = b.getString("config_json", null);
                if (json != null && !json.isEmpty()) {
                    return Config.fromJsonString(json);
                }
            }
        } catch (Throwable ignored) {}
        return new Config();
    }

    public static void saveAndSync(final Context context, final Config config) {
        final String json = config.toJsonString();
        if (context != null && NowBarApp.isUserUnlocked(context)) {
            try {
                SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                prefs.edit().putString(SETTINGS_KEY, json).apply();
            } catch (Throwable ignored) {}
        }

        // 1. Sync to libxposed RemotePreferences when service supports PROP_CAP_REMOTE
        try {
            NowBarApp.syncRemoteString(PREFS_NAME, SETTINGS_KEY, json);
        } catch (Throwable ignored) {}

        if (context == null) return;

        // 2. Notify ContentObservers on NowBarConfigProvider
        try {
            context.getContentResolver().notifyChange(NowBarConfigProvider.CONTENT_URI, null);
        } catch (Throwable ignored) {}

        // 4. Send direct broadcast to SystemUI
        try {
            Intent intent = new Intent(ACTION_CONFIG_UPDATED);
            intent.putExtra("config_json", json);
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            context.sendBroadcast(intent);
        } catch (Throwable ignored) {}
    }
}
