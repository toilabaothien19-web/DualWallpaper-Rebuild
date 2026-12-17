package de.dlyt.yanndroid.dualwallpaper.utils;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lightweight, zero-dependency GitHub Releases update checker replacing Google Play In-App Updates.
 * Queries the public GitHub Releases API of toilabaothien19-web/DualWallpaper with optional
 * pre-release notifications.
 */
public class GitHubUpdater {

    public static final String REPO_URL = "https://github.com/toilabaothien19-web/DualWallpaper";
    public static final String RELEASES_PAGE_URL = REPO_URL + "/releases";
    private static final String RELEASES_API_URL =
            "https://api.github.com/repos/toilabaothien19-web/DualWallpaper/releases?per_page=10";

    private static final int CONNECT_TIMEOUT_MS = 6000;
    private static final int READ_TIMEOUT_MS = 8000;

    private static final ExecutorService UPDATE_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DualWallpaper-UpdateCheck");
        t.setDaemon(true);
        return t;
    });

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public static class ReleaseInfo {
        public final String tagName;
        public final String htmlUrl;
        public final boolean prerelease;

        public ReleaseInfo(String tagName, String htmlUrl, boolean prerelease) {
            this.tagName = tagName;
            this.htmlUrl = htmlUrl;
            this.prerelease = prerelease;
        }
    }

    public interface Callback {
        void onUpdateAvailable(ReleaseInfo releaseInfo);

        void onNoUpdate();

        void onConnectionError();
    }

    public void checkUpdate(String currentVersion, boolean includePrereleases, Callback callback) {
        if (callback == null) return;
        UPDATE_EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(RELEASES_API_URL);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                connection.setReadTimeout(READ_TIMEOUT_MS);
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", "DualWallpaper-Rebuild/" + currentVersion);

                int code = connection.getResponseCode();
                if (code < 200 || code >= 300) {
                    MAIN_HANDLER.post(callback::onConnectionError);
                    return;
                }

                String body = readStream(connection.getInputStream());
                ReleaseInfo latest = parseLatestRelease(body, includePrereleases);
                if (latest != null && isNewerVersion(currentVersion, latest.tagName)) {
                    MAIN_HANDLER.post(() -> callback.onUpdateAvailable(latest));
                } else {
                    MAIN_HANDLER.post(callback::onNoUpdate);
                }
            } catch (IOException | RuntimeException e) {
                MAIN_HANDLER.post(callback::onConnectionError);
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static String readStream(InputStream inputStream) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    /**
     * Parses a GitHub Releases JSON array and returns the first published (non-draft) release
     * matching the pre-release preference, or null if none is found.
     */
    public static ReleaseInfo parseLatestRelease(String json, boolean includePrereleases) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                if (obj.optBoolean("draft", false)) continue;
                boolean isPrerelease = obj.optBoolean("prerelease", false);
                if (isPrerelease && !includePrereleases) continue;

                String tagName = obj.optString("tag_name", "").trim();
                String htmlUrl = obj.optString("html_url", RELEASES_PAGE_URL).trim();
                if (tagName.isEmpty()) continue;
                if (htmlUrl.isEmpty()) {
                    htmlUrl = RELEASES_PAGE_URL;
                }
                return new ReleaseInfo(tagName, htmlUrl, isPrerelease);
            }
        } catch (JSONException ignored) {
        }
        return null;
    }

    /**
     * Compares semantic version strings (e.g. "0.1.0" vs "v0.2.0" or "0.2.0-beta.1") and returns
     * true strictly when remoteTag represents a newer version than currentVersion.
     */
    public static boolean isNewerVersion(String currentVersion, String remoteTag) {
        if (currentVersion == null || remoteTag == null) {
            return false;
        }
        String curr = normalizeTag(currentVersion);
        String rem = normalizeTag(remoteTag);
        if (curr.isEmpty() || rem.isEmpty() || curr.equalsIgnoreCase(rem)) {
            return false;
        }

        String[] currParts = curr.split("-", 2);
        String[] remParts = rem.split("-", 2);

        int[] currNums = parseNumericSegments(currParts[0]);
        int[] remNums = parseNumericSegments(remParts[0]);
        int maxLen = Math.max(currNums.length, remNums.length);
        for (int i = 0; i < maxLen; i++) {
            int c = i < currNums.length ? currNums[i] : 0;
            int r = i < remNums.length ? remNums[i] : 0;
            if (r != c) {
                return r > c;
            }
        }

        // Same numeric base: stable release (no suffix) is newer than a pre-release suffix.
        boolean currHasPre = currParts.length > 1 && !currParts[1].isEmpty();
        boolean remHasPre = remParts.length > 1 && !remParts[1].isEmpty();
        if (currHasPre && !remHasPre) {
            return true;
        }
        if (!currHasPre && remHasPre) {
            return false;
        }
        if (currHasPre) {
            return remParts[1].toLowerCase(Locale.ROOT)
                    .compareTo(currParts[1].toLowerCase(Locale.ROOT)) > 0;
        }
        return false;
    }

    private static String normalizeTag(String version) {
        String trimmed = version.trim();
        if (trimmed.startsWith("v") || trimmed.startsWith("V")) {
            trimmed = trimmed.substring(1).trim();
        }
        return trimmed;
    }

    private static int[] parseNumericSegments(String numericPart) {
        String[] raw = numericPart.split("\\.");
        int[] result = new int[raw.length];
        for (int i = 0; i < raw.length; i++) {
            String digits = raw[i].replaceAll("[^0-9].*$", "");
            if (digits.isEmpty()) {
                result[i] = 0;
            } else {
                try {
                    result[i] = Integer.parseInt(digits);
                } catch (NumberFormatException e) {
                    result[i] = 0;
                }
            }
        }
        return result;
    }
}
