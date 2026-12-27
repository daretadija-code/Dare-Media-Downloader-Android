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
        val bundled = bundledChangelog()
        try {
            val json = httpGet(RELEASES_API)
            val entries = parseChangelogJson(json)
            if (entries.isNotEmpty()) {
                val merged = mergeBundledAndRemote(bundled, entries)
                db.saveCache(DatabaseHelper.KEY_CHANGELOG_CACHE, json)
                return@withContext merged to "Release history (${merged.size})"
            }
        } catch (_: Exception) {
            // Fall through to cache / bundled
        }

        val cached = db.loadCache(DatabaseHelper.KEY_CHANGELOG_CACHE)
        if (!cached.isNullOrBlank()) {
            val entries = runCatching { parseChangelogJson(cached) }.getOrDefault(emptyList())
            if (entries.isNotEmpty()) {
                val merged = mergeBundledAndRemote(bundled, entries)
                return@withContext merged to "Cached release history (${merged.size})"
            }
        }

        bundled to "Built-in release history (${bundled.size})"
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

        private val SHA_LINE_REGEX = Regex("^[0-9a-fA-F]{64}\\s+\\S+")
        private val MD_LINK_REGEX = Regex("\\[([^\\]]+)\\]\\(([^)]+)\\)")
        private val MULTI_BLANK_REGEX = Regex("\\n{3,}")

        /**
         * Strips author biography/contact, privacy policy, download links, and SHA-256 blocks
         * so What's New displays EXCLUSIVELY version changes.
         */
        fun sanitizeReleaseNotesBody(rawBody: String?): String {
            if (rawBody.isNullOrBlank()) return ""
            val lines = rawBody.replace("\r\n", "\n").split("\n")
            val sb = StringBuilder()
            var skipSection = false
            var inCodeBlock = false

            for (rawLine in lines) {
                val trimmed = rawLine.trim()
                if (trimmed.startsWith("```")) {
                    inCodeBlock = !inCodeBlock
                    continue
                }
                if (inCodeBlock && skipSection) continue

                if (trimmed.startsWith("#")) {
                    val heading = trimmed.trimStart('#').trim().lowercase()
                    if ("preuzimanje" in heading ||
                        "download" in heading ||
                        "direktni link" in heading ||
                        "sha-256" in heading ||
                        "checksum" in heading ||
                        "kontrolni zbir" in heading ||
                        "o autoru" in heading ||
                        "about the author" in heading ||
                        "biografij" in heading ||
                        "politika privatnosti" in heading ||
                        "privacy policy" in heading
                    ) {
                        skipSection = true
                        continue
                    }
                    skipSection = false
                    if (heading.startsWith("dare media downloader")) continue
                }

                if (skipSection) continue

                val lower = trimmed.lowercase()
                if (trimmed == "---" || trimmed == "***") continue
                if (lower.startsWith("**autor") || lower.startsWith("**author") ||
                    lower.startsWith("autor:") || lower.startsWith("author:") ||
                    lower.startsWith("**licenca") || lower.startsWith("**license") ||
                    lower.startsWith("**verzija") || lower.startsWith("**version") ||
                    lower.startsWith("**minimalna verzija") || lower.startsWith("**podrazumevani jezik") ||
                    "dare.tadija@gmail.com" in lower ||
                    "t.me/dare988" in lower ||
                    "/releases/download/" in lower ||
                    "/releases/tag/" in lower ||
                    "politika privatnosti" in lower ||
                    "privacy policy" in lower ||
                    "nije profesionalni programer" in lower ||
                    "not a professional programmer" in lower
                ) {
                    continue
                }
                if (SHA_LINE_REGEX.matches(trimmed)) continue

                val cleanedLine = MD_LINK_REGEX.replace(rawLine) { m ->
                    val url = m.groupValues[2]
                    if (url.contains("/releases/", true) || url.contains("t.me/", true)) ""
                    else m.groupValues[1]
                }.trimEnd()

                if (cleanedLine.isBlank() && sb.isEmpty()) continue
                sb.appendLine(cleanedLine)
            }

            return MULTI_BLANK_REGEX.replace(sb.toString(), "\n\n").trim()
        }

        fun mergeBundledAndRemote(
            bundled: List<ChangelogEntry>,
            remote: List<ChangelogEntry>
        ): List<ChangelogEntry> {
            val byVersion = LinkedHashMap<String, ChangelogEntry>()
            for (b in bundled) {
                byVersion[b.version.lowercase()] = b.copy(body = sanitizeReleaseNotesBody(b.body))
            }
            for (r in remote) {
                val cleanBody = sanitizeReleaseNotesBody(r.body)
                if (cleanBody.isBlank()) continue
                val key = r.version.lowercase()
                if (!byVersion.containsKey(key)) {
                    byVersion[key] = r.copy(body = cleanBody)
                }
            }
            return byVersion.values
                .sortedWith { a, b -> compareVersions(b.version, a.version) }
                .mapIndexed { idx, entry -> entry.copy(isLatest = idx == 0) }
        }

        fun parseChangelogJson(json: String): List<ChangelogEntry> {
            val arr = JSONArray(json)
            val list = mutableListOf<ChangelogEntry>()
            for (i in 0 until arr.length()) {
                val rel = arr.optJSONObject(i) ?: continue
                if (rel.optBoolean("draft", false)) continue
                val tag = rel.optString("tag_name", "")
                val name = rel.optString("name").ifBlank { "Dare Media Downloader $tag" }
                val rawBody = rel.optString("body")
                val cleanBody = sanitizeReleaseNotesBody(rawBody).ifBlank { "No additional release notes." }
                val url = rel.optString("html_url", REPO_HTML_URL)
                val pub = rel.optString("published_at", "").take(10)
                list += ChangelogEntry(
                    version = normalizeVersion(tag),
                    tagName = tag,
                    title = name,
                    body = cleanBody,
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
                version = "5.0",
                tagName = "v5.0",
                title = "Dare Media Downloader 5.0 (Android)",
                publishedAt = "2026-12-27",
                releaseUrl = "$REPO_HTML_URL/releases/tag/v5.0",
                isLatest = true,
                body = """
                    What's New in 5.0:
                    • Automatic URL Source Detection & Multi-Engine Architecture: pasting or sharing a link automatically recognizes the source and selects the right download engine.
                    • Existing YouTube System Preserved: YouTube downloads, Shorts, Playlists, Channels, progressive stream playback, and yt-dlp updates remain untouched.
                    • Expanded Multi-Site Support with Dedicated Engines:
                      - Multi-Site Extractor Engine (yt-dlp site profiles) for SoundCloud, Vimeo, Dailymotion, TikTok, Instagram, Facebook, X (Twitter), Twitch, Reddit, Bandcamp, Mixcloud, Rumble, Odysee, Bilibili, VK, OK.ru, Internet Archive, BBC, TED, ARTE, RTS/RTV, and 1000+ public sites.
                      - Native Direct HTTP Media Downloader for direct audio/video links (.mp3, .m4a, .flac, .wav, .ogg, .opus, .mp4, .mkv, .webm, .mov, .avi) with optional FFmpeg conversion.
                      - FFmpeg HLS/DASH Stream Engine for public .m3u8 and .mpd manifests.
                      - Native Podcast & RSS Feed Engine with episode listing, preview, playback, and direct download.
                      - Honest DRM Detection: clearly informs users when a URL belongs to a DRM-protected platform (Netflix, Spotify, Disney+, Max, Prime Video, Apple TV+, etc.).
                    • Pre-Download Content Preview: inspect title, author, source, engine, duration, file size, format summary, and podcast/playlist items before downloading.
                    • Rebuilt What's New Tab: strictly shows version changes for 5.0 and previous versions with search and Copy buttons (no author bio, privacy policy, or download links).
                    • Reorganized About Tab: author details, biography, contact, privacy notice, supported engines, TalkBack guidance, and GPL-3.0 license cleanly organized in About.
                    • Added Android App Bundle (AAB) packaging alongside signed universal APK.
                """.trimIndent()
            ),
            ChangelogEntry(
                version = "4.6",
                tagName = "v4.6",
                title = "Dare Media Downloader 4.6 (Android)",
                publishedAt = "2026-12-26",
                releaseUrl = "$REPO_HTML_URL/releases/tag/v4.6",
                isLatest = false,
                body = """
                    What's New in 4.6:
                    • Inline TalkBack-accessible song context menu directly below the selected search item without leaving the list.
                    • Improved YouTube stream playback with android_vr/tv/web_embedded client resolution.
                    • Added search result limit selector (10–250) and channel search scope.
                """.trimIndent()
            ),
            ChangelogEntry(
                version = "4.5",
                tagName = "v4.5",
                title = "Dare Media Downloader 4.5 (Android)",
                publishedAt = "2026-12-26",
                releaseUrl = "$REPO_HTML_URL/releases/tag/v4.5",
                isLatest = false,
                body = """
                    What's New in 4.5:
                    • Tabbed Settings organization (General, Downloads, Player, Updates, What's New) with full TalkBack support.
                    • Copy Version Info and Copy Complete What's New Text actions.
                """.trimIndent()
            ),
            ChangelogEntry(
                version = "4.4",
                tagName = "v4.4",
                title = "Dare Media Downloader 4.4 (Android)",
                publishedAt = "2026-12-26",
                releaseUrl = "$REPO_HTML_URL/releases/tag/v4.4",
                isLatest = false,
                body = """
                    What's New in 4.4:
                    • Fixed Back-button navigation during playback so returning from Player never closes the app.
                    • Preserved TalkBack focus in Downloads list when adding new items.
                    • Added playback speed control, video screen toggle, and database backup/restore.
                """.trimIndent()
            ),
            ChangelogEntry(
                version = "4.3",
                tagName = "v4.3",
                title = "Dare Media Downloader 4.3 (Android)",
                publishedAt = "2026-12-25",
                releaseUrl = "$REPO_HTML_URL/releases/tag/v4.3",
                isLatest = false,
                body = """
                    What's New in 4.3:
                    • Expanded multilingual support to 20 complete languages with English default on first launch.
                    • Complete UI localization across all tabs, menus, dialogs, player, downloads, settings, updates, and TalkBack labels.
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
                    Initial Android release (4.2):
                    • Search YouTube videos, playlists, and SoundCloud or paste/share a direct URL.
                    • 10 audio formats (4 native + 6 FFmpeg) and 10 video formats (4 native + 6 FFmpeg) with resolution selector (360p–4K).
                    • Built-in Media3 player with 50% default volume, Favorites, History, Playlists, yt-dlp updates, and TalkBack accessibility.
                """.trimIndent()
            )
        )
    }
}
