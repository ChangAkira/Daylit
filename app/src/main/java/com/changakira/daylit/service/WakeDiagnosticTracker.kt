package com.changakira.daylit.service

import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.changakira.daylit.data.repository.SmartAvoidanceTier
import com.changakira.daylit.util.PermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 纯离线「亮屏触发与智能避让」环形诊断记录器（0 网络权限、0 隐私信息、仅占数 KB 内存）：
 *
 * 记录最近 [MAX_ENTRIES] 次物理亮屏唤醒的毫秒级时间轴（唤醒来源、息屏时长、哨兵就位耗时、
 * 锁屏退场耗时、首次触屏耗时及最终判定结果），方便无 `adb` 环境下通过「设置 -> 亮屏触发诊断」
 * 一键复制纯文本发给开发者跨机型定位问题。
 */
object WakeDiagnosticTracker {
    internal const val MAX_ENTRIES = 12

    data class WakeCycleRecord(
        val wallTimeMs: Long,
        val triggerSource: String,
        val offDurationMs: Long,
        val tierId: String,
        val idleTimeoutMs: Long,
        val initialKeyguardLocked: Boolean,
        val deviceSecure: Boolean,
        val sentinelArmedDeltaMs: Long? = null,
        val unlockConfirmedDeltaMs: Long? = null,
        val touchDetectedDeltaMs: Long? = null,
        val touchPhase: String? = null,
        val outcome: String,
        val totalElapsedMs: Long
    ) {
        fun formatLine(): String {
            val timeStr = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(wallTimeMs))
            val offStr = if (offDurationMs < 0L) {
                "init"
            } else if (offDurationMs >= 60_000L) {
                String.format(Locale.US, "%.1fm", offDurationMs / 60_000.0)
            } else {
                String.format(Locale.US, "%.1fs", offDurationMs / 1000.0)
            }
            val lockTag = buildString {
                append(if (initialKeyguardLocked) "lock" else "open")
                append(if (deviceSecure) "(sec)" else "(none)")
            }
            return buildString {
                append('[').append(timeStr).append("] ")
                append("src=").append(triggerSource)
                append(" | off=").append(offStr)
                append(" | ").append(lockTag)
                append(" | tier=").append(tierId).append('(').append(idleTimeoutMs).append("ms)")
                sentinelArmedDeltaMs?.let { append(" | arm=+").append(it).append("ms") }
                unlockConfirmedDeltaMs?.let { append(" | unlk=+").append(it).append("ms") }
                if (touchDetectedDeltaMs != null) {
                    append(" | touch=+").append(touchDetectedDeltaMs).append("ms")
                    if (!touchPhase.isNullOrBlank()) append('(').append(touchPhase).append(')')
                }
                append(" -> ").append(outcome)
                append(" (total=").append(totalElapsedMs).append("ms)")
            }
        }
    }

    private val lock = Any()
    private val records = ArrayDeque<WakeCycleRecord>(MAX_ENTRIES)
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun record(entry: WakeCycleRecord) {
        synchronized(lock) {
            while (records.size >= MAX_ENTRIES) {
                records.removeLast()
            }
            records.addFirst(entry)
            _version.value = _version.value + 1
        }
    }

    fun snapshot(): List<WakeCycleRecord> = synchronized(lock) {
        records.toList()
    }

    fun count(): Int = synchronized(lock) {
        records.size
    }

    fun clear() {
        synchronized(lock) {
            records.clear()
            _version.value = _version.value + 1
        }
    }

    fun buildReport(
        context: Context,
        tier: SmartAvoidanceTier,
        screenOnPopupEnabled: Boolean,
        serviceEnabled: Boolean,
        tempDndEnabled: Boolean,
        scheduledDndEnabled: Boolean
    ): String {
        val entries = snapshot()
        val appCtx = context.applicationContext
        val versionName = runCatching {
            appCtx.packageManager.getPackageInfo(appCtx.packageName, 0).versionName ?: "?"
        }.getOrDefault("?")
        val overlayGranted = PermissionHelper.hasOverlayPermission(appCtx)
        val batteryUnrestricted = runCatching {
            val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                pm?.isIgnoringBatteryOptimizations(appCtx.packageName) ?: false
            } else {
                true
            }
        }.getOrDefault(false)

        return formatReportText(
            appVersion = versionName,
            deviceLine = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.BRAND}) | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            romLine = Build.DISPLAY ?: "unknown",
            serviceRunning = BackgroundService.isActiveRunning(),
            serviceEnabled = serviceEnabled,
            screenOnPopupEnabled = screenOnPopupEnabled,
            tier = tier,
            overlayGranted = overlayGranted,
            batteryUnrestricted = batteryUnrestricted,
            tempDndEnabled = tempDndEnabled,
            scheduledDndEnabled = scheduledDndEnabled,
            entries = entries
        )
    }

    internal fun formatReportText(
        appVersion: String,
        deviceLine: String,
        romLine: String,
        serviceRunning: Boolean,
        serviceEnabled: Boolean,
        screenOnPopupEnabled: Boolean,
        tier: SmartAvoidanceTier,
        overlayGranted: Boolean,
        batteryUnrestricted: Boolean,
        tempDndEnabled: Boolean,
        scheduledDndEnabled: Boolean,
        entries: List<WakeCycleRecord>
    ): String = buildString {
        appendLine("=== Daylit Wake Diagnostics (v$appVersion) ===")
        appendLine("Device : $deviceLine")
        appendLine("ROM    : $romLine")
        appendLine(
            "State  : svcRun=$serviceRunning, svcOn=$serviceEnabled, popupOn=$screenOnPopupEnabled, " +
                "avoid=${tier.id}(${tier.timeoutMs}ms)"
        )
        appendLine(
            "Perms  : overlay=$overlayGranted, batteryNoOpt=$batteryUnrestricted, " +
                "tempDnd=$tempDndEnabled, schedDnd=$scheduledDndEnabled"
        )
        appendLine("--- Recent Wake Cycles (${entries.size}/$MAX_ENTRIES, newest first) ---")
        if (entries.isEmpty()) {
            appendLine("(No wake events recorded since service started)")
        } else {
            entries.forEachIndexed { index, rec ->
                append(index + 1).append(". ").appendLine(rec.formatLine())
            }
        }
    }.trimEnd()
}
