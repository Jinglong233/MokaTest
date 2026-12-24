# AI SSE 前后端交互规范（Vercel UI Message Stream v1）

日期：2026-12-13
状态：待评审
依据：[Vercel AI SDK — Stream Protocols](https://ai-sdk.dev/docs/ai-sdk-ui/stream-protocol)
适用范围：所有 AI 流式端点（对话、功能用例生成、接口用例生成、场景派生、需求评审）
关联文档：[AI 后端能力恢复方案](./2026-12-13-ai-backend-restore-plan.md)

## 1. 总则

1. 所有 AI 流式接口统一使用 **Vercel AI SDK UI Message Stream v1**（Data Stream Protocol，基于 SSE）。不再新增自定义 `event:<name>` 协议。
2. 响应必须带协议头：`x-vercel-ai-ui-message-stream: v1`。
3. 每一帧格式为 `data: <JSON>\n\n`；业务事件通过 `data-*` 自定义部分表达，**不使用 SSE 命名事件**（`event:` 行）。
4. 流必须以 `data: [DONE]\n\n` 结束。
5. 心跳使用 SSE 注释行 `: ping\n\n`。
6. 不采用 Text Stream Protocol；所有流都走 Data Stream。

## 2. 传输层

### 2.1 请求

- 方法：**统一 POST**（含 resume/attach 类接口；不再使用 GET SSE）。
- 请求头：
  - `Content-Type: application/json`
  - `Accept: text/event-stream`
  - `Authorization`、`X-Team-Id`、`X-Project-Id`（平台既有约定）
- 请求体：JSON。对话端点采用 UIMessage 形态（见 §3.1）；其他端点沿用域字段（见 §3.2）。

### 2.2 响应头

```
Content-Type: text/event-stream;charset=UTF-8
Cache-Control: no-cache, no-transform
Connection: keep-alive
X-Accel-Buffering: no
x-vercel-ai-ui-message-stream: v1
```

### 2.3 帧与编码

- JSON 使用 UTF-8 + Jackson 序列化；换行在 JSON 字符串内被转义，天然规避旧协议的“裸行回填”问题。
- 帧分隔：空行（`\n\n`）。
- 终态标记：`data: [DONE]`。
- 心跳：`: ping`，默认 15s 一次（评审等长任务必须启用）。

### 2.4 超时

| 场景 | 超时 | 超时行为 |
|---|---|---|
| 对话 | 300s | `error("生成超时")` → `finish{error}` → `[DONE]` |
| 用例生成（四阶段） | 900s | 同上 |
| 评审 | 300s | 同上 |
| 派生 / 接口用例 | 300s | 同上 |

## 3. 请求体

### 3.1 对话 `/qa/ai/agent/chat`

兼容 Vercel `DefaultChatTransport` 的标准形态：

```json
{
  "id": "chat_01J...",
  "messages": [
    {
      "id": "msg_01J...",
      "role": "user",
      "parts": [{ "type": "text", "text": "帮我分析一下这个需求" }]
    }
  ],
  "trigger": "submit-message",
  "messageId": "msg_01K...",
  "sessionId": 123,
  "skillScene": null,
  "retry": false
}
```

规则：

- 后端取 `messages` 最后一条 `role=user` 的 `text` 部分作为输入；未提供 `messages` 时回退到 `{sessionId, message}` 旧形态。
- `sessionId`、`skillScene`、`retry` 为平台域扩展字段，随 transport 的 `body` 一并发送。
- `messageId` 为客户端为即将生成的 assistant 消息预分配的 ID（可缺省，缺省时后端生成 `msg_<ulid>`）。

### 3.2 其他流式端点

保留域字段，响应仍为 v1 流：

```json
{ "requirementId": 1001, "instruction": "补充边界场景", "count": 8 }
```

## 4. 响应部分（Part）规范

### 4.1 Vercel 标准部分

| type | 字段 | 用途 |
|---|---|---|
| `start` | `messageId?`, `messageMetadata?` | 消息开始；恢复时复用原 `messageId` |
| `start-step` | — | 一次模型调用/一轮生成开始 |
| `text-start` | `id` | 文本块开始 |
| `text-delta` | `id`, `delta` | 文本增量 |
| `text-end` | `id` | 文本块结束 |
| `reasoning-start` | `id` | 思考块开始 |
| `reasoning-delta` | `id`, `delta` | 思考增量 |
| `reasoning-end` | `id` | 思考结束 |
| `source-document` | `sourceId`, `mediaType`, `title` | RAG 引用来源 |
| `error` | `errorText` | 错误信息（面向用户） |
| `tool-input-start` | `toolCallId`, `toolName`, `inputEncoding?` | 工具调用开始 |
| `tool-input-delta` | `toolCallId`, `inputTextDelta` | 工具入参增量（可选） |
| `tool-input-available` | `toolCallId`, `toolName`, `input` | 工具入参就绪 |
| `tool-output-available` | `toolCallId`, `output` | 工具结果 |
| `message-metadata` | `messageMetadata` | 消息级元数据（可多次合并） |
| `finish-step` | — | 本轮结束 |
| `finish` | `finishReason`, `messageMetadata?` | 消息结束；`finishReason ∈ stop/length/content-filter/tool-calls/interrupted/error/other` |
| `abort` | `reason` | 用户停止 |
| `[DONE]` | — | 流终止哨兵 |

### 4.2 平台业务部分（`data-*`）

命名统一 kebab-case，载荷统一放在 `data` 字段：

| type | data 载荷 | 替代旧事件 |
|---|---|---|
| `data-status` | `{text}` | `status` |
| `data-progress` | `{stage, ...}` | `progress` |
| `data-snapshot` | `{...}` | `restore`（评审进度快照） |
| `data-record` | `{recordNo}` | `record` |
| `data-stage` | `{stage}` | `stage` |
| `data-case` | `{...CaseDraft}` | `case` |
| `data-result` | `{...}`（终态业务载荷） | `result` |
| `data-dimensions` | `[...]` | `dimensions` |
| `data-round-start` | `{round, targetDims}` | `round_start` |
| `data-round-done` | `{round, newCases, drafts}` | `round_done` |
| `data-point-start` | `{tpId, title}` | `point_start` |
| `data-point-done` | `{tpId, caseCount}` | `point_done` |
| `data-audit` | `{...}` | `audit` |
| `data-review` | `{...}` | `review` |
| `data-expert-start` | `{expert}` | `expert_start` |
| `data-expert-retry` | `{expert, attempt}` | `expert_retry` |
| `data-expert-done` | `{expert, result}` | `expert_done` |
| `data-aggregating` | `{}` | `aggregating` |
| `data-reused` | `{...}` | `reused` |
| `data-warning` | `{message}` | `warning` |
| `data-skill-invalid` | `{skill, msg}` | `skill_invalid` |
| `data-expired` | `{}` | `expired` |

说明：

- `thinking` 统一用 `reasoning-*` 标准部分，不再自定义。
- RAG 引用统一用 `source-document` 标准部分；前端适配层再聚合成标题列表。
- `citations` 不再作为独立事件。

## 5. 时序规则

1. 单条消息固定骨架：

```
start → start-step → parts* → finish-step → finish → [DONE]
```

2. 文本块：`text-start → text-delta* → text-end`，可多块。
3. 思考块：`reasoning-start → reasoning-delta* → reasoning-end`。
4. 工具调用：`tool-input-start → tool-input-delta* → tool-input-available → tool-output-available`。
5. 多轮生成（自动补轮、工具回环）：每轮一组 `start-step / finish-step`。
6. `start.messageId` 在首次与恢复时必须一致，客户端据此替换部分消息。
7. 终止一致性：
   - 正常：`finish{stop|length|tool-calls|other}` + `[DONE]`
   - 用户停止：`abort{reason:"user cancelled"}` + `[DONE]`
   - 错误：`error{errorText}` + `finish{error}` + `[DONE]`
   - 记录过期：`data-expired` + `finish{other}` + `[DONE]`
   - 缓存复用：`data-reused` + `finish{stop}` + `[DONE]`
8. `[DONE]` 必须且只能发送一次；任何分支（含异常、超时、客户端断开）都要保证其之前有终态 part。

## 6. 端点映射

| 端点 | v1 部分序列 |
|---|---|
| `POST /qa/ai/agent/chat` | `delta→text-*`；`tool→tool-input-*`；`tool_result→tool-output-available`；`citations→source-document*`；`skill_invalid→data-skill-invalid`；`done→finish`；`stopped→abort`；`error→error` |
| `POST /qa/ai/agent/chat/resume` | `start`(原 messageId) → `text-start` → `text-delta`(全量) → `text-end` → `finish` → `[DONE]` |
| `POST /qa/ai/case/points/stream` | `delta→text-*`；`record→data-record`；`done→finish` |
| `POST /qa/ai/case/cases/stream` | `thinking→reasoning-*`；`case→data-case`；`stage→data-stage`；`dimensions→data-dimensions`；`round_*→data-round-*`；`point_*→data-point-*`；`audit→data-audit`；`review→data-review`；`tool→tool-*`；`result→data-result`；`record→data-record` |
| `POST /qa/ai/case/generate` `/append` `/regenerate` | `delta→text-*`；`result→data-result` |
| `POST /qa/ai/case/stream`（原 GET） | `start` → 全量恢复（文本/`data-*`）→ 接续增量 → 终态 |
| `POST /ai/apiCase/*` 流式端点 | 同功能用例：`delta→text-*`；`result→data-result`；`expired→data-expired` |
| `POST /automation/ai/scene/derive` | `delta→text-*`；`warning→data-warning`；`result→data-result` |
| `POST /qa/ai/review/agent/chat` | `status→data-status`；`progress→data-progress`；`done→finish`；`error→error` |
| `POST /qa/ai/review/agent/{id}/resume-progress` | `restore→data-snapshot` → `progress→data-progress*` → `finish` |
| `POST /qa/ai/review/stream` | `expert_*→data-expert-*`；`aggregating→data-aggregating`；`reused→data-reused`；`done→finish`；`ping→: ping` |
| `POST /qa/ai/review/attach`（原 GET） | `restore→data-snapshot` → 接续专家事件 → 终态 |

## 7. 后端实现（Spring MVC + Spring AI）

### 7.1 统一写入器

在 `platform-ai` 提供 `AiUiMessageStreamWriter`，所有模块只能通过它写流：

```java
writer.start(messageId, metadata);      // start
writer.startStep();                     // start-step
writer.textDelta("你好");                // 自动 text-start/end 生命周期
writer.reasoningDelta("先分析...");      // reasoning-*
writer.data("stage", Map.of("stage", "CASE_GEN"));
writer.sourceDocument(docId, "file", title);
writer.toolStart(toolCallId, toolName);
writer.toolAvailable(toolCallId, toolName, args);
writer.toolOutput(toolCallId, result);
writer.finishStep();
writer.finish("stop", metadata);
writer.abort("user cancelled");
writer.error("生成超时");
writer.done();                          // data: [DONE]
writer.ping();                          // : ping
```

约束：

- 禁止使用 `SseEmitter.event().name(...)`，只发 `data:` 帧。
- 所有发送经 `synchronized`（SseEmitter 非线程安全）。
- `done()` 幂等，由 `finally` 兜底。
- 序列化失败时降级为 `error` part，不得裸写异常文本。

### 7.2 Controller 模式

```java
SseEmitter emitter = new SseEmitter(300_000L);
response.setHeader("x-vercel-ai-ui-message-stream", "v1");
response.setContentType("text/event-stream;charset=UTF-8");
emitter.onTimeout(() -> { writer.error("生成超时"); writer.finish("error", null); writer.done(); });
emitter.onError(e -> writer.done());
executor.execute(() -> runGeneration(emitter, writer));
return emitter;
```

- 异步线程恢复 `ProjectContextHolder` 与场景标记。
- Spring AI 流式：`chatClient.prompt()...stream().content()` 返回 `Flux<String>`；订阅后逐块 `writer.textDelta`，保存 `Disposable` 供停止接口取消。
- 停止接口（`/chat/stop`、`/stop`）只发取消信号；生成线程捕获取消后 `writer.abort` + `done`。
- 心跳用独立调度器，按 buffer 生命周期注册/注销。

### 7.3 错误口径

- 流开始前失败（参数/权限）：返回普通 HTTP 错误 + SaResult，不建立 SSE。
- 流开始后失败：一律 `error` part，禁止抛异常或断流。
- 禁止把内部异常堆栈写入 `errorText`，只给可读文案；详情落日志与 `ai_usage_log`。

## 8. 前端实现（Vue 3 + fetch）

### 8.1 单一解析器

重写 `frontEnd/src/api/MyApi/aiStream.ts`：

```ts
aiStreamV1(url, body, {
  signal,
  onStart?: (messageId) => void,
  onPart: (part) => void,
  onFinish?: (part) => void,
  onError?: (message: string) => void,
})
```

解析规则：

- 按空行切帧；忽略 `:` 注释行；拼接多行 `data:`。
- 载荷为 `[DONE]` → 视为唯一终态，触发完成。
- 非 `[DONE]` 一律 `JSON.parse` 后按 `type` 分发；解析失败按协议错误处理。
- 流结束但未收到 `[DONE]` → `onError("连接已结束但未收到 [DONE]")`。

### 8.2 域适配层

`aiAgent.ts`、`aiCase.ts`、`aiApiCase.ts`、`aiSceneDerive.ts`、`ai.ts` 保留现有回调签名，内部把 v1 part 映射回原回调：

- `text-delta*` → `onDelta`
- `reasoning-*` → `onThinking`
- `data-case` → `onCase`
- `data-stage` → `onStage`
- `data-result` → `onResult`
- `source-document*` → `onCitations`
- `tool-*` → `onTool/onToolResult`
- `finish` → `onDone`
- `abort` → `onStopped`
- `error` → `onError`

页面组件不感知协议。

### 8.3 消息状态

- assistant 消息按 `messageId` 聚合 `parts`；文本块按 `id` 拼接。
- 收到同一 `messageId` 的新 `start`（恢复场景）时清空并重建该消息的 parts。
- 停止：前端 `AbortController.abort()` + 调后端 stop 接口（双保险）。

### 8.4 可选：接入官方 SDK

协议兼容后，后续可引入 `@ai-sdk/vue` 的 `useChat`，直接消费 parts，无需改后端；是否采用另行评估。

## 9. 兼容与迁移

- 当前后端没有任何 AI 流式端点（均 404），**无旧协议存量**，直接按 v1 上线，不做双协议兼容。
- 前端旧 `event:` 解析逻辑（`aiStream.ts` 现实现）一次性删除；`citations`、`thinking` 等自定义事件名不再出现。
- 恢复类接口的 HTTP 方法统一改为 POST（`case/stream`、`apiCase/stream`、`review/attach`），路径保持不变。
- `/ai/config` 为非流式接口，不受本规范影响。

## 10. 验收清单

- [ ] 响应头含 `x-vercel-ai-ui-message-stream: v1`，无 `event:` 行。
- [ ] 每帧可被 `JSON.parse`；`[DONE]` 恰好一次。
- [ ] 对话：文本流、思考流、工具调用与结果、来源引用、停止、恢复。
- [ ] 用例：stage/dimensions/round/point/audit/case/result 按序出现。
- [ ] 错误：模型超时、鉴权失败、断网、流中断均有明确终态。
- [ ] 前端解析单测：半帧、多行 data、注释行、`[DONE]`、非法 JSON。
- [ ] 契约测试：每个流式端点断言 part 序列与终态。

## 11. 与恢复方案的关系

- 本规范替代《AI 后端能力恢复方案》§6 中“SSE 契约”的旧事件描述；Phase 1 起所有流式端点按本规范实现。
- 业务事件名（`data-*`）如需新增，必须先更新本规范再写代码。
