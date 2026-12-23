package com.windclicker

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime

object Reminder {
    const val ACTION_REMIND = "com.windclicker.REMIND"
    const val NAME = "Mela"
    private const val MESSAGE = "Melins hai fatto le domande? 😂 Love you ❤️"
    private const val CHANNEL_ID = "reminder"
    private val DAYS = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
    private val TIME: LocalTime = LocalTime.of(23, 0)

    fun nextTrigger(now: ZonedDateTime): ZonedDateTime =
        generateSequence(now.with(TIME)) { it.plusDays(1).with(TIME) }
            .first { it.isAfter(now) && it.dayOfWeek in DAYS }

    private fun alarm(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    // Only one alarm is ever pending: each delivery (or reboot) schedules the next one.
    fun sync(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val pending = alarm(context)
        if (!Prefs(context).reminderEnabled) {
            alarmManager.cancel(pending)
            return
        }
        val at = nextTrigger(ZonedDateTime.now()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    fun show(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Promemoria", NotificationManager.IMPORTANCE_HIGH),
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_heart)
            .setContentTitle(MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        manager.notify(1, notification)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Reminder.ACTION_REMIND && Prefs(context).reminderEnabled) Reminder.show(context)
        Reminder.sync(context)
    }
}
