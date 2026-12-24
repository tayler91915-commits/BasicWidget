package com.galaxymode.basicwidget

import android.content.Context
import android.graphics.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class WidgetConfig(
    val presetNumber: String = "glass",
    val hideColon: Boolean = true,
    val glassEffect: Boolean = true,
    val fillAlpha: Float = 0.18f,
    val strokeWidth: Float = 5f,
    val scaleX: Float = 0.85f,
    val scaleY: Float = 1.35f,
    val useGradient: Boolean = true,
    val colorStart: Int = Color.WHITE,
    val colorEnd: Int = Color.parseColor("#B8C6DB"),
    val subjectInFront: Boolean = true
)

object WidgetRenderer {

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    fun saveBitmap(context: Context, name: String, bitmap: Bitmap) {
        val file = File(context.filesDir, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    fun loadBitmap(context: Context, name: String): Bitmap? {
        val file = File(context.filesDir, name)
        return if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }

    fun saveConfig(context: Context, cfg: WidgetConfig) {
        val prefs = context.getSharedPreferences("basic_widget", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("preset", cfg.presetNumber)
            .putBoolean("hideColon", cfg.hideColon)
            .putBoolean("glassEffect", cfg.glassEffect)
            .putFloat("fillAlpha", cfg.fillAlpha)
            .putFloat("strokeWidth", cfg.strokeWidth)
            .putFloat("scaleX", cfg.scaleX)
            .putFloat("scaleY", cfg.scaleY)
            .putBoolean("gradient", cfg.useGradient)
            .putInt("colorStart", cfg.colorStart)
            .putInt("colorEnd", cfg.colorEnd)
            .putBoolean("subjectInFront", cfg.subjectInFront)
            .apply()
    }

    fun loadConfig(context: Context): WidgetConfig {
        val p = context.getSharedPreferences("basic_widget", Context.MODE_PRIVATE)
        return WidgetConfig(
            presetNumber = p.getString("preset", "glass") ?: "glass",
            hideColon = p.getBoolean("hideColon", true),
            glassEffect = p.getBoolean("glassEffect", true),
            fillAlpha = p.getFloat("fillAlpha", 0.18f),
            strokeWidth = p.getFloat("strokeWidth", 5f),
            scaleX = p.getFloat("scaleX", 0.85f),
            scaleY = p.getFloat("scaleY", 1.35f),
            useGradient = p.getBoolean("gradient", true),
            colorStart = p.getInt("colorStart", Color.WHITE),
            colorEnd = p.getInt("colorEnd", Color.parseColor("#B8C6DB")),
            subjectInFront = p.getBoolean("subjectInFront", true)
        )
    }

    private fun loadTypeface(context: Context, preset: String): Typeface {
        val assetPath = if (preset == "glass") "fonts/glass.ttf" else "fonts/$preset.ttf"
        return try {
            Typeface.createFromAsset(context.assets, assetPath)
        } catch (e: Exception) {
            if (preset == "glass") {
                Typeface.create("sans-serif-condensed", Typeface.BOLD)
            } else {
                Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        }
    }

    fun render(
        context: Context,
        width: Int,
        height: Int,
        cfg: WidgetConfig,
        includeBackgroundPhoto: Boolean
    ): Bitmap {
        val w = width.coerceAtLeast(300)
        val h = height.coerceAtLeast(200)
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val bgPhoto = loadBitmap(context, "bg_photo.png")
        val subjectPhoto = loadBitmap(context, "subject_photo.png")

        if (includeBackgroundPhoto && bgPhoto != null) {
            canvas.drawBitmap(bgPhoto, null, Rect(0, 0, w, h), null)
        }

        fun drawSubject() {
            subjectPhoto?.let {
                canvas.drawBitmap(it, null, Rect(0, 0, w, h), null)
            }
        }

        fun drawClock() {
            val pattern = if (cfg.hideColon) "HHmm" else "HH:mm"
            val timeStr = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())

            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = h * 0.48f
                typeface = loadTypeface(context, cfg.presetNumber)
            }

            val combinedPath = Path()
            var cursorX = 0f
            val tracking = if (cfg.presetNumber == "glass") -basePaint.textSize * 0.03f else 0f
            for (i in timeStr.indices) {
                val ch = timeStr.substring(i, i + 1)
                val charPath = Path()
                basePaint.getTextPath(ch, 0, 1, cursorX, 0f, charPath)
                combinedPath.addPath(charPath)
                cursorX += basePaint.measureText(ch) + tracking
            }

            val bounds = RectF()
            combinedPath.computeBounds(bounds, true)
            val matrix = Matrix().apply {
                postTranslate(-bounds.centerX(), -bounds.centerY())
                postScale(cfg.scaleX, cfg.scaleY)
                postTranslate(w / 2f, h / 2f)
            }
            combinedPath.transform(matrix)
            combinedPath.computeBounds(bounds, true)

            if (cfg.glassEffect) {
                canvas.save()
                canvas.clipPath(combinedPath)

                if (bgPhoto != null) {
                    val refractPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        val cm = ColorMatrix(
                            floatArrayOf(
                                1.08f, 0f, 0f, 0f, 18f,
                                0f, 1.08f, 0f, 0f, 18f,
                                0f, 0f, 1.08f, 0f, 18f,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                        colorFilter = ColorMatrixColorFilter(cm)
                    }
                    val dx = (w * 0.025f).toInt()
                    val dy = (h * 0.025f).toInt()
                    canvas.drawBitmap(bgPhoto, null, Rect(-dx, -dy, w + dx, h + dy), refractPaint)
                }

                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    if (cfg.useGradient) {
                        shader = LinearGradient(
                            bounds.left, bounds.top, bounds.left, bounds.bottom,
                            cfg.colorStart.withAlpha(cfg.fillAlpha),
                            cfg.colorEnd.withAlpha(cfg.fillAlpha * 0.35f),
                            Shader.TileMode.CLAMP
                        )
                    } else {
                        color = cfg.colorStart.withAlpha(cfg.fillAlpha)
                    }
                }
                canvas.drawPath(combinedPath, fillPaint)
                canvas.restore()

                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = cfg.strokeWidth * 2.2f
                    strokeJoin = Paint.Join.ROUND
                    maskFilter = BlurMaskFilter(12f, BlurMaskFilter.Blur.OUTER)
                    color = cfg.colorStart.withAlpha(0.45f)
                }
                canvas.drawPath(combinedPath, glowPaint)

                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = cfg.strokeWidth
                    strokeJoin = Paint.Join.ROUND
                    if (cfg.useGradient) {
                        shader = LinearGradient(
                            bounds.left, bounds.top, bounds.right, bounds.bottom,
                            cfg.colorStart.withAlpha(0.92f),
                            cfg.colorEnd.withAlpha(0.65f),
                            Shader.TileMode.CLAMP
                        )
                    } else {
                        color = cfg.colorStart.withAlpha(0.88f)
                    }
                }
                canvas.drawPath(combinedPath, strokePaint)
            } else {
                val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    if (cfg.useGradient) {
                        shader = LinearGradient(
                            bounds.left, bounds.top, bounds.left, bounds.bottom,
                            cfg.colorStart, cfg.colorEnd, Shader.TileMode.CLAMP
                        )
                    } else {
                        color = cfg.colorStart
                    }
                }
                canvas.drawPath(combinedPath, solidPaint)
            }
        }

        if (cfg.subjectInFront) {
            drawClock()
            drawSubject()
        } else {
            drawSubject()
            drawClock()
        }

        return output
    }
}
