package com.moez.QKSMS.common.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.moez.QKSMS.BuildConfig
import com.moez.QKSMS.R
import com.moez.QKSMS.common.widget.QkDialog
import io.reactivex.Single
import io.reactivex.schedulers.Schedulers
import org.json.JSONObject
import timber.log.Timber
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpdateManager @Inject constructor(
    private val context: Context
) {

    data class UpdateInfo(
        val hasUpdate: Boolean,
        val latestTag: String,
        val releaseName: String,
        val changelog: String,
        val downloadUrl: String
    )

    fun checkForUpdate(): Single<UpdateInfo> {
        return Single.fromCallable {
            try {
                fetchFromApi()
            } catch (apiError: Throwable) {
                Timber.w(apiError, "GitHub API fetch failed, falling back to releases/latest redirect")
                try {
                    fetchFromWebRedirect()
                } catch (redirectError: Throwable) {
                    Timber.e(redirectError, "Web redirect check failed as well")
                    throw redirectError
                }
            }
        }.subscribeOn(Schedulers.io())
    }

    private fun fetchFromApi(): UpdateInfo {
        val endpoint = URL("https://api.github.com/repos/entr0pia/rlsms/releases/latest")
        val conn = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "RLSMS-Android")
            setRequestProperty("Accept", "application/vnd.github.v3+json")
        }

        val responseCode = conn.responseCode
        if (responseCode !in 200..299) {
            throw IllegalStateException("GitHub API returned $responseCode")
        }

        val response = conn.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(response)

        val tagName = json.optString("tag_name", "").trim()
        val releaseName = json.optString("name", tagName)
        val body = formatChangelog(json.optString("body", ""), isChineseLocale())
        val htmlUrl = json.optString("html_url", "https://github.com/entr0pia/rlsms/releases")
        val apkUrls = mutableListOf<String>()
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val assetName = asset.optString("name", "")
                if (assetName.endsWith(".apk", ignoreCase = true)) {
                    val url = asset.optString("browser_download_url", "")
                    if (url.isNotBlank()) {
                        apkUrls.add(url)
                    }
                }
            }
        }
        val downloadUrl = selectBestApkUrl(apkUrls, Build.SUPPORTED_ABIS) ?: htmlUrl

        val hasUpdate = isNewerVersion(BuildConfig.VERSION_NAME, tagName)
        return UpdateInfo(
            hasUpdate = hasUpdate,
            latestTag = tagName,
            releaseName = releaseName,
            changelog = body,
            downloadUrl = downloadUrl
        )
    }

    private fun fetchFromWebRedirect(): UpdateInfo {
        val endpoint = URL("https://github.com/entr0pia/rlsms/releases/latest")
        val conn = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile; rv:100.0) Gecko/100.0 Firefox/100.0")
        }

        val responseCode = conn.responseCode
        var targetLocation = conn.getHeaderField("Location") ?: ""

        if (responseCode in 300..399 && targetLocation.isNotBlank()) {
            // Example targetLocation: https://github.com/entr0pia/rlsms/releases/tag/v3.11
        } else if (responseCode == 200) {
            targetLocation = conn.url.toString()
        } else {
            throw IllegalStateException("GitHub releases/latest returned $responseCode")
        }

        val tagName = targetLocation.substringAfterLast("/").trim()
        if (tagName.isBlank() || tagName == "latest") {
            throw IllegalStateException("Failed to parse tag name from location: $targetLocation")
        }

        val cleanTag = tagName
        val apkDownloadUrl = extractApkUrl(cleanTag)
        val changelog = extractChangelogFromWeb(cleanTag)
        val hasUpdate = isNewerVersion(BuildConfig.VERSION_NAME, cleanTag)

        return UpdateInfo(
            hasUpdate = hasUpdate,
            latestTag = cleanTag,
            releaseName = "Release $cleanTag",
            changelog = changelog,
            downloadUrl = apkDownloadUrl
        )
    }

    private fun extractChangelogFromWeb(cleanTag: String): String {
        val releasePageUrl = "https://github.com/entr0pia/rlsms/releases/tag/$cleanTag"
        return try {
            val conn = (URL(releasePageUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile; rv:100.0) Gecko/100.0 Firefox/100.0")
            }
            if (conn.responseCode in 200..299) {
                val html = conn.inputStream.bufferedReader().use { it.readText() }
                val rawNotes = parseReleaseNotesFromHtml(html)
                formatChangelog(rawNotes, isChineseLocale())
            } else {
                ""
            }
        } catch (e: Throwable) {
            Timber.w(e, "Failed to extract release notes from web page")
            ""
        }
    }

    private fun isChineseLocale(): Boolean {
        val locale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context.resources.configuration.locales[0]
        } else {
            @Suppress("DEPRECATION")
            context.resources.configuration.locale
        } ?: Locale.getDefault()
        return locale.language.equals("zh", ignoreCase = true)
    }

    private fun extractApkUrl(cleanTag: String): String {
        val releasePageUrl = "https://github.com/entr0pia/rlsms/releases/tag/$cleanTag"
        val assetsUrl = "https://github.com/entr0pia/rlsms/releases/expanded_assets/$cleanTag"
        return try {
            val conn = (URL(assetsUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile; rv:100.0) Gecko/100.0 Firefox/100.0")
            }
            if (conn.responseCode in 200..299) {
                val html = conn.inputStream.bufferedReader().use { it.readText() }
                val regex = Regex("""href=["'](/[^"']+/releases/download/[^"']+\.apk)["']""", RegexOption.IGNORE_CASE)
                val apkUrls = regex.findAll(html)
                    .map { "https://github.com" + it.groupValues[1] }
                    .distinct()
                    .toList()
                selectBestApkUrl(apkUrls, Build.SUPPORTED_ABIS) ?: releasePageUrl
            } else {
                releasePageUrl
            }
        } catch (e: Throwable) {
            Timber.w(e, "Failed to extract APK download URL from expanded_assets")
            releasePageUrl
        }
    }

    fun showUpdateDialog(activity: Activity, updateInfo: UpdateInfo) {
        if (activity.isFinishing || activity.isDestroyed) return

        QkDialog(activity).apply {
            title = context.getString(R.string.about_update_new_version, updateInfo.latestTag)
            subtitle = if (updateInfo.changelog.isNotBlank()) updateInfo.changelog else null
            positiveButton = R.string.about_update_download
            positiveButtonListener = {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(updateInfo.downloadUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                activity.startActivity(intent)
            }
            negativeButton = R.string.about_update_later
        }.show()
    }

    fun showNoUpdateDialog(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return

        QkDialog(activity).apply {
            titleRes = R.string.about_check_update_title
            subtitle = context.getString(R.string.about_update_current_latest, BuildConfig.VERSION_NAME)
            positiveButton = android.R.string.ok
        }.show()
    }

    fun showCheckUpdateErrorDialog(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return

        QkDialog(activity).apply {
            titleRes = R.string.about_check_update_title
            subtitleRes = R.string.about_update_failed
            positiveButton = android.R.string.ok
        }.show()
    }

    private fun isNewerVersion(currentVersion: String, latestTag: String): Boolean {
        if (latestTag.isBlank()) return false
        val cleanCurrent = currentVersion.trim().removePrefix("v").removePrefix("V")
        val cleanLatest = latestTag.trim().removePrefix("v").removePrefix("V")
        val currentParts = cleanCurrent.split(".").mapNotNull { it.toIntOrNull() }
        val latestParts = cleanLatest.split(".").mapNotNull { it.toIntOrNull() }
        val length = maxOf(currentParts.size, latestParts.size)
        for (i in 0 until length) {
            val cur = currentParts.getOrElse(i) { 0 }
            val lat = latestParts.getOrElse(i) { 0 }
            if (lat > cur) return true
            if (lat < cur) return false
        }
        return false
    }

    companion object {
        private const val SECTION_ZH = "更新日志"
        private const val SECTION_EN = "Changelog"

        internal fun parseReleaseNotesFromHtml(html: String): String {
            val bodyRegex = Regex(
                """data-test-selector=["']body-content["'][^>]*>(.*?)</div>""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            )
            val block = bodyRegex.find(html)?.groupValues?.get(1) ?: return ""
            val withLineBreaks = block
                .replace(Regex("""<h[1-6][^>]*>(.*?)</h[1-6]>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))) { match ->
                    "\n### ${match.groupValues[1].trim()}\n"
                }
                .replace(Regex("""<li[^>]*>(.*?)</li>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))) { match ->
                    "- ${match.groupValues[1].trim()}\n"
                }
                .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("""</p>""", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("""<[^>]+>"""), "")
            return unescapeHtml(withLineBreaks).trim()
        }

        internal fun formatChangelog(raw: String, preferChinese: Boolean): String {
            if (raw.isBlank()) return ""

            val normalized = raw
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .lines()
                .filterNot { line ->
                    val trimmed = line.trim()
                    trimmed.startsWith("**Full Changelog**:", ignoreCase = true) ||
                        trimmed.startsWith("Full Changelog:", ignoreCase = true)
                }
                .joinToString("\n")
                .trim()

            val sections = parseMarkdownSections(normalized)
            val selected = if (sections.isNotEmpty()) {
                val zh = sections[SECTION_ZH]
                val en = sections[SECTION_EN]
                when {
                    preferChinese && !zh.isNullOrBlank() -> zh
                    !preferChinese && !en.isNullOrBlank() -> en
                    !zh.isNullOrBlank() -> zh
                    !en.isNullOrBlank() -> en
                    else -> normalized
                }
            } else {
                normalized
            }

            return selected
                .lines()
                .map { it.trim() }
                .map { line ->
                    when {
                        line.startsWith("- ") -> "• ${line.removePrefix("- ").trim()}"
                        line.startsWith("* ") -> "• ${line.removePrefix("* ").trim()}"
                        else -> line
                    }
                }
                .joinToString("\n")
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
        }

        private fun parseMarkdownSections(text: String): Map<String, String> {
            val result = linkedMapOf<String, String>()
            var currentTitle: String? = null
            val buffer = StringBuilder()

            fun flush() {
                val title = currentTitle ?: return
                val content = buffer.toString().trim()
                if (content.isNotEmpty()) {
                    result[title] = content
                }
                buffer.setLength(0)
            }

            for (line in text.lines()) {
                val headingMatch = Regex("""^#{1,6}\s+(.+)$""").matchEntire(line.trim())
                if (headingMatch != null) {
                    flush()
                    currentTitle = headingMatch.groupValues[1].trim()
                } else if (currentTitle != null) {
                    buffer.append(line).append('\n')
                }
            }
            flush()
            return result
        }

        private fun unescapeHtml(text: String): String {
            return text
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&#x27;", "'")
                .replace("&nbsp;", " ")
        }

        internal fun selectBestApkUrl(apkUrls: List<String>, supportedAbis: Array<String>): String? {
            if (apkUrls.isEmpty()) return null
            if (apkUrls.size == 1) return apkUrls.first()

            fun findByToken(token: String): String? {
                val pattern = Regex("(^|[^a-z0-9])${Regex.escape(token.lowercase())}([^a-z0-9]|$)")
                return apkUrls.firstOrNull { url ->
                    val fileName = url.substringAfterLast("/").substringBefore("?").lowercase()
                    pattern.containsMatchIn(fileName)
                }
            }

            // 优先匹配设备主 ABI，避免在 x86_64 等转译设备上误选 ARM 单架构包
            val primaryAbi = supportedAbis.firstOrNull()
            if (!primaryAbi.isNullOrBlank()) {
                findByToken(primaryAbi)?.let { return it }
            }

            findByToken("universal")?.let { return it }

            for (abi in supportedAbis.drop(1)) {
                if (abi.isNotBlank()) {
                    findByToken(abi)?.let { return it }
                }
            }

            return apkUrls.first()
        }
    }
}
