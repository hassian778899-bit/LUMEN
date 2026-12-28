package com.lumen.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ExperimentEntity::class],
    version = 2,
    exportSchema = false
)
abstract class LumenDatabase : RoomDatabase() {
    abstract fun experimentDao(): ExperimentDao

    companion object {
        @Volatile
        private var INSTANCE: LumenDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE experiments ADD COLUMN objective TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE experiments ADD COLUMN hardwareRequired TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE experiments ADD COLUMN procedure TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE experiments ADD COLUMN userObservations TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE experiments ADD COLUMN outcomeStatus TEXT NOT NULL DEFAULT 'INCONCLUSIVE'")
                db.execSQL("ALTER TABLE experiments ADD COLUMN errors TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE experiments ADD COLUMN limitations TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE experiments ADD COLUMN nextRecommended TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): LumenDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LumenDatabase::class.java,
                    "lumen_lab.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
