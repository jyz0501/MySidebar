@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.qianxian.MySidebar.ui.sidebar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qianxian.MySidebar.AppContainer
import com.qianxian.MySidebar.R
import com.qianxian.MySidebar.data.AppInfo
import com.qianxian.MySidebar.ui.components.AppIcon
import com.qianxian.MySidebar.ui.theme.SidebarThemeColors
import com.qianxian.MySidebar.ui.theme.Teal

private data class DrawerApps(val loading: Boolean = true, val apps: List<AppInfo> = emptyList())

/**
 * 侧边栏侧滑抽屉：从侧边栏内侧滑出，直接搜索并勾选应用加入侧边栏。
 * 不依赖 Dialog（服务悬浮窗无 Activity token），内容附着在侧边栏面板窗口内。
 */
@Composable
fun SidebarAppDrawer(
    colors: SidebarThemeColors,
    existingPackages: Set<String>,
    locked: Boolean = false,
    onClose: () -> Unit,
    onApply: (List<AppInfo>) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by produceState(initialValue = DrawerApps()) {
        value = DrawerApps(loading = false, apps = AppContainer.apps.loadLaunchableApps())
    }
    var query by remember { mutableStateOf("") }
    // 已添加应用默认勾选，取消勾选即从侧边栏移除。
    var selected by remember(existingPackages) { mutableStateOf(existingPackages) }

    // 展示完整应用列表（含已添加应用）：第三方应用在前，系统应用在分割线之后。
    val filtered = remember(state.apps, query) {
        state.apps.filter {
            query.isBlank() ||
                it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }
    val thirdPartyApps = remember(filtered) { filtered.filter { !it.isSystem } }
    val systemApps = remember(filtered) { filtered.filter { it.isSystem } }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(colors.gradientTop, colors.gradientBottom)))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.add_apps), color = colors.title, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Default.Close, contentDescription = stringResource(R.string.cd_close),
                tint = colors.secondary,
                modifier = Modifier.size(16.dp).clickable(onClick = onClose)
            )
        }

        Spacer(Modifier.height(3.dp))
        // 自定义单行输入框：避开 OutlinedTextField 内部默认内边距/边框对占位文字的裁切。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.searchBackground)
                .border(1.dp, colors.searchBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    Icons.Default.Search, contentDescription = null,
                    tint = colors.secondary, modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(R.string.search_apps),
                            fontSize = 11.sp,
                            color = colors.secondary,
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 11.sp, color = colors.title),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        // 列表区占据抽屉剩余高度（抽屉本身有确定高度），保证底部「应用」按钮始终可达；
        // 不能用 heightIn(max)= 的无界约束，LazyColumn 会测得 0 高度而显示为空白。
        Box(modifier = Modifier.fillMaxWidth().weight(1f).heightIn(min = 80.dp)) {
            if (state.loading) {
                CircularProgressIndicator(
                    color = Teal,
                    modifier = Modifier.size(20.dp).align(Alignment.Center)
                )
            } else if (thirdPartyApps.isEmpty() && systemApps.isEmpty()) {
                Text(
                    stringResource(R.string.no_apps),
                    color = colors.secondary,
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(thirdPartyApps, key = { it.packageName }) { app ->
                        AppSelectRow(
                            app = app,
                            colors = colors,
                            checked = app.packageName in selected,
                            locked = locked
                        ) { checked ->
                            selected = if (checked) selected + app.packageName else selected - app.packageName
                        }
                    }
                    if (thirdPartyApps.isNotEmpty() && systemApps.isNotEmpty()) {
                        item(key = "system-divider") {
                            Column(modifier = Modifier.padding(vertical = 5.dp)) {
                                Box(
                                    Modifier.fillMaxWidth().height(1.dp)
                                        .background(colors.searchBorder)
                                )
                                Text(
                                    stringResource(R.string.system_apps),
                                    color = colors.secondary,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                                )
                            }
                        }
                    }
                    items(systemApps, key = { it.packageName }) { app ->
                        AppSelectRow(
                            app = app,
                            colors = colors,
                            checked = app.packageName in selected,
                            locked = locked
                        ) { checked ->
                            selected = if (checked) selected + app.packageName else selected - app.packageName
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(colors.confirmBackground)
                .clickable {
                    onApply(state.apps.filter { it.packageName in selected })
                    query = ""
                }
                .padding(vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                stringResource(R.string.apply_count, selected.size),
                color = colors.confirmText,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun AppSelectRow(
    app: AppInfo,
    colors: SidebarThemeColors,
    checked: Boolean,
    locked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (checked) colors.rowSelected else colors.rowBackground)
            .clickable(enabled = !locked) { onToggle(!checked) }
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onToggle,
            enabled = !locked,
            colors = CheckboxDefaults.colors(checkedColor = Teal, uncheckedColor = colors.secondary),
            modifier = Modifier.size(24.dp)
        )
        AppIcon(app.packageName, size = 26.dp)
        Spacer(Modifier.width(7.dp))
        Text(
            app.label, color = colors.title, fontSize = 11.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
