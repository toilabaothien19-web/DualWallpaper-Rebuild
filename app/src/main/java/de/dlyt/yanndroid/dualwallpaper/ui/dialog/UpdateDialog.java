package de.dlyt.yanndroid.dualwallpaper.ui.dialog;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import de.dlyt.yanndroid.dualwallpaper.BuildConfig;
import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.utils.GitHubUpdater;

/**
 * Shared One UI-styled update dialog used by both MainActivity and AboutActivity.
 * Displays version transition + changelog, allows skipping a version, and hands off direct .apk
 * downloads or GitHub Release pages cleanly to the system browser (without requiring
 * REQUEST_INSTALL_PACKAGES, keeping the APK clean for Google Play Protect).
 */
public class UpdateDialog {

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

        String primaryTargetUrl = releaseInfo.apkDownloadUrl != null
                ? releaseInfo.apkDownloadUrl
                : releaseInfo.htmlUrl;

        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(R.string.update_action_now, (dialog, which) ->
                        openExternalUrl(activity, primaryTargetUrl))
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

    private static void openExternalUrl(@NonNull Activity activity, String url) {
        String target = (url != null && !url.trim().isEmpty()) ? url.trim() : GitHubUpdater.RELEASES_PAGE_URL;
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(target)));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(activity, R.string.error_no_browser, Toast.LENGTH_SHORT).show();
        }
    }
}
