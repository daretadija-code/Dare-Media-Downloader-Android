// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.service

import android.content.Context
import com.daremediadownloader.android.model.MediaDownloadKind
import java.io.File

/**
 * Handles FFmpeg format mapping and post-conversion arguments for all 10 audio
 * and 10 video formats — matching Windows Dare Media Downloader 4.2.
 */
object FfmpegConversionHelper {

    fun requiresFfmpegPostConversion(kind: MediaDownloadKind, format: String): Boolean {
        val fmt = format.trim().lowercase()
        return if (kind == MediaDownloadKind.AUDIO) {
            fmt in setOf("wma", "aiff", "ac3", "ogg")
        } else {
            fmt in setOf("avi", "wmv", "flv", "mpg", "ts", "3gp")
        }
    }

    fun mapToYtDlpAudioFormat(format: String): String {
        return when (val fmt = format.trim().lowercase()) {
            "ogg" -> "vorbis"
            "mp3", "m4a", "opus", "aac", "flac", "wav" -> fmt
            else -> "wav" // Intermediate lossless audio for FFmpeg post-conversion (wma, aiff, ac3)
        }
    }

    fun normalizeBitrate(quality: String?, fallback: String = "192k"): String {
        if (quality.isNullOrBlank() || quality.trim() == "0") return fallback
        val q = quality.trim().lowercase()
        if (q.endsWith("k")) return q
        return if (q.toIntOrNull() != null) "${q}k" else fallback
    }

    fun buildAudioConversionArgs(
        inputPath: String,
        outputPath: String,
        format: String,
        quality: String? = null
    ): List<String> {
        val fmt = format.trim().lowercase()
        val bitrate = normalizeBitrate(quality, "192k")
        val args = mutableListOf("-y", "-hide_banner", "-loglevel", "error", "-i", inputPath, "-vn")
        when (fmt) {
            "mp3" -> args.addAll(listOf("-c:a", "libmp3lame", "-b:a", bitrate))
            "m4a" -> args.addAll(listOf("-c:a", "aac", "-b:a", bitrate))
            "opus" -> args.addAll(listOf("-c:a", "libopus", "-b:a", "160k"))
            "aac" -> args.addAll(listOf("-c:a", "aac", "-b:a", bitrate, "-f", "adts"))
            "flac" -> args.addAll(listOf("-c:a", "flac"))
            "wav" -> args.addAll(listOf("-c:a", "pcm_s16le"))
            "ogg" -> args.addAll(listOf("-c:a", "libvorbis", "-q:a", "5"))
            "wma" -> args.addAll(listOf("-c:a", "wmav2", "-b:a", bitrate))
            "aiff" -> args.addAll(listOf("-c:a", "pcm_s16be"))
            "ac3" -> args.addAll(listOf("-c:a", "ac3", "-b:a", bitrate))
            else -> throw UnsupportedOperationException("Unsupported audio format: $format")
        }
        args.add(outputPath)
        return args
    }

    fun buildVideoConversionArgs(
        inputPath: String,
        outputPath: String,
        format: String
    ): List<String> {
        val fmt = format.trim().lowercase()
        val args = mutableListOf("-y", "-hide_banner", "-loglevel", "error", "-i", inputPath)
        when (fmt) {
            "mp4" -> args.addAll(listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "23", "-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart"))
            "mkv" -> args.addAll(listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "23", "-c:a", "aac", "-b:a", "192k"))
            "webm" -> args.addAll(listOf("-c:v", "libvpx", "-b:v", "1500k", "-c:a", "libvorbis", "-q:a", "4"))
            "mov" -> args.addAll(listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "23", "-c:a", "aac", "-b:a", "192k"))
            "avi" -> args.addAll(listOf("-c:v", "mpeg4", "-q:v", "4", "-c:a", "libmp3lame", "-b:a", "192k"))
            "wmv" -> args.addAll(listOf("-c:v", "wmv2", "-b:v", "2500k", "-c:a", "wmav2", "-b:a", "192k"))
            "flv" -> args.addAll(listOf("-c:v", "flv1", "-b:v", "2000k", "-c:a", "libmp3lame", "-ar", "44100", "-b:a", "128k"))
            "mpg" -> args.addAll(listOf("-c:v", "mpeg2video", "-b:v", "3000k", "-c:a", "mp2", "-b:a", "192k"))
            "ts" -> args.addAll(listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "23", "-c:a", "aac", "-b:a", "192k", "-f", "mpegts"))
            "3gp" -> args.addAll(listOf("-c:v", "mpeg4", "-s", "352x288", "-b:v", "400k", "-c:a", "aac", "-ar", "44100", "-ac", "1", "-b:a", "64k"))
            else -> throw UnsupportedOperationException("Unsupported video format: $format")
        }
        args.add(outputPath)
        return args
    }

    fun findFfmpegBinary(context: Context): File? {
        val candidates = listOf(
            File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/bin/ffmpeg"),
            File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        )
        return candidates.firstOrNull { it.exists() && it.canExecute() }
    }

    fun convertMedia(
        context: Context,
        inputFile: File,
        kind: MediaDownloadKind,
        targetFormat: String,
        quality: String? = null
    ): Result<File> {
        val ffmpeg = findFfmpegBinary(context)
            ?: return Result.failure(IllegalStateException("FFmpeg binary not available on device."))
        if (!inputFile.exists()) {
            return Result.failure(IllegalStateException("Input file not found: ${inputFile.absolutePath}"))
        }

        val fmt = targetFormat.trim().lowercase()
        val baseName = inputFile.nameWithoutExtension
        var outputFile = File(inputFile.parentFile, "$baseName.$fmt")
        if (outputFile.absolutePath.equals(inputFile.absolutePath, ignoreCase = true)) {
            outputFile = File(inputFile.parentFile, "${baseName}_converted.$fmt")
        }

        val args = if (kind == MediaDownloadKind.AUDIO) {
            buildAudioConversionArgs(inputFile.absolutePath, outputFile.absolutePath, fmt, quality)
        } else {
            buildVideoConversionArgs(inputFile.absolutePath, outputFile.absolutePath, fmt)
        }

        val cmd = mutableListOf(ffmpeg.absolutePath).apply { addAll(args) }
        val pb = ProcessBuilder(cmd)
        val libDir = File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")
        if (libDir.exists()) {
            val existing = pb.environment()["LD_LIBRARY_PATH"].orEmpty()
            pb.environment()["LD_LIBRARY_PATH"] =
                if (existing.isBlank()) libDir.absolutePath else "${libDir.absolutePath}:$existing"
        }
        pb.redirectErrorStream(true)

        val process = pb.start()
        val outputText = process.inputStream.bufferedReader().use { it.readText() }
        val exitCode = process.waitFor()

        return if (exitCode == 0 && outputFile.exists() && outputFile.length() > 0) {
            if (!inputFile.absolutePath.equals(outputFile.absolutePath, ignoreCase = true)) {
                runCatching { inputFile.delete() }
            }
            Result.success(outputFile)
        } else {
            runCatching { outputFile.delete() }
            Result.failure(RuntimeException(outputText.takeLast(300).ifBlank { "FFmpeg exit code $exitCode" }))
        }
    }
}
