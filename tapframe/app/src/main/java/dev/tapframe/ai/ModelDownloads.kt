package dev.tapframe.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Fetches catalog files with Android's DownloadManager: it runs outside the app, resumes after
 * connection drops and shows progress in the notification shade. Only catalog URLs are requested,
 * only when the user taps Download. Finished files land in app-specific storage and are then
 * imported through [ModelStore.import], which checks the SHA-256 (and converts DCT-Net), and are
 * deleted afterwards. Pending download ids are kept in preferences so a restart picks them up.
 */
class ModelDownloads(private val context: Context, private val store: ModelStore) {
    private val dm = context.getSystemService(DownloadManager::class.java)
    private val prefs = context.getSharedPreferences("downloads", Context.MODE_PRIVATE)

    sealed class Status {
        /** [fraction] is null while the size is unknown. */
        data class Running(val fraction: Float?, val waiting: Boolean) : Status()
        data object Done : Status()
        data class Failed(val reason: String) : Status()
    }

    /** File names with a download in progress. */
    fun pending(): Set<String> = prefs.all.keys

    fun isPending(file: Catalog.File) = prefs.contains(file.name)

    fun start(file: Catalog.File) {
        if (store.has(file) || isPending(file)) return
        val dest = File(dir(), file.name).apply { delete() }
        val request = DownloadManager.Request(Uri.parse(file.url))
            .setTitle("TapFrame: ${file.name}")
            .setDescription("AI style model")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationUri(Uri.fromFile(dest))
            .setAllowedOverMetered(true)
        prefs.edit().putLong(file.name, dm.enqueue(request)).apply()
    }

    fun cancel(file: Catalog.File) {
        val id = prefs.getLong(file.name, -1)
        if (id >= 0) dm.remove(id)
        prefs.edit().remove(file.name).apply()
        File(dir(), file.name).delete()
    }

    /**
     * Current status of every pending download. Finished ones are imported here (blocking: call
     * off the main thread) and forgotten; [onImported] reports each import result.
     */
    fun poll(onImported: (ModelStore.Imported) -> Unit): Map<String, Status> {
        val out = HashMap<String, Status>()
        for (name in pending()) {
            val id = prefs.getLong(name, -1)
            val status = dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                if (!c.moveToFirst()) return@use Status.Failed("download was removed")
                val state = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                when (state) {
                    DownloadManager.STATUS_SUCCESSFUL -> Status.Done
                    DownloadManager.STATUS_FAILED ->
                        Status.Failed("download failed (code ${c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))})")
                    else -> Status.Running(if (total > 0) done.toFloat() / total else null, state != DownloadManager.STATUS_RUNNING)
                }
            } ?: Status.Failed("download was removed")
            if (status is Status.Running) { out[name] = status; continue }
            prefs.edit().remove(name).apply()
            val local = File(dir(), name)
            if (status is Status.Done) {
                onImported(store.import(name, local.length(), { local.inputStream() }))
                out[name] = Status.Done
            } else {
                onImported(ModelStore.Imported.Failed(name, (status as Status.Failed).reason))
                out[name] = status
            }
            dm.remove(id) // also deletes the downloaded copy
            local.delete()
        }
        return out
    }

    private fun dir(): File = File(context.getExternalFilesDir(null), "model-downloads").apply { mkdirs() }
}
