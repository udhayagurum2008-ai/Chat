package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        DedupeEntity::class,
        RelayEnvelopeEntity::class,
        OutboxEnvelopeEntity::class,
        BlockedKeyEntity::class,
        StudyNoteEntity::class,
        StatusUpdateEntity::class,
        SosAlertEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class CampusMeshDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun meshStorageDao(): MeshStorageDao
    abstract fun studyNoteDao(): StudyNoteDao
    abstract fun statusUpdateDao(): StatusUpdateDao
    abstract fun sosAlertDao(): SosAlertDao

    companion object {
        @Volatile
        private var instance: CampusMeshDatabase? = null

        fun getInstance(context: Context): CampusMeshDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    CampusMeshDatabase::class.java,
                    "campus_mesh_local.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
