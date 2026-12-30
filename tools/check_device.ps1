<#
.SYNOPSIS
    自动打卡（cn.local.ninebell）一键 USB 诊断与 ADB 准备脚本（Windows）
.DESCRIPTION
    1. 自动查找本机 adb；如未安装，自动从 Google 官方地址下载 Android Platform-Tools 到 tools\platform-tools；
    2. 检测手机 USB 调试连接、应用安装版本、无障碍服务绑定状态、电池优化白名单、悬浮窗权限与 21:00 定时闹钟；
    3. 传 -Fix 参数可自动恢复电池白名单与无障碍绑定（保留原有其他无障碍服务）。
#>
param(
    [switch]$Fix,
    [switch]$Install
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$localAdb = Join-Path $PSScriptRoot "platform-tools\adb.exe"

function Resolve-Adb {
    if (Test-Path $localAdb) { return $localAdb }
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $candidates = @(
        "$env:ANDROID_HOME\platform-tools\adb.exe",
        "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
        "C:\Android\Sdk\platform-tools\adb.exe"
    )
    foreach ($c in $candidates) {
        if ($c -and (Test-Path $c)) { return $c }
    }
    Write-Host "[1/5] 未检测到本机 ADB，正在从 Google 官方下载 Android Platform-Tools..." -ForegroundColor Cyan
    $zip = Join-Path $PSScriptRoot "platform-tools.zip"
    Invoke-WebRequest -Uri "https://dl.google.com/android/repository/platform-tools-latest-windows.zip" -OutFile $zip
    Expand-Archive -Path $zip -DestinationPath $PSScriptRoot -Force
    Remove-Item $zip -Force -ErrorAction SilentlyContinue
    if (!(Test-Path $localAdb)) { throw "下载解压 ADB 失败，请检查网络连接" }
    Write-Host "已就绪：$localAdb" -ForegroundColor Green
    return $localAdb
}

$adb = Resolve-Adb
Write-Host "使用 ADB: $adb" -ForegroundColor DarkGray

Write-Host "`n[1/5] 检查 USB 设备连接..." -ForegroundColor Cyan
$devOut = & $adb devices -l
$devOut | ForEach-Object { Write-Host "  $_" }
$connected = $devOut | Select-String "\sdevice\s"
if (!$connected) {
    Write-Host "`n未检测到已授权的安卓设备。请检查：" -ForegroundColor Yellow
    Write-Host "  1. 手机已开启「开发者选项 -> USB 调试」（小米需同时开 USB 调试安全设置）"
    Write-Host "  2. 数据线已连接，且在手机上点了「允许 USB 调试」"
    exit 1
}

if ($Install) {
    $apk = Get-ChildItem -LiteralPath $root -Filter "*.apk" | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (!$apk) { throw "未在项目根目录找到 APK 文件" }
    Write-Host "`n正在安装 $($apk.Name)（若手机弹出安全确认请点「继续安装」）..." -ForegroundColor Cyan
    & $adb install -r $apk.FullName
}

Write-Host "`n[2/5] 检查应用版本..." -ForegroundColor Cyan
$pkg = & $adb shell dumpsys package cn.local.ninebell 2>$null
if (!$pkg -or ($pkg -match "Unable to find package")) {
    Write-Host "  未安装 cn.local.ninebell。可运行：.\tools\check_device.ps1 -Install" -ForegroundColor Yellow
    exit 0
}
$pkg | Select-String "versionCode=|versionName=|lastUpdateTime=" | ForEach-Object { Write-Host "  $($_.Line.Trim())" }

Write-Host "`n[3/5] 检查无障碍服务绑定状态..." -ForegroundColor Cyan
$acc = & $adb shell dumpsys accessibility
$bound = $acc | Select-String "label=你的商大|cn\.local\.ninebell/\.AttendanceService" | Select-Object -First 3
if ($bound) {
    Write-Host "  正常：无障碍服务已绑定" -ForegroundColor Green
    $bound | ForEach-Object { Write-Host "  $($_.Line.Trim())" }
} else {
    Write-Host "  异常：无障碍服务未开启或未绑定" -ForegroundColor Yellow
    if ($Fix) {
        $cur = (& $adb shell settings get secure enabled_accessibility_services).Trim()
        if (!$cur -or $cur -eq "null") {
            $next = "cn.local.ninebell/.AttendanceService"
        } elseif ($cur -notmatch "cn\.local\.ninebell") {
            $next = "cn.local.ninebell/.AttendanceService:$cur"
        } else {
            $next = $cur
        }
        & $adb shell settings put secure enabled_accessibility_services $next
        & $adb shell settings put secure accessibility_enabled 1
        Start-Sleep 2
        Write-Host "  已尝试通过 ADB 重新绑定无障碍服务，请再次运行本脚本核验。" -ForegroundColor Green
    } else {
        Write-Host "  提示：可在手机「无障碍」手动开启，或运行 .\tools\check_device.ps1 -Fix 自动恢复" -ForegroundColor DarkGray
    }
}

Write-Host "`n[4/5] 检查电池优化白名单与悬浮窗权限..." -ForegroundColor Cyan
$wl = & $adb shell dumpsys deviceidle whitelist | Select-String "ninebell|rimet"
if ($wl -match "ninebell") {
    Write-Host "  电池优化白名单：已加入" -ForegroundColor Green
} else {
    Write-Host "  电池优化白名单：未加入（长待机可能被杀后台）" -ForegroundColor Yellow
    if ($Fix) {
        & $adb shell dumpsys deviceidle whitelist +cn.local.ninebell | Out-Null
        Write-Host "  已自动加入电池优化白名单。" -ForegroundColor Green
    }
}
$ops = & $adb shell cmd appops get cn.local.ninebell | Select-String "SYSTEM_ALERT_WINDOW"
if ($ops) { Write-Host "  悬浮窗：$($ops.Line.Trim())" } else { Write-Host "  悬浮窗：未明确允许，请在手机权限管理中开启「悬浮窗」与「后台弹出界面」" -ForegroundColor Yellow }

Write-Host "`n[5/5] 检查 21:00 系统定时闹钟..." -ForegroundColor Cyan
$alarm = & $adb shell dumpsys alarm | Select-String "cn\.local\.ninebell" | Select-Object -First 4
if ($alarm) {
    Write-Host "  已检测到系统闹钟记录：" -ForegroundColor Green
    $alarm | ForEach-Object { Write-Host "  $($_.Line.Trim())" }
} else {
    Write-Host "  未检测到定时闹钟，请打开手机上的「你的商大」开启「每天定时打卡」开关。" -ForegroundColor Yellow
}

Write-Host "`n诊断完成。如需查看实时运行日志，请执行：& `"$adb`" logcat -s NineBell" -ForegroundColor Cyan
