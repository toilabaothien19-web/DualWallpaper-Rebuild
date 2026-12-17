package de.dlyt.yanndroid.dualwallpaper.ui.activity;

import static de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil.WallpaperType;

import android.content.Intent;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Toast;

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
import de.dlyt.yanndroid.dualwallpaper.utils.GitHubUpdater;
import de.dlyt.yanndroid.dualwallpaper.utils.TriggerUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.UiUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;
import dev.oneuiproject.oneui.layout.ToolbarLayout;
import dev.oneuiproject.oneui.utils.ActivityUtils;

public class MainActivity extends AppCompatActivity {

    public static final int PICKER_REQUEST_CODE = 5000;
    public static final int CROP_REQUEST_CODE = 5100;

    private static final String TAG_PREFERENCES_FRAGMENT = "preferences_fragment";
    private static boolean sPromptedUpdateThisSession = false;

    private WallpaperUtil mWallpaperUtil;
    private ViewPagerAdapter mAdapter;
    private ToolbarLayout mToolbarLayout;
    private GitHubUpdater mGitHubUpdater;
    private boolean mHasUpdateBadge = false;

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
        setContentView(R.layout.activity_main);
        mWallpaperUtil = getWallpaperUtil();
        mAdapter = getPagerAdapter();
        mGitHubUpdater = new GitHubUpdater();

        mToolbarLayout = findViewById(R.id.toolbarLayout);
        UiUtil.applyEdgeToEdgeInsets(this, mToolbarLayout);
        mToolbarLayout.setNavigationButtonAsBack();

        // Idempotent sync: ensures alarms/live wallpaper stay consistent without causing reload loops.
        TriggerUtil.ensureTriggersSynced(this);

        // Clean up old downloaded update APKs from cache in the background.
        GitHubUpdater.cleanupOldUpdateApks(this);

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
    protected void onResume() {
        super.onResume();
        UpdateDialog.resumePendingInstall(this);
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
                .setNegativeButton(dev.oneuiproject.oneui.design.R.string.oui_common_cancel, null)
                .setItems(items, (dialog1, which) -> {
                    if (which >= 0 && which < types.length) {
                        launchCropActivity(imageUri, types[which]);
                    }
                })
                .create();
        dialog.show();
    }

    public void launchCropActivity(@NonNull Uri imageUri, @NonNull WallpaperType type) {
        Intent cropIntent = CropWallpaperActivity.createIntent(this, imageUri, type);
        startActivityForResult(cropIntent, CROP_REQUEST_CODE);
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) {
            return;
        }

        WallpaperType[] allTypes = WallpaperType.values();
        if (requestCode >= PICKER_REQUEST_CODE && requestCode < PICKER_REQUEST_CODE + allTypes.length) {
            WallpaperType type = allTypes[requestCode - PICKER_REQUEST_CODE];
            Uri pickedUri = data.getData();
            if (pickedUri != null) {
                launchCropActivity(pickedUri, type);
            } else {
                Toast.makeText(this, R.string.error_saving_wallpaper, Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == CROP_REQUEST_CODE) {
            Uri imageUri = WallpaperUtil.getUriExtra(data, CropWallpaperActivity.EXTRA_IMAGE_URI);
            int typeIndex = data.getIntExtra(CropWallpaperActivity.EXTRA_WALLPAPER_TYPE, -1);
            if (imageUri != null && typeIndex >= 0 && typeIndex < allTypes.length) {
                RectF cropRect = new RectF(
                        data.getFloatExtra(CropWallpaperActivity.RESULT_CROP_LEFT, 0f),
                        data.getFloatExtra(CropWallpaperActivity.RESULT_CROP_TOP, 0f),
                        data.getFloatExtra(CropWallpaperActivity.RESULT_CROP_RIGHT, 1f),
                        data.getFloatExtra(CropWallpaperActivity.RESULT_CROP_BOTTOM, 1f)
                );
                saveWallpaperFromUri(imageUri, allTypes[typeIndex], cropRect);
            } else {
                Toast.makeText(this, R.string.error_saving_wallpaper, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void saveWallpaperFromUri(@NonNull Uri imageUri, @NonNull WallpaperType type, @Nullable RectF cropRect) {
        mWallpaperUtil.saveFromUri(imageUri, type, cropRect, new WallpaperUtil.SaveCallback() {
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
        });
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
}