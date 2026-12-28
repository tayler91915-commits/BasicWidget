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
            Intent.ACTION_USER_PRESENT -> updateAll(context)
        }
    }

    companion object {
        private const val REQUEST_CODE_OPEN_SCHEDULE = 4204
        private const val MAX_SCHEDULE_PIXELS = 210_000f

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

            val widthDp = (if (rawW > 0) rawW else options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 280)).coerceAtLeast(120)
            val heightDp = (if (rawH > 0) rawH else options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200)).coerceAtLeast(90)

            var widthPx = (widthDp * density).roundToInt().coerceAtLeast(240)
            var heightPx = (heightDp * density).roundToInt().coerceAtLeast(160)

            val pixels = widthPx.toFloat() * heightPx.toFloat()
            if (pixels > MAX_SCHEDULE_PIXELS) {
                val ratio = sqrt(MAX_SCHEDULE_PIXELS / pixels)
                widthPx = (widthPx * ratio).roundToInt().coerceAtLeast(200)
                heightPx = (heightPx * ratio).roundToInt().coerceAtLeast(140)
            }

            val radiusScale = widthPx.toFloat() / (widthDp * density).coerceAtLeast(1f)
            val cfg = ScheduleWidgetRenderer.loadConfig(context)
            val bitmap = ScheduleWidgetRenderer.render(context, widthPx, heightPx, cfg, radiusScale)

            val views = RemoteViews(context.packageName, R.layout.schedule_widget_layout)
            views.setImageViewBitmap(R.id.schedule_widget_image, bitmap)
            views.setOnClickPendingIntent(R.id.schedule_widget_image, buildOpenAppPendingIntent(context))
            try {
                manager.updateAppWidget(id, views)
            } catch (_: Throwable) {
            }
        }
    }
}
