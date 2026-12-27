// SPDX-License-Identifier: GPL-3.0-only
package io.github.currencortex.music.core.media

import android.content.Context
import android.net.Uri
import android.os.Build
import com.netease.cloudmusic.media.audiofx.effects.AudioEffects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Local import only. Never ship or fetch a vendor binary without authorization. */
internal object NeteaseEngineLibraries {
    private const val ENGINE = "libneaudioeffects.so"
    private const val RUNTIME = "libc++_shared.so"
    private val hashes = mapOf(
        ENGINE to "3f8e2eec659080cb8e90bbfc672d327a180e4e0b6c051818e38625c5f01fcbd1",
        RUNTIME to "3e6d529147ffd66bd31fab85c8902b526abd1c06e43554ce64b97519e255e4b3"
    )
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
            val verified = ZipFile(temp).use { zip ->
                hashes.mapValues { (name, sha) ->
                    val entry = zip.getEntry("lib/arm64-v8a/$name") ?: error("APK 缺少 $name")
                    val bytes = zip.getInputStream(entry).use { readBounded(it, 16_777_216) }
                    require(digest(bytes) == sha) { "不是已验证的兼容 9.5.30 原版引擎：$name" }
                    bytes
                }
            }
            synchronized(this@NeteaseEngineLibraries) {
                if (!loaded) {
                    val dir = folder(ctx)
                    verified.forEach { (name, bytes) ->
                        val file = File(dir, name)
                        val staged = File(dir, "$name.tmp")
                        staged.delete()
                        staged.writeBytes(bytes)
                        check(staged.setReadOnly())
                        check(staged.renameTo(file)) { "引擎文件安装失败" }
                    }
                }
            }
            check(available()) { "引擎暂未成功加载；请重启应用后重试" }
        } finally { temp.delete() }
    }
}
