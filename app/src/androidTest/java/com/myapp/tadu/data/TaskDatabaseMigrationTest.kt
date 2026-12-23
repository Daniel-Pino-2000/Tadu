package com.myapp.tadu.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Upgrades a database written by the first release and checks that no task is lost. */
@RunWith(AndroidJUnit4::class)
class TaskDatabaseMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        context.deleteDatabase(DB_NAME)
    }

    @Test
    fun tasksSurviveTheUpgradeFromVersionOne() {
        context.deleteDatabase(DB_NAME)
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(DB_NAME).apply { parentFile?.mkdirs() }, null)
            .use { db ->
                db.execSQL(CREATE_VERSION_1)
                db.execSQL(
                    "INSERT INTO `task-table` VALUES " +
                        "(7, 'Pay rent', '', 1000, '', '1', 'Nov 21 2026', 0, NULL, 0, NULL, 'Home', NULL, NULL)"
                )
                db.version = 1
            }

        val database = Room.databaseBuilder(context, TaskDatabase::class.java, DB_NAME)
            .addMigrations(
                TaskDatabase.MIGRATION_1_2,
                TaskDatabase.MIGRATION_2_3,
                TaskDatabase.MIGRATION_3_4,
            )
            .build()
        val task = runBlocking { database.taskDao().getAllTasksOnce().single() }
        database.close()

        assertEquals("Pay rent", task.title)
        assertEquals("Nov 21 2026", task.deadline)
        assertEquals("Home", task.label)
        assertEquals(0L, task.updatedAt)
        assertNull(task.cloudVersion)
    }

    private companion object {
        const val DB_NAME = "migration-test.db"

        // Copied from app/schemas/com.myapp.tadu.data.TaskDatabase/1.json.
        val CREATE_VERSION_1 =
            """
            CREATE TABLE IF NOT EXISTS `task-table` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT
            NULL, `task-title` TEXT NOT NULL, `task-description` TEXT NOT NULL, `task-date` INTEGER
            NOT NULL, `task-address` TEXT NOT NULL, `task-priority` TEXT NOT NULL, `task-deadline`
            TEXT NOT NULL, `task-deleted` INTEGER NOT NULL, `task-deletion-date` INTEGER,
            `task-completed` INTEGER NOT NULL, `task-completion-date` INTEGER, `task-label` TEXT NOT
            NULL, `task-reminder-time` INTEGER, `task-reminder-text` TEXT)
            """.trimIndent()
    }
}
