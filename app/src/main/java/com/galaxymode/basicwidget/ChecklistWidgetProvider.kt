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

class ChecklistWidgetProvider : AppWidgetProvider() {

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

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (id in appWidgetIds) {
            try {
                ChecklistWidgetRenderer.deleteConfig(context, id)
            } catch (_: Throwable) {
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TOGGLE_ITEM -> {
                val itemId = intent.getLongExtra(EXTRA_ITEM_ID, -1L)
                val widgetId = intent.getIntExtra(
                    EXTRA_WIDGET_ID,
                    ChecklistWidgetRenderer.DEFAULT_WIDGET_ID
                )
                if (itemId != -1L) {
                    try {
                        ChecklistWidgetRenderer.toggleItemById(context, itemId, widgetId)
                    } catch (_: Throwable) {
                    }
                    if (widgetId > 0) {
                        updateWidgetById(context, widgetId)
                    } else {
                        updateAll(context)
                    }
                }
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MY_PACKAGE_REPLACED -> updateAll(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE_ITEM = "com.galaxymode.basicwidget.ACTION_CHECKLIST_TOGGLE"
        const val EXTRA_ITEM_ID = "extra_checklist_item_id"
        const val EXTRA_WIDGET_ID = "extra_checklist_widget_id"

        private const val REQUEST_CODE_OPEN_CHECKLIST_BASE = 44_000
        private const val REQUEST_CODE_TOGGLE_BASE = 45_000
        private const val MAX_CHECKLIST_PIXELS = 95_000f
        private const val FALLBACK_CHECKLIST_PIXELS = 42_000f

        private val SLOT_IDS: IntArray = intArrayOf(
            R.id.checklist_slot_0,
            R.id.checklist_slot_1,
            R.id.checklist_slot_2,
            R.id.checklist_slot_3,
            R.id.checklist_slot_4,
            R.id.checklist_slot_5,
            R.id.checklist_slot_6,
            R.id.checklist_slot_7,
            R.id.checklist_slot_8,
            R.id.checklist_slot_9,
            R.id.checklist_slot_10,
            R.id.checklist_slot_11
        )

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, ChecklistWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        fun buildOpenAppPendingIntent(
            context: Context,
            widgetId: Int = ChecklistWidgetRenderer.DEFAULT_WIDGET_ID
        ): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                data = Uri.parse("basicwidget://open/checklist/$widgetId")
                putExtra("open_section", "checklist")
                if (widgetId > 0) {
                    putExtra("widget_id", widgetId)
                }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            val reqCode = REQUEST_CODE_OPEN_CHECKLIST_BASE + (widgetId.coerceAtLeast(0) and 0x3FF)
            return PendingIntent.getActivity(
                context,
                reqCode,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildTogglePendingIntent(
            context: Context,
            widgetId: Int,
            slotIndex: Int,
            itemId: Long
        ): PendingIntent {
            val intent = Intent(context, ChecklistWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_ITEM
                data = Uri.parse("basicwidget://checklist/$widgetId/$slotIndex/$itemId")
                putExtra(EXTRA_WIDGET_ID, widgetId)
                putExtra(EXTRA_ITEM_ID, itemId)
            }
            val reqCode = REQUEST_CODE_TOGGLE_BASE +
                ((widgetId.coerceAtLeast(0) and 0xFF) * 16) +
                (slotIndex and 0x0F)
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun updateWidgetById(context: Context, widgetId: Int) {
            if (widgetId <= 0) {
                updateAll(context)
                return
            }
            try {
                val manager = AppWidgetManager.getInstance(context)
                updateWidget(context, manager, widgetId)
            } catch (_: Throwable) {
            }
        }

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, ChecklistWidgetProvider::class.java))
                for (id in ids) updateWidget(context, manager, id)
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
            widgetId: Int,
            displayed: List<ChecklistItem>
        ) {
            val openPending = buildOpenAppPendingIntent(context, widgetId)
            views.setOnClickPendingIntent(R.id.checklist_header_hit, openPending)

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
                            buildTogglePendingIntent(context, widgetId, i, displayed[i].id)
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
            cfg: ChecklistWidgetConfig
        ): Boolean {
            return try {
                val bitmap = ChecklistWidgetRenderer.render(
                    context = context,
                    width = targetW,
                    height = targetH,
                    widthDp = widthDp.toFloat(),
                    heightDp = heightDp.toFloat(),
                    cfg = cfg
                )
                val views = RemoteViews(context.packageName, R.layout.checklist_widget_layout)
                views.setViewVisibility(R.id.checklist_widget_fallback, View.GONE)
                views.setViewVisibility(R.id.checklist_widget_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.checklist_widget_image, bitmap)
                bindTouchSlots(context, views, id, ChecklistWidgetRenderer.getDisplayedItems(cfg))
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
            cfg: ChecklistWidgetConfig
        ) {
            try {
                val valid = cfg.items.filter { it.text.isNotBlank() }
                val done = valid.count { it.done }
                val views = RemoteViews(context.packageName, R.layout.checklist_widget_layout)
                views.setViewVisibility(R.id.checklist_widget_image, View.GONE)
                views.setViewVisibility(R.id.checklist_widget_fallback, View.VISIBLE)
                views.setTextViewText(R.id.checklist_fallback_title, cfg.title.trim().ifEmpty { "Задачи" })
                views.setTextViewText(
                    R.id.checklist_fallback_sub,
                    if (valid.isEmpty()) "Нажмите, чтобы добавить" else "Выполнено: $done из ${valid.size}"
                )
                views.setTextColor(R.id.checklist_fallback_title, cfg.textColor)
                val openPending = buildOpenAppPendingIntent(context, id)
                views.setOnClickPendingIntent(R.id.checklist_widget_root, openPending)
                views.setOnClickPendingIntent(R.id.checklist_header_hit, openPending)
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
            }.coerceAtLeast(120)

            val heightDp = when {
                rawH > 0 -> rawH
                fallbackH > 0 -> fallbackH
                else -> 200
            }.coerceAtLeast(100)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(220)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(150)
            val cfg = ChecklistWidgetRenderer.loadConfig(context, id)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_CHECKLIST_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w1, h1, widthDp, heightDp, cfg)) return

            val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_CHECKLIST_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w2, h2, widthDp, heightDp, cfg)) return

            pushNativeFallback(context, manager, id, cfg)
        }
    }
}
