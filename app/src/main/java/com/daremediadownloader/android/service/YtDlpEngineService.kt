// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.service

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.daremediadownloader.android.model.DownloadItem
import com.daremediadownloader.android.model.DownloadStatus
import com.daremediadownloader.android.model.MediaDownloadKind
import com.daremediadownloader.android.model.MediaSearchResult
import com.daremediadownloader.android.model.SearchScope
import com.daremediadownloader.android.model.SupportedFormatOptions
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.Locale

class YtDlpEngineService(private val context: Context) {

    private val initMutex = Mutex()
    @Volatile
    var isYtDlpReady: Boolean = false
        private set

    @Volatile
    var isFfmpegReady: Boolean = false
        private set

    @Volatile
    var initError: String = ""
        private set

    suspend fun ensureInitialized(): Boolean = withContext(Dispatchers.IO) {
        if (isYtDlpReady) return@withContext true
        initMutex.withLock {
            if (isYtDlpReady) return@withLock true
            try {
                YoutubeDL.getInstance().init(context.applicationContext)
                isYtDlpReady = true
                initError = ""
            } catch (e: Exception) {
                initError = e.message ?: "yt-dlp init failed"
                return@withLock false
            }
            try {
                FFmpeg.getInstance().init(context.applicationContext)
                isFfmpegReady = true
            } catch (_: Exception) {
                isFfmpegReady = false
            }
            true
        }
    }

    suspend fun getVersion(): String = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) return@withContext "N/A"
        runCatching {
            YoutubeDL.getInstance().version(context.applicationContext) ?: "yt-dlp"
        }.getOrDefault("yt-dlp")
    }

    suspend fun updateYtDlp(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) return@withContext false to initError
        try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                context.applicationContext,
                YoutubeDL.UpdateChannel.STABLE
            )
            val version = getVersion()
            true to "yt-dlp ($status) — $version"
        } catch (e: Exception) {
            false to (e.message ?: "yt-dlp update failed")
        }
    }

    suspend fun resolvePlayableStreamUrl(mediaUrl: String, audioOnly: Boolean = false): Result<String> =
        withContext(Dispatchers.IO) {
            if (!ensureInitialized()) return@withContext Result.failure(IllegalStateException(initError))
            val trimmed = mediaUrl.trim()
            val isYt = "youtube.com" in trimmed.lowercase() || "youtu.be" in trimmed.lowercase()
            val formatExpr = if (audioOnly) {
                "bestaudio[ext=m4a]/bestaudio[ext=mp3]/bestaudio/best"
            } else {
                "best[ext=mp4][vcodec!=none][acodec!=none]/best[vcodec!=none][acodec!=none]/bestaudio[ext=m4a]/best"
            }

            val attempts = buildList<String?> {
                if (isYt) add("youtube:player_client=android_vr,tv,web_embedded")
                add(null)
            }

            var lastErr = "No playable stream URL returned."
            for (extractorArgs in attempts) {
                try {
                    val req = YoutubeDLRequest(trimmed).apply {
                        addOption("-f", formatExpr)
                        addOption("-g")
                        addOption("--no-playlist")
                        addOption("--no-warnings")
                        if (!extractorArgs.isNullOrBlank()) {
                            addOption("--extractor-args", extractorArgs)
                        }
                    }
                    val resp = YoutubeDL.getInstance().execute(req)
                    val firstUrl = resp.out.lineSequence()
                        .map { it.trim() }
                        .firstOrNull { it.startsWith("http://", true) || it.startsWith("https://", true) }
                    if (!firstUrl.isNullOrBlank()) {
                        return@withContext Result.success(firstUrl)
                    }
                    if (resp.err.isNotBlank()) lastErr = resp.err
                } catch (e: Exception) {
                    lastErr = e.message ?: lastErr
                }
            }
            Result.failure(RuntimeException(lastErr))
        }

    suspend fun search(
        query: String,
        scope: SearchScope,
        maxResults: Int = 15
    ): Result<List<MediaSearchResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
        if (!ensureInitialized()) return@withContext Result.failure(IllegalStateException(initError))

        try {
            if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                val inspected = inspectUrl(trimmed)
                return@withContext Result.success(listOfNotNull(inspected))
            }

            val limit = maxResults.coerceIn(5, 500)
            val list = when (scope) {
                SearchScope.YOUTUBE_VIDEOS_ONLY ->
                    executeSearchSpec("ytsearch$limit:$trimmed", forcePlaylist = false)
                SearchScope.YOUTUBE_PLAYLISTS_ONLY ->
                    executePlaylistSearch(buildYouTubePlaylistSearchUrl(trimmed), limit)
                SearchScope.YOUTUBE_CHANNELS_ONLY ->
                    executePlaylistSearch(buildYouTubeChannelSearchUrl(trimmed), limit).map {
                        it.copy(isChannel = true, isPlaylist = false, contentType = "Channel", durationDisplay = "-")
                    }
                SearchScope.SOUNDCLOUD ->
                    executeSearchSpec("scsearch$limit:$trimmed", forcePlaylist = false)
                SearchScope.YOUTUBE_VIDEOS_AND_PLAYLISTS -> coroutineScope {
                    val videoCount = maxOf(5, (limit * 0.7).toInt())
                    val playlistCount = maxOf(3, limit - videoCount)
                    val vDeferred = async { executeSearchSpec("ytsearch$videoCount:$trimmed", false) }
                    val pDeferred = async { executePlaylistSearch(buildYouTubePlaylistSearchUrl(trimmed), playlistCount) }
                    val videos = vDeferred.await()
                    val playlists = pDeferred.await()
                    val merged = mutableListOf<MediaSearchResult>()
                    var vi = 0
                    var pi = 0
                    while (vi < videos.size || pi < playlists.size) {
                        var k = 0
                        while (k < 3 && vi < videos.size) {
                            merged += videos[vi++]
                            k++
                        }
                        if (pi < playlists.size) {
                            merged += playlists[pi++]
                        }
                    }
                    merged
                }
            }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun inspectUrl(url: String, extraArgs: List<String> = emptyList()): MediaSearchResult? = withContext(Dispatchers.IO) {
        if (url.isBlank() || !ensureInitialized()) return@withContext null
        runCatching {
            val req = YoutubeDLRequest(url.trim()).apply {
                addOption("--dump-single-json")
                addOption("--flat-playlist")
                addOption("--no-warnings")
                var i = 0
                while (i < extraArgs.size) {
                    val opt = extraArgs[i]
                    if (opt.startsWith("--") && i + 1 < extraArgs.size && !extraArgs[i + 1].startsWith("--")) {
                        addOption(opt, extraArgs[i + 1])
                        i += 2
                    } else {
                        addOption(opt)
                        i++
                    }
                }
            }
            val resp = YoutubeDL.getInstance().execute(req)
            parseJsonLines(resp.out, forcePlaylist = false).firstOrNull()
        }.getOrNull()
    }

    suspend fun loadPlaylistItems(playlistUrl: String, maxItems: Int = 100): Result<List<MediaSearchResult>> =
        withContext(Dispatchers.IO) {
            if (playlistUrl.isBlank()) return@withContext Result.success(emptyList())
            if (!ensureInitialized()) return@withContext Result.failure(IllegalStateException(initError))
            try {
                val req = YoutubeDLRequest(playlistUrl.trim()).apply {
                    addOption("--flat-playlist")
                    addOption("--dump-json")
                    addOption("--yes-playlist")
                    addOption("--playlist-end", maxItems.coerceIn(1, 500).toString())
                    addOption("--no-warnings")
                    addOption("--ignore-errors")
                }
                val resp = YoutubeDL.getInstance().execute(req)
                Result.success(parseJsonLines(resp.out, forcePlaylist = false))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun executeSearchSpec(spec: String, forcePlaylist: Boolean): List<MediaSearchResult> {
        val req = YoutubeDLRequest(spec).apply {
            addOption("--flat-playlist")
            addOption("--dump-json")
            addOption("--no-warnings")
            addOption("--ignore-errors")
        }
        val resp = YoutubeDL.getInstance().execute(req)
        return parseJsonLines(resp.out, forcePlaylist)
    }

    private fun executePlaylistSearch(playlistSearchUrl: String, maxPlaylists: Int): List<MediaSearchResult> {
        val req = YoutubeDLRequest(playlistSearchUrl).apply {
            addOption("--flat-playlist")
            addOption("--dump-json")
            addOption("--playlist-end", maxPlaylists.toString())
            addOption("--no-warnings")
            addOption("--ignore-errors")
        }
        val resp = YoutubeDL.getInstance().execute(req)
        return parseJsonLines(resp.out, forcePlaylist = true)
    }

    fun cancelDownload(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
    }

    suspend fun executeDownload(
        item: DownloadItem,
        onUpdate: (DownloadItem) -> Unit,
        extraArgs: List<String> = emptyList()
    ): DownloadItem = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) {
            return@withContext item.copy(
                status = DownloadStatus.FAILED,
                errorMessage = initError.ifBlank { "yt-dlp engine is not initialized." }
            )
        }

        val stagingDir = File(context.cacheDir, "dmd_dl_${item.id.take(8)}").apply { mkdirs() }
        var current = item.copy(status = DownloadStatus.DOWNLOADING, errorMessage = "")
        onUpdate(current)

        try {
            val req = buildDownloadRequest(item, stagingDir, extraArgs)
            var lastPath = ""

            YoutubeDL.getInstance().execute(req, item.id) { progress, etaInSeconds, line ->
                val pct = if (progress >= 0f) progress.toDouble() else current.progressPercent
                val etaStr = if (etaInSeconds >= 0) formatDuration(etaInSeconds.toDouble()) else current.eta
                val parsed = parseProgressLine(line, current.copy(progressPercent = pct, eta = etaStr))
                if (parsed.outputPath.isNotBlank()) lastPath = parsed.outputPath
                current = parsed
                onUpdate(current)
            }

            // Locate downloaded file(s) in stagingDir
            val producedFiles = stagingDir.walkTopDown()
                .filter { it.isFile && it.length() > 0 && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                .toList()

            if (producedFiles.isEmpty()) {
                return@withContext current.copy(
                    status = DownloadStatus.FAILED,
                    errorMessage = "Preuzimanje nije kreiralo izlaznu datoteku."
                )
            }

            val finalPaths = mutableListOf<String>()
            var totalBytes = 0L

            for (srcFile in producedFiles) {
                var workingFile = srcFile
                if (FfmpegConversionHelper.requiresFfmpegPostConversion(item.kind, item.format)) {
                    current = current.copy(status = DownloadStatus.CONVERTING)
                    onUpdate(current)
                    val conv = FfmpegConversionHelper.convertMedia(
                        context = context,
                        inputFile = workingFile,
                        kind = item.kind,
                        targetFormat = item.format,
                        quality = item.quality
                    )
                    if (conv.isFailure) {
                        return@withContext current.copy(
                            status = DownloadStatus.FAILED,
                            errorMessage = "FFmpeg: ${conv.exceptionOrNull()?.message ?: "conversion error"}"
                        )
                    }
                    workingFile = conv.getOrThrow()
                }

                totalBytes += workingFile.length()
                val published = publishToPublicDownloads(workingFile, item.kind)
                finalPaths += published
            }

            val displayPath = if (finalPaths.size == 1) finalPaths.first()
            else "${finalPaths.size} fajlova -> Download/Dare Media Downloader"

            current.copy(
                status = DownloadStatus.COMPLETED,
                progressPercent = 100.0,
                eta = "00:00",
                fileSize = formatBytes(totalBytes),
                outputPath = displayPath
            ).also(onUpdate)
        } catch (e: Exception) {
            val isCancelled = e.message?.contains("cancel", true) == true ||
                e.message?.contains("destroy", true) == true ||
                e is InterruptedException
            current.copy(
                status = if (isCancelled) DownloadStatus.CANCELLED else DownloadStatus.FAILED,
                errorMessage = if (isCancelled) "" else (e.message ?: "Download error")
            ).also(onUpdate)
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    private fun buildDownloadRequest(item: DownloadItem, targetDir: File, extraArgs: List<String> = emptyList()): YoutubeDLRequest {
        val req = YoutubeDLRequest(item.url.trim())
        req.addOption("--newline")
        req.addOption("--progress")
        req.addOption("--continue")
        req.addOption("--no-warnings")
        req.addOption("--restrict-filenames")
        var idx = 0
        while (idx < extraArgs.size) {
            val opt = extraArgs[idx]
            if (opt.startsWith("--") && idx + 1 < extraArgs.size && !extraArgs[idx + 1].startsWith("--")) {
                req.addOption(opt, extraArgs[idx + 1])
                idx += 2
            } else {
                req.addOption(opt)
                idx++
            }
        }

        if (item.isPlaylist) {
            req.addOption("--yes-playlist")
            req.addOption("--ignore-errors")
        } else {
            req.addOption("--no-playlist")
        }

        val template = if (item.isPlaylist) {
            File(targetDir, "%(playlist_index)02d - %(title).80s.%(ext)s").absolutePath
        } else {
            File(targetDir, "%(title).100s.%(ext)s").absolutePath
        }
        req.addOption("-o", template)

        if (item.kind == MediaDownloadKind.AUDIO) {
            val fmt = item.format.trim().lowercase().ifBlank { "mp3" }
            val ytAudioFmt = FfmpegConversionHelper.mapToYtDlpAudioFormat(fmt)
            req.addOption("-f", "bestaudio/best")
            req.addOption("-x")
            req.addOption("--audio-format", ytAudioFmt)
            if (ytAudioFmt == "mp3") {
                val q = item.quality.trim().ifBlank { "192K" }.let {
                    if (!it.endsWith("K", true) && it != "0") "${it}K" else it
                }
                req.addOption("--audio-quality", q)
            } else {
                req.addOption("--audio-quality", "0")
            }
            if (!FfmpegConversionHelper.requiresFfmpegPostConversion(MediaDownloadKind.AUDIO, fmt)) {
                req.addOption("--embed-metadata")
            }
        } else {
            val fmt = item.format.trim().lowercase().ifBlank { "mp4" }
            val res = SupportedFormatOptions.findVideoResolution(item.quality)
            val selector = if (res.maxHeight != null) {
                "bestvideo[height<=${res.maxHeight}]+bestaudio/best[height<=${res.maxHeight}]/best"
            } else {
                "bestvideo+bestaudio/best"
            }
            req.addOption("-f", selector)
            val mergeContainer = if (FfmpegConversionHelper.requiresFfmpegPostConversion(MediaDownloadKind.VIDEO, fmt)) {
                "mkv"
            } else {
                fmt
            }
            req.addOption("--merge-output-format", mergeContainer)
        }
        return req
    }

    internal fun publishToPublicDownloads(sourceFile: File, kind: MediaDownloadKind): String {
        val ext = sourceFile.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: if (kind == MediaDownloadKind.AUDIO) "audio/*" else "video/*"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relPath = "${Environment.DIRECTORY_DOWNLOADS}/Dare Media Downloader"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri: Uri? = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { inp -> inp.copyTo(out) }
                }
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                return uri.toString()
            }
        }

        // Android 8-9 or fallback
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "Dare Media Downloader"
        ).apply { mkdirs() }
        val dest = uniqueFile(dir, sourceFile.name)
        sourceFile.copyTo(dest, overwrite = true)
        MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mime), null)
        return dest.absolutePath
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val base = candidate.nameWithoutExtension
        val ext = candidate.extension
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, if (ext.isNotEmpty()) "${base}_$idx.$ext" else "${base}_$idx")
            idx++
        }
        return candidate
    }

    companion object {
        private val PROGRESS_REGEX = Regex(
            """\[download\]\s+(?<pct>\d+(?:\.\d+)?)%\s+of\s+~?(?<size>\S+)(?:\s+at\s+(?<speed>\S+))?(?:\s+ETA\s+(?<eta>\S+))?"""
        )
        private val DEST_REGEX = Regex(
            """^(?:\[download\]|\[ExtractAudio\])\s+Destination:\s+(.+)$|^\[Merger\]\s+Merging formats into\s+"?(.+?)"?$"""
        )

        fun buildYouTubePlaylistSearchUrl(query: String): String {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
            return "https://www.youtube.com/results?search_query=$encoded&sp=EgIQAw%253D%253D"
        }

        fun parseProgressLine(line: String?, item: DownloadItem): DownloadItem {
            if (line.isNullOrBlank()) return item
            val trimmed = line.trim()

            DEST_REGEX.find(trimmed)?.let { m ->
                val path = m.groupValues[1].ifBlank { m.groupValues[2] }.trim().trim('"')
                val status = if (trimmed.startsWith("[ExtractAudio]", true) || trimmed.startsWith("[Merger]", true)) {
                    DownloadStatus.CONVERTING
                } else {
                    item.status
                }
                return item.copy(
                    outputPath = path.ifBlank { item.outputPath },
                    status = status
                )
            }

            PROGRESS_REGEX.find(trimmed)?.let { m ->
                val pct = m.groups["pct"]?.value?.toDoubleOrNull() ?: item.progressPercent
                val size = m.groups["size"]?.value?.trim() ?: item.fileSize
                val speed = m.groups["speed"]?.value?.trim() ?: item.speed
                val eta = m.groups["eta"]?.value?.trim() ?: item.eta
                return item.copy(
                    progressPercent = pct,
                    fileSize = size,
                    speed = speed,
                    eta = eta,
                    status = DownloadStatus.DOWNLOADING
                )
            }

            if (trimmed.startsWith("[ExtractAudio]", true) ||
                trimmed.startsWith("[Merger]", true) ||
                trimmed.startsWith("[Metadata]", true)
            ) {
                return item.copy(status = DownloadStatus.CONVERTING)
            }

            return item
        }

        fun parseJsonLines(jsonLines: String, forcePlaylist: Boolean = false): List<MediaSearchResult> {
            val results = mutableListOf<MediaSearchResult>()
            if (jsonLines.isBlank()) return results

            for (rawLine in jsonLines.lineSequence()) {
                val line = rawLine.trim()
                if (!line.startsWith("{")) continue
                runCatching {
                    val root = JSONObject(line)
                    val title = root.optString("title").ifBlank { root.optString("fulltitle", "Bez naziva") }
                    val id = root.optString("id", "")
                    var url = root.optString("webpage_url").ifBlank { root.optString("url", "") }
                    val ieKey = root.optString("ie_key")
                        .ifBlank { root.optString("extractor_key") }
                        .ifBlank { root.optString("extractor", "Web") }
                    val typeField = root.optString("_type", "")

                    val isPlaylist = forcePlaylist ||
                        typeField.equals("playlist", true) ||
                        (url.contains("list=", true) && !url.contains("watch?v=", true))

                    if (url.isNotBlank() && !url.startsWith("http", true)) {
                        url = if (isPlaylist) "https://www.youtube.com/playlist?list=$url"
                        else "https://www.youtube.com/watch?v=$url"
                    } else if (url.isBlank() && id.isNotBlank()) {
                        url = if (isPlaylist) "https://www.youtube.com/playlist?list=$id"
                        else "https://www.youtube.com/watch?v=$id"
                    }

                    val author = root.optString("uploader")
                        .ifBlank { root.optString("channel") }
                        .ifBlank { root.optString("artist") }
                        .ifBlank { root.optString("creator", "") }

                    val durationSec = if (root.has("duration") && !root.isNull("duration")) {
                        root.optDouble("duration", -1.0).takeIf { it > 0 }
                    } else null
                    val durationStr = root.optString("duration_string").ifBlank { formatDuration(durationSec) }

                    val playlistCount = when {
                        root.has("playlist_count") && !root.isNull("playlist_count") -> root.optInt("playlist_count")
                        root.has("entries") && root.optJSONArray("entries") != null -> root.optJSONArray("entries")!!.length()
                        else -> null
                    }

                    var thumb = root.optString("thumbnail", "")
                    if (thumb.isBlank()) {
                        val thumbs = root.optJSONArray("thumbnails")
                        if (thumbs != null && thumbs.length() > 0) {
                            thumb = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url", "") ?: ""
                        }
                    }

                    val source = normalizeSourceName(ieKey, url)
                    results += MediaSearchResult(
                        id = id,
                        title = title,
                        author = author,
                        durationSeconds = durationSec,
                        durationDisplay = if (isPlaylist) "Plejlista" else durationStr,
                        contentType = if (isPlaylist) "Plejlista" else if (source == "SoundCloud") "Audio" else "Video / Audio",
                        isPlaylist = isPlaylist,
                        playlistItemCount = playlistCount,
                        thumbnailUrl = thumb,
                        source = source,
                        url = url
                    )
                }
            }
            return results
        }

        fun formatDuration(seconds: Double?): String {
            if (seconds == null || seconds <= 0) return "-"
            val total = seconds.toLong()
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
            else String.format(Locale.US, "%d:%02d", m, s)
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0) return "-"
            val units = arrayOf("B", "KB", "MB", "GB")
            var value = bytes.toDouble()
            var idx = 0
            while (value >= 1024.0 && idx < units.lastIndex) {
                value /= 1024.0
                idx++
            }
            return String.format(Locale.US, "%.2f %s", value, units[idx])
        }

        fun normalizeSourceName(ieKey: String, url: String): String {
            val detected = MediaSourceDetector.detect(url)
            if (detected.engine != DownloadEngineType.INVALID && detected.platformName.isNotBlank()) {
                val host = runCatching { java.net.URI(detected.normalizedUrl).host?.removePrefix("www.") }.getOrNull()
                if (detected.platformName != host) return detected.platformName
            }
            val lower = "$ieKey $url".lowercase()
            return when {
                "youtube" in lower || "youtu.be" in lower -> "YouTube"
                "dailymotion" in lower -> "Dailymotion"
                "vimeo" in lower -> "Vimeo"
                "tiktok" in lower -> "TikTok"
                "facebook" in lower || "fb.watch" in lower -> "Facebook"
                "instagram" in lower -> "Instagram"
                "twitter" in lower || "x.com" in lower -> "X (Twitter)"
                "twitch" in lower -> "Twitch"
                "reddit" in lower || "redd.it" in lower -> "Reddit"
                "bandcamp" in lower -> "Bandcamp"
                "mixcloud" in lower -> "Mixcloud"
                "rumble" in lower -> "Rumble"
                "odysee" in lower -> "Odysee"
                "bbc" in lower -> "BBC"
                "soundcloud" in lower -> "SoundCloud"
                "archive.org" in lower -> "Internet Archive"
                else -> ieKey.ifBlank { "Web" }
            }
        }

        fun buildYouTubeChannelSearchUrl(query: String): String {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            return "https://www.youtube.com/results?search_query=$encoded&sp=EgIQAg%253D%253D"
        }

        fun detectUrlType(input: String?): com.daremediadownloader.android.model.UrlContentType {
            val url = input?.trim().orEmpty()
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
                return com.daremediadownloader.android.model.UrlContentType.INVALID
            }
            val lower = url.lowercase()
            val isYt = "youtube.com" in lower || "youtu.be" in lower || "music.youtube.com" in lower
            if (!isYt) return com.daremediadownloader.android.model.UrlContentType.GENERIC_MEDIA
            return when {
                "/shorts/" in lower -> com.daremediadownloader.android.model.UrlContentType.YOUTUBE_SHORT
                "/clip/" in lower -> com.daremediadownloader.android.model.UrlContentType.YOUTUBE_CLIP
                "/playlist" in lower || ("list=" in lower && "/watch" !in lower) -> com.daremediadownloader.android.model.UrlContentType.YOUTUBE_PLAYLIST
                "/@" in lower || "/channel/" in lower || "/c/" in lower || "/user/" in lower -> com.daremediadownloader.android.model.UrlContentType.YOUTUBE_CHANNEL
                else -> com.daremediadownloader.android.model.UrlContentType.YOUTUBE_VIDEO
            }
        }
    }
}
