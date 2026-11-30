package com.kvtube.android.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    companion object {
        private const val TAG = "UpdateManager"
        private const val GITHUB_API_URL =
            "https://api.github.com/repos/vndangkhoa/kv-tube/releases?per_page=30"
        private const val MIRROR_BASE_URL = "https://syno.vndns.net"
        private const val DOWNLOAD_BUFFER_BYTES = 64 * 1024
        private const val MIN_VALID_APK_BYTES = 100_000L

        internal fun buildDownloadUrls(assetName: String, githubUrl: String): List<String> {
            val cleanName = assetName.trim()
            val mirrorUrl = if (
                cleanName.isNotEmpty() &&
                !cleanName.contains('/') &&
                !cleanName.contains("..")
            ) {
                "$MIRROR_BASE_URL/$cleanName"
            } else {
                ""
            }
            return listOf(mirrorUrl, githubUrl.trim())
                .filter { it.isNotEmpty() }
                .distinct()
        }

        internal fun isApkHeader(bytes: ByteArray, length: Int): Boolean =
            length >= 4 &&
                bytes[0] == 0x50.toByte() &&
                bytes[1] == 0x4B.toByte() &&
                bytes[2] == 0x03.toByte() &&
                bytes[3] == 0x04.toByte()

        internal fun isNewerVersion(latest: String, current: String): Boolean {
            try {
                val latestParts = latest.split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
                val currentParts = current.split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }

                val maxLen = maxOf(latestParts.size, currentParts.size)
                for (i in 0 until maxLen) {
                    val l = latestParts.getOrElse(i) { 0 }
                    val c = currentParts.getOrElse(i) { 0 }
                    if (l > c) return true
                    if (l < c) return false
                }
            } catch (_: Exception) {}
            return false
        }
    }

    suspend fun checkForUpdate(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(GITHUB_API_URL)
                .header("Accept", "application/vnd.github.v3+json")
                .build()

            okHttpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) return@withContext null

                val body = response.body?.string() ?: return@withContext null
                val releases = json.parseToJsonElement(body).jsonArray

                // Phone releases only: skip tv-* tags and any TV-named APK asset so
                // the phone never downloads the Android TV build.
                for (element in releases) {
                    val root = element.jsonObject
                    val tagName = root["tag_name"]?.jsonPrimitive?.content ?: ""
                    if (tagName.removePrefix("v").startsWith("tv")) continue

                    val releaseNotes = root["body"]?.jsonPrimitive?.content ?: ""
                    val latestVer = tagName.removePrefix("v").trim()
                    val currentVer = currentVersion.removePrefix("v").trim()

                    val assets = root["assets"]?.jsonArray
                    var apkName = ""
                    var apkUrl = ""
                    assets?.forEach { assetElement ->
                        val assetObj = assetElement.jsonObject
                        val name = assetObj["name"]?.jsonPrimitive?.content ?: ""
                        if (name.endsWith(".apk", ignoreCase = true) &&
                            !name.contains("tv", ignoreCase = true)
                        ) {
                            apkName = name
                            apkUrl = assetObj["browser_download_url"]?.jsonPrimitive?.content ?: ""
                        }
                    }

                    if (apkUrl.isNotEmpty() && isNewerVersion(latestVer, currentVer)) {
                        val urls = buildDownloadUrls(apkName, apkUrl)
                        return@withContext UpdateInfo(
                            latestVersion = latestVer,
                            downloadUrl = urls.first(),
                            releaseNotes = releaseNotes,
                            fallbackUrls = urls.drop(1)
                        )
                    }
                    // Newest non-TV release has no newer phone build — stop early.
                    if (apkUrl.isNotEmpty()) return@withContext null
                }
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Check update error: ${e.message}")
            null
        }
    }

    suspend fun downloadUpdate(url: String, onProgress: (Float) -> Unit): File? =
        downloadUpdate(listOf(url), onProgress)

    suspend fun downloadUpdate(urls: List<String>, onProgress: (Float) -> Unit): File? = withContext(Dispatchers.IO) {
        val candidates = urls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (candidates.isEmpty()) return@withContext null

        val downloadClient = okHttpClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        for (candidateUrl in candidates) {
            val partFile = File(context.cacheDir, "update.apk.part")
            if (partFile.exists()) partFile.delete()
            try {
                val req = Request.Builder()
                    .url(candidateUrl)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .build()

                downloadClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "Download mirror HTTP ${resp.code}: $candidateUrl")
                        return@use
                    }
                    val body = resp.body ?: return@use
                    val totalBytes = body.contentLength()
                    val header = ByteArray(4)
                    var headerBytes = 0
                    var headerChecked = false
                    var bytesRead = 0L
                    var lastProgress = -1f
                    var lastEmitMs = 0L

                    body.byteStream().use { input ->
                        BufferedOutputStream(FileOutputStream(partFile), DOWNLOAD_BUFFER_BYTES).use { output ->
                            val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                if (!headerChecked) {
                                    val copyLen = minOf(read, 4 - headerBytes)
                                    System.arraycopy(buffer, 0, header, headerBytes, copyLen)
                                    headerBytes += copyLen
                                    if (headerBytes == 4) {
                                        headerChecked = true
                                        if (!isApkHeader(header, 4)) {
                                            throw IllegalStateException("Response is not a valid APK")
                                        }
                                    }
                                }
                                output.write(buffer, 0, read)
                                bytesRead += read
                                if (totalBytes > 0) {
                                    val progress = (bytesRead.toFloat() / totalBytes).coerceIn(0f, 1f)
                                    val now = System.currentTimeMillis()
                                    if (progress - lastProgress >= 0.01f || now - lastEmitMs >= 100L) {
                                        lastProgress = progress
                                        lastEmitMs = now
                                        onProgress(progress)
                                    }
                                }
                            }
                        }
                    }

                    if (!headerChecked && !isApkHeader(header, headerBytes)) {
                        throw IllegalStateException("Response too short or invalid APK header")
                    }
                    if (bytesRead < MIN_VALID_APK_BYTES) {
                        throw IllegalStateException("Downloaded APK too small: $bytesRead bytes")
                    }
                    if (totalBytes > 0L && bytesRead != totalBytes) {
                        throw IllegalStateException("Incomplete APK: $bytesRead / $totalBytes bytes")
                    }

                    val updateFile = File(context.cacheDir, "update.apk")
                    if (updateFile.exists()) updateFile.delete()
                    if (!partFile.renameTo(updateFile)) {
                        partFile.copyTo(updateFile, overwrite = true)
                        partFile.delete()
                    }
                    onProgress(1f)
                    return@withContext updateFile
                }
            } catch (e: Exception) {
                Log.w(TAG, "Download mirror failed ($candidateUrl): ${e.message}")
            }
            partFile.delete()
            onProgress(0f)
        }
        null
    }

    fun installApk(apkFile: File) {
        try {
            val uri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
            } else {
                Uri.fromFile(apkFile)
            }

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Install apk failed: ${e.message}")
        }
    }
}
