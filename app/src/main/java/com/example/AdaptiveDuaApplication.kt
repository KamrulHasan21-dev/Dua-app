package com.example

import android.app.Application
import android.os.Build
import android.os.StrictMode
import com.example.data.backup.BackupManager
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.AIProvider
import com.example.data.remote.OpenAiCompatibleProvider
import com.example.data.remote.UmmahApiClient
import com.example.data.remote.sources.AlQuranCloudDuaSource
import com.example.data.remote.sources.HisnAlMuslimDuaSource
import com.example.data.remote.sources.QuranComDuaSource
import com.example.data.remote.sources.QuranDuaRefLoader
import com.example.data.remote.sources.SourceHttpHelper
import com.example.data.remote.sources.UmmahApiDuaSource
import com.example.data.repository.AiChatRepository
import com.example.data.repository.AiMemoryRepository
import com.example.data.repository.AiSearchRepository
import com.example.data.repository.BackgroundRepository
import com.example.data.repository.CatalogSyncRepository
import com.example.data.repository.DuaRepository
import com.example.data.repository.RecommendationRepository
import com.example.data.repository.UmmahApiRepository
import com.example.data.security.AndroidKeyStoreCryptoManager
import com.example.domain.agent.AndroidSettingsAgentGateway
import com.example.domain.agent.SettingsAgentExecutor
import com.example.domain.recommendation.BackgroundSelectorEngine
import com.example.domain.recommendation.RecommendationEngine
import com.example.worker.WidgetRefreshScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AdaptiveDuaApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val bengaliVoiceSingleFlight: com.example.audio.BengaliVoiceSingleFlight by lazy {
        com.example.audio.BengaliVoiceSingleFlight(appScope)
    }

    val azureCloudBengaliVoiceProvider: com.example.audio.AzureCloudBengaliVoiceProvider by lazy {
        com.example.audio.AzureCloudBengaliVoiceProvider(
            cacheDirProvider = { cacheDir },
            settingsProvider = { prefsRepository.getBengaliCloudVoiceSettingsSnapshot() },
            keyDecryptor = { settings -> prefsRepository.decryptBengaliCloudVoiceKey(settings) },
            onCharsUsed = { chars, monthKey -> prefsRepository.recordBengaliCloudVoiceChars(chars, monthKey) },
            singleFlight = bengaliVoiceSingleFlight,
        )
    }

    val database: AdaptiveDuaDatabase by lazy {
        AdaptiveDuaDatabase.getInstance(this)
    }

    val cryptoManager: AndroidKeyStoreCryptoManager by lazy {
        AndroidKeyStoreCryptoManager()
    }

    val prefsRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(this, cryptoManager)
    }

    val aiMemoryRepository: AiMemoryRepository by lazy {
        AiMemoryRepository(database.userMemoryDao())
    }

    val aiChatRepository: AiChatRepository by lazy {
        AiChatRepository(
            aiChatDao = database.aiChatDao(),
            actionLogDao = database.agentActionLogDao(),
        )
    }

    val playbackManager: com.example.audio.DuaPlaybackManager by lazy {
        com.example.audio.DuaPlaybackManager(applicationContext)
    }

    val quranBengaliAudioSource: com.example.data.remote.sources.QuranBengaliAudioSource by lazy {
        com.example.data.remote.sources.QuranBengaliAudioSource()
    }

    val quranApiPagesDevSource: com.example.data.remote.sources.QuranApiPagesDevSource by lazy {
        com.example.data.remote.sources.QuranApiPagesDevSource()
    }

    val ummahApiQuranSource: com.example.data.remote.sources.UmmahApiQuranSource by lazy {
        com.example.data.remote.sources.UmmahApiQuranSource()
    }

    val mp3QuranSource: com.example.data.remote.sources.Mp3QuranSource by lazy {
        com.example.data.remote.sources.Mp3QuranSource()
    }

    val hostedBengaliAudioProvider: com.example.data.remote.sources.HostedBengaliAudioProvider by lazy {
        com.example.data.remote.sources.HostedBengaliAudioProvider(
            baseUrlProvider = { prefsRepository.getVoiceSettingsSnapshot().hostedBengaliAudioBaseUrl },
        )
    }

    val bengaliMeaningSourceChain: com.example.data.remote.sources.BengaliMeaningSourceChain by lazy {
        com.example.data.remote.sources.BengaliMeaningSourceChain(
            sources = listOf(
                com.example.data.remote.sources.AlQuranCloudBengaliMeaningSource(
                    audioSource = quranBengaliAudioSource,
                ),
                quranApiPagesDevSource,
                ummahApiQuranSource,
                com.example.data.remote.sources.QuranComBengaliMeaningSource(),
                com.example.data.remote.sources.FawazAhmedBengaliMeaningSource(),
            ),
        )
    }

    val quranRepository: com.example.data.repository.QuranRepository by lazy {
        com.example.data.repository.QuranRepository(
            context = this,
            quranDao = database.quranDao(),
            prefsRepo = prefsRepository,
            api = com.example.data.remote.sources.QuranReaderApi(
                quranApiSource = quranApiPagesDevSource,
                ummahApiQuranSource = ummahApiQuranSource,
            ),
            bengaliSourceChain = bengaliMeaningSourceChain,
            quranApiSource = quranApiPagesDevSource,
        )
    }

    val duaRepository: DuaRepository by lazy {
        DuaRepository(
            duaDao = database.duaDao(),
            feedbackDao = database.feedbackDao(),
            usageAndSyncDao = database.usageAndSyncDao(),
            prefsRepo = prefsRepository,
            memoryRepository = aiMemoryRepository,
        )
    }

    val collectionRepository: com.example.data.repository.CollectionRepository by lazy {
        com.example.data.repository.CollectionRepository(
            collectionDao = database.collectionDao(),
        )
    }

    val ummahApiClient: UmmahApiClient by lazy {
        UmmahApiClient()
    }

    val ummahApiRepository: UmmahApiRepository by lazy {
        UmmahApiRepository(
            duaDao = database.duaDao(),
            usageAndSyncDao = database.usageAndSyncDao(),
            client = ummahApiClient,
        )
    }

    val catalogSyncRepository: CatalogSyncRepository by lazy {
        val httpClient = SourceHttpHelper.sharedClient()
        val quranRefs = QuranDuaRefLoader.loadFromAssets(this)
        val quranComSource = QuranComDuaSource(quranRefs = quranRefs, client = httpClient)
        CatalogSyncRepository(
            duaDao = database.duaDao(),
            usageAndSyncDao = database.usageAndSyncDao(),
            sources = listOf(
                AlQuranCloudDuaSource(quranRefs = quranRefs, client = httpClient),
                HisnAlMuslimDuaSource(client = httpClient),
                UmmahApiDuaSource(client = ummahApiClient),
            ),
            quranRefs = quranRefs,
            quranFallbackSource = quranComSource,
        )
    }

    val backgroundSelectorEngine: BackgroundSelectorEngine by lazy {
        BackgroundSelectorEngine()
    }

    val backgroundRepository: BackgroundRepository by lazy {
        BackgroundRepository(
            context = this,
            backgroundDao = database.backgroundDao(),
            prefsRepo = prefsRepository,
            selectorEngine = backgroundSelectorEngine,
        )
    }

    val recommendationEngine: RecommendationEngine by lazy {
        RecommendationEngine()
    }

    val aiProvider: AIProvider by lazy {
        OpenAiCompatibleProvider()
    }

    val recommendationRepository: RecommendationRepository by lazy {
        RecommendationRepository(
            duaRepository = duaRepository,
            backgroundRepository = backgroundRepository,
            prefsRepo = prefsRepository,
            localEngine = recommendationEngine,
            aiProvider = aiProvider,
            memoryRepository = aiMemoryRepository,
        )
    }

    val timeSceneRepository: com.example.data.repository.TimeSceneRepository by lazy {
        com.example.data.repository.TimeSceneRepository(
            duaRepository = duaRepository,
            prefsRepo = prefsRepository,
            aiProvider = aiProvider,
            memoryRepository = aiMemoryRepository,
            backgroundRepository = backgroundRepository,
        )
    }

    val aiSearchRepository: AiSearchRepository by lazy {
        AiSearchRepository(
            duaRepository = duaRepository,
            memoryRepository = aiMemoryRepository,
            searchCacheDao = database.aiSearchCacheDao(),
            prefsRepo = prefsRepository,
            aiProvider = aiProvider,
        )
    }

    val settingsAgentExecutor: SettingsAgentExecutor by lazy {
        SettingsAgentExecutor(
            gateway = AndroidSettingsAgentGateway(
                appContext = this,
                prefsRepo = prefsRepository,
                duaRepo = duaRepository,
                recommendationRepo = recommendationRepository,
                memoryRepo = aiMemoryRepository,
                chatRepo = aiChatRepository,
            ),
        )
    }

    val backupManager: BackupManager by lazy {
        BackupManager(
            context = this,
            database = database,
            prefsRepo = prefsRepository,
        )
    }

    override fun onCreate() {
        super.onCreate()
        val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        if (BuildConfig.DEBUG && !isRobolectric) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .penaltyLog()
                    .build(),
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .detectLeakedSqlLiteObjects()
                    .detectActivityLeaks()
                    .penaltyLog()
                    .build(),
            )
        }
        if (!isRobolectric) {
            appScope.launch {
                runCatching {
                    SourceHttpHelper.configureCacheDir(cacheDir)
                    WidgetRefreshScheduler.cancelLegacyWork(this@AdaptiveDuaApplication)
                    WidgetRefreshScheduler.cancelRotation(this@AdaptiveDuaApplication)
                    WidgetRefreshScheduler.ensureUmmahApiSyncScheduled(this@AdaptiveDuaApplication)
                    WidgetRefreshScheduler.ensureWeeklyCatalogSyncScheduled(this@AdaptiveDuaApplication)
                    duaRepository.ensureSeededIfFirstLaunch()
                    timeSceneRepository.applyImmediateLocalSceneDua(
                        appContext = this@AdaptiveDuaApplication,
                        allowWidgetUpdate = true,
                    )
                    com.example.worker.TimeSceneScheduler.scheduleNextTransition(
                        context = this@AdaptiveDuaApplication,
                        policy = androidx.work.ExistingWorkPolicy.KEEP,
                    )
                    com.example.widget.WidgetUpdater.updateAllWidgets(this@AdaptiveDuaApplication, force = true)
                    ummahApiRepository.syncFullCatalogIfStale()
                }
            }
        }
    }
}
