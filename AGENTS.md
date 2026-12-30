# AGENTS.md — AI 辅助安装、调试与排障指南

> 本文档面向 AI 编程助手（Antigravity、Cursor、Codex、Claude Code 等）。当用户拉取本仓库并反馈「装不上」「不会开权限」「10 秒测试没反应」「21:00 没自动打卡」或「想适配自己学校/公司规则」时，请严格按本指南协助用户排查与调试。

---

## 1. 项目架构速览

- **包名**：`cn.local.ninebell`（应用名：`你的商大`，界面主标题：`商大学子权威打卡`）
- **技术栈**：纯原生 Java + Android SDK（无 Gradle、无第三方依赖，构建脚本为 `安卓源码/build.ps1`）
- **核心原理（务必理解，切勿盲改坐标点击）**：
  1. `Timer.java`：使用 `AlarmManager.setExactAndAllowWhileIdle(RTC_WAKEUP, ...)` 每天 `21:00` 触发；开机/改时间/覆盖安装后自动重排。v2.4 起支持「21:00 自动开声音与提示音」（滑块 0%–100% + 试听），到点临时调高媒体音量（`STREAM_MUSIC`）让钉钉语音和结果铃声穿透静音/免打扰，结束后自动恢复原音量。
  2. `Open.java`：唤醒屏幕、解除无密码锁屏后拉起钉钉（`com.alibaba.android.rimet`）。有安全密码锁屏时，到点直接亮屏弹窗、播报提示音并调用 `requestDismissKeyguard` 唤起系统解锁框，解锁瞬间即跳转钉钉；若未当场解锁，由 `AttendanceService` 监听 `ACTION_USER_PRESENT` 在 **1 小时内（21:00~22:00）** 一解锁即刻跳转打卡。若触发时无障碍被系统关闭，也会强弹窗+悬浮警告+铃声提醒用户。
  3. `AttendanceService.java`：依赖钉钉内置的 **「极速打卡」** 功能（从后台打开钉钉后，钉钉自行定位并在考勤范围内打卡；范围外自动终止，绝不盲点外勤按钮）。无障碍服务负责：
     - 监听钉钉通知/弹窗中的 `(极速|上班|下班)?打卡成功`；
     - 核验钉钉首页「消息」列表「工作通知」中的 `考勤打卡[:：]\s*(\d{1,2})[:：](\d{2}).*成功`；
     - 若 16 秒未检测到成功，自动回桌面再拉起钉钉重试一次；
     - 原本亮屏时自动退出钉钉并弹出悬浮提示卡片；原本息屏时自动锁屏关屏（`GLOBAL_ACTION_LOCK_SCREEN`），并在下次解锁时穿透免打扰弹出结果卡片。
  4. `SplashView.java` / `Main.java`：纯原生 Canvas 碎裂开场动效与自适应浅色/深色主界面。

---

## 2. 准备 ADB 与连接手机（USB 调试）

如果用户电脑上还没有 ADB，**不要手动找来路不明的包**，直接运行仓库自带的一键诊断脚本（Windows 会自动从 Google 官方源下载最新版 `platform-tools` 到本地 `tools/platform-tools`，该目录已被 `.gitignore` 忽略）：

```powershell
.\tools\check_device.ps1
```

若在 macOS / Linux，可安装官方 `android-platform-tools`（如 `brew install android-platform-tools` 或下载 `https://dl.google.com/android/repository/platform-tools-latest-darwin.zip` / `linux.zip`）。

### 引导用户在手机开启 USB 调试
1. 打开手机「设置 → 关于手机」，连续点击 **版本号 / MIUI 版本 / OS 版本** 7 次开启「开发者选项」。
2. 进入「设置 → 系统和更新 / 更多设置 → 开发者选项」，打开 **USB 调试**。
   - **小米/红米** 需同时开启「USB 调试（安全设置）」与「USB 安装」。
   - **华为/荣耀** 需开启「仅充电模式下允许 ADB 调试」。
3. 数据线连接电脑，手机弹出「允许 USB 调试吗？」时勾选「始终允许」并点确定。
4. 验证连接：`adb devices -l` 应显示 `device`（若显示 `unauthorized`，让用户在手机上重新确认授权弹窗）。

---

## 3. 标准诊断与一键修复命令清单

按以下顺序执行检查，能定位 95% 以上的问题：

### ① 安装或覆盖安装 APK
```bash
adb install -r 你的商大-v2.4.apk
```
- **注意**：华为/小米/OPPO/vivo 通过 USB 安装时会弹出系统安全确认框（「风险提示 → 继续安装」），**请提示用户本人在手机上点击确认**，不要尝试绕过安全弹窗。
- **签名冲突报错**（`INSTALL_FAILED_UPDATE_INCOMPATIBLE`）：说明手机里装过另一把私钥编译的同包名 APK；先提示用户确认，再卸载旧版 `adb uninstall cn.local.ninebell` 后重新安装。

### ② 检查无障碍服务是否已绑定且具备手势能力（最常见问题！）
```bash
adb shell dumpsys accessibility | grep -E "label=你的商大|Bound services|Enabled services"
```
- **正常状态**：`Bound services` 中必须包含 `Service[label=你的商大, ..., capabilities=33, ...]`（`33 = 1(读取窗口) + 32(手势能力)`）。
- **常见坑**：国产 ROM（尤其是华为 EMUI）覆盖安装 APK 后、或用户手动从多任务划掉卡片后，经常会自动关闭无障碍！务必在多任务界面**下拉给「你的商大」卡片加锁**，并在「应用启动管理」设为手动管理（允许自启动/关联启动/后台活动）。
- **通过 ADB 恢复（保留手机原有其他无障碍服务）**：
  1. 先查当前值：`adb shell settings get secure enabled_accessibility_services`
  2. 把 `cn.local.ninebell/.AttendanceService` 追加进去（冒号分隔），再执行：
     ```bash
     adb shell settings put secure enabled_accessibility_services "cn.local.ninebell/.AttendanceService:<原有服务>"
     adb shell settings put secure accessibility_enabled 1
     ```
  3. 等待 2 秒再次 `dumpsys accessibility` 确认已出现在 `Bound services` 中。
- **Android 13+ 侧载无障碍灰显**：若用户在手机手动开无障碍时提示「受限制的设置」，指导用户去「应用信息 → 右上角三个点 → 允许受限制的设置」，再回到无障碍开启。

### ③ 检查电池优化白名单与悬浮窗权限
```bash
# 查看与添加 Doze 电池白名单
adb shell dumpsys deviceidle whitelist | grep -E "ninebell|rimet"
adb shell dumpsys deviceidle whitelist +cn.local.ninebell

# 查看悬浮窗与权限状态
adb shell cmd appops get cn.local.ninebell
```
- `SYSTEM_ALERT_WINDOW` 应为 `allow`；若不是，引导用户在手机应用权限中开启「悬浮窗」和「后台弹出界面 / 后台弹窗」。

### ④ 检查 21:00 定时任务是否成功登记
```bash
adb shell dumpsys alarm | grep -A2 ninebell
```
- 若能看到 `RTC_WAKEUP` 对应 `cn.local.ninebell` 且 `when` 指向当天/次日 `21:00:00`，说明系统闹钟已生效；若为空，打开 App 确认「每天定时打卡」开关已打开。

### ⑤ 抓日志排查「10 秒测试」或「21:00 未触发」
```bash
adb logcat -c
# 让用户在 App 内点「10 秒测试」并按电源键熄屏，等待约 20 秒后查看日志：
adb logcat -d -s NineBell AndroidRuntime
```
- **正常测试日志**：
  - `10 秒测试已安排` → `测试定时已触发` → `已请求打开钉钉` → `开始运行 dry=true wasScreenOff=true` → `测试完成（息屏自动关屏）` → `自动息屏锁屏: true`。
- **常见故障定位**：
  - 没有 `测试定时已触发`：检查精确闹钟权限（Android 12+）或手机管家自启动/后台活动是否被拦。
  - 有 `测试定时已触发` 但没拉起钉钉：华为/小米/OPPO/vivo 缺少「后台弹出界面 / 后台弹窗」权限。
  - 拉起钉钉后超时报失败：执行 `adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml`，核对钉钉首页是否已登录、以及「工作通知」里的文字格式是否匹配 `AttendanceService.java` 的 `RESULT` 正则。

---

## 4. 适配不同用户需求（修改时间 / 考勤文案 / 重新编译）

如果用户需要修改触发时间（例如改成 `22:00` 或早晚两次）或适配不同版本钉钉的「工作通知」文案：

1. **改触发时间**：修改 `安卓源码/src/Timer.java` 中 `daily()` 里的 `HOUR_OF_DAY`（当前为 `21`）和 `MINUTE`（当前为 `0`），以及 `Main.java` 显示文本。
2. **改成功识别正则**：先用 `uiautomator dump` 查看用户钉钉首页「工作通知」的真实打卡成功文字，调整 `安卓源码/src/AttendanceService.java` 的 `RESULT` 正则。
3. **本地重新编译**：
   - 环境要求：JDK 17 + Android SDK（Platform 34/35 + Build Tools 34.0.0/35.0.0）。
   - 执行构建：
     ```powershell
     $env:JAVA_HOME    = "<JDK 17 路径>"
     $env:ANDROID_HOME = "<Android SDK 路径>"
     $env:BUILD_TOOLS  = "34.0.0"      # 按本机实际版本填写，默认 35.0.0
     $env:PLATFORM     = "android-34"  # 按本机实际版本填写，默认 android-35
     .\安卓源码\build.ps1
     ```
   - 产物位于同级 `build/NineBell.apk`（首次构建会自动生成本地签名私钥 `build/key.p12`，**切勿提交私钥到 Git**）。

---

## 5. AI 调试安全底线

- **绝不**绕过手机锁屏密码、系统安装安全提示或任何权限校验机制；涉及敏感确认一律请用户本人在手机屏幕手动点击。
- **绝不**在测试阶段替用户点击真实的考勤打卡按钮；排障验证统一使用 App 内置的 `10 秒测试`（`dry=true`）。
- 修改代码前先确认用户是否要保留原有签名（覆盖安装需要同一把 `key.p12`，否则需告知用户卸载旧版重装）。
