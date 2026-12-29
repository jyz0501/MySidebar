@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion

:: 应用名（用于产出文件名，保持纯 ASCII 避免路径兼容问题）
set APPNAME=MySidebar

:: 读取 version.properties 的三段版本
set MAJOR=
set MINOR=
set PATCH=
for /f "usebackq tokens=1,* delims==" %%A in ("%CD%\version.properties") do (
    if "%%A"=="major" set "MAJOR=%%B"
    if "%%A"=="minor" set "MINOR=%%B"
    if "%%A"=="patch" set "PATCH=%%B"
)
if not defined MAJOR (
    echo 无法读取 version.properties 的版本号
    exit /b 1
)
set VER=%MAJOR%.%MINOR%.%PATCH%

:: 构建日期 yyyyMMdd
for /f %%i in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd"') do set TS=%%i

:: 签名方案标识（v1/v2/v3 均启用；有无 keystore 只影响证书，不影响文件名）
set SIGN=v2v3

set OUT=%APPNAME%_v%VER%_%TS%_%SIGN%.apk

echo ==================================================
echo   MySidebar 构建  v%VER%  签名:%SIGN%  日期:%TS%
echo ==================================================

call gradlew.bat assembleRelease --no-daemon --console=plain
if errorlevel 1 (
    echo 构建失败
    exit /b 1
)

set SRC=%CD%\app\build\outputs\apk\release\app-release.apk
if not exist "%SRC%" (
    echo 未找到构建产物: %SRC%
    exit /b 1
)

if not exist "%CD%\dist" mkdir "%CD%\dist"
copy /Y "%SRC%" "%CD%\dist\%OUT%" >nul
echo.
echo 已产出: dist\%OUT%
endlocal
