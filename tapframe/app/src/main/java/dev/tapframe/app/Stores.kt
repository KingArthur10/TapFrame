package dev.tapframe.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.tapframe.render.ContentType
import dev.tapframe.render.Dither
import dev.tapframe.render.PhotoPipeline
import dev.tapframe.render.Settings
import dev.tapframe.render.ToneMap
import java.io.File
import org.json.JSONObject

/** The user's preferred settings per photo style, saved when an exam finishes. */
class Profiles(context: Context) {
    private val prefs = context.getSharedPreferences("profiles", Context.MODE_PRIVATE)

    fun get(type: ContentType): Settings = load(type.name, type.defaults)

    fun put(type: ContentType, s: Settings) = save(type.name, s)

    /** Where manual editing starts: the user's saved choice, or [MANUAL_DEFAULT]. */
    fun manual(): Settings = load(MANUAL, MANUAL_DEFAULT)

    fun putManual(s: Settings) = save(MANUAL, s)

    /** Saved settings under [key]; [fallback] if none (its effect is kept, it isn't stored). */
    private fun load(key: String, fallback: Settings): Settings {
        val saved = prefs.getString(key, null) ?: return fallback
        return runCatching {
            val f = saved.split(",")
            Settings(
                Dither.Method.valueOf(f[1]), ToneMap.valueOf(f[0]), f[2].toFloat(), f[3].toFloat(), f[4].toFloat(), f[5].toFloat(), f[6].toBoolean(),
                effect = fallback.effect,
                keepHue = f.getOrNull(7)?.toBoolean() ?: fallback.keepHue,
                highlights = f.getOrNull(8)?.toFloat() ?: 0f,
                shadows = f.getOrNull(9)?.toFloat() ?: 0f,
                hue = f.getOrNull(10)?.toFloat() ?: 0f,
                // f[11] held the removed AI style; kept as a placeholder so older saves still load.
                blueDepth = f.getOrNull(12)?.toFloat() ?: fallback.blueDepth,
                redDepth = f.getOrNull(13)?.toFloat() ?: fallback.redDepth,
                yellowDepth = f.getOrNull(14)?.toFloat() ?: fallback.yellowDepth,
                greenDepth = f.getOrNull(15)?.toFloat() ?: fallback.greenDepth,
            )
        }.getOrDefault(fallback)
    }

    private fun save(key: String, s: Settings) {
        prefs.edit().putString(key, "${s.tone.name},${s.method.name},${s.brightness},${s.contrast},${s.saturation},${s.detail},${s.nearest},${s.keepHue},${s.highlights},${s.shadows},${s.hue},-,${s.blueDepth},${s.redDepth},${s.yellowDepth},${s.greenDepth}").apply()
    }

    fun reset() = prefs.edit().clear().apply()

    companion object {
        private const val MANUAL = "MANUAL"

        /** Manual editing's starting point until the user saves their own. */
        val MANUAL_DEFAULT = Settings(Dither.Method.ATKINSON, ToneMap.VIVID, blueDepth = 0.5f)
    }
}

/** A previously sent image: the exact pixel codes plus a preview, so it can be resent instantly. */
class HistoryItem(val id: String, val time: Long, val description: String, val dir: File) {
    val preview: Bitmap? get() = BitmapFactory.decodeFile(File(dir, "preview.png").path)
    val packed: ByteArray get() = File(dir, "image.bin").readBytes()
}

/** Sent images in app-private storage (files/history), newest first, capped at [MAX]. */
class History(context: Context) {
    private val root = File(context.filesDir, "history").apply { mkdirs() }

    fun list(): List<HistoryItem> = root.listFiles().orEmpty().mapNotNull { dir ->
        runCatching {
            val meta = JSONObject(File(dir, "meta.json").readText())
            HistoryItem(dir.name, meta.getLong("time"), meta.getString("description"), dir)
        }.getOrNull()
    }.sortedByDescending { it.time }

    /** Stores [packed] (Frame.IMAGE_BYTES) with its simulated preview [codes]. Returns the item. */
    fun add(packed: ByteArray, codes: ByteArray, description: String): HistoryItem {
        val time = System.currentTimeMillis()
        val dir = File(root, time.toString()).apply { mkdirs() }
        File(dir, "image.bin").writeBytes(packed)
        val preview = Bitmap.createBitmap(
            PhotoPipeline.simulatedPortrait(codes), PhotoPipeline.PORTRAIT_W, PhotoPipeline.PORTRAIT_H, Bitmap.Config.ARGB_8888,
        )
        File(dir, "preview.png").outputStream().use { preview.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "meta.json").writeText(JSONObject().put("time", time).put("description", description).toString())
        list().drop(MAX).forEach { delete(it) }
        return HistoryItem(dir.name, time, description, dir)
    }

    fun delete(item: HistoryItem) {
        item.dir.deleteRecursively()
    }

    private companion object {
        const val MAX = 50
    }
}
