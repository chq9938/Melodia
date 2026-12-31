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
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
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
    private val transfer = CarUpdateTransfer(client)
    private val mutableState = MutableStateFlow(State())
    val state = mutableState.asStateFlow()
    private var job: Job? = null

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
            }
        }
        job?.start()
    }

    @Synchronized
    fun pause() {
        job?.cancel()
        transfer.cancelActiveCalls()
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

    private suspend fun fetchChecksum(url: String, name: String): String {
        return transfer.request(Request.Builder().url(url).header("Accept-Encoding", "identity").build()) { res ->
            if (!res.isSuccessful) throw IOException("校验文件请求失败 HTTP ${res.code}")
            val source = res.body?.source() ?: throw IOException("校验文件为空")
            if (source.request(4097L)) error("校验文件过大")
            val lines = source.readUtf8().lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            val tokens = lines.singleOrNull()?.split(Regex("\\s+")) ?: error("校验文件格式错误")
            require(tokens.size == 2 && tokens[1].removePrefix("*") == name && Regex("[0-9a-fA-F]{64}").matches(tokens[0])) { "校验文件格式错误" }
            tokens[0].lowercase()
        }
    }

    private suspend fun download(info: UpdateInfo, part: File) {
        val total = info.carApkSize
        var sampleBytes = part.length()
        var sampleTime = SystemClock.elapsedRealtime()
        mutableState.value = State(info.versionCode, Phase.DOWNLOADING, sampleBytes, total)
        transfer.download(requireNotNull(info.carApkUrl), total, part) { received ->
            val now = SystemClock.elapsedRealtime()
            if (received < sampleBytes) {
                // A server without Range support restarted the file from zero.
                sampleBytes = received
                sampleTime = now
                mutableState.value = State(info.versionCode, Phase.DOWNLOADING, received, total)
            } else if (now - sampleTime >= 500 || received == total) {
                val speed = (received - sampleBytes) * 1000 / (now - sampleTime).coerceAtLeast(1)
                mutableState.value = State(info.versionCode, Phase.DOWNLOADING, received, total, speed)
                sampleBytes = received
                sampleTime = now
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
        fun certs(p: android.content.pm.PackageInfo, legacy: () -> android.content.pm.PackageInfo?): List<String> {
            val signatures = if (Build.VERSION.SDK_INT >= 28) {
                // Some car ROMs return no SigningInfo for an archive. Request the
                // legacy field only when the current signer is unavailable, never
                // to override an actual mismatch.
                p.signingInfo?.apkContentsSigners?.takeIf { it.isNotEmpty() }
                    ?: legacy()?.signatures
            } else p.signatures
            return signatures.orEmpty().map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).toHex() }
        }
        val code = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        require(context.packageName == APK_PACKAGE && archive.packageName == APK_PACKAGE &&
            archive.versionName == info.versionName && code == info.versionCode.toLong() &&
            code > BuildConfig.VERSION_CODE.toLong()) { "安装包名称或版本不匹配" }
        val archiveCerts = certs(archive) {
            pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES)
        }
        val installedCerts = certs(installed) {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        }
        require(archiveCerts.isNotEmpty() && installedCerts.isNotEmpty()) {
            "车机系统未返回完整的 APK 签名信息，无法安全校验"
        }
        require(archiveCerts == listOf(CERT)) { "下载包永久签名不匹配，禁止安装" }
        require(installedCerts == listOf(CERT)) { "已安装版本永久签名不匹配，禁止安装" }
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
