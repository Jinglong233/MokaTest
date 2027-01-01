#!/usr/bin/env bash
# 启动供 MokaTest AI 工作台调用的共享 Playwright MCP HTTP 服务（默认端口 18931）
# 用法（Git Bash，前台运行，Ctrl+C 停止）：
#   HEADED=1 bash scripts/start-ai-workbench-mcp.sh   # 有头浏览器（工作台发指令时桌面弹出窗口看 AI 操作）
#   HEADED=0 bash scripts/start-ai-workbench-mcp.sh   # 无头浏览器（后台运行）

set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR/.."

PORT="${MCP_PORT:-18931}"
HEADED="${HEADED:-1}"
SLOW_MO="${SLOW_MO:-150}"
MCP_CDP_PORT="${MCP_CDP_PORT:-18932}"
MCP_RUNTIME="${MCP_RUNTIME_DIR:-/tmp/mokatest-mcp-0.0.88}"
CLI_JS="$MCP_RUNTIME/node_modules/@playwright/mcp/cli.js"

mkdir -p "$MCP_RUNTIME/out"
if [ ! -f "$CLI_JS" ]; then
  echo "安装锁定版 @playwright/mcp@0.0.88 ..."
  [ -f "$MCP_RUNTIME/package.json" ] || printf '{"name":"mokatest-mcp-runtime","private":true,"version":"1.0.0"}\n' > "$MCP_RUNTIME/package.json"
  (cd "$MCP_RUNTIME" && PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 npm install --save-exact --no-audit --no-fund @playwright/mcp@0.0.88)
fi

CHROME_BIN="${CHROME_BIN:-$LOCALAPPDATA/ms-playwright/chromium-1169/chrome-win/chrome.exe}"
if [ ! -f "$CHROME_BIN" ]; then
  CHROME_BIN=$(ls "$LOCALAPPDATA"/ms-playwright/chromium-*/chrome-win*/chrome.exe 2>/dev/null | head -1 || true)
fi

cat > "$MCP_RUNTIME/workbench-config.json" <<EOF
{
  "browser": {
    "isolated": true,
    "launchOptions": { "slowMo": ${SLOW_MO}, "args": ["--remote-debugging-port=${MCP_CDP_PORT}", "--disable-dev-shm-usage"] }
  },
  "sharedBrowserContext": false,
  "webmcp": false,
  "codegen": "typescript",
  "snapshot": { "mode": "full", "boxes": false },
  "timeouts": { "action": 10000, "navigation": 30000, "settle": 400, "idle": 300000 },
  "redactUrlParams": ["access_token", "id_token", "token", "code"]
}
EOF

ARGS=("--isolated" "--no-sandbox" "--caps=testing")
if [ "$HEADED" != "1" ]; then ARGS+=("--headless"); fi
if [ -n "$CHROME_BIN" ] && [ -f "$CHROME_BIN" ]; then
  ARGS+=("--executable-path" "$(cygpath -m "$CHROME_BIN")")
fi

echo "启动 Playwright MCP HTTP 服务: http://127.0.0.1:${PORT}/mcp (HEADED=$HEADED, SLOW_MO=$SLOW_MO)"
exec node "$(cygpath -w "$CLI_JS")" "${ARGS[@]}" \
  --config "$(cygpath -w "$MCP_RUNTIME/workbench-config.json")" \
  --output-dir "$(cygpath -w "$MCP_RUNTIME/out")" \
  --port "$PORT" --host 127.0.0.1
