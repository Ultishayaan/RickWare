package com.rickroll.watchdog

import android.app.job.JobParameters
import android.app.job.JobService

class WatchdogJobService : JobService() {

    override fun onStartJob(params: JobParameters?): Boolean {
        Thread {
            try {
                Provisioner(this).ensure()
            } finally {
                jobFinished(params, false)
            }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}
