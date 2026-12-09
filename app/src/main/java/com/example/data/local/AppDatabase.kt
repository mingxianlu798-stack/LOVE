package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        EpisodeMessageEntity::class,
        MemoryNeuronEntity::class,
        SynapseEdgeEntity::class,
        DiaryEntryEntity::class,
        RelationshipTraitEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun episodeMessageDao(): EpisodeMessageDao
    abstract fun memoryNeuronDao(): MemoryNeuronDao
    abstract fun synapseEdgeDao(): SynapseEdgeDao
    abstract fun diaryEntryDao(): DiaryEntryDao
    abstract fun relationshipTraitDao(): RelationshipTraitDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * 无损升级 v1 -> v2：
         * 为对话与日记补充可选的「内心思考过程」列，完整保留手机上已有聊天记录与回忆。
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE episode_messages ADD COLUMN reasoningContent TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE diary_entries ADD COLUMN reasoningContent TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "aiqing_shiji.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
