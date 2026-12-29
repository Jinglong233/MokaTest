# AI 定位自愈（Locator Heal）设计说明

- 版本：v1.0（已按多轮评审结论定稿）
- 日期：2026-12-28
- 适用模块：`platform-automation`、`platform-ai`、`frontEnd`（场景调试页）

## 1. 背景与现状

早期版本曾实现过 `AiLocatorHealService`、失败分诊以及 `AbstractNecessaryElementTestStep.executeMain` 自愈重试，但这些实现与 `triageCategory/triageDetail` 字段在提交 `4be2c39`（“后端剥离全部 AI 功能”）中被整体删除；后续恢复 Spring AI 能力时未恢复定位自愈。

当前状态：

- 前端场景调试页仍保留“AI 修复建议”弹窗、`HEAL_SUGGESTED` 与 `TRIAGE_RESULT` WebSocket 监听、`CommonStepResult.vue` 的分诊字段展示。
- 后端只剩 `locatorChain` 候选链短超时探测 fallback；`AbstractTestStep.executeMain` 仅直接调用 `doExecute`，注释中的“AI 自愈”不会执行。
- AI 场景生成链路（`BrowserMcpExploreService` / `LocatorParser`）已产出 `ROLE` 等语义主定位和 `locatorChain`，保存默认同步元素库并转为 `locatorSource=LIBRARY`。

## 2. 目标与核心原则

核心原则：**AI 只负责基于语义提出候选定位，程序负责在当前真实浏览器页面验证与重试；只有实际验证通过的候选才可生效，任何持久化变更都须人工确认。**

已确认的产品边界：

1. **写回范围**
   - 选“仅当前步骤”（默认）：直接写目标 `ElementDTO.customLocator`（合并后的新定位链），并将该 `ElementDTO.locatorSource` 设为 `CUSTOM`；不更新公共元素库。
   - 选“更新公共元素”：用户显式确认后，按 `elementId` 更新元素库中的 `Element` 定位链与主定位。
   - 链合并规则：验证通过的新候选排在前面，旧链候选按 `type + value` 去重保留在后；链首与 `locatorType/locatorValue` 同步。
2. **断言与自愈范围**
   - `ELEMENT_EXIST`、`ELEMENT_NOT_EXIST` 以及文本/页面属性断言：**不自愈**，断言结果就是判断结论。
   - `ELEMENT_ARRATTRIBUTE`（元素属性断言）：只在**目标元素定位阶段失败**时走自愈；属性已读出但与预期不符属于断言结果，绝不触发改定位或重试。
   - 永不修改 `exceptValue`、`assertRelationship`、`attributeName`，禁用步骤或“忽略失败”配置也不能作为自愈手段。
   - `IF`、`WHILE` 条件表达式里的断言不做自动写回（第一版仅支持独立 `ASSERT` 步骤和动作步骤的后置 `assertList`）。
3. **敏感信息不脱敏**
   - 自愈 Prompt 中的 `inputValue`（含密码）原样传给模型；快照、报错信息、模型诊断文本均不做密码/Token 额外打码。
   - 非模型输入的存储摘要保持简短：`AiUsageRecorder` 的 `promptSummary` 只写步骤/元素元信息，不把整段页面快照写进 `ai_usage_log`；`HEAL_SUGGESTED` 消息只携带定位器信息，不主动附带输入框值。
4. **iframe 三类场景**
   - A 类：`IFRAME` 切入步骤自身的 iframe 容器定位失效 → 在父 Frame 修该步骤 `element` 定位（候选须 `contentFrame() != null`），原地重试，不新增步骤。
   - B 类：已经切入正确 Frame，Frame 内元素定位失效 → 在当前 `context.getCurrentFrame()` 内修元素定位，原地重试，不新增步骤。
   - C 类：元素所属 iframe 归属改变（换 iframe / 从主页面进 iframe 等） → **不静默修改正在运行的步骤树**，生成最小 IFRAME 结构补丁（含必要 `EXIT` 和恢复原上下文步骤），先在干净 BrowserContext 中回放验证补丁，再以 Diff 卡片给用户确认，确认后才落库。

## 3. 运行时自愈输入与页面快照

### 3.1 输入锚点优先级

1. **元素语义名**：`ElementDTO` 生效快照上的 `elementName`（AI 生成步骤已写入语义名称，如“创建项目按钮”），其次为旧定位快照上的名称。
2. **动作类型与参数**：
   - `CLICK`（`clickType`、`optionValue`）；
   - `KEYBOARD` 仅 `inputType=NORMAL` 参与定位自愈；`inputType=KEYBOARD`（直接按 Enter/Delete 等全局按键，不依赖元素定位）不触发自愈；
   - `IFRAME`（`switchIframeType=ELEMENT`）；
   - `ELEMENT_ARRATTRIBUTE`（`elementAttribute`、`assertRelationship` 仅作目标语义上下文，不作修改对象）。
3. **实际生效的旧定位链**：用 `ElementProcessor.getElementLocator` + `ElementProcessor.resolveChain` 获取完整链，明确告知模型“以下候选均已在当前页面试过且失败，不得重复推荐”。
4. **辅助上下文**：`stepName`（剥除“点击/输入”等动作前缀作目标参考）、`description`（通过构建步骤或按步骤 ID 查 `TestStep` 显式补充，因为 `AbstractTestStep` 本身无 `description` 字段）、Playwright 错误消息（超时/Strict Mode 特征）、当前 Page URL 与当前 Frame URL。`inputValue` 原值传入（用户已确认不脱敏）。

### 3.2 快照来源：直接用 Java Playwright 现场，不走 MCP

- 运行时页面由平台 Java Playwright 引擎驱动，MCP 运行在独立浏览器会话中，看不到当前弹窗、表单临时值和页面状态；跨会话拿快照会修错页面。
- 快照使用 `Frame.locator("body").ariaSnapshot(new Locator.AriaSnapshotOptions().setTimeout(3000))`，与 MCP 无障碍树同源，但没有只在 MCP 会话内有效的 `ref`；本方案模型直接输出平台 `{type, value}`，不依赖 `ref`。
- 大页面快照处理：先检查当前是否有可见的 `role=dialog` 等弹窗子树并优先包含其快照，再附主快照；单段限制约 8000 字符，尽量按行边界截断而非硬切半行。
- 跨 Frame 候选搜索：默认在当前 Frame 无合格结果后，枚举 `page.frames()` 中未 detached 的其他 Frame（最多取 5 个，覆盖父/子 iframe），为每个 Frame 分配固定标识（`CURRENT`、`F1`、`F2`…），Prompt 中每段快照标注标识、URL、name、与当前 Frame 的关系，模型返回候选时必须带 `frameKey`。后端只在 `frameKey` 对应的真实 `Frame` 上验证，绝不在当前 Frame 错验其他 Frame 的选择器。

## 4. 触发门禁与防误修

满足以下全部条件才进入 AI 自愈：

- 配置开关 `ai.locator-heal.enabled`（默认 `true`）开启，且 `context.isLocatorHealDisabled()` 为 false。
- 步骤错误处理策略不是 `IGNORE`（设计上忽略失败的步骤不额外修）。
- 当前页面/Frame 可用（未关闭、未 detached）。
- 异常属于定位类错误（异常链含 `TimeoutError`，或消息含 `waiting for locator` / `strict mode violation`；IFRAME `ELEMENT` 还包含等待后拿不到 `contentFrame` 的切换失败异常）。消息含 `waiting for navigation` / `navigating to` / `page.goto` 的导航超时不触发（点击可能已执行并发起跳转，避免二次点击）。

**“定位失效 vs 元素仍在但状态异常”预检（仅动作步骤）**：

在调模型前，对当前生效旧定位链在当前 Frame 做立即只读计数（`locator.count()`）：

- 所有候选 `count() == 0`：典型定位漂移，允许自愈。
- 任一候选 `count() > 1`：Strict Mode 多匹配/定位过宽，允许收窄。
- 任一候选 `count() == 1`（或 >0 非 strict 情况）：旧元素仍在 DOM，超时更可能是被遮挡、loading、disabled、隐藏或导航超时，**不换定位器去点别的元素**，直接抛出原异常。
- 属性断言不采用上述“count==1 跳过”规则（因为属性断言读到值后失败不会进入这里，进来时读取本身已超时或 strict 失败）；属性断言只排除 `NumberFormatException`、断言比较不相等、空配置等非定位异常。

预算与次数控制：

- 单次失败最多调用 1 次模型；模型请求超时约 35 秒、`temperature=0`、候选数 1～4 个。
- 候选页面验证短超时探测（附着/唯一性检查，单项约 1.5～2 秒）。
- 模型未配置、限流、超时、输出解析失败或全部候选验证未过：按原失败路径收尾；若模型给出了有效诊断但未修成功，可将步骤状态置为 `FAILURE` 并写入 `errorMessage="AI 诊断：..."`、`triageCategory="LOCATOR"`、`triageDetail`（截断 ≤2000 字符）。不再额外发起一次失败分诊 LLM 调用。

## 5. 候选验证与原地重试规则

### 5.1 定位器构建与白名单

- 候选类型必须在 `ElementLocatorType` 内，且受 `ElementLocatorProcessor` 支持；`ROLE` 必须通过 `ElementLocatorRoleType.parseRoleType`。
- 拒绝空 `value`、`body`、`html`、`*` 等过宽或无意义定位；剔除与旧失败链 `type + value` 完全相同的候选。
- 候选必须经过 `ElementLocatorProcessor.process(frame, type, value)` 构建并在对应 Frame 实测。

### 5.2 按动作语义验证

候选在目标 Frame 内先验证 `locator.count() == 1` 唯一匹配（不盲目取 `.first()` 放过多个匹配）：

- `CLICK` / `HOVER` / `ElementDomOperationStep`：元素附着且 `isVisible()`；点击可用性最终以真实 `doExecute` 重试结果为准。
- `KEYBOARD(NORMAL)`：附着、可见且 `isEditable()`（同时 `isEnabled()`）。
- `UPLOAD`：允许隐藏 `<input type="file">`，只要求附着且唯一。
- `IFRAME(ELEMENT)`：附着且唯一，且 `locator.first().elementHandle().contentFrame() != null`。
- `ELEMENT_ARRATTRIBUTE`：附着且唯一（读取隐藏 input 的 value 是合法的，不强制可见）。
- 语义一致性辅助检查：候选可访问名称/文本或所在容器与 `elementName`/步骤目标明显冲突时不盲目采用多个无上下文消歧的候选；优先语义锚点明确的候选。

### 5.3 原地重试与结果确认

- **动作 / IFRAME 步骤**：在步骤对象内设置 `transient` 的 `overrideLocator`（仅本次重试生效，`finally` 中清空），`getLocator` 优先返回 `overrideLocator`。临时替换不修改 `ElementDTO`、不写数据库。
- **属性断言**：不能只改 `Element.locatorType/locatorValue`，因为 `ElementProcessor.resolveChain` 优先读非空 `locatorChain`。必须构造 `Element` 副本，将 `locatorChain` 设为只含当前候选的单元素链并同步 `locatorType/locatorValue`，再重新执行 `ELEMENT_ARRATTRIBUTE` 的读取与比较；**只有 `assertResult.getSuccess() == true` 才算自愈成功**，否则继续验证下一个候选，全部失败保持原断言失败/异常。
- **后置断言不触发二次自愈**：主动作被救回后正常进入 `postExecute`。若后置断言失败，步骤最终状态仍是 `FAILURE`。
- **最终通知与报告记录**：在步骤模板 `postExecute` 结束后统一检查上下文中的待发送自愈记录（`pendingHealNotices`）：
  - 调试会话通过 `DebugWebSocketHandler` 推送 `HEAL_SUGGESTED`（同时服务端内存 ProposalStore 保存完整建议，供幂等采纳/回滚）。
  - 若后置断言失败，消息带 `healResultStatus="ACTION_HEALED_POST_ASSERT_FAILED"`，文案明确“定位已验证可用，但后置断言未通过”，步骤保持 `FAILURE`。
  - 计划执行不自动写库，在 `BaseStepResult.healInfo`（Map，随报告 JSON 序列化）记录本次临时救回的新旧定位、作用路径和时间戳，使报告可解释。
  - 若修不好且写入了 `LOCATOR` 诊断，调试会话额外推送 `type="TRIAGE_RESULT", category="LOCATOR"`（仅 LOCATOR 类别；不宣称已恢复 DATA/ENV/PRODUCT_BUG 三专家分诊）。

## 6. 服务端建议存储、采纳与回滚

为避免前端拉取-改 JSON-整体 PUT 时改错元素或覆盖并发编辑，新增服务端 `LocatorHealProposalStore`（内存 + TTL，如 24 小时，重启后过期可由用户重新触发自愈）和统一 REST 接口。

控制器：`LocatorHealController`，基础路径 `/scene/locator-heal`。采纳与回滚接口统一标注 `@SaCheckPermission("auto:step:update")`；当采纳范围为 `LIBRARY`（或回滚一条已按 `LIBRARY` 应用的建议）时，服务端额外调用 `StpUtil.checkPermission("auto:element:update")`，并校验库元素 `projectId` 与建议所属项目一致。

- `POST /suggestions/{suggestionId}/apply`，请求体：`{ "scope": "CURRENT_STEP" | "LIBRARY" }`（C 结构补丁固定使用 `CURRENT_STEP`）。
- `POST /suggestions/{suggestionId}/rollback`：回滚已由该建议应用产生的改动（仅 C 补丁新增步骤按记录的 ID 删除，已有步骤恢复原 `stepDetail`/`orderIndex`，不删除原有 ID）。

存储的关键建议字段：

- `suggestionId`、`projectId`、`sceneId`、`stepId`、`stepName`、`createUserId`、过期时间、状态（`PENDING/APPLIED/IGNORED`）。
- `targetType`：`ACTION_ELEMENT` / `IFRAME_ELEMENT` / `ASSERT_ELEMENT`；`elementField`（默认 `element`）；`assertLocation`（`STEP` / `POST_ASSERT`）；`assertIndex`。
- `locatorSource`、`elementId`、`elementName`、`oldChain`、`newChain`、`oldType/oldValue/newType/newValue`（兼容旧前端字段）、`diagnosis`、`healResultStatus`。
- 快照一致性指纹 `targetElementFingerprint`（采纳时校验目标 `ElementDTO` 未被人为改动，已改动则拒绝并提示重新调试确认）。
- 对 C 结构补丁额外保存：`baseSceneFingerprint`、完整 `patchedSteps`（仅内存/验证用）、新增步骤预览 Diff、`verifyStatus`（`VERIFYING/VERIFIED/FAILED`）、`verifyError`、`traceFileId`、回滚快照 `backupFileId`、应用后回填的 `insertedStepIds` 与原有步骤原值备份。

采纳逻辑：

1. 校验建议归属当前 `projectId`、未过期、幂等状态；C 补丁必须 `verifyStatus=VERIFIED`。
2. 写库前检查场景不处于 `RUNNING/STEPPING`（复用 `DebugSessionManager.getDebugStateBySceneId`）。
3. `scope=CURRENT_STEP`：按 `targetType/assertLocation/assertIndex/elementField` 精确定位到 `stepDetail` 中对应的 `ElementDTO` Map（如 `detail.element`、`detail.assertList[i].element`），检查目标定位指纹未变，写入 `customLocator`（`elementName`、链首 `locatorType/locatorValue`、合并后的 `locatorChain`）并设 `locatorSource=CUSTOM`。更新前保存原 `stepDetail` 副本供回滚。
4. `scope=LIBRARY`：仅允许带有效 `elementId` 的建议，且库元素 `projectId` 与当前项目一致；读取最新库 `Element`，合并新链到其 `locatorChain` 并 `syncLocatorChain` 后更新。前端在调用前弹“更新公共元素会影响其他引用场景”的二次确认。
5. 成功后状态置 `APPLIED`，返回 `{suggestionId, scope, sceneId, stepId, idempotent}`；前端刷新步骤列表与元素缓存。

## 7. C 类跨 iframe 结构补丁生成、验证与应用

### 7.1 触发与异步验证（不阻塞失败步骤线程）

- 在当前 Frame 的候选全部未能完成原地重试后，若其他 Frame 中存在通过该 Frame 验证的候选（带 `frameKey`），将最佳候选（或最多 2 组）整理为 C 类结构补丁建议，立即落 ProposalStore 并通过 WebSocket 推一条 `HEAL_SUGGESTED`（`patchKind="IFRAME"`, `verifyStatus="VERIFYING"`）。
- 使用专用有界后台线程池异步构建并回放验证补丁；完成后推送 `type="HEAL_PATCH_RESULT"`（带 `suggestionId/patchId`, `verifyStatus`, `diffSummary`, `insertedStepsPreview`, `errorMessage`）。前端实时更新该建议卡片状态，`VERIFIED` 后才允许点击“应用补丁”。
- **内部 frame 编号不外露**：`CURRENT/F1/F2…` 只用于 JSON `frameKey` 字段。Prompt 明确禁止模型在 `diagnosis/reason` 中输出这些编号或要求人工“切换到 F1”；服务端仍会对解析出的 `diagnosis` 做兜底清洗，把 `iframe(F1)` 或独立 `F1` 替换为真实的 `iframe(#id)` / `iframe(name=...)` / `iframe(url…)` 可读标识，`CURRENT` 替换为“当前 Frame”。C 补丁一旦成功提交验证，步骤失败说明与 `triageDetail` 改为“目标元素疑似位于其他 iframe，跨 iframe 修复补丁已提交回放验证，请在「AI 修复建议」中查看并确认”，不再照抄“需手动切换 iframe”的模型文本。

### 7.2 iframe 路径与最小补丁算法

对 `page.mainFrame()` 到目标 `Frame` 的路径，逐级通过父 Frame 的 `frameElement()` 提取唯一 CSS 容器定位：

- 优先 `iframe[id="..."]`，其次 `iframe[name="..."]`，再退到 `iframe[src="..."]`；
- 必须在父 Frame 内验证该选择器 `count()==1` 且 `contentFrame()` 指向目标子 Frame，否则该 iframe 路径不可用于自动补丁。

得到当前 Frame 根链 `currentChain`、目标 Frame 根链 `targetChain` 后，计算根链前缀公共部分生成迁移步骤（沿用与 `BrowserExploreTools.syncIframeContext` 相同的 EXIT + 切入差集思想，但以 `page.mainFrame()` 为确定性锚点，避免运行期上下文计数漂移）：

1. 从 `currentChain` 过渡到 `targetChain`：退出非公共后缀（从里向外 `EXIT`），再依次切入目标子链（`IFRAME` `switchIframeType=ELEMENT`）。
2. 放置补丁目标步骤（其目标 `ElementDTO` 改为新的 `CUSTOM` `locatorChain`）。
3. 从 `targetChain` 恢复到 `currentChain`：再执行一次链差集迁移（必要 `EXIT` + 重新切入原上下文 iframe），保证第 N+1 步开始时的 `currentFrame` 与未打补丁前一致。

插入位置为原目标步骤的同级兄弟节点（相同 `parentId`）：切入步骤插在原目标步骤之前、原目标步骤使用补丁后的新定位副本、恢复原上下文步骤紧跟在原目标步骤之后。嵌套步骤树上原目标若有子步骤，迁移步骤只作用于同级兄弟序列，重放引擎会按树结构执行。所有补丁插入步骤在内存中使用新的临时负 ID，排序后统一重算同级 `orderIndex`（1..N）。

### 7.3 干净回放验证

- 从数据库读取场景全部 `TestStep` 并深拷贝，应用上述内存补丁（定位改为 `CUSTOM` 合并链 + 插入迁移步骤）。
- 基于补丁后的 `List<TestStep>` 递归构建 `StepTreeNode`（复用 `StepBuilderFactory` 构建可执行步骤），交给 `PlaywrightDraftReplaySession` 执行。
- `PlaywrightDraftReplaySession` 固定设置 `locatorHealDisabled=true`，确保回放验证的是确定性补丁本身，而不是回放时又调一次 AI 自愈。
- 认证与变量：BrowserContext 使用 `context.getContext().storageState()`（当前已登录 Cookie/localStorage）作为 `storageStateJson`，`SceneSetting` 使用当前场景的 `SceneSetting`；基础变量合并环境变量及当前执行上下文非敏感变量副本（保持与场景执行一致）。
- 若场景目标步骤本身依赖失败前的中间变量提取结果，当前上下文变量快照一并注入回放初始变量表。
- 回放通过（`session.isPassed()` 且到达目标步骤之后完成）才置 `verifyStatus=VERIFIED`；失败则记录失败步骤与错误信息并置 `FAILED`，前端不允许应用。

### 7.4 落库与回滚

用户确认应用 C 补丁时：

1. 检查 `verifyStatus=VERIFIED`、`baseSceneFingerprint` 与当前数据库场景步骤一致（不一致提示场景已被编辑，需重新生成补丁）。
2. 将变更前完整场景 `TestStep` 列表 JSON 上传至 `FileStorageService`（路径 `locator-heal/backup/{projectId}/{sceneId}/{suggestionId}.json`），记录 `backupFileId` 作为持久备份。
3. 在一个 `@Transactional` 事务中：
   - 对原有 `TestStep` 更新变更后的 `stepDetail` 与重排后的 `orderIndex`；
   - 对新插入步骤设置 `id=null`、正确的 `scenarioId`/`projectId`/`parentId`/`orderIndex`/`isDisable=0` 和 `stepDetail`（Map，由 `DynamicJsonTypeHandler` 写入 jsonb）后 `testStepMapper.insert`；
   - 在 ProposalStore 中记录所有新插入行的真实自增 ID（`insertedStepIds`）和所有被修改原有行的原始 `stepDetail/orderIndex`，用于精确回滚。
4. 前端收到成功后关闭/标记建议为已应用并刷新场景步骤；用户可在会话有效期内点击“撤销本次补丁”调用 `/rollback`。

### 7.5 连续 iframe 前瞻与“修好即续跑、修不了才中断”（最新确认规则）

1. **AI 自愈成功后直接往下执行，不打断前端**：跨 iframe 场景在目标 Frame 找到可用内层定位后，立即切换 `context.currentFrame` 到目标 Frame 并原地重试当前失败步骤 `doExecute`。重试 `SUCCESS` 则直接返回继续 `postExecute` 与后续步骤；只有当前 Frame 与所有跨 Frame 候选都重试失败时才恢复原 Frame 并按原失败中断/挂起。
2. **最小修改归因（先测原内层定位）**：分析跨 Frame 候选时先在各其他 Frame 探测**原内层定位链**是否按动作语义命中且可用（`verifyCandidate`）。能命中则优先作为 `preserveInnerLocator=true` 候选排最前，重试及后续持久化补丁都**只补 IFRAME 切换上下文、不改动目标步骤内层定位**；仅当原内层定位也失效时才写模型新内层定位（Prompt 同时要求模型在内层旧定位失效时给出目标 Frame 内的新内层候选）。
3. **前瞻决定连续 iframe 覆盖范围（往下多走一步）**：
   - 现场重试成功后保持留在目标 iframe，并注册运行时跟踪器 `AiRuntimeFrameContext`（仅存内存）。下一个 `AbstractTestStep.execute` 执行前通过 `onStepAboutToExecute` 做只读链探测，按三分支规则判断（坏定位不能作为“不在 iframe”的依据）：
     - 原内层定位在目标 iframe 命中 → 留在目标 iframe 执行；
     - 原内层定位在目标 iframe 不命中、但在 `restoreFrame`（原外层上下文）明确命中 → 确定不在目标 iframe，提前切回 `restoreFrame` 并结束跟踪，让该步在原上下文执行；
     - 两边都不命中（下一步内层定位本身失效）→ **不提前切出**，留在目标 iframe 交给该步骤自身的同 Frame 定位自愈，自愈成功后继续执行，修不好才中断。
     若遇到显式 IFRAME 步骤或外部已改变 `currentFrame`，结束跟踪、尊重显式配置。
   - 前瞻统一为**单一路径的动态前瞻**（取消提案生成时的静态全量预探测，避免同一批后续步骤被重复判断两遍）。**覆盖范围只在步骤真正于目标 iframe 跑通后才计入**：`onStepFinished` 校验本步在目标 iframe 内以 `SUCCESS` 完成且结束时 `currentFrame` 仍为 `targetFrame` 后，才把步骤 ID 加入 `coveredStepIds` 并将 `boundaryAfterStepId` 后移到该步骤。坏定位步骤经自愈成功后自然并入同一 iframe 覆盖块，不提前计入也不分裂成多组。边界变化实时更新 Proposal 预览并通过 `HEAL_PATCH_RESULT` 推给前端移动临时退出步骤。
4. **单会话聚合多段 Frame 迁移，预览严格等于落库**：
   - 同一连续运行时跟踪（`AiRuntimeFrameContext.active=true`）内的后续跨 Frame 跳转复用**同一个跟踪器与同一个聚合 Proposal**，不新建碎片补丁；`Proposal.frameLegs` 记录每段腿的 `startStepId`（第一个在该 Frame 执行的步骤）与 `rootChain`（从主页面到该 Frame 的容器定位链），腿内 `newChain` 非空时同步更新该段起始步骤的内层定位。`AiRuntimeFrameContext.targetFrame` 随跳转实时更新为当前所在 Frame，前瞻始终以 `context.getCurrentFrame()` 为基准；`onStepFinished` 对本腿起点及同帧跑通的步骤计入覆盖并推进 `boundaryAfterStepId`。
   - `FramePatchService.buildPatchedStepsForLegs` 将访问序列 `startChain → leg1Chain → leg2Chain …` 相邻两段用 LCA 公共前缀压缩成最少迁移（兄弟 iframe A→B = 1 个 EXIT + 切 B 的 ENTER；嵌套深入 = 只 ENTER 子层），中间迁移插在该段 `startStepId` 之前，最终恢复迁移放在 `boundaryAfterStepId` 之后；遇场景已有 `IFRAME EXIT` 时 `reuseExistingExit=true`（`emitPostExit=false`）复用原退出不重复生成。点「采纳」前 `applyFramePatch` 统一基于最新库内步骤与最新腿列表重算补丁，整组原子落库、整组精确回滚。
   - 每个临时预览项都带 `beforeStepId`（其后紧邻的真实步骤 ID，`0` 表示同组末尾），前端 `buildAiPreviewTree` 按 `beforeStepId` 分组插入并统一重排 `orderIndex`（无 `beforeStepId` 的旧提案回退 `boundaryAfterStepId` 逻辑），保证预览树与落库步骤树逐节点一致。
   - **iframe 容器兜底定位**：`findUniqueFrameElementLocator` 依次尝试 `id/name/title/src` 与 DOM 结构 CSS 兜底（`:nth-of-type` 向上收缩至唯一），均要求父 Frame 内 `count()==1` 且 `contentFrame()` 匹配目标子 Frame，解决无 id/name/src 匿名或 srcdoc iframe 无法生成切入路径的问题。
   - **IFRAME 步骤自身只修容器定位**：`IframeStep`（`ELEMENT` 模式）失败时仅用当前 Frame 的 iframe 容器候选原地重试（写回 `element.customLocator` 走普通定位修复卡），不再调用 `submitCrossFramePatch` 在其外面外包一层 IFRAME 补丁。
5. **内存回放 `stepDetail` 必须保持合法 JSON 文本**：`StepBuilder`/各策略通过 `gson.fromJson(stepDetail.toString(), ...)` 解析 `stepDetail`，若内存中放 Java `Map`，其 `toString()` 形如 `{url=https://...}` 会触发 `MalformedJsonException: Unterminated object ... path $.url`。因此 `FramePatchService` 的 `copyStep`/`newPatchStep`/目标补丁统一以 `Gson.toJson(detail)` 的 **JSON 字符串**设置 `stepDetail`，`StepBuilder.buildTreeFromSteps` 同时对传入的 Map/List `stepDetail` 做统一 JSON 字符串转换兜底（数据库落库仍由 `DynamicJsonTypeHandler` 正常写 jsonb）。
6. **现场已继续补丁免后台回放，非现场提案无头验证**：跨 iframe 现场重试成功并自动继续的补丁（`healResultStatus=FRAME_PATCH_RUNTIME_APPLIED`）在真实浏览器里已完成实测，创建提案时直接置 `verifyStatus=VERIFIED`，**不再提交后台单开浏览器的回放验证**，采纳时后端 `applyInternal` 也直接放行（`patchScopeSucceeded` 片段判定仅用于非现场提案的后台验证）。非现场提案（如条件步骤/IFRAME 步骤自身失败提交的 `FRAME_PATCH_PROPOSED`）仍走后台干净回放验证，但强制以 `HEADLESS` 无头模式运行（不再弹出新浏览器窗口），并通过 `verifyingInFlight` 防止同一提案并发重复验证。后台片段判定 `patchScopeSucceeded` 只要求临时切入/退出、目标步骤及 `coveredStepIds` 覆盖步骤全部 `SUCCESS`，后续未覆盖步骤失败仍 `VERIFIED` 并附 `verifyNote`。前端点「采纳」整组原子落库后重新拉取真实步骤，临时预览与标识消失恢复正常显示；若其它补丁先入库导致基准指纹变化，采纳时按当前最新步骤自动重算语义转换（rebase）。

## 8. 需要补齐/修改的文件清单

### 后端（`backEnd/platform-automation` / `platform-ai`）

1. 新增 `demos/ai/heal/` 包：
   - `AiLocatorHealService`：Spring AI 模型调用、Prompt 构建、无脱敏输入、JSON 解析与候选清洗、当前/跨 Frame 验证、诊断输出。
   - `HealTriggerClassifier`：定位异常判定、导航超时排除、旧链 `count()` 状态预检（动作 vs 属性断言）。
   - `HealModels`（`HealRequest` / `HealPlan` / `VerifiedCandidate` 等）与 `HealJson`（链合并、规范化指纹、容错 JSON 括号扫描）。
   - `ElementDtoPathSupport`：按 `targetType/assertLocation/assertIndex/elementField` 定位 `stepDetail` 中的目标 `ElementDTO` 并写 `customLocator`。
   - `LocatorHealProposalStore`：TTL 建议/补丁存储、幂等状态、回滚备份元数据。
   - `LocatorHealApplyService`：`CURRENT_STEP`/`LIBRARY` 采纳、指纹与权限校验、C 补丁事务落库、持久备份上传、精确回滚。
   - `FramePatchService`：iframe 根链提取、最小 EXIT/切入差集补丁生成、`TestStep` 树克隆与补丁应用、`StepTreeNode` 构建与干净回放验证。
2. 新增 `LocatorHealController`：`/scene/locator-heal/suggestions/{suggestionId}/apply` 与 `/rollback`。
3. 修改现有类：
   - `BaseStepResult`：补回 `triageCategory`、`triageDetail`（支持 LOCATOR 诊断），新增 `Map<String, Object> healInfo`。
   - `AiUsageRecorder`：新增常量 `SCENE_UI_LOCATOR_HEAL = "UI_LOCATOR_HEAL"`。
   - `TestExecutionContext`：新增 `locatorHealDisabled` 标记、`pendingHealNotices`（存当前步骤待收尾发送的建议）及增删方法。
   - `AbstractTestStep`：`postExecute` 后统一处理 `pendingHealNotices`（发 `HEAL_SUGGESTED`/`TRIAGE_RESULT` 或写 `healInfo`）；`postExecute` 调用 `ConditionBuilder` 时传 `POST_ASSERT` 写回上下文；修正第 92 行过时注释，说明自愈在子类/条件内部实现。
   - `AbstractNecessaryElementTestStep`：支持 `overrideLocator`；实现 `executeMain` 捕获定位失败、预检、当前 Frame 自愈原地重试一次，跨 Frame 候选转 C 补丁异步验证；Keyboard `inputType != NORMAL` 不进入。
   - `IframeStep`：支持 `overrideLocator` 与 `executeMain` 针对 `switchIframeType=ELEMENT` 的自愈钩子。
   - `ElementCondition`：增加 `ElementDTO elementDTO`、`healWritebackLocation`（`STEP`/`POST_ASSERT`/null）、`assertIndex`；拆出可传临时 `Element` 的属性读取比较方法；仅 `ELEMENT_ARRATTRIBUTE` 在定位类异常时调用自愈并在成功后评估为 true 才采纳。
   - `ConditionBuilder`：保留原 `loadCondition(List)`（默认不可写回路径，供 IF/WHILE 用），新增带 `writebackLocation` 参数的重载并设置 `elementDTO`/`assertIndex`。
   - `AssertStepCreationStrategy`：调用 `loadCondition(condition, "STEP")`。
   - `ElementProcessor`：暴露公开静态 `buildCandidateLocator(Frame, LocatorCandidate)` 供预检与验证复用（复用 `ElementLocatorProcessor.process`），定位链逻辑不变。
   - `StepBuilder`：抽取 `buildTreeFromSteps(List<TestStep>)` 供从任意（含补丁内存副本）步骤列表构建 `List<StepTreeNode>`，`buildScenarioSteps` 复用它。
   - `PlaywrightDraftReplaySession`：构造时默认 `locatorHealDisabled=true`。

### 前端（`D:/ideaTest/MokaTest/frontend/frontEnd`）

- 新增 API 文件 `src/api/MyApi/locatorHeal.ts`（`applyLocatorHeal`、`rollbackLocatorHeal`）。
- **AI 修复与 AI 分诊直接内嵌到步骤列表与步骤编辑抽屉**，不设工具栏 AI 聚合按钮、不设独立 AI 聚合弹窗/抽屉：
  - 纯模型 `src/views/scene/aiAssistModel.ts` 将 `HEAL_SUGGESTED`、`HEAL_PATCH_RESULT`、`TRIAGE_RESULT` 按 `stepId` 聚合为统一状态卡；`buildAiPreviewTree` 在步骤树的**展示副本**（不修改 `modelValue` 与原步骤 `stepDetail`）中围绕目标步骤插入 C 类补丁所需的临时 `IFRAME` 步骤节点。后端 `submitCrossFramePatch` 在首次推送提案前通过 `FramePatchService.prepareImmediatePreview` 同步预计算 `insertedSteps`（每项携带真实 `stepDetail`），前端收到首条 `HEAL_SUGGESTED` 即可把临时步骤插入列表，不等异步回放完成。
  - 临时步骤节点使用确定性负数 ID、`aiTemp=true`、`disableCheckbox=true`、`disableDrag=true` 和紫色虚线边框 + 「AI 未入库」标识；隐藏普通增删改/运行/拖拽/勾选入口（批量勾选 setter 同时过滤负数 ID）。临时行下方显示 `AiStepInsightPanel`（compact 模式），标明所属补丁组、回放验证状态并提供行内 `采纳` / `忽略`。`忽略` 仅在前端把提案状态置为 `ignored`，临时步骤立即从展示树消失且不写库。
  - 非插入型 AI 定位修复在对应步骤条下方内嵌 `AI 定位修复` 条（旧→新定位、临时生效未写库提示、`采纳` / `忽略`）；诊断类建议在对应步骤条下方内嵌诊断结论与 `重试` / `提 Bug` / `忽略` 入口。
  - 步骤详情抽屉（`StepDetailDraw.vue` 新增顶部固定 `aiPanel` 插槽）同步嵌入 `AiStepInsightPanel`（完整模式）：展示完整诊断、定位对比、结构方案、`lib/当前步骤` 写回范围选择（默认当前步骤，公共元素需权限与二次确认）及 `撤销写回`。点击临时预览步骤打开抽屉时展示其预填 `IFRAME` 配置（只读并隐藏普通保存按钮），面板内可直接采纳，采纳后抽屉自动关闭。
  - 采纳调用现有服务端 `/apply`（C 补丁为整组原子落库）后重新拉取 `getStepList` 并用 `markCardApplied` 标记；展示树不再注入临时节点、已有步骤也不再渲染待采纳条，**列表完全恢复普通步骤显示**；抽屉内对已采纳项保留 `撤销写回` 入口（`/rollback`）。若失败挂起，抽屉内额外提供 `采纳并重试`（复用 `sendContinueRetry()` 发 `'r'` 让后端重拉步骤重跑）。
  - 提 Bug 复用 `BugForm` 预填确认弹窗（独立轻组件 `AiBugCreateModal.vue`，仅用户点击「提 Bug」时打开；环境下拉 `TEST/STAGING/PROD` 默认按当前场景环境名称映射，不静默写死），创建后对应步骤恢复普通显示。每轮首次产生 AI 建议只发一条轻提示告知已标在步骤列表上，不再逐条消息弹 toast；新一轮调试开始时清空上一轮 AI 内嵌状态。

## 9. 验证计划

1. 单元测试（日常 `mvn test` 可跑，不依赖真实模型 Key）：
   - 触发分类：旧链全 `count==0` 触发改定位、旧链仍 `count==1` 的不换定位、strict mode `count>1` 允许收窄、`Keyboard(KEYBOARD)` 不触发、断言 `NumberFormatException`/比较 false 不触发。
   - 候选清洗与链合并：`body`/非法类型/旧失败候选被过滤；新链在前、旧链去重保留且链首主字段同步。
   - 模型 JSON 输出解析：带 `<think>`、Markdown 围栏、散文包裹、截断 candidates 抢救；`inputValue` 含密码时 Prompt 中保持原值不脱敏。
   - `ElementCondition` 属性分支：模拟定位超时 -> 假候选临时替换 `locatorChain` 后评估为 true 才接受；评估 false 时不算成功且不修改预期值；`ELEMENT_EXIST` 不进入自愈。
   - C 补丁结构算法：多层 iframe 链差集生成正确数量的 `EXIT`/`ELEMENT` 切入，且恢复原上下文序列完整；补丁写入 `assertList[i]` 与 `element` 路径准确。
   - ProposalStore/ApplyService：指纹不一致拒绝、`LIBRARY` 跨项目拒绝、C 未 `VERIFIED` 拒绝、重复 apply 幂等、回滚恢复原 `stepDetail` 且只删新增步骤 ID。
2. 编译与回归：
   - 后端执行 `mvn -pl platform-automation -am test`（排除或默认跳过既有显式 IT 开关项），确认既有用例无回归。
   - 前端在 `D:/ideaTest/MokaTest/frontend/frontEnd` 执行构建或 TypeScript 检查（以该工程 `package.json` 脚本为准）。
3. 环境允许时做真实浏览器冒烟：基于本地 `demo-page` 或临时 HTML 页修改按钮文案使主定位失效，验证候选在当前页真实命中并完成点击重试（模型部分用预置 JSON 替身，验证链路与页面验证真实性）。
