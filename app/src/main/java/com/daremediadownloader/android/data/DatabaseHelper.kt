// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.daremediadownloader.android.model.FavoriteItem
import com.daremediadownloader.android.model.HistoryItem
import com.daremediadownloader.android.model.MediaDownloadKind

class DatabaseHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS favorites (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                author TEXT NOT NULL DEFAULT '',
                duration_display TEXT NOT NULL DEFAULT '-',
                source TEXT NOT NULL DEFAULT 'YouTube',
                url TEXT NOT NULL UNIQUE,
                thumbnail_url TEXT NOT NULL DEFAULT '',
                is_playlist INTEGER NOT NULL DEFAULT 0,
                added_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                url TEXT NOT NULL,
                kind TEXT NOT NULL,
                format TEXT NOT NULL,
                quality TEXT NOT NULL,
                file_path TEXT NOT NULL DEFAULT '',
                file_size TEXT NOT NULL DEFAULT '-',
                downloaded_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS kv_cache (
                k TEXT PRIMARY KEY,
                v TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE favorites ADD COLUMN is_channel INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE favorites ADD COLUMN category TEXT NOT NULL DEFAULT 'video'") }
            runCatching { db.execSQL("ALTER TABLE favorites ADD COLUMN list_name TEXT NOT NULL DEFAULT 'General'") }
        }
    }

    fun exportBackupJson(): String {
        val root = org.json.JSONObject()
        root.put("schemaVersion", 1)
        val favArr = org.json.JSONArray()
        getFavorites().forEach { f ->
            favArr.put(org.json.JSONObject().apply {
                put("title", f.title)
                put("author", f.author)
                put("durationDisplay", f.durationDisplay)
                put("source", f.source)
                put("url", f.url)
                put("thumbnailUrl", f.thumbnailUrl)
                put("isPlaylist", f.isPlaylist)
                put("isChannel", f.isChannel)
                put("category", f.category)
                put("listName", f.listName)
            })
        }
        root.put("favorites", favArr)
        return root.toString(2)
    }

    fun importBackupJson(json: String): Int {
        val root = org.json.JSONObject(json)
        val arr = root.optJSONArray("favorites") ?: return 0
        var count = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url", "")
            if (url.isBlank()) continue
            upsertFavorite(
                FavoriteItem(
                    title = o.optString("title", url),
                    author = o.optString("author", ""),
                    durationDisplay = o.optString("durationDisplay", "-"),
                    source = o.optString("source", "YouTube"),
                    url = url,
                    thumbnailUrl = o.optString("thumbnailUrl", ""),
                    isPlaylist = o.optBoolean("isPlaylist", false),
                    isChannel = o.optBoolean("isChannel", false),
                    category = o.optString("category", "video"),
                    listName = o.optString("listName", "General")
                )
            )
            count++
        }
        return count
    }

    // --- Favorites ---

    fun getFavorites(filter: String = ""): List<FavoriteItem> {
        val list = mutableListOf<FavoriteItem>()
        val db = readableDatabase
        val q = filter.trim()
        val cursor = if (q.isEmpty()) {
            db.query("favorites", null, null, null, null, null, "added_at_ms DESC")
        } else {
            val like = "%$q%"
            db.query(
                "favorites",
                null,
                "title LIKE ? OR author LIKE ? OR source LIKE ?",
                arrayOf(like, like, like),
                null,
                null,
                "added_at_ms DESC"
            )
        }
        cursor.use { c ->
            while (c.moveToNext()) {
                list += FavoriteItem(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    title = c.getString(c.getColumnIndexOrThrow("title")),
                    author = c.getString(c.getColumnIndexOrThrow("author")),
                    durationDisplay = c.getString(c.getColumnIndexOrThrow("duration_display")),
                    source = c.getString(c.getColumnIndexOrThrow("source")),
                    url = c.getString(c.getColumnIndexOrThrow("url")),
                    thumbnailUrl = c.getString(c.getColumnIndexOrThrow("thumbnail_url")),
                    isPlaylist = c.getInt(c.getColumnIndexOrThrow("is_playlist")) == 1,
                    addedAtMs = c.getLong(c.getColumnIndexOrThrow("added_at_ms"))
                )
            }
        }
        return list
    }

    fun isFavorite(url: String): Boolean {
        val db = readableDatabase
        db.rawQuery("SELECT 1 FROM favorites WHERE url = ? LIMIT 1", arrayOf(url)).use { c ->
            return c.moveToFirst()
        }
    }

    fun upsertFavorite(item: FavoriteItem) {
        val cv = ContentValues().apply {
            put("title", item.title)
            put("author", item.author)
            put("duration_display", item.durationDisplay)
            put("source", item.source)
            put("url", item.url)
            put("thumbnail_url", item.thumbnailUrl)
            put("is_playlist", if (item.isPlaylist) 1 else 0)
            put("added_at_ms", item.addedAtMs)
        }
        writableDatabase.insertWithOnConflict("favorites", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteFavoriteByUrl(url: String) {
        writableDatabase.delete("favorites", "url = ?", arrayOf(url))
    }

    fun clearFavorites() {
        writableDatabase.delete("favorites", null, null)
    }

    // --- History ---

    fun getHistory(filter: String = ""): List<HistoryItem> {
        val list = mutableListOf<HistoryItem>()
        val db = readableDatabase
        val q = filter.trim()
        val cursor = if (q.isEmpty()) {
            db.query("history", null, null, null, null, null, "downloaded_at_ms DESC", "500")
        } else {
            val like = "%$q%"
            db.query(
                "history",
                null,
                "title LIKE ? OR format LIKE ? OR url LIKE ?",
                arrayOf(like, like, like),
                null,
                null,
                "downloaded_at_ms DESC",
                "500"
            )
        }
        cursor.use { c ->
            while (c.moveToNext()) {
                val kindStr = c.getString(c.getColumnIndexOrThrow("kind"))
                list += HistoryItem(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    title = c.getString(c.getColumnIndexOrThrow("title")),
                    url = c.getString(c.getColumnIndexOrThrow("url")),
                    kind = if (kindStr.equals("AUDIO", ignoreCase = true)) MediaDownloadKind.AUDIO else MediaDownloadKind.VIDEO,
                    format = c.getString(c.getColumnIndexOrThrow("format")),
                    quality = c.getString(c.getColumnIndexOrThrow("quality")),
                    filePath = c.getString(c.getColumnIndexOrThrow("file_path")),
                    fileSize = c.getString(c.getColumnIndexOrThrow("file_size")),
                    downloadedAtMs = c.getLong(c.getColumnIndexOrThrow("downloaded_at_ms"))
                )
            }
        }
        return list
    }

    fun addHistory(item: HistoryItem) {
        val cv = ContentValues().apply {
            put("title", item.title)
            put("url", item.url)
            put("kind", item.kind.name)
            put("format", item.format)
            put("quality", item.quality)
            put("file_path", item.filePath)
            put("file_size", item.fileSize)
            put("downloaded_at_ms", item.downloadedAtMs)
        }
        writableDatabase.insert("history", null, cv)
    }

    fun deleteHistoryItem(id: Long) {
        writableDatabase.delete("history", "id = ?", arrayOf(id.toString()))
    }

    fun clearHistory() {
        writableDatabase.delete("history", null, null)
    }

    // --- KV Cache ---

    fun saveCache(key: String, value: String) {
        val cv = ContentValues().apply {
            put("k", key)
            put("v", value)
        }
        writableDatabase.insertWithOnConflict("kv_cache", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun loadCache(key: String): String? {
        readableDatabase.query("kv_cache", arrayOf("v"), "k = ?", arrayOf(key), null, null, null).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    companion object {
        private const val DB_NAME = "dare_media_downloader.db"
        private const val DB_VERSION = 2
        const val KEY_STATS_CACHE = "github_stats_json"
        const val KEY_CHANGELOG_CACHE = "github_changelog_json"
    }
}
