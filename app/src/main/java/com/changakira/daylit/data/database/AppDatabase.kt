package com.changakira.daylit.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.changakira.daylit.data.dao.DeletedPhotoDao
import com.changakira.daylit.data.dao.PhotoInfoDao
import com.changakira.daylit.data.dao.ReviewedPhotoDao
import com.changakira.daylit.data.model.DeletedPhotoRecord
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.ReviewedPhoto

@Database(
    entities = [PhotoInfo::class, DeletedPhotoRecord::class, ReviewedPhoto::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun photoInfoDao(): PhotoInfoDao
    abstract fun deletedPhotoDao(): DeletedPhotoDao
    abstract fun reviewedPhotoDao(): ReviewedPhotoDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photo_info ADD COLUMN isVideo INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE photo_info ADD COLUMN durationMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE photo_info ADD COLUMN mimeType TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "photos_manager_database"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
