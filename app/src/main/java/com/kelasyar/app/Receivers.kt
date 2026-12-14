package com.kelasyar.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getStringExtra("id")
        val c = Store.classes(ctx).firstOrNull { it.id == id }
        if (c != null) Scheduler.notifyOpen(ctx, c)
        Scheduler.scheduleAll(ctx)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Scheduler.scheduleAll(ctx)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) Scheduler.catchUp(ctx)
    }
}
