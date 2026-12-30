package com.galaxymode.basicwidget

import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong

data class CountdownWidgetConfig(
    val title: String = "Важный день",
    val targetDateMs: Long = CountdownWidgetRenderer.defaultTargetDateMs(),
    val mode: String = "until",           // "until" ("До события") | "since" ("С события")
    val showGlassBg: Boolean = true,
    val rectColor: Int = Color.WHITE,
    val glassAlpha: Float = 0.20f,
    val cornerRadiusDp: Float = 22f,
    val numberFontId: String = "glass",   // 48 шрифтов из WidgetRenderer
    val numberGlassEffect: Boolean = true,
    val numberColorStart: Int = Color.WHITE,
    val numberColorEnd: Int = Color.parseColor("#38BDF8"),
    val useGradient: Boolean = true,
    val numberStrokeWidth: Float = 3f,
    val numberGlowIntensity: Float = 0.45f,
    val labelFontId: String = "inter",    // 24 кириллических шрифта
    val labelWeight: String = "regular",  // "thin", "regular", "bold"
    val labelItalic: Boolean = false,
    val textColor: Int = Color.WHITE,
    val subColor: Int = Color.parseColor("#CBD5E1"),
    val showTargetDate: Boolean = true
)

data class CountdownDisplayInfo(
    val numberText: String,
    val subtitleText: String,
    val daysRaw: Long
)

object CountdownWidgetRenderer {

    private const val PREFS_NAME = "basic_countdown_widget"

    fun defaultTargetDateMs(): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 30)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun luminance(color: Int): Float {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    }

    fun formatDaysWord(days: Long): String {
        val absDays = abs(days)
        val mod100 = (absDays % 100L).toInt()
        val mod10 = (absDays % 10L).toInt()
        return when {
            mod100 in 11..14 -> "дней"
            mod10 == 1 -> "день"
            mod10 in 2..4 -> "дня"
            else -> "дней"
        }
    }

    fun formatDateShort(dateMs: Long): String {
        return SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(dateMs))
    }

    private fun normalizeToNoonMs(timeMs: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = timeMs
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun computeDisplayInfo(
        cfg: CountdownWidgetConfig,
        nowMs: Long = System.currentTimeMillis()
    ): CountdownDisplayInfo {
        val todayNoon = normalizeToNoonMs(nowMs)
        val targetNoon = normalizeToNoonMs(cfg.targetDateMs)
        val diffDays = ((targetNoon - todayNoon) / 86_400_000.0).roundToLong()

        return if (cfg.mode == "since") {
            val passed = -diffDays
            when {
                passed > 0L -> CountdownDisplayInfo(
                    numberText = passed.toString(),
                    subtitleText = "${formatDaysWord(passed)} прошло",
                    daysRaw = passed
                )
                passed == 0L -> CountdownDisplayInfo(
                    numberText = "0",
                    subtitleText = "сегодня старт",
                    daysRaw = 0L
                )
                else -> CountdownDisplayInfo(
                    numberText = "0",
                    subtitleText = "ещё не началось",
                    daysRaw = 0L
                )
            }
        } else {
            when {
                diffDays > 0L -> CountdownDisplayInfo(
                    numberText = diffDays.toString(),
                    subtitleText = "${formatDaysWord(diffDays)} осталось",
                    daysRaw = diffDays
                )
                diffDays == 0L -> CountdownDisplayInfo(
                    numberText = "0",
                    subtitleText = "уже сегодня!",
                    daysRaw = 0L
                )
                else -> {
                    val ago = abs(diffDays)
                    CountdownDisplayInfo(
                        numberText = "0",
                        subtitleText = "прошло $ago ${formatDaysWord(ago)}",
                        daysRaw = 0L
                    )
                }
            }
        }
    }

    fun saveConfig(context: Context, cfg: CountdownWidgetConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("title", cfg.title)
            .putLong("targetDateMs", cfg.targetDateMs)
            .putString("mode", cfg.mode)
            .putBoolean("showGlassBg", cfg.showGlassBg)
            .putInt("rectColor", cfg.rectColor)
            .putFloat("glassAlpha", cfg.glassAlpha.coerceIn(0.06f, 0.80f))
            .putFloat("cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(4f, 36f))
            .putString("numberFontId", cfg.numberFontId)
            .putBoolean("numberGlassEffect", cfg.numberGlassEffect)
            .putInt("numberColorStart", cfg.numberColorStart)
            .putInt("numberColorEnd", cfg.numberColorEnd)
            .putBoolean("useGradient", cfg.useGradient)
            .putFloat("numberStrokeWidth", cfg.numberStrokeWidth.coerceIn(0f, 10f))
            .putFloat("numberGlowIntensity", cfg.numberGlowIntensity.coerceIn(0f, 0.9f))
            .putString("labelFontId", cfg.labelFontId)
            .putString("labelWeight", cfg.labelWeight)
            .putBoolean("labelItalic", cfg.labelItalic)
            .putInt("textColor", cfg.textColor)
            .putInt("subColor", cfg.subColor)
            .putBoolean("showTargetDate", cfg.showTargetDate)
            .apply()
    }

    fun loadConfig(context: Context): CountdownWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedDate = p.getLong("targetDateMs", 0L)
        return CountdownWidgetConfig(
            title = p.getString("title", "Важный день") ?: "Важный день",
            targetDateMs = if (storedDate > 0L) storedDate else defaultTargetDateMs(),
            mode = p.getString("mode", "until") ?: "until",
            showGlassBg = p.getBoolean("showGlassBg", true),
            rectColor = p.getInt("rectColor", Color.WHITE),
            glassAlpha = p.getFloat("glassAlpha", 0.20f).coerceIn(0.06f, 0.80f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 22f).coerceIn(4f, 36f),
            numberFontId = p.getString("numberFontId", "glass") ?: "glass",
            numberGlassEffect = p.getBoolean("numberGlassEffect", true),
            numberColorStart = p.getInt("numberColorStart", Color.WHITE),
            numberColorEnd = p.getInt("numberColorEnd", Color.parseColor("#38BDF8")),
            useGradient = p.getBoolean("useGradient", true),
            numberStrokeWidth = p.getFloat("numberStrokeWidth", 3f).coerceIn(0f, 10f),
            numberGlowIntensity = p.getFloat("numberGlowIntensity", 0.45f).coerceIn(0f, 0.9f),
            labelFontId = p.getString("labelFontId", "inter") ?: "inter",
            labelWeight = p.getString("labelWeight", "regular") ?: "regular",
            labelItalic = p.getBoolean("labelItalic", false),
            textColor = p.getInt("textColor", Color.WHITE),
            subColor = p.getInt("subColor", Color.parseColor("#CBD5E1")),
            showTargetDate = p.getBoolean("showTargetDate", true)
        )
    }

    private fun buildLabelPaint(
        context: Context,
        fontId: String,
        weight: String,
        italic: Boolean,
        color: Int,
        sizePx: Float,
        align: Paint.Align
    ): TextPaint {
        val resolved = ScheduleWidgetRenderer.resolveFont(context, fontId, weight)
        val isLightColor = luminance(color) > 0.45f
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = resolved.typeface
            isFakeBoldText = resolved.needsFakeBold
            textSkewX = if (italic) -0.22f else 0f
            this.color = color
            textSize = sizePx
            textAlign = align
            if (isLightColor) {
                setShadowLayer(
                    (sizePx * 0.10f).coerceIn(1.5f, 3.5f),
                    0f,
                    (sizePx * 0.05f).coerceIn(0.8f, 2.2f),
                    Color.argb(120, 0, 0, 0)
                )
            }
        }
    }

    private fun drawStyledNumber(
        context: Context,
        canvas: Canvas,
        numberText: String,
        targetRect: RectF,
        cfg: CountdownWidgetConfig,
        scaleFactor: Float,
        alignRight: Boolean
    ) {
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 180f
            typeface = WidgetRenderer.loadTypeface(context, cfg.numberFontId)
        }
        val path = Path().apply { fillType = Path.FillType.WINDING }
        var cursorX = 0f
        val preset = WidgetRenderer.FONT_PRESETS.find { it.id == cfg.numberFontId }
        val trackingPx = basePaint.textSize * (preset?.defaultTracking ?: 0f)

        for (i in numberText.indices) {
            val ch = numberText.substring(i, i + 1)
            val charPath = Path()
            basePaint.getTextPath(ch, 0, 1, cursorX, 0f, charPath)
            path.addPath(charPath)
            cursorX += basePaint.measureText(ch) + trackingPx
        }

        val bounds = RectF()
        path.computeBounds(bounds, true)
        if (bounds.width() <= 0f || bounds.height() <= 0f) return

        val fitScale = min(
            targetRect.width() / bounds.width(),
            targetRect.height() / bounds.height()
        )
        val finalW = bounds.width() * fitScale
        val targetCenterX = if (alignRight) {
            targetRect.right - finalW / 2f
        } else {
            targetRect.centerX()
        }

        val matrix = Matrix().apply {
            postTranslate(-bounds.centerX(), -bounds.centerY())
            postScale(fitScale, fitScale)
            postTranslate(targetCenterX, targetRect.centerY())
        }
        path.transform(matrix)
        path.computeBounds(bounds, true)

        if (cfg.numberGlassEffect) {
            val strokePx = (cfg.numberStrokeWidth * scaleFactor).coerceIn(0f, 12f)

            // Мягкое внешнее свечение без BlurMaskFilter — стабильно на One UI
            if (cfg.numberGlowIntensity > 0.02f) {
                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                }
                val glowSteps = 3
                for (s in glowSteps downTo 1) {
                    val alpha = cfg.numberGlowIntensity * (0.14f * (glowSteps - s + 1) / glowSteps)
                    glowPaint.strokeWidth = strokePx + s * (3.8f * scaleFactor)
                    if (cfg.useGradient) {
                        glowPaint.shader = LinearGradient(
                            bounds.left, bounds.top, bounds.right, bounds.bottom,
                            cfg.numberColorStart.withAlpha(alpha),
                            cfg.numberColorEnd.withAlpha(alpha),
                            Shader.TileMode.CLAMP
                        )
                    } else {
                        glowPaint.shader = null
                        glowPaint.color = cfg.numberColorStart.withAlpha(alpha)
                    }
                    canvas.drawPath(path, glowPaint)
                }
            }

            // Полупрозрачная стеклянная заливка цифры
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                if (cfg.useGradient) {
                    shader = LinearGradient(
                        bounds.left, bounds.top, bounds.left, bounds.bottom,
                        cfg.numberColorStart.withAlpha(0.28f),
                        cfg.numberColorEnd.withAlpha(0.12f),
                        Shader.TileMode.CLAMP
                    )
                } else {
                    color = cfg.numberColorStart.withAlpha(0.22f)
                }
            }
            canvas.drawPath(path, fillPaint)

            // Чёткий контур
            if (strokePx > 0.2f) {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = strokePx
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                    if (cfg.useGradient) {
                        shader = LinearGradient(
                            bounds.left, bounds.top, bounds.right, bounds.bottom,
                            cfg.numberColorStart.withAlpha(0.96f),
                            cfg.numberColorEnd.withAlpha(0.82f),
                            Shader.TileMode.CLAMP
                        )
                    } else {
                        color = cfg.numberColorStart.withAlpha(0.95f)
                    }
                }
                canvas.drawPath(path, strokePaint)
            }
        } else {
            val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                if (cfg.useGradient) {
                    shader = LinearGradient(
                        bounds.left, bounds.top, bounds.left, bounds.bottom,
                        cfg.numberColorStart,
                        cfg.numberColorEnd,
                        Shader.TileMode.CLAMP
                    )
                } else {
                    color = cfg.numberColorStart
                }
            }
            canvas.drawPath(path, solidPaint)
        }
    }

    fun render(
        context: Context,
        width: Int,
        height: Int,
        cfg: CountdownWidgetConfig,
        radiusScale: Float = 1f,
        nowMs: Long = System.currentTimeMillis()
    ): Bitmap {
        val w = width.coerceAtLeast(200)
        val h = height.coerceAtLeast(110)
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val density = context.resources.displayMetrics.density
        val inset = if (cfg.showGlassBg) (min(w, h) * 0.045f).coerceIn(5f, 12f) else 4f
        val cardRect = RectF(inset, inset, w - inset, h - inset)
        val maxRadius = (min(cardRect.width(), cardRect.height()) * 0.42f).coerceAtLeast(6f)
        val radius = (cfg.cornerRadiusDp * density * radiusScale).coerceIn(4f, maxRadius)
        val cardPath = Path().apply {
            addRoundRect(cardRect, radius, radius, Path.Direction.CW)
        }

        if (cfg.showGlassBg) {
            // 1. Мягкая парящая тень
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            for (step in 3 downTo 1) {
                val spread = step * (inset * 0.28f)
                shadowPaint.color = Color.argb(14 * (4 - step), 0, 0, 0)
                val sRect = RectF(
                    cardRect.left - spread * 0.4f,
                    cardRect.top + spread * 0.35f,
                    cardRect.right + spread * 0.4f,
                    cardRect.bottom + spread
                )
                canvas.drawRoundRect(sRect, radius + spread * 0.25f, radius + spread * 0.25f, shadowPaint)
            }

            // 2. Полупрозрачное тело плавающего стекла
            val topAlpha = (cfg.glassAlpha * 1.15f).coerceIn(0.08f, 0.88f)
            val bottomAlpha = (cfg.glassAlpha * 0.72f).coerceIn(0.05f, 0.75f)
            val glassBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(
                    cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                    cfg.rectColor.withAlpha(topAlpha),
                    cfg.rectColor.withAlpha(bottomAlpha),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawPath(cardPath, glassBodyPaint)

            // 3. Верхний стеклянный блик
            canvas.save()
            canvas.clipPath(cardPath)
            val sheenRect = RectF(
                cardRect.left,
                cardRect.top,
                cardRect.right,
                cardRect.top + cardRect.height() * 0.50f
            )
            val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(
                    sheenRect.left, sheenRect.top, sheenRect.left, sheenRect.bottom,
                    Color.argb(46, 255, 255, 255),
                    Color.argb(0, 255, 255, 255),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(sheenRect, sheenPaint)
            canvas.restore()
        }

        val info = computeDisplayInfo(cfg, nowMs)
        val safeTitle = cfg.title.trim().ifEmpty { "Событие" }
        val dateStr = formatDateShort(cfg.targetDateMs)
        val isWide = cardRect.width() > cardRect.height() * 1.55f
        val scaleFactor = (min(cardRect.width(), cardRect.height()) / 180f).coerceIn(0.55f, 2.2f)

        val padX = (cardRect.width() * 0.08f).coerceIn(12f, 32f)
        val padY = (cardRect.height() * 0.11f).coerceIn(10f, 24f)
        val inner = RectF(
            cardRect.left + padX,
            cardRect.top + padY,
            cardRect.right - padX,
            cardRect.bottom - padY
        )

        if (isWide) {
            // Горизонтальная плашка: слева название и дата, справа крупная цифра и подпись
            val leftW = inner.width() * 0.54f
            val rightLeft = inner.left + leftW + inner.width() * 0.04f

            val titleSize = (inner.height() * 0.28f).coerceIn(13f, 32f)
            val subSize = (inner.height() * 0.17f).coerceIn(10f, 19f)

            val titlePaint = buildLabelPaint(
                context, cfg.labelFontId, "bold", cfg.labelItalic,
                cfg.textColor, titleSize, Paint.Align.LEFT
            )
            val subPaint = buildLabelPaint(
                context, cfg.labelFontId, cfg.labelWeight, cfg.labelItalic,
                cfg.subColor, subSize, Paint.Align.LEFT
            )

            val fittedTitle = TextUtils.ellipsize(safeTitle, titlePaint, leftW, TextUtils.TruncateAt.END).toString()
            val subLine = if (cfg.showTargetDate) "${info.subtitleText} · $dateStr" else info.subtitleText
            val fittedSub = TextUtils.ellipsize(subLine, subPaint, leftW, TextUtils.TruncateAt.END).toString()

            val tFm = titlePaint.fontMetrics
            val sFm = subPaint.fontMetrics
            val titleH = tFm.descent - tFm.ascent
            val subH = sFm.descent - sFm.ascent
            val gap = (inner.height() * 0.08f).coerceIn(3f, 10f)
            val blockTop = inner.centerY() - (titleH + gap + subH) / 2f

            canvas.drawText(fittedTitle, inner.left, blockTop - tFm.ascent, titlePaint)
            canvas.drawText(fittedSub, inner.left, blockTop + titleH + gap - sFm.ascent, subPaint)

            val numRect = RectF(
                rightLeft,
                inner.top + inner.height() * 0.06f,
                inner.right,
                inner.bottom - inner.height() * 0.06f
            )
            drawStyledNumber(context, canvas, info.numberText, numRect, cfg, scaleFactor, alignRight = true)
        } else {
            // Квадратная / вертикальная карточка: название сверху, гигантская цифра в центре, подпись снизу
            val titleSize = min(inner.height() * 0.155f, inner.width() * 0.115f).coerceIn(12f, 28f)
            val subSize = min(inner.height() * 0.115f, inner.width() * 0.088f).coerceIn(10f, 20f)

            val titlePaint = buildLabelPaint(
                context, cfg.labelFontId, "bold", cfg.labelItalic,
                cfg.textColor, titleSize, Paint.Align.CENTER
            )
            val subPaint = buildLabelPaint(
                context, cfg.labelFontId, cfg.labelWeight, cfg.labelItalic,
                cfg.subColor, subSize, Paint.Align.CENTER
            )

            val fittedTitle = TextUtils.ellipsize(safeTitle, titlePaint, inner.width(), TextUtils.TruncateAt.END).toString()
            val tFm = titlePaint.fontMetrics
            val titleBaseline = inner.top - tFm.ascent
            canvas.drawText(fittedTitle, inner.centerX(), titleBaseline, titlePaint)

            val subLine = if (cfg.showTargetDate) "${info.subtitleText} · $dateStr" else info.subtitleText
            val fittedSub = TextUtils.ellipsize(subLine, subPaint, inner.width(), TextUtils.TruncateAt.END).toString()
            val sFm = subPaint.fontMetrics
            val subBaseline = inner.bottom - sFm.descent
            canvas.drawText(fittedSub, inner.centerX(), subBaseline, subPaint)

            val numTop = inner.top + (tFm.descent - tFm.ascent) + inner.height() * 0.07f
            val numBottom = inner.bottom - (sFm.descent - sFm.ascent) - inner.height() * 0.07f
            if (numBottom > numTop + 16f) {
                val numRect = RectF(
                    inner.left + inner.width() * 0.04f,
                    numTop,
                    inner.right - inner.width() * 0.04f,
                    numBottom
                )
                drawStyledNumber(context, canvas, info.numberText, numRect, cfg, scaleFactor, alignRight = false)
            }
        }

        if (cfg.showGlassBg) {
            val borderWidth = (1.6f * density * radiusScale).coerceIn(1.2f, 2.5f)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = borderWidth
                shader = LinearGradient(
                    cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                    intArrayOf(
                        Color.argb(150, 255, 255, 255),
                        Color.argb(46, 255, 255, 255),
                        Color.argb(92, 255, 255, 255)
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawPath(cardPath, borderPaint)
        }

        return output
    }
}
