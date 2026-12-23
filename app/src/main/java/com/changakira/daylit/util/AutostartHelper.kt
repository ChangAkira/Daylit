package com.changakira.daylit.util

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Locale

/**
 * 自启动与后台限制状态检测 + 主流国产 ROM 自启动管理页直达助手：
 * 1. 检测标准 Android 9+ `ActivityManager.isBackgroundRestricted` 后台受限状态；
 * 2. 因各厂商 ROM（MagicOS / HarmonyOS / HyperOS / ColorOS / OriginOS）将自启动开关数据库设为系统签名权限，
 *    第三方应用无法直接读取开关值，故提供精准跳转各厂商「应用启动管理 / 自启动」页面的能力，配合首页一次性提醒消除常驻占位。
 */
object AutostartHelper {

    internal data class AutostartTargetSpec(
        val packageName: String? = null,
        val className: String? = null,
        val action: String? = null
    )

    fun isSystemBackgroundRestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        return runCatching { am.isBackgroundRestricted }.getOrDefault(false)
    }

    internal fun resolveAutostartSpecs(manufacturerRaw: String): List<AutostartTargetSpec> {
        val m = manufacturerRaw.trim().lowercase(Locale.ROOT)
        val specs = mutableListOf<AutostartTargetSpec>()
        when {
            m.contains("honor") -> {
                specs += AutostartTargetSpec(
                    packageName = "com.hihonor.systemmanager",
                    className = "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                )
                specs += AutostartTargetSpec(
                    packageName = "com.hihonor.systemmanager",
                    className = "com.hihonor.systemmanager.optimize.process.ProtectActivity"
                )
            }
            m.contains("huawei") -> {
                specs += AutostartTargetSpec(
                    packageName = "com.huawei.systemmanager",
                    className = "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                )
                specs += AutostartTargetSpec(
                    packageName = "com.huawei.systemmanager",
                    className = "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"
                )
                specs += AutostartTargetSpec(
                    packageName = "com.huawei.systemmanager",
                    className = "com.huawei.systemmanager.optimize.process.ProtectActivity"
                )
            }
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> {
                specs += AutostartTargetSpec(action = "miui.intent.action.OP_AUTO_START")
                specs += AutostartTargetSpec(
                    packageName = "com.miui.securitycenter",
                    className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            }
            m.contains("oppo") || m.contains("oneplus") || m.contains("realme") -> {
                specs += AutostartTargetSpec(
                    packageName = "com.oplus.safecenter",
                    className = "com.oplus.safecenter.startupapp.StartupAppListActivity"
                )
                specs += AutostartTargetSpec(
                    packageName = "com.coloros.safecenter",
                    className = "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                )
                specs += AutostartTargetSpec(
                    packageName = "com.coloros.safecenter",
                    className = "com.coloros.safecenter.startupapp.StartupAppListActivity"
                )
            }
            m.contains("vivo") || m.contains("iqoo") -> {
                specs += AutostartTargetSpec(
                    packageName = "com.iqoo.secure",
                    className = "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"
                )
                specs += AutostartTargetSpec(
                    packageName = "com.vivo.permissionmanager",
                    className = "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                )
            }
            m.contains("samsung") -> {
                specs += AutostartTargetSpec(
                    packageName = "com.samsung.android.lool",
                    className = "com.samsung.android.sm.battery.ui.BatteryActivity"
                )
            }
            m.contains("meizu") -> {
                specs += AutostartTargetSpec(
                    packageName = "com.meizu.safe",
                    className = "com.meizu.safe.permission.SmartBGActivity"
                )
            }
        }
        specs += AutostartTargetSpec(action = android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        return specs
    }

    internal fun candidateAutostartIntents(manufacturerRaw: String, packageName: String): List<Intent> {
        return resolveAutostartSpecs(manufacturerRaw).map { spec ->
            when {
                spec.packageName != null && spec.className != null -> Intent().apply {
                    component = ComponentName(spec.packageName, spec.className)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                spec.action == android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS -> Intent(
                    spec.action,
                    android.net.Uri.parse("package:$packageName")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                else -> Intent(spec.action).apply {
                    addCategory(Intent.CATEGORY_DEFAULT)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }
    }

    fun openAutostartSettings(context: Context) {
        val candidates = candidateAutostartIntents(Build.MANUFACTURER.orEmpty(), context.packageName)
        for (intent in candidates) {
            val started = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (started) return
        }
        PermissionHelper.openAppDetailsSettings(context)
    }
}
