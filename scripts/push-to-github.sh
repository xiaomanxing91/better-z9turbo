#!/usr/bin/env bash
# 推到 https://github.com/xiaomanxing91/better-z9turbo(需用户 GitHub 认证)
# 用前:确认 Phase1 v5 已真机验收;若没装 gh,以下用 git+token 或已配置凭据。
set -e
cd "$(dirname "$0")/.."
git remote remove origin 2>/dev/null || true
git remote add origin https://github.com/xiaomanxing91/better-z9turbo.git
# 认证方式二选一:
#  a) gh auth login 后:  gh repo create xiaomanxing91/better-z9turbo --private --source=. --push  (或先建好空库)
#  b) git push -u origin main   ← 输入用户名+Token(personal access token, repo 权限)
git push -u origin main
