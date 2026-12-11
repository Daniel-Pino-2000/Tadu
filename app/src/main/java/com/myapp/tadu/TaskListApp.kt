package com.myapp.tadu

import android.app.Application
import com.myapp.tadu.notifications.ensureReminderChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TaskListApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        ensureReminderChannel(this)
        Graph.provide(this)

        // Rewrites deadlines that older versions stored as display text. It runs before
        // the first screen reads Room, and a mixed-format table still renders safely.
        appScope.launch { Graph.taskRepository.normalizeStoredDeadlines() }
    }
}
