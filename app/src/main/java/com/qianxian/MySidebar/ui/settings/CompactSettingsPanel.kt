@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.qianxian.MySidebar.ui.settings

import android.content.res.Configuration
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qianxian.MySidebar.AppContainer
import com.qianxian.MySidebar.BuildConfig
import com.qianxian.MySidebar.R
import com.qianxian.MySidebar.data.SettingsTheme
import com.qianxian.MySidebar.data.Side
import com.qianxian.MySidebar.data.SidebarSettings
import com.qianxian.MySidebar.data.SlidePosition
import com.qianxian.MySidebar.data.VerticalAnchor
import com.qianxian.MySidebar.service.ServiceBridge
import com.qianxian.MySidebar.service.ServiceController
import com.qianxian.MySidebar.ui.theme.Purple
import com.qianxian.MySidebar.ui.theme.PurpleLight
import com.qianxian.MySidebar.ui.theme.Teal
import com.qianxian.MySidebar.ui.theme.resolve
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
    val onboarding by AppContainer.settings.onboarding.collectAsState()
    val context = LocalContext.current
    val systemDark = (LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val colors = panelColors(settings.settingsTheme.resolve(systemDark))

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

        SectionHeader(stringResource(R.string.section_general), colors)
        CompactSection(colors) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    CompactCheckBox(stringResource(R.string.setting_auto_start), settings.autoStart, colors) {
                        AppContainer.settings.update { s -> s.copy(autoStart = it) }
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    CompactCheckBox(stringResource(R.string.setting_lock_screen_notification), settings.showNotificationIcon, colors) {
                        AppContainer.settings.update { s -> s.copy(showNotificationIcon = it) }
                        ServiceBridge.sync()
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    CompactCheckBox(stringResource(R.string.setting_first_demo), onboarding.demoEnabled, colors) {
                        AppContainer.settings.setDemoEnabled(it)
                    }
                }
            }
        }

        SectionHeader(stringResource(R.string.section_sidebar), colors)
        CompactSection(colors) {
            CompactSlider(
                label = stringResource(R.string.setting_width), value = settings.panelWidthDp.toFloat(),
                range = SidebarSettings.WIDTH_RANGE,
                display = "${settings.panelWidthDp} dp", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(panelWidthDp = it.roundToInt()) } }
            CompactSlider(
                label = stringResource(R.string.setting_height), value = settings.panelHeightPercent.toFloat(),
                range = SidebarSettings.HEIGHT_RANGE,
                display = "${settings.panelHeightPercent} %", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(panelHeightPercent = it.roundToInt()) } }
            CompactSlider(
                label = stringResource(R.string.setting_opacity), value = settings.panelAlpha,
                range = SidebarSettings.ALPHA_RANGE,
                display = "${(settings.panelAlpha * 100).roundToInt()} %", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(panelAlpha = it) } }
            CompactSlider(
                label = stringResource(R.string.setting_animation_speed), value = settings.animationDurationMs.toFloat(),
                range = SidebarSettings.DURATION_RANGE,
                display = "${settings.animationDurationMs} ms", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(animationDurationMs = it.roundToInt()) } }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDropdown(
                    label = stringResource(R.string.setting_color),
                    selected = stringResource(settings.settingsTheme.labelRes()),
                    options = listOf(
                        stringResource(R.string.theme_auto) to SettingsTheme.AUTO,
                        stringResource(R.string.theme_light) to SettingsTheme.LIGHT,
                        stringResource(R.string.theme_dark) to SettingsTheme.DARK
                    ),
                    colors = colors, modifier = Modifier.weight(1f)
                ) { AppContainer.settings.update { s -> s.copy(settingsTheme = it) } }
                Spacer(Modifier.width(12.dp))
                CheckBoxRow(stringResource(R.string.setting_lock_items), settings.lockItems, colors) {
                    AppContainer.settings.update { s -> s.copy(lockItems = it) }
                }
            }
        }

        SectionHeader(stringResource(R.string.section_edge_gesture), colors)
        CompactSection(colors) {
            CompactSlider(
                label = stringResource(R.string.setting_sensitivity), value = settings.edgeSensitivityDp.toFloat(),
                range = SidebarSettings.SENSITIVITY_RANGE,
                display = "${settings.edgeSensitivityDp} dp", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(edgeSensitivityDp = it.roundToInt()) } }
            CompactSlider(
                label = stringResource(R.string.setting_height), value = settings.triggerHeightPercent.toFloat(),
                range = SidebarSettings.TRIGGER_HEIGHT_RANGE,
                display = "${settings.triggerHeightPercent} %", colors = colors
            ) { AppContainer.settings.update { s -> s.copy(triggerHeightPercent = it.roundToInt()) } }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactDropdown(
                    label = stringResource(R.string.setting_position),
                    selected = stringResource(positionLabelRes(settings)),
                    options = positionOptions(), colors = colors, modifier = Modifier.weight(1f)
                ) { option ->
                    AppContainer.settings.update { s ->
                        s.copy(
                            side = option.side,
                            anchor = option.anchor,
                            slidePosition = option.slidePosition
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                CheckBoxRow(stringResource(R.string.setting_drawer_sound), settings.drawerSoundEnabled, colors) {
                    AppContainer.settings.update { s -> s.copy(drawerSoundEnabled = it) }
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
                stringResource(R.string.auto_start_settings),
                color = Teal, fontSize = 10.sp,
                modifier = Modifier.clickable { Permissions.openAutoStartSettings(context) }
            )
        }
    }
}

private fun SettingsTheme.labelRes(): Int = when (this) {
    SettingsTheme.AUTO -> R.string.theme_auto
    SettingsTheme.LIGHT -> R.string.theme_light
    SettingsTheme.DARK -> R.string.theme_dark
}

private data class PositionOption(
    val side: Side,
    val anchor: VerticalAnchor,
    val slidePosition: SlidePosition
)

private fun positionLabelRes(s: SidebarSettings): Int = when (s.slidePosition) {
    SlidePosition.BOTTOM_LEFT -> R.string.position_bottom_left
    SlidePosition.BOTTOM_RIGHT -> R.string.position_bottom_right
    SlidePosition.FOLLOW -> when (s.side) {
        Side.LEFT -> when (s.anchor) {
            VerticalAnchor.TOP -> R.string.position_left_top
            VerticalAnchor.CENTER -> R.string.position_left_center
            VerticalAnchor.BOTTOM -> R.string.position_left_bottom
        }
        Side.RIGHT -> when (s.anchor) {
            VerticalAnchor.TOP -> R.string.position_right_top
            VerticalAnchor.CENTER -> R.string.position_right_center
            VerticalAnchor.BOTTOM -> R.string.position_right_bottom
        }
    }
}

@Composable
private fun positionOptions(): List<Pair<String, PositionOption>> = listOf(
    stringResource(R.string.position_left_top) to PositionOption(Side.LEFT, VerticalAnchor.TOP, SlidePosition.FOLLOW),
    stringResource(R.string.position_left_center) to PositionOption(Side.LEFT, VerticalAnchor.CENTER, SlidePosition.FOLLOW),
    stringResource(R.string.position_left_bottom) to PositionOption(Side.LEFT, VerticalAnchor.BOTTOM, SlidePosition.FOLLOW),
    stringResource(R.string.position_right_top) to PositionOption(Side.RIGHT, VerticalAnchor.TOP, SlidePosition.FOLLOW),
    stringResource(R.string.position_right_center) to PositionOption(Side.RIGHT, VerticalAnchor.CENTER, SlidePosition.FOLLOW),
    stringResource(R.string.position_right_bottom) to PositionOption(Side.RIGHT, VerticalAnchor.BOTTOM, SlidePosition.FOLLOW),
    stringResource(R.string.position_bottom_left) to PositionOption(Side.LEFT, VerticalAnchor.CENTER, SlidePosition.BOTTOM_LEFT),
    stringResource(R.string.position_bottom_right) to PositionOption(Side.RIGHT, VerticalAnchor.CENTER, SlidePosition.BOTTOM_RIGHT)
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
        Image(
            painter = painterResource(R.drawable.ic_launcher),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
        )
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
                stringResource(if (settings.masterEnabled) R.string.master_on else R.string.master_off),
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.Default.Close, contentDescription = stringResource(R.string.cd_close_settings),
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

/** 常规设置三项同行时使用：更小的复选框与字号，避免 300dp 面板内文字被挤压。 */
@Composable
private fun CompactCheckBox(
    label: String,
    checked: Boolean,
    colors: PanelColors,
    onChange: (Boolean) -> Unit
) {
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
            modifier = Modifier.size(20.dp)
        )
        Text(label, color = colors.primary, fontSize = 9.sp, maxLines = 1)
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

