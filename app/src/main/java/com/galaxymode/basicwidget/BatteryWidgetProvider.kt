package com.galaxymode.basicwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import kotlin.math.roundToInt
import kotlin.math.sqrt

class BatteryWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        updateAll(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, manager, id)
        scheduleNextRefresh(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        updateWidget(context, manager, id)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelRefresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_BT_BATTERY_LEVEL_CHANGED -> {
                try {
                    val device = extractBluetoothDevice(intent)
                    val level = intent.getIntExtra(EXTRA_BT_BATTERY_LEVEL, -1)
                    if (device != null && level in 0..100) {
                        BatteryWidgetRenderer.updateCachedBluetoothBattery(context, device.address, level)
                    }
                } catch (_: Throwable) {
                }
                updateAll(context)
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                try {
                    val device = extractBluetoothDevice(intent)
                    if (device != null) {
                        BatteryWidgetRenderer.clearCachedBluetoothBattery(context, device.address)
                    }
                } catch (_: Throwable) {
                }
                updateAll(context)
            }
            ACTION_BATTERY_TICK,
            BluetoothDevice.ACTION_ACL_CONNECTED,
            BluetoothAdapter.ACTION_STATE_CHANGED,
            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_POWER_DISCONNECTED,
            Intent.ACTION_BATTERY_LOW,
            Intent.ACTION_BATTERY_OKAY,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MY_PACKAGE_REPLACED -> updateAll(context)
        }
    }

    companion object {
        const val ACTION_BATTERY_TICK = "com.galaxymode.basicwidget.ACTION_BATTERY_TICK"
        const val ACTION_BT_BATTERY_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BT_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"

        private const val REQUEST_CODE_OPEN_BATTERY = 4701
        private const val REQUEST_CODE_REFRESH_ALARM = 4702
        private const val REFRESH_INTERVAL_MS = 5L * 60L * 1000L
        private const val MAX_BATTERY_PIXELS = 85_000f
        private const val FALLBACK_BATTERY_PIXELS = 38_000f

        private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
        }

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, BatteryWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        fun buildOpenAppPendingIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_section", "battery")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_BATTERY,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildTickPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, BatteryWidgetProvider::class.java).apply {
                action = ACTION_BATTERY_TICK
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_REFRESH_ALARM,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun scheduleNextRefresh(context: Context) {
            if (!hasActiveWidgets(context)) {
                cancelRefresh(context)
                return
            }
            val triggerAtMs = System.currentTimeMillis() + REFRESH_INTERVAL_MS
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pending = buildTickPendingIntent(context)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC, triggerAtMs, pending)
                } else {
                    am.set(AlarmManager.RTC, triggerAtMs, pending)
                }
            } catch (_: Throwable) {
                try {
                    am.set(AlarmManager.RTC, triggerAtMs, pending)
                } catch (_: Throwable) {
                }
            }
        }

        fun cancelRefresh(context: Context) {
            try {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.cancel(buildTickPendingIntent(context))
            } catch (_: Throwable) {
            }
        }

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, BatteryWidgetProvider::class.java))
                if (ids.isEmpty()) {
                    cancelRefresh(context)
                    return
                }
                for (id in ids) updateWidget(context, manager, id)
                scheduleNextRefresh(context)
            } catch (_: Throwable) {
            }
        }

        private fun scaleToBudget(w: Int, h: Int, maxPixels: Float): Pair<Int, Int> {
            val pixels = w.toFloat() * h.toFloat()
            if (pixels <= maxPixels) return w to h
            val ratio = sqrt(maxPixels / pixels)
            return (w * ratio).roundToInt().coerceAtLeast(160) to
                (h * ratio).roundToInt().coerceAtLeast(88)
        }

        private fun pushRenderedBitmap(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            targetW: Int,
            targetH: Int,
            widthDp: Int,
            density: Float,
            cfg: BatteryWidgetConfig
        ): Boolean {
            return try {
                val radiusScale = targetW.toFloat() / (widthDp * density).coerceAtLeast(1f)
                val bitmap = BatteryWidgetRenderer.render(
                    context = context,
                    width = targetW,
                    height = targetH,
                    cfg = cfg,
                    radiusScale = radiusScale
                )
                val views = RemoteViews(context.packageName, R.layout.battery_widget_layout)
                views.setViewVisibility(R.id.battery_widget_fallback, View.GONE)
                views.setViewVisibility(R.id.battery_widget_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.battery_widget_image, bitmap)
                views.setOnClickPendingIntent(R.id.battery_widget_root, buildOpenAppPendingIntent(context))
                manager.updateAppWidget(id, views)
                true
            } catch (_: Throwable) {
                false
            }
        }

        private fun pushNativeFallback(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            cfg: BatteryWidgetConfig
        ) {
            try {
                val devices = BatteryWidgetRenderer.collectDevices(context, cfg)
                val phone = devices.firstOrNull() ?: BatteryWidgetRenderer.readPhoneBattery(context, cfg.phoneName)
                val btCount = (devices.size - 1).coerceAtLeast(0)
                val views = RemoteViews(context.packageName, R.layout.battery_widget_layout)
                views.setViewVisibility(R.id.battery_widget_image, View.GONE)
                views.setViewVisibility(R.id.battery_widget_fallback, View.VISIBLE)
                views.setTextViewText(
                    R.id.battery_fallback_title,
                    "${phone.name}: ${phone.level}%" + if (phone.isCharging) " ⚡" else ""
                )
                views.setTextViewText(
                    R.id.battery_fallback_sub,
                    if (btCount > 0) "Подключено Bluetooth-устройств: $btCount" else "Нажмите для настройки"
                )
                views.setTextColor(R.id.battery_fallback_title, cfg.textColor)
                views.setTextColor(R.id.battery_fallback_sub, cfg.subColor)
                views.setOnClickPendingIntent(R.id.battery_widget_root, buildOpenAppPendingIntent(context))
                manager.updateAppWidget(id, views)
            } catch (_: Throwable) {
            }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, id: Int) {
            val options = manager.getAppWidgetOptions(id)
            val density = context.resources.displayMetrics.density
            val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

            val rawW = if (isLandscape) {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
            } else {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            }
            val rawH = if (isLandscape) {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            } else {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            }
            val fallbackW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
            val fallbackH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)

            val widthDp = when {
                rawW > 0 -> rawW
                fallbackW > 0 -> fallbackW
                else -> 280
            }.coerceAtLeast(140)

            val heightDp = when {
                rawH > 0 -> rawH
                fallbackH > 0 -> fallbackH
                else -> 120
            }.coerceAtLeast(76)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(200)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(100)
            val cfg = BatteryWidgetRenderer.loadConfig(context)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_BATTERY_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w1, h1, widthDp, density, cfg)) return

            val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_BATTERY_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w2, h2, widthDp, density, cfg)) return

            pushNativeFallback(context, manager, id, cfg)
        }
    }
}
