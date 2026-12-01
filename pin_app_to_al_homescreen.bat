@echo off
setlocal enabledelayedexpansion
:: ============================================================
:: Pin any APK onto an AL car head-unit first screen.
:: Put your APKs into the "apps" subfolder next to this bat, run it,
:: pick an APK, and choose which system id (icon/text) to reuse.
::
:: Usage:  pin_app_to_al_homescreen.bat [DEVICE]
::   DEVICE : adb serial or IP:port. Omitted -> auto-pick the only device.
::
:: The first-screen icon+text come from the chosen system id (must be an
:: existing ALSystemUIPlug R$drawable/R$string name, e.g. from
:: ALSystemUIPlug_unz/assets/config_apps.json). The picked app launches
:: when that icon is tapped. key_app_list is seeded with the factory 29
:: apps on first write so the factory layout is not wiped.
:: ============================================================
set "APPSDIR=%~dp0apps"

if not exist "%APPSDIR%" (
  md "%APPSDIR%"
  echo [!] 已创建 %APPSDIR%，请把要上屏的 .apk 放进去后重新运行本脚本。
  goto :end
)

:: 1) List APKs under apps\
set "CNT=0"
for %%f in ("%APPSDIR%\*.apk") do (
  set /a CNT+=1
  set "APK!CNT!=%%~f"
  set "NAME!CNT!=%%~nxf"
)
if %CNT%==0 (
  echo [X] %APPSDIR% 下没有 .apk 文件。
  goto :end
)

echo ============================================================
echo 可用 APK（自由选取要上屏的 app）：
echo ============================================================
for /l %%i in (1,1,%CNT%) do echo   %%i^) !NAME%%i!
echo.
set /p "SEL=请选择序号："
if not defined APK%SEL% (
  echo [X] 选择无效：%SEL%
  goto :end
)
set "APK=!APK%SEL%!"
set "APKNAME=!NAME%SEL%!"
echo [*] 已选：%APKNAME%

:: 2) Package name: try aapt, else ask
set "PKG="
for %%e in (aapt aapt2) do (
  if not defined PKG (
    for /f "tokens=2 delims='" %%p in ('%%e dump badging "%APK%" 2^>nul ^| findstr /r "package: name="') do set "PKG=%%p"
  )
)
if not defined PKG (
  set /p "PKG=无法自动识别包名，请手动输入（如 com.qianxian.MySidebar）："
)
if "%PKG%"=="" (
  echo [X] 未提供包名，无法继续。
  goto :end
)
echo [*] 包名：%PKG%

:: 3) System id (icon/text source)
echo.
echo 可选系统 id（决定首屏图标+文字，须为 ALSystemUIPlug 已编译的资源名）：
echo   常用：app_cross(越野表盘) app_smartscene(智能场景) app_theme(个性制造局)
echo         app_voice_assistants(AI小捷) app_map(HUAWEI ADS) app_setting(设置) ...
echo   完整 29 项见固件 ALSystemUIPlug_unz/assets/config_apps.json
echo.
set /p "ID=请输入系统 id（默认 app_cross）："
if "%ID%"=="" set "ID=app_cross"
set "LABEL=%APKNAME%"

:: 4) Resolve device
set "DEVICE=%~1"
if "%DEVICE%"=="" (
  set "N=0"
  for /f "tokens=1" %%d in ('adb devices 2^>nul ^| findstr /r /c:"[0-9].*device$"') do (
    set /a N+=1
    set "DEV!N!=%%d"
  )
  if "!N!"=="0" (echo [X] 未找到 adb 设备，请连接车机或传入 DEVICE 参数。 & goto :end)
  if not "!N!"=="1" (echo [X] 检测到多台设备，请用参数指定，例如：bat 192.168.1.50:5556 & goto :end)
  set "DEVICE=!DEV1!"
)
echo [*] 设备：%DEVICE%

:: 5) AL launcher identity (warn only)
adb -s %DEVICE% shell pm list packages com.autolink.launcher 2>nul | findstr "com.autolink.launcher" >nul
if errorlevel 1 echo [!] 未检测到 com.autolink.launcher，可能不是 AL 车机，继续。

:: 6) Install + verify entry
echo [*] 安装 %APKNAME% ...
adb -s %DEVICE% install -r -g "%APK%" 2>&1 | findstr /i "Success Failure"
adb -s %DEVICE% shell cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.LAUNCHER %PKG% 2>nul | findstr "%PKG%" >nul
if errorlevel 1 (echo [X] %PKG% 无 MAIN+LAUNCHER 入口，无法上屏。 & goto :end)
echo [*] 入口校验 OK。

:: 6.5) 根据包名自动授予悬浮窗权限（appops SYSTEM_ALERT_WINDOW）
echo [*] 授予悬浮窗权限 %PKG% ...
adb -s %DEVICE% shell appops set %PKG% SYSTEM_ALERT_WINDOW allow 2>nul
adb -s %DEVICE% shell appops get %PKG% SYSTEM_ALERT_WINDOW 2>nul | findstr /i "allow" >nul
if errorlevel 1 (
  echo [!] 自动授予失败，请在车机设置中手动允许「悬浮窗」。
) else (
  echo [*] 悬浮窗权限已允许。
)

:: 7) Conflict warning for known native owners
if "%ID%"=="app_cross" (
  adb -s %DEVICE% shell pm list packages com.autolink.hmi.crosscountry 2>nul | findstr "com.autolink.hmi.crosscountry" >nul
  if not errorlevel 1 echo [!] app_cross 原生应用已装，将出现两个同图标。建议换 id。
)

:: 8) Write key_app_list (preserve factory 29 apps on first write)
echo [*] 写入 key_app_list（保留出厂布局）...
set "DEV=%DEVICE%"
set "IDV=%ID%"
set "PKGV=%PKG%"
set "LBLV=%LABEL%"
powershell -NoProfile -Command "$dev=$env:DEV;$id=$env:IDV;$pkg=$env:PKGV;$lbl=$env:LBLV;$factory=@(@{id='app_music_cloud';packagename='com.autolink.music'},@{id='app_aiqiyi';packagename='com.arcvideo.car.iqy.video'},@{id='app_cross';packagename='com.autolink.hmi.crosscountry'},@{id='app_setting';packagename='com.autolink.hmi.carsettings'},@{id='app_blue_phone';packagename='com.autolink.app.btcall'},@{id='app_road_help';packagename='com.autolink.emergencycall'},@{id='app_all_view';packagename='avm'},@{id='app_weather';packagename='com.autolink.app.weather'},@{id='app_record';packagename='com.hikvision.cheryautomobile'},@{id='app_gallery';packagename='com.autolink.app.gallery'},@{id='app_smartscene';packagename='com.autolink.smartscene'},@{id='app_userfeedback';packagename='com.autolink.userfeedback'},@{id='app_automotive';packagename='com.sohu.automotive'},@{id='app_byteautoservice';packagename='com.bytedance.byteautoservice3'},@{id='app_car';packagename='io.dushu.car'},@{id='app_huawei_hicar';packagename='com.autolink.hicar'},@{id='app_iccoa_carlink';packagename='com.autolink.carlink'},@{id='app_apple_car_play';packagename='com.autolink.carplay'},@{id='app_voice_assistants';packagename='com.autolink.voicesetting'},@{id='app_map';packagename='com.mx.navi.bl.t1j'},@{id='app_theme';packagename='com.autolink.app.car.theme'},@{id='app_roadbook';packagename='com.wt.roadbook'},@{id='app_board';packagename='com.c2bmotors.board'},@{id='app_bazaar';packagename='com.autolink.app.appstore'},@{id='app_spark_big_model';packagename='com.iflytek.autofly.autospark'},@{id='app_thunder_ktv';packagename='com.thunder.carplay'},@{id='app_trip_doctor';packagename='com.senseauto.travellinghealthcare'},@{id='app_trip_calendar';packagename='com.autolink.app.calendar'},@{id='app_electronic_manual';packagename='com.autolink.manual'});$raw=(adb -s $dev shell settings get global key_app_list)-join([char]10);$raw=$raw.Trim();$existing=@();if($raw -and $raw -ne 'null'){try{$existing=@((ConvertFrom-Json $raw).apps)}catch{}}$base=if($existing.Count -eq 0){$factory}else{$existing};$apps=@($base|Where-Object{$_.packagename -ne $pkg});$apps+=@{id=$id;label=$lbl;packagename=$pkg;isEdit=$true};$json=@{apps=$apps}|ConvertTo-Json -Compress;$esc=$json -replace [char]34,(([char]92).ToString()+[char]34);$put='settings put global key_app_list '+[char]39+$esc+[char]39;adb -s $dev shell $put;Start-Sleep 1;$back=(adb -s $dev shell settings get global key_app_list)-join([char]10);$back=$back.Trim();try{$b=@((ConvertFrom-Json $back).apps);if(($b|Where-Object{$_.packagename -eq $pkg}).Count -gt 0){'VERIFY_OK: '+$b.Count}else{'VERIFY_FAIL'}}catch{'VERIFY_PARSE_FAIL'}"

:: 9) Refresh first screen
echo [*] 刷新首屏...
adb -s %DEVICE% shell am broadcast -a com.autolink.action_APP_LIST_RESUME 2>nul
adb -s %DEVICE% shell am force-stop com.autolink.launcher 2>nul
adb -s %DEVICE% shell am start -a android.intent.action.HOME 2>nul
echo [+] 完成：首屏 id=%ID% 现在启动 %PKG%（显示系统图标+文字）。
echo [+] 若该应用依赖悬浮窗却弹不出，请在车机设置授予 SYSTEM_ALERT_WINDOW 权限。

:end
pause
endlocal
