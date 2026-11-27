package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.HtmlToolEntity

@Database(
    entities = [HtmlToolEntity::class],
    version = 2,
    exportSchema = false
)
abstract class PocketBoxDatabase : RoomDatabase() {
    abstract fun htmlToolDao(): HtmlToolDao

    companion object {
        @Volatile
        private var INSTANCE: PocketBoxDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE html_tools ADD COLUMN allowCorsProxy INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        fun getInstance(context: Context): PocketBoxDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PocketBoxDatabase::class.java,
                    "pocketbox_tools.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
