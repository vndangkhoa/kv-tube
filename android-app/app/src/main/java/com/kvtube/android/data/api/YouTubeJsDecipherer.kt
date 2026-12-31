package com.kvtube.android.data.api

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class CipherRequest(
    val url: String = "",
    val s: String = "",
    val sp: String = "sig",
    val n: String = ""
)

data class CipherResult(
    val sig: String = "",
    val n: String = ""
)

/**
 * Deciphers YouTube `signatureCipher` (`s`) and throttling (`n`) parameters
 * inside an offscreen Android WebView running the exact current `tv-player-es6.js`
 * bundle fetched from `youtube.com/tv`.
 *
 * Unlike NewPipeExtractor's regex/Rhino parser (which breaks when YouTube ships
 * VM-obfuscated `base.js`), V8 executes the real player function directly in ~5ms.
 */
@Singleton
class YouTubeJsDecipherer @Inject constructor(
    @ApplicationContext private val context: Context?,
    private val json: Json,
    baseOkHttp: OkHttpClient
) {
    companion object {
        private const val TAG = "YtJsDecipherer"
        private const val TV_URL = "https://www.youtube.com/tv"
        private const val TV_BOOTSTRAP_UA =
            "Mozilla/5.0 (Linux armeabi-v7a; Android 7.1.2; Fire OS 6.0) Cobalt/22.lts.3.306369-gold (unlike Gecko) v8/8.8.278.8-jit gles Starboard/13, Amazon_ATV_mediatek8695_2019/NS6294 (Amazon, AFTMM, Wireless) com.amazon.firetv.youtube/22.3.r2.v66.0"
        private const val CACHE_TTL_MS = 6L * 60 * 60 * 1000
        private val JS_URL_REGEX = Regex(""""jsUrl":"([^"]+)"""")
        private val STS_REGEX = Regex("""signatureTimestamp[:=](\d+)""")
        private val NSIG_FN_REGEX = Regex(
            """(?:function\s+([a-zA-Z0-9_$]+)|([a-zA-Z0-9_$]+)\s*=\s*function)\s*\([a-zA-Z0-9_$]+,[a-zA-Z0-9_$]+="",[a-zA-Z0-9_$]+=""\)\{[a-zA-Z0-9_$]+=new [a-zA-Z0-9_$.]+\([^)]+\);[a-zA-Z0-9_$]+\.set\("alr","yes"\);"""
        )
    }

    private val http: OkHttpClient = baseOkHttp.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val loadMutex = Mutex()
    private val evalMutex = Mutex()

    @Volatile private var cachedJsUrl: String = ""
    @Volatile private var cachedSts: Int = 0
    @Volatile private var cachedHtml: String = ""
    @Volatile private var cachedAt: Long = 0L

    @Volatile private var webView: WebView? = null
    @Volatile private var loadedJsUrl: String = ""

    private suspend fun ensurePlayerScript(): Boolean = loadMutex.withLock {
        val now = System.currentTimeMillis()
        if (cachedHtml.isNotBlank() && cachedSts > 0 && now - cachedAt < CACHE_TTL_MS) {
            return@withLock true
        }
        return@withLock withContext(Dispatchers.IO) {
            runCatching {
                val htmlReq = Request.Builder()
                    .url(TV_URL)
                    .header("User-Agent", TV_BOOTSTRAP_UA)
                    .header("Accept-Language", "en-US")
                    .build()
                val tvHtml = http.newCall(htmlReq).execute().use { resp ->
                    if (!resp.isSuccessful) error("youtube.com/tv HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
                val jsPath = JS_URL_REGEX.find(tvHtml)?.groupValues?.getOrNull(1)
                    ?: error("jsUrl not found in youtube.com/tv")
                val jsUrl = if (jsPath.startsWith("http")) jsPath else "https://www.youtube.com$jsPath"
                if (jsUrl == cachedJsUrl && cachedHtml.isNotBlank()) {
                    cachedAt = now
                    return@runCatching true
                }
                val jsReq = Request.Builder()
                    .url(jsUrl)
                    .header("User-Agent", TV_BOOTSTRAP_UA)
                    .build()
                val js = http.newCall(jsReq).execute().use { resp ->
                    if (!resp.isSuccessful) error("tv player js HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
                val sts = STS_REGEX.find(js)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val m = NSIG_FN_REGEX.find(js) ?: error("nsig function not found in tv player js")
                val fnName = m.groupValues[1].ifBlank { m.groupValues[2] }
                if (fnName.isBlank()) error("empty nsig function name")

                val endMarker = listOf("}).call(this);", "})(_yt_player);", "})();")
                    .map { js.lastIndexOf(it) }
                    .firstOrNull { it > 0 }
                    ?: error("IIFE tail not found in tv player js")

                val injected = js.substring(0, endMarker) +
                    ";window.__kvNsigFn=$fnName;" +
                    js.substring(endMarker)

                cachedJsUrl = jsUrl
                cachedSts = sts
                cachedHtml = buildHarnessHtml(injected)
                cachedAt = System.currentTimeMillis()
                Log.i(TAG, "Loaded tv player js sts=$sts fn=$fnName")
                true
            }.onFailure {
                Log.w(TAG, "Failed to load tv player js: ${it.message}")
            }.getOrDefault(false)
        }
    }

    private fun buildHarnessHtml(playerScript: String): String {
        val safeScript = playerScript.replace("</script", "<\\/script")
        return """<!doctype html><html><head><meta charset="utf-8"></head><body>
<script>
window.__kvDecipherBatch = function(items) {
  var fn = window.__kvNsigFn;
  if (typeof fn !== 'function') return '[]';
  var nCache = new Map();
  var out = [];
  for (var i = 0; i < items.length; i++) {
    var it = items[i] || {};
    var nIn = it.n || '';
    var sIn = it.s || '';
    var sp = it.sp || 'sig';
    var sigOut = '';
    var nOut = '';
    try {
      var needN = !!nIn && !nCache.has(nIn);
      if (sIn || needN) {
        var mockUrl = 'https://ytjs.googlevideo.com/videoplayback?expire=1234567890&n=' + encodeURIComponent(nIn);
        var ctor = fn(mockUrl, sp, sIn);
        var proto = Object.getPrototypeOf(ctor);
        var props = Object.getOwnPropertyNames(proto);
        for (var j = 0; j < props.length; j++) {
          var p = props[j];
          if (p === 'constructor' || p === 'clone' || p === 'set' || p === 'get') continue;
          if (typeof ctor[p] === 'function') ctor[p]();
        }
        if (sIn) {
          var sr = ctor.get(sp);
          if (sr) sigOut = decodeURIComponent(sr);
        }
        if (nIn) {
          var nr = ctor.get('n');
          if (nr) {
            nOut = decodeURIComponent(nr);
            nCache.set(nIn, nOut);
          }
        }
      } else if (nIn && nCache.has(nIn)) {
        nOut = nCache.get(nIn) || '';
      }
    } catch (e) {}
    out.push({ sig: sigOut, n: nOut });
  }
  return JSON.stringify(out);
};
</script>
<script>$safeScript</script>
</body></html>"""
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun ensureWebViewReady(): WebView? {
        val ctx = context ?: return null
        if (!ensurePlayerScript()) return null
        val targetUrl = cachedJsUrl
        val html = cachedHtml
        val existing = webView
        if (existing != null && loadedJsUrl == targetUrl) return existing

        val ready = CompletableDeferred<Boolean>()
        val wv = withContext(Dispatchers.Main) {
            runCatching {
                existing?.destroy()
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.blockNetworkLoads = true
                    settings.domStorageEnabled = false
                    settings.databaseEnabled = false
                    settings.allowFileAccess = false
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (!ready.isCompleted) ready.complete(true)
                        }
                    }
                    loadDataWithBaseURL(TV_URL, html, "text/html", "UTF-8", null)
                }
            }.onFailure {
                Log.w(TAG, "WebView init failed: ${it.message}")
                if (!ready.isCompleted) ready.complete(false)
            }.getOrNull()
        } ?: return null

        val ok = withTimeoutOrNull(10_000L) { ready.await() } == true
        if (!ok) {
            withContext(Dispatchers.Main) { runCatching { wv.destroy() } }
            return null
        }
        webView = wv
        loadedJsUrl = targetUrl
        return wv
    }

    suspend fun getSignatureTimestamp(): Int {
        ensurePlayerScript()
        return cachedSts
    }

    suspend fun decipherBatch(items: List<CipherRequest>): List<CipherResult> {
        if (items.isEmpty()) return emptyList()
        if (context == null) return List(items.size) { CipherResult() }
        return evalMutex.withLock {
            val wv = ensureWebViewReady() ?: return@withLock List(items.size) { CipherResult() }
            val itemsJson = buildJsonArray {
                items.forEach { item ->
                    add(buildJsonObject {
                        put("url", item.url)
                        put("s", item.s)
                        put("sp", item.sp.ifBlank { "sig" })
                        put("n", item.n)
                    })
                }
            }.toString()
            val script = "window.__kvDecipherBatch($itemsJson)"

            val evalOut = withTimeoutOrNull(10_000L) {
                withContext(Dispatchers.Main) {
                    suspendCancellableCoroutine<String?> { cont ->
                        runCatching {
                            wv.evaluateJavascript(script) { value ->
                                if (cont.isActive) cont.resume(value)
                            }
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
            } ?: return@withLock List(items.size) { CipherResult() }

            parseEvalResult(evalOut, items.size)
        }
    }

    private fun parseEvalResult(raw: String, expectedSize: Int): List<CipherResult> {
        return runCatching {
            val unwrapped = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                json.parseToJsonElement(raw).jsonPrimitive.contentOrNull.orEmpty()
            } else {
                raw
            }
            val arr = json.parseToJsonElement(unwrapped).jsonArray
            List(expectedSize) { idx ->
                val obj = arr.getOrNull(idx) as? JsonObject
                CipherResult(
                    sig = obj?.get("sig")?.jsonPrimitive?.contentOrNull.orEmpty(),
                    n = obj?.get("n")?.jsonPrimitive?.contentOrNull.orEmpty()
                )
            }
        }.onFailure {
            Log.w(TAG, "Failed to parse decipher batch output: ${it.message}")
        }.getOrElse {
            List(expectedSize) { CipherResult() }
        }
    }
}
