package com.changakira.daylit.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.changakira.daylit.data.repository.MediaOcrRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.util.OcrPlatformEngine
import com.changakira.daylit.util.PermissionHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * 充电闲时低负载后台文字索引补全 Worker：
 * - 严格受 `requiresCharging = true` + `requiresBatteryNotLow = true` 约束；
 * - 单线程逐张降采样识别，每张之间主动让出 45ms，拔掉充电器或取消开关时立即停止。
 */
class OcrChargingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!OcrPlatformEngine.isSupported) return Result.success()
        val ctx = applicationContext
        if (!PermissionHelper.hasStoragePermission(ctx)) return Result.success()

        val prefs = PreferencesRepository(ctx)
        if (!prefs.ocrChargingAutoEnabled.first()) return Result.success()

        val photoRepo = PhotoRepository(ctx)
        val ocrRepo = MediaOcrRepository(ctx)
        val allCandidates = photoRepo.getAllPhotosFromAlbums(emptySet())
        if (allCandidates.isEmpty()) return Result.success()

        val indexedSet = ocrRepo.getAllIndexedUris()
        val pending = allCandidates.filter { it.uri !in indexedSet }
        if (pending.isEmpty()) return Result.success()

        var processed = 0
        for (photo in pending.take(MAX_BATCH_PER_RUN)) {
            if (isStopped || !prefs.ocrChargingAutoEnabled.first()) {
                break
            }
            runCatching {
                ocrRepo.recognizeAndIndex(photo, forceRefresh = false)
            }.onFailure { e ->
                Log.w(TAG, "充电后台 OCR 跳过异常项: ${photo.uri}", e)
            }
            processed++
            delay(45L)
        }
        Log.d(TAG, "充电闲时 OCR 完成本批: $processed / ${pending.size}")
        return Result.success()
    }

    companion object {
        private const val TAG = "OcrChargingWorker"
        private const val PERIODIC_WORK_NAME = "daylit_ocr_charging_periodic"
        private const val IMMEDIATE_CHARGING_WORK_NAME = "daylit_ocr_charging_once"
        private const val MAX_BATCH_PER_RUN = 350

        fun syncSchedule(context: Context, enabled: Boolean) {
            if (!OcrPlatformEngine.isSupported) return
            val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
            if (!enabled) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                wm.cancelUniqueWork(IMMEDIATE_CHARGING_WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiresCharging(true)
                .setRequiresBatteryNotLow(true)
                .build()

            val periodic = PeriodicWorkRequestBuilder<OcrChargingWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                periodic
            )

            val onceWhenPlugged = OneTimeWorkRequestBuilder<OcrChargingWorker>()
                .setConstraints(constraints)
                .build()
            wm.enqueueUniqueWork(
                IMMEDIATE_CHARGING_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                onceWhenPlugged
            )
        }
    }
}
