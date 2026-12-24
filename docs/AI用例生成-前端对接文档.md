# AI 用例生成前端对接文档

- 状态：implemented（待联调）

> 实施状态（2026-12-17）：AI 根据需求生成功能测试用例后端已实现，共 11 个接口。服务后端 context-path 为 `/api`，本文路径均已带 `/api` 前缀。任务记录表为 `ai_casegen_record`，存量库需先执行 `backEnd/sql/2026-12-17-ai-casegen.sql`。字段、状态流转与错误文案以当前后端代码为准；SQL 脚本真库执行、JSONB 读写、真实模型调用与前端联调尚未实跑，联调发现不一致以当前后端实现为准。

> 范围说明：本模块面向拥有 `qa:ai:use` 权限的项目内用户，按 `X-Project-Id` 隔离项目数据；采纳正式用例另需 `qa:testcase:create` 权限。流程固定为「生成测试点 → 编辑并确认测试点 → 按已确认测试点生成用例草稿 → 编辑/选择采纳正式用例」四个阶段，阶段推进只由确认测试点和采纳接口触发，模型调用和草稿保存不推进阶段。任务创建时固定需求快照，需求后续修改不会自动改写旧任务；关键推进操作会校验需求是否变化并要求显式确认。

> 旧 mock 接口差异：旧 `frontEnd/src/api/MyApi/aiCase.ts` 中的 `/generate`、`/append`、`/regenerate`、`/req-summary/{reqId}`、`/auditCoverage`、`/archive`、`/deleteRecord` 均未实现，不要继续调用；旧 `/adopt` 的 `items` 草稿数组请求体已改为 `draftIds` 草稿 ID 数组。事件 `thinking`、`restore`、`dimensions`、`round_start`、`round_done`、`audit`、`review`、`refine`、`tool`、`expired` 也不再下发，SSE 事件以本文「SSE 事件协议」为准。

## 接口清单

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 生成或调整测试点 | `POST /api/qa/ai/case/points/stream` | `qa:ai:use` | `text/event-stream` |
| 保存测试点草稿 | `PUT /api/qa/ai/case/record/{recordNo}/testPoints` | `qa:ai:use` | application/json |
| 确认测试点 | `POST /api/qa/ai/case/record/{recordNo}/testPoints/confirm` | `qa:ai:use` | application/json |
| 生成或调整用例草稿 | `POST /api/qa/ai/case/cases/stream` | `qa:ai:use` | `text/event-stream` |
| 保存用例草稿 | `PUT /api/qa/ai/case/record/{recordNo}/drafts` | `qa:ai:use` | application/json |
| 停止生成 | `POST /api/qa/ai/case/stop` | `qa:ai:use` | application/json |
| 流式重连或查询阶段结果 | `GET /api/qa/ai/case/stream` | `qa:ai:use` | `text/event-stream` |
| 查询任务详情 | `GET /api/qa/ai/case/record/{recordNo}` | `qa:ai:use` | application/json |
| 查询任务列表 | `GET /api/qa/ai/case/records` | `qa:ai:use` | application/json |
| 采纳用例草稿 | `POST /api/qa/ai/case/adopt` | `qa:ai:use` + `qa:testcase:create`（同时满足） | application/json |
| 删除任务 | `DELETE /api/qa/ai/case/record/{recordNo}` | `qa:ai:use` | application/json |

## 共同约定

**响应外壳与错误码**：除 SSE 接口成功响应为 `text/event-stream` 外，其余接口响应媒体类型为 `application/json`，统一外壳 `{ code, msg, data }`。以响应体 `code` 判断结果，HTTP 状态不承载业务语义（业务失败 HTTP 状态仍为 200，以 body 的 `code`/`msg` 判断）。

| code | 含义 | 说明 |
|---:|---|---|
| `200` | 成功 | `msg` 为 `ok` |
| `403` | 无权限 | `msg` 固定为 `无权执行该操作`，不透出内部权限编码 |
| `11011` | 未登录 / 登录失效 | 按 Sa-Token 未登录异常码返回，前端按登录失效处理 |
| `500` | 业务失败 | 参数校验、业务校验或模型调用失败，`msg` 为可直接展示的中文文案 |

所有接口均需登录并校验权限：未登录返回 `11011`，无权限返回 `403`；各接口「错误场景」表不再重复列出这两类通用错误。失败时 `data` 为 `null`。

**SSE 流前校验失败**：SSE 接口在流开始前的参数或状态校验失败时不返回事件流，而是返回普通统一 JSON。前端发起请求后先按响应 `Content-Type` 判断：`text/event-stream` 走 SSE 解析，否则按普通 JSON 读取 `code`/`msg` 并提示。

**请求头**：

| Header | 必填 | 含义、默认值与约束 |
|---|---|---|
| `Authorization` | 是 | 登录接口返回的 token 原值，不加 `Bearer ` 前缀 |
| `X-Team-Id` | 建议必带 | 当前团队 ID，供权限上下文与模型用量记录解析 |
| `X-Project-Id` | 是 | 当前项目 ID。本模块所有接口均按该头确定任务、需求、任务列表的项目范围；缺失返回 `500`「缺少项目上下文」 |

**ID 与时间类型**：`requirementId`、用户 ID、`caseId` 等为整数（`number`）；`recordNo`、`tpId`、`draftId` 均为字符串，禁止转成数值；任务详情中的普通时间字段（`createTime`、`updateTime`、`pointsConfirmTime`、`adoptTime`）格式为 `yyyy-MM-dd HH:mm:ss`；`inputSnapshot.capturedAt` 为 UTC ISO-8601 字符串（形如 `2026-12-17T02:30:00.123Z`）。

**权限口径**：全部接口要求 `qa:ai:use`；采纳用例草稿同时要求 `qa:ai:use` 与 `qa:testcase:create`。未新增权限编码，沿用现有权限数据。

**AI 模型前提**：测试点生成和用例生成使用当前项目配置的 `CHAT` 类默认模型（项目级默认优先，缺失时回落平台级默认）。未配置模型或模型不可用时，流开始前返回业务错误；具体文案由 AI 配置解析抛出。

**数据归属与删除**：所有读改删均按 `recordNo` 查询后再校验归属当前 `X-Project-Id` 项目。任务不存在（含已删除）返回「数据不存在」，属于其他项目返回「无权操作该项目数据」。删除为逻辑删除，列表、详情和流接口均不再返回已删除任务。

## 交互流程与状态流转

### 四阶段与状态机

| 状态 `status` | 中文 `statusLabel` | 含义 | 可推进到 |
|---|---|---|---|
| `POINTS_GENERATING` | 测试点生成中 | 正在生成或按指令调整测试点 | `POINTS_PENDING_CONFIRM` |
| `POINTS_PENDING_CONFIRM` | 待确认测试点 | 测试点草稿可编辑、可保存、可按指令调整、可确认 | `POINTS_GENERATING`、`POINTS_CONFIRMED` |
| `POINTS_CONFIRMED` | 已确认测试点 | 测试点已锁定，等待生成用例草稿 | `CASES_GENERATING` |
| `CASES_GENERATING` | 用例生成中 | 正在按已确认测试点逐个生成或调整用例草稿 | `CASES_PENDING_REVIEW` |
| `CASES_PENDING_REVIEW` | 待审核用例 | 用例草稿可编辑保存、可继续生成失败/未生成测试点、可采纳 | `CASES_GENERATING`、`COMPLETED` |
| `COMPLETED` | 已完成 | 已有草稿被采纳为正式用例，任务只读且不可删除 | 无 |

状态流转规则：

1. 新建任务只通过「生成测试点」接口（不传 `recordNo`）触发，成功后进入 `POINTS_PENDING_CONFIRM`；测试点生成失败或停止后任务仍处于 `POINTS_PENDING_CONFIRM`，失败原因写入 `lastError`；调整测试点失败或停止时保留原有测试点草稿。
2. 测试点待确认阶段可反复保存、调用 AI 调整、确认。确认接口不接收测试点数组，只读取服务端已保存的 `testPointsDraft`，所以前端本地编辑后必须先调用保存测试点草稿，再调用确认测试点。确认后测试点锁定，当前版本没有重新打开测试点编辑的接口；需要改测试点应新建任务。
3. 确认测试点后进入 `POINTS_CONFIRMED`；调用「生成或调整用例草稿」进入 `CASES_GENERATING`，全部候选测试点处理完后一律进入 `CASES_PENDING_REVIEW`（包括单个测试点失败、全部失败或停止）。用例生成失败或停止不会回退到 `POINTS_CONFIRMED`。
4. 只有「确认测试点」和「采纳用例草稿」会推进阶段；模型调用、保存测试点草稿、保存用例草稿都不会推进阶段。
5. 任务处于生成中状态且服务端没有对应活跃流（例如后端重启、流状态丢失）时，查询详情、列表、流重连或调用停止会自动把状态恢复为稳定态，并将 `lastError` 置为「上次生成已中断」：测试点生成中回到 `POINTS_PENDING_CONFIRM`；用例生成中回到 `CASES_PENDING_REVIEW`，正在生成的测试点按是否已有有效草稿回退为 `READY` 或 `PENDING`。

### 需求快照与需求变更确认

- 创建任务时固定需求快照写入 `inputSnapshot`，包含主需求、父子关联需求、知识库命中片段、需求内容指纹和抓取时间；后续生成用例、调整测试点都使用该快照，不会读取需求最新内容改写旧任务。
- 任务详情与列表接口每次实时计算 `requirementChanged`：需求被删除、需求不再属于当前项目，或当前需求的 `title + description + priority` 指纹与快照不一致时为 `true`。
- `confirmOutdated` 只在以下三个接口生效，且仅当 `requirementChanged=true` 时需要显式传 `true`：确认测试点、生成用例草稿（SSE）、采纳用例草稿。未传或传 `false` 时接口返回 `500`，文案固定为「需求已更新，当前任务基于创建时的需求内容，请确认继续或新建任务」。
- 前端交互建议：详情或列表返回 `requirementChanged=true` 时展示提醒条或弹窗，提供两个操作——「按原需求继续」在调用上述接口时带 `confirmOutdated=true`；「新建任务」重新调用生成测试点接口（不传 `recordNo`）创建新任务。
- 生成或调整测试点、保存测试点草稿、保存用例草稿不校验 `confirmOutdated`，仍基于任务快照执行。

### 测试点编辑与确认

- `testPointsDraft` 是当前可编辑草稿；`testPointsConfirmed` 在确认前为空数组 `[]`，确认后与已验证的测试点列表一致。
- 测试点字段 `included` 控制是否纳入用例生成，默认 `true`；确认时 `included=true` 的测试点 `caseStatus` 初始化为 `PENDING`，`included=false` 的初始化为 `SKIPPED`；至少保留一个 `included=true` 的测试点才能确认，否则报「请至少保留一个测试点再确认」。
- 待确认阶段可调用「生成或调整测试点」并传 `recordNo` 和 `instruction`，模型会基于快照和当前测试点草稿返回新的测试点列表并整体替换 `testPointsDraft`；失败或停止时旧草稿不变，仅记录 `lastError`。
- 保存测试点草稿接口的请求体是测试点数组本身，不是外层对象；后端会补全缺失的 `tpId`、按提交顺序重排 `sort`、清理空白 `sourceRefs`、默认 `included=true`。`caseStatus`/`caseError` 由后端在确认时重新生成，前端保存时传了也会被忽略。

### 用例生成、停止与重新生成

- 确认测试点后调用「生成或调整用例草稿」必须传 `recordNo`。不传 `targetTpId` 时，后端只选择 `included=true` 且 `caseStatus` 为空、`PENDING` 或 `FAILED` 的测试点生成；`caseStatus=READY` 的测试点不会重复生成。若没有候选测试点，流开始前返回「当前没有待生成的测试点（如需重新生成，请指定测试点）」。
- 传 `targetTpId` 时只针对该测试点重新生成，要求该测试点已确认且 `included=true`；重新生成成功后，该测试点原先的有效草稿被标记为 `SUPERSEDED` 并从 `caseDrafts` 隐藏，新草稿追加为有效草稿。
- 逐测试点隔离失败：某个测试点模型输出解析失败或调用失败时，该测试点置为 `FAILED` 并写入 `caseError`，继续处理后续测试点。全部候选处理完后只要有至少一个测试点成功，下发 `result` 完整详情；全部候选都失败时下发 `error` 事件，任务状态仍为 `CASES_PENDING_REVIEW`，失败测试点可通过再次生成（不传 `targetTpId` 只重试失败/待生成点，或传 `targetTpId` 指定测试点）重试。
- 对已有有效草稿的 `READY` 测试点指定 `targetTpId` 重新生成时，若本次失败，旧有效草稿仍保留在 `caseDrafts` 中，但该测试点 `caseStatus` 会变为 `FAILED` 并带 `caseError`；可继续重试。
- 停止生成：测试点生成中或批量用例生成中不传 `tpId`；用例生成时只有传 `tpId` 且等于当前正在生成的测试点（详情 `currentTpId` 或最近一次 `point_start` 的 `tpId`）才会成功，否则报「指定测试点当前未在生成」。停止接口返回成功只代表已发出停止信号，后台线程完成收尾后下发 `stopped` 事件并把状态落回稳定态，前端应以 `stopped` 事件或重新查询详情的结果为准。停止后，用例生成中当前测试点按是否已有有效草稿回退为 `READY` 或 `PENDING`，其余未生成测试点保持 `PENDING`，已成功的草稿保留；再次调用生成会继续未完成/失败的测试点。
- 前端断开 SSE 连接（关闭页面、取消 fetch）不会终止服务端生成。需要终止必须调用停止接口；重新进入页面可查询详情或调用流重连接口恢复。

### 用例草稿编辑与采纳

- 只有 `CASES_PENDING_REVIEW` 且没有活跃生成流时才能保存草稿和采纳；生成中调用会报「当前任务正在生成中，请先停止」。
- 保存用例草稿接口的请求体是当前有效草稿数组本身。后端用提交的列表整体替换当前有效草稿：未提交的旧有效草稿视为从有效列表中移除；`SUPERSEDED` 历史草稿由后端自动保留，不需要前端回传。编辑已有草稿时务必带上原 `draftId`，新增草稿可不传 `draftId` 由后端生成；提交已失效（`SUPERSEDED`）的 `draftId` 会报「用例草稿已失效，请刷新后重试」。
- 保存草稿时服务端强制 `caseType=FUNCTION`；优先级为空默认 `P1`，只接受 `P0`、`P1`、`P2`；每个步骤必须同时有 `step` 和 `expected`，至少一个有效步骤；`tpId` 必须是已确认且纳入生成的测试点；`adoptedCaseId` 由后端按原草稿保留，前端回传值不生效。
- 采纳接口只接收 `recordNo` 和 `draftIds`，读取服务端已保存的草稿生成正式用例；前端未保存的本地编辑不会进入正式用例，采纳前应先调用保存草稿接口。正式用例固定 `caseType=FUNCTION`，关联任务创建时的需求 ID，名称、前置条件、步骤、优先级、标签取自草稿；任一条保存正式用例失败会回滚整个事务，不会产生部分采纳数据。
- 采纳成功后任务直接变为 `COMPLETED`，返回 `adopted` 的 `draftId` 与 `caseId` 映射。当前版本一次采纳请求成功后任务即完成，未在本次 `draftIds` 中选中的其余草稿不会再被允许采纳；因此前端应让用户一次选好全部要采纳的草稿再提交。对已完成任务重复提交「全部已在之前采纳」的 `draftIds` 会幂等返回成功，不重复创建正式用例；若包含未采纳的草稿则报错。
- 已完成的任务、或已有任意草稿被采纳过的任务不允许删除；未完成且无采纳记录的任务可逻辑删除，删除时会请求停止当前活跃生成。

### SSE 事件协议

「生成或调整测试点」与「生成或调整用例草稿」成功时返回 `text/event-stream;charset=UTF-8`，响应头包含 `Cache-Control: no-cache, no-transform`、`X-Accel-Buffering: no`。所有帧采用标准命名事件 `event: <名称>` + `data: <载荷>`，帧之间以空行分隔；不下发 `[DONE]` 哨兵，不发心跳注释行；终态事件为 `result`、`error` 或 `stopped`，发送终态事件后服务端关闭流。前端需同时处理「流正常关闭但未收到任何终态事件」的情况，提示生成中断并重新拉取详情。

| 事件 | 出现场景 | data 载荷 | 说明 |
|---|---|---|---|
| `record` | 两个流开始时 | JSON 对象 `{ "recordNo": "cg_..." }` | 新建任务时前端从这里拿到 `recordNo` 并保存，后续保存、确认、生成用例、停止、重连、详情都使用它 |
| `stage` | 两个流开始时 | JSON 对象 `{ "stage": "TEST_POINTS" }` 或 `{ "stage": "CASES" }` | 表示当前进入测试点阶段或用例草稿阶段 |
| `delta` | 模型流式输出期间 | **JSON 字符串**（带双引号的转义字符串，例如 `"{\"testPoints\":["`） | 模型原始输出文本增量，不是结构化对象；前端需 `JSON.parse(data)` 得到文本后追加展示。解析失败重试时 `delta` 会连续包含多次模型输出，不能把拼接后的 `delta` 当最终 JSON；最终数据以 `result`/`case`/详情接口为准 |
| `point_start` | 仅用例生成，每个测试点开始时 | JSON 对象 `{ "tpId": "...", "title": "..." }` | 当前开始生成该测试点的用例草稿 |
| `case` | 仅用例生成，单个测试点成功后逐条下发 | JSON 对象，单条有效草稿结构（同 `caseDrafts` 元素） | 每成功生成一条草稿下发一次；该事件是实时增量，最终以 `result` 或详情接口中的 `caseDrafts` 为准 |
| `point_done` | 仅用例生成，每个测试点结束时 | 成功：`{ "tpId": "...", "status": "READY", "caseCount": 2 }`；失败：`{ "tpId": "...", "status": "FAILED", "caseCount": 0, "error": "失败原因" }` | 单点成功或失败都会下发；失败后继续后续测试点 |
| `result` | 生成成功或重连无活跃流时 | JSON 对象，完整任务详情（结构同查询任务详情 `data`） | 终态事件。包含最新状态、测试点、当前有效草稿、`lastError`、`activeStream` 等；前端用其整体刷新页面状态 |
| `error` | 生成失败或全部候选失败 | 纯文本字符串，不是 JSON（如 `模型调用超时`、`测试点标题不能为空`、`用例生成失败，请稍后重试`） | 终态事件。不要对 data 做 `JSON.parse`；失败后任务状态已落回稳定态（测试点回 `POINTS_PENDING_CONFIRM`，用例回 `CASES_PENDING_REVIEW`），需刷新详情获取 `lastError` 与已有草稿/测试点 |
| `stopped` | 停止完成后 | 纯文本字符串 `已停止生成` | 终态事件。任务状态已落回稳定态，`lastError` 为「已停止生成」，需刷新详情获取部分产出 |

事件示例：

```text
event:record
data:{"recordNo":"cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e"}

event:stage
data:{"stage":"TEST_POINTS"}

event:delta
data:"{\"testPoints\":[{\"title\":\"正常登录\","

event:result
data:{"recordNo":"cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e","requirementId":8,"status":"POINTS_PENDING_CONFIRM","statusLabel":"待确认测试点","requirementChanged":false,"inputSnapshot":{},"testPointsDraft":[{"tpId":"tp_1","title":"正常登录","description":"验证登录","sourceRefs":["登录需求"],"included":true,"sort":0,"caseStatus":null,"caseError":null}],"testPointsConfirmed":[],"caseDrafts":[],"lastError":null,"pointsConfirmUserId":null,"pointsConfirmTime":null,"adoptUserId":null,"adoptTime":null,"createUserId":7,"createTime":"2026-12-17 10:30:00","updateTime":"2026-12-17 10:30:05","activeStream":false,"currentTpId":null}
```

```text
event:record
data:{"recordNo":"cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e"}

event:stage
data:{"stage":"CASES"}

event:point_start
data:{"tpId":"tp_1","title":"正常登录"}

event:delta
data:"{\"cases\":["

event:case
data:{"draftId":"draft_1","tpId":"tp_1","caseName":"正常登录","preCondition":"已注册账号","testSteps":[{"step":"输入正确账号密码并点击登录","expected":"登录成功并进入首页"}],"caseType":"FUNCTION","priority":"P1","tags":"登录","status":"ACTIVE","adoptedCaseId":null}

event:point_done
data:{"tpId":"tp_1","status":"READY","caseCount":1}

event:result
data:{"recordNo":"cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e","requirementId":8,"status":"CASES_PENDING_REVIEW","statusLabel":"待审核用例","requirementChanged":false,"inputSnapshot":{},"testPointsDraft":[...],"testPointsConfirmed":[...],"caseDrafts":[...],"lastError":null,"pointsConfirmUserId":7,"pointsConfirmTime":"2026-12-17 10:31:00","adoptUserId":null,"adoptTime":null,"createUserId":7,"createTime":"2026-12-17 10:30:00","updateTime":"2026-12-17 10:32:10","activeStream":false,"currentTpId":null}
```

流重连：用 `GET /api/qa/ai/case/stream?recordNo=...`。有活跃流时后端从内存缓冲从头回放本次生成已下发的事件（包括之前已收到过的 `record`/`stage`/`delta`/`case`/`point_done` 等），再接续实时事件；前端需按事件幂等处理，不能简单重复追加草稿，最终以 `result` 或详情为准。没有活跃流时直接返回两条事件：`stage` 与 `result`（最新任务详情）后关闭；若任务状态为生成中但活跃流已不存在，读取时会先执行前述中断恢复再返回结果。`tpId` 参数可传但当前实现未使用。重连恢复建议：

- 页面刷新或断线恢复建议先调用「查询任务详情」；若 `activeStream=true` 再调用流重连接口恢复实时事件，或直接通过详情接口轮询。
- 详情 `activeStream=true` 且 `status` 为生成中时，前端应保持生成中态；`activeStream=false` 时应按 `status` 展示稳定态，生成期间的部分进度以详情中已保存的测试点/草稿为准。

## 数据结构

### 任务详情（view）

查询任务详情、确认/保存接口返回的 `data`，以及 SSE `result` 事件的载荷结构一致：

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `recordNo` | string | 任务编号，新建时服务端生成，格式 `cg_<32 位十六进制>`，全局唯一 |
| `requirementId` | number | 任务关联的需求 ID |
| `status` | string | `POINTS_GENERATING` / `POINTS_PENDING_CONFIRM` / `POINTS_CONFIRMED` / `CASES_GENERATING` / `CASES_PENDING_REVIEW` / `COMPLETED` |
| `statusLabel` | string | 状态中文标签：测试点生成中 / 待确认测试点 / 已确认测试点 / 用例生成中 / 待审核用例 / 已完成 |
| `requirementChanged` | boolean | 当前需求内容是否已与任务快照不一致（含需求被删除或移出项目） |
| `inputSnapshot` | object | 创建任务时固定的需求快照，结构见下 |
| `testPointsDraft` | array | 当前测试点草稿列表，元素为测试点结构；无数据时为 `[]` |
| `testPointsConfirmed` | array | 已确认测试点列表，元素为测试点结构；确认前为 `[]` |
| `caseDrafts` | array | 当前**有效**用例草稿列表（仅返回非 `SUPERSEDED` 的草稿）；无数据时为 `[]` |
| `lastError` | string/null | 最近一次生成失败、停止、中断的原因；成功后为 `null`，可能显示「已停止生成」「上次生成已中断」 |
| `pointsConfirmUserId` | number/null | 确认测试点的用户 ID |
| `pointsConfirmTime` | string/null | 确认测试点时间 `yyyy-MM-dd HH:mm:ss` |
| `adoptUserId` | number/null | 采纳用户 ID |
| `adoptTime` | string/null | 采纳时间 `yyyy-MM-dd HH:mm:ss` |
| `createUserId` | number/null | 任务创建用户 ID |
| `createTime` | string | 创建时间 `yyyy-MM-dd HH:mm:ss` |
| `updateTime` | string | 最近更新时间 `yyyy-MM-dd HH:mm:ss` |
| `activeStream` | boolean | 服务端当前是否存在活跃生成流；生成中任务可据此决定是否恢复流 |
| `currentTpId` | string/null | 活跃流为用例逐点生成时，当前正在生成的测试点 `tpId`；测试点生成阶段或没有活跃流时为 `null` |

### 测试点（`CaseGenTestPoint`）

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `tpId` | string | 测试点标识，形如 `tp_<16 位十六进制>`；服务端生成，保存时缺失会补全，同列表内不可重复 |
| `title` | string | 测试点标题，必填，保存/确认时首尾空格会被去除 |
| `description` | string | 测试点说明；未提供或为空时保存为 `""` |
| `sourceRefs` | string[] | 模型引用的来源标题或摘录，可为空数组；保存时去重、去空白 |
| `included` | boolean | 是否纳入用例生成；确认时 `true` 置为待生成、`false` 置为 `SKIPPED` |
| `sort` | number | 排序序号，从 0 开始，服务端按提交顺序重排 |
| `caseStatus` | string/null | 用例生成状态，仅在确认测试点后有意义：`PENDING` 待生成 / `GENERATING` 生成中 / `READY` 已生成 / `FAILED` 生成失败 / `SKIPPED` 未纳入生成；确认前或草稿中可为 `null` |
| `caseError` | string/null | 该测试点用例生成失败原因；成功或未纳入时通常为 `null` |

### 用例草稿（`CaseGenCaseDraft`）

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `draftId` | string | 草稿标识，形如 `draft_<16 位十六进制>`；服务端生成，保存已有草稿时必须原样回传以保留标识与采纳记录 |
| `tpId` | string | 关联的已确认且纳入生成的测试点 `tpId` |
| `caseName` | string | 用例名称，必填 |
| `preCondition` | string/null | 前置条件，可为空 |
| `testSteps` | array | 步骤数组，元素 `{ step: string, expected: string }`；每一步操作与预期结果都必填，至少一个有效步骤 |
| `caseType` | string | 固定为 `FUNCTION`（功能测试用例） |
| `priority` | string | 优先级 `P0` / `P1` / `P2`；生成时非法或缺失归一为 `P1`，保存时非法报错、缺失默认 `P1` |
| `tags` | string/null | 标签文本，可为空 |
| `status` | string | `ACTIVE` 当前有效；`SUPERSEDED` 已被重新生成替换（详情接口不返回 `SUPERSEDED` 草稿） |
| `adoptedCaseId` | number/null | 采纳后生成的正式用例 ID；未采纳为 `null` |

### 需求快照（`inputSnapshot`）

| 字段 | 类型 | 业务含义 |
|---|---|---|
| `requirement` | object | 创建任务时的主需求：`id`、`reqCode`、`title`、`description`、`priority`、`version` |
| `relatedRequirements` | array | 关联需求列表，最多 10 条（包含同项目的父需求与子需求）；每条含主需求同名字段及 `relation`：`PARENT` 父需求 / `CHILD` 子需求 |
| `knowledge` | array | 创建任务时按需求标题与描述检索当前项目知识库命中的片段，最多 5 条；未命中、未配置向量模型或检索降级时可能为空数组，元素字段由知识库检索服务返回 |
| `requirementFingerprint` | string | 创建时对需求的 `title + "\n" + description + "\n" + priority` 计算的 SHA-256 十六进制字符串 |
| `capturedAt` | string | 快照抓取时间，UTC ISO-8601 字符串（如 `2026-12-17T02:30:00.123Z`） |

### 任务列表摘要

列表按 `createTime` 倒序、`id` 倒序返回，最多 50 条，无分页参数；只返回当前项目未删除任务。摘要字段：

| 字段 | 类型 | 业务含义 |
|---|---|---|
| `recordNo` | string | 任务编号 |
| `requirementId` | number | 关联需求 ID |
| `status` | string | 任务状态 |
| `statusLabel` | string | 状态中文标签 |
| `requirementChanged` | boolean | 需求是否已变化 |
| `testPointCount` | number | 测试点总数：存在已确认测试点时取已确认列表数量，否则取测试点草稿数量 |
| `includedPointCount` | number | 上述测试点中 `included != false` 的数量 |
| `activeDraftCount` | number | 当前有效草稿数量（不含 `SUPERSEDED`） |
| `adoptedCaseCount` | number | 已写入正式用例的草稿数量（`adoptedCaseId != null`） |
| `lastError` | string/null | 最近一次失败、停止或中断原因 |
| `adoptTime` | string/null | 采纳时间 `yyyy-MM-dd HH:mm:ss` |
| `createTime` | string | 创建时间 |
| `updateTime` | string | 最近更新时间 |
| `activeStream` | boolean | 是否存在活跃生成流 |

## 1. 生成或调整测试点

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/case/points/stream` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json（请求体不可为空） |
| 响应媒体类型 | `text/event-stream`（流前校验失败时为 application/json 统一响应） |

### 接口用途

不传 `recordNo` 时，以指定需求创建新任务、固定需求快照并流式生成测试点草稿；传 `recordNo` 时，基于任务快照与当前测试点草稿，按 `instruction` 流式调整测试点，成功后整体替换 `testPointsDraft`。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `requirementId` | number（Body） | 仅新建时必填 | 需求 ID；仅在不传 `recordNo` 时使用，需求需存在且属于当前项目，标题与描述不能同时为空；传了 `recordNo` 时忽略 |
| `recordNo` | string（Body） | 否 | 传空或空白按新建任务处理；传入已有任务编号时表示调整该任务的测试点，任务必须处于 `POINTS_PENDING_CONFIRM` 且无活跃生成流 |
| `instruction` | string（Body） | 否 | 调整指令，如「补充异常场景测试点」「合并重复测试点」；新建时也可作为生成补充要求。空白字符串按未传处理 |

### 请求示例

```http
POST /api/qa/ai/case/points/stream HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

{
  "requirementId": 8,
  "instruction": "重点覆盖登录失败和账号锁定场景"
}
```

调整已有任务测试点：

```json
{
  "recordNo": "cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
  "instruction": "补充验证码相关测试点"
}
```

### 响应说明

成功时返回 SSE 流，事件按发生时顺序为：

- `record`：`{ "recordNo": "cg_..." }`，前端据此保存任务编号；
- `stage`：`{ "stage": "TEST_POINTS" }`；
- `delta`：模型原始输出文本增量，`data` 为 JSON 字符串，需要 `JSON.parse` 得到文本；
- 终态 `result`：完整任务详情，此时 `status=POINTS_PENDING_CONFIRM`、`testPointsDraft` 为最新测试点列表、`testPointsConfirmed` 为空、`lastError=null`；
- 终态 `error`：纯文本失败原因；任务仍为 `POINTS_PENDING_CONFIRM`，新建任务测试点草稿为空，调整任务保留旧草稿，`lastError` 为该失败原因；
- 终态 `stopped`：纯文本「已停止生成」；任务仍为 `POINTS_PENDING_CONFIRM`，保留旧草稿，`lastError="已停止生成"`。

模型输出格式解析失败时服务端会自动重试一次（最多调用模型两次），两次都失败才下发 `error`；模型调用超过 5 分钟会以「模型调用超时」失败。新建任务在插入任务记录前先校验模型配置，校验失败不会创建任务。

### 成功响应示例

```text
event:record
data:{"recordNo":"cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e"}

event:stage
data:{"stage":"TEST_POINTS"}

event:delta
data:"{\"testPoints\":[{\"title\":\"正常登录\",\"description\":\"验证账号密码正确时可登录\",\"sourceRefs\":[\"登录需求\"]}]}"

event:result
data:{"recordNo":"cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e","requirementId":8,"status":"POINTS_PENDING_CONFIRM","statusLabel":"待确认测试点","requirementChanged":false,"inputSnapshot":{"requirement":{"id":8,"reqCode":"REQ-001","title":"登录需求","description":"支持账号密码登录","priority":"P1","version":1},"relatedRequirements":[],"knowledge":[],"requirementFingerprint":"4f9d...","capturedAt":"2026-12-17T02:30:00.123Z"},"testPointsDraft":[{"tpId":"tp_1a2b3c4d5e6f7a8b","title":"正常登录","description":"验证账号密码正确时可登录","sourceRefs":["登录需求"],"included":true,"sort":0,"caseStatus":null,"caseError":null}],"testPointsConfirmed":[],"caseDrafts":[],"lastError":null,"pointsConfirmUserId":null,"pointsConfirmTime":null,"adoptUserId":null,"adoptTime":null,"createUserId":7,"createTime":"2026-12-17 10:30:00","updateTime":"2026-12-17 10:30:05","activeStream":false,"currentTpId":null}
```

### 错误场景

**流前校验失败（普通 JSON 响应）：**

| code | 场景 |
|---:|---|
| 500 | 缺少 `X-Project-Id`（`缺少项目上下文`） |
| 500 | 请求体缺失（`缺少请求参数`） |
| 500 | 新建任务未传 `requirementId`（`requirementId 不能为空`） |
| 500 | 需求不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 需求标题和描述均为空（`需求内容为空，无法生成测试点`） |
| 500 | 调整任务时任务状态不是 `POINTS_PENDING_CONFIRM`（`当前阶段不能调整测试点`） |
| 500 | 任务无活跃流但已有生成流占用或并发启动（`当前任务正在生成中，请先停止`） |
| 500 | 任务不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 未配置或无法解析当前项目的 CHAT 模型（由 AI 配置服务抛出业务错误） |

**流内失败（SSE `error` 事件）：**

| 场景 | 典型 data 文案 |
|---|---|
| 模型调用异常 | 模型服务返回的错误文本，或兜底 `测试点生成失败，请稍后重试` |
| 模型调用超过 5 分钟 | `模型调用超时` |
| 模型输出不是合法 JSON / 缺少字段 | `模型输出格式不正确`、`模型输出缺少 testPoints`、`测试点标题不能为空`、`模型未返回测试点` 等解析文案 |
| 模型输出为空 | `模型输出为空`、`模型输出不是合法 JSON` |
| 异步更新时任务状态被并发改变 | `任务状态已变化，请刷新后重试` |

### 业务限制与待确认

- 新建任务时 `recordNo` 由服务端插入后生成，前端必须在收到 `record` 事件或 `result` 事件后保存；若新建流失败，任务记录仍存在（状态 `POINTS_PENDING_CONFIRM`、测试点为空、`lastError` 有值），可用该 `recordNo` 再次传 `instruction` 调整/重试，也可删除该任务。
- 调整测试点只覆盖测试点草稿，不会修改已确认测试点（待确认阶段确认列表本为空），也不检查需求是否变更；始终使用任务创建时快照。
- 前端编辑测试点后调用本接口调整前，建议先保存当前草稿或明确以服务端草稿为准：本接口读取的是服务端 `testPointsDraft`，本地未保存的编辑不会发给模型，成功后服务端草稿会被模型结果整体覆盖。
- 客户端断开连接不会终止后台生成；如需停止调用 `POST /api/qa/ai/case/stop`（测试点生成中不要传 `tpId`）。
- 待确认事项：前端 SSE 封装需支持 `delta` 的 JSON 字符串解析、终态事件判定以及流关闭但无终态时的兜底提示；若当前公共封装仍按旧事件名处理，应改用本文事件表。

## 2. 保存测试点草稿

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | PUT |
| 请求路径 | `/api/qa/ai/case/record/{recordNo}/testPoints` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

在待确认测试点阶段保存前端编辑后的完整测试点列表（增删改、调整顺序、切换 `included`）。确认测试点接口读取的是这里保存后的服务端草稿，因此编辑后确认前必须先调用本接口。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `recordNo` | string（Path） | 是 | 任务编号；任务必须处于 `POINTS_PENDING_CONFIRM` 且无活跃生成流 |
| 请求体 | array（Body） | 是 | 测试点数组本身（不是包装对象），元素字段见「测试点（CaseGenTestPoint）」；`title` 必填，`tpId` 可缺省由服务端生成，`included` 缺省为 `true` |

### 请求示例

```http
PUT /api/qa/ai/case/record/cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e/testPoints HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

[
  {
    "tpId": "tp_1a2b3c4d5e6f7a8b",
    "title": "正常登录",
    "description": "验证账号密码正确时可登录",
    "sourceRefs": ["登录需求"],
    "included": true
  },
  {
    "title": "密码错误提示",
    "description": "验证密码错误时的提示文案",
    "sourceRefs": [],
    "included": false
  }
]
```

### 响应说明

`data` 为保存后的完整任务详情（结构见「任务详情（view）」）。服务端会为缺失 `tpId` 的测试点生成 `tp_` 标识，按提交顺序重写 `sort`，清理 `sourceRefs` 重复项和空白项，`description` 空白置为 `""`，`included` 缺省按 `true` 处理；返回的测试点 `caseStatus` 为 `null`、`caseError` 为 `null`，状态仍为 `POINTS_PENDING_CONFIRM`，`lastError` 置空。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "recordNo": "cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
    "requirementId": 8,
    "status": "POINTS_PENDING_CONFIRM",
    "statusLabel": "待确认测试点",
    "requirementChanged": false,
    "inputSnapshot": {},
    "testPointsDraft": [
      {
        "tpId": "tp_1a2b3c4d5e6f7a8b",
        "title": "正常登录",
        "description": "验证账号密码正确时可登录",
        "sourceRefs": ["登录需求"],
        "included": true,
        "sort": 0,
        "caseStatus": null,
        "caseError": null
      },
      {
        "tpId": "tp_9f8e7d6c5b4a3210",
        "title": "密码错误提示",
        "description": "验证密码错误时的提示文案",
        "sourceRefs": [],
        "included": false,
        "sort": 1,
        "caseStatus": null,
        "caseError": null
      }
    ],
    "testPointsConfirmed": [],
    "caseDrafts": [],
    "lastError": null,
    "pointsConfirmUserId": null,
    "pointsConfirmTime": null,
    "adoptUserId": null,
    "adoptTime": null,
    "createUserId": 7,
    "createTime": "2026-12-17 10:30:00",
    "updateTime": "2026-12-17 10:31:10",
    "activeStream": false,
    "currentTpId": null
  }
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | 任务不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 任务状态不是 `POINTS_PENDING_CONFIRM`（`当前阶段不能修改测试点`） |
| 500 | 任务存在活跃生成流（`当前任务正在生成中，请先停止`） |
| 500 | 请求体为空或缺少数组（`测试点列表不能为空`） |
| 500 | 某测试点 `title` 为空或全空白（`测试点标题不能为空`） |
| 500 | 提交了重复的非空 `tpId`（`测试点标识重复`） |
| 500 | 并发更新时状态已被改变（`任务状态已变化，请刷新后重试`） |

### 业务限制与待确认

- 请求体是数组本身，前端需直接 `JSON.stringify(testPoints)`，不要再包一层 `{ testPoints: [...] }`。
- 只有 `POINTS_PENDING_CONFIRM` 且无活跃流时可保存；确认后测试点锁定，再保存会被拒绝。
- 可多次保存，后一次整体覆盖前一次草稿；保存不会推进阶段，也不会改变 `included` 以外的确认状态。
- 建议前端保存成功后用返回的 `data` 覆盖本地草稿，以获取服务端补全的 `tpId` 和 `sort`；确认接口依赖服务端草稿，编辑后未保存直接确认会按旧草稿确认。

## 3. 确认测试点

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/case/record/{recordNo}/testPoints/confirm` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json（请求体可省略） |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

锁定服务端已保存的测试点草稿并推进任务到 `POINTS_CONFIRMED`，同时生成 `testPointsConfirmed`：纳入生成的测试点 `caseStatus=PENDING`，未纳入的测试点 `caseStatus=SKIPPED`。需求已变化时需要显式确认继续。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `recordNo` | string（Path） | 是 | 任务编号；任务必须处于 `POINTS_PENDING_CONFIRM` 且无活跃生成流 |
| `confirmOutdated` | boolean（Body） | 否 | 当任务 `requirementChanged=true` 时须传 `true` 表示仍按创建时需求快照继续；否则报错。需求未变化时可不传 |

请求体可省略或传 `{}`；需求已变更时传 `{ "confirmOutdated": true }`。

### 请求示例

```http
POST /api/qa/ai/case/record/cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e/testPoints/confirm HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

{
  "confirmOutdated": false
}
```

### 响应说明

`data` 为确认后的完整任务详情：`status=POINTS_CONFIRMED`、`statusLabel=已确认测试点`；`testPointsDraft` 与 `testPointsConfirmed` 内容一致，测试点 `sort` 按顺序重排，纳入项 `caseStatus=PENDING`、未纳入项 `caseStatus=SKIPPED`、`caseError=null`；写入 `pointsConfirmUserId`、`pointsConfirmTime`；`lastError` 置空。接口在事务内锁定任务记录并校验状态，防止并发重复确认。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "recordNo": "cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
    "requirementId": 8,
    "status": "POINTS_CONFIRMED",
    "statusLabel": "已确认测试点",
    "requirementChanged": false,
    "inputSnapshot": {},
    "testPointsDraft": [
      {
        "tpId": "tp_1a2b3c4d5e6f7a8b",
        "title": "正常登录",
        "description": "验证账号密码正确时可登录",
        "sourceRefs": ["登录需求"],
        "included": true,
        "sort": 0,
        "caseStatus": "PENDING",
        "caseError": null
      },
      {
        "tpId": "tp_9f8e7d6c5b4a3210",
        "title": "密码错误提示",
        "description": "验证密码错误时的提示文案",
        "sourceRefs": [],
        "included": false,
        "sort": 1,
        "caseStatus": "SKIPPED",
        "caseError": null
      }
    ],
    "testPointsConfirmed": [
      {
        "tpId": "tp_1a2b3c4d5e6f7a8b",
        "title": "正常登录",
        "description": "验证账号密码正确时可登录",
        "sourceRefs": ["登录需求"],
        "included": true,
        "sort": 0,
        "caseStatus": "PENDING",
        "caseError": null
      },
      {
        "tpId": "tp_9f8e7d6c5b4a3210",
        "title": "密码错误提示",
        "description": "验证密码错误时的提示文案",
        "sourceRefs": [],
        "included": false,
        "sort": 1,
        "caseStatus": "SKIPPED",
        "caseError": null
      }
    ],
    "caseDrafts": [],
    "lastError": null,
    "pointsConfirmUserId": 7,
    "pointsConfirmTime": "2026-12-17 10:31:30",
    "adoptUserId": null,
    "adoptTime": null,
    "createUserId": 7,
    "createTime": "2026-12-17 10:30:00",
    "updateTime": "2026-12-17 10:31:30",
    "activeStream": false,
    "currentTpId": null
  }
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | `recordNo` 为空（`recordNo 不能为空`） |
| 500 | 任务不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 任务状态不是 `POINTS_PENDING_CONFIRM`（`当前阶段不能确认测试点`） |
| 500 | 存在活跃生成流（`当前任务正在生成中，请先停止`） |
| 500 | 需求已变化且未传 `confirmOutdated=true`（`需求已更新，当前任务基于创建时的需求内容，请确认继续或新建任务`） |
| 500 | 服务端草稿中某个测试点标题为空（`测试点标题不能为空`） |
| 500 | 没有任何 `included=true` 的测试点（`请至少保留一个测试点再确认`） |
| 500 | 并发更新时状态已被改变（`任务状态已变化，请刷新后重试`） |

### 业务限制与待确认

- 确认接口只读取服务端已保存的 `testPointsDraft`，不接收测试点内容；用户在确认前修改了测试点必须先调用保存草稿接口，否则本次确认仍按上次保存内容执行。
- 确认操作不可逆：当前版本确认后不能重新打开测试点编辑；需要修改测试点只能新建任务。前端确认前应有二次确认提示（说明确认后测试点将锁定）。
- 需求已变化时，前端弹窗询问用户「按原需求继续」则带 `confirmOutdated=true` 重新提交；选择「新建任务」则调用第 1 节接口创建新任务。不要自动替用户带 `true`。
- 确认成功后任务进入 `POINTS_CONFIRMED`，此时可调用第 4 节生成用例草稿。

## 4. 生成或调整用例草稿

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/case/cases/stream` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json（请求体不可为空） |
| 响应媒体类型 | `text/event-stream`（流前校验失败时为 application/json 统一响应） |

### 接口用途

基于已确认测试点逐个流式生成功能测试用例草稿；支持指定单个测试点重新生成，或批量继续生成未生成/失败测试点。生成过程下发模型原始输出增量、测试点开始/结束事件、逐条草稿事件和完整结果。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `recordNo` | string（Body） | 是 | 任务编号；任务必须处于 `POINTS_CONFIRMED` 或 `CASES_PENDING_REVIEW`，且无活跃生成流 |
| `targetTpId` | string（Body） | 否 | 指定只生成该测试点；必须存在于已确认测试点且 `included=true`。不传时只选择 `included=true` 且 `caseStatus` 为空、`PENDING` 或 `FAILED` 的测试点；全部 `READY` 且未指定目标时流前报错 |
| `instruction` | string（Body） | 否 | 补充生成要求，如「补充边界值用例」「精简步骤」；空白按未传处理。指定 `targetTpId` 时可作为重生成指令 |
| `confirmOutdated` | boolean（Body） | 否 | 当任务 `requirementChanged=true` 时必须传 `true` 才能继续；否则流前报错 |

### 请求示例

```http
POST /api/qa/ai/case/cases/stream HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

{
  "recordNo": "cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e"
}
```

指定测试点重新生成：

```json
{
  "recordNo": "cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
  "targetTpId": "tp_1a2b3c4d5e6f7a8b",
  "instruction": "补充密码错误锁定场景",
  "confirmOutdated": false
}
```

### 响应说明

成功时返回 SSE 流，事件顺序：

- `record`：`{ "recordNo": "..." }`；
- `stage`：`{ "stage": "CASES" }`；
- 每个候选测试点开始时：`point_start`，`{ "tpId": "...", "title": "..." }`；
- 生成期间：`delta`（模型原始文本增量，JSON 字符串）；
- 单个测试点成功后：该测试点旧有效草稿在服务端置为 `SUPERSEDED`，随后逐条下发 `case`（每条一条有效草稿 JSON），再下发 `point_done`（`status=READY`、`caseCount=N`）；
- 单个测试点失败后：下发 `point_done`（`status=FAILED`、`caseCount=0`、`error=失败原因`），该测试点写入 `caseError`，继续下一个候选测试点；
- 终态：
  - 至少一个候选测试点成功：`result`，完整任务详情；`status=CASES_PENDING_REVIEW`，`caseDrafts` 为当前有效草稿列表，`testPointsConfirmed` 包含各测试点最新 `caseStatus`/`caseError`，`lastError` 为最后一次失败原因或 `null`；
  - 全部候选测试点都失败：`error`，纯文本失败原因；任务仍落为 `CASES_PENDING_REVIEW`，失败测试点 `caseStatus=FAILED`、`caseError` 有值，`lastError` 为最后一次失败原因；
  - 收到停止信号：`stopped`，纯文本「已停止生成」；任务回到 `CASES_PENDING_REVIEW`，当前生成中的测试点按有无有效草稿回退为 `READY`/`PENDING`，已成功草稿和已生成测试点保留，`lastError="已停止生成"`。

每个测试点模型输出解析失败会自动重试一次（最多两次模型调用）；单点失败不影响后续测试点。模型调用超 5 分钟按 `模型调用超时` 处理。

### 成功响应示例

```text
event:record
data:{"recordNo":"cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e"}

event:stage
data:{"stage":"CASES"}

event:point_start
data:{"tpId":"tp_1a2b3c4d5e6f7a8b","title":"正常登录"}

event:delta
data:"{\"cases\":[{\"caseName\":\"正常登录\","

event:case
data:{"draftId":"draft_1a2b3c4d5e6f7a8b","tpId":"tp_1a2b3c4d5e6f7a8b","caseName":"正常登录","preCondition":"已注册账号","testSteps":[{"step":"输入正确账号密码并点击登录","expected":"登录成功并进入首页"}],"caseType":"FUNCTION","priority":"P1","tags":"登录","status":"ACTIVE","adoptedCaseId":null}

event:point_done
data:{"tpId":"tp_1a2b3c4d5e6f7a8b","status":"READY","caseCount":1}

event:result
data:{"recordNo":"cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e","requirementId":8,"status":"CASES_PENDING_REVIEW","statusLabel":"待审核用例","requirementChanged":false,"inputSnapshot":{},"testPointsDraft":[],"testPointsConfirmed":[{"tpId":"tp_1a2b3c4d5e6f7a8b","title":"正常登录","description":"验证账号密码正确时可登录","sourceRefs":["登录需求"],"included":true,"sort":0,"caseStatus":"READY","caseError":null}],"caseDrafts":[{"draftId":"draft_1a2b3c4d5e6f7a8b","tpId":"tp_1a2b3c4d5e6f7a8b","caseName":"正常登录","preCondition":"已注册账号","testSteps":[{"step":"输入正确账号密码并点击登录","expected":"登录成功并进入首页"}],"caseType":"FUNCTION","priority":"P1","tags":"登录","status":"ACTIVE","adoptedCaseId":null}],"lastError":null,"pointsConfirmUserId":7,"pointsConfirmTime":"2026-12-17 10:31:30","adoptUserId":null,"adoptTime":null,"createUserId":7,"createTime":"2026-12-17 10:30:00","updateTime":"2026-12-17 10:32:10","activeStream":false,"currentTpId":null}
```

### 错误场景

**流前校验失败（普通 JSON 响应）：**

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | 请求体缺失（`缺少请求参数`） |
| 500 | `recordNo` 为空（`recordNo 不能为空`） |
| 500 | 任务不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 存在活跃生成流（`当前任务正在生成中，请先停止`） |
| 500 | 任务状态不是 `POINTS_CONFIRMED` 或 `CASES_PENDING_REVIEW`（`当前阶段不能生成用例，请先确认测试点`） |
| 500 | 需求已变化且未传 `confirmOutdated=true`（`需求已更新，当前任务基于创建时的需求内容，请确认继续或新建任务`） |
| 500 | 尚无已确认测试点（`请先确认测试点`） |
| 500 | `targetTpId` 不存在或未纳入生成（`测试点不存在或未纳入生成`） |
| 500 | 未指定 `targetTpId` 且没有待生成/失败/空白状态的测试点（`当前没有待生成的测试点（如需重新生成，请指定测试点）`） |
| 500 | 未配置或无法解析当前项目 CHAT 模型（由 AI 配置服务抛出的业务错误） |
| 500 | 并发更新时状态已被改变（`任务状态已变化，请刷新后重试`） |

**流内失败（SSE `error` 事件）：**

| 场景 | 典型 data 文案 |
|---|---|
| 单个测试点模型调用失败 | 该点 `point_done` 带 `status=FAILED` 和错误文案，继续后续点；全部候选均失败时终态 `error` 下发最终失败文案 |
| 模型调用超时 | `模型调用超时` |
| 模型输出不是合法 JSON 或字段不完整 | `模型输出格式不正确`、`模型未返回用例草稿`、`用例名称不能为空`、`用例缺少有效测试步骤`、`测试步骤需同时包含操作和预期结果` 等，作为该测试点失败原因 |
| 异步异常兜底 | `用例生成失败，请稍后重试` |
| 停止与状态并发变化 | 以 `stopped` 结束；否则 `任务状态已变化，请刷新后重试` |

### 业务限制与待确认

- 只有确认测试点后才能进入本流程；未指定 `targetTpId` 时自动跳过已 `READY` 的测试点。停止后重新调用会继续处理 `PENDING`/`FAILED` 的测试点；要重生成已成功测试点必须显式传 `targetTpId`。
- 重新生成某个测试点成功后，该测试点旧的有效草稿全部变为 `SUPERSEDED` 并从详情 `caseDrafts` 消失，新草稿的 `draftId` 为新值，前端不要保留旧 `draftId` 作为当前有效草稿。
- `case` 事件逐条下发，但最终结果以 `result` 事件（或生成结束后查询详情）为准；前端可边收边展示 `case` 草稿，但保存/采纳前需要基于最新 `result` 中的 `draftId` 与 `status`。
- 前端停止生成时不要中断 fetch 当作停止，应调用第 6 节停止接口；打断 fetch 后服务端仍继续生成。若希望恢复实时展示，调用第 7 节重连。

## 5. 保存用例草稿

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | PUT |
| 请求路径 | `/api/qa/ai/case/record/{recordNo}/drafts` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | application/json |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

在待审核用例阶段保存前端对当前有效用例草稿的编辑结果（修改、删除有效草稿、新增草稿）。请求体是提交后的完整有效草稿列表，服务端整体替换有效草稿；已失效的历史草稿由服务端保留，不需要前端回传。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `recordNo` | string（Path） | 是 | 任务编号；任务必须处于 `CASES_PENDING_REVIEW` 且无活跃生成流 |
| 请求体 | array（Body） | 是 | 当前有效草稿数组本身（不是包装对象），元素字段见「用例草稿（CaseGenCaseDraft）」；`draftId` 已有草稿必带，新增可省略；`tpId` 必须属于已确认且 `included=true` 的测试点；`caseName` 必填；`testSteps` 至少一步且每步同时有 `step` 与 `expected` |

### 请求示例

```http
PUT /api/qa/ai/case/record/cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e/drafts HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

[
  {
    "draftId": "draft_1a2b3c4d5e6f7a8b",
    "tpId": "tp_1a2b3c4d5e6f7a8b",
    "caseName": "正常登录",
    "preCondition": "已注册账号",
    "testSteps": [
      { "step": "输入正确账号密码并点击登录", "expected": "登录成功并进入首页" }
    ],
    "priority": "P1",
    "tags": "登录"
  },
  {
    "tpId": "tp_1a2b3c4d5e6f7a8b",
    "caseName": "账号为空提示",
    "preCondition": "",
    "testSteps": [
      { "step": "账号留空点击登录", "expected": "提示账号不能为空" }
    ],
    "priority": "P2",
    "tags": ""
  }
]
```

### 响应说明

`data` 为保存后的完整任务详情，状态保持 `CASES_PENDING_REVIEW`。服务端处理规则：

- 依次取旧草稿中 `status=SUPERSEDED` 的草稿保留；提交的每个元素生成/沿用有效草稿（`status=ACTIVE`），输出顺序为「历史失效草稿 + 提交的有效草稿」；
- 已有草稿按 `draftId` 匹配，保留其 `adoptedCaseId`（客户端传入的 `adoptedCaseId` 不生效）；`caseType` 强制为 `FUNCTION`；
- 未传 `draftId` 的新草稿由服务端生成 `draft_` 标识；提交重复 `draftId` 报错；提交的 `draftId` 对应历史 `SUPERSEDED` 草稿时报失效错误；
- 剔除空步骤（`step` 与 `expected` 均为空白）；只剩单边字段的步骤直接报错；`priority` 为空默认 `P1`，非法值报错；`preCondition` 原样保留（可 `null`）；`tags` 去空白后为空置为 `null`；
- 返回的 `caseDrafts` 只包含当前有效草稿。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "recordNo": "cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
    "requirementId": 8,
    "status": "CASES_PENDING_REVIEW",
    "statusLabel": "待审核用例",
    "requirementChanged": false,
    "inputSnapshot": {},
    "testPointsDraft": [],
    "testPointsConfirmed": [
      {
        "tpId": "tp_1a2b3c4d5e6f7a8b",
        "title": "正常登录",
        "description": "验证账号密码正确时可登录",
        "sourceRefs": ["登录需求"],
        "included": true,
        "sort": 0,
        "caseStatus": "READY",
        "caseError": null
      }
    ],
    "caseDrafts": [
      {
        "draftId": "draft_1a2b3c4d5e6f7a8b",
        "tpId": "tp_1a2b3c4d5e6f7a8b",
        "caseName": "正常登录",
        "preCondition": "已注册账号",
        "testSteps": [
          { "step": "输入正确账号密码并点击登录", "expected": "登录成功并进入首页" }
        ],
        "caseType": "FUNCTION",
        "priority": "P1",
        "tags": "登录",
        "status": "ACTIVE",
        "adoptedCaseId": null
      },
      {
        "draftId": "draft_9f8e7d6c5b4a3210",
        "tpId": "tp_1a2b3c4d5e6f7a8b",
        "caseName": "账号为空提示",
        "preCondition": "",
        "testSteps": [
          { "step": "账号留空点击登录", "expected": "提示账号不能为空" }
        ],
        "caseType": "FUNCTION",
        "priority": "P2",
        "tags": null,
        "status": "ACTIVE",
        "adoptedCaseId": null
      }
    ],
    "lastError": null,
    "pointsConfirmUserId": 7,
    "pointsConfirmTime": "2026-12-17 10:31:30",
    "adoptUserId": null,
    "adoptTime": null,
    "createUserId": 7,
    "createTime": "2026-12-17 10:30:00",
    "updateTime": "2026-12-17 10:33:00",
    "activeStream": false,
    "currentTpId": null
  }
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | 任务不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 任务状态不是 `CASES_PENDING_REVIEW`（`当前阶段不能修改用例草稿`） |
| 500 | 存在活跃生成流（`当前任务正在生成中，请先停止`） |
| 500 | 请求体为空（`用例草稿列表不能为空`） |
| 500 | 提交了重复的 `draftId`（`用例草稿标识重复`） |
| 500 | 提交的 `draftId` 对应已被替换的 `SUPERSEDED` 草稿（`用例草稿已失效，请刷新后重试`） |
| 500 | `tpId` 为空或不属于已确认且纳入生成的测试点（`用例草稿关联的测试点不存在`） |
| 500 | `caseName` 为空（`用例名称不能为空`） |
| 500 | 没有有效步骤（`用例至少需要一个有效测试步骤`） |
| 500 | 某一步骤只有操作或只有预期（`测试步骤需同时填写操作和预期结果`） |
| 500 | `priority` 非空且不是 P0/P1/P2（`优先级只能是 P0、P1、P2`） |
| 500 | 并发更新时状态已被改变（`任务状态已变化，请刷新后重试`） |

### 业务限制与待确认

- 请求体是草稿数组本身，且是**全量有效草稿**：删除某条有效草稿只需不把它放进提交数组；如果只提交修改后的单条草稿，其余未提交的有效草稿会被移除，前端应提交当前完整 `caseDrafts` 列表。
- 不需要回传 `SUPERSEDED` 草稿，服务端会自动保留历史；提交旧页面缓存的已失效 `draftId` 会报错，前端收到「用例草稿已失效，请刷新后重试」应重新拉取任务详情并刷新列表。
- 保存草稿会读取已确认测试点校验 `tpId`；保存不会推进到 `COMPLETED`，也不会触发采纳。采纳接口读取的是本接口保存后的服务端草稿，前端编辑后必须先保存再采纳。
- 保存成功后建议用返回的 `data` 覆盖页面状态，以刷新新增草稿的 `draftId` 和规范化后的 `tags` 等字段。

## 6. 停止生成

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/case/stop` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无请求体 |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

请求停止任务当前活跃的测试点生成或用例生成流。停止是异步生效：接口成功表示已发出停止信号，后台生成线程收尾后通过 SSE 下发 `stopped` 并落回稳定状态；没有活跃流时幂等返回成功，并尝试回收中断残留的生成中状态。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `recordNo` | string（Query） | 是 | 任务编号 |
| `tpId` | string（Query） | 否 | 指定正在生成的测试点。仅用例逐点生成时可传，且必须等于当前正在生成的测试点（来自详情 `currentTpId` 或 `point_start` 事件）；不匹配报错。测试点生成阶段、批量生成想全部停止时不要传 |

### 请求示例

```http
POST /api/qa/ai/case/stop?recordNo=cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

指定停止当前用例生成测试点：

```http
POST /api/qa/ai/case/stop?recordNo=cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e&tpId=tp_1a2b3c4d5e6f7a8b HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

`data` 为 `null`。有活跃流时向该流发出停止信号后返回成功；无活跃流时直接返回成功（同时可能把残留的 `POINTS_GENERATING`/`CASES_GENERATING` 恢复为稳定态并写入 `lastError="上次生成已中断"`）。停止后的具体状态变化见「交互流程与状态流转」中的停止规则和 SSE `stopped` 事件。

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
| 500 | `recordNo` 缺失或为空（`recordNo 不能为空`） |
| 500 | 任务不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 传入的 `tpId` 与当前活跃流正在生成的测试点不一致（`指定测试点当前未在生成`） |

### 业务限制与待确认

- 返回 `code=200` 不代表任务状态已经恢复，前端收到成功响应后应等待当前 SSE 的 `stopped` 事件；若流连接已断开，应通过查询详情或第 7 节重连获取最终状态。不要在停止请求成功后立即把本地状态改成「已停止」并丢弃流中可能已产出的草稿，最终以详情/`stopped` 后的查询为准。
- `tpId` 可选不是按任务过滤：当前实现只校验传入值是否等于活跃流 `currentTpId`；批量停止或测试点阶段停止请省略。
- 停止后再次生成会从待生成/失败的测试点继续；已 `READY` 的测试点不会自动重建。

## 7. 流式重连或查询阶段结果

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | GET |
| 请求路径 | `/api/qa/ai/case/stream` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无请求体 |
| 响应媒体类型 | `text/event-stream`（流前校验失败时为 application/json 统一响应） |

### 接口用途

页面刷新、SSE 断线或轮询恢复时，用任务编号重新接入生成流：存在活跃生成流时回放本次生成已产生的全部事件并接续实时事件；没有活跃生成流时直接返回阶段事件与最新完整任务详情后结束。也可用作查询当前阶段结果的兜底手段。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `recordNo` | string（Query） | 是 | 任务编号 |
| `tpId` | string（Query） | 否 | 兼容保留参数，当前后端实现未使用，可不传 |

### 请求示例

```http
GET /api/qa/ai/case/stream?recordNo=cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Accept: text/event-stream
```

### 响应说明

- 有活跃流：返回 `text/event-stream`，按时间顺序从头回放缓冲的事件（`record`、`stage`、`delta`、`point_start`、`case`、`point_done` 等）随后继续推送新事件，最后以 `result`/`error`/`stopped` 终止并关闭。重连会重复收到之前看过的事件，前端应按事件类型幂等处理。
- 无活跃流：返回两条事件后关闭：

```text
event:stage
data:{"stage":"TEST_POINTS"}

event:result
data:{"recordNo":"...","status":"...","statusLabel":"...","requirementChanged":false,...}
```

其中 `stage` 由任务状态决定：`POINTS_GENERATING` 或 `POINTS_PENDING_CONFIRM` 返回 `{"stage":"TEST_POINTS"}`；其余状态（已确认测试点及之后）返回 `{"stage":"CASES"}`。随后 `result` 的 data 为完整任务详情（同第 8 节响应 `data`）。如果读取时任务为生成中但服务端活跃流已不存在，会先执行中断恢复再返回恢复后的详情（`lastError="上次生成已中断"`）。

### 成功响应示例

无活跃流时：

```text
event:stage
data:{"stage":"TEST_POINTS"}

event:result
data:{"recordNo":"cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e","requirementId":8,"status":"POINTS_PENDING_CONFIRM","statusLabel":"待确认测试点","requirementChanged":false,"inputSnapshot":{},"testPointsDraft":[],"testPointsConfirmed":[],"caseDrafts":[],"lastError":null,"pointsConfirmUserId":null,"pointsConfirmTime":null,"adoptUserId":null,"adoptTime":null,"createUserId":7,"createTime":"2026-12-17 10:30:00","updateTime":"2026-12-17 10:30:00","activeStream":false,"currentTpId":null}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | `recordNo` 为空（`recordNo 不能为空`） |
| 500 | 任务不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |

以上流前错误按普通 JSON 统一响应返回。

### 业务限制与待确认

- 活跃流重连采用从头回放机制，不是从上次断开位置续传；前端必须把重复的 `case`/`delta` 等事件处理为幂等（建议重连时先清空本次生成的临时增量展示，再以 `case`/最终 `result` 重建草稿列表，或直接忽略回放中的中间事件只等终态/最新 `result`）。
- 没有活跃流时接口只返回 `stage` 与 `result` 两条事件后关闭，不会保持长连接；若前端希望持续看到生成进度，应监听当前 POST 流；断线后重连成功后再保持连接直到终态。
- 重连成功只代表接上了事件流，最终任务状态仍以 `result` 或查询详情为准。

## 8. 查询任务详情

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | GET |
| 请求路径 | `/api/qa/ai/case/record/{recordNo}` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无请求体 |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

按任务编号查询当前项目内某个任务的完整状态，包括状态与中文标签、需求快照、需求是否已变更、测试点草稿、已确认测试点、当前有效用例草稿、最近错误、确认/采纳信息与活跃流信息。用于页面进入、刷新、断线恢复、停止或生成结束后刷新状态。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `recordNo` | string（Path） | 是 | 任务编号；任务不存在、已删除或已逻辑删除时返回「数据不存在」 |

### 请求示例

```http
GET /api/qa/ai/case/record/cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

`data` 为完整任务详情，字段见「任务详情（view）」。查询时若任务状态为 `POINTS_GENERATING` 或 `CASES_GENERATING` 且服务端无活跃流，会先自动恢复为稳定态并将 `lastError` 置为「上次生成已中断」，然后用恢复后的数据返回。`requirementChanged` 为每次实时计算。`caseDrafts` 只包含当前有效草稿，不包含 `SUPERSEDED` 历史草稿。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "recordNo": "cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
    "requirementId": 8,
    "status": "CASES_PENDING_REVIEW",
    "statusLabel": "待审核用例",
    "requirementChanged": false,
    "inputSnapshot": {
      "requirement": {
        "id": 8,
        "reqCode": "REQ-001",
        "title": "登录需求",
        "description": "支持账号密码登录",
        "priority": "P1",
        "version": 1
      },
      "relatedRequirements": [
        {
          "id": 9,
          "reqCode": "REQ-002",
          "title": "账号安全",
          "description": "密码错误次数限制",
          "priority": "P2",
          "version": 1,
          "relation": "CHILD"
        }
      ],
      "knowledge": [],
      "requirementFingerprint": "4f9d...64位十六进制...",
      "capturedAt": "2026-12-17T02:30:00.123Z"
    },
    "testPointsDraft": [
      {
        "tpId": "tp_1a2b3c4d5e6f7a8b",
        "title": "正常登录",
        "description": "验证账号密码正确时可登录",
        "sourceRefs": ["登录需求"],
        "included": true,
        "sort": 0,
        "caseStatus": "READY",
        "caseError": null
      }
    ],
    "testPointsConfirmed": [
      {
        "tpId": "tp_1a2b3c4d5e6f7a8b",
        "title": "正常登录",
        "description": "验证账号密码正确时可登录",
        "sourceRefs": ["登录需求"],
        "included": true,
        "sort": 0,
        "caseStatus": "READY",
        "caseError": null
      }
    ],
    "caseDrafts": [
      {
        "draftId": "draft_1a2b3c4d5e6f7a8b",
        "tpId": "tp_1a2b3c4d5e6f7a8b",
        "caseName": "正常登录",
        "preCondition": "已注册账号",
        "testSteps": [
          { "step": "输入正确账号密码并点击登录", "expected": "登录成功并进入首页" }
        ],
        "caseType": "FUNCTION",
        "priority": "P1",
        "tags": "登录",
        "status": "ACTIVE",
        "adoptedCaseId": null
      }
    ],
    "lastError": null,
    "pointsConfirmUserId": 7,
    "pointsConfirmTime": "2026-12-17 10:31:30",
    "adoptUserId": null,
    "adoptTime": null,
    "createUserId": 7,
    "createTime": "2026-12-17 10:30:00",
    "updateTime": "2026-12-17 10:32:10",
    "activeStream": false,
    "currentTpId": null
  }
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | `recordNo` 为空（`recordNo 不能为空`） |
| 500 | 任务不存在或已删除（`数据不存在`） |
| 500 | 任务属于其他项目（`无权操作该项目数据`） |

### 业务限制与待确认

- 详情接口可频繁调用，适合生成结束后、停止后、操作冲突报「任务状态已变化，请刷新后重试」后重新同步页面状态。
- `activeStream=true` 只表示当前服务端存在活跃流（内存态）；测试点生成时 `currentTpId=null`，用例生成时可能为当前测试点 `tpId` 或尚未开始时为 `null`。
- 详情不返回 `SUPERSEDED` 草稿、不返回任务所属 `projectId`（项目范围由请求头确定）、不返回 `updateUserId`。

## 9. 查询任务列表

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | GET |
| 请求路径 | `/api/qa/ai/case/records` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无请求体 |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

查询当前项目内的用例生成任务列表，可按需求 ID 过滤，用于需求详情页展示该需求的历史生成任务、任务重命名/继续/删除入口和任务状态概览。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `requirementId` | number（Query） | 否 | 需求 ID 过滤；不传返回当前项目下全部需求的任务 |

### 请求示例

```http
GET /api/qa/ai/case/records?requirementId=8 HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

`data` 为任务摘要数组，按 `createTime` 倒序、`id` 倒序排列，最多返回 50 条，不分页。元素字段见「任务列表摘要」。查询每个任务时同样会执行生成中中断状态的自动恢复，并实时计算 `requirementChanged`。已删除任务不返回。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "recordNo": "cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
      "requirementId": 8,
      "status": "CASES_PENDING_REVIEW",
      "statusLabel": "待审核用例",
      "requirementChanged": false,
      "testPointCount": 4,
      "includedPointCount": 3,
      "activeDraftCount": 6,
      "adoptedCaseCount": 0,
      "lastError": null,
      "adoptTime": null,
      "createTime": "2026-12-17 10:30:00",
      "updateTime": "2026-12-17 10:32:10",
      "activeStream": false
    }
  ]
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |

### 业务限制与待确认

- 只返回当前 `X-Project-Id` 项目、未删除的任务；最多 50 条且无分页参数，前端如需更多历史需按需求筛选或调整后端。
- 列表摘要不含 `inputSnapshot`、测试点列表、草稿列表和 `currentTpId`；进入任务页面后应再调用详情接口获取完整数据。
- 列表的 `testPointCount` 在已确认后按 `testPointsConfirmed` 统计，否则按 `testPointsDraft` 统计；`includedPointCount` 统计 `included != false` 的测试点；`activeDraftCount` 只统计当前有效草稿；`adoptedCaseCount` 统计已回写正式用例 ID 的草稿数。

## 10. 采纳用例草稿

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/qa/ai/case/adopt` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` + `qa:testcase:create`（同时满足） |
| Content-Type | application/json |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

将任务中指定的有效用例草稿批量转为正式功能测试用例并写入用例库，回写草稿对应的正式用例 ID，任务状态变为 `COMPLETED`。接口在事务中执行，任一条保存失败会整体回滚。对已完成任务重复提交已采纳过的同一批草稿是幂等的。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `recordNo` | string（Body） | 是 | 任务编号 |
| `draftIds` | string[]（Body） | 是 | 要采纳的草稿 ID 列表，至少一个；服务端去空白、去重；必须都是当前有效（`ACTIVE`）且未采纳的草稿；不能为空或全为空白 |
| `confirmOutdated` | boolean（Body） | 否 | 任务 `requirementChanged=true` 时必须传 `true` 才能继续；否则报错 |

### 请求示例

```http
POST /api/qa/ai/case/adopt HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

{
  "recordNo": "cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
  "draftIds": [
    "draft_1a2b3c4d5e6f7a8b",
    "draft_9f8e7d6c5b4a3210"
  ],
  "confirmOutdated": false
}
```

### 响应说明

`data` 对象：

| 字段 | 类型 | 业务含义 |
|---|---|---|
| `recordNo` | string | 任务编号 |
| `status` | string | 固定为 `COMPLETED` |
| `adopted` | array | 采纳结果列表，每项 `{ draftId: string, caseId: number }` |
| `caseIds` | number[] | 本次采纳生成的正式用例 ID 列表，顺序与 `adopted` 一致 |

成功时正式用例写入现有 `test_case`：`caseType=FUNCTION`，`requirementId` 为任务关联需求 ID，`caseName`/`preCondition`/`testSteps`/`priority`/`tags` 取自草稿；草稿回写 `adoptedCaseId`；任务写入 `adoptUserId`、`adoptTime` 并置为 `COMPLETED`。返回中不包含正式用例完整内容，前端需要详情时可调用现有用例详情接口或跳转到用例编辑页（使用 `caseId`）。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "recordNo": "cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e",
    "status": "COMPLETED",
    "adopted": [
      {
        "draftId": "draft_1a2b3c4d5e6f7a8b",
        "caseId": 1001
      },
      {
        "draftId": "draft_9f8e7d6c5b4a3210",
        "caseId": 1002
      }
    ],
    "caseIds": [1001, 1002]
  }
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 缺少项目上下文（`缺少项目上下文`） |
| 500 | 请求体缺失（`缺少请求参数`） |
| 500 | `recordNo` 为空（`recordNo 不能为空`） |
| 500 | 任务不存在/已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 存在活跃生成流（`当前任务正在生成中，请先停止`） |
| 500 | `draftIds` 缺失、为空或去空白去重后为空（`请选择要采纳的用例草稿`） |
| 500 | 任务已完成，但请求中存在未采纳或已失效的草稿（`所选草稿未采纳或已失效，请刷新后重试`） |
| 500 | 非已完成任务状态不是 `CASES_PENDING_REVIEW`（`当前阶段不能采纳用例`） |
| 500 | 需求已变化且未传 `confirmOutdated=true`（`需求已更新，当前任务基于创建时的需求内容，请确认继续或新建任务`） |
| 500 | 请求的草稿不存在、已失效（非 `ACTIVE`）（`用例草稿不存在或已失效，请刷新后重试`） |
| 500 | 请求的草稿已经采纳过（`所选用例草稿已采纳，请勿重复提交`） |
| 500 | 草稿名称为空（`用例草稿名称不能为空`） |
| 500 | 草稿优先级非法（`用例草稿优先级不合法`） |
| 500 | 草稿没有步骤（`用例草稿缺少测试步骤`） |
| 500 | 草稿步骤缺少操作或预期（`用例草稿步骤不完整，请先编辑保存`） |
| 500 | 保存正式用例失败（沿用用例服务返回的错误文案，或兜底 `保存正式用例失败`） |
| 500 | 并发更新时状态已被改变（`任务状态已变化，请刷新后重试`） |

### 业务限制与待确认

- 采纳读取服务端 `caseDrafts` 中已保存的草稿，前端本地未保存的修改不会生效；采纳前请先调用第 5 节保存草稿并处理返回的最新草稿列表。
- 一次采纳请求成功即把任务置为 `COMPLETED`；当前版本没有「部分采纳后继续采纳剩余草稿」的流程，未在本次 `draftIds` 中选择的有效草稿会保留在详情中但任务已不可再次采纳。前端应在采纳前引导用户勾选全部要入库的草稿，一次提交；采纳后页面切换为完成态，展示已采纳映射与跳转正式用例入口。
- `requirementChanged=true` 时不要自动传 `confirmOutdated=true`，需用户确认「按原需求继续」后再提交。
- 权限同时需要 `qa:ai:use` 与 `qa:testcase:create`；前端按钮应同时校验这两个权限，缺少 `qa:testcase:create` 时隐藏或禁用采纳按钮（接口无权限返回 `403`）。
- 事务内任一正式用例保存失败会回滚全部已保存项并返回失败，不会出现部分入库；前端重试前建议刷新任务详情确认草稿与状态。

## 11. 删除任务

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | DELETE |
| 请求路径 | `/api/qa/ai/case/record/{recordNo}` |
| 登录要求 | 是 |
| 允许权限 | `qa:ai:use` |
| Content-Type | 无请求体 |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

逻辑删除当前项目内未产出正式用例的生成任务记录。任务已完成或任意草稿已有正式用例 ID 时不允许删除；任务正在生成时会先请求停止活跃流，再逻辑删除。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `recordNo` | string（Path） | 是 | 任务编号；任务不能是 `COMPLETED`，且任意草稿（含历史草稿）不能已有 `adoptedCaseId` |

### 请求示例

```http
DELETE /api/qa/ai/case/record/cg_8f3a9c2e4b7d4c1a9d2f6e8b0a1c2d3e HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

`data` 为 `null`。成功后任务逻辑删除（`is_deleted=1`、写入 `deleted_at`），后续列表、详情、流接口均视为不存在；不影响已经写入正式用例库的数据（此类任务本来也不允许删除）。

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
| 500 | `recordNo` 为空（`recordNo 不能为空`） |
| 500 | 任务不存在或已删除（`数据不存在`），或属于其他项目（`无权操作该项目数据`） |
| 500 | 任务状态为 `COMPLETED`（`已完成的任务不能删除`） |
| 500 | 任意草稿已有 `adoptedCaseId`（`已采纳正式用例的任务不能删除`） |
| 500 | 条件更新时状态被并发改变（`任务状态已变化，请刷新后重试`） |

### 业务限制与待确认

- 已完成任务不可删除；已有正式用例关联的任务不可删除。前端在任务详情状态为 `COMPLETED` 时隐藏或禁用删除按钮，其余状态可删除但建议二次确认。
- 删除正在生成的任务会先请求停止活跃流，再逻辑删除；前端删除成功后应关闭流或取消订阅并返回列表。后台线程可能仍会推送收尾事件，但任务已被逻辑删除，不应再展示。
- 删除后无法恢复；历史任务记录不再出现在列表和详情中。

## 待确认事项

1. **前端旧契约改造**：旧 `frontEnd/src/api/MyApi/aiCase.ts` 的 `generateCaseStream`、`appendCaseStream`、`regenerateAiCaseStream`、`getReqSummary`、`auditCoverage`、`archiveRecord`、`deleteAiCaseRecord` 对应后端未实现接口，需改为本文接口；`streamCases` 的 `onThinking`/`onDimensions`/`onRoundStart`/`onRoundDone`/`onAudit`/`onReview`/`onRefine`/`onTool` 等旧回调已无对应事件，`onCase`/`onResult`/`onPointStart`/`onPointDone`/`onError`/`onStopped`/`onRecord`/`onStage` 可保留但需按本文事件载荷解析。
2. **SSE 解析改造**：`delta` 的 `data` 需先 `JSON.parse` 成字符串再展示；`error`/`stopped` 的 `data` 是纯文本不能 `JSON.parse`；`result` 是完整任务详情；没有 `[DONE]` 与心跳；断开连接不代表停止。需确认前端公共 SSE 封装对无终态关闭有错误兜底。
3. **确认测试点前先保存**：确认接口不接收测试点内容，只确认服务端草稿；前端交互必须保证「保存草稿成功」后再调用确认，否则用户编辑会丢失。确认后不可逆（当前版本无重开入口），确认前需提示。
4. **采纳一次完成**：任一次采纳成功后任务即 `COMPLETED`，其余未选中草稿不能再采纳；需确认产品/前端交互是否要求「勾选全部后一次采纳」，若需要分批采纳需调整后端状态流转后再行对接。
5. **需求变更确认**：`requirementChanged=true` 时只对确认测试点、生成用例、采纳三个接口强制 `confirmOutdated=true`；前端需自行弹窗确认并显式传 `true`，不要静默带过。
6. **数据库与联调未验证**：`backEnd/sql/2026-12-17-ai-casegen.sql` 尚未在真库执行，JSONB 读写、事务锁与真实模型调用仅通过编译与单元测试验证；前端联调前需执行脚本并配置当前项目（或平台级）`CHAT` 默认模型。列表摘要「已采纳数量」、知识库快照字段在当前环境未实跑，以联调结果为准。
