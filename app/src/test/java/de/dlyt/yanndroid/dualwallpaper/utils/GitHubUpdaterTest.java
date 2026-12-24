package de.dlyt.yanndroid.dualwallpaper.utils;

import org.json.JSONArray;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class GitHubUpdaterTest {

    @Test
    public void repositoryUrls_matchCanonicalRepository() {
        assertEquals("https://github.com/toilabaothien19-web/DualWallpaper-Rebuild", GitHubUpdater.REPO_URL);
        assertEquals("https://github.com/toilabaothien19-web/DualWallpaper-Rebuild/releases", GitHubUpdater.RELEASES_PAGE_URL);
    }

    @Test
    public void isNewerVersion_semverComparisons() {
        assertTrue(GitHubUpdater.isNewerVersion("0.1.0", "v0.2.0"));
        assertTrue(GitHubUpdater.isNewerVersion("0.1.0", "0.1.1"));
        assertTrue(GitHubUpdater.isNewerVersion("0.1.0", "1.0.0"));
        assertTrue(GitHubUpdater.isNewerVersion("0.1.0-beta.1", "v0.1.0"));
        assertTrue(GitHubUpdater.isNewerVersion("0.1.0-alpha", "0.1.0-beta"));
        assertTrue(GitHubUpdater.isNewerVersion("0.1.0", "v0.2.0-beta.1"));

        assertFalse(GitHubUpdater.isNewerVersion("0.1.0", "v0.1.0"));
        assertFalse(GitHubUpdater.isNewerVersion("0.2.0", "v0.1.9"));
        assertFalse(GitHubUpdater.isNewerVersion("0.1.0", "v0.1.0-rc1"));
        assertFalse(GitHubUpdater.isNewerVersion("0.1.0", ""));
        assertFalse(GitHubUpdater.isNewerVersion(null, "v0.2.0"));
    }

    @Test
    public void isNewerVersion_ignoresInternalCiBuildSuffix() {
        assertEquals("0.2.0", GitHubUpdater.stripInternalBuildSuffix("0.2.0-b13"));
        assertEquals("0.2.0-beta.1", GitHubUpdater.stripInternalBuildSuffix("0.2.0-beta.1-b5"));
        assertEquals("0.2.0", GitHubUpdater.stripInternalBuildSuffix("0.2.0"));

        // CI debug builds must NOT falsely report an update to the same base release tag
        assertFalse(GitHubUpdater.isNewerVersion("0.2.0-b13", "v0.2.0"));
        assertFalse(GitHubUpdater.isNewerVersion("0.2.0-b13", "0.2.0"));
        assertFalse(GitHubUpdater.isNewerVersion("0.2.0-b13", "v0.2.0-beta.1"));
        assertFalse(GitHubUpdater.isNewerVersion("0.3.0-b14", "v0.2.0"));

        // Strictly newer versions must still trigger update notifications
        assertTrue(GitHubUpdater.isNewerVersion("0.2.0-b13", "v0.2.1"));
        assertTrue(GitHubUpdater.isNewerVersion("0.2.0-b13", "v0.3.0"));
        assertTrue(GitHubUpdater.isNewerVersion("0.2.0-b13", "v0.3.0-beta.1"));
    }

    @Test
    public void shouldNotifyUpdate_respectsIgnoredVersionTag() {
        assertTrue(GitHubUpdater.shouldNotifyUpdate("0.1.0", "v0.2.0", ""));
        assertTrue(GitHubUpdater.shouldNotifyUpdate("0.1.0", "v0.2.0", null));
        assertTrue(GitHubUpdater.shouldNotifyUpdate("0.1.0", "v0.2.0", "v0.1.5"));

        // Exact or v-prefixed ignored tag suppresses notification
        assertFalse(GitHubUpdater.shouldNotifyUpdate("0.1.0", "v0.2.0", "v0.2.0"));
        assertFalse(GitHubUpdater.shouldNotifyUpdate("0.1.0", "v0.2.0", "0.2.0"));
        assertFalse(GitHubUpdater.shouldNotifyUpdate("0.1.0", "0.2.0-beta.1", "V0.2.0-beta.1"));

        // Not newer -> never notify even if ignoredTag is empty
        assertFalse(GitHubUpdater.shouldNotifyUpdate("0.2.0", "v0.2.0", ""));
    }

    @Test
    public void isCacheFresh_enforces12HourTtl() {
        long t0 = 1_700_000_000_000L;
        assertFalse(GitHubUpdater.isCacheFresh(0L, t0));
        assertTrue(GitHubUpdater.isCacheFresh(t0, t0 + 1000L));
        assertTrue(GitHubUpdater.isCacheFresh(t0, t0 + GitHubUpdater.CACHE_TTL_MS - 1L));
        assertFalse(GitHubUpdater.isCacheFresh(t0, t0 + GitHubUpdater.CACHE_TTL_MS));
        assertFalse(GitHubUpdater.isCacheFresh(t0 + 1000L, t0)); // clock moved backwards
    }

    @Test
    public void selectApkAssetUrl_picksApkAndIgnoresZipAndAab() throws Exception {
        JSONArray assets = new JSONArray("["
                + "{\"name\":\"DualWallpaper-v0.2.0-debug.zip\",\"browser_download_url\":\"https://example.com/app.zip\"},"
                + "{\"name\":\"DualWallpaper-v0.2.0.aab\",\"browser_download_url\":\"https://example.com/app.aab\"},"
                + "{\"name\":\"DualWallpaper-v0.2.0-release-unsigned.apk\",\"browser_download_url\":\"https://example.com/unsigned.apk\"},"
                + "{\"name\":\"DualWallpaper-v0.2.0-debug.apk\",\"browser_download_url\":\"https://example.com/debug.apk\"},"
                + "{\"name\":\"DualWallpaper-v0.2.0.apk\",\"browser_download_url\":\"https://example.com/signed.apk\"}"
                + "]");
        assertEquals("https://example.com/signed.apk", GitHubUpdater.selectApkAssetUrl(assets));

        JSONArray debugAndUnsigned = new JSONArray("["
                + "{\"name\":\"DualWallpaper-v0.2.0-release-unsigned.apk\",\"browser_download_url\":\"https://example.com/unsigned.apk\"},"
                + "{\"name\":\"DualWallpaper-v0.2.0-debug.apk\",\"browser_download_url\":\"https://example.com/debug.apk\"}"
                + "]");
        assertEquals("https://example.com/debug.apk", GitHubUpdater.selectApkAssetUrl(debugAndUnsigned));

        JSONArray nonApkOnly = new JSONArray("["
                + "{\"name\":\"DualWallpaper-v0.2.0.zip\",\"browser_download_url\":\"https://example.com/app.zip\"},"
                + "{\"name\":\"DualWallpaper-v0.2.0.aab\",\"browser_download_url\":\"https://example.com/app.aab\"}"
                + "]");
        assertNull(GitHubUpdater.selectApkAssetUrl(nonApkOnly));
    }

    @Test
    public void parseLatestRelease_respectsPrereleaseSkipsDraftsAndExtractsApkAndNotes() {
        String sampleJson = "["
                + "{\"tag_name\":\"v0.3.0-draft\",\"draft\":true,\"prerelease\":true,\"html_url\":\"https://example.com/draft\",\"body\":\"Draft\",\"assets\":[]},"
                + "{\"tag_name\":\"v0.2.0-beta.1\",\"draft\":false,\"prerelease\":true,\"html_url\":\"https://example.com/pre\",\"body\":\"Beta changelog\",\"assets\":["
                + "  {\"name\":\"DualWallpaper-v0.2.0-beta.1.zip\",\"browser_download_url\":\"https://example.com/pre.zip\"},"
                + "  {\"name\":\"DualWallpaper-v0.2.0-beta.1.apk\",\"browser_download_url\":\"https://example.com/pre.apk\"}"
                + "]},"
                + "{\"tag_name\":\"v0.1.5\",\"draft\":false,\"prerelease\":false,\"html_url\":\"https://example.com/stable\",\"body\":\"Stable fixes\",\"assets\":["
                + "  {\"name\":\"DualWallpaper-v0.1.5.aab\",\"browser_download_url\":\"https://example.com/stable.aab\"},"
                + "  {\"name\":\"DualWallpaper-v0.1.5.apk\",\"browser_download_url\":\"https://example.com/stable.apk\"}"
                + "]}"
                + "]";

        GitHubUpdater.ReleaseInfo withPre = GitHubUpdater.parseLatestRelease(sampleJson, true);
        assertNotNull(withPre);
        assertEquals("v0.2.0-beta.1", withPre.tagName);
        assertEquals("https://example.com/pre", withPre.htmlUrl);
        assertEquals("https://example.com/pre.apk", withPre.apkDownloadUrl);
        assertEquals("Beta changelog", withPre.releaseNotes);
        assertTrue(withPre.prerelease);

        GitHubUpdater.ReleaseInfo stableOnly = GitHubUpdater.parseLatestRelease(sampleJson, false);
        assertNotNull(stableOnly);
        assertEquals("v0.1.5", stableOnly.tagName);
        assertEquals("https://example.com/stable", stableOnly.htmlUrl);
        assertEquals("https://example.com/stable.apk", stableOnly.apkDownloadUrl);
        assertEquals("Stable fixes", stableOnly.releaseNotes);
        assertFalse(stableOnly.prerelease);
    }

    @Test
    public void parseLatestRelease_handlesMalformedOrEmptyJson() {
        assertNull(GitHubUpdater.parseLatestRelease("", true));
        assertNull(GitHubUpdater.parseLatestRelease("[]", true));
        assertNull(GitHubUpdater.parseLatestRelease("{invalid", true));
    }
}
