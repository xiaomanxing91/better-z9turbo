#!/usr/bin/env bash
# iQOO iOS 主题 Phase1 v5 一键部署 + 验证
# 用法: bash scripts/deploy-verify.sh
# 依赖: adb 在 PATH(或 ANDROID_HOME/platform-tools);设备需已 root + LSPosed 模块已启用
# 流程: 等设备 → 安装 APK → ksud soft-reboot → 等设备回来 → 抓 lspd 日志铁证 → 截状态栏图 → 亮度像素分析

export MSYS_NO_PATHCONV=1
export PATH="$PATH:/d/_sdk/android-sdk/platform-tools"
ADB=adb
APK="/d/a/iqoo-ios-theme/app/build/outputs/apk/debug/app-debug.apk"
PKG="com.iqoo.iostheme"
LSPD_LOG_DIR="/data/adb/lspd/log"
SHOT="/data/local/tmp/ios_statusbar.png"
LOCAL_SHOT="/d/a/iqoo-ios-theme-device-logs/ph1_statusbar_deploy.png"

say(){ echo -e "\033[1;32m[deploy]\033[0m $*"; }
warn(){ echo -e "\033[1;33m[warn]\033[0m $*"; }
die(){ echo -e "\033[1;31m[FAIL]\033[0m $*"; exit 1; }

say "等待设备上线(15s 轮询)..."
$ADB wait-for-device 2>/dev/null
for i in $(seq 1 15); do
  state=$($ADB get-state 2>/dev/null)
  [ "$state" = "device" ] && break
  sleep 2
done
[ "$($ADB get-state 2>/dev/null)" = "device" ] || die "设备未就绪(get-state=$($ADB get-state 2>/dev/null))"

say "旧日志时间戳基线"
OLD_LOG=$($ADB shell "su -c 'ls -t $LSPD_LOG_DIR/modules_*.log 2>/dev/null | head -1'" 2>/dev/null | tr -d '\r')
say "旧日志: $OLD_LOG"

say "安装 APK ($APK)"
$ADB install -r "$APK" || die "adb install 失败"
say "确认安装路径"
$ADB shell "pm path $PKG" 2>/dev/null | tr -d '\r'

say "ksud soft-reboot(框架级重启,保留 root)..."
$ADB shell "su -c '/data/adb/ksu/bin/ksud soft-reboot'" >/dev/null 2>&1
say "已触发软重启,等待设备回来(最长 120s)..."
$ADB wait-for-device 2>/dev/null
for i in $(seq 1 60); do
  boot=$($ADB shell "getprop sys.boot_completed" 2>/dev/null | tr -d '\r')
  [ "$boot" = "1" ] && break
  sleep 2
done
[ "$($ADB shell 'getprop sys.boot_completed' 2>/dev/null | tr -d '\r')" = "1" ] || warn "boot_completed 未确认,继续尝试"

say "等待 LSPosed 模块注入(轮询 lspd 新日志)"
NEW_LOG=""
for i in $(seq 1 20); do
  NEW_LOG=$($ADB shell "su -c 'ls -t $LSPD_LOG_DIR/modules_*.log 2>/dev/null | head -1'" 2>/dev/null | tr -d '\r')
  if [ -n "$NEW_LOG" ] && [ "$NEW_LOG" != "$OLD_LOG" ]; then break; fi
  sleep 2
done
say "新日志: ${NEW_LOG:-未找到新日志}"
if [ -n "$NEW_LOG" ]; then
  say "===== LSPosed 模块日志(最新) ====="
  $ADB shell "su -c 'tail -n 40 \"$NEW_LOG\"'" 2>/dev/null | grep -E "IQOO-iOS|live|inject" | tail -n 30
fi

say "===== 日志铁证检查 ====="
LOG_FULL=$($ADB shell "su -c 'cat \"$NEW_LOG\"'" 2>/dev/null)
for marker in "hooked PhoneStatusBarView.onFinishInflate" "applyIosStatusBar ok" "All hooks registered" "battery onDraw redraw fired" "signal onDraw redraw fired" "VivoMobileSignal.setLevel"; do
  if echo "$LOG_FULL" | grep -q "$marker"; then
    say "✅ $marker"
  else
    warn "❌ $marker(未出现)"
  fi
done

say "截状态栏图"
$ADB shell "su -c 'screencap -p $SHOT'" 2>/dev/null
$ADB pull "$SHOT" "$LOCAL_SHOT" >/dev/null 2>&1 && say "截图 → $LOCAL_SHOT" || warn "截图 pull 失败"

say "收尾: 电池/信号是否改绘成功看上面 ✅ 标记;截图可再用亮度分析核对"
echo "完成"