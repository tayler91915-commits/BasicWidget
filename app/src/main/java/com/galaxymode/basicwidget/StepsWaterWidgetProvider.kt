package com.galaxymode.basicwidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlin.math.sqrt

class StepsWaterWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        syncStepsFromSensor(context)
        updateAll(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, manager, id)
        scheduleNextMidnightUpdate(context)
        syncStepsFromSensor(context)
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
        cancelMidnightUpdate(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WATER_ADD -> {
                val cfg = StepsWaterWidgetRenderer.loadConfig(context)
                StepsWaterWidgetRenderer.addWater(context, cfg.waterStepMl)
                updateAll(context)
            }
            ACTION_WATER_SUB -> {
                val cfg = StepsWaterWidgetRenderer.loadConfig(context)
                StepsWaterWidgetRenderer.addWater(context, -cfg.waterStepMl)
                updateAll(context)
            }
            ACTION_STEPS_SYNC -> {
                val pending = goAsync()
                syncStepsFromSensor(context) {
                    updateAll(context)
                    try { pending.finish() } catch (_: Throwable) {}
                }
            }
            ACTION_STEPS_WATER_MIDNIGHT,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                updateAll(context)
                val pending = goAsync()
                syncStepsFromSensor(context) {
                    updateAll(context)
                    try { pending.finish() } catch (_: Throwable) {}
                }
            }
        }
    }

    companion object {
        const val ACTION_WATER_ADD = "com.galaxymode.basicwidget.ACTION_WATER_ADD"
        const val ACTION_WATER_SUB = "com.galaxymode.basicwidget.ACTION_WATER_SUB"
        const val ACTION_STEPS_SYNC = "com.galaxymode.basicwidget.ACTION_STEPS_SYNC"
        const val ACTION_STEPS_WATER_MIDNIGHT = "com.galaxymode.basicwidget.ACTION_STEPS_WATER_MIDNIGHT"

        private const val REQUEST_CODE_OPEN = 5401
        private const val REQUEST_CODE_ADD = 5402
        private const val REQUEST_CODE_SUB = 5403
        private const val REQUEST_CODE_SYNC = 5404
        private const val REQUEST_CODE_MIDNIGHT = 5405

        private const val MAX_PIXELS = 90_000f
        private const val FALLBACK_PIXELS = 40_000f

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, StepsWaterWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        fun buildOpenAppPendingIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_section", "steps_water")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildActionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, StepsWaterWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun syncStepsFromSensor(
            context: Context,
            onDone: (() -> Unit)? = null
        ) {
            val appCtx = context.applicationContext
            if (!StepsWaterWidgetRenderer.hasActivityPermission(appCtx)) {
                onDone?.invoke()
                return
            }
            val sm = appCtx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            if (sm == null || sensor == null) {
                onDone?.invoke()
                return
            }

            val completed = AtomicBoolean(false)
            val handler = Handler(Looper.getMainLooper())
            lateinit var listener: SensorEventListener

            val finish = {
                if (completed.compareAndSet(false, true)) {
                    try {
                        sm.unregisterListener(listener)
                    } catch (_: Throwable) {
                    }
                    onDone?.invoke()
                }
            }

            listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    val raw = event?.values?.firstOrNull() ?: return
                    try {
                        StepsWaterWidgetRenderer.onSensorStepReading(appCtx, raw)
                    } catch (_: Throwable) {
                    }
                    finish()
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }

            try {
                val registered = sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                if (!registered) {
                    finish()
                    return
                }
                handler.postDelayed({ finish() }, 1500L)
            } catch (_: Throwable) {
                finish()
            }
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
                set(Calendar.SECOND, 6)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pending = buildActionPendingIntent(context, ACTION_STEPS_WATER_MIDNIGHT, REQUEST_CODE_MIDNIGHT)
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
                am.cancel(buildActionPendingIntent(context, ACTION_STEPS_WATER_MIDNIGHT, REQUEST_CODE_MIDNIGHT))
            } catch (_: Throwable) {
            }
        }

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, StepsWaterWidgetProvider::class.java))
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
                (h * ratio).roundToInt().coerceAtLeast(100)
        }

        private fun bindTouchZones(
            context: Context,
            views: RemoteViews,
            cfg: StepsWaterConfig
        ) {
            val openPending = buildOpenAppPendingIntent(context)
            views.setOnClickPendingIntent(R.id.steps_water_top_hit, openPending)
            views.setOnClickPendingIntent(
                R.id.steps_water_minus_hit,
                buildActionPendingIntent(context, ACTION_WATER_SUB, REQUEST_CODE_SUB)
            )
            views.setOnClickPendingIntent(
                R.id.steps_water_plus_hit,
                buildActionPendingIntent(context, ACTION_WATER_ADD, REQUEST_CODE_ADD)
            )
            views.setOnClickPendingIntent(
                R.id.steps_water_steps_sync_hit,
                buildActionPendingIntent(context, ACTION_STEPS_SYNC, REQUEST_CODE_SYNC)
            )

            when (cfg.mode) {
                "steps" -> {
                    views.setViewVisibility(R.id.steps_water_controls_bar, View.GONE)
                }
                "water" -> {
                    views.setViewVisibility(R.id.steps_water_controls_bar, View.VISIBLE)
                    views.setViewVisibility(R.id.steps_water_steps_sync_hit, View.GONE)
                    views.setViewVisibility(R.id.steps_water_water_controls, View.VISIBLE)
                }
                else -> {
                    views.setViewVisibility(R.id.steps_water_controls_bar, View.VISIBLE)
                    views.setViewVisibility(R.id.steps_water_steps_sync_hit, View.VISIBLE)
                    views.setViewVisibility(R.id.steps_water_water_controls, View.VISIBLE)
                }
            }
        }

        private fun pushRenderedBitmap(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            targetW: Int,
            targetH: Int,
            widthDp: Int,
            heightDp: Int,
            cfg: StepsWaterConfig
        ): Boolean {
            return try {
                val bitmap = StepsWaterWidgetRenderer.render(
                    context = context,
                    width = targetW,
                    height = targetH,
                    widthDp = widthDp.toFloat(),
                    heightDp = heightDp.toFloat(),
                    cfg = cfg
                )
                val views = RemoteViews(context.packageName, R.layout.steps_water_widget_layout)
                views.setViewVisibility(R.id.steps_water_widget_fallback, View.GONE)
                views.setViewVisibility(R.id.steps_water_widget_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.steps_water_widget_image, bitmap)
                bindTouchZones(context, views, cfg)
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
            cfg: StepsWaterConfig
        ) {
            try {
                val state = StepsWaterWidgetRenderer.loadTodayState(context)
                val views = RemoteViews(context.packageName, R.layout.steps_water_widget_layout)
                views.setViewVisibility(R.id.steps_water_widget_image, View.GONE)
                views.setViewVisibility(R.id.steps_water_widget_fallback, View.VISIBLE)
                views.setTextViewText(
                    R.id.steps_water_fallback_title,
                    "Вода: ${StepsWaterWidgetRenderer.formatWaterAmount(state.waterMl)}"
                )
                views.setTextViewText(
                    R.id.steps_water_fallback_sub,
                    "Шаги: ${StepsWaterWidgetRenderer.formatStepsNumber(state.stepsToday)}"
                )
                views.setTextColor(R.id.steps_water_fallback_title, cfg.textColor)
                views.setTextColor(R.id.steps_water_fallback_sub, cfg.subColor)
                val openPending = buildOpenAppPendingIntent(context)
                views.setOnClickPendingIntent(R.id.steps_water_widget_root, openPending)
                views.setOnClickPendingIntent(R.id.steps_water_top_hit, openPending)
                views.setViewVisibility(R.id.steps_water_controls_bar, View.GONE)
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
                else -> 260
            }.coerceAtLeast(120)

            val heightDp = when {
                rawH > 0 -> rawH
                fallbackH > 0 -> fallbackH
                else -> 160
            }.coerceAtLeast(100)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(200)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(120)
            val cfg = StepsWaterWidgetRenderer.loadConfig(context)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w1, h1, widthDp, heightDp, cfg)) return

            val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w2, h2, widthDp, heightDp, cfg)) return

            pushNativeFallback(context, manager, id, cfg)
        }
    }
}
