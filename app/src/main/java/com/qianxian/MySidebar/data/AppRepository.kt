package com.qianxian.MySidebar.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class AppInfo(val packageName: String, val label: String, val isSystem: Boolean = false)

/** 已安装应用查询、应用图标内存缓存与启动逻辑。 */
class AppRepository(private val context: Context) {

    private val packageManager get() = context.packageManager
    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()

    suspend fun loadLaunchableApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val pm = packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val result = LinkedHashMap<String, AppInfo>()

        // 主路径：直接查询全部 LAUNCHER 活动。manifest 已声明对应 <queries>，
        // 包可见性不会过滤掉带 LAUNCHER 入口的应用。
        val resolved = try {
            pm.queryIntentActivities(launcherIntent, 0)
        } catch (t: Throwable) {
            android.util.Log.w("AppRepository", "query launcher activities failed", t)
            emptyList()
        }
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || result.containsKey(pkg)) continue
            val label = try {
                info.loadLabel(pm).toString().ifBlank { pkg }
            } catch (t: Throwable) {
                pkg
            }
            val isSystem = try {
                (info.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            } catch (t: Throwable) {
                false
            }
            result[pkg] = AppInfo(pkg, label, isSystem)
        }

        // 兜底：个别 ROM 上 queryIntentActivities 返回空，改用已安装包 + 启动 Intent 判断。
        if (result.isEmpty()) {
            @Suppress("DEPRECATION")
            val installed = try {
                pm.getInstalledApplications(0)
            } catch (t: Throwable) {
                android.util.Log.w("AppRepository", "list installed apps failed", t)
                emptyList()
            }
            for (appInfo in installed) {
                val pkg = appInfo.packageName
                if (pkg == context.packageName || result.containsKey(pkg)) continue
                if (pm.getLaunchIntentForPackage(pkg) == null) continue
                val label = try {
                    pm.getApplicationLabel(appInfo).toString()
                } catch (t: Throwable) {
                    pkg
                }
                result[pkg] = AppInfo(
                    pkg, label,
                    (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                )
            }
        }

        result.values.sortedWith(
            compareBy<AppInfo> { it.isSystem }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
        )
    }

    suspend fun iconFor(packageName: String): ImageBitmap? = withContext(Dispatchers.IO) {
        iconCache[packageName]?.let { return@withContext it }
        val bitmap = try {
            packageManager.getApplicationIcon(packageName).toImageBitmap()
        } catch (t: Throwable) {
            null
        }
        if (bitmap != null) iconCache[packageName] = bitmap
        bitmap
    }

    /** 应用卸载或更新后丢弃旧图标缓存，避免重装后显示过期图标。 */
    fun invalidateIcon(packageName: String) {
        iconCache.remove(packageName)
    }

    fun labelFor(packageName: String): String = try {
        packageManager.getApplicationLabel(
            packageManager.getApplicationInfo(packageName, 0)
        ).toString()
    } catch (t: Throwable) {
        packageName
    }

    /** 出厂默认图标：均为普通应用，不强制锁定；锁定只由后台「锁定项目」开关决定。 */
    private val defaultIconSpecs = listOf(
        "com.autolink.engineermode/.MainActivity",
        "com.yunpan.appmanage",
        "com.qianxian.adbmanager",
        "com.sfcar.launcher",
        "com.omarea.gesture",
        "com.tencent.qqmusiccar"
    )

    /** 固定应用是否已安装。未安装的一律忽略，界面与启动都不会因此出错。 */
    fun isInstalled(packageName: String): Boolean = try {
        packageManager.getApplicationInfo(packageName, 0)
        true
    } catch (t: Throwable) {
        false
    }

    private fun entriesFor(specs: List<String>): List<IconEntry> {
        val result = ArrayList<IconEntry>(specs.size)
        for (item in specs) {
            val pkg = item.substringBefore('/')
            if (!isInstalled(pkg)) continue
            val component = item.substringAfter('/', "").ifBlank { null }
            result.add(IconEntry(pkg, labelFor(pkg), component = component))
        }
        return result
    }

    /** 出厂默认图标：未安装的自动跳过，均不带单项锁定。 */
    suspend fun defaultIconEntries(): List<IconEntry> = entriesFor(defaultIconSpecs)

    /**
     * 从悬浮窗启动应用。若遇到部分 ROM 的「后台弹出界面」限制，
     * 退回到 PendingIntent.send()，兼容性更好。
     * 未安装或入口不存在时返回 false，由调用方提示，不抛异常。
     */
    fun launch(packageName: String, component: String? = null): Boolean {
        val intent = buildLaunchIntent(packageName, component) ?: return false
        return try {
            context.startActivity(intent)
            true
        } catch (t: Throwable) {
            try {
                PendingIntent.getActivity(
                    context,
                    packageName.hashCode(),
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                ).send()
                true
            } catch (t2: Throwable) {
                false
            }
        }
    }

    /** 优先使用显式组件启动，其次退回包的默认入口；组件无效或不存在时也自动回落。 */
    private fun buildLaunchIntent(packageName: String, component: String?): Intent? {
        val spec = component?.trim().orEmpty()
        if (spec.isNotEmpty() && !spec.equals("null", ignoreCase = true)) {
            val slash = spec.indexOf('/')
            val pkg = if (slash > 0) spec.substring(0, slash) else packageName
            val raw = if (slash > 0) spec.substring(slash + 1) else spec
            val cls = if (raw.startsWith(".")) pkg + raw else raw
            if (pkg.isNotEmpty() && cls.isNotEmpty()) {
                val componentName = android.content.ComponentName(pkg, cls)
                val exists = try {
                    packageManager.getActivityInfo(componentName, 0)
                    true
                } catch (t: Throwable) {
                    false
                }
                if (exists) {
                    return Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(componentName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
            }
        }
        return try {
            packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
        } catch (t: Throwable) {
            null
        }
    }

    private fun Drawable.toImageBitmap(): ImageBitmap {
        if (this is BitmapDrawable && bitmap != null) return bitmap.asImageBitmap()
        val width = intrinsicWidth.coerceAtLeast(1).coerceAtMost(192)
        val height = intrinsicHeight.coerceAtLeast(1).coerceAtMost(192)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, width, height)
        draw(canvas)
        return bitmap.asImageBitmap()
    }
}
