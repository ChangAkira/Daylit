package com.changakira.daylit.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "media_ocr_index",
    indices = [
        Index(value = ["fingerprint"]),
        Index(value = ["mediaId"]),
        Index(value = ["hasText"])
    ]
)
data class MediaOcrRecord(
    @PrimaryKey
    val uri: String,
    val mediaId: Long,
    val fingerprint: String,
    val displayName: String,
    val fullText: String,
    val normalizedText: String,
    val hasText: Boolean,
    val indexedAt: Long = System.currentTimeMillis()
)
