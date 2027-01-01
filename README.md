# 轻边栏 (mySidebar)

一个轻量、无广告、不上网的 Android 悬浮侧边栏。从屏幕边缘轻点或滑动即可唤出一条可自定义的图标栏，快速启动常用应用。

## 功能特性

- **边缘手势唤出**：屏幕侧边一条常驻手势条，轻点或向内滑动即展开侧边栏；点击空白处收起。
- **六向停靠**：左/右 × 上/中/下共六种停靠位置，侧边栏与手势条同步移动。
- **外观自定义**：宽度、高度、整体透明度、划出动画速度均可调，在真实悬浮层上实时预览。
- **手势可调**：触发灵敏度（四档参考节点标记、连续可调、不强制吸附）、触发区高度独立调节。
- **应用管理**：在侧边栏上向内侧滑动即可滑出添加抽屉，搜索并勾选应用直接加入；已有图标支持删除 / 锁定 / 排序；出厂默认仅锁定三款内置应用（未安装的自动跳过）。
- **开机自启动**：通过 `BOOT_COMPLETED` 广播恢复悬浮窗服务，并提供跳转系统自启动设置的入口。
- **前台/后台切换**：总开关一键启停；可暂停唤出（保留服务，通知栏提供「收起」操作）。
- **悬浮设置窗**：桌面图标 / 通知栏 / 侧边栏齿轮三个入口统一弹出可拖动的悬浮设置面板，样式参照截图分组（常规 / 侧边栏 / 边缘滑动），位置自动记忆，点击面板外或按返回键关闭。
- **明亮/暗色配色**：设置面板自身可切换明亮与暗色主题；暗色为默认。
- **滑出音效**：展开侧边栏时播放一段极短的卡通式「冒出」音（程序合成，无音频资源）；添加应用抽屉滑出时的音效可在设置中通过「抽屉音效」开关独立控制。

## 技术栈

- Kotlin + Jetpack Compose + Material 3
- 悬浮窗服务（`OverlayService`）+ 前台服务通知
- 配置本地持久化（`DataStore`），导出/导入的内部 JSON 编解码保留
- `minSdk = 26`，`targetSdk = 34`，`compileSdk = 34`
- Release 构建开启 R8 代码压缩与资源压缩（APK 约 1.1 MB）

## 构建与交付

### 本地构建脚本（推荐）
仓库根目录的 `build_apk.bat`（Windows）一键产出按规范命名的 APK：

```bat
build_apk.bat
```

产出文件名形如：`MySidebar_v1.2.7_20261229_v2v3.apk`（纯 ASCII，避免中文路径兼容问题）
- **版本**取自 `version.properties`（`major.minor.patch`，各 0–9）
- **日期**为构建当天 `yyyyMMdd`
- **签名方案**：`v2v3`（v1/v2/v3 均启用；未配置 keystore 时回退 debug 证书）

### 远程自动构建脚本
仓库根目录的 `build_remote.bat`（Windows，需安装并登录 `gh`）一键触发云端构建并取回 APK：

```bat
build_remote.bat
```

流程：推送本地已提交改动到 `main`（若已是最新则手动触发 `build.yml`）→ 等待 GitHub Actions 完成 → 下载 `app-release` 产物并按本地规范命名到 `dist/`。云端配置了 `KEYSTORE_*` secrets 时使用正式签名，可覆盖安装；未配置时回退 debug 签名。

### Gradle / CI
```bash
./gradlew assembleRelease     # 生成 release 包
./gradlew bumpVersion         # 递增版本号（versionCode = major*1000 + minor*100 + patch）
```
GitHub Actions（`.github/workflows/build.yml`）在 push/PR 时于 Ubuntu + JDK17 自动构建并上传 APK 产物；`.github/workflows/release.yml` 在打 `v*` 标签时创建 GitHub Release。

### 签名
启用 APK Signature Scheme **v1 / v2 / v3**。仓库不包含签名文件：复制 `keystore.properties.example` 为 `keystore.properties` 并填写：

```
STORE_FILE=keystore/mysidebar.jks
STORE_PASSWORD=***
KEY_ALIAS=mysidebar
KEY_PASSWORD=***
```

若缺少该文件，release 构建回退到 debug 签名，便于覆盖安装保留配置数据。

## 权限说明

- **悬浮窗（SYSTEM_ALERT_WINDOW）**：必需，侧边栏与手势条显示在其它应用之上。
- **前台服务 / 通知**：常驻服务需要，通知栏常驻图标用于状态提示与收起操作。
- **开机自启动**：`BOOT_COMPLETED` 广播（需同时到系统设置中允许自启动/后台运行）。
- **后台弹出界面**：部分国产 ROM 限制从后台启动 Activity，需在系统设置中允许，否则点击图标仅提示。

## 权限与隐私

不联网、无广告、不收集任何数据；所有配置仅保存在本机。

## 目录概览

```
app/src/main/java/com/qianxian/MySidebar/
├── MainActivity.kt                启动与设置宿主界面
├── service/
│   ├── OverlayService.kt          悬浮窗服务、手势条、面板、动作分发、音效触发
│   └── ServiceController.kt       启停与重启服务
├── data/
│   ├── SidebarSettings.kt         配置模型与取值范围
│   ├── AppRepository.kt           已安装应用、图标、默认与锁定项、启动
│   └── SettingsRepository.kt      配置读写与默认值补齐
├── ui/
│   ├── sidebar/                   悬浮侧边栏（SidebarRoot/Panel/Window）
│   └── settings/                  设置页（外观/手势/图标/通用）
└── util/                          Permissions、SidebarSound 等
```
