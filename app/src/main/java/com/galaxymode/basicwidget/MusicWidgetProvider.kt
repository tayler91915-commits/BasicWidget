package com.galaxymode.basicwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import kotlin.math.roundToInt
import kotlin.math.sqrt

class MusicWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        try { MusicNotificationListener.refreshFromSystem(context) } catch (_: Throwable) {}
        updateAll(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        try { MusicNotificationListener.refreshFromSystem(context) } catch (_: Throwable) {}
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
            ACTION_MUSIC_PREV -> {
                MusicNotificationListener.sendMediaCommand(context, "prev")
                updateAll(context)
            }
            ACTION_MUSIC_PLAY_PAUSE -> {
                MusicNotificationListener.sendMediaCommand(context, "play_pause")
                updateAll(context)
            }
            ACTION_MUSIC_NEXT -> {
                MusicNotificationListener.sendMediaCommand(context, "next")
                updateAll(context)
            }
            ACTION_MUSIC_OPEN_PLAYER -> {
                openActivePlayerOrSettings(context)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                try { MusicNotificationListener.refreshFromSystem(context) } catch (_: Throwable) {}
                updateAll(context)
            }
        }
    }

    companion object {
        const val ACTION_MUSIC_PREV = "com.galaxymode.basicwidget.ACTION_MUSIC_PREV"
        const val ACTION_MUSIC_PLAY_PAUSE = "com.galaxymode.basicwidget.ACTION_MUSIC_PLAY_PAUSE"
        const val ACTION_MUSIC_NEXT = "com.galaxymode.basicwidget.ACTION_MUSIC_NEXT"
        const val ACTION_MUSIC_OPEN_PLAYER = "com.galaxymode.basicwidget.ACTION_MUSIC_OPEN_PLAYER"

        private const val REQUEST_CODE_OPEN_SETTINGS = 4801
        private const val REQUEST_CODE_PREV = 4802
        private const val REQUEST_CODE_PLAY_PAUSE = 4803
        private const val REQUEST_CODE_NEXT = 4804
        private const val REQUEST_CODE_OPEN_PLAYER = 4805

        private const val MAX_MUSIC_PIXELS = 85_000f
        private const val FALLBACK_MUSIC_PIXELS = 38_000f

        fun hasActiveWidgets(context: Context): Boolean {
            return try {
                val manager = AppWidgetManager.getInstance(context)
                manager.getAppWidgetIds(
                    ComponentName(context, MusicWidgetProvider::class.java)
                ).isNotEmpty()
            } catch (_: Throwable) {
                false
            }
        }

        private fun openActivePlayerOrSettings(context: Context) {
            try {
                val state = MusicNotificationListener.loadState(context)
                if (state.packageName.isNotBlank()) {
                    val launch = context.packageManager.getLaunchIntentForPackage(state.packageName)
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(launch)
                        return
                    }
                }
            } catch (_: Throwable) {
            }

            try {
                val fallback = Intent(context, MainActivity::class.java).apply {
                    putExtra("open_section", "music")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                context.startActivity(fallback)
            } catch (_: Throwable) {
            }
        }

        fun buildOpenSettingsPendingIntent(context: Context): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_section", "music")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_SETTINGS,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildActionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, MusicWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, MusicWidgetProvider::class.java))
                for (id in ids) updateWidget(context, manager, id)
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

        private fun bindTouchZones(context: Context, views: RemoteViews, cfg: MusicWidgetConfig) {
            views.setViewVisibility(R.id.music_cover_hit, if (cfg.showCover) View.VISIBLE else View.GONE)
            views.setOnClickPendingIntent(
                R.id.music_cover_hit,
                buildActionPendingIntent(context, ACTION_MUSIC_OPEN_PLAYER, REQUEST_CODE_OPEN_PLAYER)
            )
            views.setOnClickPendingIntent(
                R.id.music_info_hit,
                buildOpenSettingsPendingIntent(context)
            )
            views.setOnClickPendingIntent(
                R.id.music_prev_hit,
                buildActionPendingIntent(context, ACTION_MUSIC_PREV, REQUEST_CODE_PREV)
            )
            views.setOnClickPendingIntent(
                R.id.music_play_hit,
                buildActionPendingIntent(context, ACTION_MUSIC_PLAY_PAUSE, REQUEST_CODE_PLAY_PAUSE)
            )
            views.setOnClickPendingIntent(
                R.id.music_next_hit,
                buildActionPendingIntent(context, ACTION_MUSIC_NEXT, REQUEST_CODE_NEXT)
            )
        }

        private fun pushRenderedBitmap(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            targetW: Int,
            targetH: Int,
            widthDp: Int,
            density: Float,
            cfg: MusicWidgetConfig
        ): Boolean {
            return try {
                val radiusScale = targetW.toFloat() / (widthDp * density).coerceAtLeast(1f)
                val bitmap = MusicWidgetRenderer.render(
                    context = context,
                    width = targetW,
                    height = targetH,
                    cfg = cfg,
                    radiusScale = radiusScale
                )
                val views = RemoteViews(context.packageName, R.layout.music_widget_layout)
                views.setViewVisibility(R.id.music_widget_fallback, View.GONE)
                views.setViewVisibility(R.id.music_widget_image, View.VISIBLE)
                views.setImageViewBitmap(R.id.music_widget_image, bitmap)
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
            cfg: MusicWidgetConfig
        ) {
            try {
                val state = MusicNotificationListener.loadState(context)
                val views = RemoteViews(context.packageName, R.layout.music_widget_layout)
                views.setViewVisibility(R.id.music_widget_image, View.GONE)
                views.setViewVisibility(R.id.music_widget_fallback, View.VISIBLE)
                views.setTextViewText(
                    R.id.music_fallback_title,
                    state.title.ifBlank { "Нет активной музыки" }
                )
                views.setTextViewText(
                    R.id.music_fallback_artist,
                    state.artist.ifBlank { "Нажмите для настройки плеера" }
                )
                views.setTextColor(R.id.music_fallback_title, cfg.textColor)
                views.setTextColor(R.id.music_fallback_artist, cfg.subColor)
                bindTouchZones(context, views, cfg)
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
            }.coerceAtLeast(150)

            val heightDp = when {
                rawH > 0 -> rawH
                fallbackH > 0 -> fallbackH
                else -> 115
            }.coerceAtLeast(80)

            val baseW = (widthDp * density).roundToInt().coerceAtLeast(220)
            val baseH = (heightDp * density).roundToInt().coerceAtLeast(100)
            val cfg = MusicWidgetRenderer.loadConfig(context)

            val (w1, h1) = scaleToBudget(baseW, baseH, MAX_MUSIC_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w1, h1, widthDp, density, cfg)) return

            val (w2, h2) = scaleToBudget(baseW, baseH, FALLBACK_MUSIC_PIXELS)
            if (pushRenderedBitmap(context, manager, id, w2, h2, widthDp, density, cfg)) return

            pushNativeFallback(context, manager, id, cfg)
        }
    }
}
