<p align="center">
  <img src="icon.png" width="128" alt="自动打卡图标" />
</p>

<h1 align="center">你的商大 · 商大学子权威打卡</h1>

<p align="center">
  仅限尊贵的安卓用户 · 纯原生 Java 定时极速打卡辅助工具（无 Gradle、零联网权限、自带物理碎裂开场动效与深浅色自适应界面）
</p>

<p align="center">
  <a href="https://github.com/A8-Zaurion/dingtalk-auto-checkin/releases/latest"><strong>直接下载最新 APK</strong></a> ·
  <a href="./AGENTS.md"><strong>AI 辅助调试指南（AGENTS.md）</strong></a> ·
  <a href="https://zaurion.shengsongkeji.cn/"><strong>创作者介绍</strong></a>
</p>

---

## 功能简介

配合钉钉自带的 **「极速打卡」**，每天 **21:00** 自动唤醒手机拉起钉钉触发极速打卡，通过无障碍服务读取钉钉极速打卡弹窗和首页「工作通知」自动核验结果：

- **可划掉后台**：开启定时后无需保留在多任务列表，到点由系统 `AlarmManager` 自动唤醒。
- **亮屏使用手机时**：快速切入钉钉完成极速打卡 → 自动退出钉钉回到原界面 → 弹出 **「打卡成功」** 极简悬浮提示。
- **手机原本息屏时**：定时亮屏解锁打开钉钉 → 核验成功后退出钉钉、发锁屏通知并 **自动关屏锁屏**；即使开着免打扰，下次解锁瞬间仍会弹出结果卡片。
- **不在学校 / 异常**：绝不盲点打卡页按钮（不误触外勤打卡或写原因页面），直接弹出 **「打卡失败，不在学校请自行打卡」**。
- **有密码锁屏直接弹窗解锁跳转**：21:00 到点自动亮屏弹出「打卡时间已到」卡片并直接唤起系统解锁框（指纹/人脸/密码），解锁瞬间立刻跳转钉钉完成打卡；若人不在手机旁，**1 小时内（21:00~22:00）** 随时拿起解锁都会立刻自动跳转打卡。
- **10 秒熄屏测试**：主界面内置「使用指导 / 最近记录 / 10 秒测试」，随时测试息屏唤醒、打开钉钉与弹窗提醒（不真实打卡，也不影响 21:00 定时）。

---

## 下载与支持范围

- **安装包**：前往 [Releases 页面](https://github.com/A8-Zaurion/dingtalk-auto-checkin/releases/latest) 下载 `YourZJSU-v2.3.apk`（[点此一键直链下载](https://github.com/A8-Zaurion/dingtalk-auto-checkin/releases/latest/download/YourZJSU-v2.3.apk)，或直接下载本仓库根目录的 `你的商大-v2.3.apk`）。
- **APK 简介**：仅约 **800 KB**，纯原生 Java 编写，**无广告、无第三方 SDK、零联网权限（完全离线运行）**；打开后按 3 步即可上手：开定时开关 → 开权限 → 点「10 秒测试」熄屏验证。
- **支持设备**：**Android 8.1（API 27）～ Android 15（API 35）** 及 **HarmonyOS 2 / 3 / 4**，覆盖华为、荣耀、小米、红米、OPPO、一加、vivo、iQOO、三星、原生安卓等主流机型，不挑屏幕分辨率和芯片架构。
- **不支持设备**：
  - **纯血鸿蒙（HarmonyOS NEXT / 5.0+）**（系统不再支持安装 `.apk`）；
  - **Android 8.0 及更早版本**的旧机型；
  - **iOS（iPhone / iPad）**（仅限安卓用户）。

---

## 手机端安装与使用教程（零基础版）

### 第 1 步：下载并安装 APK
下载上方 `YourZJSU-v2.3.apk`（或 `你的商大-v2.3.apk`）安装到手机（安装时如提示「风险提示」或「未知来源」，按系统提示允许继续安装即可）。

### 第 2 步：在手机上开齐权限
打开「你的商大」，开启顶部 **「每天定时打卡」** 开关，然后按主界面 **「权限与状态」** 逐项把未开启的都点开：

1. **无障碍服务**（必开）：在系统「辅助功能 / 无障碍」中开启 **「你的商大」**。
   - *Android 13 及以上新机提示*：若开关显示灰色并提示「受限制的设置」，先进入手机「设置 → 应用管理 → 你的商大 → 右上角三个点 → **允许受限制的设置**」，再回到无障碍开启。
2. **悬浮窗 & 后台弹出界面**（必开）：
   - **华为 / 荣耀**：设置 → 应用和服务 → 应用管理 → 你的商大 → 权限 → 开启「悬浮窗」和「后台弹窗」。
   - **小米 / 红米**：设置 → 应用设置 → 权限管理 → 你的商大 → 开启「悬浮窗」「后台弹出界面」「锁屏显示」。
   - **OPPO / 一加 / vivo**：应用管理 → 你的商大 → 权限 → 开启「悬浮窗」「后台弹出界面」。
3. **电池优化白名单 & 自启动**（防杀后台）：
   - 在 App 内点「电池优化白名单」一键允许；
   - 再到手机管家的「应用启动管理 / 自启动」里，关闭自动管理，允许 **自启动、关联启动、后台活动**。
4. **通知 & 精确闹钟**：Android 12+ 允许「闹钟和提醒」，Android 13+ 允许通知。
5. **钉钉端设置**（必开）：保持钉钉登录，进入钉钉 **「打卡 → 设置 → 极速打卡」**，确认对应班次的极速打卡已开启。

### 第 3 步：做一次 10 秒熄屏测试
1. 回到「你的商大」，点底部 **「10 秒测试」→「开始 10 秒测试」**，立刻按电源键熄屏。
2. 10 秒后观察手机是否自动亮屏 → 打开钉钉 → 退回并自动关屏 → 解锁后弹出 **「打卡成功（测试）」**。
3. 测试通过后即可直接划掉后台，等晚上 21:00 自动执行。

---

## 装不上或用不了？让 AI + USB 帮你一键排查调试

不同安卓机型权限入口差异较大。如果你装完不会配、测试没反应，或者想把时间改成自己的打卡时间，**可以直接把本仓库拉到本地交给 AI（Antigravity / Cursor / Codex / Claude Code 等）帮你连 USB 自动排查**：

1. 拉取本仓库：
   ```bash
   git clone https://github.com/A8-Zaurion/dingtalk-auto-checkin.git
   ```
2. 手机开启「开发者选项 → USB 调试」并用数据线连上电脑。
3. 你可以直接运行仓库自带的一键诊断脚本（Windows 如本机没有 ADB 会**自动从 Google 官方源下载** `platform-tools` 到 `tools/platform-tools/`）：
   ```powershell
   # 仅诊断设备连接、版本、无障碍、电池白名单、悬浮窗与 21:00 定时
   .\tools\check_device.ps1

   # 一键安装最新 APK
   .\tools\check_device.ps1 -Install

   # 自动修复电池优化白名单与无障碍服务绑定
   .\tools\check_device.ps1 -Fix
   ```
4. 或者直接在 AI 对话框里对 AI 说：
   > 「请阅读本仓库的 `AGENTS.md`，用 ADB 连接我的安卓手机帮我检查安装、无障碍权限、定时状态并做一次 10 秒测试排查。」

完整的 ADB 排障命令、各品牌避坑点、日志定位方式与二次编译方法均已写在 [AGENTS.md](./AGENTS.md) 中供 AI 直接读取。

---

## 目录结构

```text
├── 你的商大-v2.3.apk           # 可直接安装的签名 APK
├── icon.png                    # 应用图标（512×512）
├── AGENTS.md                   # 给 AI 助手看的 USB 调试与排障指南
├── tools/
│   └── check_device.ps1        # Windows 一键 ADB 准备、安装与权限诊断脚本
├── 安卓源码/
│   ├── AndroidManifest.xml     # 权限、组件与无障碍声明
│   ├── build.ps1               # 纯 PowerShell 无 Gradle 构建脚本
│   ├── res/                    # 多分辨率自适应图标、启动页素材与无障碍配置
│   └── src/
│       ├── Main.java           # 深浅色极简主界面、倒计时、权限清单与三弹窗
│       ├── SplashView.java     # 原生 Canvas 双标物理碎裂开场动效
│       ├── Timer.java          # 每日 21:00 精确调度、开机重排与高优先级通知
│       ├── Open.java           # 亮屏解无密码锁并拉起钉钉
│       └── AttendanceService.java  # 极速打卡核验、重试、退回、弹窗与自动关屏
├── LICENSE
└── README.md
```

## 本地构建

不依赖 Android Studio / Gradle，只需 **JDK 17** 与 **Android SDK**（Platform 34/35 与 Build Tools 34.0.0/35.0.0）：

```powershell
$env:JAVA_HOME    = "你的 JDK 17 路径"
$env:ANDROID_HOME = "你的 Android SDK 路径"
# 如本机为 SDK 34（默认 35）
$env:BUILD_TOOLS  = "34.0.0"
$env:PLATFORM     = "android-34"

.\安卓源码\build.ps1
```

## 创作者介绍

- 主页：https://zaurion.shengsongkeji.cn/

## 开源协议

本项目基于 [MIT License](LICENSE) 开源，仅用于个人合规考勤辅助，请遵守所在学校或单位的考勤规定。
