package com.rickroll.watchdog

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context

object WatchdogScheduler {

    private const val JOB_ID = 4711

    fun schedule(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        if (scheduler.getPendingJob(JOB_ID) != null) return
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, WatchdogJobService::class.java))
            .setPersisted(true)
            .setPeriodic(15 * 60 * 1000L)
            .build()
        scheduler.schedule(job)
    }
}
