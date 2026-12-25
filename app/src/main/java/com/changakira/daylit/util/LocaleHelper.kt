package com.changakira.daylit.util

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import com.changakira.daylit.service.BackgroundService
import com.changakira.daylit.service.QuickSortTileService
import com.changakira.daylit.service.TempDndTileService
import java.util.Locale

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ZH("zh-CN"),
    EN("en");

    companion object {
        val ordered = listOf(SYSTEM, ZH, EN)

        fun fromStored(raw: String?): AppLanguage = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "zh", "zh-cn", "zh_cn" -> ZH
            "en", "en-us", "en_us" -> EN
            else -> SYSTEM
        }
    }
}

/**
 * 全版本（Android 7.0 – Android 16+）应用内语言切换管理器：
 * - Android 13+ 同步调用系统级 [LocaleManager.setApplicationLocales]，与系统设置「应用语言」双向互通；
 * - 全版本同时通过轻量同步 SharedPreferences + `createConfigurationContext` 为所有 Activity、常驻前台服务与悬浮窗提供即时语言上下文。
 */
object LocaleHelper {
    private const val PREFS_NAME = "daylit_locale_prefs"
    private const val KEY_APP_LANGUAGE = "app_language"

    @Volatile
    private var cachedLanguage: AppLanguage? = null

    fun getLanguage(context: Context): AppLanguage {
        cachedLanguage?.let { return it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sysAppLocales = runCatching {
                context.getSystemService(LocaleManager::class.java)?.applicationLocales
            }.getOrNull()
            if (sysAppLocales != null && !sysAppLocales.isEmpty) {
                val primaryTag = sysAppLocales[0]?.language.orEmpty()
                val detected = when {
                    primaryTag.startsWith("en", ignoreCase = true) -> AppLanguage.EN
                    primaryTag.startsWith("zh", ignoreCase = true) -> AppLanguage.ZH
                    else -> AppLanguage.SYSTEM
                }
                if (detected != AppLanguage.SYSTEM) {
                    cachedLanguage = detected
                    return detected
                }
            }
        }
        val stored = runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_APP_LANGUAGE, null)
        }.getOrNull()
        val resolved = AppLanguage.fromStored(stored)
        cachedLanguage = resolved
        return resolved
    }

    fun resolveLocale(language: AppLanguage): Locale {
        return when (language) {
            AppLanguage.ZH -> Locale.SIMPLIFIED_CHINESE
            AppLanguage.EN -> Locale.ENGLISH
            AppLanguage.SYSTEM -> {
                val sysConf = Resources.getSystem().configuration
                val sysLocale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    sysConf.locales[0]
                } else {
                    @Suppress("DEPRECATION")
                    sysConf.locale
                }
                sysLocale ?: Locale.getDefault()
            }
        }
    }

    fun initOnAppStart(context: Context) {
        val lang = getLanguage(context)
        Locale.setDefault(resolveLocale(lang))
    }

    fun wrapContext(base: Context): Context {
        val lang = getLanguage(base)
        val targetLocale = resolveLocale(lang)
        Locale.setDefault(targetLocale)
        val config = Configuration(base.resources.configuration)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocales(LocaleList(targetLocale))
        } else {
            @Suppress("DEPRECATION")
            config.setLocale(targetLocale)
        }
        config.setLayoutDirection(targetLocale)
        return base.createConfigurationContext(config)
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        val appCtx = context.applicationContext
        val previous = getLanguage(appCtx)
        cachedLanguage = language
        runCatching {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_APP_LANGUAGE, language.tag)
                .commit()
        }
        val targetLocale = resolveLocale(language)
        Locale.setDefault(targetLocale)

        var handledBySystemLocaleManager = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val localeManager = appCtx.getSystemService(LocaleManager::class.java)
                if (localeManager != null) {
                    val targetList = when (language) {
                        AppLanguage.SYSTEM -> LocaleList.getEmptyLocaleList()
                        AppLanguage.ZH -> LocaleList.forLanguageTags("zh-CN")
                        AppLanguage.EN -> LocaleList.forLanguageTags("en")
                    }
                    if (localeManager.applicationLocales != targetList) {
                        localeManager.applicationLocales = targetList
                        handledBySystemLocaleManager = true
                    }
                }
            }
        }

        // 同步刷新常驻通知栏文案与快捷设置磁贴标签
        runCatching {
            BackgroundService.notifyLocaleChanged()
            QuickSortTileService.requestSync(appCtx)
            TempDndTileService.requestSync(appCtx)
        }

        if (!handledBySystemLocaleManager && previous != language) {
            (context as? Activity)?.recreate()
        }
    }
}
