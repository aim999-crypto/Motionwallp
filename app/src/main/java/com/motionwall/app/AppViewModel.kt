package com.motionwall.app

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.motionwall.app.ai.DepthPipeline
import com.motionwall.app.ai.ModelManager
import com.motionwall.app.data.MotionSettings
import com.motionwall.app.data.SettingsRepository
import com.motionwall.app.data.WallpaperEntry
import com.motionwall.app.data.WallpaperStore
import com.motionwall.app.util.BitmapUtils
import com.motionwall.app.util.CropRect
import com.motionwall.app.util.SampleScene
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Proc(
    val progress: Float = 0f,
    val label: String = "",
    val error: String? = null,
    val entryId: String? = null
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    val settingsRepo = SettingsRepository(ctx)
    val store = WallpaperStore(ctx)
    val models = ModelManager(ctx)
    private val pipeline = DepthPipeline(ctx, models)

    val settings = MutableStateFlow(settingsRepo.load())
    val wallpapers = MutableStateFlow<List<WallpaperEntry>>(store.list())
    val trash = MutableStateFlow<List<WallpaperEntry>>(store.listTrash())
    val activeId = MutableStateFlow(settingsRepo.activeId)
    val draft = MutableStateFlow<Bitmap?>(null)
    val proc = MutableStateFlow(Proc())
    val message = MutableStateFlow<String?>(null)
    private var genJob: Job? = null

    fun updateSettings(f: (MotionSettings) -> MotionSettings) {
        val n = f(settings.value)
        settings.value = n
        settingsRepo.save(n)
    }

    fun clearMessage() { message.value = null }

    fun refresh() {
        wallpapers.value = store.list()
        trash.value = store.listTrash()
    }

    fun pickImage(uri: Uri) {
        viewModelScope.launch {
            try {
                draft.value = withContext(Dispatchers.IO) { BitmapUtils.decodeUri(ctx, uri, 2048) }
            } catch (t: Throwable) {
                message.value = "Could not open that image: ${t.message ?: t.javaClass.simpleName}"
            }
        }
    }

    fun useSample() {
        viewModelScope.launch {
            draft.value = withContext(Dispatchers.Default) { SampleScene.create() }
        }
    }

    fun clearDraft() { draft.value = null }

    fun generate(rect: CropRect) {
        val src = draft.value ?: return
        genJob?.cancel()
        proc.value = Proc(0f, "Preparing photo")
        genJob = viewModelScope.launch {
            try {
                val photo = withContext(Dispatchers.Default) {
                    val c = Bitmap.createBitmap(src, rect.x, rect.y, rect.w, rect.h)
                    BitmapUtils.limit(c, 1600)
                }
                val depth = pipeline.run(photo, settings.value) { p, l -> proc.value = Proc(p, l) }
                val name = "Wallpaper " + SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())
                val entry = withContext(Dispatchers.IO) { store.save(name, photo, depth) }
                depth.recycle()
                refresh()
                proc.value = Proc(1f, "Done", null, entry.id)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                proc.value = Proc(0f, "", describe(t), null)
            }
        }
    }

    fun cancelGenerate() {
        genJob?.cancel()
        proc.value = Proc()
    }

    fun resetProc() { proc.value = Proc() }

    private fun describe(t: Throwable): String = when (t) {
        is OutOfMemoryError -> "Not enough memory to process this photo. Close other apps or pick a smaller image."
        is SecurityException -> "Security check failed: ${t.message}"
        else -> t.message ?: t.javaClass.simpleName
    }

    fun setActive(id: String) {
        settingsRepo.activeId = id
        activeId.value = id
    }

    fun delete(id: String) {
        store.moveToTrash(id)
        if (activeId.value == id) setActive("")
        refresh()
    }

    fun restore(id: String) { store.restore(id); refresh() }
    fun deleteForever(id: String) { store.deleteForever(id); refresh() }
}
