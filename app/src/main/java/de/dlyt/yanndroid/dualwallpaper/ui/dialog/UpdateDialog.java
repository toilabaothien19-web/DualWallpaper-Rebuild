package de.dlyt.yanndroid.dualwallpaper.ui.dialog;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import java.io.File;
import java.util.Locale;

import de.dlyt.yanndroid.dualwallpaper.BuildConfig;
import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.utils.GitHubUpdater;

/**
 * Shared One UI-styled update dialog used by both MainActivity and AboutActivity.
 * Displays version transition + changelog, supports direct in-app APK download & install
 * via FileProvider (with Android 8+ unknown-sources permission flow), skipping a version,
 * and opening the GitHub Release page directly.
 */
public class UpdateDialog {

    private static volatile File sPendingInstallFile = null;

    private UpdateDialog() {
    }

    public static void show(@NonNull Activity activity,
                            @NonNull GitHubUpdater.ReleaseInfo releaseInfo,
                            boolean allowSkipVersion) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        String title = releaseInfo.prerelease
                ? activity.getString(R.string.update_dialog_title_prerelease)
                : activity.getString(R.string.update_dialog_title);

        String currentTag = "v" + GitHubUpdater.normalizeTag(BuildConfig.VERSION_NAME);
        String newTag = releaseInfo.tagName.startsWith("v") || releaseInfo.tagName.startsWith("V")
                ? releaseInfo.tagName
                : "v" + releaseInfo.tagName;

        String notes = releaseInfo.releaseNotes.isEmpty()
                ? activity.getString(R.string.update_no_changelog)
                : releaseInfo.releaseNotes;
        if (notes.length() > 3500) {
            notes = notes.substring(0, 3500) + "\n…";
        }

        String message = activity.getString(R.string.update_version_transition, currentTag, newTag)
                + "\n\n" + notes;

        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(R.string.update_action_now, (dialog, which) -> {
                    if (releaseInfo.apkDownloadUrl != null) {
                        startDownloadAndInstall(activity, releaseInfo);
                    } else {
                        openExternalUrl(activity, releaseInfo.htmlUrl);
                    }
                })
                .setNeutralButton(R.string.update_action_open_github, (dialog, which) ->
                        openExternalUrl(activity, releaseInfo.htmlUrl));

        if (allowSkipVersion) {
            builder.setNegativeButton(R.string.update_action_skip_version, (dialog, which) ->
                    new Preferences(activity).setIgnoredUpdateTag(releaseInfo.tagName));
        } else {
            builder.setNegativeButton(dev.oneuiproject.oneui.design.R.string.oui_common_cancel, null);
        }

        builder.show();
    }

    /**
     * Resumes launching the system package installer if the user just returned from granting
     * "Install unknown apps" permission on Android 8+.
     */
    public static void resumePendingInstall(@NonNull Activity activity) {
        File pending = sPendingInstallFile;
        if (pending == null || !pending.exists()) {
            sPendingInstallFile = null;
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            return;
        }
        sPendingInstallFile = null;
        launchPackageInstaller(activity, pending);
    }

    private static void startDownloadAndInstall(@NonNull Activity activity,
                                                @NonNull GitHubUpdater.ReleaseInfo releaseInfo) {
        if (activity.isFinishing() || activity.isDestroyed()) return;

        int paddingPx = dpToPx(activity, 24);
        int topSpacingPx = dpToPx(activity, 12);

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(paddingPx, topSpacingPx, paddingPx, topSpacingPx);

        ProgressBar progressBar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        progressBar.setIndeterminate(true);
        progressBar.setMax(100);

        TextView statusText = new TextView(activity);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textParams.topMargin = topSpacingPx;
        statusText.setLayoutParams(textParams);
        statusText.setText(R.string.update_downloading_starting);

        container.addView(progressBar);
        container.addView(statusText);

        final GitHubUpdater.CancelHandle[] handleHolder = new GitHubUpdater.CancelHandle[1];

        AlertDialog progressDialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.update_downloading_title)
                .setView(container)
                .setCancelable(false)
                .setNegativeButton(R.string.crop_cancel, (d, which) -> {
                    if (handleHolder[0] != null) {
                        handleHolder[0].cancel();
                    }
                })
                .create();
        progressDialog.show();

        GitHubUpdater updater = new GitHubUpdater();
        handleHolder[0] = updater.downloadApk(activity, releaseInfo.apkDownloadUrl, releaseInfo.tagName,
                new GitHubUpdater.DownloadCallback() {
                    @Override
                    public void onProgress(long downloadedBytes, long totalBytes, int percent) {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        if (percent >= 0 && totalBytes > 0) {
                            progressBar.setIndeterminate(false);
                            progressBar.setProgress(percent);
                            String downloadedMb = String.format(Locale.US, "%.1f", downloadedBytes / (1024f * 1024f));
                            String totalMb = String.format(Locale.US, "%.1f", totalBytes / (1024f * 1024f));
                            statusText.setText(activity.getString(
                                    R.string.update_downloading_progress, percent, downloadedMb, totalMb));
                        } else {
                            progressBar.setIndeterminate(true);
                            String downloadedMb = String.format(Locale.US, "%.1f", downloadedBytes / (1024f * 1024f));
                            statusText.setText(activity.getString(
                                    R.string.update_downloading_progress_unknown, downloadedMb));
                        }
                    }

                    @Override
                    public void onSuccess(File apkFile) {
                        safeDismiss(progressDialog);
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        installApk(activity, apkFile);
                    }

                    @Override
                    public void onCancelled() {
                        safeDismiss(progressDialog);
                    }

                    @Override
                    public void onError(Exception e) {
                        safeDismiss(progressDialog);
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        Toast.makeText(activity, R.string.update_download_failed, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private static void installApk(@NonNull Activity activity, @NonNull File apkFile) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            sPendingInstallFile = apkFile;
            Toast.makeText(activity, R.string.update_install_permission_prompt, Toast.LENGTH_LONG).show();
            Intent settingsIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.fromParts("package", activity.getPackageName(), null));
            try {
                activity.startActivity(settingsIntent);
            } catch (ActivityNotFoundException | SecurityException e) {
                sPendingInstallFile = null;
                Toast.makeText(activity, R.string.error_settings_unavailable, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        launchPackageInstaller(activity, apkFile);
    }

    private static void launchPackageInstaller(@NonNull Activity activity, @NonNull File apkFile) {
        try {
            String authority = activity.getPackageName() + ".fileprovider";
            Uri apkUri = FileProvider.getUriForFile(activity, authority, apkFile);
            Intent installIntent = new Intent(Intent.ACTION_VIEW);
            installIntent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(installIntent);
        } catch (ActivityNotFoundException | SecurityException | IllegalArgumentException e) {
            Toast.makeText(activity, R.string.update_install_failed, Toast.LENGTH_LONG).show();
        }
    }

    private static void openExternalUrl(@NonNull Activity activity, String url) {
        String target = (url != null && !url.trim().isEmpty()) ? url.trim() : GitHubUpdater.RELEASES_PAGE_URL;
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(target)));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(activity, R.string.error_no_browser, Toast.LENGTH_SHORT).show();
        }
    }

    private static void safeDismiss(AlertDialog dialog) {
        try {
            if (dialog != null && dialog.isShowing()) {
                dialog.dismiss();
            }
        } catch (IllegalArgumentException ignored) {
        }
    }

    private static int dpToPx(Activity activity, int dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, activity.getResources().getDisplayMetrics()));
    }
}
