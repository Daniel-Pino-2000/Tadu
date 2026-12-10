package com.myapp.tadu.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.myapp.tadu.Graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reschedules reminders after events that clear or move them: a reboot, an app update,
 * a clock change, or a time zone change.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in RESCHEDULE_ACTIONS) return

        Log.d(TAG, "Received $action — rescheduling reminders")

        // goAsync() keeps the process alive until finish() is called. Without it the
        // system may kill the process as soon as onReceive returns, and the alarms the
        // coroutine would set are lost.
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                Graph.reminderRescheduleManager.rescheduleAll()
            } catch (e: Exception) {
                Log.e(TAG, "Error rescheduling reminders after $action", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "BootReceiver"

        private val RESCHEDULE_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}
