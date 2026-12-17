package de.dlyt.yanndroid.dualwallpaper.ui.view;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Custom touch-enabled crop view supporting pinch-to-zoom, pan, double-tap reset,
 * and clamped viewport bounds matching the device's exact wallpaper aspect ratio.
 */
public class CropImageView extends View {

    private static final float MAX_ZOOM_MULTIPLIER = 4.0f;

    private final Matrix mMatrix = new Matrix();
    private final Matrix mInverseMatrix = new Matrix();
    private final float[] mMatrixValues = new float[9];
    private final RectF mCropFrame = new RectF();
    private final RectF mImageBounds = new RectF();

    private final Paint mBitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mScrimPaint = new Paint();
    private final Paint mBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final ScaleGestureDetector mScaleDetector;
    private final GestureDetector mGestureDetector;

    private Bitmap mBitmap;
    private float mTargetAspect = 9f / 19.5f;
    private float mMinScale = 1f;
    private float mMaxScale = 4f;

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

        mScaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(@NonNull ScaleGestureDetector detector) {
                if (mBitmap == null) return false;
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
                if (mBitmap == null) return false;
                mMatrix.postTranslate(-distanceX, -distanceY);
                clampTranslation();
                invalidate();
                return true;
            }

            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                resetTransform();
                return true;
            }
        });
    }

    public void setTargetAspectRatio(float aspectRatio) {
        if (aspectRatio > 0.1f && aspectRatio < 10f) {
            mTargetAspect = aspectRatio;
            computeCropFrame(getWidth(), getHeight());
            resetTransform();
        }
    }

    public void setBitmap(@Nullable Bitmap bitmap) {
        mBitmap = bitmap;
        if (bitmap != null && getWidth() > 0 && getHeight() > 0) {
            computeCropFrame(getWidth(), getHeight());
            resetTransform();
        } else {
            invalidate();
        }
    }

    public void resetTransform() {
        if (mBitmap == null || mCropFrame.isEmpty()) return;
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

    /**
     * Returns the crop frame mapped back into normalized [0..1] image coordinates.
     */
    public RectF getNormalizedCropRect() {
        if (mBitmap == null || mCropFrame.isEmpty() || !mMatrix.invert(mInverseMatrix)) {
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

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        computeCropFrame(w, h);
        if (mBitmap != null) {
            resetTransform();
        }
    }

    private void computeCropFrame(int viewW, int viewH) {
        if (viewW <= 0 || viewH <= 0) return;
        float pad = Math.min(viewW, viewH) * 0.06f;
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
        boolean handled = mScaleDetector.onTouchEvent(event);
        handled = mGestureDetector.onTouchEvent(event) || handled;
        return handled || super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Color.BLACK);

        if (mBitmap != null && !mBitmap.isRecycled()) {
            canvas.drawBitmap(mBitmap, mMatrix, mBitmapPaint);
        }

        if (!mCropFrame.isEmpty()) {
            // Darken outside the wallpaper frame
            canvas.drawRect(0, 0, getWidth(), mCropFrame.top, mScrimPaint);
            canvas.drawRect(0, mCropFrame.bottom, getWidth(), getHeight(), mScrimPaint);
            canvas.drawRect(0, mCropFrame.top, mCropFrame.left, mCropFrame.bottom, mScrimPaint);
            canvas.drawRect(mCropFrame.right, mCropFrame.top, getWidth(), mCropFrame.bottom, mScrimPaint);

            // Rule-of-thirds framing guide
            float thirdW = mCropFrame.width() / 3f;
            float thirdH = mCropFrame.height() / 3f;
            canvas.drawLine(mCropFrame.left + thirdW, mCropFrame.top, mCropFrame.left + thirdW, mCropFrame.bottom, mGridPaint);
            canvas.drawLine(mCropFrame.left + thirdW * 2f, mCropFrame.top, mCropFrame.left + thirdW * 2f, mCropFrame.bottom, mGridPaint);
            canvas.drawLine(mCropFrame.left, mCropFrame.top + thirdH, mCropFrame.right, mCropFrame.top + thirdH, mGridPaint);
            canvas.drawLine(mCropFrame.left, mCropFrame.top + thirdH * 2f, mCropFrame.right, mCropFrame.top + thirdH * 2f, mGridPaint);

            // Outer border
            canvas.drawRect(mCropFrame, mBorderPaint);
        }
    }
}
