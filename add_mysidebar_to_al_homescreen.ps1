<#
.SYNOPSIS
    Install MySidebar on an AL car head-unit and pin it to the first-screen
    via Settings.Global["key_app_list"].

.DESCRIPTION
    Implements the procedure from the "AL-Launcher-FirstScreen-Config" tech doc:
      1. detect AL launcher (com.autolink.launcher)
      2. install APK and verify MAIN+LAUNCHER entry
      3. write key_app_list (Append/Replace) with proper JSON escaping
      4. read-back verification
      5. refresh first screen (broadcast + restart launcher)
      6. conflict avoidance (duplicate package / duplicate id / native owner)

    IMPORTANT: once key_app_list is non-empty, the head-unit stops falling
    back to its factory 29-item list. So on first write we seed with the
    built-in factory 29 apps + the target, to avoid wiping the factory layout.

    The first-screen icon+text are decided by -Id (must be an existing
    ALSystemUIPlug R$drawable/R$string name, e.g. app_cross). -Label is
    stored only and is NOT shown on the first screen (text comes from
    R$string.<Id>).

.EXAMPLE
    .\add_mysidebar_to_al_homescreen.ps1                       # auto-pick device, app_cross, install+append
    .\add_mysidebar_to_al_homescreen.ps1 -Device 192.168.1.50:5556 -SkipInstall
    .\add_mysidebar_to_al_homescreen.ps1 -Id app_smartscene     # avoid off-road duplicate icon
#>

param(
    [string]$Device = "",
    [string]$Apk = "",
    [string]$Id = "app_cross",
    [string]$Package = "com.qianxian.MySidebar",
    [string]$Label = "MySidebar",
    [ValidateSet("Append","Replace")][string]$Mode = "Append",
    [switch]$SkipInstall
)

$ErrorActionPreference = "Stop"

# id -> native owner package (from ALSystemUIPlug/assets/config_apps.json).
# Used only to warn about a duplicate first-screen icon.
$idOwner = @{
    app_music_cloud="com.autolink.music"; app_aiqiyi="com.arcvideo.car.iqy.video";
    app_cross="com.autolink.hmi.crosscountry"; app_setting="com.autolink.hmi.carsettings";
    app_blue_phone="com.autolink.app.btcall"; app_road_help="com.autolink.emergencycall";
    app_all_view="avm"; app_weather="com.autolink.app.weather";
    app_record="com.hikvision.cheryautomobile"; app_gallery="com.autolink.app.gallery";
    app_smartscene="com.autolink.smartscene"; app_userfeedback="com.autolink.userfeedback";
    app_automotive="com.sohu.automotive"; app_byteautoservice="com.bytedance.byteautoservice3";
    app_car="io.dushu.car"; app_huawei_hicar="com.autolink.hicar";
    app_iccoa_carlink="com.autolink.carlink"; app_apple_car_play="com.autolink.carplay";
    app_voice_assistants="com.autolink.voicesetting"; app_map="com.mx.navi.bl.t1j";
    app_theme="com.autolink.app.car.theme"; app_roadbook="com.wt.roadbook";
    app_board="com.c2bmotors.board"; app_bazaar="com.autolink.app.appstore";
    app_spark_big_model="com.iflytek.autofly.autospark"; app_thunder_ktv="com.thunder.carplay";
    app_trip_doctor="com.senseauto.travellinghealthcare"; app_trip_calendar="com.autolink.app.calendar";
    app_electronic_manual="com.autolink.manual"
}

# Factory 29-item first-screen list (config_apps.json). Seeded only when
# key_app_list is currently empty, so we don't wipe the factory layout.
$factoryApps = @(
    [PSCustomObject]@{id="app_music_cloud";label="NetEase";packagename="com.autolink.music"}
    [PSCustomObject]@{id="app_aiqiyi";label="iQiyi";packagename="com.arcvideo.car.iqy.video"}
    [PSCustomObject]@{id="app_cross";label="OffRoad";packagename="com.autolink.hmi.crosscountry"}
    [PSCustomObject]@{id="app_setting";label="Settings";packagename="com.autolink.hmi.carsettings"}
    [PSCustomObject]@{id="app_blue_phone";label="BTPhone";packagename="com.autolink.app.btcall"}
    [PSCustomObject]@{id="app_road_help";label="Roadside";packagename="com.autolink.emergencycall"}
    [PSCustomObject]@{id="app_all_view";label="AVM";packagename="avm"}
    [PSCustomObject]@{id="app_weather";label="Weather";packagename="com.autolink.app.weather"}
    [PSCustomObject]@{id="app_record";label="DVR";packagename="com.hikvision.cheryautomobile"}
    [PSCustomObject]@{id="app_gallery";label="Gallery";packagename="com.autolink.app.gallery"}
    [PSCustomObject]@{id="app_smartscene";label="SmartScene";packagename="com.autolink.smartscene"}
    [PSCustomObject]@{id="app_userfeedback";label="Feedback";packagename="com.autolink.userfeedback"}
    [PSCustomObject]@{id="app_automotive";label="Sohu";packagename="com.sohu.automotive"}
    [PSCustomObject]@{id="app_byteautoservice";label="Carfish";packagename="com.bytedance.byteautoservice3"}
    [PSCustomObject]@{id="app_car";label="Fanshu";packagename="io.dushu.car"}
    [PSCustomObject]@{id="app_huawei_hicar";label="HiCar";packagename="com.autolink.hicar"}
    [PSCustomObject]@{id="app_iccoa_carlink";label="Carlink";packagename="com.autolink.carlink"}
    [PSCustomObject]@{id="app_apple_car_play";label="CarPlay";packagename="com.autolink.carplay"}
    [PSCustomObject]@{id="app_voice_assistants";label="AIAssistant";packagename="com.autolink.voicesetting"}
    [PSCustomObject]@{id="app_map";label="HUAWEI ADS";packagename="com.mx.navi.bl.t1j"}
    [PSCustomObject]@{id="app_theme";label="Theme";packagename="com.autolink.app.car.theme"}
    [PSCustomObject]@{id="app_roadbook";label="Roadbook";packagename="com.wt.roadbook"}
    [PSCustomObject]@{id="app_board";label="Pay";packagename="com.c2bmotors.board"}
    [PSCustomObject]@{id="app_bazaar";label="AppStore";packagename="com.autolink.app.appstore"}
    [PSCustomObject]@{id="app_spark_big_model";label="Spark";packagename="com.iflytek.autofly.autospark"}
    [PSCustomObject]@{id="app_thunder_ktv";label="KTV";packagename="com.thunder.carplay"}
    [PSCustomObject]@{id="app_trip_doctor";label="TravelDoc";packagename="com.senseauto.travellinghealthcare"}
    [PSCustomObject]@{id="app_trip_calendar";label="Calendar";packagename="com.autolink.app.calendar"}
    [PSCustomObject]@{id="app_electronic_manual";label="Manual";packagename="com.autolink.manual"}
)

function Run-AdbShell {
    param([string]$Command)
    $argsArr = if ($Device) { @('-s', $Device, 'shell', $Command) } else { @('shell', $Command) }
    & adb @argsArr 2>&1
}

# 1) Resolve device
if (-not $Device) {
    $lines = @(adb devices 2>&1 | Where-Object { $_ -match "`t(device|emulator)" })
    if ($lines.Count -eq 0) { Write-Error "No adb device found. Connect the car or pass -Device."; exit 1 }
    if ($lines.Count -gt 1) { Write-Error "Multiple devices: $($lines -join ', '). Pass -Device."; exit 1 }
    $Device = ($lines[0] -split "`t")[0]
}
Write-Host "[*] Device: $Device"

# 2) Verify AL launcher identity
$launcher = (Run-AdbShell "pm list packages com.autolink.launcher") -join "`n"
if ($launcher -notmatch "com.autolink.launcher") {
    Write-Warning "com.autolink.launcher NOT found - may not be an AL head-unit. key_app_list is universal Settings.Global, continuing anyway."
}

# 3) Install APK
if (-not $SkipInstall) {
    if (-not $Apk) { $Apk = Join-Path $PSScriptRoot "app\build\outputs\apk\release\app-release.apk" }
    if (-not (Test-Path $Apk)) { Write-Error "APK not found: $Apk"; exit 1 }
    Write-Host "[*] Installing $Apk ..."
    $inst = (adb -s $Device install -r -g "$Apk" 2>&1) -join "`n"
    Write-Host $inst
    if ($inst -notmatch "Success") { Write-Error "Install failed."; exit 1 }
} else {
    Write-Host "[*] Skipping install (-SkipInstall)."
}

# 3.5) Auto-grant overlay permission (SYSTEM_ALERT_WINDOW) by package name
Write-Host "[*] Granting overlay permission for $Package ..."
Run-AdbShell "appops set $Package SYSTEM_ALERT_WINDOW allow" | Out-Null
$overlayOp = (Run-AdbShell "appops get $Package SYSTEM_ALERT_WINDOW") -join "`n"
if ($overlayOp -match "allow") {
    Write-Host "[+] Overlay permission granted."
} else {
    Write-Warning "Auto-grant failed - allow 'Display over other apps' manually in car Settings. Current: $overlayOp"
}

# 4) Verify MAIN+LAUNCHER entry
$resolve = (Run-AdbShell "cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $Package") -join "`n"
if ($resolve -notmatch [regex]::Escape($Package)) {
    Write-Error "No MAIN+LAUNCHER activity for $Package (resolve-activity empty). Cannot pin to first screen."
    exit 1
}
Write-Host "[*] Entry activity OK."

# 5) Conflict avoidance
$installedPkg = (Run-AdbShell "pm list packages $Package") -join "`n"
if ($installedPkg -notmatch "package:$Package") { Write-Warning "$Package not listed as installed (install may still be finishing)." }

if ($idOwner.ContainsKey($Id)) {
    $owner = $idOwner[$Id]
    $ownerInstalled = (Run-AdbShell "pm list packages $owner") -join "`n"
    if ($ownerInstalled -match "package:$owner") {
        Write-Warning "id '$Id' natively belongs to $owner, which IS installed. The first screen will show TWO icons with the system text for '$Id' (one launches $owner, one launches $Package). Use -Id with a free slot, e.g. app_smartscene / app_theme / app_voice_assistants."
    }
}

# 6) Read existing list
$raw = ((Run-AdbShell "settings get global key_app_list") -join "`n").Trim()
$existingApps = @()
if ($raw -and $raw -ne "null") {
    try { $existingApps = @((ConvertFrom-Json $raw).apps) } catch { Write-Warning "Existing key_app_list unparseable, treating as empty." }
}

if ($existingApps.Count -eq 0) {
    Write-Host "[*] key_app_list empty -> seeding with factory 29 apps + target (preserves factory layout)."
    $baseline = $factoryApps
} else {
    $baseline = $existingApps
}

if (($baseline | Where-Object { $_.packagename -eq $Package }).Count -gt 0) {
    Write-Host "[*] $Package already in first screen; refreshing its entry."
}
$dupId = $baseline | Where-Object { $_.id -eq $Id -and $_.packagename -ne $Package }
if ($dupId) {
    Write-Warning "id '$Id' already used by $($dupId.packagename) in first screen. Adding $Package with same id creates a duplicate icon."
}

# 7) Build new list
$item = [PSCustomObject]@{ id=$Id; label=$Label; packagename=$Package; isEdit=$true }
if ($Mode -eq "Append") {
    $apps = @($baseline | Where-Object { $_.packagename -ne $Package })
    $apps += $item
} else {
    $apps = @($item)
}
$root = [PSCustomObject]@{ apps = $apps }
$json = $root | ConvertTo-Json -Compress
$escaped = $json -replace '"', '\"'

# 8) Write (escaped double-quotes + single-quote wrap, per tech doc section 2.7)
Write-Host "[*] Writing key_app_list ($Mode) with $($apps.Count) item(s)..."
$put = "settings put global key_app_list '$escaped'"
$wr = (Run-AdbShell $put) -join "`n"
Write-Host $wr

# 9) Read-back verify
Start-Sleep -Seconds 1
$back = ((Run-AdbShell "settings get global key_app_list") -join "`n").Trim()
try {
    $backApps = @((ConvertFrom-Json $back).apps)
    if (($backApps | Where-Object { $_.packagename -eq $Package }).Count -gt 0) {
        Write-Host "[+] Verified: $Package present in key_app_list ($($backApps.Count) items)."
    } else {
        Write-Warning "Verification FAILED: $Package not found after write. Raw: $back"
    }
} catch {
    Write-Warning "Verification parse failed. Raw: $back"
}

# 10) Refresh first screen
Write-Host "[*] Refreshing first screen..."
Run-AdbShell "am broadcast -a com.autolink.action_APP_LIST_RESUME" | Out-Null
Run-AdbShell "am force-stop com.autolink.launcher" | Out-Null
Run-AdbShell "am start -a android.intent.action.HOME" | Out-Null
Write-Host "[+] Done. First-screen icon for '$Id' now launches $Package (system icon/text). If the sidebar does not appear, grant overlay/SYSTEM_ALERT_WINDOW permission for $Package in car Settings."
