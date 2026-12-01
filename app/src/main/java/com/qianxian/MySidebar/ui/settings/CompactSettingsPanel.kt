@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.qianxian.MySidebar.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qianxian.MySidebar.AppContainer
import com.qianxian.MySidebar.BuildConfig
import com.qianxian.MySidebar.data.SettingsTheme
import com.qianxian.MySidebar.data.Side
import com.qianxian.MySidebar.data.SidebarSettings
import com.qianxian.MySidebar.data.VerticalAnchor
import com.qianxian.MySidebar.service.ServiceBridge
import com.qianxian.MySidebar.service.ServiceController
import com.qianxian.MySidebar.ui.theme.Purple
import com.qianxian.MySidebar.ui.theme.PurpleLight
import com.qianxian.MySidebar.ui.theme.Teal
import com.qianxian.MySidebar.util.Permissions
import kotlin.math.roundToInt

private data class PanelColors(
    val background: Color,
    val header: Color,
    val section: Color,
    val content: Color,
    val primary: Color,
    val secondary: Color,
    val track: Color,
    val border: Color
)

@Composable
private fun panelColors(theme: SettingsTheme): PanelColors = if (theme == SettingsTheme.LIGHT) {
    PanelColors(
        background = Color(0xFFF4F4F8),
        header = Color(0xFFE6E6EE),
        section = Color(0xFFE1E1EA),
        content = Color(0xFFFFFFFF),
        primary = Color(0xFF1C1C28),
        secondary = Color(0xFF64647A),
        track = Color(0xFFD8D8E4),
        border = Color(0x22000000)
    )
} else {
    PanelColors(
        background = Color(0xE81C1C28),
        header = Color(0xFF262634),
        section = Color(0xFF242430),
        content = Color(0xFF1E1E2A),
        primary = Color(0xFFFFFFFF),
        secondary = Color(0xFFA0A0B4),
        track = Color(0xFF353545),
        border = Color(0x22FFFFFF)
    )
}

/**
 * 仿截图紧凑设置面板：标题栏 + 常规设置 + 侧边栏设置 + 边缘滑动设置，
 * 所有控件直接读写 SettingsRepository，改动即时生效。
 */
@Composable
fun CompactSettingsPanel(
    onClose: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    maxHeightDp: Int = 520
) {
    val settings by AppContainer.settings.settings.collectAsState()
    val context = LocalContext.current
    val colors = panelColors(settings.settingsTheme)

    Column(
        modifier = Modifier
            .widthIn(max = 300.dp)
            .heightIn(max = maxHeightDp.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.background)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .verticalScroll(rememberScrollState())
    ) {
        CompactHeader(
            settings = settings,
            colors = colors,
            onDrag = onDrag,
            onDragEnd = onDragEnd,
            onClose = onClose
        )

        SectionHeader("常规设置", colors)
        CompactSection(colors) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    CheckBoxRow("开机启动", settings.autoStart, colors) {
                        AppContainer.settings.update { s -> s.copy(autoStart = it) }
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    CheckBoxRow("锁屏显示通知", settings.showNotificationIcon, colors) {
                        AppContainer.settings.update { s -> s.copy(showNotificationIcon = it) }
                        ServiceBridge.sync()
                    }
                }
            }
        }

        SectionHeader("侧边栏设置", colors)
        CompactSection(colors) {
            CompactSlider(
                label = "宽度", value = settings.panelWidthDp.toFloat(),
                range = SidebarSettings.WIDTH_RANGE,
                display = "${settings.panelWidthDp} dp", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(panelWidthDp = it.roundToInt()) } }
            CompactSlider(
                label = "高度", value = settings.panelHeightPercent.toFloat(),
                range = SidebarSettings.HEIGHT_RANGE,
                display = "${settings.panelHeightPercent} %", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(panelHeightPercent = it.roundToInt()) } }
            CompactSlider(
                label = "透明度", value = settings.panelAlpha,
                range = SidebarSettings.ALPHA_RANGE,
                display = "${(settings.panelAlpha * 100).roundToInt()} %", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(panelAlpha = it) } }
            CompactSlider(
                label = "动画速度", value = settings.animationDurationMs.toFloat(),
                range = SidebarSettings.DURATION_RANGE,
                display = "${settings.animationDurationMs} ms", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(animationDurationMs = it.roundToInt()) } }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDropdown(
                    label = "颜色", selected = settings.settingsTheme.label,
                    options = listOf("明亮" to SettingsTheme.LIGHT, "暗色" to SettingsTheme.DARK),
                    colors = colors, modifier = Modifier.weight(1f)
                ) { AppContainer.settings.update { s -> s.copy(settingsTheme = it) } }
                Spacer(Modifier.width(12.dp))
                CheckBoxRow("锁定项目", settings.lockItems, colors) {
                    AppContainer.settings.update { s -> s.copy(lockItems = it) }
                }
            }
        }

        SectionHeader("边缘滑动设置", colors)
        CompactSection(colors) {
            CompactSlider(
                label = "灵敏度", value = settings.edgeSensitivityDp.toFloat(),
                range = SidebarSettings.SENSITIVITY_RANGE,
                display = "${settings.edgeSensitivityDp} dp", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(edgeSensitivityDp = it.roundToInt()) } }
            CompactSlider(
                label = "高度", value = settings.triggerHeightPercent.toFloat(),
                range = SidebarSettings.TRIGGER_HEIGHT_RANGE,
                display = "${settings.triggerHeightPercent} %", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(triggerHeightPercent = it.roundToInt()) } }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDropdown(
                    label = "位置", selected = positionLabel(settings),
                    options = positionOptions(), colors = colors, modifier = Modifier.weight(1f)
                ) { (side, anchor) ->
                    AppContainer.settings.update { s -> s.copy(side = side, anchor = anchor) }
                }
                Spacer(Modifier.width(12.dp))
                CheckBoxRow("振动", settings.vibrationEnabled, colors) {
                    AppContainer.settings.update { s -> s.copy(vibrationEnabled = it) }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${stringResource(com.qianxian.MySidebar.R.string.app_name)} v${BuildConfig.VERSION_NAME}",
                color = colors.secondary, fontSize = 10.sp
            )
            Text(
                "自启动设置",
                color = Teal, fontSize = 10.sp,
                modifier = Modifier.clickable { Permissions.openAutoStartSettings(context) }
            )
        }
    }
}

private val SettingsTheme.label: String get() = if (this == SettingsTheme.LIGHT) "明亮" else "暗色"

private fun positionLabel(s: SidebarSettings): String = when (s.side) {
    Side.LEFT -> when (s.anchor) {
        VerticalAnchor.TOP -> "左上方"
        VerticalAnchor.CENTER -> "左中方"
        VerticalAnchor.BOTTOM -> "左下方"
    }
    Side.RIGHT -> when (s.anchor) {
        VerticalAnchor.TOP -> "右上方"
        VerticalAnchor.CENTER -> "右中方"
        VerticalAnchor.BOTTOM -> "右下方"
    }
}

private fun positionOptions(): List<Pair<String, Pair<Side, VerticalAnchor>>> = listOf(
    "左上方" to (Side.LEFT to VerticalAnchor.TOP),
    "左中方" to (Side.LEFT to VerticalAnchor.CENTER),
    "左下方" to (Side.LEFT to VerticalAnchor.BOTTOM),
    "右上方" to (Side.RIGHT to VerticalAnchor.TOP),
    "右中方" to (Side.RIGHT to VerticalAnchor.CENTER),
    "右下方" to (Side.RIGHT to VerticalAnchor.BOTTOM)
)

@Composable
private fun CompactHeader(
    settings: SidebarSettings,
    colors: PanelColors,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.header)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { _, amount -> onDrag(amount.x, amount.y) },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() }
                )
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.linearGradient(listOf(Purple, Teal))),
            contentAlignment = Alignment.Center
        ) {
            Text("▥", color = Color.White, fontSize = 15.sp)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            stringResource(com.qianxian.MySidebar.R.string.app_name),
            color = colors.primary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (settings.masterEnabled) Purple else colors.track)
                .clickable {
                    val next = !settings.masterEnabled
                    AppContainer.settings.update { it.copy(masterEnabled = next) }
                    ServiceBridge.sync()
                }
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                if (settings.masterEnabled) "开" else "关",
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.Default.Close, contentDescription = "关闭设置",
            tint = colors.secondary,
            modifier = Modifier.size(18.dp).clickable(onClick = onClose)
        )
    }
}

@Composable
private fun SectionHeader(title: String, colors: PanelColors) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.section)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(title, color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun CompactSection(colors: PanelColors, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.content)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) { content() }
}

@Composable
private fun CheckBoxRow(label: String, checked: Boolean, colors: PanelColors, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(
                checkedColor = Teal, uncheckedColor = colors.secondary, checkmarkColor = Color.White
            ),
            modifier = Modifier.size(28.dp)
        )
        Text(label, color = colors.primary, fontSize = 12.sp)
    }
}

@Composable
private fun CompactSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    colors: PanelColors,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = colors.primary, fontSize = 12.sp)
            Text(display, color = Teal, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        @Suppress("DEPRECATION")
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalMinimumInteractiveComponentEnforcement provides false
        ) {
            Slider(
                value = value.coerceIn(range),
                onValueChange = onValueChange,
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = Teal,
                    activeTrackColor = PurpleLight,
                    inactiveTrackColor = colors.track
                ),
                modifier = Modifier.fillMaxWidth().height(22.dp)
            )
        }
    }
}

@Composable
private fun <T> CompactDropdown(
    label: String,
    selected: String,
    options: List<Pair<String, T>>,
    colors: PanelColors,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(colors.track)
                .clickable { expanded = !expanded }
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("$label  ", color = colors.secondary, fontSize = 12.sp)
            Text(selected, color = colors.primary, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("▾", color = colors.secondary, fontSize = 11.sp)
        }
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.content)
                    .border(1.dp, colors.border, RoundedCornerShape(8.dp))
            ) {
                options.forEach { (text, value) ->
                    Text(
                        text, color = if (text == selected) Teal else colors.primary,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(value); expanded = false }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

