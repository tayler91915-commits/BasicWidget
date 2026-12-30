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
    val showDividers: Boolean = true,
    val highlightActive: Boolean = true,
    val accentColor: Int = Color.parseColor("#34D399")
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

private enum class RowTimeState {
    NORMAL, PAST, ACTIVE, NEXT
}

private data class ParsedTimeRange(
    val startMin: Int,
    val endMin: Int
)

object ScheduleWidgetRenderer {

    const val MAX_ITEMS = 15
    private const val PREFS_NAME = "basic_schedule_widget"
    private val TIME_REGEX = Regex("""(\d{1,2})\s*[:.]\s*(\d{2})""")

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
        ScheduleFontPreset("firacode", "Фира", "sched_firacode", hasLight = true),
        ScheduleFontPreset("russo", "Титан", "sched_russo", hasLight = false),
        ScheduleFontPreset("cormorant", "Классика", "sched_cormorant", hasLight = true),
        ScheduleFontPreset("playfair", "Глянец", "sched_playfair", hasLight = false),
        ScheduleFontPreset("merriweather", "Журнал", "sched_merriweather", hasLight = true),
        ScheduleFontPreset("lora", "Лора", "sched_lora", hasLight = false),
        ScheduleFontPreset("philosopher", "Философ", "sched_philosopher", hasLight = false),
        ScheduleFontPreset("bitter", "Брусок", "sched_bitter", hasLight = true),
        ScheduleFontPreset("balsamiq", "Маркер", "sched_balsamiq", hasLight = false),
        ScheduleFontPreset("caveat", "Рукопись", "sched_caveat", hasLight = false),
        ScheduleFontPreset("marck", "Каллиграф", "sched_marck", hasLight = false)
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

    private fun parseTimeRanges(items: List<ScheduleItem>): List<ParsedTimeRange?> {
        val rawStartsEnds = items.map { item ->
            val matches = TIME_REGEX.findAll(item.time).toList()
            if (matches.isEmpty()) {
                null
            } else {
                val h1 = matches[0].groupValues[1].toIntOrNull()
                val m1 = matches[0].groupValues[2].toIntOrNull()
                if (h1 == null || m1 == null || h1 !in 0..23 || m1 !in 0..59) {
                    null
                } else {
                    val start = h1 * 60 + m1
                    val explicitEnd = if (matches.size >= 2) {
                        val h2 = matches[1].groupValues[1].toIntOrNull()
                        val m2 = matches[1].groupValues[2].toIntOrNull()
                        if (h2 != null && m2 != null && h2 in 0..23 && m2 in 0..59) {
                            val e = h2 * 60 + m2
                            if (e > start) e else null
                        } else null
                    } else null
                    start to explicitEnd
                }
            }
        }

        return rawStartsEnds.mapIndexed { idx, pair ->
            if (pair == null) {
                null
            } else {
                val (start, explicitEnd) = pair
                val end = if (explicitEnd != null) {
                    explicitEnd
                } else {
                    var nextStart: Int? = null
                    for (j in (idx + 1) until rawStartsEnds.size) {
                        val cand = rawStartsEnds[j]?.first
                        if (cand != null && cand > start) {
                            nextStart = cand
                            break
                        }
                    }
                    val inferred = nextStart?.coerceAtMost(start + 60) ?: (start + 45)
                    inferred.coerceIn(start + 1, 24 * 60)
                }
                ParsedTimeRange(start, end)
            }
        }
    }

    private fun computeRowStates(
        items: List<ScheduleItem>,
        nowMin: Int
    ): List<RowTimeState> {
        val ranges = parseTimeRanges(items)
        val states = MutableList(items.size) { RowTimeState.NORMAL }
        var hasActive = false

        for (i in items.indices) {
            val r = ranges[i] ?: continue
            when {
                nowMin in r.startMin until r.endMin -> {
                    states[i] = RowTimeState.ACTIVE
                    hasActive = true
                }
                nowMin >= r.endMin -> {
                    states[i] = RowTimeState.PAST
                }
            }
        }

        if (!hasActive) {
            var bestNextIdx = -1
            var bestStart = Int.MAX_VALUE
            for (i in items.indices) {
                val r = ranges[i] ?: continue
                if (r.startMin > nowMin && r.startMin < bestStart) {
                    bestStart = r.startMin
                    bestNextIdx = i
                }
            }
            if (bestNextIdx >= 0) {
                states[bestNextIdx] = RowTimeState.NEXT
            }
        }

        return states
    }

    fun getNextHighlightTransitionMs(
        cfg: ScheduleWidgetConfig,
        now: Calendar = Calendar.getInstance()
    ): Long? {
        if (!cfg.highlightActive) return null
        val todayItems = cfg.itemsForDay(getCurrentDayIndex())
            .take(MAX_ITEMS)
            .filter { it.title.isNotBlank() || it.time.isNotBlank() }
        if (todayItems.isEmpty()) return null

        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val ranges = parseTimeRanges(todayItems)

        var earliestMin = Int.MAX_VALUE
        for (r in ranges) {
            if (r == null) continue
            if (r.startMin > nowMin && r.startMin < earliestMin) earliestMin = r.startMin
            if (r.endMin in (nowMin + 1) until 24 * 60 && r.endMin < earliestMin) earliestMin = r.endMin
        }
        if (earliestMin == Int.MAX_VALUE) return null

        return Calendar.getInstance().apply {
            timeInMillis = now.timeInMillis
            set(Calendar.HOUR_OF_DAY, earliestMin / 60)
            set(Calendar.MINUTE, earliestMin % 60)
            set(Calendar.SECOND, 1)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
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
            .putBoolean("highlightActive", cfg.highlightActive)
            .putInt("accentColor", cfg.accentColor)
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
            showDividers = p.getBoolean("showDividers", true),
            highlightActive = p.getBoolean("highlightActive", true),
            accentColor = p.getInt("accentColor", Color.parseColor("#34D399"))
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
                    (sizePx * 0.08f).coerceIn(1.2f, 3.0f),
                    0f,
                    (sizePx * 0.04f).coerceIn(0.8f, 2.0f),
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
        val inset = (min(w, h) * 0.028f).coerceIn(5f, 12f)
        val cardRect = RectF(inset, inset, w - inset, h - inset)
        val radius = (cfg.cornerRadiusDp * density * radiusScale)
            .coerceIn(4f, min(cardRect.width(), cardRect.height()) * 0.35f)
        val cardPath = Path().apply {
            addRoundRect(cardRect, radius, radius, Path.Direction.CW)
        }

        // 1. Мягкая парящая тень (без saveLayer/BlurMaskFilter — стабильно на One UI)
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
            val isToday = safeDay == getCurrentDayIndex()
            val nowCal = Calendar.getInstance()
            val nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
            val rowStates = if (cfg.highlightActive && isToday) {
                computeRowStates(activeItems, nowMin)
            } else {
                List(activeItems.size) { RowTimeState.NORMAL }
            }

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

            val titleFm = titlePaint.fontMetrics
            val timeFm = timePaint.fontMetrics
            val gapPx = (innerW * 0.045f).coerceIn(10f, 24f)

            val isDarkCard = luminance(cfg.rectColor) < 0.35f
            val dividerColor = if (isDarkCard) Color.argb(34, 255, 255, 255) else Color.argb(46, 255, 255, 255)
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = dividerColor
                strokeWidth = (1f * radiusScale).coerceIn(0.8f, 1.5f)
            }

            val highlightBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = cfg.accentColor.withAlpha(0.22f)
            }
            val highlightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (1.1f * radiusScale).coerceIn(0.8f, 1.6f)
                color = cfg.accentColor.withAlpha(0.55f)
            }
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = cfg.accentColor
            }
            val dotRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (1.4f * radiusScale).coerceIn(1f, 2f)
                color = cfg.accentColor
            }

            for (i in activeItems.indices) {
                val item = activeItems[i]
                val state = rowStates[i]
                val rowTop = innerTop + i * rowH
                val rowCenterY = rowTop + rowH / 2f

                val rowPadX = (padX * 0.35f).coerceIn(4f, 10f)
                if (state == RowTimeState.ACTIVE) {
                    val pillMarginY = (rowH * 0.08f).coerceIn(1.5f, 5f)
                    val pillRect = RectF(
                        innerLeft - rowPadX,
                        rowTop + pillMarginY,
                        innerRight + rowPadX,
                        rowTop + rowH - pillMarginY
                    )
                    val pillR = (rowH * 0.28f).coerceIn(6f, 14f)
                    canvas.drawRoundRect(pillRect, pillR, pillR, highlightBgPaint)
                    canvas.drawRoundRect(pillRect, pillR, pillR, highlightStrokePaint)
                }

                val alphaMult = when (state) {
                    RowTimeState.PAST -> 0.45f
                    else -> 1.0f
                }
                val currentTitleColor = cfg.textColor.withAlpha(alphaMult)
                val currentTimeColor = when (state) {
                    RowTimeState.ACTIVE -> cfg.accentColor
                    RowTimeState.NEXT -> cfg.accentColor.withAlpha(0.92f)
                    else -> cfg.timeColor.withAlpha(alphaMult)
                }
                titlePaint.color = currentTitleColor
                timePaint.color = currentTimeColor

                val dotRadius = (titleSize * 0.20f).coerceIn(2.6f, 5.2f)
                val hasDot = state == RowTimeState.ACTIVE || state == RowTimeState.NEXT
                val textStartX = if (hasDot) {
                    val dotCx = innerLeft + dotRadius
                    if (state == RowTimeState.ACTIVE) {
                        canvas.drawCircle(dotCx, rowCenterY, dotRadius, dotPaint)
                    } else {
                        canvas.drawCircle(dotCx, rowCenterY, dotRadius * 0.85f, dotRingPaint)
                    }
                    innerLeft + dotRadius * 2f + (titleSize * 0.38f).coerceIn(5f, 11f)
                } else {
                    innerLeft
                }

                val timeStr = item.time.trim()
                val titleStr = item.title.trim()

                val timeW = if (timeStr.isNotEmpty()) {
                    timePaint.measureText(timeStr).coerceAtMost(innerW * 0.44f)
                } else {
                    0f
                }

                if (timeStr.isNotEmpty()) {
                    val timeBaselineY = rowCenterY - (timeFm.ascent + timeFm.descent) / 2f
                    canvas.drawText(timeStr, innerRight, timeBaselineY, timePaint)
                }

                if (titleStr.isNotEmpty()) {
                    val maxTitleW = (innerRight - textStartX - timeW - if (timeW > 0f) gapPx else 0f).coerceAtLeast(24f)
                    val fittedTitle = TextUtils.ellipsize(
                        titleStr,
                        TextPaint(titlePaint),
                        maxTitleW,
                        TextUtils.TruncateAt.END
                    ).toString()
                    val titleBaselineY = rowCenterY - (titleFm.ascent + titleFm.descent) / 2f
                    canvas.drawText(fittedTitle, textStartX, titleBaselineY, titlePaint)
                }

                if (cfg.showDividers && i < count - 1 && state != RowTimeState.ACTIVE && rowStates[i + 1] != RowTimeState.ACTIVE) {
                    val divY = rowTop + rowH
                    canvas.drawLine(innerLeft, divY, innerRight, divY, dividerPaint)
                }
            }
        }
        canvas.restore()

        // 5. Тонкая стеклянная окантовка по периметру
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

        return output
    }
}
