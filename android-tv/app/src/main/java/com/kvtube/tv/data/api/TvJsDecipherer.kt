package com.kvtube.tv.data.api

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class TvCipherRequest(
    val url: String = "",
    val s: String = "",
    val sp: String = "sig",
    val n: String = ""
)

data class TvCipherResult(
    val sig: String = "",
    val n: String = ""
)

/**
 * Deciphers YouTube `signatureCipher` (`s`) and throttling (`n`) parameters
 * inside an offscreen Android WebView running `tv-player-es6.js` from `youtube.com/tv`.
 */
object TvJsDecipherer {
    private const val TAG = "TvJsDecipherer"
    private const val TV_URL = "https://www.youtube.com/tv"
    private const val TV_BOOTSTRAP_UA =
        "Mozilla/5.0 (Linux armeabi-v7a; Android 7.1.2; Fire OS 6.0) Cobalt/22.lts.3.306369-gold (unlike Gecko) v8/8.8.278.8-jit gles Starboard/13, Amazon_ATV_mediatek8695_2019/NS6294 (Amazon, AFTMM, Wireless) com.amazon.firetv.youtube/22.3.r2.v66.0"
    private const val CACHE_TTL_MS = 6L * 60 * 60 * 1000
    private val JS_URL_REGEX = Regex(""""jsUrl":"([^"]+)"""")
    private val STS_REGEX = Regex("""signatureTimestamp[:=](\d+)""")
    private val NSIG_FN_REGEX = Regex(
        """(?:function\s+([a-zA-Z0-9_$]+)|([a-zA-Z0-9_$]+)\s*=\s*function)\s*\([a-zA-Z0-9_$]+,[a-zA-Z0-9_$]+="",[a-zA-Z0-9_$]+=""\)\{[a-zA-Z0-9_$]+=new [a-zA-Z0-9_$.]+\([^)]+\);[a-zA-Z0-9_$]+\.set\("alr","yes"\);"""
    )

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val loadMutex = Mutex()
    private val evalMutex = Mutex()

    @Volatile private var appContext: Context? = null
    @Volatile private var cachedJsUrl: String = ""
    @Volatile private var cachedSts: Int = 0
    @Volatile private var cachedHtml: String = ""
    @Volatile private var cachedAt: Long = 0L
    @Volatile private var webView: WebView? = null
    @Volatile private var loadedJsUrl: String = ""

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private suspend fun ensurePlayerScript(): Boolean = loadMutex.withLock {
        val now = System.currentTimeMillis()
        if (cachedHtml.isNotBlank() && cachedSts > 0 && now - cachedAt < CACHE_TTL_MS) {
            return@withLock true
        }
        return@withLock withContext(Dispatchers.IO) {
            runCatching {
                val tvHtml = http.newCall(
                    Request.Builder()
                        .url(TV_URL)
                        .header("User-Agent", TV_BOOTSTRAP_UA)
                        .header("Accept-Language", "en-US")
                        .build()
                ).execute().use { resp ->
                    if (!resp.isSuccessful) error("youtube.com/tv HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
                val jsPath = JS_URL_REGEX.find(tvHtml)?.groupValues?.getOrNull(1)
                    ?: error("jsUrl not found")
                val jsUrl = if (jsPath.startsWith("http")) jsPath else "https://www.youtube.com$jsPath"
                if (jsUrl == cachedJsUrl && cachedHtml.isNotBlank()) {
                    cachedAt = now
                    return@runCatching true
                }
                val js = http.newCall(
                    Request.Builder()
                        .url(jsUrl)
                        .header("User-Agent", TV_BOOTSTRAP_UA)
                        .build()
                ).execute().use { resp ->
                    if (!resp.isSuccessful) error("tv player js HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
                val sts = STS_REGEX.find(js)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val m = NSIG_FN_REGEX.find(js) ?: error("nsig function not found")
                val fnName = m.groupValues[1].ifBlank { m.groupValues[2] }
                if (fnName.isBlank()) error("empty nsig function name")
                val endMarker = listOf("}).call(this);", "})(_yt_player);", "})();")
                    .map { js.lastIndexOf(it) }
                    .firstOrNull { it > 0 }
                    ?: error("IIFE tail not found")

                val injected = js.substring(0, endMarker) +
                    ";window.__kvNsigFn=$fnName;" +
                    js.substring(endMarker)

                cachedJsUrl = jsUrl
                cachedSts = sts
                cachedHtml = buildHarnessHtml(injected)
                cachedAt = System.currentTimeMillis()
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
        val ctx = appContext ?: return null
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

    suspend fun decipherBatch(items: List<TvCipherRequest>): List<TvCipherResult> {
        if (items.isEmpty() || appContext == null) return List(items.size) { TvCipherResult() }
        return evalMutex.withLock {
            val wv = ensureWebViewReady() ?: return@withLock List(items.size) { TvCipherResult() }
            val arr = JSONArray()
            items.forEach { it ->
                arr.put(
                    JSONObject()
                        .put("url", it.url)
                        .put("s", it.s)
                        .put("sp", it.sp.ifBlank { "sig" })
                        .put("n", it.n)
                )
            }
            val script = "window.__kvDecipherBatch(${arr})"
            val raw = withTimeoutOrNull(10_000L) {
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
            } ?: return@withLock List(items.size) { TvCipherResult() }

            runCatching {
                val unwrapped = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                    JSONTokener(raw).nextValue().toString()
                } else {
                    raw
                }
                val parsed = JSONArray(unwrapped)
                List(items.size) { idx ->
                    val o = parsed.optJSONObject(idx)
                    TvCipherResult(
                        sig = o?.optString("sig").orEmpty(),
                        n = o?.optString("n").orEmpty()
                    )
                }
            }.getOrElse { List(items.size) { TvCipherResult() } }
        }
    }
}
