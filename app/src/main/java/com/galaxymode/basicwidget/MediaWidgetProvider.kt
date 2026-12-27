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

class MediaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, manager, id)
        syncPlaybackService(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        updateWidget(context, manager, id)
        syncPlaybackService(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        syncPlaybackService(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        MediaWidgetService.stop(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT -> updateAll(context)
        }
    }

    companion object {
        private const val REQUEST_CODE_OPEN_MEDIA = 4203
        private const val MAX_PHOTO_PIXELS = 220_000f

        fun hasActiveWidgets(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            return manager.getAppWidgetIds(
                ComponentName(context, MediaWidgetProvider::class.java)
            ).isNotEmpty()
        }

        fun buildOpenAppPendingIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_section", "media")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_MEDIA,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MediaWidgetProvider::class.java))
            if (ids.isEmpty()) {
                MediaWidgetService.stop(context)
                return
            }
            val cfg = MediaWidgetRenderer.loadConfig(context)
            if (cfg.mediaType == "video" &&
                cfg.isPlaying &&
                MediaWidgetService.isRunning &&
                MediaWidgetRenderer.hasFrames(context, cfg.frameCount)
            ) {
                MediaWidgetService.startOrRefresh(context)
                return
            }
            for (id in ids) updateWidget(context, manager, id)
            syncPlaybackService(context)
        }

        private fun syncPlaybackService(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MediaWidgetProvider::class.java))
            val cfg = MediaWidgetRenderer.loadConfig(context)

            if (ids.isNotEmpty() &&
                cfg.mediaType == "video" &&
                cfg.isPlaying &&
                MediaWidgetRenderer.hasFrames(context, cfg.frameCount)
            ) {
                MediaWidgetService.startOrRefresh(context)
            } else {
                MediaWidgetService.stop(context)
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
            val widthDp = (if (rawW > 0) rawW else options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 220)).coerceAtLeast(80)
            val heightDp = (if (rawH > 0) rawH else options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 220)).coerceAtLeast(80)

            var widthPx = (widthDp * density).roundToInt().coerceAtLeast(160)
            var heightPx = (heightDp * density).roundToInt().coerceAtLeast(160)

            val pixels = widthPx.toFloat() * heightPx.toFloat()
            if (pixels > MAX_PHOTO_PIXELS) {
                val ratio = sqrt(MAX_PHOTO_PIXELS / pixels)
                widthPx = (widthPx * ratio).roundToInt().coerceAtLeast(140)
                heightPx = (heightPx * ratio).roundToInt().coerceAtLeast(140)
            }

            val cfg = MediaWidgetRenderer.loadConfig(context)
            val radiusScale = widthPx.toFloat() / (widthDp * density).coerceAtLeast(1f)
            val radiusPx = cfg.cornerRadiusDp * density * radiusScale

            val bitmap = when (cfg.mediaType) {
                "photo" -> {
                    val photo = if (cfg.removePhotoBg) {
                        MediaWidgetRenderer.loadPhotoCutoutBitmap(context)
                            ?: MediaWidgetRenderer.loadPhotoBitmap(context)
                    } else {
                        MediaWidgetRenderer.loadPhotoBitmap(context)
                    }
                    if (photo != null) {
                        val effectiveRadius = if (cfg.removePhotoBg) 0f else radiusPx
                        val rendered = MediaWidgetRenderer.renderMediaFrame(
                            photo, widthPx, heightPx, effectiveRadius, cfg.cropMode
                        )
                        photo.recycle()
                        rendered
                    } else {
                        MediaWidgetRenderer.renderPlaceholder(widthPx, heightPx, radiusPx)
                    }
                }
                "video" -> {
                    val firstFrame = if (MediaWidgetRenderer.hasFrames(context, cfg.frameCount)) {
                        MediaWidgetRenderer.loadFrameBitmap(context, 0)
                    } else null
                    if (firstFrame != null) {
                        val rendered = MediaWidgetRenderer.renderMediaFrame(
                            firstFrame, widthPx, heightPx, radiusPx, cfg.cropMode
                        )
                        firstFrame.recycle()
                        rendered
                    } else {
                        MediaWidgetRenderer.renderPlaceholder(widthPx, heightPx, radiusPx)
                    }
                }
                else -> MediaWidgetRenderer.renderPlaceholder(widthPx, heightPx, radiusPx)
            }

            val views = RemoteViews(context.packageName, R.layout.media_widget_layout)
            views.setImageViewBitmap(R.id.media_widget_image, bitmap)
            views.setOnClickPendingIntent(R.id.media_widget_image, buildOpenAppPendingIntent(context))
            try {
                manager.updateAppWidget(id, views)
            } catch (_: Throwable) {
            }
        }
    }
}
