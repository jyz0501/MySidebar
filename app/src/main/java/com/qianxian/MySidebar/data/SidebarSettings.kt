package com.qianxian.MySidebar.data

/** 侧边栏停靠方向。 */
enum class Side { LEFT, RIGHT }

/** 侧边栏在屏幕纵向的停靠位置，与 [Side] 组合成左上/左中/左下/右上/右中/右下六种。 */
enum class VerticalAnchor { TOP, CENTER, BOTTOM }

/**
 * 滑出（边缘手势条）位置。
 * FOLLOW 表示跟随侧边栏停靠位置；底边左侧/右侧时手势条横放在屏幕底边，
 * 但侧边栏本体仍停靠在对应侧边中部。
 */
enum class SlidePosition { FOLLOW, BOTTOM_LEFT, BOTTOM_RIGHT }

/** 设置悬浮窗的配色：明亮 / 暗色，与截图中「颜色」下拉一致。 */
enum class SettingsTheme { LIGHT, DARK }

/** 侧边栏上的一个应用快捷方式。locked 为 true 时不可删除、不可移动。 */
data class IconEntry(
    val packageName: String,
    val label: String = "",
    val locked: Boolean = false,
    /** 可选启动组件，形如 "com.autolink.engineermode/.MainActivity"；为空时使用包的默认入口。 */
    val component: String? = null
)

/**
 * 全部用户可调配置。所有数值在写入前统一经过 [sanitized] 约束，
 * 防止从外部导入的配置把界面拖到不可用状态。
 */
data class SidebarSettings(
    val masterEnabled: Boolean = true,
    val paused: Boolean = false,
    val side: Side = Side.LEFT,
    val anchor: VerticalAnchor = VerticalAnchor.CENTER,
    val slidePosition: SlidePosition = SlidePosition.FOLLOW,
    val panelWidthDp: Int = 65,
    val panelHeightPercent: Int = 66,
    val panelAlpha: Float = 0.92f,
    val animationDurationMs: Int = 280,
    val edgeSensitivityDp: Int = 16,
    val triggerHeightPercent: Int = 65,
    val autoStart: Boolean = true,
    /**
     * 前台服务通知是否在锁屏可见（true=VISIBILITY_PRIVATE，false=VISIBILITY_SECRET）。
     * 前台服务通知常驻状态栏，Android 不允许彻底隐藏图标，故仅控制锁屏可见性。
     * JSON 键沿用 showNotificationIcon 以保持旧配置兼容。
     */
    val showNotificationIcon: Boolean = true,
    /** 唤出侧边栏时是否振动（对应截图「边缘滑动设置 · 振动」）。 */
    val vibrationEnabled: Boolean = false,
    /** 图标是否锁定不可拖动/删除（对应截图「侧边栏设置 · 锁定项目」）。 */
    val lockItems: Boolean = false,
    /** 设置悬浮窗配色：明亮 / 暗色。 */
    val settingsTheme: SettingsTheme = SettingsTheme.DARK,
    val icons: List<IconEntry> = emptyList()
) {
    fun sanitized(): SidebarSettings = copy(
        panelWidthDp = panelWidthDp.coerceIn(44, 96),
        panelHeightPercent = panelHeightPercent.coerceIn(25, 85),
        panelAlpha = panelAlpha.coerceIn(0.25f, 1f),
        animationDurationMs = animationDurationMs.coerceIn(80, 1200),
        edgeSensitivityDp = edgeSensitivityDp.coerceIn(6, 64),
        triggerHeightPercent = triggerHeightPercent.coerceIn(15, 100),
        icons = icons
            .map {
                it.copy(
                    packageName = it.packageName.trim(),
                    label = it.label.take(48),
                    component = normalizeComponent(it.component)
                )
            }
            .filter { it.packageName.isNotBlank() }
            .distinctBy { it.packageName }
            .take(40)
    )

    companion object {
        val WIDTH_RANGE = 44f..96f
        val HEIGHT_RANGE = 25f..85f
        val ALPHA_RANGE = 0.25f..1f
        val DURATION_RANGE = 80f..1200f
        val SENSITIVITY_RANGE = 6f..64f
        val TRIGGER_HEIGHT_RANGE = 15f..100f
    }
}

/** 规范化可选的启动组件：空串以及历史版本误写入的字符串 "null" 一律视为未指定。 */
private fun normalizeComponent(raw: String?): String? {
    val spec = raw?.trim().orEmpty()
    return if (spec.isEmpty() || spec.equals("null", ignoreCase = true)) null else spec
}
