package com.firmwarejourney.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.firmwarejourney.app.data.local.dao.CompletionEventDao
import com.firmwarejourney.app.data.local.dao.DayDao
import com.firmwarejourney.app.data.local.dao.ModuleDao
import com.firmwarejourney.app.data.local.dao.QueueStateDao
import com.firmwarejourney.app.data.local.dao.TaskDao
import com.firmwarejourney.app.data.local.entity.CompletionEventEntity
import com.firmwarejourney.app.data.local.entity.ModuleDayEntity
import com.firmwarejourney.app.data.local.entity.ModuleEntity
import com.firmwarejourney.app.data.local.entity.ModuleTaskEntity
import com.firmwarejourney.app.data.local.entity.QueueStateEntity

@Database(
    entities = [
        ModuleEntity::class,
        ModuleDayEntity::class,
        ModuleTaskEntity::class,
        QueueStateEntity::class,
        CompletionEventEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class FirmwareJourneyDatabase : RoomDatabase() {

    abstract fun moduleDao(): ModuleDao
    abstract fun dayDao(): DayDao
    abstract fun taskDao(): TaskDao
    abstract fun queueStateDao(): QueueStateDao
    abstract fun completionEventDao(): CompletionEventDao

    companion object {
        private const val DB_NAME = "firmware_journey.db"

        @Volatile
        private var INSTANCE: FirmwareJourneyDatabase? = null

        fun getInstance(context: Context): FirmwareJourneyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FirmwareJourneyDatabase::class.java,
                    DB_NAME
                ).build().also { INSTANCE = it }
            }
        }
    }
}
