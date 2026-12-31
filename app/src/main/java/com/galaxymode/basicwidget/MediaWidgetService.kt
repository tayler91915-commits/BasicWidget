package com.galaxymode.basicwidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.LruCache
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlin.math.sqrt

class MediaWidgetService : Service() {

    private val isRunning = AtomicBoolean(false)
    private val isScreenOn = AtomicBoolean(true)
    private val executor = Executors.newSingleThreadExecutor()
    private val cursors = ConcurrentHashMap<Int, Double>()

    private val frameCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> isScreenOn.set(false)
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> isScreenOn.set(true)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenOn.set(pm?.isInteractive != false)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenReceiver, filter)
            }
        } catch (_: Throwable) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafe()
        if (isRunning.compareAndSet(false, true)) {
            executor.execute { runPlaybackLoop() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning.set(false)
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Throwable) {
        }
        try {
            executor.shutdownNow()
        } catch (_: Throwable) {
        }
        frameCache.evictAll()
        cursors.clear()
        super.onDestroy()
    }

    private fun startForegroundSafe() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Видеовиджет (30 FPS)",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            putExtra("open_section", "media")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pending = PendingIntent.getActivity(
            this,
            5101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val notification = builder
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Basic Widget — Видео")
            .setContentText("Воспроизведение 30 FPS на рабочем столе")
            .setOngoing(true)
            .setContentIntent(pending)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Throwable) {
            try {
                startForeground(NOTIFICATION_ID, notification)
            } catch (_: Throwable) {
            }
        }
    }

    private fun scaleToBudget(w: Int, h: Int, maxPixels: Float): Pair<Int, Int> {
        val pixels = w.toFloat() * h.toFloat()
        if (pixels <= maxPixels) return w to h
        val ratio = sqrt(maxPixels / pixels)
        return (w * ratio).roundToInt().coerceAtLeast(100) to
            (h * ratio).roundToInt().coerceAtLeast(100)
    }

    private fun runPlaybackLoop() {
        val manager = AppWidgetManager.getInstance(this)
        val density = resources.displayMetrics.density
        var lastTickMs = SystemClock.elapsedRealtime()
        var nextScheduled = lastTickMs.toDouble()

        while (isRunning.get()) {
            try {
                val placedIds = MediaWidgetRenderer.getPlacedWidgetIds(this)
                val activeVideos = placedIds.mapNotNull { id ->
                    val cfg = MediaWidgetRenderer.loadConfig(this, id)
                    if (cfg.mediaType == "video" &&
                        cfg.isPlaying &&
                        cfg.frameCount > 0 &&
                        MediaWidgetRenderer.hasFrames(this, cfg.frameCount, id)
                    ) {
                        id to cfg
                    } else {
                        null
                    }
                }

                if (activeVideos.isEmpty()) {
                    isRunning.set(false)
                    stopSelf()
                    return
                }

                val activeIdSet = activeVideos.map { it.first }.toSet()
                cursors.keys.retainAll(activeIdSet)

                val nowMs = SystemClock.elapsedRealtime()
                val deltaSec = (nowMs - lastTickMs).coerceIn(0L, 200L) / 1000.0
                lastTickMs = nowMs

                if (!isScreenOn.get()) {
                    Thread.sleep(250L)
                    lastTickMs = SystemClock.elapsedRealtime()
                    nextScheduled = lastTickMs.toDouble()
                    continue
                }

                val perWidgetBudget = when {
                    activeVideos.size >= 3 -> 45_000f
                    activeVideos.size == 2 -> 60_000f
                    else -> 82_000f
                }

                val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

                for ((widgetId, cfg) in activeVideos) {
                    val prevCursor = cursors[widgetId] ?: 0.0
                    val nextCursor = (prevCursor + deltaSec * cfg.videoSpeed.toDouble() * MediaWidgetRenderer.TARGET_FPS) % cfg.frameCount
                    cursors[widgetId] = nextCursor
                    val frameIdx = nextCursor.toInt().coerceIn(0, cfg.frameCount - 1)

                    val cacheKey = "${widgetId}_${cfg.mediaVersion}_$frameIdx"
                    val rawFrame = frameCache.get(cacheKey) ?: MediaWidgetRenderer.loadFrameBitmap(
                        this,
                        frameIdx,
                        widgetId
                    )?.also { bmp ->
                        frameCache.put(cacheKey, bmp)
                    } ?: continue

                    val options = manager.getAppWidgetOptions(widgetId)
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

                    val baseW = (widthDp * density).roundToInt().coerceAtLeast(140)
                    val baseH = (heightDp * density).roundToInt().coerceAtLeast(140)
                    val (targetW, targetH) = scaleToBudget(baseW, baseH, perWidgetBudget)
                    val radiusScale = targetW.toFloat() / baseW.toFloat().coerceAtLeast(1f)
                    val cornerPx = cfg.cornerRadiusDp * density * radiusScale

                    val rendered = MediaWidgetRenderer.renderRoundedBitmap(
                        source = rawFrame,
                        targetW = targetW,
                        targetH = targetH,
                        cornerRadiusPx = cornerPx,
                        cropMode = cfg.cropMode,
                        transparentBg = false
                    )

                    val views = RemoteViews(packageName, R.layout.media_widget_layout)
                    views.setImageViewBitmap(R.id.media_widget_image, rendered)
                    views.setOnClickPendingIntent(
                        R.id.media_widget_image,
                        MediaWidgetProvider.buildOpenAppPendingIntent(this, widgetId)
                    )
                    manager.updateAppWidget(widgetId, views)
                    rendered.recycle()
                }

                nextScheduled += 1000.0 / MediaWidgetRenderer.TARGET_FPS
                val postNow = SystemClock.elapsedRealtime().toDouble()
                if (postNow - nextScheduled > 150.0) {
                    nextScheduled = postNow
                }
                val sleepMs = (nextScheduled - postNow).roundToInt().coerceIn(2, 40).toLong()
                Thread.sleep(sleepMs)
            } catch (_: InterruptedException) {
                return
            } catch (_: Throwable) {
                try {
                    Thread.sleep(100L)
                } catch (_: InterruptedException) {
                    return
                }
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "basic_media_widget_channel"
        private const val NOTIFICATION_ID = 5102

        fun hasAnyPlayingVideo(context: Context): Boolean {
            return try {
                val ids = MediaWidgetRenderer.getPlacedWidgetIds(context)
                ids.any { id ->
                    val cfg = MediaWidgetRenderer.loadConfig(context, id)
                    cfg.mediaType == "video" &&
                        cfg.isPlaying &&
                        cfg.frameCount > 0 &&
                        MediaWidgetRenderer.hasFrames(context, cfg.frameCount, id)
                }
            } catch (_: Throwable) {
                false
            }
        }

        fun start(context: Context) {
            try {
                val intent = Intent(context, MediaWidgetService::class.java)
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, MediaWidgetService::class.java))
            } catch (_: Throwable) {
            }
        }

        fun sync(context: Context) {
            if (hasAnyPlayingVideo(context)) {
                start(context)
            } else {
                stop(context)
            }
        }
    }
}
