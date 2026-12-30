package com.galaxymode.basicwidget

import android.content.Context
import android.graphics.*
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min

data class ReminderItem(
    val id: Long = System.currentTimeMillis(),
    val title: String = "",
    val notifyText: String = "",
    val triggerAtMs: Long = 0L,
    val notified: Boolean = false
)

data class ReminderFontPreset(
    val id: String,
    val title: String,
    val baseName: String
)

data class ReminderWidgetConfig(
    val items: List<ReminderItem> = emptyList(),
    val rectColor: Int = Color.WHITE,
    val glassAlpha: Float = 0.20f,
    val cornerRadiusDp: Float = 22f,
    val textColor: Int = Color.WHITE,
    val timeColor: Int = Color.WHITE,
    val countdownColor: Int = Color.parseColor("#CBD5E1"),
    val textFontId: String = "inter",
    val timeFontId: String = "inter",
    val textWeight: String = "regular",   // "thin", "regular", "bold"
    val timeWeight: String = "bold",      // "thin", "regular", "bold"
    val textItalic: Boolean = false,
    val timeItalic: Boolean = false
)

data class ResolvedReminderFont(
    val typeface: Typeface,
    val needsFakeBold: Boolean
)

object ReminderWidgetRenderer {

    private const val PREFS_NAME = "basic_reminder_widget"

    val FONT_PRESETS: List<ReminderFontPreset> = listOf(
        ReminderFontPreset("inter", "Интер", "sched_inter"),
        ReminderFontPreset("montserrat", "Монтсеррат", "sched_montserrat"),
        ReminderFontPreset("raleway", "Рэйлвей", "sched_raleway"),
        ReminderFontPreset("jost", "Футура", "sched_jost"),
        ReminderFontPreset("manrope", "Манроуп", "sched_manrope"),
        ReminderFontPreset("nunito", "Нунито", "sched_nunito"),
        ReminderFontPreset("comfortaa", "Сфера", "sched_comfortaa"),
        ReminderFontPreset("rubik", "Рубик", "sched_rubik"),
        ReminderFontPreset("oswald", "Узкий", "sched_oswald"),
        ReminderFontPreset("unbounded", "Монолит", "sched_unbounded"),
        ReminderFontPreset("exo2", "Техно", "sched_exo2"),
        ReminderFontPreset("jetbrains", "Код", "sched_jetbrains"),
        ReminderFontPreset("ibmplex", "Терминал", "sched_ibmplex"),
        ReminderFontPreset("firacode", "Фира", "sched_firacode"),
        ReminderFontPreset("russo", "Титан", "sched_russo"),
        ReminderFontPreset("cormorant", "Классика", "sched_cormorant"),
        ReminderFontPreset("playfair", "Глянец", "sched_playfair"),
        ReminderFontPreset("merriweather", "Журнал", "sched_merriweather"),
        ReminderFontPreset("lora", "Лора", "sched_lora"),
        ReminderFontPreset("philosopher", "Философ", "sched_philosopher"),
        ReminderFontPreset("bitter", "Брусок", "sched_bitter"),
        ReminderFontPreset("balsamiq", "Маркер", "sched_balsamiq"),
        ReminderFontPreset("caveat", "Рукопись", "sched_caveat"),
        ReminderFontPreset("marck", "Каллиграф", "sched_marck")
    )

    private val fontCache = mutableMapOf<String, ResolvedReminderFont>()

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun luminance(color: Int): Float {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    }

    fun saveConfig(context: Context, cfg: ReminderWidgetConfig) {
        val sorted = cfg.items.sortedBy { it.triggerAtMs }
        val arr = JSONArray()
        for (item in sorted) {
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("title", item.title)
            obj.put("notifyText", item.notifyText)
            obj.put("triggerAtMs", item.triggerAtMs)
            obj.put("notified", item.notified)
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("itemsJson", arr.toString())
            .putInt("rectColor", cfg.rectColor)
            .putFloat("glassAlpha", cfg.glassAlpha.coerceIn(0.06f, 0.80f))
            .putFloat("cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(4f, 36f))
            .putInt("textColor", cfg.textColor)
            .putInt("timeColor", cfg.timeColor)
            .putInt("countdownColor", cfg.countdownColor)
            .putString("textFontId", cfg.textFontId)
            .putString("timeFontId", cfg.timeFontId)
            .putString("textWeight", cfg.textWeight)
            .putString("timeWeight", cfg.timeWeight)
            .putBoolean("textItalic", cfg.textItalic)
            .putBoolean("timeItalic", cfg.timeItalic)
            .apply()
    }

    fun loadConfig(context: Context): ReminderWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = p.getString("itemsJson", null)
        val list = mutableListOf<ReminderItem>()
        if (!json.isNullOrBlank()) {
            try {
                val arr = JSONArray(json)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val triggerAt = obj.optLong("triggerAtMs", 0L)
                    if (triggerAt > 0L) {
                        list.add(
                            ReminderItem(
                                id = obj.optLong("id", triggerAt + i),
                                title = obj.optString("title", ""),
                                notifyText = obj.optString("notifyText", ""),
                                triggerAtMs = triggerAt,
                                notified = obj.optBoolean("notified", false)
                            )
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }

        return ReminderWidgetConfig(
            items = list.sortedBy { it.triggerAtMs },
            rectColor = p.getInt("rectColor", Color.WHITE),
            glassAlpha = p.getFloat("glassAlpha", 0.20f).coerceIn(0.06f, 0.80f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 22f).coerceIn(4f, 36f),
            textColor = p.getInt("textColor", Color.WHITE),
            timeColor = p.getInt("timeColor", Color.WHITE),
            countdownColor = p.getInt("countdownColor", Color.parseColor("#CBD5E1")),
            textFontId = p.getString("textFontId", "inter") ?: "inter",
            timeFontId = p.getString("timeFontId", "inter") ?: "inter",
            textWeight = p.getString("textWeight", "regular") ?: "regular",
            timeWeight = p.getString("timeWeight", "bold") ?: "bold",
            textItalic = p.getBoolean("textItalic", false),
            timeItalic = p.getBoolean("timeItalic", false)
        )
    }

    fun getNextUpcomingReminder(
        cfg: ReminderWidgetConfig,
        nowMs: Long = System.currentTimeMillis()
    ): ReminderItem? {
        return cfg.items
            .filter { !it.notified && it.triggerAtMs > nowMs }
            .minByOrNull { it.triggerAtMs }
    }

    fun formatEventTime(triggerAtMs: Long): String {
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(triggerAtMs))
    }

    fun formatEventDateLabel(triggerAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val targetCal = Calendar.getInstance().apply { timeInMillis = triggerAtMs }
        val tomorrowCal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, 1)
        }
        return when {
            nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
                nowCal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR) -> "Сегодня"
            tomorrowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
                tomorrowCal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR) -> "Завтра"
            else -> SimpleDateFormat("dd.MM", Locale.getDefault()).format(Date(triggerAtMs))
        }
    }

    fun formatTimeRemaining(triggerAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diffMs = triggerAtMs - nowMs
        if (diffMs <= 0L) return "сейчас"
        if (diffMs < 45_000L) return "менее 1 мин"

        val totalMin = ((diffMs + 30_000L) / 60_000L).coerceAtLeast(1L)
        val days = totalMin / (24L * 60L)
        val hours = (totalMin % (24L * 60L)) / 60L
        val mins = totalMin % 60L

        return when {
            days > 0L && hours > 0L -> "через ${days} д ${hours} ч"
            days > 0L -> "через ${days} д"
            hours > 0L && mins > 0L -> "через ${hours} ч ${mins} мин"
            hours > 0L -> "через ${hours} ч"
            else -> "через ${mins} мин"
        }
    }

    private fun tryLoadAssetFont(context: Context, fileName: String): Typeface? {
        return try {
            Typeface.createFromAsset(context.assets, "fonts/$fileName")
        } catch (_: Exception) {
            null
        }
    }

    fun resolveFont(context: Context, fontId: String, weight: String): ResolvedReminderFont {
        val key = "$fontId:$weight"
        fontCache[key]?.let { return it }

        val preset = FONT_PRESETS.find { it.id == fontId }
        val base = preset?.baseName ?: "sched_inter"

        val resolved = when (weight) {
            "thin" -> {
                val tf = tryLoadAssetFont(context, "${base}_light.ttf")
                    ?: tryLoadAssetFont(context, "${base}_regular.ttf")
                    ?: Typeface.create("sans-serif-thin", Typeface.NORMAL)
                ResolvedReminderFont(tf, needsFakeBold = false)
            }
            "bold" -> {
                val boldTf = tryLoadAssetFont(context, "${base}_bold.ttf")
                if (boldTf != null) {
                    ResolvedReminderFont(boldTf, needsFakeBold = false)
                } else {
                    val regTf = tryLoadAssetFont(context, "${base}_regular.ttf")
                    if (regTf != null) {
                        ResolvedReminderFont(regTf, needsFakeBold = true)
                    } else {
                        ResolvedReminderFont(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), needsFakeBold = false)
                    }
                }
            }
            else -> {
                val tf = tryLoadAssetFont(context, "${base}_regular.ttf")
                    ?: tryLoadAssetFont(context, "${base}_light.ttf")
                    ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                ResolvedReminderFont(tf, needsFakeBold = false)
            }
        }

        fontCache[key] = resolved
        return resolved
    }

    private fun buildTextPaint(
        context: Context,
        fontId: String,
        weight: String,
        italic: Boolean,
        color: Int,
        sizePx: Float,
        align: Paint.Align
    ): TextPaint {
        val resolved = resolveFont(context, fontId, weight)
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
                    (sizePx * 0.08f).coerceIn(1.2f, 3.5f),
                    0f,
                    (sizePx * 0.04f).coerceIn(0.8f, 2f),
                    Color.argb(105, 0, 0, 0)
                )
            }
        }
    }

    private fun drawTitleBlock(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        left: Float,
        centerY: Float,
        maxWidth: Int,
        maxLines: Int
    ) {
        val safeWidth = maxWidth.coerceAtLeast(32)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            val topY = centerY - layout.height / 2f
            canvas.save()
            canvas.translate(left, topY)
            layout.draw(canvas)
            canvas.restore()
        } else {
            val fitted = TextUtils.ellipsize(text, paint, safeWidth.toFloat(), TextUtils.TruncateAt.END).toString()
            val fm = paint.fontMetrics
            val baseline = centerY - (fm.ascent + fm.descent) / 2f
            canvas.drawText(fitted, left, baseline, paint)
        }
    }

    fun render(
        context: Context,
        width: Int,
        height: Int,
        cfg: ReminderWidgetConfig,
        radiusScale: Float = 1f,
        nowMs: Long = System.currentTimeMillis()
    ): Bitmap {
        val w = width.coerceAtLeast(240)
        val h = height.coerceAtLeast(110)
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val density = context.resources.displayMetrics.density
        val inset = (min(w, h) * 0.045f).coerceIn(6f, 14f)
        val cardRect = RectF(inset, inset, w - inset, h - inset)
        val radius = (cfg.cornerRadiusDp * density * radiusScale)
            .coerceIn(4f, min(cardRect.width(), cardRect.height()) * 0.45f)
        val cardPath = Path().apply {
            addRoundRect(cardRect, radius, radius, Path.Direction.CW)
        }

        // 1. Мягкая парящая тень под стеклом
        val shadowLayer = canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(72, 0, 0, 0)
            maskFilter = BlurMaskFilter((inset * 0.9f).coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL)
        }
        val shadowRect = RectF(cardRect).apply { offset(0f, inset * 0.28f) }
        canvas.drawRoundRect(shadowRect, radius, radius, shadowPaint)
        val cutShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.BLACK
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        }
        canvas.drawPath(cardPath, cutShadowPaint)
        canvas.restoreToCount(shadowLayer)

        // 2. Полупрозрачное тело плавающего стекла
        val topAlpha = (cfg.glassAlpha * 1.15f).coerceIn(0.06f, 0.88f)
        val bottomAlpha = (cfg.glassAlpha * 0.72f).coerceIn(0.04f, 0.75f)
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
                Color.argb(44, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(sheenRect, sheenPaint)

        // 4. Содержимое окна напоминания
        val padX = (cardRect.width() * 0.075f).coerceIn(14f, 36f)
        val padY = (cardRect.height() * 0.12f).coerceIn(10f, 24f)
        val innerLeft = cardRect.left + padX
        val innerRight = cardRect.right - padX
        val innerW = (innerRight - innerLeft).coerceAtLeast(80f)
        val innerH = (cardRect.height() - padY * 2f).coerceAtLeast(44f)
        val centerY = cardRect.centerY()

        val nextItem = getNextUpcomingReminder(cfg, nowMs)

        if (nextItem == null) {
            val emptySize = min(innerH * 0.34f, innerW * 0.075f).coerceIn(13f, 30f)
            val emptyPaint = buildTextPaint(
                context = context,
                fontId = cfg.textFontId,
                weight = cfg.textWeight,
                italic = cfg.textItalic,
                color = cfg.textColor.withAlpha(0.88f),
                sizePx = emptySize,
                align = Paint.Align.CENTER
            )
            val fm = emptyPaint.fontMetrics
            val baseline = centerY - (fm.ascent + fm.descent) / 2f
            canvas.drawText("Напоминаний не найдено", cardRect.centerX(), baseline, emptyPaint)
        } else {
            val timeStr = formatEventTime(nextItem.triggerAtMs)
            val remainingStr = formatTimeRemaining(nextItem.triggerAtMs, nowMs)
            val titleStr = nextItem.title.trim().ifEmpty { "Напоминание" }

            val timeSize = min(innerH * 0.42f, innerW * 0.115f).coerceIn(14f, 44f)
            val remainingSize = (timeSize * 0.48f).coerceIn(10f, 22f)
            val titleSize = min(innerH * 0.36f, innerW * 0.095f).coerceIn(13f, 36f)

            val timePaint = buildTextPaint(
                context = context,
                fontId = cfg.timeFontId,
                weight = cfg.timeWeight,
                italic = cfg.timeItalic,
                color = cfg.timeColor,
                sizePx = timeSize,
                align = Paint.Align.RIGHT
            )
            val remainingPaint = buildTextPaint(
                context = context,
                fontId = cfg.timeFontId,
                weight = if (cfg.timeWeight == "bold") "regular" else cfg.timeWeight,
                italic = cfg.timeItalic,
                color = cfg.countdownColor,
                sizePx = remainingSize,
                align = Paint.Align.RIGHT
            )
            val titlePaint = buildTextPaint(
                context = context,
                fontId = cfg.textFontId,
                weight = cfg.textWeight,
                italic = cfg.textItalic,
                color = cfg.textColor,
                sizePx = titleSize,
                align = Paint.Align.LEFT
            )

            // Измеряем правый блок (время сверху, остаток времени чуть ниже)
            val timeW = timePaint.measureText(timeStr)
            val remW = remainingPaint.measureText(remainingStr)
            val rightBlockW = maxOf(timeW, remW).coerceAtMost(innerW * 0.48f)
            val gapPx = (innerW * 0.055f).coerceIn(12f, 28f)

            val timeFm = timePaint.fontMetrics
            val remFm = remainingPaint.fontMetrics
            val timeH = timeFm.descent - timeFm.ascent
            val remH = remFm.descent - remFm.ascent
            val lineGap = (timeSize * 0.12f).coerceIn(2f, 8f)
            val totalRightH = timeH + lineGap + remH

            val rightTop = centerY - totalRightH / 2f
            val timeBaseline = rightTop - timeFm.ascent
            val remBaseline = rightTop + timeH + lineGap - remFm.ascent

            canvas.drawText(timeStr, innerRight, timeBaseline, timePaint)
            canvas.drawText(remainingStr, innerRight, remBaseline, remainingPaint)

            // Левый блок — название события
            val maxTitleW = (innerW - rightBlockW - gapPx).toInt().coerceAtLeast(48)
            val maxTitleLines = if (innerH >= titleSize * 2.5f) 2 else 1
            drawTitleBlock(
                canvas = canvas,
                text = titleStr,
                paint = titlePaint,
                left = innerLeft,
                centerY = centerY,
                maxWidth = maxTitleW,
                maxLines = maxTitleLines
            )
        }

        canvas.restore()

        // 5. Тонкая стеклянная окантовка по периметру
        val borderWidth = (1.6f * density * radiusScale).coerceIn(1.2f, 2.6f)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = borderWidth
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                intArrayOf(
                    Color.argb(145, 255, 255, 255),
                    Color.argb(42, 255, 255, 255),
                    Color.argb(85, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(cardPath, borderPaint)

        return output
    }
}
