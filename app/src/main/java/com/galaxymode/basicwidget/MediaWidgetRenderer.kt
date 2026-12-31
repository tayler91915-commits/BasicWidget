package com.galaxymode.basicwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class MediaWidgetConfig(
    val mediaType: String = "none", // "none", "photo", "video"
    val cornerRadiusDp: Float = 26f,
    val cropMode: String = "fill",  // "fill", "fit"
    val videoSpeed: Float = 1.0f,
    val isPlaying: Boolean = true,
    val removePhotoBg: Boolean = false,
    val frameCount: Int = 0,
    val videoDurationMs: Long = 0L,
    val mediaVersion: Long = 0L
)

data class VideoExtractResult(
    val frameCount: Int,
    val durationMs: Long,
    val error: String? = null
)

object MediaWidgetRenderer {

    const val DEFAULT_WIDGET_ID = AppWidgetManager.INVALID_APPWIDGET_ID
    const val TARGET_FPS = 30
    const val MAX_VIDEO_SEC = 15.0
    const val MAX_FRAMES = 450

    private const val PREFS_NAME = "basic_media_widget"

    private fun prefixFor(widgetId: Int): String = if (widgetId > 0) "w_${widgetId}_" else ""

    fun getPlacedWidgetIds(context: Context): List<Int> {
        return try {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(
                ComponentName(context, MediaWidgetProvider::class.java)
            ).sorted()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun hasCustomConfig(context: Context, widgetId: Int): Boolean {
        if (widgetId <= 0) return false
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return p.getBoolean("${prefixFor(widgetId)}configured", false)
    }

    private fun effectiveStorageId(context: Context, widgetId: Int): Int {
        return if (widgetId > 0 && hasCustomConfig(context, widgetId)) widgetId else DEFAULT_WIDGET_ID
    }

    private fun widgetDir(context: Context, widgetId: Int): File {
        return if (widgetId > 0) {
            File(context.filesDir, "media_w_$widgetId").apply { if (!exists()) mkdirs() }
        } else {
            context.filesDir
        }
    }

    fun getPhotoFile(context: Context, widgetId: Int = DEFAULT_WIDGET_ID): File {
        val sid = effectiveStorageId(context, widgetId)
        return if (sid > 0) {
            File(widgetDir(context, sid), "photo.png")
        } else {
            File(context.filesDir, "media_photo.png")
        }
    }

    private fun getWritePhotoFile(context: Context, widgetId: Int): File {
        return if (widgetId > 0) {
            File(widgetDir(context, widgetId), "photo.png")
        } else {
            File(context.filesDir, "media_photo.png")
        }
    }

    private fun getPhotoCutoutFile(context: Context, widgetId: Int): File {
        val sid = effectiveStorageId(context, widgetId)
        return if (sid > 0) {
            File(widgetDir(context, sid), "photo_cutout.png")
        } else {
            File(context.filesDir, "media_photo_cutout.png")
        }
    }

    private fun getWritePhotoCutoutFile(context: Context, widgetId: Int): File {
        return if (widgetId > 0) {
            File(widgetDir(context, widgetId), "photo_cutout.png")
        } else {
            File(context.filesDir, "media_photo_cutout.png")
        }
    }

    private fun getFramesDir(context: Context, widgetId: Int): File {
        val sid = effectiveStorageId(context, widgetId)
        return if (sid > 0) {
            File(widgetDir(context, sid), "frames")
        } else {
            File(context.filesDir, "media_frames")
        }
    }

    private fun getWriteFramesDir(context: Context, widgetId: Int): File {
        return if (widgetId > 0) {
            File(widgetDir(context, widgetId), "frames").apply { if (!exists()) mkdirs() }
        } else {
            File(context.filesDir, "media_frames").apply { if (!exists()) mkdirs() }
        }
    }

    private fun writeWithPrefix(
        editor: SharedPreferences.Editor,
        pref: String,
        cfg: MediaWidgetConfig
    ) {
        if (pref.isNotEmpty()) {
            editor.putBoolean("${pref}configured", true)
        }
        editor
            .putString("${pref}mediaType", cfg.mediaType)
            .putFloat("${pref}cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(0f, 90f))
            .putString("${pref}cropMode", cfg.cropMode)
            .putFloat("${pref}videoSpeed", cfg.videoSpeed.coerceIn(0.25f, 4.0f))
            .putBoolean("${pref}isPlaying", cfg.isPlaying)
            .putBoolean("${pref}removePhotoBg", cfg.removePhotoBg)
            .putInt("${pref}frameCount", cfg.frameCount.coerceAtLeast(0))
            .putLong("${pref}videoDurationMs", cfg.videoDurationMs.coerceAtLeast(0L))
            .putLong("${pref}mediaVersion", cfg.mediaVersion)
    }

    private fun readWithPrefix(
        p: SharedPreferences,
        pref: String
    ): MediaWidgetConfig {
        return MediaWidgetConfig(
            mediaType = p.getString("${pref}mediaType", "none") ?: "none",
            cornerRadiusDp = p.getFloat("${pref}cornerRadiusDp", 26f).coerceIn(0f, 90f),
            cropMode = p.getString("${pref}cropMode", "fill") ?: "fill",
            videoSpeed = p.getFloat("${pref}videoSpeed", 1.0f).coerceIn(0.25f, 4.0f),
            isPlaying = p.getBoolean("${pref}isPlaying", true),
            removePhotoBg = p.getBoolean("${pref}removePhotoBg", false),
            frameCount = p.getInt("${pref}frameCount", 0).coerceAtLeast(0),
            videoDurationMs = p.getLong("${pref}videoDurationMs", 0L).coerceAtLeast(0L),
            mediaVersion = p.getLong("${pref}mediaVersion", 0L)
        )
    }

    fun saveConfig(
        context: Context,
        cfg: MediaWidgetConfig,
        widgetId: Int = DEFAULT_WIDGET_ID
    ) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        writeWithPrefix(editor, prefixFor(widgetId), cfg)
        editor.apply()
    }

    fun loadConfig(
        context: Context,
        widgetId: Int = DEFAULT_WIDGET_ID
    ): MediaWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (widgetId > 0) {
            val pref = prefixFor(widgetId)
            if (p.getBoolean("${pref}configured", false)) {
                return readWithPrefix(p, pref)
            }
        }
        return readWithPrefix(p, "")
    }

    fun deleteConfigAndMedia(context: Context, widgetId: Int) {
        if (widgetId <= 0) return
        try {
            val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val pref = prefixFor(widgetId)
            val editor = p.edit()
            for (key in p.all.keys) {
                if (key.startsWith(pref)) editor.remove(key)
            }
            editor.apply()
        } catch (_: Throwable) {
        }
        try {
            File(context.filesDir, "media_w_$widgetId").deleteRecursively()
        } catch (_: Throwable) {
        }
    }

    fun clearAllMedia(context: Context, widgetId: Int = DEFAULT_WIDGET_ID) {
        try {
            if (widgetId > 0) {
                File(context.filesDir, "media_w_$widgetId").deleteRecursively()
            } else {
                File(context.filesDir, "media_photo.png").delete()
                File(context.filesDir, "media_photo_cutout.png").delete()
                File(context.filesDir, "media_frames").deleteRecursively()
            }
        } catch (_: Throwable) {
        }
    }

    fun hasPhotoCutout(context: Context, widgetId: Int = DEFAULT_WIDGET_ID): Boolean {
        val f = getPhotoCutoutFile(context, widgetId)
        return f.exists() && f.length() > 0L
    }

    fun loadPhotoBitmap(context: Context, widgetId: Int = DEFAULT_WIDGET_ID): Bitmap? {
        return try {
            val f = getPhotoFile(context, widgetId)
            if (f.exists() && f.length() > 0L) BitmapFactory.decodeFile(f.absolutePath) else null
        } catch (_: Throwable) {
            null
        }
    }

    fun loadPhotoCutoutBitmap(context: Context, widgetId: Int = DEFAULT_WIDGET_ID): Bitmap? {
        return try {
            val f = getPhotoCutoutFile(context, widgetId)
            if (f.exists() && f.length() > 0L) BitmapFactory.decodeFile(f.absolutePath) else null
        } catch (_: Throwable) {
            null
        }
    }

    fun savePhotoCutout(
        context: Context,
        bitmap: Bitmap,
        widgetId: Int = DEFAULT_WIDGET_ID
    ): Boolean {
        return try {
            val file = getWritePhotoCutoutFile(context, widgetId)
            file.parentFile?.mkdirs()
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun savePhotoFromUri(
        context: Context,
        uri: Uri,
        widgetId: Int = DEFAULT_WIDGET_ID
    ): Boolean {
        return try {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return false

            val longest = max(raw.width, raw.height)
            val scaled = if (longest > 1080) {
                val ratio = 1080f / longest.toFloat()
                Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * ratio).roundToInt().coerceAtLeast(1),
                    (raw.height * ratio).roundToInt().coerceAtLeast(1),
                    true
                )
            } else {
                raw
            }

            // Очищаем старый вырез и кадры этого экземпляра
            getWritePhotoCutoutFile(context, widgetId).delete()
            if (widgetId > 0) {
                File(widgetDir(context, widgetId), "frames").deleteRecursively()
            } else {
                File(context.filesDir, "media_frames").deleteRecursively()
            }

            val dest = getWritePhotoFile(context, widgetId)
            dest.parentFile?.mkdirs()
            FileOutputStream(dest).use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            if (scaled !== raw) scaled.recycle()
            raw.recycle()
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun trimTransparentBounds(src: Bitmap): Bitmap? {
        return try {
            val w = src.width
            val h = src.height
            if (w <= 0 || h <= 0) return null
            val pixels = IntArray(w * h)
            src.getPixels(pixels, 0, w, 0, 0, w, h)

            var minX = w
            var minY = h
            var maxX = -1
            var maxY = -1

            for (y in 0 until h) {
                val rowOffset = y * w
                for (x in 0 until w) {
                    val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
                    if (alpha > 18) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }

            if (maxX < minX || maxY < minY) return null
            val pad = 4
            val left = (minX - pad).coerceAtLeast(0)
            val top = (minY - pad).coerceAtLeast(0)
            val right = (maxX + pad).coerceAtMost(w - 1)
            val bottom = (maxY + pad).coerceAtMost(h - 1)
            Bitmap.createBitmap(src, left, top, right - left + 1, bottom - top + 1)
        } catch (_: Throwable) {
            src
        }
    }

    fun hasFrames(
        context: Context,
        frameCount: Int,
        widgetId: Int = DEFAULT_WIDGET_ID
    ): Boolean {
        if (frameCount <= 0) return false
        val dir = getFramesDir(context, widgetId)
        val first = File(dir, "frame_0000.jpg")
        return first.exists() && first.length() > 0L
    }

    fun loadFrameBitmap(
        context: Context,
        index: Int,
        widgetId: Int = DEFAULT_WIDGET_ID
    ): Bitmap? {
        return try {
            val dir = getFramesDir(context, widgetId)
            val file = File(dir, String.format("frame_%04d.jpg", index))
            if (file.exists() && file.length() > 0L) {
                BitmapFactory.decodeFile(file.absolutePath)
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun extractVideoFrames(
        context: Context,
        uri: Uri,
        widgetId: Int = DEFAULT_WIDGET_ID,
        onProgress: (Float, Int, Int) -> Unit = { _, _, _ -> }
    ): VideoExtractResult {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val rawDurationMs = durationStr?.toLongOrNull() ?: 0L
            if (rawDurationMs <= 0L) {
                return VideoExtractResult(0, 0L, "Не удалось прочитать длительность видео")
            }

            val cappedMs = min(rawDurationMs.toDouble(), MAX_VIDEO_SEC * 1000.0).toLong()
            val totalFrames = ((cappedMs / 1000.0) * TARGET_FPS).roundToInt().coerceIn(1, MAX_FRAMES)

            // Очищаем старые медиа этого экземпляра
            getWritePhotoFile(context, widgetId).delete()
            getWritePhotoCutoutFile(context, widgetId).delete()
            val framesDir = getWriteFramesDir(context, widgetId)
            framesDir.listFiles()?.forEach { it.delete() }

            var saved = 0
            for (i in 0 until totalFrames) {
                val timeUs = ((i.toDouble() / TARGET_FPS.toDouble()) * 1_000_000.0).toLong()
                val rawFrame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (rawFrame != null) {
                    val longest = max(rawFrame.width, rawFrame.height)
                    val scaled = if (longest > 420) {
                        val ratio = 420f / longest.toFloat()
                        Bitmap.createScaledBitmap(
                            rawFrame,
                            (rawFrame.width * ratio).roundToInt().coerceAtLeast(1),
                            (rawFrame.height * ratio).roundToInt().coerceAtLeast(1),
                            true
                        )
                    } else {
                        rawFrame
                    }
                    val outFile = File(framesDir, String.format("frame_%04d.jpg", saved))
                    FileOutputStream(outFile).use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    if (scaled !== rawFrame) scaled.recycle()
                    rawFrame.recycle()
                    saved++
                }
                onProgress((i + 1).toFloat() / totalFrames.toFloat(), saved, totalFrames)
            }

            if (saved == 0) {
                VideoExtractResult(0, 0L, "Не удалось извлечь кадры видео")
            } else {
                VideoExtractResult(saved, cappedMs, null)
            }
        } catch (e: Throwable) {
            VideoExtractResult(0, 0L, e.localizedMessage ?: "Ошибка обработки видео")
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    }

    fun renderRoundedBitmap(
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        cornerRadiusPx: Float,
        cropMode: String,
        transparentBg: Boolean = false
    ): Bitmap {
        val w = targetW.coerceAtLeast(64)
        val h = targetH.coerceAtLeast(64)
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val srcW = source.width.toFloat().coerceAtLeast(1f)
        val srcH = source.height.toFloat().coerceAtLeast(1f)
        val dstRect = RectF(0f, 0f, w.toFloat(), h.toFloat())

        if (!transparentBg && cornerRadiusPx > 0.5f) {
            val maxR = min(w, h) * 0.48f
            val r = cornerRadiusPx.coerceIn(0f, maxR)
            val clipPath = Path().apply { addRoundRect(dstRect, r, r, Path.Direction.CW) }
            canvas.clipPath(clipPath)
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (cropMode == "fit" || transparentBg) {
            val scale = min(w / srcW, h / srcH)
            val drawW = srcW * scale
            val drawH = srcH * scale
            val left = (w - drawW) / 2f
            val top = (h - drawH) / 2f
            canvas.drawBitmap(source, null, RectF(left, top, left + drawW, top + drawH), paint)
        } else {
            val scale = max(w / srcW, h / srcH)
            val drawW = srcW * scale
            val drawH = srcH * scale
            val left = (w - drawW) / 2f
            val top = (h - drawH) / 2f
            canvas.drawBitmap(source, null, RectF(left, top, left + drawW, top + drawH), paint)
        }

        return output
    }

    fun renderPlaceholder(
        context: Context,
        width: Int,
        height: Int,
        cornerRadiusPx: Float
    ): Bitmap {
        val w = width.coerceAtLeast(120)
        val h = height.coerceAtLeast(120)
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val rect = RectF(4f, 4f, w - 4f, h - 4f)
        val r = cornerRadiusPx.coerceIn(8f, min(rect.width(), rect.height()) * 0.45f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                Color.argb(190, 22, 26, 38),
                Color.argb(190, 10, 12, 18),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, r, r, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(80, 255, 255, 255)
        }
        canvas.drawRoundRect(rect, r, r, borderPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = (min(w, h) * 0.11f).coerceIn(14f, 28f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val fm = textPaint.fontMetrics
        canvas.drawText(
            "Фото / Видео",
            rect.centerX(),
            rect.centerY() - (fm.ascent + fm.descent) / 2f,
            textPaint
        )
        return output
    }
}
