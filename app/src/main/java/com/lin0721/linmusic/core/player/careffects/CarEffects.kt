// SPDX-License-Identifier: GPL-3.0-only
package com.lin0721.linmusic.core.player.careffects

import android.content.Context
import android.net.Uri
import com.lin0721.linmusic.core.auth.UserPreferences
import com.lin0721.linmusic.core.auth.StoredAccount
import com.lin0721.linmusic.core.network.HeaderInterceptor
import com.lin0721.linmusic.core.source.MusicPlatform
import io.github.currencortex.music.core.media.NeteaseEngineLibraries
import io.github.currencortex.music.core.media.NeteaseNativeEngine
import io.github.currencortex.music.core.media.NeteaseOriginalPreset
import io.github.currencortex.music.core.media.NeteasePresetParameters
import io.github.currencortex.music.data.effects.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import okhttp3.*
import org.koin.core.context.GlobalContext
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal interface CarOfficialApi {
    @POST("/eapi/usertool/sound/queryAllSound")
    suspend fun catalog(@Body body: JsonObject,
        @Header(HeaderInterceptor.HEADER_OVERRIDE_SESSION_COOKIE) cookie: String): JsonObject
    @POST("/eapi/usertool/home/sound/info")
    suspend fun detail(@Body body: JsonObject,
        @Header(HeaderInterceptor.HEADER_OVERRIDE_SESSION_COOKIE) cookie: String): JsonObject
    @POST("/eapi/music-vip-membership/client/vip/info")
    suspend fun membership(@Body body: JsonObject,
        @Header(HeaderInterceptor.HEADER_OVERRIDE_SESSION_COOKIE) cookie: String): JsonObject
}
data class CarEffectUi(
    val ready: Boolean = false,
    val busy: Boolean = false,
    val downloadProgress: Float? = null,
    val engineDownloading: Boolean = false,
    val engineDownloadError: String? = null,
    val items: List<NativeEffectTile> = emptyList(),
    val selected: String? = null,
    val selectedId: Long? = null,
    val status: String = "未启用原版音效"
)

/** Only server-authorized presets are activated; no vendor binaries or membership tokens are shipped. */
object CarEffects {
    private data class Active(val preset: NeteaseOriginalPreset, val uid: Long?, val expiry: Long)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val state = MutableStateFlow(CarEffectUi())
    val ui = state.asStateFlow()
    @Volatile private var active: Active? = null
    @Volatile private var account: StoredAccount? = null
    @Volatile private var context: Context? = null
    private val prefs get() = checkNotNull(context).getSharedPreferences("car_original_effects", Context.MODE_PRIVATE)
    private val api: CarOfficialApi get() = GlobalContext.get().get<Retrofit>().create(CarOfficialApi::class.java)
    private val materials = OkHttpClient.Builder().cookieJar(CookieJar.NO_COOKIES)
        .followRedirects(false).followSslRedirects(false)
        .connectTimeout(12, TimeUnit.SECONDS).readTimeout(18, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS).build()

    fun initialize(ctx: Context) {
        if (context != null) return
        context = ctx.applicationContext
        NeteaseNativeEngine.configure(ctx)
        scope.launch {
            val users = GlobalContext.get().get<UserPreferences>()
            var first = true
            users.activeAccountOf(MusicPlatform.NETEASE).collect { next ->
                val previous = account
                account = next
                if (!first && (previous?.uid != next?.uid || previous?.cookies != next?.cookies)) {
                    active = null
                    state.update { it.copy(selected = null, selectedId = null, status = "账户已变化，请重新选择音效") }
                    prefs.edit().remove("selected_id").apply()
                }
                if (first) {
                    first = false
                    val ready = NeteaseNativeEngine.available()
                    state.update { it.copy(ready = ready) }
                    val saved = prefs.getLong("selected_id", 0)
                    if (ready && saved > 0) scope.launch { selectId(saved) }
                }
            }
        }
    }

    internal fun selection(): NeteaseOriginalPreset? {
        val a = active ?: return null
        if (a.uid != null && (account?.uid != a.uid || a.expiry <= System.currentTimeMillis())) {
            active = null
            state.update { it.copy(selected = null, selectedId = null, status = "会员授权已失效，恢复原声") }
            return null
        }
        return a.preset
    }
    internal fun processing(preset: NeteaseOriginalPreset) {
        if (active?.preset === preset) state.update { it.copy(status = "原版 PCM 音效已生效") }
    }
    internal fun failure(preset: NeteaseOriginalPreset?, message: String) {
        if (active?.preset === preset) {
            active = null
            state.update { it.copy(selected = null, selectedId = null, status = message) }
        }
    }

    fun disable() {
        scope.launch { mutex.withLock {
            active = null
            prefs.edit().remove("selected_id").apply()
            state.update { it.copy(selected = null, selectedId = null, status = "已恢复原声") }
        } }
    }
    fun importEngine(ctx: Context, uri: Uri) = runTask {
        NeteaseEngineLibraries.importAuthorizedApk(ctx, uri)
        state.update { it.copy(ready = true, status = "已验证并加载原版引擎") }
    }
    // Reserve the download before launching the coroutine: both player and settings
    // can request it, but a double tap must never enqueue a second download.
    @Synchronized
    fun downloadEngine(ctx: Context) {
        if (state.value.ready || state.value.engineDownloading) return
        val appContext = ctx.applicationContext
        state.update { it.copy(engineDownloading = true, engineDownloadError = null,
            status = "正在准备下载音效引擎…", downloadProgress = null) }
        scope.launch {
            try {
                task {
                    if (state.value.ready) return@task
                    state.update { it.copy(status = "正在下载流声仓库原版兼容引擎…", downloadProgress = 0f) }
                    try {
                        NeteaseEngineLibraries.downloadUpstream(appContext, onSource = { line ->
                            state.update { it.copy(status = line) }
                        }) { received, total ->
                            val progress = if (total > 0) (received.toDouble() / total).toFloat().coerceIn(0f, 1f) else null
                            state.update { it.copy(downloadProgress = progress) }
                        }
                        state.update { it.copy(ready = true, status = "已验证并加载原版引擎") }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        state.update { it.copy(engineDownloadError = e.message?.take(160) ?: "下载或校验失败") }
                        throw e
                    } catch (e: LinkageError) {
                        state.update { it.copy(engineDownloadError = "原版音效引擎不兼容") }
                        throw e
                    }
                }
            } finally {
                state.update { it.copy(engineDownloading = false, downloadProgress = null) }
            }
        }
    }
    fun importInstalledEngine(ctx: Context) = runTask {
        NeteaseEngineLibraries.importInstalled(ctx)
        state.update { it.copy(ready = true, status = "已从已安装应用验证并加载原版引擎") }
    }
    fun importDownloadsEngine(ctx: Context) = runTask {
        NeteaseEngineLibraries.importDownloads(ctx)
        state.update { it.copy(ready = true, status = "已从下载目录验证并加载原版引擎") }
    }
    fun refresh() = runTask {
        val owner = account
        val rows = parseNativeEffectsPage(api.catalog(buildJsonObject { put("exposeType", 3) }, owner?.cookies.orEmpty()))
        require(account == owner) { "登录状态已变化，请重试" }
        state.update { it.copy(items = rows, status = if (rows.isEmpty()) "官方目录为空" else "已获取 ${rows.size} 项官方音效") }
    }
    fun select(id: Long) { scope.launch { selectId(id) } }
    private suspend fun selectId(id: Long) = task {
        require(NeteaseNativeEngine.available()) { "请先导入获授权的兼容原版引擎" }
        val owner = account
        val cookie = owner?.cookies.orEmpty()
        val req = buildJsonArray { add(buildJsonObject { put("soundType", 8); put("soundId", id) }) }.toString()
        val response = api.detail(buildJsonObject { put("reqListStr", req) }, cookie)
        check(response.num("code") == 200L) { "官方音效详情不可用" }
        val rows = (response["data"] as? JsonObject)?.get("soundList") as? JsonArray
        val effect = rows?.filterIsInstance<JsonObject>()
            ?.mapNotNull { (it["soundMobileDetailDTO"] as? JsonObject)?.let(::parseOriginalSoundEffect) }
            ?.firstOrNull { it.id == id } ?: error("该音效没有兼容的原版参数")
        require(effect.publicOriginal || effect.legacyMemberOriginal) { "该音效授权类型或参数暂不支持" }
        val expires = if (effect.legacyMemberOriginal) {
            val uid = owner?.uid ?: error("请先登录网易云会员账号")
            require(uid > 0 && cookie.contains("MUSIC_U=")) { "请先登录网易云会员账号" }
            val responseVip = api.membership(buildJsonObject { put("userId", uid) }, cookie)
            check(responseVip.num("code") == 200L) { "无法验证会员权限" }
            val vip = responseVip["data"] as? JsonObject ?: error("无法验证会员权限")
            require(vip.num("userId") == uid) { "会员账号不匹配" }
            val tier = vip[if (effect.memberType == 3) "associator" else "redplus"] as? JsonObject
            val requiredCode = if (effect.memberType == 3) 100L else 300L
            val deadline = tier?.num("expireTime") ?: 0L
            require(tier?.num("vipCode") == requiredCode && deadline > System.currentTimeMillis()) { "当前账号没有此音效的有效会员权益" }
            deadline
        } else Long.MAX_VALUE
        require(account == owner) { "登录状态已变化，请重试" }
        val url = requireNotNull(originalPresetUrl(effect.presetLink))
        val raw = materials.newCall(Request.Builder().url(url).get().build()).execute().use { r ->
            check(r.isSuccessful) { "官方音效下载失败 (${r.code})" }
            val body = r.body ?: error("音效资源为空")
            require(body.contentLength() <= 2 * 1024 * 1024)
            val out = java.io.ByteArrayOutputStream()
            body.byteStream().use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    require(out.size() + n <= 2 * 1024 * 1024) { "资源过大" }
                    out.write(buf, 0, n)
                }
            }
            out.toByteArray()
        }
        val md5 = MessageDigest.getInstance("MD5").digest(raw).joinToString("") { "%02x".format(it.toInt() and 255) }
        require(md5.equals(effect.presetMd5, true)) { "官方音效资源校验失败" }
        require(account == owner && expires > System.currentTimeMillis()) { "授权已变化，请重试" }
        val decoded = NcaeDecoder.decode(raw)
        if (decoded.type == 1) NeteasePresetParameters.fromJson(decoded.bytes.toString(Charsets.UTF_8))
        else NeteasePresetParameters.fromFir(decoded.bytes)
        active = Active(NeteaseOriginalPreset(id, effect.name, decoded.type, decoded.bytes),
            if (effect.legacyMemberOriginal) owner?.uid else null, expires)
        prefs.edit().putLong("selected_id", id).apply()
        state.update { it.copy(selected = effect.name, selectedId = id, status = "参数已验证，播放后生效") }
    }

    private fun runTask(block: suspend () -> Unit) { scope.launch { task(block) } }
    private suspend fun task(block: suspend () -> Unit) = mutex.withLock {
        state.update { it.copy(busy = true) }
        try { block() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { state.update { it.copy(status = e.message?.take(160) ?: "音效操作失败") } }
        catch (_: LinkageError) { state.update { it.copy(status = "原版音效引擎不兼容") } }
        finally { state.update { it.copy(busy = false) } }
    }
    private fun JsonObject.num(key: String) = (get(key) as? JsonPrimitive)?.longOrNull
}
