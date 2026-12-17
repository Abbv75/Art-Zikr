package expo.modules.wearsync.quran

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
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
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import expo.modules.wearsync.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

@UnstableApi
class QuranPlaybackService : MediaSessionService() {

  private lateinit var exoPlayer: ExoPlayer
  private var mediaSession: MediaSession? = null
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private var loopEngine: QuranLoopEngine? = null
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

    // Map system MediaSession Next/Previous (lock screen, earbuds, Wear) to our Ayah loop engine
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

      override fun seekToNext() {
        handleNextAyah()
      }

      override fun seekToNextMediaItem() {
        handleNextAyah()
      }

      override fun seekToPrevious() {
        handlePreviousAyah()
      }

      override fun seekToPreviousMediaItem() {
        handlePreviousAyah()
      }

      override fun play() {
        if (isPausedForRepeat) {
          cancelRepeatPause()
          advanceNowAndPlay()
        } else {
          super.play()
        }
      }

      override fun pause() {
        cancelRepeatPause()
        super.pause()
        publishState()
      }
    }

    val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
    val sessionActivityPendingIntent = launchIntent?.let {
      PendingIntent.getActivity(
        this,
        0,
        it,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
    }

    val session = MediaSession.Builder(this, sessionPlayer).apply {
      if (sessionActivityPendingIntent != null) {
        setSessionActivity(sessionActivityPendingIntent)
      }
    }.build()
    mediaSession = session
    addSession(session)
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
    return mediaSession
  }

  override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
    // We manage our foreground notification deterministically to prevent
    // ForegroundServiceDidNotStartInTimeException and premature stopForeground() calls.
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
        val configJson = intent.getStringExtra(EXTRA_CONFIG_JSON)
        val config = configJson?.let { QuranPlaybackConfig.fromJson(it) }
        if (config != null) {
          startWithConfig(config)
        } else if (loopEngine == null) {
          handleStop()
        }
      }
      ACTION_TOGGLE -> handleTogglePlayPause()
      ACTION_PAUSE -> {
        cancelRepeatPause()
        exoPlayer.pause()
        publishState()
      }
      ACTION_RESUME -> {
        if (loopEngine != null) {
          if (isPausedForRepeat) {
            cancelRepeatPause()
            advanceNowAndPlay()
          } else {
            exoPlayer.play()
          }
          publishState()
        }
      }
      ACTION_NEXT -> handleNextAyah()
      ACTION_PREV -> handlePreviousAyah()
      ACTION_JUMP_AYAH -> {
        val ayah = intent.getIntExtra(EXTRA_AYAH, 1)
        handleJumpAyah(ayah)
      }
      ACTION_UPDATE_HIFZ -> {
        val engine = loopEngine
        if (engine != null) {
          val fromAyah = intent.getIntExtra(EXTRA_FROM_AYAH, engine.config.fromAyah)
          val toAyah = intent.getIntExtra(EXTRA_TO_AYAH, engine.config.toAyah)
          val repeatPerAyah = intent.getIntExtra(EXTRA_REPEAT_PER_AYAH, engine.config.repeatPerAyah)
          val pauseMode = PauseMode.fromWire(intent.getStringExtra(EXTRA_PAUSE_MODE))
          val previousAyah = engine.currentAyah
          engine.updateHifzOptions(fromAyah, toAyah, repeatPerAyah, pauseMode)
          if (engine.currentAyah != previousAyah) {
            cancelRepeatPause()
            playCurrentAyah(autoPlay = exoPlayer.playWhenReady)
          } else {
            publishState()
          }
        }
      }
      ACTION_STOP -> handleStop()
      ACTION_SYNC_STATE -> {
        publishState()
        if (loopEngine == null) {
          handleStop()
        }
      }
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
    val state = buildCurrentState()
    val title = if (state.isActive && state.surahName.isNotBlank()) {
      "${state.surahNumber}. ${state.surahName}"
    } else {
      "Coran · Lecture en boucle"
    }
    val repeatTag = when {
      !state.isActive -> ""
      state.repeatPerAyah == 0 -> " · ∞"
      state.repeatPerAyah > 1 -> " · ${state.currentAyahRepeat}/${state.repeatPerAyah}"
      else -> ""
    }
    val contentText = when {
      !state.isActive -> "Préparation de la récitation…"
      state.isPausedForRepeat -> "Verset ${state.currentAyah}/${state.totalAyahs} · Répétez… · Tour #${state.loopCount}"
      else -> "Verset ${state.currentAyah}/${state.totalAyahs}$repeatTag · Tour #${state.loopCount}"
    }

    val openIntent = packageManager.getLaunchIntentForPackage(packageName)?.let {
      PendingIntent.getActivity(
        this,
        4100,
        it,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
    }

    val prevIntent = serviceActionPendingIntent(4101, ACTION_PREV)
    val toggleIntent = serviceActionPendingIntent(4102, ACTION_TOGGLE)
    val nextIntent = serviceActionPendingIntent(4103, ACTION_NEXT)
    val stopIntent = serviceActionPendingIntent(4104, ACTION_STOP)

    val builder = NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_quran_notif)
      .setContentTitle(title)
      .setContentText(contentText)
      .setSubText(QuranReciters.resolve(state.reciterId).displayName)
      .setOngoing(state.isPlaying)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
      .addAction(android.R.drawable.ic_media_previous, "Préc.", prevIntent)
      .addAction(
        if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
        if (state.isPlaying) "Pause" else "Lire",
        toggleIntent
      )
      .addAction(android.R.drawable.ic_media_next, "Suiv.", nextIntent)
      .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)

    if (openIntent != null) {
      builder.setContentIntent(openIntent)
    }

    mediaSession?.let { session ->
      builder.setStyle(
        MediaStyleNotificationHelper.MediaStyle(session)
          .setShowActionsInCompactView(0, 1, 2)
      )
    }

    return builder.build()
  }

  private fun serviceActionPendingIntent(requestCode: Int, actionName: String): PendingIntent {
    val intent = Intent(this, QuranPlaybackService::class.java).apply { action = actionName }
    return PendingIntent.getService(
      this,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  private fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Lecture Coran en boucle",
        NotificationManager.IMPORTANCE_LOW
      ).apply {
        description = "Contrôles de lecture du Coran en arrière-plan"
        setShowBadge(false)
      }
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.createNotificationChannel(channel)
    }
  }

  private fun startWithConfig(config: QuranPlaybackConfig) {
    cancelRepeatPause()
    lastError = null
    consecutiveErrors = 0
    notifyWatchToStopPlayback()
    val engine = loopEngine
    if (engine == null) {
      loopEngine = QuranLoopEngine(config)
    } else {
      engine.reset(config)
    }
    playCurrentAyah(autoPlay = true)
  }

  private fun notifyWatchToStopPlayback() {
    ioScope.launch {
      try {
        val nodes = Wearable.getNodeClient(applicationContext).connectedNodes.await()
        val msgClient = Wearable.getMessageClient(applicationContext)
        for (node in nodes) {
          msgClient.sendMessage(node.id, PATH_QURAN_STOP_WATCH, ByteArray(0)).await()
        }
      } catch (_: Exception) {
      }
    }
  }

  private fun handleTogglePlayPause() {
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
        notifyWatchToStopPlayback()
        playCurrentAyah(autoPlay = true)
      } else {
        notifyWatchToStopPlayback()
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

  private fun handleJumpAyah(ayahNumber: Int) {
    val engine = loopEngine ?: return
    cancelRepeatPause()
    engine.jumpToAyah(ayahNumber)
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

    val localFile = QuranCacheManager.getLocalAyahFile(this, cfg.reciterId, cfg.surahNumber, ayah)
    val uri = if (localFile != null) {
      currentSource = "offline"
      Uri.fromFile(localFile)
    } else {
      currentSource = "stream"
      Uri.parse(QuranReciters.buildAyahAudioUrl(cfg.reciterId, cfg.surahNumber, ayah))
    }

    val repeatTag = when {
      cfg.repeatPerAyah == 0 -> " · ∞"
      cfg.repeatPerAyah > 1 -> " · ${engine.currentAyahRepeat}/${cfg.repeatPerAyah}"
      else -> ""
    }
    val subtitle = "Verset $ayah/${cfg.totalAyahs}$repeatTag · Tour #${engine.loopCount}"

    val metadata = MediaMetadata.Builder()
      .setTitle(cfg.surahName)
      .setArtist(subtitle)
      .setAlbumTitle(QuranReciters.resolve(cfg.reciterId).displayName)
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

  private fun advanceNowAndPlay() {
    val engine = loopEngine ?: return
    engine.advanceAfterAyah()
    playCurrentAyah(autoPlay = true)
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
          if (exoPlayer.duration > 0L) {
            currentAyahDurationMs = exoPlayer.duration
          }
          publishState()
        }
        Player.STATE_BUFFERING -> {
          publishState()
        }
        Player.STATE_ENDED -> {
          val engine = loopEngine ?: return
          when (val step = engine.onAyahCompleted(currentAyahDurationMs)) {
            is QuranLoopEngine.CompletionStep.PauseThenAdvance -> {
              isPausedForRepeat = true
              publishState()
              repeatPauseJob?.cancel()
              repeatPauseJob = serviceScope.launch {
                delay(step.delayMs)
                isPausedForRepeat = false
                advanceNowAndPlay()
              }
            }
            is QuranLoopEngine.CompletionStep.PlayAyah -> {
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
      lastError = "Erreur réseau ou audio (${error.errorCodeName})"
      if (consecutiveErrors <= 2 && loopEngine != null) {
        serviceScope.launch {
          delay(1200L)
          if (loopEngine != null) {
            playCurrentAyah(autoPlay = true)
          }
        }
      } else {
        exoPlayer.pause()
      }
      publishState()
    }
  }

  private fun buildCurrentState(): QuranPlaybackState {
    val engine = loopEngine
    if (engine == null) {
      return QuranPlaybackState(isActive = false, isPlaying = false)
    }
    val cfg = engine.config
    return QuranPlaybackState(
      isActive = true,
      isPlaying = exoPlayer.isPlaying || exoPlayer.playWhenReady && !isPausedForRepeat && exoPlayer.playbackState != Player.STATE_IDLE,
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
      pauseMode = cfg.pauseMode,
      source = currentSource,
      error = lastError,
      updatedAt = System.currentTimeMillis()
    )
  }

  private fun publishState() {
    val state = buildCurrentState()
    latestState = state
    if (state.isActive) {
      updateForegroundNotification()
    }
    val json = state.toJsonString()

    // 1. Notify React Native UI in-process
    val intent = Intent(ACTION_QURAN_STATE_CHANGED).apply {
      setPackage(packageName)
      putExtra(EXTRA_STATE_JSON, json)
    }
    sendBroadcast(intent)

    // 2. Sync live state to Galaxy Watch (MessageClient for instant update + DataClient for persistence)
    ioScope.launch {
      try {
        val nodes = Wearable.getNodeClient(applicationContext).connectedNodes.await()
        if (nodes.isNotEmpty()) {
          val bytes = json.toByteArray(Charsets.UTF_8)
          val msgClient = Wearable.getMessageClient(applicationContext)
          for (node in nodes) {
            msgClient.sendMessage(node.id, PATH_QURAN_STATE, bytes).await()
          }
        }
        val req = PutDataMapRequest.create(PATH_QURAN_STATE).apply {
          dataMap.putString("payload", json)
          dataMap.putLong("updatedAt", state.updatedAt)
        }.asPutDataRequest().setUrgent()
        Wearable.getDataClient(applicationContext).putDataItem(req).await()
      } catch (_: Exception) {
      }
    }
  }

  override fun onDestroy() {
    cancelRepeatPause()
    serviceScope.cancel()
    ioScope.cancel()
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
    latestState = QuranPlaybackState(isActive = false)
    super.onDestroy()
  }

  companion object {
    private const val CHANNEL_ID = "quran_playback_channel_v1"
    private const val NOTIFICATION_ID = 4101

    const val ACTION_PLAY = "expo.modules.wearsync.quran.PLAY"
    const val ACTION_TOGGLE = "expo.modules.wearsync.quran.TOGGLE"
    const val ACTION_PAUSE = "expo.modules.wearsync.quran.PAUSE"
    const val ACTION_RESUME = "expo.modules.wearsync.quran.RESUME"
    const val ACTION_NEXT = "expo.modules.wearsync.quran.NEXT"
    const val ACTION_PREV = "expo.modules.wearsync.quran.PREV"
    const val ACTION_JUMP_AYAH = "expo.modules.wearsync.quran.JUMP_AYAH"
    const val ACTION_UPDATE_HIFZ = "expo.modules.wearsync.quran.UPDATE_HIFZ"
    const val ACTION_STOP = "expo.modules.wearsync.quran.STOP"
    const val ACTION_SYNC_STATE = "expo.modules.wearsync.quran.SYNC_STATE"

    const val ACTION_QURAN_STATE_CHANGED = "expo.modules.wearsync.QURAN_STATE_CHANGED"
    const val EXTRA_STATE_JSON = "state_json"
    const val EXTRA_CONFIG_JSON = "config_json"
    const val EXTRA_AYAH = "ayah"
    const val EXTRA_FROM_AYAH = "from_ayah"
    const val EXTRA_TO_AYAH = "to_ayah"
    const val EXTRA_REPEAT_PER_AYAH = "repeat_per_ayah"
    const val EXTRA_PAUSE_MODE = "pause_mode"

    const val PATH_QURAN_STATE = "/quran/state"
    const val PATH_QURAN_COMMAND = "/quran/command"
    const val PATH_QURAN_STOP_WATCH = "/quran/stop_watch"
    const val PATH_QURAN_DELETE_CACHE = "/quran/delete_cache"
    const val PATH_QURAN_WATCH_CATALOG = "/quran/watch_catalog"

    @Volatile
    var latestState: QuranPlaybackState = QuranPlaybackState(isActive = false)
      private set

    private fun safeStartForegroundService(context: Context, intent: Intent): Boolean {
      return try {
        ContextCompat.startForegroundService(context, intent)
        true
      } catch (_: Exception) {
        try {
          context.startService(intent)
          true
        } catch (_: Exception) {
          false
        }
      }
    }

    fun dispatchPlay(context: Context, configJson: String): Boolean {
      val intent = Intent(context, QuranPlaybackService::class.java).apply {
        action = ACTION_PLAY
        putExtra(EXTRA_CONFIG_JSON, configJson)
      }
      return safeStartForegroundService(context, intent)
    }

    fun dispatchSimpleAction(context: Context, actionName: String): Boolean {
      val intent = Intent(context, QuranPlaybackService::class.java).apply {
        action = actionName
      }
      if (actionName == ACTION_STOP || !latestState.isActive) {
        return try {
          context.startService(intent)
          true
        } catch (_: Exception) {
          false
        }
      }
      return safeStartForegroundService(context, intent)
    }

    fun dispatchJumpAyah(context: Context, ayah: Int): Boolean {
      val intent = Intent(context, QuranPlaybackService::class.java).apply {
        action = ACTION_JUMP_AYAH
        putExtra(EXTRA_AYAH, ayah)
      }
      return safeStartForegroundService(context, intent)
    }

    fun dispatchUpdateHifz(
      context: Context,
      fromAyah: Int,
      toAyah: Int,
      repeatPerAyah: Int,
      pauseMode: String
    ): Boolean {
      val intent = Intent(context, QuranPlaybackService::class.java).apply {
        action = ACTION_UPDATE_HIFZ
        putExtra(EXTRA_FROM_AYAH, fromAyah)
        putExtra(EXTRA_TO_AYAH, toAyah)
        putExtra(EXTRA_REPEAT_PER_AYAH, repeatPerAyah)
        putExtra(EXTRA_PAUSE_MODE, pauseMode)
      }
      return safeStartForegroundService(context, intent)
    }

    fun handleWatchCommandJson(context: Context, rawJson: String) {
      try {
        val obj = JSONObject(rawJson)
        when (obj.optString("action")) {
          "play" -> {
            if (!dispatchPlay(context, rawJson)) {
              publishRemoteErrorState(context, "Ouvrez l'app sur le téléphone pour lancer")
            }
          }
          "toggle" -> dispatchSimpleAction(context, ACTION_TOGGLE)
          "pause" -> dispatchSimpleAction(context, ACTION_PAUSE)
          "resume" -> dispatchSimpleAction(context, ACTION_RESUME)
          "next" -> dispatchSimpleAction(context, ACTION_NEXT)
          "prev" -> dispatchSimpleAction(context, ACTION_PREV)
          "stop" -> dispatchSimpleAction(context, ACTION_STOP)
          "update_hifz" -> dispatchUpdateHifz(
            context = context,
            fromAyah = obj.optInt("fromAyah", latestState.fromAyah),
            toAyah = obj.optInt("toAyah", latestState.toAyah),
            repeatPerAyah = obj.optInt("repeatPerAyah", latestState.repeatPerAyah),
            pauseMode = obj.optString("pauseMode", latestState.pauseMode.wireValue)
          )
          "request_state" -> {
            if (latestState.isActive) {
              dispatchSimpleAction(context, ACTION_SYNC_STATE)
            }
          }
          "volume_up" -> adjustMediaVolume(context, AudioManager.ADJUST_RAISE)
          "volume_down" -> adjustMediaVolume(context, AudioManager.ADJUST_LOWER)
          "cycle_volume" -> cycleMediaVolume(context)
        }
      } catch (_: Exception) {
      }
    }

    private fun adjustMediaVolume(context: Context, direction: Int) {
      try {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
      } catch (_: Exception) {
      }
    }

    private fun cycleMediaVolume(context: Context) {
      try {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val curPct = (cur * 100f) / max
        val nextPct = when {
          curPct < 24f -> 25
          curPct < 49f -> 50
          curPct < 74f -> 75
          curPct < 98f -> 100
          else -> 25
        }
        val targetVol = ((max * nextPct) / 100f).toInt().coerceIn(1, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, AudioManager.FLAG_SHOW_UI)
      } catch (_: Exception) {
      }
    }

    private fun publishRemoteErrorState(context: Context, message: String) {
      val errJson = QuranPlaybackState(isActive = false, isPlaying = false, error = message).toJsonString()
      CoroutineScope(Dispatchers.IO).launch {
        try {
          val nodes = Wearable.getNodeClient(context).connectedNodes.await()
          val bytes = errJson.toByteArray(Charsets.UTF_8)
          val msgClient = Wearable.getMessageClient(context)
          for (node in nodes) {
            msgClient.sendMessage(node.id, PATH_QURAN_STATE, bytes).await()
          }
        } catch (_: Exception) {
        }
      }
    }
  }
}
