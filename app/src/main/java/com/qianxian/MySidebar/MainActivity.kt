package com.qianxian.MySidebar

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qianxian.MySidebar.service.OnboardingController
import com.qianxian.MySidebar.service.ServiceBridge
import com.qianxian.MySidebar.service.ServiceController
import com.qianxian.MySidebar.ui.theme.MySidebarTheme
import com.qianxian.MySidebar.ui.theme.Purple
import com.qianxian.MySidebar.ui.theme.TextPrimary
import com.qianxian.MySidebar.ui.theme.TextSecondary
import com.qianxian.MySidebar.util.Permissions

/**
 * 桌面图标入口：仅负责权限引导，权限就绪后拉起服务与悬浮设置窗，随后结束自身。
 * 日常设置入口统一由通知栏 / 侧边栏触发，不再停留在全屏设置页。
 */
class MainActivity : ComponentActivity() {

    private val notificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) toast(getString(R.string.toast_notification_permission_denied))
        openFloatingSettings()
    }

    private val overlayLauncher: ActivityResultLauncher<Intent> = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { tryOpenFloatingSettings() }

    private var opened = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 权限已就绪时完全不渲染内容，避免全屏入口一闪而过。
        if (tryOpenFloatingSettings()) return
        setContent { MySidebarTheme { PermissionGuide { requestOverlay() } } }
    }

    override fun onResume() {
        super.onResume()
        tryOpenFloatingSettings()
    }

    /** 返回 true 表示本次入口已消费（已打开设置或正在等待权限回调），无需显示权限引导页。 */
    private fun tryOpenFloatingSettings(): Boolean {
        if (opened) return true
        if (!Permissions.canDrawOverlays(this)) return false
        if (!Permissions.notificationPermissionGranted(this)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            return true
        }
        openFloatingSettings()
        return true
    }

    private fun openFloatingSettings() {
        if (opened || !Permissions.canDrawOverlays(this)) return
        opened = true
        // 只走 openSettings：sync 在总开关关闭时是 stop()，与随后的 start 形成竞态。
        ServiceBridge.hostInForeground.value = true
        ServiceController.openSettings(this, firstLaunch = true)
        OnboardingController.play(this)
        finish()
        overridePendingTransition(0, 0)
    }

    private fun requestOverlay() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { overlayLauncher.launch(intent) }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}

@androidx.compose.runtime.Composable
private fun PermissionGuide(onGrant: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF121212), Color(0xFF161226), Color(0xFF101018)))
            )
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(stringResource(R.string.app_name), color = TextPrimary, fontSize = 22.sp)
        Text(
            stringResource(R.string.permission_message),
            color = TextSecondary, fontSize = 13.sp,
            modifier = Modifier.padding(top = 10.dp, bottom = 18.dp)
        )
        Text(
            stringResource(R.string.permission_grant),
            color = Color.White, fontSize = 14.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Purple)
                .clickable(onClick = onGrant)
                .padding(horizontal = 28.dp, vertical = 10.dp)
        )
    }
}
