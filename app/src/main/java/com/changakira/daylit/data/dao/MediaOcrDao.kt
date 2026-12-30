package com.changakira.daylit.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.changakira.daylit.data.model.MediaOcrRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaOcrDao {
    @Query("SELECT * FROM media_ocr_index")
    fun observeAll(): Flow<List<MediaOcrRecord>>

    @Query("SELECT * FROM media_ocr_index")
    suspend fun getAll(): List<MediaOcrRecord>

    @Query("SELECT uri FROM media_ocr_index")
    suspend fun getAllIndexedUris(): List<String>

    @Query("SELECT COUNT(*) FROM media_ocr_index")
    fun observeIndexedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM media_ocr_index WHERE hasText = 1")
    fun observeWithTextCount(): Flow<Int>

    @Query("SELECT * FROM media_ocr_index WHERE hasText = 1 ORDER BY indexedAt DESC")
    suspend fun getAllWithText(): List<MediaOcrRecord>

    @Query("SELECT * FROM media_ocr_index WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): MediaOcrRecord?

    @Query("SELECT * FROM media_ocr_index WHERE hasText = 1 AND normalizedText LIKE '%' || :lowerToken || '%' ORDER BY indexedAt DESC")
    suspend fun searchSubstring(lowerToken: String): List<MediaOcrRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: MediaOcrRecord)

    @Query("DELETE FROM media_ocr_index WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM media_ocr_index WHERE uri IN (:uris)")
    suspend fun deleteByUris(uris: List<String>)
}
