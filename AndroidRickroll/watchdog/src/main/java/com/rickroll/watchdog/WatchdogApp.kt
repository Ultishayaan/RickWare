package com.rickroll.watchdog

import android.app.Application

class WatchdogApp : Application() {

    override fun onCreate() {
        super.onCreate()
        WatchdogScheduler.schedule(this)
        Thread { Provisioner(this).ensure() }.start()
    }
}
