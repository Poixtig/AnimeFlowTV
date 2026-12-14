package com.animeflow.tv.core.network

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.animeflow.tv.core.model.GithubRelease
import com.animeflow.tv.core.model.ReleaseAsset
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

object VersionComparator {
    private val versionRegex = Regex(
        """^v?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([a-zA-Z]+)\.?(\d+)?)?""",
        RegexOption.IGNORE_CASE,
    )

    private data class ParsedVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val preRank: Int,
        val preNum: Int,
    ) : Comparable<ParsedVersion> {
        override fun compareTo(other: ParsedVersion): Int {
            return compareValuesBy(
                this,
                other,
                { it.major },
                { it.minor },
                { it.patch },
                { it.preRank },
                { it.preNum },
            )
        }
    }

    private fun parse(raw: String): ParsedVersion {
        val m = versionRegex.find(raw.trim()) ?: return ParsedVersion(0, 0, 0, 0, 0)
        val major = m.groupValues[1].toIntOrNull() ?: 0
        val minor = m.groupValues[2].toIntOrNull() ?: 0
        val patch = m.groupValues[3].toIntOrNull() ?: 0
        val preLabel = m.groupValues[4].lowercase()
        val preNum = m.groupValues[5].toIntOrNull() ?: 0
        val preRank = when {
            preLabel.isEmpty() -> 100 // Stable release > pre-releases
            preLabel.startsWith("rc") -> 30
            preLabel.startsWith("beta") -> 20
            preLabel.startsWith("alpha") -> 10
            else -> 5
        }
        return ParsedVersion(major, minor, patch, preRank, preNum)
    }

    fun isNewer(remoteTag: String, currentVersion: String): Boolean {
        return parse(remoteTag) > parse(currentVersion)
    }
}

data class UpdateCheckResult(
    val release: GithubRelease,
    val usedMirror: RulesMirror,
    val hasUpdate: Boolean,
    val currentVersion: String,
)

sealed interface DownloadProgress {
    data object Idle : DownloadProgress
    data class Downloading(
        val mirror: RulesMirror,
        val bytesRead: Long,
        val totalBytes: Long,
        val percent: Int,
    ) : DownloadProgress
    data class Ready(val file: File, val mirror: RulesMirror) : DownloadProgress
    data class Error(val message: String) : DownloadProgress
}

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named("refresh") private val httpClient: OkHttpClient,
    private val json: Json,
) {
    fun getCurrentVersionName(): String {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0.0-alpha03"
        }.getOrDefault("1.0.0-alpha03")
    }

    fun getCurrentVersionCode(): Long {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        }.getOrDefault(3L)
    }

    suspend fun checkLatestRelease(preferredMirror: RulesMirror): Result<UpdateCheckResult> = withContext(Dispatchers.IO) {
        val currentVersion = getCurrentVersionName()
        val candidates = RulesMirror.orderedReleaseMirrors(preferredMirror)
        var lastError: Throwable? = null

        for (mirror in candidates) {
            val apiResult = runCatching { fetchViaReleasesApi(mirror) }
            val release = apiResult.getOrNull() ?: runCatching { fetchViaAtomFeed(mirror) }.getOrNull()
            if (release != null) {
                return@withContext Result.success(
                    UpdateCheckResult(
                        release = release,
                        usedMirror = mirror,
                        hasUpdate = VersionComparator.isNewer(release.tagName, currentVersion),
                        currentVersion = currentVersion,
                    )
                )
            }
            lastError = apiResult.exceptionOrNull()
        }

        Result.failure(lastError ?: IllegalStateException("所有镜像源均无法连接 GitHub Releases"))
    }

    private fun fetchViaReleasesApi(mirror: RulesMirror): GithubRelease? {
        val url = mirror.resolveUrl(NetworkEndpoints.GITHUB_RELEASES_API)
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AnimeFlowTV-Updater")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val list = json.decodeFromString(ListSerializer(GithubRelease.serializer()), body)
            return list.firstOrNull { it.tagName.isNotBlank() }
        }
    }

    private fun fetchViaAtomFeed(mirror: RulesMirror): GithubRelease? {
        val url = mirror.resolveUrl(NetworkEndpoints.GITHUB_RELEASES_ATOM)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "AnimeFlowTV-Updater")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val xml = resp.body?.string().orEmpty()
            return parseLatestFromAtom(xml)
        }
    }

    internal fun parseLatestFromAtom(xml: String): GithubRelease? {
        val entryMatch = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL).find(xml) ?: return null
        val entry = entryMatch.groupValues[1]
        val tag = Regex("""/releases/tag/([^"<]+)""").find(entry)?.groupValues?.getOrNull(1)?.trim()
            ?: return null
        val title = Regex("""<title>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
            .find(entry)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val fixedApkUrl = "${NetworkEndpoints.GITHUB_REPO_RELEASES_BASE}/$tag/AnimeFlowTV.apk"
        return GithubRelease(
            tagName = tag,
            name = title.ifBlank { tag },
            body = "通过 Atom 镜像索引获取到最新版本 $tag",
            htmlUrl = "https://github.com/Poixtig/AnimeFlowTV/releases/tag/$tag",
            prerelease = tag.contains("-"),
            assets = listOf(
                ReleaseAsset(
                    name = "AnimeFlowTV.apk",
                    size = 0L,
                    browserDownloadUrl = fixedApkUrl,
                )
            ),
        )
    }

    fun resolveApkAsset(release: GithubRelease): ReleaseAsset {
        val apkAssets = release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        return apkAssets.firstOrNull { it.name.equals("AnimeFlowTV.apk", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
            ?: ReleaseAsset(
                name = "AnimeFlowTV.apk",
                size = 0L,
                browserDownloadUrl = "${NetworkEndpoints.GITHUB_REPO_RELEASES_BASE}/${release.tagName}/AnimeFlowTV.apk",
            )
    }

    fun downloadApk(release: GithubRelease, preferredMirror: RulesMirror): Flow<DownloadProgress> = flow {
        val asset = resolveApkAsset(release)
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean older cached APKs
        updatesDir.listFiles()?.forEach { old ->
            if (old.name.endsWith(".apk")) runCatching { old.delete() }
        }
        val targetFile = File(updatesDir, "AnimeFlowTV-${release.tagName}.apk")
        val tempFile = File(updatesDir, "AnimeFlowTV-${release.tagName}.apk.part")

        val candidates = RulesMirror.orderedReleaseMirrors(preferredMirror)
        var lastError: String? = null

        for (mirror in candidates) {
            val downloadUrl = mirror.resolveUrl(asset.browserDownloadUrl)
            emit(DownloadProgress.Downloading(mirror = mirror, bytesRead = 0L, totalBytes = asset.size, percent = 0))

            val attempt = runCatching {
                val req = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "AnimeFlowTV-Updater")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body ?: error("空响应体")
                    val total = body.contentLength().takeIf { it > 0L } ?: asset.size
                    var readTotal = 0L
                    var lastEmittedPercent = -1

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                readTotal += read
                                val percent = if (total > 0L) ((readTotal * 100L) / total).toInt().coerceIn(0, 100) else 0
                                if (percent != lastEmittedPercent) {
                                    lastEmittedPercent = percent
                                    emit(
                                        DownloadProgress.Downloading(
                                            mirror = mirror,
                                            bytesRead = readTotal,
                                            totalBytes = total,
                                            percent = percent,
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    // Validate ZIP/APK magic header ("PK") and minimum size (> 1 MB)
                    if (tempFile.length() < 1_000_000L) {
                        error("文件大小异常（${tempFile.length()} bytes），镜像可能返回了错误页")
                    }
                    val magic = ByteArray(2)
                    tempFile.inputStream().use { it.read(magic) }
                    if (magic[0] != 0x50.toByte() || magic[1] != 0x4B.toByte()) {
                        error("下载文件非有效 APK 安装包")
                    }
                    if (targetFile.exists()) targetFile.delete()
                    check(tempFile.renameTo(targetFile)) { "重命名安装包失败" }
                }
            }

            if (attempt.isSuccess) {
                emit(DownloadProgress.Ready(file = targetFile, mirror = mirror))
                return@flow
            } else {
                tempFile.delete()
                lastError = "${mirror.label}: ${attempt.exceptionOrNull()?.message}"
            }
        }

        emit(DownloadProgress.Error(lastError ?: "所有镜像下载均失败，请检查网络连接"))
    }.flowOn(Dispatchers.IO)

    fun installApk(apkFile: File): Result<Unit> {
        if (!apkFile.exists()) {
            return Result.failure(IllegalStateException("安装包文件不存在，请重新下载"))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(permIntent) }
            return Result.failure(IllegalStateException("请在系统设置中允许 AnimeFlowTV 安装未知应用，授权后再次点击安装"))
        }

        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
