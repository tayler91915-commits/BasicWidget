package com.galaxymode.basicwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import kotlin.math.sqrt

class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        refreshAsync(context, forceFetch = true)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, manager, id)
        scheduleNextRefresh(context)
        refreshAsync(context, forceFetch = false)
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
            ACTION_WEATHER_TICK -> {
                val pending = goAsync()
                executor.execute {
                    try {
                        val cfg = WeatherWidgetRenderer.loadConfig(context)
                        WeatherWidgetRenderer.fetchWeather(context, cfg)
                        updateAll(context)
                    } catch (_: Throwable) {
                    } finally {
                        try { pending.finish() } catch (_: Throwable) {}
                    }
                }
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                updateAll(context)
                refreshAsync(context, forceFetch = false)
            }
        }
    }

    companion object {
        const val ACTION_WEATHER_TICK = "com.galaxymode.basicwidget.ACTION_WEATHER_TICK"

        private const val REQUEST_CODE_OPEN_WEATHER = 5201
        private const val REQUEST_CODE_WEATHER_ALARM = 5202
        private const val REFRESH_INTERVAL_MS = 30L * 60L * 1000L
        private const val CACHE_TTL_MS = 20L * 60L * 1000L
        private const val MAX_WEATHER_PIXELS = 85_000f
        private const val FALLBACK_WEATHER_PIXELS = 38_000f

        private val executor = Executors.newSingleThreadExecutor()

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, WeatherWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        fun buildOpenAppPendingIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_section", "weather")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_WEATHER,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildTickPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, WeatherWidgetProvider::class.java).apply {
                action = ACTION_WEATHER_TICK
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_WEATHER_ALARM,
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
                try { am.set(AlarmManager.RTC, triggerAtMs, pending) } catch (_: Throwable) {}
            }
        }

        fun cancelRefresh(context: Context) {
            try {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.cancel(buildTickPendingIntent(context))
            } catch (_: Throwable) {
            }
        }

        fun refreshAsync(context: Context, forceFetch: Boolean = false) {
            val appCtx = context.applicationContext
            executor.execute {
                try {
                    val cached = WeatherWidgetRenderer.loadCache(appCtx)
                    val isStale = cached == null ||
                        (System.currentTimeMillis() - cached.updatedAtMs) > CACHE_TTL_MS
                    if (forceFetch || isStale) {
                        val cfg = WeatherWidgetRenderer.loadConfig(appCtx)
                        WeatherWidgetRenderer.fetchWeather(appCtx, cfg)
                    }
                    updateAll(appCtx)
                } catch (_: Throwable) {
                }
            }
        }

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, WeatherWidgetProvider::class.java))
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
                (h * ratio).roundToInt().coerceAtLeast(96)
        }

        private fun pushRenderedBitmap(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            targetW: Int,
            targetH: Int,
            widthDp: Int,
            density: Float,
            cfg: WeatherWidgetConfig
        ): Boolean {
            return try {
                val radiusScale = targetW.toFloat() / (widthDp * density).coerceAtLeast(1f)
                val bitmap = WeatherWidgetRenderer.render(
                    context = context,
                    width = targetW,
                    height = targetH,
                    cfg = cfg,
                    radiusScale = radiusScale
                )
                val views = RemoteViews(context.packageName, R.layout.weather_widget_layout)
                views.setViewVisibility(R.id.weather_widget_fallback, View.GONE)
                views.setViewVisibility(R.id.weather_widget_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.weather_widget_image, bitmap)
                views.setOnClickPendingIntent(R.id.weather_widget_root, buildOpenAppPendingIntent(context))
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
            cfg: WeatherWidgetConfig
        ) {
            try {
                val cached = WeatherWidgetRenderer.loadCache(context)
                val tempText = if (cached != null) {
                    val sign = if (cached.tempC > 0) "+" else ""
                    "${cfg.cityName}: $sign${cached.tempC}°"
                } else {
                    cfg.cityName
                }
                val subText = if (cached != null) {
                    WeatherWidgetRenderer.describeWeatherCode(cached.weatherCode)
                } else {
                    "Нажмите для обновления"
                }
                val views = RemoteViews(context.packageName, R.layout.weather_widget_layout)
                views.setViewVisibility(R.id.weather_widget_image, View.GONE)
                views.setViewVisibility(R.id.weather_widget_fallback, View.VISIBLE)
                views.setTextViewText(R.id.weather_fallback_title, tempText)
                views.setTextViewText(R.id.weather_fallback_sub, subText)
                views.setTextColor(R.id.weather_fallback_title, cfg.textColor)
                views.setTextColor(R.id.weather_fallback_sub, cfg.subColor)
                views.setOnClickPendingIntent(R.id.weather_widget_root, buildOpenAppPendingIntent(context))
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
            }.coerceAtLeast(150)

            val heightDp = when {
                rawH > 0 -> rawH
                fallbackH > 0 -> fallbackH
                else -> 140
            }.coerceAtLeast(90)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(220)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(120)
            val cfg = WeatherWidgetRenderer.loadConfig(context)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_WEATHER_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w1, h1, widthDp, density, cfg)) return

            val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_WEATHER_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w2, h2, widthDp, density, cfg)) return

            pushNativeFallback(context, manager, id, cfg)
        }
    }
}
