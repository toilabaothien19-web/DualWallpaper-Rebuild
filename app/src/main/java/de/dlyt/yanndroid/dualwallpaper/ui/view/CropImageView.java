package de.dlyt.yanndroid.dualwallpaper.ui.view;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil.FitBackground;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil.ImageEffects;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil.ScaleMode;

/**
 * Touch-enabled wallpaper framing & live-preview view supporting:
 * - Scale modes: FILL (pinch-to-zoom & pan), FIT (blurred/black/white background), STRETCH
 * - Layout overlays: NONE, LOCK_CLOCK (One UI lock clock guide), HOME_GRID (home icon grid guide)
 * - Real-time preview of dimming, pure-Java StackBlur, contrast, vignette, and grayscale effects.
 */
public class CropImageView extends View {

    public enum OverlayMode {
        NONE,
        LOCK_CLOCK,
        HOME_GRID
    }

    private static final float MAX_ZOOM_MULTIPLIER = 4.0f;
    private static final int PREVIEW_BLUR_MAX_SIDE = 480;
    private static final int FIT_BG_BLUR_MAX_SIDE = 240;

    private static final ExecutorService PREVIEW_BLUR_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DualWallpaper-CropPreview");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private final Matrix mMatrix = new Matrix();
    private final Matrix mDrawMatrix = new Matrix();
    private final Matrix mInverseMatrix = new Matrix();
    private final float[] mMatrixValues = new float[9];
    private final RectF mCropFrame = new RectF();
    private final RectF mImageBounds = new RectF();
    private final RectF mFitDestRect = new RectF();
    private final RectF mOverlayRect = new RectF();

    private final Paint mBitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mScrimPaint = new Paint();
    private final Paint mDimPaint = new Paint();
    private final Paint mVignettePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mOverlayFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mOverlayStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mOverlayTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final ScaleGestureDetector mScaleDetector;
    private final GestureDetector mGestureDetector;
    private final AtomicInteger mBlurGeneration = new AtomicInteger(0);
    private final AtomicInteger mFitBgGeneration = new AtomicInteger(0);

    private Bitmap mBitmap;
    private Bitmap mBlurredPreviewBitmap;
    private Bitmap mFitBlurredBgBitmap;
    private Runnable mPendingBlurTask;

    private float mTargetAspect = 9f / 19.5f;
    private float mMinScale = 1f;
    private float mMaxScale = 4f;

    private ScaleMode mScaleMode = ScaleMode.FILL;
    private FitBackground mFitBackground = FitBackground.BLUR;
    private OverlayMode mOverlayMode = OverlayMode.NONE;

    private int mDimmingPercent = 0;
    private int mBlurRadius = 0;
    private int mContrastPercent = ImageEffects.DEFAULT_CONTRAST;
    private int mVignettePercent = 0;
    private boolean mGrayscale = false;

    public CropImageView(Context context) {
        this(context, null);
    }

    public CropImageView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mScrimPaint.setColor(Color.argb(160, 0, 0, 0));

        mBorderPaint.setStyle(Paint.Style.STROKE);
        mBorderPaint.setColor(Color.WHITE);
        mBorderPaint.setStrokeWidth(3f);

        mGridPaint.setStyle(Paint.Style.STROKE);
        mGridPaint.setColor(Color.argb(90, 255, 255, 255));
        mGridPaint.setStrokeWidth(1.5f);

        mOverlayFillPaint.setStyle(Paint.Style.FILL);
        mOverlayFillPaint.setColor(Color.argb(48, 255, 255, 255));

        mOverlayStrokePaint.setStyle(Paint.Style.STROKE);
        mOverlayStrokePaint.setColor(Color.argb(165, 255, 255, 255));
        mOverlayStrokePaint.setStrokeWidth(2f);

        mOverlayTextPaint.setColor(Color.argb(230, 255, 255, 255));
        mOverlayTextPaint.setTextAlign(Paint.Align.CENTER);
        mOverlayTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
        mOverlayTextPaint.setShadowLayer(4f, 0f, 2f, Color.argb(120, 0, 0, 0));

        mScaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(@NonNull ScaleGestureDetector detector) {
                if (mBitmap == null || mScaleMode != ScaleMode.FILL) return false;
                float currentScale = getCurrentScale();
                float targetScale = currentScale * detector.getScaleFactor();
                targetScale = Math.max(mMinScale, Math.min(mMaxScale, targetScale));
                float factor = targetScale / currentScale;
                mMatrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
                clampTranslation();
                invalidate();
                return true;
            }
        });

        mGestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(@NonNull MotionEvent e) {
                return true;
            }

            @Override
            public boolean onScroll(@Nullable MotionEvent e1, @NonNull MotionEvent e2, float distanceX, float distanceY) {
                if (mBitmap == null || mScaleMode != ScaleMode.FILL) return false;
                mMatrix.postTranslate(-distanceX, -distanceY);
                clampTranslation();
                invalidate();
                return true;
            }

            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                if (mScaleMode == ScaleMode.FILL) {
                    resetTransform();
                    return true;
                }
                return false;
            }
        });
    }

    public void setTargetAspectRatio(float aspectRatio) {
        if (aspectRatio > 0.1f && aspectRatio < 10f) {
            mTargetAspect = aspectRatio;
            computeCropFrame(getWidth(), getHeight());
            rebuildVignetteShader();
            resetTransform();
        }
    }

    public void setBitmap(@Nullable Bitmap bitmap) {
        mBitmap = bitmap;
        clearBlurredPreviewBitmap();
        clearFitBlurredBgBitmap();
        if (bitmap != null && !bitmap.isRecycled()) {
            scheduleFitBgBlurBuild();
            if (mBlurRadius > 0) {
                scheduleBlurredPreviewBuild();
            }
            if (getWidth() > 0 && getHeight() > 0) {
                computeCropFrame(getWidth(), getHeight());
                rebuildVignetteShader();
                resetTransform();
            } else {
                invalidate();
            }
        } else {
            invalidate();
        }
    }

    public void setScaleMode(@NonNull ScaleMode mode) {
        if (mScaleMode != mode) {
            mScaleMode = mode;
            if (mode == ScaleMode.FILL) {
                resetTransform();
            } else {
                invalidate();
            }
        }
    }

    public ScaleMode getScaleMode() {
        return mScaleMode;
    }

    public void setFitBackground(@NonNull FitBackground background) {
        if (mFitBackground != background) {
            mFitBackground = background;
            invalidate();
        }
    }

    public FitBackground getFitBackground() {
        return mFitBackground;
    }

    public void setOverlayMode(@NonNull OverlayMode overlayMode) {
        if (mOverlayMode != overlayMode) {
            mOverlayMode = overlayMode;
            invalidate();
        }
    }

    public OverlayMode getOverlayMode() {
        return mOverlayMode;
    }

    public void setDimmingPercent(int percent) {
        int clamped = BitmapUtil.clampInt(percent, ImageEffects.MIN_DIMMING, ImageEffects.MAX_DIMMING);
        if (mDimmingPercent != clamped) {
            mDimmingPercent = clamped;
            invalidate();
        }
    }

    public void setBlurRadius(int radius) {
        int clamped = BitmapUtil.clampInt(radius, ImageEffects.MIN_BLUR, ImageEffects.MAX_BLUR);
        if (mBlurRadius != clamped) {
            mBlurRadius = clamped;
            if (clamped == 0) {
                mBlurGeneration.incrementAndGet();
                if (mPendingBlurTask != null) {
                    MAIN_HANDLER.removeCallbacks(mPendingBlurTask);
                    mPendingBlurTask = null;
                }
                clearBlurredPreviewBitmap();
                invalidate();
            } else {
                scheduleBlurredPreviewBuild();
            }
        }
    }

    public void setContrastPercent(int percent) {
        int clamped = BitmapUtil.clampInt(percent, ImageEffects.MIN_CONTRAST, ImageEffects.MAX_CONTRAST);
        if (mContrastPercent != clamped) {
            mContrastPercent = clamped;
            updateColorFilter();
            invalidate();
        }
    }

    public void setVignettePercent(int percent) {
        int clamped = BitmapUtil.clampInt(percent, ImageEffects.MIN_VIGNETTE, ImageEffects.MAX_VIGNETTE);
        if (mVignettePercent != clamped) {
            mVignettePercent = clamped;
            rebuildVignetteShader();
            invalidate();
        }
    }

    public void setGrayscale(boolean grayscale) {
        if (mGrayscale != grayscale) {
            mGrayscale = grayscale;
            updateColorFilter();
            invalidate();
        }
    }

    public ImageEffects getImageEffects() {
        return new ImageEffects(
                mScaleMode,
                mFitBackground,
                mDimmingPercent,
                mBlurRadius,
                mContrastPercent,
                mVignettePercent,
                mGrayscale
        );
    }

    public void resetEffectsAndTransform() {
        mScaleMode = ScaleMode.FILL;
        mFitBackground = FitBackground.BLUR;
        mDimmingPercent = 0;
        mBlurRadius = 0;
        mContrastPercent = ImageEffects.DEFAULT_CONTRAST;
        mVignettePercent = 0;
        mGrayscale = false;

        mBlurGeneration.incrementAndGet();
        if (mPendingBlurTask != null) {
            MAIN_HANDLER.removeCallbacks(mPendingBlurTask);
            mPendingBlurTask = null;
        }
        clearBlurredPreviewBitmap();
        updateColorFilter();
        rebuildVignetteShader();
        resetTransform();
    }

    public void resetTransform() {
        if (mBitmap == null || mCropFrame.isEmpty()) {
            invalidate();
            return;
        }
        float bw = mBitmap.getWidth();
        float bh = mBitmap.getHeight();
        if (bw <= 0 || bh <= 0) return;

        mMinScale = Math.max(mCropFrame.width() / bw, mCropFrame.height() / bh);
        mMaxScale = mMinScale * MAX_ZOOM_MULTIPLIER;

        float dx = mCropFrame.centerX() - (bw * mMinScale) / 2f;
        float dy = mCropFrame.centerY() - (bh * mMinScale) / 2f;

        mMatrix.reset();
        mMatrix.postScale(mMinScale, mMinScale);
        mMatrix.postTranslate(dx, dy);
        clampTranslation();
        invalidate();
    }

    public void releasePreviewBitmaps() {
        mBlurGeneration.incrementAndGet();
        mFitBgGeneration.incrementAndGet();
        if (mPendingBlurTask != null) {
            MAIN_HANDLER.removeCallbacks(mPendingBlurTask);
            mPendingBlurTask = null;
        }
        clearBlurredPreviewBitmap();
        clearFitBlurredBgBitmap();
        mBitmap = null;
    }

    /**
     * Returns the crop frame mapped back into normalized [0..1] image coordinates.
     */
    public RectF getNormalizedCropRect() {
        if (mScaleMode != ScaleMode.FILL || mBitmap == null || mCropFrame.isEmpty() || !mMatrix.invert(mInverseMatrix)) {
            return new RectF(0f, 0f, 1f, 1f);
        }
        RectF mapped = new RectF(mCropFrame);
        mInverseMatrix.mapRect(mapped);

        float bw = mBitmap.getWidth();
        float bh = mBitmap.getHeight();
        float left = Math.max(0f, Math.min(1f, mapped.left / bw));
        float top = Math.max(0f, Math.min(1f, mapped.top / bh));
        float right = Math.max(left, Math.min(1f, mapped.right / bw));
        float bottom = Math.max(top, Math.min(1f, mapped.bottom / bh));
        return new RectF(left, top, right, bottom);
    }

    private void updateColorFilter() {
        if (mGrayscale || mContrastPercent != ImageEffects.DEFAULT_CONTRAST) {
            ColorMatrix cm = new ColorMatrix(BitmapUtil.buildColorMatrixValues(mContrastPercent, mGrayscale));
            mBitmapPaint.setColorFilter(new ColorMatrixColorFilter(cm));
        } else {
            mBitmapPaint.setColorFilter(null);
        }
    }

    private void rebuildVignetteShader() {
        if (mVignettePercent <= 0 || mCropFrame.isEmpty()) {
            mVignettePaint.setShader(null);
            return;
        }
        float cx = mCropFrame.centerX();
        float cy = mCropFrame.centerY();
        float radius = (float) Math.hypot(mCropFrame.width() / 2f, mCropFrame.height() / 2f);
        int edgeAlpha = Math.round(mVignettePercent * 2.15f);
        mVignettePaint.setShader(new RadialGradient(
                cx, cy, Math.max(1f, radius),
                new int[]{Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(edgeAlpha, 0, 0, 0)},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP
        ));
    }

    private void scheduleBlurredPreviewBuild() {
        if (mBitmap == null || mBitmap.isRecycled() || mBlurRadius <= 0) return;
        final int generation = mBlurGeneration.incrementAndGet();
        final int radius = mBlurRadius;
        final Bitmap sourceSnapshot = mBitmap;

        if (mPendingBlurTask != null) {
            MAIN_HANDLER.removeCallbacks(mPendingBlurTask);
        }
        mPendingBlurTask = () -> PREVIEW_BLUR_EXECUTOR.execute(() -> {
            if (mBlurGeneration.get() != generation || sourceSnapshot == null || sourceSnapshot.isRecycled()) {
                return;
            }
            Bitmap result = buildDownsampledBlur(sourceSnapshot, PREVIEW_BLUR_MAX_SIDE, radius);
            MAIN_HANDLER.post(() -> {
                if (mBlurGeneration.get() != generation || mBitmap != sourceSnapshot || mBlurRadius <= 0) {
                    if (result != null && !result.isRecycled()) {
                        result.recycle();
                    }
                    return;
                }
                clearBlurredPreviewBitmap();
                mBlurredPreviewBitmap = result;
                invalidate();
            });
        });
        MAIN_HANDLER.postDelayed(mPendingBlurTask, 40L);
    }

    private void scheduleFitBgBlurBuild() {
        if (mBitmap == null || mBitmap.isRecycled()) return;
        final int generation = mFitBgGeneration.incrementAndGet();
        final Bitmap sourceSnapshot = mBitmap;

        PREVIEW_BLUR_EXECUTOR.execute(() -> {
            if (mFitBgGeneration.get() != generation || sourceSnapshot == null || sourceSnapshot.isRecycled()) {
                return;
            }
            Bitmap result = buildDownsampledBlur(sourceSnapshot, FIT_BG_BLUR_MAX_SIDE, 20);
            MAIN_HANDLER.post(() -> {
                if (mFitBgGeneration.get() != generation || mBitmap != sourceSnapshot) {
                    if (result != null && !result.isRecycled()) {
                        result.recycle();
                    }
                    return;
                }
                clearFitBlurredBgBitmap();
                mFitBlurredBgBitmap = result;
                if (mScaleMode == ScaleMode.FIT && mFitBackground == FitBackground.BLUR) {
                    invalidate();
                }
            });
        });
    }

    @Nullable
    private static Bitmap buildDownsampledBlur(Bitmap source, int maxSide, int radius) {
        try {
            int srcW = source.getWidth();
            int srcH = source.getHeight();
            if (srcW <= 1 || srcH <= 1) return null;
            int[] down = BitmapUtil.computeDownsampledDimensions(srcW, srcH, maxSide, maxSide);
            Bitmap scaled = Bitmap.createScaledBitmap(source, down[0], down[1], true);
            Bitmap blurred = BitmapUtil.stackBlur(scaled, radius);
            if (scaled != source && scaled != blurred && !scaled.isRecycled()) {
                scaled.recycle();
            }
            return blurred;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private void clearBlurredPreviewBitmap() {
        if (mBlurredPreviewBitmap != null && !mBlurredPreviewBitmap.isRecycled()) {
            mBlurredPreviewBitmap.recycle();
        }
        mBlurredPreviewBitmap = null;
    }

    private void clearFitBlurredBgBitmap() {
        if (mFitBlurredBgBitmap != null && !mFitBlurredBgBitmap.isRecycled()) {
            mFitBlurredBgBitmap.recycle();
        }
        mFitBlurredBgBitmap = null;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        computeCropFrame(w, h);
        rebuildVignetteShader();
        if (mBitmap != null) {
            resetTransform();
        }
    }

    private void computeCropFrame(int viewW, int viewH) {
        if (viewW <= 0 || viewH <= 0) return;
        float pad = Math.min(viewW, viewH) * 0.05f;
        float availW = Math.max(1f, viewW - pad * 2f);
        float availH = Math.max(1f, viewH - pad * 2f);

        float frameW;
        float frameH;
        if (availW / availH > mTargetAspect) {
            frameH = availH;
            frameW = frameH * mTargetAspect;
        } else {
            frameW = availW;
            frameH = frameW / mTargetAspect;
        }

        float left = (viewW - frameW) / 2f;
        float top = (viewH - frameH) / 2f;
        mCropFrame.set(left, top, left + frameW, top + frameH);
    }

    private float getCurrentScale() {
        mMatrix.getValues(mMatrixValues);
        return mMatrixValues[Matrix.MSCALE_X];
    }

    private void clampTranslation() {
        if (mBitmap == null || mCropFrame.isEmpty()) return;
        mImageBounds.set(0f, 0f, mBitmap.getWidth(), mBitmap.getHeight());
        mMatrix.mapRect(mImageBounds);

        float dx = 0f;
        float dy = 0f;

        if (mImageBounds.left > mCropFrame.left) {
            dx = mCropFrame.left - mImageBounds.left;
        } else if (mImageBounds.right < mCropFrame.right) {
            dx = mCropFrame.right - mImageBounds.right;
        }

        if (mImageBounds.top > mCropFrame.top) {
            dy = mCropFrame.top - mImageBounds.top;
        } else if (mImageBounds.bottom < mCropFrame.bottom) {
            dy = mCropFrame.bottom - mImageBounds.bottom;
        }

        if (dx != 0f || dy != 0f) {
            mMatrix.postTranslate(dx, dy);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (mScaleMode != ScaleMode.FILL) {
            return super.onTouchEvent(event);
        }
        boolean handled = mScaleDetector.onTouchEvent(event);
        handled = mGestureDetector.onTouchEvent(event) || handled;
        return handled || super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Color.BLACK);

        Bitmap activeBitmap = (mBlurRadius > 0 && mBlurredPreviewBitmap != null && !mBlurredPreviewBitmap.isRecycled())
                ? mBlurredPreviewBitmap
                : mBitmap;

        if (activeBitmap != null && !activeBitmap.isRecycled() && mBitmap != null && !mBitmap.isRecycled()) {
            if (mScaleMode == ScaleMode.FILL) {
                if (activeBitmap == mBitmap) {
                    canvas.drawBitmap(activeBitmap, mMatrix, mBitmapPaint);
                } else {
                    float scaleX = (float) mBitmap.getWidth() / (float) Math.max(1, activeBitmap.getWidth());
                    float scaleY = (float) mBitmap.getHeight() / (float) Math.max(1, activeBitmap.getHeight());
                    mDrawMatrix.set(mMatrix);
                    mDrawMatrix.preScale(scaleX, scaleY);
                    canvas.drawBitmap(activeBitmap, mDrawMatrix, mBitmapPaint);
                }
            } else if (!mCropFrame.isEmpty()) {
                canvas.save();
                canvas.clipRect(mCropFrame);
                if (mScaleMode == ScaleMode.FIT) {
                    drawFitBackground(canvas);
                    int[] fitBounds = BitmapUtil.computeFitDestinationBounds(
                            mBitmap.getWidth(), mBitmap.getHeight(),
                            Math.round(mCropFrame.width()), Math.round(mCropFrame.height()));
                    mFitDestRect.set(
                            mCropFrame.left + fitBounds[0],
                            mCropFrame.top + fitBounds[1],
                            mCropFrame.left + fitBounds[2],
                            mCropFrame.top + fitBounds[3]);
                    canvas.drawBitmap(activeBitmap, null, mFitDestRect, mBitmapPaint);
                } else {
                    // STRETCH
                    canvas.drawBitmap(activeBitmap, null, mCropFrame, mBitmapPaint);
                }
                canvas.restore();
            }
        }

        if (!mCropFrame.isEmpty()) {
            // Apply live dimming & vignette inside the wallpaper frame
            if (mDimmingPercent > 0) {
                mDimPaint.setColor(Color.argb(BitmapUtil.computeDimmingAlpha(mDimmingPercent), 0, 0, 0));
                canvas.drawRect(mCropFrame, mDimPaint);
            }
            if (mVignettePercent > 0 && mVignettePaint.getShader() != null) {
                canvas.drawRect(mCropFrame, mVignettePaint);
            }

            // Darken outside the wallpaper frame
            canvas.drawRect(0, 0, getWidth(), mCropFrame.top, mScrimPaint);
            canvas.drawRect(0, mCropFrame.bottom, getWidth(), getHeight(), mScrimPaint);
            canvas.drawRect(0, mCropFrame.top, mCropFrame.left, mCropFrame.bottom, mScrimPaint);
            canvas.drawRect(mCropFrame.right, mCropFrame.top, getWidth(), mCropFrame.bottom, mScrimPaint);

            // Overlay guides
            if (mOverlayMode == OverlayMode.LOCK_CLOCK) {
                drawLockClockOverlay(canvas);
            } else if (mOverlayMode == OverlayMode.HOME_GRID) {
                drawHomeGridOverlay(canvas);
            } else if (mScaleMode == ScaleMode.FILL) {
                drawRuleOfThirds(canvas);
            }

            // Outer border
            canvas.drawRect(mCropFrame, mBorderPaint);
        }
    }

    private void drawFitBackground(@NonNull Canvas canvas) {
        if (mFitBackground == FitBackground.WHITE) {
            mDimPaint.setColor(Color.WHITE);
            canvas.drawRect(mCropFrame, mDimPaint);
        } else if (mFitBackground == FitBackground.BLACK) {
            mDimPaint.setColor(Color.BLACK);
            canvas.drawRect(mCropFrame, mDimPaint);
        } else if (mFitBlurredBgBitmap != null && !mFitBlurredBgBitmap.isRecycled()) {
            // Center-crop blurred background into mCropFrame
            float bw = mFitBlurredBgBitmap.getWidth();
            float bh = mFitBlurredBgBitmap.getHeight();
            float scale = Math.max(mCropFrame.width() / Math.max(1f, bw), mCropFrame.height() / Math.max(1f, bh));
            float dx = mCropFrame.centerX() - (bw * scale) / 2f;
            float dy = mCropFrame.centerY() - (bh * scale) / 2f;
            mDrawMatrix.reset();
            mDrawMatrix.postScale(scale, scale);
            mDrawMatrix.postTranslate(dx, dy);
            canvas.drawBitmap(mFitBlurredBgBitmap, mDrawMatrix, mBitmapPaint);
        } else {
            mDimPaint.setColor(Color.BLACK);
            canvas.drawRect(mCropFrame, mDimPaint);
        }
    }

    private void drawRuleOfThirds(@NonNull Canvas canvas) {
        float thirdW = mCropFrame.width() / 3f;
        float thirdH = mCropFrame.height() / 3f;
        canvas.drawLine(mCropFrame.left + thirdW, mCropFrame.top, mCropFrame.left + thirdW, mCropFrame.bottom, mGridPaint);
        canvas.drawLine(mCropFrame.left + thirdW * 2f, mCropFrame.top, mCropFrame.left + thirdW * 2f, mCropFrame.bottom, mGridPaint);
        canvas.drawLine(mCropFrame.left, mCropFrame.top + thirdH, mCropFrame.right, mCropFrame.top + thirdH, mGridPaint);
        canvas.drawLine(mCropFrame.left, mCropFrame.top + thirdH * 2f, mCropFrame.right, mCropFrame.top + thirdH * 2f, mGridPaint);
    }

    private void drawLockClockOverlay(@NonNull Canvas canvas) {
        float w = mCropFrame.width();
        float h = mCropFrame.height();
        float cx = mCropFrame.centerX();

        // One UI lock clock position (~20% from top)
        mOverlayTextPaint.setTextSize(w * 0.24f);
        float clockBaseline = mCropFrame.top + h * 0.24f;
        canvas.drawText("12:45", cx, clockBaseline, mOverlayTextPaint);

        // Date pill bar below clock
        float dateW = w * 0.42f;
        float dateH = h * 0.018f;
        float dateTop = clockBaseline + h * 0.028f;
        mOverlayRect.set(cx - dateW / 2f, dateTop, cx + dateW / 2f, dateTop + dateH);
        canvas.drawRoundRect(mOverlayRect, dateH / 2f, dateH / 2f, mOverlayFillPaint);
        canvas.drawRoundRect(mOverlayRect, dateH / 2f, dateH / 2f, mOverlayStrokePaint);

        // Notification icon pills
        float pillR = w * 0.032f;
        float pillY = dateTop + dateH + h * 0.04f;
        for (int i = -1; i <= 1; i++) {
            float px = cx + i * (pillR * 2.8f);
            canvas.drawCircle(px, pillY, pillR, mOverlayFillPaint);
            canvas.drawCircle(px, pillY, pillR, mOverlayStrokePaint);
        }

        // Bottom corner shortcuts (phone / camera)
        float cornerR = w * 0.055f;
        float cornerY = mCropFrame.bottom - h * 0.07f;
        float leftX = mCropFrame.left + w * 0.14f;
        float rightX = mCropFrame.right - w * 0.14f;
        canvas.drawCircle(leftX, cornerY, cornerR, mOverlayFillPaint);
        canvas.drawCircle(leftX, cornerY, cornerR, mOverlayStrokePaint);
        canvas.drawCircle(rightX, cornerY, cornerR, mOverlayFillPaint);
        canvas.drawCircle(rightX, cornerY, cornerR, mOverlayStrokePaint);
    }

    private void drawHomeGridOverlay(@NonNull Canvas canvas) {
        float w = mCropFrame.width();
        float h = mCropFrame.height();
        float padX = w * 0.08f;
        float cellW = (w - padX * 2f) / 4f;
        float iconSize = cellW * 0.62f;
        float radius = iconSize * 0.28f;

        // Top widget placeholder (rows 1–2)
        float widgetTop = mCropFrame.top + h * 0.09f;
        float widgetBottom = widgetTop + h * 0.16f;
        mOverlayRect.set(mCropFrame.left + padX, widgetTop, mCropFrame.right - padX, widgetBottom);
        canvas.drawRoundRect(mOverlayRect, radius, radius, mOverlayFillPaint);
        canvas.drawRoundRect(mOverlayRect, radius, radius, mOverlayStrokePaint);

        // 4x3 app icon grid
        float gridStartY = widgetBottom + h * 0.06f;
        float rowStep = h * 0.125f;
        for (int row = 0; row < 3; row++) {
            float cy = gridStartY + row * rowStep + iconSize / 2f;
            for (int col = 0; col < 4; col++) {
                float cx = mCropFrame.left + padX + col * cellW + cellW / 2f;
                mOverlayRect.set(cx - iconSize / 2f, cy - iconSize / 2f, cx + iconSize / 2f, cy + iconSize / 2f);
                canvas.drawRoundRect(mOverlayRect, radius, radius, mOverlayFillPaint);
                canvas.drawRoundRect(mOverlayRect, radius, radius, mOverlayStrokePaint);
            }
        }

        // Bottom dock (4 icons)
        float dockCy = mCropFrame.bottom - h * 0.09f;
        for (int col = 0; col < 4; col++) {
            float cx = mCropFrame.left + padX + col * cellW + cellW / 2f;
            mOverlayRect.set(cx - iconSize / 2f, dockCy - iconSize / 2f, cx + iconSize / 2f, dockCy + iconSize / 2f);
            canvas.drawRoundRect(mOverlayRect, radius, radius, mOverlayFillPaint);
            canvas.drawRoundRect(mOverlayRect, radius, radius, mOverlayStrokePaint);
        }
    }
}
