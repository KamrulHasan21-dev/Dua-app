package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AdaptiveDuaApplication
import com.example.data.repository.UmmahSyncOutcome
import com.example.widget.WidgetUpdater

/**
 * Periodic background worker synchronizing verified duas and categories from UmmahAPI
 * into local Room storage with rate-limit retry and offline fallback.
 */
class UmmahApiSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AdaptiveDuaApplication ?: return Result.success()
        return when (val outcome = app.ummahApiRepository.syncFullCatalogIfStale()) {
            is UmmahSyncOutcome.Success -> {
                if (outcome.newlyAddedCount > 0 || outcome.updatedCount > 0) {
                    WidgetUpdater.updateAllWidgets(app)
                }
                Result.success()
            }
            is UmmahSyncOutcome.SkippedFresh -> Result.success()
            is UmmahSyncOutcome.Error -> if (outcome.isRateLimited) Result.retry() else Result.success()
        }
    }
}
