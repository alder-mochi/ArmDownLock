# 侧位自动锁屏（垂手锁屏）· ArmDownLock 0.1.0

面向用户提供的小米 15 / HyperOS 4.0.5.0 / Android 17 环境的 LSPosed 模块原型。
**模块源码已完成，核心姿态算法已通过 14 项 JVM 测试；尚未编译 APK 或连接真机测试。**
当前编写环境未提供 Android SDK、ADB 和用户本地手机。请在可访问本地 ADB 的电脑中完成构建及真机验证。

## 功能

- 通过重力传感器（没有则采用加速度传感器低通滤波）学习「正常看屏」和「自然垂手」的实际姿态。
- 默认进入看屏姿态并保持 350ms 后，在 12 秒内降低到目标姿态且持续 900ms，才触发。
- 默认容差 18°（设置可在 10°–25°之间调整），保持时间 500–2500ms 可调。
- 系统亮屏后有 1.8 秒保护期；必须重新进入看屏姿态才能再次触发。熄屏时停止监听，不持有唤醒锁，不自行唤醒。
- 模块只请求系统按电源键方式息屏，不覆盖 HyperOS 自带的抬手亮屏、指纹、密码、AOD 设置。实际锁定的时机由系统锁屏策略决定。
- 通话/通信音频模式下跳过；设置页面打开时暂停。初装默认关闭，并默认启用仅记录识别的测试模式。
- LSPosed 推荐作用域预置为「系统界面」`com.android.systemui`，启用时可默认勾选。不同管理器版本可能显示为推荐项，用户只要核对这一项即可；不需勾选系统框架、桌面或其他 APP。
- 不依赖 New XSharedPreferences、ROOT shell、网络权限、无障碍服务、设备管理器。模块设置由验证调用 UID 与包名的 ContentProvider 提供；不向其他应用开放配置。

## 构建 APK（Windows）

1. 安装 Android Studio，并在 SDK Manager 中安装 Android SDK Platform 35、Android SDK Build-Tools 35.0.0、Platform-Tools。
   编译使用 API 35 公共接口，APK 的 minSdk 28 / targetSdk 35；在 Android 17 上的运行仍取决于 LSPosed 版本与 OEM 实现。
2. 准备 JDK 17 或 21（Android Studio 自带 JBR 也可）。
3. 在解压后的 ArmDownLock 根目录启动 PowerShell，运行：
   ```powershell
   .\build.ps1
   ```
   脚本会检查本地 SDK/JDK，并在需要时从 Gradle 官网获取经过 SHA-256 校验的 Gradle 8.9，然后构建调试 APK。请确保运行电脑允许访问 Gradle、Google Maven、Maven Central、Xposed API 官方仓库。
4. 成功后得到 `ArmDownLock-0.1.0-debug.apk`。也可直接用 Android Studio 导入整个项目，设置 Gradle 8.9 和 JDK 17/21，再执行 Build APK。熟悉 Gradle 的用户可执行 `gradle :app:assembleDebug`，输出位于 `app/build/outputs/apk/debug/app-debug.apk`。

若系统限制执行 PowerShell 脚本，使用 Android Studio 构建，或审阅脚本后按本机策略执行；不需要关闭系统安全功能。

## 真机安装、调试

1. 在连接手机的电脑上确认 ADB 连接：
   ```powershell
   adb devices -l
   adb shell getprop ro.product.model
   adb shell getprop ro.build.version.release
   adb shell getprop ro.build.version.sdk
   ```
   如果设备显示 unauthorized，请在手机上确认 USB 调试授权。
2. 在 LSPosed 管理器确认框架正常运行，支持该 Android 17 / HyperOS 版本与 legacy Xposed API。不要为了此模块盲目替换当前可用框架。
3. 编译后安装（此命令不会自动执行）：
   ```powershell
   adb install -r .\ArmDownLock-0.1.0-debug.apk
   ```
4. LSPosed → 模块 → 垂手锁屏 → 启用模块。检查推荐作用域仅为「系统界面 / com.android.systemui」。若管理器未自动选中，手动只勾选这一项。重启手机以让系统界面加载 Hook。
5. 打开「垂手锁屏」设置，点击校准正常看屏姿态、校准自然垂手姿态，各自等待 3 秒准备与 2 秒静止采样，振动表示完成或提示重试。按自己的日常持握习惯校准。两姿态的重力方向差值必须至少 35°。
6. 打开「启用自动姿态检测」，先保留测试模式，退出设置。在亮屏状态正常拿起看屏至少一秒，再自然下垂并停留一秒；回到模块，查看诊断中是否出现「测试成功」。建议重复 5–10 次，并测试普通看屏、走路、横竖屏切换、桌面取放。
7. 测试结果理想再关掉「测试模式」。在手机系统设置中搜索「抬手亮屏」并启用（HyperOS 菜单位置可能随版本变化）。若要求息屏即锁定，检查系统锁屏延时/电源键立即锁定设置。
8. 诊断若未显示「系统界面连接正常」，请查看 LSPosed 日志中 ArmDownLock 关键字。若系统界面缺少 DEVICE_POWER 权限、隐藏电源方法不兼容或配置读取失败，模块不执行锁屏。不要擅自添加其他系统进程作用域。

辅助检查：
```powershell
adb shell dumpsys package com.android.systemui | findstr DEVICE_POWER
adb logcat -d | findstr ArmDownLock
```
实际日志可能只出现在 LSPosed 管理器的模块日志。

## 误触与回退

- 先使用测试模式：识别成功时只写本机诊断，不锁屏。
- 误锁时减小角度容差或提高持续时间；不灵敏时重新校准。
- 如误锁严重，按电源键亮屏后直接进入设置（有 1.8 秒保护，并需要重新进入看屏姿态），关闭检测；或在 LSPosed 管理器停用此模块并重启。如果必要，卸载该 APK 后重启。
- 姿态算法不能感知人体手臂位置；如果手垂下但手机相对重力的姿态不变，无法稳定区分。同样，游戏/视频横屏、放入口袋或取放手机有可能与校准姿态重合。真机测试前不要把它当成确定可靠的锁屏功能。
- 模块调用的隐藏电源方法在 OEM 系统上可能变化，因此不承诺指定 ROM 已兼容。是否能配合抬手亮屏，需验证真机。

## 核心算法本地 JVM 测试

Android UI、Hook、系统电源 API 需要 Android SDK/真机；以下测试仅覆盖纯 Java 姿态状态机和基础传感器过滤。
```powershell
mkdir pose-test
javac -d pose-test app/src/main/java/com/armdownlock/module/PoseEngine.java app/src/main/java/com/armdownlock/module/GravityFilter.java tests/PoseEngineTest.java
java -cp pose-test com.armdownlock.module.PoseEngineTest
```

验证结果：14/14 通过（正常看屏不触发、亮屏已在下垂姿态不触发、短暂倾斜不触发、恢复看屏取消计时、稳定下垂触发、防重复锁屏、平放不匹配、超时/传感器中断重置、亮屏保护、不接受相似校准等）。

## 实现结构

- ModuleEntry：仅在 SystemUI 主进程 Hook Application.attach，并延迟启动独立工作线程。
- LockRuntime：屏幕广播、配置刷新、传感器监听和受保护的电源调用。
- PoseEngine / GravityFilter：重力方向、阈值、状态机和低通滤波。
- SettingsActivity / SettingsStore / ConfigProvider：中文设置、校准、测试模式和经身份验证的跨进程读取。
- AndroidManifest.xml / arrays.xml / assets/xposed_init：LSPosed legacy API 入口和默认推荐作用域声明。

参考：LSPosed Module Scope Wiki（https://github.com/LSPosed/LSPosed/wiki/Module-Scope），Android Sensors Overview（https://developer.android.com/develop/sensors-and-location/sensors/sensors_overview），Xposed API 82（https://api.xposed.info/）。
