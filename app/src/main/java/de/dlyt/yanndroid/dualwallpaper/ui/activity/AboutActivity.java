package de.dlyt.yanndroid.dualwallpaper.ui.activity;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import de.dlyt.yanndroid.dualwallpaper.BuildConfig;
import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.ui.dialog.UpdateDialog;
import de.dlyt.yanndroid.dualwallpaper.utils.GitHubUpdater;
import de.dlyt.yanndroid.dualwallpaper.utils.UiUtil;
import dev.oneuiproject.oneui.layout.AppInfoLayout;

public class AboutActivity extends AppCompatActivity implements AppInfoLayout.OnClickListener {

    private static final String GITHUB_URL = GitHubUpdater.REPO_URL;
    private static final String DONATE_URL = "https://paypal.me/YanndroidDev";

    private AppInfoLayout mAppInfoLayout;
    private Preferences mPreferences;
    private GitHubUpdater mUpdater;
    private GitHubUpdater.ReleaseInfo mLatestRelease;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        mPreferences = new Preferences(this);
        mUpdater = new GitHubUpdater();

        mAppInfoLayout = findViewById(R.id.appInfoLayout);
        UiUtil.applyEdgeToEdgeInsets(this, mAppInfoLayout);
        mAppInfoLayout.setMainButtonClickListener(this);

        CheckBox prereleaseCheck = findViewById(R.id.about_include_prereleases);
        if (prereleaseCheck != null) {
            prereleaseCheck.setChecked(mPreferences.isIncludePrereleases());
            prereleaseCheck.setOnCheckedChangeListener((buttonView, isChecked) -> {
                mPreferences.setIncludePrereleases(isChecked);
                checkForUpdate();
            });
        }

        findViewById(R.id.about_source_code).setOnClickListener(v -> openExternalUrl(GITHUB_URL));
        findViewById(R.id.about_donate).setOnClickListener(v -> openExternalUrl(DONATE_URL));

        checkForUpdate();
    }

    @Override
    protected void onResume() {
        super.onResume();
        UpdateDialog.resumePendingInstall(this);
    }

    private void checkForUpdate() {
        mLatestRelease = null;
        mAppInfoLayout.setStatus(AppInfoLayout.LOADING);
        boolean includePrereleases = mPreferences.isIncludePrereleases();
        mUpdater.checkUpdateManual(this, BuildConfig.VERSION_NAME, includePrereleases, new GitHubUpdater.Callback() {
            @Override
            public void onUpdateAvailable(GitHubUpdater.ReleaseInfo releaseInfo) {
                if (isFinishing() || isDestroyed()) return;
                mLatestRelease = releaseInfo;
                mAppInfoLayout.setStatus(AppInfoLayout.UPDATE_AVAILABLE);
            }

            @Override
            public void onNoUpdate() {
                if (isFinishing() || isDestroyed()) return;
                mAppInfoLayout.setStatus(AppInfoLayout.NO_UPDATE);
            }

            @Override
            public void onConnectionError() {
                if (isFinishing() || isDestroyed()) return;
                mAppInfoLayout.setStatus(AppInfoLayout.NO_CONNECTION);
            }
        });
    }

    @Override
    public void onUpdateClicked(View v) {
        if (mLatestRelease != null) {
            UpdateDialog.show(this, mLatestRelease, false);
        } else {
            openExternalUrl(GitHubUpdater.RELEASES_PAGE_URL);
        }
    }

    @Override
    public void onRetryClicked(View v) {
        checkForUpdate();
    }

    private void openExternalUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.error_no_browser, Toast.LENGTH_SHORT).show();
        }
    }
}
