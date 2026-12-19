package com.example.syllabustrack.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SubjectEntity::class,
        ChapterEntity::class,
        TopicEntity::class,
        SubTopicEntity::class,
        RevisionTaskEntity::class,
        TargetEntity::class,
        PointTransactionEntity::class,
        RewardEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SyllabusDatabase : RoomDatabase() {
    abstract fun dao(): SyllabusDao

    companion object {
        @Volatile
        private var INSTANCE: SyllabusDatabase? = null

        fun get(context: Context): SyllabusDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SyllabusDatabase::class.java,
                    "syllabus_track.db"
                ).build().also { INSTANCE = it }
            }
    }
}
