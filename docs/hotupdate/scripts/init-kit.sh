#!/usr/bin/env bash
# 一键把通用壳模板实例化成你的新 App 工程（替换仓库名 / 包名 / 应用名 / 游戏文件路径）
# 用法：
#   bash scripts/init-kit.sh <新工程目录> <GITHUB_USER> <PUBLIC_REPO> <REL_GAME> [PACKAGE] [APP_NAME]
# 示例：
#   bash scripts/init-kit.sh /workspace/my-app HelloWu my-app-update games/my-app.html com.demo.myapp "我的小游戏"
set -euo pipefail
HERE="$(cd "$(dirname "$0")/.." && pwd)"
DEST="${1:?缺少新工程目录}"
USER="${2:?缺少 GITHUB_USER}"
REPO="${3:?缺少 PUBLIC_REPO}"
REL_GAME="${4:?缺少游戏单文件相对路径，如 games/my-app.html}"
PKG="${5:-com.example.hotupdatekit}"
APP_NAME="${6:-HotUpdate Demo}"

[ -d "$DEST" ] && { echo "目标目录已存在，为避免覆盖请换一个：$DEST" >&2; exit 1; }
mkdir -p "$DEST"
cp -R "$HERE/template/." "$DEST/"

# 仅替换源码/清单/示例中的占位符，保持脚本本身通用
FILES=(
  "$DEST/src/com/example/hotupdatekit/MainActivity.java"
  "$DEST/AndroidManifest.xml"
  "$DEST/AndroidManifest.offline.xml"
  "$DEST/res/values/strings.xml"
)
for f in "${FILES[@]}"; do
  sed -i \
    -e "s/YOUR_GITHUB_USER/$USER/g" \
    -e "s/YOUR_PUBLIC_REPO/$REPO/g" \
    -e "s|YOUR_GAME.html|${REL_GAME##*/}|g" \
    -e "s|games/YOUR_GAME.html|$REL_GAME|g" \
    -e "s/com.example.hotupdatekit/$PKG/g" \
    -e "s/HotUpdate Demo/$APP_NAME/g" \
    "$f"
done
# 若包名改了，同步调整 Java 源码目录
if [ "$PKG" != "com.example.hotupdatekit" ]; then
  JDIR="$DEST/src/$(echo "$PKG" | tr '.' '/')"
  mkdir -p "$(dirname "$JDIR")"
  mv "$DEST/src/com/example/hotupdatekit" "$JDIR"
  rmdir "$DEST/src/com/example" "$DEST/src/com" 2>/dev/null || true
fi
sed -i \
  -e "s/YOUR_GITHUB_USER/$USER/g" \
  -e "s/YOUR_PUBLIC_REPO/$REPO/g" \
  -e "s|YOUR_GAME.html|${REL_GAME##*/}|g" \
  "$DEST/game-version.json"

echo "INIT_OK $DEST"
echo "下一步："
echo "  1) 把前端打成单文件 dist/index.html，并放到 $DEST/../dist/index.html"
echo "  2) 生成固定签名 keystore（只做一次，永久保管）："
echo "     keytool -genkeypair -v -keystore $DEST/release.keystore -alias key0 -keyalg RSA -keysize 2048 -validity 10000 -storepass android -keypass android -dname 'CN=Demo'"
echo "  3) 生成带 sha256 的清单："
echo "     VER=1.0.0 BASE_URL=https://$USER.github.io/$REPO/$REL_GAME node $HERE/tools/write_manifest.mjs"
echo "  4) 打包：OFFLINE_BUILD=0 bash $DEST/build.sh /path/app-online.apk"
