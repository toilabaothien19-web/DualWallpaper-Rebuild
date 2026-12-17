package de.dlyt.yanndroid.dualwallpaper.ui.activity;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.ui.view.CropImageView;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.DeviceUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.UiUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil.WallpaperType;
import dev.oneuiproject.oneui.layout.ToolbarLayout;

/**
 * Lightweight, zero-dependency, One UI-styled pinch-zoom & pan wallpaper framing activity.
 * Resolves Upstream Issue #8 (image cropping) and #28 (scrollable wallpaper overhang)
 * without introducing AndroidX/SESL dependency conflicts.
 */
public class CropWallpaperActivity extends AppCompatActivity {

    public static final String EXTRA_IMAGE_URI = "extra_image_uri";
    public static final String EXTRA_WALLPAPER_TYPE = "extra_wallpaper_type";
    public static final String RESULT_CROP_LEFT = "result_crop_left";
    public static final String RESULT_CROP_TOP = "result_crop_top";
    public static final String RESULT_CROP_RIGHT = "result_crop_right";
    public static final String RESULT_CROP_BOTTOM = "result_crop_bottom";

    private static final ExecutorService LOAD_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private CropImageView mCropView;
    private ProgressBar mProgressBar;
    private View mDoneButton;
    private View mResetButton;
    private Uri mImageUri;
    private int mWallpaperTypeIndex = -1;
    private Bitmap mPreviewBitmap;

    public static Intent createIntent(Context context, Uri imageUri, WallpaperType type) {
        Intent intent = new Intent(context, CropWallpaperActivity.class);
        intent.putExtra(EXTRA_IMAGE_URI, imageUri);
        intent.putExtra(EXTRA_WALLPAPER_TYPE, type.index);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return intent;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_crop_wallpaper);

        mImageUri = de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil.getUriExtra(getIntent(), EXTRA_IMAGE_URI);
        mWallpaperTypeIndex = getIntent().getIntExtra(EXTRA_WALLPAPER_TYPE, -1);

        if (mImageUri == null || mWallpaperTypeIndex < 0 || mWallpaperTypeIndex >= WallpaperType.values().length) {
            setResult(RESULT_CANCELED);
            finish();
            return;
        }

        ToolbarLayout toolbarLayout = findViewById(R.id.crop_toolbar_layout);
        UiUtil.applyEdgeToEdgeInsets(this, toolbarLayout);
        toolbarLayout.setNavigationButtonAsBack();
        toolbarLayout.setNavigationButtonOnClickListener(v -> {
            setResult(RESULT_CANCELED);
            finish();
        });

        mCropView = findViewById(R.id.crop_image_view);
        mProgressBar = findViewById(R.id.crop_progress);
        mDoneButton = findViewById(R.id.crop_btn_done);
        mResetButton = findViewById(R.id.crop_btn_reset);
        View cancelButton = findViewById(R.id.crop_btn_cancel);

        Point screenSize = DeviceUtil.getPortraitDisplaySize(this);
        mCropView.setTargetAspectRatio((float) screenSize.x / (float) screenSize.y);

        cancelButton.setOnClickListener(v -> {
            setResult(RESULT_CANCELED);
            finish();
        });

        mResetButton.setOnClickListener(v -> mCropView.resetTransform());

        mDoneButton.setEnabled(false);
        mResetButton.setEnabled(false);
        mDoneButton.setOnClickListener(v -> {
            RectF normalizedCrop = mCropView.getNormalizedCropRect();
            Intent result = new Intent();
            result.putExtra(EXTRA_IMAGE_URI, mImageUri);
            result.putExtra(EXTRA_WALLPAPER_TYPE, mWallpaperTypeIndex);
            result.putExtra(RESULT_CROP_LEFT, normalizedCrop.left);
            result.putExtra(RESULT_CROP_TOP, normalizedCrop.top);
            result.putExtra(RESULT_CROP_RIGHT, normalizedCrop.right);
            result.putExtra(RESULT_CROP_BOTTOM, normalizedCrop.bottom);
            setResult(RESULT_OK, result);
            finish();
        });

        loadPreviewImage(screenSize);
    }

    private void loadPreviewImage(Point screenSize) {
        mProgressBar.setVisibility(View.VISIBLE);
        final int maxDim = Math.max(screenSize.x, screenSize.y);
        LOAD_EXECUTOR.execute(() -> {
            try {
                Bitmap bitmap = BitmapUtil.decodeSampledOrientedFromUri(
                        getApplicationContext(), mImageUri, maxDim, maxDim);
                MAIN_HANDLER.post(() -> {
                    if (isFinishing() || isDestroyed()) {
                        if (bitmap != null && !bitmap.isRecycled()) {
                            bitmap.recycle();
                        }
                        return;
                    }
                    mPreviewBitmap = bitmap;
                    mProgressBar.setVisibility(View.GONE);
                    mCropView.setBitmap(bitmap);
                    mDoneButton.setEnabled(true);
                    mResetButton.setEnabled(true);
                });
            } catch (Exception e) {
                MAIN_HANDLER.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    mProgressBar.setVisibility(View.GONE);
                    int msgRes = (e instanceof BitmapUtil.UnsupportedImageFormatException)
                            ? R.string.error_unsupported_image_format
                            : R.string.error_saving_wallpaper;
                    Toast.makeText(this, msgRes, Toast.LENGTH_SHORT).show();
                    setResult(RESULT_CANCELED);
                    finish();
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (mCropView != null) {
            mCropView.setBitmap(null);
        }
        if (mPreviewBitmap != null && !mPreviewBitmap.isRecycled()) {
            mPreviewBitmap.recycle();
            mPreviewBitmap = null;
        }
        super.onDestroy();
    }
}
