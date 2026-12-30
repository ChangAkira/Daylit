package com.changakira.daylit.ui.floating

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.RequiresApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.changakira.daylit.data.model.PendingMove
import com.changakira.daylit.service.BackgroundService
import com.changakira.daylit.service.FloatingWindowService
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.ui.confirm.ConfirmDeleteActivity
import com.changakira.daylit.util.PermissionHelper

class FloatingWindowManager(private val context: Context) {
    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var composeView: ComposeView? = null
    private var lifecycleOwner: LifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var backAction: (() -> Unit)? = null

    fun isShowing(): Boolean = rootContainer != null

    fun show() {
        showInternal(reminderId = null)
    }

    fun showReminder(reminderId: Long) {
        if (rootContainer != null) {
            dismiss(notifyUserDismiss = false)
        }
        showInternal(reminderId = reminderId)
    }

    private fun showInternal(reminderId: Long?) {
        try {
            if (!PermissionHelper.hasOverlayPermission(context)) {
                Log.e("FloatingWindowManager", "没有悬浮窗权限")
                return
            }
            if (rootContainer != null) {
                Log.d("FloatingWindowManager", "悬浮窗已在显示，保持当前进度")
                return
            }

            windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            if (windowManager == null) {
                Log.e("FloatingWindowManager", "无法获取 WindowManager")
                return
            }

            val appContext = com.changakira.daylit.util.LocaleHelper.wrapContext(
                if (context is Service) {
                    context.applicationContext
                } else {
                    context
                }
            )

            val owner = object : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
                private val lifecycleRegistry = LifecycleRegistry(this)
                private val savedStateRegistryController = SavedStateRegistryController.create(this)
                private val _viewModelStore = ViewModelStore()

                init {
                    try {
                        savedStateRegistryController.performRestore(android.os.Bundle())
                    } catch (e: Exception) {
                        Log.e("FloatingWindowManager", "performRestore 在 init 中失败", e)
                    }
                    lifecycleRegistry.currentState = Lifecycle.State.CREATED
                }

                override val lifecycle: Lifecycle
                    get() = lifecycleRegistry

                override val savedStateRegistry: SavedStateRegistry
                    get() = savedStateRegistryController.savedStateRegistry

                override val viewModelStore: ViewModelStore
                    get() = _viewModelStore
            }

            lifecycleOwner = owner

            val container = BackInterceptContainer(appContext) {
                backAction?.invoke() ?: dismiss(notifyUserDismiss = true)
            }.apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
            }

            val cv = ComposeView(appContext).apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
            }
            container.addView(
                cv,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            rootContainer = container
            composeView = cv

            cv.setContent {
                com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme {
                    CompositionLocalProvider(
                        LocalContentColor provides MaterialTheme.colorScheme.onSurface
                    ) {
                        if (reminderId != null) {
                            ReminderFloatingContent(
                                reminderId = reminderId,
                                onDismiss = { dismiss(notifyUserDismiss = true) },
                                onRegisterBackHandler = { handler -> backAction = handler }
                            )
                        } else {
                            FloatingWindowContent(
                                onDismiss = { dismiss(notifyUserDismiss = true) },
                                onFocusableChange = { needsKeyboard -> setKeyboardMode(needsKeyboard) },
                                onRegisterBackHandler = { handler -> backAction = handler },
                                onComplete = { photosToDelete, photosToMove ->
                                    dismiss(notifyUserDismiss = true)
                                    if (photosToDelete.isNotEmpty() || photosToMove.isNotEmpty()) {
                                        showConfirmDeleteActivity(photosToDelete, photosToMove)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            (lifecycleOwner?.lifecycle as? LifecycleRegistry)?.currentState = Lifecycle.State.STARTED
            (lifecycleOwner?.lifecycle as? LifecycleRegistry)?.currentState = Lifecycle.State.RESUMED

            val params = WindowManager.LayoutParams().apply {
                type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
                format = PixelFormat.TRANSLUCENT
                // 全屏透明宿主窗口：既能稳定接收系统返回键/侧滑返回，也能在点击弹窗外上方区域时顺滑收起
                flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        if (windowManager?.isCrossWindowBlurEnabled == true) {
                            flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                            blurBehindRadius = if (ThemeState.liquidGlassEnabled) 26 else 22
                        }
                    }
                }
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                width = WindowManager.LayoutParams.MATCH_PARENT
                height = WindowManager.LayoutParams.MATCH_PARENT
                gravity = Gravity.BOTTOM
                x = 0
                y = 0
            }
            layoutParams = params

            windowManager?.addView(container, params)
            container.requestFocus()
        } catch (e: Exception) {
            Log.e("FloatingWindowManager", "显示悬浮窗失败", e)
            dismiss(notifyUserDismiss = false)
        }
    }

    private fun setKeyboardMode(needsKeyboard: Boolean) {
        val view = rootContainer ?: return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        try {
            val newSoftInputMode = if (needsKeyboard) {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
            } else {
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            }
            if (params.softInputMode != newSoftInputMode) {
                params.softInputMode = newSoftInputMode
                wm.updateViewLayout(view, params)
            }
        } catch (e: Exception) {
            Log.w("FloatingWindowManager", "更新悬浮窗输入法模式失败", e)
        }
    }

    fun dismiss(notifyUserDismiss: Boolean = false) {
        val hadView = rootContainer != null
        try {
            if (notifyUserDismiss) {
                BackgroundService.notifyOverlayDismissed()
            }
            lifecycleOwner?.let { owner ->
                val lifecycle = owner.lifecycle
                if (lifecycle is LifecycleRegistry) {
                    lifecycle.currentState = Lifecycle.State.DESTROYED
                }
                if (owner is ViewModelStoreOwner) {
                    owner.viewModelStore.clear()
                }
            }
            rootContainer?.let { view ->
                windowManager?.removeView(view)
            }
        } catch (e: Exception) {
            Log.e("FloatingWindowManager", "关闭悬浮窗失败", e)
        } finally {
            rootContainer = null
            composeView = null
            windowManager = null
            lifecycleOwner = null
            layoutParams = null
            backAction = null
        }
        if (notifyUserDismiss && hadView) {
            (context as? Service)?.stopSelf()
            if (FloatingWindowService.isRunning) {
                runCatching { context.stopService(Intent(context, FloatingWindowService::class.java)) }
            }
        }
    }

    private fun showConfirmDeleteActivity(
        photosToDelete: List<String>,
        photosToMove: List<PendingMove>
    ) {
        val intent = Intent(context, ConfirmDeleteActivity::class.java).apply {
            putStringArrayListExtra(ConfirmDeleteActivity.EXTRA_PHOTOS_TO_DELETE, ArrayList(photosToDelete))
            if (photosToMove.isNotEmpty()) {
                putExtra(ConfirmDeleteActivity.EXTRA_PHOTOS_TO_MOVE_JSON, PendingMove.toJson(photosToMove))
            }
            putExtra(ConfirmDeleteActivity.EXTRA_AUTO_EXECUTE, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * 拦截系统返回键（Android 7–12 / 三键导航）与系统侧滑返回（Android 13+ OnBackInvokedCallback）。
     */
    private class BackInterceptContainer(
        context: Context,
        private val onBackPressed: () -> Unit
    ) : FrameLayout(context) {
        private var backInvokedToken: Any? = null

        init {
            isFocusable = true
            isFocusableInTouchMode = true
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            requestFocus()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                backInvokedToken = BackInvokedHelper.register(this, onBackPressed)
            }
        }

        override fun onDetachedFromWindow() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                BackInvokedHelper.unregister(this, backInvokedToken)
                backInvokedToken = null
            }
            super.onDetachedFromWindow()
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    keyDispatcherState?.startTracking(event, this)
                    return true
                } else if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                    if (keyDispatcherState?.isTracking(event) == true) {
                        onBackPressed()
                        return true
                    }
                }
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private object BackInvokedHelper {
        fun register(view: View, onBackPressed: () -> Unit): Any? {
            val dispatcher = view.findOnBackInvokedDispatcher() ?: return null
            val callback = OnBackInvokedCallback { onBackPressed() }
            dispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                callback
            )
            return callback
        }

        fun unregister(view: View, token: Any?) {
            val callback = token as? OnBackInvokedCallback ?: return
            view.findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(callback)
        }
    }
}

/**
 * 进程内直连悬浮窗控制器：
 * 允许常驻前台服务 [BackgroundService] 与快捷入口 [com.changakira.daylit.ui.trigger.TriggerSessionActivity]
 * 在主线程直接挂载整理弹窗，省去跨 Service 启动的 AMS Binder IPC 与消息队列排队耗时。
 */
object FloatingWindowController {
    private var manager: FloatingWindowManager? = null

    private fun ensureManager(context: Context): FloatingWindowManager {
        val appCtx = context.applicationContext
        return manager ?: FloatingWindowManager(appCtx).also { manager = it }
    }

    fun isShowing(): Boolean = manager?.isShowing() == true

    fun show(context: Context) {
        ensureManager(context).show()
    }

    fun showReminder(context: Context, reminderId: Long) {
        ensureManager(context).showReminder(reminderId)
    }

    fun dismiss(notifyUserDismiss: Boolean = false) {
        manager?.dismiss(notifyUserDismiss = notifyUserDismiss)
    }
}
