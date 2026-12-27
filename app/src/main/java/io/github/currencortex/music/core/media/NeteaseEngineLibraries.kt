// SPDX-License-Identifier: GPL-3.0-only
package io.github.currencortex.music.core.media

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import com.netease.cloudmusic.media.audiofx.effects.AudioEffects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.ZipFile

/** User-initiated, SHA-256-pinned interoperability downloads and local authorized imports. */
internal object NeteaseEngineLibraries {
    private const val ENGINE = "libneaudioeffects.so"
    private const val RUNTIME = "libc++_shared.so"
    private val hashes = mapOf(
        ENGINE to "3f8e2eec659080cb8e90bbfc672d327a180e4e0b6c051818e38625c5f01fcbd1",
        RUNTIME to "3e6d529147ffd66bd31fab85c8902b526abd1c06e43554ce64b97519e255e4b3"
    )
    private const val REPO = "bileizhen/CurrentMusicX"
    private const val REV = "8645860ea889e6c6816216e957911ce8daa5f067"
    private data class DownloadSource(val label: String, val base: String)
    // Independent CDN and upstream-listed mirrors. No account cookies, no insecure TLS fallback.
    private val sources = listOf(
        DownloadSource("CDN 线路", "https://cdn.jsdelivr.net/gh/$REPO@$REV"),
        DownloadSource("GitHub 原站", "https://raw.githubusercontent.com/$REPO/$REV"),
        DownloadSource("CDN 备用", "https://fastly.jsdelivr.net/gh/$REPO@$REV"),
        DownloadSource("流声备用线路 1", "https://gh-proxy.com/https://github.com/$REPO/raw/$REV"),
        DownloadSource("流声备用线路 2", "https://github.tbap.top/https://github.com/$REPO/raw/$REV"),
        DownloadSource("流声备用线路 3", "https://github.dpik.top/https://github.com/$REPO/raw/$REV")
    )
    private data class Component(val name: String, val path: String, val size: Int)
    private val components = listOf(
        Component(ENGINE, "external/netease-original-effects/9.5.30/arm64-v8a/$ENGINE", 1_446_928),
        Component(RUNTIME, "app/src/main/jniLibs/arm64-v8a/$RUNTIME", 991_912)
    )
    private val downloader = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false)
        .connectTimeout(7, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS).build()

    @Volatile private var context: Context? = null
    @Volatile private var loaded = false
    @Volatile private var attempted = false
    fun configure(value: Context) { context = value.applicationContext }
    private fun folder(ctx: Context) = ctx.getDir("authorized_audiofx_9530", Context.MODE_PRIVATE)
    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun readBounded(input: InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            require(out.size() + n <= max) { "文件过大" }
            out.write(chunk, 0, n)
        }
        return out.toByteArray()
    }
    @Synchronized fun available(): Boolean {
        if (loaded) return true
        if (attempted || "arm64-v8a" !in Build.SUPPORTED_ABIS) return false
        val ctx = context ?: return false
        val dir = folder(ctx)
        if (hashes.keys.any { !File(dir, it).isFile }) return false
        attempted = true
        return try {
            hashes.forEach { (name, sha) ->
                val file = File(dir, name)
                check(file.length() in 1..16_777_216 && digest(file.readBytes()) == sha)
            }
            System.load(File(dir, RUNTIME).absolutePath)
            System.load(File(dir, ENGINE).absolutePath)
            System.loadLibrary("melodia_netease_bridge")
            AudioEffects().use { fx ->
                check(fx.nativeInstance != 0L && NeteasePcmBridge.initialize(fx.nativeInstance, 48000, 2))
                val input = ByteBuffer.allocateDirect(1024)
                val output = ByteBuffer.allocateDirect(8192)
                check(NeteasePcmBridge.process(fx.nativeInstance, input, 0, input.capacity(), output, output.capacity()) >= 0)
            }
            loaded = true
            true
        } catch (_: Exception) { false } catch (_: LinkageError) { false }
    }
    suspend fun importAuthorizedApk(ctx: Context, uri: Uri) = withContext(Dispatchers.IO) {
        configure(ctx)
        require("arm64-v8a" in Build.SUPPORTED_ABIS) { "需要 ARM64 车机" }
        val temp = File.createTempFile("vendor-audiofx-", ".apk", ctx.cacheDir)
        try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { out ->
                    val buf = ByteArray(65536)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        require(total <= 400L * 1024 * 1024) { "APK 过大" }
                        out.write(buf, 0, n)
                    }
                }
            } ?: error("无法读取 APK")
            installVerified(ctx, extract(listOf(temp)))
        } finally { temp.delete() }
    }

    /** Only the exact known ARM64 binaries are accepted, regardless of import source. */
    private fun extract(apks: List<File>): Map<String, ByteArray> {
        val found = mutableMapOf<String, ByteArray>()
        for (apk in apks) {
            if (!apk.isFile) continue
            ZipFile(apk).use { zip ->
                for ((name, sha) in hashes) {
                    if (name in found) continue
                    val entry = zip.getEntry("lib/arm64-v8a/$name") ?: continue
                    val bytes = zip.getInputStream(entry).use { readBounded(it, 16_777_216) }
                    if (digest(bytes) == sha) found[name] = bytes
                }
            }
        }
        require(found.keys.containsAll(hashes.keys)) { "未找到校验通过的网易云 9.5.30 ARM64 引擎" }
        return found
    }

    private fun installVerified(ctx: Context, verified: Map<String, ByteArray>) {
        configure(ctx)
        require("arm64-v8a" in Build.SUPPORTED_ABIS) { "需要 ARM64 车机" }
        hashes.forEach { (name, sha) ->
            require(verified[name]?.let { digest(it) == sha } == true) { "$name SHA-256 校验失败" }
        }
        synchronized(this) {
            if (!loaded) {
                check(!attempted) { "上次引擎加载失败，请重启应用后重试" }
                val dir = folder(ctx)
                verified.forEach { (name, bytes) ->
                    val file = File(dir, name)
                    val staged = File(dir, "$name.tmp")
                    try {
                        staged.delete()
                        staged.writeBytes(bytes)
                        check(staged.setReadOnly())
                        check(staged.renameTo(file)) { "引擎文件安装失败" }
                    } finally { staged.delete() }
                }
            }
        }
        check(available()) { "引擎校验成功但未能加载，请重启应用后重试" }
    }

    suspend fun downloadUpstream(
        ctx: Context,
        onSource: (String) -> Unit = {},
        progress: (Long, Long) -> Unit
    ) = withContext(Dispatchers.IO) {
        require("arm64-v8a" in Build.SUPPORTED_ABIS) { "需要 ARM64 车机" }
        val total = components.sumOf { it.size.toLong() }
        var received = 0L
        var preferred = 0
        progress(received, total)
        val verified = components.associate { component ->
            var result: ByteArray? = null
            val failures = mutableListOf<String>()
            val order = listOf(preferred) + sources.indices.filter { it != preferred }
            for (index in order) {
                val source = sources[index]
                onSource("${source.label} · 下载 ${if (component.name == ENGINE) "音效引擎" else "运行库"}")
                progress(received, total)
                try {
                    val bytes = downloader.newCall(Request.Builder()
                        .url("${source.base}/${component.path}")
                        .header("Accept-Encoding", "identity").get().build()).execute().use { response ->
                        check(response.isSuccessful) { "HTTP ${response.code}" }
                        val body = response.body ?: error("下载内容为空")
                        require(body.contentLength() < 0 || body.contentLength() == component.size.toLong()) { "文件大小不匹配" }
                        val output = java.io.ByteArrayOutputStream(component.size)
                        body.byteStream().use { input ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                require(output.size() + count <= component.size) { "下载文件过大" }
                                output.write(buffer, 0, count)
                                progress(received + output.size(), total)
                            }
                        }
                        output.toByteArray()
                    }
                    require(bytes.size == component.size && digest(bytes) == hashes.getValue(component.name)) {
                        "SHA-256 校验失败"
                    }
                    result = bytes
                    preferred = index
                    break
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (failure: Exception) {
                    android.util.Log.w("MelodiaCarEffects", "${source.label}: ${failure.javaClass.simpleName}")
                    failures += "${source.label}: ${failure.javaClass.simpleName}"
                }
            }
            val bytes = result ?: error("全部下载线路暂不可用（${failures.size} 条）。请尝试手机热点或稍后重试。")
            received += bytes.size
            progress(received, total)
            component.name to bytes
        }
        onSource("下载完成，正在校验并加载原版引擎")
        installVerified(ctx, verified)
    }

    suspend fun importInstalled(ctx: Context) = withContext(Dispatchers.IO) {
        val info = try { ctx.packageManager.getApplicationInfo("com.netease.cloudmusic", 0) }
        catch (_: Exception) { error("未检测到网易云音乐，请使用在线下载") }
        val files = (listOfNotNull(info.sourceDir) + info.splitSourceDirs.orEmpty()).distinct().map(::File)
        installVerified(ctx, extract(files))
    }

    @Suppress("DEPRECATION")
    suspend fun importDownloads(ctx: Context) = withContext(Dispatchers.IO) {
        val dirs = listOfNotNull(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        )
        val candidates = dirs.flatMap { dir ->
            dir.listFiles { file -> file.isFile && file.extension.equals("apk", ignoreCase = true) }.orEmpty().toList()
        }.distinct().sortedByDescending { it.lastModified() }.take(50)
        for (apk in candidates) {
            val verified = try { extract(listOf(apk)) } catch (_: Exception) { continue }
            installVerified(ctx, verified)
            return@withContext
        }
        error("下载目录没有可读取的兼容 APK；请使用在线下载（部分车机不允许读取公共目录）")
    }
}
