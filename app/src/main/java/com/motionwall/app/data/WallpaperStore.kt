package com.motionwall.app.data

import android.content.Context
import android.graphics.Bitmap
import com.motionwall.app.util.BitmapUtils
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class WallpaperEntry(val id: String, val name: String, val createdAt: Long)

class WallpaperStore(context: Context) {
    private val root = File(context.applicationContext.filesDir, "wallpapers").apply { mkdirs() }
    private val trashRoot = File(context.applicationContext.filesDir, "wallpapers_trash").apply { mkdirs() }

    fun photoFile(id: String) = File(root, "$id/photo.jpg")
    fun depthFile(id: String) = File(root, "$id/depth.png")

    fun list(): List<WallpaperEntry> = readAll(root)
    fun listTrash(): List<WallpaperEntry> = readAll(trashRoot)

    private fun readAll(dir: File): List<WallpaperEntry> =
        (dir.listFiles() ?: emptyArray()).mapNotNull { d ->
            try {
                val j = JSONObject(File(d, "meta.json").readText())
                WallpaperEntry(d.name, j.getString("name"), j.getLong("createdAt"))
            } catch (e: Exception) { null }
        }.sortedByDescending { it.createdAt }

    fun save(name: String, photo: Bitmap, depth: Bitmap): WallpaperEntry {
        val id = UUID.randomUUID().toString()
        val dir = File(root, id).apply { mkdirs() }
        try {
            BitmapUtils.saveJpeg(photo, File(dir, "photo.jpg"), 92)
            BitmapUtils.savePng(depth, File(dir, "depth.png"))
            val now = System.currentTimeMillis()
            File(dir, "meta.json").writeText(JSONObject().put("name", name).put("createdAt", now).toString())
            return WallpaperEntry(id, name, now)
        } catch (t: Throwable) {
            dir.deleteRecursively()
            throw t
        }
    }

    fun moveToTrash(id: String) { File(root, id).renameTo(File(trashRoot, id)) }
    fun restore(id: String) { File(trashRoot, id).renameTo(File(root, id)) }
    fun deleteForever(id: String) { File(trashRoot, id).deleteRecursively() }
}
