package com.galaxymode.basicwidget

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.KeyEvent
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

data class MusicTrackState(
    val title: String = "",
    val artist: String = "",
    val isPlaying: Boolean = false,
    val packageName: String = "",
    val hasSession: Boolean = false,
    val dominantColor: Int = Color.parseColor("#38BDF8"),
    val coverVersion: Long = 0L
)

class MusicNotificationListener : NotificationListenerService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var sessionManager: MediaSessionManager? = null
    private val trackedControllers = mutableListOf<MediaController>()

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachControllers(controllers.orEmpty())
        syncStateFromControllers(this, controllers.orEmpty())
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            syncStateFromControllers(this@MusicNotificationListener, trackedControllers)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            syncStateFromControllers(this@MusicNotificationListener, trackedControllers)
        }

        override fun onSessionDestroyed() {
            refreshFromSystem(this@MusicNotificationListener)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            sessionManager = manager
            val component = ComponentName(this, MusicNotificationListener::class.java)
            manager?.addOnActiveSessionsChangedListener(sessionsListener, component, mainHandler)
            val active = manager?.getActiveSessions(component).orEmpty()
            attachControllers(active)
            syncStateFromControllers(this, active)
        } catch (_: Throwable) {
        }
    }

    override fun onListenerDisconnected() {
        detachControllers()
        try {
            sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Throwable) {
        }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        mainHandler.postDelayed({
            try {
                val component = ComponentName(this, MusicNotificationListener::class.java)
                val active = sessionManager?.getActiveSessions(component).orEmpty()
                if (active.isNotEmpty()) {
                    attachControllers(active)
                    syncStateFromControllers(this, active)
                }
            } catch (_: Throwable) {
            }
        }, 250L)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        mainHandler.postDelayed({
            try {
                val component = ComponentName(this, MusicNotificationListener::class.java)
                val active = sessionManager?.getActiveSessions(component).orEmpty()
                attachControllers(active)
                syncStateFromControllers(this, active)
            } catch (_: Throwable) {
            }
        }, 250L)
    }

    private fun attachControllers(controllers: List<MediaController>) {
        detachControllers()
        for (controller in controllers) {
            try {
                controller.registerCallback(controllerCallback, mainHandler)
                trackedControllers.add(controller)
            } catch (_: Throwable) {
            }
        }
    }

    private fun detachControllers() {
        for (controller in trackedControllers) {
            try {
                controller.unregisterCallback(controllerCallback)
            } catch (_: Throwable) {
            }
        }
        trackedControllers.clear()
    }

    companion object {
        private const val STATE_PREFS = "basic_music_state"
        private const val COVER_FILE = "music_cover.png"

        @Volatile
        private var lastTrackKey: String = ""

        @Volatile
        private var lastCoverKey: String = ""

        fun hasNotificationListenerAccess(context: Context): Boolean {
            return try {
                val enabled = Settings.Secure.getString(
                    context.contentResolver,
                    "enabled_notification_listeners"
                ) ?: return false
                enabled.contains(context.packageName)
            } catch (_: Throwable) {
                false
            }
        }

        fun loadState(context: Context): MusicTrackState {
            val p = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
            return MusicTrackState(
                title = p.getString("title", "") ?: "",
                artist = p.getString("artist", "") ?: "",
                isPlaying = p.getBoolean("isPlaying", false),
                packageName = p.getString("packageName", "") ?: "",
                hasSession = p.getBoolean("hasSession", false),
                dominantColor = p.getInt("dominantColor", Color.parseColor("#38BDF8")),
                coverVersion = p.getLong("coverVersion", 0L)
            )
        }

        private fun saveState(context: Context, state: MusicTrackState) {
            context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE).edit()
                .putString("title", state.title)
                .putString("artist", state.artist)
                .putBoolean("isPlaying", state.isPlaying)
                .putString("packageName", state.packageName)
                .putBoolean("hasSession", state.hasSession)
                .putInt("dominantColor", state.dominantColor)
                .putLong("coverVersion", state.coverVersion)
                .apply()
        }

        fun loadCoverBitmap(context: Context): Bitmap? {
            return try {
                val file = File(context.filesDir, COVER_FILE)
                if (file.exists() && file.length() > 0L) {
                    BitmapFactory.decodeFile(file.absolutePath)
                } else {
                    null
                }
            } catch (_: Throwable) {
                null
            }
        }

        private fun saveCoverBitmap(context: Context, source: Bitmap?): Boolean {
            val file = File(context.filesDir, COVER_FILE)
            if (source == null || source.isRecycled) {
                if (file.exists()) file.delete()
                return false
            }
            return try {
                val longest = max(source.width, source.height)
                val scaled = if (longest > 256) {
                    val ratio = 256f / longest.toFloat()
                    Bitmap.createScaledBitmap(
                        source,
                        (source.width * ratio).roundToInt().coerceAtLeast(32),
                        (source.height * ratio).roundToInt().coerceAtLeast(32),
                        true
                    )
                } else {
                    source
                }
                file.outputStream().use { out ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                if (scaled !== source) scaled.recycle()
                true
            } catch (_: Throwable) {
                false
            }
        }

        private fun extractDominantColor(bitmap: Bitmap?): Int {
            val fallback = Color.parseColor("#38BDF8")
            if (bitmap == null || bitmap.isRecycled) return fallback
            return try {
                val small = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
                var bestColor = fallback
                var bestScore = -1f
                var rSum = 0L
                var gSum = 0L
                var bSum = 0L
                var count = 0L
                val hsv = FloatArray(3)

                for (y in 0 until small.height) {
                    for (x in 0 until small.width) {
                        val px = small.getPixel(x, y)
                        if (Color.alpha(px) < 180) continue
                        val r = Color.red(px)
                        val g = Color.green(px)
                        val b = Color.blue(px)
                        rSum += r
                        gSum += g
                        bSum += b
                        count++

                        Color.RGBToHSV(r, g, b, hsv)
                        val sat = hsv[1]
                        val bri = hsv[2]
                        if (bri in 0.22f..0.95f && sat >= 0.22f) {
                            val score = sat * 1.4f + (1f - kotlin.math.abs(bri - 0.62f))
                            if (score > bestScore) {
                                bestScore = score
                                bestColor = Color.rgb(r, g, b)
                            }
                        }
                    }
                }
                if (small !== bitmap) small.recycle()

                if (bestScore > 0f) {
                    bestColor
                } else if (count > 0L) {
                    Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
                } else {
                    fallback
                }
            } catch (_: Throwable) {
                fallback
            }
        }

        private fun pickPrimaryController(controllers: List<MediaController>): MediaController? {
            if (controllers.isEmpty()) return null
            val playing = controllers.firstOrNull { ctrl ->
                val st = ctrl.playbackState?.state
                st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
            }
            if (playing != null) return playing

            val withTitle = controllers.firstOrNull { ctrl ->
                val md = ctrl.metadata
                !md?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank()
            }
            return withTitle ?: controllers.firstOrNull()
        }

        private fun extractArt(metadata: MediaMetadata?): Bitmap? {
            if (metadata == null) return null
            return metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        }

        fun refreshFromSystem(context: Context): MusicTrackState {
            if (!hasNotificationListenerAccess(context)) {
                return loadState(context)
            }
            return try {
                val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                val component = ComponentName(context, MusicNotificationListener::class.java)
                val active = manager?.getActiveSessions(component).orEmpty()
                syncStateFromControllers(context, active)
            } catch (_: Throwable) {
                loadState(context)
            }
        }

        private fun syncStateFromControllers(
            context: Context,
            controllers: List<MediaController>
        ): MusicTrackState {
            val prev = loadState(context)
            val primary = pickPrimaryController(controllers)

            if (primary == null) {
                val cleared = prev.copy(isPlaying = false, hasSession = false)
                val key = "none|${cleared.title}|${cleared.artist}"
                if (prev.isPlaying || prev.hasSession) {
                    lastTrackKey = key
                    saveState(context, cleared)
                    try { MusicWidgetProvider.updateAll(context) } catch (_: Throwable) {}
                }
                return cleared
            }

            val md = primary.metadata
            val pbState = primary.playbackState?.state
            val isPlaying = pbState == PlaybackState.STATE_PLAYING || pbState == PlaybackState.STATE_BUFFERING
            val title = (md?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: "").trim()
            val artist = (md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?: "").trim()
            val pkg = primary.packageName ?: ""

            val art = extractArt(md)
            val coverKey = "$pkg|$title|$artist|${art?.width ?: 0}x${art?.height ?: 0}"
            var dominantColor = prev.dominantColor
            var coverVersion = prev.coverVersion

            if (coverKey != lastCoverKey || !File(context.filesDir, COVER_FILE).exists()) {
                lastCoverKey = coverKey
                if (art != null) {
                    saveCoverBitmap(context, art)
                    dominantColor = extractDominantColor(art)
                    coverVersion = System.currentTimeMillis()
                } else if (title != prev.title || artist != prev.artist) {
                    saveCoverBitmap(context, null)
                    dominantColor = Color.parseColor("#38BDF8")
                    coverVersion = System.currentTimeMillis()
                }
            }

            val next = MusicTrackState(
                title = title.ifEmpty { prev.title },
                artist = if (title.isNotEmpty()) artist else prev.artist,
                isPlaying = isPlaying,
                packageName = pkg.ifEmpty { prev.packageName },
                hasSession = true,
                dominantColor = dominantColor,
                coverVersion = coverVersion
            )

            val trackKey = "${next.packageName}|${next.title}|${next.artist}|${next.isPlaying}|${next.coverVersion}"
            if (trackKey != lastTrackKey) {
                lastTrackKey = trackKey
                saveState(context, next)
                try { MusicWidgetProvider.updateAll(context) } catch (_: Throwable) {}
            }
            return next
        }

        fun sendMediaCommand(context: Context, command: String) {
            var handled = false
            if (hasNotificationListenerAccess(context)) {
                try {
                    val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                    val component = ComponentName(context, MusicNotificationListener::class.java)
                    val controllers = manager?.getActiveSessions(component).orEmpty()
                    val primary = pickPrimaryController(controllers)
                    if (primary != null) {
                        val controls = primary.transportControls
                        when (command) {
                            "prev" -> {
                                controls.skipToPrevious()
                                handled = true
                            }
                            "next" -> {
                                controls.skipToNext()
                                handled = true
                            }
                            "play_pause" -> {
                                val st = primary.playbackState?.state
                                if (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING) {
                                    controls.pause()
                                } else {
                                    controls.play()
                                }
                                handled = true
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }

            if (!handled) {
                try {
                    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    val keyCode = when (command) {
                        "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                        "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                        else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                    }
                    audio?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                    audio?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
                } catch (_: Throwable) {
                }
            }

            Handler(Looper.getMainLooper()).postDelayed({
                refreshFromSystem(context)
                try { MusicWidgetProvider.updateAll(context) } catch (_: Throwable) {}
            }, 350L)
        }
    }
}
