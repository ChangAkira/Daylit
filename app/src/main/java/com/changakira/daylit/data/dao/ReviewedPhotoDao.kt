package com.changakira.daylit.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ReviewedPhotoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: com.changakira.daylit.data.model.ReviewedPhoto)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<com.changakira.daylit.data.model.ReviewedPhoto>)

    @Query("SELECT uri FROM reviewed_photos")
    suspend fun getReviewedUris(): List<String>

    @Query("SELECT COUNT(*) FROM reviewed_photos WHERE uri = :uri")
    suspend fun countByUri(uri: String): Int

    @Query("DELETE FROM reviewed_photos WHERE uri IN (:uris)")
    suspend fun delete(uris: List<String>)

    @Query("DELETE FROM reviewed_photos")
    suspend fun deleteAll()
}
