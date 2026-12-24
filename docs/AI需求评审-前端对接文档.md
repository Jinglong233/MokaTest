# AI 需求评审前端对接文档

- 状态：implemented（待联调）

> 实施状态（2026-12-17）：AI 需求评审后端已实现，共 7 个接口。服务后端 context-path 为 `/api`，本文路径均已带 `/api` 前缀。评审记录表为 `ai_requirement_review`，存量库需先执行 `backEnd/sql/2026-12-17-ai-requirement-review.sql`。字段、状态流转与错误文案以当前后端实现为准。

> 范围说明：本模块面向拥有 `qa:ai:use` 权限的项目内用户，按 `X-Project-Id` 隔离项目数据。评审只读取需求、关联需求和知识库片段生成问题清单，不会直接修改需求；问题中的建议改写或确认结论由前端应用到需求编辑表单，再调用现有需求更新接口保存。同一需求同时只允许一场评审进行中；每次发起评审都会新建一条记录并保留历史，旧记录不会覆盖。

## 接口清单

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 发起需求评审 | `POST /api/qa/ai/requirement-review/stream` | `qa:ai:use` | `text/event-stream` |
| 流式重连或查询评审进度 | `GET /api/qa/ai/requirement-review/stream` | `qa:ai:use` | `text/event-stream` |
| 停止评审 | `POST /api/qa/ai/requirement-review/stop` | `qa:ai:use` | application/json |
| 查询评审记录列表 | `GET /api/qa/ai/requirement-review/records` | `qa:ai:use` | application/json |
| 查询评审详情 | `GET /api/qa/ai/requirement-review/record/{reviewNo}` | `qa:ai:use` | application/json |
| 保存问题处理结果 | `PUT /api/qa/ai/requirement-review/record/{reviewNo}/findings` | `qa:ai:use` | application/json |
| 删除评审记录 | `DELETE /api/qa/ai/requirement-review/record/{reviewNo}` | `qa:ai:use` | application/json |

## 共同约定

**响应外壳与错误码**：除 SSE 接口成功响应为 `text/event-stream` 外，其余接口响应媒体类型为 `application/json`，统一外壳 `{ code, msg, data }`。以响应体 `code` 判断结果，HTTP 状态不承载业务语义（业务失败 HTTP 状态仍为 200，以 body 的 `code`/`msg` 判断）。

| code | 含义 | 说明 |
|---:|---|---|
| `200` | 成功 | `msg` 为 `ok` |
| `403` | 无权限 | `msg` 固定为 `无权执行该操作`，不透出内部权限编码 |
| `11011` | 未登录 / 登录失效 | 按 Sa-Token 未登录异常码返回，前端按登录失效处理 |
| `500` | 业务失败 | 参数校验、业务校验或模型调用失败，`msg` 为可直接展示的中文文案 |

所有接口均需登录并校验权限：未登录返回 `11011`，无权限返回 `403`；各接口「错误场景」表不再重复列出这两类通用错误。失败时 `data` 为 `null`。

**SSE 流前校验失败**：SSE 接口在流开始前的参数、状态或模型配置校验失败时不返回事件流，而是返回普通统一 JSON。前端发起请求后先按响应 `Content-Type` 判断：`text/event-stream` 走 SSE 解析，否则按普通 JSON 读取 `code`/`msg` 并提示。

**请求头**：

| Header | 必填 | 含义、默认值与约束 |
|---|---|---|
| `Authorization` | 是 | 登录接口返回的 token 原值，不加 `Bearer ` 前缀 |
| `X-Team-Id` | 建议必带 | 当前团队 ID，供权限上下文与模型用量记录解析 |
| `X-Project-Id` | 是 | 当前项目 ID。本模块所有接口均按该头确定需求、评审记录与列表的项目范围；缺失返回 `500`「缺少项目上下文」 |

**ID 与时间类型**：`requirementId`、用户 ID 等为整数（`number`）；`reviewNo`、`findingId` 均为字符串，禁止转成数值。评审详情与列表中的普通时间字段（`createTime`、`updateTime`、`handledTime`）格式为 `yyyy-MM-dd HH:mm:ss`；`inputSnapshot.capturedAt` 为 UTC ISO-8601 字符串（形如 `2026-12-17T02:30:00.123Z`）。

**权限口径**：全部接口要求 `qa:ai:use`，未新增权限编码。前端若提供「应用建议到需求」并保存需求，需具备现有的 `qa:requirement:update` 权限，该保存调用不属于本模块接口。

**AI 模型前提**：评审使用当前项目配置的 `CHAT` 类默认模型（项目级默认优先，缺失时回落平台级默认）。未配置模型或模型不可用时，发起评审在流开始前返回业务错误，不会创建评审记录。

**数据归属与删除**：所有读改删均按 `reviewNo` 查询后再校验归属当前 `X-Project-Id` 项目。记录不存在（含已删除）返回「数据不存在」，属于其他项目返回「无权操作该项目数据」。删除为逻辑删除，删除后列表、详情、重连和保存问题接口均按不存在处理。

## 交互流程与状态流转

### 状态机

| 状态 `status` | 中文 `statusLabel` | 含义 | 可流转到 |
|---|---|---|---|
| `RUNNING` | 评审中 | 正在调用模型评审 | `COMPLETED`、`STOPPED`、`FAILED` |
| `COMPLETED` | 已完成 | 模型返回了合法问题列表（可以为空数组），问题可处理 | 无 |
| `STOPPED` | 已停止 | 用户请求停止后已收尾 | 无 |
| `FAILED` | 评审失败 | 模型调用失败、输出解析失败或中断 | 无 |

状态推进规则：

1. 发起评审成功后记录进入 `RUNNING`，后台异步调用模型；成功解析出 `findings` 后落为 `COMPLETED` 并下发 `result`。
2. 模型输出格式不合法时服务端自动重试一次（最多调用模型两次）；两次都解析失败或模型调用失败时落为 `FAILED`，`lastError` 写入失败原因并下发 `error`。
3. 停止评审后异步线程收尾，状态落为 `STOPPED`，`lastError` 为「已停止评审」，并下发 `stopped`。
4. 记录处于 `RUNNING` 但服务端已没有对应活跃流（例如后端重启、流状态丢失）时，查询详情、列表、重连或停止会自动把状态改为 `FAILED`，`lastError` 置为「上次评审已中断」。

### 发起与并发约束

- 同一项目同一需求同时只允许一条 `RUNNING` 评审。已有进行中的评审时，再次发起返回 `500`「该需求正在评审中」。
- 上一场评审状态变为 `STOPPED` 或 `FAILED` 后才能发起新评审；如果点击停止后立即重新发起，后台尚未收尾时仍会返回「该需求正在评审中」，建议等待 `stopped` 事件或重新查询详情确认状态不再是 `RUNNING` 后再发起。
- 发起评审时选定的上一轮记录，是该需求下最近一条 `COMPLETED` 且未删除的记录；若没有，则 `previousReviewId`、`previousReviewNo`、`comparison` 为空。
- 客户端断开 SSE 连接不会终止后台评审。需要终止必须调用停止接口；重新进入页面可查询详情或调用流重连接口恢复。

### 需求快照与需求变更

- 发起评审时固定需求快照写入 `inputSnapshot`，包含主需求、父子关联需求、知识库命中片段、需求内容指纹和抓取时间；本次评审全程使用该快照，不会读取评审期间修改后的需求内容。
- 知识库按需求标题与正文预检索当前项目知识库前 5 条；无命中、未配置向量模型或检索异常时 `knowledge` 返回空数组，不阻塞评审。
- 评审详情与列表每次实时计算 `requirementChanged`：需求被删除、需求不再属于当前项目，或当前需求的 `title + description + priority` 指纹与快照不一致时为 `true`。
- 旧评审记录保留，不会因为需求修改而自动重评。`requirementChanged=true` 时前端可展示「基于旧版本需求」提醒，并提供「重新评审」操作再次调用发起评审接口，新记录会关联最近一条已完成评审用于对比。

### 问题处理与重评对比

- `findings` 中每条问题包含分类、严重级、原文引用、问题说明、风险、建议方式、建议改写文本或待确认问题、依据来源和处理状态。
- 处理状态 `status` 可取：`OPEN` 待处理、`ADOPTED` 已采纳、`PENDING_CONFIRM` 待确认、`IGNORED` 已忽略、`RESOLVED` 已解决。新建问题初始为 `OPEN`。
- 前端处理问题后调用保存问题接口，只更新处理状态、确认答复 `confirmAnswer` 与处理人/处理时间，不改问题正文。将状态改回 `OPEN` 时 `confirmAnswer`、`handledUserId`、`handledTime` 会被清空。
- 采纳改写只在本地需求表单中回填，评审接口不会修改需求。建议前端将 `suggestedText` 应用到当前编辑中的需求标题或描述，用户确认后调用现有需求更新接口（`POST /api/qa/requirement/update`）保存；需要的话再调用保存问题接口把对应问题标为 `ADOPTED` 或 `RESOLVED`。
- 重评对比以模型本轮返回的 `previousFindingId` 与上一轮 `findingId` 匹配：本轮问题匹配到上一轮标识的归入 `continuingFindings`；未匹配的归入 `newFindings`；上一轮存在但本轮未再匹配的归入 `notDetectedFindings`，页面文案使用「本轮未再检出」，仅表示本轮模型未再次输出该问题，不代表问题已修复或自动销项，是否销项以问题处理状态为准。上一轮问题及其处理状态仍保留在上一轮记录中。

### SSE 事件协议

发起评审成功时返回 `text/event-stream;charset=UTF-8`，响应头包含 `Cache-Control: no-cache, no-transform`、`X-Accel-Buffering: no`。所有帧采用标准命名事件 `event: <名称>` + `data: <载荷>`，帧之间以空行分隔；不下发 `[DONE]` 哨兵，不发心跳注释行；终态事件为 `result`、`error` 或 `stopped`，发送终态事件后服务端关闭流。前端需同时处理「流正常关闭但未收到任何终态事件」的情况，提示评审中断并重新拉取详情。

| 事件 | 出现场景 | data 载荷 | 说明 |
|---|---|---|---|
| `record` | 发起评审流开始时 | JSON 对象 `{ "reviewNo": "rr_..." }` | 新建评审记录编号，前端从这里拿到 `reviewNo` 并保存，后续重连、停止、详情、保存问题、删除都使用它 |
| `stage` | 流开始时与重连无活跃流时 | JSON 对象 `{ "stage": "REVIEW" }` | 标识当前为需求评审阶段 |
| `delta` | 模型流式输出期间 | **JSON 字符串**（带双引号的转义字符串，例如 `"{\"findings\":["`） | 模型原始输出文本增量，不是结构化对象；前端需 `JSON.parse(data)` 得到文本后追加展示。解析失败重试时 `delta` 会连续包含多次模型输出，最终数据以 `result` 或详情接口为准 |
| `result` | 评审成功或重连无活跃流时 | JSON 对象，完整评审详情（结构同查询评审详情 `data`） | 终态事件。包含最新状态、问题列表、统计数量、`requirementChanged`、`comparison`、`activeStream` 等；前端用其整体刷新页面状态 |
| `error` | 评审失败 | 纯文本字符串，不是 JSON（如 `模型调用超时`、`模型输出缺少 findings`、`问题描述不能为空`、`需求评审失败，请稍后重试`） | 终态事件。不要对 data 做 `JSON.parse`；失败后记录状态已落为 `FAILED`，前端可刷新详情获取 `lastError` |
| `stopped` | 停止完成后 | 纯文本字符串 `已停止评审` | 终态事件。记录状态已落为 `STOPPED`，`lastError` 为「已停止评审」 |

事件示例：

```text
event:record
data:{"reviewNo":"rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e"}

event:stage
data:{"stage":"REVIEW"}

event:delta
data:"{\"findings\":[{\"category\":\"信息缺失\","

event:result
data:{"reviewNo":"rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e","requirementId":8,"status":"COMPLETED","statusLabel":"已完成","requirementChanged":false,"blockerCount":0,"majorCount":1,"minorCount":0,"totalCount":1,"openCount":1,"previousReviewId":null,"lastError":null,"createUserId":7,"createTime":"2026-12-17 10:30:00","updateTime":"2026-12-17 10:30:08","activeStream":false,"inputSnapshot":{"requirement":{"id":8,"reqCode":"REQ-001","title":"登录需求","description":"支持账号密码登录","priority":"P1","version":1},"relatedRequirements":[],"knowledge":[],"requirementFingerprint":"4f9d...","capturedAt":"2026-12-17T02:30:00.123Z"},"findings":[{"findingId":"rf_1a2b3c4d5e6f7a8b","category":"信息缺失","severity":"MAJOR","field":"description","quote":"支持账号密码登录","description":"未说明密码错误时的提示文案","risk":"开发实现和测试预期不一致","suggestionType":"CONFIRM","suggestedText":null,"question":"密码错误时的提示文案是什么？","sourceRefs":["登录需求"],"status":"OPEN","confirmAnswer":null,"handledUserId":null,"handledTime":null,"previousFindingId":null}],"previousReviewNo":null,"comparison":null}
```

流重连：用 `GET /api/qa/ai/requirement-review/stream?reviewNo=...`。有活跃流时后端从内存缓冲从头回放本次评审已下发的事件，再接续实时事件；前端需按事件幂等处理，不能重复追加文本，最终以 `result` 或详情为准。没有活跃流时直接返回 `stage` 与 `result`（最新评审详情）后关闭。重连恢复建议：

- 页面刷新或断线恢复建议先调用查询评审详情；若 `activeStream=true` 再调用流重连接口恢复实时事件，或直接通过详情接口轮询。
- 详情 `activeStream=true` 且 `status=RUNNING` 时保持评审中态；`activeStream=false` 时按 `status` 展示稳定态，问题列表以详情中已保存的 `findings` 为准。

## 数据结构

### 评审详情

查询评审详情、保存问题接口返回的 `data`，以及未删除评审的 SSE `result` 载荷结构一致：

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `reviewNo` | string | 评审编号，服务端生成，格式 `rr_<32 位十六进制>`，全局唯一 |
| `requirementId` | number | 评审关联的需求 ID |
| `status` | string | `RUNNING` / `COMPLETED` / `STOPPED` / `FAILED` |
| `statusLabel` | string | 状态中文标签：评审中 / 已完成 / 已停止 / 评审失败 |
| `requirementChanged` | boolean | 当前需求内容是否已与评审快照不一致（含需求被删除或移出项目） |
| `blockerCount` | number | 严重级为 `BLOCKER` 的问题数量 |
| `majorCount` | number | 严重级为 `MAJOR` 的问题数量 |
| `minorCount` | number | 严重级为 `MINOR` 的问题数量 |
| `totalCount` | number | 问题总数，等于 `findings` 长度 |
| `openCount` | number | 处理状态为 `OPEN` 的问题数量 |
| `previousReviewId` | number/null | 上一轮用于对比的评审记录自增 ID；无上一轮时为 `null` |
| `lastError` | string/null | 最近一次失败、停止或中断原因；成功后为 `null`，可能为「已停止评审」「上次评审已中断」或模型错误文本 |
| `createUserId` | number/null | 发起评审的用户 ID |
| `createTime` | string | 创建时间 `yyyy-MM-dd HH:mm:ss` |
| `updateTime` | string | 最近更新时间 `yyyy-MM-dd HH:mm:ss` |
| `activeStream` | boolean | 服务端当前是否存在活跃评审流；评审中时可据此决定是否恢复流 |
| `inputSnapshot` | object | 发起评审时固定的需求快照，结构见下 |
| `findings` | array | 问题列表，元素为问题结构；无问题时为 `[]` |
| `previousReviewNo` | string/null | 上一轮评审编号；上一轮不存在或已删除时为 `null` |
| `comparison` | object/null | 与上一轮的重评对比；无上一轮或上一轮已删除时为 `null` |

### 评审记录列表摘要

查询评审记录列表接口返回的数组元素结构：

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `reviewNo` | string | 评审编号 |
| `requirementId` | number | 需求 ID |
| `status` | string | `RUNNING` / `COMPLETED` / `STOPPED` / `FAILED` |
| `statusLabel` | string | 状态中文标签 |
| `requirementChanged` | boolean | 当前需求是否已与评审快照不一致 |
| `blockerCount` | number | `BLOCKER` 问题数量 |
| `majorCount` | number | `MAJOR` 问题数量 |
| `minorCount` | number | `MINOR` 问题数量 |
| `totalCount` | number | 问题总数 |
| `openCount` | number | 待处理（`OPEN`）问题数量 |
| `previousReviewId` | number/null | 上一轮对比评审记录 ID |
| `lastError` | string/null | 最近失败、停止、中断原因 |
| `createUserId` | number/null | 发起人用户 ID |
| `createTime` | string | 创建时间 `yyyy-MM-dd HH:mm:ss` |
| `updateTime` | string | 最近更新时间 `yyyy-MM-dd HH:mm:ss` |
| `activeStream` | boolean | 是否存在活跃评审流 |

### 问题项（`RequirementReviewFinding`）

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `findingId` | string | 问题标识，形如 `rf_<16 位十六进制>`；服务端生成，保存处理结果时使用 |
| `category` | string | 问题分类：信息缺失 / 表述歧义 / 规则冲突 / 边界异常 / 验收标准不可验证 / 术语不清 / 一致性问题 / 其他；模型未返回时默认「其他」 |
| `severity` | string | 严重级：`BLOCKER` 阻断 / `MAJOR` 重要 / `MINOR` 提示；模型未返回或取值不在范围时归一为 `MAJOR` |
| `field` | string | 问题所在字段：`title` 或 `description`；未返回时默认 `description` |
| `quote` | string | 需求原文引用；无法引用原文时为空字符串 `""` |
| `description` | string | 问题说明，必填 |
| `risk` | string | 风险或影响说明；未返回时为空字符串 `""` |
| `suggestionType` | string | 处理方式：`REWRITE` 建议改写 / `CONFIRM` 需确认；模型未返回或取值不在范围时默认 `CONFIRM` |
| `suggestedText` | string/null | 建议改写后的文本；`REWRITE` 但未返回该字段时服务端会降级为 `CONFIRM`；`CONFIRM` 时通常为 `null` |
| `question` | string/null | 需要向产品确认的问题；可为 `null` |
| `sourceRefs` | string[] | 依据的关联需求或知识库片段标题，已去重去空白；无依据时为 `[]` |
| `status` | string | 处理状态：`OPEN` / `ADOPTED` / `PENDING_CONFIRM` / `IGNORED` / `RESOLVED`；新建为 `OPEN` |
| `confirmAnswer` | string/null | 确认答复；由保存问题接口写入，状态为 `OPEN` 时为 `null` |
| `handledUserId` | number/null | 最近处理人用户 ID；状态为 `OPEN` 时为 `null` |
| `handledTime` | string/null | 最近处理时间 `yyyy-MM-dd HH:mm:ss`；状态为 `OPEN` 时为 `null` |
| `previousFindingId` | string/null | 本轮问题对应上一轮的问题标识；仅当模型返回且能匹配上一轮问题时保留，否则为 `null` |

### 重评对比（`comparison`）

| 字段 | 类型 | 业务含义 |
|---|---|---|
| `previousReviewNo` | string | 上一轮评审编号 |
| `newFindings` | array | 本轮新发现的问题（`previousFindingId` 未匹配上一轮） |
| `continuingFindings` | array | 上一轮已存在且本轮仍存在的问题（`previousFindingId` 匹配上一轮） |
| `notDetectedFindings` | array | 上一轮存在但本轮未再匹配的问题（元素为上一轮问题结构，处理状态为上一轮记录中的状态）；页面文案使用「本轮未再检出」，不展示「已解决」等自动销项口径 |

### 需求快照（`inputSnapshot`）

| 字段 | 类型 | 业务含义 |
|---|---|---|
| `requirement` | object | 发起评审时的主需求：`id`、`reqCode`、`title`、`description`、`priority`、`version` |
| `relatedRequirements` | array | 关联需求列表：父需求最多 1 条、子需求最多 10 条，元素包含 `id`、`reqCode`、`title`、`description`、`priority`、`version`、`relation`（`PARENT` 父需求 / `CHILD` 子需求） |
| `knowledge` | array | 知识库命中片段，最多 5 条；元素包含 `chunkId`、`docId`、`title`、`docType`、`chunkIndex`、`chunkText`、`similarity`；无命中或检索异常时为 `[]` |
| `requirementFingerprint` | string | 需求内容指纹（`title + description + priority` 的 SHA-256 十六进制串） |
| `capturedAt` | string | 快照采集时间，UTC ISO-8601 字符串 |

## 发起需求评审

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/requirement-review/stream` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json（请求体不可为空） |
| 响应媒体类型 | `text/event-stream`（流前校验失败时为 application/json 统一响应） |

### 接口用途

以指定需求创建一条新的评审记录，固定需求快照，异步调用模型流式输出评审问题和处理建议。成功后记录状态先为 `RUNNING`，模型返回合法问题列表后变为 `COMPLETED`；无问题时 `findings` 为 `[]`，同样视为成功完成。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `requirementId` | number（Body） | 是 | 需求 ID；需求需存在、属于当前项目，且标题与描述不能同时为空 |

### 请求示例

```http
POST /api/qa/ai/requirement-review/stream HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

{
  "requirementId": 8
}
```

### 响应说明

成功时返回 SSE 流，事件按发生顺序为：

- `record`：`{ "reviewNo": "rr_..." }`，前端据此保存本次评审编号；
- `stage`：`{ "stage": "REVIEW" }`；
- `delta`：模型原始输出文本增量，`data` 为 JSON 字符串，需要 `JSON.parse` 得到文本；
- 终态 `result`：完整评审详情，此时 `status=COMPLETED`、`findings` 为模型返回的问题列表、`lastError=null`；
- 终态 `error`：纯文本失败原因；记录状态为 `FAILED`，`lastError` 为该失败原因；
- 终态 `stopped`：纯文本「已停止评审」；记录状态为 `STOPPED`，`lastError="已停止评审"`。

模型输出格式解析失败时服务端会自动重试一次（最多调用模型两次），两次都失败才下发 `error`；模型调用超过 5 分钟会以「模型调用超时」失败。

### 成功响应示例

```text
event:record
data:{"reviewNo":"rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e"}

event:stage
data:{"stage":"REVIEW"}

event:delta
data:"{\"findings\":[{\"category\":\"信息缺失\",\"severity\":\"MAJOR\",\"field\":\"description\",\"quote\":\"支持账号密码登录\",\"description\":\"未说明密码错误时的提示文案\",\"risk\":\"开发实现和测试预期不一致\",\"suggestionType\":\"CONFIRM\",\"question\":\"密码错误时的提示文案是什么？\",\"sourceRefs\":[\"登录需求\"]}]}"

event:result
data:{"reviewNo":"rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e","requirementId":8,"status":"COMPLETED","statusLabel":"已完成","requirementChanged":false,"blockerCount":0,"majorCount":1,"minorCount":0,"totalCount":1,"openCount":1,"previousReviewId":null,"lastError":null,"createUserId":7,"createTime":"2026-12-17 10:30:00","updateTime":"2026-12-17 10:30:08","activeStream":false,"inputSnapshot":{"requirement":{"id":8,"reqCode":"REQ-001","title":"登录需求","description":"支持账号密码登录","priority":"P1","version":1},"relatedRequirements":[],"knowledge":[],"requirementFingerprint":"4f9d...","capturedAt":"2026-12-17T02:30:00.123Z"},"findings":[{"findingId":"rf_1a2b3c4d5e6f7a8b","category":"信息缺失","severity":"MAJOR","field":"description","quote":"支持账号密码登录","description":"未说明密码错误时的提示文案","risk":"开发实现和测试预期不一致","suggestionType":"CONFIRM","suggestedText":null,"question":"密码错误时的提示文案是什么？","sourceRefs":["登录需求"],"status":"OPEN","confirmAnswer":null,"handledUserId":null,"handledTime":null,"previousFindingId":null}],"previousReviewNo":null,"comparison":null}
```

### 错误场景

**流前校验失败（普通 JSON 响应）：**

| code | 场景 |
|---:|---|
| 500 | 缺少 `X-Project-Id`（`缺少项目上下文`） |
| 500 | 请求体缺失（`缺少请求参数`） |
| 500 | 未传 `requirementId`（`requirementId 不能为空`） |
| 500 | 需求不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 需求标题和描述均为空（`需求内容为空，无法发起评审`） |
| 500 | 该需求已有进行中的评审（`该需求正在评审中`） |
| 500 | 未配置或无法解析当前项目的 CHAT 模型（由 AI 配置服务抛出业务错误） |

**流内失败（SSE `error` 事件）：**

| 场景 | 典型 data 文案 |
|---:|---|
| 模型调用异常 | 模型服务返回的错误文本，或兜底 `需求评审失败，请稍后重试` |
| 模型调用超过 5 分钟 | `模型调用超时` |
| 模型输出不是合法 JSON / 缺少字段 | `模型输出格式不正确`、`模型输出缺少 findings`、`问题描述不能为空`、`模型输出为空`、`模型输出不是合法 JSON` 等解析文案 |
| 异步更新时评审状态被并发改变 | `评审状态已变化，请刷新后重试` |

### 业务限制与待确认

- 发起评审时先校验模型配置与需求状态，再插入评审记录；模型配置失败不会创建记录。记录创建后异步执行评审，失败或停止时记录仍保留，可在历史列表中看到 `FAILED`/`STOPPED` 记录或删除。
- 同一需求同时只允许一场 `RUNNING` 评审；已有进行中评审时返回「该需求正在评审中」，前端应提示等待或先停止当前评审。
- 每次发起都会生成新的 `reviewNo` 并保留历史记录；不会覆盖或修改旧评审记录。
- 发起评审不检查旧记录的 `requirementChanged`，始终按当前需求内容构建新快照。
- 客户端断开连接不会终止后台评审；如需停止调用停止接口。
- 模型输出中每条问题缺少 `description` 时整次输出视为解析失败并触发重试；重试后仍失败才落为 `FAILED`。

## 流式重连或查询评审进度

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | GET |
| 请求路径 | `/api/qa/ai/requirement-review/stream` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无 |
| 响应媒体类型 | `text/event-stream` |

### 接口用途

用于评审页面刷新、断线后恢复实时事件，或直接获取最新评审详情。有活跃流时回放本次评审的事件缓冲并接续实时事件；没有活跃流时返回当前阶段和最新详情后关闭。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `reviewNo` | string（Query） | 是 | 评审编号；记录需存在、未删除且属于当前项目 |

### 请求示例

```http
GET /api/qa/ai/requirement-review/stream?reviewNo=rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

- 存在活跃流：从内存缓冲回放本次评审已下发的事件（可能包含此前已收到过的 `record`、`stage`、`delta` 等），再接续实时事件，最终仍以 `result`、`error` 或 `stopped` 结束。
- 不存在活跃流：依次返回 `stage` 与 `result` 两条事件后关闭；`result` 为最新评审详情。
- 记录状态为 `RUNNING` 但活跃流不存在时，读取前会自动把记录改为 `FAILED`，`lastError="上次评审已中断"`，随后 `result` 中状态为 `FAILED`。

### 成功响应示例

```text
event:stage
data:{"stage":"REVIEW"}

event:result
data:{"reviewNo":"rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e","requirementId":8,"status":"COMPLETED","statusLabel":"已完成","requirementChanged":false,"blockerCount":0,"majorCount":1,"minorCount":0,"totalCount":1,"openCount":1,"previousReviewId":null,"lastError":null,"createUserId":7,"createTime":"2026-12-17 10:30:00","updateTime":"2026-12-17 10:30:08","activeStream":false,"inputSnapshot":{},"findings":[],"previousReviewNo":null,"comparison":null}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少 `X-Project-Id`（`缺少项目上下文`） |
| 500 | `reviewNo` 为空或纯空白（`reviewNo 不能为空`） |
| 500 | 记录不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |

### 业务限制与待确认

- 回放事件可能包含已经展示过的内容，前端需按事件幂等处理，不能简单重复追加 `delta`；最终数据以 `result` 或详情接口为准。
- 无活跃流时仍返回两条 SSE 事件后关闭，不会改走 JSON 响应。
- 建议页面刷新先调用查询评审详情：`activeStream=true` 再决定是否调用本接口恢复流，或直接轮询详情。

## 停止评审

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/requirement-review/stop` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无（无请求体） |
| 响应媒体类型 | application/json |

### 接口用途

请求停止进行中的评审。接口返回成功只代表已发出停止信号，后台线程完成收尾后下发 `stopped` 事件并把状态落为 `STOPPED`；无活跃流时幂等返回成功。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `reviewNo` | string（Query） | 是 | 评审编号；记录需存在、未删除且属于当前项目 |

### 请求示例

```http
POST /api/qa/ai/requirement-review/stop?reviewNo=rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

成功时 `code=200`、`msg=ok`、`data=null`。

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
| 500 | 缺少 `X-Project-Id`（`缺少项目上下文`） |
| 500 | `reviewNo` 为空或纯空白（`reviewNo 不能为空`） |
| 500 | 记录不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |

### 业务限制与待确认

- 有活跃流时立即返回成功并发送停止信号，实际状态更新与 `stopped` 事件稍后由后台线程完成；前端应以 `stopped` 事件或重新查询详情的结果为准。
- 无活跃流时：已完成、已停止、已失败记录原样返回成功；状态仍为 `RUNNING` 的失联记录会被标记为 `FAILED`，`lastError="上次评审已中断"`，而不是 `STOPPED`。
- 停止后已产生的问题不会保存，记录 `findings` 保持 `[]`；如需重新评审再调用发起接口创建新记录。

## 查询评审记录列表

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | GET |
| 请求路径 | `/api/qa/ai/requirement-review/records` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无 |
| 响应媒体类型 | application/json |

### 接口用途

查询当前项目下评审记录列表，可按需求筛选；按创建时间倒序返回最新 50 条，用于展示某个需求的历史评审记录或项目级评审列表。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `requirementId` | number（Query） | 否 | 需求 ID；传入时只返回该需求的评审记录，不传返回当前项目下全部评审记录 |

### 请求示例

```http
GET /api/qa/ai/requirement-review/records?requirementId=8 HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

成功时 `data` 为评审记录摘要数组，元素结构见「评审记录列表摘要」。已删除记录不返回；状态为 `RUNNING` 但没有活跃流的记录会先被标记为 `FAILED`（`lastError="上次评审已中断"`）再返回。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "reviewNo": "rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
      "requirementId": 8,
      "status": "COMPLETED",
      "statusLabel": "已完成",
      "requirementChanged": false,
      "blockerCount": 0,
      "majorCount": 1,
      "minorCount": 0,
      "totalCount": 1,
      "openCount": 1,
      "previousReviewId": null,
      "lastError": null,
      "createUserId": 7,
      "createTime": "2026-12-17 10:30:00",
      "updateTime": "2026-12-17 10:30:08",
      "activeStream": false
    }
  ]
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少 `X-Project-Id`（`缺少项目上下文`） |

### 业务限制与待确认

- 列表固定最多返回最近 50 条，不提供分页参数；按 `create_time` 倒序、同时间按 `id` 倒序。
- 列表只返回摘要，不包含 `inputSnapshot`、`findings`、`comparison`；需要问题明细和对比信息时调用查询评审详情。
- `requirementChanged` 为实时计算值，需求修改后所有未删除旧记录都会显示为基于旧版本。

## 查询评审详情

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | GET |
| 请求路径 | `/api/qa/ai/requirement-review/record/{reviewNo}` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无 |
| 响应媒体类型 | application/json |

### 接口用途

查询单次评审的完整详情，包括评审快照、问题列表、统计数量和与上一轮评审的新增/仍存在/本轮未再检出对比。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `reviewNo` | string（Path） | 是 | 评审编号；记录需存在、未删除且属于当前项目 |

### 请求示例

```http
GET /api/qa/ai/requirement-review/record/rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

成功时 `data` 为评审详情，结构见「评审详情」及「问题项」「重评对比」「需求快照」。状态为 `RUNNING` 但没有活跃流时会先标记为 `FAILED`（`lastError="上次评审已中断"`）再返回。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "reviewNo": "rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
    "requirementId": 8,
    "status": "COMPLETED",
    "statusLabel": "已完成",
    "requirementChanged": false,
    "blockerCount": 0,
    "majorCount": 1,
    "minorCount": 0,
    "totalCount": 1,
    "openCount": 1,
    "previousReviewId": 5,
    "lastError": null,
    "createUserId": 7,
    "createTime": "2026-12-17 10:30:00",
    "updateTime": "2026-12-17 10:30:08",
    "activeStream": false,
    "inputSnapshot": {
      "requirement": {
        "id": 8,
        "reqCode": "REQ-001",
        "title": "登录需求",
        "description": "支持账号密码登录",
        "priority": "P1",
        "version": 1
      },
      "relatedRequirements": [],
      "knowledge": [],
      "requirementFingerprint": "4f9d...",
      "capturedAt": "2026-12-17T02:30:00.123Z"
    },
    "findings": [
      {
        "findingId": "rf_1a2b3c4d5e6f7a8b",
        "category": "信息缺失",
        "severity": "MAJOR",
        "field": "description",
        "quote": "支持账号密码登录",
        "description": "未说明密码错误时的提示文案",
        "risk": "开发实现和测试预期不一致",
        "suggestionType": "CONFIRM",
        "suggestedText": null,
        "question": "密码错误时的提示文案是什么？",
        "sourceRefs": ["登录需求"],
        "status": "ADOPTED",
        "confirmAnswer": "提示账号或密码错误",
        "handledUserId": 7,
        "handledTime": "2026-12-17 10:35:00",
        "previousFindingId": "rf_prev_1"
      }
    ],
    "previousReviewNo": "rr_old123",
    "comparison": {
      "previousReviewNo": "rr_old123",
      "newFindings": [],
      "continuingFindings": [
        {
          "findingId": "rf_1a2b3c4d5e6f7a8b",
          "category": "信息缺失",
          "severity": "MAJOR",
          "field": "description",
          "quote": "支持账号密码登录",
          "description": "未说明密码错误时的提示文案",
          "risk": "开发实现和测试预期不一致",
          "suggestionType": "CONFIRM",
          "suggestedText": null,
          "question": "密码错误时的提示文案是什么？",
          "sourceRefs": ["登录需求"],
          "status": "ADOPTED",
          "confirmAnswer": "提示账号或密码错误",
          "handledUserId": 7,
          "handledTime": "2026-12-17 10:35:00",
          "previousFindingId": "rf_prev_1"
        }
      ],
      "notDetectedFindings": []
    }
  }
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少 `X-Project-Id`（`缺少项目上下文`） |
| 500 | `reviewNo` 为空或纯空白（`reviewNo 不能为空`） |
| 500 | 记录不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |

### 业务限制与待确认

- `previousReviewNo` 与 `comparison` 仅在 `previousReviewId` 指向的上一轮记录存在且未删除时返回，否则为 `null`。
- 对比结果完全依据当前问题中的 `previousFindingId` 是否命中上一轮问题的 `findingId` 计算；若模型未返回或返回错误的 `previousFindingId`，同一问题可能显示为新增，同时上一轮对应问题归入「本轮未再检出」，不能据此认定该问题已修复或销项。
- 评审进行中（`RUNNING` 且 `activeStream=true`）查询详情时 `findings` 通常为空数组，问题要等 `result` 后才有值；实时进度以前端 SSE `delta` 为准。

## 保存问题处理结果

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | PUT |
| 请求路径 | `/api/qa/ai/requirement-review/record/{reviewNo}/findings` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json（请求体为问题处理项数组，不可为空） |
| 响应媒体类型 | application/json |

### 接口用途

保存用户对评审问题的处理状态与确认答复。接口只更新提交了 `findingId` 的问题的处理字段，不修改问题分类、严重级、描述、建议文本等模型生成内容；成功后返回最新评审详情。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `reviewNo` | string（Path） | 是 | 评审编号；记录需存在、未删除且属于当前项目 |
| `[].findingId` | string（Body 数组元素） | 是 | 要处理的问题标识；必须在当前评审的 `findings` 中存在，同一次请求内不可重复 |
| `[].status` | string（Body 数组元素） | 是 | 处理状态：`OPEN` / `ADOPTED` / `PENDING_CONFIRM` / `IGNORED` / `RESOLVED`，大小写不敏感，服务端保存为大写；其他取值报错 |
| `[].confirmAnswer` | string（Body 数组元素） | 否 | 确认答复；仅当 `status` 不是 `OPEN` 时保存，空白字符串保存为 `null`；`status=OPEN` 时忽略并清空 |

请求示例：

```http
PUT /api/qa/ai/requirement-review/record/rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e/findings HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

[
  {
    "findingId": "rf_1a2b3c4d5e6f7a8b",
    "status": "PENDING_CONFIRM",
    "confirmAnswer": ""
  },
  {
    "findingId": "rf_2b3c4d5e6f7a8b9c",
    "status": "ADOPTED",
    "confirmAnswer": "已按建议补充提示文案"
  }
]
```

### 响应说明

成功时 `data` 为保存后的完整评审详情，结构同查询评审详情。`findings` 中目标问题的 `status`、`confirmAnswer` 及处理字段已更新：
- `status=OPEN`：`confirmAnswer`、`handledUserId`、`handledTime` 置为 `null`；
- `status` 为其他四种：`confirmAnswer` 取提交值（空白为 `null`），`handledUserId` 为当前登录用户 ID，`handledTime` 为本次保存时间；
- 未在请求数组中出现的其他问题保持不变，新增/删除问题列表不支持通过本接口完成。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "reviewNo": "rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
    "requirementId": 8,
    "status": "COMPLETED",
    "statusLabel": "已完成",
    "requirementChanged": false,
    "blockerCount": 0,
    "majorCount": 1,
    "minorCount": 0,
    "totalCount": 1,
    "openCount": 0,
    "previousReviewId": null,
    "lastError": null,
    "createUserId": 7,
    "createTime": "2026-12-17 10:30:00",
    "updateTime": "2026-12-17 10:36:00",
    "activeStream": false,
    "inputSnapshot": {},
    "findings": [
      {
        "findingId": "rf_1a2b3c4d5e6f7a8b",
        "category": "信息缺失",
        "severity": "MAJOR",
        "field": "description",
        "quote": "支持账号密码登录",
        "description": "未说明密码错误时的提示文案",
        "risk": "开发实现和测试预期不一致",
        "suggestionType": "CONFIRM",
        "suggestedText": null,
        "question": "密码错误时的提示文案是什么？",
        "sourceRefs": ["登录需求"],
        "status": "ADOPTED",
        "confirmAnswer": "已按建议补充提示文案",
        "handledUserId": 7,
        "handledTime": "2026-12-17 10:36:00",
        "previousFindingId": null
      }
    ],
    "previousReviewNo": null,
    "comparison": null
  }
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少 `X-Project-Id`（`缺少项目上下文`） |
| 500 | 记录不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 评审处于 `RUNNING` 或存在活跃流（`评审进行中，无法处理问题`） |
| 500 | 请求体缺失、空数组或所有元素均为 `null`（`问题处理列表不能为空`） |
| 500 | 某项缺少 `findingId`（`findingId 不能为空`） |
| 500 | 同一请求内 `findingId` 重复（`问题标识重复`） |
| 500 | `findingId` 在当前评审问题中不存在（`问题不存在或已失效，请刷新后重试`） |
| 500 | `status` 缺失或不在允许取值内（`问题处理状态不合法`） |
| 500 | 保存时记录被并发修改（`评审记录已变化，请刷新后重试`） |

### 业务限制与待确认

- 只有评审不在进行中（非 `RUNNING` 且无活跃流）时才能保存；`COMPLETED`、`STOPPED`、`FAILED` 记录都可调用，但后两种通常没有可处理的问题。
- 状态之间没有固定流转顺序限制，可在允许的五个状态间任意切换；前端可按交互需要把「采纳改写」置为 `ADOPTED`、把「已确认」置为 `PENDING_CONFIRM`/`RESOLVED`、把「忽略」置为 `IGNORED`。
- 本接口不会修改需求实体，也不会自动把问题标记为已应用；需求修改需前端调用现有需求更新接口完成。
- 保存成功后返回完整详情，前端可直接用返回的 `data` 替换本地详情，无需额外再请求详情接口。

## 删除评审记录

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | DELETE |
| 请求路径 | `/api/qa/ai/requirement-review/record/{reviewNo}` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无（无请求体） |
| 响应媒体类型 | application/json |

### 接口用途

逻辑删除单条评审记录。记录状态不限（`RUNNING`、`COMPLETED`、`STOPPED`、`FAILED` 均可删除）；删除进行中的记录时会同时请求停止当前活跃评审。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `reviewNo` | string（Path） | 是 | 评审编号；记录需存在、未删除且属于当前项目 |

### 请求示例

```http
DELETE /api/qa/ai/requirement-review/record/rr_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

成功时 `code=200`、`msg=ok`、`data=null`。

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
| 500 | 缺少 `X-Project-Id`（`缺少项目上下文`） |
| 500 | `reviewNo` 为空或纯空白（`reviewNo 不能为空`） |
| 500 | 记录不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 删除时记录被并发修改（`评审记录已变化，请刷新后重试`） |

### 业务限制与待确认

- 删除为逻辑删除，只记录 `is_deleted=1` 与 `deleted_at`，不物理删除数据；删除后列表、详情、重连、停止、保存问题均返回「数据不存在」，也无法再触发基于该记录的对比。
- 删除不会修改需求内容，也不会影响该需求下其他评审记录。
- 若存在活跃评审流，删除请求会先发出停止信号；后台线程收尾时已无法更新被删除记录，前端无需等待其事件，删除成功后重新拉取列表即可。

## 待确认事项

- 前端 SSE 封装需支持 `delta` 的 JSON 字符串解析、终态事件（`result`/`error`/`stopped`）判定，以及流关闭但未收到终态时的兜底提示与详情刷新。
- 问题卡片上「应用建议改写」与「保存处理状态」是两个动作：沿用本地需求表单修改并调用现有需求更新接口；是否在需求保存成功后自动调用保存问题接口更新状态，需要产品确认。
- 历史记录列表的默认筛选口径（只展示当前需求记录、是否默认隐藏已删除记录、是否需要按状态筛选）需要产品确认；后端已提供按 `requirementId` 过滤，已删除记录固定不返回。
