package com.lin0721.linmusic.core.update.data

import com.lin0721.linmusic.core.update.domain.UpdateInfo
import com.lin0721.linmusic.core.update.domain.VersionCodeResolver
import kotlin.coroutines.cancellation.CancellationException

class UpdateRepository(private val api: GithubReleaseApi, private val carChannel: Boolean = false) {

    // 按渠道过滤后取 versionCode 最大的一条，仅当高于当前安装版本才视为"有更新"
    suspend fun fetchLatestUpdate(currentVersionCode: Int, allowPrerelease: Boolean): Result<UpdateInfo?> {
        return try {
            val releases = api.listReleases(if (carChannel) CAR_OWNER else GITHUB_OWNER, GITHUB_REPO)
            val candidate = releases
                .asSequence()
                .filterNot { it.draft }
                .filter { allowPrerelease || !it.prerelease }
                .mapNotNull { dto ->
                    if (carChannel) return@mapNotNull carUpdate(dto)
                    val versionCode = VersionCodeResolver.resolve(dto.tagName) ?: return@mapNotNull null
                    UpdateInfo(
                        versionName = dto.tagName,
                        versionCode = versionCode,
                        isPrerelease = dto.prerelease,
                        changelog = dto.body.orEmpty(),
                        releasePageUrl = dto.htmlUrl.ifBlank { "$RELEASES_URL/tag/${dto.tagName}" }
                    )
                }
                .maxByOrNull { it.versionCode }

            val hasUpdate = candidate != null && candidate.versionCode > currentVersionCode
            Result.success(if (hasUpdate) candidate else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // 车机版只识别 car-v<version>-<versionCode>，且必须包含独立 APK 和校验文件。
    private fun carUpdate(dto: GithubReleaseDto): UpdateInfo? {
        if (dto.draft || dto.prerelease) return null
        val match = CAR_TAG.matchEntire(dto.tagName) ?: return null
        val version = match.groupValues[1]
        val code = match.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
        val apkName = "Melodia-Car-$version.apk"
        val baseUrl = "$CAR_RELEASES_URL/download/${dto.tagName}"
        val apk = dto.assets.singleOrNull { it.name == apkName && it.browserDownloadUrl == "$baseUrl/$apkName" } ?: return null
        val checksum = dto.assets.singleOrNull { it.name == "SHA256SUMS" && it.browserDownloadUrl == "$baseUrl/SHA256SUMS" } ?: return null
        if (apk.size !in 1L..500_000_000L || checksum.size !in 1L..4096L) return null
        val digest = apk.digest?.removePrefix("sha256:")?.lowercase()
        if (digest != null && !Regex("[0-9a-f]{64}").matches(digest)) return null
        return UpdateInfo(
            versionName = version, versionCode = code, isPrerelease = false,
            changelog = dto.body.orEmpty(), releasePageUrl = "$CAR_RELEASES_URL/tag/${dto.tagName}",
            carApkUrl = apk.browserDownloadUrl, carApkSize = apk.size,
            carApkDigest = digest, carChecksumUrl = checksum.browserDownloadUrl
        )
    }

    companion object {
        private const val CAR_OWNER = "chq9938"
        private const val CAR_RELEASES_URL = "https://github.com/chq9938/Melodia/releases"
        private val CAR_TAG = Regex("car-v([0-9]+\\.[0-9]+\\.[0-9]+)-([0-9]+)")
        private const val GITHUB_OWNER = "ShuiGongYU"
        private const val GITHUB_REPO = "Melodia"
        const val REPOSITORY_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
        const val RELEASES_URL = "$REPOSITORY_URL/releases"
    }
}
