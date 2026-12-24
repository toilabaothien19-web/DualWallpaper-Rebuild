package de.dlyt.yanndroid.dualwallpaper.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.util.Size;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

public class BitmapUtil {

    public static class UnsupportedImageFormatException extends IOException {
        public UnsupportedImageFormatException(String message) {
            super(message);
        }
    }

    public static Bitmap plainColor(Point size, int color) {
        int width = Math.max(1, size != null ? size.x : 1);
        int height = Math.max(1, size != null ? size.y : 1);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(color);
        return bitmap;
    }

    public static Bitmap gradientColor(Point size, int colorStart, int colorEnd) {
        int width = Math.max(1, size != null ? size.x : 1);
        int height = Math.max(1, size != null ? size.y : 1);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        LinearGradient gradient = new LinearGradient(0, 0, 0, height, colorStart, colorEnd, Shader.TileMode.CLAMP);
        Paint paint = new Paint();
        paint.setAntiAlias(true);
        paint.setFilterBitmap(true);
        paint.setDither(true);
        paint.setShader(gradient);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawPaint(paint);
        return bitmap;
    }

    /**
     * Returns true if the MIME type represents a supported raster image format (JPEG, PNG, WebP,
     * HEIC/HEIF, AVIF, BMP, GIF, etc.) and explicitly rejects vector/document/media formats such
     * as SVG, XML, PDF, audio, or video. Null MIME types are allowed to proceed to header decoding.
     */
    public static boolean isSupportedRasterMimeType(String mimeType) {
        if (mimeType == null || mimeType.trim().isEmpty()) {
            return true;
        }
        String normalized = mimeType.trim().toLowerCase(Locale.ROOT);
        int semicolon = normalized.indexOf(';');
        if (semicolon >= 0) {
            normalized = normalized.substring(0, semicolon).trim();
        }
        if (!normalized.startsWith("image/")) {
            return false;
        }
        return !normalized.contains("svg") && !normalized.contains("xml");
    }

    /**
     * Pure JVM-testable helper computing downsampled {width, height} fitting within
     * (maxWidth, maxHeight) while preserving aspect ratio and never upscaling.
     */
    public static int[] computeDownsampledDimensions(int srcWidth, int srcHeight, int maxWidth, int maxHeight) {
        if (srcWidth <= 0 || srcHeight <= 0) {
            return new int[]{Math.max(1, maxWidth), Math.max(1, maxHeight)};
        }
        if (maxWidth <= 0 || maxHeight <= 0) {
            return new int[]{srcWidth, srcHeight};
        }
        if (srcWidth <= maxWidth && srcHeight <= maxHeight) {
            return new int[]{srcWidth, srcHeight};
        }
        float scale = Math.min((float) maxWidth / (float) srcWidth, (float) maxHeight / (float) srcHeight);
        int outW = Math.max(1, Math.round(srcWidth * scale));
        int outH = Math.max(1, Math.round(srcHeight * scale));
        return new int[]{outW, outH};
    }

    /**
     * Computes target dimensions for ImageDecoder.setTargetSize() that fit within (maxWidth, maxHeight)
     * while preserving aspect ratio and never upscaling small source images.
     */
    public static Point computeDownsampledSize(int srcWidth, int srcHeight, int maxWidth, int maxHeight) {
        int[] dims = computeDownsampledDimensions(srcWidth, srcHeight, maxWidth, maxHeight);
        return new Point(dims[0], dims[1]);
    }

    /**
     * Calculates the largest power-of-two inSampleSize that keeps both decoded dimensions
     * greater than or equal to the requested target dimensions.
     */
    public static int calculateInSampleSize(int srcWidth, int srcHeight, int reqWidth, int reqHeight) {
        int inSampleSize = 1;
        if (srcWidth <= 0 || srcHeight <= 0 || reqWidth <= 0 || reqHeight <= 0) {
            return 1;
        }
        if (srcHeight > reqHeight || srcWidth > reqWidth) {
            int halfHeight = srcHeight / 2;
            int halfWidth = srcWidth / 2;
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2;
            }
        }
        return Math.max(1, inSampleSize);
    }

    /**
     * Pure JVM-testable helper returning {left, top, right, bottom} for a center-crop rectangle.
     */
    public static int[] computeCenterCropBounds(int srcWidth, int srcHeight, int dstWidth, int dstHeight) {
        if (srcWidth <= 0 || srcHeight <= 0 || dstWidth <= 0 || dstHeight <= 0) {
            return new int[]{0, 0, Math.max(1, srcWidth), Math.max(1, srcHeight)};
        }

        float srcAspect = (float) srcWidth / (float) srcHeight;
        float dstAspect = (float) dstWidth / (float) dstHeight;

        if (srcAspect > dstAspect) {
            int cropWidth = Math.max(1, Math.min(srcWidth, Math.round(srcHeight * dstAspect)));
            int left = Math.max(0, (srcWidth - cropWidth) / 2);
            return new int[]{left, 0, left + cropWidth, srcHeight};
        } else {
            int cropHeight = Math.max(1, Math.min(srcHeight, Math.round(srcWidth / dstAspect)));
            int top = Math.max(0, (srcHeight - cropHeight) / 2);
            return new int[]{0, top, srcWidth, top + cropHeight};
        }
    }

    /**
     * Computes a center-crop source Rect inside (srcWidth x srcHeight) matching the aspect ratio
     * of (dstWidth x dstHeight), preventing wide overhang and scrollable-wallpaper distortion.
     */
    public static Rect computeCenterCropRect(int srcWidth, int srcHeight, int dstWidth, int dstHeight) {
        int[] b = computeCenterCropBounds(srcWidth, srcHeight, dstWidth, dstHeight);
        return new Rect(b[0], b[1], b[2], b[3]);
    }

    /**
     * Pure JVM-testable helper converting clamped normalized [0..1] crop coordinates into {left, top, right, bottom}.
     */
    public static int[] computeNormalizedCropBounds(int srcWidth, int srcHeight, float leftIn, float topIn, float rightIn, float bottomIn) {
        if (srcWidth <= 0 || srcHeight <= 0) {
            return new int[]{0, 0, Math.max(1, srcWidth), Math.max(1, srcHeight)};
        }
        float leftF = Math.max(0f, Math.min(1f, leftIn));
        float topF = Math.max(0f, Math.min(1f, topIn));
        float rightF = Math.max(leftF, Math.min(1f, rightIn));
        float bottomF = Math.max(topF, Math.min(1f, bottomIn));

        int left = Math.round(leftF * srcWidth);
        int top = Math.round(topF * srcHeight);
        int right = Math.round(rightF * srcWidth);
        int bottom = Math.round(bottomF * srcHeight);

        if (right <= left) right = Math.min(srcWidth, left + 1);
        if (bottom <= top) bottom = Math.min(srcHeight, top + 1);
        if (left >= srcWidth) left = Math.max(0, srcWidth - 1);
        if (top >= srcHeight) top = Math.max(0, srcHeight - 1);

        return new int[]{left, top, right, bottom};
    }

    /**
     * Converts a normalized crop rectangle [0..1] into clamped pixel coordinates.
     */
    public static Rect computeNormalizedCropRect(int srcWidth, int srcHeight, RectF normalized) {
        if (normalized == null || srcWidth <= 0 || srcHeight <= 0) {
            return new Rect(0, 0, Math.max(1, srcWidth), Math.max(1, srcHeight));
        }
        int[] b = computeNormalizedCropBounds(srcWidth, srcHeight,
                normalized.left, normalized.top, normalized.right, normalized.bottom);
        return new Rect(b[0], b[1], b[2], b[3]);
    }

    /**
     * Builds the transformation Matrix required to normalize an EXIF orientation tag.
     * Returns null if no transformation is needed.
     */
    public static Matrix computeExifMatrix(int exifOrientation) {
        Matrix matrix = new Matrix();
        switch (exifOrientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.setScale(-1f, 1f);
                return matrix;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.setRotate(180f);
                return matrix;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.setRotate(180f);
                matrix.postScale(-1f, 1f);
                return matrix;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.setRotate(90f);
                matrix.postScale(-1f, 1f);
                return matrix;
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.setRotate(90f);
                return matrix;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.setRotate(-90f);
                matrix.postScale(-1f, 1f);
                return matrix;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.setRotate(-90f);
                return matrix;
            default:
                return null;
        }
    }

    public static boolean isExifSwappingDimensions(int exifOrientation) {
        return exifOrientation == ExifInterface.ORIENTATION_ROTATE_90
                || exifOrientation == ExifInterface.ORIENTATION_ROTATE_270
                || exifOrientation == ExifInterface.ORIENTATION_TRANSPOSE
                || exifOrientation == ExifInterface.ORIENTATION_TRANSVERSE;
    }

    public static int readExifOrientation(ContentResolver resolver, Uri uri) {
        if (resolver == null || uri == null) {
            return ExifInterface.ORIENTATION_NORMAL;
        }
        try (InputStream exifStream = resolver.openInputStream(uri)) {
            if (exifStream == null) return ExifInterface.ORIENTATION_NORMAL;
            ExifInterface exif = new ExifInterface(exifStream);
            return exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            return ExifInterface.ORIENTATION_NORMAL;
        }
    }

    public static Bitmap applyExifOrientation(Bitmap source, int exifOrientation) {
        if (source == null) return null;
        Matrix matrix = computeExifMatrix(exifOrientation);
        if (matrix == null) return source;
        Bitmap oriented = Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
        if (oriented != source) {
            source.recycle();
        }
        return oriented;
    }

    /**
     * Decodes a wallpaper file with two-pass inSampleSize downsampling and center-crops it
     * to fit reqWidth x reqHeight safely.
     */
    public static Bitmap decodeSampledBitmapFromFile(String path, int reqWidth, int reqHeight) {
        if (path == null || reqWidth <= 0 || reqHeight <= 0) return null;
        File file = new File(path);
        if (!file.exists() || !file.isFile() || file.length() <= 0) return null;

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

        BitmapFactory.Options decodeOptions = new BitmapFactory.Options();
        decodeOptions.inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, reqWidth, reqHeight);
        decodeOptions.inPreferredConfig = Bitmap.Config.ARGB_8888;

        Bitmap decoded = BitmapFactory.decodeFile(path, decodeOptions);
        if (decoded == null) return null;

        return cropAndScale(decoded, null, reqWidth, reqHeight, true);
    }

    /**
     * Decodes an image Uri off the main thread with MIME validation, EXIF orientation normalization,
     * and downsampling. Uses ImageDecoder on API 28+ for full HEIC/AVIF/WebP/HDR/EXIF support,
     * falling back safely to two-pass BitmapFactory + ExifInterface on API 26–27 or exotic providers.
     */
    public static Bitmap decodeSampledOrientedFromUri(Context context, Uri uri, int maxWidth, int maxHeight) throws IOException {
        if (context == null || uri == null) {
            throw new IOException("Invalid context or image URI");
        }
        ContentResolver resolver = context.getContentResolver();
        String mimeType = null;
        try {
            mimeType = resolver.getType(uri);
        } catch (RuntimeException ignored) {
        }
        if (!isSupportedRasterMimeType(mimeType)) {
            throw new UnsupportedImageFormatException("Unsupported MIME type: " + mimeType);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                ImageDecoder.Source source = ImageDecoder.createSource(resolver, uri);
                Bitmap decoded = ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
                    String headerMime = info.getMimeType();
                    if (!isSupportedRasterMimeType(headerMime)) {
                        throw new IllegalArgumentException("Unsupported image MIME: " + headerMime);
                    }
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    decoder.setMemorySizePolicy(ImageDecoder.MEMORY_POLICY_DEFAULT);
                    Size size = info.getSize();
                    if (size.getWidth() > 0 && size.getHeight() > 0) {
                        Point target = computeDownsampledSize(size.getWidth(), size.getHeight(), maxWidth, maxHeight);
                        decoder.setTargetSize(target.x, target.y);
                    }
                });
                if (decoded != null) {
                    return decoded;
                }
            } catch (IllegalArgumentException e) {
                if (e.getMessage() != null && e.getMessage().startsWith("Unsupported image MIME")) {
                    throw new UnsupportedImageFormatException(e.getMessage());
                }
                // Fall through to legacy BitmapFactory path
            } catch (IOException | RuntimeException ignored) {
                // Fall through to legacy BitmapFactory path
            }
        }

        return decodeWithBitmapFactory(resolver, uri, maxWidth, maxHeight);
    }

    private static Bitmap decodeWithBitmapFactory(ContentResolver resolver, Uri uri, int maxWidth, int maxHeight) throws IOException {
        int orientation = readExifOrientation(resolver, uri);

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream boundsStream = resolver.openInputStream(uri)) {
            if (boundsStream == null) {
                throw new IOException("Unable to open image stream");
            }
            BitmapFactory.decodeStream(boundsStream, null, bounds);
        }

        if (!isSupportedRasterMimeType(bounds.outMimeType)) {
            throw new UnsupportedImageFormatException("Unsupported MIME type: " + bounds.outMimeType);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new UnsupportedImageFormatException("Unable to decode image bounds");
        }

        int targetW = isExifSwappingDimensions(orientation) ? maxHeight : maxWidth;
        int targetH = isExifSwappingDimensions(orientation) ? maxWidth : maxHeight;

        BitmapFactory.Options decodeOptions = new BitmapFactory.Options();
        decodeOptions.inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetW, targetH);
        decodeOptions.inPreferredConfig = Bitmap.Config.ARGB_8888;

        Bitmap decoded;
        try (InputStream imageStream = resolver.openInputStream(uri)) {
            if (imageStream == null) {
                throw new IOException("Unable to reopen image stream");
            }
            decoded = BitmapFactory.decodeStream(imageStream, null, decodeOptions);
        }

        if (decoded == null) {
            throw new IOException("Unable to decode image");
        }

        return applyExifOrientation(decoded, orientation);
    }

    /**
     * Crops (using normalizedCrop if provided, otherwise center-crop) and scales source into
     * exact targetWidth x targetHeight dimensions, recycling source if requested.
     */
    public static Bitmap cropAndScale(Bitmap source, RectF normalizedCrop, int targetWidth, int targetHeight, boolean recycleSource) {
        if (source == null || source.isRecycled()) return null;
        int safeW = Math.max(1, targetWidth);
        int safeH = Math.max(1, targetHeight);

        Rect srcRect = (normalizedCrop != null)
                ? computeNormalizedCropRect(source.getWidth(), source.getHeight(), normalizedCrop)
                : computeCenterCropRect(source.getWidth(), source.getHeight(), safeW, safeH);

        if (srcRect.left == 0 && srcRect.top == 0
                && srcRect.width() == source.getWidth()
                && srcRect.height() == source.getHeight()
                && source.getWidth() == safeW
                && source.getHeight() == safeH) {
            return source;
        }

        Bitmap output = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        Rect dstRect = new Rect(0, 0, safeW, safeH);
        canvas.drawBitmap(source, srcRect, dstRect, paint);

        if (recycleSource && output != source) {
            source.recycle();
        }
        return output;
    }

    /**
     * Quickly samples the top-left pixel of an existing wallpaper file using heavy downsampling
     * so we never decode a full-resolution wallpaper just to initialize the ColorPickerDialog.
     */
    public static int sampleTopLeftColor(String path, int fallbackColor) {
        if (path == null) return fallbackColor;
        File file = new File(path);
        if (!file.exists() || !file.isFile() || file.length() <= 0) return fallbackColor;

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return fallbackColor;

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 16, 16);
        Bitmap tiny = BitmapFactory.decodeFile(path, opts);
        if (tiny == null) return fallbackColor;
        try {
            return (tiny.getWidth() > 0 && tiny.getHeight() > 0) ? tiny.getPixel(0, 0) : fallbackColor;
        } finally {
            tiny.recycle();
        }
    }

    public enum ScaleMode {
        FILL,
        FIT,
        STRETCH;

        public static ScaleMode fromOrdinal(int ordinal) {
            ScaleMode[] values = values();
            if (ordinal >= 0 && ordinal < values.length) {
                return values[ordinal];
            }
            return FILL;
        }
    }

    public enum FitBackground {
        BLUR,
        BLACK,
        WHITE;

        public static FitBackground fromOrdinal(int ordinal) {
            FitBackground[] values = values();
            if (ordinal >= 0 && ordinal < values.length) {
                return values[ordinal];
            }
            return BLUR;
        }
    }

    public static class ImageEffects {
        public static final int MIN_DIMMING = 0;
        public static final int MAX_DIMMING = 80;
        public static final int MIN_BLUR = 0;
        public static final int MAX_BLUR = 25;
        public static final int MIN_CONTRAST = 50;
        public static final int MAX_CONTRAST = 150;
        public static final int DEFAULT_CONTRAST = 100;
        public static final int MIN_VIGNETTE = 0;
        public static final int MAX_VIGNETTE = 100;

        public final ScaleMode scaleMode;
        public final FitBackground fitBackground;
        public final int dimmingPercent;
        public final int blurRadius;
        public final int contrastPercent;
        public final int vignettePercent;
        public final boolean grayscale;

        public ImageEffects(ScaleMode scaleMode, FitBackground fitBackground,
                            int dimmingPercent, int blurRadius,
                            int contrastPercent, int vignettePercent, boolean grayscale) {
            this.scaleMode = scaleMode != null ? scaleMode : ScaleMode.FILL;
            this.fitBackground = fitBackground != null ? fitBackground : FitBackground.BLUR;
            this.dimmingPercent = clampInt(dimmingPercent, MIN_DIMMING, MAX_DIMMING);
            this.blurRadius = clampInt(blurRadius, MIN_BLUR, MAX_BLUR);
            this.contrastPercent = clampInt(contrastPercent, MIN_CONTRAST, MAX_CONTRAST);
            this.vignettePercent = clampInt(vignettePercent, MIN_VIGNETTE, MAX_VIGNETTE);
            this.grayscale = grayscale;
        }

        public static ImageEffects identity() {
            return new ImageEffects(ScaleMode.FILL, FitBackground.BLUR, 0, 0, DEFAULT_CONTRAST, 0, false);
        }

        public boolean hasVisualFilters() {
            return dimmingPercent > 0 || blurRadius > 0
                    || contrastPercent != DEFAULT_CONTRAST || vignettePercent > 0 || grayscale;
        }
    }

    /**
     * Built-in 1-tap pre-render effect presets shared between CropWallpaperActivity and
     * the 1-tap "Create Dark set from Light set" generator.
     */
    public enum EffectPreset {
        ORIGINAL(0, 0, ImageEffects.DEFAULT_CONTRAST, 0, false),
        GENTLE_DIM(30, 0, ImageEffects.DEFAULT_CONTRAST, 0, false),
        DEEP_NIGHT(55, 0, 112, 20, false),
        LOCK_BLUR(15, 12, ImageEffects.DEFAULT_CONTRAST, 0, false);

        public final int dimmingPercent;
        public final int blurRadius;
        public final int contrastPercent;
        public final int vignettePercent;
        public final boolean grayscale;

        EffectPreset(int dimmingPercent, int blurRadius, int contrastPercent,
                     int vignettePercent, boolean grayscale) {
            this.dimmingPercent = dimmingPercent;
            this.blurRadius = blurRadius;
            this.contrastPercent = contrastPercent;
            this.vignettePercent = vignettePercent;
            this.grayscale = grayscale;
        }

        public ImageEffects toImageEffects() {
            return toImageEffects(ScaleMode.FILL, FitBackground.BLUR);
        }

        public ImageEffects toImageEffects(ScaleMode scaleMode, FitBackground fitBackground) {
            return new ImageEffects(scaleMode, fitBackground,
                    dimmingPercent, blurRadius, contrastPercent, vignettePercent, grayscale);
        }

        public boolean matches(ImageEffects fx) {
            if (fx == null) return false;
            return fx.dimmingPercent == dimmingPercent
                    && fx.blurRadius == blurRadius
                    && fx.contrastPercent == contrastPercent
                    && fx.vignettePercent == vignettePercent
                    && fx.grayscale == grayscale;
        }

        public static EffectPreset match(ImageEffects fx) {
            if (fx == null) return null;
            for (EffectPreset preset : values()) {
                if (preset.matches(fx)) {
                    return preset;
                }
            }
            return null;
        }
    }

    public static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static int computeDimmingAlpha(int dimmingPercent) {
        int clamped = clampInt(dimmingPercent, ImageEffects.MIN_DIMMING, ImageEffects.MAX_DIMMING);
        return Math.round(clamped * 255f / 100f);
    }

    public static float computeContrastScale(int contrastPercent) {
        int clamped = clampInt(contrastPercent, ImageEffects.MIN_CONTRAST, ImageEffects.MAX_CONTRAST);
        return clamped / 100f;
    }

    /**
     * Pure JVM-testable helper computing {left, top, right, bottom} to fit (srcWidth x srcHeight)
     * centered inside (dstWidth x dstHeight) preserving aspect ratio.
     */
    public static int[] computeFitDestinationBounds(int srcWidth, int srcHeight, int dstWidth, int dstHeight) {
        int safeDstW = Math.max(1, dstWidth);
        int safeDstH = Math.max(1, dstHeight);
        if (srcWidth <= 0 || srcHeight <= 0) {
            return new int[]{0, 0, safeDstW, safeDstH};
        }
        float scale = Math.min((float) safeDstW / (float) srcWidth, (float) safeDstH / (float) srcHeight);
        int outW = Math.max(1, Math.min(safeDstW, Math.round(srcWidth * scale)));
        int outH = Math.max(1, Math.min(safeDstH, Math.round(srcHeight * scale)));
        int left = (safeDstW - outW) / 2;
        int top = (safeDstH - outH) / 2;
        return new int[]{left, top, left + outW, top + outH};
    }

    /**
     * Pure JVM-testable 4x5 ColorMatrix array combining grayscale saturation and contrast scaling.
     */
    public static float[] buildColorMatrixValues(int contrastPercent, boolean grayscale) {
        float c = computeContrastScale(contrastPercent);
        float t = 128f * (1f - c);
        if (grayscale) {
            // ITU-R BT.601 luma weights multiplied by contrast scale
            float r = 0.299f * c;
            float g = 0.587f * c;
            float b = 0.114f * c;
            return new float[]{
                    r, g, b, 0f, t,
                    r, g, b, 0f, t,
                    r, g, b, 0f, t,
                    0f, 0f, 0f, 1f, 0f
            };
        }
        return new float[]{
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f
        };
    }

    /**
     * Decodes an existing local wallpaper file with downsampling for editing/copying into another slot.
     */
    public static Bitmap decodeSampledFilePreservingAspect(String path, int maxWidth, int maxHeight) {
        if (path == null || maxWidth <= 0 || maxHeight <= 0) return null;
        File file = new File(path);
        if (!file.exists() || !file.isFile() || file.length() <= 0) return null;

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxWidth, maxHeight);
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeFile(path, opts);
    }

    /**
     * Pre-renders the final wallpaper bitmap at exact (targetWidth x targetHeight) using the
     * selected ScaleMode (FILL / FIT / STRETCH) and visual effects (blur, contrast, grayscale,
     * dimming, vignette). Always runs off the main thread at save time so triggers do zero filter work.
     */
    public static Bitmap renderWallpaper(Bitmap source, RectF normalizedCrop,
                                         int targetWidth, int targetHeight,
                                         ImageEffects effects, boolean recycleSource) {
        if (source == null || source.isRecycled()) return null;
        ImageEffects fx = effects != null ? effects : ImageEffects.identity();
        int safeW = Math.max(1, targetWidth);
        int safeH = Math.max(1, targetHeight);

        Bitmap composed;
        if (fx.scaleMode == ScaleMode.FILL && !fx.hasVisualFilters()) {
            return cropAndScale(source, normalizedCrop, safeW, safeH, recycleSource);
        }

        if (fx.scaleMode == ScaleMode.FIT) {
            composed = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(composed);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);

            if (fx.fitBackground == FitBackground.WHITE) {
                canvas.drawColor(Color.WHITE);
            } else if (fx.fitBackground == FitBackground.BLACK) {
                canvas.drawColor(Color.BLACK);
            } else {
                // Blurred background sampled from source image
                Bitmap bgSmall = cropAndScale(source, null, Math.min(360, safeW), Math.min(640, safeH), false);
                if (bgSmall != null) {
                    Bitmap bgBlurred = stackBlur(bgSmall, 20);
                    if (bgBlurred != bgSmall && !bgSmall.isRecycled()) {
                        bgSmall.recycle();
                    }
                    if (bgBlurred != null) {
                        canvas.drawBitmap(bgBlurred, null, new Rect(0, 0, safeW, safeH), paint);
                        bgBlurred.recycle();
                    }
                } else {
                    canvas.drawColor(Color.BLACK);
                }
            }

            int[] fitBounds = computeFitDestinationBounds(source.getWidth(), source.getHeight(), safeW, safeH);
            canvas.drawBitmap(source, null,
                    new Rect(fitBounds[0], fitBounds[1], fitBounds[2], fitBounds[3]), paint);
            if (recycleSource) {
                source.recycle();
            }
        } else if (fx.scaleMode == ScaleMode.STRETCH) {
            composed = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(composed);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            canvas.drawBitmap(source, null, new Rect(0, 0, safeW, safeH), paint);
            if (recycleSource) {
                source.recycle();
            }
        } else {
            // FILL
            composed = cropAndScale(source, normalizedCrop, safeW, safeH, recycleSource);
        }

        if (composed == null) return null;

        // 1. Pure-Java StackBlur (downsampled internally for speed and low peak RAM)
        if (fx.blurRadius > 0) {
            Bitmap blurred = stackBlurScaled(composed, fx.blurRadius, safeW, safeH);
            if (blurred != null && blurred != composed) {
                composed.recycle();
                composed = blurred;
            }
        }

        // 2. Ensure mutable ARGB_8888 canvas for color matrix, dimming, and vignette
        boolean needsOverlay = fx.grayscale || fx.contrastPercent != ImageEffects.DEFAULT_CONTRAST
                || fx.dimmingPercent > 0 || fx.vignettePercent > 0;
        if (!needsOverlay) {
            return composed;
        }

        Bitmap result = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888);
        Canvas outCanvas = new Canvas(result);
        Paint drawPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);

        if (fx.grayscale || fx.contrastPercent != ImageEffects.DEFAULT_CONTRAST) {
            ColorMatrix cm = new ColorMatrix(buildColorMatrixValues(fx.contrastPercent, fx.grayscale));
            drawPaint.setColorFilter(new ColorMatrixColorFilter(cm));
        }
        outCanvas.drawBitmap(composed, 0f, 0f, drawPaint);
        composed.recycle();

        if (fx.dimmingPercent > 0) {
            outCanvas.drawColor(Color.argb(computeDimmingAlpha(fx.dimmingPercent), 0, 0, 0));
        }

        if (fx.vignettePercent > 0) {
            drawVignette(outCanvas, safeW, safeH, fx.vignettePercent);
        }

        return result;
    }

    public static void drawVignette(Canvas canvas, float width, float height, int vignettePercent) {
        int clamped = clampInt(vignettePercent, ImageEffects.MIN_VIGNETTE, ImageEffects.MAX_VIGNETTE);
        if (clamped <= 0 || width <= 0f || height <= 0f) return;
        float cx = width / 2f;
        float cy = height / 2f;
        float radius = (float) Math.hypot(cx, cy);
        int edgeAlpha = Math.round(clamped * 2.15f);
        RadialGradient gradient = new RadialGradient(
                cx, cy, Math.max(1f, radius),
                new int[]{Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(edgeAlpha, 0, 0, 0)},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP
        );
        Paint vignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        vignettePaint.setShader(gradient);
        canvas.drawRect(0f, 0f, width, height, vignettePaint);
    }

    /**
     * Applies pure-Java StackBlur on a downsampled copy (max 720px longest side) then smoothly
     * draws back to (targetWidth x targetHeight), preventing OOM and keeping blur fast on all APIs.
     */
    public static Bitmap stackBlurScaled(Bitmap source, int radius, int targetWidth, int targetHeight) {
        if (source == null || source.isRecycled()) return null;
        int clampedRadius = clampInt(radius, 0, ImageEffects.MAX_BLUR);
        if (clampedRadius <= 0) return source;

        final int maxBlurSide = 720;
        int srcW = source.getWidth();
        int srcH = source.getHeight();
        Bitmap work = source;
        boolean createdWork = false;

        if (Math.max(srcW, srcH) > maxBlurSide) {
            int[] down = computeDownsampledDimensions(srcW, srcH, maxBlurSide, maxBlurSide);
            work = Bitmap.createScaledBitmap(source, down[0], down[1], true);
            createdWork = (work != source);
        }

        Bitmap blurredWork = stackBlur(work, clampedRadius);
        if (createdWork && work != blurredWork && !work.isRecycled()) {
            work.recycle();
        }
        if (blurredWork == null) return source;

        if (blurredWork.getWidth() == targetWidth && blurredWork.getHeight() == targetHeight) {
            return blurredWork;
        }
        Bitmap upscaled = Bitmap.createScaledBitmap(blurredWork, targetWidth, targetHeight, true);
        if (upscaled != blurredWork && !blurredWork.isRecycled()) {
            blurredWork.recycle();
        }
        return upscaled;
    }

    /**
     * Pure-Java StackBlur (Mario Klingemann algorithm) — zero RenderScript, works identically on API 26–36.
     */
    public static Bitmap stackBlur(Bitmap source, int radius) {
        if (source == null || source.isRecycled()) return null;
        int r = clampInt(radius, 0, ImageEffects.MAX_BLUR);
        if (r < 1) return source;

        int w = source.getWidth();
        int h = source.getHeight();
        if (w <= 1 || h <= 1) return source;

        int[] pix = new int[w * h];
        source.getPixels(pix, 0, w, 0, 0, w, h);
        stackBlurPixels(pix, w, h, r);

        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(pix, 0, w, 0, 0, w, h);
        return out;
    }

    /**
     * Pure JVM-testable in-place StackBlur kernel operating on an ARGB pixel array.
     */
    public static void stackBlurPixels(int[] pix, int w, int h, int radius) {
        if (pix == null || w <= 1 || h <= 1 || radius < 1 || pix.length < w * h) {
            return;
        }
        int wm = w - 1;
        int hm = h - 1;
        int wh = w * h;
        int div = radius + radius + 1;

        int[] r = new int[wh];
        int[] g = new int[wh];
        int[] b = new int[wh];
        int rsum, gsum, bsum, x, y, i, p, yp, yi, yw;
        int[] vmin = new int[Math.max(w, h)];

        int divsum = (div + 1) >> 1;
        divsum *= divsum;
        int[] dv = new int[256 * divsum];
        for (i = 0; i < 256 * divsum; i++) {
            dv[i] = (i / divsum);
        }

        yw = yi = 0;
        int[][] stack = new int[div][3];
        int stackpointer;
        int stackstart;
        int[] sir;
        int rbs;
        int r1 = radius + 1;
        int routsum, goutsum, boutsum;
        int rinsum, ginsum, binsum;

        for (y = 0; y < h; y++) {
            rinsum = ginsum = binsum = routsum = goutsum = boutsum = rsum = gsum = bsum = 0;
            for (i = -radius; i <= radius; i++) {
                p = pix[yi + Math.min(wm, Math.max(i, 0))];
                sir = stack[i + radius];
                sir[0] = (p & 0xff0000) >> 16;
                sir[1] = (p & 0x00ff00) >> 8;
                sir[2] = (p & 0x0000ff);
                rbs = r1 - Math.abs(i);
                rsum += sir[0] * rbs;
                gsum += sir[1] * rbs;
                bsum += sir[2] * rbs;
                if (i > 0) {
                    rinsum += sir[0];
                    ginsum += sir[1];
                    binsum += sir[2];
                } else {
                    routsum += sir[0];
                    goutsum += sir[1];
                    boutsum += sir[2];
                }
            }
            stackpointer = radius;

            for (x = 0; x < w; x++) {
                r[yi] = dv[rsum];
                g[yi] = dv[gsum];
                b[yi] = dv[bsum];

                rsum -= routsum;
                gsum -= goutsum;
                bsum -= boutsum;

                stackstart = stackpointer - radius + div;
                sir = stack[stackstart % div];

                routsum -= sir[0];
                goutsum -= sir[1];
                boutsum -= sir[2];

                if (y == 0) {
                    vmin[x] = Math.min(x + radius + 1, wm);
                }
                p = pix[yw + vmin[x]];

                sir[0] = (p & 0xff0000) >> 16;
                sir[1] = (p & 0x00ff00) >> 8;
                sir[2] = (p & 0x0000ff);

                rinsum += sir[0];
                ginsum += sir[1];
                binsum += sir[2];

                rsum += rinsum;
                gsum += ginsum;
                bsum += binsum;

                stackpointer = (stackpointer + 1) % div;
                sir = stack[(stackpointer) % div];

                routsum += sir[0];
                goutsum += sir[1];
                boutsum += sir[2];

                rinsum -= sir[0];
                ginsum -= sir[1];
                binsum -= sir[2];

                yi++;
            }
            yw += w;
        }

        for (x = 0; x < w; x++) {
            rinsum = ginsum = binsum = routsum = goutsum = boutsum = rsum = gsum = bsum = 0;
            yp = -radius * w;
            for (i = -radius; i <= radius; i++) {
                yi = Math.max(0, yp) + x;
                sir = stack[i + radius];
                sir[0] = r[yi];
                sir[1] = g[yi];
                sir[2] = b[yi];
                rbs = r1 - Math.abs(i);
                rsum += r[yi] * rbs;
                gsum += g[yi] * rbs;
                bsum += b[yi] * rbs;
                if (i > 0) {
                    rinsum += sir[0];
                    ginsum += sir[1];
                    binsum += sir[2];
                } else {
                    routsum += sir[0];
                    goutsum += sir[1];
                    boutsum += sir[2];
                }
                if (i < hm) {
                    yp += w;
                }
            }
            yi = x;
            stackpointer = radius;
            for (y = 0; y < h; y++) {
                pix[yi] = (0xff000000 & pix[yi]) | (dv[rsum] << 16) | (dv[gsum] << 8) | dv[bsum];

                rsum -= routsum;
                gsum -= goutsum;
                bsum -= boutsum;

                stackstart = stackpointer - radius + div;
                sir = stack[stackstart % div];

                routsum -= sir[0];
                goutsum -= sir[1];
                boutsum -= sir[2];

                if (x == 0) {
                    vmin[y] = Math.min(y + r1, hm) * w;
                }
                p = x + vmin[y];

                sir[0] = r[p];
                sir[1] = g[p];
                sir[2] = b[p];

                rinsum += sir[0];
                ginsum += sir[1];
                binsum += sir[2];

                rsum += rinsum;
                gsum += ginsum;
                bsum += binsum;

                stackpointer = (stackpointer + 1) % div;
                sir = stack[stackpointer];

                routsum += sir[0];
                goutsum += sir[1];
                boutsum += sir[2];

                rinsum -= sir[0];
                ginsum -= sir[1];
                binsum -= sir[2];

                yi += w;
            }
        }
    }
}
