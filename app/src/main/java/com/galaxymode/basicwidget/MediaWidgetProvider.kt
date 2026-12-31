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
import android.widget.RemoteViews
import kotlin.math.roundToInt
import kotlin.math.sqrt

class MediaWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        updateAll(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, manager, id)
        MediaWidgetService.sync(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        updateWidget(context, manager, id)
        MediaWidgetService.sync(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (id in appWidgetIds) {
            try {
                MediaWidgetRenderer.deleteConfigAndMedia(context, id)
            } catch (_: Throwable) {
            }
        }
        MediaWidgetService.sync(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        MediaWidgetService.stop(context)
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
        private const val REQUEST_CODE_OPEN_MEDIA_BASE = 49_000
        private const val MAX_PHOTO_PIXELS = 150_000f
        private const val FALLBACK_MEDIA_PIXELS = 65_000f

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, MediaWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        fun buildOpenAppPendingIntent(
            context: Context,
            widgetId: Int = MediaWidgetRenderer.DEFAULT_WIDGET_ID
        ): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                data = Uri.parse("basicwidget://open/media/$widgetId")
                putExtra("open_section", "media")
                if (widgetId > 0) {
                    putExtra("widget_id", widgetId)
                }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            val reqCode = REQUEST_CODE_OPEN_MEDIA_BASE + (widgetId.coerceAtLeast(0) and 0x3FF)
            return PendingIntent.getActivity(
                context,
                reqCode,
                openIntent,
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
                MediaWidgetService.sync(context)
            } catch (_: Throwable) {
            }
        }

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, MediaWidgetProvider::class.java))
                if (ids.isEmpty()) {
                    MediaWidgetService.stop(context)
                    return
                }
                for (id in ids) updateWidget(context, manager, id)
                MediaWidgetService.sync(context)
            } catch (_: Throwable) {
            }
        }

        private fun scaleToBudget(w: Int, h: Int, maxPixels: Float): Pair<Int, Int> {
            val pixels = w.toFloat() * h.toFloat()
            if (pixels <= maxPixels) return w to h
            val ratio = sqrt(maxPixels / pixels)
            return (w * ratio).roundToInt().coerceAtLeast(120) to
                (h * ratio).roundToInt().coerceAtLeast(120)
        }

        private fun pushBitmap(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            targetW: Int,
            targetH: Int,
            baseW: Int,
            density: Float,
            cfg: MediaWidgetConfig
        ): Boolean {
            return try {
                val radiusScale = targetW.toFloat() / baseW.toFloat().coerceAtLeast(1f)
                val cornerPx = cfg.cornerRadiusDp * density * radiusScale

                val source = when (cfg.mediaType) {
                    "photo" -> {
                        if (cfg.removePhotoBg) {
                            MediaWidgetRenderer.loadPhotoCutoutBitmap(context, id)
                                ?: MediaWidgetRenderer.loadPhotoBitmap(context, id)
                        } else {
                            MediaWidgetRenderer.loadPhotoBitmap(context, id)
                        }
                    }
                    "video" -> {
                        if (MediaWidgetRenderer.hasFrames(context, cfg.frameCount, id)) {
                            MediaWidgetRenderer.loadFrameBitmap(context, 0, id)
                        } else {
                            null
                        }
                    }
                    else -> null
                }

                val rendered = if (source != null && !source.isRecycled) {
                    val isCutout = cfg.mediaType == "photo" && cfg.removePhotoBg
                    val bmp = MediaWidgetRenderer.renderRoundedBitmap(
                        source = source,
                        targetW = targetW,
                        targetH = targetH,
                        cornerRadiusPx = cornerPx,
                        cropMode = cfg.cropMode,
                        transparentBg = isCutout
                    )
                    source.recycle()
                    bmp
                } else {
                    MediaWidgetRenderer.renderPlaceholder(context, targetW, targetH, cornerPx)
                }

                val views = RemoteViews(context.packageName, R.layout.media_widget_layout)
                views.setImageViewBitmap(R.id.media_widget_image, rendered)
                views.setOnClickPendingIntent(
                    R.id.media_widget_image,
                    buildOpenAppPendingIntent(context, id)
                )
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
                else -> 180
            }.coerceAtLeast(100)

            val heightDp = when {
                rawH > 0 -> rawH
                fallbackH > 0 -> fallbackH
                else -> 180
            }.coerceAtLeast(100)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(160)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(160)
            val cfg = MediaWidgetRenderer.loadConfig(context, id)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_PHOTO_PIXELS)
            if (pushBitmap(context, manager, id, w1, h1, baseW, density, cfg)) return

            val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_MEDIA_PIXELS)
            pushBitmap(context, manager, id, w2, h2, baseW, density, cfg)
        }
    }
}
