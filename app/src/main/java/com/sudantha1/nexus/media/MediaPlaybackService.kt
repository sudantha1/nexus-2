package com.sudantha1.nexus.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat as MediaNotificationCompat
import com.sudantha1.nexus.MainActivity
import com.sudantha1.nexus.R
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MediaPlaybackService : Service() {

    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var notificationManager: NotificationManager

    private val artworkExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var isForegroundStarted: Boolean = false
    private var loadedArtworkUrl: String = ""
    private var loadedArtworkBitmap: Bitmap? = null

    @Volatile
    private var latestRequestedArtworkUrl: String = ""

    companion object {
        private const val CHANNEL_ID = "nexus_media_playback"
        private const val NOTIFICATION_ID = 4041

        const val ACTION_UPDATE = "com.sudantha1.nexus.media.UPDATE"
        const val ACTION_PLAY_PAUSE = "com.sudantha1.nexus.media.PLAY_PAUSE"
        const val ACTION_NEXT = "com.sudantha1.nexus.media.NEXT"
        const val ACTION_PREV = "com.sudantha1.nexus.media.PREV"
        const val ACTION_STOP = "com.sudantha1.nexus.media.STOP"
        private const val CUSTOM_ACTION_STOP = "com.sudantha1.nexus.media.CUSTOM_STOP"

        const val EXTRA_TAB_ID = "extra_tab_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_ARTWORK_URL = "extra_artwork_url"
        const val EXTRA_HOST = "extra_host"
        const val EXTRA_IS_PLAYING = "extra_is_playing"

        @Volatile
        private var activeInstance: MediaPlaybackService? = null

        fun startOrUpdate(context: Context, state: MediaState) {
            MediaController.currentState = state
            val running = activeInstance
            if (running != null) {
                running.updateStateLive(state)
                return
            }
            val intent = Intent(context, MediaPlaybackService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TAB_ID, state.tabId)
                putExtra(EXTRA_TITLE, state.title)
                putExtra(EXTRA_ARTIST, state.artist)
                putExtra(EXTRA_ARTWORK_URL, state.artworkUrl)
                putExtra(EXTRA_HOST, state.host)
                putExtra(EXTRA_IS_PLAYING, state.isPlaying)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val running = activeInstance
            if (running != null) {
                running.stopFromCaller()
                return
            }
            val intent = Intent(context, MediaPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        notificationManager = getSystemService(NotificationManager::class.java)
        createNotificationChannel()
        initMediaSession()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Media Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Background audio and video playback controls"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun initMediaSession() {
        mediaSession = MediaSessionCompat(this, "NexusMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    val state = MediaController.currentState ?: return
                    MediaController.dispatchCommand(state.tabId, "play")
                }

                override fun onPause() {
                    val state = MediaController.currentState ?: return
                    MediaController.dispatchCommand(state.tabId, "pause")
                }

                override fun onSkipToNext() {
                    val state = MediaController.currentState ?: return
                    MediaController.dispatchCommand(state.tabId, "next")
                }

                override fun onSkipToPrevious() {
                    val state = MediaController.currentState ?: return
                    MediaController.dispatchCommand(state.tabId, "prev")
                }

                override fun onStop() {
                    stopPlaybackAndService()
                }

                override fun onCustomAction(action: String?, extras: Bundle?) {
                    if (action == CUSTOM_ACTION_STOP) {
                        stopPlaybackAndService()
                    }
                }
            })
            isActive = true
        }
    }

    fun updateStateLive(state: MediaState) {
        mainHandler.post {
            if (activeInstance !== this) return@post
            MediaController.currentState = state
            postOrUpdateNotification(state)
            loadArtworkIfNeeded(state)
        }
    }

    fun stopFromCaller() {
        mainHandler.post {
            if (activeInstance !== this) return@post
            stopPlaybackAndService()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopPlaybackAndService()
                return START_NOT_STICKY
            }
            ACTION_PLAY_PAUSE -> {
                val state = MediaController.currentState
                if (state != null) {
                    MediaController.dispatchCommand(state.tabId, "toggle")
                    val optimistic = state.copy(isPlaying = !state.isPlaying)
                    MediaController.currentState = optimistic
                    postOrUpdateNotification(optimistic)
                } else {
                    stopPlaybackAndService()
                }
                return START_NOT_STICKY
            }
            ACTION_NEXT -> {
                val state = MediaController.currentState
                if (state != null) {
                    MediaController.dispatchCommand(state.tabId, "next")
                }
                return START_NOT_STICKY
            }
            ACTION_PREV -> {
                val state = MediaController.currentState
                if (state != null) {
                    MediaController.dispatchCommand(state.tabId, "prev")
                }
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val state = MediaState(
                    tabId = intent.getStringExtra(EXTRA_TAB_ID).orEmpty(),
                    title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Playing media" },
                    artist = intent.getStringExtra(EXTRA_ARTIST).orEmpty(),
                    artworkUrl = intent.getStringExtra(EXTRA_ARTWORK_URL).orEmpty(),
                    host = intent.getStringExtra(EXTRA_HOST).orEmpty(),
                    isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, true)
                )
                MediaController.currentState = state
                postOrUpdateNotification(state)
                loadArtworkIfNeeded(state)
                return START_NOT_STICKY
            }
            else -> {
                val fallback = MediaController.currentState
                if (fallback != null) {
                    postOrUpdateNotification(fallback)
                } else {
                    stopPlaybackAndService()
                }
                return START_NOT_STICKY
            }
        }
    }

    private fun postOrUpdateNotification(state: MediaState) {
        updateMediaSession(state)
        val notification = buildNotification(state)
        if (!isForegroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundStarted = true
        } else {
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun updateMediaSession(state: MediaState) {
        val artwork = if (state.artworkUrl.isNotBlank() && state.artworkUrl == loadedArtworkUrl) {
            loadedArtworkBitmap
        } else {
            null
        }
        val metadata = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, state.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, state.artist.ifBlank { state.host })
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, state.host)
            .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork)
            .putBitmap(MediaMetadataCompat.METADATA_KEY_ART, artwork)
            .build()
        mediaSession.setMetadata(metadata)

        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_STOP

        val playbackState = PlaybackStateCompat.Builder()
            .setActions(actions)
            .setState(
                if (state.isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN,
                if (state.isPlaying) 1.0f else 0.0f
            )
            .addCustomAction(
                PlaybackStateCompat.CustomAction.Builder(
                    CUSTOM_ACTION_STOP,
                    "Stop",
                    R.drawable.ic_media_stop
                ).build()
            )
            .build()
        mediaSession.setPlaybackState(playbackState)
    }

    private fun buildNotification(state: MediaState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TAB_ID, state.tabId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevPending = serviceActionPendingIntent(ACTION_PREV, 101)
        val playPausePending = serviceActionPendingIntent(ACTION_PLAY_PAUSE, 102)
        val nextPending = serviceActionPendingIntent(ACTION_NEXT, 103)
        val stopPending = serviceActionPendingIntent(ACTION_STOP, 104)

        val playPauseIcon = if (state.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
        val playPauseLabel = if (state.isPlaying) "Pause" else "Play"
        val artwork = if (state.artworkUrl.isNotBlank() && state.artworkUrl == loadedArtworkUrl) {
            loadedArtworkBitmap
        } else {
            null
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_nexus)
            .setSubText(state.host.ifBlank { null })
            .setContentTitle(state.title)
            .setContentText(state.artist.ifBlank { state.host })
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(stopPending)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(R.drawable.ic_media_prev, "Previous", prevPending)
            .addAction(playPauseIcon, playPauseLabel, playPausePending)
            .addAction(R.drawable.ic_media_next, "Next", nextPending)
            .addAction(R.drawable.ic_media_stop, "Stop", stopPending)
            .setStyle(
                MediaNotificationCompat.MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )

        if (artwork != null) {
            builder.setLargeIcon(artwork)
        }

        return builder.build()
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, MediaPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadArtworkIfNeeded(state: MediaState) {
        val url = state.artworkUrl.trim()
        if (url.isEmpty()) {
            latestRequestedArtworkUrl = ""
            loadedArtworkUrl = ""
            loadedArtworkBitmap = null
            return
        }
        if (url == loadedArtworkUrl) return

        latestRequestedArtworkUrl = url
        artworkExecutor.execute {
            val bitmap = downloadArtworkBitmap(url) ?: return@execute
            mainHandler.post {
                if (activeInstance !== this || latestRequestedArtworkUrl != url) return@post
                val latest = MediaController.currentState ?: return@post
                if (latest.artworkUrl == url) {
                    loadedArtworkUrl = url
                    loadedArtworkBitmap = bitmap
                    postOrUpdateNotification(latest)
                }
            }
        }
    }

    private fun downloadArtworkBitmap(urlStr: String): Bitmap? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode !in 200..299) return null
                val raw = conn.inputStream.use { BitmapFactory.decodeStream(it) } ?: return null
                val maxDim = maxOf(raw.width, raw.height)
                if (maxDim <= 256) return raw
                val scale = 256f / maxDim.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== raw) raw.recycle()
                scaled
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun stopPlaybackAndService() {
        val tabId = MediaController.activeMediaTabId
        if (tabId != null) {
            MediaController.dispatchCommand(tabId, "stop")
            MediaController.notifyStopped(tabId)
        }
        isForegroundStarted = false
        latestRequestedArtworkUrl = ""
        loadedArtworkUrl = ""
        loadedArtworkBitmap = null
        if (::mediaSession.isInitialized) {
            mediaSession.isActive = false
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopPlaybackAndService()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        isForegroundStarted = false
        artworkExecutor.shutdownNow()
        if (::mediaSession.isInitialized) {
            mediaSession.isActive = false
            mediaSession.release()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
