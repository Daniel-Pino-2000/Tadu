package com.myapp.tadu.data

import androidx.room.RoomDatabase
import androidx.room.Database
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Task::class],
    version = 4,
    exportSchema = true,
)
abstract class TaskDatabase : RoomDatabase() {
    abstract fun taskDao() : TaskDao

    companion object {
        /**
         * Adds the per-user owner column.
         *
         * A row written by an older version has no owner, so it keeps an empty value until
         * the signed-in user claims it ([TaskRepository.claimLegacyTasks]).
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `task-table` ADD COLUMN `task-owner` TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        /**
         * Adds the last-write time used by the pull merge. A row written by an older
         * version gets `0`, so the first pull treats it as the oldest copy.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `task-table` ADD COLUMN `task-updated-at` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        /**
         * Adds the last write time confirmed in the cloud. Existing rows start as `null`,
         * "not confirmed", so the first pull uploads or matches them and deletes nothing.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `task-table` ADD COLUMN `task-cloud-version` INTEGER")
            }
        }
    }
}
