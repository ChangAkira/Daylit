package com.changakira.daylit.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "photo_reminders",
    indices = [
        Index(value = ["photoUri"]),
        Index(value = ["triggerAtMillis"])
    ]
)
data class PhotoReminder(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val photoUri: String,
    val title: String = "",
    val note: String = "",
    val triggerAtMillis: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val isFired: Boolean = false,
    val albumName: String = "",
    val displayName: String = "",
    val bucketId: Long = -1L,
    val isVideo: Boolean = false
)
