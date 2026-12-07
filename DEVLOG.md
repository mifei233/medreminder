# MedReminder 开发日志

> 项目仓库：[github.com/mifei233/medreminder](https://github.com/mifei233/medreminder) · 最新 Release：v0.2.1
>
> 技术栈：原生 Android（Kotlin 1.9.22 · Gradle 8.5 · AGP 8.2.2 · Android View 体系，无 Compose）
> minSdk 24 · targetSdk 34

---

## 需求演变

| 阶段 | 需求 |
|------|------|
| 初始 | 每天早上第一次打开手机（5 点后）提醒擦药 + 眼药水；晚上 10 点后每小时提醒 |
| + 后续 | 半屏悬浮窗（`TYPE_APPLICATION_OVERLAY`）；可配置触发时间；可自定义提醒内容 |
| v0.1 测试问题 | 设置页和主界面 UI 被截断；测试按钮悬浮窗直接叠在 APP 上而不是桌面上 |
| v0.2 新增 | 悬浮窗「⏸ 稍后再说」（本次关窗但继续后续循环）；每个药物独立间隔天数（每 N 天提醒一次） |
| v0.2.1 重构 | 去掉常驻前台 Service，移除后台保活 |

---

## 问题 1：Android 开发环境完全从零搭建

### 背景
Windows 11 机器，无 Android Studio、无 JDK、无 SDK。

### 步骤
1. 装 JDK 17（AGP 8.x 必须 JDK 17，用 21 反而报错）
2. 下载 Android SDK command-line tools（国内网络用 `mirrors.cloud.tencent.com` 镜像）
3. `sdkmanager --licenses` 全接受，装 `platforms;android-34`、`build-tools;34.0.0`、`platform-tools`
4. 建 Gradle wrapper（`gradle wrapper`，本地装 Gradle 8.5）
5. `./gradlew assembleDebug` 第一次构建耗时 5-10 分钟（Gradle 下载依赖）

### 踩坑
- **`$env:JAVA_HOME` + `$env:Path` 必须同时设**，只设一个 Gradle 会忽略
- **PowerShell 5 里不能直接执行 `./gradlew`**，必须 `& '.\gradlew.bat'` 调用
- **Gradle daemon 首次启动可能 hang 1-2 分钟**，加 `--no-daemon` 避免；后续建议开 daemon 加速
- **Android SDK 目录不能带空格**（如 `C:\Program Files\Android`），建议放 `C:\Android\Sdk`

---

## 问题 2：UI 被截断——根布局没加 ScrollView

### 现象
设置页 TimePicker + 两个横向数字输入框 + 清单编辑 + 添加按钮 + 保存按钮，总高度超过屏幕时保存按钮被截。主界面同理。

### 根因
动态构建布局时，根容器用 `LinearLayout` 直接 `setContentView(root)`，没给外层套 `ScrollView`。

### 修复
根布局统一写成：

```kotlin
private fun buildLayout(): ScrollView {
    val ctx = this
    val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    // 加子 view...
    return ScrollView(ctx).apply { addView(root) }
}
```

**同时去掉内部嵌套的 ScrollView**（比如清单区再套一个），嵌套滚动会在某些设备上导致触摸冲突。

### 经验
> 动态构建 Android 页面的第一反应应该是：**先套 ScrollView，再塞 LinearLayout**。特别是设置页这种字段多、按钮多的场景，屏幕高度变化莫测。

---

## 问题 3：测试按钮悬浮窗直接叠在 APP 上

### 现象
主界面「测试早上提醒」按钮点击后，悬浮窗立刻盖在 MainActivity 上，而不是退到桌面再弹。

### 根因
原代码直接 `startForegroundService(ReminderOverlayService)` → Service 里马上 `WindowManager.addView()` → 悬浮窗出现在当前 Activity 上方，根本不是"测试桌面弹窗"。

### 修复
两步走：
1. 把"直接启动 Service"改成**通过 AlarmManager 触发** → `ReminderScheduler.scheduleTest(delayMs = 2000)`
2. 按钮里 `moveTaskToBack(true)` 把 APP 退到后台

```kotlin
ReminderScheduler.scheduleTest(ctx, isMorning = true)
Toast.makeText(ctx, "请返回桌面，2秒后弹出提醒", Toast.LENGTH_LONG).show()
moveTaskToBack(true)
```

AlarmReceiver 2 秒后被系统唤起 → `startForegroundService` → 此时桌面上无其他 Activity → 悬浮窗显示在桌面。

### 附加改动
AlarmReceiver 需要识别测试闹钟 ID（`ALARM_TEST_MORNING/EVENING = 1101/1102`），**不排后续循环**，只弹一次就结束。

---

## 问题 4：Kotlin 编译错误 "Val cannot be reassigned"

### 现象
```
e: SettingsActivity.kt:82:13 Val cannot be reassigned
```

### 根因
在 `.apply {}` 块里写 `btnDel.text = "✕"`。Android Button 没有公开的 `setText()` setter——`text` 属性底层是 `protected`，Kotlin 会报 val 不可赋值。

### 修复
用 `setText(...)` 方法：
```kotlin
val btnDel = Button(ctx).apply {
    setText("✕")  // 不是 text = "✕"
}
```

### 经验
> 在 Kotlin 里写 Android View 时，凡是 Kotlin 属性名对应的 Java setter 是 `protected` / 不可见的，都要显式调用 `setXxx()` 方法而不是属性赋值。

---

## 问题 5：Android 8+ 隐式广播限制——解锁事件怎么收？

### 背景
Android 8.0 起，隐式广播（没有指定包名的广播）被限制，manifest 静态注册的 Receiver 可能收不到 → 必须 `Context.registerReceiver()` 动态注册。

### 初始做法（后来证伪）
误以为 `ACTION_USER_PRESENT`（解锁后用户能操作设备时触发）在隐式广播黑名单里 → 写了 `BootReceiverService`（常驻前台 Service，`registerReceiver(unlockReceiver, filter)`）。

### 问题
1. 常驻前台 Service 在通知栏挂一个"正在监听解锁事件"的持续通知，体验很差
2. manifest 里**已经静态注册了** UnlockReceiver，动态注册和静态注册并存 → 解锁时 Receiver 被调用**两次**

### 正确发现
查 Android 官方文档：**`ACTION_USER_PRESENT` 不在隐式广播限制名单里**！它和 `BOOT_COMPLETED` 一样，始终可以静态注册。

### 最终方案
删掉 BootReceiverService（-103 行）。解锁时系统直接唤起进程 → manifest 静态注册的 UnlockReceiver.onReceive() 执行 → 弹窗。进程用完可被回收。

### 经验
> 不要凭印象写代码。**每次遇到 Android API 行为不确定时先查 developer.android.com → 查 Broadcast receiver restrictions 名单**，列出来的才需要动态注册，没列的静态注册即可。

---

## 问题 6：不需要后台保活的进程模型

### 最终架构
```
┌─ 解锁屏幕 ───────────────────┐
│  AndroidManifest.xml 静态注册  │
│  UnlockReceiver 被系统唤起     │
│  → onReceive() → 弹窗         │
└───────────────────────────────┘

┌─ 闹钟到点 ────────────────────┐
│  AlarmManager 触发             │
│  AlarmReceiver.onReceive()     │
│  → 弹窗 + 排下一次            │
└───────────────────────────────┘

进程用完可被系统回收。下次需要时系统自己拉起来。
```

### 唯一保留的前台 Service
`ReminderOverlayService`——悬浮窗显示时启动。这是 Android 8+ 对 `TYPE_APPLICATION_OVERLAY` Service 的硬性要求（Foreground service type = `specialUse`），**不是**后台保活。关窗即 `stopSelf()`。

### 关于国产 ROM
MIUI / 华为 / OPPO 的"后台弹出界面"权限可能仍需手动开启（避免系统阻止悬浮窗）。但"杀后台导致解锁收不到"的担忧已不存在——广播接收器进程由系统拉起，不在"最近任务列表"中，不受清理影响。

---

## 问题 7：GitHub Release vs 仓库里直接放 APK

### 现象
把 APK 放进 git 仓库后，手机浏览器直接点 `app-debug.apk` 文件下载时经常失败（GitHub 文件预览拦截二进制大文件）。

### 正确做法
用 `gh release create` 发 GitHub Release：
```powershell
gh release create v0.2.1 app-debug.apk --title "标题" --notes "说明" --latest
```
Release 页面底部有专门的 Assets 下载按钮，手机浏览器能直接下载。

### 仓库清理
后续版本的 APK 统一发 Release，`.gitignore` 里保持 `*.apk` 忽略规则，不把二进制推回仓库。

---

## 架构图（最终版）

```
┌──────────────────────────────────────────────────────┐
│                  AndroidManifest.xml                  │
│   BOOT_COMPLETED    → BootReceiver                   │
│   USER_PRESENT      → UnlockReceiver（静态注册）       │
│   AlarmManager 触发 → AlarmReceiver                   │
│                        ↓                             │
│   ReminderOverlayService（悬浮窗，关窗即终止）         │
│                                                      │
│   RECEIVE_BOOT_COMPLETED / USE_EXACT_ALARM /          │
│   POST_NOTIFICATIONS / SYSTEM_ALERT_WINDOW            │
└──────────────────────────────────────────────────────┘
           │                    │                    │
           ↓                    ↓                    ↓
   ┌──────────────┐   ┌──────────────┐   ┌──────────────┐
   │ MainActivity │   │SettingsActivity│  │  Prefs.kt    │
   │ 状态 / 入口   │   │ TimePicker    │   │ SharedPrefs  │
   │ 测试按钮     │   │ 清单编辑器    │   │ JSON 兼容   │
   └──────────────┘   └──────────────┘   └──────────────┘
           │                    │
           ↓                    ↓
   ┌──────────────────────────────────────┐
   │       ReminderScheduler.kt            │
   │  setExactAndAllowWhileIdle 排闹钟    │
   │  scheduleNext / cancelAll /           │
   │  scheduleTest（一次性，不循环）       │
   └──────────────────────────────────────┘
```

---

## API 踩坑速查表

| 功能 | Android 版本 | 正确做法 | 踩过的坑 |
|------|-------------|---------|---------|
| 精确闹钟 | 12+ (API 31+) | 请求 `SCHEDULE_EXACT_ALARM` + `USE_EXACT_ALARM` 权限 | 只请求一个会在某些 ROM 上被降级 |
| 悬浮窗 | 8+ (API 26+) | `TYPE_APPLICATION_OVERLAY` + 前台 Service `specialUse` | 老代码用 `TYPE_PHONE`，Android 8+ 被禁 |
| 隐式广播 | 8+ | 查 [官方名单](https://developer.android.com/develop/background-work/background-tasks/broadcasts#context-registered-receivers)，不在黑名单的静态注册即可 | `USER_PRESENT` 不在黑名单，白做了 100 行常驻 Service |
| 动态注册 | 13+ (API 33+) | `registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)` | 漏第三个参数编译不过 |
| `Button.text = "..."` | 全部 | 用 `setText("...")` | Kotlin 属性赋值报 val 不可重配 |
| 构建环境 | 全部 | JDK 17（AGP 8.x 必选） | JDK 21 会报 Lombok/KAPT 相关错误 |

---

## 版本历史

| 版本 | 日期 | 关键改动 |
|------|------|---------|
| v0.1.0 | 2026-10-10 | 初始版本：解锁触发 + 悬浮窗 + 设置页 |
| v0.1.1 | 2026-10-10 | 设置页整页可滚动；测试按钮 2 秒后桌面弹窗 |
| v0.1.2 | 2026-10-10 | 主界面整页可滚动；去掉嵌套 ScrollView |
| v0.2.0 | 2026-10-10 | 悬浮窗「⏸ 稍后再说」；每项独立间隔天数 |
| **v0.2.1** | 2026-12-06 | **移除常驻前台 Service**；manifest 静态注册解锁广播；零后台保活 |
