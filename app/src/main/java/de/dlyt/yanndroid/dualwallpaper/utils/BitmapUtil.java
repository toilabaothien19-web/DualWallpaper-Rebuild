package de.dlyt.yanndroid.dualwallpaper.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Point;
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
}
