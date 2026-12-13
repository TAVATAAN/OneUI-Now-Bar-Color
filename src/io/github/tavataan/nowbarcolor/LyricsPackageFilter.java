package io.github.tavataan.nowbarcolor;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Pure Java package classifier and ignored-package filter for Synced Lyrics.
 * Prevents browsers, video/movie apps, social feeds, and podcast players from triggering
 * hopeless LRCLIB IPC lookups, while classifying YouTube / YT Music / SoundCloud metadata profiles.
 */
public final class LyricsPackageFilter {

    public enum SourceProfile {
        STRUCTURED_AUDIO,
        HYBRID_MUSIC_VIDEO,
        VIDEO_UGC
    }

    /** 25 minutes ceiling for VIDEO_UGC to skip long podcasts, gameplays, and compilations. */
    public static final long MAX_VIDEO_UGC_DURATION_MS = 25L * 60_000L;

    public static final Set<String> DEFAULT_IGNORED_PACKAGES = Collections.unmodifiableSet(
            new LinkedHashSet<>(Arrays.asList(
                    // Web browsers
                    "com.android.chrome",
                    "com.chrome.beta",
                    "com.chrome.dev",
                    "com.sec.android.app.sbrowser",
                    "org.mozilla.firefox",
                    "org.mozilla.fenix",
                    "com.opera.browser",
                    "com.opera.gx",
                    "com.brave.browser",
                    "com.microsoft.emmx",
                    "com.vivaldi.browser",
                    "com.duckduckgo.mobile.android",
                    "com.kiwibrowser.browser",
                    // Video / TV / movies / short-video streaming
                    "com.netflix.mediaclient",
                    "com.disney.disneyplus",
                    "com.amazon.avod.thirdpartyclient",
                    "com.hbo.hbonow",
                    "com.wbd.stream",
                    "com.crunchyroll.crunchyroid",
                    "tv.twitch.android.app",
                    "com.plexapp.android",
                    "com.mxtech.videoplayer.ad",
                    "com.mxtech.videoplayer.pro",
                    "org.videolan.vlc",
                    "com.samsung.android.video",
                    "com.google.android.videos",
                    "com.zhiliaoapp.musically",
                    "com.ss.android.ugc.trill",
                    // Social networks & messaging
                    "com.instagram.android",
                    "com.facebook.katana",
                    "com.facebook.orca",
                    "com.twitter.android",
                    "com.whatsapp",
                    "com.whatsapp.w4b",
                    "org.telegram.messenger",
                    "org.thunderdog.challegram",
                    "com.discord",
                    "com.reddit.frontpage",
                    "com.snapchat.android",
                    "com.threads.android",
                    "com.instagram.barcelona",
                    // Podcasts & audiobooks
                    "com.google.android.apps.podcasts",
                    "au.com.shiftyjelly.pocketcasts",
                    "com.bambuna.podcastaddict",
                    "com.audible.application",
                    "fm.castbox.audiobook.radio.podcast",
                    "com.antennapod",
                    "de.danoeh.antennapod",
                    "com.ivoox.app"
            )));

    private static final Set<String> HYBRID_MUSIC_VIDEO_PACKAGES = Collections.unmodifiableSet(
            new LinkedHashSet<>(Arrays.asList(
                    "com.google.android.apps.youtube.music",
                    "app.revanced.android.apps.youtube.music",
                    "app.rvx.android.apps.youtube.music"
            )));

    private static final Set<String> VIDEO_UGC_PACKAGES = Collections.unmodifiableSet(
            new LinkedHashSet<>(Arrays.asList(
                    "com.google.android.youtube",
                    "app.revanced.android.youtube",
                    "app.rvx.android.youtube",
                    "com.vanced.android.youtube",
                    "org.schabi.newpipe",
                    "com.soundcloud.android",
                    "com.bandcamp.android",
                    "com.audiomack",
                    "com.bilibili.app.in",
                    "tv.danmaku.bili"
            )));

    private LyricsPackageFilter() {}

    public static Set<String> createDefaultIgnoredPackages() {
        return new LinkedHashSet<>(DEFAULT_IGNORED_PACKAGES);
    }

    public static String normalizePackage(String packageName) {
        if (packageName == null) {
            return "";
        }
        return packageName.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isValidPackageName(String packageName) {
        String norm = normalizePackage(packageName);
        if (norm.length() < 3 || norm.length() > 180) {
            return false;
        }
        return norm.matches("^[a-z][a-z0-9_]*(\\.[a-z0-9_]+)+$");
    }

    public static boolean isPackageIgnored(String packageName, Set<String> ignoredPackages) {
        String norm = normalizePackage(packageName);
        if (norm.isEmpty() || ignoredPackages == null || ignoredPackages.isEmpty()) {
            return false;
        }
        if (ignoredPackages.contains(norm)) {
            return true;
        }
        for (String entry : ignoredPackages) {
            if (norm.equals(normalizePackage(entry))) {
                return true;
            }
        }
        return false;
    }

    public static SourceProfile classifySourceProfile(String packageName) {
        String pkg = normalizePackage(packageName);
        if (pkg.isEmpty()) {
            return SourceProfile.STRUCTURED_AUDIO;
        }
        if (HYBRID_MUSIC_VIDEO_PACKAGES.contains(pkg) || pkg.endsWith(".youtube.music")) {
            return SourceProfile.HYBRID_MUSIC_VIDEO;
        }
        if (VIDEO_UGC_PACKAGES.contains(pkg) || pkg.endsWith(".android.youtube")) {
            return SourceProfile.VIDEO_UGC;
        }
        return SourceProfile.STRUCTURED_AUDIO;
    }

    /**
     * Early short-circuit rule for SystemUI and companion IPC:
     * 1. Source package is in {@code ignoredPackages}.
     * 2. Session has no real duration (livestream / unknown duration {@code durationMs <= 0}).
     * 3. Session comes from a {@link SourceProfile#VIDEO_UGC} app and exceeds 25 minutes.
     */
    public static boolean shouldSkipLyricsSession(
            String sourcePackage, long durationMs, Set<String> ignoredPackages) {
        if (isPackageIgnored(sourcePackage, ignoredPackages)) {
            return true;
        }
        if (durationMs <= 0L) {
            return true;
        }
        if (classifySourceProfile(sourcePackage) == SourceProfile.VIDEO_UGC
                && durationMs > MAX_VIDEO_UGC_DURATION_MS) {
            return true;
        }
        return false;
    }
}
