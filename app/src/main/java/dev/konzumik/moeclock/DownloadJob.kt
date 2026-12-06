package dev.konzumik.moeclock

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import kotlin.concurrent.thread

/**
 * Downloads the digits of both slots when the widget needs them and they aren't there yet (first install, cleared
 * data, or an update from 0.1, which carried its digits inside the APK). Waits for a network, retries with backoff.
 */
class DownloadJob : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        thread(name = "moe-download") {
            val s = Settings.load(this)
            val ok = listOf(s.main, s.alt).distinct().map { Themes.download(this, it) }.all { it }
            MoeWidget.refreshAll(this)
            MoeWidget.updatePickerPreview(this)
            jobFinished(params, !ok)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val ID = 1

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(ID) != null) return
            // never take the widget down with it: without the job the app still downloads on its next start
            runCatching {
                val job = JobInfo.Builder(ID, ComponentName(context, DownloadJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                // the widget is waiting; a normal job may be deferred for hours (before Android 12, there are no
                // expedited jobs and a normal one with a network runs soon enough)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) job.setExpedited(true)
                scheduler.schedule(job.build())
            }
        }
    }
}
