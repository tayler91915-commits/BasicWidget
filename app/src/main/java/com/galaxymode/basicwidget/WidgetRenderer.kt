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
    val category: String,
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
    val subjectInFront: Boolean = true,
    val showBackground: Boolean = true,
    val showSubject: Boolean = true
)

object WidgetRenderer {

    val FONT_CATEGORIES: List<String> = listOf("Все", "Минимал", "Узкие", "Широкие", "Люкс", "Техно")

    val FONT_PRESETS: List<FontPreset> = listOf(
        // Узкие (8)
        FontPreset("glass", "Стекло", "glass.ttf", "Узкие", defaultTracking = -0.02f),
        FontPreset("slim", "Шпиль", "slim.ttf", "Узкие", defaultTracking = 0.02f),
        FontPreset("skyscraper", "Небоскрёб", "skyscraper.ttf", "Узкие", defaultTracking = 0.01f),
        FontPreset("bebas", "Постер", "bebas.ttf", "Узкие", defaultTracking = 0.02f),
        FontPreset("oswald", "Колонна", "oswald.ttf", "Узкие", defaultTracking = 0.01f),
        FontPreset("teko", "Высь", "teko.ttf", "Узкие", defaultTracking = 0.02f),
        FontPreset("unica", "Швейцар", "unica.ttf", "Узкие", defaultTracking = 0.02f),
        FontPreset("staatliches", "Блок", "staatliches.ttf", "Узкие", defaultTracking = 0.02f),

        // Минимал (10)
        FontPreset("1", "Oppo", "1.ttf", "Минимал"),
        FontPreset("thin", "Воздух", "thin.ttf", "Минимал", defaultTracking = 0.03f),
        FontPreset("ultra_thin", "Игла", "ultra_thin.ttf", "Минимал", defaultTracking = 0.04f),
        FontPreset("josefin", "Луч", "josefin.ttf", "Минимал", defaultTracking = 0.03f),
        FontPreset("exo", "Нить", "exo.ttf", "Минимал", defaultTracking = 0.03f),
        FontPreset("round", "Сфера", "round.ttf", "Минимал"),
        FontPreset("deco", "Деко", "deco.ttf", "Минимал", defaultTracking = 0.03f),
        FontPreset("tube", "Неон", "tube.ttf", "Минимал", defaultTracking = 0.04f),
        FontPreset("righteous", "Ретро", "righteous.ttf", "Минимал"),
        FontPreset("iceland", "Лёд", "iceland.ttf", "Минимал", defaultTracking = 0.02f),

        // Широкие (10)
        FontPreset("wide", "Космос", "wide.ttf", "Широкие", compactPreview = true),
        FontPreset("syncopate", "Горизонт", "syncopate.ttf", "Широкие", compactPreview = true),
        FontPreset("monolith", "Монолит", "monolith.ttf", "Широкие", compactPreview = true),
        FontPreset("syne", "Авангард", "syne.ttf", "Широкие", compactPreview = true),
        FontPreset("audiowide", "Визор", "audiowide.ttf", "Широкие", compactPreview = true),
        FontPreset("russo", "Титан", "russo.ttf", "Широкие", compactPreview = true),
        FontPreset("goldman", "Спорт", "goldman.ttf", "Широкие", compactPreview = true),
        FontPreset("bungee", "Вывеска", "bungee.ttf", "Широкие", compactPreview = true),
        FontPreset("outline", "Контур", "outline.ttf", "Широкие", compactPreview = true),
        FontPreset("plaster", "Гипс", "plaster.ttf", "Широкие", compactPreview = true),

        // Люкс (8)
        FontPreset("serif", "Глянец", "serif.ttf", "Люкс"),
        FontPreset("abril", "Вог", "abril.ttf", "Люкс"),
        FontPreset("bodoni", "Эдитор", "bodoni.ttf", "Люкс"),
        FontPreset("dmserif", "Журнал", "dmserif.ttf", "Люкс"),
        FontPreset("fraunces", "Крем", "fraunces.ttf", "Люкс"),
        FontPreset("italic", "Курсив", "italic.ttf", "Люкс", defaultTracking = 0.02f),
        FontPreset("roman", "Антика", "roman.ttf", "Люкс", defaultTracking = 0.03f),
        FontPreset("limelight", "Кино", "limelight.ttf", "Люкс", compactPreview = true),

        // Техно (12)
        FontPreset("orbit", "Орбита", "orbit.ttf", "Техно", compactPreview = true),
        FontPreset("cyber", "Грань", "cyber.ttf", "Техно", defaultTracking = 0.02f),
        FontPreset("mono", "Код", "mono.ttf", "Техно", compactPreview = true),
        FontPreset("vt323", "Терминал", "vt323.ttf", "Техно", defaultTracking = 0.02f),
        FontPreset("pixel", "Пиксель", "pixel.ttf", "Техно", compactPreview = true),
        FontPreset("pressstart", "Аркада", "pressstart.ttf", "Техно", compactPreview = true),
        FontPreset("dots", "Точки", "dots.ttf", "Техно", compactPreview = true),
        FontPreset("monoton", "Линии", "monoton.ttf", "Техно", compactPreview = true),
        FontPreset("sliced", "Срез", "sliced.ttf", "Техно", compactPreview = true),
        FontPreset("stencil", "Трафарет", "stencil.ttf", "Техно"),
        FontPreset("blackops", "Броня", "blackops.ttf", "Техно", compactPreview = true),
        FontPreset("wallpoet", "Модуль", "wallpoet.ttf", "Техно", compactPreview = true)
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

    fun hasBitmap(context: Context, name: String): Boolean {
        return File(context.filesDir, name).exists()
    }

    fun deleteBitmap(context: Context, name: String) {
        val file = File(context.filesDir, name)
        if (file.exists()) file.delete()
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
            .putBoolean("showBackground", cfg.showBackground)
            .putBoolean("showSubject", cfg.showSubject)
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
            subjectInFront = p.getBoolean("subjectInFront", true),
            showBackground = p.getBoolean("showBackground", true),
            showSubject = p.getBoolean("showSubject", true)
        )
    }

    fun loadTypeface(context: Context, presetId: String): Typeface {
        typefaceCache[presetId]?.let { return it }

        val preset = FONT_PRESETS.find { it.id == presetId }
        val fileName = preset?.fileName ?: "$presetId.ttf"
        val loaded = try {
            Typeface.createFromAsset(context.assets, "fonts/$fileName")
        } catch (_: Exception) {
            when (preset?.category) {
                "Узкие" -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
                "Люкс" -> if (presetId == "italic") {
                    Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                } else {
                    Typeface.create(Typeface.SERIF, Typeface.BOLD)
                }
                "Техно" -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                "Минимал" -> if (presetId in listOf("thin", "ultra_thin", "deco", "tube", "exo", "josefin")) {
                    Typeface.create("sans-serif-thin", Typeface.NORMAL)
                } else {
                    Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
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
        val activeBgPhoto = if (includeBackgroundPhoto && cfg.showBackground) bgPhoto else null

        if (activeBgPhoto != null) {
            canvas.drawBitmap(activeBgPhoto, null, Rect(0, 0, w, h), null)
        }

        fun drawSubject() {
            if (cfg.showSubject) {
                subjectPhoto?.let {
                    canvas.drawBitmap(it, null, Rect(0, 0, w, h), null)
                }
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

                // 1. Внутреннее стекло (преломление включается только при видимом фоне)
                val glassLayer = canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
                if (activeBgPhoto != null) {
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
                    canvas.drawBitmap(activeBgPhoto, null, Rect(-dx, -dy, w + dx, h + dy), refractPaint)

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

                // 2. Внешний неон и обводка строго по внешнему периметру (внутри цифр вырезано DST_OUT)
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
