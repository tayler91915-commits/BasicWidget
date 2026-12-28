package com.galaxymode.basicwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.RemoteViews
import kotlin.math.roundToInt
import kotlin.math.sqrt

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        updateAll(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, manager, id)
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

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MY_PACKAGE_REPLACED -> updateAll(context)
        }
    }

    companion object {
        private const val REQUEST_CODE_OPEN_SCHEDULE = 4204
        private const val MAX_SCHEDULE_PIXELS = 110_000f      // ~440 КБ — безопасно для Binder и One UI
        private const val FALLBACK_SCHEDULE_PIXELS = 45_000f  // ~180 КБ — резервный рендер

        fun hasActiveWidgets(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            return manager.getAppWidgetIds(
                ComponentName(context, ScheduleWidgetProvider::class.java)
            ).isNotEmpty()
        }

        fun buildOpenAppPendingIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_section", "schedule")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_SCHEDULE,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            for (id in ids) updateWidget(context, manager, id)
        }

        private fun scaleToBudget(w: Int, h: Int, maxPixels: Float): Pair<Int, Int> {
            val pixels = w.toFloat() * h.toFloat()
            if (pixels <= maxPixels) return w to h
            val ratio = sqrt(maxPixels / pixels)
            return (w * ratio).roundToInt().coerceAtLeast(160) to
                (h * ratio).roundToInt().coerceAtLeast(100)
        }

        private fun pushRenderedBitmap(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            targetW: Int,
            targetH: Int,
            widthDp: Int,
            density: Float,
            cfg: ScheduleWidgetConfig
        ): Boolean {
            return try {
                val radiusScale = targetW.toFloat() / (widthDp * density).coerceAtLeast(1f)
                val bitmap = ScheduleWidgetRenderer.render(context, targetW, targetH, cfg, radiusScale)
                val views = RemoteViews(context.packageName, R.layout.schedule_widget_layout)
                views.setImageViewBitmap(R.id.schedule_widget_image, bitmap)
                views.setOnClickPendingIntent(R.id.schedule_widget_image, buildOpenAppPendingIntent(context))
                manager.updateAppWidget(id, views)
                true
            } catch (_: Throwable) {
                false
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
            }.coerceAtLeast(120)

            val heightDp = when {
                rawH > 0 -> rawH
                fallbackH > 0 -> fallbackH
                else -> 200
            }.coerceAtLeast(90)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(200)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(140)
            val cfg = ScheduleWidgetRenderer.loadConfig(context)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_SCHEDULE_PIXELS)
            val ok = pushRenderedBitmap(context, manager, id, w1, h1, widthDp, density, cfg)
            if (!ok) {
                val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_SCHEDULE_PIXELS)
                pushRenderedBitmap(context, manager, id, w2, h2, widthDp, density, cfg)
            }
        }
    }
}
