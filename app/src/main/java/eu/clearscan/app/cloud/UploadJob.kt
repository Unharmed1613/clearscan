package eu.clearscan.app.cloud

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import eu.clearscan.app.graph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Android stops a running job when it is scheduled anew, which would cut an upload short. So a wish that comes in
 * during a run becomes another turn of that run.
 */
class Turns {
    private var running: Any? = null
    private var again = false

    /** False: the job that is running takes care of it. */
    @Synchronized fun maySchedule(): Boolean {
        if (running == null) return true
        again = true
        return false
    }

    @Synchronized fun begin(job: Any) { running = job; again = false }

    /** Whether [job] is to go on after a turn with this [result]. If not, it has ended. */
    @Synchronized fun another(job: Any, result: RunResult): Boolean {
        if (running !== job) return false
        val goOn = again && result == RunResult.DONE
        again = false
        if (!goOn) running = null
        return goOn
    }

    /** Whatever is running ends soon. Android says so only later, too late for a job that is scheduled right away. */
    @Synchronized fun cancel() { running = null; again = false }

    /** Does nothing if another job is running by now. */
    @Synchronized fun end(job: Any) { if (running === job) { running = null; again = false } }
}

/** Uploads once there is a network, also when the app has long been closed. */
class UploadJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        turns.begin(params)
        work = graph.scope.launch {
            var result = RunResult.LATER
            try {
                do {
                    result = RunResult.LATER
                    result = graph.cloud.run()
                } while (turns.another(params, result))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Whatever it was, the scan is still there and Android tries again.
            } finally {
                turns.end(params)
            }
            jobFinished(params, result == RunResult.LATER)
        }
        return true
    }

    /** True: Android tries again later. */
    override fun onStopJob(params: JobParameters): Boolean {
        turns.end(params)
        work?.cancel()
        return true
    }

    companion object {
        private const val ID = 1
        private const val RETRY_MILLIS = 30_000L
        private val turns = Turns()

        private fun scheduler(context: Context) = context.getSystemService(JobScheduler::class.java)

        fun jobInfo(context: Context, onlyWifi: Boolean): JobInfo = JobInfo.Builder(ID, ComponentName(context, UploadJob::class.java))
            .setRequiredNetworkType(if (onlyWifi) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
            .setBackoffCriteria(RETRY_MILLIS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .setPersisted(true)
            .build()

        fun schedule(context: Context, onlyWifi: Boolean) {
            if (turns.maySchedule()) scheduler(context).schedule(jobInfo(context, onlyWifi))
        }

        fun cancel(context: Context) {
            turns.cancel()
            scheduler(context).cancel(ID)
        }
    }
}
