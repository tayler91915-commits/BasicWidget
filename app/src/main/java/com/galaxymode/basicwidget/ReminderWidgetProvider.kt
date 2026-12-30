package com.galaxymode.basicwidget

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt
import kotlin.math.sqrt

class ReminderWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        updateAll(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        try { processDueReminders(context) } catch (_: Throwable) {}
        for (id in ids) updateWidget(context, manager, id)
        try { scheduleAlarms(context) } catch (_: Throwable) {}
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
        cancelTickAlarm(context)
        // Будильник пуш-уведомлений оставляем активным, если есть запланированные напоминания
        try { scheduleTriggerAlarm(context) } catch (_: Throwable) {}
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REMINDER_TRIGGER,
            ACTION_REMINDER_TICK,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MY_PACKAGE_REPLACED -> updateAll(context)
        }
    }

    companion object {
        const val ACTION_REMINDER_TRIGGER = "com.galaxymode.basicwidget.ACTION_REMINDER_TRIGGER"
        const val ACTION_REMINDER_TICK = "com.galaxymode.basicwidget.ACTION_REMINDER_TICK"

        private const val CHANNEL_ID = "basic_widget_reminders_channel"
        private const val REQUEST_CODE_OPEN_REMINDERS = 4301
        private const val REQUEST_CODE_TRIGGER_ALARM = 4302
        private const val REQUEST_CODE_TICK_ALARM = 4303
        private const val MAX_REMINDER_PIXELS = 85_000f       // ~340 КБ — безопасно для Binder и One UI
        private const val FALLBACK_REMINDER_PIXELS = 38_000f  // ~150 КБ — лёгкий битмап
        private const val TRIGGER_GRACE_MS = 1_500L
        private const val MAX_STALE_NOTIFY_MS = 6L * 60L * 60L * 1000L

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, ReminderWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        fun buildOpenAppPendingIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_section", "reminder")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_REMINDERS,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun updateAll(context: Context) {
            try { processDueReminders(context) } catch (_: Throwable) {}
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, ReminderWidgetProvider::class.java))
                for (id in ids) updateWidget(context, manager, id)
            } catch (_: Throwable) {
            }
            try { scheduleAlarms(context) } catch (_: Throwable) {}
        }

        fun processDueReminders(context: Context) {
            val nowMs = System.currentTimeMillis()
            val cfg = ReminderWidgetRenderer.loadConfig(context)
            var changed = false
            val updatedItems = cfg.items.map { item ->
                if (!item.notified && item.triggerAtMs <= nowMs + TRIGGER_GRACE_MS) {
                    changed = true
                    if (nowMs - item.triggerAtMs <= MAX_STALE_NOTIFY_MS) {
                        sendReminderNotification(context, item)
                    }
                    if (item.repeatMode != "none") {
                        val nextTriggerMs = ReminderWidgetRenderer.computeNextOccurrence(item, nowMs)
                        if (nextTriggerMs != null) {
                            item.copy(triggerAtMs = nextTriggerMs, notified = false)
                        } else {
                            item.copy(notified = true)
                        }
                    } else {
                        item.copy(notified = true)
                    }
                } else {
                    item
                }
            }
            if (changed) {
                ReminderWidgetRenderer.saveConfig(context, cfg.copy(items = updatedItems))
            }
        }

        private fun sendReminderNotification(context: Context, item: ReminderItem) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Напоминания",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Пуш-уведомления для виджета напоминаний"
                        enableVibration(true)
                        setShowBadge(true)
                    }
                    nm.createNotificationChannel(channel)
                }

                val title = item.title.trim().ifEmpty { "Напоминание" }
                val body = item.notifyText.trim().ifEmpty { title }

                val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Notification.Builder(context, CHANNEL_ID)
                } else {
                    @Suppress("DEPRECATION")
                    Notification.Builder(context)
                }

                val notification = builder
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(Notification.BigTextStyle().bigText(body))
                    .setContentIntent(buildOpenAppPendingIntent(context))
                    .setAutoCancel(true)
                    .setWhen(System.currentTimeMillis())
                    .setShowWhen(true)
                    .build()

                val notifId = 5000 + ((item.id and 0x7FFFFFFF) % 100_000L).toInt()
                nm.notify(notifId, notification)
            } catch (_: Throwable) {
            }
        }

        private fun buildAlarmPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, ReminderWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun setExactAlarmCompat(context: Context, triggerAtMs: Long, pending: PendingIntent) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            try {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                        if (am.canScheduleExactAlarms()) {
                            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                        } else {
                            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                        }
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                    }
                    else -> {
                        am.setExact(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                    }
                }
            } catch (_: Throwable) {
                try {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
                } catch (_: Throwable) {
                }
            }
        }

        fun scheduleAlarms(context: Context) {
            scheduleTriggerAlarm(context)
            scheduleTickAlarm(context)
        }

        private fun scheduleTriggerAlarm(context: Context) {
            val cfg = ReminderWidgetRenderer.loadConfig(context)
            val nowMs = System.currentTimeMillis()
            val next = ReminderWidgetRenderer.getNextUpcomingReminder(cfg, nowMs)
            val pending = buildAlarmPendingIntent(context, ACTION_REMINDER_TRIGGER, REQUEST_CODE_TRIGGER_ALARM)

            if (next == null) {
                try {
                    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                    am.cancel(pending)
                } catch (_: Throwable) {
                }
                return
            }

            setExactAlarmCompat(context, next.triggerAtMs.coerceAtLeast(nowMs + 1_000L), pending)
        }

        private fun scheduleTickAlarm(context: Context) {
            if (!hasActiveWidgets(context)) {
                cancelTickAlarm(context)
                return
            }
            val cfg = ReminderWidgetRenderer.loadConfig(context)
            val nowMs = System.currentTimeMillis()
            val next = ReminderWidgetRenderer.getNextUpcomingReminder(cfg, nowMs)
            if (next == null) {
                cancelTickAlarm(context)
                return
            }

            val nextMinuteBoundary = ((nowMs / 60_000L) + 1L) * 60_000L + 200L
            if (nextMinuteBoundary >= next.triggerAtMs) {
                cancelTickAlarm(context)
                return
            }

            val pending = buildAlarmPendingIntent(context, ACTION_REMINDER_TICK, REQUEST_CODE_TICK_ALARM)
            setExactAlarmCompat(context, nextMinuteBoundary, pending)
        }

        private fun cancelTickAlarm(context: Context) {
            try {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.cancel(buildAlarmPendingIntent(context, ACTION_REMINDER_TICK, REQUEST_CODE_TICK_ALARM))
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
            cfg: ReminderWidgetConfig
        ): Boolean {
            return try {
                val radiusScale = targetW.toFloat() / (widthDp * density).coerceAtLeast(1f)
                val bitmap = ReminderWidgetRenderer.render(
                    context = context,
                    width = targetW,
                    height = targetH,
                    cfg = cfg,
                    radiusScale = radiusScale,
                    nowMs = System.currentTimeMillis()
                )
                val views = RemoteViews(context.packageName, R.layout.reminder_widget_layout)
                views.setViewVisibility(R.id.reminder_widget_fallback, View.GONE)
                views.setViewVisibility(R.id.reminder_widget_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.reminder_widget_image, bitmap)
                views.setOnClickPendingIntent(R.id.reminder_widget_root, buildOpenAppPendingIntent(context))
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
            cfg: ReminderWidgetConfig
        ) {
            try {
                val nowMs = System.currentTimeMillis()
                val next = ReminderWidgetRenderer.getNextUpcomingReminder(cfg, nowMs)
                val views = RemoteViews(context.packageName, R.layout.reminder_widget_layout)
                views.setViewVisibility(R.id.reminder_widget_image, View.GONE)
                views.setViewVisibility(R.id.reminder_widget_fallback, View.VISIBLE)

                if (next == null) {
                    views.setTextViewText(R.id.reminder_fallback_title, "Напоминаний не найдено")
                    views.setViewVisibility(R.id.reminder_fallback_right, View.GONE)
                } else {
                    views.setTextViewText(
                        R.id.reminder_fallback_title,
                        next.title.trim().ifEmpty { "Напоминание" }
                    )
                    views.setTextViewText(
                        R.id.reminder_fallback_time,
                        ReminderWidgetRenderer.formatEventTime(next.triggerAtMs)
                    )
                    val rem = ReminderWidgetRenderer.formatTimeRemaining(next.triggerAtMs, nowMs)
                    views.setTextViewText(
                        R.id.reminder_fallback_remaining,
                        if (next.repeatMode != "none") "↻ $rem" else rem
                    )
                    views.setViewVisibility(R.id.reminder_fallback_right, View.VISIBLE)
                }

                views.setTextColor(R.id.reminder_fallback_title, cfg.textColor)
                views.setTextColor(R.id.reminder_fallback_time, cfg.timeColor)
                views.setTextColor(R.id.reminder_fallback_remaining, cfg.countdownColor)
                views.setOnClickPendingIntent(R.id.reminder_widget_root, buildOpenAppPendingIntent(context))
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
                else -> 110
            }.coerceAtLeast(68)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(220)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(100)
            val cfg = ReminderWidgetRenderer.loadConfig(context)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_REMINDER_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w1, h1, widthDp, density, cfg)) return

            val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_REMINDER_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w2, h2, widthDp, density, cfg)) return

            pushNativeFallback(context, manager, id, cfg)
        }
    }
}
