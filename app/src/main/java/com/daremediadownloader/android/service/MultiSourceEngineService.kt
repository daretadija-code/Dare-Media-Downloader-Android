// Dare Media Downloader 5.0 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.service

import android.content.Context
import com.daremediadownloader.android.BuildConfig
import com.daremediadownloader.android.model.DownloadItem
import com.daremediadownloader.android.model.DownloadStatus
import com.daremediadownloader.android.model.MediaDownloadKind
import com.daremediadownloader.android.model.MediaSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Multi-source preview & dedicated non-YouTube download engines for Android (v5.0):
 *  - Direct HTTP Media Downloader (with Range resume + optional FFmpeg conversion)
 *  - HLS/DASH FFmpeg Stream Downloader
 *  - Podcast / RSS Feed Parser & Episode Downloader
 *  - Multi-Site yt-dlp Profiled Extractor (distinct from preserved YouTube engine)
 */
class MultiSourceEngineService(
    private val context: Context,
    private val ytDlpEngine: YtDlpEngineService
) {

    suspend fun inspectContentPreview(rawUrl: String): MediaContentPreview = withContext(Dispatchers.IO) {
        val detected = MediaSourceDetector.detect(rawUrl)
        if (detected.engine == DownloadEngineType.INVALID) {
            return@withContext MediaContentPreview(
                source = detected,
                title = rawUrl,
                warningMessage = detected.note
            )
        }
        if (detected.engine == DownloadEngineType.UNSUPPORTED_DRM) {
            return@withContext MediaContentPreview(
                source = detected,
                title = detected.platformName,
                contentType = "DRM Protected",
                warningMessage = detected.note
            )
        }

        when (detected.engine) {
            DownloadEngineType.DIRECT_MEDIA_HTTP -> inspectDirectHttp(detected)
            DownloadEngineType.HLS_DASH_STREAM -> inspectHlsDash(detected)
            DownloadEngineType.PODCAST_RSS_FEED -> inspectPodcastRss(detected)
            DownloadEngineType.YOUTUBE_EXISTING -> inspectViaYtDlp(detected, emptyList())
            else -> inspectViaYtDlp(detected, detected.extraYtDlpArgs)
        }
    }

    private fun inspectDirectHttp(detected: SourceDetectionResult): MediaContentPreview {
        val uri = runCatching { URI(detected.normalizedUrl) }.getOrNull()
        val host = uri?.host.orEmpty()
        val rawPathName = runCatching {
            URLDecoder.decode((uri?.rawPath ?: "").substringAfterLast('/'), "UTF-8")
        }.getOrDefault("")

        return try {
            val conn = (URL(detected.normalizedUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = true
                connectTimeout = 12_000
                readTimeout = 12_000
                setRequestProperty("User-Agent", "Dare-Media-Downloader-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                val contentLength = conn.contentLengthLong
                val contentType = conn.contentType?.substringBefore(';')?.trim().orEmpty()
                val acceptRanges = conn.getHeaderField("Accept-Ranges")
                    ?.equals("bytes", ignoreCase = true) == true
                val dispName = parseContentDispositionFileName(conn.getHeaderField("Content-Disposition"))
                val fileName = dispName.ifBlank { rawPathName }
                val title = fileName.substringBeforeLast('.').ifBlank { detected.platformName }
                val ext = fileName.substringAfterLast('.', "").uppercase().ifBlank { detected.contentKindHint }

                val fmtSummary = buildString {
                    append(ext)
                    if (contentType.isNotBlank()) append(" ($contentType)")
                    if (acceptRanges) append(" • Resume supported")
                }

                MediaContentPreview(
                    source = detected,
                    title = title,
                    author = host,
                    fileSizeDisplay = if (contentLength > 0) YtDlpEngineService.formatBytes(contentLength) else "-",
                    contentType = detected.platformName,
                    formatSummary = fmtSummary,
                    warningMessage = if (code in 200..299) "" else "Server returned HTTP $code."
                )
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            val fallbackTitle = rawPathName.substringBeforeLast('.').ifBlank { detected.normalizedUrl }
            MediaContentPreview(
                source = detected,
                title = fallbackTitle,
                author = host,
                contentType = detected.platformName,
                formatSummary = detected.contentKindHint,
                warningMessage = "HEAD probe unavailable (${e.message ?: "network"}); direct download can still be attempted."
            )
        }
    }

    private fun inspectHlsDash(detected: SourceDetectionResult): MediaContentPreview {
        val uri = runCatching { URI(detected.normalizedUrl) }.getOrNull()
        val host = uri?.host.orEmpty()
        val rawName = (uri?.rawPath ?: "").substringAfterLast('/').substringBeforeLast('.')
        return MediaContentPreview(
            source = detected,
            title = rawName.ifBlank { "$host (${detected.contentKindHint})" },
            author = host,
            contentType = detected.contentKindHint,
            formatSummary = "${detected.contentKindHint} via FFmpeg"
        )
    }

    private fun inspectPodcastRss(detected: SourceDetectionResult): MediaContentPreview {
        return try {
            val conn = (URL(detected.normalizedUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "Dare-Media-Downloader-Android/${BuildConfig.VERSION_NAME}")
            }
            val xml = try {
                if (conn.responseCode !in 200..299) throw RuntimeException("HTTP ${conn.responseCode}")
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
            parsePodcastRssXml(xml, detected)
        } catch (e: Exception) {
            MediaContentPreview(
                source = detected,
                title = detected.normalizedUrl,
                contentType = "Podcast / RSS Feed",
                warningMessage = "Failed to load RSS feed: ${e.message ?: "error"}"
            )
        }
    }

    private suspend fun inspectViaYtDlp(
        detected: SourceDetectionResult,
        extraArgs: List<String>
    ): MediaContentPreview {
        val item = ytDlpEngine.inspectUrl(detected.normalizedUrl, extraArgs)
        if (item == null) {
            return MediaContentPreview(
                source = detected,
                title = detected.normalizedUrl,
                contentType = detected.contentKindHint,
                warningMessage = if (detected.mayRequireCookies) {
                    "Could not load metadata. Private or login-gated posts may not be accessible without cookies."
                } else {
                    "Could not load metadata preview, but you may still attempt downloading."
                }
            )
        }

        val isCollection = item.isPlaylist || item.isChannel
        return MediaContentPreview(
            source = detected,
            title = item.title,
            author = item.author,
            durationDisplay = item.durationDisplay,
            fileSizeDisplay = item.fileSizeEstimate.ifBlank { "-" },
            contentType = item.contentType,
            thumbnailUrl = item.thumbnailUrl,
            isCollection = isCollection,
            itemCount = item.playlistItemCount ?: 0,
            formatSummary = if (isCollection && (item.playlistItemCount ?: 0) > 0) {
                "${item.playlistItemCount} items"
            } else {
                "${detected.platformName} (${detected.contentKindHint})"
            },
            warningMessage = if (detected.mayRequireCookies) detected.note else ""
        )
    }

    suspend fun executeNonYouTubeDownload(
        item: DownloadItem,
        detected: SourceDetectionResult,
        onUpdate: (DownloadItem) -> Unit
    ): DownloadItem = withContext(Dispatchers.IO) {
        if (!detected.isSupported) {
            return@withContext item.copy(
                status = DownloadStatus.FAILED,
                errorMessage = detected.note
            ).also(onUpdate)
        }

        when (detected.engine) {
            DownloadEngineType.DIRECT_MEDIA_HTTP -> executeDirectHttpDownload(item, onUpdate)
            DownloadEngineType.HLS_DASH_STREAM -> executeHlsDashDownload(item, onUpdate)
            DownloadEngineType.PODCAST_RSS_FEED -> executePodcastFeedDownload(item, detected, onUpdate)
            else -> ytDlpEngine.executeDownload(item, onUpdate, detected.extraYtDlpArgs)
        }
    }

    private suspend fun executeDirectHttpDownload(
        item: DownloadItem,
        onUpdate: (DownloadItem) -> Unit
    ): DownloadItem = withContext(Dispatchers.IO) {
        val stagingDir = File(context.cacheDir, "dmd_http_${item.id.take(8)}").apply { mkdirs() }
        var current = item.copy(status = DownloadStatus.DOWNLOADING, errorMessage = "")
        onUpdate(current)

        try {
            val uri = URI(item.url.trim())
            val rawName = URLDecoder.decode((uri.rawPath ?: "").substringAfterLast('/'), "UTF-8")
            val srcExt = rawName.substringAfterLast('.', "").lowercase().ifBlank {
                if (item.kind == MediaDownloadKind.AUDIO) "mp3" else "mp4"
            }
            val baseName = if (item.title.isNotBlank() && !item.title.startsWith("http", true)) {
                sanitizeFileName(item.title)
            } else {
                sanitizeFileName(rawName.substringBeforeLast('.')).ifBlank { "media_${System.currentTimeMillis()}" }
            }

            val destFile = File(stagingDir, "$baseName.$srcExt")
            val conn = (URL(item.url.trim()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Dare-Media-Downloader-Android/${BuildConfig.VERSION_NAME}")
            }

            try {
                val code = conn.responseCode
                if (code !in 200..299) throw RuntimeException("HTTP $code")
                val totalBytes = conn.contentLengthLong
                if (totalBytes > 0) {
                    current = current.copy(fileSize = YtDlpEngineService.formatBytes(totalBytes))
                    onUpdate(current)
                }

                val startNs = System.nanoTime()
                var lastUiNs = startNs
                var downloaded = 0L
                val buffer = ByteArray(65536)

                BufferedInputStream(conn.inputStream).use { input ->
                    FileOutputStream(destFile).use { output ->
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.nanoTime()
                            if (now - lastUiNs >= 250_000_000L) {
                                lastUiNs = now
                                val elapsedSec = ((now - startNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                                val bps = downloaded / elapsedSec
                                val speedStr = "${YtDlpEngineService.formatBytes(bps.toLong())}/s"
                                val pct = if (totalBytes > 0) (downloaded * 100.0 / totalBytes).coerceIn(0.0, 100.0) else current.progressPercent
                                val eta = if (totalBytes > 0 && bps > 0) {
                                    YtDlpEngineService.formatDuration((totalBytes - downloaded) / bps)
                                } else "-"
                                current = current.copy(
                                    progressPercent = pct,
                                    speed = speedStr,
                                    eta = eta,
                                    fileSize = YtDlpEngineService.formatBytes(if (totalBytes > 0) totalBytes else downloaded)
                                )
                                onUpdate(current)
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            if (!isActive) {
                return@withContext current.copy(status = DownloadStatus.CANCELLED).also(onUpdate)
            }

            var workingFile = destFile
            val targetFmt = item.format.trim().lowercase()
            if (targetFmt.isNotBlank() && !targetFmt.equals(srcExt, ignoreCase = true) && ytDlpEngine.ensureInitialized()) {
                current = current.copy(status = DownloadStatus.CONVERTING)
                onUpdate(current)
                val conv = FfmpegConversionHelper.convertMedia(
                    context = context,
                    inputFile = workingFile,
                    kind = item.kind,
                    targetFormat = targetFmt,
                    quality = item.quality
                )
                if (conv.isFailure) {
                    return@withContext current.copy(
                        status = DownloadStatus.FAILED,
                        errorMessage = "FFmpeg: ${conv.exceptionOrNull()?.message ?: "conversion error"}"
                    ).also(onUpdate)
                }
                workingFile = conv.getOrThrow()
            }

            val published = ytDlpEngine.publishToPublicDownloads(workingFile, item.kind)
            current.copy(
                status = DownloadStatus.COMPLETED,
                progressPercent = 100.0,
                eta = "00:00",
                fileSize = YtDlpEngineService.formatBytes(workingFile.length()),
                outputPath = published
            ).also(onUpdate)
        } catch (e: Exception) {
            current.copy(
                status = DownloadStatus.FAILED,
                errorMessage = e.message ?: "Direct HTTP download error"
            ).also(onUpdate)
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    private suspend fun executeHlsDashDownload(
        item: DownloadItem,
        onUpdate: (DownloadItem) -> Unit
    ): DownloadItem = withContext(Dispatchers.IO) {
        if (!ytDlpEngine.ensureInitialized()) {
            return@withContext item.copy(status = DownloadStatus.FAILED, errorMessage = "FFmpeg engine not initialized.").also(onUpdate)
        }
        val ffmpeg = FfmpegConversionHelper.findFfmpegBinary(context)
            ?: return@withContext item.copy(status = DownloadStatus.FAILED, errorMessage = "FFmpeg binary not available.").also(onUpdate)

        val stagingDir = File(context.cacheDir, "dmd_hls_${item.id.take(8)}").apply { mkdirs() }
        var current = item.copy(status = DownloadStatus.DOWNLOADING, errorMessage = "")
        onUpdate(current)

        try {
            val baseName = sanitizeFileName(
                if (item.title.startsWith("http", true)) "stream_${System.currentTimeMillis()}" else item.title
            )
            val targetFmt = item.format.trim().lowercase().ifBlank { if (item.kind == MediaDownloadKind.AUDIO) "mp3" else "mp4" }
            val outFile = File(stagingDir, "$baseName.$targetFmt")

            val args = if (item.kind == MediaDownloadKind.VIDEO && targetFmt in setOf("mp4", "mkv", "ts")) {
                buildList {
                    addAll(listOf("-y", "-hide_banner", "-loglevel", "error", "-i", item.url.trim(), "-c", "copy"))
                    if (targetFmt == "mp4") addAll(listOf("-bsf:a", "aac_adtstoasc"))
                    add(outFile.absolutePath)
                }
            } else if (item.kind == MediaDownloadKind.AUDIO) {
                FfmpegConversionHelper.buildAudioConversionArgs(item.url.trim(), outFile.absolutePath, targetFmt, item.quality)
            } else {
                FfmpegConversionHelper.buildVideoConversionArgs(item.url.trim(), outFile.absolutePath, targetFmt)
            }

            val pb = ProcessBuilder(listOf(ffmpeg.absolutePath) + args)
            val libDir = File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")
            if (libDir.exists()) {
                val existing = pb.environment()["LD_LIBRARY_PATH"].orEmpty()
                pb.environment()["LD_LIBRARY_PATH"] = if (existing.isBlank()) libDir.absolutePath else "${libDir.absolutePath}:$existing"
            }
            pb.redirectErrorStream(true)
            val proc = pb.start()
            val outText = proc.inputStream.bufferedReader().use { it.readText() }
            val code = proc.waitFor()

            if (code != 0 || !outFile.exists() || outFile.length() == 0L) {
                return@withContext current.copy(
                    status = DownloadStatus.FAILED,
                    errorMessage = outText.takeLast(300).ifBlank { "FFmpeg stream download error ($code)" }
                ).also(onUpdate)
            }

            val published = ytDlpEngine.publishToPublicDownloads(outFile, item.kind)
            current.copy(
                status = DownloadStatus.COMPLETED,
                progressPercent = 100.0,
                eta = "00:00",
                fileSize = YtDlpEngineService.formatBytes(outFile.length()),
                outputPath = published
            ).also(onUpdate)
        } catch (e: Exception) {
            current.copy(
                status = DownloadStatus.FAILED,
                errorMessage = e.message ?: "HLS/DASH stream error"
            ).also(onUpdate)
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    private suspend fun executePodcastFeedDownload(
        item: DownloadItem,
        detected: SourceDetectionResult,
        onUpdate: (DownloadItem) -> Unit
    ): DownloadItem = withContext(Dispatchers.IO) {
        val preview = inspectPodcastRss(detected)
        if (preview.items.isEmpty()) {
            return@withContext item.copy(
                status = DownloadStatus.FAILED,
                errorMessage = preview.warningMessage.ifBlank { "No downloadable episodes found in RSS feed." }
            ).also(onUpdate)
        }

        val targets = if (item.isPlaylist) preview.items.take(30) else listOf(preview.items.first())
        var completed = 0
        var lastResult = item
        for ((index, ep) in targets.withIndex()) {
            if (!isActive) return@withContext item.copy(status = DownloadStatus.CANCELLED).also(onUpdate)
            val epItem = item.copy(title = ep.title, url = ep.url, isPlaylist = false)
            val res = executeDirectHttpDownload(epItem) { sub ->
                if (!item.isPlaylist) {
                    onUpdate(item.copy(
                        title = ep.title,
                        status = sub.status,
                        progressPercent = sub.progressPercent,
                        speed = sub.speed,
                        eta = sub.eta,
                        fileSize = sub.fileSize,
                        outputPath = sub.outputPath
                    ))
                }
            }
            if (res.status == DownloadStatus.COMPLETED) {
                completed++
                lastResult = res
            } else if (!item.isPlaylist) {
                return@withContext item.copy(status = DownloadStatus.FAILED, errorMessage = res.errorMessage).also(onUpdate)
            }
            if (item.isPlaylist) {
                onUpdate(item.copy(
                    status = DownloadStatus.DOWNLOADING,
                    progressPercent = ((index + 1) * 100.0 / targets.size).coerceIn(0.0, 100.0)
                ))
            }
        }

        if (completed == 0) {
            item.copy(status = DownloadStatus.FAILED, errorMessage = "Failed to download episodes from RSS feed.").also(onUpdate)
        } else {
            item.copy(
                status = DownloadStatus.COMPLETED,
                progressPercent = 100.0,
                eta = "00:00",
                fileSize = lastResult.fileSize,
                outputPath = if (item.isPlaylist) "$completed episodes -> Download/Dare Media Downloader" else lastResult.outputPath
            ).also(onUpdate)
        }
    }

    companion object {
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val WHITESPACE_REGEX = Regex("\\s+")

        fun parsePodcastRssXml(xmlText: String, detected: SourceDetectionResult): MediaContentPreview {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }
            val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlText.toByteArray(Charsets.UTF_8)))
            val channel = doc.getElementsByTagName("channel").item(0) as? Element ?: doc.documentElement

            fun firstChildText(parent: Element?, vararg names: String): String {
                if (parent == null) return ""
                val children = parent.childNodes
                for (i in 0 until children.length) {
                    val node = children.item(i)
                    if (node is Element && names.any { node.tagName.equals(it, ignoreCase = true) }) {
                        val txt = node.textContent?.trim().orEmpty()
                        if (txt.isNotBlank()) return txt
                    }
                }
                return ""
            }

            val feedTitle = firstChildText(channel, "title").ifBlank { "Podcast Feed" }
            val feedAuthor = firstChildText(channel, "itunes:author", "author", "managingEditor")
            val feedDesc = stripHtml(firstChildText(channel, "description"))

            val episodes = mutableListOf<MediaSearchResult>()
            val itemNodes = doc.getElementsByTagName("item")
            for (i in 0 until itemNodes.length) {
                val itemEl = itemNodes.item(i) as? Element ?: continue
                var enclosureUrl = ""
                var enclosureType = "audio/mpeg"
                var enclosureLen = 0L

                val children = itemEl.childNodes
                for (j in 0 until children.length) {
                    val child = children.item(j)
                    if (child is Element && child.tagName.equals("enclosure", ignoreCase = true)) {
                        enclosureUrl = child.getAttribute("url").trim()
                        enclosureType = child.getAttribute("type").ifBlank { "audio/mpeg" }
                        enclosureLen = child.getAttribute("length").toLongOrNull() ?: 0L
                        break
                    }
                }
                if (enclosureUrl.isBlank()) continue

                val epTitle = firstChildText(itemEl, "title").ifBlank { "Episode ${episodes.size + 1}" }
                val rawDur = firstChildText(itemEl, "itunes:duration")
                val durDisplay = rawDur.toDoubleOrNull()?.let { YtDlpEngineService.formatDuration(it) }
                    ?: rawDur.ifBlank { "-" }

                episodes += MediaSearchResult(
                    id = firstChildText(itemEl, "guid").ifBlank { enclosureUrl },
                    title = epTitle,
                    author = feedAuthor.ifBlank { feedTitle },
                    durationDisplay = durDisplay,
                    contentType = if (enclosureType.startsWith("video", true)) "Podcast Video" else "Podcast Audio",
                    source = "Podcast RSS",
                    url = enclosureUrl,
                    fileSizeEstimate = if (enclosureLen > 0) YtDlpEngineService.formatBytes(enclosureLen) else ""
                )
            }

            return MediaContentPreview(
                source = detected,
                title = feedTitle,
                author = feedAuthor,
                contentType = "Podcast / RSS Feed",
                isCollection = true,
                itemCount = episodes.size,
                formatSummary = if (episodes.isNotEmpty()) "${episodes.size} episodes (Direct HTTP)" else "No audio enclosures found",
                descriptionSnippet = if (feedDesc.length > 240) feedDesc.take(240) + "..." else feedDesc,
                items = episodes,
                warningMessage = if (episodes.isEmpty()) "No downloadable audio/video enclosures found in this RSS feed." else ""
            )
        }

        private fun parseContentDispositionFileName(header: String?): String {
            if (header.isNullOrBlank()) return ""
            val m = Regex("""filename\*?=(?:UTF-8'')?"?([^";]+)""", RegexOption.IGNORE_CASE).find(header)
            return m?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }

        fun sanitizeFileName(name: String): String {
            val cleaned = name.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
            return if (cleaned.length > 100) cleaned.take(100).trim() else cleaned
        }

        private fun stripHtml(raw: String): String =
            WHITESPACE_REGEX.replace(HTML_TAG_REGEX.replace(raw, " "), " ").trim()
    }
}
