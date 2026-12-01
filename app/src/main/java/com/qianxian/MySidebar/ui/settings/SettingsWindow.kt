package com.qianxian.MySidebar.ui.settings

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import com.qianxian.MySidebar.AppContainer
import com.qianxian.MySidebar.ui.sidebar.OverlayLifecycleOwner
import com.qianxian.MySidebar.ui.sidebar.attachOwners
import com.qianxian.MySidebar.ui.theme.MySidebarTheme
import kotlin.math.roundToInt

/**
 * 设置悬浮窗装配：独立窗口承载紧凑设置面板，可拖动、点外部关闭、位置持久化。
 * 与侧边栏面板分离，避免设置面板的触摸拦截影响侧边栏手势。
 */
class SettingsWindow(
    private val context: Context,
    private val onClose: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = context.resources.displayMetrics.density
    private val screenWidthPx = context.resources.displayMetrics.widthPixels
    private val screenHeightPx = context.resources.displayMetrics.heightPixels

    val widthDp: Int = ((screenWidthPx - 32 * density) / density)
        .coerceAtMost(300f).roundToInt()
    val maxHeightDp: Int = (screenHeightPx / density - 96f).coerceAtLeast(320f).roundToInt()

    private var layoutParams: WindowManager.LayoutParams? = null
    private var panelView: View? = null

    /** 面板宽度与当前视口共同决定拖动边界，避免把窗口拖出屏幕后无法找回。 */
    fun createParams(): WindowManager.LayoutParams = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.CENTER
        // 恢复上次位置；无记录时保持居中（x/y 均为 0）。
        AppContainer.settings.windowPosition()?.let { saved ->
            x = saved.x
            y = saved.y
        }
        layoutParams = this
    }

    /**
     * 全屏透明遮罩：先于设置窗 addView，消费窗口外的触摸后再关闭，
     * 避免 FLAG_WATCH_OUTSIDE_TOUCH 把同一次点击同时透传给底层应用造成误触。
     */
    fun createScrimView(onOutside: () -> Unit): View = View(context).apply {
        setOnClickListener { onOutside() }
    }

    fun scrimParams(): WindowManager.LayoutParams = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = 0
        y = 0
    }

    fun createView(owner: OverlayLifecycleOwner): ComposeView = ComposeView(context).apply {
        attachOwners(this, owner)
        isFocusable = true
        isFocusableInTouchMode = true
        // 返回键关闭设置窗，避免焦点被占用后无法退出。
        setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                onClose()
                true
            } else false
        }
        setContent {
            MySidebarTheme {
                CompactSettingsPanel(
                    onClose = onClose,
                    onDrag = { dx, dy -> updatePosition(dx, dy) },
                    onDragEnd = { persistPosition() },
                    maxHeightDp = maxHeightDp
                )
            }
        }
        panelView = this
    }

    fun updatePosition(deltaX: Float, deltaY: Float) {
        val params = layoutParams ?: return
        val view = panelView ?: return
        val halfWidth = (view.width.takeIf { it > 0 } ?: (widthDp * density).roundToInt()) / 2
        val halfHeight = (view.height.takeIf { it > 0 } ?: (maxHeightDp * density).roundToInt()) / 2
        // 居中原点下把面板中心限制在屏幕内，保证窗口不会被拖出屏幕。
        val maxX = (screenWidthPx / 2f - halfWidth).coerceAtLeast(0f).roundToInt()
        val maxY = (screenHeightPx / 2f - halfHeight).coerceAtLeast(0f).roundToInt()
        params.x = (params.x + deltaX.roundToInt()).coerceIn(-maxX, maxX)
        params.y = (params.y + deltaY.roundToInt()).coerceIn(-maxY, maxY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    fun persistPosition() {
        val params = layoutParams ?: return
        AppContainer.settings.saveWindowPosition(params.x, params.y)
    }

    fun windowParams(): WindowManager.LayoutParams? = layoutParams
}
