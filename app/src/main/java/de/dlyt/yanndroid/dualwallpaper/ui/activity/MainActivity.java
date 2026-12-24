package de.dlyt.yanndroid.dualwallpaper.ui.activity;

import static de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil.WallpaperType;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.ext.SdkExtensions;
import android.provider.MediaStore;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContract;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import de.dlyt.yanndroid.dualwallpaper.BuildConfig;
import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.ui.adapter.ViewPagerAdapter;
import de.dlyt.yanndroid.dualwallpaper.ui.dialog.UpdateDialog;
import de.dlyt.yanndroid.dualwallpaper.ui.fragment.PreferencesFragment;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil.ImageEffects;
import de.dlyt.yanndroid.dualwallpaper.utils.GitHubUpdater;
import de.dlyt.yanndroid.dualwallpaper.utils.TriggerUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.UiUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;
import dev.oneuiproject.oneui.layout.ToolbarLayout;
import dev.oneuiproject.oneui.utils.ActivityUtils;

public class MainActivity extends AppCompatActivity {

    private static final String TAG_PREFERENCES_FRAGMENT = "preferences_fragment";
    private static final String STATE_PENDING_PICKER_TYPE = "state_pending_picker_type";
    private static boolean sPromptedUpdateThisSession = false;

    private WallpaperUtil mWallpaperUtil;
    private ViewPagerAdapter mAdapter;
    private ToolbarLayout mToolbarLayout;
    private GitHubUpdater mGitHubUpdater;
    private boolean mHasUpdateBadge = false;
    private int mPendingPickerTypeIndex = -1;

    private final ActivityResultLauncher<Void> mPhotoPickerLauncher =
            registerForActivityResult(new PickVisualMediaContract(), this::onPhotoPicked);

    private final ActivityResultLauncher<Intent> mFallbackPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    onPhotoPicked(result.getData().getData());
                } else {
                    mPendingPickerTypeIndex = -1;
                }
            });

    private final ActivityResultLauncher<Intent> mCropLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
                    return;
                }
                handleCropResult(result.getData());
            });

    public WallpaperUtil getWallpaperUtil() {
        if (mWallpaperUtil == null) {
            mWallpaperUtil = new WallpaperUtil(this);
        }
        return mWallpaperUtil;
    }

    public ViewPagerAdapter getPagerAdapter() {
        if (mAdapter == null) {
            mAdapter = new ViewPagerAdapter(this, getWallpaperUtil());
        }
        return mAdapter;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            mPendingPickerTypeIndex = savedInstanceState.getInt(STATE_PENDING_PICKER_TYPE, -1);
        }

        setContentView(R.layout.activity_main);
        mWallpaperUtil = getWallpaperUtil();
        mAdapter = getPagerAdapter();
        mGitHubUpdater = new GitHubUpdater();

        mToolbarLayout = findViewById(R.id.toolbarLayout);
        UiUtil.applyEdgeToEdgeInsets(this, mToolbarLayout);
        mToolbarLayout.setNavigationButtonAsBack();

        // Idempotent sync: ensures alarms/live wallpaper stay consistent without causing reload loops.
        TriggerUtil.ensureTriggersSynced(this);

        FragmentManager fragmentManager = getSupportFragmentManager();
        Fragment existing = fragmentManager.findFragmentByTag(TAG_PREFERENCES_FRAGMENT);
        PreferencesFragment fragment;
        if (existing instanceof PreferencesFragment) {
            fragment = (PreferencesFragment) existing;
            fragment.initFields(mAdapter, mWallpaperUtil);
        } else {
            fragment = new PreferencesFragment();
            fragment.initFields(mAdapter, mWallpaperUtil);
            fragmentManager.beginTransaction()
                    .replace(R.id.main_preferences, fragment, TAG_PREFERENCES_FRAGMENT)
                    .commit();
            fragmentManager.executePendingTransactions();
        }

        handleIncomingIntent(getIntent());
        checkUpdatesInBackground();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_PENDING_PICKER_TYPE, mPendingPickerTypeIndex);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshCachedUpdateBadge();
    }

    private void checkUpdatesInBackground() {
        mGitHubUpdater.checkUpdateAuto(this, BuildConfig.VERSION_NAME, new GitHubUpdater.Callback() {
            @Override
            public void onUpdateAvailable(GitHubUpdater.ReleaseInfo releaseInfo) {
                if (isFinishing() || isDestroyed()) return;
                mHasUpdateBadge = true;
                applyAppInfoBadge();

                String ignoredTag = new Preferences(MainActivity.this).getIgnoredUpdateTag();
                if (!sPromptedUpdateThisSession
                        && GitHubUpdater.shouldNotifyUpdate(BuildConfig.VERSION_NAME, releaseInfo.tagName, ignoredTag)) {
                    sPromptedUpdateThisSession = true;
                    UpdateDialog.show(MainActivity.this, releaseInfo, true);
                }
            }

            @Override
            public void onNoUpdate() {
                if (isFinishing() || isDestroyed()) return;
                mHasUpdateBadge = false;
                applyAppInfoBadge();
            }

            @Override
            public void onConnectionError() {
                // Silent on offline / rate-limit errors during background check.
            }
        });
    }

    private void refreshCachedUpdateBadge() {
        Preferences prefs = new Preferences(this);
        GitHubUpdater.ReleaseInfo cached = GitHubUpdater.readCachedRelease(prefs);
        boolean shouldShow = cached != null
                && prefs.isUpdateCacheMatchingPref(prefs.isIncludePrereleases())
                && GitHubUpdater.isNewerVersion(BuildConfig.VERSION_NAME, cached.tagName);
        if (shouldShow != mHasUpdateBadge) {
            mHasUpdateBadge = shouldShow;
            applyAppInfoBadge();
        }
    }

    private void applyAppInfoBadge() {
        if (mToolbarLayout == null) return;
        final String badgeText = mHasUpdateBadge
                ? getString(dev.oneuiproject.oneui.design.R.string.oui_new_badge_text)
                : "";
        mToolbarLayout.post(() -> {
            if (!isFinishing() && !isDestroyed()) {
                mToolbarLayout.setMenuItemBadgeText(
                        dev.oneuiproject.oneui.design.R.id.menu_app_info, badgeText);
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(@Nullable Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_ATTACH_DATA.equals(action) || Intent.ACTION_SEND.equals(action)) {
            Uri imageUri = extractImageUri(intent);
            // Clear action so configuration changes (e.g. rotation) do not re-trigger the dialog.
            intent.setAction(null);
            if (imageUri != null) {
                handleSetWallpaperUri(imageUri);
            }
        }
    }

    @Nullable
    private Uri extractImageUri(@NonNull Intent intent) {
        Uri uri = intent.getData();
        if (uri == null && Intent.ACTION_SEND.equals(intent.getAction())) {
            uri = WallpaperUtil.getUriExtra(intent, Intent.EXTRA_STREAM);
        }
        if (uri == null) {
            ClipData clipData = intent.getClipData();
            if (clipData != null && clipData.getItemCount() > 0) {
                uri = clipData.getItemAt(0).getUri();
            }
        }
        return uri;
    }

    private void handleSetWallpaperUri(@NonNull Uri imageUri) {
        WallpaperType[] types = WallpaperType.values();
        CharSequence[] items = new CharSequence[types.length];
        for (int i = 0; i < types.length; i++) {
            WallpaperType type = types[i];
            items[i] = getString(R.string.dialog_type_name_separator,
                    type.home ? getString(R.string.home_screen) : getString(R.string.lock_screen),
                    type.light ? getString(R.string.theme_light) : getString(R.string.theme_dark));
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_set_wallpaper_as)
                .setNegativeButton(R.string.common_cancel, null)
                .setItems(items, (dialog1, which) -> {
                    if (which >= 0 && which < types.length) {
                        launchCropActivity(imageUri, types[which]);
                    }
                })
                .create();
        dialog.show();
    }

    /**
     * Launches the Android Photo Picker (zero storage permissions required), with automatic
     * fallback to ACTION_OPEN_DOCUMENT / ACTION_GET_CONTENT on devices without Photo Picker.
     */
    public void launchPhotoPicker(@NonNull WallpaperType type) {
        mPendingPickerTypeIndex = type.index;
        try {
            mPhotoPickerLauncher.launch(null);
        } catch (ActivityNotFoundException | SecurityException e) {
            Intent fallback = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("image/*");
            try {
                mFallbackPickerLauncher.launch(fallback);
            } catch (ActivityNotFoundException | SecurityException ex) {
                Intent getContent = new Intent(Intent.ACTION_GET_CONTENT);
                getContent.setType("image/*");
                try {
                    mFallbackPickerLauncher.launch(getContent);
                } catch (ActivityNotFoundException | SecurityException finalEx) {
                    mPendingPickerTypeIndex = -1;
                    Toast.makeText(this, R.string.error_saving_wallpaper, Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    private void onPhotoPicked(@Nullable Uri pickedUri) {
        int typeIndex = mPendingPickerTypeIndex;
        mPendingPickerTypeIndex = -1;
        WallpaperType[] allTypes = WallpaperType.values();
        if (pickedUri == null || typeIndex < 0 || typeIndex >= allTypes.length) {
            return;
        }
        launchCropActivity(pickedUri, allTypes[typeIndex]);
    }

    public void launchCropActivity(@NonNull Uri imageUri, @NonNull WallpaperType type) {
        Intent cropIntent = CropWallpaperActivity.createIntent(this, imageUri, type);
        mCropLauncher.launch(cropIntent);
    }

    public void launchCropFromFile(@NonNull String sourceFilePath, @NonNull WallpaperType type, boolean openEffects) {
        Intent cropIntent = CropWallpaperActivity.createFromFileIntent(this, sourceFilePath, type, openEffects);
        mCropLauncher.launch(cropIntent);
    }

    private void handleCropResult(@NonNull Intent data) {
        WallpaperType[] allTypes = WallpaperType.values();
        int typeIndex = data.getIntExtra(CropWallpaperActivity.EXTRA_WALLPAPER_TYPE, -1);
        if (typeIndex < 0 || typeIndex >= allTypes.length) {
            Toast.makeText(this, R.string.error_saving_wallpaper, Toast.LENGTH_SHORT).show();
            return;
        }
        WallpaperType targetType = allTypes[typeIndex];
        RectF cropRect = new RectF(
                data.getFloatExtra(CropWallpaperActivity.RESULT_CROP_LEFT, 0f),
                data.getFloatExtra(CropWallpaperActivity.RESULT_CROP_TOP, 0f),
                data.getFloatExtra(CropWallpaperActivity.RESULT_CROP_RIGHT, 1f),
                data.getFloatExtra(CropWallpaperActivity.RESULT_CROP_BOTTOM, 1f)
        );
        ImageEffects effects = CropWallpaperActivity.extractEffectsFromResult(data);
        boolean coverDisplay = data.getBooleanExtra(CropWallpaperActivity.RESULT_COVER_DISPLAY, false);

        Uri imageUri = WallpaperUtil.getUriExtra(data, CropWallpaperActivity.EXTRA_IMAGE_URI);
        String sourceFilePath = data.getStringExtra(CropWallpaperActivity.EXTRA_SOURCE_FILE_PATH);

        WallpaperUtil.SaveCallback callback = new WallpaperUtil.SaveCallback() {
            @Override
            public void onSuccess(WallpaperType savedType) {
                if (!isFinishing() && !isDestroyed()) {
                    mAdapter.notifyItemChanged(savedType.light ? 0 : 1);
                }
            }

            @Override
            public void onError(Exception e) {
                if (!isFinishing() && !isDestroyed()) {
                    int msgRes = (e instanceof BitmapUtil.UnsupportedImageFormatException)
                            ? R.string.error_unsupported_image_format
                            : R.string.error_saving_wallpaper;
                    Toast.makeText(MainActivity.this, msgRes, Toast.LENGTH_SHORT).show();
                }
            }
        };

        if (imageUri != null) {
            mWallpaperUtil.saveFromUri(imageUri, targetType, cropRect, effects, coverDisplay, callback);
        } else if (sourceFilePath != null && !sourceFilePath.isEmpty()) {
            mWallpaperUtil.saveFromFile(sourceFilePath, targetType, cropRect, effects, coverDisplay, callback);
        } else {
            Toast.makeText(this, R.string.error_saving_wallpaper, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(@NonNull Menu menu) {
        getMenuInflater().inflate(dev.oneuiproject.oneui.design.R.menu.app_info_menu, menu);
        applyAppInfoBadge();
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == dev.oneuiproject.oneui.design.R.id.menu_app_info) {
            ActivityUtils.startPopOverActivity(this,
                    new Intent(this, AboutActivity.class),
                    null,
                    ActivityUtils.POP_OVER_POSITION_RIGHT | ActivityUtils.POP_OVER_POSITION_TOP);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /**
     * Pure-Java ActivityResultContract matching Jetpack's PickVisualMedia (ImageOnly) behavior
     * without introducing AndroidX Activity 1.6+ / Kotlin conflicts with One UI SESL 1.2.6.
     */
    private static class PickVisualMediaContract extends ActivityResultContract<Void, Uri> {

        private static boolean isSystemPhotoPickerAvailable() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return true;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                return SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) >= 2;
            }
            return false;
        }

        @SuppressLint("InlinedApi")
        @NonNull
        @Override
        public Intent createIntent(@NonNull Context context, Void input) {
            if (isSystemPhotoPickerAvailable()) {
                Intent intent = new Intent(MediaStore.ACTION_PICK_IMAGES);
                intent.setType("image/*");
                return intent;
            }
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            return intent;
        }

        @Nullable
        @Override
        public Uri parseResult(int resultCode, @Nullable Intent intent) {
            if (resultCode != Activity.RESULT_OK || intent == null) {
                return null;
            }
            Uri uri = intent.getData();
            if (uri == null) {
                ClipData clipData = intent.getClipData();
                if (clipData != null && clipData.getItemCount() > 0) {
                    uri = clipData.getItemAt(0).getUri();
                }
            }
            return uri;
        }
    }
}