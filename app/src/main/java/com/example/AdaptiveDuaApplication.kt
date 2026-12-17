package com.example

import android.app.Application
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.AIProvider
import com.example.data.remote.OpenAiCompatibleProvider
import com.example.data.repository.DuaRepository
import com.example.data.repository.RecommendationRepository
import com.example.data.security.AndroidKeyStoreCryptoManager
import com.example.domain.recommendation.RecommendationEngine
import com.example.worker.WidgetRefreshScheduler

class AdaptiveDuaApplication : Application() {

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
            prefsRepo = prefsRepository,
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
            prefsRepo = prefsRepository,
            localEngine = recommendationEngine,
            aiProvider = aiProvider,
        )
    }

    override fun onCreate() {
        super.onCreate()
        WidgetRefreshScheduler.ensurePeriodicScheduled(this, intervalMinutes = 60)
    }
}
