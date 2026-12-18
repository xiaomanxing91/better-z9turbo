# iQOO iOS 主题模块 — PROJECT

**目标**:在 iQOO Z9 Turbo 长续航版(PD2352M, OriginOS 6 / Android 16)上,通过 LSPosed 模块把系统 UI 改造成 iOS 27 / iPhone 17 视觉风格。

**当前基线**　v44（0.44.0）测试版。模块日志前缀为 `IQOO-iOS [Phase1-v44]`。

覆盖安装后，先在 LSPosed 中关闭并重新启用 iQOO iOS Theme，核对「系统界面」作用域，再在主题应用内选择「重启系统界面」并确认。部署脚本等待上述操作，不自动重启框架。

- **恢复路径**　原生控件更换时重建自定义布局，连接卡未就绪且无其他可用控件时保留系统布局。状态行失效时恢复动画属性。可选动效初始化失败时仍注册面板布局回调。

- **已落地**　状态栏时钟、信号和电池样式，控制中心自定义布局、双卡标识，以及常用、音乐、连接三页切换和媒体控制。
- **控制中心路径**　`MainHook` 通过 vivo 插件 `com.vivo.systemuiplugin` 的类加载器挂接 `VivoSuperQSPanel` 和 `VivoSuperQSTileLayout`，由 `ControlCenter` 在竖屏下调整原生 View 布局。
- **优先实测**　保存自定义布局并重启系统界面后检查排版。修改双卡标识后重新下拉，切换默认数据卡检查文字与电量有无重叠。连续拖动切页，检查媒体播放、连接开关、收起和再次展开。
- **未验收**　v44 在目标机上的模块加载、状态同步、动画流畅度、控制中心材质及横竖屏切换恢复仍待实机确认。旧版截图和日志仅供历史参考。

## 历史版本记录

**v24（0.24.0）阶段记录**　微调时钟和音量展开时的滑杆位置，当时待实机验证。

### v26 测试版
- 桌面时间恢复 16.5 sp，右移 5 dp，勿扰图标保持在同一行。
- 控制中心横滑切换时，顶部按钮和侧边导航随系统内容区同步淡出。

### v24 测试版
- 右侧导航展开时跟随下拉进度，切页时不受媒体卡、编辑键透明度影响。收起时随原生控件淡出。
- 展开后的电池复用桌面电池样式和尺寸，百分比显示在左侧，快充闪电在电池中间。
- 「服务运行中 ›」独立居中，行中心距顶约 74 dp。状态栏、页面和右侧页签同步下移 24 dp，顶部两键保持原位。下拉跟手，服务启停时弹性过渡。
- 退出编辑时重读原生快捷键状态和图标着色，刷新固定区和快捷区。圆键隐藏普通标签及按压时的阴影文字。
- 桌面状态栏时间从 16.5 sp 调到 15.5 sp，与勿扰等状态图标一起右移 3 dp。过渡时钟同步内边距和图标间距。
- 在竖屏固定区域排版时按控件标识定位亮度和音量，排版结束即恢复原生记录顺序。测试长按音量展开、关闭和重复长按时亮度是否保持在左侧。

### v23 测试版
- 右侧长按滑动时，选中的图标左移 6 dp、放大约 20% 并高亮，沿手指方向轻微拉伸。去掉胶囊背景和圆形底光。停顿约 160 毫秒或松手时图标回弹，当前页仍高亮。页面内容在松手后回弹。
- 振动和静音的固定尺寸由外层容器控制，保留内层系统按压动画，避免松手后按钮缩小。
- 控制中心快捷开关恢复 OriginOS 原生底色和图标着色，取不到系统色的快捷键使用原生图标。
- 竖屏控制中心为外置百分比和电池轮廓共同预留 63 × 14 dp，系统重排或重建电池控件时重新校正。
- 加号与电源键之间独立显示「服务运行中」，点击打开系统服务入口。没有服务时中间留空，保留隐私提示。
- 时间旁的定位箭头同时检查定位总开关与活动请求，关闭后同步更新过渡时钟，避免重新选中旧图标。

### v22 测试版
- 长按滑过常用、音乐和连接页时，内容使用约 132 毫秒的线性淡出、淡入。高亮圆点平滑移到目标，图标亮度同步过渡。
- 快速折返或跨页时，从当前透明度和高亮位置接续；按住时页面维持缩小，松手后只回弹一次。保留 OriginOS 材质和点击切页动画。

### v21 测试版
- 双卡、Wi-Fi、闹钟、勿扰和电池使用同一段下拉进度。沿用真实系统图标及开关状态，避免原生过渡图层切换时突然出现或横跳。
- 控制中心报告有前台服务时，在「＋」和电源键之间显示「服务运行中」，点击仍打开系统原来的入口。无相应服务时不显示该文字，相机和麦克风等隐私指示仍由系统管理。
- 保留 OriginOS 材质和右侧胶囊切页手势。建议慢拉半程再推回，并测试服务启动、停止及与隐私提示同时出现。

### v20 测试版
- 点右侧音符直接进入展开音乐页。封面、曲名、播放控制、进度及音量由系统媒体会话提供；不支持快进的音源会停用进度拖动。常用页仍保留紧凑音乐卡。
- 长按或拖动右侧胶囊，按位置切换常用、音乐、连接页，当前图标高亮。页内控件整体缩小。拖动时顶部状态栏、加号和电源键一起淡出，松手后恢复，只回弹一次。单击切页时旧页缩小淡出，新页弹出。
- 顶部使用系统下拉高度带动状态栏、加号及电源键从上方进入，支持半程停留和反向收起。右侧导航独立于音乐内容，切页时始终保留。面板继续用 OriginOS 模糊，音乐卡尝试复用原生卡片材质。

### v19 测试版
- 顶部加号、电源和右侧三个页签复用原生控件的透明度进度；收起、反向拖动、重新展开时同步更新。保留 OriginOS 材质与滑杆交互。
- 下移顶部按钮，重画加号、爱心、音符和天线；原生编辑页退出后恢复按钮，无需重新下拉。
- 主卡、右侧状态和电量对齐，副卡单独放左上。控制中心使用外置百分比和电池轮廓，桌面与锁屏继续用电池内数字。
- 实机重点测试慢推收起、快速反向下拉、切到连接页后收起、结束编辑后再点加号，以及切换默认数据卡后的对齐。

### v18 测试版
- 省电电池使用亮黄 `#FFD60A` 和深色数字。普通状态根据状态栏前景色切换白底深字或深底白字，保留灰色余量和短电池头。应用首页提供 63% 示例。
- 点右下四小圆区域展开连接卡，再操作飞行、互传、Wi-Fi、移动数据、蓝牙和热点，点空白收起。收起时三个大圆仍可直接使用，第四个小圆为更多入口，定位留在可编辑快捷区。调整 Wi-Fi 圆心和互传文字的显示。
- 顶部加号进入编辑，长按电源图标打开系统电源菜单。点按或上下滑动右侧页签切页。下方已适配的开关开启时为白底深色图标，旋转锁定、静音和录屏用红色图标。
- 实机请重点验证四个小圆都只触发展开、连续切换六键、快速开合面板、横竖屏和编辑页恢复，以及电量数字对比度。

### v17 测试版
- 连接卡使用原生飞行模式、Wi-Fi 和移动数据按钮，按可用性加入 vivo 互传、蓝牙、热点和定位。右下小圆直接使用系统快捷开关，状态和点击由插件处理，不修改用户编辑的快捷列表。
- 顶部左侧「+」打开原生编辑页，右侧保留设置。振动和静音分开显示。常用快捷键及媒体按键使用新的矢量图标；不明确的播放状态、不可用开关沿用系统图标。保留原生背景、模糊、滑杆和下拉动画。
- 应用首页显示静态排版示例，颜色和状态仅供示意。覆盖安装后可用「重启系统界面」加载。重点核对小圆点击、长按、实际状态同步、编辑页、横竖屏切换、快速开合以及播放/暂停。

### v16 测试版
- 在 LSPosed 确认模块启用、作用域为「系统界面」，然后在应用首页点击「重启系统界面」并确认。首次使用请在 SukiSU Nova 中授权本应用。
- 按钮只重启 `com.android.systemui` 进程。检测到新进程后才报告成功。状态栏和控制中心会短暂重载；若需要框架软重启，请继续使用 SukiSU Nova。

### v15 测试版
- 依照参考图重画快充闪电，保留上下圆尖角。百分比与闪电并排居中，桌面两者跟随左上角时间颜色。仍只在系统识别为闪充或引擎快充时显示闪电，普通充电不显示。
- 桌面时钟旁图标依据系统的状态标记判定是否开启。新通知动画短暂改变原槽的可见性或宽度时，已选中的勿扰月亮保持在时钟旁，原槽也不再重复绘制。
- 建议实测：分别连接普通充电器与快充充电器，再开启勿扰并收几条通知，检查月亮是否稳定以及关闭勿扰后是否消失。
- 覆盖安装后在 LSPosed 确认模块已启用、作用域为「系统界面」，优先使用上一版已验证的单独重启 SystemUI 流程。临时 root 若需要软重启，请使用 SukiSU Nova。

### v14 验证版
- `HomeStatus` 选择图标时暂时保留 `StatusBarIconView.isIconVisible()` 的系统原始结果；被移到时钟旁的图标只在正常绘制路径隐藏。这避免候选扫描遇到被自身 hook 改为不可见的图标，导致选中状态循环和重复重排。
- 控制中心代理状态行不再随布局变化逐次写入 X/Y 位移，避免双卡/图标可见状态变化时发生瞬移，并交还给 OriginOS 原生过渡。需在实机反复开合右上角面板确认观感和重叠情况。
- 快充闪电仅在 `FLASH_CHARGE_MODE` 或 `ENGINE_CHARGE_MODE` 且处于充电状态时绘制；普通充电不显示。折线尖端采用曲线圆角。预览含普通充电与快充两种样本。

### v13 验证版
- 控制中心代理状态行不再随布局变化逐次写入 X/Y 位移，避免双卡/图标可见状态变化时发生瞬移，并交还给 OriginOS 原生过渡。需要在实机反复开合右上角面板确认观感和重叠情况。
- 桌面仅将被移到时间旁显示的状态图标从原槽隐藏；应检查时钟侧显示和信号组旁空位。
- 快充闪电仅在 `FLASH_CHARGE_MODE` 或 `ENGINE_CHARGE_MODE` 且处于充电状态时绘制；普通充电不显示。折线尖端采用曲线圆角。预览含普通充电与快充两种样本。

### v12 基线
- 横向电池在附着、缩放和样式更新时统一使用充电时的占位（560 dpi 下为 103 × 42 px）。桌面电量数字跟随左上角时钟的文字颜色，时钟变色时刷新电池。锁屏和控制中心采用各自的原生文字颜色。`mInCharge` 和 `mCharging` 同时为真时显示同色闪电，普通充电和快充采用同一图案。
- `build/v12-clock-tint.png` 展示时间与充电、普通、满电、低电量和省电图标。Java2D 模拟检查 909 组电量及配色组合、1,440 个 HH:mm 时间点，字体与 Android 有差异。
- `ClockFace` 仅对 HH:mm 调整可见字距，保留时间原文。通过 `setFakeClockStyle` 同步收起时的过渡时钟。`HomeStatus` 在竖屏状态栏左右各增加 8dp 内边距，时间旁按定位、专注、静音或振动的优先顺序显示一个图标。闹钟保留在控制中心。信号柱、Wi-Fi 和电池轮廓改用更圆的形状。
- 取消 v11 逐帧覆盖代理位置及透明度，右上角的电池随第一行原生动画移动。需上机核对开合时左右两端的复位、双卡与挖孔间距、定位及专注切换、普通充电和快充、充满后拔线。v11 的零超时帧记录不代表局部卡顿已解决。

### v11 控制中心与右上角状态栏
- 仅在 OriginOS 插件的竖屏快捷面板生效；保留原生卡片材质、原生滑杆交互及设置状态。左右滑杆交换位置，四列快捷开关压缩为等距圆形触控区，保留系统编辑页。
- 右上角真实状态行在双卡时过渡到紧凑布局。初版在每帧写入代理电池位置和透明度以校准两行图标中心；用户实测动画仍卡，v12 已移除此项逐帧干预。
- 实机截图：`build/v11-small.png`、`build/v11-home.png`。三次控制中心滑动共 355 帧，GfxInfo 记录 0 帧晚于系统 deadline；此指标不能反映局部观感卡顿，用户反馈仍以实测为准。

### v7 桌面、锁屏与下拉状态栏
- 依据 `build/v6-systemui.txt`，在桌面之外增加 `VivoKeyguardStatusBarView` 和 `vivo_split_qs_status_icons_container` 匹配。共用信号、Wi-Fi、电池与网速处理。保留锁屏大时钟、运营商和快捷开关。
- 桌面时钟调至 16.5sp，收紧数字间距。下拉插件的 `VivoQSHeader` 内仅处理 `header_clock` 的字体与字距，保留原字号。调整信号柱高度和电池宽度，电量数字略缩小并加粗。
- `NetworkRow` 分别跟踪每个状态栏。普通 Wi-Fi 图标实际可见时，跳过对应的流量箭头和蜂窝类型角标绘制。两张卡的信号强度仍分别显示。系统切换至蜂窝或显示 Wi-Fi 异常提示时恢复角标。
- `scripts/deploy-verify.sh` 只使用 SukiSU Nova 软重启。新增 `[Phase1-v7]` 日志区分 `home`、`lock`、`shade`。脚本验证桌面初始化后即可退出，仍需单独验证锁屏、下拉、Wi-Fi 切换、充电、百分比去重和深浅色效果。

### v6 顶部状态栏
- 作用域仅 `com.android.systemui`。只对 `PhoneStatusBarView` 下的图标改绘。保留原生时钟格式，17sp、650 字重、等宽数字、收紧间距。沿用 v5 的通知区处理。
- `VivoMobileSignal` 和 `AnimatedImageView` 均未声明 `onDraw`。`setLevel(int, boolean)` 后按控件保存 0–4 档，双卡独立。`WifiViewBinder$bind$updateTask$1.run` 更新的 `$iconView` 是 `wifi_signal`，不是 `status_bar_dot`。只匹配 `vivo_wifi_signal_0` 至 `_3`。共用一次 `ImageView.onDraw` 钩子，未标记的控件直接走原生。
- `VivoHorBatteryIconView` 使用 `mBatteryLevel`、`mInCharge`、`mIsPowerSave` 和 `mTextColor`。成功画出数字才收起外置百分比，未知状态、竖向和圆形样式走原生。`VivoNetworkSpeedView` 附着及可见性更新时收起网速，不改系统设置。
- 已安装并通过 SukiSU Nova 软重启，临时 root 保留。日志中观察到时钟、电池、双卡信号、Wi-Fi 和网速处理。`build/v6-before.png` 仍有两枚 5G 角标与 Wi-Fi 流量箭头，锁屏和下拉仍为原生样式。

## 设备与 Root 状态(已确认,2026-12-15)
- 设备:iQOO Z9 Turbo 长续航版,型号 PD2352M, adb 型号 V2352GA
- 系统指纹:`vivo/PD2352M/PD2352:16/BP2A.250605.031.A3/...:user/release-keys` → **Android 16 (API 36)** ⚠️ 编译与 hook 目标全部按 API 36 走
- Root:**SukiSU Nova 越狱模式 (LKM 内核 root)**,钩子 Tracepoint SyscallRedirect,临时 root(不动分区)
- **Zygisk Next 1.5.3 已启用** → **LSPosed (Zygisk) 已激活**:lspd 进程运行,模块注入 SystemUI 已验证(logcat `IQOO-iOS` 标签)
- SELinux Enforcing;多用户:0 机主 / 666 XSpace / 999 应用分身

## 开发环境(本机已确认)
- JAVA_HOME = `C:\rea-tools\jdk21`(JDK 21;PATH 里先出现 JDK17,gradle 用 JAVA_HOME)
- Android SDK = `D:/_sdk/android-sdk`(platforms: 33~37;build-tools: 34~37)
- compileSdk/targetSdk 用 **36**;minSdk 26;AGP 8.13.0
- Gradle 用 **8.14.2**(`/d/_sdk/gradle-8.14.2/bin/gradle`)——9.7.1 与 AGP 8.x 不兼容("InternalProblems removed in Gradle 9.6")
- adb 在 `D:/_sdk/android-sdk/platform-tools/adb`;Xposed API 82 jar 在 `app/libs/xposed-api-82.jar`(compileOnly)
- 无 Android Studio;纯命令行 gradle 构建

## 技术路线(已按用户反馈多轮修正)
**用户核心诉求:「主题思路」—— 状态/位置/动画全用原生,只换图标外观。**
- ❌ v2 自绘假右侧组(v2)、隐藏原生 + 覆盖层(v4)均被否决——"图标乱飞/假状态"
- ✅ **v5「原位改绘」**:不隐藏原生控件、不加覆盖层;hook 原生图标控件的 `onDraw`,before 把画布平移出可视区(super 后原生 drawable 不再出现在原处),after 反射读控件自身真值字段,在原位置、原尺寸画 iOS 样式。
- 灵动岛:用 vivo 原生原子岛机制(用户 m00694:岛让系统原生原子岛常驻,后续再调大小/交互)——`vivo_trans_island_mode=1` 已开,StatusIslandPolicy 等类已逆向
- 时钟:v3 已验证 `sans-serif-medium BOLD 17sp + setEms(5)`,用户满意

### v5 hook 目标(逆向核实,非猜测)
- **电池**:真画电池的是 **vivo 三个电池样式子类**(按 `status_bar_battery_style` 选一,各自重写 onDraw):`com.vivo.systemui.battery.VivoCirBatteryIconView` / `VivoHorBatteryIconView` / `VivoVerBatteryIconView`(classes4.dump.txt @270147/270721/271864,onDraw @270360/271276/272085,super 是空实现的 `View.onDraw`)。⚠️ `BatteryMeterView` 只是**容器**,`VivoBatteryMeterView` 不重写 onDraw——hook 容器无效(3bee900 修复)。真值字段在 `VivoBatteryIconBaseView`:`mBatteryLevel`(I)/`mPluggedIn`(Z)/`mCharging`(Z)/`mCharged`(Z)/`mIsPowerSave`(Z)。
- **信号**:`com.vivo.systemui.statusbar.network.VivoMobileSignal`(classes2.dump.txt @608808,superclass `AnimatedImageView`,**不重写 onDraw**→ hook `AnimatedImageView.onDraw`+接收者过滤生效)。真值经 `setLevel(I)` 灌入(旧管线直接调;新管线 `MobileIconBinder` 也最终调它,含 5 个 ImageView 兄弟槽位放 2G/3G/4G/5G 文字等)。
- **WiFi**:`ModernStatusBarWifiView` 是**容器 FrameLayout**(extends `ModernStatusBarView` extends `BaseStatusBarFrameLayout`,不直接画图标);图标是 binder 里 check-cast 出的**多个子 ImageView**(5a149e 等,主图标/热点/活动箭头),`ModernWifiIconState.icon` 存资源 id。→ v6 改绘方案:hook `ModernStatusBarWifiView.onDraw` 平移画布 + 遍历子 ImageView 判断可见性,或 hook 子 ImageView 的 onDraw 过滤父链。本轮(v5)只 setVisibleState/islandState 追踪状态,原生 WiFi 图标按真值显示。
  - **v6 具体目标已定位**:WifiViewBinder.bind(classes3.dump.txt @1829835 起)里主 WiFi 图标 `check-cast → com.android.systemui.statusbar.StatusBarIconView`(@1829931,ImageView 子类)——这是 v6 可直接 hook onDraw 的绘制类;另有多个兄弟 ImageView(热点/活动箭头)。

### 原生岛常驻机制(StatusIslandPolicy, classes4.dump.txt @343482)
- 关键方法(已提取,50 个中筛选):`onStateChanged(II)V`(岛的开关总入口,改 mIslandState)、`animateShowStatusBar(ZII)V`(岛隐藏→状态栏回来)、`animateHideStatusBar(ZZZII)V`(状态栏收缩让位)、`onIslandWidthChangedListener(FFLjava/lang/String;)V`、`onBatteryLevelChanged(IZZZIIIIIIZ)V`、`updateBatteryLabel(Z)V`、`getBatteryWidth()F`、`resetEndSideContentWhenPullSplitQsStatusBar()V`。
- 标志位字段(全部 PUBLIC):`mStatusIslandEnabled`(Z #26)/`mTransIslandShow`(Z #27)/`mStatusBarHideForIsland`(Z #29,注意字段索引 #26/27/29,非连续)。
- 构造:<init>(Context, Handler);注册 `VivoStatusBarIsLandInjector.addAtomIslandCallback` + CommandQueue.addCallback + CallbackController.addCallback;mResetVisRunnable/mHideStatusBarRunnable 各挂 handler。
- 岛渲染本体 `LowPowerIsland`(Context ctor)注入。
- 常驻思路(Phase2):hook `onStateChanged` 强制 show 状态 + hook `animateShowStatusBar` 保持隐藏(或动画透明化处理),让原子岛在无活动通知时也常驻显示。

## 从零构建
```bash
cd /d/a/iqoo-ios-theme
export JAVA_HOME="C:\\rea-tools\\jdk21"
export ANDROID_HOME="D:\\_sdk\\android-sdk"
/d/_sdk/gradle-8.14.2/bin/gradle assembleDebug --no-daemon -q
# 产物:app/build/outputs/apk/debug/app-debug.apk
```

## 历史部署流程（旧版命令，仅供追溯）
```bash
# 1. 安装
adb install -r app/build/outputs/apk/debug/app-debug.apk
# 2. ⚠️ 框架级重启 —— 只准用 ksud soft-reboot(或手机 SukiSU Nova 的软重启按钮),禁 adb reboot / pkill!
adb shell "su -c '/data/adb/ksu/bin/ksud soft-reboot'"
# 3. 看日志(modules log 比 logcat 可靠)
adb shell "ls -t /data/adb/lspd/log/ | head -1"   # 最新的 modules_*.log
```

## 历史交付计划（阶段状态以当时为准）
- ✅ Phase 0:设备侦察 + LSPosed 链路验证(17:07 里程碑)
- 🔧 Phase 1(当前):状态栏 iOS 图标(时钟✅/岛=原生原子岛/信号电池=v5 原位改绘待验证)→ 交付可装 APK
- ⏳ Phase 2:控制中心 / 通知 / 锁屏
- ⏳ Phase 3:桌面 / 多任务 / 手势
- 📌 未做:git 推送到 https://github.com/xiaomanxing91/better-z9turbo(等版本验证通过,需用户提供 push 凭据)

## 关键风险
1. OriginOS 深度定制,SystemUI 类名非 AOSP → 已逆向出关键类(StatusIslandPolicy / VivoBatteryMeterView / VivoMobileSignal / ModernStatusBar*View)
2. 灵动岛是挖孔遮挡模拟,非真实硬件岛
3. 状态栏在 Android 16 上可能有 vivo 签名/完整性校验(目前未触发)
4. 临时 root:一切框架级重启只能用 `ksud soft-reboot`,禁 reboot/pkill 全家桶
### 原生岛常驻:候选 hook 点(按最小干预排序,待真机选型)
1. **A 广播注入(最轻)**:hook `VivoStatusBarIsLandInjector.onStateChanged(II)` after——newState 将被置 0 时改 2,状态永远停留"岛显示态"。风险:状态栏压缩逻辑(mStatusBarHideForIsland)可能挤右图标,需配 B。
2. **B 空操作动画**:hook `StatusIslandPolicy.animateHideStatusBar(ZZZII)`/`animateShowStatusBar(ZII)` after 直接返回——状态栏永不隐藏/显示,岛常驻。
3. **C 布尔强制**:反射恒置 `mStatusIslandEnabled=true` + hook onStateChanged 防归零。
mIslandState 语义(推测):0=无、1=入岛前过渡、2=窄岛、3=宽岛(多语义)、4=分屏 QS 态。验证口径:无通知时深色胶囊常驻屏幕顶部中央;有通知自然展开/收缩不吃电池;锁屏岛消失、解锁回常驻。

## 历史推断（2026-12-15）　Phase 2 的 QS 与锁屏 Compose 侦察

以下推断来自当时发现的 Compose 类和标志。关于 QS 主体无法使用 View hook 的判断不适用于 v42 的 vivo 插件路径。

- **下拉控制中心(QS)**:Android 16 已迁移到 **Jetpack Compose** —— `com/android/systemui/qs/composefragment/`(QSFragmentComposeKt / SceneKeys / QSFragmentComposeViewModel)+ `qs/flags/QsInCompose` 标志全在。传统 View hook(挂 onDraw/布局)对 QS 面板主体**失效**;改造要走 Compose 侧(阶段化替换 tile composable / 动 GridAnchor)或改 QSTileViewImpl 层级视图(QSTileViewImpl 仍是传统 View,可 hook 单个磁贴)。
- **vivo 亮度条是传统 View**:`com.vivo.systemui.qs.brightness.VivoBrightnessSliderView`(继承链到 View)→ 可 hook onDraw 做 iOS 风格亮度滑杆,是 Phase2 的落地抓手之一。
- **锁屏**:`com/android/systemui/keyguard/ui/composable/`(LockscreenScene / DefaultBlueprint / DefaultClockSection / StatusBarSection / TopAreaSection)+ `keyguard/ui/view/layout/sections/KeyguardSectionsModule` —— 也是 **Compose blueprint 架构**,锁屏时钟/布局改造同走 Compose 侧;但 `TopAreaSection`(锁屏顶部状态栏区)含 View 兼容层,锁屏状态栏可复用 Phase1 的 hook 思路。
- 推论:Phase2 控制中心与锁屏,应优先做「能 hook 到的 View 层」(亮度条、磁贴 QSTileViewImpl、锁屏状态栏 TopAreaSection),全 Compose 区域的 iOS 换肤放到最后攻坚(需研究 vivo 是不是有自绘的控制中心替代路径)。

### Phase 2 通知面板(仍是传统 View,可 hook)
- **通知面板本体**:`com.android.systemui.shade.NotificationPanelView` / `NotificationPanelViewController` / `NotificationShadeWindowView`(Android 16 仍保留传统 View 实现,未完全 Compose 化)。
- **通知行**:`com.android.systemui.statusbar.notification.row.ActivatableNotificationView` → `ExpandableOutlineView` → `ExpandableView` 继承链;`NotificationStackScrollLayout` 栈滚动布局;`StatusBarNotificationViewBinderModule`(viewbinder 注入)。
- **通知图标**:`StatusBarNotificationIconViewStore` / `NotificationIconContainerStatusBarViewBinder` 一族 viewbinder(注入式,非继承)hook 需要拦 binder 而不是 onDraw;但 `StatusBarIconView`(已用于 v6 WiFi 目标)就是通知图标本体 → **Phase2 通知图标 iOS 化可复用 v6 的 StatusBarIconView hook**。
- 结论:通知面板/通知卡片圆角/通知图标可以传统 View 层改造;**iOS 通知弹窗样式化**(圆角卡片+胶囊标题)目标 = ActivatableNotificationView(卡片容器,可 hook onDraw 改圆角/背景)。

## 历史清单（2026-12-15，设备离线期间的构建、部署记录与推断）
- 仓库 14 提交,工作区干净;APK 19,490B 已构建(含幂等按键 tag + hook 错误计数)。
- 部署命令:`bash scripts/deploy-verify.sh`(等设备→install -r→ksud soft-reboot→等注入→查 6 铁证→截图)。
- 推送:见 scripts/push-to-github.sh(本机 github.com 直连不通,需代理或用户网络)。
- Phase2 前置侦察已入档:QS 是 Compose(vivo 亮度条 VivoBrightnessSliderView 是传统 View);锁屏是 Compose blueprint(TopAreaSection 可复用 Phase1);通知面板/卡片/图标是传统 View 可 hook。

## Phase2 岛控制面:com.vivo.island 服务(2026-12-15 反汇编,SystemUIPlugin)
SystemUIPlugin.apk(=com.vivo.systemuiplugin)自带完整岛 Binder 服务 com.vivo.island(package,3 dex,19,116 类):
- IslandServiceIf(AIDL,classes3.dump.txt @342006):addCallback(IslandServiceListener)/removeCallback/getService
- IslandService$mManagerBinder$1(classes.dump.txt @1299745)操作:clickNotificationWithDelayUpdate/handleSlideDragOut/hideIslandForScreenSharingPrivate/notifyArrived/notifyBackPressed/notifyHeadsUpTouchRegion/notifyLauncherStatus/syncGroupIslandWindow/toggleRecentApps
- **DynamicCapsuleStateController**(classes.dump.txt @1305617,com.vivo.island.state)「动态胶囊」状态控制器,核心字段 mSubBounds/mSubCapsule/mSubSpring/mWLeftTransition/mWRightTransition;方法:getMainBounds/getMainCapsule/getSubBounds/getSubCapsule/setMaxContainerWidth/setCenterLocation/updateCapsuleBounds/updateExpandRadius/updateOffsetY/handleMainCapsuleSwipe/handleSubCapsuleSwipe/handleExpandedSwipe/setAlignToLeft/getFinalMainBounds/beginFrameDetect/notifyUIChanged/vibrate → iOS 胶囊形态调整的官方把手
- IslandTouchableRegionManager / SuperXNotificationDataController(通知数据)同包
- IslandServiceIf/IslandServiceManager 定义只在 SystemUIPlugin classes3.dump.txt(classes.dump.txt 与 SystemUI 内只有引用)
→ Phase2「原生岛常驻+胶囊尺寸」优先走这套服务/hook DynamicCapsuleStateController,再降级到 StatusIslandPolicy 状态机(见上节)。
