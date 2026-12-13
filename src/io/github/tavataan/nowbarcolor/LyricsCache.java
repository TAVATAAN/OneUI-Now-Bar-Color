package io.github.tavataan.nowbarcolor;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Companion-app disk cache for synced lyrics.
 * Uses strictly 64-character lowercase SHA-256 hex filenames derived from normalized
 * (artist|title|durationSec) so user/track strings never enter filesystem paths.
 */
public final class LyricsCache {

    private static final String CACHE_DIR_NAME = "lyrics_cache";
    private static final long MAX_CACHE_BYTES = 5L * 1024L * 1024L;
    private static final long NEGATIVE_TTL_MS = 24L * 60L * 60L * 1000L;
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    public static final class CacheEntry {
        public final boolean found;
        public final boolean instrumental;
        public final String syncedLyrics;
        public final boolean estimated;

        public CacheEntry(boolean found, boolean instrumental, String syncedLyrics) {
            this(found, instrumental, syncedLyrics, false);
        }

        public CacheEntry(boolean found, boolean instrumental, String syncedLyrics, boolean estimated) {
            this.found = found;
            this.instrumental = instrumental;
            this.syncedLyrics = syncedLyrics != null ? syncedLyrics : "";
            this.estimated = estimated;
        }
    }

    public static final class CacheStats {
        public final int count;
        public final long bytes;

        public CacheStats(int count, long bytes) {
            this.count = count;
            this.bytes = bytes;
        }
    }

    private LyricsCache() {}

    public static int bucketDurationSec(int durationSec) {
        if (durationSec <= 0) {
            return 0;
        }
        return Math.max(5, ((durationSec + 2) / 5) * 5);
    }

    static String normalizeCacheToken(String s) {
        if (s == null) return "";
        String nfkd = Normalizer.normalize(s, Normalizer.Form.NFKD);
        String folded = COMBINING_MARKS.matcher(nfkd).replaceAll("").toLowerCase(Locale.ROOT);
        return MULTI_SPACE.matcher(folded).replaceAll(" ").trim();
    }

    public static String buildCacheKeyHex(String artist, String title, int durationSec) {
        String a = normalizeCacheToken(artist);
        String t = normalizeCacheToken(title);
        int d = bucketDurationSec(durationSec);
        String raw = a + "|" + t + "|" + d;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) {
                int v = b & 0xFF;
                if (v < 16) sb.append('0');
                sb.append(Integer.toHexString(v));
            }
            return sb.toString();
        } catch (Throwable t1) {
            // Fallback deterministic hex without any path characters
            return String.format(Locale.US, "%016x%016x", (long) raw.hashCode() & 0xFFFFFFFFL, (long) raw.length());
        }
    }

    private static File getCacheDir(Context ctx) {
        if (ctx == null) return null;
        File base = ctx.getCacheDir();
        if (base == null) return null;
        File dir = new File(base, CACHE_DIR_NAME);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir.isDirectory() ? dir : null;
    }

    private static File resolveSafeCacheFile(File dir, String hexKey) {
        if (dir == null || hexKey == null || !hexKey.matches("^[0-9a-f]{16,64}$")) {
            return null;
        }
        File target = new File(dir, hexKey + ".json");
        try {
            String dirCanon = dir.getCanonicalPath();
            String prefix = dirCanon.endsWith(File.separator) ? dirCanon : dirCanon + File.separator;
            if (!target.getCanonicalPath().startsWith(prefix)) {
                return null;
            }
            return target;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static synchronized CacheEntry get(Context ctx, String artist, String title, int durationSec) {
        File dir = getCacheDir(ctx);
        String keyHex = buildCacheKeyHex(artist, title, durationSec);
        File file = resolveSafeCacheFile(dir, keyHex);
        if (file == null || !file.isFile()) return null;

        try (FileInputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            JSONObject obj = new JSONObject(bos.toString(StandardCharsets.UTF_8.name()));
            boolean found = obj.optBoolean("found", false);
            boolean instrumental = obj.optBoolean("instrumental", false);
            boolean estimated = obj.optBoolean("estimated", false);
            long cachedAt = obj.optLong("cachedAtMs", 0L);
            String lrc = obj.optString("syncedLyrics", "");
            if ((!found || instrumental) && (System.currentTimeMillis() - cachedAt) > NEGATIVE_TTL_MS) {
                file.delete();
                return null;
            }
            file.setLastModified(System.currentTimeMillis());
            return new CacheEntry(found, instrumental, lrc, estimated);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static synchronized void put(
            Context ctx, String artist, String title, int durationSec,
            boolean found, boolean instrumental, String syncedLyrics) {
        put(ctx, artist, title, durationSec, found, instrumental, syncedLyrics, false);
    }

    public static synchronized void put(
            Context ctx, String artist, String title, int durationSec,
            boolean found, boolean instrumental, String syncedLyrics, boolean estimated) {
        File dir = getCacheDir(ctx);
        String keyHex = buildCacheKeyHex(artist, title, durationSec);
        File file = resolveSafeCacheFile(dir, keyHex);
        if (file == null) return;

        try {
            JSONObject obj = new JSONObject();
            obj.put("found", found);
            obj.put("instrumental", instrumental);
            obj.put("estimated", estimated);
            obj.put("cachedAtMs", System.currentTimeMillis());
            obj.put("syncedLyrics", syncedLyrics != null ? syncedLyrics : "");
            byte[] data = obj.toString().getBytes(StandardCharsets.UTF_8);

            File tmp = resolveSafeCacheFile(dir, keyHex + "0");
            if (tmp == null) tmp = file;
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(data);
                out.getFD().sync();
            }
            if (tmp != file) {
                if (file.exists()) file.delete();
                if (!tmp.renameTo(file)) tmp.delete();
            }
            trimToQuota(dir);
        } catch (Throwable ignored) {}
    }

    public static synchronized void clearAll(Context ctx) {
        File dir = getCacheDir(ctx);
        if (dir == null) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f != null && f.isFile()) {
                f.delete();
            }
        }
    }

    public static synchronized CacheStats getStats(Context ctx) {
        File dir = getCacheDir(ctx);
        if (dir == null) return new CacheStats(0, 0L);
        File[] files = dir.listFiles();
        if (files == null) return new CacheStats(0, 0L);
        int count = 0;
        long bytes = 0L;
        for (File f : files) {
            if (f != null && f.isFile()) {
                count++;
                bytes += f.length();
            }
        }
        return new CacheStats(count, bytes);
    }

    private static void trimToQuota(File dir) {
        File[] files = dir.listFiles();
        if (files == null || files.length == 0) return;
        long total = 0L;
        for (File f : files) {
            if (f != null && f.isFile()) total += f.length();
        }
        if (total <= MAX_CACHE_BYTES) return;

        Arrays.sort(files, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        for (File f : files) {
            if (total <= MAX_CACHE_BYTES) break;
            if (f != null && f.isFile()) {
                long len = f.length();
                if (f.delete()) {
                    total -= len;
                }
            }
        }
    }
}
