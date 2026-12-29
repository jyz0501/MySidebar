@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion

:: 远程自动构建：同步本地提交 -> 触发 GitHub Actions -> 等待完成 -> 下载签名 APK 到 dist
set "REPO=jyz0501/MySidebar"
set "BRANCH=main"
set "WORKFLOW=build.yml"
set "ARTIFACT=app-release"

where gh >nul 2>nul
if errorlevel 1 (
    echo 未安装 GitHub CLI ^(gh^)，请先安装并登录：gh auth login
    exit /b 1
)

:: 读取 version.properties 的三段版本
set "MAJOR=" & set "MINOR=" & set "PATCH="
for /f "usebackq tokens=1,* delims==" %%A in ("%CD%\version.properties") do (
    if "%%A"=="major" set "MAJOR=%%B"
    if "%%A"=="minor" set "MINOR=%%B"
    if "%%A"=="patch" set "PATCH=%%B"
)
if not defined MAJOR (
    echo 无法读取 version.properties 的版本号
    exit /b 1
)
set "VER=%MAJOR%.%MINOR%.%PATCH%"

:: 记录触发前的最新构建 ID，便于识别本次新构建（ID 较大，按字符串比较）
for /f "delims=" %%I in ('gh run list --repo %REPO% --workflow %WORKFLOW% --branch %BRANCH% --limit 1 --json databaseId --jq ".[0].databaseId // 0"') do set "BEFORE_ID=%%I"
if not defined BEFORE_ID set "BEFORE_ID=0"

echo [1/4] 同步本地提交到远程...
for /f "delims=" %%S in ('git rev-parse HEAD') do set "LOCAL_SHA=%%S"
for /f "delims=" %%S in ('gh api repos/%REPO%/commits/%BRANCH% --jq .sha') do set "REMOTE_SHA=%%S"
if defined LOCAL_SHA if "%LOCAL_SHA%"=="%REMOTE_SHA%" (
    echo 远程已是最新代码，手动触发云端构建...
    gh workflow run %WORKFLOW% --repo %REPO% --ref %BRANCH%
    if errorlevel 1 exit /b 1
) else (
    git push origin %BRANCH%:%BRANCH%
    if errorlevel 1 (
        echo HTTPS 推送失败，回退 SSH...
        git push git@github.com:%REPO%.git %BRANCH%:%BRANCH%
    )
    if errorlevel 1 (
        echo 推送失败，请检查网络或仓库权限
        exit /b 1
    )
)

echo [2/4] 等待远程构建完成（约 3 分钟，最长 7 分钟）...
for /l %%N in (1,1,42) do (
    set "RUN_ID="
    for /f "delims=" %%I in ('gh run list --repo %REPO% --workflow %WORKFLOW% --branch %BRANCH% --limit 1 --json databaseId --jq ".[0].databaseId"') do set "RUN_ID=%%I"
    if defined RUN_ID if "!RUN_ID!" NEQ "!BEFORE_ID!" goto BUILD_STARTED
    ping -n 11 127.0.0.1 >nul
)
echo 等待超时，未检测到新构建，请到 GitHub Actions 查看：https://github.com/%REPO%/actions
exit /b 1

:BUILD_STARTED
echo 检测到远程构建 !RUN_ID!，等待完成...
for /l %%N in (1,1,42) do (
    set "RUN_STATUS="
    set "RUN_CONCLUSION="
    for /f "delims=" %%S in ('gh run view !RUN_ID! --json status --jq ".status"') do set "RUN_STATUS=%%S"
    for /f "delims=" %%C in ('gh run view !RUN_ID! --json conclusion --jq ".conclusion"') do set "RUN_CONCLUSION=%%C"
    if /i "!RUN_STATUS!"=="completed" goto BUILD_DONE
    ping -n 11 127.0.0.1 >nul
)
echo 等待构建完成超时，请查看：https://github.com/%REPO%/actions/runs/!RUN_ID!
exit /b 1

:BUILD_DONE
if /i not "!RUN_CONCLUSION!"=="success" (
    echo 远程构建失败（结论：!RUN_CONCLUSION!），查看日志：
    echo https://github.com/%REPO%/actions/runs/!RUN_ID!
    exit /b 1
)

echo [3/4] 下载构建产物...
set "TMPDIR=%TEMP%\mysidebar_remote_build"
if exist "%TMPDIR%" rmdir /s /q "%TMPDIR%"
gh run download !RUN_ID! --repo %REPO% --name %ARTIFACT% --dir "%TMPDIR%"
if errorlevel 1 (
    echo 下载产物失败
    exit /b 1
)
set "APK="
for /r "%TMPDIR%" %%F in (*.apk) do set "APK=%%F"
if not defined APK (
    echo 产物中未找到 APK
    exit /b 1
)

:: 从云端产物名解析签名标识，例如 轻边栏_v1.2.7_v2v3已签名.apk
for %%F in ("!APK!") do set "APKNAME=%%~nxF"
set "SIGN=!APKNAME:轻边栏_v%VER%_=!"
set "SIGN=!SIGN:.apk=!"
if "%SIGN%"=="%APKNAME%" set "SIGN=remote"

for /f %%i in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMddHHmm"') do set "TS=%%i"
set "OUT=轻边栏_v%VER%_%TS%_%SIGN%.apk"
if not exist "%CD%\dist" mkdir "%CD%\dist"
copy /Y "!APK!" "%CD%\dist\%OUT%" >nul
rmdir /s /q "%TMPDIR%"
echo [4/4] 已产出: dist\%OUT%
endlocal
