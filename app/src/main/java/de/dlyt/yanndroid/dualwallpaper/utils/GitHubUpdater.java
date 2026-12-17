package de.dlyt.yanndroid.dualwallpaper.utils;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import de.dlyt.yanndroid.dualwallpaper.Preferences;

/**
 * Complete, zero-dependency GitHub Releases updater replacing Google Play In-App Updates.
 * Supports:
 * - Background update checks with 12-hour cache TTL (respecting pre-release preference)
 * - Direct .apk asset selection (ignoring .zip / .aab archives)
 * - Background APK download into app cache with progress reporting & cancellation
 * - Automatic cleanup of stale cached APK files on startup
 */
public class GitHubUpdater {

    public static final String REPO_URL = "https://github.com/toilabaothien19-web/DualWallpaper-Rebuild";
    public static final String RELEASES_PAGE_URL = REPO_URL + "/releases";
    private static final String RELEASES_API_URL =
            "https://api.github.com/repos/toilabaothien19-web/DualWallpaper-Rebuild/releases?per_page=10";

    public static final long CACHE_TTL_MS = 12L * 60L * 60L * 1000L;
    private static final String UPDATES_CACHE_SUBDIR = "updates";
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 15000;
    private static final int MAX_REDIRECTS = 5;

    private static final ExecutorService UPDATE_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DualWallpaper-UpdateCheck");
        t.setDaemon(true);
        return t;
    });

    private static final ExecutorService DOWNLOAD_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DualWallpaper-UpdateDownload");
        t.setDaemon(true);
        return t;
    });

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public static class ReleaseInfo {
        public final String tagName;
        public final String htmlUrl;
        @Nullable
        public final String apkDownloadUrl;
        @NonNull
        public final String releaseNotes;
        public final boolean prerelease;

        public ReleaseInfo(String tagName, String htmlUrl, @Nullable String apkDownloadUrl,
                           @Nullable String releaseNotes, boolean prerelease) {
            this.tagName = tagName;
            this.htmlUrl = (htmlUrl != null && !htmlUrl.trim().isEmpty()) ? htmlUrl.trim() : RELEASES_PAGE_URL;
            this.apkDownloadUrl = (apkDownloadUrl != null && !apkDownloadUrl.trim().isEmpty())
                    ? apkDownloadUrl.trim() : null;
            this.releaseNotes = releaseNotes != null ? releaseNotes.trim() : "";
            this.prerelease = prerelease;
        }
    }

    public interface Callback {
        void onUpdateAvailable(ReleaseInfo releaseInfo);

        void onNoUpdate();

        void onConnectionError();
    }

    public interface DownloadCallback {
        void onProgress(long downloadedBytes, long totalBytes, int percent);

        void onSuccess(File apkFile);

        void onCancelled();

        void onError(Exception e);
    }

    public static class CancelHandle {
        private final AtomicBoolean mCancelled = new AtomicBoolean(false);

        public void cancel() {
            mCancelled.set(true);
        }

        public boolean isCancelled() {
            return mCancelled.get();
        }
    }

    /**
     * Checks for updates automatically using a 12-hour cache TTL so launching MainActivity
     * never wastes battery or hits GitHub API rate limits.
     */
    public void checkUpdateAuto(Context context, String currentVersion, Callback callback) {
        if (context == null || callback == null) return;
        Context appContext = context.getApplicationContext();
        Preferences prefs = new Preferences(appContext);
        boolean includePrereleases = prefs.isIncludePrereleases();
        long now = System.currentTimeMillis();

        if (prefs.isUpdateCacheMatchingPref(includePrereleases)
                && isCacheFresh(prefs.getLastUpdateCheckMs(), now)) {
            ReleaseInfo cached = readCachedRelease(prefs);
            if (cached != null && isNewerVersion(currentVersion, cached.tagName)) {
                MAIN_HANDLER.post(() -> callback.onUpdateAvailable(cached));
            } else {
                MAIN_HANDLER.post(callback::onNoUpdate);
            }
            return;
        }

        fetchAndCacheUpdate(appContext, currentVersion, includePrereleases, callback);
    }

    /**
     * Forces a live network check (used in AboutActivity) and refreshes the 12-hour cache.
     */
    public void checkUpdateManual(Context context, String currentVersion, boolean includePrereleases, Callback callback) {
        if (context == null || callback == null) return;
        fetchAndCacheUpdate(context.getApplicationContext(), currentVersion, includePrereleases, callback);
    }

    private void fetchAndCacheUpdate(Context appContext, String currentVersion, boolean includePrereleases, Callback callback) {
        UPDATE_EXECUTOR.execute(() -> {
            HttpURLConnection connection = null;
            try {
                connection = openFollowingRedirects(RELEASES_API_URL,
                        "application/vnd.github+json",
                        "DualWallpaper-Rebuild/" + currentVersion);

                int code = connection.getResponseCode();
                if (code < 200 || code >= 300) {
                    MAIN_HANDLER.post(callback::onConnectionError);
                    return;
                }

                String body = readStream(connection.getInputStream());
                ReleaseInfo latest = parseLatestRelease(body, includePrereleases);
                Preferences prefs = new Preferences(appContext);
                if (latest != null) {
                    prefs.saveUpdateCheckCache(System.currentTimeMillis(), includePrereleases,
                            latest.tagName, latest.htmlUrl, latest.apkDownloadUrl,
                            latest.releaseNotes, latest.prerelease);
                } else {
                    prefs.saveUpdateCheckCache(System.currentTimeMillis(), includePrereleases,
                            null, null, null, null, false);
                }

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

    @Nullable
    public static ReleaseInfo readCachedRelease(Preferences prefs) {
        if (prefs == null) return null;
        String tag = prefs.getCachedUpdateTag();
        if (tag == null || tag.trim().isEmpty()) {
            return null;
        }
        return new ReleaseInfo(
                tag,
                prefs.getCachedUpdateUrl(),
                prefs.getCachedUpdateApkUrl(),
                prefs.getCachedUpdateNotes(),
                prefs.getCachedUpdatePrerelease()
        );
    }

    /**
     * Deletes previously downloaded update APKs from both external and internal cache directories.
     */
    public static void cleanupOldUpdateApks(Context context) {
        if (context == null) return;
        final Context appContext = context.getApplicationContext();
        DOWNLOAD_EXECUTOR.execute(() -> {
            deleteDirectoryContents(new File(appContext.getCacheDir(), UPDATES_CACHE_SUBDIR));
            File extCache = appContext.getExternalCacheDir();
            if (extCache != null) {
                deleteDirectoryContents(new File(extCache, UPDATES_CACHE_SUBDIR));
            }
        });
    }

    private static void deleteDirectoryContents(File dir) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file != null && file.isFile()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    }

    public static File getUpdateCacheDir(Context context) {
        File base = context.getExternalCacheDir();
        if (base == null || (!base.exists() && !base.mkdirs())) {
            base = context.getCacheDir();
        }
        File updatesDir = new File(base, UPDATES_CACHE_SUBDIR);
        if (!updatesDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            updatesDir.mkdirs();
        }
        return updatesDir;
    }

    /**
     * Downloads a raw .apk file into app cache on a background thread with redirect handling,
     * progress reporting, APK header verification, and cancellation support.
     */
    public CancelHandle downloadApk(Context context, String downloadUrl, String tagName, DownloadCallback callback) {
        CancelHandle cancelHandle = new CancelHandle();
        if (context == null || downloadUrl == null || downloadUrl.trim().isEmpty()) {
            if (callback != null) {
                MAIN_HANDLER.post(() -> callback.onError(new IOException("Missing APK download URL")));
            }
            return cancelHandle;
        }

        final Context appContext = context.getApplicationContext();
        DOWNLOAD_EXECUTOR.execute(() -> {
            File updatesDir = getUpdateCacheDir(appContext);
            String safeTag = (tagName != null ? tagName : "latest").replaceAll("[^a-zA-Z0-9._-]", "_");
            File targetFile = new File(updatesDir, "DualWallpaper-" + safeTag + ".apk");
            File partFile = new File(updatesDir, "DualWallpaper-" + safeTag + ".apk.part");

            HttpURLConnection connection = null;
            try {
                connection = openFollowingRedirects(downloadUrl);
                int responseCode = connection.getResponseCode();
                if (responseCode < 200 || responseCode >= 300) {
                    throw new IOException("HTTP " + responseCode);
                }

                long totalBytes = connection.getContentLengthLong();
                long downloaded = 0L;
                int lastReportedPercent = -1;
                long lastReportTime = 0L;

                try (InputStream in = new BufferedInputStream(connection.getInputStream());
                     FileOutputStream out = new FileOutputStream(partFile)) {
                    byte[] buffer = new byte[16384];
                    int read;
                    byte[] header = new byte[4];
                    int headerFilled = 0;

                    while ((read = in.read(buffer)) != -1) {
                        if (cancelHandle.isCancelled()) {
                            throw new CancelledException();
                        }
                        if (headerFilled < 4) {
                            int copy = Math.min(4 - headerFilled, read);
                            System.arraycopy(buffer, 0, header, headerFilled, copy);
                            headerFilled += copy;
                        }
                        out.write(buffer, 0, read);
                        downloaded += read;

                        int percent = totalBytes > 0
                                ? (int) Math.min(100L, (downloaded * 100L) / totalBytes)
                                : -1;
                        long now = System.currentTimeMillis();
                        if (callback != null && (percent != lastReportedPercent || now - lastReportTime >= 150L)) {
                            lastReportedPercent = percent;
                            lastReportTime = now;
                            final long d = downloaded;
                            final long t = totalBytes;
                            final int p = percent;
                            MAIN_HANDLER.post(() -> callback.onProgress(d, t, p));
                        }
                    }
                    out.flush();

                    // Validate ZIP/APK magic bytes ("PK\x03\x04") so HTML error pages are never installed.
                    if (headerFilled < 4
                            || header[0] != 0x50 || header[1] != 0x4B
                            || header[2] != 0x03 || header[3] != 0x04) {
                        throw new IOException("Downloaded file is not a valid APK archive");
                    }
                }

                if (cancelHandle.isCancelled()) {
                    throw new CancelledException();
                }

                if (targetFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    targetFile.delete();
                }
                if (!partFile.renameTo(targetFile)) {
                    throw new IOException("Failed to finalize downloaded APK file");
                }

                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onSuccess(targetFile));
                }
            } catch (CancelledException e) {
                //noinspection ResultOfMethodCallIgnored
                partFile.delete();
                if (callback != null) {
                    MAIN_HANDLER.post(callback::onCancelled);
                }
            } catch (IOException | RuntimeException e) {
                //noinspection ResultOfMethodCallIgnored
                partFile.delete();
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onError(e));
                }
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
        return cancelHandle;
    }

    private static HttpURLConnection openFollowingRedirects(String urlString) throws IOException {
        return openFollowingRedirects(urlString, null, "DualWallpaper-Rebuild");
    }

    private static HttpURLConnection openFollowingRedirects(String urlString,
                                                            @Nullable String acceptHeader,
                                                            String userAgent) throws IOException {
        URL currentUrl = new URL(urlString);
        for (int i = 0; i <= MAX_REDIRECTS; i++) {
            HttpURLConnection conn = (HttpURLConnection) currentUrl.openConnection();
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            if (acceptHeader != null) {
                conn.setRequestProperty("Accept", acceptHeader);
            }
            conn.setRequestProperty("User-Agent", userAgent);

            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307 || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.trim().isEmpty()) {
                    throw new IOException("Redirect without Location header");
                }
                currentUrl = new URL(currentUrl, location);
                continue;
            }
            return conn;
        }
        throw new IOException("Too many redirects");
    }

    private static class CancelledException extends IOException {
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
     * Returns true when lastCheckMs is still within the 12-hour cache TTL.
     */
    public static boolean isCacheFresh(long lastCheckMs, long nowMs) {
        return lastCheckMs > 0L && nowMs >= lastCheckMs && (nowMs - lastCheckMs) < CACHE_TTL_MS;
    }

    /**
     * Returns true when remoteTag is strictly newer than currentVersion and has not been
     * explicitly skipped/ignored by the user.
     */
    public static boolean shouldNotifyUpdate(String currentVersion, String remoteTag, String ignoredTag) {
        if (!isNewerVersion(currentVersion, remoteTag)) {
            return false;
        }
        if (ignoredTag != null && !ignoredTag.trim().isEmpty()) {
            String normRemote = normalizeTag(remoteTag);
            String normIgnored = normalizeTag(ignoredTag);
            if (!normRemote.isEmpty() && normRemote.equalsIgnoreCase(normIgnored)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Selects the best direct .apk asset URL from a GitHub Release assets JSON array, strictly
     * ignoring .zip, .aab, and other non-APK files. Prefers signed release APKs over debug APKs
     * and debug APKs over unsigned APKs.
     */
    @Nullable
    public static String selectApkAssetUrl(@Nullable JSONArray assets) {
        if (assets == null || assets.length() == 0) {
            return null;
        }
        String bestUrl = null;
        int bestScore = 0;

        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) continue;
            String name = asset.optString("name", "").trim();
            String url = asset.optString("browser_download_url", "").trim();
            if (name.isEmpty() || url.isEmpty()) continue;

            String lower = name.toLowerCase(Locale.ROOT);
            if (!lower.endsWith(".apk")) {
                continue;
            }
            int score;
            if (lower.contains("unsigned")) {
                score = 1;
            } else if (lower.contains("debug")) {
                score = 2;
            } else {
                score = 3;
            }

            if (score > bestScore) {
                bestScore = score;
                bestUrl = url;
            }
        }
        return bestUrl;
    }

    /**
     * Parses a GitHub Releases JSON array and returns the first published (non-draft) release
     * matching the pre-release preference, including its direct .apk asset URL and changelog.
     */
    @Nullable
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
                if (tagName.isEmpty()) continue;
                String htmlUrl = obj.optString("html_url", RELEASES_PAGE_URL).trim();
                String body = obj.optString("body", "");
                String apkUrl = selectApkAssetUrl(obj.optJSONArray("assets"));
                return new ReleaseInfo(tagName, htmlUrl, apkUrl, body, isPrerelease);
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

    public static String normalizeTag(String version) {
        if (version == null) return "";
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
