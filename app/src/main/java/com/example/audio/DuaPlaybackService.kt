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
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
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
import com.example.data.local.db.DuaAudioType
import com.example.data.local.db.QuranAyahEntity
import com.example.data.local.db.QuranSurahEntity
import com.example.data.local.prefs.QuranRepeatMode
import com.example.data.local.prefs.VoiceSettings
import com.example.data.repository.QuranRepository
import com.example.widget.WidgetActionParams
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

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

    // Quran ayah-by-ayah state machine
    private var isQuranMode: Boolean = false
    private var isMp3QuranFullSurahMode: Boolean = false
    private var currentQuranSurah: QuranSurahEntity? = null
    private var currentQuranAyahs: List<QuranAyahEntity> = emptyList()
    private var currentQuranRepeatMode: QuranRepeatMode = QuranRepeatMode.NONE
    private val ayahController = AyahPlaybackController()
    private var currentArabicFallbackUrls: List<String> = emptyList()
    private var currentArabicFallbackIndex: Int = 0
    private var currentArabicMediaTitle: String = ""
    private var currentArabicReciterLabel: String = ""
    private var currentArabicMediaId: String = ""
    private var currentSurahBnAudioUrls: Map<Int, String> = emptyMap()
    private var currentSurahBnAttribution: String = ""
    private var currentAyahBnVoiceKind: BengaliVoiceKind = BengaliVoiceKind.NONE
    private var currentAyahBnLabelBn: String = ""
    private var currentAyahBnAudioType: DuaAudioType = DuaAudioType.NONE
    private var currentSurahMissingBnTtsHint: Boolean = false
    private var noBnVoiceBannerShownInSession: Boolean = false
    private var isVoiceTestMode: Boolean = false
    private var activeQuranStepJob: Job? = null
    private var prefetchJob: Job? = null
    private var progressTickerJob: Job? = null
    private var isGapPaused: Boolean = false
    private var remainingGapMs: Long = 0L
    private var gapStartedAtMs: Long = 0L
    private val pendingSynthDeferreds = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    private val deviceTtsAdapter: DeviceTtsEngineAdapter by lazy {
        object : DeviceTtsEngineAdapter {
            override val isReady: Boolean get() = ttsReady && tts != null
            override val engineName: String get() = tts?.defaultEngine.orEmpty()

            override fun setLanguageCode(languageTag: String): Int {
                val engine = tts ?: return TextToSpeech.LANG_NOT_SUPPORTED
                return runCatching {
                    engine.setLanguage(Locale.forLanguageTag(languageTag))
                }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            }

            override suspend fun synthesizeToFile(
                text: String,
                languageTag: String,
                speed: Float,
                outFile: File,
            ): Boolean = withContext(Dispatchers.IO) {
                val engine = tts ?: return@withContext false
                if (!ttsReady) return@withContext false
                val utteranceId = "${SYNTH_PREFIX}${outFile.name}_${System.nanoTime()}"
                val deferred = CompletableDeferred<Boolean>()
                pendingSynthDeferreds[utteranceId] = deferred
                try {
                    val started = withContext(Dispatchers.Main.immediate) {
                        val langCode = runCatching {
                            engine.setLanguage(Locale.forLanguageTag(languageTag))
                        }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                        if (langCode < TextToSpeech.LANG_AVAILABLE) {
                            Log.w(TAG, "Device TTS setLanguage($languageTag) rejected code=$langCode")
                            return@withContext false
                        }
                        engine.setSpeechRate(VoiceSettings.sanitizeBengaliSpeed(speed))
                        val params = Bundle()
                        engine.synthesizeToFile(text, params, outFile, utteranceId) == TextToSpeech.SUCCESS
                    }
                    if (!started) return@withContext false
                    val ok = withTimeoutOrNull(12_000L) { deferred.await() } ?: false
                    ok && outFile.exists() && outFile.length() > 0L
                } finally {
                    pendingSynthDeferreds.remove(utteranceId)
                }
            }
        }
    }

    private val deviceTtsProvider: DeviceTtsBengaliVoiceProvider by lazy {
        DeviceTtsBengaliVoiceProvider(
            cacheDirProvider = { cacheDir },
            adapterProvider = { deviceTtsAdapter },
            singleFlight = app.bengaliVoiceSingleFlight,
        )
    }

    private val realApiVoiceProvider: RealApiBengaliVoiceProvider by lazy {
        RealApiBengaliVoiceProvider(
            lookupUrl = { surah, ayah ->
                if (surah == 0) {
                    null
                } else {
                    if (currentQuranSurah?.number == surah) {
                        currentSurahBnAudioUrls[ayah]
                    } else {
                        app.quranBengaliAudioSource.getBengaliAudioUrlsForSurah(surah)[ayah]
                    }
                }
            },
            verifyHead = { url ->
                app.quranBengaliAudioSource.verifyAudioUrlReachable(url)
            },
        )
    }

    private val bengaliVoiceChain: BengaliVoiceChain by lazy {
        BengaliVoiceChain(
            providers = listOf(
                app.hostedBengaliAudioProvider,
                realApiVoiceProvider,
                app.azureCloudBengaliVoiceProvider,
                deviceTtsProvider,
            ),
            aiVoiceEnabledProvider = {
                app.prefsRepository.getVoiceSettingsSnapshot().quranAiVoiceEnabled
            },
        )
    }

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
            ACTION_PREV_ITEM -> {
                if (isQuranMode && currentQuranAyahs.isNotEmpty()) {
                    executeAyahCommand(ayahController.prevAyah())
                }
            }
            ACTION_NEXT_ITEM -> {
                if (isQuranMode && currentQuranAyahs.isNotEmpty()) {
                    executeAyahCommand(ayahController.nextAyah())
                }
            }
            ACTION_RELOAD_SETTINGS -> {
                val reciterChanged = intent.getBooleanExtra(EXTRA_RECITER_CHANGED, false)
                reloadLiveSettings(reciterChanged = reciterChanged)
            }
            ACTION_SET_QURAN_REPEAT -> {
                val mode = QuranRepeatMode.fromKey(intent.getStringExtra(EXTRA_REPEAT_MODE))
                currentQuranRepeatMode = mode
                ayahController.repeatMode = mode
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
            ACTION_TEST_BENGALI_VOICE -> {
                promoteForegroundImmediately("বাংলা ভয়েস পরীক্ষা চলছে…")
                runBengaliVoiceDiagnosticTest()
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
                    if (utteranceId != null && utteranceId.startsWith(SYNTH_PREFIX)) return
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
                                activeAudioType = DuaAudioType.AI_TTS,
                                currentRepeatIndex = currentRepeatIndex,
                                totalRepeats = currentVoiceSettings.repeatCount,
                            )
                        }
                        showPlaybackNotification(plan.titleBn, isPlaying = true, isTts = true)
                    }
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId != null && utteranceId.startsWith(SYNTH_PREFIX)) {
                        pendingSynthDeferreds.remove(utteranceId)?.complete(true)
                        return
                    }
                    serviceScope.launch {
                        isTtsSpeaking = false
                        if (!isTtsPaused) {
                            handleCurrentDuaStepCompleted()
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId != null && utteranceId.startsWith(SYNTH_PREFIX)) {
                        pendingSynthDeferreds.remove(utteranceId)?.complete(false)
                        return
                    }
                    serviceScope.launch {
                        isTtsSpeaking = false
                        handleTtsFailure()
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId != null && utteranceId.startsWith(SYNTH_PREFIX)) {
                        pendingSynthDeferreds.remove(utteranceId)?.complete(false)
                        return
                    }
                    serviceScope.launch {
                        isTtsSpeaking = false
                        handleTtsFailure()
                    }
                }
            })
            val pending = pendingTtsAction
            pendingTtsAction = null
            pending?.invoke()

            // Probe device Bengali TTS ONCE at service start (setLanguage >= LANG_AVAILABLE + 1s test synthesis)
            serviceScope.launch(Dispatchers.IO) {
                val probe = deviceTtsProvider.ensureProbed()
                runCatching {
                    Log.d(
                        TAG,
                        "Device TTS probe complete: available=${probe.available} locale=${probe.localeTag} reason=${probe.reasonBn}",
                    )
                }
            }
        } else {
            deviceTtsProvider.resetProbeCache()
            pendingTtsAction = null
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // Quran transitions are explicitly driven by AyahPlaybackController
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (isVoiceTestMode) {
                if (playbackState == Player.STATE_ENDED) {
                    isVoiceTestMode = false
                    stopAndShutdown()
                }
                return
            }
            if (isQuranMode) {
                val surah = currentQuranSurah ?: return
                val ayah = currentQuranAyahs.getOrNull(ayahController.currentIndex)
                val title = if (isMp3QuranFullSurahMode) {
                    "${surah.bengaliName} • পুরো সূরা (শুধু আরবি)"
                } else if (ayah != null) {
                    "${surah.bengaliName} • আয়াত ${QuranSurahEntity.toBengaliDigits(ayah.ayahNumber)}"
                } else {
                    return
                }
                val isPlayingBnPhase = !isMp3QuranFullSurahMode && ayahController.phase == AyahPlaybackPhase.BENGALI
                val isPlayingBnAi = isPlayingBnPhase && currentAyahBnVoiceKind.isAiVoice
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        app.playbackManager.updateState {
                            it.copy(
                                isQuranMode = true,
                                quranSurahNumber = surah.number,
                                quranAyahNumber = if (isMp3QuranFullSurahMode) 1 else (ayah?.ayahNumber ?: 1),
                                quranAyahCount = currentQuranAyahs.size,
                                quranSurahNameBn = surah.bengaliName,
                                quranSurahNameAr = surah.arabicName,
                                quranWithBengali = !isMp3QuranFullSurahMode && currentVoiceSettings.quranWithBengali,
                                quranPhase = if (isMp3QuranFullSurahMode) AyahPlaybackPhase.ARABIC else ayahController.phase,
                                quranBengaliAudioType = if (isPlayingBnPhase) currentAyahBnAudioType else DuaAudioType.NONE,
                                quranBengaliVoiceKind = if (isPlayingBnPhase) currentAyahBnVoiceKind else BengaliVoiceKind.NONE,
                                quranBengaliLabelBn = if (isPlayingBnPhase) currentAyahBnLabelBn else "",
                                quranCurrentBengaliText = if (isMp3QuranFullSurahMode) "" else ayah?.bengaliText.orEmpty(),
                                activeTitleBn = title,
                                status = PlaybackStatus.BUFFERING,
                                audioUnavailable = false,
                            )
                        }
                        showPlaybackNotification(title, isPlaying = true, isTts = isPlayingBnAi)
                    }
                    Player.STATE_READY -> {
                        val isPlayingNow = player?.playWhenReady == true
                        val durMs = player?.duration?.takeIf { it > 0L } ?: 0L
                        if (isPlayingBnPhase && durMs > 0L) {
                            runCatching {
                                Log.d(
                                    TAG,
                                    "ayah=${ayah?.ayahNumber ?: 0} bnAudioReady kind=$currentAyahBnVoiceKind durationMs=$durMs",
                                )
                            }
                        }
                        app.playbackManager.updateState {
                            it.copy(
                                isQuranMode = true,
                                quranSurahNumber = surah.number,
                                quranAyahNumber = if (isMp3QuranFullSurahMode) 1 else (ayah?.ayahNumber ?: 1),
                                quranAyahCount = currentQuranAyahs.size,
                                quranSurahNameBn = surah.bengaliName,
                                quranSurahNameAr = surah.arabicName,
                                quranWithBengali = !isMp3QuranFullSurahMode && currentVoiceSettings.quranWithBengali,
                                quranPhase = if (isMp3QuranFullSurahMode) AyahPlaybackPhase.ARABIC else ayahController.phase,
                                quranBengaliAudioType = if (isPlayingBnPhase) currentAyahBnAudioType else DuaAudioType.NONE,
                                quranBengaliVoiceKind = if (isPlayingBnPhase) currentAyahBnVoiceKind else BengaliVoiceKind.NONE,
                                quranBengaliLabelBn = if (isPlayingBnPhase) currentAyahBnLabelBn else "",
                                quranBengaliPreparing = false,
                                quranCurrentBengaliText = if (isMp3QuranFullSurahMode) "" else ayah?.bengaliText.orEmpty(),
                                activeTitleBn = title,
                                status = if (isPlayingNow) PlaybackStatus.PLAYING else PlaybackStatus.PAUSED,
                                audioUnavailable = false,
                            )
                        }
                        showPlaybackNotification(title, isPlaying = isPlayingNow, isTts = isPlayingBnAi)
                        if (isPlayingNow) startProgressTicker() else stopProgressTicker()
                    }
                    Player.STATE_ENDED -> {
                        stopProgressTicker()
                        if (isMp3QuranFullSurahMode) {
                            handleQuranSurahEnded(surah)
                            return
                        }
                        val nextCmd = when (ayahController.phase) {
                            AyahPlaybackPhase.BENGALI -> ayahController.onBengaliCompleted()
                            else -> ayahController.onArabicCompleted()
                        }
                        executeAyahCommand(nextCmd)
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
                            activeAudioType = DuaAudioType.REAL,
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
                            activeAudioType = DuaAudioType.REAL,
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
                val ayahNum = ayahController.currentAyahNumber.coerceAtLeast(1)
                val title = "${surah.bengaliName} • আয়াত ${QuranSurahEntity.toBengaliDigits(ayahNum)}"
                val isPlayingBnTts = ayahController.phase == AyahPlaybackPhase.BENGALI &&
                    currentAyahBnVoiceKind.isAiVoice
                if (isPlaying) {
                    startProgressTicker()
                    app.playbackManager.updateState {
                        it.copy(status = PlaybackStatus.PLAYING, audioUnavailable = false)
                    }
                    showPlaybackNotification(title, isPlaying = true, isTts = isPlayingBnTts)
                } else if (player?.playbackState == Player.STATE_READY) {
                    stopProgressTicker()
                    app.playbackManager.updateState {
                        it.copy(status = PlaybackStatus.PAUSED)
                    }
                    showPlaybackNotification(title, isPlaying = false, isTts = isPlayingBnTts)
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
            if (isVoiceTestMode) {
                isVoiceTestMode = false
                app.playbackManager.updateVoiceTestState {
                    it.copy(isTesting = false, succeeded = false, summaryBn = "অডিও প্লেব্যাক ত্রুটি: ${error.message}")
                }
                stopAndShutdown()
                return
            }
            if (isQuranMode) {
                // If Bengali audio failed to decode/play, NEVER silently skip — hold highlighted text + banner.
                if (ayahController.phase == AyahPlaybackPhase.BENGALI) {
                    val ayah = currentQuranAyahs.getOrNull(ayahController.currentIndex)
                    if (ayah != null) {
                        holdBengaliTextAndAdvance(
                            ayah = ayah,
                            reason = "বাংলা অডিও প্লে হয়নি: ${error.message ?: "ত্রুটি"}",
                        )
                    } else {
                        executeAyahCommand(ayahController.onBengaliCompleted())
                    }
                    return
                }
                // Try next Arabic fallback URL (alquran.cloud -> Quran API originalUrl -> Quran API url)
                if (!isMp3QuranFullSurahMode &&
                    ayahController.phase == AyahPlaybackPhase.ARABIC &&
                    currentArabicFallbackIndex + 1 < currentArabicFallbackUrls.size
                ) {
                    currentArabicFallbackIndex++
                    val nextUrl = currentArabicFallbackUrls[currentArabicFallbackIndex]
                    runCatching {
                        Log.w(TAG, "Arabic audio error; trying fallback #${currentArabicFallbackIndex + 1}: $nextUrl")
                    }
                    val exo = player
                    if (exo != null) {
                        val metadata = MediaMetadata.Builder()
                            .setTitle(currentArabicMediaTitle)
                            .setArtist(currentArabicReciterLabel)
                            .setAlbumTitle(currentQuranSurah?.bengaliName.orEmpty())
                            .build()
                        val mediaItem = MediaItem.Builder()
                            .setUri(nextUrl)
                            .setMediaId(currentArabicMediaId)
                            .setMediaMetadata(metadata)
                            .build()
                        exo.setMediaItem(mediaItem)
                        exo.prepare()
                        exo.playWhenReady = true
                        return
                    }
                }
                // CRITICAL: Quran Arabic audio MUST ALWAYS be a real reciter. NEVER fall back to TextToSpeech!
                val surah = currentQuranSurah
                val ayahNum = ayahController.currentAyahNumber.coerceAtLeast(1)
                stopSleepTimerJob()
                stopProgressTicker()
                player?.stop()
                app.playbackManager.updateState {
                    it.copy(
                        isQuranMode = true,
                        quranSurahNumber = surah?.number ?: it.quranSurahNumber,
                        quranAyahNumber = ayahNum,
                        quranSurahNameBn = surah?.bengaliName ?: it.quranSurahNameBn,
                        quranSurahNameAr = surah?.arabicName ?: it.quranSurahNameAr,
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
            if (voiceSettings.mp3QuranFullSurahMode && surah != null) {
                isMp3QuranFullSurahMode = true
                currentQuranSurah = surah
                currentQuranAyahs = emptyList()
                currentArabicFallbackUrls = emptyList()
                currentArabicFallbackIndex = 0
                currentSurahBnAudioUrls = emptyMap()
                currentSurahBnAttribution = ""
                currentAyahBnVoiceKind = BengaliVoiceKind.NONE
                currentAyahBnLabelBn = ""
                currentAyahBnAudioType = DuaAudioType.NONE
                val reciters = app.mp3QuranSource.fetchReciters()
                val reciter = reciters.firstOrNull { it.id == voiceSettings.mp3QuranReciterId }
                    ?: reciters.firstOrNull()
                val surahUrl = reciter?.buildSurahUrl(surah.number)
                if (surahUrl.isNullOrBlank()) {
                    app.playbackManager.updateState {
                        it.copy(
                            isQuranMode = true,
                            quranSurahNumber = surah.number,
                            quranAyahNumber = 1,
                            quranSurahNameBn = surah.bengaliName,
                            quranSurahNameAr = surah.arabicName,
                            quranWithBengali = false,
                            status = PlaybackStatus.ERROR,
                            audioUnavailable = true,
                            statusHint = "MP3Quran অডিও পাওয়া যায়নি",
                        )
                    }
                    if (isForegroundStarted) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        isForegroundStarted = false
                    }
                    return@launch
                }
                val title = "${surah.bengaliName} • পুরো সূরা (শুধু আরবি)"
                val exo = player ?: return@launch
                val metadata = MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(reciter.displayLabel)
                    .setAlbumTitle(surah.bengaliName)
                    .build()
                val mediaItem = MediaItem.Builder()
                    .setUri(surahUrl)
                    .setMediaId("mp3quran:${surah.number}:${reciter.id}")
                    .setMediaMetadata(metadata)
                    .build()
                exo.volume = sleepTimer.evaluateTick().volumeFactor
                exo.repeatMode = Player.REPEAT_MODE_OFF
                exo.playbackParameters = PlaybackParameters(voiceSettings.playbackSpeed)
                exo.setMediaItem(mediaItem)
                exo.prepare()
                exo.playWhenReady = true
                val tick = sleepTimer.evaluateTick()
                app.playbackManager.updateState {
                    DuaPlaybackState(
                        isQuranMode = true,
                        quranSurahNumber = surah.number,
                        quranAyahNumber = 1,
                        quranAyahCount = surah.ayahCount,
                        quranSurahNameBn = surah.bengaliName,
                        quranSurahNameAr = surah.arabicName,
                        activeTitleBn = title,
                        status = PlaybackStatus.BUFFERING,
                        activeSourceKind = AudioStepKind.REMOTE_URL,
                        activeAudioType = DuaAudioType.REAL,
                        quranRepeatMode = currentQuranRepeatMode,
                        quranWithBengali = false,
                        quranPhase = AyahPlaybackPhase.ARABIC,
                        quranBengaliAudioType = DuaAudioType.NONE,
                        quranBengaliVoiceKind = BengaliVoiceKind.NONE,
                        quranBengaliLabelBn = "",
                        quranBengaliAttribution = "",
                        quranCurrentBengaliText = "",
                        audioUnavailable = false,
                        sleepTimerOptionKey = tick.option.key,
                        sleepTimerRemainingMs = tick.remainingMs,
                        sleepTimerIsFading = tick.isFading,
                        sleepTimerSurahsRemaining = tick.surahsRemaining,
                    )
                }
                showPlaybackNotification(title, isPlaying = true, isTts = false)
                refreshWidgetsAsync()
                return@launch
            }

            isMp3QuranFullSurahMode = false
            val ayahs = runCatching {
                app.quranRepository.ensureSurahLoaded(
                    surahNumber = surahNumber,
                    preferredBengaliEditionId = voiceSettings.bengaliTranslatorId,
                )
            }.getOrNull().orEmpty()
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
            currentSurahBnAttribution = app.quranRepository.loadTranslatorAttributionFromDb(surah.number)
            loadBengaliMetadataForSurah(surah.number, ayahs, voiceSettings.quranWithBengali)

            val startIndex = ayahs.indexOfFirst { it.ayahNumber >= startAyahNumber }.coerceIn(0, ayahs.lastIndex)
            val startCmd = ayahController.configure(
                ayahNumbers = ayahs.map { it.ayahNumber },
                startIndex = startIndex,
                withBengali = voiceSettings.quranWithBengali,
                repeatMode = currentQuranRepeatMode,
                gapMs = voiceSettings.gapBetweenArabicAndBengaliMs,
                hasBengaliAudioForIndex = { idx -> currentQuranAyahs.getOrNull(idx)?.bengaliText?.isNotBlank() == true },
            )
            executeAyahCommand(startCmd)
            refreshWidgetsAsync()
        }
    }

    private suspend fun loadBengaliMetadataForSurah(
        surahNumber: Int,
        ayahs: List<QuranAyahEntity>,
        withBengali: Boolean,
    ) {
        currentAyahBnVoiceKind = BengaliVoiceKind.NONE
        currentAyahBnLabelBn = ""
        currentAyahBnAudioType = DuaAudioType.NONE
        if (!withBengali) {
            currentSurahBnAudioUrls = emptyMap()
            currentSurahBnAttribution = app.quranRepository.getTranslatorAttribution(surahNumber)
            currentSurahMissingBnTtsHint = false
            return
        }
        val bnResult = runCatching {
            app.bengaliMeaningSourceChain.fetchBestForSurah(
                surahNumber = surahNumber,
                preferredEditionId = currentVoiceSettings.bengaliTranslatorId,
            )
        }.getOrNull()

        val realMap = bnResult?.audioUrlByAyah ?: runCatching {
            app.quranBengaliAudioSource.getBengaliAudioUrlsForSurah(surahNumber)
        }.getOrDefault(emptyMap())
        currentSurahBnAudioUrls = realMap
        currentSurahBnAttribution = bnResult?.attributionLabelBn
            ?: app.quranRepository.getTranslatorAttribution(surahNumber)

        if (bnResult != null && bnResult.hasAnyText && ayahs.any { it.bengaliText.isBlank() }) {
            currentQuranAyahs = ayahs.map { a ->
                val fill = bnResult.textByAyah[a.ayahNumber]
                if (a.bengaliText.isBlank() && !fill.isNullOrBlank()) a.copy(bengaliText = fill) else a
            }
        }
        runCatching {
            Log.d(
                TAG,
                "loadBengaliMetadata surah=$surahNumber candidateRealUrls=${realMap.size} " +
                    "attr=$currentSurahBnAttribution (actual provider decided per ayah)",
            )
        }
    }

    private fun executeAyahCommand(cmd: AyahStepCommand) {
        activeQuranStepJob?.cancel()
        isGapPaused = false
        val surah = currentQuranSurah ?: run {
            stopAndShutdown()
            return
        }
        when (cmd) {
            is AyahStepCommand.PlayArabic -> {
                val ayah = currentQuranAyahs.getOrNull(cmd.ayahIndex) ?: return
                playQuranArabicAyah(surah, ayah, cmd.ayahIndex)
            }
            is AyahStepCommand.WaitGap -> {
                remainingGapMs = cmd.durationMs
                gapStartedAtMs = System.currentTimeMillis()
                val ayah = currentQuranAyahs.getOrNull(cmd.ayahIndex) ?: return
                app.playbackManager.updateState {
                    it.copy(
                        quranPhase = AyahPlaybackPhase.GAP,
                        quranAyahNumber = ayah.ayahNumber,
                        quranCurrentBengaliText = ayah.bengaliText,
                        status = PlaybackStatus.PLAYING,
                    )
                }
                activeQuranStepJob = serviceScope.launch {
                    delay(cmd.durationMs)
                    if (!isGapPaused) {
                        executeAyahCommand(ayahController.onGapCompleted())
                    }
                }
            }
            is AyahStepCommand.PlayBengali -> {
                val ayah = currentQuranAyahs.getOrNull(cmd.ayahIndex) ?: return
                playQuranBengaliAyah(surah, ayah, cmd.ayahIndex)
            }
            is AyahStepCommand.SurahCompleted -> {
                if (cmd.wrappedToStart) {
                    val action = sleepTimer.onSurahCompleted()
                    if (action == SleepTimerAction.StopNow) {
                        handleSleepTimerExpired()
                        return
                    }
                    publishSleepTimerState(sleepTimer.evaluateTick())
                    val first = currentQuranAyahs.firstOrNull() ?: return
                    playQuranArabicAyah(surah, first, 0)
                } else {
                    handleQuranSurahEnded(surah)
                }
            }
            AyahStepCommand.Idle -> stopAndShutdown()
        }
    }

    private fun playQuranArabicAyah(surah: QuranSurahEntity, ayah: QuranAyahEntity, index: Int) {
        val reciterId = currentVoiceSettings.quranReciter.ifBlank { currentVoiceSettings.reciterId }
        val title = "${surah.bengaliName} • আয়াত ${QuranSurahEntity.toBengaliDigits(ayah.ayahNumber)}"
        val reciterLabel = com.example.data.local.prefs.ReciterOption.byId(reciterId).labelBn
        val mediaId = "quran:${surah.number}:${ayah.ayahNumber}:ar"
        currentArabicMediaTitle = title
        currentArabicReciterLabel = reciterLabel
        currentArabicMediaId = mediaId

        activeQuranStepJob = serviceScope.launch {
            val fallbackUrls = withContext(Dispatchers.IO) {
                app.quranRepository.resolveArabicAudioFallbackUrls(ayah, reciterId)
            }
            if (fallbackUrls.isEmpty()) {
                app.playbackManager.updateState {
                    it.copy(
                        isQuranMode = true,
                        quranSurahNumber = surah.number,
                        quranAyahNumber = ayah.ayahNumber,
                        quranSurahNameBn = surah.bengaliName,
                        quranSurahNameAr = surah.arabicName,
                        status = PlaybackStatus.ERROR,
                        audioUnavailable = true,
                        statusHint = "অডিও পাওয়া যায়নি",
                    )
                }
                return@launch
            }
            currentArabicFallbackUrls = fallbackUrls
            currentArabicFallbackIndex = 0
            val url = fallbackUrls[0]

            val exo = player ?: return@launch
            val metadata = MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(reciterLabel)
                .setAlbumTitle(surah.bengaliName)
                .build()
            val mediaItem = MediaItem.Builder()
                .setUri(url)
                .setMediaId(mediaId)
                .setMediaMetadata(metadata)
                .build()
            exo.volume = sleepTimer.evaluateTick().volumeFactor
            exo.repeatMode = Player.REPEAT_MODE_OFF
            exo.playbackParameters = PlaybackParameters(currentVoiceSettings.playbackSpeed)
            exo.setMediaItem(mediaItem)
            exo.prepare()
            exo.playWhenReady = true

            val tick = sleepTimer.evaluateTick()
            currentAyahBnVoiceKind = BengaliVoiceKind.NONE
            currentAyahBnLabelBn = ""
            currentAyahBnAudioType = DuaAudioType.NONE
            app.playbackManager.updateState { prev ->
                DuaPlaybackState(
                    isQuranMode = true,
                    quranSurahNumber = surah.number,
                    quranAyahNumber = ayah.ayahNumber,
                    quranAyahCount = currentQuranAyahs.size,
                    quranSurahNameBn = surah.bengaliName,
                    quranSurahNameAr = surah.arabicName,
                    activeTitleBn = title,
                    status = PlaybackStatus.BUFFERING,
                    activeSourceKind = AudioStepKind.REMOTE_URL,
                    activeAudioType = DuaAudioType.REAL,
                    quranRepeatMode = currentQuranRepeatMode,
                    quranWithBengali = currentVoiceSettings.quranWithBengali,
                    quranPhase = AyahPlaybackPhase.ARABIC,
                    quranBengaliAudioType = DuaAudioType.NONE,
                    quranBengaliVoiceKind = BengaliVoiceKind.NONE,
                    quranBengaliLabelBn = "",
                    quranBengaliPreparing = false,
                    quranNoBengaliVoiceBanner = prev.quranNoBengaliVoiceBanner,
                    quranBengaliAttribution = currentSurahBnAttribution,
                    quranCurrentBengaliText = ayah.bengaliText,
                    quranProgressFraction = 0f,
                    quranMissingBengaliTtsHint = currentSurahMissingBnTtsHint,
                    audioUnavailable = false,
                    sleepTimerOptionKey = tick.option.key,
                    sleepTimerRemainingMs = tick.remainingMs,
                    sleepTimerIsFading = tick.isFading,
                    sleepTimerSurahsRemaining = tick.surahsRemaining,
                )
            }
            serviceScope.launch {
                app.quranRepository.saveLastRead(surah.number, ayah.ayahNumber, surah.bengaliName)
            }
            showPlaybackNotification(title, isPlaying = true, isTts = false)

            // Prefetch the next 3 ayahs' Bengali audio while Arabic is reciting
            if (currentVoiceSettings.quranWithBengali) {
                prefetchNextBengaliAudio(surah.number, index)
            }
        }
    }

    private fun playQuranBengaliAyah(surah: QuranSurahEntity, ayah: QuranAyahEntity, index: Int) {
        val title = "${surah.bengaliName} • আয়াত ${QuranSurahEntity.toBengaliDigits(ayah.ayahNumber)}"
        activeQuranStepJob = serviceScope.launch {
            // Show subtle "বাংলা অডিও তৈরি হচ্ছে…" while resolving within 4 s max
            app.playbackManager.updateState {
                it.copy(
                    quranPhase = AyahPlaybackPhase.BENGALI,
                    quranBengaliPreparing = true,
                    quranCurrentBengaliText = ayah.bengaliText,
                    quranBengaliAttribution = currentSurahBnAttribution,
                    status = PlaybackStatus.BUFFERING,
                )
            }

            // Wait briefly only if AI voice is enabled AND TTS is still initializing
            var waitedForTtsMs = 0L
            while (currentVoiceSettings.quranAiVoiceEnabled &&
                !ttsReady &&
                waitedForTtsMs < 1_000L &&
                !app.prefsRepository.getBengaliCloudVoiceSettingsSnapshot().isConfigured
            ) {
                delay(100L)
                waitedForTtsMs += 100L
            }

            val resolved = withTimeoutOrNull(BENGALI_WAIT_TIMEOUT_MS) {
                bengaliVoiceChain.resolveForAyah(
                    surah = surah.number,
                    ayah = ayah.ayahNumber,
                    text = ayah.bengaliText,
                    speed = currentVoiceSettings.bengaliVoiceSpeed,
                )
            } ?: BengaliVoiceAudioResult(
                kind = BengaliVoiceKind.NONE,
                providerId = "timeout",
                reason = "৪ সেকেন্ডের মধ্যে বাংলা অডিও প্রস্তুত হয়নি",
            )

            runCatching {
                Log.d(
                    TAG,
                    "Bengali resolved surah=${surah.number} ayah=${ayah.ayahNumber} " +
                        "kind=${resolved.kind} provider=${resolved.providerId} voice=${resolved.voiceName} " +
                        "size=${resolved.sizeBytes}B reason=${resolved.reason}",
                )
            }

            if (!resolved.hasPlayableAudio || resolved.kind == BengaliVoiceKind.NONE) {
                holdBengaliTextAndAdvance(ayah = ayah, reason = resolved.reason)
                return@launch
            }

            val mappedType = when (resolved.kind) {
                BengaliVoiceKind.REAL -> DuaAudioType.REAL
                BengaliVoiceKind.CLOUD_TTS, BengaliVoiceKind.DEVICE_TTS -> DuaAudioType.AI_TTS
                BengaliVoiceKind.NONE -> DuaAudioType.NONE
            }
            currentAyahBnVoiceKind = resolved.kind
            currentAyahBnLabelBn = resolved.kind.labelBn
            currentAyahBnAudioType = mappedType
            if (resolved.kind == BengaliVoiceKind.REAL &&
                resolved.providerId == "hosted_bn_audio" &&
                resolved.voiceName.isNotBlank()
            ) {
                currentSurahBnAttribution = resolved.voiceName
            }
            currentSurahMissingBnTtsHint = false

            val exo = player ?: return@launch
            val mediaUri = when {
                resolved.file != null -> Uri.fromFile(resolved.file)
                !resolved.uri.isNullOrBlank() -> Uri.parse(resolved.uri)
                else -> {
                    holdBengaliTextAndAdvance(ayah = ayah, reason = "অডিও পাথ পাওয়া যায়নি")
                    return@launch
                }
            }
            val mediaItem = MediaItem.Builder()
                .setUri(mediaUri)
                .setMediaId("quran:${surah.number}:${ayah.ayahNumber}:bn_${resolved.providerId}")
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("$title (বাংলা অর্থ)")
                        .setArtist(resolved.kind.labelBn)
                        .setAlbumTitle(surah.bengaliName)
                        .build(),
                )
                .build()

            exo.volume = sleepTimer.evaluateTick().volumeFactor
            exo.repeatMode = Player.REPEAT_MODE_OFF
            // Speed is baked into synthesized MP3/WAV; apply speed only to real API audio
            exo.playbackParameters = PlaybackParameters(
                if (resolved.kind == BengaliVoiceKind.REAL) currentVoiceSettings.bengaliVoiceSpeed else 1.0f,
            )
            exo.setMediaItem(mediaItem)
            exo.prepare()
            exo.playWhenReady = true

            app.playbackManager.updateState {
                it.copy(
                    quranPhase = AyahPlaybackPhase.BENGALI,
                    quranBengaliPreparing = false,
                    quranBengaliVoiceKind = resolved.kind,
                    quranBengaliLabelBn = resolved.kind.labelBn,
                    quranBengaliAudioType = mappedType,
                    quranBengaliProviderReason = resolved.reason,
                    quranBengaliAttribution = currentSurahBnAttribution,
                    quranCurrentBengaliText = ayah.bengaliText,
                    activeAudioType = mappedType,
                    status = PlaybackStatus.BUFFERING,
                )
            }
            showPlaybackNotification(title, isPlaying = true, isTts = resolved.kind.isAiVoice)
            prefetchNextBengaliAudio(surah.number, index)
        }
    }

    private fun holdBengaliTextAndAdvance(ayah: QuranAyahEntity, reason: String) {
        val holdMs = AyahPlaybackController.computeTextHoldDurationMs(ayah.bengaliText)
        val shouldShowBanner = !noBnVoiceBannerShownInSession
        if (shouldShowBanner) {
            noBnVoiceBannerShownInSession = true
        }
        currentAyahBnVoiceKind = BengaliVoiceKind.NONE
        currentAyahBnLabelBn = BengaliVoiceKind.NONE.labelBn
        currentAyahBnAudioType = DuaAudioType.NONE
        currentSurahMissingBnTtsHint = true

        runCatching {
            Log.w(
                TAG,
                "Bengali NONE fallback ayah=${ayah.ayahNumber} holdMs=$holdMs showBanner=$shouldShowBanner reason=$reason",
            )
        }

        activeQuranStepJob = serviceScope.launch {
            app.playbackManager.updateState { prev ->
                prev.copy(
                    quranPhase = AyahPlaybackPhase.BENGALI,
                    quranBengaliPreparing = false,
                    quranBengaliVoiceKind = BengaliVoiceKind.NONE,
                    quranBengaliLabelBn = BengaliVoiceKind.NONE.labelBn,
                    quranBengaliAudioType = DuaAudioType.NONE,
                    quranBengaliProviderReason = reason,
                    quranBengaliAttribution = currentSurahBnAttribution,
                    quranCurrentBengaliText = ayah.bengaliText,
                    activeAudioType = DuaAudioType.NONE,
                    status = PlaybackStatus.PLAYING,
                    quranMissingBengaliTtsHint = true,
                    quranNoBengaliVoiceBanner = if (shouldShowBanner) true else prev.quranNoBengaliVoiceBanner,
                    statusHint = if (shouldShowBanner) NO_BENGALI_VOICE_BANNER_BN else prev.statusHint,
                    isBengaliTtsHint = shouldShowBanner,
                )
            }
            delay(holdMs)
            executeAyahCommand(ayahController.onBengaliCompleted())
        }
    }

    private fun prefetchNextBengaliAudio(surahNumber: Int, currentIndex: Int) {
        prefetchJob?.cancel()
        val nextIndices = AyahPlaybackController.nextLookaheadIndices(
            currentIndex = currentIndex,
            totalCount = currentQuranAyahs.size,
            aheadCount = AyahPlaybackController.DEFAULT_PREFETCH_AHEAD,
        )
        if (nextIndices.isEmpty()) return
        val speed = currentVoiceSettings.bengaliVoiceSpeed
        prefetchJob = serviceScope.launch(Dispatchers.IO) {
            for (idx in nextIndices) {
                val ayah = currentQuranAyahs.getOrNull(idx) ?: continue
                if (ayah.bengaliText.isNotBlank()) {
                    bengaliVoiceChain.resolveForAyah(
                        surah = surahNumber,
                        ayah = ayah.ayahNumber,
                        text = ayah.bengaliText,
                        speed = speed,
                    )
                }
            }
        }
    }

    private fun cancelPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
    }

    private fun runBengaliVoiceDiagnosticTest() {
        serviceScope.launch {
            stopActiveMediaOnly()
            isQuranMode = false
            isVoiceTestMode = true
            // Wait briefly for TTS init if still starting
            var waited = 0L
            while (!ttsReady && waited < 2_000L) {
                delay(100L)
                waited += 100L
            }
            val probe = bengaliVoiceChain.probeChain(
                sampleText = BengaliVoiceChain.TEST_SAMPLE_BN,
                speed = app.prefsRepository.getVoiceSettingsSnapshot().bengaliVoiceSpeed,
            )
            app.playbackManager.updateVoiceTestState {
                BengaliVoiceTestState(
                    isTesting = false,
                    succeeded = probe.ok,
                    summaryBn = probe.summaryBn,
                    failureDetails = probe.failureDetails,
                )
            }
            if (!probe.ok) {
                isVoiceTestMode = false
                stopAndShutdown()
                return@launch
            }
            val exo = player ?: run {
                isVoiceTestMode = false
                return@launch
            }
            val mediaUri = when {
                probe.file != null -> Uri.fromFile(probe.file)
                !probe.uri.isNullOrBlank() -> Uri.parse(probe.uri)
                else -> {
                    isVoiceTestMode = false
                    stopAndShutdown()
                    return@launch
                }
            }
            exo.volume = 1.0f
            exo.repeatMode = Player.REPEAT_MODE_OFF
            exo.playbackParameters = PlaybackParameters(1.0f)
            exo.setMediaItem(MediaItem.fromUri(mediaUri))
            exo.prepare()
            exo.playWhenReady = true
            showPlaybackNotification("বাংলা ভয়েস পরীক্ষা: ${probe.kind.labelBn}", isPlaying = true, isTts = probe.kind.isAiVoice)
        }
    }

    private fun resolveBengaliTtsLocale(): Locale? {
        val probe = deviceTtsProvider.getCachedProbe() ?: return null
        return if (probe.available && probe.localeTag.isNotBlank()) {
            Locale.forLanguageTag(probe.localeTag)
        } else null
    }

    private fun reloadLiveSettings(reciterChanged: Boolean) {
        serviceScope.launch {
            val prev = currentVoiceSettings
            val prevReciter = prev.quranReciter
            val next = app.prefsRepository.getVoiceSettingsSnapshot()
            currentVoiceSettings = next
            if (isQuranMode) {
                val surah = currentQuranSurah ?: return@launch
                if (next.mp3QuranFullSurahMode != prev.mp3QuranFullSurahMode ||
                    (next.mp3QuranFullSurahMode && next.mp3QuranReciterId != prev.mp3QuranReciterId)
                ) {
                    startQuranSurahPlayback(surah.number, ayahController.currentAyahNumber.coerceAtLeast(1))
                    return@launch
                }
                if (isMp3QuranFullSurahMode) {
                    player?.playbackParameters = PlaybackParameters(next.playbackSpeed)
                    return@launch
                }
                loadBengaliMetadataForSurah(surah.number, currentQuranAyahs, next.quranWithBengali)
                ayahController.updateSettings(
                    withBengali = next.quranWithBengali,
                    repeatMode = currentQuranRepeatMode,
                    gapMs = next.gapBetweenArabicAndBengaliMs,
                    hasBengaliAudioForIndex = { idx -> currentQuranAyahs.getOrNull(idx)?.bengaliText?.isNotBlank() == true },
                )
                app.playbackManager.updateState {
                    it.copy(quranWithBengali = next.quranWithBengali)
                }
                val newReciter = next.quranReciter.ifBlank { next.reciterId }
                if (reciterChanged || newReciter != prevReciter) {
                    cancelPrefetch()
                    executeAyahCommand(ayahController.jumpToIndex(ayahController.currentIndex))
                } else {
                    val speed = when (ayahController.phase) {
                        AyahPlaybackPhase.BENGALI -> if (currentAyahBnVoiceKind == BengaliVoiceKind.REAL) next.bengaliVoiceSpeed else 1.0f
                        else -> next.playbackSpeed
                    }
                    player?.playbackParameters = PlaybackParameters(speed)
                    if (next.quranWithBengali) {
                        prefetchNextBengaliAudio(surah.number, ayahController.currentIndex)
                    } else {
                        cancelPrefetch()
                    }
                }
            } else if (currentPlan != null && !isTtsSpeaking) {
                player?.playbackParameters = PlaybackParameters(next.playbackSpeed)
            }
        }
    }

    private fun startProgressTicker() {
        progressTickerJob?.cancel()
        if (!isQuranMode) return
        progressTickerJob = serviceScope.launch {
            while (isQuranMode && player?.isPlaying == true) {
                val exo = player ?: break
                val dur = exo.duration.coerceAtLeast(1L)
                val pos = exo.currentPosition.coerceIn(0L, dur)
                val fraction = if (exo.duration > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                app.playbackManager.updateState {
                    it.copy(quranProgressFraction = fraction)
                }
                delay(250L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = null
    }

    private fun skipToAyahInQueue(ayahNumber: Int) {
        val idx = currentQuranAyahs.indexOfFirst { it.ayahNumber == ayahNumber }
        if (idx >= 0) {
            cancelPrefetch()
            executeAyahCommand(ayahController.jumpToIndex(idx))
        }
    }

    private fun applyExoRepeatMode() {
        // Repeat is managed by AyahPlaybackController so Arabic->Gap->Bengali stays coherent.
        player?.repeatMode = Player.REPEAT_MODE_OFF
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
                useAiVoiceFallback = voiceSettings.useAiVoiceFallback,
            )
            currentPlan = plan
            currentStepIndex = 0
            currentRepeatIndex = 1
            isPlayingMeaning = false
            isTtsPaused = false

            if (plan.sourceSteps.isEmpty() && plan.meaningStep == null) {
                stopAndShutdown(
                    hint = when {
                        !voiceSettings.useAiVoiceFallback && DuaAudioResolver.normalizeAudioUrl(dua.audioUrl) == null ->
                            "এই দোয়ার আসল অডিও নেই (এআই ভয়েস বন্ধ করা আছে)"
                        plan.missingBengaliTtsHint ->
                            "বাংলা অর্থ শুনতে ডিভাইস সেটিংস থেকে বাংলা (bn-BD) TTS ভয়েস ইনস্টল করুন"
                        else ->
                            "এই দোয়ার জন্য কোনো অডিও বা আরবি টেক্সট পাওয়া যায়নি"
                    },
                    isBnHint = plan.missingBengaliTtsHint,
                )
                return@launch
            }

            player?.volume = 1.0f
            player?.repeatMode = Player.REPEAT_MODE_OFF

            val initialAudioType = when (plan.sourceSteps.firstOrNull()?.kind) {
                AudioStepKind.REMOTE_URL -> DuaAudioType.REAL
                AudioStepKind.ARABIC_TTS -> DuaAudioType.AI_TTS
                else -> if (plan.meaningStep != null) DuaAudioType.AI_TTS else DuaAudioType.NONE
            }

            app.playbackManager.updateState {
                DuaPlaybackState(
                    isQuranMode = false,
                    activeDuaId = plan.duaId,
                    activeTitleBn = plan.titleBn,
                    status = PlaybackStatus.BUFFERING,
                    activeSourceKind = plan.sourceSteps.firstOrNull()?.kind ?: plan.meaningStep?.kind,
                    activeAudioType = initialAudioType,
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
                val avail = engine.setLanguage(locale)
                if (avail < TextToSpeech.LANG_AVAILABLE) {
                    if (step.kind == AudioStepKind.BENGALI_MEANING_TTS) {
                        stopAndShutdown(
                            hint = "বাংলা অর্থ শুনতে ফোনের TTS সেটিংস থেকে bn-BD ভয়েস ইনস্টল করুন",
                            isBnHint = true,
                        )
                    } else {
                        stopAndShutdown(
                            hint = "ফোনে আরবি (ar) TTS ভয়েস ইনস্টল করা নেই — সেটিংস থেকে Text-to-Speech ভাষা ইনস্টল করুন",
                        )
                    }
                } else {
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
        stopProgressTicker()
        if (sleepTimer.isActive) {
            sleepTimer.onPlaybackPaused()
            serviceScope.launch { app.prefsRepository.saveActiveSleepTimer(sleepTimer.toSnapshot()) }
            publishSleepTimerState(sleepTimer.evaluateTick())
        }
        if (ayahController.phase == AyahPlaybackPhase.GAP) {
            activeQuranStepJob?.cancel()
            val elapsed = (System.currentTimeMillis() - gapStartedAtMs).coerceAtLeast(0L)
            remainingGapMs = (remainingGapMs - elapsed).coerceAtLeast(0L)
            isGapPaused = true
        } else if (isTtsSpeaking) {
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
            if (isGapPaused) {
                isGapPaused = false
                activeQuranStepJob = serviceScope.launch {
                    app.playbackManager.updateState { it.copy(status = PlaybackStatus.PLAYING) }
                    delay(remainingGapMs)
                    executeAyahCommand(ayahController.onGapCompleted())
                }
                return
            }
            player?.play()
            sleepTimer.onPlaybackResumed()
            if (sleepTimer.isActive) {
                serviceScope.launch { app.prefsRepository.saveActiveSleepTimer(sleepTimer.toSnapshot()) }
                startSleepTimerJob()
            }
            startProgressTicker()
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
        stopProgressTicker()
        cancelPrefetch()
        activeQuranStepJob?.cancel()
        activeQuranStepJob = null
        isGapPaused = false
        remainingGapMs = 0L
        pendingTtsAction = null
        isVoiceTestMode = false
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
        isMp3QuranFullSurahMode = false
        currentQuranSurah = null
        currentQuranAyahs = emptyList()
        currentArabicFallbackUrls = emptyList()
        currentArabicFallbackIndex = 0
        currentSurahBnAudioUrls = emptyMap()
        currentAyahBnVoiceKind = BengaliVoiceKind.NONE
        currentAyahBnLabelBn = ""
        currentAyahBnAudioType = DuaAudioType.NONE
        currentSurahMissingBnTtsHint = false
        ayahController.reset()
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

    private fun isBengaliTtsAvailable(): Boolean = resolveBengaliTtsLocale() != null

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
            isQuranMode && ayahController.phase == AyahPlaybackPhase.BENGALI && currentAyahBnLabelBn.isNotBlank() ->
                "কুরআন • $currentAyahBnLabelBn"
            isQuranMode && isPlaying -> "কুরআন • ${DuaAudioType.REAL.labelBn} চলছে"
            isQuranMode -> "কুরআন • ${DuaAudioType.REAL.labelBn} বিরতিতে"
            isTts && isPlayingMeaning -> "${DuaAudioType.AI_TTS.labelBn} • বাংলা অর্থ পাঠ চলছে"
            isTts -> "${DuaAudioType.AI_TTS.labelBn} • ${DuaAudioType.AI_VOICE_FIRST_USE_NOTE_BN}"
            isPlaying -> "${DuaAudioType.REAL.labelBn} চলছে"
            else -> "বিরতি দেওয়া হয়েছে"
        }

        val prevPending = PendingIntent.getService(
            this,
            103,
            Intent(this, DuaPlaybackService::class.java).apply { action = ACTION_PREV_ITEM },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val nextPending = PendingIntent.getService(
            this,
            104,
            Intent(this, DuaPlaybackService::class.java).apply { action = ACTION_NEXT_ITEM },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_play)
            .setContentTitle(title.ifBlank { "Adaptive Dua" })
            .setContentText(subtitle)
            .setContentIntent(contentPending)
            .setOngoing(isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (isQuranMode) {
            builder.addAction(android.R.drawable.ic_media_previous, "পূর্ববর্তী", prevPending)
        }
        builder.addAction(
            if (isPlaying) android.R.drawable.ic_media_pause else R.drawable.ic_widget_play,
            if (isPlaying) "বিরতি" else "চালান",
            togglePending,
        )
        if (isQuranMode) {
            builder.addAction(android.R.drawable.ic_media_next, "পরবর্তী", nextPending)
        }
        builder.addAction(
            R.drawable.ic_widget_stop,
            "বন্ধ",
            stopPending,
        )
        return builder.build()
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
        const val ACTION_PREV_ITEM = "com.example.audio.action.PREV_ITEM"
        const val ACTION_NEXT_ITEM = "com.example.audio.action.NEXT_ITEM"
        const val ACTION_RELOAD_SETTINGS = "com.example.audio.action.RELOAD_SETTINGS"
        const val ACTION_SET_QURAN_REPEAT = "com.example.audio.action.SET_QURAN_REPEAT"
        const val ACTION_SET_SLEEP_TIMER = "com.example.audio.action.SET_SLEEP_TIMER"
        const val ACTION_TEST_BENGALI_VOICE = "com.example.audio.action.TEST_BENGALI_VOICE"
        const val ACTION_PAUSE = "com.example.audio.action.PAUSE"
        const val ACTION_RESUME = "com.example.audio.action.RESUME"
        const val ACTION_STOP = "com.example.audio.action.STOP"

        const val EXTRA_DUA_ID = "extra_dua_id"
        const val EXTRA_FROM_WIDGET = "extra_from_widget"
        const val EXTRA_SURAH_NUMBER = "extra_surah_number"
        const val EXTRA_AYAH_NUMBER = "extra_ayah_number"
        const val EXTRA_REPEAT_MODE = "extra_repeat_mode"
        const val EXTRA_SLEEP_TIMER_KEY = "extra_sleep_timer_key"
        const val EXTRA_RECITER_CHANGED = "extra_reciter_changed"

        const val TAG = "DuaPlaybackService"
        const val SYNTH_PREFIX = "bn_synth_"
        const val BENGALI_WAIT_TIMEOUT_MS = 4_000L
        const val NO_BENGALI_VOICE_BANNER_BN =
            "বাংলা অর্থের আসল কণ্ঠ নেই — সেটিংসে বাংলা অডিও সার্ভার দিন অথবা এআই ভয়েস চালু করুন"
        const val CHANNEL_ID = "dua_playback_channel"
        const val NOTIFICATION_ID = 4107
    }
}
