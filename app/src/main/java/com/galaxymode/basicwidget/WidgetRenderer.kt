package com.galaxymode.basicwidget

import android.content.Context
import android.graphics.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class FontPreset(
    val id: String,
    val title: String,
    val fileName: String,
    val defaultTracking: Float = 0f,
    val compactPreview: Boolean = false
)

data class WidgetConfig(
    val presetNumber: String = "glass",
    val hideColon: Boolean = true,
    val glassEffect: Boolean = true,
    val fillAlpha: Float = 0.16f,
    val strokeWidth: Float = 4f,
    val glowIntensity: Float = 0.45f,
    val letterSpacing: Float = 0f,
    val scaleX: Float = 0.85f,
    val scaleY: Float = 1.35f,
    val useGradient: Boolean = true,
    val colorStart: Int = Color.WHITE,
    val colorEnd: Int = Color.parseColor("#B8C6DB"),
    val subjectInFront: Boolean = true
)

object WidgetRenderer {

    val FONT_PRESETS: List<FontPreset> = listOf(
        FontPreset("glass", "Стекло", "glass.ttf", defaultTracking = -0.02f),
        FontPreset("1", "Oppo", "1.ttf"),
        FontPreset("slim", "Шпиль", "slim.ttf", defaultTracking = 0.02f),
        FontPreset("bebas", "Постер", "bebas.ttf", defaultTracking = 0.02f),
        FontPreset("thin", "Воздух", "thin.ttf", defaultTracking = 0.03f),
        FontPreset("deco", "Деко", "deco.ttf", defaultTracking = 0.03f),
        FontPreset("wide", "Космос", "wide.ttf", compactPreview = true),
        FontPreset("monolith", "Монолит", "monolith.ttf", compactPreview = true),
        FontPreset("syne", "Авангард", "syne.ttf", compactPreview = true),
        FontPreset("round", "Сфера", "round.ttf"),
        FontPreset("serif", "Глянец", "serif.ttf"),
        FontPreset("italic", "Курсив", "italic.ttf", defaultTracking = 0.02f),
        FontPreset("roman", "Антика", "roman.ttf", defaultTracking = 0.03f),
        FontPreset("cyber", "Грань", "cyber.ttf", defaultTracking = 0.02f),
        FontPreset("orbit", "Орбита", "orbit.ttf", compactPreview = true),
        FontPreset("mono", "Код", "mono.ttf", compactPreview = true),
        FontPreset("pixel", "Пиксель", "pixel.ttf", compactPreview = true),
        FontPreset("dots", "Точки", "dots.ttf", compactPreview = true),
        FontPreset("stencil", "Трафарет", "stencil.ttf"),
        FontPreset("sliced", "Срез", "sliced.ttf", compactPreview = true),
        FontPreset("tube", "Неон", "tube.ttf", defaultTracking = 0.04f)
    )

    private val typefaceCache = mutableMapOf<String, Typeface>()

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
            .putFloat("glowIntensity", cfg.glowIntensity)
            .putFloat("letterSpacing", cfg.letterSpacing)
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
            fillAlpha = p.getFloat("fillAlpha", 0.16f),
            strokeWidth = p.getFloat("strokeWidth", 4f),
            glowIntensity = p.getFloat("glowIntensity", 0.45f),
            letterSpacing = p.getFloat("letterSpacing", 0f),
            scaleX = p.getFloat("scaleX", 0.85f),
            scaleY = p.getFloat("scaleY", 1.35f),
            useGradient = p.getBoolean("gradient", true),
            colorStart = p.getInt("colorStart", Color.WHITE),
            colorEnd = p.getInt("colorEnd", Color.parseColor("#B8C6DB")),
            subjectInFront = p.getBoolean("subjectInFront", true)
        )
    }

    fun loadTypeface(context: Context, presetId: String): Typeface {
        typefaceCache[presetId]?.let { return it }

        val preset = FONT_PRESETS.find { it.id == presetId }
        val fileName = preset?.fileName ?: "$presetId.ttf"
        val loaded = try {
            Typeface.createFromAsset(context.assets, "fonts/$fileName")
        } catch (_: Exception) {
            when (presetId) {
                "glass", "slim", "bebas" -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
                "thin", "deco", "tube" -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
                "serif", "roman" -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                "italic" -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                "mono", "pixel", "dots", "sliced" -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                else -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        }
        typefaceCache[presetId] = loaded
        return loaded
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
            val preset = FONT_PRESETS.find { it.id == cfg.presetNumber }

            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = h * 0.52f
                typeface = loadTypeface(context, cfg.presetNumber)
            }

            val combinedPath = Path().apply {
                fillType = Path.FillType.WINDING
            }
            var cursorX = 0f
            val baseTracking = (preset?.defaultTracking ?: 0f) + cfg.letterSpacing
            val trackingPx = basePaint.textSize * baseTracking

            for (i in timeStr.indices) {
                val ch = timeStr.substring(i, i + 1)
                val charPath = Path()
                basePaint.getTextPath(ch, 0, 1, cursorX, 0f, charPath)
                combinedPath.addPath(charPath)
                cursorX += basePaint.measureText(ch) + trackingPx
            }

            val bounds = RectF()
            combinedPath.computeBounds(bounds, true)
            if (bounds.width() <= 0f || bounds.height() <= 0f) return

            // Автонормализация под габариты виджета с сохранением характера каждого шрифта
            val targetH = h * 0.46f
            val maxBaseW = w * 0.82f
            val normScale = minOf(targetH / bounds.height(), maxBaseW / bounds.width())

            val matrix = Matrix().apply {
                postTranslate(-bounds.centerX(), -bounds.centerY())
                postScale(normScale * cfg.scaleX, normScale * cfg.scaleY)
                postTranslate(w / 2f, h / 2f)
            }
            combinedPath.transform(matrix)
            combinedPath.computeBounds(bounds, true)

            if (cfg.glassEffect) {
                val scaleFactor = h / 560f
                val scaledStroke = (cfg.strokeWidth * scaleFactor).coerceAtLeast(0f)

                // 1. Внутреннее стекло (сглаженная альфа-маска)
                val glassLayer = canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
                if (bgPhoto != null) {
                    val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        color = Color.WHITE
                    }
                    canvas.drawPath(combinedPath, maskPaint)

                    val refractPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        val cm = ColorMatrix(
                            floatArrayOf(
                                1.07f, 0f, 0f, 0f, 15f,
                                0f, 1.07f, 0f, 0f, 15f,
                                0f, 0f, 1.07f, 0f, 15f,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                        colorFilter = ColorMatrixColorFilter(cm)
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                    }
                    val dx = (w * 0.025f).toInt()
                    val dy = (h * 0.025f).toInt()
                    canvas.drawBitmap(bgPhoto, null, Rect(-dx, -dy, w + dx, h + dy), refractPaint)

                    if (cfg.fillAlpha > 0.005f) {
                        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.FILL
                            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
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
                        canvas.drawRect(
                            bounds.left - 2f,
                            bounds.top - 2f,
                            bounds.right + 2f,
                            bounds.bottom + 2f,
                            tintPaint
                        )
                    }
                } else if (cfg.fillAlpha > 0.005f) {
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
                }
                canvas.restoreToCount(glassLayer)

                // 2. Внешний неон и обводка СТРОГО по внешнему периметру (0% внутри цифр)
                if (scaledStroke > 0.1f || cfg.glowIntensity > 0.01f) {
                    val perimeterLayer = canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)

                    if (cfg.glowIntensity > 0.01f) {
                        val blurRadius = (scaledStroke * 2.2f + 8f * scaleFactor).coerceIn(5f, 40f)
                        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            strokeWidth = (scaledStroke * 2.4f).coerceAtLeast(4f * scaleFactor)
                            strokeJoin = Paint.Join.ROUND
                            strokeCap = Paint.Cap.ROUND
                            maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
                            if (cfg.useGradient) {
                                shader = LinearGradient(
                                    bounds.left, bounds.top, bounds.right, bounds.bottom,
                                    cfg.colorStart.withAlpha(cfg.glowIntensity),
                                    cfg.colorEnd.withAlpha(cfg.glowIntensity * 0.85f),
                                    Shader.TileMode.CLAMP
                                )
                            } else {
                                color = cfg.colorStart.withAlpha(cfg.glowIntensity)
                            }
                        }
                        canvas.drawPath(combinedPath, glowPaint)
                    }

                    if (scaledStroke > 0.1f) {
                        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            strokeWidth = scaledStroke * 2f
                            strokeJoin = Paint.Join.ROUND
                            strokeCap = Paint.Cap.ROUND
                            if (cfg.useGradient) {
                                shader = LinearGradient(
                                    bounds.left, bounds.top, bounds.right, bounds.bottom,
                                    cfg.colorStart.withAlpha(0.95f),
                                    cfg.colorEnd.withAlpha(0.75f),
                                    Shader.TileMode.CLAMP
                                )
                            } else {
                                color = cfg.colorStart.withAlpha(0.92f)
                            }
                        }
                        canvas.drawPath(combinedPath, strokePaint)
                    }

                    val clearInteriorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        color = Color.BLACK
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                    }
                    canvas.drawPath(combinedPath, clearInteriorPaint)

                    canvas.restoreToCount(perimeterLayer)
                }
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
