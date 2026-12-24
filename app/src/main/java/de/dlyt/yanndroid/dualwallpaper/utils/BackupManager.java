package de.dlyt.yanndroid.dualwallpaper.utils;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import de.dlyt.yanndroid.dualwallpaper.BuildConfig;
import de.dlyt.yanndroid.dualwallpaper.Preferences;
import de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperService;
import de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperTileService;
import de.dlyt.yanndroid.dualwallpaper.trigger.TimeTrigger;

/**
 * Zero-permission Backup & Restore engine operating exclusively through Android SAF
 * (ACTION_CREATE_DOCUMENT / ACTION_OPEN_DOCUMENT).
 *
 * Security & Reliability guarantees:
 * - Strict Zip Slip validation (rejects path traversal and validates canonicalPath).
 * - Strict allowlist for wallpaper entry names inside wallpapers/.
 * - Strict uncompressed byte & entry-count caps (Zip Bomb / OOM protection).
 * - Full JSON manifest validation before modifying SharedPreferences.
 * - Atomic temporary-file swap for restored wallpapers on a background executor.
 */
public class BackupManager {

    public static final int SCHEMA_VERSION = 1;
    public static final String MANIFEST_ENTRY_NAME = "backup_manifest.json";
    public static final String WALLPAPERS_DIR_PREFIX = "wallpapers/";

    public static final long MAX_MANIFEST_BYTES = 256L * 1024L;
    public static final long MAX_SINGLE_WALLPAPER_BYTES = 25L * 1024L * 1024L;
    public static final long MAX_TOTAL_UNCOMPRESSED_BYTES = 120L * 1024L * 1024L;
    public static final int MAX_ZIP_ENTRIES = 32;

    private static final Set<String> ALLOWED_WALLPAPER_FILES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(WallpaperUtil.ALL_BACKUP_WALLPAPER_FILENAMES)));

    private static final ExecutorService BACKUP_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DualWallpaper-Backup");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public static class BackupPayload {
        public final int schemaVersion;
        public final String appVersion;
        public final long exportedAtMs;
        public final boolean includeWallpapers;
        public final int wallpaperCount;

        public final boolean serviceEnabled;
        public final String serviceMode;
        public final int scheduleStart;
        public final int scheduleEnd;
        public final boolean applyHomeEnabled;
        public final boolean applyLockEnabled;
        public final boolean waitForScreenOff;
        public final boolean automationPaused;
        public final boolean includePrereleases;
        public final boolean foldableSeparateDisplays;
        public final double sunLat;
        public final double sunLon;
        public final String sunLocationLabel;
        public final int sunriseOffsetMin;
        public final int sunsetOffsetMin;
        public final boolean powerSaveDarkMode;
        public final boolean staticOnlyMode;

        public BackupPayload(int schemaVersion, String appVersion, long exportedAtMs,
                             boolean includeWallpapers, int wallpaperCount,
                             boolean serviceEnabled, String serviceMode,
                             int scheduleStart, int scheduleEnd,
                             boolean applyHomeEnabled, boolean applyLockEnabled,
                             boolean waitForScreenOff, boolean automationPaused,
                             boolean includePrereleases, boolean foldableSeparateDisplays) {
            this(schemaVersion, appVersion, exportedAtMs,
                    includeWallpapers, wallpaperCount,
                    serviceEnabled, serviceMode,
                    scheduleStart, scheduleEnd,
                    applyHomeEnabled, applyLockEnabled,
                    waitForScreenOff, automationPaused,
                    includePrereleases, foldableSeparateDisplays,
                    Double.NaN, Double.NaN, "", 0, 0, false, false);
        }

        public BackupPayload(int schemaVersion, String appVersion, long exportedAtMs,
                             boolean includeWallpapers, int wallpaperCount,
                             boolean serviceEnabled, String serviceMode,
                             int scheduleStart, int scheduleEnd,
                             boolean applyHomeEnabled, boolean applyLockEnabled,
                             boolean waitForScreenOff, boolean automationPaused,
                             boolean includePrereleases, boolean foldableSeparateDisplays,
                             double sunLat, double sunLon, @Nullable String sunLocationLabel,
                             int sunriseOffsetMin, int sunsetOffsetMin,
                             boolean powerSaveDarkMode, boolean staticOnlyMode) {
            this.schemaVersion = schemaVersion;
            this.appVersion = appVersion != null ? appVersion : "";
            this.exportedAtMs = exportedAtMs;
            this.includeWallpapers = includeWallpapers;
            this.wallpaperCount = Math.max(0, wallpaperCount);
            this.serviceEnabled = serviceEnabled;
            this.serviceMode = Preferences.sanitizeServiceMode(serviceMode);
            this.scheduleStart = Math.max(0, Math.min(1439, scheduleStart));
            this.scheduleEnd = Math.max(0, Math.min(1439, scheduleEnd));
            this.applyHomeEnabled = applyHomeEnabled;
            this.applyLockEnabled = applyLockEnabled;
            this.waitForScreenOff = waitForScreenOff;
            this.automationPaused = automationPaused;
            this.includePrereleases = includePrereleases;
            this.foldableSeparateDisplays = foldableSeparateDisplays;
            boolean validSun = SunCalculator.isValidCoordinates(sunLat, sunLon);
            this.sunLat = validSun ? sunLat : Double.NaN;
            this.sunLon = validSun ? sunLon : Double.NaN;
            this.sunLocationLabel = (validSun && sunLocationLabel != null) ? sunLocationLabel.trim() : "";
            this.sunriseOffsetMin = SunCalculator.clampOffsetMinutes(sunriseOffsetMin);
            this.sunsetOffsetMin = SunCalculator.clampOffsetMinutes(sunsetOffsetMin);
            this.powerSaveDarkMode = powerSaveDarkMode;
            this.staticOnlyMode = staticOnlyMode;
        }
    }

    public static class BackupSummary {
        public final BackupPayload payload;
        public final int detectedWallpaperCount;

        public BackupSummary(BackupPayload payload, int detectedWallpaperCount) {
            this.payload = payload;
            this.detectedWallpaperCount = detectedWallpaperCount;
        }
    }

    public interface ExportCallback {
        void onSuccess(int exportedWallpapers);

        void onError(Exception e);
    }

    public interface InspectCallback {
        void onSuccess(BackupSummary summary);

        void onError(Exception e);
    }

    public interface RestoreCallback {
        void onSuccess(int restoredWallpapers);

        void onError(Exception e);
    }

    public static String buildDefaultBackupFileName(long timestampMs) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd", Locale.US);
        return "DualWallpaper-Backup-" + sdf.format(new Date(timestampMs)) + ".zip";
    }

    /**
     * Pure JVM-testable Zip Slip entry-name validator. Rejects absolute paths, backslashes,
     * empty segments, and any ".." traversal component.
     */
    public static boolean isSafeZipEntryPath(@Nullable String entryName) {
        if (entryName == null || entryName.trim().isEmpty()) {
            return false;
        }
        if (entryName.startsWith("/") || entryName.startsWith("\\")
                || entryName.contains("\\") || entryName.contains("\0")
                || entryName.contains(":")) {
            return false;
        }
        String[] segments = entryName.split("/");
        for (String seg : segments) {
            if ("..".equals(seg) || ".".equals(seg)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Pure JVM-testable canonicalPath containment check preventing Zip Slip escapes.
     */
    @Nullable
    public static File resolveSafeChildFile(@NonNull File targetDir, @NonNull String childFileName) throws IOException {
        if (!isSafeZipEntryPath(childFileName) || childFileName.contains("/")) {
            return null;
        }
        String canonicalRoot = targetDir.getCanonicalPath();
        File candidate = new File(targetDir, childFileName);
        String canonicalCandidate = candidate.getCanonicalPath();
        String expectedPrefix = canonicalRoot.endsWith(File.separator)
                ? canonicalRoot
                : (canonicalRoot + File.separator);
        if (!canonicalCandidate.startsWith(expectedPrefix)) {
            return null;
        }
        return candidate;
    }

    public static boolean isAllowedWallpaperFileName(@Nullable String name) {
        return name != null && ALLOWED_WALLPAPER_FILES.contains(name);
    }

    /**
     * Pure JVM-testable JSON serializer for backup_manifest.json.
     */
    public static String serializeManifestJson(@NonNull BackupPayload payload) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("schemaVersion", payload.schemaVersion);
        root.put("appVersion", payload.appVersion);
        root.put("exportedAt", payload.exportedAtMs);
        root.put("includeWallpapers", payload.includeWallpapers);
        root.put("wallpaperCount", payload.wallpaperCount);

        JSONObject prefs = new JSONObject();
        prefs.put(Preferences.KEY_SERVICE_ENABLED, payload.serviceEnabled);
        prefs.put(Preferences.KEY_SERVICE_MODE, payload.serviceMode);
        prefs.put(Preferences.KEY_SCHEDULE_START, payload.scheduleStart);
        prefs.put(Preferences.KEY_SCHEDULE_END, payload.scheduleEnd);
        prefs.put(Preferences.KEY_APPLY_HOME_ENABLED, payload.applyHomeEnabled);
        prefs.put(Preferences.KEY_APPLY_LOCK_ENABLED, payload.applyLockEnabled);
        prefs.put(Preferences.KEY_WAIT_FOR_SCREEN_OFF, payload.waitForScreenOff);
        prefs.put(Preferences.KEY_AUTOMATION_PAUSED, payload.automationPaused);
        prefs.put("update_include_prereleases", payload.includePrereleases);
        prefs.put(Preferences.KEY_FOLDABLE_SEPARATE_DISPLAYS, payload.foldableSeparateDisplays);
        if (SunCalculator.isValidCoordinates(payload.sunLat, payload.sunLon)) {
            prefs.put(Preferences.KEY_SUN_LAT, payload.sunLat);
            prefs.put(Preferences.KEY_SUN_LON, payload.sunLon);
            prefs.put(Preferences.KEY_SUN_LOCATION_LABEL, payload.sunLocationLabel);
        }
        prefs.put(Preferences.KEY_SUNRISE_OFFSET_MIN, payload.sunriseOffsetMin);
        prefs.put(Preferences.KEY_SUNSET_OFFSET_MIN, payload.sunsetOffsetMin);
        prefs.put(Preferences.KEY_POWER_SAVE_DARK_MODE, payload.powerSaveDarkMode);
        prefs.put(Preferences.KEY_STATIC_ONLY_MODE, payload.staticOnlyMode);
        root.put("preferences", prefs);

        return root.toString(2);
    }

    /**
     * Pure JVM-testable JSON parser and strict schema validator for backup_manifest.json.
     */
    public static BackupPayload parseManifestJson(@Nullable String json) throws IOException {
        if (json == null || json.trim().isEmpty()) {
            throw new IOException("Empty backup manifest");
        }
        try {
            JSONObject root = new JSONObject(json);
            int schemaVersion = root.optInt("schemaVersion", -1);
            if (schemaVersion < 1 || schemaVersion > SCHEMA_VERSION) {
                throw new IOException("Unsupported backup schemaVersion: " + schemaVersion);
            }
            JSONObject prefs = root.optJSONObject("preferences");
            if (prefs == null) {
                throw new IOException("Missing preferences section in backup manifest");
            }

            boolean serviceEnabled = prefs.optBoolean(Preferences.KEY_SERVICE_ENABLED, false);
            boolean automationPaused = prefs.optBoolean(Preferences.KEY_AUTOMATION_PAUSED, !serviceEnabled);
            double sunLat = prefs.has(Preferences.KEY_SUN_LAT) && !prefs.isNull(Preferences.KEY_SUN_LAT)
                    ? prefs.optDouble(Preferences.KEY_SUN_LAT, Double.NaN)
                    : Double.NaN;
            double sunLon = prefs.has(Preferences.KEY_SUN_LON) && !prefs.isNull(Preferences.KEY_SUN_LON)
                    ? prefs.optDouble(Preferences.KEY_SUN_LON, Double.NaN)
                    : Double.NaN;

            return new BackupPayload(
                    schemaVersion,
                    root.optString("appVersion", ""),
                    root.optLong("exportedAt", 0L),
                    root.optBoolean("includeWallpapers", false),
                    root.optInt("wallpaperCount", 0),
                    serviceEnabled,
                    prefs.optString(Preferences.KEY_SERVICE_MODE, Preferences.MODE_THEME),
                    prefs.optInt(Preferences.KEY_SCHEDULE_START, 1140),
                    prefs.optInt(Preferences.KEY_SCHEDULE_END, 420),
                    prefs.optBoolean(Preferences.KEY_APPLY_HOME_ENABLED, true),
                    prefs.optBoolean(Preferences.KEY_APPLY_LOCK_ENABLED, true),
                    prefs.optBoolean(Preferences.KEY_WAIT_FOR_SCREEN_OFF, false),
                    automationPaused,
                    prefs.optBoolean("update_include_prereleases", true),
                    prefs.optBoolean(Preferences.KEY_FOLDABLE_SEPARATE_DISPLAYS, false),
                    sunLat,
                    sunLon,
                    prefs.optString(Preferences.KEY_SUN_LOCATION_LABEL, ""),
                    prefs.optInt(Preferences.KEY_SUNRISE_OFFSET_MIN, 0),
                    prefs.optInt(Preferences.KEY_SUNSET_OFFSET_MIN, 0),
                    prefs.optBoolean(Preferences.KEY_POWER_SAVE_DARK_MODE, false),
                    prefs.optBoolean(Preferences.KEY_STATIC_ONLY_MODE, false)
            );
        } catch (JSONException e) {
            throw new IOException("Malformed backup manifest JSON", e);
        }
    }

    /**
     * Pure JVM-testable core ZIP writer used by both Android SAF export and unit tests.
     */
    public static int writeBackupZip(@NonNull OutputStream out,
                                     @NonNull BackupPayload payload,
                                     @Nullable File filesDir,
                                     boolean includeWallpapers) throws IOException {
        Map<String, File> toInclude = new HashMap<>();
        if (includeWallpapers && filesDir != null && filesDir.isDirectory()) {
            for (String fileName : WallpaperUtil.ALL_BACKUP_WALLPAPER_FILENAMES) {
                File f = new File(filesDir, fileName);
                if (f.exists() && f.isFile() && f.length() > 0 && f.length() <= MAX_SINGLE_WALLPAPER_BYTES) {
                    toInclude.put(fileName, f);
                }
            }
        }

        BackupPayload finalPayload = new BackupPayload(
                payload.schemaVersion, payload.appVersion, payload.exportedAtMs,
                includeWallpapers, toInclude.size(),
                payload.serviceEnabled, payload.serviceMode,
                payload.scheduleStart, payload.scheduleEnd,
                payload.applyHomeEnabled, payload.applyLockEnabled,
                payload.waitForScreenOff, payload.automationPaused,
                payload.includePrereleases, payload.foldableSeparateDisplays,
                payload.sunLat, payload.sunLon, payload.sunLocationLabel,
                payload.sunriseOffsetMin, payload.sunsetOffsetMin,
                payload.powerSaveDarkMode, payload.staticOnlyMode);

        String manifestJson;
        try {
            manifestJson = serializeManifestJson(finalPayload);
        } catch (JSONException e) {
            throw new IOException("Failed to serialize backup manifest", e);
        }

        try (ZipOutputStream zos = new ZipOutputStream(out)) {
            ZipEntry manifestEntry = new ZipEntry(MANIFEST_ENTRY_NAME);
            zos.putNextEntry(manifestEntry);
            zos.write(manifestJson.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            byte[] buffer = new byte[16384];
            for (Map.Entry<String, File> entry : toInclude.entrySet()) {
                ZipEntry zipEntry = new ZipEntry(WALLPAPERS_DIR_PREFIX + entry.getKey());
                zos.putNextEntry(zipEntry);
                try (FileInputStream fis = new FileInputStream(entry.getValue())) {
                    int read;
                    while ((read = fis.read(buffer)) != -1) {
                        zos.write(buffer, 0, read);
                    }
                }
                zos.closeEntry();
            }
            zos.finish();
        }
        return toInclude.size();
    }

    /**
     * Pure JVM-testable ZIP inspection that validates Zip Slip safety, size caps, and manifest schema
     * without writing anything to disk.
     */
    public static BackupSummary inspectBackupZip(@NonNull InputStream inputStream) throws IOException {
        BackupPayload payload = null;
        int wallpaperCount = 0;
        int entryCount = 0;
        long totalBytes = 0L;

        try (ZipInputStream zis = new ZipInputStream(inputStream)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new IOException("Backup archive exceeds maximum entry count");
                }
                String name = entry.getName();
                if (!isSafeZipEntryPath(name)) {
                    throw new SecurityException("Unsafe ZIP entry path rejected: " + name);
                }
                if (entry.isDirectory()) {
                    zis.closeEntry();
                    continue;
                }

                if (MANIFEST_ENTRY_NAME.equals(name)) {
                    byte[] bytes = readBoundedBytes(zis, MAX_MANIFEST_BYTES);
                    totalBytes += bytes.length;
                    if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                        throw new IOException("Backup archive exceeds total size limit");
                    }
                    payload = parseManifestJson(new String(bytes, StandardCharsets.UTF_8));
                } else if (name.startsWith(WALLPAPERS_DIR_PREFIX)) {
                    String fileName = name.substring(WALLPAPERS_DIR_PREFIX.length());
                    if (isAllowedWallpaperFileName(fileName)) {
                        long skipped = countBoundedBytes(zis, MAX_SINGLE_WALLPAPER_BYTES);
                        totalBytes += skipped;
                        if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                            throw new IOException("Backup archive exceeds total size limit");
                        }
                        if (skipped > 0) {
                            wallpaperCount++;
                        }
                    }
                }
                zis.closeEntry();
            }
        }

        if (payload == null) {
            throw new IOException("Backup archive is missing " + MANIFEST_ENTRY_NAME);
        }
        return new BackupSummary(payload, wallpaperCount);
    }

    /**
     * Pure JVM-testable ZIP extractor enforcing Zip Slip protection, size caps, allowlisted filenames,
     * and atomic temporary-file replacement into targetFilesDir.
     */
    public static BackupSummary extractBackupZip(@NonNull InputStream inputStream,
                                                 @NonNull File targetFilesDir) throws IOException {
        if (!targetFilesDir.exists() && !targetFilesDir.mkdirs()) {
            throw new IOException("Unable to create target directory");
        }

        BackupPayload payload = null;
        int entryCount = 0;
        long totalBytes = 0L;
        Map<File, File> stagedSwaps = new HashMap<>();

        try (ZipInputStream zis = new ZipInputStream(inputStream)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new IOException("Backup archive exceeds maximum entry count");
                }
                String name = entry.getName();
                if (!isSafeZipEntryPath(name)) {
                    throw new SecurityException("Unsafe ZIP entry path rejected: " + name);
                }
                if (entry.isDirectory()) {
                    zis.closeEntry();
                    continue;
                }

                if (MANIFEST_ENTRY_NAME.equals(name)) {
                    byte[] bytes = readBoundedBytes(zis, MAX_MANIFEST_BYTES);
                    totalBytes += bytes.length;
                    if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                        throw new IOException("Backup archive exceeds total size limit");
                    }
                    payload = parseManifestJson(new String(bytes, StandardCharsets.UTF_8));
                } else if (name.startsWith(WALLPAPERS_DIR_PREFIX)) {
                    String fileName = name.substring(WALLPAPERS_DIR_PREFIX.length());
                    if (!isAllowedWallpaperFileName(fileName)) {
                        zis.closeEntry();
                        continue;
                    }
                    File targetFile = resolveSafeChildFile(targetFilesDir, fileName);
                    File tempFile = resolveSafeChildFile(targetFilesDir, fileName + ".restore.tmp");
                    if (targetFile == null || tempFile == null) {
                        throw new SecurityException("Resolved path escaped target directory: " + name);
                    }
                    long written = copyBoundedToFile(zis, tempFile, MAX_SINGLE_WALLPAPER_BYTES);
                    totalBytes += written;
                    if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                        //noinspection ResultOfMethodCallIgnored
                        tempFile.delete();
                        throw new IOException("Backup archive exceeds total size limit");
                    }
                    if (written > 0) {
                        stagedSwaps.put(tempFile, targetFile);
                    } else {
                        //noinspection ResultOfMethodCallIgnored
                        tempFile.delete();
                    }
                }
                zis.closeEntry();
            }

            if (payload == null) {
                throw new IOException("Backup archive is missing " + MANIFEST_ENTRY_NAME);
            }

            // Atomically commit staged wallpapers only after the entire archive & manifest passed validation.
            int restoredCount = 0;
            for (Map.Entry<File, File> swap : stagedSwaps.entrySet()) {
                File tmp = swap.getKey();
                File dst = swap.getValue();
                if (!tmp.renameTo(dst)) {
                    if (dst.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        dst.delete();
                    }
                    if (!tmp.renameTo(dst)) {
                        throw new IOException("Failed to atomically swap restored file " + dst.getName());
                    }
                }
                restoredCount++;
            }
            stagedSwaps.clear();
            return new BackupSummary(payload, restoredCount);
        } catch (IOException | SecurityException e) {
            for (File tmp : stagedSwaps.keySet()) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            throw e;
        }
    }

    public static void exportBackupAsync(@NonNull Context context,
                                         @NonNull Uri destinationUri,
                                         boolean includeWallpapers,
                                         @Nullable ExportCallback callback) {
        final Context appContext = context.getApplicationContext();
        BACKUP_EXECUTOR.execute(() -> {
            try {
                Preferences prefs = new Preferences(appContext);
                BackupPayload payload = new BackupPayload(
                        SCHEMA_VERSION,
                        BuildConfig.VERSION_NAME,
                        System.currentTimeMillis(),
                        includeWallpapers,
                        0,
                        prefs.isEnabled(),
                        prefs.getServiceMode(),
                        prefs.getScheduleStart(),
                        prefs.getScheduleEnd(),
                        prefs.isApplyHomeEnabled(),
                        prefs.isApplyLockEnabled(),
                        prefs.isWaitForScreenOff(),
                        prefs.isAutomationPaused(),
                        prefs.isIncludePrereleases(),
                        prefs.isFoldableSeparateDisplays(),
                        prefs.getSunLat(),
                        prefs.getSunLon(),
                        prefs.getSunLocationLabel(),
                        prefs.getSunriseOffsetMin(),
                        prefs.getSunsetOffsetMin(),
                        prefs.isPowerSaveDarkMode(),
                        prefs.isStaticOnlyMode()
                );

                OutputStream os = appContext.getContentResolver().openOutputStream(destinationUri);
                if (os == null) {
                    throw new IOException("Unable to open destination URI for writing");
                }
                int count = writeBackupZip(os, payload, appContext.getFilesDir(), includeWallpapers);
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onSuccess(count));
                }
            } catch (Exception e) {
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onError(e));
                }
            }
        });
    }

    public static void inspectBackupAsync(@NonNull Context context,
                                          @NonNull Uri sourceUri,
                                          @Nullable InspectCallback callback) {
        final Context appContext = context.getApplicationContext();
        BACKUP_EXECUTOR.execute(() -> {
            try (InputStream is = appContext.getContentResolver().openInputStream(sourceUri)) {
                if (is == null) {
                    throw new IOException("Unable to open backup URI for reading");
                }
                BackupSummary summary = inspectBackupZip(is);
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onSuccess(summary));
                }
            } catch (Exception e) {
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onError(e));
                }
            }
        });
    }

    public static void importBackupAsync(@NonNull Context context,
                                         @NonNull Uri sourceUri,
                                         @Nullable RestoreCallback callback) {
        final Context appContext = context.getApplicationContext();
        BACKUP_EXECUTOR.execute(() -> {
            try (InputStream is = appContext.getContentResolver().openInputStream(sourceUri)) {
                if (is == null) {
                    throw new IOException("Unable to open backup URI for reading");
                }
                BackupSummary restored = extractBackupZip(is, appContext.getFilesDir());
                applyRestoredPreferences(appContext, restored.payload);
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onSuccess(restored.detectedWallpaperCount));
                }
            } catch (Exception e) {
                if (callback != null) {
                    MAIN_HANDLER.post(() -> callback.onError(e));
                }
            }
        });
    }

    private static void applyRestoredPreferences(Context appContext, BackupPayload p) {
        Preferences prefs = new Preferences(appContext);
        prefs.setServiceMode(p.serviceMode);
        prefs.setScheduleTime(p.scheduleStart, p.scheduleEnd);
        prefs.setSunLocation(p.sunLat, p.sunLon, p.sunLocationLabel);
        prefs.setSunOffsets(p.sunriseOffsetMin, p.sunsetOffsetMin);
        prefs.setApplyHomeEnabled(p.applyHomeEnabled);
        prefs.setApplyLockEnabled(p.applyLockEnabled);
        prefs.setWaitForScreenOff(p.waitForScreenOff);
        prefs.setPowerSaveDarkMode(p.powerSaveDarkMode);
        prefs.setStaticOnlyMode(p.staticOnlyMode);
        prefs.setIncludePrereleases(p.includePrereleases);
        prefs.setFoldableSeparateDisplays(p.foldableSeparateDisplays);
        prefs.setEnabled(p.serviceEnabled);
        prefs.clearManualDarkOverride();
        prefs.clearAllAppliedState();

        if (p.serviceEnabled) {
            if (prefs.changeWithTheme()) {
                TimeTrigger.stop(appContext);
            } else {
                TimeTrigger.scheduleAlarms(appContext);
            }
            TriggerUtil.applyNow(appContext, "manual");
        } else {
            TriggerUtil.stopAll(appContext);
        }
        DualWallpaperService.requestRefresh(appContext);
        DualWallpaperTileService.requestUpdate(appContext);
    }

    private static byte[] readBoundedBytes(InputStream is, long maxBytes) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        long total = 0L;
        int read;
        while ((read = is.read(buf)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new IOException("Entry exceeds max allowed size (" + maxBytes + " bytes)");
            }
            baos.write(buf, 0, read);
        }
        return baos.toByteArray();
    }

    private static long countBoundedBytes(InputStream is, long maxBytes) throws IOException {
        byte[] buf = new byte[8192];
        long total = 0L;
        int read;
        while ((read = is.read(buf)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new IOException("Entry exceeds max allowed size (" + maxBytes + " bytes)");
            }
        }
        return total;
    }

    private static long copyBoundedToFile(InputStream is, File destFile, long maxBytes) throws IOException {
        byte[] buf = new byte[16384];
        long total = 0L;
        try (FileOutputStream fos = new FileOutputStream(destFile)) {
            int read;
            while ((read = is.read(buf)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new IOException("Wallpaper entry exceeds max allowed size");
                }
                fos.write(buf, 0, read);
            }
            fos.flush();
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            destFile.delete();
            throw e;
        }
        return total;
    }
}
