package com.changakira.daylit.util

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo

/**
 * 定位并在系统相册中直接打开指定照片。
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

    fun openPhotoInGallery(context: Context, photoInfo: PhotoInfo): Boolean {
        val uri = runCatching { Uri.parse(photoInfo.uri) }.getOrNull()
        if (uri == null) {
            showFallbackToast(context, photoInfo)
            return false
        }

        val mimeType = runCatching { context.contentResolver.getType(uri) }
            .getOrNull()
            ?.takeIf { it.startsWith("image/") }
            ?: "image/*"

        val baseViewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }

        val pm = context.packageManager

        // 1. 优先直接命中用户已设默认相册，或系统自带相册（避免多余的应用选择弹窗）
        try {
            val resolved = pm.resolveActivity(baseViewIntent, PackageManager.MATCH_DEFAULT_ONLY)
            val resolvedPkg = resolved?.activityInfo?.packageName
            val isConcreteDefault = !resolvedPkg.isNullOrBlank() &&
                resolvedPkg != "android" &&
                resolvedPkg != context.packageName

            if (isConcreteDefault) {
                baseViewIntent.setPackage(resolvedPkg)
                context.startActivity(baseViewIntent)
                return true
            }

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

            val targetPkg = pickBestGalleryPackage(candidates, systemPkgs, context.packageName)
            if (targetPkg != null) {
                val directIntent = Intent(baseViewIntent).apply { setPackage(targetPkg) }
                context.startActivity(directIntent)
                return true
            }
        } catch (e: Exception) {
            Log.w(TAG, "直接打开系统相册失败，尝试回退方案", e)
        }

        // 2. 回退：尝试标准 REVIEW Action（部分相册用它直接定位到相册时间线）
        try {
            val reviewIntent = Intent("com.android.camera.action.REVIEW").apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
