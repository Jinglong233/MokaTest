# AI 会话持久化切换到 Spring AI Session（2026-12-13）

状态：待评审
范围：`backend_dev` 分支，`platform-ai` / `platform-qa` / `frontEnd` / `backEnd/sql`

## 1. 背景与目标

当前对话的会话、消息持久化沿用上一版 LangChain4j 时期自建的 `ai_chat_session`、`ai_chat_message`、`ai_chat_memory`（提交 `96e462e` 引入，PG 版在 `2026-12-13-ai-chat.sql` 重写）。决策：废弃这三张自建表，会话与消息改存 Spring AI 2.1 官方 `spring-ai-session-jdbc` 的 `AI_SESSION` / `AI_SESSION_INDEX` / `AI_SESSION_EVENT`。

目标：
- 聊天记录、上下文、会话元数据全部落在官方表，代码通过 `SessionService` 读写。
- HTTP/SSE 接口路径与协议不变，前端只改 `sessionId` 类型。
- 保留项目隔离、权限、用量记账、停止/续传、重试这些平台能力。
- 删除 `ai_chat_memory`（LangChain4j 聊天记忆表，无任何使用方）。

非目标：
- 不引入 `ChatClient` / `SessionMemoryAdvisor`，仍用 `OpenAiChatModel.stream` 直接生成，历史手动组装。
- 不做工具调用、卡片、压缩摘要（`compact` 暂不启用）。
- 不改 `ai_usage_log`（框架无关，保留）。

## 2. 调研结论（已核实）

来自本机 `spring-ai-session-jdbc-2.1.0.jar` 与官方文档：

- 官方 PG 脚本建 3 张表：`AI_SESSION`（id 为 VARCHAR、created_at、expires_at、metadata JSON、event_version）、`AI_SESSION_INDEX`（attr_name/attr_value，供 `findByMetadata` 查询）、`AI_SESSION_EVENT`（append-only，seq 自增，message_type/message_content/payload/metadata/synthetic）。
- `SessionRepository` 无"更新事件/删除事件"，只有 `delete(sessionId)`（级联物理删）。`save(session)` 是 upsert，可改 metadata 并重建索引。
- `DefaultSessionService.create` 未指定 id 时生成 UUID；未指定 TTL 时读取 `spring.ai.session.time-to-live`（默认 60d）。
- `SessionService.getEvents(sessionId, EventFilter.lastN(n))` 按轮取最近 n 条；`getMessages` 直接还原为 Spring AI `Message`。
- `findByMetadata` 需要索引列：默认只索引 `PRINCIPAL_NAME`，通过 `spring.ai.session.repository.jdbc.indexed-attributes` 追加。
- schema 初始化：auto-config 下由 `spring.ai.session.repository.jdbc.initialize-schema` 控制（默认 `embedded`，即 PostgreSQL 下不执行）。

## 3. 目标数据模型

### 3.1 会话 `AI_SESSION`

| metadata 键 | 说明 |
|---|---|
| `projectId` | 项目隔离，建索引 |
| `userId` | 创建人，建索引 |
| `title` | 会话标题（首条用户消息前 30 字） |
| `skillScene` | 会话级能力快照（可空） |
| `toolsEnabled` | 1/0（可空） |
| `updatedAt` | ISO-8601 字符串，每轮结束时刷新，用于列表排序 |
| `deleted` | `true` 表示逻辑删除，列表与访问校验过滤 |

- `SessionAttributes.PRINCIPAL_NAME` 同步写 `String.valueOf(userId)`。
- TTL：配置 `spring.ai.session.time-to-live: 36500d`（避免默认 60d 误删历史会话）。

### 3.2 消息 `AI_SESSION_EVENT`

- 用户消息：`type=MESSAGE`，`message=UserMessage(text)`；`metadata.skillScene`、`metadata.retry`。
- 助手消息：`type=MESSAGE`，`message=AssistantMessage(已生成文本)`；`metadata.finishReason`、`metadata.errorMsg`（失败/超时时非空）。
- 事件 `id` 直接复用本次生成的 `msg_<uuid>`，利用框架的幂等 append；重试生成新 id。
- 不存 SystemMessage（`allow-system-messages` 保持 false，系统提示词仍代码内常量）。

### 3.3 删除的表

`ai_chat_session`、`ai_chat_message`、`ai_chat_memory` 从 schema 与迁移脚本中移除；`ai_usage_log` 保留。

## 4. 行为差异与处理

| 能力 | 现状 | 切换后 |
|---|---|---|
| 会话 ID | `Long` 自增 | `String` UUID，接口与前端同步改类型 |
| 逻辑删除 | `is_deleted=1` | metadata `deleted=true`（不调用框架的物理 delete） |
| 列表排序 | `update_time desc` | `findByMetadata("projectId", …)` 后过滤 deleted，按 `updatedAt` 内存排序 |
| 重试 | 物理删除最后一条用户消息之后的行 | append-only：追加新的一次用户事件（`retry=true`），读取历史/列表时若某用户事件带 `retry`，投影时丢弃它前一条助手事件，效果与原来一致 |
| 超时/异常回复 | `error_msg` 列 | 助手事件 `metadata.errorMsg` |
| 会话标题 | 首次用户消息写 `title` | 首次用户消息 `save` 更新 metadata |
| 用量日志 | 不变 | 不变 |

已知限制（接受）：
- `findByMetadata` 无分页/SQL 排序，项目会话量大后列表在内存过滤，后续需要时再补自定义查询。
- 事件日志不能改不能删，重试靠投影规则而非物理清理。
- 官方表结构随框架升级可能变化，升级 Spring AI 时需回归。

## 5. 接口变化

路径、方法、SSE 帧格式全部不变。仅请求/响应中的 `sessionId` 由 number 改为 string：

- `POST /qa/ai/agent/chat`、`/chat/stop`、`/chat/resume`
- `GET /qa/ai/agent/session/{id}/messages`、`/session/{id}/stream-status`
- `DELETE /qa/ai/agent/session/{id}`
- `POST /qa/ai/agent/session` 响应 `Session`（id 为 string，外加 `title` 等元数据映射）
- `GET /qa/ai/agent/sessions` 返回项：`id/title/skillScene/toolsEnabled/createTime/updateTime`

前端改动：
- `frontEnd/src/api/MyApi/aiAgent.ts` 中 `sessionId: number` → `string`。
- `frontEnd/src/views/qa/ai/workbench.vue` 的 `currentSessionId`、`resumeStream`、比较与本地状态类型同步改 string。

## 6. SQL 与配置

新增 `backEnd/sql/2026-12-13-ai-session-springai.sql`：
1. `drop table if exists ai_chat_message; drop table if exists ai_chat_session; drop table if exists ai_chat_memory;`
2. 按官方 `schema-postgresql.sql` 原样建 `AI_SESSION` / `AI_SESSION_INDEX` / `AI_SESSION_EVENT` 及索引、外键。
3. `ai_usage_log` 与 `qa:ai:use` 权限种子保持现状（不在本脚本重复）。

同步修改：
- `backEnd/sql/mokatest_full_schema.sql`：AI 段替换为官方三表 + 保留 `ai_usage_log`。
- `backEnd/sql/2026-12-13-ai-chat.sql`：删除三张自建表与触发器，仅保留 `ai_usage_log` 和权限种子（或并入新脚本后删除该文件，待定）。

配置（`platform-ai` 侧，具体放在现有 AI 配置文件）：
```yaml
spring:
  ai:
    session:
      time-to-live: 36500d
      repository:
        jdbc:
          initialize-schema: never   # schema 由我们的 SQL 迁移负责
          indexed-attributes: projectId,userId
```

依赖：
- `platform-ai/pom.xml` 增加 `org.springframework.ai:spring-ai-starter-model-session-jdbc`（BOM 已管理版本 2.1.0，带 spring-boot-starter-jdbc 与两个 auto-config）。

## 7. 代码改动清单

- `platform-qa`：
  - `AgentServiceImpl`：依赖从 `AgentSessionMapper`/`AgentMessageMapper` 换成 `SessionService`；会话 CRUD、历史读取、用户/助手事件追加、标题与 updatedAt 刷新、重试投影、逻辑删除全部改写。
  - `AgentStreamState`：`sessionId` Long → String。
  - `AgentStreamRegistry`：key Long → String。
  - `ChatRequest` / `SessionIdRequest` / 路径变量：`Long sessionId` → `String sessionId`。
  - 删除 `AgentSession`、`AgentMessage` 实体与两个 Mapper。
- `platform-ai`：新增 `AiSessionProperties`（或复用配置绑定）；`AiUsageRecorder` 不变。
- 前端：`aiAgent.ts`、`workbench.vue` 类型与调用同步。
- 测试：`AgentControllerSseTest` 改用 mock `SessionService`，覆盖正常生成、模型未配置、停止、重试投影；保留写入器测试。

## 8. 验收

- 后端起服务连 PostgreSQL，执行新 SQL 后：`\dt+ ai_*` 能看到 `AI_SESSION*` 与 `ai_usage_log`，不存在 `ai_chat_*`。
- 手工验证：
  1. 建会话 → `select metadata from AI_SESSION` 含 projectId/userId/title。
  2. 发一条消息 → `AI_SESSION_EVENT` 两条（user/assistant），`event_version` 递增。
  3. 断线后 resume，最终只落一条助手事件（幂等 id）。
  4. 重试 → 事件数增加，列表/历史中旧助手回复被投影隐藏。
  5. 删除会话 → metadata.deleted=true，列表与按 id 访问均不可见。
- `platform-qa -am` 编译、单测通过；前端 `vue-tsc` 改动文件无新错误。

## 9. 待确认

1. 会话 ID 改 string 是否接受（前端需同步改；旧的数字 ID 会话不存在，无需迁移数据）。
2. ~~删除旧的三张表用直接 `drop` 还是先改名归档~~ 已确认：直接 `drop`（2026-12-13，SQL 已改）。
3. 重试采用"追加 + 投影隐藏前一条助手回复"，还是接受历史里保留失败回复（倾向投影隐藏）。
