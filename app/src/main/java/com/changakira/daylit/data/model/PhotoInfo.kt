package com.changakira.daylit.data.model

import android.net.Uri
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Locale

@Entity(tableName = "photo_info")
data class PhotoInfo(
    @PrimaryKey
    val uri: String,
    val albumName: String,
    val dateAdded: Long,
    val dateModified: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    val displayName: String,
    @ColumnInfo(defaultValue = "-1")
    val bucketId: Long = -1L,
    @ColumnInfo(defaultValue = "0")
    val isVideo: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val durationMs: Long = 0L,
    @ColumnInfo(defaultValue = "''")
    val mimeType: String = ""
) {
    fun toUri(): Uri = Uri.parse(uri)

    companion object {
        fun formatDuration(durationMs: Long): String {
            val totalSeconds = (durationMs.coerceAtLeast(0L) + 500L) / 1000L
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%d:%02d", minutes, seconds)
            }
        }
    }
}
