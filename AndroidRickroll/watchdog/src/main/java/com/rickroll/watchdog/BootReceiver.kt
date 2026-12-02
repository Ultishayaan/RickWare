package com.rickroll.watchdog

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        WatchdogScheduler.schedule(context)
        val pending = goAsync()
        Thread {
            try {
                Provisioner(context).ensure()
            } finally {
                pending.finish()
            }
        }.start()
    }
}
