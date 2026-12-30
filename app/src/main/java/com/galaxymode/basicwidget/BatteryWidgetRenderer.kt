package com.galaxymode.basicwidget

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.*
import android.os.BatteryManager
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.ContextCompat
import org.json.JSONObject
import kotlin.math.min

data class BatteryDeviceInfo(
    val name: String,
    val level: Int,              // 0..100 или -1, если устройство не отдаёт %
    val isCharging: Boolean = false,
    val kind: String = "phone"   // "phone", "headphones", "watch", "bluetooth"
)

data class BatteryWidgetConfig(
    val style: String = "rings",         // "rings" | "bars"
    val showGlassBg: Boolean = true,
    val rectColor: Int = Color.WHITE,
    val glassAlpha: Float = 0.20f,
    val cornerRadiusDp: Float = 20f,
    val textColor: Int = Color.WHITE,
    val subColor: Int = Color.parseColor("#CBD5E1"),
    val accentColor: Int = Color.parseColor("#34D399"),
    val autoBatteryColor: Boolean = true,
    val showBluetooth: Boolean = true,
    val showDeviceNames: Boolean = true,
    val phoneName: String = "Телефон",
    val fontId: String = "inter",
    val fontWeight: String = "regular",  // "thin", "regular", "bold"
    val fontItalic: Boolean = false
)

object BatteryWidgetRenderer {

    private const val PREFS_NAME = "basic_battery_widget"
    private const val KEY_BT_CACHE = "bt_battery_cache"

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun luminance(color: Int): Float {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    }

    fun hasBluetoothPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun saveConfig(context: Context, cfg: BatteryWidgetConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("style", cfg.style)
            .putBoolean("showGlassBg", cfg.showGlassBg)
            .putInt("rectColor", cfg.rectColor)
            .putFloat("glassAlpha", cfg.glassAlpha.coerceIn(0.06f, 0.80f))
            .putFloat("cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(4f, 36f))
            .putInt("textColor", cfg.textColor)
            .putInt("subColor", cfg.subColor)
            .putInt("accentColor", cfg.accentColor)
            .putBoolean("autoBatteryColor", cfg.autoBatteryColor)
            .putBoolean("showBluetooth", cfg.showBluetooth)
            .putBoolean("showDeviceNames", cfg.showDeviceNames)
            .putString("phoneName", cfg.phoneName)
            .putString("fontId", cfg.fontId)
            .putString("fontWeight", cfg.fontWeight)
            .putBoolean("fontItalic", cfg.fontItalic)
            .apply()
    }

    fun loadConfig(context: Context): BatteryWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return BatteryWidgetConfig(
            style = p.getString("style", "rings") ?: "rings",
            showGlassBg = p.getBoolean("showGlassBg", true),
            rectColor = p.getInt("rectColor", Color.WHITE),
            glassAlpha = p.getFloat("glassAlpha", 0.20f).coerceIn(0.06f, 0.80f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 20f).coerceIn(4f, 36f),
            textColor = p.getInt("textColor", Color.WHITE),
            subColor = p.getInt("subColor", Color.parseColor("#CBD5E1")),
            accentColor = p.getInt("accentColor", Color.parseColor("#34D399")),
            autoBatteryColor = p.getBoolean("autoBatteryColor", true),
            showBluetooth = p.getBoolean("showBluetooth", true),
            showDeviceNames = p.getBoolean("showDeviceNames", true),
            phoneName = p.getString("phoneName", "Телефон") ?: "Телефон",
            fontId = p.getString("fontId", "inter") ?: "inter",
            fontWeight = p.getString("fontWeight", "regular") ?: "regular",
            fontItalic = p.getBoolean("fontItalic", false)
        )
    }

    fun updateCachedBluetoothBattery(context: Context, address: String?, level: Int) {
        if (address.isNullOrBlank() || level !in 0..100) return
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val obj = try {
                JSONObject(prefs.getString(KEY_BT_CACHE, "{}") ?: "{}")
            } catch (_: Exception) {
                JSONObject()
            }
            obj.put(address, level)
            prefs.edit().putString(KEY_BT_CACHE, obj.toString()).apply()
        } catch (_: Throwable) {
        }
    }

    fun clearCachedBluetoothBattery(context: Context, address: String?) {
        if (address.isNullOrBlank()) return
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val obj = try {
                JSONObject(prefs.getString(KEY_BT_CACHE, "{}") ?: "{}")
            } catch (_: Exception) {
                JSONObject()
            }
            obj.remove(address)
            prefs.edit().putString(KEY_BT_CACHE, obj.toString()).apply()
        } catch (_: Throwable) {
        }
    }

    private fun loadCachedBluetoothLevels(context: Context): Map<String, Int> {
        val result = mutableMapOf<String, Int>()
        try {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_BT_CACHE, null) ?: return result
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optInt(k, -1)
                if (v in 0..100) result[k] = v
            }
        } catch (_: Throwable) {
        }
        return result
    }

    fun readPhoneBattery(context: Context, customName: String = "Телефон"): BatteryDeviceInfo {
        var level = -1
        var isCharging = false
        try {
            val batteryStatus: Intent? = context.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )
            if (batteryStatus != null) {
                val rawLevel = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                if (rawLevel >= 0 && scale > 0) {
                    level = ((rawLevel * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
                }
                val status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            }
            if (level < 0) {
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                val cap = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                if (cap in 0..100) level = cap
            }
        } catch (_: Throwable) {
        }
        val safeName = customName.trim().ifEmpty { "Телефон" }
        return BatteryDeviceInfo(
            name = safeName,
            level = level.coerceIn(0, 100),
            isCharging = isCharging,
            kind = "phone"
        )
    }

    @SuppressLint("MissingPermission")
    private fun detectBluetoothKind(device: BluetoothDevice, name: String): String {
        val lower = name.lowercase()
        if (lower.contains("watch") || lower.contains("band") || lower.contains("fit") || lower.contains("часы")) {
            return "watch"
        }
        if (lower.contains("buds") || lower.contains("pods") || lower.contains("airpods") ||
            lower.contains("head") || lower.contains("ear") || lower.contains("wh-") || lower.contains("wf-")
        ) {
            return "headphones"
        }
        return try {
            when (device.bluetoothClass?.majorDeviceClass) {
                BluetoothClass.Device.Major.WEARABLE -> "watch"
                BluetoothClass.Device.Major.AUDIO_VIDEO -> "headphones"
                else -> "bluetooth"
            }
        } catch (_: Throwable) {
            "bluetooth"
        }
    }

    private fun isDeviceConnectedReflect(device: BluetoothDevice): Boolean {
        return try {
            val method = device.javaClass.getMethod("isConnected")
            (method.invoke(device) as? Boolean) == true
        } catch (_: Throwable) {
            false
        }
    }

    private fun getDeviceBatteryReflect(device: BluetoothDevice): Int {
        return try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val level = (method.invoke(device) as? Int) ?: -1
            if (level in 0..100) level else -1
        } catch (_: Throwable) {
            -1
        }
    }

    @SuppressLint("MissingPermission")
    fun readConnectedBluetoothDevices(context: Context): List<BatteryDeviceInfo> {
        if (!hasBluetoothPermission(context)) return emptyList()
        val list = mutableListOf<BatteryDeviceInfo>()
        try {
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = btManager?.adapter ?: return emptyList()
            if (!adapter.isEnabled) return emptyList()

            val cached = loadCachedBluetoothLevels(context)
            val bonded = adapter.bondedDevices ?: return emptyList()

            for (device in bonded) {
                if (!isDeviceConnectedReflect(device)) continue
                val devName = try {
                    device.name?.trim().orEmpty()
                } catch (_: Throwable) {
                    ""
                }.ifEmpty { "Bluetooth" }

                val reflectLevel = getDeviceBatteryReflect(device)
                val finalLevel = if (reflectLevel in 0..100) {
                    reflectLevel
                } else {
                    cached[device.address] ?: -1
                }
                list.add(
                    BatteryDeviceInfo(
                        name = devName,
                        level = finalLevel,
                        isCharging = false,
                        kind = detectBluetoothKind(device, devName)
                    )
                )
            }
        } catch (_: Throwable) {
        }
        return list.sortedByDescending { it.level }.take(3)
    }

    fun collectDevices(context: Context, cfg: BatteryWidgetConfig): List<BatteryDeviceInfo> {
        val result = mutableListOf<BatteryDeviceInfo>()
        result.add(readPhoneBattery(context, cfg.phoneName))
        if (cfg.showBluetooth) {
            result.addAll(readConnectedBluetoothDevices(context))
        }
        return result.take(4)
    }

    private fun resolveLevelColor(device: BatteryDeviceInfo, cfg: BatteryWidgetConfig): Int {
        if (!cfg.autoBatteryColor) return cfg.accentColor
        if (device.level < 0) return cfg.accentColor
        return when {
            device.isCharging -> Color.parseColor("#34D399")
            device.level <= 20 -> Color.parseColor("#FB7185")
            device.level <= 45 -> Color.parseColor("#FBBF24")
            else -> Color.parseColor("#34D399")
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

    private fun drawDeviceIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        kind: String,
        color: Int,
        strokeWidth: Float
    ) {
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }

        when (kind) {
            "phone" -> {
                val w = size * 0.56f
                val h = size * 0.90f
                val r = RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
                canvas.drawRoundRect(r, size * 0.14f, size * 0.14f, strokePaint)
                canvas.drawLine(
                    cx - w * 0.22f,
                    r.bottom - h * 0.16f,
                    cx + w * 0.22f,
                    r.bottom - h * 0.16f,
                    strokePaint
                )
            }
            "headphones" -> {
                val arcR = size * 0.36f
                val arcRect = RectF(cx - arcR, cy - arcR * 1.02f, cx + arcR, cy + arcR * 0.98f)
                canvas.drawArc(arcRect, 180f, 180f, false, strokePaint)
                val cupW = size * 0.20f
                val cupH = size * 0.34f
                val cupTop = cy - cupH * 0.10f
                val leftCup = RectF(cx - arcR - cupW * 0.35f, cupTop, cx - arcR + cupW * 0.65f, cupTop + cupH)
                val rightCup = RectF(cx + arcR - cupW * 0.65f, cupTop, cx + arcR + cupW * 0.35f, cupTop + cupH)
                canvas.drawRoundRect(leftCup, cupW * 0.45f, cupW * 0.45f, fillPaint)
                canvas.drawRoundRect(rightCup, cupW * 0.45f, cupW * 0.45f, fillPaint)
            }
            "watch" -> {
                val dial = size * 0.52f
                val dialRect = RectF(cx - dial / 2f, cy - dial / 2f, cx + dial / 2f, cy + dial / 2f)
                canvas.drawRoundRect(dialRect, size * 0.14f, size * 0.14f, strokePaint)
                val strapW = dial * 0.54f
                val strapH = size * 0.18f
                canvas.drawRect(cx - strapW / 2f, dialRect.top - strapH, cx + strapW / 2f, dialRect.top, fillPaint)
                canvas.drawRect(cx - strapW / 2f, dialRect.bottom, cx + strapW / 2f, dialRect.bottom + strapH, fillPaint)
            }
            else -> {
                val h = size * 0.44f
                val w = size * 0.26f
                val p = Path().apply {
                    moveTo(cx - w * 0.65f, cy - h * 0.48f)
                    lineTo(cx + w * 0.75f, cy + h * 0.48f)
                    lineTo(cx, cy + h)
                    lineTo(cx, cy - h)
                    lineTo(cx + w * 0.75f, cy - h * 0.48f)
                    lineTo(cx - w * 0.65f, cy + h * 0.48f)
                }
                canvas.drawPath(p, strokePaint)
            }
        }
    }

    private fun drawBoltIcon(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        val path = Path().apply {
            moveTo(cx + size * 0.10f, cy - size * 0.52f)
            lineTo(cx - size * 0.34f, cy + size * 0.06f)
            lineTo(cx - size * 0.02f, cy + size * 0.06f)
            lineTo(cx - size * 0.14f, cy + size * 0.52f)
            lineTo(cx + size * 0.34f, cy - size * 0.08f)
            lineTo(cx + size * 0.02f, cy - size * 0.08f)
            close()
        }
        canvas.drawPath(path, paint)
    }

    private fun drawRingsLayout(
        context: Context,
        canvas: Canvas,
        inner: RectF,
        devices: List<BatteryDeviceInfo>,
        cfg: BatteryWidgetConfig
    ) {
        val count = devices.size.coerceAtLeast(1)
        val slotW = inner.width() / count.toFloat()
        val showNames = cfg.showDeviceNames

        val labelAreaH = if (showNames) (inner.height() * 0.24f).coerceIn(13f, 26f) else 0f
        val pctAreaH = (inner.height() * 0.22f).coerceIn(13f, 28f)
        val ringAreaH = (inner.height() - labelAreaH - pctAreaH).coerceAtLeast(28f)

        val ringDiameter = min(slotW * 0.72f, ringAreaH * 0.90f).coerceIn(26f, 130f)
        val ringRadius = ringDiameter / 2f
        val strokeW = (ringDiameter * 0.125f).coerceIn(3.5f, 11f)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            color = cfg.textColor.withAlpha(0.16f)
        }
        val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
        }

        val pctSize = min(pctAreaH * 0.80f, slotW * 0.24f).coerceIn(11f, 26f)
        val nameSize = min(labelAreaH * 0.70f, slotW * 0.18f).coerceIn(9.5f, 17f)

        val pctPaint = buildTextPaint(
            context, cfg.fontId, "bold", cfg.fontItalic,
            cfg.textColor, pctSize, Paint.Align.CENTER
        )
        val namePaint = buildTextPaint(
            context, cfg.fontId, cfg.fontWeight, cfg.fontItalic,
            cfg.subColor, nameSize, Paint.Align.CENTER
        )

        val pctFm = pctPaint.fontMetrics
        val nameFm = namePaint.fontMetrics

        val contentH = ringDiameter + (pctFm.descent - pctFm.ascent) +
            (if (showNames) (nameFm.descent - nameFm.ascent) + 4f else 0f) + 6f
        val startY = inner.centerY() - contentH / 2f
        val ringCy = startY + ringRadius

        for (i in devices.indices) {
            val dev = devices[i]
            val cx = inner.left + slotW * (i + 0.5f)
            val arcRect = RectF(cx - ringRadius, ringCy - ringRadius, cx + ringRadius, ringCy + ringRadius)

            canvas.drawCircle(cx, ringCy, ringRadius, trackPaint)

            val levelColor = resolveLevelColor(dev, cfg)
            val sweep = if (dev.level >= 0) {
                (360f * (dev.level.coerceIn(0, 100) / 100f)).coerceAtLeast(if (dev.level > 0) 6f else 0f)
            } else {
                360f
            }
            progressPaint.color = if (dev.level >= 0) levelColor else levelColor.withAlpha(0.55f)
            if (sweep > 0f) {
                canvas.drawArc(arcRect, -90f, sweep, false, progressPaint)
            }

            val iconSize = (ringDiameter * 0.44f).coerceIn(12f, 44f)
            val iconStroke = (iconSize * 0.095f).coerceIn(1.4f, 3.2f)
            drawDeviceIcon(canvas, cx, ringCy, iconSize, dev.kind, cfg.textColor.withAlpha(0.92f), iconStroke)

            if (dev.isCharging) {
                val boltSize = (ringDiameter * 0.24f).coerceIn(8f, 18f)
                drawBoltIcon(canvas, cx + ringRadius * 0.72f, ringCy - ringRadius * 0.72f, boltSize, levelColor)
            }

            val pctStr = if (dev.level >= 0) "${dev.level}%" else "Подкл."
            val pctTop = ringCy + ringRadius + 5f
            val pctBaseline = pctTop - pctFm.ascent
            canvas.drawText(pctStr, cx, pctBaseline, pctPaint)

            if (showNames) {
                val nameTop = pctTop + (pctFm.descent - pctFm.ascent) + 2f
                val nameBaseline = nameTop - nameFm.ascent
                val fittedName = TextUtils.ellipsize(
                    dev.name,
                    namePaint,
                    (slotW * 0.90f).coerceAtLeast(24f),
                    TextUtils.TruncateAt.END
                ).toString()
                canvas.drawText(fittedName, cx, nameBaseline, namePaint)
            }
        }
    }

    private fun drawBarsLayout(
        context: Context,
        canvas: Canvas,
        inner: RectF,
        devices: List<BatteryDeviceInfo>,
        cfg: BatteryWidgetConfig
    ) {
        val count = devices.size.coerceAtLeast(1)
        val rowH = inner.height() / count.toFloat()

        val labelSize = min(rowH * 0.34f, inner.width() * 0.075f).coerceIn(10.5f, 22f)
        val namePaint = buildTextPaint(
            context, cfg.fontId, cfg.fontWeight, cfg.fontItalic,
            cfg.textColor, labelSize, Paint.Align.LEFT
        )
        val pctPaint = buildTextPaint(
            context, cfg.fontId, "bold", cfg.fontItalic,
            cfg.textColor, labelSize, Paint.Align.RIGHT
        )
        val nameFm = namePaint.fontMetrics

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = cfg.textColor.withAlpha(0.16f)
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        val iconSize = (labelSize * 1.15f).coerceIn(12f, 26f)
        val iconStroke = (iconSize * 0.095f).coerceIn(1.3f, 2.5f)
        val barH = (rowH * 0.19f).coerceIn(5f, 12f)
        val barR = barH / 2f

        for (i in devices.indices) {
            val dev = devices[i]
            val rowTop = inner.top + i * rowH
            val rowCenterY = rowTop + rowH / 2f

            val textRowCenterY = rowCenterY - barH * 0.72f
            val barTop = rowCenterY + barH * 0.25f
            val barRect = RectF(inner.left, barTop, inner.right, barTop + barH)

            val levelColor = resolveLevelColor(dev, cfg)

            // Иконка слева
            val iconCx = inner.left + iconSize * 0.45f
            drawDeviceIcon(canvas, iconCx, textRowCenterY, iconSize, dev.kind, cfg.textColor.withAlpha(0.92f), iconStroke)

            // Процент справа (+ молния при зарядке)
            val pctStr = if (dev.level >= 0) "${dev.level}%" else "Подкл."
            val pctW = pctPaint.measureText(pctStr)
            val baseline = textRowCenterY - (nameFm.ascent + nameFm.descent) / 2f
            canvas.drawText(pctStr, inner.right, baseline, pctPaint)

            val boltExtraW = if (dev.isCharging) {
                val boltSize = (labelSize * 0.85f).coerceIn(9f, 18f)
                drawBoltIcon(canvas, inner.right - pctW - boltSize * 0.65f, textRowCenterY, boltSize, levelColor)
                boltSize * 1.25f
            } else {
                0f
            }

            // Название устройства
            val nameLeft = inner.left + iconSize * 1.15f
            val maxNameW = (inner.right - nameLeft - pctW - boltExtraW - 10f).coerceAtLeast(24f)
            val fittedName = TextUtils.ellipsize(dev.name, namePaint, maxNameW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(fittedName, nameLeft, baseline, namePaint)

            // Шкала прогресса
            canvas.drawRoundRect(barRect, barR, barR, trackPaint)
            val fraction = if (dev.level >= 0) (dev.level.coerceIn(0, 100) / 100f) else 1f
            val fillW = (barRect.width() * fraction).coerceAtLeast(if (dev.level > 0) barH else 0f)
            if (fillW > 0f) {
                fillPaint.color = if (dev.level >= 0) levelColor else levelColor.withAlpha(0.50f)
                val fillRect = RectF(barRect.left, barRect.top, barRect.left + fillW, barRect.bottom)
                canvas.drawRoundRect(fillRect, barR, barR, fillPaint)
            }
        }
    }

    fun render(
        context: Context,
        width: Int,
        height: Int,
        cfg: BatteryWidgetConfig,
        radiusScale: Float = 1f,
        devicesOverride: List<BatteryDeviceInfo>? = null
    ): Bitmap {
        val w = width.coerceAtLeast(200)
        val h = height.coerceAtLeast(100)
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
            // 1. Мягкая парящая тень (без saveLayer — стабильно на One UI)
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

        val devices = devicesOverride ?: collectDevices(context, cfg)
        val padX = (cardRect.width() * 0.065f).coerceIn(12f, 28f)
        val padY = (cardRect.height() * 0.10f).coerceIn(8f, 20f)
        val inner = RectF(
            cardRect.left + padX,
            cardRect.top + padY,
            cardRect.right - padX,
            cardRect.bottom - padY
        )

        if (cfg.style == "bars") {
            drawBarsLayout(context, canvas, inner, devices, cfg)
        } else {
            drawRingsLayout(context, canvas, inner, devices, cfg)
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
