#!/usr/bin/env bash
# 通用 Android WebView 热更壳打包脚本（aapt2 → javac → d8 → zipalign → apksigner）
# 用法：
#   1) 先在前端项目产出单文件 dist/index.html（纯内联 IIFE，不能有 type="module"）
#   2) 把本目录复制到你的安卓工程根，改 AndroidManifest*.xml 的 package / versionCode
#   3) OFFLINE_BUILD=0 bash build.sh /path/to/app-online.apk   # 联网热更包
#      OFFLINE_BUILD=1 bash build.sh /path/to/app-offline.apk  # 零权限离线包
set -euo pipefail
SDK="${ANDROID_HOME:-/opt/android-sdk}"
BT="$SDK/build-tools/34.0.0"
AJ="$SDK/platforms/android-34/android.jar"
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"
cd "$HERE"
# 发布签名必须永久固定（覆盖安装绑定「包名 + 签名」），切勿每次重新生成 keystore
KS="${KS:-$HERE/release.keystore}"
[ -f "$KS" ] || { echo "缺少签名 keystore：$KS（生成一次并永久保管）" >&2; exit 1; }
OUT_APK="${1:-}"
OFFLINE_BUILD="${OFFLINE_BUILD:-0}"
DIST_HTML="${DIST_HTML:-$ROOT/dist/index.html}"
APP_VER="${APP_VER:-1.0.0}"
[ -f "$DIST_HTML" ] || { echo "缺少单文件网页：$DIST_HTML" >&2; exit 1; }

rm -rf build assets/web && mkdir -p build/gen build/classes build/dex assets/web
cp "$DIST_HTML" assets/web/index.html
printf '%s' "$APP_VER" > assets/web/version.txt
SRC_MANIFEST="$HERE/AndroidManifest.xml"
if [ "$OFFLINE_BUILD" = "1" ]; then
  SRC_MANIFEST="$HERE/AndroidManifest.offline.xml"
  touch assets/web/offline.txt
  [ -n "$OUT_APK" ] || OUT_APK="/workspace/app-offline.apk"
else
  rm -f assets/web/offline.txt
  [ -n "$OUT_APK" ] || OUT_APK="/workspace/app-online.apk"
fi
# 只改构建副本，绝不改模板原文件
MANIFEST="$HERE/build/AndroidManifest.xml"
sed -E "s/android:versionName=\"[0-9.]+\"/android:versionName=\"$APP_VER\"/" "$SRC_MANIFEST" > "$MANIFEST"
echo "内置版本: $APP_VER（离线=$OFFLINE_BUILD）"
if grep -q 'type="module"' assets/web/index.html; then
  echo "打包中止：index.html 仍含 type=module，file:// 无法加载（请打成内联 IIFE 单文件）" >&2
  exit 1
fi

$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -I "$AJ" --manifest "$MANIFEST" -o build/base.apk build/res.zip \
  -A assets --java build/gen --min-sdk-version 26 --target-sdk-version 34
JAVAC_LOG="$(mktemp)"
if ! javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJ" -d build/classes \
  $(find src build/gen -name '*.java') >"$JAVAC_LOG" 2>&1; then
  grep -v "bootstrap class path" "$JAVAC_LOG" >&2 || true
  rm -f "$JAVAC_LOG"
  exit 1
fi
grep -v "bootstrap class path" "$JAVAC_LOG" >&2 || true
rm -f "$JAVAC_LOG"
$BT/d8 --lib "$AJ" --min-api 26 --output build/dex $(find build/classes -name '*.class')
zip -j -q build/base.apk build/dex/classes.dex
$BT/zipalign -f 4 build/base.apk build/aligned.apk
$BT/apksigner sign --ks "$KS" --ks-key-alias key0 --ks-pass pass:android --key-pass pass:android \
  --out "$OUT_APK" build/aligned.apk
$BT/apksigner verify --print-certs "$OUT_APK" | head -3
echo "BUILD_OK $OUT_APK $(du -h "$OUT_APK" | cut -f1)"
