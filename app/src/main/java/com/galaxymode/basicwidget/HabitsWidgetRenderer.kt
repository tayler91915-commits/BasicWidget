package com.galaxymode.basicwidget

import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.min

data class HabitItem(
    val id: Long = System.currentTimeMillis(),
    val name: String = "",
    val completedDates: Set<String> = emptySet() // "yyyy-MM-dd"
)

data class HabitsWidgetConfig(
    val title: String = "Привычки",
    val items: List<HabitItem> = emptyList(),
    val showWeekDots: Boolean = true,
    val showDividers: Boolean = true,
    val rectColor: Int = Color.WHITE,
    val glassAlpha: Float = 0.20f,
    val cornerRadiusDp: Float = 20f,
    val textColor: Int = Color.WHITE,
    val accentColor: Int = Color.parseColor("#34D399"),
    val streakColor: Int = Color.parseColor("#FBBF24"),
    val fontId: String = "inter",
    val fontWeight: String = "regular", // "thin", "regular", "bold"
    val fontItalic: Boolean = false
)

object HabitsWidgetRenderer {

    const val MAX_VISIBLE_HABITS = 6
    const val HEADER_HEIGHT_DP = 34f
    const val OUTER_PADDING_DP = 4f
    const val BODY_BOTTOM_PAD_DP = 6f
    private const val PREFS_NAME = "basic_habits_widget"

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun luminance(color: Int): Float {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    }

    fun todayKey(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(Calendar.getInstance().time)
    }

    fun last7DayKeys(): List<String> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        val out = mutableListOf<String>()
        for (i in 0 until 7) {
            out.add(fmt.format(cal.time))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return out
    }

    fun isDoneToday(item: HabitItem, today: String = todayKey()): Boolean {
        return today in item.completedDates
    }

    fun computeStreak(item: HabitItem): Int {
        if (item.completedDates.isEmpty()) return 0
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        val today = fmt.format(cal.time)

        if (today !in item.completedDates) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }

        var streak = 0
        for (i in 0 until 400) {
            val key = fmt.format(cal.time)
            if (key in item.completedDates) {
                streak++
                cal.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                break
            }
        }
        return streak
    }

    fun getDisplayedHabits(cfg: HabitsWidgetConfig): List<HabitItem> {
        return cfg.items.filter { it.name.isNotBlank() }.take(MAX_VISIBLE_HABITS)
    }

    fun saveConfig(context: Context, cfg: HabitsWidgetConfig) {
        val arr = JSONArray()
        for (item in cfg.items.take(12)) {
            val datesArr = JSONArray()
            item.completedDates.sortedDescending().take(120).forEach { datesArr.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("dates", datesArr)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("title", cfg.title)
            .putString("itemsJson", arr.toString())
            .putBoolean("showWeekDots", cfg.showWeekDots)
            .putBoolean("showDividers", cfg.showDividers)
            .putInt("rectColor", cfg.rectColor)
            .putFloat("glassAlpha", cfg.glassAlpha.coerceIn(0.06f, 0.80f))
            .putFloat("cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(4f, 36f))
            .putInt("textColor", cfg.textColor)
            .putInt("accentColor", cfg.accentColor)
            .putInt("streakColor", cfg.streakColor)
            .putString("fontId", cfg.fontId)
            .putString("fontWeight", cfg.fontWeight)
            .putBoolean("fontItalic", cfg.fontItalic)
            .apply()
    }

    fun loadConfig(context: Context): HabitsWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = p.getString("itemsJson", null)
        val list = mutableListOf<HabitItem>()
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "")
                    if (name.isBlank()) continue
                    val dates = mutableSetOf<String>()
                    val dArr = obj.optJSONArray("dates")
                    if (dArr != null) {
                        for (j in 0 until dArr.length()) {
                            val d = dArr.optString(j, "")
                            if (d.isNotBlank()) dates.add(d)
                        }
                    }
                    list.add(
                        HabitItem(
                            id = obj.optLong("id", System.currentTimeMillis() + i),
                            name = name,
                            completedDates = dates
                        )
                    )
                }
            } catch (_: Throwable) {
            }
        }

        return HabitsWidgetConfig(
            title = p.getString("title", "Привычки") ?: "Привычки",
            items = list,
            showWeekDots = p.getBoolean("showWeekDots", true),
            showDividers = p.getBoolean("showDividers", true),
            rectColor = p.getInt("rectColor", Color.WHITE),
            glassAlpha = p.getFloat("glassAlpha", 0.20f).coerceIn(0.06f, 0.80f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 20f).coerceIn(4f, 36f),
            textColor = p.getInt("textColor", Color.WHITE),
            accentColor = p.getInt("accentColor", Color.parseColor("#34D399")),
            streakColor = p.getInt("streakColor", Color.parseColor("#FBBF24")),
            fontId = p.getString("fontId", "inter") ?: "inter",
            fontWeight = p.getString("fontWeight", "regular") ?: "regular",
            fontItalic = p.getBoolean("fontItalic", false)
        )
    }

    fun toggleHabitToday(context: Context, habitId: Long): HabitsWidgetConfig {
        val cfg = loadConfig(context)
        val today = todayKey()
        val updated = cfg.copy(
            items = cfg.items.map { item ->
                if (item.id == habitId) {
                    val nextDates = item.completedDates.toMutableSet()
                    if (today in nextDates) nextDates.remove(today) else nextDates.add(today)
                    item.copy(completedDates = nextDates)
                } else {
                    item
                }
            }
        )
        saveConfig(context, updated)
        return updated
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
        val resolved = ScheduleWidgetRenderer.resolveFont(context, fontId, weight)
        val isLightColor = luminance(color) > 0.45f
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = resolved.typeface
            isFakeBoldText = resolved.needsFakeBold
            textSkewX = if (italic) -0.20f else 0f
            this.color = color
            textSize = sizePx
            textAlign = align
            if (isLightColor) {
                setShadowLayer(
                    (sizePx * 0.08f).coerceIn(1.0f, 2.8f),
                    0f,
                    (sizePx * 0.04f).coerceIn(0.6f, 1.8f),
                    Color.argb(105, 0, 0, 0)
                )
            }
        }
    }

    private fun drawFlameIcon(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        val path = Path().apply {
            moveTo(cx, cy - size * 0.52f)
            cubicTo(
                cx + size * 0.42f, cy - size * 0.14f,
                cx + size * 0.44f, cy + size * 0.36f,
                cx, cy + size * 0.48f
            )
            cubicTo(
                cx - size * 0.44f, cy + size * 0.36f,
                cx - size * 0.42f, cy - size * 0.10f,
                cx - size * 0.08f, cy - size * 0.28f
            )
            quadTo(cx - size * 0.04f, cy - size * 0.42f, cx, cy - size * 0.52f)
            close()
        }
        canvas.drawPath(path, paint)
    }

    fun render(
        context: Context,
        width: Int,
        height: Int,
        widthDp: Float,
        heightDp: Float,
        cfg: HabitsWidgetConfig
    ): Bitmap {
        val w = width.coerceAtLeast(220)
        val h = height.coerceAtLeast(140)
        val safeWDp = widthDp.coerceAtLeast(120f)
        val safeHDp = heightDp.coerceAtLeast(90f)
        val pxPerDpX = w.toFloat() / safeWDp
        val pxPerDpY = h.toFloat() / safeHDp
        val pxPerDp = min(pxPerDpX, pxPerDpY)

        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val insetX = OUTER_PADDING_DP * pxPerDpX
        val insetY = OUTER_PADDING_DP * pxPerDpY
        val cardRect = RectF(insetX, insetY, w - insetX, h - insetY)
        val maxRadius = (min(cardRect.width(), cardRect.height()) * 0.35f).coerceAtLeast(6f)
        val radius = (cfg.cornerRadiusDp * pxPerDp).coerceIn(4f, maxRadius)
        val cardPath = Path().apply { addRoundRect(cardRect, radius, radius, Path.Direction.CW) }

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
            cardRect.top + cardRect.height() * 0.45f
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

        // 4. Шапка карточки (34dp — совпадает с зоной открытия приложения в XML)
        val padX = (14f * pxPerDpX).coerceIn(10f, 28f)
        val innerLeft = cardRect.left + padX
        val innerRight = cardRect.right - padX
        val innerW = (innerRight - innerLeft).coerceAtLeast(60f)

        val headerTop = cardRect.top
        val headerBottom = (cardRect.top + HEADER_HEIGHT_DP * pxPerDpY).coerceAtMost(cardRect.bottom - 24f)
        val headerCenterY = (headerTop + headerBottom) / 2f

        val today = todayKey()
        val weekKeys = last7DayKeys()
        val displayed = getDisplayedHabits(cfg)
        val doneTodayCount = displayed.count { isDoneToday(it, today) }

        val headerTitleSize = ((headerBottom - headerTop) * 0.44f).coerceIn(11f, 24f)
        val headerTitlePaint = buildTextPaint(
            context, cfg.fontId, "bold", false,
            cfg.textColor.withAlpha(0.95f), headerTitleSize, Paint.Align.LEFT
        )

        val counterText = if (displayed.isNotEmpty()) "$doneTodayCount/${displayed.size}" else "+"
        val counterSize = (headerTitleSize * 0.82f).coerceIn(10f, 19f)
        val counterPaint = buildTextPaint(
            context, cfg.fontId, "bold", false,
            if (displayed.isNotEmpty() && doneTodayCount == displayed.size) cfg.accentColor else cfg.textColor.withAlpha(0.75f),
            counterSize, Paint.Align.RIGHT
        )

        val counterW = counterPaint.measureText(counterText)
        val headerFm = headerTitlePaint.fontMetrics
        val counterFm = counterPaint.fontMetrics
        val safeTitle = cfg.title.trim().ifEmpty { "Привычки" }
        val fittedHeader = TextUtils.ellipsize(
            safeTitle,
            headerTitlePaint,
            (innerW - counterW - 10f * pxPerDpX).coerceAtLeast(32f),
            TextUtils.TruncateAt.END
        ).toString()

        canvas.drawText(fittedHeader, innerLeft, headerCenterY - (headerFm.ascent + headerFm.descent) / 2f, headerTitlePaint)
        canvas.drawText(counterText, innerRight, headerCenterY - (counterFm.ascent + counterFm.descent) / 2f, counterPaint)

        val isDarkCard = luminance(cfg.rectColor) < 0.35f
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDarkCard) Color.argb(34, 255, 255, 255) else Color.argb(48, 255, 255, 255)
            strokeWidth = (0.9f * pxPerDp).coerceIn(0.8f, 1.5f)
        }
        canvas.drawLine(innerLeft, headerBottom, innerRight, headerBottom, dividerPaint)

        // 5. Строки привычек (высота 1-в-1 совпадает со слотами в habits_widget_layout.xml)
        val bodyTop = headerBottom
        val bodyBottom = (cardRect.bottom - BODY_BOTTOM_PAD_DP * pxPerDpY).coerceAtLeast(bodyTop + 24f)
        val bodyH = (bodyBottom - bodyTop).coerceAtLeast(24f)

        if (displayed.isEmpty()) {
            val emptySize = min(bodyH * 0.20f, innerW * 0.065f).coerceIn(11f, 20f)
            val emptyPaint = buildTextPaint(
                context, cfg.fontId, "regular", false,
                cfg.textColor.withAlpha(0.72f), emptySize, Paint.Align.CENTER
            )
            val efm = emptyPaint.fontMetrics
            canvas.drawText(
                "Привычек нет · нажмите, чтобы добавить",
                cardRect.centerX(),
                (bodyTop + bodyBottom) / 2f - (efm.ascent + efm.descent) / 2f,
                emptyPaint
            )
        } else {
            val count = displayed.size
            val rowH = bodyH / count.toFloat()
            val showSubDots = cfg.showWeekDots && rowH >= (24f * pxPerDpY)
            val textSize = min(
                if (showSubDots) rowH * 0.36f else rowH * 0.46f,
                innerW * 0.072f
            ).coerceIn(10.5f, 24f)

            val circleRadius = (textSize * 0.50f).coerceIn(6f, min(rowH * 0.30f, 14f))
            val circleGap = (textSize * 0.55f).coerceIn(7f, 16f)

            val namePaint = buildTextPaint(
                context, cfg.fontId, cfg.fontWeight, cfg.fontItalic,
                cfg.textColor, textSize, Paint.Align.LEFT
            )
            val doneNamePaint = buildTextPaint(
                context, cfg.fontId, "bold", cfg.fontItalic,
                cfg.textColor.withAlpha(0.95f), textSize, Paint.Align.LEFT
            )
            val streakSize = (textSize * 0.80f).coerceIn(9.5f, 18f)
            val streakPaint = buildTextPaint(
                context, cfg.fontId, "bold", false,
                cfg.streakColor, streakSize, Paint.Align.RIGHT
            )
            val zeroStreakPaint = buildTextPaint(
                context, cfg.fontId, cfg.fontWeight, false,
                cfg.textColor.withAlpha(0.40f), streakSize, Paint.Align.RIGHT
            )

            val circleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = cfg.accentColor
            }
            val circleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (1.5f * pxPerDp).coerceIn(1.2f, 2.4f)
                color = cfg.textColor.withAlpha(0.60f)
            }
            val checkColor = if (luminance(cfg.accentColor) > 0.62f) Color.parseColor("#0B0B0F") else Color.WHITE
            val checkMarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (circleRadius * 0.28f).coerceIn(1.5f, 3.0f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = checkColor
            }
            val dotActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = cfg.accentColor
            }
            val dotEmptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = cfg.textColor.withAlpha(0.20f)
            }

            val fm = namePaint.fontMetrics
            val sFm = streakPaint.fontMetrics
            val textStartX = innerLeft + circleRadius * 2f + circleGap

            for (i in displayed.indices) {
                val item = displayed[i]
                val doneToday = isDoneToday(item, today)
                val streak = computeStreak(item)
                val rowTop = bodyTop + i * rowH
                val rowCenterY = rowTop + rowH / 2f
                val circleCx = innerLeft + circleRadius

                // Чекбокс слева
                if (doneToday) {
                    canvas.drawCircle(circleCx, rowCenterY, circleRadius, circleFillPaint)
                    val checkPath = Path().apply {
                        moveTo(circleCx - circleRadius * 0.42f, rowCenterY + circleRadius * 0.02f)
                        lineTo(circleCx - circleRadius * 0.10f, rowCenterY + circleRadius * 0.36f)
                        lineTo(circleCx + circleRadius * 0.46f, rowCenterY - circleRadius * 0.32f)
                    }
                    canvas.drawPath(checkPath, checkMarkPaint)
                } else {
                    canvas.drawCircle(circleCx, rowCenterY, circleRadius * 0.92f, circleStrokePaint)
                }

                // Стрик справа (векторный огонь + число)
                val streakText = if (streak > 0) "$streak" else "0"
                val activeStreakPaint = if (streak > 0) streakPaint else zeroStreakPaint
                val streakW = activeStreakPaint.measureText(streakText)
                val flameSize = (streakSize * 0.95f).coerceIn(9f, 18f)
                val streakTotalW = streakW + (if (streak > 0) flameSize * 1.15f else 0f)

                canvas.drawText(
                    streakText,
                    innerRight,
                    rowCenterY - (sFm.ascent + sFm.descent) / 2f,
                    activeStreakPaint
                )
                if (streak > 0) {
                    drawFlameIcon(
                        canvas = canvas,
                        cx = innerRight - streakW - flameSize * 0.58f,
                        cy = rowCenterY,
                        size = flameSize,
                        color = cfg.streakColor
                    )
                }

                // Название + 7 точек истории за неделю
                val maxNameW = (innerRight - textStartX - streakTotalW - 10f * pxPerDpX).coerceAtLeast(32f)
                val activePaint = if (doneToday) doneNamePaint else namePaint
                val fittedName = TextUtils.ellipsize(item.name.trim(), activePaint, maxNameW, TextUtils.TruncateAt.END).toString()

                if (showSubDots) {
                    val dotR = (rowH * 0.075f).coerceIn(2.0f, 4.2f)
                    val dotSpacing = dotR * 3.1f
                    val nameCy = rowCenterY - rowH * 0.16f
                    val dotsCy = rowCenterY + rowH * 0.24f

                    canvas.drawText(fittedName, textStartX, nameCy - (fm.ascent + fm.descent) / 2f, activePaint)

                    for (dIdx in weekKeys.indices) {
                        val dcx = textStartX + dotR + dIdx * dotSpacing
                        if (dcx + dotR > innerRight - streakTotalW - 6f) break
                        val dDone = weekKeys[dIdx] in item.completedDates
                        canvas.drawCircle(dcx, dotsCy, dotR, if (dDone) dotActivePaint else dotEmptyPaint)
                    }
                } else {
                    canvas.drawText(fittedName, textStartX, rowCenterY - (fm.ascent + fm.descent) / 2f, activePaint)
                }

                if (cfg.showDividers && i < count - 1) {
                    val divY = rowTop + rowH
                    canvas.drawLine(innerLeft, divY, innerRight, divY, dividerPaint)
                }
            }
        }
        canvas.restore()

        // 6. Тонкая стеклянная окантовка по периметру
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
