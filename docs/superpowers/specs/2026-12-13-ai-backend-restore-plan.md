# AI 后端能力恢复方案

日期：2026-12-13
状态：待评审（技术栈已定：Spring AI 2.1；首期范围：普通 AI 对话；评审暂缓）
分支基线：`backend_dev`（HEAD `59a9120`）

## 1. 背景

### 1.1 现状

- 提交 `4be2c39`（后端剥离全部 AI 功能）删除了全部 AI 业务实现，随后 `b0c730a` 引入 Spring AI 2.1、`0155f4b` 恢复模型配置。当前后端只剩 `platform-ai` 的 8 个文件与 `/ai/config` 5 个端点，数据表只剩 `ai_config`。
- 前端 AI 页面与接口封装完整保留：`frontEnd/src/api/MyApi/ai.ts`、`aiAgent.ts`、`aiCase.ts`、`aiApiCase.ts`、`aiSceneDerive.ts`、`aiStream.ts`，页面为 `/ai/workbench`、caseGen、review、skills、mcp。
- 前端调用的业务接口后端全部 404，页面不可用。
- 历史实现（`4be2c39^`）完整：约 70 个端点、11 张表、SSE 断线恢复/停止/计量/权限齐备。前端契约是恢复目标；旧后端代码仅作业务逻辑参考，不复用、不兼容。

### 1.2 两个关键事实（决定方案形态）

1. **技术栈已换代**：被剥离的业务代码基于 LangChain4j（`langchain4j-open-ai`、`-agentic`、`-mcp`、`-qdrant`、`-easy-rag`）；当前底座是 Spring AI 2.1.0（`spring-ai-openai` + `openai-java-client-okhttp`），`ModelManager` 已基于 Spring AI 实现两级回落。
2. **数据库已从 MySQL 切到 PostgreSQL 18+**：历史 AI 表 DDL 是 MySQL 方言，需重写为 PG；schema 头部已预留“AI 功能回归时再启用 pgvector 扩展”。

因此本方案是：**以 Spring AI 2.1 为唯一模型底座重新实现调用层；旧 AI 残留（LangChain4j 代码、旧表、旧数据）一律不考虑；业务规则与文案作为需求输入参考重写。**

### 1.3 目标 / 非目标

目标：

- 恢复前端已固化的 AI 接口契约（分阶段交付，首期只做普通 AI 对话），SSE 事件协议不变。
- 技术栈统一为 Spring AI 2.1，不重新引入 LangChain4j。
- 项目隔离、记录锚点、用量计量、权限、断线恢复等横切能力一并恢复。

非目标：

- 不改前端 AI 页面交互与路由（配置页除外，见 §7）。
- 不恢复 Qdrant；RAG 改用 pgvector（Phase 5，可裁）。
- 不考虑任何旧 AI 残留：LangChain4j 代码与依赖、旧表数据、旧消息格式不迁移、不兼容；如库中存在残留表，按新结构重建（执行前确认无有价值数据）。

## 2. 架构决策（D1 已定，D2–D4 待审）

### D1 技术栈：Spring AI 2.1 单栈（已定）

- 不引入 LangChain4j，也不恢复 Qdrant；`spring-ai-openai` + 官方 OpenAI Java client 是唯一模型调用栈。
- 旧 AI 残留不考虑：旧代码不复用、旧表旧数据不迁移。
- 适配层全部新写：Agent（ChatClient + ToolCallback + ChatMemory）、评审（结构化输出 + 并行编排）、知识库（pgvector）。
- 业务规则（用例生成 prompt 思路、检查表、覆盖审查规则、字段映射）作为需求输入重写，不直接搬运类。
- 工作量集中在 Agent、评审、知识库三个框架耦合点；用例生成的解析/校验/映射逻辑需按新代码结构重写，测试覆盖相应增加。

### D2 模型配置：沿用现有 Spring AI 实现（已定）

后端 `/ai/config`（`setDefault`、同 `project_id+config_type` 单默认、两级回落）保持不变，不改模型配置实现。只做前端配置页对齐：`GET /ai/config` → `/ai/config/list`、`test` 改 query `id`、`activate/deactivate` → `setDefault`。

### D3 评审：暂缓（首期不做）

评审整体后置；双轨保留还是收敛到 Agent 单流，待普通对话与用例链路稳定后另行拍板。接口清单与验收标准保留在 Phase 4，届时直接复用。首期前端评审入口保持现状；若要避免 404 体验，可临时隐藏菜单，待排期后再放开。

### D4 Skill / 知识库 / MCP 首期范围（建议）

| 能力 | 建议 |
|---|---|
| Skill 配置与自定义（7 端点） | Phase 5，低优先级；`GET /ai/skill/list` 从未有后端实现，需产品决定补或删 |
| 知识库 RAG（8 端点） | 可裁。依赖 pgvector + EMBEDDING 配置 + 索引运维，成本最高 |
| MCP 页面（`GET /api/mcp/tools`） | 从未有后端实现，建议下线页面或明确排期 |

## 3. 目标架构

```
platform-starter
 ├─ platform-qa
 │   ├─ qa/ai/agent       Agent 会话/对话/工具（Spring AI ChatClient + ToolCallback）
 │   ├─ qa/ai/casegen     功能用例生成（四阶段 + 兼容旧链路）
 │   ├─ qa/ai/review      Agent 单流评审
 │   └─ qa/aireview       4 专家并行评审
 ├─ platform-automation
 │   ├─ ai/apiCase        接口用例生成
 │   └─ ai/scene          UI 场景派生
 └─ platform-ai（AI 内核）
     ├─ config            ModelManager（已有）+ 用量采集 + 场景标记
     ├─ stream            AiStreamBuffer / Registry（停止/回放/重连）
     ├─ memory            ai_chat_memory 持久化（Spring AI 消息格式）
     ├─ skill             Skill 配置/定义
     └─ knowledge         知识库 + pgvector（Phase 5）
```

依赖调整：当前 `platform-automation`、`platform-qa` 均未依赖 `platform-ai`（仅 starter 直接依赖），需在两者 pom 中显式加入 `platform-ai`。

### 3.1 框架耦合点改写对照

旧实现仅作为行为参考，下表逐项在新栈上重新实现：

| 历史（LangChain4j） | 新实现（Spring AI 2.1） |
|---|---|
| `AiServices` / `TokenStream` 流式 | `ChatClient.prompt().stream().content()` → `Flux<String>` → `SseEmitter` |
| 自定义 `AgentTool` 接口 | `ToolCallback` / `@Tool` + 薄注册表（保留白名单与事件） |
| `ChatMemoryStore`（MySQL JSON） | Spring AI `ChatMemory` + 自研 Repository（同表 `ai_chat_memory`，新 JSON 格式） |
| 结构化输出（`@Description` record） | `BeanOutputConverter` / `.entity(Class)`，保留容错解析与 guard |
| `ChatModelListener` 计量、`SceneStampingChatModel` | ChatClient Advisor / ChatModel 装饰器捕获 usage，写 `ai_usage_log` |
| `McpToolProvider` | Spring AI MCP client（若做 MCP） |
| Qdrant | `spring-ai` pgvector store（`CREATE EXTENSION vector`） |

### 3.2 需保留的业务规则（重写实现，不搬运代码）

以下内容属于业务知识，作为需求输入在新代码中重新实现，不引用旧类、旧依赖：

- 功能用例：草稿字段结构（`draftId/caseName/testSteps/designMethod/coverPoints/enumFallback/...`）、流式 JSON 解析与容错、覆盖审查规则、维度点构建与自动补轮规则、与已有用例去重规则
- 接口用例：草稿字段结构（header/query/bodyJson/assertions/extractions）、接口定义/兄弟接口/已有用例三类上下文来源、采纳映射规则
- 场景派生：提示词约束、幻觉元素剔除与 `warning` 语义、元素上限 200 / 业务规则 2000 字
- 评审：检查表与专家维度、评分展示口径、需求补写（patch）规则、prompt 注入防护
- 横切：SSE 缓冲的停止/回放/重连语义（按前端事件契约重新实现）

## 4. 分阶段计划

> 各阶段中的事件名沿用旧称，仅作范围说明；实际实现一律按《[AI SSE 前后端交互规范](./2026-12-13-ai-sse-protocol-spec.md)》（Vercel UI Message Stream v1）映射为标准 part 与 `data-*`。

### Phase 0：数据库 + AI 内核（阻塞项）

范围：

- 首期 PG DDL（`2026-12-13-ai-chat.sql`）：仅 `ai_usage_log` 与权限种子；旧版 `ai_chat_session`/`ai_chat_message`/`ai_chat_memory` 已删除并 `drop`（2026-12-13 变更）。会话与消息改由 Spring AI Session 承载，详见《[AI 会话持久化切换到 Spring AI Session](./2026-12-13-ai-session-springai-migration.md)》。其余 AI 表随对应 Phase 增量建；`knowledge_chunk` 的 pgvector 列在 Phase 5 再引入。`qa:ai:use` 权限恢复，并同步给存量 `project_member` 角色。
- 权限种子：`qa:ai:use`、`knowledge:view/create/update/delete`、`auto:api:*`/`auto:scene:create` 已有则跳过。
- `platform-ai`：
  - 新写流式缓冲与重连支撑（`AiStreamBuffer`/`Registry`/`ReattachSupport` 语义），适配 `SseEmitter`。
  - `SceneContext`（场景标记，异步线程可恢复）。
  - `UsageRecordingAdvisor`：写 `ai_usage_log`（scene/user/team/project/tokens/model/duration/finishReason）。
  - 会话持久化改用 Spring AI `SessionService`（`AI_SESSION*`，见迁移方案）。
  - `ModelManager` 扩展：暴露带 advisor 的 `ChatClient`、`EmbeddingModel`；保留 `buildChatModel` 供连通性测试。
- `platform-automation`、`platform-qa` pom 增加 `platform-ai` 依赖。

验收：

- `psql -f 2026-12-13-ai-chat.sql` 通过；首期 4 张 AI 表、`qa:ai:use` 权限与角色关联齐全。
- 单测：buffer 停止/回放、usage advisor 落库、memory 读写。
- `/ai/config` 全量 curl 回归：list/save/setDefault/delete/test。

### Phase 1：普通 AI 对话（首期，P0）

端点（`/qa/ai/agent`，权限 `qa:ai:use`）：

| 方法 路径 | 入参 | 事件/出参 |
|---|---|---|
| POST `/session` | `{title?}` | 会话 |
| GET `/sessions` | — | 项目内会话列表 |
| DELETE `/session/{id}` | — | 逻辑删除 |
| GET `/session/{id}/messages` | — | 消息列表（role/content/errorMsg） |
| POST `/chat`（SSE） | `{sessionId, message, partialContent?, retry?, skillScene?}` | `delta / done / error / stopped` |
| POST `/chat/stop` | `{sessionId}` | 协作式取消 → `stopped` |
| GET `/session/{id}/stream-status` | — | `{active}` |
| POST `/chat/resume`（SSE） | `{sessionId}` | `restore` → `delta` → `done` |

实现要点：

- `AgentService` 用 `ChatClient` + `ChatMemory`，纯多轮对话，不挂工具、不做 RAG。
- 消息持久化：user 消息入库 → 流式回复 → assistant 消息入库；失败写 `errorMsg`。
- `skillScene` 兼容接收但首期不生效；`retry=true` 时重跑最后一条 user 消息。
- 用量计量、项目隔离、跨项目拒绝按 §6 执行。

验收：

- UI：新建会话 → 发送 → 流式回复 → 多轮上下文正确 → 停止 → 刷新页面经 `stream-status` + `resume` 恢复。
- SQL：`AI_SESSION`（metadata 含 projectId/title）与 `AI_SESSION_EVENT` 数据正确，`ai_usage_log` 有记录。
- 跨项目：A 项目 sessionId + B 项目头 → 拒绝。
- 流中不出现 `tool / citations` 事件，前端无感知。

### Phase 1.5：Agent 工具与卡片（次期，P0）

- `ToolCallbackProvider` 工具集：`search_requirements / search_cases / search_apis / search_bugs / search_knowledge / get_requirement_trace / create_test_case / start_casegen / start_api_case_generation / start_review / ask_case_gen_type`。
- SSE 增发 `tool / tool_result / citations / skill_invalid`；工具结果白名单下发前端。
- `POST /session/{id}/card` 卡片持久化（cardType 校验、messageId 原地更新）。
- `AskCaseGenTypeTool`、`SearchApisTool` 支撑类型选择卡与接口候选卡；`start_*` 工具只返回跳转参数，不触发长任务。
- 依赖：Phase 1 完成；`start_casegen` 等跳转目标随 Phase 2/3/4 上线。

验收：

- 问“生成测试用例”出现类型卡；问“给 XX 接口生成用例”出现接口候选卡。
- 工具调用事件序列正确，卡片状态回写生效。

### Phase 2：功能用例生成（P0）

端点（`/qa/ai/case`）：

- 主链路：`POST /points/stream`、`PUT /record/{recordNo}/testPoints`、`POST /cases/stream`、`GET /record/{recordNo}`、`GET /stream?recordNo`、`PUT /record/{recordNo}/drafts`、`POST /auditCoverage`
- 管理/兼容：`POST /generate`、`/append`、`/regenerate`、`/adopt`、`GET /records`、`POST /stop`、`/deleteRecord`、`/archive`、`GET /req-summary/{reqId}`

实现要点：

- 恢复 `ai_generation_record` 锚点规则：采纳只传 `recordNo`，实体归属由后端反查；24h 过期（ACTIVE→EXPIRED）；`stage` 状态机做并发控制。
- 流式事件严格对齐 `aiCase.ts`：`delta/thinking/case/result/record/stage/dimensions/round_start/round_done/point_start/point_done/audit/tool/error/stopped`；`cases/stream` 超时 900s。
- 按旧行为重写 parser/auditor/dimension board；`CaseDraft → test_case` 字段映射与枚举兜底（`enumFallback`）保留。
- 停止：buffer key `recordNo` 或 `recordNo_tpId`。

验收：

- UI 全链路：需求 → 维度点 → 用例生成 → 就地编辑 → 采纳入库 → 用例列表可见。
- 断线：生成中刷新页面 → `GET /stream` restore 恢复全量并接续。
- SQL：`ai_generation_record.stage/adopted_detail`、`ai_adoption_detail`、`test_case` 数据一致。
- 契约测试：按 SSE 事件序列断言（含终态兜底）。

### Phase 3：接口用例 + 场景派生（P1）

- `platform-automation/ai/apiCase` 8 端点：`generate/append/stream/stop/regenerate/deleteRecord/adopt/records`；权限 `auto:api:create|view`；采纳映射 `api_request(source_drat_id=接口ID)`。
- `platform-automation/ai/scene` 2 端点：`derive`（SSE：delta/warning/result）、`derive/save`；校验元素 ≤200、bizRules ≤2000 字、coverage 枚举；幻觉元素剔除并 `warning`。
- 派生落库自动建「AI派生场景」目录，`scene.derive_from` 标记。

验收：

- 接口用例：生成 → 采纳 → 接口用例列表可见，断言/提取字段完整。
- 场景派生：超限拒绝、幻觉元素剔除告警、落库后步骤元素引用正确。

### Phase 4：需求评审（暂缓，待拍板）

本节清单保留作参考，暂不排期。

- Agent 单流 `/qa/ai/review/agent`：`chat`、`clear-memory`、`finalize`、`progress-status`、`resume-progress`；SSE `status/progress/restore/done/error`；finalize 将需求置 `ai_review_status=FINALIZED` 并只保留最新记录。
- 4 专家并行 `/qa/ai/review`：`stream`、`attach`、`stop`、`resume`、`list`、`latest`、`{id}` GET/DELETE、`active`、`patch`；SSE `expert_start/expert_retry/expert_done/aggregating/done/reused/error/ping(15s)`；`contentHash` 幂等复用。
- 结构化输出用 Spring AI entity + 容错解析；专家并行用线程池 + `CompletableFuture`（Java 17，无虚拟线程）。

验收：

- 两套评审 SSE 事件序列正确；停止/续跑/重连可用。
- 同需求未修改二次评审命中 `reused`；finalize 后历史清理符合规则。
- `/patch` 返回可追加段落。

### Phase 5：Skill / 知识库 / MCP（P2，可裁）

- Skill：`/ai/skill-config/list|usage`、`/ai/skill-def` CRUD + toggle；`GET /ai/skill/list` 补实现或删前端调用。
- 知识库：8 端点；`spring-ai` pgvector store + `CREATE EXTENSION vector`；索引状态机 `PENDING/INDEXING/READY/PARTIAL/FAILED`；`citations` 事件。
- MCP：`GET /api/mcp/tools` 补接口或下线页面。

## 5. 数据库变更清单

| 表 | 来源 | 说明 |
|---|---|---|
| `ai_config` | 已存在 | 不变 |
| `AI_SESSION` / `AI_SESSION_INDEX` / `AI_SESSION_EVENT` | Spring AI Session（官方 schema） | 会话/消息/记忆统一走官方三表；旧 `ai_chat_*` 表删除 |
| `ai_generation_record` | 历史 | 锚点 + stage + 24h 过期 |
| `ai_adoption_detail` | 历史 | 采纳明细 |
| `ai_requirement_review` | 历史 | 评分/检查表/专家状态 |
| `ai_skill_definition` | 历史 | 项目级自定义 Skill |
| `ai_usage_log` | 历史 | 计量 |
| `knowledge_doc` / `knowledge_chunk` | 历史 | Phase 5；chunk 表按 pgvector 列类型调整 |

统一要求：`project_id` 索引；逻辑删除列沿用现有约定；`update_time` 触发器复用 `touch_update_time()`。

## 6. 横切要求

1. **项目隔离**：所有查询带 `project_id`；`adopt/save/stop/finalize` 只收 `recordNo/reviewId`，实体归属反查，跨项目拒绝。
2. **SSE 契约**：统一按《[AI SSE 前后端交互规范](./2026-12-13-ai-sse-protocol-spec.md)》执行——Vercel UI Message Stream v1，`x-vercel-ai-ui-message-stream: v1`，`data:` JSON 帧 + `data: [DONE]`，业务事件用 `data-*`，禁止自建 `event:` 协议。
3. **断线恢复**：`stream-status/progress-status` → `resume/attach` 先全量 `restore` 再增量。
4. **异步上下文**：异步线程恢复 `ProjectContextHolder` 与场景标记，禁止依赖原线程 ThreadLocal。
5. **计量**：所有模型调用写 `ai_usage_log`；EMBEDDING 调用单独 scene。
6. **安全**：prompt 注入防护沿用历史 `PromptInjectionGuard`；密钥仅 `ai_config` 加密存储，接口脱敏。
7. **权限**：沿用历史编码矩阵（§1 各域标注）。

## 7. 前端配套改动

| 页面/文件 | 改动 | 阶段 |
|---|---|---|
| AI 配置页 | `GET /ai/config` → `/ai/config/list`；`test` 改 query `id`；`activate/deactivate` → `setDefault` | Phase 0 |
| `api/MyApi/ai.ts` | 删除 activate/deactivate 封装，补 setDefault | Phase 0 |
| `api/MyApi/aiStream.ts` | 按 v1 规范重写为单一解析器（`data:` JSON part、`[DONE]` 终态） | Phase 1 |
| 各业务 API 文件 | 恢复类接口改 POST；内部把 part 映射回既有回调，页面组件不改 | Phase 1–4 |
| 知识库页 / skills 页 / mcp 页 | 按 D4 决策保留或下线 | Phase 5 |

页面组件不感知协议；`aiStream.ts` 与业务 API 文件需按 v1 改造。

## 8. 测试与验收

- **契约测试**：每个 SSE 端点用 MockMvc/WebTestClient 断言事件名、顺序、终态；Phase 1 对话流、Phase 2 用例生成、Phase 3 派生各至少一条；评审暂缓，清单保留。
- **单测账目**：Phase 0 buffer/usage/memory；Phase 1 AgentService/ChatMemory；Phase 2 parser/auditor/mapper；Phase 4（暂缓）guard/contentHash。
- **集成验证**：真实模型（或本地 OpenAI 兼容 mock）跑通普通对话、用例生成各一条主链路；评审、派生按排期。SQL 抽查记录与采纳表。
- **安全验证**：跨项目 IDOR、未授权 403、prompt 注入样例。
- **独立审核**：每阶段完成后由独立子代理复审 diff 与测试账目，输出遗留缺口清单。

## 9. 风险与回滚

| 风险 | 缓解 |
|---|---|
| Spring AI 流式/tool 事件与协议有差异 | 以《AI SSE 规范》的 v1 part 为准写适配层；Phase 0 先做最小 SSE 冒烟 |
| 结构化输出受模型 JSON schema 能力限制 | 保留容错解析 + guard + 兜底（历史已有） |
| PG DDL 与历史 MySQL 行为差异 | 逐表对照字段/索引；迁移脚本走代码评审 |
| token 口径变化 | `ai_usage_log` 允许 total/input/output 分列，缺失置空 |
| 知识库 RAG 成本 | 独立 Phase 5，可整体裁剪 |

回滚：各阶段只新增端点，不改现有业务接口；按阶段独立提交、可单独 revert。Phase 0 的 DDL 为纯新增表。

## 10. 决策记录

已定：

- **D1 技术栈**：Spring AI 2.1 单栈，不引入 LangChain4j。
- **D2 模型配置**：沿用现有 Spring AI 实现（两级回落），后端不改，只做前端配置页对齐。
- **首期范围**：普通 AI 对话（无工具、无卡片、无 RAG）。
- **D3 评审**：暂缓，另行拍板。

待审：

1. **D4**：Phase 5（Skill/知识库/MCP）是否做；`/ai/skill/list`、`/api/mcp/tools` 补还是删？
2. 阶段顺序：Phase 0 → 1（普通对话）→ 1.5（工具与卡片）→ 2（功能用例）→ 3（接口用例/场景派生）→ 4（评审，暂缓）→ 5，是否认可？
