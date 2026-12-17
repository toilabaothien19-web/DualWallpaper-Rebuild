package de.dlyt.yanndroid.dualwallpaper.ui.activity;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.ui.view.CropImageView;
import de.dlyt.yanndroid.dualwallpaper.ui.view.CropImageView.OverlayMode;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil.EffectPreset;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil.FitBackground;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil.ImageEffects;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil.ScaleMode;
import de.dlyt.yanndroid.dualwallpaper.utils.DeviceUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.DeviceUtil.DisplayProfile;
import de.dlyt.yanndroid.dualwallpaper.utils.UiUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil.WallpaperType;
import dev.oneuiproject.oneui.layout.ToolbarLayout;

/**
 * Lightweight, zero-dependency, One UI-styled wallpaper framing & pre-render effects editor.
 * Supports ScaleMode (FILL / FIT / STRETCH), Lock/Home layout guides, optional foldable Cover/Main
 * display profiles, 1-tap presets, and real-time preview of Dimming, pure-Java StackBlur, Contrast,
 * Vignette, and Grayscale — rendered on a background thread at save time so triggers do zero filter work.
 */
public class CropWallpaperActivity extends AppCompatActivity {

    public static final String EXTRA_IMAGE_URI = "extra_image_uri";
    public static final String EXTRA_SOURCE_FILE_PATH = "extra_source_file_path";
    public static final String EXTRA_WALLPAPER_TYPE = "extra_wallpaper_type";
    public static final String EXTRA_OPEN_EFFECTS = "extra_open_effects";

    public static final String RESULT_CROP_LEFT = "result_crop_left";
    public static final String RESULT_CROP_TOP = "result_crop_top";
    public static final String RESULT_CROP_RIGHT = "result_crop_right";
    public static final String RESULT_CROP_BOTTOM = "result_crop_bottom";

    public static final String RESULT_SCALE_MODE = "result_scale_mode";
    public static final String RESULT_FIT_BG = "result_fit_bg";
    public static final String RESULT_DIMMING = "result_dimming";
    public static final String RESULT_BLUR = "result_blur";
    public static final String RESULT_CONTRAST = "result_contrast";
    public static final String RESULT_VIGNETTE = "result_vignette";
    public static final String RESULT_GRAYSCALE = "result_grayscale";
    public static final String RESULT_COVER_DISPLAY = "result_cover_display";

    private static final ExecutorService LOAD_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private CropImageView mCropView;
    private ProgressBar mProgressBar;
    private View mDoneButton;
    private View mResetButton;
    private Button mBtnFill;
    private Button mBtnFit;
    private Button mBtnStretch;
    private Button mBtnFitBg;
    private Button mBtnFoldableDisplay;
    private Button mBtnOverlay;
    private Button mBtnEffects;
    private Button mBtnPresetOriginal;
    private Button mBtnPresetGentleDim;
    private Button mBtnPresetDeepNight;
    private Button mBtnPresetLockBlur;
    private View mEffectsPanel;

    private SeekBar mSeekDimming;
    private SeekBar mSeekBlur;
    private SeekBar mSeekContrast;
    private SeekBar mSeekVignette;
    private CheckBox mCheckGrayscale;
    private TextView mValueDimming;
    private TextView mValueBlur;
    private TextView mValueContrast;
    private TextView mValueVignette;

    private Uri mImageUri;
    private String mSourceFilePath;
    private int mWallpaperTypeIndex = -1;
    private WallpaperType mWallpaperType;
    private Bitmap mPreviewBitmap;
    private boolean mEffectsExpanded = false;
    private boolean mFoldableSeparateEnabled = false;
    private boolean mEditingCoverDisplay = false;
    private int mAccentColor;
    private int mAccentPillBgColor;
    private int mUnselectedPillBgColor;
    private int mDefaultButtonColor;

    public static Intent createIntent(Context context, Uri imageUri, WallpaperType type) {
        Intent intent = new Intent(context, CropWallpaperActivity.class);
        intent.putExtra(EXTRA_IMAGE_URI, imageUri);
        intent.putExtra(EXTRA_WALLPAPER_TYPE, type.index);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return intent;
    }

    public static Intent createFromFileIntent(Context context, String sourceFilePath,
                                              WallpaperType type, boolean openEffects) {
        Intent intent = new Intent(context, CropWallpaperActivity.class);
        intent.putExtra(EXTRA_SOURCE_FILE_PATH, sourceFilePath);
        intent.putExtra(EXTRA_WALLPAPER_TYPE, type.index);
        intent.putExtra(EXTRA_OPEN_EFFECTS, openEffects);
        return intent;
    }

    public static ImageEffects extractEffectsFromResult(@Nullable Intent data) {
        if (data == null) return ImageEffects.identity();
        ScaleMode mode = parseScaleMode(data.getStringExtra(RESULT_SCALE_MODE));
        FitBackground fitBg = parseFitBackground(data.getStringExtra(RESULT_FIT_BG));
        int dimming = data.getIntExtra(RESULT_DIMMING, 0);
        int blur = data.getIntExtra(RESULT_BLUR, 0);
        int contrast = data.getIntExtra(RESULT_CONTRAST, ImageEffects.DEFAULT_CONTRAST);
        int vignette = data.getIntExtra(RESULT_VIGNETTE, 0);
        boolean grayscale = data.getBooleanExtra(RESULT_GRAYSCALE, false);
        return new ImageEffects(mode, fitBg, dimming, blur, contrast, vignette, grayscale);
    }

    private static ScaleMode parseScaleMode(@Nullable String name) {
        if (name == null) return ScaleMode.FILL;
        try {
            return ScaleMode.valueOf(name);
        } catch (IllegalArgumentException e) {
            return ScaleMode.FILL;
        }
    }

    private static FitBackground parseFitBackground(@Nullable String name) {
        if (name == null) return FitBackground.BLUR;
        try {
            return FitBackground.valueOf(name);
        } catch (IllegalArgumentException e) {
            return FitBackground.BLUR;
        }
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_crop_wallpaper);

        mImageUri = WallpaperUtil.getUriExtra(getIntent(), EXTRA_IMAGE_URI);
        mSourceFilePath = getIntent().getStringExtra(EXTRA_SOURCE_FILE_PATH);
        mWallpaperTypeIndex = getIntent().getIntExtra(EXTRA_WALLPAPER_TYPE, -1);

        boolean hasSource = mImageUri != null || (mSourceFilePath != null && !mSourceFilePath.isEmpty());
        if (!hasSource || mWallpaperTypeIndex < 0 || mWallpaperTypeIndex >= WallpaperType.values().length) {
            setResult(RESULT_CANCELED);
            finish();
            return;
        }
        mWallpaperType = WallpaperType.values()[mWallpaperTypeIndex];

        ToolbarLayout toolbarLayout = findViewById(R.id.crop_toolbar_layout);
        UiUtil.applyEdgeToEdgeInsets(this, toolbarLayout);
        toolbarLayout.setNavigationButtonAsBack();
        toolbarLayout.setNavigationButtonOnClickListener(v -> {
            setResult(RESULT_CANCELED);
            finish();
        });

        resolveThemeColors();
        bindViews();
        wireControls();

        Preferences prefs = new Preferences(this);
        mFoldableSeparateEnabled = DeviceUtil.isFoldableDevice(this) && prefs.isFoldableSeparateDisplays();
        if (mFoldableSeparateEnabled) {
            Point current = DeviceUtil.getPortraitDisplaySize(this);
            mEditingCoverDisplay = DeviceUtil.isCoverDisplaySurface(current.x, current.y);
            mBtnFoldableDisplay.setVisibility(View.VISIBLE);
        } else {
            mEditingCoverDisplay = false;
            mBtnFoldableDisplay.setVisibility(View.GONE);
        }

        Point screenSize = getActiveTargetDisplaySize();
        mCropView.setTargetAspectRatio((float) screenSize.x / (float) screenSize.y);

        if (getIntent().getBooleanExtra(EXTRA_OPEN_EFFECTS, false)) {
            mEffectsExpanded = true;
            mEffectsPanel.setVisibility(View.VISIBLE);
        }
        updateToolbarHighlights();

        loadPreviewImage(screenSize);
    }

    private Point getActiveTargetDisplaySize() {
        if (!mFoldableSeparateEnabled) {
            return DeviceUtil.getPortraitDisplaySize(this);
        }
        return DeviceUtil.getTargetDisplaySize(this,
                mEditingCoverDisplay ? DisplayProfile.COVER : DisplayProfile.MAIN);
    }

    private void resolveThemeColors() {
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(dev.oneuiproject.oneui.design.R.attr.colorPrimaryDark, tv, true);
        mAccentColor = tv.data;
        mAccentPillBgColor = Color.argb(36,
                Color.red(mAccentColor), Color.green(mAccentColor), Color.blue(mAccentColor));
        mUnselectedPillBgColor = Color.argb(26, 128, 128, 128);

        TypedValue tvText = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.textColorPrimary, tvText, true);
        mDefaultButtonColor = tvText.resourceId != 0 ? getColor(tvText.resourceId) : tvText.data;
    }

    private void bindViews() {
        mCropView = findViewById(R.id.crop_image_view);
        mProgressBar = findViewById(R.id.crop_progress);
        mDoneButton = findViewById(R.id.crop_btn_done);
        mResetButton = findViewById(R.id.crop_btn_reset);

        mBtnFill = findViewById(R.id.crop_btn_scale_fill);
        mBtnFit = findViewById(R.id.crop_btn_scale_fit);
        mBtnStretch = findViewById(R.id.crop_btn_scale_stretch);
        mBtnFitBg = findViewById(R.id.crop_btn_fit_bg);
        mBtnFoldableDisplay = findViewById(R.id.crop_btn_foldable_display);
        mBtnOverlay = findViewById(R.id.crop_btn_overlay);
        mBtnEffects = findViewById(R.id.crop_btn_effects);
        mBtnPresetOriginal = findViewById(R.id.crop_preset_original);
        mBtnPresetGentleDim = findViewById(R.id.crop_preset_gentle_dim);
        mBtnPresetDeepNight = findViewById(R.id.crop_preset_deep_night);
        mBtnPresetLockBlur = findViewById(R.id.crop_preset_lock_blur);
        mEffectsPanel = findViewById(R.id.crop_effects_panel);

        mSeekDimming = findViewById(R.id.crop_seek_dimming);
        mSeekBlur = findViewById(R.id.crop_seek_blur);
        mSeekContrast = findViewById(R.id.crop_seek_contrast);
        mSeekVignette = findViewById(R.id.crop_seek_vignette);
        mCheckGrayscale = findViewById(R.id.crop_check_grayscale);

        mValueDimming = findViewById(R.id.crop_value_dimming);
        mValueBlur = findViewById(R.id.crop_value_blur);
        mValueContrast = findViewById(R.id.crop_value_contrast);
        mValueVignette = findViewById(R.id.crop_value_vignette);

        mBtnOverlay.setText(mWallpaperType.home ? R.string.crop_overlay_home : R.string.crop_overlay_lock);
        updateEffectValueLabels();
    }

    private void applyPreset(EffectPreset preset) {
        if (preset == null) return;
        mSeekDimming.setProgress(preset.dimmingPercent);
        mSeekBlur.setProgress(preset.blurRadius);
        mSeekContrast.setProgress(preset.contrastPercent - ImageEffects.MIN_CONTRAST);
        mSeekVignette.setProgress(preset.vignettePercent);
        mCheckGrayscale.setChecked(preset.grayscale);
        mCropView.setDimmingPercent(preset.dimmingPercent);
        mCropView.setBlurRadius(preset.blurRadius);
        mCropView.setContrastPercent(preset.contrastPercent);
        mCropView.setVignettePercent(preset.vignettePercent);
        mCropView.setGrayscale(preset.grayscale);
        updateEffectValueLabels();
        updateToolbarHighlights();
    }

    private void wireControls() {
        View cancelButton = findViewById(R.id.crop_btn_cancel);
        cancelButton.setOnClickListener(v -> {
            setResult(RESULT_CANCELED);
            finish();
        });

        mBtnFill.setOnClickListener(v -> {
            mCropView.setScaleMode(ScaleMode.FILL);
            updateToolbarHighlights();
        });
        mBtnFit.setOnClickListener(v -> {
            mCropView.setScaleMode(ScaleMode.FIT);
            updateToolbarHighlights();
        });
        mBtnStretch.setOnClickListener(v -> {
            mCropView.setScaleMode(ScaleMode.STRETCH);
            updateToolbarHighlights();
        });

        mBtnFitBg.setOnClickListener(v -> {
            FitBackground current = mCropView.getFitBackground();
            FitBackground next;
            if (current == FitBackground.BLUR) {
                next = FitBackground.BLACK;
            } else if (current == FitBackground.BLACK) {
                next = FitBackground.WHITE;
            } else {
                next = FitBackground.BLUR;
            }
            mCropView.setFitBackground(next);
            updateToolbarHighlights();
        });

        mBtnFoldableDisplay.setOnClickListener(v -> {
            mEditingCoverDisplay = !mEditingCoverDisplay;
            Point targetSize = getActiveTargetDisplaySize();
            mCropView.setTargetAspectRatio((float) targetSize.x / (float) targetSize.y);
            updateToolbarHighlights();
        });

        mBtnOverlay.setOnClickListener(v -> {
            OverlayMode target = mWallpaperType.home ? OverlayMode.HOME_GRID : OverlayMode.LOCK_CLOCK;
            mCropView.setOverlayMode(mCropView.getOverlayMode() == OverlayMode.NONE ? target : OverlayMode.NONE);
            updateToolbarHighlights();
        });

        mBtnEffects.setOnClickListener(v -> {
            mEffectsExpanded = !mEffectsExpanded;
            mEffectsPanel.setVisibility(mEffectsExpanded ? View.VISIBLE : View.GONE);
            updateToolbarHighlights();
        });

        mBtnPresetOriginal.setOnClickListener(v -> applyPreset(EffectPreset.ORIGINAL));
        mBtnPresetGentleDim.setOnClickListener(v -> applyPreset(EffectPreset.GENTLE_DIM));
        mBtnPresetDeepNight.setOnClickListener(v -> applyPreset(EffectPreset.DEEP_NIGHT));
        mBtnPresetLockBlur.setOnClickListener(v -> applyPreset(EffectPreset.LOCK_BLUR));

        mSeekDimming.setOnSeekBarChangeListener(new SimpleSeekBarListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                mCropView.setDimmingPercent(progress);
                updateEffectValueLabels();
                updateToolbarHighlights();
            }
        });

        mSeekBlur.setOnSeekBarChangeListener(new SimpleSeekBarListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                mCropView.setBlurRadius(progress);
                updateEffectValueLabels();
                updateToolbarHighlights();
            }
        });

        mSeekContrast.setOnSeekBarChangeListener(new SimpleSeekBarListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int contrastPercent = ImageEffects.MIN_CONTRAST + progress;
                mCropView.setContrastPercent(contrastPercent);
                updateEffectValueLabels();
                updateToolbarHighlights();
            }
        });

        mSeekVignette.setOnSeekBarChangeListener(new SimpleSeekBarListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                mCropView.setVignettePercent(progress);
                updateEffectValueLabels();
                updateToolbarHighlights();
            }
        });

        mCheckGrayscale.setOnCheckedChangeListener((buttonView, isChecked) -> {
            mCropView.setGrayscale(isChecked);
            updateToolbarHighlights();
        });

        mResetButton.setOnClickListener(v -> {
            mSeekDimming.setProgress(0);
            mSeekBlur.setProgress(0);
            mSeekContrast.setProgress(ImageEffects.DEFAULT_CONTRAST - ImageEffects.MIN_CONTRAST);
            mSeekVignette.setProgress(0);
            mCheckGrayscale.setChecked(false);
            mCropView.resetEffectsAndTransform();
            updateEffectValueLabels();
            updateToolbarHighlights();
        });

        mDoneButton.setEnabled(false);
        mResetButton.setEnabled(false);
        mDoneButton.setOnClickListener(v -> {
            RectF normalizedCrop = mCropView.getNormalizedCropRect();
            ImageEffects effects = mCropView.getImageEffects();

            Intent result = new Intent();
            if (mImageUri != null) {
                result.putExtra(EXTRA_IMAGE_URI, mImageUri);
            }
            if (mSourceFilePath != null) {
                result.putExtra(EXTRA_SOURCE_FILE_PATH, mSourceFilePath);
            }
            result.putExtra(EXTRA_WALLPAPER_TYPE, mWallpaperTypeIndex);
            result.putExtra(RESULT_CROP_LEFT, normalizedCrop.left);
            result.putExtra(RESULT_CROP_TOP, normalizedCrop.top);
            result.putExtra(RESULT_CROP_RIGHT, normalizedCrop.right);
            result.putExtra(RESULT_CROP_BOTTOM, normalizedCrop.bottom);

            result.putExtra(RESULT_SCALE_MODE, effects.scaleMode.name());
            result.putExtra(RESULT_FIT_BG, effects.fitBackground.name());
            result.putExtra(RESULT_DIMMING, effects.dimmingPercent);
            result.putExtra(RESULT_BLUR, effects.blurRadius);
            result.putExtra(RESULT_CONTRAST, effects.contrastPercent);
            result.putExtra(RESULT_VIGNETTE, effects.vignettePercent);
            result.putExtra(RESULT_GRAYSCALE, effects.grayscale);
            result.putExtra(RESULT_COVER_DISPLAY, mFoldableSeparateEnabled && mEditingCoverDisplay);

            setResult(RESULT_OK, result);
            finish();
        });
    }

    private void updateEffectValueLabels() {
        mValueDimming.setText(String.format(Locale.getDefault(), "%d%%", mSeekDimming.getProgress()));
        mValueBlur.setText(String.valueOf(mSeekBlur.getProgress()));
        mValueContrast.setText(String.format(Locale.getDefault(), "%d%%",
                ImageEffects.MIN_CONTRAST + mSeekContrast.getProgress()));
        mValueVignette.setText(String.format(Locale.getDefault(), "%d%%", mSeekVignette.getProgress()));
    }

    private void updateToolbarHighlights() {
        ScaleMode mode = mCropView.getScaleMode();
        styleToggleButton(mBtnFill, mode == ScaleMode.FILL);
        styleToggleButton(mBtnFit, mode == ScaleMode.FIT);
        styleToggleButton(mBtnStretch, mode == ScaleMode.STRETCH);

        mBtnFitBg.setVisibility(mode == ScaleMode.FIT ? View.VISIBLE : View.GONE);
        FitBackground bg = mCropView.getFitBackground();
        if (bg == FitBackground.BLACK) {
            mBtnFitBg.setText(R.string.crop_fit_bg_black);
        } else if (bg == FitBackground.WHITE) {
            mBtnFitBg.setText(R.string.crop_fit_bg_white);
        } else {
            mBtnFitBg.setText(R.string.crop_fit_bg_blur);
        }
        styleToggleButton(mBtnFitBg, false);

        if (mFoldableSeparateEnabled) {
            mBtnFoldableDisplay.setText(mEditingCoverDisplay
                    ? R.string.crop_foldable_cover
                    : R.string.crop_foldable_main);
            styleToggleButton(mBtnFoldableDisplay, mEditingCoverDisplay);
        }

        styleToggleButton(mBtnOverlay, mCropView.getOverlayMode() != OverlayMode.NONE);
        ImageEffects currentEffects = mCropView.getImageEffects();
        boolean effectsActive = mEffectsExpanded || currentEffects.hasVisualFilters();
        styleToggleButton(mBtnEffects, effectsActive);

        EffectPreset matched = EffectPreset.match(currentEffects);
        styleToggleButton(mBtnPresetOriginal, matched == EffectPreset.ORIGINAL);
        styleToggleButton(mBtnPresetGentleDim, matched == EffectPreset.GENTLE_DIM);
        styleToggleButton(mBtnPresetDeepNight, matched == EffectPreset.DEEP_NIGHT);
        styleToggleButton(mBtnPresetLockBlur, matched == EffectPreset.LOCK_BLUR);
    }

    private void styleToggleButton(Button button, boolean selected) {
        button.setTextColor(selected ? mAccentColor : mDefaultButtonColor);
        button.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        button.setBackgroundTintList(ColorStateList.valueOf(selected ? mAccentPillBgColor : mUnselectedPillBgColor));
    }

    private void loadPreviewImage(Point screenSize) {
        mProgressBar.setVisibility(View.VISIBLE);
        final int maxDim = Math.max(screenSize.x, screenSize.y);
        LOAD_EXECUTOR.execute(() -> {
            try {
                Bitmap bitmap;
                if (mImageUri != null) {
                    bitmap = BitmapUtil.decodeSampledOrientedFromUri(
                            getApplicationContext(), mImageUri, maxDim, maxDim);
                } else {
                    bitmap = BitmapUtil.decodeSampledFilePreservingAspect(
                            mSourceFilePath, maxDim, maxDim);
                    if (bitmap == null) {
                        throw new IllegalStateException("Unable to decode local wallpaper file");
                    }
                }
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
            mCropView.releasePreviewBitmaps();
        }
        if (mPreviewBitmap != null && !mPreviewBitmap.isRecycled()) {
            mPreviewBitmap.recycle();
            mPreviewBitmap = null;
        }
        super.onDestroy();
    }

    private abstract static class SimpleSeekBarListener implements SeekBar.OnSeekBarChangeListener {
        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
            // No-op
        }

        @Override
        public void onStopTrackingTouch(SeekBar seekBar) {
            // No-op
        }
    }
}
