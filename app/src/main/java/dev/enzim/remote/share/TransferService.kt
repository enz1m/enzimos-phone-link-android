package dev.enzim.remote.share

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import dev.enzim.remote.R
import dev.enzim.remote.connection.ConnectionManager

/**
 * Keeps the process and its computer links alive while files transfer, so
 * leaving the app does not cut a transfer (Android blocks background network).
 */
class TransferService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = Notification.Builder(this, TransferNotifications.CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_transfer)
            .setContentTitle(getString(R.string.transfers_running))
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        } catch (error: Exception) {
            Log.w(TAG, "Could not keep transfers in the foreground: ${error.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        running = this
        if (jobs.isEmpty()) stopSelf()
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        abort(this)
        stopSelf()
    }

    override fun onDestroy() {
        if (running === this) running = null
        super.onDestroy()
    }

    /** State is only touched on the main thread. */
    companion object {
        private const val TAG = "TransferService"
        private const val NOTIFICATION_ID = 7401
        private val main = android.os.Handler(android.os.Looper.getMainLooper())
        private val jobs = mutableSetOf<Job>()
        private var running: TransferService? = null

        private fun abort(context: Context) {
            running = null
            val reason = context.getString(R.string.transfer_interrupted)
            jobs.toList().forEach { it.cancel(kotlinx.coroutines.CancellationException(reason)) }
        }

        suspend fun hold(context: Context) {
            val job = currentCoroutineContext().job
            withContext(Dispatchers.Main.immediate) {
                val first = jobs.isEmpty()
                jobs.add(job)
                job.invokeOnCompletion { main.post { release(context, job) } }
                if (first) {
                    ConnectionManager.get(context).acquireLease()
                    runCatching {
                        context.startForegroundService(Intent(context, TransferService::class.java))
                    }.onFailure { Log.w(TAG, "Continuing without foreground service: ${it.message}") }
                }
            }
        }

        private fun release(context: Context, job: Job) {
            if (!jobs.remove(job) || jobs.isNotEmpty()) return
            ConnectionManager.get(context).releaseLease()
            running?.stopSelf()
            running = null
        }
    }
}
