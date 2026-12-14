package com.kelasyar.app

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object Scheduler {
    private const val CHANNEL = "class_open"
    private const val CHANNEL_QUIET = "class_open_quiet"

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)

    /** Next moment (ms) this class should open (start minus lead), or null. */
    fun nextOpen(c: ClassItem, now: Calendar = Calendar.getInstance()): Long? {
        val (h, m) = Times.parse(c.start)
        for (i in 0..7) {
            val d = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }
            if (!c.days.contains(d.get(Calendar.DAY_OF_WEEK))) continue
            d.set(Calendar.HOUR_OF_DAY, h)
            d.set(Calendar.MINUTE, m)
            d.set(Calendar.SECOND, 0)
            d.set(Calendar.MILLISECOND, 0)
            val t = d.timeInMillis - c.lead * 60_000L
            if (t > now.timeInMillis) return t
        }
        return null
    }

    private fun alarmIntent(ctx: Context, id: String): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java)
            .setAction("com.kelasyar.app.OPEN_$id")
            .putExtra("id", id)
        return PendingIntent.getBroadcast(
            ctx, id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** One exact alarm per class. setAlarmClock keeps firing in Doze and needs no extra permission. */
    fun scheduleAll(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val show = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        for (c in Store.classes(ctx)) {
            val t = nextOpen(c)
            if (t == null) {
                am.cancel(alarmIntent(ctx, c.id))
            } else {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(t, show), alarmIntent(ctx, c.id))
            }
        }
    }

    fun cancel(ctx: Context, id: String) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(alarmIntent(ctx, id))
    }

    /** After a reboot: if we are inside the opening window (up to 20 minutes late), open now. */
    fun catchUp(ctx: Context) {
        val now = Calendar.getInstance()
        for (c in Store.classes(ctx)) {
            if (!c.days.contains(now.get(Calendar.DAY_OF_WEEK))) continue
            val (h, m) = Times.parse(c.start)
            val open = (now.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis - c.lead * 60_000L
            val diff = now.timeInMillis - open
            if (diff in 0..(20 * 60_000L) && Store.lastOpened(ctx, c.id) != today()) notifyOpen(ctx, c)
        }
    }

    private fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, ctx.getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH)
            ch.enableVibration(true)
            ch.lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(CHANNEL_QUIET) == null) {
            val ch = NotificationChannel(CHANNEL_QUIET, ctx.getString(R.string.channel_quiet), NotificationManager.IMPORTANCE_HIGH)
            ch.enableVibration(false)
            ch.lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            nm.createNotificationChannel(ch)
        }
    }

    /** Loud heads-up / full-screen notification; one tap opens the class. Also tries to open it directly. */
    @SuppressLint("MissingPermission")
    fun notifyOpen(base: Context, c: ClassItem) {
        val ctx = Lang.wrap(base) // strings in the language chosen inside the app
        ensureChannels(ctx)
        val open = Intent(ctx, ClassActivity::class.java)
            .putExtra("id", c.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            ctx, c.id.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, if (Prefs.vibrate(ctx)) CHANNEL else CHANNEL_QUIET)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(ctx.getString(R.string.notif_title, c.name))
            .setContentText(ctx.getString(R.string.notif_text))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (allowed) NotificationManagerCompat.from(ctx).notify(c.id.hashCode(), n)
        try { ctx.startActivity(open) } catch (e: Exception) { /* Android may block background starts; the notification still works */ }
        Store.setLastOpened(ctx, c.id, today())
    }
}
