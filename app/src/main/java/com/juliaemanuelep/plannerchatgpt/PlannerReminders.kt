package com.juliaemanuelep.plannerchatgpt

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

object PlannerReminders {
    const val CHANNEL_ID = "planner_reminders"

    fun schedule(context: Context, id: Long, title: String, message: String, atMillis: Long) {
        if (atMillis <= System.currentTimeMillis()) {
            cancel(context, id)
            return
        }
        createChannel(context)
        val intent = Intent(context, PlannerReminderReceiver::class.java).apply {
            putExtra("title", title)
            putExtra("message", message)
        }
        val pending = PendingIntent.getBroadcast(
            context, id.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarm.canScheduleExactAlarms()) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
        } else {
            alarm.set(AlarmManager.RTC_WAKEUP, atMillis, pending)
        }
    }

    suspend fun rescheduleAll(context: Context, database: PlannerDatabase) {
        val tasks = database.taskDao().allTasks()
        val events = database.eventDao().allEvents()
        tasks.forEach { cancel(context, it.id) }
        events.forEach { cancel(context, 1_000_000L + it.id) }
        tasks.filter { !it.completed && it.reminderAt != null }.forEach { task ->
            schedule(context, task.id, task.title, "Lembrete de tarefa", task.reminderAt!!)
        }
        events.filter { it.reminderMinutes > 0 }.forEach { event ->
            runCatching {
                val eventAt = java.time.LocalDateTime.of(
                    LocalDate.parse(event.date), LocalTime.parse(event.startTime)
                ).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                schedule(
                    context, 1_000_000L + event.id, event.title,
                    "Seu compromisso começa em ${event.reminderMinutes} minutos.",
                    eventAt - event.reminderMinutes * 60_000L
                )
            }
        }
    }

    fun cancel(context: Context, id: Long) {
        val intent = Intent(context, PlannerReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context, id.toInt(), intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
            pending.cancel()
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Lembretes do Planner", NotificationManager.IMPORTANCE_HIGH)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}

class PlannerReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val db = Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
                        .addMigrations(
                            PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3,
                            PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5,
                            PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7,
                            PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9,
                            PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11,
                            PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14
                        ).enableMultiInstanceInvalidation().build()
                    PlannerReminders.rescheduleAll(context, db)
                    db.close()
                } finally {
                    pending.finish()
                }
            }
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPending = PendingIntent.getActivity(
            context, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(context, PlannerReminders.CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
        }.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(intent.getStringExtra("title") ?: "Meu Planner")
            .setContentText(intent.getStringExtra("message") ?: "Você tem um lembrete.")
            .setContentIntent(openAppPending)
            .setAutoCancel(true)
            .build()
        manager.notify(System.currentTimeMillis().toInt(), notification)
    }
}
