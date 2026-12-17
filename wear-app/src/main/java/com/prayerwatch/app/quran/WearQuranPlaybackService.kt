package com.prayerwatch.app.quran

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.MediaStyleNotificationHelper
import com.prayerwatch.app.MainActivity
import com.prayerwatch.app.R
import com.prayerwatch.app.sync.WatchSyncClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@UnstableApi
class WearQuranPlaybackService : MediaSessionService() {

  private lateinit var exoPlayer: ExoPlayer
  private var mediaSession: MediaSession? = null
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private var loopEngine: WearQuranLoopEngine? = null
  private var repeatPauseJob: Job? = null
  private var currentAyahDurationMs: Long = 0L
  private var isPausedForRepeat: Boolean = false
  private var currentSource: String = "stream"
  private var lastError: String? = null
  private var consecutiveErrors: Int = 0
  private var isInForeground: Boolean = false

  override fun onCreate() {
    super.onCreate()
    ensureNotificationChannel()

    val audioAttributes = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
      .build()

    exoPlayer = ExoPlayer.Builder(this)
      .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
      .setHandleAudioBecomingNoisy(true)
      .setWakeMode(C.WAKE_MODE_NETWORK)
      .build()

    exoPlayer.addListener(playerListener)

    val sessionPlayer = object : ForwardingPlayer(exoPlayer) {
      override fun getAvailableCommands(): Player.Commands {
        return super.getAvailableCommands().buildUpon()
          .add(COMMAND_SEEK_TO_NEXT)
          .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
          .add(COMMAND_SEEK_TO_PREVIOUS)
          .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
          .build()
      }

      override fun isCommandAvailable(command: Int): Boolean {
        return when (command) {
          COMMAND_SEEK_TO_NEXT,
          COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
          COMMAND_SEEK_TO_PREVIOUS,
          COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> loopEngine != null
          else -> super.isCommandAvailable(command)
        }
      }

      override fun seekToNext() = handleNextAyah()
      override fun seekToNextMediaItem() = handleNextAyah()
      override fun seekToPrevious() = handlePreviousAyah()
      override fun seekToPreviousMediaItem() = handlePreviousAyah()

      override fun pause() {
        cancelRepeatPause()
        super.pause()
        publishState()
      }
    }

    val openCoranIntent = Intent(this, MainActivity::class.java).apply {
      putExtra(MainActivity.EXTRA_ROUTE, MainActivity.ROUTE_CORAN)
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
      this,
      401,
      openCoranIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val session = MediaSession.Builder(this, sessionPlayer)
      .setSessionActivity(pendingIntent)
      .build()
    mediaSession = session
    addSession(session)
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
    return mediaSession
  }

  override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
    if (loopEngine != null) {
      updateForegroundNotification()
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    // Always satisfy startForegroundService() contract synchronously on entry.
    promoteToForeground()

    val result = super.onStartCommand(intent, flags, startId)
    when (intent?.action) {
      ACTION_PLAY -> {
        val surahNum = intent.getIntExtra(EXTRA_SURAH, 1)
        val surahInfo = WearQuranCatalog.findSurah(surahNum)
        val reciterId = intent.getStringExtra(EXTRA_RECITER) ?: WearQuranCatalog.DEFAULT_RECITER_ID
        val repeatPerAyah = intent.getIntExtra(EXTRA_REPEAT, 1)
        val config = WearQuranConfig(
          surahNumber = surahInfo.number,
          surahName = surahInfo.name,
          totalAyahs = surahInfo.ayahCount,
          reciterId = reciterId,
          fromAyah = 1,
          toAyah = surahInfo.ayahCount,
          repeatPerAyah = repeatPerAyah,
          pauseMode = WearPauseMode.NONE
        )
        startWithConfig(config)
      }
      ACTION_TOGGLE -> handleToggle()
      ACTION_NEXT -> handleNextAyah()
      ACTION_PREV -> handlePreviousAyah()
      ACTION_SET_REPEAT -> {
        val repeat = intent.getIntExtra(EXTRA_REPEAT, 1)
        loopEngine?.updateRepeatPerAyah(repeat)
        publishState()
      }
      ACTION_STOP -> handleStop()
      null -> {
        if (loopEngine == null) {
          handleStop()
        }
      }
    }
    return result
  }

  private fun promoteToForeground() {
    try {
      val notification = buildPlaybackNotification()
      val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
      } else {
        0
      }
      ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
      isInForeground = true
    } catch (_: Exception) {
    }
  }

  private fun updateForegroundNotification() {
    if (!isInForeground) {
      promoteToForeground()
      return
    }
    try {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.notify(NOTIFICATION_ID, buildPlaybackNotification())
    } catch (_: Exception) {
    }
  }

  private fun buildPlaybackNotification(): Notification {
    val st = _state.value
    val title = if (st.isActive && st.surahName.isNotBlank()) {
      "${st.surahNumber}. ${st.surahName}"
    } else {
      "Coran · Boucle"
    }
    val text = if (st.isActive) {
      "Verset ${st.currentAyah}/${st.totalAyahs} · Tour #${st.loopCount}"
    } else {
      "Préparation…"
    }

    val openIntent = PendingIntent.getActivity(
      this,
      4200,
      Intent(this, MainActivity::class.java).apply {
        putExtra(MainActivity.EXTRA_ROUTE, MainActivity.ROUTE_CORAN)
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val builder = NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_prayer)
      .setContentTitle(title)
      .setContentText(text)
      .setOngoing(st.isPlaying)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
      .setContentIntent(openIntent)

    mediaSession?.let { session ->
      builder.setStyle(MediaStyleNotificationHelper.MediaStyle(session))
    }

    return builder.build()
  }

  private fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Lecture Coran Montre",
        NotificationManager.IMPORTANCE_LOW
      ).apply {
        description = "Lecture autonome du Coran en boucle"
        setShowBadge(false)
      }
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.createNotificationChannel(channel)
    }
  }

  private fun startWithConfig(config: WearQuranConfig) {
    cancelRepeatPause()
    lastError = null
    consecutiveErrors = 0
    notifyPhoneToStopPlayback()
    val engine = loopEngine
    if (engine == null) {
      loopEngine = WearQuranLoopEngine(config)
    } else {
      engine.reset(config)
    }
    playCurrentAyah(autoPlay = true)
  }

  private fun notifyPhoneToStopPlayback() {
    CoroutineScope(Dispatchers.IO).launch {
      try {
        WatchSyncClient.sendQuranCommand(applicationContext, org.json.JSONObject().put("action", "stop"))
      } catch (_: Exception) {
      }
    }
  }

  private fun handleToggle() {
    if (loopEngine == null) {
      handleStop()
      return
    }
    if (isPausedForRepeat) {
      cancelRepeatPause()
      publishState()
      return
    }
    if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
      exoPlayer.pause()
    } else {
      if (exoPlayer.playbackState == Player.STATE_ENDED || exoPlayer.playbackState == Player.STATE_IDLE) {
        notifyPhoneToStopPlayback()
        playCurrentAyah(autoPlay = true)
      } else {
        notifyPhoneToStopPlayback()
        exoPlayer.play()
      }
    }
    publishState()
  }

  private fun handleNextAyah() {
    val engine = loopEngine ?: return
    cancelRepeatPause()
    engine.nextAyah()
    playCurrentAyah(autoPlay = true)
  }

  private fun handlePreviousAyah() {
    val engine = loopEngine ?: return
    cancelRepeatPause()
    engine.previousAyah()
    playCurrentAyah(autoPlay = true)
  }

  private fun handleStop() {
    cancelRepeatPause()
    try {
      exoPlayer.stop()
      exoPlayer.clearMediaItems()
    } catch (_: Exception) {
    }
    loopEngine = null
    lastError = null
    isInForeground = false
    publishState()
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun playCurrentAyah(autoPlay: Boolean) {
    val engine = loopEngine ?: return
    val cfg = engine.config
    val ayah = engine.currentAyah

    val localFile = WearQuranCache.getLocalAyahFile(this, cfg.reciterId, cfg.surahNumber, ayah)
    val uri = if (localFile != null) {
      currentSource = "offline"
      Uri.fromFile(localFile)
    } else {
      currentSource = "stream"
      Uri.parse(WearQuranCatalog.buildAyahAudioUrl(cfg.reciterId, cfg.surahNumber, ayah))
    }

    val metadata = MediaMetadata.Builder()
      .setTitle(cfg.surahName)
      .setArtist("Verset $ayah/${cfg.totalAyahs} · Tour #${engine.loopCount}")
      .build()

    val item = MediaItem.Builder()
      .setUri(uri)
      .setMediaId("${cfg.reciterId}:${cfg.surahNumber}:$ayah")
      .setMediaMetadata(metadata)
      .build()

    currentAyahDurationMs = 0L
    lastError = null
    exoPlayer.setMediaItem(item)
    exoPlayer.prepare()
    exoPlayer.playWhenReady = autoPlay
    publishState()
  }

  private fun cancelRepeatPause() {
    repeatPauseJob?.cancel()
    repeatPauseJob = null
    isPausedForRepeat = false
  }

  private val playerListener = object : Player.Listener {
    override fun onPlaybackStateChanged(playbackState: Int) {
      when (playbackState) {
        Player.STATE_READY -> {
          consecutiveErrors = 0
          if (exoPlayer.duration > 0L) currentAyahDurationMs = exoPlayer.duration
          publishState()
        }
        Player.STATE_BUFFERING -> publishState()
        Player.STATE_ENDED -> {
          val engine = loopEngine ?: return
          when (val step = engine.onAyahCompleted(currentAyahDurationMs)) {
            is WearQuranLoopEngine.CompletionStep.PauseThenAdvance -> {
              isPausedForRepeat = true
              publishState()
              repeatPauseJob?.cancel()
              repeatPauseJob = serviceScope.launch {
                delay(step.delayMs)
                isPausedForRepeat = false
                engine.advanceAfterAyah()
                playCurrentAyah(autoPlay = true)
              }
            }
            is WearQuranLoopEngine.CompletionStep.PlayAyah -> {
              playCurrentAyah(autoPlay = true)
            }
          }
        }
        Player.STATE_IDLE -> publishState()
      }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
      publishState()
    }

    override fun onPlayerError(error: PlaybackException) {
      consecutiveErrors += 1
      lastError = if (currentSource == "stream") {
        "Pas de réseau Wi-Fi"
      } else {
        "Erreur lecture audio"
      }
      if (consecutiveErrors <= 2 && loopEngine != null) {
        serviceScope.launch {
          delay(1200L)
          if (loopEngine != null) playCurrentAyah(autoPlay = true)
        }
      } else {
        exoPlayer.pause()
      }
      publishState()
    }
  }

  private fun publishState() {
    val engine = loopEngine
    _state.value = if (engine == null) {
      WearQuranState(isActive = false)
    } else {
      val cfg = engine.config
      WearQuranState(
        isActive = true,
        isPlaying = exoPlayer.isPlaying || (exoPlayer.playWhenReady && !isPausedForRepeat && exoPlayer.playbackState != Player.STATE_IDLE),
        isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING,
        isPausedForRepeat = isPausedForRepeat,
        surahNumber = cfg.surahNumber,
        surahName = cfg.surahName,
        reciterId = cfg.reciterId,
        currentAyah = engine.currentAyah,
        totalAyahs = cfg.totalAyahs,
        fromAyah = cfg.fromAyah,
        toAyah = cfg.toAyah,
        repeatPerAyah = cfg.repeatPerAyah,
        currentAyahRepeat = engine.currentAyahRepeat,
        loopCount = engine.loopCount,
        source = currentSource,
        error = lastError
      )
    }
    if (_state.value.isActive) {
      updateForegroundNotification()
    }
  }

  override fun onDestroy() {
    cancelRepeatPause()
    serviceScope.cancel()
    mediaSession?.let { session ->
      try {
        removeSession(session)
      } catch (_: Exception) {
      }
      try {
        session.player.release()
        session.release()
      } catch (_: Exception) {
      }
    }
    mediaSession = null
    isInForeground = false
    _state.value = WearQuranState(isActive = false)
    super.onDestroy()
  }

  companion object {
    private const val CHANNEL_ID = "wear_quran_playback_channel_v1"
    private const val NOTIFICATION_ID = 4201

    const val ACTION_PLAY = "com.prayerwatch.app.quran.PLAY"
    const val ACTION_TOGGLE = "com.prayerwatch.app.quran.TOGGLE"
    const val ACTION_NEXT = "com.prayerwatch.app.quran.NEXT"
    const val ACTION_PREV = "com.prayerwatch.app.quran.PREV"
    const val ACTION_SET_REPEAT = "com.prayerwatch.app.quran.SET_REPEAT"
    const val ACTION_STOP = "com.prayerwatch.app.quran.STOP"

    const val EXTRA_SURAH = "extra_surah"
    const val EXTRA_RECITER = "extra_reciter"
    const val EXTRA_REPEAT = "extra_repeat"

    private val _state = MutableStateFlow(WearQuranState(isActive = false))
    val state: StateFlow<WearQuranState> = _state.asStateFlow()

    private fun safeStartForegroundService(context: Context, intent: Intent) {
      try {
        ContextCompat.startForegroundService(context, intent)
      } catch (_: Exception) {
        try {
          context.startService(intent)
        } catch (_: Exception) {
        }
      }
    }

    fun playSurah(context: Context, surahNumber: Int, reciterId: String, repeatPerAyah: Int = 1) {
      val intent = Intent(context, WearQuranPlaybackService::class.java).apply {
        action = ACTION_PLAY
        putExtra(EXTRA_SURAH, surahNumber)
        putExtra(EXTRA_RECITER, reciterId)
        putExtra(EXTRA_REPEAT, repeatPerAyah)
      }
      safeStartForegroundService(context, intent)
    }

    fun togglePlayPause(context: Context) {
      dispatch(context, ACTION_TOGGLE)
    }

    fun nextAyah(context: Context) {
      dispatch(context, ACTION_NEXT)
    }

    fun previousAyah(context: Context) {
      dispatch(context, ACTION_PREV)
    }

    fun setRepeat(context: Context, repeatPerAyah: Int) {
      val intent = Intent(context, WearQuranPlaybackService::class.java).apply {
        action = ACTION_SET_REPEAT
        putExtra(EXTRA_REPEAT, repeatPerAyah)
      }
      safeStartForegroundService(context, intent)
    }

    fun stop(context: Context) {
      val intent = Intent(context, WearQuranPlaybackService::class.java).apply {
        action = ACTION_STOP
      }
      try {
        context.startService(intent)
      } catch (_: Exception) {
      }
    }

    private fun dispatch(context: Context, actionName: String) {
      val intent = Intent(context, WearQuranPlaybackService::class.java).apply {
        action = actionName
      }
      if (_state.value.isActive) {
        safeStartForegroundService(context, intent)
      } else {
        try {
          context.startService(intent)
        } catch (_: Exception) {
        }
      }
    }
  }
}
