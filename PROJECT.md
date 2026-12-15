# iQOO iOS 主题模块 — PROJECT

**目标**:在 iQOO Z9 Turbo 长续航版(PD2352M, OriginOS 4 / Android 16)上,通过 LSPosed 模块把系统 UI 改造成 iOS 27 / iPhone 17 视觉风格。

**当前阶段**:Phase 0 设备侦察(设备信息已到手,待连机拉包)

## 设备与 Root 状态(已确认,2026-12-15)
- 设备:iQOO Z9 Turbo 长续航版,型号 PD2352M
- 系统指纹:`vivo/PD2352M/PD2352:16/BP2A.250605.031.A3/...:user/release-keys` → **Android 16 (API 36)**,不是之前估的 Android 14!⚠️ 编译与 hook 目标全部按 API 36 走
- Root:**SukiSU Nova v3.0.0-r1 (LKM 内核 root)**,钩子类型 Tracepoint SyscallRedirect
- **Zygisk Next 1.5.3 已启用** → LSPosed (Zygisk) 可装,链路可行
- SELinux:强制执行;Seccomp:过滤模式

## 开发环境(本机已确认)
- JAVA_HOME = `C:\rea-tools\jdk21`(JDK 21, 注意 PATH 里先出现的是 JDK17,gradle 用 JAVA_HOME)
- Android SDK = `D:/_sdk/android-sdk`(platforms: 33~37;build-tools: 34~37)
- compileSdk/targetSdk 用 **36**;minSdk 26
- Gradle 9.7.1(`D:/_sdk/gradle-9.7.1/bin/gradle`)
- adb 在 `D:/_sdk/android-sdk/platform-tools/adb`
- 无 Android Studio;纯命令行 gradle 构建

## 技术路线
主方案:LSPosed 挂 `com.android.systemui`(vivo SystemUI),状态栏用自绘 overlay View 覆盖,字体走 RRO/资源替换。退路:Shizuku+无障碍 overlay / 三方启动器+图标包。

## 交付节奏
- Phase 0:连机拉 SystemUI apk 反编译摸底 + 验证 LSPosed 链路
- Phase 1(首版):状态栏 iOS 图标 + 灵动岛胶囊雏形 + 字体 → 交付可装 APK
- Phase 2:通知卡片样式 + 灵动岛展开动效
- Phase 3:控制中心 + 锁屏
- Phase 4:桌面图标包 + 手势/细节打磨

## 关键风险
1. OriginOS 深度定制,SystemUI 类名非 AOSP → 必须先逆向摸底
2. 灵动岛是挖孔遮挡模拟,非真实硬件岛
3. 状态栏钩子在 Android 16 上可能被 vivo 加签名/完整性校验