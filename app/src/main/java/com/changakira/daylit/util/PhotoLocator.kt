package com.changakira.daylit.util

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.ui.gallery.GalleryBrowserActivity

/**
 * 定位并在系统相册中尽量直接打开到该照片「所在相册」中的位置。
 */
object PhotoLocator {
    private const val TAG = "PhotoLocator"

    private val PREFERRED_GALLERY_PACKAGES = listOf(
        "com.hihonor.photos",
        "com.huawei.photos",
        "com.miui.gallery",
        "com.coloros.gallery3d",
        "com.oneplus.gallery",
        "com.vivo.gallery",
        "com.sec.android.gallery3d",
        "com.google.android.apps.photos",
        "com.android.gallery3d",
        "com.sonyericsson.album",
        "com.motorola.MotGallery2"
    )

    internal fun isValidBucketId(bucketId: Long): Boolean {
        // Android MediaStore 的 BUCKET_ID 是目录路径的 32 位哈希，可能为负数；
        // 仅 0L 与 -1L（内部缺省哨兵）代表未知。
        return bucketId != 0L && bucketId != -1L
    }

    internal fun pickBestGalleryPackage(
        candidatePackages: List<String>,
        systemPackages: Set<String>,
        selfPackage: String
    ): String? {
        val valid = candidatePackages.filter { it.isNotBlank() && it != selfPackage }
        for (preferred in PREFERRED_GALLERY_PACKAGES) {
            if (preferred in valid) return preferred
        }
        return valid.firstOrNull { it in systemPackages }
    }

    /**
     * 构造附带相册上下文参数（bucketId / media-set-path / album_name / album_path 等）的定位参数映射，
     * 让支持相册定位的系统图库（荣耀/华为/MIUI/ColorOS/vivo/AOSP Gallery2 系等）尽量直接进入该照片所在相册，
     * 而非「所有照片」；不识别这些扩展字段的图库会自动忽略并正常打开该照片。
     */
    internal fun buildAlbumScopeExtras(
        bucketId: Long,
        albumName: String,
        mediaId: Long?,
        relativePath: String? = null
    ): Map<String, Any> {
        val extras = linkedMapOf<String, Any>(
            "SingleItemOnly" to false,
            "treat-back-as-up" to true,
            "from-album" to true
        )
        if (albumName.isNotBlank()) {
            extras["album_name"] = albumName
            extras["key-album-name"] = albumName
        }
        val normalizedPath = relativePath?.trim()?.trimEnd('/')
        if (!normalizedPath.isNullOrBlank()) {
            extras["album_path"] = normalizedPath
        }
        if (isValidBucketId(bucketId)) {
            val bucketStr = bucketId.toString()
            extras["bucketId"] = bucketStr
            extras["key-bucket-id"] = bucketStr
            extras["bucket_id"] = bucketId
            extras["album_id"] = bucketId
            val mediaSetPath = "/local/image/$bucketId"
            extras["media-set-path"] = mediaSetPath
            extras["local-media-set-path"] = mediaSetPath
        }
        if (mediaId != null && mediaId > 0L) {
            extras["media-item-path"] = "/local/image/item/$mediaId"
        }
        return extras
    }

    private fun applyExtras(intent: Intent, extras: Map<String, Any>) {
        for ((key, value) in extras) {
            when (value) {
                is Boolean -> intent.putExtra(key, value)
                is Long -> intent.putExtra(key, value)
                is String -> intent.putExtra(key, value)
            }
        }
    }

    private data class AlbumContext(
        val bucketId: Long,
        val relativePath: String?
    )

    private fun resolveAlbumContext(
        context: Context,
        uri: Uri,
        fallbackBucketId: Long
    ): AlbumContext {
        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(MediaStore.Images.Media.BUCKET_ID, MediaStore.Images.Media.RELATIVE_PATH)
        } else {
            arrayOf(MediaStore.Images.Media.BUCKET_ID)
        }
        return runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
                    val queriedBucket = if (bucketCol >= 0) cursor.getLong(bucketCol) else fallbackBucketId
                    val resolvedBucket = if (isValidBucketId(queriedBucket)) queriedBucket else fallbackBucketId
                    val relPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val relCol = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                        if (relCol >= 0) cursor.getString(relCol) else null
                    } else {
                        null
                    }
                    AlbumContext(resolvedBucket, relPath)
                } else {
                    AlbumContext(fallbackBucketId, null)
                }
            } ?: AlbumContext(fallbackBucketId, null)
        }.getOrDefault(AlbumContext(fallbackBucketId, null))
    }

    /**
     * 默认打开内置轻量独立相册浏览层（独立任务栈：大图 -> 所在相册网格定位 -> 全部相册列表 -> 退出回原应用）；
     * 当 [returnToCaller] 为 true（例如从「图片去重」页内长按定位）时，在当前任务栈内打开，
     * 退出全部相册后会直接回到调用页；若异常则回退到系统相册。
     */
    fun openPhotoInGallery(
        context: Context,
        photoInfo: PhotoInfo,
        returnToCaller: Boolean = false
    ): Boolean {
        return try {
            val intent = if (returnToCaller) {
                GalleryBrowserActivity.createInTaskIntent(context, photoInfo)
            } else {
                GalleryBrowserActivity.createIntent(context, photoInfo)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "打开内置相册浏览层失败，回退系统相册", e)
            openPhotoInSystemGallery(context, photoInfo)
        }
    }

    fun openPhotoInSystemGallery(context: Context, photoInfo: PhotoInfo): Boolean {
        val uri = runCatching { Uri.parse(photoInfo.uri) }.getOrNull()
        if (uri == null) {
            showFallbackToast(context, photoInfo)
            return false
        }

        val isVideo = photoInfo.isVideo || uri.toString().contains("/video/", ignoreCase = true)
        val mimeType = runCatching { context.contentResolver.getType(uri) }
            .getOrNull()
            ?.takeIf { it.startsWith("image/") || it.startsWith("video/") }
            ?: if (isVideo) "video/*" else "image/*"

        val albumContext = resolveAlbumContext(context, uri, photoInfo.bucketId)
        val mediaId = runCatching { ContentUris.parseId(uri) }.getOrNull()?.takeIf { it > 0L }
        val albumExtras = buildAlbumScopeExtras(
            bucketId = albumContext.bucketId,
            albumName = photoInfo.albumName,
            mediaId = mediaId,
            relativePath = albumContext.relativePath
        )

        val baseViewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            applyExtras(this, albumExtras)
        }

        val pm = context.packageManager

        // 1. 优先命中系统原生相册（附带 bucketId / media-set-path / album_path 等相册上下文参数）
        try {
            val handlers = pm.queryIntentActivities(baseViewIntent, PackageManager.MATCH_DEFAULT_ONLY)
            val candidates = handlers.mapNotNull { it.activityInfo?.packageName }.distinct()
            val systemPkgs = handlers.mapNotNull { info ->
                val ai = info.activityInfo?.applicationInfo
                if (ai != null && (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0) {
                    info.activityInfo.packageName
                } else {
                    null
                }
            }.toSet()

            val resolved = pm.resolveActivity(baseViewIntent, PackageManager.MATCH_DEFAULT_ONLY)
            val resolvedPkg = resolved?.activityInfo?.packageName
            val isConcreteDefault = !resolvedPkg.isNullOrBlank() &&
                resolvedPkg != "android" &&
                resolvedPkg != context.packageName

            val targetPkg = if (isConcreteDefault) {
                resolvedPkg
            } else {
                pickBestGalleryPackage(candidates, systemPkgs, context.packageName)
            }

            if (targetPkg != null) {
                val directIntent = Intent(baseViewIntent).apply { setPackage(targetPkg) }
                context.startActivity(directIntent)
                return true
            }
        } catch (e: Exception) {
            Log.w(TAG, "直接打开系统相册失败，尝试回退方案", e)
        }

        // 2. 回退：尝试标准 REVIEW Action（部分相册支持通过它切到对应相册流）
        try {
            val reviewIntent = Intent("com.android.camera.action.REVIEW").apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                applyExtras(this, albumExtras)
            }
            if (pm.resolveActivity(reviewIntent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
                context.startActivity(reviewIntent)
                return true
            }
        } catch (e: Exception) {
            Log.w(TAG, "REVIEW Action 打开失败", e)
        }

        // 3. 回退：系统选择器
        try {
            val chooser = Intent.createChooser(
                Intent(baseViewIntent).apply { setPackage(null) },
                context.getString(R.string.float_locate_chooser)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            return true
        } catch (e: Exception) {
            Log.e(TAG, "无法拉起任何相册应用查看照片", e)
        }

        showFallbackToast(context, photoInfo)
        return false
    }

    private fun showFallbackToast(context: Context, photoInfo: PhotoInfo) {
        val fileName = photoInfo.displayName.ifBlank { photoInfo.uri.substringAfterLast('/') }
        Toast.makeText(
            context.applicationContext,
            context.getString(R.string.float_locate_fallback, photoInfo.albumName, fileName),
            Toast.LENGTH_LONG
        ).show()
    }
}
