package com.kvtube.android

import com.kvtube.android.data.update.UpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {

    @Test
    fun `buildDownloadUrls prefers syno mirror before github fallback`() {
        val githubUrl = "https://github.com/vndangkhoa/kv-tube/releases/download/v1.12.5/kvtube-v1.12.5.apk"
        val urls = UpdateManager.buildDownloadUrls("kvtube-v1.12.5.apk", githubUrl)
        assertEquals(
            listOf(
                "https://syno.vndns.net/kvtube-v1.12.5.apk",
                githubUrl
            ),
            urls
        )
    }

    @Test
    fun `buildDownloadUrls ignores unsafe asset names and keeps github url`() {
        val githubUrl = "https://github.com/vndangkhoa/kv-tube/releases/download/v1.12.5/kvtube-v1.12.5.apk"
        assertEquals(listOf(githubUrl), UpdateManager.buildDownloadUrls("../bad.apk", githubUrl))
        assertEquals(listOf(githubUrl), UpdateManager.buildDownloadUrls("dir/bad.apk", githubUrl))
        assertEquals(listOf(githubUrl), UpdateManager.buildDownloadUrls("", githubUrl))
    }

    @Test
    fun `isApkHeader validates zip magic bytes and rejects html`() {
        val validApk = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        assertTrue(UpdateManager.isApkHeader(validApk, validApk.size))

        val htmlBytes = "<!DOCTYPE html>".toByteArray()
        assertFalse(UpdateManager.isApkHeader(htmlBytes, htmlBytes.size))

        assertFalse(UpdateManager.isApkHeader(byteArrayOf(0x50, 0x4B, 0x03), 3))
    }

    @Test
    fun `isNewerVersion compares semver correctly`() {
        assertTrue(UpdateManager.isNewerVersion("1.12.5", "1.12.4"))
        assertFalse(UpdateManager.isNewerVersion("1.12.4", "1.12.4"))
        assertFalse(UpdateManager.isNewerVersion("1.12.3", "1.12.4"))
    }
}
