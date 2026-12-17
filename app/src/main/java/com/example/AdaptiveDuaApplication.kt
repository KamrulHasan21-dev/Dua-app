package com.example

import android.app.Application
import com.example.data.backup.BackupManager
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.AIProvider
import com.example.data.remote.OpenAiCompatibleProvider
import com.example.data.remote.UmmahApiClient
import com.example.data.repository.BackgroundRepository
import com.example.data.repository.DuaRepository
import com.example.data.repository.RecommendationRepository
import com.example.data.repository.UmmahApiRepository
import com.example.data.security.AndroidKeyStoreCryptoManager
import com.example.domain.recommendation.BackgroundSelectorEngine
import com.example.domain.recommendation.BedtimeProtectionEngine
import com.example.domain.recommendation.RecommendationEngine
import com.example.domain.session.ForegroundSessionTracker
import com.example.worker.WidgetRefreshScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AdaptiveDuaApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AdaptiveDuaDatabase by lazy {
        AdaptiveDuaDatabase.getInstance(this)
    }

    val cryptoManager: AndroidKeyStoreCryptoManager by lazy {
        AndroidKeyStoreCryptoManager()
    }

    val prefsRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(this, cryptoManager)
    }

    val duaRepository: DuaRepository by lazy {
        DuaRepository(
            duaDao = database.duaDao(),
            feedbackDao = database.feedbackDao(),
            usageAndSyncDao = database.usageAndSyncDao(),
            prefsRepo = prefsRepository,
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

    val bedtimeProtectionEngine: BedtimeProtectionEngine by lazy {
        BedtimeProtectionEngine()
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
            bedtimeEngine = bedtimeProtectionEngine,
        )
    }

    val backupManager: BackupManager by lazy {
        BackupManager(
            context = this,
            database = database,
            prefsRepo = prefsRepository,
        )
    }

    val foregroundSessionTracker: ForegroundSessionTracker by lazy {
        ForegroundSessionTracker(
            appContext = this,
            prefsRepo = prefsRepository,
            duaRepository = duaRepository,
            recommendationRepository = recommendationRepository,
        )
    }

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(foregroundSessionTracker)
        WidgetRefreshScheduler.ensurePeriodicScheduled(this, intervalMinutes = 60)
        WidgetRefreshScheduler.ensureUmmahApiSyncScheduled(this)
        val isRobolectric = android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        appScope.launch {
            runCatching {
                duaRepository.ensureSeededIfFirstLaunch()
                if (!isRobolectric) {
                    ummahApiRepository.syncFullCatalogIfStale()
                }
            }
        }
    }
}
