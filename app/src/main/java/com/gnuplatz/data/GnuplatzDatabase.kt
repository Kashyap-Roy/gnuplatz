package com.gnuplatz.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [ScriptEntity::class], version = 1, exportSchema = false)
abstract class GnuplatzDatabase : RoomDatabase() {
    abstract fun scriptDao(): ScriptDao

    companion object {
        private const val DATABASE_NAME = "gnuplatz.db"

        @Volatile
        private var instance: GnuplatzDatabase? = null

        fun getInstance(context: Context): GnuplatzDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GnuplatzDatabase::class.java,
                    DATABASE_NAME,
                ).build().also { instance = it }
            }
        }
    }
}
