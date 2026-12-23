package com.changakira.daylit.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.changakira.daylit.data.model.MediaNote
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaNoteDao {
    @Query("SELECT * FROM media_notes ORDER BY updatedAt DESC")
    fun observeAllNotes(): Flow<List<MediaNote>>

    @Query("SELECT * FROM media_notes ORDER BY updatedAt DESC")
    suspend fun getAllNotes(): List<MediaNote>

    @Query("SELECT * FROM media_notes WHERE uri = :uri LIMIT 1")
    suspend fun getNoteByUri(uri: String): MediaNote?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: MediaNote)

    @Query("DELETE FROM media_notes WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM media_notes WHERE uri IN (:uris)")
    suspend fun deleteByUris(uris: List<String>)
}
