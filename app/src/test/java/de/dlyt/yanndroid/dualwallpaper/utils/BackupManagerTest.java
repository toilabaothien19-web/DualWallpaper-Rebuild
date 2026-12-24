package de.dlyt.yanndroid.dualwallpaper.utils;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import de.dlyt.yanndroid.dualwallpaper.Preferences;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class BackupManagerTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void serializeAndParseManifestJson_roundTripPreservesAllSettings() throws Exception {
        BackupManager.BackupPayload original = new BackupManager.BackupPayload(
                BackupManager.SCHEMA_VERSION,
                "0.3.0",
                1_765_000_000_000L,
                true,
                4,
                true,
                Preferences.MODE_TIME,
                1200,
                390,
                true,
                false,
                true,
                false,
                false,
                true
        );

        String json = BackupManager.serializeManifestJson(original);
        BackupManager.BackupPayload parsed = BackupManager.parseManifestJson(json);

        assertEquals(BackupManager.SCHEMA_VERSION, parsed.schemaVersion);
        assertEquals("0.3.0", parsed.appVersion);
        assertEquals(1_765_000_000_000L, parsed.exportedAtMs);
        assertTrue(parsed.includeWallpapers);
        assertEquals(4, parsed.wallpaperCount);
        assertTrue(parsed.serviceEnabled);
        assertEquals(Preferences.MODE_TIME, parsed.serviceMode);
        assertEquals(1200, parsed.scheduleStart);
        assertEquals(390, parsed.scheduleEnd);
        assertTrue(parsed.applyHomeEnabled);
        assertFalse(parsed.applyLockEnabled);
        assertTrue(parsed.waitForScreenOff);
        assertFalse(parsed.automationPaused);
        assertFalse(parsed.includePrereleases);
        assertTrue(parsed.foldableSeparateDisplays);
    }

    @Test
    public void parseManifestJson_rejectsMalformedOrUnsupportedSchema() {
        String[] invalidSamples = new String[]{
                null,
                "",
                "{not-json",
                "{}",
                "{\"schemaVersion\":99,\"preferences\":{}}",
                "{\"schemaVersion\":1}"
        };
        for (String sample : invalidSamples) {
            try {
                BackupManager.parseManifestJson(sample);
                fail("Expected IOException for manifest: " + sample);
            } catch (IOException expected) {
                // Expected
            }
        }
    }

    @Test
    public void isSafeZipEntryPath_blocksZipSlipTraversalAndAbsolutePaths() throws Exception {
        assertTrue(BackupManager.isSafeZipEntryPath("backup_manifest.json"));
        assertTrue(BackupManager.isSafeZipEntryPath("wallpapers/wallpaper_home_light"));

        assertFalse(BackupManager.isSafeZipEntryPath(null));
        assertFalse(BackupManager.isSafeZipEntryPath(""));
        assertFalse(BackupManager.isSafeZipEntryPath("../evil.txt"));
        assertFalse(BackupManager.isSafeZipEntryPath("wallpapers/../../evil.txt"));
        assertFalse(BackupManager.isSafeZipEntryPath("/etc/passwd"));
        assertFalse(BackupManager.isSafeZipEntryPath("\\windows\\system32"));
        assertFalse(BackupManager.isSafeZipEntryPath("wallpapers\\wallpaper_home_light"));
        assertFalse(BackupManager.isSafeZipEntryPath("C:evil.txt"));

        File root = tempFolder.newFolder("safe_root");
        assertNotNull(BackupManager.resolveSafeChildFile(root, "wallpaper_home_light"));
        assertNull(BackupManager.resolveSafeChildFile(root, "../escape"));
        assertNull(BackupManager.resolveSafeChildFile(root, "sub/file"));
    }

    @Test
    public void writeInspectAndExtractBackupZip_roundTripWithWallpapers() throws Exception {
        File srcDir = tempFolder.newFolder("src_files");
        byte[] homeLightBytes = new byte[]{1, 2, 3, 4, 5, 6, 7, 8};
        byte[] lockDarkBytes = new byte[]{9, 10, 11, 12, 13, 14};
        try (FileOutputStream fos = new FileOutputStream(new File(srcDir, "wallpaper_home_light"))) {
            fos.write(homeLightBytes);
        }
        try (FileOutputStream fos = new FileOutputStream(new File(srcDir, "wallpaper_lock_dark"))) {
            fos.write(lockDarkBytes);
        }
        // Unrelated file should NOT be exported
        try (FileOutputStream fos = new FileOutputStream(new File(srcDir, "unrelated.tmp"))) {
            fos.write(new byte[]{42, 42});
        }

        BackupManager.BackupPayload payload = new BackupManager.BackupPayload(
                BackupManager.SCHEMA_VERSION, "0.3.0", 1_765_000_000_000L, true, 0,
                true, Preferences.MODE_THEME, 1140, 420, true, true, true, false, true, false);

        ByteArrayOutputStream zipOut = new ByteArrayOutputStream();
        int exported = BackupManager.writeBackupZip(zipOut, payload, srcDir, true);
        assertEquals(2, exported);
        byte[] archiveBytes = zipOut.toByteArray();

        // Inspect archive
        BackupManager.BackupSummary inspected = BackupManager.inspectBackupZip(new ByteArrayInputStream(archiveBytes));
        assertEquals(2, inspected.detectedWallpaperCount);
        assertEquals("0.3.0", inspected.payload.appVersion);
        assertTrue(inspected.payload.waitForScreenOff);

        // Extract archive into clean folder
        File dstDir = tempFolder.newFolder("dst_files");
        BackupManager.BackupSummary restored = BackupManager.extractBackupZip(new ByteArrayInputStream(archiveBytes), dstDir);
        assertEquals(2, restored.detectedWallpaperCount);
        assertArrayEquals(homeLightBytes, Files.readAllBytes(new File(dstDir, "wallpaper_home_light").toPath()));
        assertArrayEquals(lockDarkBytes, Files.readAllBytes(new File(dstDir, "wallpaper_lock_dark").toPath()));
        assertFalse(new File(dstDir, "unrelated.tmp").exists());
    }

    @Test
    public void extractBackupZip_blocksMaliciousZipSlipArchive() throws Exception {
        ByteArrayOutputStream maliciousZip = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(maliciousZip)) {
            zos.putNextEntry(new ZipEntry("../pwned.txt"));
            zos.write("malicious".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        File dstDir = tempFolder.newFolder("zip_slip_target");
        try {
            BackupManager.extractBackupZip(new ByteArrayInputStream(maliciousZip.toByteArray()), dstDir);
            fail("Expected SecurityException for Zip Slip entry");
        } catch (SecurityException expected) {
            assertFalse(new File(dstDir.getParentFile(), "pwned.txt").exists());
        }
    }

    @Test
    public void inspectBackupZip_rejectsArchiveMissingManifest() throws Exception {
        ByteArrayOutputStream zipNoManifest = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipNoManifest)) {
            zos.putNextEntry(new ZipEntry("wallpapers/wallpaper_home_light"));
            zos.write(new byte[]{1, 2, 3});
            zos.closeEntry();
        }

        try {
            BackupManager.inspectBackupZip(new ByteArrayInputStream(zipNoManifest.toByteArray()));
            fail("Expected IOException when manifest is missing");
        } catch (IOException expected) {
            // Expected
        }
    }

    @Test
    public void serializeAndParseManifestJson_roundTripsSunPowerSaveAndStaticOnlyKeys() throws Exception {
        BackupManager.BackupPayload original = new BackupManager.BackupPayload(
                BackupManager.SCHEMA_VERSION,
                "0.3.0",
                1_766_000_000_000L,
                false,
                0,
                true,
                Preferences.MODE_SUN,
                1140,
                420,
                true,
                true,
                true,
                false,
                true,
                false,
                21.0285,
                105.8542,
                "Hà Nội",
                -15,
                20,
                true,
                true
        );

        String json = BackupManager.serializeManifestJson(original);
        BackupManager.BackupPayload parsed = BackupManager.parseManifestJson(json);

        assertEquals(Preferences.MODE_SUN, parsed.serviceMode);
        assertEquals(21.0285, parsed.sunLat, 0.0001);
        assertEquals(105.8542, parsed.sunLon, 0.0001);
        assertEquals("Hà Nội", parsed.sunLocationLabel);
        assertEquals(-15, parsed.sunriseOffsetMin);
        assertEquals(20, parsed.sunsetOffsetMin);
        assertTrue(parsed.powerSaveDarkMode);
        assertTrue(parsed.staticOnlyMode);
    }

    @Test
    public void parseManifestJson_olderV1ManifestWithoutNewKeysUsesSafeDefaults() throws Exception {
        String olderJson = "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"appVersion\": \"0.3.0-b16\",\n"
                + "  \"exportedAt\": 1765000000000,\n"
                + "  \"preferences\": {\n"
                + "    \"service_enabled\": true,\n"
                + "    \"service_mode\": \"0\"\n"
                + "  }\n"
                + "}";

        BackupManager.BackupPayload parsed = BackupManager.parseManifestJson(olderJson);
        assertTrue(Double.isNaN(parsed.sunLat));
        assertTrue(Double.isNaN(parsed.sunLon));
        assertEquals("", parsed.sunLocationLabel);
        assertEquals(0, parsed.sunriseOffsetMin);
        assertEquals(0, parsed.sunsetOffsetMin);
        assertFalse(parsed.powerSaveDarkMode);
        assertFalse(parsed.staticOnlyMode);
    }
}
