package de.dlyt.yanndroid.dualwallpaper.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

public class BitmapUtil {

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
     * Computes a center-crop source Rect inside (srcWidth x srcHeight) matching the aspect ratio
     * of (dstWidth x dstHeight), preventing wide overhang and scrollable-wallpaper distortion.
     */
    public static Rect computeCenterCropRect(int srcWidth, int srcHeight, int dstWidth, int dstHeight) {
        if (srcWidth <= 0 || srcHeight <= 0 || dstWidth <= 0 || dstHeight <= 0) {
            return new Rect(0, 0, Math.max(1, srcWidth), Math.max(1, srcHeight));
        }

        float srcAspect = (float) srcWidth / (float) srcHeight;
        float dstAspect = (float) dstWidth / (float) dstHeight;

        if (srcAspect > dstAspect) {
            int cropWidth = Math.max(1, Math.min(srcWidth, Math.round(srcHeight * dstAspect)));
            int left = Math.max(0, (srcWidth - cropWidth) / 2);
            return new Rect(left, 0, left + cropWidth, srcHeight);
        } else {
            int cropHeight = Math.max(1, Math.min(srcHeight, Math.round(srcWidth / dstAspect)));
            int top = Math.max(0, (srcHeight - cropHeight) / 2);
            return new Rect(0, top, srcWidth, top + cropHeight);
        }
    }

    /**
     * Converts a normalized crop rectangle [0..1] into clamped pixel coordinates.
     */
    public static Rect computeNormalizedCropRect(int srcWidth, int srcHeight, RectF normalized) {
        if (normalized == null || srcWidth <= 0 || srcHeight <= 0) {
            return new Rect(0, 0, Math.max(1, srcWidth), Math.max(1, srcHeight));
        }
        float leftF = Math.max(0f, Math.min(1f, normalized.left));
        float topF = Math.max(0f, Math.min(1f, normalized.top));
        float rightF = Math.max(leftF, Math.min(1f, normalized.right));
        float bottomF = Math.max(topF, Math.min(1f, normalized.bottom));

        int left = Math.round(leftF * srcWidth);
        int top = Math.round(topF * srcHeight);
        int right = Math.round(rightF * srcWidth);
        int bottom = Math.round(bottomF * srcHeight);

        if (right <= left) right = Math.min(srcWidth, left + 1);
        if (bottom <= top) bottom = Math.min(srcHeight, top + 1);
        if (left >= srcWidth) left = Math.max(0, srcWidth - 1);
        if (top >= srcHeight) top = Math.max(0, srcHeight - 1);

        return new Rect(left, top, right, bottom);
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
     * Decodes an image Uri off the main thread with EXIF orientation normalization and inSampleSize
     * downsampling, returning an oriented bitmap suitable for preview/cropping or final wallpaper output.
     */
    public static Bitmap decodeSampledOrientedFromUri(Context context, Uri uri, int maxWidth, int maxHeight) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        int orientation = readExifOrientation(resolver, uri);

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream boundsStream = resolver.openInputStream(uri)) {
            if (boundsStream == null) {
                throw new IOException("Unable to open image stream");
            }
            BitmapFactory.decodeStream(boundsStream, null, bounds);
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Unable to decode image bounds");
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
