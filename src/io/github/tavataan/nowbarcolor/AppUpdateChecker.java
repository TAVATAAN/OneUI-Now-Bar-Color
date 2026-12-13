package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Companion-only GitHub Releases update checker.
 * Never referenced from SystemUI / AODService hooks.
 */
public final class AppUpdateChecker {

    public static final String LATEST_RELEASE_API_URL =
            "https://api.github.com/repos/TAVATAAN/OneUI-Now-Bar-Color/releases/latest";
    public static final String FALLBACK_RELEASES_URL =
            "https://github.com/TAVATAAN/OneUI-Now-Bar-Color/releases/latest";
    private static final String ALLOWED_REPO_URL_PREFIX =
            "https://github.com/TAVATAAN/OneUI-Now-Bar-Color/";

    public static final long CACHE_TTL_MS = 6L * 60L * 60L * 1000L; // 6 hours
    private static final long ERROR_BACKOFF_MS = 15L * 60L * 1000L; // 15 min
    private static final String PREFS_NAME = "nowbar_update_prefs";
    private static final String KEY_LAST_CHECK_WALL_MS = "last_check_wall_ms";
    private static final String KEY_ERROR_UNTIL_WALL_MS = "error_until_wall_ms";
    private static final String KEY_CACHED_JSON = "cached_release_json";
    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int READ_TIMEOUT_MS = 8000;
    private static final int MAX_RESPONSE_BYTES = 65536;
    private static final String FALLBACK_VERSION = "3.2.0";

    public static final class UpdateInfo {
        public final String tagName;
        public final String versionName;
        public final int remoteVersionCode;
        public final String htmlUrl;

        public UpdateInfo(String tagName, String versionName, int remoteVersionCode, String htmlUrl) {
            this.tagName = tagName != null ? tagName : "";
            this.versionName = versionName != null ? versionName : "";
            this.remoteVersionCode = Math.max(0, remoteVersionCode);
            this.htmlUrl = htmlUrl != null ? htmlUrl : FALLBACK_RELEASES_URL;
        }
    }

    public interface Callback {
        void onResult(UpdateInfo updateInfo);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private AppUpdateChecker() {}

    static UpdateInfo parseLatestReleaseJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            JSONObject obj = new JSONObject(json);
            if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) {
                return null;
            }
            String tagName = obj.optString("tag_name", "").trim();
            String relName = obj.optString("name", "").trim();
            if (tagName.isEmpty() && relName.isEmpty()) {
                return null;
            }

            int remoteCode = 0;
            String versionName = "";
            int dashIdx = tagName.indexOf('-');
            if (dashIdx > 0) {
                String prefix = tagName.substring(0, dashIdx).trim();
                if (prefix.matches("^\\d+$")) {
                    try {
                        remoteCode = Integer.parseInt(prefix);
                    } catch (NumberFormatException ignored) {}
                    versionName = stripLeadingV(tagName.substring(dashIdx + 1).trim());
                }
            }
            if (versionName.isEmpty()) {
                versionName = stripLeadingV(!relName.isEmpty() ? relName : tagName);
            }
            if (versionName.isEmpty()) {
                return null;
            }

            String rawUrl = obj.optString("html_url", "").trim();
            String safeUrl = rawUrl.startsWith(ALLOWED_REPO_URL_PREFIX)
                    ? rawUrl
                    : FALLBACK_RELEASES_URL;
            return new UpdateInfo(tagName, versionName, remoteCode, safeUrl);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static boolean isRemoteNewer(int currentVersionCode, String currentVersionName, UpdateInfo remote) {
        if (remote == null) {
            return false;
        }
        int[] curSemver = parseSemver(currentVersionName);
        int[] remSemver = parseSemver(remote.versionName);
        if (curSemver != null && remSemver != null) {
            for (int i = 0; i < 3; i++) {
                if (remSemver[i] != curSemver[i]) {
                    return remSemver[i] > curSemver[i];
                }
            }
            if (currentVersionCode > 0 && remote.remoteVersionCode > 0) {
                return remote.remoteVersionCode > currentVersionCode;
            }
            return false;
        }
        if (currentVersionCode > 0 && remote.remoteVersionCode > 0) {
            return remote.remoteVersionCode > currentVersionCode;
        }
        return false;
    }

    private static String stripLeadingV(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.startsWith("v") || t.startsWith("V")) {
            t = t.substring(1).trim();
        }
        return t;
    }

    private static int[] parseSemver(String version) {
        String clean = stripLeadingV(version);
        if (clean.isEmpty()) return null;
        int suffixIdx = -1;
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if ((c < '0' || c > '9') && c != '.') {
                suffixIdx = i;
                break;
            }
        }
        if (suffixIdx >= 0) {
            clean = clean.substring(0, suffixIdx);
        }
        if (clean.isEmpty()) return null;
        String[] parts = clean.split("\\.");
        if (parts.length == 0 || parts.length > 3) return null;
        int[] out = new int[]{0, 0, 0};
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty() || !parts[i].matches("^\\d+$")) {
                return null;
            }
            try {
                out[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return out;
    }

    public static void checkForUpdateAsync(Context context, final Callback callback) {
        if (context == null || callback == null) return;
        final Context appCtx = context.getApplicationContext();

        int curCode = 0;
        String curVer = FALLBACK_VERSION;
        try {
            PackageInfo pi = appCtx.getPackageManager().getPackageInfo(appCtx.getPackageName(), 0);
            if (pi != null) {
                curCode = (int) pi.getLongVersionCode();
                if (pi.versionName != null && !pi.versionName.trim().isEmpty()) {
                    curVer = pi.versionName.trim();
                }
            }
        } catch (PackageManager.NameNotFoundException ignored) {
        } catch (Throwable ignored) {}

        final int installedCode = curCode;
        final String installedVer = curVer;

        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                UpdateInfo result = null;
                try {
                    SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                    long now = System.currentTimeMillis();
                    long lastCheck = prefs.getLong(KEY_LAST_CHECK_WALL_MS, 0L);
                    long errorUntil = prefs.getLong(KEY_ERROR_UNTIL_WALL_MS, 0L);

                    if (lastCheck > 0L && now >= lastCheck && (now - lastCheck) < CACHE_TTL_MS) {
                        UpdateInfo cached = parseLatestReleaseJson(prefs.getString(KEY_CACHED_JSON, ""));
                        result = isRemoteNewer(installedCode, installedVer, cached) ? cached : null;
                        postResult(callback, result);
                        return;
                    }
                    if (errorUntil > now && (errorUntil - now) <= ERROR_BACKOFF_MS) {
                        postResult(callback, null);
                        return;
                    }

                    String body = httpGet(LATEST_RELEASE_API_URL, installedVer);
                    if (body != null) {
                        UpdateInfo parsed = parseLatestReleaseJson(body);
                        if (parsed != null) {
                            prefs.edit()
                                    .putLong(KEY_LAST_CHECK_WALL_MS, now)
                                    .putLong(KEY_ERROR_UNTIL_WALL_MS, 0L)
                                    .putString(KEY_CACHED_JSON, body)
                                    .apply();
                            result = isRemoteNewer(installedCode, installedVer, parsed) ? parsed : null;
                        } else {
                            prefs.edit().putLong(KEY_ERROR_UNTIL_WALL_MS, now + ERROR_BACKOFF_MS).apply();
                        }
                    } else {
                        prefs.edit().putLong(KEY_ERROR_UNTIL_WALL_MS, now + ERROR_BACKOFF_MS).apply();
                    }
                } catch (Throwable ignored) {
                    result = null;
                }
                postResult(callback, result);
            }
        });
    }

    private static void postResult(final Callback callback, final UpdateInfo info) {
        MAIN_HANDLER.post(new Runnable() {
            @Override
            public void run() {
                callback.onResult(info);
            }
        });
    }

    private static String httpGet(String endpointUrl, String appVersion) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(endpointUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent",
                    "NowBarColor/" + appVersion + " (https://github.com/TAVATAAN/OneUI-Now-Bar-Color)");
            int code = conn.getResponseCode();
            if (code != 200) {
                return null;
            }
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int total = 0;
                int n;
                while ((n = is.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_RESPONSE_BYTES) {
                        return null;
                    }
                    baos.write(buf, 0, n);
                }
                return new String(baos.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {}
            }
        }
    }
}
