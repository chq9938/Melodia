package com.lin0721.linmusic.feature.settings.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import com.lin0721.linmusic.BuildConfig
import com.lin0721.linmusic.core.update.domain.UpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * 进程内独立更新下载任务：关闭弹窗不中断下载；已下载部分保存在应用私有目录。
 * 只有通过文件摘要、包名、版本号和固定证书校验的 APK 才允许交给系统安装器。
 */
internal object CarUpdateDownloader {
    private const val CERT = "be3a6315e563fba067f5bffc3a7d1b124a82a4cf00ae9e095da49d2241c4d5a1"
    private const val APK_PACKAGE = "com.lin0721.linmusic.careffects"
    private const val MAX_SIZE = 500_000_000L

    enum class Phase { IDLE, DOWNLOADING, VERIFYING, PAUSED, ERROR, READY }
    data class State(
        val versionCode: Int = 0,
        val phase: Phase = Phase.IDLE,
        val received: Long = 0,
        val total: Long = 0,
        val bytesPerSecond: Long = 0,
        val error: String? = null,
        val file: File? = null
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .build()
    private val mutableState = MutableStateFlow(State())
    val state = mutableState.asStateFlow()
    private var job: Job? = null
    @Volatile private var activeCall: Call? = null

    @Synchronized
    fun start(context: Context, info: UpdateInfo) {
        if (job?.isCompleted == false) return
        val app = context.applicationContext
        mutableState.value = State(info.versionCode, Phase.DOWNLOADING, total = info.carApkSize)
        job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val url = requireNotNull(info.carApkUrl)
                val checksumUrl = requireNotNull(info.carChecksumUrl)
                val name = "Melodia-Car-${info.versionName}.apk"
                val tag = "car-v${info.versionName}-${info.versionCode}"
                val base = "https://github.com/chq9938/Melodia/releases/download/$tag"
                require(url == "$base/$name" && checksumUrl == "$base/SHA256SUMS")
                require(info.versionCode > BuildConfig.VERSION_CODE && info.carApkSize in 1L..MAX_SIZE)
                val folder = File(app.filesDir, "car-updates")
                check(folder.isDirectory || folder.mkdirs()) { "无法创建更新目录" }
                val target = File(folder, name)
                val part = File(folder, "$name.part.apk")
                // 仅清理本更新器的旧包和临时文件，不影响音乐下载、缓存与配置。
                folder.listFiles()?.filter {
                    it.name.startsWith("Melodia-Car-") && it != target && it != part
                }?.forEach { it.delete() }

                val digest = retry { fetchChecksum(checksumUrl, name) }
                require(info.carApkDigest == null || info.carApkDigest == digest) { "发布文件校验信息不一致" }

                if (target.exists()) {
                    if (target.length() == info.carApkSize && sha256(target) == digest) {
                        verifyApk(app, target, info)
                        mutableState.value = State(info.versionCode, Phase.READY, info.carApkSize, info.carApkSize, file = target)
                        return@launch
                    }
                    target.delete()
                }

                if (part.length() > info.carApkSize) part.delete()
                retry { download(info, part) }
                currentCoroutineContext().ensureActive()
                mutableState.value = State(info.versionCode, Phase.VERIFYING, info.carApkSize, info.carApkSize)
                if (part.length() != info.carApkSize || sha256(part) != digest) {
                    part.delete()
                    error("文件完整性校验失败，请重试")
                }
                try {
                    verifyApk(app, part, info)
                } catch (e: Exception) {
                    part.delete()
                    throw e
                }
                currentCoroutineContext().ensureActive()
                check(part.renameTo(target)) { "无法保存安装包" }
                mutableState.value = State(info.versionCode, Phase.READY, info.carApkSize, info.carApkSize, file = target)
            } catch (e: CancellationException) {
                mutableState.value = mutableState.value.copy(phase = Phase.PAUSED, bytesPerSecond = 0)
                throw e
            } catch (e: Exception) {
                if (!currentCoroutineContext().isActiveCompat()) {
                    mutableState.value = mutableState.value.copy(phase = Phase.PAUSED, bytesPerSecond = 0)
                } else {
                    mutableState.value = mutableState.value.copy(phase = Phase.ERROR, bytesPerSecond = 0,
                        error = e.message?.take(180) ?: "下载失败")
                }
            } finally {
                activeCall = null
            }
        }
        job?.start()
    }

    @Synchronized
    fun pause() {
        job?.cancel()
        activeCall?.cancel()
    }

    private suspend fun <T> retry(block: suspend () -> T): T {
        repeat(3) { attempt ->
            currentCoroutineContext().ensureActive()
            try {
                return block()
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                if (attempt == 2) throw e
                delay(1500L * (attempt + 1))
            }
        }
        error("下载失败")
    }

    private fun response(request: Request): Response {
        val call = client.newCall(request)
        activeCall = call
        return call.execute()
    }

    private fun fetchChecksum(url: String, name: String): String {
        response(Request.Builder().url(url).header("Accept-Encoding", "identity").build()).use { res ->
            if (!res.isSuccessful) throw IOException("校验文件请求失败 HTTP ${res.code}")
            val source = res.body?.source() ?: throw IOException("校验文件为空")
            if (source.request(4097L)) error("校验文件过大")
            val lines = source.readUtf8().lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            val tokens = lines.singleOrNull()?.split(Regex("\\s+")) ?: error("校验文件格式错误")
            require(tokens.size == 2 && tokens[1].removePrefix("*") == name && Regex("[0-9a-fA-F]{64}").matches(tokens[0])) { "校验文件格式错误" }
            return tokens[0].lowercase()
        }
    }

    private suspend fun download(info: UpdateInfo, part: File) {
        val total = info.carApkSize
        var offset = part.length()
        if (offset == total) return
        val request = Request.Builder().url(requireNotNull(info.carApkUrl)).header("Accept-Encoding", "identity")
        if (offset > 0) request.header("Range", "bytes=$offset-")
        response(request.build()).use { res ->
            if (!res.isSuccessful) throw IOException("下载失败 HTTP ${res.code}")
            if (res.code == 206) {
                val range = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)").matchEntire(res.header("Content-Range").orEmpty())
                    ?: throw IOException("服务器返回无效的续传范围")
                if (range.groupValues[1].toLongOrNull() != offset || range.groupValues[3].toLongOrNull() != total ||
                    range.groupValues[2].toLongOrNull() != total - 1) throw IOException("续传范围不匹配")
            } else if (res.code == 200) {
                offset = 0
            } else {
                throw IOException("不支持的下载响应")
            }
            val body = res.body ?: throw IOException("安装包响应为空")
            if (body.contentLength() >= 0 && body.contentLength() != total - offset) throw IOException("安装包大小不匹配")
            RandomAccessFile(part, "rw").use { file ->
                file.setLength(offset)
                file.seek(offset)
                var received = offset
                var sampleBytes = received
                var sampleTime = SystemClock.elapsedRealtime()
                mutableState.value = State(info.versionCode, Phase.DOWNLOADING, received, total)
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (received + count > total) throw IOException("安装包大小超限")
                        file.write(buffer, 0, count)
                        received += count
                        val now = SystemClock.elapsedRealtime()
                        if (now - sampleTime >= 500 || received == total) {
                            val speed = (received - sampleBytes) * 1000 / (now - sampleTime).coerceAtLeast(1)
                            mutableState.value = State(info.versionCode, Phase.DOWNLOADING, received, total, speed)
                            sampleBytes = received
                            sampleTime = now
                        }
                    }
                }
                if (received != total) throw IOException("下载未完成，将自动重试")
            }
        }
    }

    private suspend fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                md.update(buffer, 0, count)
            }
        }
        return md.digest().toHex()
    }

    @Suppress("DEPRECATION")
    private fun verifyApk(context: Context, file: File, info: UpdateInfo) {
        val pm = context.packageManager
        val flag = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flag) ?: error("无法读取 APK")
        val installed = pm.getPackageInfo(context.packageName, flag)
        fun certs(p: android.content.pm.PackageInfo): List<String> {
            val signatures = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures
            return signatures.orEmpty().map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).toHex() }
        }
        val code = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        require(context.packageName == APK_PACKAGE && archive.packageName == APK_PACKAGE &&
            archive.versionName == info.versionName && code == info.versionCode.toLong() &&
            code > BuildConfig.VERSION_CODE.toLong()) { "安装包名称或版本不匹配" }
        require(certs(archive) == listOf(CERT) && certs(installed) == listOf(CERT)) { "永久签名不匹配，禁止安装" }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }

    // 返回 false 表示已打开安装权限设置，用户授权后再次点击安装。
    fun install(context: Context, info: UpdateInfo): Boolean {
        val ready = state.value
        require(ready.phase == Phase.READY && ready.versionCode == info.versionCode)
        val file = requireNotNull(ready.file)
        require(file.isFile && file.length() == info.carApkSize)
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
        return true
    }

    private fun kotlin.coroutines.CoroutineContext.isActiveCompat(): Boolean =
        this[Job]?.isActive != false
}
