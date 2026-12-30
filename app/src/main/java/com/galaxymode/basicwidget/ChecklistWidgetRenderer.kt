package com.galaxymode.basicwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.min

data class ChecklistItem(
    val id: Long = System.currentTimeMillis(),
    val text: String = "",
    val done: Boolean = false
)

data class ChecklistWidgetConfig(
    val title: String = "Задачи",
    val items: List<ChecklistItem> = emptyList(),
    val rectColor: Int = Color.WHITE,
    val glassAlpha: Float = 0.20f,
    val cornerRadiusDp: Float = 20f,
    val textColor: Int = Color.WHITE,
    val accentColor: Int = Color.parseColor("#34D399"),
    val fontId: String = "inter",
    val fontWeight: String = "regular", // "thin", "regular", "bold"
    val fontItalic: Boolean = false,
    val showDividers: Boolean = true,
    val sortDoneToBottom: Boolean = false
)

object ChecklistWidgetRenderer {

    const val DEFAULT_WIDGET_ID = AppWidgetManager.INVALID_APPWIDGET_ID
    const val MAX_VISIBLE_ITEMS = 12
    const val HEADER_HEIGHT_DP = 34f
    const val OUTER_PADDING_DP = 4f
    const val BODY_BOTTOM_PAD_DP = 6f
    private const val PREFS_NAME = "basic_checklist_widget"

    private fun prefixFor(widgetId: Int): String = if (widgetId > 0) "w_${widgetId}_" else ""

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun luminance(color: Int): Float {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    }

    fun getPlacedWidgetIds(context: Context): List<Int> {
        return try {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(
                ComponentName(context, ChecklistWidgetProvider::class.java)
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

    fun deleteConfig(context: Context, widgetId: Int) {
        if (widgetId <= 0) return
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pref = prefixFor(widgetId)
        val editor = p.edit()
        for (key in p.all.keys) {
            if (key.startsWith(pref)) {
                editor.remove(key)
            }
        }
        editor.apply()
    }

    fun getDisplayedItems(cfg: ChecklistWidgetConfig): List<ChecklistItem> {
        val valid = cfg.items.filter { it.text.isNotBlank() }
        val ordered = if (cfg.sortDoneToBottom) {
            valid.filter { !it.done } + valid.filter { it.done }
        } else {
            valid
        }
        return ordered.take(MAX_VISIBLE_ITEMS)
    }

    private fun writeWithPrefix(
        editor: android.content.SharedPreferences.Editor,
        pref: String,
        cfg: ChecklistWidgetConfig
    ) {
        val arr = JSONArray()
        for (item in cfg.items.take(30)) {
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("text", item.text)
            obj.put("done", item.done)
            arr.put(obj)
        }
        if (pref.isNotEmpty()) {
            editor.putBoolean("${pref}configured", true)
        }
        editor
            .putString("${pref}title", cfg.title)
            .putString("${pref}itemsJson", arr.toString())
            .putInt("${pref}rectColor", cfg.rectColor)
            .putFloat("${pref}glassAlpha", cfg.glassAlpha.coerceIn(0.06f, 0.80f))
            .putFloat("${pref}cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(4f, 36f))
            .putInt("${pref}textColor", cfg.textColor)
            .putInt("${pref}accentColor", cfg.accentColor)
            .putString("${pref}fontId", cfg.fontId)
            .putString("${pref}fontWeight", cfg.fontWeight)
            .putBoolean("${pref}fontItalic", cfg.fontItalic)
            .putBoolean("${pref}showDividers", cfg.showDividers)
            .putBoolean("${pref}sortDoneToBottom", cfg.sortDoneToBottom)
    }

    private fun readWithPrefix(
        p: android.content.SharedPreferences,
        pref: String
    ): ChecklistWidgetConfig {
        val json = p.getString("${pref}itemsJson", null)
        val list = mutableListOf<ChecklistItem>()
        if (!json.isNullOrBlank()) {
            try {
                val arr = JSONArray(json)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val text = obj.optString("text", "")
                    if (text.isNotBlank()) {
                        list.add(
                            ChecklistItem(
                                id = obj.optLong("id", System.currentTimeMillis() + i),
                                text = text,
                                done = obj.optBoolean("done", false)
                            )
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }

        return ChecklistWidgetConfig(
            title = p.getString("${pref}title", "Задачи") ?: "Задачи",
            items = list,
            rectColor = p.getInt("${pref}rectColor", Color.WHITE),
            glassAlpha = p.getFloat("${pref}glassAlpha", 0.20f).coerceIn(0.06f, 0.80f),
            cornerRadiusDp = p.getFloat("${pref}cornerRadiusDp", 20f).coerceIn(4f, 36f),
            textColor = p.getInt("${pref}textColor", Color.WHITE),
            accentColor = p.getInt("${pref}accentColor", Color.parseColor("#34D399")),
            fontId = p.getString("${pref}fontId", "inter") ?: "inter",
            fontWeight = p.getString("${pref}fontWeight", "regular") ?: "regular",
            fontItalic = p.getBoolean("${pref}fontItalic", false),
            showDividers = p.getBoolean("${pref}showDividers", true),
            sortDoneToBottom = p.getBoolean("${pref}sortDoneToBottom", false)
        )
    }

    fun saveConfig(
        context: Context,
        cfg: ChecklistWidgetConfig,
        widgetId: Int = DEFAULT_WIDGET_ID
    ) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        writeWithPrefix(editor, prefixFor(widgetId), cfg)
        editor.apply()
    }

    fun loadConfig(
        context: Context,
        widgetId: Int = DEFAULT_WIDGET_ID
    ): ChecklistWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (widgetId > 0) {
            val pref = prefixFor(widgetId)
            if (p.getBoolean("${pref}configured", false)) {
                return readWithPrefix(p, pref)
            }
        }
        return readWithPrefix(p, "")
    }

    fun applyGlassStyleToAll(
        context: Context,
        rectColor: Int,
        glassAlpha: Float,
        cornerRadiusDp: Float,
        textColor: Int,
        fontId: String,
        fontWeight: String,
        fontItalic: Boolean
    ) {
        val base = loadConfig(context, DEFAULT_WIDGET_ID).copy(
            rectColor = rectColor,
            glassAlpha = glassAlpha,
            cornerRadiusDp = cornerRadiusDp,
            textColor = textColor,
            fontId = fontId,
            fontWeight = fontWeight,
            fontItalic = fontItalic
        )
        saveConfig(context, base, DEFAULT_WIDGET_ID)

        for (id in getPlacedWidgetIds(context)) {
            if (hasCustomConfig(context, id)) {
                val perWidget = loadConfig(context, id).copy(
                    rectColor = rectColor,
                    glassAlpha = glassAlpha,
                    cornerRadiusDp = cornerRadiusDp,
                    textColor = textColor,
                    fontId = fontId,
                    fontWeight = fontWeight,
                    fontItalic = fontItalic
                )
                saveConfig(context, perWidget, id)
            }
        }
    }

    fun toggleItemById(
        context: Context,
        itemId: Long,
        widgetId: Int = DEFAULT_WIDGET_ID
    ): ChecklistWidgetConfig {
        val cfg = loadConfig(context, widgetId)
        val updatedItems = cfg.items.map { item ->
            if (item.id == itemId) item.copy(done = !item.done) else item
        }
        val updated = cfg.copy(items = updatedItems)
        saveConfig(context, updated, widgetId)
        return updated
    }

    private fun buildTextPaint(
        context: Context,
        fontId: String,
        weight: String,
        italic: Boolean,
        color: Int,
        sizePx: Float,
        align: Paint.Align,
        strikeThru: Boolean = false
    ): TextPaint {
        val resolved = ScheduleWidgetRenderer.resolveFont(context, fontId, weight)
        val isLightColor = luminance(color) > 0.45f
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = resolved.typeface
            isFakeBoldText = resolved.needsFakeBold
            textSkewX = if (italic) -0.22f else 0f
            isStrikeThruText = strikeThru
            this.color = color
            textSize = sizePx
            textAlign = align
            if (isLightColor && !strikeThru) {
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
        widthDp: Float,
        heightDp: Float,
        cfg: ChecklistWidgetConfig
    ): Bitmap {
        val w = width.coerceAtLeast(220)
        val h = height.coerceAtLeast(140)
        val safeWDp = widthDp.coerceAtLeast(100f)
        val safeHDp = heightDp.coerceAtLeast(80f)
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

        // 4. Шапка карточки (ровно 34dp — совпадает с зоной открытия приложения в XML)
        val padX = (14f * pxPerDpX).coerceIn(10f, 30f)
        val innerLeft = cardRect.left + padX
        val innerRight = cardRect.right - padX
        val innerW = (innerRight - innerLeft).coerceAtLeast(60f)

        val headerTop = cardRect.top
        val headerBottom = (cardRect.top + HEADER_HEIGHT_DP * pxPerDpY).coerceAtMost(cardRect.bottom - 20f)
        val headerCenterY = (headerTop + headerBottom) / 2f

        val displayed = getDisplayedItems(cfg)
        val allValid = cfg.items.filter { it.text.isNotBlank() }
        val doneCount = allValid.count { it.done }

        val headerTitleSize = ((headerBottom - headerTop) * 0.44f).coerceIn(11f, 24f)
        val headerTitlePaint = buildTextPaint(
            context = context,
            fontId = cfg.fontId,
            weight = "bold",
            italic = false,
            color = cfg.textColor.withAlpha(0.95f),
            sizePx = headerTitleSize,
            align = Paint.Align.LEFT
        )

        val counterText = if (allValid.isNotEmpty()) "$doneCount/${allValid.size}" else "+"
        val counterSize = (headerTitleSize * 0.82f).coerceIn(10f, 19f)
        val counterPaint = buildTextPaint(
            context = context,
            fontId = cfg.fontId,
            weight = "bold",
            italic = false,
            color = if (allValid.isNotEmpty() && doneCount == allValid.size) {
                cfg.accentColor
            } else {
                cfg.textColor.withAlpha(0.75f)
            },
            sizePx = counterSize,
            align = Paint.Align.RIGHT
        )

        val counterW = counterPaint.measureText(counterText)
        val headerFm = headerTitlePaint.fontMetrics
        val counterFm = counterPaint.fontMetrics

        val safeTitle = cfg.title.trim().ifEmpty { "Задачи" }
        val maxHeaderTitleW = (innerW - counterW - 10f * pxPerDpX).coerceAtLeast(32f)
        val fittedHeader = TextUtils.ellipsize(
            safeTitle,
            headerTitlePaint,
            maxHeaderTitleW,
            TextUtils.TruncateAt.END
        ).toString()

        canvas.drawText(
            fittedHeader,
            innerLeft,
            headerCenterY - (headerFm.ascent + headerFm.descent) / 2f,
            headerTitlePaint
        )
        canvas.drawText(
            counterText,
            innerRight,
            headerCenterY - (counterFm.ascent + counterFm.descent) / 2f,
            counterPaint
        )

        val isDarkCard = luminance(cfg.rectColor) < 0.35f
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDarkCard) Color.argb(34, 255, 255, 255) else Color.argb(48, 255, 255, 255)
            strokeWidth = (0.9f * pxPerDp).coerceIn(0.8f, 1.5f)
        }
        canvas.drawLine(innerLeft, headerBottom, innerRight, headerBottom, dividerPaint)

        // 5. Список задач (координаты 1-в-1 совпадают с layout_weight слотами в XML)
        val bodyTop = headerBottom
        val bodyBottom = (cardRect.bottom - BODY_BOTTOM_PAD_DP * pxPerDpY).coerceAtLeast(bodyTop + 20f)
        val bodyH = (bodyBottom - bodyTop).coerceAtLeast(20f)

        if (displayed.isEmpty()) {
            val emptySize = min(bodyH * 0.22f, innerW * 0.068f).coerceIn(11f, 22f)
            val emptyPaint = buildTextPaint(
                context = context,
                fontId = cfg.fontId,
                weight = "regular",
                italic = false,
                color = cfg.textColor.withAlpha(0.72f),
                sizePx = emptySize,
                align = Paint.Align.CENTER
            )
            val efm = emptyPaint.fontMetrics
            canvas.drawText(
                "Список пуст · нажмите, чтобы добавить",
                cardRect.centerX(),
                (bodyTop + bodyBottom) / 2f - (efm.ascent + efm.descent) / 2f,
                emptyPaint
            )
        } else {
            val count = displayed.size
            val rowH = bodyH / count.toFloat()
            val textSize = min(rowH * 0.48f, innerW * 0.072f).coerceIn(10.5f, 26f)
            val circleRadius = (textSize * 0.46f).coerceIn(5.5f, min(rowH * 0.30f, 13f))
            val circleGap = (textSize * 0.55f).coerceIn(7f, 16f)

            val activeTextPaint = buildTextPaint(
                context = context,
                fontId = cfg.fontId,
                weight = cfg.fontWeight,
                italic = cfg.fontItalic,
                color = cfg.textColor,
                sizePx = textSize,
                align = Paint.Align.LEFT,
                strikeThru = false
            )
            val doneTextPaint = buildTextPaint(
                context = context,
                fontId = cfg.fontId,
                weight = cfg.fontWeight,
                italic = cfg.fontItalic,
                color = cfg.textColor.withAlpha(0.42f),
                sizePx = textSize,
                align = Paint.Align.LEFT,
                strikeThru = true
            )

            val circleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = cfg.accentColor
            }
            val circleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (1.5f * pxPerDp).coerceIn(1.2f, 2.4f)
                color = cfg.textColor.withAlpha(0.62f)
            }
            val checkColor = if (luminance(cfg.accentColor) > 0.62f) Color.parseColor("#0B0B0F") else Color.WHITE
            val checkMarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (circleRadius * 0.28f).coerceIn(1.5f, 3.0f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = checkColor
            }

            val fm = activeTextPaint.fontMetrics
            val textStartX = innerLeft + circleRadius * 2f + circleGap
            val maxTextW = (innerRight - textStartX).coerceAtLeast(32f)

            for (i in displayed.indices) {
                val item = displayed[i]
                val rowTop = bodyTop + i * rowH
                val rowCenterY = rowTop + rowH / 2f
                val circleCx = innerLeft + circleRadius

                if (item.done) {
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

                val paint = if (item.done) doneTextPaint else activeTextPaint
                val fitted = TextUtils.ellipsize(
                    item.text.trim(),
                    paint,
                    maxTextW,
                    TextUtils.TruncateAt.END
                ).toString()
                val baseline = rowCenterY - (fm.ascent + fm.descent) / 2f
                canvas.drawText(fitted, textStartX, baseline, paint)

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
