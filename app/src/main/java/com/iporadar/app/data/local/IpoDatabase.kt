package com.iporadar.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [IpoEntity::class, ScanMetaEntity::class],
    version = 1,
    exportSchema = false
)
abstract class IpoDatabase : RoomDatabase() {
    abstract fun ipoDao(): IpoDao

    companion object {
        @Volatile
        private var INSTANCE: IpoDatabase? = null

        fun getInstance(context: Context): IpoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    IpoDatabase::class.java,
                    "ipo_radar.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
