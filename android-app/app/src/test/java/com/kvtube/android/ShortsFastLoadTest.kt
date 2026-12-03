package com.kvtube.android

import com.kvtube.android.data.api.KVApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShortsFastLoadTest {

    @Test
    fun `buildDirectShortStreamUrl builds gateway and invidious urls without metadata roundtrip`() {
        assertEquals(
            "https://u.khoavo.vndns.net/api/invidious/latest_version?id=VkvJFAjoxv0&itag=18",
            KVApi.buildDirectShortStreamUrl("https://u.khoavo.vndns.net/", true, "VkvJFAjoxv0")
        )
        assertEquals(
            "https://invidious.example.com/latest_version?id=VkvJFAjoxv0&itag=18&local=true",
            KVApi.buildDirectShortStreamUrl("https://invidious.example.com/", false, "VkvJFAjoxv0")
        )
        assertNull(KVApi.buildDirectShortStreamUrl("", true, "VkvJFAjoxv0"))
        assertNull(KVApi.buildDirectShortStreamUrl("https://u.khoavo.vndns.net", true, ""))
    }
}
