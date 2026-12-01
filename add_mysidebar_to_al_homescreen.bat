@echo off
setlocal enabledelayedexpansion
:: ============================================================
:: Install MySidebar to AL car head-unit first screen (key_app_list).
:: Usage:
::   add_mysidebar_to_al_homescreen.bat [DEVICE] [ID]
::     DEVICE : adb serial or IP:port. Omitted -> auto-pick the only device.
::     ID     : first-screen icon id (must be an existing ALSystemUIPlug
::              R$drawable/R$string name). Default app_cross (OffRoad).
::
:: NOTE: once key_app_list is non-empty the head-unit stops falling back
:: to its factory 29-item list, so on first write we seed with the built-in
:: factory 29 apps + the target to avoid wiping the factory layout.
:: The first-screen icon/text are decided by ID (label is stored only).
:: ============================================================
set "DEVICE=%~1"
if not "%~2"=="" set "ID=%~2"
if "%ID%"=="" set "ID=app_cross"
set "PKG=com.qianxian.MySidebar"
set "LABEL=MySidebar"
set "APK=%~dp0app\build\outputs\apk\release\app-release.apk"

:: 1) Resolve device
if "%DEVICE%"=="" (
  set "N=0"
  for /f "tokens=1" %%d in ('adb devices 2^>nul ^| findstr /r /c:"[0-9].*device$"') do (
    set /a N+=1
    set "DEV!N!=%%d"
  )
  if "!N!"=="0" (echo [X] No adb device found. Connect the car or pass DEVICE. & goto :eof)
  if not "!N!"=="1" (echo [X] Multiple devices: DEV1=!DEV1! DEV2=!DEV2! ... pass one as argument. & goto :eof)
  set "DEVICE=!DEV1!"
)
echo [*] Device: %DEVICE%

:: 2) AL launcher identity (warn only)
adb -s %DEVICE% shell pm list packages com.autolink.launcher 2>nul | findstr "com.autolink.launcher" >nul
if errorlevel 1 echo [!] com.autolink.launcher NOT found - may not be an AL head-unit, continuing anyway.

:: 3) Install APK
if exist "%APK%" (
  echo [*] Installing %APK% ...
  adb -s %DEVICE% install -r -g "%APK%" 2>&1 | findstr /i "Success Failure"
) else (
  echo [!] APK not found: %APK%  (use -SkipInstall equivalent? just place the built APK there)
)

:: 3.5) Auto-grant overlay permission (SYSTEM_ALERT_WINDOW) by package name
echo [*] Granting overlay permission for %PKG% ...
adb -s %DEVICE% shell appops set %PKG% SYSTEM_ALERT_WINDOW allow 2>nul
adb -s %DEVICE% shell appops get %PKG% SYSTEM_ALERT_WINDOW 2>nul | findstr /i "allow" >nul
if errorlevel 1 (
  echo [!] Auto-grant failed - allow "Display over other apps" manually in car Settings.
) else (
  echo [*] Overlay permission granted.
)

:: 4) Verify MAIN+LAUNCHER entry
adb -s %DEVICE% shell cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.LAUNCHER %PKG% 2>nul | findstr "%PKG%" >nul
if errorlevel 1 (echo [X] No MAIN+LAUNCHER for %PKG% - cannot pin to first screen. & goto :eof)
echo [*] Entry activity OK.

:: 5) Conflict warning: native owner of the chosen id
if "%ID%"=="app_cross" (
  adb -s %DEVICE% shell pm list packages com.autolink.hmi.crosscountry 2>nul | findstr "com.autolink.hmi.crosscountry" >nul
  if not errorlevel 1 echo [!] app_cross natively belongs to com.autolink.hmi.crosscountry which IS installed - two "OffRoad" icons will appear. Pass a free id, e.g. app_smartscene.
) else (
  echo [*] Using id=%ID% (icon/text come from system R$string.%ID%).
)

:: 6) Write key_app_list via inline PowerShell (JSON merge + escape, preserves factory layout)
echo [*] Writing key_app_list ...
set "DEV=%DEVICE%"
set "IDV=%ID%"
set "PKGV=%PKG%"
set "LBLV=%LABEL%"
powershell -NoProfile -Command "$dev=$env:DEV;$id=$env:IDV;$pkg=$env:PKGV;$lbl=$env:LBLV;$factory=@(@{id='app_music_cloud';packagename='com.autolink.music'},@{id='app_aiqiyi';packagename='com.arcvideo.car.iqy.video'},@{id='app_cross';packagename='com.autolink.hmi.crosscountry'},@{id='app_setting';packagename='com.autolink.hmi.carsettings'},@{id='app_blue_phone';packagename='com.autolink.app.btcall'},@{id='app_road_help';packagename='com.autolink.emergencycall'},@{id='app_all_view';packagename='avm'},@{id='app_weather';packagename='com.autolink.app.weather'},@{id='app_record';packagename='com.hikvision.cheryautomobile'},@{id='app_gallery';packagename='com.autolink.app.gallery'},@{id='app_smartscene';packagename='com.autolink.smartscene'},@{id='app_userfeedback';packagename='com.autolink.userfeedback'},@{id='app_automotive';packagename='com.sohu.automotive'},@{id='app_byteautoservice';packagename='com.bytedance.byteautoservice3'},@{id='app_car';packagename='io.dushu.car'},@{id='app_huawei_hicar';packagename='com.autolink.hicar'},@{id='app_iccoa_carlink';packagename='com.autolink.carlink'},@{id='app_apple_car_play';packagename='com.autolink.carplay'},@{id='app_voice_assistants';packagename='com.autolink.voicesetting'},@{id='app_map';packagename='com.mx.navi.bl.t1j'},@{id='app_theme';packagename='com.autolink.app.car.theme'},@{id='app_roadbook';packagename='com.wt.roadbook'},@{id='app_board';packagename='com.c2bmotors.board'},@{id='app_bazaar';packagename='com.autolink.app.appstore'},@{id='app_spark_big_model';packagename='com.iflytek.autofly.autospark'},@{id='app_thunder_ktv';packagename='com.thunder.carplay'},@{id='app_trip_doctor';packagename='com.senseauto.travellinghealthcare'},@{id='app_trip_calendar';packagename='com.autolink.app.calendar'},@{id='app_electronic_manual';packagename='com.autolink.manual'});$raw=(adb -s $dev shell settings get global key_app_list)-join([char]10);$raw=$raw.Trim();$existing=@();if($raw -and $raw -ne 'null'){try{$existing=@((ConvertFrom-Json $raw).apps)}catch{}}$base=if($existing.Count -eq 0){$factory}else{$existing};$apps=@($base|Where-Object{$_.packagename -ne $pkg});$apps+=@{id=$id;label=$lbl;packagename=$pkg;isEdit=$true};$json=@{apps=$apps}|ConvertTo-Json -Compress;$esc=$json -replace [char]34,(([char]92).ToString()+[char]34);$put='settings put global key_app_list '+[char]39+$esc+[char]39;adb -s $dev shell $put;Start-Sleep 1;$back=(adb -s $dev shell settings get global key_app_list)-join([char]10);$back=$back.Trim();try{$b=@((ConvertFrom-Json $back).apps);if(($b|Where-Object{$_.packagename -eq $pkg}).Count -gt 0){'VERIFY_OK: '+$b.Count}else{'VERIFY_FAIL'}}catch{'VERIFY_PARSE_FAIL'}"

:: 7) Refresh first screen
echo [*] Refreshing first screen ...
adb -s %DEVICE% shell am broadcast -a com.autolink.action_APP_LIST_RESUME 2>nul
adb -s %DEVICE% shell am force-stop com.autolink.launcher 2>nul
adb -s %DEVICE% shell am start -a android.intent.action.HOME 2>nul
echo [+] Done. The first-screen icon for %ID% now launches %PKG% (system icon/text).
echo [+] If the sidebar does not appear, grant overlay/SYSTEM_ALERT_WINDOW for %PKG% in car Settings.
endlocal
