// SPDX-License-Identifier: GPL-3.0-only
// Adapted from CurrentMusicX, commit 8645860ea889e6c6816216e957911ce8daa5f067.
package io.github.currencortex.music.data.effects
import kotlinx.serialization.json.*
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class NeteaseSoundEffect(val id: Long, val name: String, val description: String,
    val artwork: String = "", val memberType: Int = 0, val soundType: Int = 1,
    val presetLink: String = "", val presetMd5: String = "", val strategyCode: String = "",
    val hasVipAuthStrategy: Boolean = false) {
    val compatibleOriginalResource: Boolean get() = soundType == 1 &&
        presetMd5.matches(Regex("[a-fA-F0-9]{32}")) && originalPresetUrl(presetLink) != null
    val legacyOriginalStrategy: Boolean get() = strategyCode.isBlank() && !hasVipAuthStrategy
    val publicOriginal: Boolean get() = memberType == 1 && legacyOriginalStrategy && compatibleOriginalResource
    val legacyVipOriginal: Boolean get() = memberType == 3 && legacyOriginalStrategy && compatibleOriginalResource
    val legacyMemberOriginal: Boolean get() = memberType in 3..4 && legacyOriginalStrategy && compatibleOriginalResource
}

internal fun originalPresetUrl(value: String): HttpUrl? = value.toHttpUrlOrNull()?.takeIf {
    it.isHttps && it.port == 443 && it.username.isEmpty() && it.password.isEmpty() &&
        (it.host == "music.126.net" || it.host.endsWith(".music.126.net")) &&
        it.encodedPath.endsWith(".ncae", ignoreCase = true) && it.fragment == null
}

/** Preserve original authorization fields; the material file hash differs from the sound hash. */
internal fun parseOriginalSoundEffect(row: JsonObject): NeteaseSoundEffect? {
    fun text(key: String) = (row[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
    fun number(key: String) = (row[key] as? JsonPrimitive)?.longOrNull
    val id = number("id")?.takeIf { it > 0 } ?: return null
    val name = text("name").trim().takeIf { it.isNotBlank() && it.length <= 200 } ?: return null
    if (row["soundMaterialList"] != null && row["soundMaterialList"] != JsonNull && row["soundMaterialList"] !is JsonArray) return null
    val files = row["soundMaterialList"] as? JsonArray
    fun validMaterial(file: JsonObject) =
        (file["md5"] as? JsonPrimitive)?.contentOrNull.orEmpty().matches(Regex("[a-fA-F0-9]{32}")) &&
            originalPresetUrl((file["link"] as? JsonPrimitive)?.contentOrNull.orEmpty().replace("http:", "https:")) != null
    // The Android home DTO can omit material type for its sole NCAE file. Do not infer
    // a type for an ambiguous list or override an explicit unsupported material type.
    val selected = if (!files.isNullOrEmpty()) {
        files.filterIsInstance<JsonObject>().firstOrNull {
            (it["type"] as? JsonPrimitive)?.longOrNull == 1L && validMaterial(it)
        } ?: (files.singleOrNull() as? JsonObject)?.takeIf {
            (it["type"] == null || it["type"] == JsonNull) && validMaterial(it)
        } ?: return null
    } else row
    val link = (selected["link"] as? JsonPrimitive)?.contentOrNull.orEmpty().replace("http:", "https:")
    val hash = (selected["md5"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    if (!hash.matches(Regex("[a-fA-F0-9]{32}")) || originalPresetUrl(link) == null) return null
    val memberType = number("type")?.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt() ?: return null
    val soundType = if (row.containsKey("soundType")) number("soundType")
        ?.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt() ?: return null else 1
    return NeteaseSoundEffect(id, name, text("subTitle").ifBlank { text("playerFloatLayerDesc") },
        text("newLightImg").ifBlank { text("imgUrl") }.replace("http:", "https:"),
        memberType = memberType, soundType = soundType, presetLink = link, presetMd5 = hash,
        strategyCode = when (val strategy = row["newVipStrategyCode"]) {
            null, JsonNull -> ""
            is JsonPrimitive -> strategy.contentOrNull?.trim().orEmpty()
            else -> "unsupported"
        }, hasVipAuthStrategy = row["vipAuthRespItem"]?.let { it != JsonNull } ?: false)
}
