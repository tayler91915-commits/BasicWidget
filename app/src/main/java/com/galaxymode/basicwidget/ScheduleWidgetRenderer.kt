package com.galaxymode.basicwidget

import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.min

data class ScheduleItem(
    val title: String = "",
    val time: String = ""
)

data class ScheduleFontPreset(
    val id: String,
    val title: String,
    val baseName: String,
    val hasLight: Boolean = true
)

data class ScheduleWidgetConfig(
    val weeklyItems: Map<Int, List<ScheduleItem>> = ScheduleWidgetRenderer.defaultWeeklyItems(),
    val rectColor: Int = Color.WHITE,
    val glassAlpha: Float = 0.20f,
    val cornerRadiusDp: Float = 20f,
    val textColor: Int = Color.WHITE,
    val timeColor: Int = Color.parseColor("#CBD5E1"),
    val textFontId: String = "inter",
    val timeFontId: String = "inter",
    val textWeight: String = "regular",   // "thin", "regular", "bold"
    val timeWeight: String = "bold",      // "thin", "regular", "bold"
    val textItalic: Boolean = false,
    val timeItalic: Boolean = false,
    val showDividers: Boolean = true
) {
    fun itemsForDay(dayIndex: Int): List<ScheduleItem> {
        val safeDay = dayIndex.coerceIn(0, 6)
        return weeklyItems[safeDay].orEmpty().ifEmpty { listOf(ScheduleItem("", "")) }
    }

    fun withDayItems(dayIndex: Int, newItems: List<ScheduleItem>): ScheduleWidgetConfig {
        val safeDay = dayIndex.coerceIn(0, 6)
        val updated = weeklyItems.toMutableMap()
        updated[safeDay] = newItems
            .take(ScheduleWidgetRenderer.MAX_ITEMS)
            .ifEmpty { listOf(ScheduleItem("", "")) }
        return copy(weeklyItems = updated)
    }
}

data class ResolvedScheduleFont(
    val typeface: Typeface,
    val needsFakeBold: Boolean
)

object ScheduleWidgetRenderer {

    const val MAX_ITEMS = 15
    private const val PREFS_NAME = "basic_schedule_widget"

    val DAYS_SHORT: List<String> = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    val DAYS_FULL: List<String> = listOf(
        "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"
    )

    val FONT_PRESETS: List<ScheduleFontPreset> = listOf(
        ScheduleFontPreset("inter", "Интер", "sched_inter", hasLight = true),
        ScheduleFontPreset("montserrat", "Монтсеррат", "sched_montserrat", hasLight = true),
        ScheduleFontPreset("raleway", "Рэйлвей", "sched_raleway", hasLight = true),
        ScheduleFontPreset("jost", "Футура", "sched_jost", hasLight = true),
        ScheduleFontPreset("manrope", "Манроуп", "sched_manrope", hasLight = true),
        ScheduleFontPreset("nunito", "Нунито", "sched_nunito", hasLight = true),
        ScheduleFontPreset("comfortaa", "Сфера", "sched_comfortaa", hasLight = true),
        ScheduleFontPreset("rubik", "Рубик", "sched_rubik", hasLight = true),
        ScheduleFontPreset("oswald", "Узкий", "sched_oswald", hasLight = true),
        ScheduleFontPreset("unbounded", "Монолит", "sched_unbounded", hasLight = true),
        ScheduleFontPreset("exo2", "Техно", "sched_exo2", hasLight = true),
        ScheduleFontPreset("jetbrains", "Код", "sched_jetbrains", hasLight = true),
        ScheduleFontPreset("ibmplex", "Терминал", "sched_ibmplex", hasLight = true),
        ScheduleFontPreset("cormorant", "Классика", "sched_cormorant", hasLight = true),
        ScheduleFontPreset("playfair", "Глянец", "sched_playfair", hasLight = false),
        ScheduleFontPreset("merriweather", "Журнал", "sched_merriweather", hasLight = true),
        ScheduleFontPreset("bitter", "Брусок", "sched_bitter", hasLight = true),
        ScheduleFontPreset("caveat", "Рукопись", "sched_caveat", hasLight = false)
    )

    private val fontCache = mutableMapOf<String, ResolvedScheduleFont>()

    fun defaultWeeklyItems(): Map<Int, List<ScheduleItem>> {
        return (0..6).associateWith { listOf(ScheduleItem("", "")) }
    }

    fun getCurrentDayIndex(): Int {
        return when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }
    }

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun luminance(color: Int): Float {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    }

    fun saveConfig(context: Context, cfg: ScheduleWidgetConfig) {
        val weeklyObj = JSONObject()
        for (day in 0..6) {
            val dayItems = cfg.itemsForDay(day).take(MAX_ITEMS)
            val arr = JSONArray()
            for (item in dayItems) {
                val obj = JSONObject()
                obj.put("title", item.title)
                obj.put("time", item.time)
                arr.put(obj)
            }
            weeklyObj.put(day.toString(), arr)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("weeklyItemsJson", weeklyObj.toString())
            .putInt("rectColor", cfg.rectColor)
            .putFloat("glassAlpha", cfg.glassAlpha.coerceIn(0.06f, 0.80f))
            .putFloat("cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(4f, 36f))
            .putInt("textColor", cfg.textColor)
            .putInt("timeColor", cfg.timeColor)
            .putString("textFontId", cfg.textFontId)
            .putString("timeFontId", cfg.timeFontId)
            .putString("textWeight", cfg.textWeight)
            .putString("timeWeight", cfg.timeWeight)
            .putBoolean("textItalic", cfg.textItalic)
            .putBoolean("timeItalic", cfg.timeItalic)
            .putBoolean("showDividers", cfg.showDividers)
            .apply()
    }

    private fun parseItemsArray(arr: JSONArray?): List<ScheduleItem> {
        if (arr == null) return listOf(ScheduleItem("", ""))
        val result = mutableListOf<ScheduleItem>()
        for (i in 0 until min(arr.length(), MAX_ITEMS)) {
            val obj = arr.optJSONObject(i) ?: continue
            result.add(
                ScheduleItem(
                    title = obj.optString("title", ""),
                    time = obj.optString("time", "")
                )
            )
        }
        return result.ifEmpty { listOf(ScheduleItem("", "")) }
    }

    fun loadConfig(context: Context): ScheduleWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val weeklyMap = defaultWeeklyItems().toMutableMap()
        val weeklyJson = p.getString("weeklyItemsJson", null)

        if (!weeklyJson.isNullOrBlank()) {
            try {
                val root = JSONObject(weeklyJson)
                for (day in 0..6) {
                    weeklyMap[day] = parseItemsArray(root.optJSONArray(day.toString()))
                }
            } catch (_: Exception) {
            }
        } else {
            // Перенос расписания из старой версии в сегодняшний день
            val legacyJson = p.getString("itemsJson", null)
            if (!legacyJson.isNullOrBlank()) {
                try {
                    val legacyItems = parseItemsArray(JSONArray(legacyJson))
                    weeklyMap[getCurrentDayIndex()] = legacyItems
                } catch (_: Exception) {
                }
            }
        }

        return ScheduleWidgetConfig(
            weeklyItems = weeklyMap,
            rectColor = p.getInt("rectColor", Color.WHITE),
            glassAlpha = p.getFloat("glassAlpha", 0.20f).coerceIn(0.06f, 0.80f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 20f).coerceIn(4f, 36f),
            textColor = p.getInt("textColor", Color.WHITE),
            timeColor = p.getInt("timeColor", Color.parseColor("#CBD5E1")),
            textFontId = p.getString("textFontId", "inter") ?: "inter",
            timeFontId = p.getString("timeFontId", "inter") ?: "inter",
            textWeight = p.getString("textWeight", "regular") ?: "regular",
            timeWeight = p.getString("timeWeight", "bold") ?: "bold",
            textItalic = p.getBoolean("textItalic", false),
            timeItalic = p.getBoolean("timeItalic", false),
            showDividers = p.getBoolean("showDividers", true)
        )
    }

    private fun tryLoadAssetFont(context: Context, fileName: String): Typeface? {
        return try {
            Typeface.createFromAsset(context.assets, "fonts/$fileName")
        } catch (_: Exception) {
            null
        }
    }

    fun resolveFont(context: Context, fontId: String, weight: String): ResolvedScheduleFont {
        val key = "$fontId:$weight"
        fontCache[key]?.let { return it }

        val preset = FONT_PRESETS.find { it.id == fontId }
        val base = preset?.baseName ?: "sched_inter"

        val resolved = when (weight) {
            "thin" -> {
                val tf = tryLoadAssetFont(context, "${base}_light.ttf")
                    ?: tryLoadAssetFont(context, "${base}_regular.ttf")
                    ?: Typeface.create("sans-serif-thin", Typeface.NORMAL)
                ResolvedScheduleFont(tf, needsFakeBold = false)
            }
            "bold" -> {
                val boldTf = tryLoadAssetFont(context, "${base}_bold.ttf")
                if (boldTf != null) {
                    ResolvedScheduleFont(boldTf, needsFakeBold = false)
                } else {
                    val regTf = tryLoadAssetFont(context, "${base}_regular.ttf")
                    if (regTf != null) {
                        ResolvedScheduleFont(regTf, needsFakeBold = true)
                    } else {
                        ResolvedScheduleFont(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), needsFakeBold = false)
                    }
                }
            }
            else -> {
                val tf = tryLoadAssetFont(context, "${base}_regular.ttf")
                    ?: tryLoadAssetFont(context, "${base}_light.ttf")
                    ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                ResolvedScheduleFont(tf, needsFakeBold = false)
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
    ): Paint {
        val resolved = resolveFont(context, fontId, weight)
        val isLightColor = luminance(color) > 0.45f
        return Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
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

    fun render(
        context: Context,
        width: Int,
        height: Int,
        cfg: ScheduleWidgetConfig,
        radiusScale: Float = 1f,
        dayIndex: Int = getCurrentDayIndex()
    ): Bitmap {
        val w = width.coerceAtLeast(240)
        val h = height.coerceAtLeast(160)
        val safeDay = dayIndex.coerceIn(0, 6)
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val density = context.resources.displayMetrics.density
        val inset = (min(w, h) * 0.028f).coerceIn(6f, 14f)
        val cardRect = RectF(inset, inset, w - inset, h - inset)
        val radius = (cfg.cornerRadiusDp * density * radiusScale)
            .coerceIn(4f, min(cardRect.width(), cardRect.height()) * 0.35f)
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

        // 2. Полупрозрачное тело плавающего стекла с диагональным переливом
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
            cardRect.top + cardRect.height() * 0.48f
        )
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                sheenRect.left, sheenRect.top, sheenRect.left, sheenRect.bottom,
                Color.argb(42, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(sheenRect, sheenPaint)

        // 4. События и время для выбранного / текущего дня недели
        val padX = (cardRect.width() * 0.065f).coerceIn(14f, 34f)
        val padY = (cardRect.height() * 0.065f).coerceIn(10f, 26f)
        val innerLeft = cardRect.left + padX
        val innerRight = cardRect.right - padX
        val innerTop = cardRect.top + padY
        val innerBottom = cardRect.bottom - padY
        val innerW = (innerRight - innerLeft).coerceAtLeast(60f)
        val innerH = (innerBottom - innerTop).coerceAtLeast(40f)

        val activeItems = cfg.itemsForDay(safeDay)
            .take(MAX_ITEMS)
            .filter { it.title.isNotBlank() || it.time.isNotBlank() }

        if (activeItems.isEmpty()) {
            val emptyTitleSize = (min(innerW, innerH) * 0.12f).coerceIn(13f, 28f)
            val emptySubSize = (emptyTitleSize * 0.65f).coerceIn(10f, 18f)
            val emptyTitlePaint = buildTextPaint(
                context, cfg.textFontId, cfg.textWeight, cfg.textItalic,
                cfg.textColor.withAlpha(0.92f), emptyTitleSize, Paint.Align.CENTER
            )
            val emptySubPaint = buildTextPaint(
                context, cfg.timeFontId, "regular", false,
                cfg.timeColor.withAlpha(0.75f), emptySubSize, Paint.Align.CENTER
            )
            val cx = cardRect.centerX()
            val cy = cardRect.centerY()
            canvas.drawText(DAYS_FULL[safeDay], cx, cy - emptySubSize * 0.35f, emptyTitlePaint)
            canvas.drawText("Нет событий · нажмите, чтобы добавить", cx, cy + emptySubSize * 1.25f, emptySubPaint)
        } else {
            val count = activeItems.size
            val rowH = innerH / count.toFloat()
            val maxFontByHeight = rowH * 0.56f
            val maxFontByWidth = innerW * 0.075f
            val baseSize = min(maxFontByHeight, maxFontByWidth).coerceIn(10f, 32f)
            val titleSize = baseSize
            val timeSize = (baseSize * 0.94f).coerceAtLeast(9.5f)

            val titlePaint = buildTextPaint(
                context, cfg.textFontId, cfg.textWeight, cfg.textItalic,
                cfg.textColor, titleSize, Paint.Align.LEFT
            )
            val timePaint = buildTextPaint(
                context, cfg.timeFontId, cfg.timeWeight, cfg.timeItalic,
                cfg.timeColor, timeSize, Paint.Align.RIGHT
            )

            val titleTextPaint = TextPaint(titlePaint)
            val titleFm = titlePaint.fontMetrics
            val timeFm = timePaint.fontMetrics
            val gapPx = (innerW * 0.045f).coerceIn(10f, 24f)

            val isDarkCard = luminance(cfg.rectColor) < 0.35f
            val dividerColor = if (isDarkCard) {
                Color.argb(34, 255, 255, 255)
            } else {
                Color.argb(46, 255, 255, 255)
            }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = dividerColor
                strokeWidth = (1f * radiusScale).coerceIn(0.8f, 1.5f)
            }

            for (i in activeItems.indices) {
                val item = activeItems[i]
                val rowTop = innerTop + i * rowH
                val rowCenterY = rowTop + rowH / 2f

                val timeStr = item.time.trim()
                val titleStr = item.title.trim()

                val timeW = if (timeStr.isNotEmpty()) {
                    timePaint.measureText(timeStr).coerceAtMost(innerW * 0.42f)
                } else {
                    0f
                }

                if (timeStr.isNotEmpty()) {
                    val timeBaselineY = rowCenterY - (timeFm.ascent + timeFm.descent) / 2f
                    canvas.drawText(timeStr, innerRight, timeBaselineY, timePaint)
                }

                if (titleStr.isNotEmpty()) {
                    val maxTitleW = (innerW - timeW - if (timeW > 0f) gapPx else 0f).coerceAtLeast(24f)
                    val fittedTitle = TextUtils.ellipsize(
                        titleStr,
                        titleTextPaint,
                        maxTitleW,
                        TextUtils.TruncateAt.END
                    ).toString()
                    val titleBaselineY = rowCenterY - (titleFm.ascent + titleFm.descent) / 2f
                    canvas.drawText(fittedTitle, innerLeft, titleBaselineY, titlePaint)
                }

                if (cfg.showDividers && i < count - 1) {
                    val divY = rowTop + rowH
                    canvas.drawLine(innerLeft, divY, innerRight, divY, dividerPaint)
                }
            }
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
