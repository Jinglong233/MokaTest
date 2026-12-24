# Skill 归因胶囊设计（AI 回复级快捷指令标记）

日期：2026-10-14
状态：已确认（方案 A：后端落库驱动）

## 背景

AI 工作台绑定快捷指令（Skill）后，目前仅在用户消息气泡顶部展示「📎 指令名」a-tag。
优化目标：参照同类产品（Coze、ChatGPT 的记忆提示），把归因标记移到 **AI 回复**上，
每条由 Skill 驱动的回复内容底部展示小胶囊 chip，用户消息侧标签移除。

## 决策记录

- 粒度：每条 AI 回复都带归因标记，放在内容最底部
- 样式：小胶囊 chip（`⚡ 指令名`，浅蓝底圆角）
- 用户消息顶部现有 📎 标签：移除，只留 AI 侧
- 实现：后端落库驱动（方案 A），assistant 消息保存时写入 `agent_message.skill_scene`

## 后端改动（`backEnd/platform-qa/.../qa/ai/agent/AgentController.java`）

- `upsertAssistantMessage` 增加 `skillScene` 参数；更新分支（继续生成占位消息）补
  `setSkillScene`，新插分支走已有 `saveMessage(..., skillScene)` 重载
- 三处调用点（流式完成、流式错误、启动异常）传入 `doAgentChat` 中当前生效的
  `skillScene` 值（已覆盖首次绑定 / 会话绑定恢复 / retry 恢复三种来源；
  因 lambda 捕获需要，在 assistant 构建前固化为 effectively-final 局部变量）
- 历史消息接口已返回 `skill_scene` 全字段，无需改动

## 前端改动（`frontEnd/src/views/qa/ai/`）

- `AiChatPanel.vue`：
  - 移除用户气泡顶部 📎 a-tag（第 9 行）
  - AI 气泡正下方、citations 之上渲染归因胶囊；`skills` prop 查不到 scene
    （指令已停用/删除）时胶囊变灰 + tooltip「该快捷指令已停用」，显示原始 scene
  - `skillName()` helper 保留复用；tooltip 文案走 i18n
- `workbench.vue`：
  - 历史消息加载已映射 `skillScene`；`startStream` 创建 assistant 占位消息时
    带上当前 scene，流式期间即可实时显示

## 边界情况

- retry / 重新生成：沿用原消息 scene（后端 lastUser 恢复逻辑已有），归因不变
- 继续生成：占位消息与新插消息同一 scene，不重复归因
- 会话中途 Skill 被禁用：历史回复胶囊保留变灰，新消息走 `skill_invalid` 分支不再绑定
- 无 Skill 的普通回复：不渲染胶囊，零噪音

## 测试（手动）

1. 绑定 Skill 发消息 → 每条 AI 回复底部出现胶囊
2. 刷新页面 → 胶囊仍在（落库验证）
3. 停用该 Skill → 历史回复胶囊变灰 + tooltip
4. 无 Skill 会话 → 无胶囊
