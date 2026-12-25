// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.service

import com.daremediadownloader.android.BuildConfig
import com.daremediadownloader.android.data.DatabaseHelper
import com.daremediadownloader.android.model.ChangelogEntry
import com.daremediadownloader.android.model.GitHubStatsInfo
import com.daremediadownloader.android.model.ReleaseAssetStat
import com.daremediadownloader.android.model.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class GitHubService(private val db: DatabaseHelper) {

    suspend fun checkForUpdates(): UpdateInfo = withContext(Dispatchers.IO) {
        val current = BuildConfig.VERSION_NAME
        try {
            val json = httpGet(LATEST_RELEASE_API)
            parseLatestRelease(json, current)
        } catch (e: Exception) {
            UpdateInfo(
                currentVersion = current,
                latestVersion = current,
                isUpdateAvailable = false,
                releasePageUrl = "$REPO_HTML_URL/releases",
                message = "Dare Media Downloader $current (GitHub Releases: ${e.message ?: "offline"})"
            )
        }
    }

    suspend fun fetchChangelog(): Pair<List<ChangelogEntry>, String> = withContext(Dispatchers.IO) {
        try {
            val json = httpGet(RELEASES_API)
            val entries = parseChangelogJson(json)
            if (entries.isNotEmpty()) {
                db.saveCache(DatabaseHelper.KEY_CHANGELOG_CACHE, json)
                return@withContext entries to "GitHub Releases (${entries.size})"
            }
        } catch (_: Exception) {
            // Fall through to cache / bundled
        }

        val cached = db.loadCache(DatabaseHelper.KEY_CHANGELOG_CACHE)
        if (!cached.isNullOrBlank()) {
            val entries = runCatching { parseChangelogJson(cached) }.getOrDefault(emptyList())
            if (entries.isNotEmpty()) return@withContext entries to "Keširana istorija (${entries.size})"
        }

        val bundled = bundledChangelog()
        bundled to "Ugrađena istorija verzija (${bundled.size})"
    }

    suspend fun fetchStats(): GitHubStatsInfo = withContext(Dispatchers.IO) {
        try {
            val json = httpGet(RELEASES_API)
            db.saveCache(DatabaseHelper.KEY_STATS_CACHE, json)
            parseStatsJson(json, isFromCache = false, note = "GitHub Releases API")
        } catch (e: Exception) {
            val cached = db.loadCache(DatabaseHelper.KEY_STATS_CACHE)
            if (!cached.isNullOrBlank()) {
                runCatching {
                    parseStatsJson(cached, isFromCache = true, note = "Offline (keširani podaci)")
                }.getOrElse {
                    GitHubStatsInfo(repositoryUrl = REPO_HTML_URL, isFromCache = true, statusNote = "Offline: ${e.message}")
                }
            } else {
                GitHubStatsInfo(repositoryUrl = REPO_HTML_URL, isFromCache = true, statusNote = "Offline: ${e.message}")
            }
        }
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "Dare-Media-Downloader-Android/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val GITHUB_OWNER = "daretadija-code"
        const val ANDROID_REPO = "Dare-Media-Downloader-Android"
        const val WINDOWS_REPO = "Dare-Media-Downloader"
        const val REPO_HTML_URL = "https://github.com/$GITHUB_OWNER/$ANDROID_REPO"
        const val WINDOWS_REPO_HTML_URL = "https://github.com/$GITHUB_OWNER/$WINDOWS_REPO"
        const val LATEST_RELEASE_API = "https://api.github.com/repos/$GITHUB_OWNER/$ANDROID_REPO/releases/latest"
        const val RELEASES_API = "https://api.github.com/repos/$GITHUB_OWNER/$ANDROID_REPO/releases?per_page=30"
        const val AUTHOR_EMAIL = "dare.tadija@gmail.com"
        const val AUTHOR_TELEGRAM = "https://t.me/Dare988"

        fun normalizeVersion(raw: String?): String {
            if (raw.isNullOrBlank()) return "0.0"
            var s = raw.trim().trimStart('v', 'V')
            val dash = s.indexOf('-')
            if (dash > 0) s = s.substring(0, dash)
            return s
        }

        fun compareVersions(latest: String, current: String): Int {
            fun toParts(v: String): List<Int> {
                val p = normalizeVersion(v).split(".")
                return List(4) { i -> p.getOrNull(i)?.toIntOrNull() ?: 0 }
            }
            val a = toParts(latest)
            val b = toParts(current)
            for (i in 0..3) {
                if (a[i] != b[i]) return a[i].compareTo(b[i])
            }
            return 0
        }

        fun parseLatestRelease(json: String, currentVersion: String): UpdateInfo {
            val root = JSONObject(json)
            val tag = root.optString("tag_name", currentVersion)
            val latest = normalizeVersion(tag)
            val notes = root.optString("body", "")
            val htmlUrl = root.optString("html_url", "$REPO_HTML_URL/releases")
            val pub = root.optString("published_at", "").take(10)

            var apkUrl = ""
            var apkName = ""
            val assets = root.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    val name = a.optString("name", "")
                    val dl = a.optString("browser_download_url", "")
                    if (name.endsWith(".apk", true) && apkUrl.isBlank()) {
                        apkUrl = dl
                        apkName = name
                    }
                }
            }

            val newer = compareVersions(latest, currentVersion) > 0
            return UpdateInfo(
                currentVersion = currentVersion,
                latestVersion = latest,
                tagName = tag,
                isUpdateAvailable = newer,
                releaseNotes = notes,
                releasePageUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                apkFileName = apkName,
                publishedAt = pub,
                message = if (newer) {
                    "Nova verzija je dostupna: $latest (trenutna: $currentVersion)."
                } else {
                    "Koristite najnoviju verziju aplikacije Dare Media Downloader ($currentVersion)."
                }
            )
        }

        fun parseChangelogJson(json: String): List<ChangelogEntry> {
            val arr = JSONArray(json)
            val list = mutableListOf<ChangelogEntry>()
            for (i in 0 until arr.length()) {
                val rel = arr.optJSONObject(i) ?: continue
                if (rel.optBoolean("draft", false)) continue
                val tag = rel.optString("tag_name", "")
                val name = rel.optString("name").ifBlank { "Dare Media Downloader $tag" }
                val body = rel.optString("body").ifBlank { "Nema dodatnog opisa izmena." }
                val url = rel.optString("html_url", REPO_HTML_URL)
                val pub = rel.optString("published_at", "").take(10)
                list += ChangelogEntry(
                    version = normalizeVersion(tag),
                    tagName = tag,
                    title = name,
                    body = body.trim(),
                    publishedAt = pub,
                    releaseUrl = url,
                    isLatest = list.isEmpty()
                )
            }
            return list
        }

        fun parseStatsJson(json: String, isFromCache: Boolean, note: String): GitHubStatsInfo {
            val arr = JSONArray(json)
            var releaseCount = 0
            var latestTag = "-"
            var apkDownloads = 0L
            var otherDownloads = 0L
            val assets = mutableListOf<ReleaseAssetStat>()

            for (i in 0 until arr.length()) {
                val rel = arr.optJSONObject(i) ?: continue
                if (rel.optBoolean("draft", false)) continue
                releaseCount++
                val tag = rel.optString("tag_name", "-")
                val relName = rel.optString("name", tag)
                if (latestTag == "-") latestTag = tag
                val pub = rel.optString("published_at", "").take(10)

                val assetArr = rel.optJSONArray("assets") ?: continue
                for (j in 0 until assetArr.length()) {
                    val a = assetArr.optJSONObject(j) ?: continue
                    val name = a.optString("name", "")
                    if (name.endsWith(".txt", true) || name.endsWith(".json", true)) continue
                    val count = a.optLong("download_count", 0L)
                    val size = a.optLong("size", 0L)
                    val pkgType = if (name.endsWith(".apk", true)) {
                        apkDownloads += count
                        "Android APK"
                    } else {
                        otherDownloads += count
                        "Other"
                    }
                    assets += ReleaseAssetStat(
                        releaseTag = tag,
                        releaseName = relName,
                        assetName = name,
                        packageType = pkgType,
                        downloadCount = count,
                        sizeBytes = size,
                        publishedAt = pub
                    )
                }
            }

            return GitHubStatsInfo(
                repositoryUrl = REPO_HTML_URL,
                releaseCount = releaseCount,
                latestReleaseTag = latestTag,
                apkDownloads = apkDownloads,
                otherDownloads = otherDownloads,
                assets = assets,
                isFromCache = isFromCache,
                statusNote = note
            )
        }

        fun bundledChangelog(): List<ChangelogEntry> = listOf(
            ChangelogEntry(
                version = "4.3",
                tagName = "v4.3",
                title = "Dare Media Downloader 4.3 (Android)",
                publishedAt = "2026-12-25",
                releaseUrl = "$REPO_HTML_URL/releases/tag/v4.3",
                isLatest = true,
                body = """
                    What's New in 4.3 (Unified Windows & Android release):
                    • 20 complete languages: English (default), Srpski (latinica), Српски (ћирилица), Hrvatski, Bosanski, Deutsch, Français, Español, Italiano, Русский, Português, Polski, Türkçe, Nederlands, Українська, Čeština, Română, Български, Ελληνικά, Magyar.
                    • English is now the automatic default language on first launch.
                    • 100% localized UI across all tabs, menus, dialogs, player, downloads, settings, updates, and TalkBack labels.
                """.trimIndent()
            ),
            ChangelogEntry(
                version = "4.2",
                tagName = "v4.2",
                title = "Dare Media Downloader 4.2 (Android)",
                publishedAt = "2026-12-25",
                releaseUrl = "$REPO_HTML_URL/releases/tag/v4.2",
                isLatest = false,
                body = """
                    Prvo zvanično Android izdanje generacije 4.2 (u potpunosti usklađeno sa Windows verzijom 4.2):
                    • Pretraživanje YouTube videa, plejlista i SoundCloud sadržaja ili direktan unos/deljenje URL linka iz drugih aplikacija.
                    • 10 funkcionalnih audio formata: Dostupni/izvorni (MP3, M4A, OPUS, AAC) i Konvertovani putem FFmpeg (FLAC, WAV, OGG Vorbis, WMA, AIFF, AC3).
                    • 10 funkcionalnih video formata: Dostupni/izvorni (MP4, MKV, WEBM, MOV) i Konvertovani putem FFmpeg (AVI, WMV, FLV, MPEG, TS, 3GP) + izbor rezolucije (360p – 4K).
                    • Ugrađeni Media3 audio i video plejer sa podrazumevanom jačinom zvuka 50% (automatsko pamćenje), premotavanjem (-10s/+10s), direktnim strimovanjem i reprodukcijom preuzetih datoteka.
                    • Omiljeni sadržaji, Istorija preuzimanja, Plejliste, 10 jezika interfejsa, GitHub ažuriranja, Statistika, automatsko ažuriranje yt-dlp komponente i puna TalkBack pristupačnost.
                """.trimIndent()
            )
        )
    }
}
