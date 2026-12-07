# MedReminder

一个原生 Android 用药提醒应用：每天早上首次解锁手机时提醒擦药、滴眼药水、吃补剂，睡前再提醒一次；提醒以半屏悬浮窗呈现，全程无声、不震动。

## 功能

- **早上提醒**：每天 05:00 之后第一次解锁手机时立即弹出；未确认则每 5 分钟提醒一次，12:00 自动停止。
- **晚上提醒**：22:00 自动启动，不依赖解锁；每小时提醒一次，23:30 自动停止。
- **早晚独立打卡**：同一项可以设置为「早」「晚」「早晚都要」，早上完成不会影响晚上。
- **逐项勾选**：主界面可以直接勾选每一项，全部勾完自动结束该时段；取消勾选会恢复提醒。
- **每 N 天提醒**：每个事项可以单独设置间隔天数（1 = 每天，3 = 每 3 天）。
- **半屏悬浮窗**：`TYPE_APPLICATION_OVERLAY`，底部弹出，可点「我已完成」或「稍后再说」。
- **完全无声**：通知渠道静音、不震动、不亮屏。
- **Material 3 + 便签风格**：通知栏与页面同色、无 ActionBar，提醒卡片带装订孔、横线和叠纸立体效果。
- **按需唤醒**：不使用常驻前台服务，解锁/闹钟由系统唤起进程。

## 时间规则

```
05:00 ─ 早上窗口开始（首次解锁触发）
12:00 ─ 早上窗口结束，不再提醒

22:00 ─ 晚上窗口开始（自动触发）
23:30 ─ 晚上窗口结束，不再提醒
```

## 技术栈

| 项目 | 版本 |
|------|------|
| 语言 | Kotlin 1.9.22 |
| 构建 | Gradle 8.5 + Android Gradle Plugin 8.2.2 |
| UI | 原生 Android View + Material Components 1.11（Material 3 主题） |
| minSdk / targetSdk | 24 / 34 |
| JDK | 17 |

## 构建

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-17'
$env:Path = "C:\Program Files\Java\jdk-17\bin;$env:Path"
.\gradlew.bat assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

## 安装后需要开启的权限

1. **悬浮窗权限**（显示在其他应用上层）
2. **精确闹钟权限**（Android 12+）
3. **通知权限**（Android 13+）
4. 国产 ROM 建议把应用加入自启动 / 电池优化白名单

应用内「设置 → 权限」区域提供了一键跳转。

## 项目结构

```
app/src/main/java/com/example/medreminder/
├── MainActivity.kt                 # 主界面：时段卡片、逐项勾选、更多操作
├── model/ReminderConfig.kt         # 提醒项 / 时间段 / 配置模型
├── receiver/
│   ├── UnlockReceiver.kt           # 首次解锁触发
│   ├── AlarmReceiver.kt            # 闹钟触发 / 晚间锚点
│   └── BootReceiver.kt             # 开机恢复调度
├── service/ReminderOverlayService.kt # 半屏悬浮窗前台服务
├── ui/
│   ├── UiKit.kt                    # Material 3 组件与便签纸绘制
│   └── SettingsActivity.kt         # 设置页
└── util/
    ├── Prefs.kt                    # SharedPreferences / 打卡状态
    ├── ReminderScheduler.kt        # 闹钟调度与时间窗口
    └── PermissionHelper.kt         # 权限引导
```

## 版本历史

| 版本 | 内容 | 安装包 |
|------|------|--------|
| [v0.9.1](https://github.com/mifei233/medreminder/releases/tag/v0.9.1) | 设置页输入框改为透明底 / 浅描边 | ✅ |
| v0.9.0 | 便签风格：装订孔、竖线、事项横线、叠纸立体；设置入口改为文字 | — |
| v0.8.0 | 逐项勾选与进度、背景层次、早晚图标色块、更多操作收纳、自适应图标 | — |
| v0.7.0 | Material 3 重做：去紫色 ActionBar、MaterialCard/Button/Chip/TextInputLayout | — |
| v0.6.0 | MagicPath 设计稿落地：卡片式主界面、设置页改用 MaterialTimePicker | — |
| v0.5.1 | 全部通知渠道改为无声、不震动 | — |
| v0.5.0 | 早上 12:00 / 晚上 23:30 截止；22:00 自动启动；跨时段互斥 | — |
| v0.4.0 | 早晚独立打卡、每项可设「早 / 晚 / 早晚」 | — |
| v0.3.0 | 修复 12 个缺陷（测试副作用、状态污染、完成记录丢失等） | — |
| [v0.2.1](https://github.com/mifei233/medreminder/releases/tag/v0.2.1) | 移除常驻前台服务，改为按需唤醒 | ✅ |
| [v0.2.0](https://github.com/mifei233/medreminder/releases/tag/v0.2.0) | 悬浮窗「稍后再说」、每项独立间隔天数 | ✅ |
| [v0.1.2](https://github.com/mifei233/medreminder/releases/tag/v0.1.2) | 主界面整页可滚动 | ✅ |
| [v0.1.1](https://github.com/mifei233/medreminder/releases/tag/v0.1.1) | 设置页可滚动、测试按钮改为桌面弹窗 | ✅ |
| [v0.1.0](https://github.com/mifei233/medreminder/releases/tag/v0.1.0) | 初始版本：解锁触发 + 悬浮窗 + 设置页 | ✅ |

更详细的变更记录见 [CHANGELOG.md](CHANGELOG.md)。

## 说明

- 本项目为个人自用工具，Debug 签名，不用于应用商店发布。
- 提醒依赖系统闹钟与悬浮窗权限；部分国产 ROM 需要手动允许后台弹出界面。
