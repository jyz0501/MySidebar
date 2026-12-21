@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.qianxian.MySidebar.ui.sidebar

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import com.qianxian.MySidebar.ui.theme.Purple
import com.qianxian.MySidebar.ui.theme.Teal
import com.qianxian.MySidebar.ui.theme.TextPrimary
import com.qianxian.MySidebar.ui.theme.TextSecondary

private data class DrawerApps(val loading: Boolean = true, val apps: List<AppInfo> = emptyList())

/**
 * 侧边栏侧滑抽屉：从侧边栏内侧滑出，直接搜索并勾选应用加入侧边栏。
 * 不依赖 Dialog（服务悬浮窗无 Activity token），内容附着在侧边栏面板窗口内。
 */
@Composable
fun SidebarAppDrawer(
    existingPackages: Set<String>,
    onClose: () -> Unit,
    onAdd: (List<AppInfo>) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by produceState(initialValue = DrawerApps()) {
        value = DrawerApps(loading = false, apps = AppContainer.apps.loadLaunchableApps())
    }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }

    val filtered = remember(state.apps, query, existingPackages) {
        state.apps
            .filter { it.packageName !in existingPackages }
            .filter {
                query.isBlank() ||
                    it.label.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
    }
    // 第三方应用优先展示，系统应用置于分割线之后。
    val thirdPartyApps = remember(filtered) { filtered.filter { !it.isSystem } }
    val systemApps = remember(filtered) { filtered.filter { it.isSystem } }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(Color(0xF228283C), Color(0xF2141420))))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.add_apps), color = TextPrimary, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Default.Close, contentDescription = stringResource(R.string.cd_close),
                tint = TextSecondary,
                modifier = Modifier.size(16.dp).clickable(onClick = onClose)
            )
        }

        Spacer(Modifier.height(3.dp))
        @Suppress("DEPRECATION")
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalMinimumInteractiveComponentEnforcement provides false
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_apps), fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(13.dp)) },
                textStyle = TextStyle(fontSize = 11.sp, color = TextPrimary),
                modifier = Modifier.fillMaxWidth().height(34.dp)
            )
        }

        Spacer(Modifier.height(6.dp))
        // 列表区占据抽屉剩余高度（抽屉本身有确定高度），保证底部「添加」按钮始终可达；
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
                    color = TextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(thirdPartyApps, key = { it.packageName }) { app ->
                        AppSelectRow(app, app.packageName in selected) { checked ->
                            selected = if (checked) selected + app.packageName else selected - app.packageName
                        }
                    }
                    if (thirdPartyApps.isNotEmpty() && systemApps.isNotEmpty()) {
                        item(key = "system-divider") {
                            Column(modifier = Modifier.padding(vertical = 5.dp)) {
                                Box(
                                    Modifier.fillMaxWidth().height(1.dp)
                                        .background(Color.White.copy(alpha = 0.12f))
                                )
                                Text(
                                    stringResource(R.string.system_apps),
                                    color = TextSecondary,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                                )
                            }
                        }
                    }
                    items(systemApps, key = { it.packageName }) { app ->
                        AppSelectRow(app, app.packageName in selected) { checked ->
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
                .background(if (selected.isEmpty()) Color(0x33FFFFFF) else Teal.copy(alpha = 0.85f))
                .clickable(enabled = selected.isNotEmpty()) {
                    onAdd(state.apps.filter { it.packageName in selected })
                    selected = emptySet()
                    query = ""
                }
                .padding(vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (selected.isEmpty()) stringResource(R.string.select_apps)
                else stringResource(R.string.add_count, selected.size),
                color = if (selected.isEmpty()) TextSecondary else Color(0xFF062421),
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun AppSelectRow(app: AppInfo, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (checked) Purple.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.03f))
            .clickable { onToggle(!checked) }
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onToggle,
            colors = CheckboxDefaults.colors(checkedColor = Teal, uncheckedColor = TextSecondary),
            modifier = Modifier.size(24.dp)
        )
        AppIcon(app.packageName, size = 26.dp)
        Spacer(Modifier.width(7.dp))
        Text(
            app.label, color = TextPrimary, fontSize = 11.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
