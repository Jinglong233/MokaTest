#!/usr/bin/env bash
# 有头浏览器直观演示：AI 自动操作演示 HTML 页面 -> 生成断言草稿 -> 干净会话回放
# 用法（在 Git Bash 中）：
#   cd /d/OpenSourceProject/MokaTest/worktrees/backend/backEnd
#   bash scripts/demo-headed-explore.sh
# 可选环境变量：
#   SLOW_MO=250          每步慢动作毫秒数，默认 250，设为 0 可恢复全速
#   KEEP_OPEN_SECONDS=20 演示结束后本地 HTML 静态页服务保留秒数（方便手动打开看）
#   EXPLORE_GOAL="..."   自定义自然语言目标（不传则用默认完整流程）

set -u
export PYTHONIOENCODING=utf-8

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
PAGE_DIR="$BACKEND_DIR/demo-page"
cd "$BACKEND_DIR"

export JAVA_HOME="${MOKA_JAVA_HOME:-D:\jdk-21.0.12.1}"
export PATH="$(cygpath -u "$JAVA_HOME")/bin:$PATH"

MCP_RUNTIME="${MCP_RUNTIME_DIR:-/tmp/mokatest-mcp-0.0.88}"
SLOW_MO="${SLOW_MO:-250}"
KEEP_OPEN_SECONDS="${KEEP_OPEN_SECONDS:-20}"
OUT_JSON="$BACKEND_DIR/platform-automation/target/headed-demo-result.json"
GOAL_TXT="$BACKEND_DIR/platform-automation/target/headed-demo-goal.txt"

OWN_MCP=0

cleanup() {
  echo ""
  echo "== 清理演示用的 MCP 服务、浏览器和本地 HTML 服务 =="
  if [ "$OWN_MCP" = "1" ]; then
    powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='node.exe'\" | Where-Object { \$_.CommandLine -and \$_.CommandLine.Contains('cli.js') -and \$_.CommandLine.Contains('$MCP_PORT') } | ForEach-Object { taskkill /PID \$_.ProcessId /T /F | Out-Null }" >/dev/null 2>&1 || true
  fi
  powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { \$_.CommandLine -and \$_.CommandLine.Contains('http.server') -and \$_.CommandLine.Contains(' $WEB_PORT ') } | ForEach-Object { taskkill /PID \$_.ProcessId /T /F | Out-Null }" >/dev/null 2>&1 || true
  sleep 1
}
trap cleanup EXIT

mkdir -p "$MCP_RUNTIME/out" "$(dirname "$OUT_JSON")"

CLI_JS="$MCP_RUNTIME/node_modules/@playwright/mcp/cli.js"
if [ ! -f "$CLI_JS" ]; then
  echo "== 安装锁定版 @playwright/mcp@0.0.88 =="
  [ -f "$MCP_RUNTIME/package.json" ] || printf '{"name":"mokatest-mcp-runtime","private":true,"version":"1.0.0"}\n' > "$MCP_RUNTIME/package.json"
  (cd "$MCP_RUNTIME" && PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 npm install --save-exact --no-audit --no-fund @playwright/mcp@0.0.88)
fi

CHROME_BIN="${CHROME_BIN:-$LOCALAPPDATA/ms-playwright/chromium-1169/chrome-win/chrome.exe}"
if [ ! -f "$CHROME_BIN" ]; then
  CHROME_BIN=$(ls "$LOCALAPPDATA"/ms-playwright/chromium-*/chrome-win*/chrome.exe 2>/dev/null | head -1 || true)
fi
if [ -z "$CHROME_BIN" ] || [ ! -f "$CHROME_BIN" ]; then
  echo "找不到 Chromium 可执行文件，请设置 CHROME_BIN 指向 chrome.exe" >&2
  exit 1
fi

free_port() {
  python -c "import socket;s=socket.socket();s.bind(('127.0.0.1',0));print(s.getsockname()[1]);s.close()"
}

WEB_PORT=$(free_port)
MCP_PORT=$(free_port)

# 有头演示专用配置：开启 launchOptions.slowMo 让 AI 每一步操作看得更清楚
cat > "$MCP_RUNTIME/headed-config.json" <<EOF
{
  "browser": {
    "isolated": true,
    "launchOptions": { "slowMo": ${SLOW_MO}, "args": ["--remote-debugging-port=${MCP_CDP_PORT:-18932}", "--disable-dev-shm-usage"] }
  },
  "sharedBrowserContext": false,
  "webmcp": false,
  "codegen": "typescript",
  "snapshot": { "mode": "full", "boxes": false },
  "timeouts": { "action": 10000, "navigation": 30000, "settle": 400, "idle": 300000 },
  "redactUrlParams": ["access_token", "token", "code"]
}
EOF

PAGE_URL="http://127.0.0.1:${WEB_PORT}/index.html"
echo "== 启动本地演示 HTML 页面服务：$PAGE_URL =="
python -m http.server "$WEB_PORT" --bind 127.0.0.1 --directory "$(cygpath -m "$PAGE_DIR")" > "$MCP_RUNTIME/web-demo.log" 2>&1 &

echo "== 启动有头共享 MCP 服务（非无头，slowMo=${SLOW_MO}ms，端口 $MCP_PORT） =="
node "$(cygpath -w "$CLI_JS")" \
  --isolated --no-sandbox --caps=testing \
  --executable-path "$(cygpath -m "$CHROME_BIN")" \
  --config "$(cygpath -w "$MCP_RUNTIME/headed-config.json")" \
  --output-dir "$(cygpath -w "$MCP_RUNTIME/out")" \
  --port "$MCP_PORT" --host 127.0.0.1 > "$MCP_RUNTIME/headed-server.log" 2>&1 &
OWN_MCP=1

for _ in $(seq 1 60); do
  if (echo > /dev/tcp/127.0.0.1/"$MCP_PORT") 2>/dev/null; then break; fi
  sleep 0.5
done
if ! (echo > /dev/tcp/127.0.0.1/"$MCP_PORT") 2>/dev/null; then
  echo "有头 MCP 服务启动失败，日志：" >&2
  cat "$MCP_RUNTIME/headed-server.log" >&2
  exit 1
fi

DEMO_PASSWORD="DemoPass#2026"
if [ -n "${EXPLORE_GOAL:-}" ]; then
  GOAL_TEXT="$EXPLORE_GOAL"
else
  GOAL_TEXT="在当前打开的“星云 CRM 客户管理”页面完成一次新建客户并验证结果：\n1. 点击“新建客户”按钮打开弹窗；\n2. 在“客户姓名”输入框填写“演示客户01”；\n3. 在“登录密码”输入框填写密码 ${DEMO_PASSWORD}（密码字段，调用 fill_input 时必须传 password=true）；\n4. 在“客户等级”下拉框选择 VIP（optionValue 传 VIP）；\n5. 点击“保存客户”按钮提交；\n6. 等待保存完成，依次完成 3 项真实断言：用 verify_text 验证出现“客户创建成功”文字；用 verify_text 验证页面上可见刚创建的客户姓名“演示客户01”；用 verify_url 验证 URL 包含 created=；\n7. 所有断言都通过后调用 finish_exploration。"
fi
printf '%s' "$GOAL_TEXT" > "$GOAL_TXT"

echo ""
echo "=========================================================="
echo "浏览器窗口即将打开并自主操作，请留意桌面！"
echo "演示页面地址：$PAGE_URL"
echo "观察提示：橙色光圈 = AI 点击位置；右侧实时记录每次操作。"
echo "=========================================================="
echo ""

mvn -o -B -ntp -pl platform-automation -am test \
  -Dtest='BrowserMcpExploreServiceIT#realDbConfiguredModelExploresAndReplays' \
  -Dsurefire.failIfNoSpecifiedTests=false \
  -DfailIfNoTests=false \
  -Dmoka.mcp.it.enabled=true \
  -Dmoka.llm.real.enabled=true \
  -Dmoka.mcp.url="http://127.0.0.1:${MCP_PORT}" \
  -Dmoka.explore.url="$PAGE_URL" \
  -Dmoka.explore.goalFile="$(cygpath -m "$GOAL_TXT")" \
  -Dmoka.explore.out="$(cygpath -m "$OUT_JSON")"
MVN_EXIT=$?

python - "$OUT_JSON" "$DEMO_PASSWORD" <<'PY'
import json, sys
from pathlib import Path

path = Path(sys.argv[1])
password = sys.argv[2]
if not path.exists():
    print("未生成结果文件：", path)
    sys.exit(1)
raw = path.read_text(encoding="utf-8")
d = json.loads(raw)

print("\n==================== 有头演示结果摘要 ====================")
print(f"状态 status      : {d['status']}")
print(f"模型调用轮数     : {d['modelRounds']}")
print(f"总耗时（含回放） : {d['durationMs']/1000:.2f} 秒")
print(f"Token（入/出）   : {d['inputTokens']} / {d['outputTokens']}")
leak_free = password not in raw
print(f"密码脱敏检查     : {'通过（结果文件无明文密码）' if leak_free else '未通过（发现明文密码！）'}")
print("---------------------- 草稿步骤 ----------------------")
for i, s in enumerate(d["steps"], 1):
    sd = s.get("stepDetail", {})
    el = (sd.get("element") or {}).get("customLocator") or {}
    loc = f"{el.get('locatorType')}={el.get('locatorValue')}" if el else ""
    extra = sd.get("inputValue") or sd.get("assertText") or sd.get("exceptValue") or sd.get("optionValue") or sd.get("url") or ""
    print(f"{i:2d}. {s['stepType']:<9} {s['stepName']} | {loc} {extra}")
rr = d.get("replayReport")
if rr:
    times = ", ".join(f"第{r['round']}轮:{'通过' if r['passed'] else '失败'}({r['durationMs']}ms)" for r in rr["rounds"])
    print(f"干净回放         : 通过={rr['passed']}  {times}")
print(f"结果文件         : {path.resolve()}")
print("======================================================")
sys.exit(0 if leak_free else 3)
PY
PY_EXIT=$?

if [ "$KEEP_OPEN_SECONDS" -gt 0 ]; then
  echo ""
  echo "演示 HTML 页面还在线：$PAGE_URL"
  echo "保留 ${KEEP_OPEN_SECONDS} 秒后自动关闭本地服务（也可直接 Ctrl+C 立即结束）……"
  sleep "$KEEP_OPEN_SECONDS"
fi

if [ "$MVN_EXIT" -ne 0 ]; then exit "$MVN_EXIT"; fi
if [ "$PY_EXIT" -ne 0 ]; then exit "$PY_EXIT"; fi
python - "$OUT_JSON" <<'PY'
import json, sys
from pathlib import Path
d = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
sys.exit(0 if d["status"] == "VERIFIED" else 2)
PY
