package com.changakira.daylit.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.changakira.daylit.data.dao.DeletedPhotoDao
import com.changakira.daylit.data.dao.MediaNoteDao
import com.changakira.daylit.data.dao.MediaOcrDao
import com.changakira.daylit.data.dao.PhotoInfoDao
import com.changakira.daylit.data.dao.PhotoReminderDao
import com.changakira.daylit.data.dao.ReviewedPhotoDao
import com.changakira.daylit.data.model.DeletedPhotoRecord
import com.changakira.daylit.data.model.MediaNote
import com.changakira.daylit.data.model.MediaOcrRecord
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoReminder
import com.changakira.daylit.data.model.ReviewedPhoto

@Database(
    entities = [
        PhotoInfo::class,
        DeletedPhotoRecord::class,
        ReviewedPhoto::class,
        MediaNote::class,
        PhotoReminder::class,
        MediaOcrRecord::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun photoInfoDao(): PhotoInfoDao
    abstract fun deletedPhotoDao(): DeletedPhotoDao
    abstract fun reviewedPhotoDao(): ReviewedPhotoDao
    abstract fun mediaNoteDao(): MediaNoteDao
    abstract fun photoReminderDao(): PhotoReminderDao
    abstract fun mediaOcrDao(): MediaOcrDao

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

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_notes` (
                        `uri` TEXT NOT NULL,
                        `mediaId` INTEGER NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`uri`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_notes_fingerprint` ON `media_notes` (`fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_notes_mediaId` ON `media_notes` (`mediaId`)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `photo_reminders` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `photoUri` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `triggerAtMillis` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `isFired` INTEGER NOT NULL,
                        `albumName` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `bucketId` INTEGER NOT NULL,
                        `isVideo` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photo_reminders_photoUri` ON `photo_reminders` (`photoUri`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_photo_reminders_triggerAtMillis` ON `photo_reminders` (`triggerAtMillis`)")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_ocr_index` (
                        `uri` TEXT NOT NULL,
                        `mediaId` INTEGER NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `fullText` TEXT NOT NULL,
                        `normalizedText` TEXT NOT NULL,
                        `hasText` INTEGER NOT NULL,
                        `indexedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`uri`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_ocr_index_fingerprint` ON `media_ocr_index` (`fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_ocr_index_mediaId` ON `media_ocr_index` (`mediaId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_ocr_index_hasText` ON `media_ocr_index` (`hasText`)")
            }
        }

        // v6 -> v7：升级为 PP-OCRv5 + 短边保真长图切片引擎，清空旧引擎残留缓存以便重新高精度识别
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DELETE FROM `media_ocr_index`")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "photos_manager_database"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
