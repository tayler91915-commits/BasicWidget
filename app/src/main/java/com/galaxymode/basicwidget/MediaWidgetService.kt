package com.galaxymode.basicwidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.LruCache
import android.widget.RemoteViews
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sqrt

class MediaWidgetService : Service() {

    private data class CachedWidgetSize(val w: Int, val h: Int, val radiusScale: Float)

    private var loopThread: HandlerThread? = null
    private var loopHandler: Handler? = null
    private var receiverRegistered = false

    @Volatile
    private var screenInteractive = true

    @Volatile
    private var isLoopRunning = false

    @Volatile
    private var config = MediaWidgetConfig()

    private var frameCursor = 0.0
    private var lastTickElapsedMs = 0L
    private var nextScheduledElapsedMs = 0.0
    private var tickCounter = 0L

    private val frameCache = object : LruCache<Int, Bitmap>(12 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount / 1024
    }

    private val widgetBuffers = mutableMapOf<Int, Array<Bitmap?>>()
    private val widgetSizeCache = mutableMapOf<Int, CachedWidgetSize>()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenInteractive = false
                    pauseLoop()
                }
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    screenInteractive = true
                    resumeLoop(resetMedia = false, clearSizes = true)
                }
            }
        }
    }

    private val frameTickRunnable = object : Runnable {
        override fun run() {
            if (!isLoopRunning || !screenInteractive) return

            val cfg = config
            val manager = AppWidgetManager.getInstance(this@MediaWidgetService)
            val ids = manager.getAppWidgetIds(
                ComponentName(this@MediaWidgetService, MediaWidgetProvider::class.java)
            )
            if (ids.isEmpty() || cfg.mediaType != "video" || !cfg.isPlaying || cfg.frameCount <= 0) {
                stopSafely()
                return
            }

            val nowElapsed = SystemClock.elapsedRealtime()
            if (lastTickElapsedMs == 0L) {
                lastTickElapsedMs = nowElapsed
                nextScheduledElapsedMs = nowElapsed.toDouble()
            }

            val deltaSec = (nowElapsed - lastTickElapsedMs).coerceIn(0L, 250L) / 1000.0
            lastTickElapsedMs = nowElapsed

            // Плавный шаг по кадрам с учётом скорости при стабильном такте вывода 30 FPS
            frameCursor = (frameCursor + deltaSec * cfg.videoSpeed.toDouble() * MediaWidgetRenderer.TARGET_FPS) % cfg.frameCount
            val frameIndex = frameCursor.toInt().coerceIn(0, cfg.frameCount - 1)

            val rawFrame = getCachedFrame(frameIndex)
            if (rawFrame != null) {
                val forceFullUpdate = (tickCounter % FULL_UPDATE_EVERY_TICKS) == 0L
                val refreshSizes = (tickCounter % SIZE_REFRESH_EVERY_TICKS) == 0L
                val bufSlot = (tickCounter % BUFFER_COUNT).toInt()
                val density = resources.displayMetrics.density

                for (id in ids) {
                    val sizeInfo = if (refreshSizes) {
                        computeVideoWidgetSize(manager, id, density).also { widgetSizeCache[id] = it }
                    } else {
                        widgetSizeCache[id] ?: computeVideoWidgetSize(manager, id, density).also {
                            widgetSizeCache[id] = it
                        }
                    }

                    val radiusPx = cfg.cornerRadiusDp * density * sizeInfo.radiusScale
                    val buffers = widgetBuffers.getOrPut(id) { arrayOfNulls(BUFFER_COUNT) }
                    val rendered = MediaWidgetRenderer.renderMediaFrame(
                        source = rawFrame,
                        targetW = sizeInfo.w,
                        targetH = sizeInfo.h,
                        cornerRadiusPx = radiusPx,
                        cropMode = cfg.cropMode,
                        reusableTarget = buffers[bufSlot]
                    )
                    buffers[bufSlot] = rendered

                    val views = RemoteViews(packageName, R.layout.media_widget_layout)
                    views.setImageViewBitmap(R.id.media_widget_image, rendered)
                    try {
                        if (forceFullUpdate) {
                            views.setOnClickPendingIntent(
                                R.id.media_widget_image,
                                MediaWidgetProvider.buildOpenAppPendingIntent(this@MediaWidgetService)
                            )
                            manager.updateAppWidget(id, views)
                        } else {
                            manager.partiallyUpdateAppWidget(id, views)
                        }
                    } catch (_: Throwable) {
                        // Защита от временного переполнения Binder при резком изменении размера
                    }
                }
                tickCounter++
            }

            nextScheduledElapsedMs += 1000.0 / MediaWidgetRenderer.TARGET_FPS
            val postNow = SystemClock.elapsedRealtime().toDouble()
            if (postNow - nextScheduledElapsedMs > 150.0) {
                nextScheduledElapsedMs = postNow
            }
            val waitMs = (nextScheduledElapsedMs - postNow).roundToInt().coerceIn(1, 40).toLong()
            loopHandler?.postDelayed(this, waitMs)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        screenInteractive = pm.isInteractive

        loopThread = HandlerThread("MediaWidgetLoop").apply { start() }
        loopHandler = Handler(loopThread!!.looper)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val previousVersion = config.mediaVersion
        val loadedConfig = MediaWidgetRenderer.loadConfig(this)
        config = loadedConfig

        // Обязательно вызываем startForeground сразу, чтобы исключить краш на Android 8–15
        startAsForeground(loadedConfig)

        if (intent?.action == ACTION_STOP) {
            val paused = loadedConfig.copy(isPlaying = false)
            config = paused
            MediaWidgetRenderer.saveConfig(this, paused)
            stopSafely()
            return START_NOT_STICKY
        }

        val manager = AppWidgetManager.getInstance(this)
        val ids = manager.getAppWidgetIds(ComponentName(this, MediaWidgetProvider::class.java))
        if (ids.isEmpty() ||
            loadedConfig.mediaType != "video" ||
            !loadedConfig.isPlaying ||
            !MediaWidgetRenderer.hasFrames(this, loadedConfig.frameCount)
        ) {
            stopSafely()
            return START_NOT_STICKY
        }

        val mediaChanged = previousVersion != loadedConfig.mediaVersion
        resumeLoop(resetMedia = mediaChanged, clearSizes = true)
        return START_STICKY
    }

    override fun onDestroy() {
        pauseLoop()
        isRunning = false
        if (receiverRegistered) {
            try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
        loopHandler?.post {
            frameCache.evictAll()
            widgetBuffers.clear()
            widgetSizeCache.clear()
        }
        loopThread?.quitSafely()
        loopThread = null
        loopHandler = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopSafely() {
        pauseLoop()
        isRunning = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun startAsForeground(cfg: MediaWidgetConfig) {
        createChannelIfNeeded()
        val openPending = MediaWidgetProvider.buildOpenAppPendingIntent(this)
        val stopIntent = Intent(this, MediaWidgetService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            REQUEST_CODE_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val speedText = if (cfg.videoSpeed % 1f == 0f) {
            "${cfg.videoSpeed.toInt()}×"
        } else {
            "${String.format(Locale.US, "%.2f", cfg.videoSpeed).trimEnd('0').trimEnd('.')}×"
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val stopAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Notification.Action.Builder(
                Icon.createWithResource(this, android.R.drawable.ic_media_pause),
                "Стоп",
                stopPending
            ).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Action.Builder(0, "Стоп", stopPending).build()
        }

        val notification = builder
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Basic Widget · Видео 30 FPS")
            .setContentText("Скорость: $speedText")
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(stopAction)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Видеовиджет (30 FPS)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun resumeLoop(resetMedia: Boolean, clearSizes: Boolean) {
        val handler = loopHandler ?: return
        handler.post {
            handler.removeCallbacks(frameTickRunnable)
            if (resetMedia) {
                frameCache.evictAll()
                frameCursor = 0.0
            }
            if (clearSizes) {
                widgetSizeCache.clear()
            }
            if (!screenInteractive) return@post
            isLoopRunning = true
            isRunning = true
            lastTickElapsedMs = 0L
            tickCounter = 0L
            handler.post(frameTickRunnable)
        }
    }

    private fun pauseLoop() {
        isLoopRunning = false
        loopHandler?.removeCallbacks(frameTickRunnable)
    }

    private fun getCachedFrame(index: Int): Bitmap? {
        frameCache.get(index)?.let { if (!it.isRecycled) return it }
        val loaded = MediaWidgetRenderer.loadFrameBitmap(this, index) ?: return null
        frameCache.put(index, loaded)
        return loaded
    }

    private fun computeVideoWidgetSize(
        manager: AppWidgetManager,
        id: Int,
        density: Float
    ): CachedWidgetSize {
        val options = manager.getAppWidgetOptions(id)
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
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

        var w = (widthDp * density).roundToInt().coerceAtLeast(140)
        var h = (heightDp * density).roundToInt().coerceAtLeast(140)

        val pixels = w.toFloat() * h.toFloat()
        if (pixels > MAX_VIDEO_PIXELS) {
            val ratio = sqrt(MAX_VIDEO_PIXELS / pixels)
            w = (w * ratio).roundToInt().coerceAtLeast(110)
            h = (h * ratio).roundToInt().coerceAtLeast(110)
        }
        val radiusScale = w.toFloat() / (widthDp * density).coerceAtLeast(1f)
        return CachedWidgetSize(w, h, radiusScale)
    }

    companion object {
        @Volatile
        var isRunning: Boolean = false

        const val ACTION_REFRESH = "com.galaxymode.basicwidget.MEDIA_REFRESH"
        const val ACTION_STOP = "com.galaxymode.basicwidget.MEDIA_STOP"
        private const val CHANNEL_ID = "basic_widget_media_channel"
        private const val NOTIF_ID = 4201
        private const val REQUEST_CODE_STOP = 4202
        private const val BUFFER_COUNT = 3
        private const val FULL_UPDATE_EVERY_TICKS = 90L   // раз в ~3 сек
        private const val SIZE_REFRESH_EVERY_TICKS = 30L  // раз в ~1 сек
        private const val MAX_VIDEO_PIXELS = 110_000f     // ~440 КБ на кадр (< 1 МБ лимита Binder)

        fun startOrRefresh(context: Context) {
            val intent = Intent(context, MediaWidgetService::class.java).apply {
                action = ACTION_REFRESH
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Throwable) {
            }
        }

        fun stop(context: Context) {
            isRunning = false
            try {
                context.stopService(Intent(context, MediaWidgetService::class.java))
            } catch (_: Throwable) {
            }
        }
    }
}
