package com.galaxymode.basicwidget

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.min

data class StepsWaterConfig(
    val mode: String = "both", // "both" | "water" | "steps"
    val waterGoalMl: Int = 2000,
    val waterStepMl: Int = 250,
    val stepsGoal: Int = 8000,
    val showGlassBg: Boolean = true,
    val rectColor: Int = Color.WHITE,
    val glassAlpha: Float = 0.20f,
    val cornerRadiusDp: Float = 22f,
    val textColor: Int = Color.WHITE,
    val subColor: Int = Color.parseColor("#CBD5E1"),
    val waterAccentColor: Int = Color.parseColor("#38BDF8"),
    val stepsAccentColor: Int = Color.parseColor("#34D399"),
    val fontId: String = "inter",
    val fontWeight: String = "regular", // "thin", "regular", "bold"
    val fontItalic: Boolean = false
)

data class StepsWaterDailyState(
    val dateKey: String = "",
    val waterMl: Int = 0,
    val stepsToday: Int = 0,
    val sensorBaseline: Float = -1f,
    val lastSensorRaw: Float = -1f,
    val manualStepsOffset: Int = 0
)

object StepsWaterWidgetRenderer {

    const val OUTER_PADDING_DP = 4f
    const val CONTROLS_HEIGHT_DP = 36f
    private const val PREFS_NAME = "basic_steps_water_widget"
    private const val STATE_PREFS = "basic_steps_water_state"

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun luminance(color: Int): Float {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    }

    fun todayKey(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
    }

    fun hasActivityPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasStepCounterSensor(context: Context): Boolean {
        return try {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
        } catch (_: Throwable) {
            false
        }
    }

    fun saveConfig(context: Context, cfg: StepsWaterConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("mode", cfg.mode)
            .putInt("waterGoalMl", cfg.waterGoalMl.coerceIn(500, 10_000))
            .putInt("waterStepMl", cfg.waterStepMl.coerceIn(50, 1000))
            .putInt("stepsGoal", cfg.stepsGoal.coerceIn(1000, 50_000))
            .putBoolean("showGlassBg", cfg.showGlassBg)
            .putInt("rectColor", cfg.rectColor)
            .putFloat("glassAlpha", cfg.glassAlpha.coerceIn(0.06f, 0.80f))
            .putFloat("cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(4f, 36f))
            .putInt("textColor", cfg.textColor)
            .putInt("subColor", cfg.subColor)
            .putInt("waterAccentColor", cfg.waterAccentColor)
            .putInt("stepsAccentColor", cfg.stepsAccentColor)
            .putString("fontId", cfg.fontId)
            .putString("fontWeight", cfg.fontWeight)
            .putBoolean("fontItalic", cfg.fontItalic)
            .apply()
    }

    fun loadConfig(context: Context): StepsWaterConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return StepsWaterConfig(
            mode = p.getString("mode", "both") ?: "both",
            waterGoalMl = p.getInt("waterGoalMl", 2000).coerceIn(500, 10_000),
            waterStepMl = p.getInt("waterStepMl", 250).coerceIn(50, 1000),
            stepsGoal = p.getInt("stepsGoal", 8000).coerceIn(1000, 50_000),
            showGlassBg = p.getBoolean("showGlassBg", true),
            rectColor = p.getInt("rectColor", Color.WHITE),
            glassAlpha = p.getFloat("glassAlpha", 0.20f).coerceIn(0.06f, 0.80f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 22f).coerceIn(4f, 36f),
            textColor = p.getInt("textColor", Color.WHITE),
            subColor = p.getInt("subColor", Color.parseColor("#CBD5E1")),
            waterAccentColor = p.getInt("waterAccentColor", Color.parseColor("#38BDF8")),
            stepsAccentColor = p.getInt("stepsAccentColor", Color.parseColor("#34D399")),
            fontId = p.getString("fontId", "inter") ?: "inter",
            fontWeight = p.getString("fontWeight", "regular") ?: "regular",
            fontItalic = p.getBoolean("fontItalic", false)
        )
    }

    private fun saveState(context: Context, state: StepsWaterDailyState) {
        context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE).edit()
            .putString("dateKey", state.dateKey)
            .putInt("waterMl", state.waterMl.coerceIn(0, 20_000))
            .putInt("stepsToday", state.stepsToday.coerceIn(0, 200_000))
            .putFloat("sensorBaseline", state.sensorBaseline)
            .putFloat("lastSensorRaw", state.lastSensorRaw)
            .putInt("manualStepsOffset", state.manualStepsOffset.coerceAtLeast(0))
            .apply()
    }

    fun loadTodayState(context: Context): StepsWaterDailyState {
        val today = todayKey()
        val p = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
        val storedDate = p.getString("dateKey", "") ?: ""
        val lastRaw = p.getFloat("lastSensorRaw", -1f)

        if (storedDate != today) {
            val fresh = StepsWaterDailyState(
                dateKey = today,
                waterMl = 0,
                stepsToday = 0,
                sensorBaseline = lastRaw,
                lastSensorRaw = lastRaw,
                manualStepsOffset = 0
            )
            saveState(context, fresh)
            return fresh
        }

        return StepsWaterDailyState(
            dateKey = storedDate,
            waterMl = p.getInt("waterMl", 0).coerceIn(0, 20_000),
            stepsToday = p.getInt("stepsToday", 0).coerceIn(0, 200_000),
            sensorBaseline = p.getFloat("sensorBaseline", -1f),
            lastSensorRaw = lastRaw,
            manualStepsOffset = p.getInt("manualStepsOffset", 0).coerceAtLeast(0)
        )
    }

    fun addWater(context: Context, deltaMl: Int): StepsWaterDailyState {
        val cur = loadTodayState(context)
        val updated = cur.copy(waterMl = (cur.waterMl + deltaMl).coerceIn(0, 20_000))
        saveState(context, updated)
        return updated
    }

    fun resetWaterToday(context: Context): StepsWaterDailyState {
        val cur = loadTodayState(context)
        val updated = cur.copy(waterMl = 0)
        saveState(context, updated)
        return updated
    }

    fun onSensorStepReading(context: Context, rawTotalSteps: Float): StepsWaterDailyState {
        if (rawTotalSteps < 0f) return loadTodayState(context)
        val cur = loadTodayState(context)

        val updated = when {
            cur.sensorBaseline < 0f -> {
                cur.copy(
                    sensorBaseline = rawTotalSteps,
                    lastSensorRaw = rawTotalSteps,
                    stepsToday = cur.manualStepsOffset.coerceAtLeast(cur.stepsToday)
                )
            }
            rawTotalSteps < cur.lastSensorRaw -> {
                // После перезагрузки системный счётчик сбросился — сохраняем уже пройденные шаги
                val carried = cur.stepsToday.coerceAtLeast(0)
                cur.copy(
                    manualStepsOffset = carried,
                    sensorBaseline = rawTotalSteps,
                    lastSensorRaw = rawTotalSteps,
                    stepsToday = carried
                )
            }
            else -> {
                val delta = (rawTotalSteps - cur.sensorBaseline).toInt().coerceAtLeast(0)
                cur.copy(
                    lastSensorRaw = rawTotalSteps,
                    stepsToday = (cur.manualStepsOffset + delta).coerceIn(0, 200_000)
                )
            }
        }

        saveState(context, updated)
        return updated
    }

    fun formatStepsNumber(steps: Int): String {
        val s = steps.coerceAtLeast(0).toString()
        if (s.length <= 3) return s
        val sb = StringBuilder()
        for (i in s.indices) {
            if (i > 0 && (s.length - i) % 3 == 0) sb.append(' ')
            sb.append(s[i])
        }
        return sb.toString()
    }

    fun formatWaterAmount(ml: Int): String {
        return if (ml >= 1000) {
            val liters = ml / 1000f
            val formatted = String.format(Locale.US, "%.2f", liters).trimEnd('0').trimEnd('.')
            "$formatted л"
        } else {
            "$ml мл"
        }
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

    private fun drawDropletIcon(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        val path = Path().apply {
            moveTo(cx, cy - size * 0.48f)
            cubicTo(
                cx + size * 0.36f, cy - size * 0.02f,
                cx + size * 0.40f, cy + size * 0.44f,
                cx, cy + size * 0.46f
            )
            cubicTo(
                cx - size * 0.40f, cy + size * 0.44f,
                cx - size * 0.36f, cy - size * 0.02f,
                cx, cy - size * 0.48f
            )
            close()
        }
        canvas.drawPath(path, paint)
    }

    private fun drawStepsIcon(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        // Два минималистичных отпечатка стоп (левый выше, правый ниже)
        val footW = size * 0.24f
        val footH = size * 0.46f
        val heelR = size * 0.095f

        canvas.save()
        canvas.rotate(-10f, cx - size * 0.16f, cy - size * 0.06f)
        val leftSole = RectF(
            cx - size * 0.16f - footW / 2f,
            cy - size * 0.38f,
            cx - size * 0.16f + footW / 2f,
            cy - size * 0.38f + footH * 0.66f
        )
        canvas.drawOval(leftSole, paint)
        canvas.drawCircle(cx - size * 0.16f, leftSole.bottom + heelR * 1.15f, heelR, paint)
        canvas.restore()

        canvas.save()
        canvas.rotate(10f, cx + size * 0.16f, cy + size * 0.08f)
        val rightSole = RectF(
            cx + size * 0.16f - footW / 2f,
            cy - size * 0.16f,
            cx + size * 0.16f + footW / 2f,
            cy - size * 0.16f + footH * 0.66f
        )
        canvas.drawOval(rightSole, paint)
        canvas.drawCircle(cx + size * 0.16f, rightSole.bottom + heelR * 1.15f, heelR, paint)
        canvas.restore()
    }

    private fun drawMetricRing(
        context: Context,
        canvas: Canvas,
        area: RectF,
        valueText: String,
        goalText: String,
        progress: Float,
        accentColor: Int,
        isWater: Boolean,
        cfg: StepsWaterConfig
    ) {
        val textBlockH = (area.height() * 0.34f).coerceIn(22f, 44f)
        val ringAreaH = (area.height() - textBlockH).coerceAtLeast(32f)
        val ringDiameter = min(area.width() * 0.68f, ringAreaH * 0.90f).coerceIn(30f, 130f)
        val ringR = ringDiameter / 2f
        val strokeW = (ringDiameter * 0.125f).coerceIn(3.5f, 11f)

        val valSize = min(textBlockH * 0.50f, area.width() * 0.165f).coerceIn(11f, 24f)
        val subSize = (valSize * 0.68f).coerceIn(9f, 16f)

        val valPaint = buildTextPaint(context, cfg.fontId, "bold", cfg.fontItalic, cfg.textColor, valSize, Paint.Align.CENTER)
        val subPaint = buildTextPaint(context, cfg.fontId, cfg.fontWeight, cfg.fontItalic, cfg.subColor, subSize, Paint.Align.CENTER)
        val vFm = valPaint.fontMetrics
        val sFm = subPaint.fontMetrics
        val vH = vFm.descent - vFm.ascent
        val sH = sFm.descent - sFm.ascent

        val totalH = ringDiameter + 6f + vH + 2f + sH
        val startY = area.centerY() - totalH / 2f
        val cx = area.centerX()
        val ringCy = startY + ringR

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            color = cfg.textColor.withAlpha(0.16f)
        }
        val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            color = accentColor
        }

        val arcRect = RectF(cx - ringR, ringCy - ringR, cx + ringR, ringCy + ringR)
        canvas.drawCircle(cx, ringCy, ringR, trackPaint)
        val clamped = progress.coerceIn(0f, 1f)
        if (clamped > 0.005f) {
            val sweep = (360f * clamped).coerceAtLeast(8f)
            canvas.drawArc(arcRect, -90f, sweep, false, progressPaint)
        }

        val iconSize = (ringDiameter * 0.44f).coerceIn(12f, 44f)
        if (isWater) {
            drawDropletIcon(canvas, cx, ringCy, iconSize, accentColor.withAlpha(0.95f))
        } else {
            drawStepsIcon(canvas, cx, ringCy, iconSize, accentColor.withAlpha(0.95f))
        }

        val fittedVal = TextUtils.ellipsize(valueText, valPaint, area.width() * 0.92f, TextUtils.TruncateAt.END).toString()
        val fittedSub = TextUtils.ellipsize(goalText, subPaint, area.width() * 0.92f, TextUtils.TruncateAt.END).toString()

        val valTop = ringCy + ringR + 6f
        canvas.drawText(fittedVal, cx, valTop - vFm.ascent, valPaint)
        val subTop = valTop + vH + 2f
        canvas.drawText(fittedSub, cx, subTop - sFm.ascent, subPaint)
    }

    private fun drawWaterControls(
        context: Context,
        canvas: Canvas,
        controlsRect: RectF,
        cfg: StepsWaterConfig,
        pxPerDp: Float
    ) {
        val gap = (5f * pxPerDp).coerceIn(4f, 10f)
        val minusW = controlsRect.width() * 0.42f - gap * 0.5f
        val minusRect = RectF(
            controlsRect.left,
            controlsRect.top,
            controlsRect.left + minusW,
            controlsRect.bottom
        )
        val plusRect = RectF(
            minusRect.right + gap,
            controlsRect.top,
            controlsRect.right,
            controlsRect.bottom
        )
        val pillR = (min(controlsRect.height() * 0.46f, 14f * pxPerDp)).coerceAtLeast(6f)

        val minusBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = cfg.textColor.withAlpha(0.14f)
        }
        val minusBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.0f * pxPerDp).coerceIn(0.8f, 1.6f)
            color = cfg.textColor.withAlpha(0.24f)
        }
        canvas.drawRoundRect(minusRect, pillR, pillR, minusBg)
        canvas.drawRoundRect(minusRect, pillR, pillR, minusBorder)

        val plusBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = cfg.waterAccentColor.withAlpha(0.30f)
        }
        val plusBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.1f * pxPerDp).coerceIn(0.9f, 1.8f)
            color = cfg.waterAccentColor.withAlpha(0.75f)
        }
        canvas.drawRoundRect(plusRect, pillR, pillR, plusBg)
        canvas.drawRoundRect(plusRect, pillR, pillR, plusBorder)

        val btnTextSize = (controlsRect.height() * 0.44f).coerceIn(10f, 17f)
        val minusPaint = buildTextPaint(context, cfg.fontId, "bold", false, cfg.textColor, btnTextSize * 1.15f, Paint.Align.CENTER)
        val plusPaint = buildTextPaint(context, cfg.fontId, "bold", false, cfg.textColor, btnTextSize, Paint.Align.CENTER)
        val mFm = minusPaint.fontMetrics
        val pFm = plusPaint.fontMetrics

        canvas.drawText("−", minusRect.centerX(), minusRect.centerY() - (mFm.ascent + mFm.descent) / 2f, minusPaint)

        val fullLabel = "+${cfg.waterStepMl} мл"
        val shortLabel = "+${cfg.waterStepMl}"
        val plusText = if (plusPaint.measureText(fullLabel) <= plusRect.width() * 0.86f) fullLabel else shortLabel
        canvas.drawText(plusText, plusRect.centerX(), plusRect.centerY() - (pFm.ascent + pFm.descent) / 2f, plusPaint)
    }

    fun render(
        context: Context,
        width: Int,
        height: Int,
        widthDp: Float,
        heightDp: Float,
        cfg: StepsWaterConfig,
        stateOverride: StepsWaterDailyState? = null
    ): Bitmap {
        val w = width.coerceAtLeast(200)
        val h = height.coerceAtLeast(120)
        val safeWDp = widthDp.coerceAtLeast(110f)
        val safeHDp = heightDp.coerceAtLeast(90f)
        val pxPerDpX = w.toFloat() / safeWDp
        val pxPerDpY = h.toFloat() / safeHDp
        val pxPerDp = min(pxPerDpX, pxPerDpY)

        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val insetX = OUTER_PADDING_DP * pxPerDpX
        val insetY = OUTER_PADDING_DP * pxPerDpY
        val cardRect = RectF(insetX, insetY, w - insetX, h - insetY)
        val maxRadius = (min(cardRect.width(), cardRect.height()) * 0.38f).coerceAtLeast(6f)
        val radius = (cfg.cornerRadiusDp * pxPerDp).coerceIn(4f, maxRadius)
        val cardPath = Path().apply { addRoundRect(cardRect, radius, radius, Path.Direction.CW) }

        if (cfg.showGlassBg) {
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
                    Color.argb(44, 255, 255, 255),
                    Color.argb(0, 255, 255, 255),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(sheenRect, sheenPaint)
            canvas.restore()
        }

        val state = stateOverride ?: loadTodayState(context)
        val padX = (10f * pxPerDpX).coerceIn(8f, 22f)
        val padTop = (8f * pxPerDpY).coerceIn(6f, 18f)
        val padBottom = (7f * pxPerDpY).coerceIn(5f, 14f)

        val hasWaterControls = cfg.mode == "both" || cfg.mode == "water"
        val controlsH = if (hasWaterControls) (CONTROLS_HEIGHT_DP * pxPerDpY).coerceAtMost(cardRect.height() * 0.34f) else 0f
        val contentBottom = cardRect.bottom - controlsH - (if (hasWaterControls) 2f * pxPerDpY else padBottom)

        val stepsProgress = state.stepsToday.toFloat() / cfg.stepsGoal.toFloat().coerceAtLeast(1f)
        val waterProgress = state.waterMl.toFloat() / cfg.waterGoalMl.toFloat().coerceAtLeast(1f)

        when (cfg.mode) {
            "water" -> {
                val mainArea = RectF(cardRect.left + padX, cardRect.top + padTop, cardRect.right - padX, contentBottom)
                drawMetricRing(
                    context = context,
                    canvas = canvas,
                    area = mainArea,
                    valueText = formatWaterAmount(state.waterMl),
                    goalText = "из ${formatWaterAmount(cfg.waterGoalMl)}",
                    progress = waterProgress,
                    accentColor = cfg.waterAccentColor,
                    isWater = true,
                    cfg = cfg
                )
                val ctrlRect = RectF(
                    cardRect.left + padX,
                    cardRect.bottom - controlsH + 3f * pxPerDpY,
                    cardRect.right - padX,
                    cardRect.bottom - padBottom
                )
                drawWaterControls(context, canvas, ctrlRect, cfg, pxPerDp)
            }
            "steps" -> {
                val mainArea = RectF(cardRect.left + padX, cardRect.top + padTop, cardRect.right - padX, contentBottom)
                drawMetricRing(
                    context = context,
                    canvas = canvas,
                    area = mainArea,
                    valueText = formatStepsNumber(state.stepsToday),
                    goalText = "цель ${formatStepsNumber(cfg.stepsGoal)}",
                    progress = stepsProgress,
                    accentColor = cfg.stepsAccentColor,
                    isWater = false,
                    cfg = cfg
                )
            }
            else -> {
                // Режим "both": слева Шаги (0..50%), справа Вода (50..100%)
                val midX = cardRect.centerX()

                // Тонкий вертикальный разделитель по центру
                val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(34, 255, 255, 255)
                    strokeWidth = (0.9f * pxPerDp).coerceIn(0.8f, 1.4f)
                }
                canvas.drawLine(midX, cardRect.top + padTop * 1.4f, midX, cardRect.bottom - padBottom * 1.4f, divPaint)

                val stepsArea = RectF(cardRect.left + padX * 0.7f, cardRect.top + padTop, midX - padX * 0.5f, contentBottom)
                val waterArea = RectF(midX + padX * 0.5f, cardRect.top + padTop, cardRect.right - padX * 0.7f, contentBottom)

                drawMetricRing(
                    context = context,
                    canvas = canvas,
                    area = stepsArea,
                    valueText = formatStepsNumber(state.stepsToday),
                    goalText = "из ${formatStepsNumber(cfg.stepsGoal)}",
                    progress = stepsProgress,
                    accentColor = cfg.stepsAccentColor,
                    isWater = false,
                    cfg = cfg
                )

                drawMetricRing(
                    context = context,
                    canvas = canvas,
                    area = waterArea,
                    valueText = formatWaterAmount(state.waterMl),
                    goalText = "из ${formatWaterAmount(cfg.waterGoalMl)}",
                    progress = waterProgress,
                    accentColor = cfg.waterAccentColor,
                    isWater = true,
                    cfg = cfg
                )

                // Нижняя строка слева (бейдж % шагов) и справа (кнопки − / + для воды)
                val bottomTop = cardRect.bottom - controlsH + 3f * pxPerDpY
                val bottomBot = cardRect.bottom - padBottom
                val stepsPct = (stepsProgress * 100f).toInt().coerceIn(0, 999)
                val badgeRect = RectF(cardRect.left + padX * 0.8f, bottomTop, midX - padX * 0.6f, bottomBot)
                val pillR = (min(badgeRect.height() * 0.46f, 14f * pxPerDp)).coerceAtLeast(6f)
                val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = cfg.stepsAccentColor.withAlpha(0.18f)
                }
                canvas.drawRoundRect(badgeRect, pillR, pillR, badgeBg)

                val badgeTextSize = (badgeRect.height() * 0.42f).coerceIn(9.5f, 15f)
                val badgePaint = buildTextPaint(context, cfg.fontId, "bold", false, cfg.textColor.withAlpha(0.92f), badgeTextSize, Paint.Align.CENTER)
                val bFm = badgePaint.fontMetrics
                canvas.drawText(
                    "Шаги · $stepsPct%",
                    badgeRect.centerX(),
                    badgeRect.centerY() - (bFm.ascent + bFm.descent) / 2f,
                    badgePaint
                )

                val waterCtrlRect = RectF(midX + padX * 0.6f, bottomTop, cardRect.right - padX * 0.8f, bottomBot)
                drawWaterControls(context, canvas, waterCtrlRect, cfg, pxPerDp)
            }
        }

        if (cfg.showGlassBg) {
            val borderWidth = (1.6f * pxPerDp).coerceIn(1.2f, 2.5f)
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
