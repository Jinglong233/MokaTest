# AI 对话前端对接文档

- 状态：implemented

> 实施状态（2026-12-17）：9 个接口已实施，服务后端 context-path 为 `/api`，本文路径均已带 `/api` 前缀。本文覆盖 AI 对话模块；会话与消息持久化使用 Spring AI 官方 Session 表，会话 ID 为字符串 UUID；流式接口统一返回 `Flux<ServerSentEvent>`，协议遵循 Vercel UI Message Stream v1。对话工具共 11 个（6 个查询工具：需求、用例、BUG、需求追踪、API 接口、知识库检索 `search_knowledge`；5 个工作台生成/写入入口工具：`start_case_generation`、`ask_case_gen_type`、`start_requirement_review`、`start_api_case_generation`、`create_test_case`），对话流支持工具调用帧与知识库引用 `source-document` 帧；新增卡片消息保存接口 `POST /api/qa/ai/agent/session/{id}/card`，相关工作台生成/写入闭环改动尚未提交。

> 范围说明：AI 对话面向拥有 `qa:ai:use` 权限的项目内用户，提供会话管理、流式对话、工具调用与卡片消息持久化能力；工具由服务端在对话过程中自动执行，前端只消费流式帧并可通过卡片保存接口持久化工作台卡片。当前工具包含查询类工具与工作台生成/写入入口工具（生成入口摘要或可编辑用例草稿，不直接写入业务数据），不含新增/修改/删除业务数据的工具；`search_knowledge` 命中知识库时下发 `source-document` 引用帧（仍不下发 `data-*` 业务帧），引用帧细节详见《[知识库-前端对接文档](./知识库-前端对接文档.md)》。本文不包含 AI 配置、用例生成、需求评审等其他 AI 能力接口，也不包含外部 MCP 协议对接。联调中若发现字段与本文冲突，以当前后端实现为准。

## 接口清单

| 编号 | 接口 | 方法与路径 | 权限 |
|---:|---|---|---|
| 1 | 创建会话 | `POST /api/qa/ai/agent/session` | `qa:ai:use` |
| 2 | 会话列表 | `GET /api/qa/ai/agent/sessions` | `qa:ai:use` |
| 3 | 删除会话 | `DELETE /api/qa/ai/agent/session/{id}` | `qa:ai:use` |
| 4 | 查询会话历史消息 | `GET /api/qa/ai/agent/session/{id}/messages` | `qa:ai:use` |
| 5 | 流式对话 | `POST /api/qa/ai/agent/chat`（SSE） | `qa:ai:use` |
| 6 | 停止生成 | `POST /api/qa/ai/agent/chat/stop` | `qa:ai:use` |
| 7 | 查询生成状态 | `GET /api/qa/ai/agent/session/{id}/stream-status` | `qa:ai:use` |
| 8 | 恢复进行中的生成 | `POST /api/qa/ai/agent/chat/resume`（SSE） | `qa:ai:use` |
| 9 | 保存会话卡片消息 | `POST /api/qa/ai/agent/session/{id}/card` | `qa:ai:use` |

## 共同约定

**响应外壳与错误码**：除 SSE 流式接口成功响应为 `text/event-stream` 外，所有接口响应媒体类型为 `application/json`，统一外壳 `{ code, msg, data }`。以响应体 `code` 判断结果，HTTP 状态不承载业务语义（业务失败 HTTP 状态仍为 200，以 body 的 `code`/`msg` 判断）。

| code | 含义 | 说明 |
|---:|---|---|
| `200` | 成功 | `msg` 为 `ok` |
| `403` | 无权限 | `msg` 固定为 `无权执行该操作`，不透出内部权限编码 |
| `11011` | 未登录 / 登录失效 | 按 Sa-Token 未登录异常码返回，前端按登录失效处理 |
| `500` | 业务失败 | 参数校验或业务校验失败，`msg` 为可直接展示的中文文案 |

所有接口均需登录并校验权限：未登录返回 `11011`，无权限返回 `403`；各接口「错误场景」表不再重复列出这两类通用错误。失败时 `data` 为 `null`（流式接口的流前校验失败见 5 号）。

**请求头**：

| Header | 必填 | 含义、默认值与约束 |
|---|---|---|
| `Authorization` | 是 | 登录接口返回的 token 原值，不加 `Bearer ` 前缀 |
| `X-Team-Id` | 建议必带 | 当前团队 ID，供权限上下文解析 |
| `X-Project-Id` | 是 | 当前项目 ID；本模块所有接口缺失该头返回 `500`「缺少项目上下文」 |

**ID 类型**：会话 `sessionId`、消息 `id`、卡片 ID、流式 `messageId`、`textId` 均为字符串，禁止转成数值；卡片新建时 ID 形如 `card_<32 位十六进制>`，更新卡片时沿用原卡片 ID；时间格式统一为 `yyyy-MM-dd HH:mm:ss`。

**权限口径**：全部端点要求 `qa:ai:use`（项目成员模板默认已授予，存量项目成员由 SQL 补齐）。按当前项目隔离会话，`X-Project-Id` 缺失直接拒绝。

**对话 `finishReason` 枚举**（SSE `finish` 帧）：

| 取值 | 含义 |
|---|---|
| `stop` | 正常生成结束 |
| `length` | 达到模型输出长度上限 |
| `content-filter` | 被模型内容安全过滤结束 |
| `tool-calls` | 模型请求工具调用结束；服务端会自动执行工具并继续下一轮模型调用，正常最终回复的 `finishReason` 多为 `stop` |
| `other` | 其他未知原因 |
| `error` | 生成中途失败或超时，配合 `error` 帧使用 |

**AI 对话流式协议（Vercel UI Message Stream v1）**：5 号 `/chat` 与 8 号 `/chat/resume` 成功时返回 `text/event-stream`，响应头含 `x-vercel-ai-ui-message-stream: v1`、`Cache-Control: no-cache, no-transform`、`X-Accel-Buffering: no`。所有帧均为 `data: <JSON>\n\n`（只发 data 帧，不发命名 `event:` 帧），终态哨兵为 `data: [DONE]\n\n`（只出现一次），约每 15 秒发送一次心跳注释行 `:ping`（以 `:` 开头，前端解析时忽略即可）。流开始前的校验失败不走 SSE，按普通统一 JSON 返回，前端必须按响应 `Content-Type` 区分。当前不下发 `data-*` 业务帧；前端需处理 `start`、`start-step`、`text-start`、`text-delta`、`text-end`、`finish-step`、`finish`、`error`、`abort`、`tool-input-start`、`tool-input-available`、`tool-output-available`、`source-document`（知识库引用）与 `[DONE]`。

**对话工具清单**：对话过程中模型可调用以下 11 个工具（6 个只读查询工具与 5 个工作台生成/写入入口工具），全部限定在当前项目（`X-Project-Id`）内并按当前登录用户校验项目权限，模型不能跨项目访问。工具帧的详细字段见 5 号「流式对话」的响应说明。

| 工具名 | 用途 | 参数 | 所需项目权限 | 工具结果内容 |
|---|---|---|---|---|
| `search_requirements` | 按关键词搜索当前项目需求，未传关键词返回最近 20 条 | `keyword`（可选，标题或需求编号模糊匹配） | `qa:requirement:view` | 数组对象：`id`、`reqCode`、`title`、`status`、`priority` |
| `search_cases` | 按关键词搜索当前项目测试用例，最多 20 条 | `keyword`（可选，用例名称模糊匹配） | `qa:testcase:view` | 数组对象：`id`、`caseCode`、`caseName`、`caseType`、`priority` |
| `search_bugs` | 按关键词搜索当前项目 BUG，最多 20 条 | `keyword`（可选，标题模糊匹配） | `qa:bug:view` | 数组对象：`id`、`bugCode`、`title`、`severity`、`status` |
| `get_requirement_trace` | 查询需求详情及关联用例数、BUG 数 | `requirementId`（必填，需求 ID） | `qa:requirement:view` | 对象：`reqCode`、`title`、`status`、`priority`、`caseCount`、`bugCount` |
| `search_apis` | 按接口名或路径搜索当前项目 API 候选，最多 10 条 | `keyword`（必填） | `auto:api:view` | 数组对象：`id`、`name`、`method`、`path`；该工具结果会额外透传到工具输出帧 `result` 字段 |
| `search_knowledge` | 检索当前项目知识库，优先返回向量相似度不低于 `0.2` 的前 5 条文档片段，向量不可用时降级为关键词匹配；命中时额外下发 `source-document` 引用帧 | `query`（必填，检索问题或关键词） | `knowledge:view` | 数组对象：`chunkId`、`docId`、`title`、`docType`、`chunkIndex`、`chunkText`、`similarity`（关键词降级时为命中关键词占比）；无命中返回空数组 |
| `start_case_generation` | 为用户指定需求返回 AI 生成用例入口卡片摘要，不生成用例正文；需求标题与正文作为检索问题，命中知识库时在结果中附带 `knowledge` 并下发 `source-document` 引用帧 | `requirementId`（必填，需求 ID） | `qa:requirement:view`（预检索另需 `knowledge:view`，缺少时跳过预检索不报错） | 对象：`mode`（固定 `casegen`）、`requirementId`、`reqCode`、`title`、`caseCount`；命中知识库时附带 `knowledge`（字段同 `search_knowledge` 命中片段数组）；该工具结果会额外透传到工具输出帧 `result` 字段，前端据此渲染跳转该需求生成用例页面的入口卡片 |
| `ask_case_gen_type` | 用户想生成测试用例但未说明功能用例还是接口用例时，返回用例类型选择标记 | 无 | `qa:ai:use` | 对象：`type`（固定 `case_gen_type_select`）；该工具结果会额外透传到工具输出帧 `result` 字段，前端据此渲染用例类型选择卡片 |
| `start_requirement_review` | 为指定需求返回 AI 评审入口卡片摘要，不执行评审；需求标题与正文作为检索问题，命中知识库时在结果中附带 `knowledge` 并下发 `source-document` 引用帧 | `requirementId`（必填，需求 ID） | `qa:requirement:view`（预检索另需 `knowledge:view`，缺少时跳过预检索不报错） | 对象：`mode`（固定 `review`）、`requirementId`、`reqCode`、`title`、`lastScore`、`lastTime`、`lastStatus`（当前固定为 `null`）；命中知识库时附带 `knowledge`（字段同 `search_knowledge` 命中片段数组）；该工具结果会额外透传到工具输出帧 `result` 字段，前端据此渲染需求评审入口卡片 |
| `start_api_case_generation` | 为指定接口返回接口摘要，打开该接口的用例生成入口，一次只能为一个接口生成；接口名称、请求方法与路径作为检索问题，命中知识库时在结果中附带 `knowledge` 并下发 `source-document` 引用帧 | `apiId`（必填，接口 ID） | `auto:api:view`（预检索另需 `knowledge:view`，缺少时跳过预检索不报错） | 对象：`apiId`、`name`、`method`、`path`；命中知识库时附带 `knowledge`（字段同 `search_knowledge` 命中片段数组）；该工具结果会额外透传到工具输出帧 `result` 字段，前端据此渲染接口用例生成入口并打开生成弹窗 |
| `create_test_case` | 生成一条步骤型测试用例草稿摘要供前端展示确认卡片，不保存入库；仅用于功能/手工类用例 | `caseName`（必填，用例名称）；`caseType`（可选，`FUNCTION`/`API`/`PERFORMANCE`/`COMPATIBILITY`/`SMOKE`，默认 `FUNCTION`）；`priority`（可选，`P0`/`P1`/`P2`，默认 `P2`）；`requirementId`（可选，关联需求 ID）；`preCondition`（可选，前置条件）；`testSteps`（可选，测试步骤数组，元素 `{ step, expected }`） | `qa:testcase:view` | 对象：`caseName`、`caseType`、`priority`、`requirementId`（仅传入时返回）、`preCondition`（仅传入时返回）、`testSteps`、`notice`；该工具结果会额外透传到工具输出帧 `result` 字段，前端据此渲染用例草稿确认卡片 |

工具执行错误（无权限、参数缺失、需求不存在、工具异常）不会中断对话流：错误文本作为工具结果回传给模型，模型可据实回答；对应 `tool-output-available` 帧的 `output.error` 为 `true`。

**会话与重试约定**：会话按 `sessionId` 字符串 UUID 标识，归属创建时的 `X-Project-Id` 项目；列表只返回当前项目未删除会话。同一会话同一时间至多一个进行中的生成任务；多轮上下文取投影后最近 20 条消息（含系统提示词）。「重试」通过追加一条 `retry=true` 的用户事件实现，历史消息投影会隐藏该事件前一条助手回复；重试不新增新的用户输入。客户端断开连接不会终止生成，服务继续累积文本供恢复；进行中任务保存在单实例内存中，后端重启后不可恢复。

## 1. 创建会话

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/agent/session` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json（请求体可省略） |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

在当前项目下创建一条 AI 对话会话，返回会话对象（含字符串 UUID 会话 ID）。前端新建对话时先调本接口，后续消息、历史、停止、恢复都以返回的 `id` 作为 `sessionId`。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `title` | string | 否 | 会话标题；空白串按未传处理。不传时首轮对话自动取用户输入前 30 个字符（空白折叠为单空格）作为标题 |

请求体可省略；传入 `{}` 等价于不传标题。

### 请求示例

```http
POST /api/qa/ai/agent/session HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

{
  "title": "登录功能用例讨论"
}
```

### 响应说明

`data` 为会话对象：

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `id` | string | 会话 ID（UUID 字符串），后续所有会话接口的 `sessionId` |
| `projectId` | number | 所属项目 ID |
| `userId` | number | 创建用户 ID |
| `title` | string/null | 会话标题；创建时未传为 `null`，首轮对话成功后自动生成 |
| `skillScene` | string/null | 预留字段，当前固定返回 `null` |
| `toolsEnabled` | number/null | 预留字段，当前固定返回 `null` |
| `createTime` | string | 创建时间 `yyyy-MM-dd HH:mm:ss` |
| `updateTime` | string | 最近更新时间 `yyyy-MM-dd HH:mm:ss` |
| `isDeleted` | number | 逻辑删除标记，正常返回 `0` |
| `deletedAt` | string/null | 删除时间，正常返回 `null` |

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "id": "a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e",
    "projectId": 1,
    "userId": 7,
    "title": "登录功能用例讨论",
    "skillScene": null,
    "toolsEnabled": null,
    "createTime": "2026-12-14 10:00:00",
    "updateTime": "2026-12-14 10:00:00",
    "isDeleted": 0,
    "deletedAt": null
  }
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少 `X-Project-Id` 项目上下文（`缺少项目上下文`） |

### 业务限制

创建会话不校验 AI 模型配置，模型未配置的报错发生在 5 号对话接口。会话按项目隔离；删除为逻辑删除，新建时 `title` 为空不会立即生成占位标题，首轮非重试对话开始时会写入自动标题。

## 2. 会话列表

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | GET |
| 请求路径 | `/api/qa/ai/agent/sessions` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无请求体；无 Query 参数 |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

查询当前项目下未删除的会话列表，按最近更新时间倒序排列，用于工作台左侧会话列表展示与切换。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `X-Project-Id` | number（Header） | 是 | 当前项目 ID，决定返回哪个项目的会话 |

### 请求示例

```http
GET /api/qa/ai/agent/sessions HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

`data` 为会话对象数组，元素结构同 1 号会话对象（`id`、`projectId`、`userId`、`title`、`skillScene`、`toolsEnabled`、`createTime`、`updateTime`、`isDeleted`、`deletedAt`）。排序规则：`updateTime` 倒序 → `id` 倒序；已删除会话不返回；无会话返回 `[]`。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": "a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e",
      "projectId": 1,
      "userId": 7,
      "title": "登录功能用例讨论",
      "skillScene": null,
      "toolsEnabled": null,
      "createTime": "2026-12-14 10:00:00",
      "updateTime": "2026-12-14 10:01:20",
      "isDeleted": 0,
      "deletedAt": null
    }
  ]
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少 `X-Project-Id` 项目上下文（`缺少项目上下文`） |

### 业务限制

列表按项目隔离、不按用户过滤，同项目成员可看到项目内所有未删除会话；无分页参数，一次性返回全部未删除会话。发送消息、助手消息落库、删除会话都会刷新 `updateTime`，并体现到列表排序中。

## 3. 删除会话

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | DELETE |
| 请求路径 | `/api/qa/ai/agent/session/{id}` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无请求体 |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

逻辑删除指定会话。删除后会话从列表消失，且按 id 访问会话/消息/停止/恢复均视为不存在。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `id` | string（Path） | 是 | 会话 ID（会话对象的 `id`） |

### 请求示例

```http
DELETE /api/qa/ai/agent/session/a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

`data` 为 `null`，成功时 `msg` 为 `ok`。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": null
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | 会话不存在、已删除或不属于当前项目（`会话不存在`） |

### 业务限制

逻辑删除，数据库保留事件记录但列表与按 id 访问均不可见。若该会话正在生成，删除会先协作式停止生成（已有部分内容落库、用量按 abort 记录并结束当前 SSE 流）再标记删除；重复删除返回 `会话不存在`。

## 4. 查询会话历史消息

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | GET |
| 请求路径 | `/api/qa/ai/agent/session/{id}/messages` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无请求体；无 Query 参数 |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

读取会话的历史消息（已做重试投影），包含用户消息、助手消息与卡片消息，用于打开会话、刷新页面或重试后回显对话内容。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `id` | string（Path） | 是 | 会话 ID |

### 请求示例

```http
GET /api/qa/ai/agent/session/a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e/messages HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

`data` 为消息数组，按事件发生顺序返回。

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `id` | string | 消息或卡片 ID：用户消息为 `usr_<messageId>`；助手消息等于助手消息的 `messageId`（如 `msg_...`）；卡片消息为卡片 ID（如 `card_...`，更新后保持不变） |
| `sessionId` | string | 所属会话 ID |
| `role` | string | `user` / `assistant` / `card` |
| `content` | string | 消息文本；失败场景下助手消息可能为空串（见 `errorMsg`）；卡片消息为 JSON 字符串 `{"cardType":"...","data":{...}}`，前端需 `JSON.parse` 后按 `cardType` 渲染卡片 |
| `toolName` | string/null | 预留字段，当前固定为 `null`；工具调用过程请读取 `toolSteps` |
| `toolResult` | string/null | 预留字段，当前固定为 `null`；工具调用过程请读取 `toolSteps` |
| `skillScene` | string/null | 用户消息携带的场景标识；未传为 `null`，助手消息与卡片消息为 `null` |
| `errorMsg` | string/null | 助手消息失败原因（如 `生成失败，请稍后重试`、`生成超时`）；正常为 `null`，卡片消息为 `null` |
| `createTime` | string | 消息时间 `yyyy-MM-dd HH:mm:ss` |
| `toolSteps` | array | 助手消息的工具调用步骤，按调用顺序返回；用户消息、卡片消息或未调用工具的助手消息为空数组 `[]` |
| `citations` | array | 助手消息的知识库引用来源，按出现顺序返回；用户消息、卡片消息或未命中知识库的助手消息为空数组 `[]` |

`toolSteps` 元素字段：

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `toolCallId` | string | 工具调用 ID，与 SSE 帧中的 `toolCallId` 一致 |
| `toolName` | string | 工具名（如 `search_requirements`、`search_apis`） |
| `input` | object/string | 工具入参，与 SSE `tool-input-available.input` 一致；参数无法解析时为原始字符串 |
| `result` | string | 工具执行原始结果字符串，成功时为工具返回的 JSON 或文本，失败时为错误 JSON 或失败文案 |
| `error` | boolean | 工具是否执行失败；成功为 `false`，失败为 `true` |

`citations` 元素字段：

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `sourceId` | string | 引用来源标识，形如 `doc:<docId>` |
| `title` | string | 文档标题 |
| `docType` | string/null | 文档类型标签 `MD` / `TXT`；未知时为 `null` |

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": "usr_msg_8f3c2a1b9d4e4f6aa1b2c3d4e5f60718",
      "sessionId": "a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e",
      "role": "user",
      "content": "帮我写一个登录功能的测试用例",
      "toolName": null,
      "toolResult": null,
      "skillScene": null,
      "errorMsg": null,
      "createTime": "2026-12-14 10:00:05",
      "toolSteps": [],
      "citations": []
    },
    {
      "id": "msg_8f3c2a1b9d4e4f6aa1b2c3d4e5f60718",
      "sessionId": "a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e",
      "role": "assistant",
      "content": "好的，以下是用例：……",
      "toolName": null,
      "toolResult": null,
      "skillScene": null,
      "errorMsg": null,
      "createTime": "2026-12-14 10:00:20",
      "toolSteps": [
        {
          "toolCallId": "call_001",
          "toolName": "search_requirements",
          "input": {
            "keyword": "登陆"
          },
          "result": "[{\"id\":1,\"reqCode\":\"REQ-1\",\"title\":\"登录需求\"}]",
          "error": false
        }
      ],
      "citations": []
    },
    {
      "id": "card_7d1c5a2e9b4f4c6a8e0d2f4b6a8c0e2d",
      "sessionId": "a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e",
      "role": "card",
      "content": "{\"cardType\":\"case-draft\",\"data\":{\"caseName\":\"登录成功用例\",\"caseType\":\"FUNCTION\",\"priority\":\"P1\",\"testSteps\":[{\"step\":\"输入正确账号密码并提交\",\"expected\":\"登录成功并进入首页\"}],\"notice\":\"此为草稿，用户可在卡片中编辑后确认入库\"}}",
      "toolName": null,
      "toolResult": null,
      "skillScene": null,
      "errorMsg": null,
      "createTime": "2026-12-14 10:00:25",
      "toolSteps": [],
      "citations": []
    }
  ]
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | 会话不存在、已删除或不属于当前项目（`会话不存在`） |

### 业务限制

历史消息为**投影后视图**：重试产生的 `retry=true` 用户事件会使其前一条助手回复从返回结果中隐藏（其余事件保持原样，卡片消息保留原位置），前端拉到历史后直接按返回列表渲染即可。接口无分页，返回全部投影事件；模型上下文另按最近 20 条截取，不影响此处返回。助手消息的工具调用步骤随消息一并保存，历史接口通过 `toolSteps` 按调用顺序返回（包含工具 ID、名称、入参、原始结果和失败标记），刷新页面或重新打开会话后可据此还原工具调用过程和由工具结果派生的卡片；知识库引用来源随助手消息保存并通过 `citations` 返回，历史回放无需再转发 `source-document` 帧。卡片消息通过 9 号接口持久化后也按事件发生顺序混排在历史中返回：`role="card"`，`id` 即卡片 ID，`content` 为包含 `cardType` 与 `data` 的 JSON 字符串；同一卡片按 `messageId` 更新时替换历史中该卡片原位置的内容，不新增第二条卡片消息；卡片消息不进入模型对话上下文。用户主动停止时若有工具步骤但尚无文本，也会落一条 `content` 为空串、带 `toolSteps` 的助手消息；生成失败或超时即使没有文本也会落一条带 `errorMsg` 的助手消息；用户主动停止且尚无任何文本与工具步骤时不落助手消息。会话无消息返回 `[]`。历史接口仍以 `role` 和 `content` 渲染对话正文，工具调用过程统一读取 `toolSteps`（旧数据没有工具步骤时返回 `[]`）。

## 5. 流式对话

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/agent/chat` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json |
| 响应媒体类型 | 成功 `text/event-stream;charset=UTF-8`（Vercel UI Message Stream v1）；流前校验失败为 `application/json` 统一响应 |

### 接口用途

向指定会话发起一轮对话：落库用户消息、读取投影后历史上下文（最近 20 条）、调用默认 CHAT 模型并以 SSE 流式返回。模型可根据问题自动调用对话工具（需求、用例、BUG、需求追踪、API 接口查询，以及需求用例入口、用例类型选择、需求评审入口、接口用例入口、用例草稿生成等工具），服务端执行工具后将结果回填模型继续生成，最终在同一个流中返回答案。支持两种请求形态（平台 `message` 形态 / Vercel UIMessage `messages` 形态）与 `retry` 重新生成。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `sessionId` | string | 是 | 会话 ID（1 号创建返回的 `id` 或 2 号列表中的会话 `id`） |
| `message` | string | 与 `messages` 二选一 | 平台形态输入文本；当 `messages` 中存在可用用户文本时优先取 `messages` |
| `messages` | array of object | 与 `message` 二选一 | Vercel UIMessage 形态；只取最后一条 `role="user"` 且含 `type="text"` 部件的消息，按顺序拼接 `text`。元素字段：`id`（string，可缺省）、`role`（string）、`parts`（array，元素 `{ type, text }`） |
| `messageId` | string | 否 | 客户端预分配的助手消息 ID；缺省由后端生成 `msg_<32 位十六进制>`。会作为 SSE `start` 帧的 `messageId` 与落库助手消息 `id`，每一轮应使用新的唯一值 |
| `retry` | boolean | 否 | `true` 时取库中最后一条 user 消息重新生成，不需要传 `message`/`messages`（传了也忽略）；同时追加一条 `retry=true` 的用户事件并隐藏上一条助手回复。无历史用户消息时返回错误 |
| `skillScene` | string | 否 | 场景标识，写入用户事件元数据；当前仅存储，不影响生成逻辑 |
| `partialContent` | string | 否 | 兼容字段，当前版本不参与生成逻辑，可忽略 |

### 请求示例

平台形态：

```http
POST /api/qa/ai/agent/chat HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Accept: text/event-stream
Content-Type: application/json

{
  "sessionId": "a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e",
  "message": "帮我写一个登录功能的测试用例"
}
```

Vercel UIMessage 形态：

```json
{
  "sessionId": "a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e",
  "messages": [
    {
      "id": "msg_8f3c",
      "role": "user",
      "parts": [
        { "type": "text", "text": "帮我写一个登录功能的测试用例" }
      ]
    }
  ]
}
```

重新生成：

```json
{
  "sessionId": "a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e",
  "retry": true
}
```

### 响应说明

成功时返回 SSE 流，响应头：`Content-Type: text/event-stream;charset=UTF-8`、`x-vercel-ai-ui-message-stream: v1`、`Cache-Control: no-cache, no-transform`、`X-Accel-Buffering: no`。每帧格式 `data: <JSON>\n\n`；约 15 秒一次心跳注释行 `:ping`；终态为 `data: [DONE]`。

| 帧 `type` | 字段 | 业务含义 |
|---|---|---|
| `start` | `messageId`、`messageMetadata.sessionId` | 流开始；`messageId` 为本轮助手消息 ID |
| `start-step` | — | 一轮模型调用开始 |
| `text-start` | `id` | 文本片段开始，`id` 为 `txt_...` |
| `text-delta` | `id`、`delta` | 文本增量，可能多次 |
| `text-end` | `id` | 文本片段结束 |
| `finish-step` | — | 本轮生成结束（工具调用全过程结束后统一发送一次） |
| `tool-input-start` | `toolCallId`、`toolName` | 模型确定调用某工具，开始输出工具调用 |
| `tool-input-available` | `toolCallId`、`toolName`、`input` | 工具调用参数已生成；`input` 为参数对象（如 `{"keyword":"登录"}`），参数无法解析时可能为原始字符串 |
| `tool-output-available` | `toolCallId`、`output` | 工具执行完成，`output` 为结果对象，见下方「工具输出帧字段」 |
| `source-document` | `sourceId`、`title`、`docType` | 知识库引用来源；`search_knowledge` 成功返回命中片段，或三个入口工具（`start_case_generation`、`start_requirement_review`、`start_api_case_generation`）预检索命中知识库时，在对应工具结果帧之后逐个文档下发，同一文档一次生成内只发一次（按 `sourceId` 去重）。`sourceId` 形如 `doc:<docId>`，`title` 为文档标题，`docType` 为文档类型标签（`MD` / `TXT`，未知或缺失时不返回）；前端按 `sourceId`/`title` 去重，并用 `docType` 区分文件类型，细节见《[知识库-前端对接文档](./知识库-前端对接文档.md)》 |
| `finish` | `finishReason` | 结束帧；`finishReason` 取值见共同约定枚举 |
| `error` | `errorText` | 生成中途失败、超时或工具调用轮次超限的错误提示，可直接展示 |
| `abort` | `reason` | 用户停止后的终态，`reason` 为 `user cancelled` |

**工具输出帧字段**（`tool-output-available.output`）：

| 字段 | 类型 | 业务含义 |
|---|---|---|
| `duration` | number | 工具执行耗时，单位毫秒 |
| `error` | boolean | 仅工具执行出错时出现且为 `true`；成功时不返回该字段 |
| `result` | string | 工具原始返回字符串（所有工具均返回，成功与失败均返回）：成功时为工具返回的 JSON 或文本；失败时可能是错误 JSON 或失败文案。`search_apis` 成功时为接口候选数组的 JSON 字符串；`search_knowledge` 成功时为命中片段数组（`chunkId`、`docId`、`title`、`docType`、`chunkIndex`、`chunkText`、`similarity`）的 JSON 字符串，并额外触发 `source-document` 引用帧；`start_case_generation` 成功时为需求用例生成入口摘要对象（`mode`、`requirementId`、`reqCode`、`title`、`caseCount`，命中知识库时含 `knowledge` 数组）的 JSON 字符串；`ask_case_gen_type` 成功时为 `{"type":"case_gen_type_select"}`；`start_requirement_review` 成功时为评审入口摘要对象（`mode`、`requirementId`、`reqCode`、`title`、`lastScore`、`lastTime`、`lastStatus`，命中知识库时含 `knowledge` 数组）的 JSON 字符串；`start_api_case_generation` 成功时为接口摘要对象（`apiId`、`name`、`method`、`path`，命中知识库时含 `knowledge` 数组）的 JSON 字符串；`create_test_case` 成功时为用户用例草稿对象（`caseName`、`caseType`、`priority`、`testSteps`、`notice` 等）的 JSON 字符串；其余工具返回查询结果 JSON 或文本 |

按 `toolCallId` 关联同一工具调用的开始、入参与结果帧。工具执行期间可能连续调用多个工具，各工具按模型返回顺序依次发出三帧；`search_knowledge` 或三个入口工具的 `knowledge` 命中时，会在对应 `tool-output-available` 帧之后追加若干 `source-document` 帧。服务端最多执行 8 轮工具调用，超过后以 `error` 帧结束。

正常结束帧序：`start` → `start-step` → `text-start` → `text-delta`* → `text-end` → `finish-step` → `finish`（`finishReason`）→ `[DONE]`。含工具调用的帧序：`start` → `start-step` → `text-start` →（可能先有 `text-delta`，如模型先输出说明文字）→ `tool-input-start` → `tool-input-available` → `tool-output-available`（可重复多组）→ 工具结果回填模型后继续调用，后续 `text-delta` 为最终回答 → `text-end` → `finish-step` → `finish`（`finishReason`）→ `[DONE]`。中途失败/超时：`text-end` → `finish-step` → `error` → `finish`（`finishReason="error"`）→ `[DONE]`。用户停止：`text-end` → `abort` → `[DONE]`（不发送 `finish-step` 与 `finish`）。

### 成功响应示例

正常生成：

```text
HTTP/1.1 200 OK
Content-Type: text/event-stream;charset=UTF-8
x-vercel-ai-ui-message-stream: v1
Cache-Control: no-cache, no-transform
X-Accel-Buffering: no

data: {"type":"start","messageId":"msg_8f3c2a1b9d4e4f6aa1b2c3d4e5f60718","messageMetadata":{"sessionId":"a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e"}}

data: {"type":"start-step"}

data: {"type":"text-start","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a"}

data: {"type":"text-delta","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a","delta":"好的，"}

data: {"type":"text-delta","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a","delta":"以下是登录功能的测试用例："}

data: {"type":"text-end","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a"}

data: {"type":"finish-step"}

data: {"type":"finish","finishReason":"stop"}

data: [DONE]
```

带工具调用（`search_requirements`）：

```text
data: {"type":"start","messageId":"msg_8f3c2a1b9d4e4f6aa1b2c3d4e5f60718","messageMetadata":{"sessionId":"a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e"}}

data: {"type":"start-step"}

data: {"type":"text-start","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a"}

data: {"type":"tool-input-start","toolCallId":"call_001","toolName":"search_requirements"}

data: {"type":"tool-input-available","toolCallId":"call_001","toolName":"search_requirements","input":{"keyword":"登录"}}

data: {"type":"tool-output-available","toolCallId":"call_001","output":{"duration":18,"result":"[{\"id\":1,\"reqCode\":\"REQ-1\",\"title\":\"登录需求\"}]"}}

data: {"type":"text-delta","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a","delta":"当前项目有 1 条相关需求：REQ-3 登录需求。"}

data: {"type":"text-end","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a"}

data: {"type":"finish-step"}

data: {"type":"finish","finishReason":"stop"}

data: [DONE]
```

`search_apis` 工具输出示例（`result` 字符串需前端 JSON.parse 后使用）：

```text
data: {"type":"tool-input-start","toolCallId":"call_002","toolName":"search_apis"}

data: {"type":"tool-input-available","toolCallId":"call_002","toolName":"search_apis","input":{"keyword":"login"}}

data: {"type":"tool-output-available","toolCallId":"call_002","output":{"duration":12,"result":"[{\"id\":11,\"name\":\"登录接口\",\"method\":\"POST\",\"path\":\"/api/login\"}]"}}

data: {"type":"finish-step"}
```

`start_case_generation` 工具输出示例（`result` 字符串前端解析后渲染跳转该需求用例生成页面的入口卡片）：

```text
data: {"type":"tool-input-start","toolCallId":"call_003","toolName":"start_case_generation"}

data: {"type":"tool-input-available","toolCallId":"call_003","toolName":"start_case_generation","input":{"requirementId":8}}

data: {"type":"tool-output-available","toolCallId":"call_003","output":{"duration":9,"result":"{\"mode\":\"casegen\",\"requirementId\":8,\"reqCode\":\"REQ-8\",\"title\":\"支付需求\",\"caseCount\":5}"}}
```

三个入口工具（`start_case_generation`、`start_requirement_review`、`start_api_case_generation`）会在返回入口摘要前按需求内容或接口信息预检索知识库；命中时结果对象会多一个 `knowledge` 数组（条目字段与 `search_knowledge` 返回一致），随后逐个文档下发 `source-document` 引用帧。无命中、缺少 `knowledge:view` 权限或检索异常时不返回 `knowledge` 字段，也不下发引用帧，入口卡片照常返回。

`ask_case_gen_type`、`start_requirement_review`、`start_api_case_generation`、`create_test_case` 工具输出示例（`result` 字符串前端解析后分别渲染用例类型选择卡片、评审入口卡片、接口用例生成入口、用例草稿确认卡片）：

```text
data: {"type":"tool-output-available","toolCallId":"call_005","output":{"duration":2,"result":"{\"type\":\"case_gen_type_select\"}"}}

data: {"type":"tool-output-available","toolCallId":"call_006","output":{"duration":6,"result":"{\"mode\":\"review\",\"requirementId\":8,\"reqCode\":\"REQ-8\",\"title\":\"支付需求\",\"lastScore\":null,\"lastTime\":null,\"lastStatus\":null}"}}

data: {"type":"tool-output-available","toolCallId":"call_007","output":{"duration":5,"result":"{\"apiId\":11,\"name\":\"登录接口\",\"method\":\"POST\",\"path\":\"/api/login\"}"}}

data: {"type":"tool-output-available","toolCallId":"call_008","output":{"duration":4,"result":"{\"caseName\":\"登录成功用例\",\"caseType\":\"FUNCTION\",\"priority\":\"P1\",\"testSteps\":[{\"step\":\"输入正确账号密码并提交\",\"expected\":\"登录成功并进入首页\"}],\"notice\":\"此为草稿，用户可在卡片中编辑后确认入库\"}"}}
```

工具执行失败（无权限、参数缺失、需求不存在或工具异常）示例：

```text
data: {"type":"tool-output-available","toolCallId":"call_004","output":{"duration":3,"error":true,"result":"{\"error\":\"无权限调用此工具\"}"}}
```

用户停止：

```text
data: {"type":"text-end","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a"}

data: {"type":"abort","reason":"user cancelled"}

data: [DONE]
```

生成中途失败：

```text
data: {"type":"text-end","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a"}

data: {"type":"finish-step"}

data: {"type":"error","errorText":"生成失败，请稍后重试"}

data: {"type":"finish","finishReason":"error"}

data: [DONE]
```

流开始前校验失败（普通 JSON，非 SSE）：

```json
{
  "code": 500,
  "msg": "AI 对话模型未配置，请先在 AI 配置中添加 CHAT 类默认配置",
  "data": null
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少 `X-Project-Id` 项目上下文（`缺少项目上下文`） |
| 500 | `sessionId` 缺失或为空（`sessionId 不能为空`） |
| 500 | 会话不存在、已删除或不属于当前项目（`会话不存在`） |
| 500 | 该会话已有进行中的生成（`该会话正在生成中，请先停止`） |
| 500 | 未解析到用户输入文本（`消息内容不能为空`） |
| 500 | `retry=true` 但会话没有历史用户消息（`没有可重新生成的用户消息`） |
| 500 | 当前项目及平台级均无 CHAT 默认配置（`AI 对话模型未配置，请先在 AI 配置中添加 CHAT 类默认配置`） |
| 200（SSE 内） | 生成中途失败/超时：`error` 帧 `errorText` 为 `生成失败，请稍后重试` 或 `生成超时`，随后 `finish`（`finishReason="error"`）与 `[DONE]` |
| 200（SSE 内） | 工具调用超过 8 轮：`error` 帧 `errorText` 为 `工具调用轮次过多，已停止生成`，随后 `finish`（`finishReason="error"`）与 `[DONE]` |
| 200（SSE 内） | 单个工具无权限、参数缺失、记录不存在或执行异常：不中断流，`tool-output-available.output.error=true`，错误文本回传模型继续生成 |

### 业务限制

流开始前的所有校验失败均以普通 JSON 统一响应返回（HTTP 200、`code=500`），前端必须检查响应 `Content-Type`：为 `application/json` 时按统一响应解析并提示 `msg`，不能直接当 SSE 读取。同一会话同一时间只允许一个生成任务，重复点击/并发请求会被拒绝；生成开始前已先落库用户消息，用户停止或失败时已生成的部分内容会保留落库（失败/超时带 `errorMsg`；用户停止且尚无任何文本与工具步骤时不落助手消息，有工具步骤时落一条空文本助手消息并保存工具步骤）。生成超过 5 分钟自动超时终止（错误文案 `生成超时`，用量按超时记录），且 5 分钟计时从本轮生成开始计算，不因恢复连接重置。前端中止 fetch 只断开当前连接，后端模型流会继续运行并在完成后落库；要真正停止必须调用 6 号接口。重试（`retry=true`）会追加一条 `retry=true` 用户事件，历史投影隐藏上一条助手回复，前端应以新一轮 `messageId` 承接新助手回复，必要时重新拉 4 号历史消息对齐展示。首轮非重试对话若会话无标题，会自动用用户输入前 30 个字符生成标题。

工具调用说明：工具由后端根据模型决策自动执行，前端不需要调用工具 HTTP 接口，只需消费流中的 `tool-*` 帧（解析层已映射为 `onTool` / `onToolResult` 回调）。工具权限与项目范围由服务端按当前项目和登录用户校验，模型无法绕过；工具无权限或执行失败不终止回答，前端可据 `output.error` 做失败态展示，但不要仅凭工具失败就判定整轮对话失败。所有工具的 `output.result` 均为原始返回字符串；其中 `search_apis`、`start_case_generation`、`ask_case_gen_type`、`start_requirement_review`、`start_api_case_generation`、`create_test_case` 的 `output.result` 为 JSON 字符串，前端用于接口候选卡片、用例类型选择卡片、需求评审入口卡片、接口用例生成入口或用例草稿确认卡片时需自行 `JSON.parse`，并兼容空数组与解析失败。对于需求用例生成入口、需求评审入口、接口用例生成入口与用例类型选择，后端只返回入口/选择卡片摘要，不会在工作台对话中直接生成用例正文或执行评审；前端渲染相应卡片并引导用户跳转或继续操作。`create_test_case` 只返回可编辑的用例草稿摘要（不直接保存入库），前端渲染草稿确认卡片，由用户编辑确认后按业务接口保存。工作台卡片需要跨刷新持久化时，前端可在用户操作后调用 9 号卡片保存接口；工具调用步骤会随助手消息保存，刷新页面或打开历史会话时由历史接口的 `toolSteps` 返回，前端可还原工具折叠过程和由上述工具结果派生的临时卡片。

## 6. 停止生成

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/agent/chat/stop` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

请求协作式停止指定会话进行中的生成。接口本身只发出停止信号并立即返回；停止结果通过原 SSE 流收到 `abort` 帧 + `[DONE]` 体现。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `sessionId` | string | 是 | 会话 ID |

### 请求示例

```http
POST /api/qa/ai/agent/chat/stop HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

{
  "sessionId": "a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e"
}
```

### 响应说明

`data` 为 `null`，成功时 `msg` 为 `ok`。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": null
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | `sessionId` 缺失或为空（`sessionId 不能为空`） |
| 500 | 会话不存在、已删除或不属于当前项目（`会话不存在`） |

### 业务限制

停止为协作式取消：当前会话没有进行中的生成时也直接返回成功，不报错；重复调用无副作用。停止完成后 SSE 以 `abort` 帧（`reason="user cancelled"`）+ `[DONE]` 结束，已生成部分内容作为助手消息落库（尚无文本则不落），用量按 `finishReason=abort` 记录。前端点击停止应先调用本接口通知后端，再根据原 SSE 流是否收到 `abort`/`[DONE]` 更新界面；也可在调用后 abort fetch，但仅 abort fetch 不会终止后端生成。即使客户端已断线，调用本接口仍可停止后台生成。

## 7. 查询生成状态

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | GET |
| 请求路径 | `/api/qa/ai/agent/session/{id}/stream-status` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无请求体；无 Query 参数 |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

页面刷新或断线重连后，先探测指定会话当前是否有进行中的生成任务：`active=false` 时直接拉取 4 号历史消息；`active=true` 时可用返回的 `messageId` 调 8 号恢复接口接回原流。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `id` | string（Path） | 是 | 会话 ID |

### 请求示例

```http
GET /api/qa/ai/agent/session/a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e/stream-status HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `active` | boolean | 当前是否有进行中的生成；无进行中任务时为 `false`，此时不返回 `messageId` |
| `messageId` | string | 仅 `active=true` 时返回，为进行中的助手消息 ID（与 5 号流 `start.messageId` 一致） |

### 成功响应示例

生成中：

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "active": true,
    "messageId": "msg_8f3c2a1b9d4e4f6aa1b2c3d4e5f60718"
  }
}
```

空闲：

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "active": false
  }
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | 会话不存在、已删除或不属于当前项目（`会话不存在`） |

### 业务限制

本接口只读探测，不改变生成状态。`active` 反映单实例内存中的进行中任务：后端重启后为 `false`；探测与随后调用 8 号恢复之间存在竞态，若生成恰好结束，恢复接口会返回「当前会话没有进行中的生成」，前端应回退到 4 号历史消息接口。

## 8. 恢复进行中的生成

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/agent/chat/resume` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json |
| 响应媒体类型 | 成功 `text/event-stream;charset=UTF-8`（Vercel UI Message Stream v1）；流前校验失败为 `application/json` 统一响应 |

### 接口用途

页面刷新、断线重连后接回指定会话进行中的生成：以原 `messageId` 重新开始流，一次性回放截至目前的全量文本，随后实时续传后续增量，并沿用原终态（正常结束 / 停止 / 失败 / 超时）。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `sessionId` | string | 是 | 会话 ID |

### 请求示例

```http
POST /api/qa/ai/agent/chat/resume HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Accept: text/event-stream
Content-Type: application/json

{
  "sessionId": "a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e"
}
```

### 响应说明

返回 SSE 流，响应头同 5 号接口。帧序：

1. `{"type":"start","messageId":"原 messageId","messageMetadata":{"sessionId":"...","resumed":true}}`
2. `{"type":"start-step"}`
3. `{"type":"text-start","id":"原 textId"}`
4. 若截至目前已累积文本，先推送一条 `text-delta`，`delta` 为截至目前的全量文本（替换语义，不是追加）
5. 后续实时 `text-delta`
6. 按最终结局进入正常终态（`text-end` → `finish-step` → `finish` → `[DONE]`）、停止终态（`text-end` → `abort` → `[DONE]`）或失败/超时终态（`text-end` → `finish-step` → `error` → `finish`(`finishReason="error"`) → `[DONE]`）

### 成功响应示例

```text
data: {"type":"start","messageId":"msg_8f3c2a1b9d4e4f6aa1b2c3d4e5f60718","messageMetadata":{"sessionId":"a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e","resumed":true}}

data: {"type":"start-step"}

data: {"type":"text-start","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a"}

data: {"type":"text-delta","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a","delta":"截至目前的全量文本"}

data: {"type":"text-delta","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a","delta":"后续增量"}

data: {"type":"text-end","id":"txt_4d2e9c8b1a2f4d6e8c0b2a4f6d8e0c2a"}

data: {"type":"finish-step"}

data: {"type":"finish","finishReason":"stop"}

data: [DONE]
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | `sessionId` 缺失或为空（`sessionId 不能为空`） |
| 500 | 会话不存在、已删除或不属于当前项目（`会话不存在`） |
| 500 | 当前会话没有进行中的生成或生成已完成（`当前会话没有进行中的生成`，普通 JSON 响应） |

### 业务限制

恢复能力依赖单实例内存中保存的进行中生成状态：后端重启后、或多实例部署切到其他实例时无法恢复；生成已结束时返回 `当前会话没有进行中的生成`，前端应回退到 4 号历史消息接口。前端刷新/重连的推荐顺序：先调 7 号「查询生成状态」，`active=false` 直接拉 4 号历史消息，`active=true` 再调本接口恢复；若探测后生成恰好结束，本接口返回「当前会话没有进行中的生成」，同样回退到 4 号历史消息。一次恢复会切换到新连接并关闭旧写入器（旧连接作废），心跳会随恢复重建；原 5 分钟生成超时从首次发起对话时计时，不因恢复重置。恢复仅回放并续传，不会新增用户事件、不修改标题、不新增用量记录；前端根据 `start.messageMetadata.resumed=true` 识别恢复流，第一条 `text-delta` 应**替换**当前助手内容，后续 `text-delta` 再追加。恢复接口只回放截至重连时的累计文本，不补发断线期间已发生的 `tool-*` 帧；重连后新产生的工具调用帧和文本增量会继续推送到新连接，前端工具占位状态在恢复时可重置或按实际收到的新帧更新。若断线期间已有工具调用结果参与后续回答，恢复文本中不会包含工具调用过程；已完成的生成可通过 4 号历史消息接口的 `toolSteps` 与 `citations` 还原。


## 9. 保存会话卡片消息

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/agent/session/{id}/card` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

保存或更新指定会话中的卡片消息，使工作台卡片在刷新页面或重新打开会话后仍能通过历史消息接口回显。新建卡片时生成卡片 ID，更新卡片时按 `messageId` 定位并沿用原卡片 ID；卡片数据只写入会话事件日志，不写入测试用例、需求、评审等业务表，也不进入模型对话上下文。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `id` | string（Path） | 是 | 会话 ID |
| `cardType` | string | 是 | 卡片类型，必须是下列枚举之一，空白或不在枚举内返回业务错误 |
| `data` | object | 否 | 卡片数据 JSON 对象，原样保存；未传或 `null` 时按空对象 `{}` 保存 |
| `messageId` | string | 否 | 需要更新既有卡片时传卡片消息 ID（即历史消息接口中卡片消息的 `id`）；不传则新建卡片。传入值在当前会话中找不到对应卡片消息时按新建处理 |

`cardType` 枚举及对应卡片：

| cardType | 含义 |
|---|---|
| `casegen-workflow` | 需求用例生成工作流卡片 |
| `review-entry` | 需求评审入口卡片 |
| `case-type-select` | 用例类型选择卡片 |
| `api-candidates` | 接口候选或接口用例生成入口卡片 |
| `case-draft` | 用例草稿确认卡片 |

### 请求示例

```http
POST /api/qa/ai/agent/session/a3f1c9d2-4b7e-4c1a-9d2f-6e8b0a1c2d3e/card HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

{
  "cardType": "case-draft",
  "data": {
    "caseName": "登录成功用例",
    "caseType": "FUNCTION",
    "priority": "P1",
    "testSteps": [
      {
        "step": "输入正确账号密码并提交",
        "expected": "登录成功并进入首页"
      }
    ],
    "notice": "此为草稿，用户可在卡片中编辑后确认入库"
  }
}
```

### 响应说明

`data` 为字符串，表示保存后的卡片消息 ID：新建卡片返回新生成的 `card_<32 位十六进制>`；更新既有卡片返回传入的 `messageId`。

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `code` | number | `200` 表示成功 |
| `msg` | string | 成功固定为 `已保存` |
| `data` | string | 卡片消息 ID，可作为后续更新卡片的 `messageId`，并作为历史消息接口中该卡片消息的 `id` |

### 成功响应示例

```json
{
  "code": 200,
  "msg": "已保存",
  "data": "card_7d1c5a2e9b4f4c6a8e0d2f4b6a8c0e2d"
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | 会话不存在、已删除或不属于当前项目（`会话不存在`） |
| 500 | `cardType` 缺失或为空白（`cardType 不能为空`） |
| 500 | `cardType` 不在允许的枚举内（`不支持的卡片类型`） |

### 业务限制

会话事件日志采用追加写入，更新卡片不会修改旧事件，而是在历史消息投影时按卡片 ID 用最新事件替换原位置内容，因此同一张卡片在历史消息中只返回一条卡片消息，且保持原位置不变。每个会话只允许更新本会话内已有的卡片消息；传入不存在的 `messageId`（包括其他会话的卡片 ID）会新建卡片并返回新的卡片 ID，不报错。保存成功会更新会话最后更新时间（影响会话列表排序），不会产生用户/助手消息、不会调用模型，也不新增用量记录。卡片消息保存后通过 4 号历史消息接口以 `role="card"` 返回，`content` 为 `{"cardType":"...","data":{...}}` 的 JSON 字符串；卡片消息不会进入模型对话上下文，不影响后续 `retry` 与模型历史。

## 待确认事项

1. **会话列表隔离口径**：当前会话列表与按 id 访问仅按项目隔离，不按登录用户过滤、无分页，同项目成员可看到彼此会话；是否需要按用户隔离或增加分页待产品确认。
2. **会话视图预留字段**：`skillScene`、`toolsEnabled` 当前固定返回 `null`，是否在后续阶段启用（工具调用场景）及前端是否预留展示待定。

已裁决并记录（历史）：会话与消息持久化使用 Spring AI 官方 Session 表，会话 ID 为字符串 UUID；重试采用追加 `retry=true` 用户事件 + 投影隐藏上一条助手回复；AI 流式接口统一使用 Vercel UI Message Stream v1 与后端 Flux 写入，全仓后端不再使用 `SseEmitter`；`ChatRequest.partialContent` 为兼容保留字段，当前版本不参与生成逻辑；当前已接入 11 个对话工具（6 个查询类工具：需求、用例、BUG、需求追踪、API 接口、知识库检索 `search_knowledge`；5 个工作台生成/写入入口工具：`start_case_generation`、`ask_case_gen_type`、`start_requirement_review`、`start_api_case_generation`、`create_test_case`），工具由服务端自动执行并通过 `tool-input-start` / `tool-input-available` / `tool-output-available` 帧下发，仍不下发 `data-*` 业务帧；`search_knowledge` 命中时额外下发 `source-document` 引用帧（`sourceId`、`title`、`docType`）；工具调用步骤随助手消息持久化，历史消息接口通过 `toolSteps` 返回；知识库引用随助手消息持久化，历史消息接口通过 `citations` 返回；工作台卡片通过会话事件日志持久化，历史消息接口以 `role="card"` 混排返回，卡片更新按卡片 ID 原位替换且不进入模型上下文。
