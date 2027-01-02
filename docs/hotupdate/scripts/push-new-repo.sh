#!/usr/bin/env bash
# 在 GitHub 点链接 Create 出空仓库后，一条命令把本知识库全部内容推上去
# 用法：
#   GITHUB_TOKEN=<你的 token> bash scripts/push-new-repo.sh [owner/repo]
# 默认目标：HaoPengWu666/android-hotupdate-kit
# 令牌需具有目标仓库 Contents 读写权限（fine-grained PAT 勾 All repositories 或该仓库）
set -euo pipefail
HERE="$(cd "$(dirname "$0")/.." && pwd)"
TARGET="${1:-HaoPengWu666/android-hotupdate-kit}"
TOKEN="${GITHUB_TOKEN:-}"
if [ -z "$TOKEN" ]; then
  echo "缺少 GITHUB_TOKEN（需具有 $TARGET 的 Contents 写权限）" >&2
  exit 1
fi
cd "$HERE"
rm -rf .git
git init -q -b main
git config user.name "${GIT_USER:-HaoPengWu666}"
git config user.email "${GIT_EMAIL:-haopengwu666@users.noreply.github.com}"
git add -A
git commit -q -m "feat: Android WebView 单文件热更新 Kit（多源国内直连 + sha256 校验 + 双渠道打包）"
git push -q "https://x-access-token:${TOKEN}@github.com/${TARGET}.git" main
git remote remove origin 2>/dev/null || true
echo "PUSH_OK https://github.com/${TARGET}"
