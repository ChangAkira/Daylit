package com.changakira.daylit.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.changakira.daylit.data.model.PhotoReminder
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoReminderDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: PhotoReminder): Long

    @Update
    suspend fun update(reminder: PhotoReminder)

    @Query("SELECT * FROM photo_reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PhotoReminder?

    @Query("SELECT * FROM photo_reminders WHERE photoUri = :uri AND isFired = 0 ORDER BY triggerAtMillis ASC LIMIT 1")
    suspend fun getActiveByUri(uri: String): PhotoReminder?

    @Query("SELECT * FROM photo_reminders WHERE isFired = 0 ORDER BY triggerAtMillis ASC")
    suspend fun getAllPending(): List<PhotoReminder>

    @Query("SELECT * FROM photo_reminders WHERE photoUri IN (:uris)")
    suspend fun getByUris(uris: List<String>): List<PhotoReminder>

    @Query("SELECT * FROM photo_reminders WHERE isFired = 0 ORDER BY triggerAtMillis ASC")
    fun observeAllPending(): Flow<List<PhotoReminder>>

    @Query("UPDATE photo_reminders SET isFired = 1 WHERE id = :id")
    suspend fun markFired(id: Long)

    @Query("DELETE FROM photo_reminders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM photo_reminders WHERE photoUri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM photo_reminders WHERE photoUri IN (:uris)")
    suspend fun deleteByUris(uris: List<String>)

    @Query("UPDATE photo_reminders SET photoUri = :newUri, albumName = COALESCE(:newAlbumName, albumName) WHERE photoUri = :oldUri")
    suspend fun migrateUri(oldUri: String, newUri: String, newAlbumName: String?)
}
