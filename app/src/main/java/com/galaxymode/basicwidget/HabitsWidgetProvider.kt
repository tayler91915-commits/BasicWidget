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

class HabitsWidgetProvider : AppWidgetProvider() {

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

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelMidnightUpdate(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE_HABIT -> {
                val habitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L)
                if (habitId != -1L) {
                    try {
                        HabitsWidgetRenderer.toggleHabitToday(context, habitId)
                    } catch (_: Throwable) {
                    }
                    updateAll(context)
                }
            }
            ACTION_HABITS_MIDNIGHT,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MY_PACKAGE_REPLACED -> updateAll(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE_HABIT = "com.galaxymode.basicwidget.ACTION_HABITS_TOGGLE"
        const val ACTION_HABITS_MIDNIGHT = "com.galaxymode.basicwidget.ACTION_HABITS_MIDNIGHT"
        const val EXTRA_HABIT_ID = "extra_habit_id"

        private const val REQUEST_CODE_OPEN_HABITS = 5301
        private const val REQUEST_CODE_MIDNIGHT = 5302
        private const val REQUEST_CODE_TOGGLE_BASE = 5310

        private const val MAX_HABITS_PIXELS = 95_000f
        private const val FALLBACK_HABITS_PIXELS = 42_000f

        private val SLOT_IDS: IntArray = intArrayOf(
            R.id.habits_slot_0,
            R.id.habits_slot_1,
            R.id.habits_slot_2,
            R.id.habits_slot_3,
            R.id.habits_slot_4,
            R.id.habits_slot_5
        )

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, HabitsWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        fun buildOpenAppPendingIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_section", "habits")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_HABITS,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildTogglePendingIntent(
            context: Context,
            slotIndex: Int,
            habitId: Long
        ): PendingIntent {
            val intent = Intent(context, HabitsWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_HABIT
                data = Uri.parse("basicwidget://habits/$slotIndex/$habitId")
                putExtra(EXTRA_HABIT_ID, habitId)
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_TOGGLE_BASE + slotIndex,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildMidnightPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, HabitsWidgetProvider::class.java).apply {
                action = ACTION_HABITS_MIDNIGHT
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_MIDNIGHT,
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
                set(Calendar.SECOND, 5)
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

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, HabitsWidgetProvider::class.java))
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

        private fun bindTouchSlots(
            context: Context,
            views: RemoteViews,
            displayed: List<HabitItem>
        ) {
            val openPending = buildOpenAppPendingIntent(context)
            views.setOnClickPendingIntent(R.id.habits_header_hit, openPending)

            if (displayed.isEmpty()) {
                for (i in SLOT_IDS.indices) {
                    if (i == 0) {
                        views.setViewVisibility(SLOT_IDS[i], View.VISIBLE)
                        views.setOnClickPendingIntent(SLOT_IDS[i], openPending)
                    } else {
                        views.setViewVisibility(SLOT_IDS[i], View.GONE)
                    }
                }
            } else {
                for (i in SLOT_IDS.indices) {
                    if (i < displayed.size) {
                        views.setViewVisibility(SLOT_IDS[i], View.VISIBLE)
                        views.setOnClickPendingIntent(
                            SLOT_IDS[i],
                            buildTogglePendingIntent(context, i, displayed[i].id)
                        )
                    } else {
                        views.setViewVisibility(SLOT_IDS[i], View.GONE)
                    }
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
            cfg: HabitsWidgetConfig
        ): Boolean {
            return try {
                val bitmap = HabitsWidgetRenderer.render(
                    context = context,
                    width = targetW,
                    height = targetH,
                    widthDp = widthDp.toFloat(),
                    heightDp = heightDp.toFloat(),
                    cfg = cfg
                )
                val views = RemoteViews(context.packageName, R.layout.habits_widget_layout)
                views.setViewVisibility(R.id.habits_widget_fallback, View.GONE)
                views.setViewVisibility(R.id.habits_widget_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.habits_widget_image, bitmap)
                bindTouchSlots(context, views, HabitsWidgetRenderer.getDisplayedHabits(cfg))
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
            cfg: HabitsWidgetConfig
        ) {
            try {
                val today = HabitsWidgetRenderer.todayKey()
                val displayed = HabitsWidgetRenderer.getDisplayedHabits(cfg)
                val done = displayed.count { HabitsWidgetRenderer.isDoneToday(it, today) }
                val views = RemoteViews(context.packageName, R.layout.habits_widget_layout)
                views.setViewVisibility(R.id.habits_widget_image, View.GONE)
                views.setViewVisibility(R.id.habits_widget_fallback, View.VISIBLE)
                views.setTextViewText(R.id.habits_fallback_title, cfg.title.trim().ifEmpty { "Привычки" })
                views.setTextViewText(
                    R.id.habits_fallback_sub,
                    if (displayed.isEmpty()) "Нажмите, чтобы добавить" else "Сегодня: $done из ${displayed.size}"
                )
                views.setTextColor(R.id.habits_fallback_title, cfg.textColor)
                val openPending = buildOpenAppPendingIntent(context)
                views.setOnClickPendingIntent(R.id.habits_widget_root, openPending)
                views.setOnClickPendingIntent(R.id.habits_header_hit, openPending)
                for (slotId in SLOT_IDS) {
                    views.setViewVisibility(slotId, View.GONE)
                }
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
            }.coerceAtLeast(130)

            val heightDp = when {
                rawH > 0 -> rawH
                fallbackH > 0 -> fallbackH
                else -> 190
            }.coerceAtLeast(100)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(220)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(140)
            val cfg = HabitsWidgetRenderer.loadConfig(context)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_HABITS_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w1, h1, widthDp, heightDp, cfg)) return

            val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_HABITS_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w2, h2, widthDp, heightDp, cfg)) return

            pushNativeFallback(context, manager, id, cfg)
        }
    }
}
