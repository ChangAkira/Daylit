package com.changakira.daylit.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.Locale

@Entity(
    tableName = "media_notes",
    indices = [
        Index(value = ["fingerprint"]),
        Index(value = ["mediaId"])
    ]
)
data class MediaNote(
    @PrimaryKey
    val uri: String,
    val mediaId: Long,
    val fingerprint: String,
    val displayName: String,
    val note: String,
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        /**
         * 生成不依赖修改时间戳的稳定媒体内容指纹：
         * 即使文件因跨目录复制+删除生成了新 URI 与新时间戳，其字节大小、媒体尺寸/时长与文件名仍可精准自愈重绑。
         */
        fun buildFingerprint(photo: PhotoInfo): String {
            val spec = buildSizeSpecSignature(photo)
            val cleanName = photo.displayName.trim().lowercase(Locale.ROOT)
            return "${spec}_$cleanName"
        }

        /**
         * 次级无文件名尺寸签名：当文件不仅变更了 URI 还因重名自动追加了 `(1)` 后缀时，仍可在文件大小有效时辅助匹配。
         */
        fun buildSizeSpecSignature(photo: PhotoInfo): String {
            val mediaTag = if (photo.isVideo) {
                "V_${photo.durationMs}"
            } else {
                "I_${photo.width}x${photo.height}"
            }
            return "${photo.size}_$mediaTag"
        }

        fun extractSizeSpecFromFingerprint(fingerprint: String): String? {
            val u1 = fingerprint.indexOf('_')
            if (u1 <= 0) return null
            val u2 = fingerprint.indexOf('_', u1 + 1)
            if (u2 <= u1) return null
            val u3 = fingerprint.indexOf('_', u2 + 1)
            if (u3 <= u2) return null
            return fingerprint.substring(0, u3)
        }
    }
}
