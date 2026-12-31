package com.kvtube.android.data.local

/**
 * Central thumbnail router — standalone direct YouTube CDN mode (zero Invidious proxy).
 */
object ThumbnailRouter {

    @Volatile
    var serverBase: String = ""

    @Volatile
    var isGateway: Boolean = false

    fun setServer(url: String, gateway: Boolean = false) {
        var s = url.trim().trimEnd('/')
        if (s.isNotBlank() && !s.startsWith("http://") && !s.startsWith("https://")) {
            s = "https://$s"
        }
        serverBase = s
        isGateway = gateway
    }

    fun setGatewayMode(gateway: Boolean) {
        isGateway = gateway
    }

    /** Direct YouTube CDN poster image for a video id. */
    fun video(id: String, quality: String = "hqdefault"): String {
        if (id.isBlank()) return ""
        return "https://i.ytimg.com/vi/$id/$quality.jpg"
    }

    /** Returns direct thumbnail URLs untouched (upgrades protocol-relative // to https://). */
    fun route(url: String, videoId: String): String {
        val u = url.trim()
        if (u.isBlank()) return if (videoId.isNotBlank()) video(videoId) else ""
        if (u.startsWith("//")) return "https:$u"
        if (u.contains("/api/invidious/vi/") && videoId.isNotBlank()) return video(videoId)
        return u
    }
}
