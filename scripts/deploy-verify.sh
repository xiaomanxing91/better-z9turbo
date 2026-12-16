#!/usr/bin/env bash
# 用法：bash scripts/deploy-verify.sh。临时 root 仅使用 SukiSU Nova 软重启。

set -uo pipefail
export MSYS_NO_PATHCONV=1
export PATH="$PATH:/d/_sdk/android-sdk/platform-tools"

ADB=${ADB:-adb}
cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 1
APK="app/build/outputs/apk/debug/app-debug.apk"
LSPD_LOG_DIR="/data/adb/lspd/log"
TAG="IQOO-iOS [Phase1-v19]"

say()  { printf '[deploy] %s\n' "$*"; }
warn() { printf '[warn] %s\n' "$*" >&2; }
die()  { printf '[FAIL] %s\n' "$*" >&2; exit 1; }

command -v "$ADB" >/dev/null 2>&1 || die "adb 未找到"
[ -f "$APK" ] || die "APK 不存在: $APK (请先构建 assembleDebug)"

say "检查已连接设备"
SERIAL=$("$ADB" devices | tr -d '\r' | awk '$2=="device" {print $1}') || die "无法获取设备列表"
[[ -n $SERIAL && $SERIAL != *$'\n'* ]] || die "请只连接一台已授权的设备"
device() { "$ADB" -s "$SERIAL" "$@" | tr -d '\r'; }
root_shell() { device shell "su -c '$1'"; }

MODEL=$(device shell getprop ro.product.model) || die "无法读取型号"
PRODUCT=$(device shell getprop ro.product.name) || die "无法读取产品名"
say "设备: serial=$SERIAL model=$MODEL product=$PRODUCT"
[[ $MODEL == V2352GA || $PRODUCT == PD2352M ]] || die "型号不符，停止部署"

[[ $(root_shell 'id -u') == 0 ]] || die "su root 检查失败"
root_shell 'test -x /data/adb/ksu/bin/ksud' || die "未找到 SukiSU Nova ksud，停止部署"

say "安装 APK"
INSTALL=$(device install -r "$APK") && grep -qx Success <<<"$INSTALL" || die "安装失败 $INSTALL"

# 记录软重启之前的模块日志。支持日志换文件，也支持原文件追加。
latest_log() { root_shell "ls -t $LSPD_LOG_DIR/modules_*.log 2>/dev/null | head -1"; }
valid_log() { [[ $1 =~ ^/data/adb/lspd/log/modules_[a-zA-Z0-9_.:+-]+\.log$ ]]; }
OLD_LOG=$(latest_log) && valid_log "$OLD_LOG" || die "无法取得 LSPosed 日志基线"
LINES=$(root_shell "wc -l < $OLD_LOG") && [[ $LINES =~ ^[0-9]+$ ]] || die "日志基线不可读"

say "执行 SukiSU Nova ksud soft-reboot"
root_shell '/data/adb/ksu/bin/ksud soft-reboot' || warn "软重启命令未正常返回，等待新日志确认"
say "等待 SystemUI 恢复，请解锁手机以触发顶部状态栏绘制"
LOG_FULL=''
seen() { [[ $LOG_FULL == *"$TAG $1"* ]]; }
for ((attempt=0; attempt<60; attempt++)); do
  sleep 2
  [[ $(device shell getprop sys.boot_completed 2>/dev/null) == 1 ]] || continue
  NEW_LOG=$(latest_log 2>/dev/null) && valid_log "$NEW_LOG" || continue
  START=1
  [[ $NEW_LOG == "$OLD_LOG" ]] && START=$((LINES + 1))
  LOG_FULL=$(root_shell "tail -n +$START $NEW_LOG | grep -F \"$TAG\"" 2>/dev/null) || continue
  seen 'all hooks registered' && seen 'home battery drawn' && break
done
[[ -n $LOG_FULL ]] || die "未发现新的 v19 日志，请检查设备连接、root 和 LSPosed 作用域"
printf '%s\n' "$LOG_FULL" | tail -n 35

say "检查 v19 钩子证据"
FAIL=0
for marker in "all hooks registered" "home battery drawn"; do
  if seen "$marker"; then
    say "OK: $marker"
  else
    warn "未发现: $marker"
    FAIL=1
  fi
done
for marker in "shade connectivity arranged" "shade grid compacted" {home,lock}" SIM gap closed" {home,shade}" clock styled" {lock,shade}" battery drawn" {home,lock,shade}" signal drawn" {home,lock,shade}" wifi drawn" {home,lock,shade}" speed hidden"; do
  if seen "$marker"; then
    say "OK: $marker"
  else
    say "本次未触发: $marker (需相应网络状态和绘制事件)"
  fi
done
[ "$FAIL" = "0" ] || die "v19 注入或顶部状态栏初始化证据不完整"
say "顶部初始化已验证。锁屏、下拉状态栏及网络切换效果需要分别核对。"
