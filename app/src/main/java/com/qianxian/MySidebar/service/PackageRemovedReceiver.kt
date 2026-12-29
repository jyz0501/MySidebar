package com.qianxian.MySidebar.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.qianxian.MySidebar.AppContainer
import kotlinx.coroutines.launch

/** 应用卸载时同步移除侧边栏中对应的快捷方式，避免留下无法启动的占位图标。 */
class PackageRemovedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_PACKAGE_REMOVED) return
        // 应用更新会先移除再安装，不视为卸载。
        if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
        val removedPackage = intent.data?.schemeSpecificPart?.takeIf { it.isNotBlank() } ?: return
        val pending = goAsync()
        AppContainer.scope.launch {
            try {
                AppContainer.apps.invalidateIcon(removedPackage)
                AppContainer.settings.pruneMissingIcons(AppContainer.apps, removedPackage)
            } catch (t: Throwable) {
                Log.w(TAG, "prune removed package failed", t)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "PackageRemovedReceiver"
    }
}
