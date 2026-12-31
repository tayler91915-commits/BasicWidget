package com.galaxymode.basicwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import kotlin.math.roundToInt
import kotlin.math.sqrt

class QuickActionsWidgetProvider : AppWidgetProvider() {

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
        private const val REQUEST_CODE_OPEN = 5501
        private const val REQUEST_CODE_SLOT_BASE = 5510

        private const val MAX_PIXELS = 88_000f
        private const val FALLBACK_PIXELS = 40_000f

        private val SLOT_IDS: IntArray = intArrayOf(
            R.id.quick_action_slot_0,
            R.id.quick_action_slot_1,
            R.id.quick_action_slot_2,
            R.id.quick_action_slot_3
        )

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, QuickActionsWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        fun buildOpenAppPendingIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_section", "quick_actions")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun buildActionIntent(context: Context, item: QuickActionItem): Intent? {
            val raw = item.target.trim()
            if (raw.isEmpty()) return null
            return try {
                when (item.type) {
                    "app" -> {
                        context.packageManager.getLaunchIntentForPackage(raw)?.apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                    "telegram" -> {
                        val cleaned = raw
                            .removePrefix("https://t.me/")
                            .removePrefix("http://t.me/")
                            .removePrefix("t.me/")
                            .removePrefix("@")
                            .trim()
                        if (cleaned.isEmpty()) return null
                        val uri = Uri.parse("https://t.me/$cleaned")
                        Intent(Intent.ACTION_VIEW, uri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                    "phone" -> {
                        val digits = raw.filter { it.isDigit() || it == '+' }
                        if (digits.isEmpty()) return null
                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits")).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                    "url" -> {
                        val fullUrl = if (raw.startsWith("http://", ignoreCase = true) ||
                            raw.startsWith("https://", ignoreCase = true)
                        ) {
                            raw
                        } else {
                            "https://$raw"
                        }
                        Intent(Intent.ACTION_VIEW, Uri.parse(fullUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                    else -> null
                }
            } catch (_: Throwable) {
                null
            }
        }

        private fun buildSlotPendingIntent(
            context: Context,
            slotIndex: Int,
            item: QuickActionItem
        ): PendingIntent {
            val actionIntent = buildActionIntent(context, item)
                ?: return buildOpenAppPendingIntent(context)
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_SLOT_BASE + slotIndex,
                actionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, QuickActionsWidgetProvider::class.java)
                )
                for (id in ids) updateWidget(context, manager, id)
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

        private fun bindTouchZones(
            context: Context,
            views: RemoteViews,
            cfg: QuickActionsWidgetConfig
        ) {
            val openPending = buildOpenAppPendingIntent(context)
            views.setViewVisibility(
                R.id.quick_action_header_hit,
                if (cfg.showHeader) View.VISIBLE else View.GONE
            )
            views.setOnClickPendingIntent(R.id.quick_action_header_hit, openPending)

            val displayed = QuickActionsWidgetRenderer.getDisplayedItems(cfg)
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
                            buildSlotPendingIntent(context, i, displayed[i])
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
            cfg: QuickActionsWidgetConfig
        ): Boolean {
            return try {
                val bitmap = QuickActionsWidgetRenderer.render(
                    context = context,
                    width = targetW,
                    height = targetH,
                    widthDp = widthDp.toFloat(),
                    heightDp = heightDp.toFloat(),
                    cfg = cfg
                )
                val views = RemoteViews(context.packageName, R.layout.quick_actions_widget_layout)
                views.setViewVisibility(R.id.quick_actions_widget_fallback, View.GONE)
                views.setViewVisibility(R.id.quick_actions_widget_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.quick_actions_widget_image, bitmap)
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
            cfg: QuickActionsWidgetConfig
        ) {
            try {
                val displayed = QuickActionsWidgetRenderer.getDisplayedItems(cfg)
                val views = RemoteViews(context.packageName, R.layout.quick_actions_widget_layout)
                views.setViewVisibility(R.id.quick_actions_widget_image, View.GONE)
                views.setViewVisibility(R.id.quick_actions_widget_fallback, View.VISIBLE)
                views.setTextViewText(
                    R.id.quick_actions_fallback_title,
                    cfg.title.trim().ifEmpty { "Быстрые команды" }
                )
                views.setTextViewText(
                    R.id.quick_actions_fallback_sub,
                    if (displayed.isEmpty()) "Нажмите, чтобы добавить" else "Команд: ${displayed.size}"
                )
                views.setTextColor(R.id.quick_actions_fallback_title, cfg.textColor)
                val openPending = buildOpenAppPendingIntent(context)
                views.setOnClickPendingIntent(R.id.quick_actions_widget_root, openPending)
                views.setViewVisibility(R.id.quick_action_header_hit, View.GONE)
                for (slotId in SLOT_IDS) views.setViewVisibility(slotId, View.GONE)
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
            }.coerceAtLeast(70)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(200)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(100)
            val cfg = QuickActionsWidgetRenderer.loadConfig(context)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w1, h1, widthDp, heightDp, cfg)) return

            val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w2, h2, widthDp, heightDp, cfg)) return

            pushNativeFallback(context, manager, id, cfg)
        }
    }
}
