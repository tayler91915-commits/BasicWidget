package com.galaxymode.basicwidget

import android.content.Context
import android.graphics.*
import java.util.Calendar
import kotlin.math.min

data class CalendarWidgetConfig(
    val monthOffset: Int = 0,
    val rectColor: Int = Color.WHITE,
    val glassAlpha: Float = 0.20f,
    val cornerRadiusDp: Float = 20f,
    val textColor: Int = Color.WHITE,
    val weekendColor: Int = Color.parseColor("#FF4554"),
    val accentColor: Int = Color.parseColor("#38BDF8"),
    val fontId: String = "inter",
    val fontWeight: String = "regular", // "thin", "regular", "bold"
    val fontItalic: Boolean = false,
    val showReminderDots: Boolean = true,
    val showOtherMonthDays: Boolean = true
)

object CalendarWidgetRenderer {

    const val OUTER_PADDING_DP = 4f
    const val HEADER_HEIGHT_DP = 36f
    const val NAV_BTN_WIDTH_DP = 44f
    private const val PREFS_NAME = "basic_calendar_widget"

    private val MONTHS_RU = arrayOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
    )
    private val DAYS_HEADER = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun luminance(color: Int): Float {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    }

    fun getTargetMonthCalendar(monthOffset: Int): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, monthOffset)
        }
    }

    fun formatMonthTitle(cal: Calendar): String {
        val monthIdx = cal.get(Calendar.MONTH).coerceIn(0, 11)
        val year = cal.get(Calendar.YEAR)
        return "${MONTHS_RU[monthIdx]} $year"
    }

    fun saveConfig(context: Context, cfg: CalendarWidgetConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt("monthOffset", cfg.monthOffset.coerceIn(-120, 120))
            .putInt("rectColor", cfg.rectColor)
            .putFloat("glassAlpha", cfg.glassAlpha.coerceIn(0.06f, 0.80f))
            .putFloat("cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(4f, 36f))
            .putInt("textColor", cfg.textColor)
            .putInt("weekendColor", cfg.weekendColor)
            .putInt("accentColor", cfg.accentColor)
            .putString("fontId", cfg.fontId)
            .putString("fontWeight", cfg.fontWeight)
            .putBoolean("fontItalic", cfg.fontItalic)
            .putBoolean("showReminderDots", cfg.showReminderDots)
            .putBoolean("showOtherMonthDays", cfg.showOtherMonthDays)
            .apply()
    }

    fun loadConfig(context: Context): CalendarWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return CalendarWidgetConfig(
            monthOffset = p.getInt("monthOffset", 0).coerceIn(-120, 120),
            rectColor = p.getInt("rectColor", Color.WHITE),
            glassAlpha = p.getFloat("glassAlpha", 0.20f).coerceIn(0.06f, 0.80f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 20f).coerceIn(4f, 36f),
            textColor = p.getInt("textColor", Color.WHITE),
            weekendColor = p.getInt("weekendColor", Color.parseColor("#FF4554")),
            accentColor = p.getInt("accentColor", Color.parseColor("#38BDF8")),
            fontId = p.getString("fontId", "inter") ?: "inter",
            fontWeight = p.getString("fontWeight", "regular") ?: "regular",
            fontItalic = p.getBoolean("fontItalic", false),
            showReminderDots = p.getBoolean("showReminderDots", true),
            showOtherMonthDays = p.getBoolean("showOtherMonthDays", true)
        )
    }

    fun shiftMonth(context: Context, delta: Int): CalendarWidgetConfig {
        val cfg = loadConfig(context)
        val updated = cfg.copy(monthOffset = (cfg.monthOffset + delta).coerceIn(-120, 120))
        saveConfig(context, updated)
        return updated
    }

    fun resetToCurrentMonth(context: Context): CalendarWidgetConfig {
        val cfg = loadConfig(context)
        val updated = cfg.copy(monthOffset = 0)
        saveConfig(context, updated)
        return updated
    }

    private fun collectReminderDays(context: Context, year: Int, month: Int): Set<Int> {
        val result = mutableSetOf<Int>()
        try {
            val remCfg = ReminderWidgetRenderer.loadConfig(context)
            val cal = Calendar.getInstance()
            for (item in remCfg.items) {
                if (item.notified || item.triggerAtMs <= 0L) continue
                cal.timeInMillis = item.triggerAtMs
                if (cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == month) {
                    result.add(cal.get(Calendar.DAY_OF_MONTH))
                }
            }
        } catch (_: Throwable) {
        }
        return result
    }

    private fun buildTextPaint(
        context: Context,
        fontId: String,
        weight: String,
        italic: Boolean,
        color: Int,
        sizePx: Float
    ): Paint {
        val resolved = ScheduleWidgetRenderer.resolveFont(context, fontId, weight)
        val isLightColor = luminance(color) > 0.45f
        return Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = resolved.typeface
            isFakeBoldText = resolved.needsFakeBold
            textSkewX = if (italic) -0.20f else 0f
            this.color = color
            textSize = sizePx
            textAlign = Paint.Align.CENTER
            if (isLightColor) {
                setShadowLayer(
                    (sizePx * 0.08f).coerceIn(1.0f, 2.8f),
                    0f,
                    (sizePx * 0.04f).coerceIn(0.6f, 1.8f),
                    Color.argb(100, 0, 0, 0)
                )
            }
        }
    }

    private fun drawChevron(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        isRight: Boolean,
        paint: Paint
    ) {
        val halfH = size * 0.45f
        val halfW = size * 0.24f
        val path = Path().apply {
            if (isRight) {
                moveTo(cx - halfW, cy - halfH)
                lineTo(cx + halfW, cy)
                lineTo(cx - halfW, cy + halfH)
            } else {
                moveTo(cx + halfW, cy - halfH)
                lineTo(cx - halfW, cy)
                lineTo(cx + halfW, cy + halfH)
            }
        }
        canvas.drawPath(path, paint)
    }

    fun render(
        context: Context,
        width: Int,
        height: Int,
        widthDp: Float,
        heightDp: Float,
        cfg: CalendarWidgetConfig
    ): Bitmap {
        val w = width.coerceAtLeast(220)
        val h = height.coerceAtLeast(170)
        val safeWDp = widthDp.coerceAtLeast(140f)
        val safeHDp = heightDp.coerceAtLeast(120f)
        val pxPerDpX = w.toFloat() / safeWDp
        val pxPerDpY = h.toFloat() / safeHDp
        val pxPerDp = min(pxPerDpX, pxPerDpY)

        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val insetX = OUTER_PADDING_DP * pxPerDpX
        val insetY = OUTER_PADDING_DP * pxPerDpY
        val cardRect = RectF(insetX, insetY, w - insetX, h - insetY)
        val maxRadius = (min(cardRect.width(), cardRect.height()) * 0.28f).coerceAtLeast(6f)
        val radius = (cfg.cornerRadiusDp * pxPerDp).coerceIn(4f, maxRadius)
        val cardPath = Path().apply {
            addRoundRect(cardRect, radius, radius, Path.Direction.CW)
        }

        // 1. Мягкая парящая тень (без saveLayer — стабильно на One UI)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val shadowStepUnit = (min(insetX, insetY) * 0.28f).coerceIn(1.2f, 3.5f)
        for (step in 3 downTo 1) {
            val spread = step * shadowStepUnit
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
            cardRect.top + cardRect.height() * 0.42f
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

        // 4. Шапка: ‹  Месяц Год  › (точно совпадает с кликабельными зонами в XML)
        val headerTop = cardRect.top
        val headerBottom = (cardRect.top + HEADER_HEIGHT_DP * pxPerDpY).coerceAtMost(cardRect.bottom - 50f)
        val headerH = (headerBottom - headerTop).coerceAtLeast(22f)
        val headerCenterY = (headerTop + headerBottom) / 2f
        val navBtnW = (NAV_BTN_WIDTH_DP * pxPerDpX).coerceAtMost(cardRect.width() * 0.22f)

        val targetCal = getTargetMonthCalendar(cfg.monthOffset)
        val targetYear = targetCal.get(Calendar.YEAR)
        val targetMonth = targetCal.get(Calendar.MONTH)
        val titleStr = formatMonthTitle(targetCal)

        val titleSize = (headerH * 0.44f).coerceIn(11f, 24f)
        val titlePaint = buildTextPaint(
            context, cfg.fontId, "bold", false,
            cfg.textColor.withAlpha(0.96f), titleSize
        )
        val maxTitleW = (cardRect.width() - navBtnW * 2f - 8f * pxPerDpX).coerceAtLeast(48f)
        val measuredTitleW = titlePaint.measureText(titleStr)
        if (measuredTitleW > maxTitleW && measuredTitleW > 0f) {
            titlePaint.textSize = titleSize * (maxTitleW / measuredTitleW)
        }
        val titleFm = titlePaint.fontMetrics
        canvas.drawText(
            titleStr,
            cardRect.centerX(),
            headerCenterY - (titleFm.ascent + titleFm.descent) / 2f,
            titlePaint
        )

        // Маленькая точка-индикатор, если открыт не текущий месяц
        if (cfg.monthOffset != 0) {
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = cfg.accentColor
            }
            val dotR = (2.3f * pxPerDp).coerceIn(1.8f, 3.8f)
            canvas.drawCircle(cardRect.centerX(), headerBottom - dotR * 1.8f, dotR, dotPaint)
        }

        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.7f * pxPerDp).coerceIn(1.3f, 2.8f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = cfg.textColor.withAlpha(0.75f)
        }
        val chevronSize = (headerH * 0.34f).coerceIn(8f, 16f)
        drawChevron(canvas, cardRect.left + navBtnW * 0.5f, headerCenterY, chevronSize, isRight = false, paint = arrowPaint)
        drawChevron(canvas, cardRect.right - navBtnW * 0.5f, headerCenterY, chevronSize, isRight = true, paint = arrowPaint)

        val padX = (10f * pxPerDpX).coerceIn(8f, 22f)
        val innerLeft = cardRect.left + padX
        val innerRight = cardRect.right - padX
        val innerW = (innerRight - innerLeft).coerceAtLeast(80f)

        val isDarkCard = luminance(cfg.rectColor) < 0.35f
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDarkCard) Color.argb(32, 255, 255, 255) else Color.argb(46, 255, 255, 255)
            strokeWidth = (0.9f * pxPerDp).coerceIn(0.8f, 1.5f)
        }
        canvas.drawLine(innerLeft, headerBottom, innerRight, headerBottom, dividerPaint)

        // 5. Строка дней недели: Пн Вт Ср Чт Пт Сб(красный) Вс(красный)
        val padBottom = (8f * pxPerDpY).coerceIn(6f, 18f)
        val gridAreaTop = headerBottom + (4f * pxPerDpY).coerceIn(2f, 8f)
        val gridAreaBottom = (cardRect.bottom - padBottom).coerceAtLeast(gridAreaTop + 50f)
        val gridAreaH = gridAreaBottom - gridAreaTop

        val dowRowH = (gridAreaH * 0.145f).coerceIn(14f, 34f)
        val colW = innerW / 7f

        val dowSize = min(dowRowH * 0.60f, colW * 0.38f).coerceIn(9f, 18f)
        val dowPaint = buildTextPaint(context, cfg.fontId, "bold", false, cfg.textColor.withAlpha(0.68f), dowSize)
        val dowWeekendPaint = buildTextPaint(context, cfg.fontId, "bold", false, cfg.weekendColor.withAlpha(0.92f), dowSize)
        val dowFm = dowPaint.fontMetrics
        val dowCenterY = gridAreaTop + dowRowH / 2f
        val dowBaseline = dowCenterY - (dowFm.ascent + dowFm.descent) / 2f

        for (c in 0 until 7) {
            val cx = innerLeft + colW * (c + 0.5f)
            val paint = if (c >= 5) dowWeekendPaint else dowPaint
            canvas.drawText(DAYS_HEADER[c], cx, dowBaseline, paint)
        }

        // 6. Сетка дат месяца (5 или 6 недель)
        val firstDayOfWeek = when (targetCal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }
        val daysInMonth = targetCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val prevMonthCal = (targetCal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
        val daysInPrevMonth = prevMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val totalSlots = firstDayOfWeek + daysInMonth
        val weekRows = if (totalSlots <= 35) 5 else 6

        val daysTop = gridAreaTop + dowRowH + (2f * pxPerDpY)
        val daysH = (gridAreaBottom - daysTop).coerceAtLeast(40f)
        val cellH = daysH / weekRows.toFloat()

        val todayCal = Calendar.getInstance()
        val isCurrentMonth = todayCal.get(Calendar.YEAR) == targetYear && todayCal.get(Calendar.MONTH) == targetMonth
        val todayDom = todayCal.get(Calendar.DAY_OF_MONTH)
        val reminderDays = if (cfg.showReminderDots) collectReminderDays(context, targetYear, targetMonth) else emptySet()

        val daySize = min(cellH * 0.46f, colW * 0.44f).coerceIn(10f, 22f)
        val dayPaint = buildTextPaint(context, cfg.fontId, cfg.fontWeight, cfg.fontItalic, cfg.textColor, daySize)
        val weekendDayPaint = buildTextPaint(context, cfg.fontId, cfg.fontWeight, cfg.fontItalic, cfg.weekendColor, daySize)
        val otherMonthPaint = buildTextPaint(context, cfg.fontId, cfg.fontWeight, cfg.fontItalic, cfg.textColor.withAlpha(0.26f), daySize)
        val otherWeekendPaint = buildTextPaint(context, cfg.fontId, cfg.fontWeight, cfg.fontItalic, cfg.weekendColor.withAlpha(0.28f), daySize)

        val todayTextColor = if (luminance(cfg.accentColor) > 0.62f) Color.parseColor("#0B0B0F") else Color.WHITE
        val todayPaint = buildTextPaint(context, cfg.fontId, "bold", false, todayTextColor, daySize).apply {
            clearShadowLayer()
        }
        val todayBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = cfg.accentColor
        }
        val remDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = cfg.accentColor
        }
        val todayRemDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = todayTextColor.withAlpha(0.85f)
        }

        val dayFm = dayPaint.fontMetrics
        val badgeRadius = (min(colW, cellH) * 0.40f).coerceIn(9f, 24f)
        val dotRadius = (daySize * 0.14f).coerceIn(1.7f, 3.2f)

        for (r in 0 until weekRows) {
            for (c in 0 until 7) {
                val cellIndex = r * 7 + c
                val dayNum = cellIndex - firstDayOfWeek + 1
                val cx = innerLeft + colW * (c + 0.5f)
                val cy = daysTop + cellH * (r + 0.5f)
                val isWeekend = c >= 5

                when {
                    dayNum in 1..daysInMonth -> {
                        val isToday = isCurrentMonth && dayNum == todayDom
                        val hasReminder = dayNum in reminderDays

                        if (isToday) {
                            canvas.drawCircle(cx, cy, badgeRadius, todayBgPaint)
                        }

                        val textOffsetY = if (hasReminder) -dotRadius * 0.9f else 0f
                        val baseline = (cy + textOffsetY) - (dayFm.ascent + dayFm.descent) / 2f
                        val paint = when {
                            isToday -> todayPaint
                            isWeekend -> weekendDayPaint
                            else -> dayPaint
                        }
                        canvas.drawText(dayNum.toString(), cx, baseline, paint)

                        if (hasReminder) {
                            val dotY = cy + badgeRadius * 0.62f
                            canvas.drawCircle(cx, dotY, dotRadius, if (isToday) todayRemDotPaint else remDotPaint)
                        }
                    }
                    cfg.showOtherMonthDays -> {
                        val otherNum = if (dayNum <= 0) daysInPrevMonth + dayNum else dayNum - daysInMonth
                        val baseline = cy - (dayFm.ascent + dayFm.descent) / 2f
                        canvas.drawText(otherNum.toString(), cx, baseline, if (isWeekend) otherWeekendPaint else otherMonthPaint)
                    }
                }
            }
        }
        canvas.restore()

        // 7. Тонкая стеклянная окантовка по периметру
        val borderWidth = (1.5f * pxPerDp).coerceIn(1.2f, 2.5f)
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
