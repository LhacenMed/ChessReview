package com.lhacenmed.chessreview.update.github

import com.lhacenmed.chessreview.update.ApkVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseTest {

    @Test
    fun `the release pipeline's APK is read as the arm64 variant, with its digest`() {
        // The name app/build.gradle.kts gives the release APK: what the app looks for in each release.
        assertEquals(ApkVariant.ARM64_V8A, ApkVariant.ofAssetName("chessreview-1.3.0-release-arm64-v8a.apk"))
        assertNull(ApkVariant.ofAssetName("chessreview-1.2.0-release.apk"))

        val releases = Release.listFromGitHub(
            """
            [
              {"tag_name": "v1.3.0-beta.1", "prerelease": true, "draft": false, "body": "Notes", "published_at": "2026-12-01T00:00:00Z",
               "html_url": "https://github.com/LhacenMed/ChessReview/releases/tag/v1.3.0-beta.1",
               "assets": [
                 {"name": "chessreview-1.3.0-beta.1-release-arm64-v8a.apk", "browser_download_url": "https://example.com/a.apk",
                  "size": 42, "digest": "sha256:ABCDEF"},
                 {"name": "version.json", "browser_download_url": "https://example.com/v.json", "size": 1}
               ]},
              {"tag_name": "v1.4.0", "draft": true, "assets": []}
            ]
            """,
        )
        val release = releases.single()
        assertEquals("1.3.0-beta.1", release.versionName)
        assertEquals(true, release.isPreRelease)
        val apk = release.apks.single()
        assertEquals(ApkVariant.ARM64_V8A, apk.variant)
        assertEquals(42L, apk.sizeBytes)
        assertEquals("abcdef", apk.sha256)
    }
}
