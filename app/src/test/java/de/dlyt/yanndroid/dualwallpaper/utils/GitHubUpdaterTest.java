package de.dlyt.yanndroid.dualwallpaper.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class GitHubUpdaterTest {

    @Test
    public void isNewerVersion_semverComparisons() {
        assertTrue(GitHubUpdater.isNewerVersion("0.1.0", "v0.2.0"));
        assertTrue(GitHubUpdater.isNewerVersion("0.1.0", "0.1.1"));
        assertTrue(GitHubUpdater.isNewerVersion("0.1.0", "1.0.0"));
        assertTrue(GitHubUpdater.isNewerVersion("0.1.0-beta.1", "v0.1.0"));
        assertTrue(GitHubUpdater.isNewerVersion("0.1.0-alpha", "0.1.0-beta"));

        assertFalse(GitHubUpdater.isNewerVersion("0.1.0", "v0.1.0"));
        assertFalse(GitHubUpdater.isNewerVersion("0.2.0", "v0.1.9"));
        assertFalse(GitHubUpdater.isNewerVersion("0.1.0", "v0.1.0-rc1"));
        assertFalse(GitHubUpdater.isNewerVersion("0.1.0", ""));
        assertFalse(GitHubUpdater.isNewerVersion(null, "v0.2.0"));
    }

    @Test
    public void parseLatestRelease_respectsPrereleaseAndSkipsDrafts() {
        String sampleJson = "["
                + "{\"tag_name\":\"v0.3.0-draft\",\"draft\":true,\"prerelease\":true,\"html_url\":\"https://example.com/draft\"},"
                + "{\"tag_name\":\"v0.2.0-pre\",\"draft\":false,\"prerelease\":true,\"html_url\":\"https://example.com/pre\"},"
                + "{\"tag_name\":\"v0.1.5\",\"draft\":false,\"prerelease\":false,\"html_url\":\"https://example.com/stable\"}"
                + "]";

        GitHubUpdater.ReleaseInfo withPre = GitHubUpdater.parseLatestRelease(sampleJson, true);
        assertNotNull(withPre);
        assertEquals("v0.2.0-pre", withPre.tagName);
        assertEquals("https://example.com/pre", withPre.htmlUrl);
        assertTrue(withPre.prerelease);

        GitHubUpdater.ReleaseInfo stableOnly = GitHubUpdater.parseLatestRelease(sampleJson, false);
        assertNotNull(stableOnly);
        assertEquals("v0.1.5", stableOnly.tagName);
        assertEquals("https://example.com/stable", stableOnly.htmlUrl);
        assertFalse(stableOnly.prerelease);
    }

    @Test
    public void parseLatestRelease_handlesMalformedOrEmptyJson() {
        assertNull(GitHubUpdater.parseLatestRelease("", true));
        assertNull(GitHubUpdater.parseLatestRelease("[]", true));
        assertNull(GitHubUpdater.parseLatestRelease("{invalid", true));
    }
}
