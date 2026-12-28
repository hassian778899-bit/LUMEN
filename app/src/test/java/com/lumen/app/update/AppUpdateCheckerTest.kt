package com.lumen.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun isNewerVersion_comparesSemanticVersionsAccurately() {
        assertTrue(AppUpdateParser.isNewerVersion("1.0.0", "v1.0.1"))
        assertTrue(AppUpdateParser.isNewerVersion("1.0.0", "1.1.0"))
        assertTrue(AppUpdateParser.isNewerVersion("1.9.9", "v2.0.0"))
        assertTrue(AppUpdateParser.isNewerVersion("1.1.9", "1.2"))
        assertFalse(AppUpdateParser.isNewerVersion("1.0.0", "v1.0.0"))
        assertFalse(AppUpdateParser.isNewerVersion("1.2.0", "1.1.9"))
        assertFalse(AppUpdateParser.isNewerVersion("1.0.0", "invalid"))
    }

    @Test
    fun parseReleaseJson_prefersDirectApkAssetUrl() {
        val sampleJson = """
            {
              "tag_name": "v1.0.1",
              "html_url": "https://github.com/hassian778899-bit/LUMEN/releases/tag/v1.0.1",
              "body": "Fixed Wi-Fi endpoint display\nAdded torch strength slider.",
              "assets": [
                {
                  "name": "LUMEN-v1.0.1.apk",
                  "browser_download_url": "https://github.com/hassian778899-bit/LUMEN/releases/download/v1.0.1/LUMEN-v1.0.1.apk"
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateParser.parseReleaseJson(sampleJson)
        assertNotNull(release)
        assertEquals("v1.0.1", release!!.versionTag)
        assertEquals("1.0.1", release.normalizedVersion)
        assertTrue(release.isDirectApk)
        assertEquals(
            "https://github.com/hassian778899-bit/LUMEN/releases/download/v1.0.1/LUMEN-v1.0.1.apk",
            release.downloadUrl
        )
        assertTrue(release.releaseNotes.contains("Fixed Wi-Fi endpoint display"))
    }

    @Test
    fun parseReleaseJson_fallsBackToReleasePageWhenNoApkAsset() {
        val sampleJson = """
            {
              "tag_name": "v1.1.0",
              "html_url": "https://github.com/hassian778899-bit/LUMEN/releases/tag/v1.1.0",
              "body": "Release notes",
              "assets": []
            }
        """.trimIndent()

        val release = AppUpdateParser.parseReleaseJson(sampleJson)
        assertNotNull(release)
        assertFalse(release!!.isDirectApk)
        assertEquals("https://github.com/hassian778899-bit/LUMEN/releases/tag/v1.1.0", release.downloadUrl)
    }

    @Test
    fun parseReleaseJson_rejectsNonHttpsUrls() {
        val insecureJson = """
            {
              "tag_name": "v1.0.2",
              "html_url": "http://example.com/release",
              "body": "Insecure"
            }
        """.trimIndent()

        assertNull(AppUpdateParser.parseReleaseJson(insecureJson))
    }
}
