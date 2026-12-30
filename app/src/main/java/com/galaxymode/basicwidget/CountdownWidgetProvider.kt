package com.galaxymode.basicwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import kotlin.math.roundToInt
import kotlin.math.sqrt

class CountdownWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        updateAll(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, manager, id)
        scheduleNextMidnightUpdate(context)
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

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (id in appWidgetIds) {
            try {
                CountdownWidgetRenderer.deleteConfig(context, id)
            } catch (_: Throwable) {
            }
        }
        if (!hasActiveWidgets(context)) {
            cancelMidnightUpdate(context)
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelMidnightUpdate(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_COUNTDOWN_MIDNIGHT,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MY_PACKAGE_REPLACED -> updateAll(context)
        }
    }

    companion object {
        const val ACTION_COUNTDOWN_MIDNIGHT = "com.galaxymode.basicwidget.ACTION_COUNTDOWN_MIDNIGHT"
        private const val REQUEST_CODE_OPEN_COUNTDOWN_BASE = 46_000
        private const val REQUEST_CODE_MIDNIGHT_ALARM = 4502
        private const val MAX_COUNTDOWN_PIXELS = 85_000f
        private const val FALLBACK_COUNTDOWN_PIXELS = 38_000f

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, CountdownWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        fun buildOpenAppPendingIntent(
            context: Context,
            widgetId: Int = CountdownWidgetRenderer.DEFAULT_WIDGET_ID
        ): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                data = Uri.parse("basicwidget://open/countdown/$widgetId")
                putExtra("open_section", "countdown")
                if (widgetId > 0) {
                    putExtra("widget_id", widgetId)
                }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            val reqCode = REQUEST_CODE_OPEN_COUNTDOWN_BASE + (widgetId.coerceAtLeast(0) and 0x3FF)
            return PendingIntent.getActivity(
                context,
                reqCode,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildMidnightPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, CountdownWidgetProvider::class.java).apply {
                action = ACTION_COUNTDOWN_MIDNIGHT
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_MIDNIGHT_ALARM,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun scheduleNextMidnightUpdate(context: Context) {
            if (!hasActiveWidgets(context)) {
                cancelMidnightUpdate(context)
                return
            }
            val nextMidnightMs = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 3)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pending = buildMidnightPendingIntent(context)
            try {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                        if (am.canScheduleExactAlarms()) {
                            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMidnightMs, pending)
                        } else {
                            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMidnightMs, pending)
                        }
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMidnightMs, pending)
                    }
                    else -> {
                        am.setExact(AlarmManager.RTC_WAKEUP, nextMidnightMs, pending)
                    }
                }
            } catch (_: Throwable) {
                try {
                    am.set(AlarmManager.RTC_WAKEUP, nextMidnightMs, pending)
                } catch (_: Throwable) {
                }
            }
        }

        fun cancelMidnightUpdate(context: Context) {
            try {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.cancel(buildMidnightPendingIntent(context))
            } catch (_: Throwable) {
            }
        }

        fun updateWidgetById(context: Context, widgetId: Int) {
            if (widgetId <= 0) {
                updateAll(context)
                return
            }
            try {
                val manager = AppWidgetManager.getInstance(context)
                updateWidget(context, manager, widgetId)
                scheduleNextMidnightUpdate(context)
            } catch (_: Throwable) {
            }
        }

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, CountdownWidgetProvider::class.java))
                if (ids.isEmpty()) {
                    cancelMidnightUpdate(context)
                    return
                }
                for (id in ids) updateWidget(context, manager, id)
                scheduleNextMidnightUpdate(context)
            } catch (_: Throwable) {
            }
        }

        private fun scaleToBudget(w: Int, h: Int, maxPixels: Float): Pair<Int, Int> {
            val pixels = w.toFloat() * h.toFloat()
            if (pixels <= maxPixels) return w to h
            val ratio = sqrt(maxPixels / pixels)
            return (w * ratio).roundToInt().coerceAtLeast(160) to
                (h * ratio).roundToInt().coerceAtLeast(90)
        }

        private fun pushRenderedBitmap(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            targetW: Int,
            targetH: Int,
            widthDp: Int,
            density: Float,
            cfg: CountdownWidgetConfig
        ): Boolean {
            return try {
                val radiusScale = targetW.toFloat() / (widthDp * density).coerceAtLeast(1f)
                val bitmap = CountdownWidgetRenderer.render(
                    context = context,
                    width = targetW,
                    height = targetH,
                    cfg = cfg,
                    radiusScale = radiusScale,
                    nowMs = System.currentTimeMillis()
                )
                val views = RemoteViews(context.packageName, R.layout.countdown_widget_layout)
                views.setViewVisibility(R.id.countdown_widget_fallback, View.GONE)
                views.setViewVisibility(R.id.countdown_widget_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.countdown_widget_image, bitmap)
                views.setOnClickPendingIntent(R.id.countdown_widget_root, buildOpenAppPendingIntent(context, id))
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
            cfg: CountdownWidgetConfig
        ) {
            try {
                val info = CountdownWidgetRenderer.computeDisplayInfo(cfg)
                val views = RemoteViews(context.packageName, R.layout.countdown_widget_layout)
                views.setViewVisibility(R.id.countdown_widget_image, View.GONE)
                views.setViewVisibility(R.id.countdown_widget_fallback, View.VISIBLE)
                views.setTextViewText(R.id.countdown_fallback_title, cfg.title.trim().ifEmpty { "Событие" })
                views.setTextViewText(R.id.countdown_fallback_number, info.numberText)
                views.setTextViewText(R.id.countdown_fallback_sub, info.subtitleText)
                views.setTextColor(R.id.countdown_fallback_title, cfg.textColor)
                views.setTextColor(R.id.countdown_fallback_number, cfg.numberColorStart)
                views.setTextColor(R.id.countdown_fallback_sub, cfg.subColor)
                views.setOnClickPendingIntent(R.id.countdown_widget_root, buildOpenAppPendingIntent(context, id))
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
                else -> 180
            }.coerceAtLeast(110)

            val heightDp = when {
                rawH > 0 -> rawH
                fallbackH > 0 -> fallbackH
                else -> 180
            }.coerceAtLeast(80)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(200)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(110)
            val cfg = CountdownWidgetRenderer.loadConfig(context, id)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_COUNTDOWN_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w1, h1, widthDp, density, cfg)) return

            val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_COUNTDOWN_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w2, h2, widthDp, density, cfg)) return

            pushNativeFallback(context, manager, id, cfg)
        }
    }
}
