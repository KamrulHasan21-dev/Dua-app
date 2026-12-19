package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.AdaptiveDuaApplication
import com.example.MainActivity
import com.example.R
import com.example.data.local.db.QuranAyahEntity
import com.example.data.local.db.QuranSurahEntity
import com.example.data.local.prefs.QuranRepeatMode
import com.example.data.local.prefs.VoiceSettings
import com.example.data.repository.QuranRepository
import com.example.widget.WidgetActionParams
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Media3 MediaSessionService handling:
 * 1) Dua audio: cached audioUrl -> Arabic TTS fallback -> optional Bengali meaning TTS
 * 2) Quran surah playlist: ALWAYS real reciter audio cached via 100 MB SimpleCache (NEVER TTS).
 *    If reciter audio fails, surfaces "অডিও পাওয়া যায়নি" for retry.
 * 3) Surah Sleep Timer: pure SleepTimerController with absolute endTimeMs persisted in DataStore,
 *    playback-state-tied coroutine (NO WakeLock, NO AlarmManager), 20s volume fade to 0,
 *    then pause, abandon audio focus, and stop foreground service.
 */
@OptIn(UnstableApi::class)
class DuaPlaybackService : MediaSessionService(), TextToSpeech.OnInitListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingTtsAction: (() -> Unit)? = null

    private var currentPlan: DuaAudioPlaybackPlan? = null
    private var currentStepIndex: Int = 0
    private var currentRepeatIndex: Int = 1
    private var currentVoiceSettings: VoiceSettings = VoiceSettings()
    private var isPlayingMeaning: Boolean = false
    private var isTtsSpeaking: Boolean = false
    private var isTtsPaused: Boolean = false
    private var isForegroundStarted: Boolean = false
    private var noisyReceiverRegistered: Boolean = false
    private var audioFocusRequest: AudioFocusRequest? = null

    // Quran playlist state
    private var isQuranMode: Boolean = false
    private var currentQuranSurah: QuranSurahEntity? = null
    private var currentQuranAyahs: List<QuranAyahEntity> = emptyList()
    private var currentQuranRepeatMode: QuranRepeatMode = QuranRepeatMode.NONE

    // Sleep timer state (no wake locks, no AlarmManager)
    private val sleepTimer = SleepTimerController()
    private var sleepTimerJob: Job? = null

    private val audioManager: AudioManager by lazy {
        getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pauseActivePlayback()
            }
        }
    }

    private val ttsFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> stopAndShutdown()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (isTtsSpeaking) pauseActivePlayback()
            }
        }
    }

    private val app: AdaptiveDuaApplication
        get() = application as AdaptiveDuaApplication

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()

        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(DuaAudioCache.buildDataSourceFactory(this)),
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        exoPlayer.addListener(playerListener)
        player = exoPlayer

        mediaSession = MediaSession.Builder(this, exoPlayer).build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .setNotificationId(NOTIFICATION_ID)
                .build(),
        )

        tts = TextToSpeech(this, this)
        registerNoisyReceiverIfNeeded()

        // Restore persisted sleep timer snapshot in case service/app was restarted
        serviceScope.launch {
            val saved = app.prefsRepository.getActiveSleepTimerSnapshot()
            val tick = sleepTimer.restore(saved)
            if (tick.shouldStop) {
                app.prefsRepository.clearActiveSleepTimer()
                sleepTimer.cancel()
            } else {
                publishSleepTimerState(tick)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_PLAY_DUA -> {
                val duaId = intent.getStringExtra(EXTRA_DUA_ID).orEmpty()
                if (duaId.isNotBlank()) {
                    promoteForegroundImmediately("দোয়া অডিও প্রস্তুত হচ্ছে...")
                    startDuaPlayback(duaId)
                }
            }
            ACTION_TOGGLE_DUA -> {
                val duaId = intent.getStringExtra(EXTRA_DUA_ID).orEmpty()
                val current = app.playbackManager.state.value
                if (!current.isQuranMode && current.activeDuaId == duaId &&
                    (current.status == PlaybackStatus.PLAYING || current.status == PlaybackStatus.BUFFERING)
                ) {
                    stopAndShutdown()
                } else if (duaId.isNotBlank()) {
                    promoteForegroundImmediately("দোয়া অডিও প্রস্তুত হচ্ছে...")
                    startDuaPlayback(duaId)
                }
            }
            ACTION_PLAY_QURAN_SURAH -> {
                val surahNum = intent.getIntExtra(EXTRA_SURAH_NUMBER, 1).coerceIn(1, 114)
                val ayahNum = intent.getIntExtra(EXTRA_AYAH_NUMBER, 1).coerceAtLeast(1)
                promoteForegroundImmediately("সূরা অডিও প্রস্তুত হচ্ছে...")
                startQuranSurahPlayback(surahNum, ayahNum)
            }
            ACTION_SKIP_QURAN_AYAH -> {
                val ayahNum = intent.getIntExtra(EXTRA_AYAH_NUMBER, 1).coerceAtLeast(1)
                skipToAyahInQueue(ayahNum)
            }
            ACTION_SET_QURAN_REPEAT -> {
                val mode = QuranRepeatMode.fromKey(intent.getStringExtra(EXTRA_REPEAT_MODE))
                currentQuranRepeatMode = mode
                applyExoRepeatMode()
                serviceScope.launch {
                    val cur = app.prefsRepository.getQuranReaderSettingsSnapshot()
                    app.prefsRepository.saveQuranReaderSettings(cur.copy(repeatMode = mode))
                }
            }
            ACTION_SET_SLEEP_TIMER -> {
                val key = intent.getStringExtra(EXTRA_SLEEP_TIMER_KEY)
                val surahNum = intent.getIntExtra(EXTRA_SURAH_NUMBER, currentQuranSurah?.number ?: 0)
                val option = SleepTimerOption.fromKey(key)
                applySleepTimerOption(option, surahNum)
            }
            ACTION_PAUSE -> pauseActivePlayback()
            ACTION_RESUME -> resumeActivePlayback()
            ACTION_STOP -> stopAndShutdown()
        }
        return START_NOT_STICKY
    }

    private fun applySleepTimerOption(option: SleepTimerOption, currentSurah: Int) {
        if (option == SleepTimerOption.Off) {
            sleepTimer.cancel()
            stopSleepTimerJob()
            player?.volume = 1.0f
            serviceScope.launch { app.prefsRepository.clearActiveSleepTimer() }
        } else {
            sleepTimer.start(option, currentSurah)
            if (player?.isPlaying != true && !isTtsSpeaking) {
                sleepTimer.onPlaybackPaused()
            }
            serviceScope.launch {
                app.prefsRepository.saveActiveSleepTimer(sleepTimer.toSnapshot())
                app.prefsRepository.saveSleepTimerLastChosenKey(option.key)
            }
            if (player?.isPlaying == true) {
                startSleepTimerJob()
            }
        }
        publishSleepTimerState(sleepTimer.evaluateTick())
    }

    private fun startSleepTimerJob() {
        stopSleepTimerJob()
        if (!sleepTimer.isActive) return
        sleepTimerJob = serviceScope.launch {
            while (sleepTimer.isActive && player?.isPlaying == true) {
                val tick = sleepTimer.evaluateTick()
                publishSleepTimerState(tick)
                if (tick.shouldStop) {
                    handleSleepTimerExpired()
                    return@launch
                }
                player?.volume = tick.volumeFactor
                delay(if (tick.isFading) 200L else 500L)
            }
        }
    }

    private fun stopSleepTimerJob() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
    }

    private fun publishSleepTimerState(tick: SleepTimerTickResult) {
        app.playbackManager.updateState {
            it.copy(
                sleepTimerOptionKey = tick.option.key,
                sleepTimerRemainingMs = tick.remainingMs,
                sleepTimerIsFading = tick.isFading,
                sleepTimerSurahsRemaining = tick.surahsRemaining,
            )
        }
    }

    private fun handleSleepTimerExpired() {
        stopSleepTimerJob()
        sleepTimer.cancel()
        player?.volume = 1.0f
        serviceScope.launch { app.prefsRepository.clearActiveSleepTimer() }
        stopAndShutdown(hint = "ঘুমের টাইমার শেষ হয়েছে — তেলাওয়াত থামানো হয়েছে")
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    serviceScope.launch {
                        val plan = currentPlan ?: return@launch
                        isTtsSpeaking = true
                        app.playbackManager.updateState {
                            it.copy(
                                isQuranMode = false,
                                activeDuaId = plan.duaId,
                                activeTitleBn = plan.titleBn,
                                status = PlaybackStatus.PLAYING,
                                activeSourceKind = if (isPlayingMeaning) AudioStepKind.BENGALI_MEANING_TTS else AudioStepKind.ARABIC_TTS,
                                currentRepeatIndex = currentRepeatIndex,
                                totalRepeats = currentVoiceSettings.repeatCount,
                            )
                        }
                        showPlaybackNotification(plan.titleBn, isPlaying = true, isTts = true)
                    }
                }

                override fun onDone(utteranceId: String?) {
                    serviceScope.launch {
                        isTtsSpeaking = false
                        if (!isTtsPaused) {
                            handleCurrentDuaStepCompleted()
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    serviceScope.launch {
                        isTtsSpeaking = false
                        handleTtsFailure()
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    serviceScope.launch {
                        isTtsSpeaking = false
                        handleTtsFailure()
                    }
                }
            })
            val pending = pendingTtsAction
            pendingTtsAction = null
            pending?.invoke()
        } else {
            pendingTtsAction = null
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (!isQuranMode) return
            val surah = currentQuranSurah ?: return
            val idx = player?.currentMediaItemIndex ?: return
            val ayah = currentQuranAyahs.getOrNull(idx) ?: return

            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && idx == 0 && sleepTimer.isActive &&
                (sleepTimer.activeOption is SleepTimerOption.EndOfSurah || sleepTimer.activeOption is SleepTimerOption.AfterNSurahs)
            ) {
                val action = sleepTimer.onSurahCompleted()
                if (action == SleepTimerAction.StopNow) {
                    handleSleepTimerExpired()
                    return
                }
                publishSleepTimerState(sleepTimer.evaluateTick())
            }

            app.playbackManager.updateState {
                it.copy(
                    isQuranMode = true,
                    quranSurahNumber = surah.number,
                    quranAyahNumber = ayah.ayahNumber,
                    quranAyahCount = currentQuranAyahs.size,
                    quranSurahNameBn = surah.bengaliName,
                    activeTitleBn = "${surah.bengaliName} • আয়াত ${QuranSurahEntity.toBengaliDigits(ayah.ayahNumber)}",
                    audioUnavailable = false,
                )
            }
            serviceScope.launch {
                app.quranRepository.saveLastRead(surah.number, ayah.ayahNumber, surah.bengaliName)
            }
            showPlaybackNotification(
                "${surah.bengaliName} • আয়াত ${QuranSurahEntity.toBengaliDigits(ayah.ayahNumber)}",
                isPlaying = player?.isPlaying == true,
                isTts = false,
            )
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (isQuranMode) {
                val surah = currentQuranSurah ?: return
                val idx = (player?.currentMediaItemIndex ?: 0).coerceIn(0, (currentQuranAyahs.size - 1).coerceAtLeast(0))
                val ayahNum = currentQuranAyahs.getOrNull(idx)?.ayahNumber ?: 1
                val title = "${surah.bengaliName} • আয়াত ${QuranSurahEntity.toBengaliDigits(ayahNum)}"
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        app.playbackManager.updateState {
                            it.copy(
                                isQuranMode = true,
                                quranSurahNumber = surah.number,
                                quranAyahNumber = ayahNum,
                                quranAyahCount = currentQuranAyahs.size,
                                quranSurahNameBn = surah.bengaliName,
                                activeTitleBn = title,
                                status = PlaybackStatus.BUFFERING,
                                audioUnavailable = false,
                            )
                        }
                        showPlaybackNotification(title, isPlaying = true, isTts = false)
                    }
                    Player.STATE_READY -> {
                        val isPlayingNow = player?.playWhenReady == true
                        app.playbackManager.updateState {
                            it.copy(
                                isQuranMode = true,
                                quranSurahNumber = surah.number,
                                quranAyahNumber = ayahNum,
                                quranAyahCount = currentQuranAyahs.size,
                                quranSurahNameBn = surah.bengaliName,
                                activeTitleBn = title,
                                status = if (isPlayingNow) PlaybackStatus.PLAYING else PlaybackStatus.PAUSED,
                                audioUnavailable = false,
                            )
                        }
                        showPlaybackNotification(title, isPlaying = isPlayingNow, isTts = false)
                    }
                    Player.STATE_ENDED -> {
                        handleQuranSurahEnded(surah)
                    }
                    Player.STATE_IDLE -> Unit
                }
                return
            }

            val plan = currentPlan ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    app.playbackManager.updateState {
                        it.copy(
                            isQuranMode = false,
                            activeDuaId = plan.duaId,
                            activeTitleBn = plan.titleBn,
                            status = PlaybackStatus.BUFFERING,
                            activeSourceKind = AudioStepKind.REMOTE_URL,
                            currentRepeatIndex = currentRepeatIndex,
                            totalRepeats = currentVoiceSettings.repeatCount,
                        )
                    }
                    showPlaybackNotification(plan.titleBn, isPlaying = true, isTts = false)
                }
                Player.STATE_READY -> {
                    val isPlayingNow = player?.playWhenReady == true
                    app.playbackManager.updateState {
                        it.copy(
                            isQuranMode = false,
                            activeDuaId = plan.duaId,
                            activeTitleBn = plan.titleBn,
                            status = if (isPlayingNow) PlaybackStatus.PLAYING else PlaybackStatus.PAUSED,
                            activeSourceKind = AudioStepKind.REMOTE_URL,
                            currentRepeatIndex = currentRepeatIndex,
                            totalRepeats = currentVoiceSettings.repeatCount,
                        )
                    }
                    showPlaybackNotification(plan.titleBn, isPlaying = isPlayingNow, isTts = false)
                    refreshWidgetsAsync()
                }
                Player.STATE_ENDED -> {
                    handleCurrentDuaStepCompleted()
                }
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                sleepTimer.onPlaybackResumed()
                if (sleepTimer.isActive) {
                    serviceScope.launch { app.prefsRepository.saveActiveSleepTimer(sleepTimer.toSnapshot()) }
                    startSleepTimerJob()
                }
            } else {
                stopSleepTimerJob()
                if (sleepTimer.isActive) {
                    sleepTimer.onPlaybackPaused()
                    serviceScope.launch { app.prefsRepository.saveActiveSleepTimer(sleepTimer.toSnapshot()) }
                    publishSleepTimerState(sleepTimer.evaluateTick())
                }
            }

            if (isQuranMode) {
                val surah = currentQuranSurah ?: return
                val idx = (player?.currentMediaItemIndex ?: 0).coerceIn(0, (currentQuranAyahs.size - 1).coerceAtLeast(0))
                val ayahNum = currentQuranAyahs.getOrNull(idx)?.ayahNumber ?: 1
                val title = "${surah.bengaliName} • আয়াত ${QuranSurahEntity.toBengaliDigits(ayahNum)}"
                if (isPlaying) {
                    app.playbackManager.updateState {
                        it.copy(status = PlaybackStatus.PLAYING, audioUnavailable = false)
                    }
                    showPlaybackNotification(title, isPlaying = true, isTts = false)
                } else if (player?.playbackState == Player.STATE_READY) {
                    app.playbackManager.updateState {
                        it.copy(status = PlaybackStatus.PAUSED)
                    }
                    showPlaybackNotification(title, isPlaying = false, isTts = false)
                }
                return
            }

            val plan = currentPlan ?: return
            if (isTtsSpeaking || isTtsPaused) return
            if (isPlaying) {
                app.playbackManager.updateState {
                    it.copy(
                        isQuranMode = false,
                        activeDuaId = plan.duaId,
                        activeTitleBn = plan.titleBn,
                        status = PlaybackStatus.PLAYING,
                    )
                }
                showPlaybackNotification(plan.titleBn, isPlaying = true, isTts = false)
                refreshWidgetsAsync()
            } else if (player?.playbackState == Player.STATE_READY) {
                app.playbackManager.updateState {
                    it.copy(status = PlaybackStatus.PAUSED)
                }
                showPlaybackNotification(plan.titleBn, isPlaying = false, isTts = false)
                refreshWidgetsAsync()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (isQuranMode) {
                // CRITICAL: Quran audio MUST ALWAYS be a real reciter. NEVER fall back to TextToSpeech!
                val surah = currentQuranSurah
                val idx = player?.currentMediaItemIndex ?: 0
                val ayahNum = currentQuranAyahs.getOrNull(idx)?.ayahNumber ?: 1
                stopSleepTimerJob()
                player?.stop()
                app.playbackManager.updateState {
                    it.copy(
                        isQuranMode = true,
                        quranSurahNumber = surah?.number ?: it.quranSurahNumber,
                        quranAyahNumber = ayahNum,
                        quranSurahNameBn = surah?.bengaliName ?: it.quranSurahNameBn,
                        status = PlaybackStatus.ERROR,
                        audioUnavailable = true,
                        statusHint = "অডিও পাওয়া যায়নি",
                    )
                }
                if (isForegroundStarted) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    isForegroundStarted = false
                }
                return
            }

            val plan = currentPlan ?: run {
                stopAndShutdown()
                return
            }
            val next = DuaAudioResolver.nextFallbackAfter(plan, currentStepIndex)
            if (next != null) {
                currentStepIndex = next.first
                executeStep(next.second, plan)
            } else {
                stopAndShutdown(hint = "অডিও চালানো যায়নি (ইন্টারনেট বা TTS ভয়েস যাচাই করুন)")
            }
        }
    }

    private fun startQuranSurahPlayback(surahNumber: Int, startAyahNumber: Int) {
        serviceScope.launch {
            stopActiveMediaOnly()
            currentPlan = null
            isQuranMode = true

            val voiceSettings = app.prefsRepository.getVoiceSettingsSnapshot()
            val readerSettings = app.prefsRepository.getQuranReaderSettingsSnapshot()
            currentVoiceSettings = voiceSettings
            currentQuranRepeatMode = readerSettings.repeatMode

            // Restore persisted sleep timer default if none active
            val savedTimer = app.prefsRepository.getActiveSleepTimerSnapshot()
            val restored = sleepTimer.restore(savedTimer)
            if (restored.shouldStop) {
                app.prefsRepository.clearActiveSleepTimer()
                sleepTimer.cancel()
            } else if (!sleepTimer.isActive) {
                val defaultKey = app.prefsRepository.getSleepTimerDefaultKeySnapshot()
                val defaultOption = SleepTimerOption.fromKey(defaultKey)
                if (defaultOption != SleepTimerOption.Off) {
                    sleepTimer.start(defaultOption, surahNumber)
                    app.prefsRepository.saveActiveSleepTimer(sleepTimer.toSnapshot())
                }
            }

            val surah = app.quranRepository.getSurahByNumber(surahNumber)
            val ayahs = runCatching { app.quranRepository.ensureSurahLoaded(surahNumber) }.getOrNull().orEmpty()
            if (surah == null || ayahs.isEmpty()) {
                app.playbackManager.updateState {
                    it.copy(
                        isQuranMode = true,
                        quranSurahNumber = surahNumber,
                        quranAyahNumber = startAyahNumber,
                        status = PlaybackStatus.ERROR,
                        audioUnavailable = true,
                        statusHint = "অডিও পাওয়া যায়নি",
                    )
                }
                if (isForegroundStarted) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    isForegroundStarted = false
                }
                return@launch
            }

            currentQuranSurah = surah
            currentQuranAyahs = ayahs

            val mediaItems = ayahs.mapNotNull { ayah ->
                val url = QuranRepository.resolveAudioUrl(ayah, voiceSettings.reciterId)
                if (url.isBlank()) return@mapNotNull null
                val metadata = MediaMetadata.Builder()
                    .setTitle("${surah.bengaliName} • আয়াত ${QuranSurahEntity.toBengaliDigits(ayah.ayahNumber)}")
                    .setArtist(com.example.data.local.prefs.ReciterOption.byId(voiceSettings.reciterId).labelBn)
                    .setAlbumTitle(surah.bengaliName)
                    .build()
                MediaItem.Builder()
                    .setUri(url)
                    .setMediaId("quran:${surah.number}:${ayah.ayahNumber}")
                    .setMediaMetadata(metadata)
                    .build()
            }

            if (mediaItems.isEmpty()) {
                app.playbackManager.updateState {
                    it.copy(
                        isQuranMode = true,
                        quranSurahNumber = surah.number,
                        quranAyahNumber = startAyahNumber,
                        quranSurahNameBn = surah.bengaliName,
                        status = PlaybackStatus.ERROR,
                        audioUnavailable = true,
                        statusHint = "অডিও পাওয়া যায়নি",
                    )
                }
                if (isForegroundStarted) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    isForegroundStarted = false
                }
                return@launch
            }

            val startIndex = ayahs.indexOfFirst { it.ayahNumber >= startAyahNumber }.coerceIn(0, mediaItems.lastIndex)
            val startAyah = ayahs.getOrNull(startIndex)?.ayahNumber ?: 1
            val exo = player ?: return@launch
            exo.volume = 1.0f
            exo.playbackParameters = PlaybackParameters(voiceSettings.playbackSpeed)
            applyExoRepeatMode()
            exo.setMediaItems(mediaItems, startIndex, 0L)
            exo.prepare()
            exo.playWhenReady = true

            val tick = sleepTimer.evaluateTick()
            app.playbackManager.updateState {
                DuaPlaybackState(
                    isQuranMode = true,
                    quranSurahNumber = surah.number,
                    quranAyahNumber = startAyah,
                    quranAyahCount = ayahs.size,
                    quranSurahNameBn = surah.bengaliName,
                    activeTitleBn = "${surah.bengaliName} • আয়াত ${QuranSurahEntity.toBengaliDigits(startAyah)}",
                    status = PlaybackStatus.BUFFERING,
                    activeSourceKind = AudioStepKind.REMOTE_URL,
                    quranRepeatMode = currentQuranRepeatMode,
                    audioUnavailable = false,
                    sleepTimerOptionKey = tick.option.key,
                    sleepTimerRemainingMs = tick.remainingMs,
                    sleepTimerIsFading = tick.isFading,
                    sleepTimerSurahsRemaining = tick.surahsRemaining,
                )
            }
            app.quranRepository.saveLastRead(surah.number, startAyah, surah.bengaliName)
            showPlaybackNotification(
                "${surah.bengaliName} • আয়াত ${QuranSurahEntity.toBengaliDigits(startAyah)}",
                isPlaying = true,
                isTts = false,
            )
            refreshWidgetsAsync()
        }
    }

    private fun skipToAyahInQueue(ayahNumber: Int) {
        val exo = player ?: return
        val idx = currentQuranAyahs.indexOfFirst { it.ayahNumber == ayahNumber }
        if (idx >= 0 && idx < exo.mediaItemCount) {
            exo.seekTo(idx, 0L)
            exo.playWhenReady = true
        }
    }

    private fun applyExoRepeatMode() {
        player?.repeatMode = when (currentQuranRepeatMode) {
            QuranRepeatMode.NONE -> Player.REPEAT_MODE_OFF
            QuranRepeatMode.AYAH -> Player.REPEAT_MODE_ONE
            QuranRepeatMode.SURAH -> Player.REPEAT_MODE_ALL
        }
    }

    private fun handleQuranSurahEnded(surah: QuranSurahEntity) {
        val action = sleepTimer.onSurahCompleted()
        if (action == SleepTimerAction.StopNow) {
            handleSleepTimerExpired()
            return
        }
        publishSleepTimerState(sleepTimer.evaluateTick())
        if (sleepTimer.isActive && sleepTimer.activeOption is SleepTimerOption.AfterNSurahs && surah.number < 114) {
            startQuranSurahPlayback(surah.number + 1, 1)
            return
        }
        stopAndShutdown()
    }

    private fun startDuaPlayback(duaId: String) {
        serviceScope.launch {
            stopActiveMediaOnly()
            isQuranMode = false
            currentQuranSurah = null
            currentQuranAyahs = emptyList()

            val dua = app.duaRepository.getAnyDuaById(duaId)
            if (dua == null) {
                stopAndShutdown(hint = "দোয়াটি খুঁজে পাওয়া যায়নি")
                return@launch
            }
            val voiceSettings = app.prefsRepository.getVoiceSettingsSnapshot()
            currentVoiceSettings = voiceSettings
            val bnAvailable = isBengaliTtsAvailable()
            val plan = DuaAudioResolver.resolvePlaybackPlan(
                dua = dua,
                reciterId = voiceSettings.reciterId,
                readBengaliMeaning = voiceSettings.readBengaliMeaning,
                bengaliTtsAvailable = bnAvailable,
            )
            currentPlan = plan
            currentStepIndex = 0
            currentRepeatIndex = 1
            isPlayingMeaning = false
            isTtsPaused = false

            if (plan.sourceSteps.isEmpty() && plan.meaningStep == null) {
                stopAndShutdown(
                    hint = if (plan.missingBengaliTtsHint) {
                        "বাংলা অর্থ শুনতে ডিভাইস সেটিংস থেকে বাংলা (bn-BD) TTS ভয়েস ইনস্টল করুন"
                    } else {
                        "এই দোয়ার জন্য কোনো অডিও বা আরবি টেক্সট পাওয়া যায়নি"
                    },
                    isBnHint = plan.missingBengaliTtsHint,
                )
                return@launch
            }

            player?.volume = 1.0f
            player?.repeatMode = Player.REPEAT_MODE_OFF

            app.playbackManager.updateState {
                DuaPlaybackState(
                    isQuranMode = false,
                    activeDuaId = plan.duaId,
                    activeTitleBn = plan.titleBn,
                    status = PlaybackStatus.BUFFERING,
                    activeSourceKind = plan.sourceSteps.firstOrNull()?.kind ?: plan.meaningStep?.kind,
                    currentRepeatIndex = 1,
                    totalRepeats = voiceSettings.repeatCount,
                    statusHint = if (plan.missingBengaliTtsHint) {
                        "বাংলা অর্থ শুনতে বাংলা (bn-BD) TTS ভয়েস ইনস্টল করুন"
                    } else {
                        null
                    },
                    isBengaliTtsHint = plan.missingBengaliTtsHint,
                )
            }
            refreshWidgetsAsync()

            val firstStep = plan.sourceSteps.firstOrNull()
            if (firstStep != null) {
                executeStep(firstStep, plan)
            } else if (plan.meaningStep != null) {
                isPlayingMeaning = true
                speakWithTts(plan.meaningStep, plan)
            }
        }
    }

    private fun executeStep(step: AudioStep, plan: DuaAudioPlaybackPlan) {
        when (step.kind) {
            AudioStepKind.REMOTE_URL -> {
                val url = step.url ?: run {
                    handleFallbackOrStop(plan)
                    return
                }
                isPlayingMeaning = false
                isTtsPaused = false
                tts?.stop()
                isTtsSpeaking = false

                val exo = player ?: return
                val metadata = MediaMetadata.Builder()
                    .setTitle(plan.titleBn)
                    .setArtist("Adaptive Dua")
                    .build()
                val mediaItem = MediaItem.Builder()
                    .setUri(url)
                    .setMediaId(plan.duaId)
                    .setMediaMetadata(metadata)
                    .build()
                exo.volume = 1.0f
                exo.repeatMode = Player.REPEAT_MODE_OFF
                exo.playbackParameters = PlaybackParameters(currentVoiceSettings.playbackSpeed)
                exo.setMediaItem(mediaItem)
                exo.prepare()
                exo.playWhenReady = true
                showPlaybackNotification(plan.titleBn, isPlaying = true, isTts = false)
            }
            AudioStepKind.ARABIC_TTS -> {
                isPlayingMeaning = false
                speakWithTts(step, plan)
            }
            AudioStepKind.BENGALI_MEANING_TTS -> {
                isPlayingMeaning = true
                speakWithTts(step, plan)
            }
        }
    }

    private fun handleCurrentDuaStepCompleted() {
        val plan = currentPlan ?: run {
            stopAndShutdown()
            return
        }

        if (!isPlayingMeaning && currentRepeatIndex < currentVoiceSettings.repeatCount) {
            currentRepeatIndex++
            val currentStep = plan.sourceSteps.getOrNull(currentStepIndex)
            if (currentStep != null) {
                executeStep(currentStep, plan)
                return
            }
        }

        if (!isPlayingMeaning && plan.meaningStep != null) {
            isPlayingMeaning = true
            speakWithTts(plan.meaningStep, plan)
            return
        }

        stopAndShutdown(
            hint = if (plan.missingBengaliTtsHint) {
                "বাংলা অর্থ শুনতে বাংলা (bn-BD) TTS ভয়েস ইনস্টল করুন"
            } else {
                null
            },
            isBnHint = plan.missingBengaliTtsHint,
        )
    }

    private fun handleFallbackOrStop(plan: DuaAudioPlaybackPlan) {
        val next = DuaAudioResolver.nextFallbackAfter(plan, currentStepIndex)
        if (next != null) {
            currentStepIndex = next.first
            executeStep(next.second, plan)
        } else if (!isPlayingMeaning && plan.meaningStep != null) {
            isPlayingMeaning = true
            speakWithTts(plan.meaningStep, plan)
        } else {
            stopAndShutdown(hint = "অডিও চালানো যায়নি")
        }
    }

    private fun handleTtsFailure() {
        if (isPlayingMeaning) {
            stopAndShutdown(
                hint = "বাংলা TTS ভয়েস চালু করা যায়নি — সেটিংস থেকে bn-BD ভয়েস যাচাই করুন",
                isBnHint = true,
            )
        } else {
            stopAndShutdown(hint = "আরবি TTS ভয়েস পাওয়া যায়নি")
        }
    }

    private fun speakWithTts(step: AudioStep, plan: DuaAudioPlaybackPlan) {
        val text = step.text?.takeIf { it.isNotBlank() } ?: run {
            handleCurrentDuaStepCompleted()
            return
        }
        player?.stop()
        if (!requestAudioFocusForTts()) {
            stopAndShutdown()
            return
        }

        val action: () -> Unit = {
            val engine = tts
            if (engine == null || !ttsReady) {
                handleTtsFailure()
            } else {
                val locale = Locale.forLanguageTag(step.languageTag)
                val avail = engine.isLanguageAvailable(locale)
                if (avail < TextToSpeech.LANG_AVAILABLE) {
                    if (step.kind == AudioStepKind.BENGALI_MEANING_TTS) {
                        stopAndShutdown(
                            hint = "বাংলা অর্থ শুনতে ফোনের TTS সেটিংস থেকে bn-BD ভয়েস ইনস্টল করুন",
                            isBnHint = true,
                        )
                    } else {
                        stopAndShutdown(hint = "ফোনে আরবি TTS ভয়েস ইনস্টল করা নেই")
                    }
                } else {
                    engine.language = locale
                    engine.setSpeechRate(currentVoiceSettings.playbackSpeed)
                    val params = Bundle().apply {
                        putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
                    }
                    val utteranceId = "${plan.duaId}_${step.kind.name}_${System.currentTimeMillis()}"
                    showPlaybackNotification(plan.titleBn, isPlaying = true, isTts = true)
                    val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
                    if (result != TextToSpeech.SUCCESS) {
                        handleTtsFailure()
                    }
                    refreshWidgetsAsync()
                }
            }
        }

        if (ttsReady) {
            action()
        } else {
            pendingTtsAction = action
        }
    }

    private fun pauseActivePlayback() {
        stopSleepTimerJob()
        if (sleepTimer.isActive) {
            sleepTimer.onPlaybackPaused()
            serviceScope.launch { app.prefsRepository.saveActiveSleepTimer(sleepTimer.toSnapshot()) }
            publishSleepTimerState(sleepTimer.evaluateTick())
        }
        if (isTtsSpeaking) {
            tts?.stop()
            isTtsSpeaking = false
            isTtsPaused = true
        } else {
            player?.pause()
        }
        val title = if (isQuranMode) {
            app.playbackManager.state.value.activeTitleBn
        } else {
            currentPlan?.titleBn.orEmpty()
        }
        app.playbackManager.updateState {
            it.copy(status = PlaybackStatus.PAUSED)
        }
        showPlaybackNotification(title, isPlaying = false, isTts = isTtsPaused)
        refreshWidgetsAsync()
    }

    private fun resumeActivePlayback() {
        if (isQuranMode && currentQuranAyahs.isNotEmpty()) {
            player?.play()
            sleepTimer.onPlaybackResumed()
            if (sleepTimer.isActive) {
                serviceScope.launch { app.prefsRepository.saveActiveSleepTimer(sleepTimer.toSnapshot()) }
                startSleepTimerJob()
            }
            app.playbackManager.updateState { it.copy(status = PlaybackStatus.PLAYING, audioUnavailable = false) }
            showPlaybackNotification(app.playbackManager.state.value.activeTitleBn, isPlaying = true, isTts = false)
            return
        }
        val plan = currentPlan ?: return
        if (isTtsPaused) {
            isTtsPaused = false
            val step = if (isPlayingMeaning) plan.meaningStep else plan.sourceSteps.getOrNull(currentStepIndex)
            if (step != null) {
                executeStep(step, plan)
            } else {
                stopAndShutdown()
            }
        } else {
            player?.play()
            app.playbackManager.updateState { it.copy(status = PlaybackStatus.PLAYING) }
            showPlaybackNotification(plan.titleBn, isPlaying = true, isTts = false)
            refreshWidgetsAsync()
        }
    }

    private fun stopActiveMediaOnly() {
        stopSleepTimerJob()
        pendingTtsAction = null
        player?.volume = 1.0f
        player?.stop()
        tts?.stop()
        isTtsSpeaking = false
        isTtsPaused = false
        isPlayingMeaning = false
        abandonAudioFocusForTts()
    }

    private fun stopAndShutdown(hint: String? = null, isBnHint: Boolean = false) {
        stopActiveMediaOnly()
        currentPlan = null
        isQuranMode = false
        currentQuranSurah = null
        currentQuranAyahs = emptyList()
        app.playbackManager.updateState {
            DuaPlaybackState(
                status = if (hint != null && !isBnHint && !hint.contains("টাইমার")) PlaybackStatus.ERROR else PlaybackStatus.IDLE,
                statusHint = hint,
                isBengaliTtsHint = isBnHint,
            )
        }
        refreshWidgetsAsync()
        if (isForegroundStarted) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForegroundStarted = false
        }
        stopSelf()
    }

    private fun isBengaliTtsAvailable(): Boolean {
        val engine = tts ?: return false
        if (!ttsReady) return true
        val avail = runCatching {
            engine.isLanguageAvailable(Locale.forLanguageTag("bn-BD"))
        }.getOrDefault(TextToSpeech.LANG_MISSING_DATA)
        return avail >= TextToSpeech.LANG_AVAILABLE
    }

    private fun requestAudioFocusForTts(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    PlatformAudioAttributes.Builder()
                        .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                        .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setOnAudioFocusChangeListener(ttsFocusListener)
                .build()
                .also { audioFocusRequest = it }
            audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                ttsFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocusForTts() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(ttsFocusListener)
        }
    }

    private fun promoteForegroundImmediately(title: String) {
        val notification = buildNotification(title = title, isPlaying = true, isTts = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isForegroundStarted = true
    }

    private fun showPlaybackNotification(title: String, isPlaying: Boolean, isTts: Boolean) {
        val notification = buildNotification(title = title, isPlaying = isPlaying, isTts = isTts)
        if (!isForegroundStarted) {
            promoteForegroundImmediately(title)
        } else {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(title: String, isPlaying: Boolean, isTts: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!isQuranMode) {
                currentPlan?.duaId?.let { putExtra(WidgetActionParams.KEY_OPEN_DUA_ID.name, it) }
            }
        }
        val contentPending = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIntent = Intent(this, DuaPlaybackService::class.java).apply {
            action = if (isPlaying) ACTION_PAUSE else ACTION_RESUME
        }
        val togglePending = PendingIntent.getService(
            this,
            101,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, DuaPlaybackService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val subtitle = when {
            isQuranMode && isPlaying -> "কুরআন তেলাওয়াত চলছে"
            isQuranMode -> "কুরআন তেলাওয়াত বিরতিতে"
            isTts && isPlayingMeaning -> "বাংলা অর্থ পাঠ চলছে"
            isTts -> "আরবি TTS পাঠ চলছে"
            isPlaying -> "তেলাওয়াত চলছে"
            else -> "বিরতি দেওয়া হয়েছে"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_play)
            .setContentTitle(title.ifBlank { "Adaptive Dua" })
            .setContentText(subtitle)
            .setContentIntent(contentPending)
            .setOngoing(isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else R.drawable.ic_widget_play,
                if (isPlaying) "বিরতি" else "চালান",
                togglePending,
            )
            .addAction(
                R.drawable.ic_widget_stop,
                "বন্ধ",
                stopPending,
            )
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "দোয়া ও কুরআন অডিও",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "দোয়া ও সূরার তেলাওয়াত নিয়ন্ত্রণ"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun registerNoisyReceiverIfNeeded() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(noisyReceiver, filter)
        }
        noisyReceiverRegistered = true
    }

    private fun refreshWidgetsAsync() {
        serviceScope.launch(Dispatchers.IO) {
            runCatching { WidgetUpdater.updateAllWidgets(applicationContext) }
        }
    }

    override fun onDestroy() {
        stopSleepTimerJob()
        if (noisyReceiverRegistered) {
            runCatching { unregisterReceiver(noisyReceiver) }
            noisyReceiverRegistered = false
        }
        abandonAudioFocusForTts()
        pendingTtsAction = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        mediaSession?.release()
        mediaSession = null
        player?.removeListener(playerListener)
        player?.release()
        player = null
        app.playbackManager.updateState { DuaPlaybackState() }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY_DUA = "com.example.audio.action.PLAY_DUA"
        const val ACTION_TOGGLE_DUA = "com.example.audio.action.TOGGLE_DUA"
        const val ACTION_PLAY_QURAN_SURAH = "com.example.audio.action.PLAY_QURAN_SURAH"
        const val ACTION_SKIP_QURAN_AYAH = "com.example.audio.action.SKIP_QURAN_AYAH"
        const val ACTION_SET_QURAN_REPEAT = "com.example.audio.action.SET_QURAN_REPEAT"
        const val ACTION_SET_SLEEP_TIMER = "com.example.audio.action.SET_SLEEP_TIMER"
        const val ACTION_PAUSE = "com.example.audio.action.PAUSE"
        const val ACTION_RESUME = "com.example.audio.action.RESUME"
        const val ACTION_STOP = "com.example.audio.action.STOP"

        const val EXTRA_DUA_ID = "extra_dua_id"
        const val EXTRA_FROM_WIDGET = "extra_from_widget"
        const val EXTRA_SURAH_NUMBER = "extra_surah_number"
        const val EXTRA_AYAH_NUMBER = "extra_ayah_number"
        const val EXTRA_REPEAT_MODE = "extra_repeat_mode"
        const val EXTRA_SLEEP_TIMER_KEY = "extra_sleep_timer_key"

        const val CHANNEL_ID = "dua_playback_channel"
        const val NOTIFICATION_ID = 4107
    }
}
