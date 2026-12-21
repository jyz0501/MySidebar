package com.qianxian.MySidebar.service

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.qianxian.MySidebar.AppContainer
import com.qianxian.MySidebar.util.Permissions

/** 统一决定悬浮窗服务的启停，避免各处重复判断权限与总开关。 */
object ServiceController {

    private const val TAG = "ServiceController"

    fun sync(context: Context) {
        val settings = AppContainer.settings.current()
        if (settings.masterEnabled && Permissions.canDrawOverlays(context)) start(context) else stop(context)
    }

    fun start(context: Context) {
        startWithAction(context, Intent(context, OverlayService::class.java).setAction(OverlayService.ACTION_SYNC))
    }

    /** 启动（或复用）悬浮服务并直接弹出设置窗；用 Intent action 保证命令不丢。 */
    fun openSettings(context: Context, firstLaunch: Boolean = false) {
        // 标记待打开，避免总开关关闭时服务 onCreate 立即 stopSelf。
        ServiceBridge.markSettingsOpenPending()
        val intent = Intent(context, OverlayService::class.java).setAction(OverlayService.ACTION_OPEN_SETTINGS)
        if (firstLaunch) intent.putExtra(OverlayService.EXTRA_FIRST_LAUNCH, true)
        startWithAction(context, intent)
    }

    private fun startWithAction(context: Context, intent: Intent) {
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (t: Throwable) {
            // Android 12+ 后台启动前台服务受限时，用户下次点击入口会再次尝试。
            Log.w(TAG, "Unable to start overlay service with ${intent.action}", t)
        }
    }

    fun stop(context: Context) {
        try {
            context.stopService(Intent(context, OverlayService::class.java))
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to stop overlay service", t)
        }
    }
}
