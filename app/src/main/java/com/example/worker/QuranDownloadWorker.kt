package com.example.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.AdaptiveDuaApplication

/**
 * Resumable WorkManager worker that downloads all missing Quran surahs on unmetered networks.
 * Emits progress via setProgress() for the Quran tab UI.
 */
class QuranDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AdaptiveDuaApplication ?: return Result.failure()
        return try {
            app.quranRepository.downloadMissingSurahs(
                shouldStop = { isStopped },
                onProgress = { completed, total, currentSurah ->
                    setProgress(
                        workDataOf(
                            KEY_COMPLETED to completed,
                            KEY_TOTAL to total,
                            KEY_CURRENT_SURAH to currentSurah,
                        ),
                    )
                },
            )
            Result.success(
                workDataOf(
                    KEY_COMPLETED to com.example.data.repository.QuranRepository.TOTAL_SURAHS,
                    KEY_TOTAL to com.example.data.repository.QuranRepository.TOTAL_SURAHS,
                ),
            )
        } catch (e: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure(
                workDataOf(KEY_ERROR to (e.message ?: "ডাউনলোড ব্যর্থ হয়েছে")),
            )
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "quran_full_download"
        const val KEY_COMPLETED = "completed"
        const val KEY_TOTAL = "total"
        const val KEY_CURRENT_SURAH = "current_surah"
        const val KEY_ERROR = "error"

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .build()
            val request = OneTimeWorkRequestBuilder<QuranDownloadWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    request,
                )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
