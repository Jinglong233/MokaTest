#!/usr/bin/env bash
# 一键验证“MCP 浏览器探索 -> 断言沉淀草稿 -> 干净回放”最小流程。
# 用法：
#   bash scripts/verify-mcp-explore.sh
#   HEADED=1 bash scripts/verify-mcp-explore.sh            # 弹出真实浏览器窗口，肉眼看 AI 操作
#   EXPLORE_URL="https://你的测试页" EXPLORE_GOAL="你的测试目标" bash scripts/verify-mcp-explore.sh
# 可选环境变量：
#   MOKA_JAVA_HOME   默认 D:\jdk-21.0.12.1
#   MCP_PORT         默认 18931（若端口已有 MCP 服务则直接复用）
#   STORAGE_STATE    可选，storageState.json 路径（用于需要登录态的自定义页面）

set -u
export PYTHONIOENCODING=utf-8

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$ROOT_DIR"

export JAVA_HOME="${MOKA_JAVA_HOME:-D:\jdk-21.0.12.1}"
export PATH="$(cygpath -u "$JAVA_HOME")/bin:$PATH"

PORT="${MCP_PORT:-18931}"
MCP_RUNTIME="${MCP_RUNTIME_DIR:-/tmp/mokatest-mcp-0.0.88}"
MCP_BASE_URL="http://127.0.0.1:${PORT}"
HEADED="${HEADED:-0}"

OWN_SERVER=0
SRV_PID=""

cleanup() {
  if [ "$OWN_SERVER" = "1" ]; then
    echo ""
    echo "== 清理本次脚本启动的 MCP 服务与浏览器（端口 $PORT） =="
    powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='node.exe'\" | Where-Object { \$_.CommandLine -and \$_.CommandLine.Contains('cli.js') -and \$_.CommandLine.Contains('--port $PORT') } | ForEach-Object { taskkill /PID \$_.ProcessId /T /F | Out-Null }" >/dev/null 2>&1 || true
    sleep 1
  fi
}
trap cleanup EXIT

mkdir -p "$MCP_RUNTIME/out"
CLI_JS="$MCP_RUNTIME/node_modules/@playwright/mcp/cli.js"

if [ ! -f "$CLI_JS" ]; then
  echo "== 首次运行，安装锁定版 @playwright/mcp@0.0.88 到临时目录 =="
  [ -f "$MCP_RUNTIME/package.json" ] || printf '{"name":"mokatest-mcp-runtime","private":true,"version":"1.0.0"}\n' > "$MCP_RUNTIME/package.json"
  (cd "$MCP_RUNTIME" && PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 npm install --save-exact --no-audit --no-fund @playwright/mcp@0.0.88)
fi

cat > "$MCP_RUNTIME/config.json" <<'EOF'
{
  "sharedBrowserContext": false,
  "webmcp": false,
  "codegen": "typescript",
  "snapshot": { "mode": "full", "boxes": false },
  "timeouts": { "action": 10000, "navigation": 30000, "settle": 500, "idle": 300000 },
  "redactUrlParams": ["access_token", "id_token", "token", "code"]
}
EOF

if (echo > /dev/tcp/127.0.0.1/"$PORT") 2>/dev/null; then
  echo "== 端口 $PORT 已有 MCP 服务，直接复用 =="
else
  CHROME_BIN="${CHROME_BIN:-$LOCALAPPDATA/ms-playwright/chromium-1169/chrome-win/chrome.exe}"
  if [ ! -f "$CHROME_BIN" ]; then
    CHROME_BIN=$(ls "$LOCALAPPDATA"/ms-playwright/chromium-*/chrome-win*/chrome.exe 2>/dev/null | head -1 || true)
  fi
  if [ -z "$CHROME_BIN" ] || [ ! -f "$CHROME_BIN" ]; then
    echo "找不到本机 Chromium 可执行文件，请设置 CHROME_BIN 环境变量指向 chrome.exe" >&2
    exit 1
  fi

  HEADED_ARGS=("--headless")
  if [ "$HEADED" = "1" ]; then
    HEADED_ARGS=()
  fi

  echo "== 启动本地共享 MCP 服务（--isolated，端口 $PORT，HEADED=$HEADED） =="
  node "$(cygpath -w "$CLI_JS")" \
    --isolated --no-sandbox --caps=testing "${HEADED_ARGS[@]}" \
    --executable-path "$(cygpath -m "$CHROME_BIN")" \
    --config "$(cygpath -w "$MCP_RUNTIME/config.json")" \
    --output-dir "$(cygpath -w "$MCP_RUNTIME/out")" \
    --port "$PORT" --host 127.0.0.1 > "$MCP_RUNTIME/server.log" 2>&1 &
  SRV_PID=$!
  OWN_SERVER=1

  READY=0
  for _ in $(seq 1 60); do
    if (echo > /dev/tcp/127.0.0.1/"$PORT") 2>/dev/null; then
      READY=1
      break
    fi
    sleep 0.5
  done
  if [ "$READY" != "1" ]; then
    echo "MCP 服务启动超时，日志如下：" >&2
    cat "$MCP_RUNTIME/server.log" >&2
    exit 1
  fi
fi

echo ""
echo "================ [1/2] 机制验证（无需模型 Key） ================"
mvn -o -B -ntp -pl platform-automation -am test \
  -Dtest=LocatorParserTest,BrowserMcpExploreServiceIT \
  -Dsurefire.failIfNoSpecifiedTests=false \
  -DfailIfNoTests=false \
  -Dmoka.mcp.it.enabled=true \
  -Dmoka.mcp.url="$MCP_BASE_URL"
MECH_EXIT=$?
if [ "$MECH_EXIT" -ne 0 ]; then
  echo "机制验证失败，退出码=$MECH_EXIT" >&2
  exit "$MECH_EXIT"
fi

echo ""
echo "================ [2/2] 真实模型自动探索（使用本地 mokatest 库默认模型） ================"
EXTRA_PROPS=()
if [ -n "${EXPLORE_URL:-}" ]; then
  EXTRA_PROPS+=("-Dmoka.explore.url=${EXPLORE_URL}")
fi
if [ -n "${EXPLORE_GOAL:-}" ]; then
  GOAL_FILE="$ROOT_DIR/platform-automation/target/verify-goal.txt"
  printf '%s' "$EXPLORE_GOAL" > "$GOAL_FILE"
  EXTRA_PROPS+=("-Dmoka.explore.goalFile=$(cygpath -m "$GOAL_FILE")")
fi
if [ -n "${STORAGE_STATE:-}" ]; then
  EXTRA_PROPS+=("-Dmoka.storageState=$(cygpath -m "$STORAGE_STATE")")
fi

mvn -o -B -ntp -pl platform-automation -am test \
  -Dtest='BrowserMcpExploreServiceIT#realDbConfiguredModelExploresAndReplays' \
  -Dsurefire.failIfNoSpecifiedTests=false \
  -DfailIfNoTests=false \
  -Dmoka.mcp.it.enabled=true \
  -Dmoka.llm.real.enabled=true \
  -Dmoka.mcp.url="$MCP_BASE_URL" \
  "${EXTRA_PROPS[@]}"
REAL_MVN_EXIT=$?

RESULT_JSON="$ROOT_DIR/platform-automation/target/real-explore-result.json"
SCRIPTED_JSON="$ROOT_DIR/platform-automation/target/scripted-explore-result.json"

echo ""
python - "$RESULT_JSON" "$SCRIPTED_JSON" "$REAL_MVN_EXIT" <<'PY'
import json, sys
from pathlib import Path

real_path, scripted_path, mvn_exit = sys.argv[1], sys.argv[2], int(sys.argv[3])
rp = Path(real_path)
if not rp.exists():
    print("未找到结果文件：", rp)
    sys.exit(1)

d = json.loads(rp.read_text(encoding="utf-8"))
print("==================== 验证结果摘要 ====================")
print(f"状态 status        : {d['status']}")
print(f"结论 message       : {d['message']}")
print(f"模型调用轮数       : {d['modelRounds']}")
print(f"总耗时（含回放）   : {d['durationMs'] / 1000:.2f} 秒")
print(f"Token（入/出）     : {d['inputTokens']} / {d['outputTokens']}")
print(f"沉淀草稿步骤数     : {len(d['steps'])}（其中断言 {d['verifiedAssertions']} 条已现场验证）")
print("-------------------- 草稿步骤明细 --------------------")
for i, s in enumerate(d["steps"], 1):
    sd = s.get("stepDetail", {})
    el = (sd.get("element") or {}).get("customLocator") or {}
    loc = f"{el.get('locatorType')}={el.get('locatorValue')}" if el else ""
    extra = sd.get("inputValue") or sd.get("assertText") or sd.get("exceptValue") or sd.get("optionValue") or sd.get("url") or ""
    print(f"{i:2d}. {s['stepType']:<10} {s['stepName']}  |  {loc}  {extra}")
rr = d.get("replayReport")
if rr:
    times = ", ".join(f"第{r['round']}轮:{'通过' if r['passed'] else '失败'}({r['durationMs']}ms,{r['completedSteps']}步)" for r in rr["rounds"])
    print(f"-------------------- 干净回放结果 --------------------\n通过={rr['passed']}  {times}")
print("=====================================================")
print(f"真实模型完整 JSON : {rp.resolve()}")
sp = Path(scripted_path)
if sp.exists():
    print(f"机制验证完整 JSON : {sp.resolve()}")

sys.exit(0 if (mvn_exit == 0 and d["status"] == "VERIFIED") else 2)
PY
exit $?
