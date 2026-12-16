<template>
  <div class="chat-panel">
    <div class="chat-body">
      <Bubble.List
        v-if="messages.length"
        class="chat-bubbles"
        :items="bubbleItems"
        auto-scroll
      >
        <template #content="{ item }">
          <!-- 卡片消息：fallback 渲染工作台内置卡片，调用方可用 #card 插槽完全接管 -->
          <template v-if="item.role === 'card'">
            <slot name="card" :msg="msgOf(item)" :on-card-event="onCardEvent">
              <ChatCardRenderer
                :msg="msgOf(item)"
                :disabled="msgOf(item)?.done || props.generating"
                @event="(e) => onCardEvent({ ...e, msg: msgOf(item) })"
              />
            </slot>
          </template>
          <!-- AI 消息：XMarkdown 流式渲染，Think / ThoughtChain / Sources / Actions 均为官方组件 -->
          <template v-else-if="item.role === 'assistant' && msgOf(item)">
            <Think
              v-if="msgOf(item).thinking"
              class="msg-think"
              :title="msgOf(item)._done ? $t('qa.ai.chat.thinkingTitle') : $t('qa.ai.chat.thinking')"
              :default-expanded="false"
              :loading="!msgOf(item)._done"
            >
              <div class="think-text">{{ msgOf(item).thinking }}</div>
            </Think>
            <div v-if="hasTools(msgOf(item))" class="msg-tools">
              <button
                type="button"
                class="tool-summary"
                :class="{ 'tool-summary-error': toolSummary(msgOf(item)).state === 'error' }"
                :aria-expanded="toolsExpanded(item)"
                @click="toggleTools(item)"
              >
                <IconLoading
                  v-if="toolSummary(msgOf(item)).state === 'running'"
                  class="tool-summary-icon tool-spin"
                />
                <IconExclamationCircle
                  v-else-if="toolSummary(msgOf(item)).state === 'error'"
                  class="tool-summary-icon"
                />
                <IconCheckCircle v-else class="tool-summary-icon" />
                <span class="tool-summary-text">{{ toolSummary(msgOf(item)).text }}</span>
                <span class="tool-summary-toggle">
                  {{ toolsExpanded(item) ? $t('qa.ai.common.collapse') : $t('qa.ai.common.expand') }}
                </span>
                <IconUp v-if="toolsExpanded(item)" class="tool-summary-arrow" />
                <IconDown v-else class="tool-summary-arrow" />
              </button>
              <div v-if="toolsExpanded(item)" class="tool-detail">
                <ThoughtChain line="dashed" :items="toolItems(msgOf(item))" />
              </div>
            </div>
            <div class="md-body">
              <XMarkdown
                :content="msgOf(item).content || ''"
                paragraph-tag="div"
                :streaming="{ hasNextChunk: !msgOf(item)._done, enableAnimation: true }"
              />
            </div>
            <div v-if="msgOf(item).skillScene && props.skills?.length" class="skill-chip" :class="{ 'skill-chip-disabled': skillDisabled(msgOf(item).skillScene) }">
              <Tooltip :title="skillDisabled(msgOf(item).skillScene) ? $t('qa.ai.chat.skillDisabled') : $t('qa.ai.chat.skillDriven', { name: skillName(msgOf(item).skillScene) })">
                <span>⚡ {{ skillName(msgOf(item).skillScene) }}</span>
              </Tooltip>
            </div>
            <Sources
              v-if="sourceItems(msgOf(item)).length"
              class="msg-sources"
              :title="$t('qa.ai.chat.basis')"
              :items="sourceItems(msgOf(item))"
            />
            <!-- 卡片并入本轮回复，随内容一起出现，避免独立气泡割裂 -->
            <div v-if="msgOf(item)._cards?.length" class="msg-cards">
              <ChatCardRenderer
                v-for="c in msgOf(item)._cards"
                :key="c._uid"
                :msg="c"
                :disabled="c.done || props.generating"
                @event="(e) => onCardEvent({ ...e, msg: c })"
              />
            </div>
            <div v-if="msgOf(item)._error" class="msg-error">
              <IconExclamationCircle /> {{ msgOf(item)._errorMsg }}
            </div>
            <div v-if="msgOf(item)._done && msgOf(item).content" class="msg-extra">
              <Actions :items="actionItems(msgOf(item))" />
              <Prompts
                v-if="suggestionItems(msgOf(item)).length"
                class="msg-followups"
                :items="suggestionItems(msgOf(item))"
                @item-click="onFollowupClick"
              />
            </div>
            <div v-if="item.extraInfo?.isLast && !props.generating && msgOf(item)._done && (msgOf(item).content || msgOf(item)._error)" class="msg-retry">
              <Button type="text" size="small" @click="emit('retry')">
                <template #icon><IconRefresh /></template>
                {{ $t('qa.ai.workbench.regenerate') }}
              </Button>
            </div>
          </template>
          <!-- 用户消息 -->
          <template v-else>
            <div class="user-text">{{ msgOf(item)?.content }}</div>
          </template>
        </template>
      </Bubble.List>
      <div v-else class="empty-suggestions">
        <slot name="empty">
          <Welcome
            variant="borderless"
            :title="$t('qa.ai.workbench.welcomeTitle')"
            :description="$t('qa.ai.workbench.welcomeDesc')"
          >
            <template #icon><IconRobot /></template>
          </Welcome>
          <Prompts
            class="empty-prompts"
            :title="$t('qa.ai.chat.suggestHint')"
            :items="promptItems"
            vertical
            @item-click="onPromptClick"
          />
        </slot>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'AiChatPanel' };
</script>

<script setup lang="ts">
import { computed, h, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { Button, Tooltip } from 'antdv-next';
import { Actions, Bubble, Prompts, Sources, Think, ThoughtChain, Welcome } from 'ant-design-x-vue';
import { XMarkdown } from '@ant-design-x-vue/x-markdown';
import '@ant-design-x-vue/x-markdown/themes/light.css';
import '@ant-design-x-vue/x-markdown/themes/dark.css';
import { IconCheckCircle, IconDown, IconExclamationCircle, IconLoading, IconRefresh, IconRobot, IconUp } from '@/ui/icons';
import ChatCardRenderer from './cards/ChatCardRenderer.vue';

const props = withDefaults(defineProps<{
  messages: any[];
  generating: boolean;
  suggestions?: string[];
  skills?: any[];
  toolLabels?: Record<string, string>;
}>(), {
  // 默认值即 qa 工作台工具名映射；编译器要求默认值内联，不能引用局部常量
  toolLabels: () => ({
    search_requirements: 'qa.ai.tool.searchRequirements',
    search_cases: 'qa.ai.tool.searchCases',
    search_bugs: 'qa.ai.tool.searchBugs',
    search_knowledge: 'qa.ai.tool.searchKnowledge',
    get_requirement_trace: 'qa.ai.tool.getRequirementTrace',
    create_test_case: 'qa.ai.tool.createTestCase',
    start_case_generation: 'qa.ai.tool.startCaseGeneration',
    ask_case_gen_type: 'qa.ai.tool.askCaseGenType',
    search_apis: 'qa.ai.tool.searchApis',
    start_api_case_generation: 'qa.ai.tool.startApiCaseGeneration',
  }),
});

/** 从 skills prop 查找指令名 */
function skillName(scene: string): string {
  return props.skills?.find((s: any) => s.scene === scene)?.name || scene;
}

/** 指令是否已停用/删除（归因胶囊变灰） */
function skillDisabled(scene: string): boolean {
  const s = props.skills?.find((sk: any) => sk.scene === scene);
  return !s || s.enabled !== 1;
}

/** 判断最后一条消息是否是 AI 侧消息（assistant/tool/card），用于决定是否显示等待loading */
const hasActiveAiMessage = computed(() => {
  const last = props.messages[props.messages.length - 1];
  return last && ['assistant', 'tool', 'card'].includes(last.role);
});

/** 已创建但尚未产出内容的助手消息（等首字/首包），气泡显示 loading */
function isPendingAssistant(msg: any): boolean {
  if (!props.generating || !msg || msg.role !== 'assistant') return false;
  return !msg._done && !msg._error && !msg.content && !msg.thinking && !msg.toolSteps?.length;
}

/** Bubble.List 数据：消息映射为气泡项，等待响应时追加 loading 气泡 */
const bubbleItems = computed(() => {
  const list: any[] = [];
  const msgs = props.messages;
  msgs.forEach((msg, idx) => {
    const base: any = {
      key: msg._uid ?? idx,
      extraInfo: { msg, isLast: idx === msgs.length - 1 },
    };
    if (msg.role === 'user') {
      list.push({ ...base, role: 'user', placement: 'end', class: 'msg-user' });
    } else if (msg.role === 'card') {
      list.push({ ...base, role: 'card', variant: 'borderless', class: 'msg-card' });
    } else if (msg.role === 'system') {
      list.push({ ...base, role: 'system', content: msg.content || '' });
    } else if (msg.role === 'divider') {
      list.push({ ...base, role: 'divider', content: msg.content || '' });
    } else {
      list.push({
        ...base,
        role: 'assistant',
        variant: 'borderless',
        content: msg.content || '',
        class: 'msg-ai',
        loading: isPendingAssistant(msg),
      });
    }
  });
  if (props.generating && !hasActiveAiMessage.value) {
    list.push({ key: 'thinking', role: 'assistant', variant: 'borderless', class: 'msg-ai', loading: true });
  }
  return list;
});

function msgOf(item: any): any {
  return item?.extraInfo?.msg;
}

/** 工具调用链展开状态：默认收起，按气泡 key 记录 */
const toolsExpandedMap = ref<Record<string, boolean>>({});

function toolsExpanded(item: any): boolean {
  return !!toolsExpandedMap.value[String(item?.key ?? '')];
}

function toggleTools(item: any) {
  const key = String(item?.key ?? '');
  toolsExpandedMap.value[key] = !toolsExpandedMap.value[key];
}

function hasTools(msg: any): boolean {
  return !!msg?.toolSteps?.length;
}

/** 工具入参摘要：关键字、需求 ID，或前两个普通参数 */
function toolArgText(step: any): string {
  const tool = step?.tool || '';
  const input = step?.input;
  if (!input || typeof input !== 'object' || Array.isArray(input)) return '';
  const entries = Object.entries(input).filter(
    ([, v]) => v !== undefined && v !== null && String(v).trim() !== ''
  );
  if (!entries.length) {
    return ['search_requirements', 'search_bugs', 'search_cases'].includes(tool)
      ? t('qa.ai.chat.toolArgRecent')
      : '';
  }
  const keyword = entries.find(([k]) => k === 'keyword');
  if (keyword) return t('qa.ai.chat.toolArgKeyword', { value: String(keyword[1]).trim() });
  const requirement = entries.find(([k]) => k === 'requirementId' || k === 'reqId');
  if (requirement) return t('qa.ai.chat.toolArgRequirement', { id: requirement[1] });
  const summary = entries
    .slice(0, 2)
    .map(([k, v]) => `${k}=${typeof v === 'object' ? JSON.stringify(v) : String(v)}`)
    .join(' · ');
  return summary.length > 40 ? `${summary.slice(0, 40)}…` : summary;
}

function toolStepTitle(step: any): string {
  const name = toolLabel(step?.tool);
  const arg = toolArgText(step);
  return arg ? `${name} · ${arg}` : name;
}

/** 工具调用摘要行：运行中显示当前动作，完成后按工具聚合次数 */
function toolSummary(msg: any): { state: 'running' | 'done' | 'error'; text: string } {
  const steps = msg?.toolSteps || [];
  const total = steps.length;
  const loadingStep = steps.find((s: any) => s.status === 'loading');
  if (loadingStep) {
    const done = steps.filter((s: any) => s.status !== 'loading').length;
    return {
      state: 'running',
      text: t('qa.ai.chat.toolSummaryRunning', {
        name: toolStepTitle(loadingStep),
        done,
        total,
      }),
    };
  }
  const counts = new Map<string, number>();
  steps.forEach((s: any) => {
    const name = toolLabel(s.tool);
    counts.set(name, (counts.get(name) || 0) + 1);
  });
  const detail = [...counts.entries()]
    .map(([name, count]) => t('qa.ai.chat.toolCount', { name, count }))
    .join(' · ');
  if (!msg?._done) {
    return {
      state: 'running',
      text: t('qa.ai.chat.toolSummaryGenerating', { count: total, detail }),
    };
  }
  const failed = steps.filter((s: any) => s.error || s.status === 'error').length;
  let text = detail
    ? t('qa.ai.chat.toolSummaryDoneDetail', { count: total, detail })
    : t('qa.ai.chat.toolSummaryDone', { count: total });
  if (failed) text += t('qa.ai.chat.toolSummaryFailed', { count: failed });
  return { state: failed ? 'error' : 'done', text };
}

/** 工具参数/结果原样输出 */
function formatToolValue(value: any): string {
  if (value === undefined || value === null) return '';
  if (typeof value === 'string') return value;
  try {
    return JSON.stringify(value);
  } catch {
    return String(value);
  }
}

/** 单条工具调用展开后的详情：原样输出入参与结果 */
function toolDetailContent(step: any) {
  const lines: string[] = [];
  const inputText = formatToolValue(step?.input);
  if (inputText) lines.push(inputText);
  const resultText = formatToolValue(step?.result);
  if (resultText) lines.push(resultText);
  return lines.length ? h('pre', { class: 'tool-step-log' }, lines.join('\n')) : undefined;
}

/** 工具调用链（ThoughtChain）：单条默认收起，点击标题查看参数与结果 */
function toolItems(msg: any): any[] {
  return (msg?.toolSteps || []).map((s: any, i: number) => {
    const titleText = toolStepTitle(s);
    return {
      key: s.toolCallId || `${s.tool || 'tool'}-${i}`,
      title: h('span', { class: 'tool-step-title', title: titleText }, titleText),
      status: s.error ? 'error' : s.status === 'loading' ? 'loading' : 'success',
      collapsible: true,
      content: toolDetailContent(s),
    };
  });
}

function toolLabel(tool?: string): string {
  const key = props.toolLabels?.[tool || ''] || tool || '';
  return key.includes('.') ? t(key) : key;
}

/** 引用来源（Sources） */
function sourceItems(msg: any): any[] {
  return (msg?.citations || []).map((c: any, i: number) =>
    typeof c === 'string' ? { key: i, title: c } : { key: c.key ?? i, ...c }
  );
}

function suggestionItems(msg: any): any[] {
  return (msg?.suggestions || []).map((s: any, i: number) => {
    const value = typeof s === 'string' ? s : s.value;
    const label = typeof s === 'string' ? s : s.label;
    return { key: `followup-${i}`, label, value };
  });
}

const promptItems = computed(() =>
  (props.suggestions || []).map((s, i) => ({ key: `prompt-${i}`, label: s }))
);

const emit = defineEmits<{
  cardEvent: [data: any];
  suggestion: [text: string];
  retry: [];
}>();

function onPromptClick({ data }: { data: { label?: any } }) {
  emit('suggestion', String(data.label ?? ''));
}

/** #card 插槽回传卡片事件（工作台卡片事件总线，插槽实现可自由选择是否使用） */
function onCardEvent(data: any) {
  emit('cardEvent', data);
}

const { t } = useI18n();

/** 操作区使用官方 Actions.Copy / Actions.Feedback，反馈值就地存在消息上 */
function actionItems(msg: any) {
  return [
    { key: 'copy', actionRender: () => h(Actions.Copy, { text: msg?.content || '' }) },
    {
      key: 'feedback',
      actionRender: () => h(Actions.Feedback, {
        value: msg?._feedback || 'default',
        onChange: (value: string) => { msg._feedback = value; },
      }),
    },
  ];
}

/** 追问建议使用官方 Prompts，点击后回填到输入框 */
function onFollowupClick({ data }: { data: any }) {
  emit('suggestion', String(data?.value ?? data?.label ?? ''));
}
</script>

<style scoped>
.chat-panel { flex: 1; min-height: 0; display: flex; flex-direction: column; }
.chat-body { flex: 1; min-height: 0; position: relative; display: flex; flex-direction: column; }
.chat-panel :deep(.ant-bubble-list) { flex: 1; min-height: 0; height: 100%; }
.chat-panel :deep(.ant-bubble-list-scroll-box) { padding: 16px; }
.chat-panel :deep(.ant-bubble-list-scroll-content) { max-width: 860px; margin: 0 auto; width: 100%; }

.chat-panel :deep(.msg-user .ant-bubble-content) { background: var(--ant-color-primary); color: var(--ant-color-text-light-solid); }
.user-text { white-space: pre-wrap; word-break: break-word; }
.chat-panel :deep(.msg-card) { padding-inline-end: 0; }
.chat-panel :deep(.msg-card .ant-bubble-content) { background: transparent; padding: 0; }

.msg-think, .msg-tools { margin-bottom: 8px; }
.tool-summary {
  display: flex; align-items: center; gap: 6px; width: 100%;
  padding: 4px 8px; margin: 0;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 6px;
  background: var(--ant-color-fill-secondary);
  color: var(--ant-color-text-secondary);
  font-size: 12px; line-height: 20px; text-align: left; cursor: pointer;
}
.tool-summary:hover { color: var(--ant-color-text); }
.tool-summary-icon { flex: none; display: inline-flex; }
.tool-summary-error .tool-summary-icon { color: var(--ant-color-error); }
.tool-summary-text { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tool-summary-toggle { flex: none; color: var(--ant-color-text-tertiary); }
.tool-summary-arrow { flex: none; font-size: 10px; color: var(--ant-color-text-tertiary); }
.tool-detail {
  margin-top: 6px; padding: 2px 6px 0 8px;
  max-height: 240px; overflow-y: auto; overscroll-behavior: contain;
  scrollbar-width: thin; scrollbar-color: var(--ant-color-border) transparent;
}
.tool-detail::-webkit-scrollbar { width: 6px; }
.tool-detail::-webkit-scrollbar-thumb { background: var(--ant-color-border); border-radius: 3px; }
.tool-detail::-webkit-scrollbar-track { background: transparent; }
.tool-detail :deep(.ant-thought-chain-node-box) { flex: 1; min-width: 0; }
.tool-detail :deep(.ant-thought-chain-node-header) { min-width: 0; }
.tool-detail :deep(.ant-thought-chain-node-collapsible) {
  min-width: 0; padding-inline-end: 0; align-items: center;
}
.tool-detail :deep(.ant-thought-chain-node-collapse-icon) { display: none; }
.tool-detail :deep(.tool-step-title) {
  flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.tool-detail :deep(.tool-step-log) {
  margin: 0; padding: 6px 8px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px; line-height: 1.5;
  color: var(--ant-color-text-secondary);
  background: var(--ant-color-fill-tertiary);
  border-radius: 4px;
  white-space: pre-wrap; word-break: break-word;
  max-height: 160px; overflow: auto;
}
.tool-spin { animation: tool-spin 1s linear infinite; }
@keyframes tool-spin { to { transform: rotate(360deg); } }
.think-text {
  white-space: pre-wrap; font-size: 12px; color: var(--ant-color-text-secondary);
  max-height: 240px; overflow-y: auto; overscroll-behavior: contain;
  padding-right: 4px; scrollbar-width: thin; scrollbar-color: var(--ant-color-border) transparent;
}
.msg-sources { margin-top: 8px; }
.msg-cards { display: flex; flex-direction: column; gap: 8px; margin-top: 8px; max-width: 640px; }
.msg-extra { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; margin-top: 6px; }
.msg-followups { flex-basis: 100%; }
.msg-followups :deep(.ant-prompts-list) { padding: 0; }
.msg-followups :deep(.ant-prompts-item) { padding: 4px 10px; font-size: 12px; }
.skill-chip { margin-top: 4px; }
.skill-chip span {
  display: inline-flex; align-items: center; gap: 3px;
  font-size: 12px; padding: 1px 10px; border-radius: 10px;
  background: var(--ant-color-primary-bg); color: var(--ant-color-primary); cursor: default;
}
.skill-chip-disabled span { background: var(--ant-color-fill-secondary); color: var(--ant-color-text-tertiary); }
.msg-error { margin-top: 4px; font-size: 12px; color: var(--ant-color-error); display: flex; align-items: center; gap: 4px; }
.msg-retry { margin-top: 2px; }

.md-body { font-size: 13px; line-height: 1.6; text-align: left; word-break: break-word; }
.md-body :deep(h1), .md-body :deep(h2), .md-body :deep(h3),
.md-body :deep(h4), .md-body :deep(h5), .md-body :deep(h6) { margin: 12px 0 6px; font-weight: 600; line-height: 1.3; }
.md-body :deep(h1) { font-size: 18px; }
.md-body :deep(h2) { font-size: 16px; }
.md-body :deep(h3) { font-size: 14px; }
.md-body :deep(h4), .md-body :deep(h5), .md-body :deep(h6) { font-size: 13px; }
.md-body :deep(p) { margin: 6px 0; }
.md-body :deep(ul), .md-body :deep(ol) { margin: 6px 0; padding-left: 20px; }
.md-body :deep(li) { margin: 2px 0; }
.md-body :deep(blockquote) { margin: 6px 0; padding: 4px 12px; border-left: 3px solid var(--ant-color-border); color: var(--ant-color-text-tertiary); }
.md-body :deep(a) { color: var(--ant-color-primary); text-decoration: none; }
.md-body :deep(a:hover) { text-decoration: underline; }
.md-body :deep(table) { border-collapse: collapse; margin: 8px 0; font-size: 12px; width: 100%; }
.md-body :deep(th), .md-body :deep(td) { border: 1px solid var(--ant-color-border-secondary); padding: 4px 8px; text-align: left; }
.md-body :deep(th) { background: var(--ant-color-fill-secondary); font-weight: 600; }
.md-body :deep(hr) { border: none; border-top: 1px solid var(--ant-color-border-secondary); margin: 10px 0; }
.md-body :deep(pre) { background: var(--ant-color-fill-secondary); padding: 10px; border-radius: 4px; overflow-x: auto; margin: 6px 0; font-size: 12px; line-height: 1.5; position: relative; }
.md-body :deep(pre code) { background: none; padding: 0; font-size: 12px; }
.md-body :deep(code) { background: var(--ant-color-fill-secondary); padding: 2px 4px; border-radius: 2px; font-size: 12px; }
.md-body :deep(img) { max-width: 100%; border-radius: 4px; }

.empty-suggestions { display: flex; flex-direction: column; align-items: center; justify-content: center; height: 100%; gap: 12px; padding: 16px; }
.empty-prompts { width: 100%; max-width: 420px; }
.empty-prompts :deep(.ant-prompts-list) { padding: 0; }
</style>
