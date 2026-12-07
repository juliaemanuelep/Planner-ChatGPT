package com.juliaemanuelep.plannerchatgpt

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.room.Room
import java.util.concurrent.TimeUnit

class PlannerCloudSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        if (PlannerCloud.session(applicationContext) == null) return Result.success()
        val database = Room.databaseBuilder(
            applicationContext,
            PlannerDatabase::class.java,
            "meu-planner.db"
        ).addMigrations(
            PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3,
            PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5,
            PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7,
            PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9,
            PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11,
            PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15
        ).enableMultiInstanceInvalidation().build()
        return try {
            val result = PlannerCloud.syncSafely(applicationContext, database)
            applicationContext.getSharedPreferences("planner_cloud_sync", Context.MODE_PRIVATE)
                .edit().putString("last_result", result)
                .putLong("last_sync_at", System.currentTimeMillis()).apply()
            if (result == "DOWNLOADED") {
                PlannerReminders.rescheduleAll(applicationContext, database)
            }
            Result.success()
        } catch (error: Exception) {
            Result.retry()
        } finally {
            database.close()
        }
    }
}

object PlannerCloudSyncScheduler {
    private const val PERIODIC_NAME = "planner_cloud_periodic_sync"
    private const val ONCE_NAME = "planner_cloud_sync_now"

    private fun constraints() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedule(context: Context) {
        val manager = WorkManager.getInstance(context.applicationContext)
        val periodic = PeriodicWorkRequestBuilder<PlannerCloudSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints())
            .build()
        manager.enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, periodic)
        val immediate = OneTimeWorkRequestBuilder<PlannerCloudSyncWorker>()
            .setConstraints(constraints())
            .build()
        manager.enqueueUniqueWork(ONCE_NAME, ExistingWorkPolicy.KEEP, immediate)
    }

    fun cancel(context: Context) {
        val manager = WorkManager.getInstance(context.applicationContext)
        manager.cancelUniqueWork(PERIODIC_NAME)
        manager.cancelUniqueWork(ONCE_NAME)
    }
}
