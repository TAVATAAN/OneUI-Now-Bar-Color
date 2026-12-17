package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.AnimatedImageDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Process-local async loader and bounded LruCache (3 MB) for capsule images fetched over
 * NowBarConfigProvider's ParcelFileDescriptor bridge. Never recycles evicted bitmaps manually
 * to prevent mid-draw Canvas exceptions; GC reclaims unreferenced ~500 KB bitmaps safely.
 */
final class CapsuleImageCache {
    private static final int MAX_CACHE_KB = 3072;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "NowBarImageCacheIO");
            t.setDaemon(true);
            return t;
        }
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Object LOCK = new Object();

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(MAX_CACHE_KB) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            if (value == null) return 1;
            int bytes = value.getAllocationByteCount();
            return Math.max(1, bytes / 1024);
        }
    };

    private static final int MAX_ANIMATED_LIVE = 2;
    private static final Set<String> IN_FLIGHT = new HashSet<>();
    private static final Map<String, List<Runnable>> CALLBACKS = new HashMap<>();
    private static final LinkedHashMap<String, AnimatedImageDrawable> ANIM_CACHE =
            new LinkedHashMap<>(4, 0.75f, true);
    private static final Set<String> ANIM_IN_FLIGHT = new HashSet<>();
    private static final Map<String, List<Runnable>> ANIM_CALLBACKS = new HashMap<>();
    private static final AtomicInteger sDecodeErrors = new AtomicInteger(0);
    private static volatile String sLastDecodeError = "none";

    private CapsuleImageCache() {}

    static String getDiagnosticsSummary() {
        int bitmapKb = -1;
        int animLive;
        synchronized (LOCK) {
            try {
                bitmapKb = CACHE.size();
            } catch (Throwable ignored) {}
            animLive = ANIM_CACHE.size();
        }
        return "bitmapKB=" + bitmapKb
                + " | animLive=" + animLive + "/" + MAX_ANIMATED_LIVE
                + " | errs=" + sDecodeErrors.get()
                + " | lastErr=" + sLastDecodeError;
    }

    private static String cacheKey(String slot, long rev) {
        return slot + "@" + rev;
    }

    static Bitmap getIfCached(String slot, long rev) {
        if (slot == null || rev <= 0L) return null;
        synchronized (LOCK) {
            return CACHE.get(cacheKey(slot, rev));
        }
    }

    /**
     * Returns the decoded Bitmap immediately on cache hit, or null while scheduling one background
     * load via ContentResolver.openFileDescriptor and invoking onLoadedMainThread once complete.
     */
    static Bitmap getOrLoadAsync(final Context ctx, final String slot, final long rev, final Runnable onLoadedMainThread) {
        if (slot == null || rev <= 0L) return null;
        final String key = cacheKey(slot, rev);
        synchronized (LOCK) {
            Bitmap cached = CACHE.get(key);
            if (cached != null && !cached.isRecycled()) {
                return cached;
            }
            if (ctx == null) return null;
            if (onLoadedMainThread != null) {
                List<Runnable> list = CALLBACKS.get(key);
                if (list == null) {
                    list = new ArrayList<>();
                    CALLBACKS.put(key, list);
                }
                if (list.size() < 24) {
                    list.add(onLoadedMainThread);
                }
            }
            if (!IN_FLIGHT.add(key)) {
                return null;
            }
        }

        final Context appCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        IO.execute(new Runnable() {
            @Override
            public void run() {
                Bitmap decoded = null;
                try {
                    Uri uri = NowBarConfigProvider.buildImageUri(slot);
                    try (ParcelFileDescriptor pfd = appCtx.getContentResolver().openFileDescriptor(uri, "r")) {
                        if (pfd != null) {
                            BitmapFactory.Options opts = new BitmapFactory.Options();
                            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                            decoded = BitmapFactory.decodeFileDescriptor(pfd.getFileDescriptor(), null, opts);
                        }
                    }
                } catch (Throwable t) {
                    sDecodeErrors.incrementAndGet();
                    sLastDecodeError = "bmp:" + t.getClass().getSimpleName();
                }

                final Bitmap result = decoded;
                final List<Runnable> pending;
                synchronized (LOCK) {
                    IN_FLIGHT.remove(key);
                    pending = CALLBACKS.remove(key);
                    if (result != null) {
                        purgeOlderRevisionsLocked(slot, key);
                        CACHE.put(key, result);
                    }
                }
                if (result != null && pending != null && !pending.isEmpty()) {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            for (Runnable r : pending) {
                                try {
                                    r.run();
                                } catch (Throwable ignored) {}
                            }
                        }
                    });
                }
            }
        });
        return null;
    }

    private static void purgeOlderRevisionsLocked(String slot, String currentKey) {
        String prefix = slot + "@";
        Map<String, Bitmap> snapshot = CACHE.snapshot();
        Iterator<String> it = snapshot.keySet().iterator();
        while (it.hasNext()) {
            String k = it.next();
            if (k.startsWith(prefix) && !k.equals(currentKey)) {
                CACHE.remove(k);
            }
        }
    }

    private static String animCacheKey(long ownerId, String slot, long rev) {
        return ownerId + ":" + slot + "@" + rev;
    }

    static AnimatedImageDrawable getIfAnimatedCached(long ownerId, String slot, long rev) {
        if (ownerId <= 0L || slot == null || rev <= 0L) return null;
        synchronized (LOCK) {
            return ANIM_CACHE.get(animCacheKey(ownerId, slot, rev));
        }
    }

    static AnimatedImageDrawable getOrLoadAnimatedAsync(
            final Context ctx, final long ownerId, final String slot, final long rev,
            final Runnable onLoadedMainThread) {
        if (Build.VERSION.SDK_INT < 28 || ownerId <= 0L || slot == null || rev <= 0L) return null;
        final String key = animCacheKey(ownerId, slot, rev);
        synchronized (LOCK) {
            AnimatedImageDrawable cached = ANIM_CACHE.get(key);
            if (cached != null) {
                return cached;
            }
            if (ctx == null) return null;
            if (onLoadedMainThread != null) {
                List<Runnable> list = ANIM_CALLBACKS.get(key);
                if (list == null) {
                    list = new ArrayList<>();
                    ANIM_CALLBACKS.put(key, list);
                }
                if (list.size() < 8) {
                    list.add(onLoadedMainThread);
                }
            }
            if (!ANIM_IN_FLIGHT.add(key)) {
                return null;
            }
        }

        final Context appCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        IO.execute(new Runnable() {
            @Override
            public void run() {
                AnimatedImageDrawable decoded = null;
                try {
                    Uri uri = NowBarConfigProvider.buildAnimatedUri(slot);
                    decoded = CapsuleImageProcessor.decodeAnimatedDrawableFromUri(appCtx, uri);
                } catch (Throwable t) {
                    sDecodeErrors.incrementAndGet();
                    sLastDecodeError = "anim:" + t.getClass().getSimpleName();
                }

                final AnimatedImageDrawable result = decoded;
                final List<Runnable> pending;
                final List<AnimatedImageDrawable> evicted = new ArrayList<>();
                synchronized (LOCK) {
                    ANIM_IN_FLIGHT.remove(key);
                    pending = ANIM_CALLBACKS.remove(key);
                    if (result != null) {
                        String ownerPrefix = ownerId + ":";
                        Iterator<Map.Entry<String, AnimatedImageDrawable>> it = ANIM_CACHE.entrySet().iterator();
                        while (it.hasNext()) {
                            Map.Entry<String, AnimatedImageDrawable> e = it.next();
                            if (e.getKey().startsWith(ownerPrefix) && !e.getKey().equals(key)) {
                                if (e.getValue() != null) evicted.add(e.getValue());
                                it.remove();
                            }
                        }
                        ANIM_CACHE.put(key, result);
                        while (ANIM_CACHE.size() > MAX_ANIMATED_LIVE) {
                            Iterator<Map.Entry<String, AnimatedImageDrawable>> oldestIt = ANIM_CACHE.entrySet().iterator();
                            if (!oldestIt.hasNext()) break;
                            Map.Entry<String, AnimatedImageDrawable> oldest = oldestIt.next();
                            if (oldest.getValue() != null) evicted.add(oldest.getValue());
                            oldestIt.remove();
                        }
                    }
                }
                if (!evicted.isEmpty() || (result != null && pending != null && !pending.isEmpty())) {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            for (AnimatedImageDrawable dead : evicted) {
                                stopAndDetachAnimated(dead);
                            }
                            if (result != null && pending != null) {
                                for (Runnable r : pending) {
                                    try {
                                        r.run();
                                    } catch (Throwable ignored) {}
                                }
                            }
                        }
                    });
                }
            }
        });
        return null;
    }

    static void releaseAnimatedOwner(final long ownerId) {
        if (ownerId <= 0L) return;
        final List<AnimatedImageDrawable> removed = new ArrayList<>();
        String ownerPrefix = ownerId + ":";
        synchronized (LOCK) {
            Iterator<Map.Entry<String, AnimatedImageDrawable>> it = ANIM_CACHE.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, AnimatedImageDrawable> e = it.next();
                if (e.getKey().startsWith(ownerPrefix)) {
                    if (e.getValue() != null) removed.add(e.getValue());
                    it.remove();
                }
            }
        }
        if (!removed.isEmpty()) {
            Runnable stopTask = new Runnable() {
                @Override
                public void run() {
                    for (AnimatedImageDrawable d : removed) {
                        stopAndDetachAnimated(d);
                    }
                }
            };
            if (Looper.myLooper() == Looper.getMainLooper()) stopTask.run();
            else MAIN.post(stopTask);
        }
    }

    static void evictAllAnimated() {
        final List<AnimatedImageDrawable> removed = new ArrayList<>();
        synchronized (LOCK) {
            removed.addAll(ANIM_CACHE.values());
            ANIM_CACHE.clear();
            ANIM_IN_FLIGHT.clear();
            ANIM_CALLBACKS.clear();
        }
        if (!removed.isEmpty()) {
            Runnable stopTask = new Runnable() {
                @Override
                public void run() {
                    for (AnimatedImageDrawable d : removed) {
                        stopAndDetachAnimated(d);
                    }
                }
            };
            if (Looper.myLooper() == Looper.getMainLooper()) stopTask.run();
            else MAIN.post(stopTask);
        }
    }

    private static void stopAndDetachAnimated(AnimatedImageDrawable d) {
        if (Build.VERSION.SDK_INT < 28 || d == null) return;
        try {
            if (d.isRunning()) d.stop();
        } catch (Throwable ignored) {}
        try {
            d.setCallback(null);
        } catch (Throwable ignored) {}
    }
}
