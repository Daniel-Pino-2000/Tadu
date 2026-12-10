package com.myapp.tadu

import android.app.Application
import com.myapp.tadu.notifications.ensureReminderChannel

class TaskListApp : Application() {

    override fun onCreate() {
        super.onCreate()

        ensureReminderChannel(this)
        Graph.provide(this)
    }
}
