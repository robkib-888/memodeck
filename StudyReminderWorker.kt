package com.memodeck.flashcards.worker

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.memodeck.flashcards.MainActivity
import com.memodeck.flashcards.data.db.MemoDeckDatabase
import com.memodeck.flashcards.domain.Stats
import com.memodeck.flashcards.util.TimeUtils

class StudyReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return Result.success()

        val now = System.currentTimeMillis()
        val eod = TimeUtils.endOfDay(now)
        val due = MemoDeckDatabase.get(ctx).cardDao().all().count { Stats.isDue(it, now, eod) }
        if (due == 0) return Result.success()

        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "Study reminders", NotificationManager.IMPORTANCE_DEFAULT)
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val pi = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Time to study")
            .setContentText("$due cards are waiting for you")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(1001, n)
        return Result.success()
    }

    companion object {
        const val CHANNEL = "study_reminders"
    }
}
