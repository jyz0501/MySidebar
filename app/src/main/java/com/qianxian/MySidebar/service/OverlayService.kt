package com.qianxian.MySidebar.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Vibrator
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import com.qianxian.MySidebar.AppContainer
import com.qianxian.MySidebar.MainActivity
import com.qianxian.MySidebar.R
import com.qianxian.MySidebar.data.IconEntry
import com.qianxian.MySidebar.data.SidebarSettings
import com.qianxian.MySidebar.ui.sidebar.OverlayLifecycleOwner
import com.qianxian.MySidebar.ui.sidebar.SidebarAction
import com.qianxian.MySidebar.ui.settings.SettingsWindow
import com.qianxian.MySidebar.ui.sidebar.SidebarWindow
import com.qianxian.MySidebar.util.Permissions
import com.qianxian.MySidebar.util.SidebarSound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** 前台服务：持有悬浮窗、响应设置变更与手势命令。 */
class OverlayService : Service() {

    companion object {
        const val ACTION_SYNC = "com.qianxian.MySidebar.action.SYNC"
        const val ACTION_HIDE = "com.qianxian.MySidebar.action.HIDE"
        const val ACTION_OPEN_SETTINGS = "com.qianxian.MySidebar.action.OPEN_SETTINGS"
        const val EXTRA_FIRST_LAUNCH = "com.qianxian.MySidebar.extra.FIRST_LAUNCH"
        private const val TAG = "OverlayService"
        private const val NOTIFICATION_ID = 1001
        private const val HANDLE_ALPHA_VISIBLE = 0.9f
        private const val CHANNEL_VISIBLE = "sidebar_visible"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var idleStopRunnable: Runnable? = null
    private val expanded = MutableStateFlow(false)
    private val editing = MutableStateFlow(false)
    private val configVersion = MutableStateFlow(0)

    private lateinit var windowManager: WindowManager
    private lateinit var sidebarWindow: SidebarWindow
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var panelView: ComposeView? = null
    private var handleView: View? = null
    private var guideView: ComposeView? = null
    private var guideLifecycleOwner: OverlayLifecycleOwner? = null
    private var settingsView: ComposeView? = null
    private var settingsScrimView: View? = null
    private var settingsWindow: SettingsWindow? = null
    private var settingsLifecycleOwner: OverlayLifecycleOwner? = null
    private var lastNotificationKey: String? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannels()

        val settings = AppContainer.settings.current()
        startForeground(NOTIFICATION_ID, buildNotification(settings))
        lastNotificationKey = notificationKey(settings)
        ServiceBridge.overlayRunning.value = true

        sidebarWindow = SidebarWindow(this, expanded, editing, configVersion, ::handleAction)
        val owner = OverlayLifecycleOwner().also { it.onCreate() }
        lifecycleOwner = owner
        val panel = sidebarWindow.createPanelView(owner)
        val handle = sidebarWindow.createHandleView {
            // 设置窗打开时先收起设置窗，再响应边缘手势，避免两个浮层重叠。
            if (settingsView != null) ServiceBridge.closeSettings()
            ServiceBridge.open()
        }
        panelView = panel
        handleView = handle

        try {
            windowManager.addView(handle, sidebarWindow.handleParams(settings))
            windowManager.addView(panel, sidebarWindow.panelParams(false))
            applySettings(settings, force = true)
        } catch (t: Throwable) {
            Log.e(TAG, "Unable to attach overlay windows", t)
            stopSelf()
            return
        }

        scope.launch {
            AppContainer.settings.settings.collect { applySettings(it) }
        }
        scope.launch {
            // 设置界面进出前台时同步手势条的显示与触摸属性。
            ServiceBridge.hostInForeground.collect { _ ->
                val hv = handleView ?: return@collect
                applyHandleVisibility(hv, AppContainer.settings.current())
                refreshHandleParams()
            }
        }
        scope.launch {
            ServiceBridge.commands.collect { command ->
                when (command) {
                    SidebarCommand.Open -> {
                        OnboardingController.cancel()
                        if (ServiceBridge.previewMode.value) ServiceBridge.stopPreview()
                        setExpanded(true)
                    }
                    SidebarCommand.Close -> {
                        OnboardingController.cancel()
                        if (ServiceBridge.previewMode.value) ServiceBridge.stopPreview()
                        setExpanded(false)
                    }
                    SidebarCommand.Toggle -> {
                        OnboardingController.cancel()
                        if (ServiceBridge.previewMode.value) ServiceBridge.stopPreview()
                        setExpanded(!expanded.value)
                    }
                    SidebarCommand.Sync -> applySettings(AppContainer.settings.current())
                    SidebarCommand.OpenSettings -> showSettings()
                    SidebarCommand.CloseSettings -> hideSettings()
                }
            }
        }
        scope.launch {
            combine(
                ServiceBridge.previewMode,
                ServiceBridge.demoActive,
                AppContainer.settings.onboarding
            ) { preview, demo, onboarding -> Triple(preview, demo, onboarding) }
                .distinctUntilChanged()
                .collect { (preview, demo, onboarding) ->
                    if (preview) {
                        editing.value = false
                        expanded.value = false
                        ServiceBridge.closePickerDrawer()
                    }
                    refreshPanelTouchFlags()
                    setGuideBubble(!onboarding.guideDismissed && (onboarding.demoPlayed || demo))
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE -> setExpanded(false)
            ACTION_SYNC -> applySettings(AppContainer.settings.current())
            ACTION_OPEN_SETTINGS -> {
                if (Permissions.canDrawOverlays(this)) {
                    showSettings(intent?.getBooleanExtra(EXTRA_FIRST_LAUNCH, false) == true)
                } else {
                    ServiceBridge.clearSettingsOpenPending()
                    openMainActivity()
                }
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        OnboardingController.cancelActive()
        setExpanded(false)
        ServiceBridge.closePickerDrawer()
        // 车机在前台应用 / 明暗模式切换时会向常驻服务派发配置变更。
        // 不能在这里关闭设置窗，否则从外部应用入口刚打开的设置面板会立刻消失。
        settingsWindow?.let { window ->
            settingsView?.let { view ->
                runCatching { windowManager.updateViewLayout(view, window.createParams()) }
            }
            settingsScrimView?.let { view ->
                runCatching { windowManager.updateViewLayout(view, window.scrimParams()) }
            }
        }
        configVersion.value++
        applySettings(AppContainer.settings.current())
    }

    private fun applySettings(settings: SidebarSettings, force: Boolean = false) {
        if (!settings.masterEnabled) {
            OnboardingController.cancel()
            setExpanded(false)
            handleView?.visibility = View.GONE
            // 延迟停机：给同一轮 onStartCommand(ACTION_OPEN_SETTINGS) 建立设置窗的机会。
            // 若随后设置窗已打开，回调会自行跳过 stopSelf。
            scheduleIdleStop()
            return
        }
        val handle = handleView ?: return
        applyHandleVisibility(handle, settings)
        refreshHandleParams()
        guideView?.let { view ->
            try {
                windowManager.updateViewLayout(view, sidebarWindow.guideParams(settings))
            } catch (t: Throwable) {
                Log.w(TAG, "update guide params failed", t)
            }
        }
        if (settings.paused) {
            OnboardingController.cancel()
            setExpanded(false)
        }

        val key = notificationKey(settings)
        if (force || key != lastNotificationKey) {
            lastNotificationKey = key
            try {
                startForeground(NOTIFICATION_ID, buildNotification(settings))
            } catch (t: Throwable) {
                Log.w(TAG, "refresh notification failed", t)
            }
        }
    }

    /** 总开关关闭后的延迟停机：若这段时间内设置窗建立成功则不再退出。 */
    private fun scheduleIdleStop() {
        if (idleStopRunnable != null) return
        val task = Runnable {
            idleStopRunnable = null
            if (settingsView == null && !AppContainer.settings.current().masterEnabled) stopSelf()
        }
        idleStopRunnable = task
        mainHandler.postDelayed(task, 800L)
    }

    private fun cancelIdleStop() {
        idleStopRunnable?.let { mainHandler.removeCallbacks(it) }
        idleStopRunnable = null
    }

    /**
     * 边缘手势条：设置界面在前台时显示出来，日常使用时隐藏；
     * 隐藏时仍保留 View 本身（alpha=0），因此轻点边缘依旧能唤出侧边栏。
     */
    private fun applyHandleVisibility(handle: View, settings: SidebarSettings) {
        if (settings.paused) {
            handle.visibility = View.GONE
            return
        }
        handle.visibility = View.VISIBLE
        handle.alpha = if (ServiceBridge.hostInForeground.value) HANDLE_ALPHA_VISIBLE else 0f
    }

    /** 设置界面在前台时手势条只显示不接收触摸，避免遮挡设置窗/车机底栏的实际控制区。 */
    private fun refreshHandleParams() {
        val handle = handleView ?: return
        val params = sidebarWindow.handleParams(
            AppContainer.settings.current(),
            touchable = !ServiceBridge.hostInForeground.value
        )
        runCatching { windowManager.updateViewLayout(handle, params) }
    }

    /** 设置界面打开时把手势条重新入窗，使其位于侧边栏面板和设置窗之上，调参数时不被遮挡。 */
    private fun bringHandleToFront() {
        val handle = handleView ?: return
        val params = sidebarWindow.handleParams(AppContainer.settings.current(), touchable = false)
        runCatching { windowManager.removeViewImmediate(handle) }
        runCatching { windowManager.addView(handle, params) }
    }

    /** 设置界面关闭后把手势条重新入窗放回下层，恢复“面板在上”的常规层级，不动面板本身。 */
    private fun sendHandleToBack() {
        val handle = handleView ?: return
        val params = sidebarWindow.handleParams(AppContainer.settings.current(), touchable = true)
        runCatching { windowManager.removeViewImmediate(handle) }
        runCatching { windowManager.addView(handle, params) }
    }

    private fun setExpanded(value: Boolean) {
        val settings = AppContainer.settings.current()
        val target = value && settings.masterEnabled && !settings.paused
        if (expanded.value == target) return
        expanded.value = target
        if (!target) ServiceBridge.closePickerDrawer()
        if (target) {
            SidebarSound.play()
            if (settings.vibrationEnabled) vibrateShort()
        }
        refreshPanelTouchFlags()
        if (!target) editing.value = false
    }

    /** 唤出时极短振动反馈，与截图「振动」开关一致；无振动硬件时静默跳过。 */
    @Suppress("DEPRECATION")
    private fun vibrateShort() {
        try {
            @Suppress("MissingPermission")
            (getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.vibrate(28L)
        } catch (_: Throwable) {
            // 无振动硬件或权限被拒绝时不影响侧边栏。
        }
    }

    /** 只有「正常展开」才接收触摸；收起态、预览态与演示态都让触摸穿透到底层应用。 */
    private fun refreshPanelTouchFlags() {
        val view = panelView ?: return
        val touchable = expanded.value &&
            !ServiceBridge.previewMode.value &&
            !ServiceBridge.demoActive.value
        try {
            windowManager.updateViewLayout(view, sidebarWindow.panelParams(touchable))
        } catch (t: Throwable) {
            Log.w(TAG, "update panel params failed", t)
        }
    }

    /** 气泡窗口只在可见时存在；「知道了」写盘后由合并流回调这里移除。 */
    private fun setGuideBubble(show: Boolean) {
        if (!show) {
            guideView?.let { runCatching { windowManager.removeViewImmediate(it) } }
            guideView = null
            guideLifecycleOwner?.onDestroy()
            guideLifecycleOwner = null
            return
        }
        if (guideView != null) return

        val owner = OverlayLifecycleOwner().also { it.onCreate() }
        val view = try {
            sidebarWindow.createGuideView(owner) { OnboardingController.dismissGuide() }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to create guide bubble", t)
            owner.onDestroy()
            return
        }
        try {
            windowManager.addView(view, sidebarWindow.guideParams(AppContainer.settings.current()))
            guideView = view
            guideLifecycleOwner = owner
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to attach guide bubble", t)
            owner.onDestroy()
        }
    }

    /** 设置悬浮窗：独立窗口 + 独立生命周期，重复打开时直接复用现有窗口。 */
    private fun showSettings(firstLaunch: Boolean = false) {
        // 请求已抵达服务：无论能否建窗，都不再让 onCreate 的延迟停机误杀服务。
        ServiceBridge.clearSettingsOpenPending()
        cancelIdleStop()
        if (settingsView != null) return
        setExpanded(false)
        ServiceBridge.closePickerDrawer()
        // 桌面入口首次打开设置时，演示已在 MainActivity 排队，不能在这里取消。
        if (!firstLaunch) OnboardingController.cancel()

        val owner = OverlayLifecycleOwner().also { it.onCreate() }
        val window = SettingsWindow(
            this,
            onClose = { ServiceBridge.closeSettings() }
        )
        val view = try {
            window.createView(owner)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to create settings window", t)
            owner.onDestroy()
            ServiceBridge.hostInForeground.value = false
            return
        }
        // 遮罩先入窗（位于设置窗下层），消费面板外的点击后再关闭。
        val scrim = runCatching {
            window.createScrimView { ServiceBridge.closeSettings() }.also {
                windowManager.addView(it, window.scrimParams())
            }
        }.getOrNull()
        try {
            windowManager.addView(view, window.createParams())
            settingsView = view
            settingsScrimView = scrim
            settingsWindow = window
            settingsLifecycleOwner = owner
            // hostInForeground 置位后由已有订阅逻辑点亮边缘手势条，便于对照调宽度。
            ServiceBridge.hostInForeground.value = true
            // 设置窗打开期间让侧边栏保持划出、遮罩透明且触摸穿透，实时看到调节效果。
            ServiceBridge.startPreview()
            // 抬高手势条，避免被侧边栏面板/设置窗遮挡，调节边缘参数时始终可见。
            bringHandleToFront()
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to attach settings window", t)
            scrim?.let { runCatching { windowManager.removeViewImmediate(it) } }
            owner.onDestroy()
            ServiceBridge.hostInForeground.value = false
        }
    }

    private fun hideSettings() {
        settingsWindow?.persistPosition()
        settingsView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        settingsScrimView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        settingsView = null
        settingsScrimView = null
        settingsWindow = null
        settingsLifecycleOwner?.onDestroy()
        settingsLifecycleOwner = null
        ServiceBridge.hostInForeground.value = false
        ServiceBridge.stopPreview()
        // 设置窗关闭后手势条恢复可触摸。
        refreshHandleParams()
        // 恢复常规层级：面板在上、手势条在下，避免手势条抢侧边栏触摸。
        sendHandleToBack()
        // 若面板里关闭了总开关，关闭面板后再退出服务，避免留下空转的常驻服务。
        if (!AppContainer.settings.current().masterEnabled) stopSelf()
    }

    private fun handleAction(action: SidebarAction) {
        when (action) {
            SidebarAction.Close -> setExpanded(false)
            SidebarAction.ToggleEdit -> {
                if (!AppContainer.settings.current().lockItems) editing.value = !editing.value
                else Toast.makeText(this, getString(R.string.toast_items_locked), Toast.LENGTH_SHORT).show()
            }
            SidebarAction.OpenPicker -> {
                // 侧边栏上侧滑 / 加号按钮：直接在侧边栏旁展开添加抽屉。
                ServiceBridge.openPickerDrawer()
                SidebarSound.playDrawer()
            }
            SidebarAction.ClosePicker -> ServiceBridge.closePickerDrawer()
            is SidebarAction.AddApps -> {
                AppContainer.settings.update { current ->
                    val added = action.packages.mapIndexed { index, pkg ->
                        IconEntry(pkg, action.labels.getOrNull(index).orEmpty())
                    }
                    current.copy(
                        icons = (current.icons + added)
                            .distinctBy { it.packageName }
                            .take(40)
                    )
                }
                ServiceBridge.closePickerDrawer()
            }
            SidebarAction.OpenSettings -> showSettings()
            is SidebarAction.Launch -> {
                setExpanded(false)
                if (!AppContainer.apps.isInstalled(action.packageName)) {
                    // 应用被卸载或从未安装：只提示，不抛异常。
                    Toast.makeText(
                        this,
                        getString(R.string.app_not_installed, AppContainer.apps.labelFor(action.packageName)),
                        Toast.LENGTH_SHORT
                    ).show()
                } else if (!AppContainer.apps.launch(action.packageName, action.component)) {
                    Toast.makeText(this, getString(R.string.toast_launch_failed), Toast.LENGTH_SHORT).show()
                }
            }
            is SidebarAction.Remove -> AppContainer.settings.update { current ->
                val target = current.icons.firstOrNull { it.packageName == action.packageName }
                    ?: return@update current
                if (target.locked) {
                    current
                } else {
                    current.copy(icons = current.icons.filterNot { it.packageName == action.packageName })
                }
            }
            is SidebarAction.ToggleLock -> AppContainer.settings.update { current ->
                current.copy(
                    icons = current.icons.map {
                        if (it.packageName == action.packageName) it.copy(locked = !it.locked) else it
                    }
                )
            }
            is SidebarAction.Move -> AppContainer.settings.update { current ->
                val list = current.icons.toMutableList()
                val from = list.indexOfFirst { it.packageName == action.packageName }
                val to = from + action.delta
                if (from < 0 || to !in list.indices || list[from].locked || list[to].locked) {
                    current
                } else {
                    val item = list.removeAt(from)
                    list.add(to, item)
                    current.copy(icons = list)
                }
            }
        }
    }

    private fun openMainActivity(extra: String? = null) {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (extra != null) intent.putExtra(extra, true)
        try {
            startActivity(intent)
        } catch (t: Throwable) {
            try {
                PendingIntent.getActivity(
                    this,
                    42,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                ).send()
            } catch (t2: Throwable) {
                Log.w(TAG, "Unable to open settings", t2)
            }
        }
    }

    private fun notificationKey(settings: SidebarSettings) =
        "${settings.paused}|${settings.showNotificationIcon}"

    private fun buildNotification(settings: SidebarSettings): Notification {
        val openIntent = PendingIntent.getService(
            this, 0,
            Intent(this, OverlayService::class.java).setAction(ACTION_OPEN_SETTINGS),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val hideIntent = PendingIntent.getService(
            this, 1,
            Intent(this, OverlayService::class.java).setAction(ACTION_HIDE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_VISIBLE)
            .setSmallIcon(R.drawable.ic_stat_sidebar)
            .setContentTitle(
                getString(
                    if (settings.paused) R.string.notification_paused else R.string.notification_title
                )
            )
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(
                if (settings.showNotificationIcon) NotificationCompat.VISIBILITY_PRIVATE
                else NotificationCompat.VISIBILITY_SECRET
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(R.drawable.ic_stat_sidebar, getString(R.string.action_hide), hideIntent)
            .build()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        NotificationChannel(
            CHANNEL_VISIBLE,
            getString(R.string.notification_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
            enableVibration(false)
            manager.createNotificationChannel(this)
        }
    }

    override fun onDestroy() {
        cancelIdleStop()
        OnboardingController.cancel()
        ServiceBridge.closePickerDrawer()
        ServiceBridge.stopPreview()
        ServiceBridge.overlayRunning.value = false
        scope.cancel()
        panelView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        handleView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        guideView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        settingsWindow?.persistPosition()
        settingsView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        settingsScrimView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        panelView = null
        handleView = null
        guideView = null
        settingsView = null
        settingsScrimView = null
        settingsWindow = null
        guideLifecycleOwner?.onDestroy()
        guideLifecycleOwner = null
        settingsLifecycleOwner?.onDestroy()
        settingsLifecycleOwner = null
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        expanded.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
