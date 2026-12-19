package com.firmwarejourney.app.domain.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GitHubUpdateCheckerTest {

    @Test
    fun `semantic version comparison detects newer versions accurately`() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.1.0", "1.0.9"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("0.9.9", "1.0.0"))
    }

    @Test
    fun `parseReleaseIfNewer prefers release APK and rejects untrusted URLs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val checker = GitHubUpdateChecker(context)

        val validJson = """
            {
              "tag_name": "v1.1.0",
              "html_url": "https://github.com/charan50-max/N-Journey/releases/tag/v1.1.0",
              "body": "Bug fixes",
              "assets": [
                {
                  "name": "N-Journey-v1.1.0-release.apk",
                  "browser_download_url": "https://github.com/charan50-max/N-Journey/releases/download/v1.1.0/N-Journey-v1.1.0-release.apk"
                }
              ]
            }
        """.trimIndent()

        val update = checker.parseReleaseIfNewer(validJson, "1.0.0")
        assertNotNull(update)
        assertEquals("1.1.0", update!!.latestVersion)
        assertTrue(update.downloadUrl.endsWith("N-Journey-v1.1.0-release.apk"))

        // Same version returns null
        assertNull(checker.parseReleaseIfNewer(validJson, "1.1.0"))

        // Untrusted domain is rejected
        val maliciousJson = """
            {
              "tag_name": "v9.9.9",
              "html_url": "https://evil.example.com/fake.apk",
              "assets": [
                {
                  "name": "evil.apk",
                  "browser_download_url": "https://evil.example.com/evil.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(checker.parseReleaseIfNewer(maliciousJson, "1.0.0"))
    }
}
