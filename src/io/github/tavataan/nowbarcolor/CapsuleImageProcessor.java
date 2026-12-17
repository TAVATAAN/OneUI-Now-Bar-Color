package io.github.tavataan.nowbarcolor;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Companion-side image cropping, artistic style baking, WebP persistence, animated GIF/WebP validation,
 * shared crop Matrix math, and color analysis.
 */
final class CapsuleImageProcessor {
    static final int BAKED_WIDTH = 800;
    static final int BAKED_HEIGHT = 200;
    static final int ANIMATED_MAX_WIDTH = 480;
    static final int ANIMATED_FRAME0_WIDTH = 640;
    static final int ANIMATED_FRAME0_HEIGHT = 160;
    static final int GIF_TARGET_WIDTH = 480;
    static final int GIF_TARGET_HEIGHT = 120;
    static final int GIF_FALLBACK_WIDTH = 400;
    static final int GIF_FALLBACK_HEIGHT = 100;
    static final int CROP_PREVIEW_MAX_WIDTH = 640;
    static final long MAX_ANIMATED_FILE_BYTES = 4L * 1024L * 1024L;
    private static final int MAX_SOURCE_SIDE = 1600;
    private static final String IMAGE_DIR = "capsule_images";

    static final class ImageStats {
        final int dominantColor;
        final int avgLuma;

        ImageStats(int dominantColor, int avgLuma) {
            this.dominantColor = dominantColor | 0xFF000000;
            this.avgLuma = Math.max(0, Math.min(255, avgLuma));
        }
    }

    static final class BakeResult {
        final Bitmap bitmap;
        final int dominantColor;
        final int avgLuma;
        final long revision;
        final boolean animated;
        final boolean animPrebaked;
        final float cropZoom;
        final float cropPanX;
        final float cropPanY;

        BakeResult(Bitmap bitmap, int dominantColor, int avgLuma, long revision) {
            this(bitmap, dominantColor, avgLuma, revision, false, false, 1.0f, 0.5f, 0.5f);
        }

        BakeResult(Bitmap bitmap, int dominantColor, int avgLuma, long revision,
                   boolean animated, float cropZoom, float cropPanX, float cropPanY) {
            this(bitmap, dominantColor, avgLuma, revision, animated, false, cropZoom, cropPanX, cropPanY);
        }

        BakeResult(Bitmap bitmap, int dominantColor, int avgLuma, long revision,
                   boolean animated, boolean animPrebaked,
                   float cropZoom, float cropPanX, float cropPanY) {
            this.bitmap = bitmap;
            this.dominantColor = dominantColor;
            this.avgLuma = avgLuma;
            this.revision = revision;
            this.animated = animated;
            this.animPrebaked = animated && animPrebaked;
            this.cropZoom = ConfigManager.clampCropZoom(cropZoom);
            this.cropPanX = ConfigManager.clampCropPan(cropPanX);
            this.cropPanY = ConfigManager.clampCropPan(cropPanY);
        }
    }

    static final class MediaInspection {
        final boolean animated;
        final boolean isGif;
        final boolean tooLarge;
        final boolean gifTooLarge;
        final boolean gifCorrupt;
        final Bitmap staticBitmap;
        final File tempAnimatedFile;

        MediaInspection(boolean animated, boolean tooLarge, Bitmap staticBitmap, File tempAnimatedFile) {
            this(animated, false, tooLarge, false, false, staticBitmap, tempAnimatedFile);
        }

        MediaInspection(boolean animated, boolean isGif, boolean tooLarge,
                        boolean gifTooLarge, boolean gifCorrupt,
                        Bitmap staticBitmap, File tempAnimatedFile) {
            this.animated = animated;
            this.isGif = isGif;
            this.tooLarge = tooLarge;
            this.gifTooLarge = gifTooLarge;
            this.gifCorrupt = gifCorrupt;
            this.staticBitmap = staticBitmap;
            this.tempAnimatedFile = tempAnimatedFile;
        }
    }

    interface TranscodeProgress {
        void onProgress(int percent, int currentFrame, int maxFrames);
    }

    private CapsuleImageProcessor() {}

    static String sanitizeSlot(String rawSlot) {
        if (rawSlot == null) return null;
        switch (rawSlot.trim().toLowerCase(Locale.ROOT)) {
            case "global": return "global";
            case "cat_media": return "cat_media";
            case "cat_timer_clock": return "cat_timer_clock";
            case "cat_recorder": return "cat_recorder";
            case "cat_flashlight": return "cat_flashlight";
            case "cat_battery": return "cat_battery";
            case "cat_brief": return "cat_brief";
            case "cat_call": return "cat_call";
            case "cat_modes": return "cat_modes";
            case "cat_sports_maps_health": return "cat_sports_maps_health";
            case "cat_other_ongoing": return "cat_other_ongoing";
            case "short_global": return "short_global";
            case "short_cat_media": return "short_cat_media";
            case "short_cat_timer_clock": return "short_cat_timer_clock";
            case "short_cat_recorder": return "short_cat_recorder";
            case "short_cat_flashlight": return "short_cat_flashlight";
            case "short_cat_battery": return "short_cat_battery";
            case "short_cat_brief": return "short_cat_brief";
            case "short_cat_call": return "short_cat_call";
            case "short_cat_modes": return "short_cat_modes";
            case "short_cat_sports_maps_health": return "short_cat_sports_maps_health";
            case "short_cat_other_ongoing": return "short_cat_other_ongoing";
            default: return null;
        }
    }

    static String slotForGlobal() {
        return "global";
    }

    static String slotForCategory(String categoryId) {
        return sanitizeSlot("cat_" + categoryId);
    }

    static String slotForGlobalShort() {
        return "short_global";
    }

    static String slotForCategoryShort(String categoryId) {
        return sanitizeSlot("short_cat_" + categoryId);
    }

    static Context getDeviceProtectedContext(Context ctx) {
        if (ctx == null) return null;
        if (Build.VERSION.SDK_INT >= 24 && !ctx.isDeviceProtectedStorage()) {
            try {
                Context de = ctx.createDeviceProtectedStorageContext();
                if (de != null) return de;
            } catch (Throwable ignored) {}
        }
        return ctx;
    }

    static File getImageDir(Context ctx) {
        File dir = new File(ctx.getFilesDir(), IMAGE_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    static File getDeImageDir(Context ctx) {
        Context deCtx = getDeviceProtectedContext(ctx);
        if (deCtx == null) return null;
        File dir = new File(deCtx.getFilesDir(), IMAGE_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    static File getBaseCropFile(Context ctx, String rawSlot) {
        String slot = sanitizeSlot(rawSlot);
        if (ctx == null || slot == null) return null;
        return new File(getImageDir(ctx), "crop_" + slot + ".webp");
    }

    static File getBakedImageFile(Context ctx, String rawSlot) {
        String slot = sanitizeSlot(rawSlot);
        if (ctx == null || slot == null) return null;
        return new File(getImageDir(ctx), "capsule_img_" + slot + ".webp");
    }

    static File getDeBakedImageFile(Context ctx, String rawSlot) {
        String slot = sanitizeSlot(rawSlot);
        if (ctx == null || slot == null) return null;
        File dir = getDeImageDir(ctx);
        return dir != null ? new File(dir, "capsule_img_" + slot + ".webp") : null;
    }

    static File getAnimatedImageFile(Context ctx, String rawSlot) {
        String slot = sanitizeSlot(rawSlot);
        if (ctx == null || slot == null) return null;
        return new File(getImageDir(ctx), "capsule_anim_" + slot + ".anim");
    }

    static File getDeAnimatedImageFile(Context ctx, String rawSlot) {
        String slot = sanitizeSlot(rawSlot);
        if (ctx == null || slot == null) return null;
        File dir = getDeImageDir(ctx);
        return dir != null ? new File(dir, "capsule_anim_" + slot + ".anim") : null;
    }

    static boolean hasAnimatedSource(Context ctx, String slot) {
        File f = getAnimatedImageFile(ctx, slot);
        return f != null && f.isFile() && f.length() > 0L;
    }

    static File getGifSourceFile(Context ctx, String rawSlot) {
        String slot = sanitizeSlot(rawSlot);
        if (ctx == null || slot == null) return null;
        return new File(getImageDir(ctx), "gif_src_" + slot + ".gif");
    }

    static boolean hasGifSource(Context ctx, String slot) {
        File f = getGifSourceFile(ctx, slot);
        return f != null && f.isFile() && f.length() > 0L;
    }

    static boolean requiresGifFilterBake(int style) {
        int clamped = ConfigManager.clampImageStyle(style);
        return clamped == ConfigManager.IMG_STYLE_BLUR || clamped == ConfigManager.IMG_STYLE_PIXEL;
    }

    static File getGifCleanAnimFile(Context ctx, String rawSlot) {
        String slot = sanitizeSlot(rawSlot);
        if (ctx == null || slot == null) return null;
        return new File(getImageDir(ctx), slot + "_gif_clean.webp");
    }

    static boolean hasGifCleanAnim(Context ctx, String slot) {
        File f = getGifCleanAnimFile(ctx, slot);
        return f != null && f.isFile() && f.length() > 0L;
    }

    static void deleteAnimatedFiles(Context ctx, String rawSlot) {
        if (ctx == null) return;
        File ce = getAnimatedImageFile(ctx, rawSlot);
        if (ce != null && ce.exists()) ce.delete();
        File de = getDeAnimatedImageFile(ctx, rawSlot);
        if (de != null && de.exists()) de.delete();
        File gifSrc = getGifSourceFile(ctx, rawSlot);
        if (gifSrc != null && gifSrc.exists()) gifSrc.delete();
        File gifClean = getGifCleanAnimFile(ctx, rawSlot);
        if (gifClean != null && gifClean.exists()) gifClean.delete();
    }

    static void clearSlotMedia(Context ctx, String rawSlot) {
        if (ctx == null) return;
        deleteAnimatedFiles(ctx, rawSlot);
        File crop = getBaseCropFile(ctx, rawSlot);
        if (crop != null && crop.exists()) crop.delete();
        File ceImg = getBakedImageFile(ctx, rawSlot);
        if (ceImg != null && ceImg.exists()) ceImg.delete();
        File deImg = getDeBakedImageFile(ctx, rawSlot);
        if (deImg != null && deImg.exists()) deImg.delete();
    }

    static boolean isFileSizeWithinAnimatedLimit(long bytes) {
        return bytes > 0L && bytes <= MAX_ANIMATED_FILE_BYTES;
    }

    /**
     * Shared CENTER_CROP + normalized zoom/pan Matrix used identically when baking frame_0.webp
     * and when drawing live AnimatedImageDrawable frames so AOD/lockscreen transitions never jump.
     */
    static Matrix computeCropMatrix(
            int srcW, int srcH, int dstW, int dstH,
            float zoom, float panX, float panY) {
        Matrix m = new Matrix();
        if (srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) return m;
        float z = ConfigManager.clampCropZoom(zoom);
        float px = ConfigManager.clampCropPan(panX);
        float py = ConfigManager.clampCropPan(panY);
        float baseScale = Math.max(dstW / (float) srcW, dstH / (float) srcH);
        float scale = baseScale * z;
        float overflowX = Math.max(0f, srcW * scale - dstW);
        float overflowY = Math.max(0f, srcH * scale - dstH);
        float tx = -overflowX * px;
        float ty = -overflowY * py;
        m.setScale(scale, scale);
        m.postTranslate(tx, ty);
        return m;
    }

    static void syncExistingBakedImagesToDe(Context ctx) {
        if (ctx == null || !NowBarApp.isUserUnlocked(ctx)) return;
        try {
            File ceDir = getImageDir(ctx);
            File deDir = getDeImageDir(ctx);
            if (ceDir == null || deDir == null || ceDir.equals(deDir)) return;
            File[] files = ceDir.listFiles();
            if (files == null) return;
            for (File ceFile : files) {
                if (ceFile == null || !ceFile.isFile()) continue;
                String name = ceFile.getName();
                boolean isBaked = name.startsWith("capsule_img_") && name.endsWith(".webp");
                boolean isAnim = name.startsWith("capsule_anim_") && name.endsWith(".anim");
                if (!isBaked && !isAnim) continue;
                File deFile = new File(deDir, name);
                if (!deFile.isFile() || ceFile.lastModified() > deFile.lastModified() || ceFile.length() != deFile.length()) {
                    copyFileAtomic(ceFile, deFile);
                }
            }
        } catch (Throwable ignored) {}
    }

    static boolean copyFileAtomic(File src, File dst) {
        if (src == null || dst == null || !src.isFile() || src.equals(dst)) return false;
        String dstName = dst.getName();
        if (dstName.isEmpty() || dstName.contains("..") || dstName.indexOf('/') >= 0 || dstName.indexOf('\\') >= 0) {
            return false;
        }
        File parent = dst.getParentFile();
        if (parent == null) return false;
        if (!parent.exists() && !parent.mkdirs() && !parent.isDirectory()) return false;
        File safeDst = new File(parent, dstName);
        File safeTmp = new File(parent, dstName + ".tmp");
        try {
            String parentCanon = parent.getCanonicalPath();
            String prefix = parentCanon.endsWith(File.separator) ? parentCanon : parentCanon + File.separator;
            if (!safeDst.getCanonicalPath().startsWith(prefix) || !safeTmp.getCanonicalPath().startsWith(prefix)) {
                return false;
            }
        } catch (Throwable t) {
            return false;
        }
        try (java.io.FileInputStream in = new java.io.FileInputStream(src);
             FileOutputStream out = new FileOutputStream(safeTmp)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            out.getFD().sync();
        } catch (Throwable t) {
            safeTmp.delete();
            return false;
        }
        if (safeDst.exists()) safeDst.delete();
        if (safeTmp.renameTo(safeDst)) return true;
        safeTmp.delete();
        return false;
    }

    static boolean hasCroppedSource(Context ctx, String slot) {
        File f = getBaseCropFile(ctx, slot);
        return f != null && f.isFile() && f.length() > 0;
    }

    static Bitmap loadCropBitmap(Context ctx, String slot) {
        File f = getBaseCropFile(ctx, slot);
        if (f == null || !f.isFile()) return null;
        return BitmapFactory.decodeFile(f.getAbsolutePath());
    }

    static Bitmap loadBakedBitmap(Context ctx, String slot) {
        File f = getBakedImageFile(ctx, slot);
        if (f == null || !f.isFile()) return null;
        return BitmapFactory.decodeFile(f.getAbsolutePath());
    }

    static Bitmap loadScaledThumbnail(Context ctx, String slot, int targetW, int targetH) {
        File f = getBakedImageFile(ctx, slot);
        if (f == null || !f.isFile()) return null;
        Bitmap raw = BitmapFactory.decodeFile(f.getAbsolutePath());
        if (raw == null) return null;
        if (raw.getWidth() == targetW && raw.getHeight() == targetH) return raw;
        Bitmap scaled = Bitmap.createScaledBitmap(raw, Math.max(1, targetW), Math.max(1, targetH), true);
        if (scaled != raw) raw.recycle();
        return scaled;
    }

    static Bitmap decodeSampledFromUri(Context ctx, Uri uri) {
        if (ctx == null || uri == null) return null;
        int orientation = readExifOrientation(ctx, uri);

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            BitmapFactory.decodeStream(in, null, bounds);
        } catch (Throwable ignored) {
            return null;
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

        int sample = 1;
        int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
        while ((maxSide / sample) > MAX_SOURCE_SIDE) {
            sample *= 2;
        }

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap decoded;
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            decoded = BitmapFactory.decodeStream(in, null, opts);
        } catch (Throwable ignored) {
            return null;
        }
        if (decoded == null) return null;
        return applyExifOrientation(decoded, orientation);
    }

    private static int readExifOrientation(Context ctx, Uri uri) {
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) return ExifInterface.ORIENTATION_NORMAL;
            ExifInterface exif = new ExifInterface(in);
            return exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
        } catch (Throwable ignored) {
            return ExifInterface.ORIENTATION_NORMAL;
        }
    }

    private static Bitmap applyExifOrientation(Bitmap src, int orientation) {
        Matrix m = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                m.setScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                m.setRotate(180f);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                m.setScale(1f, -1f);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                m.setRotate(90f);
                m.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                m.setRotate(90f);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                m.setRotate(-90f);
                m.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                m.setRotate(-90f);
                break;
            default:
                return src;
        }
        try {
            Bitmap rotated = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
            if (rotated != src) src.recycle();
            return rotated;
        } catch (Throwable ignored) {
            return src;
        }
    }

    /**
     * Renders the framed pill region (pillRect in crop-view coordinates, mapped through viewImageMatrix)
     * into an exact 800x200 ARGB_8888 cropped base bitmap.
     */
    static Bitmap renderCroppedBase(Bitmap source, Matrix displayMatrix, float pillLeft, float pillTop, float pillWidth, float pillHeight) {
        if (source == null || pillWidth <= 0f || pillHeight <= 0f) return null;
        Bitmap out = Bitmap.createBitmap(BAKED_WIDTH, BAKED_HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(Color.BLACK);
        Matrix m = new Matrix(displayMatrix);
        m.postTranslate(-pillLeft, -pillTop);
        m.postScale(BAKED_WIDTH / pillWidth, BAKED_HEIGHT / pillHeight);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(source, m, paint);
        return out;
    }

    static BakeResult saveCropAndBake(
            Context ctx, String slot, Bitmap baseCrop,
            int style, int blurPercent, int duotonePreset,
            int wallPrimary, int wallAccent) {
        if (ctx == null || baseCrop == null) return null;
        File cropFile = getBaseCropFile(ctx, slot);
        File bakedFile = getBakedImageFile(ctx, slot);
        if (cropFile == null || bakedFile == null) return null;

        if (!writeWebp(baseCrop, cropFile, 92)) {
            return null;
        }
        deleteAnimatedFiles(ctx, slot);
        BakeResult res = bakeAndWrite(bakedFile, baseCrop, style, blurPercent, duotonePreset, wallPrimary, wallAccent);
        if (res != null) {
            copyFileAtomic(bakedFile, getDeBakedImageFile(ctx, slot));
        }
        return res;
    }

    static MediaInspection inspectUriForCrop(Context ctx, Uri uri) {
        if (ctx == null || uri == null) return new MediaInspection(false, false, null, null);
        boolean isGif = false;
        byte[] sniff = new byte[6];
        try (InputStream sIn = ctx.getContentResolver().openInputStream(uri)) {
            if (sIn != null) {
                int n = sIn.read(sniff);
                isGif = GifFrameDecoder.isGifHeader(sniff, n);
            }
        } catch (Throwable ignored) {}

        long knownSize = -1L;
        try (AssetFileDescriptor afd = ctx.getContentResolver().openAssetFileDescriptor(uri, "r")) {
            if (afd != null) {
                knownSize = afd.getLength();
            }
        } catch (Throwable ignored) {}

        if (isGif) {
            if (knownSize > GifFrameDecoder.MAX_GIF_INPUT_BYTES) {
                return new MediaInspection(false, true, false, true, false, null, null);
            }
            File tmp = null;
            try {
                tmp = File.createTempFile("nb_gif_", ".gif", ctx.getCacheDir());
                long total = 0L;
                try (InputStream in = ctx.getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    if (in == null) {
                        tmp.delete();
                        return new MediaInspection(false, true, false, false, true, null, null);
                    }
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        total += n;
                        if (total > GifFrameDecoder.MAX_GIF_INPUT_BYTES) {
                            tmp.delete();
                            return new MediaInspection(false, true, false, true, false, null, null);
                        }
                        out.write(buf, 0, n);
                    }
                    out.flush();
                }
                final int[] count = new int[]{0};
                GifFrameDecoder.DecodeResult probe = GifFrameDecoder.decode(tmp, new GifFrameDecoder.FrameConsumer() {
                    @Override
                    public boolean onFrame(int frameIndex, int width, int height, int[] argbCanvas, int delayMs) {
                        count[0]++;
                        return count[0] < 2;
                    }
                }, null);
                if (probe.error != null || count[0] <= 0) {
                    tmp.delete();
                    return new MediaInspection(false, true, false, false, true, null, null);
                }
                if (count[0] >= 2) {
                    return new MediaInspection(true, true, false, false, false, null, tmp);
                }
                // Single-frame GIF: handle via normal static photo pipeline
                tmp.delete();
            } catch (Throwable ignored) {
                if (tmp != null && tmp.exists()) tmp.delete();
                return new MediaInspection(false, true, false, false, true, null, null);
            }
        } else if (Build.VERSION.SDK_INT >= 28) {
            if (knownSize > MAX_ANIMATED_FILE_BYTES) {
                return new MediaInspection(false, true, null, null);
            }
            File tmp = null;
            try {
                tmp = File.createTempFile("nb_inspect_", ".media", ctx.getCacheDir());
                long total = 0L;
                try (InputStream in = ctx.getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    if (in == null) {
                        tmp.delete();
                        return new MediaInspection(false, false, null, null);
                    }
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        total += n;
                        if (total > MAX_ANIMATED_FILE_BYTES) {
                            tmp.delete();
                            return new MediaInspection(false, true, null, null);
                        }
                        out.write(buf, 0, n);
                    }
                    out.flush();
                }
                if (isFileSizeWithinAnimatedLimit(total)) {
                    AnimatedImageDrawable probe = decodeAnimatedDrawableFromFile(tmp);
                    if (probe != null) {
                        probe.stop();
                        return new MediaInspection(true, false, null, tmp);
                    }
                }
            } catch (Throwable ignored) {}
            if (tmp != null && tmp.exists()) tmp.delete();
        }
        Bitmap staticBmp = decodeSampledFromUri(ctx, uri);
        return new MediaInspection(false, false, staticBmp, null);
    }

    static AnimatedImageDrawable decodeAnimatedPreviewForCrop(File file) {
        if (Build.VERSION.SDK_INT < 28 || file == null || !file.isFile()) return null;
        return decodeAnimatedFromSource(ImageDecoder.createSource(file), CROP_PREVIEW_MAX_WIDTH);
    }

    static AnimatedImageDrawable decodeAnimatedDrawableFromFile(File file) {
        if (Build.VERSION.SDK_INT < 28 || file == null || !file.isFile()) return null;
        try {
            return decodeAnimatedFromSource(ImageDecoder.createSource(file), ANIMATED_MAX_WIDTH);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static AnimatedImageDrawable decodeAnimatedDrawableFromUri(Context ctx, Uri uri) {
        if (Build.VERSION.SDK_INT < 28 || ctx == null || uri == null) return null;
        try {
            return decodeAnimatedFromSource(ImageDecoder.createSource(ctx.getContentResolver(), uri), ANIMATED_MAX_WIDTH);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static AnimatedImageDrawable decodeAnimatedFromSource(ImageDecoder.Source src, final int maxWidth) {
        if (Build.VERSION.SDK_INT < 28 || src == null) return null;
        try {
            Drawable d = ImageDecoder.decodeDrawable(src, new ImageDecoder.OnHeaderDecodedListener() {
                @Override
                public void onHeaderDecoded(ImageDecoder decoder, ImageDecoder.ImageInfo info, ImageDecoder.Source source) {
                    int srcW = Math.max(1, info.getSize().getWidth());
                    int srcH = Math.max(1, info.getSize().getHeight());
                    if (srcW > maxWidth) {
                        int targetH = Math.max(1, Math.round(srcH * (maxWidth / (float) srcW)));
                        decoder.setTargetSize(maxWidth, targetH);
                    } else {
                        decoder.setTargetSize(srcW, srcH);
                    }
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                }
            });
            if (d instanceof AnimatedImageDrawable) {
                AnimatedImageDrawable anim = (AnimatedImageDrawable) d;
                anim.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                return anim;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static Bitmap decodeFrame0Bitmap(File animFile) {
        if (Build.VERSION.SDK_INT < 28 || animFile == null || !animFile.isFile()) return null;
        try {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(animFile), new ImageDecoder.OnHeaderDecodedListener() {
                @Override
                public void onHeaderDecoded(ImageDecoder decoder, ImageDecoder.ImageInfo info, ImageDecoder.Source source) {
                    int srcW = Math.max(1, info.getSize().getWidth());
                    int srcH = Math.max(1, info.getSize().getHeight());
                    if (srcW > ANIMATED_FRAME0_WIDTH) {
                        int targetH = Math.max(1, Math.round(srcH * (ANIMATED_FRAME0_WIDTH / (float) srcW)));
                        decoder.setTargetSize(ANIMATED_FRAME0_WIDTH, targetH);
                    } else {
                        decoder.setTargetSize(srcW, srcH);
                    }
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                }
            });
        } catch (Throwable ignored) {
            return null;
        }
    }

    static BakeResult saveAnimatedAndBakeFrame0(
            Context ctx, String slot, File sourceAnimFile,
            float zoom, float panX, float panY,
            int style, int duotonePreset, int wallPrimary, int wallAccent) {
        if (ctx == null || sourceAnimFile == null || !sourceAnimFile.isFile()) return null;
        if (!isFileSizeWithinAnimatedLimit(sourceAnimFile.length())) return null;
        File gifSrc = getGifSourceFile(ctx, slot);
        if (gifSrc != null && gifSrc.exists()) gifSrc.delete();
        File gifClean = getGifCleanAnimFile(ctx, slot);
        if (gifClean != null && gifClean.exists()) gifClean.delete();
        File ceAnim = getAnimatedImageFile(ctx, slot);
        File deAnim = getDeAnimatedImageFile(ctx, slot);
        if (ceAnim == null) return null;
        if (!sourceAnimFile.equals(ceAnim)) {
            if (!copyFileAtomic(sourceAnimFile, ceAnim)) return null;
        }
        if (deAnim != null) {
            copyFileAtomic(ceAnim, deAnim);
        }
        return rebakeAnimatedFrame0(ctx, slot, zoom, panX, panY, style, duotonePreset, wallPrimary, wallAccent);
    }

    static BakeResult saveGifAndTranscode(
            Context ctx, String slot, File sourceGifFile,
            float zoom, float panX, float panY,
            int style, int blurPercent, int duotonePreset,
            int wallPrimary, int wallAccent,
            AtomicBoolean cancelled, TranscodeProgress progress) {
        if (ctx == null || sourceGifFile == null || !sourceGifFile.isFile()) return null;
        if (sourceGifFile.length() <= 0L || sourceGifFile.length() > GifFrameDecoder.MAX_GIF_INPUT_BYTES) return null;
        File gifSrc = getGifSourceFile(ctx, slot);
        if (gifSrc == null) return null;
        File gifClean = getGifCleanAnimFile(ctx, slot);
        if (gifClean != null && gifClean.exists()) gifClean.delete();
        if (!sourceGifFile.equals(gifSrc)) {
            if (!copyFileAtomic(sourceGifFile, gifSrc)) return null;
        }
        return retranscodeSavedGif(ctx, slot, zoom, panX, panY, style, blurPercent,
                duotonePreset, wallPrimary, wallAccent, cancelled, progress);
    }

    static BakeResult retranscodeSavedGif(
            Context ctx, String slot,
            final float zoom, final float panX, final float panY,
            int style, int blurPercent, int duotonePreset,
            int wallPrimary, int wallAccent,
            final AtomicBoolean cancelled, final TranscodeProgress progress) {
        if (ctx == null) return null;
        final File gifSrc = getGifSourceFile(ctx, slot);
        final File ceAnim = getAnimatedImageFile(ctx, slot);
        final File deAnim = getDeAnimatedImageFile(ctx, slot);
        final File cropFile = getBaseCropFile(ctx, slot);
        final File bakedFile = getBakedImageFile(ctx, slot);
        if (gifSrc == null || !gifSrc.isFile() || ceAnim == null || cropFile == null || bakedFile == null) {
            return null;
        }

        final float z = ConfigManager.clampCropZoom(zoom);
        final float px = ConfigManager.clampCropPan(panX);
        final float py = ConfigManager.clampCropPan(panY);
        final int resolvedStyle = ConfigManager.clampImageStyle(style);
        final int clampedBlur = ConfigManager.clampImageBlurPercent(blurPercent);
        final int clampedDuotone = ConfigManager.clampDuotonePreset(duotonePreset);
        final boolean bakeFilterIntoFrames = requiresGifFilterBake(resolvedStyle);
        final Bitmap.CompressFormat webpFmt = Build.VERSION.SDK_INT >= 30
                ? Bitmap.CompressFormat.WEBP_LOSSY
                : Bitmap.CompressFormat.WEBP;

        // Pass 1: fast count of raw frame delays to compute decimation schedule
        final java.util.List<Integer> rawDelays = new java.util.ArrayList<>();
        GifFrameDecoder.DecodeResult delayProbe = GifFrameDecoder.decode(gifSrc, new GifFrameDecoder.FrameConsumer() {
            @Override
            public boolean onFrame(int frameIndex, int width, int height, int[] argbCanvas, int delayMs) {
                rawDelays.add(delayMs);
                return rawDelays.size() < 600;
            }
        }, cancelled);
        if (delayProbe.cancelled || (cancelled != null && cancelled.get()) || rawDelays.isEmpty()) {
            return null;
        }
        int[] rawDelayArr = new int[rawDelays.size()];
        for (int i = 0; i < rawDelayArr.length; i++) rawDelayArr[i] = rawDelays.get(i);
        final java.util.List<AnimatedWebpMuxer.DecimatedFrame> schedule =
                AnimatedWebpMuxer.decimateSchedule(rawDelayArr);
        if (schedule.isEmpty()) return null;

        final int[][] passes = new int[][]{
                {GIF_TARGET_WIDTH, GIF_TARGET_HEIGHT, 75},
                {GIF_TARGET_WIDTH, GIF_TARGET_HEIGHT, 62},
                {GIF_TARGET_WIDTH, GIF_TARGET_HEIGHT, 50},
                {GIF_FALLBACK_WIDTH, GIF_FALLBACK_HEIGHT, 55}
        };

        byte[] finalWebp = null;
        Bitmap finalFrame0 = null;
        Bitmap finalCrop0 = null;

        for (int pIdx = 0; pIdx < passes.length; pIdx++) {
            if (cancelled != null && cancelled.get()) break;
            final int dstW = passes[pIdx][0];
            final int dstH = passes[pIdx][1];
            final int quality = passes[pIdx][2];
            final AnimatedWebpMuxer muxer = new AnimatedWebpMuxer(dstW, dstH, AnimatedWebpMuxer.MAX_OUTPUT_BYTES);
            final boolean[] sizeOverflow = new boolean[]{false};
            final int[] schedPtr = new int[]{0};
            final Bitmap[] workSrc = new Bitmap[]{null};
            final Bitmap[] workDst = new Bitmap[]{null};
            final Bitmap[] passFrame0 = new Bitmap[]{null};
            final Bitmap[] passCrop0 = new Bitmap[]{null};
            final ByteArrayOutputStream frameBaos = new ByteArrayOutputStream(16384);
            final Paint drawPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

            try {
                GifFrameDecoder.DecodeResult dec = GifFrameDecoder.decode(gifSrc, new GifFrameDecoder.FrameConsumer() {
                    @Override
                    public boolean onFrame(int frameIndex, int width, int height, int[] argbCanvas, int delayMs) {
                        if (cancelled != null && cancelled.get()) return false;
                        int ptr = schedPtr[0];
                        if (ptr >= schedule.size()) return false;
                        AnimatedWebpMuxer.DecimatedFrame target = schedule.get(ptr);
                        if (frameIndex < target.sourceIndex) return true;
                        schedPtr[0] = ptr + 1;

                        if (workSrc[0] == null || workSrc[0].getWidth() != width || workSrc[0].getHeight() != height) {
                            if (workSrc[0] != null && !workSrc[0].isRecycled()) workSrc[0].recycle();
                            workSrc[0] = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                        }
                        workSrc[0].setPixels(argbCanvas, 0, width, 0, 0, width, height);

                        if (workDst[0] == null || workDst[0].getWidth() != dstW || workDst[0].getHeight() != dstH) {
                            if (workDst[0] != null && !workDst[0].isRecycled()) workDst[0].recycle();
                            workDst[0] = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888);
                        }
                        workDst[0].setHasAlpha(false);
                        Canvas c = new Canvas(workDst[0]);
                        c.drawColor(Color.BLACK);
                        Matrix m = computeCropMatrix(width, height, dstW, dstH, z, px, py);
                        c.drawBitmap(workSrc[0], m, drawPaint);

                        if (bakeFilterIntoFrames) {
                            Bitmap styled = applyArtisticStyle(
                                    workDst[0], resolvedStyle, clampedBlur, clampedDuotone, wallPrimary, wallAccent);
                            if (styled == null) return false;
                            try {
                                styled.setHasAlpha(false);
                                frameBaos.reset();
                                if (!styled.compress(webpFmt, quality, frameBaos)) {
                                    return false;
                                }
                                if (!muxer.addFrame(frameBaos.toByteArray(), target.delayMs)) {
                                    sizeOverflow[0] = true;
                                    return false;
                                }
                                if (passFrame0[0] == null) {
                                    passFrame0[0] = styled.copy(Bitmap.Config.ARGB_8888, false);
                                    passCrop0[0] = workDst[0].copy(Bitmap.Config.ARGB_8888, false);
                                }
                            } finally {
                                if (!styled.isRecycled()) styled.recycle();
                            }
                        } else {
                            workDst[0].setHasAlpha(false);
                            frameBaos.reset();
                            if (!workDst[0].compress(webpFmt, quality, frameBaos)) {
                                return false;
                            }
                            if (!muxer.addFrame(frameBaos.toByteArray(), target.delayMs)) {
                                sizeOverflow[0] = true;
                                return false;
                            }
                            if (passCrop0[0] == null) {
                                passCrop0[0] = workDst[0].copy(Bitmap.Config.ARGB_8888, false);
                                passFrame0[0] = applyArtisticStyle(
                                        workDst[0], resolvedStyle, 0, clampedDuotone, wallPrimary, wallAccent);
                                if (passFrame0[0] == null) return false;
                            }
                        }
                        if (progress != null) {
                            int pct = Math.max(1, Math.min(99, Math.round(((ptr + 1) * 100.0f) / schedule.size())));
                            progress.onProgress(pct, ptr + 1, schedule.size());
                        }
                        return schedPtr[0] < schedule.size();
                    }
                }, cancelled);

                if (cancelled != null && cancelled.get()) {
                    if (passFrame0[0] != null && !passFrame0[0].isRecycled()) passFrame0[0].recycle();
                    if (passCrop0[0] != null && !passCrop0[0].isRecycled()) passCrop0[0].recycle();
                    return null;
                }
                if (!sizeOverflow[0] && dec.error == null && muxer.getFrameCount() > 0 && passFrame0[0] != null) {
                    byte[] built = muxer.finish();
                    if (built != null && built.length <= AnimatedWebpMuxer.MAX_OUTPUT_BYTES) {
                        finalWebp = built;
                        finalFrame0 = passFrame0[0];
                        finalCrop0 = passCrop0[0];
                        break;
                    }
                }
                if (passFrame0[0] != null && !passFrame0[0].isRecycled()) passFrame0[0].recycle();
                if (passCrop0[0] != null && !passCrop0[0].isRecycled()) passCrop0[0].recycle();
            } finally {
                if (workSrc[0] != null && !workSrc[0].isRecycled()) workSrc[0].recycle();
                if (workDst[0] != null && !workDst[0].isRecycled()) workDst[0].recycle();
            }
        }

        if (finalWebp == null || finalFrame0 == null || (cancelled != null && cancelled.get())) {
            if (finalFrame0 != null && !finalFrame0.isRecycled()) finalFrame0.recycle();
            if (finalCrop0 != null && !finalCrop0.isRecycled()) finalCrop0.recycle();
            return null;
        }

        boolean ok = false;
        try {
            if (!writeBytesAtomic(finalWebp, ceAnim)) return null;
            if (deAnim != null) copyFileAtomic(ceAnim, deAnim);
            if (!bakeFilterIntoFrames) {
                File gifClean = getGifCleanAnimFile(ctx, slot);
                if (gifClean != null) copyFileAtomic(ceAnim, gifClean);
            }
            if (finalCrop0 != null) {
                writeWebp(finalCrop0, cropFile, 90);
            }
            if (!writeWebp(finalFrame0, bakedFile, 88)) return null;
            copyFileAtomic(bakedFile, getDeBakedImageFile(ctx, slot));
            ImageStats stats = analyzeBitmap(finalFrame0);
            long rev = System.currentTimeMillis();
            if (progress != null) progress.onProgress(100, schedule.size(), schedule.size());
            ok = true;
            return new BakeResult(finalFrame0, stats.dominantColor, stats.avgLuma, rev, true, true, z, px, py);
        } finally {
            if (finalCrop0 != null && !finalCrop0.isRecycled()) finalCrop0.recycle();
            if (!ok && finalFrame0 != null && !finalFrame0.isRecycled()) finalFrame0.recycle();
        }
    }

    static BakeResult applyRealtimeFilterToSavedGif(
            Context ctx, String slot,
            float zoom, float panX, float panY,
            int style, int duotonePreset, int wallPrimary, int wallAccent) {
        if (ctx == null) return null;
        File gifClean = getGifCleanAnimFile(ctx, slot);
        File ceAnim = getAnimatedImageFile(ctx, slot);
        File deAnim = getDeAnimatedImageFile(ctx, slot);
        File cropFile = getBaseCropFile(ctx, slot);
        File bakedFile = getBakedImageFile(ctx, slot);
        if (gifClean == null || !gifClean.isFile() || ceAnim == null || bakedFile == null) {
            return null;
        }
        if (!copyFileAtomic(gifClean, ceAnim)) return null;
        if (deAnim != null) copyFileAtomic(ceAnim, deAnim);

        Bitmap baseCrop = (cropFile != null && cropFile.isFile())
                ? BitmapFactory.decodeFile(cropFile.getAbsolutePath())
                : null;
        if (baseCrop == null) {
            baseCrop = decodeFrame0Bitmap(gifClean);
            if (baseCrop == null) return null;
            if (cropFile != null) {
                writeWebp(baseCrop, cropFile, 90);
            }
        }
        Bitmap styled = null;
        boolean ok = false;
        try {
            int resolvedStyle = ConfigManager.clampImageStyle(style);
            int clampedDuotone = ConfigManager.clampDuotonePreset(duotonePreset);
            styled = applyArtisticStyle(baseCrop, resolvedStyle, 0, clampedDuotone, wallPrimary, wallAccent);
            if (styled == null) return null;
            if (!writeWebp(styled, bakedFile, 88)) return null;
            copyFileAtomic(bakedFile, getDeBakedImageFile(ctx, slot));
            ImageStats stats = analyzeBitmap(styled);
            long rev = System.currentTimeMillis();
            ok = true;
            return new BakeResult(
                    styled, stats.dominantColor, stats.avgLuma, rev, true, true,
                    ConfigManager.clampCropZoom(zoom),
                    ConfigManager.clampCropPan(panX),
                    ConfigManager.clampCropPan(panY));
        } finally {
            if (!baseCrop.isRecycled()) baseCrop.recycle();
            if (!ok && styled != null && !styled.isRecycled()) styled.recycle();
        }
    }

    private static boolean writeBytesAtomic(byte[] data, File outFile) {
        if (data == null || outFile == null) return false;
        File parent = outFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File tmp = new File(outFile.getAbsolutePath() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(data);
            fos.getFD().sync();
        } catch (Throwable ignored) {
            tmp.delete();
            return false;
        }
        if (outFile.exists()) outFile.delete();
        if (tmp.renameTo(outFile)) return true;
        tmp.delete();
        return false;
    }

    static BakeResult rebakeAnimatedFrame0(
            Context ctx, String slot,
            float zoom, float panX, float panY,
            int style, int duotonePreset, int wallPrimary, int wallAccent) {
        if (ctx == null) return null;
        File ceAnim = getAnimatedImageFile(ctx, slot);
        File cropFile = getBaseCropFile(ctx, slot);
        File bakedFile = getBakedImageFile(ctx, slot);
        if (ceAnim == null || !ceAnim.isFile() || cropFile == null || bakedFile == null) return null;

        Bitmap frame0Src = decodeFrame0Bitmap(ceAnim);
        if (frame0Src == null) return null;
        Bitmap baseCrop = null;
        try {
            float z = ConfigManager.clampCropZoom(zoom);
            float px = ConfigManager.clampCropPan(panX);
            float py = ConfigManager.clampCropPan(panY);
            int normalizedStyle = ConfigManager.normalizeAnimatedStyle(style);
            Matrix cropMat = computeCropMatrix(
                    frame0Src.getWidth(), frame0Src.getHeight(),
                    ANIMATED_FRAME0_WIDTH, ANIMATED_FRAME0_HEIGHT, z, px, py);
            baseCrop = Bitmap.createBitmap(ANIMATED_FRAME0_WIDTH, ANIMATED_FRAME0_HEIGHT, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(baseCrop);
            c.drawColor(Color.BLACK);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(frame0Src, cropMat, p);

            if (!writeWebp(baseCrop, cropFile, 90)) return null;
            Bitmap styled = applyArtisticStyle(baseCrop, normalizedStyle, 0, duotonePreset, wallPrimary, wallAccent);
            if (styled == null) return null;
            if (!writeWebp(styled, bakedFile, 88)) {
                styled.recycle();
                return null;
            }
            copyFileAtomic(bakedFile, getDeBakedImageFile(ctx, slot));
            ImageStats stats = analyzeBitmap(styled);
            long rev = System.currentTimeMillis();
            return new BakeResult(styled, stats.dominantColor, stats.avgLuma, rev, true, z, px, py);
        } finally {
            if (!frame0Src.isRecycled()) frame0Src.recycle();
            if (baseCrop != null && !baseCrop.isRecycled()) baseCrop.recycle();
        }
    }

    static BakeResult rebakeExistingCrop(
            Context ctx, String slot,
            int style, int blurPercent, int duotonePreset,
            int wallPrimary, int wallAccent) {
        if (ctx == null) return null;
        Bitmap baseCrop = loadCropBitmap(ctx, slot);
        if (baseCrop == null) return null;
        File bakedFile = getBakedImageFile(ctx, slot);
        if (bakedFile == null) {
            baseCrop.recycle();
            return null;
        }
        try {
            BakeResult res = bakeAndWrite(bakedFile, baseCrop, style, blurPercent, duotonePreset, wallPrimary, wallAccent);
            if (res != null) {
                copyFileAtomic(bakedFile, getDeBakedImageFile(ctx, slot));
            }
            return res;
        } finally {
            baseCrop.recycle();
        }
    }

    private static BakeResult bakeAndWrite(
            File bakedFile, Bitmap baseCrop,
            int style, int blurPercent, int duotonePreset,
            int wallPrimary, int wallAccent) {
        Bitmap styled = applyArtisticStyle(baseCrop, style, blurPercent, duotonePreset, wallPrimary, wallAccent);
        if (styled == null) return null;
        if (!writeWebp(styled, bakedFile, 88)) {
            styled.recycle();
            return null;
        }
        ImageStats stats = analyzeBitmap(styled);
        long rev = System.currentTimeMillis();
        return new BakeResult(styled, stats.dominantColor, stats.avgLuma, rev);
    }

    private static boolean writeWebp(Bitmap bmp, File outFile, int quality) {
        Bitmap.CompressFormat fmt = Build.VERSION.SDK_INT >= 30
                ? Bitmap.CompressFormat.WEBP_LOSSY
                : Bitmap.CompressFormat.WEBP;
        File parent = outFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File tmp = new File(outFile.getAbsolutePath() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            if (!bmp.compress(fmt, quality, fos)) return false;
            fos.flush();
        } catch (Throwable ignored) {
            tmp.delete();
            return false;
        }
        if (outFile.exists()) outFile.delete();
        return tmp.renameTo(outFile);
    }

    static int[] resolveDuotoneColors(int preset, int wallPrimary, int wallAccent) {
        switch (ConfigManager.clampDuotonePreset(preset)) {
            case ConfigManager.DUOTONE_MINT:
                return new int[]{0xFF0A2E22, 0xFF4FFFB0};
            case ConfigManager.DUOTONE_SUNSET:
                return new int[]{0xFF1D1147, 0xFFFF6B4A};
            case ConfigManager.DUOTONE_CYBER:
                return new int[]{0xFF1B0B3B, 0xFF00E5FF};
            case ConfigManager.DUOTONE_FUCHSIA:
                return new int[]{0xFF2D0A2E, 0xFFFF4DA6};
            case ConfigManager.DUOTONE_OCEAN:
                return new int[]{0xFF071E3D, 0xFF38D9E8};
            case ConfigManager.DUOTONE_AMBER:
                return new int[]{0xFF261408, 0xFFFFB84D};
            case ConfigManager.DUOTONE_CRIMSON:
                return new int[]{0xFF2B060D, 0xFFFF4D5A};
            case ConfigManager.DUOTONE_NOIR:
                return new int[]{0xFF0C0C0E, 0xFFD4D6DC};
            case ConfigManager.DUOTONE_MONET:
            default: {
                int p = (wallPrimary != 0 ? wallPrimary : 0xFF1E88E5) | 0xFF000000;
                int a = (wallAccent != 0 ? wallAccent : p) | 0xFF000000;
                int shadow = darkenOrLighten(p, 0.28f);
                int highlight = darkenOrLighten(a, 1.35f);
                return new int[]{shadow, highlight};
            }
        }
    }

    private static int darkenOrLighten(int rgb, float mult) {
        int r = Math.max(0, Math.min(255, Math.round(((rgb >> 16) & 0xFF) * mult)));
        int g = Math.max(0, Math.min(255, Math.round(((rgb >> 8) & 0xFF) * mult)));
        int b = Math.max(0, Math.min(255, Math.round((rgb & 0xFF) * mult)));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static ColorMatrixColorFilter buildRealtimeStyleColorFilter(
            int style, int duotonePreset, int wallPrimary, int wallAccent) {
        int s = ConfigManager.normalizeAnimatedStyle(style);
        switch (s) {
            case ConfigManager.IMG_STYLE_NOIR:
                return buildSatContrastFilter(0.0f, 1.34f, -22f);
            case ConfigManager.IMG_STYLE_VIGNETTE:
                return buildSatContrastFilter(1.08f, 1.12f, -8f);
            case ConfigManager.IMG_STYLE_DUOTONE: {
                int[] pair = resolveDuotoneColors(duotonePreset, wallPrimary, wallAccent);
                int sh = pair[0];
                int hi = pair[1];
                float sr = ((sh >> 16) & 0xFF) / 255.0f;
                float sg = ((sh >> 8) & 0xFF) / 255.0f;
                float sb = (sh & 0xFF) / 255.0f;
                float hr = ((hi >> 16) & 0xFF) / 255.0f;
                float hg = ((hi >> 8) & 0xFF) / 255.0f;
                float hb = (hi & 0xFF) / 255.0f;
                float dr = hr - sr;
                float dg = hg - sg;
                float db = hb - sb;
                final float lr = 0.299f, lg = 0.587f, lb = 0.114f;
                ColorMatrix cm = new ColorMatrix(new float[]{
                        dr * lr, dr * lg, dr * lb, 0f, sr * 255.0f,
                        dg * lr, dg * lg, dg * lb, 0f, sg * 255.0f,
                        db * lr, db * lg, db * lb, 0f, sb * 255.0f,
                        0f, 0f, 0f, 1f, 0f
                });
                return new ColorMatrixColorFilter(cm);
            }
            case ConfigManager.IMG_STYLE_ORIGINAL:
            default:
                return buildSatContrastFilter(1.06f, 1.06f, -4f);
        }
    }

    private static ColorMatrixColorFilter buildSatContrastFilter(float saturation, float contrast, float translate) {
        ColorMatrix sat = new ColorMatrix();
        sat.setSaturation(saturation);
        ColorMatrix con = new ColorMatrix(new float[]{
                contrast, 0, 0, 0, translate,
                0, contrast, 0, 0, translate,
                0, 0, contrast, 0, translate,
                0, 0, 0, 1, 0
        });
        sat.postConcat(con);
        return new ColorMatrixColorFilter(sat);
    }

    static Bitmap applyArtisticStyle(
            Bitmap source, int style, int blurPercent, int duotonePreset,
            int wallPrimary, int wallAccent) {
        if (source == null) return null;
        int resolvedStyle = ConfigManager.clampImageStyle(style);
        switch (resolvedStyle) {
            case ConfigManager.IMG_STYLE_BLUR: {
                int clamped = ConfigManager.clampImageBlurPercent(blurPercent);
                int radius = Math.max(2, Math.round(4 + (clamped / 100.0f) * 20));
                return stackBlur(source, radius);
            }
            case ConfigManager.IMG_STYLE_DUOTONE: {
                int[] pair = resolveDuotoneColors(duotonePreset, wallPrimary, wallAccent);
                return applyDuotoneLut(source, pair[0], pair[1]);
            }
            case ConfigManager.IMG_STYLE_NOIR:
                return applyColorMatrixStyle(source, 0.0f, 1.34f, -22f);
            case ConfigManager.IMG_STYLE_PIXEL:
                return applyPixelArt(source);
            case ConfigManager.IMG_STYLE_VIGNETTE:
                return applyCinematicVignette(source);
            case ConfigManager.IMG_STYLE_ORIGINAL:
            default:
                return applyColorMatrixStyle(source, 1.06f, 1.06f, -4f);
        }
    }

    private static Bitmap applyColorMatrixStyle(Bitmap src, float saturation, float contrast, float translate) {
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        ColorMatrix sat = new ColorMatrix();
        sat.setSaturation(saturation);
        ColorMatrix con = new ColorMatrix(new float[]{
                contrast, 0, 0, 0, translate,
                0, contrast, 0, 0, translate,
                0, 0, contrast, 0, translate,
                0, 0, 0, 1, 0
        });
        sat.postConcat(con);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new ColorMatrixColorFilter(sat));
        c.drawBitmap(src, 0, 0, p);
        return out;
    }

    private static Bitmap applyDuotoneLut(Bitmap src, int shadowRgb, int highlightRgb) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] pixels = new int[w * h];
        src.getPixels(pixels, 0, w, 0, 0, w, h);

        int[] lut = new int[256];
        for (int i = 0; i < 256; i++) {
            float t = i / 255.0f;
            // Mild S-curve for rich capsule separation
            float s = t * t * (3.0f - 2.0f * t);
            lut[i] = OneUiBlurSpec.blendRgb(shadowRgb, highlightRgb, s);
        }
        for (int idx = 0; idx < pixels.length; idx++) {
            int px = pixels[idx];
            int luma = (((px >> 16) & 0xFF) * 77 + ((px >> 8) & 0xFF) * 150 + (px & 0xFF) * 29) >> 8;
            if (luma < 0) luma = 0;
            else if (luma > 255) luma = 255;
            pixels[idx] = (px & 0xFF000000) | (lut[luma] & 0x00FFFFFF);
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(pixels, 0, w, 0, 0, w, h);
        return out;
    }

    private static Bitmap applyPixelArt(Bitmap src) {
        int outW = src.getWidth();
        int outH = src.getHeight();
        int gridW = Math.max(16, Math.min(48, Math.round(outW * (48.0f / BAKED_WIDTH))));
        int gridH = Math.max(4, Math.round(gridW * (outH / (float) Math.max(1, outW))));
        Bitmap tiny = Bitmap.createScaledBitmap(src, gridW, gridH, true);
        Bitmap vividTiny = applyColorMatrixStyle(tiny, 1.15f, 1.10f, -6f);
        if (vividTiny != tiny) tiny.recycle();
        Bitmap crisp = Bitmap.createScaledBitmap(vividTiny, outW, outH, false);
        vividTiny.recycle();
        return crisp;
    }

    private static Bitmap applyCinematicVignette(Bitmap src) {
        Bitmap out = applyColorMatrixStyle(src, 1.08f, 1.12f, -8f);
        int w = out.getWidth();
        int h = out.getHeight();
        Canvas canvas = new Canvas(out);
        Paint vigPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float r = w * 0.58f;
        RadialGradient grad = new RadialGradient(
                cx, cy, Math.max(1f, r),
                new int[]{0x00000000, 0x26000000, 0xB8000000},
                new float[]{0.35f, 0.72f, 1.0f},
                Shader.TileMode.CLAMP);
        Matrix scaleY = new Matrix();
        scaleY.setScale(1.0f, (h * 1.15f) / Math.max(1.0f, w), cx, cy);
        grad.setLocalMatrix(scaleY);
        vigPaint.setShader(grad);
        canvas.drawRect(0, 0, w, h, vigPaint);
        return out;
    }

    /** Fast pure-Java StackBlur (O(w*h), radius-independent performance). */
    static Bitmap stackBlur(Bitmap src, int radius) {
        if (src == null) return null;
        int r = Math.max(1, Math.min(40, radius));
        Bitmap bitmap = src.copy(Bitmap.Config.ARGB_8888, true);
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int[] pix = new int[w * h];
        bitmap.getPixels(pix, 0, w, 0, 0, w, h);

        int wm = w - 1;
        int hm = h - 1;
        int wh = w * h;
        int div = r + r + 1;

        int[] rArr = new int[wh];
        int[] gArr = new int[wh];
        int[] bArr = new int[wh];
        int[] vmin = new int[Math.max(w, h)];

        int divsum = (div + 1) >> 1;
        divsum *= divsum;
        int[] dv = new int[256 * divsum];
        for (int i = 0; i < 256 * divsum; i++) dv[i] = i / divsum;

        int[][] stack = new int[div][3];
        int r1 = r + 1;
        int yw = 0, yi = 0;

        for (int y = 0; y < h; y++) {
            int rsum = 0, gsum = 0, bsum = 0;
            int routsum = 0, goutsum = 0, boutsum = 0;
            int rinsum = 0, ginsum = 0, binsum = 0;
            for (int i = -r; i <= r; i++) {
                int p = pix[yi + Math.min(wm, Math.max(i, 0))];
                int[] sir = stack[i + r];
                sir[0] = (p & 0xff0000) >> 16;
                sir[1] = (p & 0x00ff00) >> 8;
                sir[2] = p & 0x0000ff;
                int rbs = r1 - Math.abs(i);
                rsum += sir[0] * rbs;
                gsum += sir[1] * rbs;
                bsum += sir[2] * rbs;
                if (i > 0) { rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]; }
                else { routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]; }
            }
            int stackpointer = r;
            for (int x = 0; x < w; x++) {
                rArr[yi] = dv[rsum];
                gArr[yi] = dv[gsum];
                bArr[yi] = dv[bsum];
                rsum -= routsum; gsum -= goutsum; bsum -= boutsum;
                int stackstart = stackpointer - r + div;
                int[] sir = stack[stackstart % div];
                routsum -= sir[0]; goutsum -= sir[1]; boutsum -= sir[2];
                if (y == 0) vmin[x] = Math.min(x + r + 1, wm);
                int p = pix[yw + vmin[x]];
                sir[0] = (p & 0xff0000) >> 16;
                sir[1] = (p & 0x00ff00) >> 8;
                sir[2] = p & 0x0000ff;
                rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2];
                rsum += rinsum; gsum += ginsum; bsum += binsum;
                stackpointer = (stackpointer + 1) % div;
                sir = stack[stackpointer % div];
                routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2];
                rinsum -= sir[0]; ginsum -= sir[1]; binsum -= sir[2];
                yi++;
            }
            yw += w;
        }

        for (int x = 0; x < w; x++) {
            int rsum = 0, gsum = 0, bsum = 0;
            int routsum = 0, goutsum = 0, boutsum = 0;
            int rinsum = 0, ginsum = 0, binsum = 0;
            int yp = -r * w;
            for (int i = -r; i <= r; i++) {
                yi = Math.max(0, yp) + x;
                int[] sir = stack[i + r];
                sir[0] = rArr[yi]; sir[1] = gArr[yi]; sir[2] = bArr[yi];
                int rbs = r1 - Math.abs(i);
                rsum += sir[0] * rbs; gsum += sir[1] * rbs; bsum += sir[2] * rbs;
                if (i > 0) { rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]; }
                else { routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]; }
                if (i < hm) yp += w;
            }
            yi = x;
            int stackpointer = r;
            for (int y = 0; y < h; y++) {
                pix[yi] = (0xff000000 & pix[yi]) | (dv[rsum] << 16) | (dv[gsum] << 8) | dv[bsum];
                rsum -= routsum; gsum -= goutsum; bsum -= boutsum;
                int stackstart = stackpointer - r + div;
                int[] sir = stack[stackstart % div];
                routsum -= sir[0]; goutsum -= sir[1]; boutsum -= sir[2];
                if (x == 0) vmin[y] = Math.min(y + r1, hm) * w;
                int p = x + vmin[y];
                sir[0] = rArr[p]; sir[1] = gArr[p]; sir[2] = bArr[p];
                rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2];
                rsum += rinsum; gsum += ginsum; bsum += binsum;
                stackpointer = (stackpointer + 1) % div;
                sir = stack[stackpointer];
                routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2];
                rinsum -= sir[0]; ginsum -= sir[1]; binsum -= sir[2];
                yi += w;
            }
        }
        bitmap.setPixels(pix, 0, w, 0, 0, w, h);
        return bitmap;
    }

    static ImageStats analyzeBitmap(Bitmap bmp) {
        if (bmp == null || bmp.getWidth() <= 0 || bmp.getHeight() <= 0) {
            return new ImageStats(0xFF1E88E5, 128);
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int stepX = Math.max(1, w / 48);
        int stepY = Math.max(1, h / 16);

        double sumR = 0, sumG = 0, sumB = 0, weightSum = 0;
        double meanR = 0, meanG = 0, meanB = 0, lumaSum = 0;
        int count = 0;
        float[] hsv = new float[3];

        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int c = bmp.getPixel(x, y);
                int r = (c >> 16) & 0xFF;
                int g = (c >> 8) & 0xFF;
                int b = c & 0xFF;
                meanR += r;
                meanG += g;
                meanB += b;
                lumaSum += 0.2126 * r + 0.7152 * g + 0.0722 * b;
                count++;

                Color.RGBToHSV(r, g, b, hsv);
                float weight = (0.12f + hsv[1] * hsv[1] * 2.4f) * (hsv[2] < 0.08f ? 0.25f : 1.0f);
                sumR += r * weight;
                sumG += g * weight;
                sumB += b * weight;
                weightSum += weight;
            }
        }
        if (count == 0) return new ImageStats(0xFF1E88E5, 128);
        int domR = Math.round((float) (weightSum > 0.01 ? sumR / weightSum : meanR / count));
        int domG = Math.round((float) (weightSum > 0.01 ? sumG / weightSum : meanG / count));
        int domB = Math.round((float) (weightSum > 0.01 ? sumB / weightSum : meanB / count));
        int domColor = 0xFF000000 | (Math.max(0, Math.min(255, domR)) << 16)
                | (Math.max(0, Math.min(255, domG)) << 8)
                | Math.max(0, Math.min(255, domB));
        int avgLuma = Math.round((float) (lumaSum / count));
        return new ImageStats(domColor, avgLuma);
    }

    static Bitmap renderStyleThumbnail(
            Bitmap cropOrSample, int style, int blurPct, int duotonePreset,
            int wallPrimary, int wallAccent, int w, int h) {
        Bitmap src = cropOrSample;
        boolean ownsSrc = false;
        if (src == null) {
            src = createSamplePlaceholder(w, h, wallPrimary, wallAccent);
            ownsSrc = true;
        }
        try {
            Bitmap mini = (src.getWidth() == w && src.getHeight() == h)
                    ? src
                    : Bitmap.createScaledBitmap(src, Math.max(1, w), Math.max(1, h), true);
            try {
                int thumbBlur = Math.max(1, Math.round(blurPct * 0.25f));
                return applyArtisticStyle(mini, style, thumbBlur, duotonePreset, wallPrimary, wallAccent);
            } finally {
                if (mini != src) mini.recycle();
            }
        } finally {
            if (ownsSrc) src.recycle();
        }
    }

    private static Bitmap createSamplePlaceholder(int w, int h, int wallPrimary, int wallAccent) {
        Bitmap bmp = Bitmap.createBitmap(Math.max(2, w), Math.max(2, h), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        int c1 = (wallPrimary != 0 ? wallPrimary : 0xFF1E88E5) | 0xFF000000;
        int c2 = (wallAccent != 0 ? wallAccent : 0xFF9D4EDD) | 0xFF000000;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(
                0, 0, w, h, c1, c2, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        p.setColor(0x55FFFFFF);
        c.drawCircle(w * 0.28f, h * 0.42f, h * 0.48f, p);
        p.setColor(0x44000000);
        c.drawCircle(w * 0.72f, h * 0.72f, h * 0.56f, p);
        return bmp;
    }
}
