package com.jarvis.pad6.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.jarvis.pad6.JarvisApp
import com.jarvis.pad6.MainActivity
import com.jarvis.pad6.R
import com.jarvis.pad6.ai.MultiAiRouter
import com.jarvis.pad6.model.AiProvider
import java.util.concurrent.TimeUnit

class JarvisWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as? JarvisApp)?.container ?: return Result.success()
        val taskId = inputData.getLong(KEY_TASK_ID, -1L)
        val tasks = container.database.getTasks().filter {
            if (taskId > 0) it.id == taskId else it.isEnabled
        }
        if (tasks.isEmpty()) return Result.success()

        tasks.forEach { task ->
            val provider = AiProvider.fromId(task.providerId)
            val cred = container.buildCredential(provider)
            val output = if (cred != null) {
                val system = MultiAiRouter.buildSystemPrompt(
                    userName = container.settings.userName,
                    memories = container.database.getMemories(),
                    includeMemories = container.settings.includeMemoriesInPrompts
                )
                val res = container.apiClient.sendSingle(
                    cred = cred,
                    prompt = task.prompt,
                    systemPrompt = system,
                    history = emptyList()
                )
                res.text
            } else {
                "Task \"${task.name}\" fired (Portal Mode). Tap to open ${provider.shortName} with your prompt ready, or add an API key in Power Mode for fully unattended answers."
            }

            container.database.upsertTask(
                task.copy(
                    lastRunAt = System.currentTimeMillis(),
                    lastResult = output.take(1500)
                )
            )
            container.database.addLog("TASK", "${task.name}: ${output.take(120)}")
            postAlertNotification(applicationContext, task.id.toInt(), task.name, output.take(260))
        }

        container.refreshStateFromDb()
        return Result.success()
    }

    private fun postAlertNotification(context: Context, id: Int, title: String, body: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.channel_alerts),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_alerts_desc)
        }
        nm.createNotificationChannel(channel)

        val openIntent = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_jarvis)
            .setContentTitle("JARVIS • $title")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setColor(0xFF00E5FF.toInt())
            .build()

        runCatching { nm.notify(2000 + id, notif) }
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
        const val CHANNEL_ALERTS = "jarvis_agent_alerts"

        fun schedulePeriodicTask(context: Context, taskId: Long, intervalMinutes: Int) {
            val mins = intervalMinutes.coerceAtLeast(15).toLong()
            val req = PeriodicWorkRequestBuilder<JarvisWorker>(mins, TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_TASK_ID to taskId))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "jarvis_task_$taskId",
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }

        fun cancelTask(context: Context, taskId: Long) {
            WorkManager.getInstance(context).cancelUniqueWork("jarvis_task_$taskId")
        }

        fun runTaskNow(context: Context, taskId: Long) {
            val req = OneTimeWorkRequestBuilder<JarvisWorker>()
                .setInputData(workDataOf(KEY_TASK_ID to taskId))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "jarvis_task_now_$taskId",
                ExistingWorkPolicy.REPLACE,
                req
            )
        }
    }
}
