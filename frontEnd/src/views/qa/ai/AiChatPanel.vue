<template>
  <div class="chat-panel">
    <div class="chat-body">
      <BubbleList
        v-if="messages.length"
        class="chat-bubbles"
        :items="bubbleItems"
        auto-scroll
      >
        <template #loadingRender>
          <span class="msg-pending">
            <ThinkingOrb activity="solving" :speed="1.5" :size="25" aria-hidden="true" />
          </span>
        </template>
        <template #contentRender="{ item }">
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
          <template v-else-if="item.role === 'ai' && msgOf(item)">
            <Think
              v-if="msgOf(item).thinking"
              class="msg-think"
              :title="msgOf(item)._done ? $t('qa.ai.chat.thinkingTitle') : $t('qa.ai.chat.thinking')"
              :default-expanded="false"
              :loading="!msgOf(item)._done ? thinkingOrb() : false"
            >
              <div class="think-text">{{ msgOf(item).thinking }}</div>
            </Think>
            <div v-if="hasTools(msgOf(item))" class="msg-tools">
              <ThoughtChain
                line="dashed"
                :expanded-keys="toolsExpandedKeys(msgOf(item))"
                :items="toolItems(msgOf(item))"
                @update:expanded-keys="(keys) => setToolsExpanded(msgOf(item), keys)"
              >
                <template #iconRender="{ status, originNode }">
                  <ThinkingOrb
                    v-if="status === 'loading'"
                    activity="solving"
                    :speed="1.5"
                    :size="25"
                    aria-hidden="true"
                  />
                  <OriginIcon v-else :node="originNode" />
                </template>
                <template #content>
                  <ThoughtChain
                    :line="false"
                    :items="toolStepItems(msgOf(item))"
                  >
                    <template #iconRender="{ item: step, status, originNode }">
                      <ThinkingOrb
                        v-if="status === 'loading'"
                        activity="solving"
                        :speed="1.5"
                        :size="25"
                        aria-hidden="true"
                      />
                      <OriginIcon v-else :node="originNode" />
                    </template>
                    <template #title="{ item: step }">
                      <span>{{ step.title }}</span>
                      <span v-if="step.arg" class="tool-step-arg">{{ step.arg }}</span>
                    </template>
                    <template #content="{ item: step }">
                      <pre v-if="step.content" class="tool-step-log">{{ step.content }}</pre>
                    </template>
                  </ThoughtChain>
                </template>
              </ThoughtChain>
            </div>
            <div class="md-body">
              <XMarkdown
                :content="msgOf(item).content || ''"
                :class-name="mdThemeClass"
                paragraph-tag="div"
                :streaming="!msgOf(item)._done"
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
            >
              <FileCardList
                :items="sourceItems(msgOf(item))"
                size="small"
                overflow="wrap"
              />
            </Sources>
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
              <Actions :items="actionItems">
                <template #actionRender="{ item: action }">
                  <ActionsCopy
                    v-if="action.key === 'copy'"
                    :text="msgOf(item)?.content || ''"
                  />
                  <ActionsFeedback
                    v-else-if="action.key === 'feedback'"
                    :value="msgOf(item)?._feedback || 'default'"
                    @change="(value) => setFeedback(msgOf(item), value)"
                  />
                </template>
              </Actions>
              <Prompts
                v-if="suggestionItems(msgOf(item)).length"
                class="msg-followups"
                :items="suggestionItems(msgOf(item))"
                @item-click="onFollowupClick"
              />
            </div>
          </template>
          <!-- 用户消息 -->
          <template v-else>
            <div class="user-text">{{ msgOf(item)?.content }}</div>
          </template>
        </template>
      </BubbleList>
      <div v-else class="empty-suggestions">
        <slot name="empty">
          <Welcome
            :title="$t('qa.ai.workbench.welcomeTitle')"
            :description="$t('qa.ai.workbench.welcomeDesc')"
          >
            <template #icon>
              <Avatar
                shape="square"
                :size="48"
                class="welcome-icon"
                :icon="h(IconRobot)"
              />
            </template>
            <template #extra>
              <Button type="primary" @click="emit('focusInput')">
                <template #icon><IconSend /></template>
                {{ $t('qa.ai.workbench.startChat') }}
              </Button>
            </template>
          </Welcome>
          <Prompts
            class="empty-prompts"
            :title="$t('qa.ai.chat.suggestHint')"
            :items="promptItems"
            vertical
            @item-click="onPromptClick"
          >
            <template #iconRender="{ item }">
              <IconSearch v-if="item.key === 'prompt-0'" style="color: #1890ff" />
              <IconOrderedList v-else-if="item.key === 'prompt-1'" style="color: #52c41a" />
              <IconBug v-else-if="item.key === 'prompt-2'" style="color: #ff4d4f" />
              <IconInfoCircleFill v-else-if="item.key === 'prompt-3'" style="color: #722ed1" />
              <IconBook v-else-if="item.key === 'prompt-4'" style="color: #13c2c2" />
              <IconThunderbolt v-else style="color: #fa8c16" />
            </template>
          </Prompts>
        </slot>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'AiChatPanel' };
</script>

<script setup lang="ts">
import { computed, defineComponent, h } from 'vue';
import { useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { Avatar, Button, Tooltip } from 'antdv-next';
import { Actions, ActionsCopy, ActionsFeedback, BubbleList, FileCardList, Prompts, Sources, Think, ThoughtChain, Welcome } from '@antdv-next/x';
import type { FileCardProps } from '@antdv-next/x';
import { ThinkingOrb } from '@antdv-next/x-pro';
import { XMarkdown } from '@antdv-next/x-markdown';
import '@antdv-next/x-markdown/themes/index.css';
import '@antdv-next/x-markdown/themes/light.css';
import '@antdv-next/x-markdown/themes/dark.css';
import { IconBook, IconBug, IconExclamationCircle, IconInfoCircleFill, IconOrderedList, IconRobot, IconSearch, IconSend, IconThunderbolt, IconUser } from '@/ui/icons';
import { useAppStore } from '@/store';
import ChatCardRenderer from './cards/ChatCardRenderer.vue';

/** fallback 渲染 ThoughtChain 原状态图标 VNode */
const OriginIcon = defineComponent({
  name: 'OriginIcon',
  props: { node: { type: null, default: null } },
  setup: (p) => () => p.node,
});

const props = withDefaults(defineProps<{
  messages: any[];
  generating: boolean;
  suggestions?: Array<string | { label: string; description?: string }>;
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
    start_requirement_review: 'qa.ai.tool.startRequirementReview',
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

/** BubbleList 数据：消息映射为气泡项，等待响应时追加 loading 气泡 */
const bubbleItems = computed(() => {
  const list: any[] = [];
  const msgs = props.messages;
  msgs.forEach((msg, idx) => {
    const base: any = {
      key: msg._uid ?? idx,
      extraInfo: { msg, isLast: idx === msgs.length - 1 },
    };
    if (msg.role === 'user') {
      list.push({
        ...base,
        role: 'user',
        placement: 'end',
        class: 'msg-user',
        avatar: h(Avatar, { size: 32, class: 'bubble-avatar bubble-avatar-user', icon: h(IconUser) }),
      });
    } else if (msg.role === 'card') {
      list.push({ ...base, role: 'card', variant: 'borderless', class: 'msg-card' });
    } else if (msg.role === 'system') {
      list.push({ ...base, role: 'system', content: msg.content || '' });
    } else if (msg.role === 'divider') {
      list.push({ ...base, role: 'divider', content: msg.content || '' });
    } else {
      list.push({
        ...base,
        role: 'ai',
        variant: 'borderless',
        content: msg.content || '',
        class: 'msg-ai',
        loading: isPendingAssistant(msg),
        avatar: h(Avatar, { size: 32, class: 'bubble-avatar bubble-avatar-ai', icon: h(IconRobot) }),
      });
    }
  });
  if (props.generating && !hasActiveAiMessage.value) {
    list.push({
      key: 'thinking',
      role: 'ai',
      variant: 'borderless',
      class: 'msg-ai',
      loading: true,
      avatar: h(Avatar, { size: 32, class: 'bubble-avatar bubble-avatar-ai', icon: h(IconRobot) }),
    });
  }
  return list;
});

function msgOf(item: any): any {
  return item?.extraInfo?.msg;
}

function hasTools(msg: any): boolean {
  return !!msg?.toolSteps?.length;
}

function toolsRunning(msg: any): boolean {
  return (msg?.toolSteps || []).some((s: any) => s.status === 'loading');
}

function toolsFailed(msg: any): boolean {
  return (msg?.toolSteps || []).some((s: any) => s.error || s.status === 'error');
}

const TOOLS_KEY = 'tools';

function toolsExpandedKeys(msg: any): string[] {
  return msg?._toolsOpen ? [TOOLS_KEY] : [];
}

function setToolsExpanded(msg: any, keys: string[]) {
  if (msg) msg._toolsOpen = keys.includes(TOOLS_KEY);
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
function toolDetailText(step: any): string {
  const lines: string[] = [];
  const inputText = formatToolValue(step?.input);
  if (inputText) lines.push(inputText);
  const resultText = formatToolValue(step?.result);
  if (resultText) lines.push(resultText);
  return lines.join('\n');
}

/** 工具调用链（ThoughtChain）：外层一个折叠项，展开后为每个工具调用的嵌套项与原样日志 */
function toolItems(msg: any): any[] {
  return [{
    key: TOOLS_KEY,
    title: t('qa.ai.chat.toolCalls', { count: msg?.toolSteps?.length || 0 }),
    status: toolsRunning(msg) ? 'loading' : toolsFailed(msg) ? 'error' : 'success',
    collapsible: true,
  }];
}

function stepStatus(step: any) {
  return step?.error || step?.status === 'error' ? 'error' : step?.status === 'loading' ? 'loading' : 'success';
}

/** Think 自定义 loading 指示器 */
function thinkingOrb() {
  return h(ThinkingOrb, { activity: 'solving', speed: 1.5, size: 25, 'aria-hidden': 'true' });
}

/** 内层每个工具调用节点的折叠明细：标题为工具名与参数摘要（同行），展开内容为原样入参与结果 */
function toolStepItems(msg: any): any[] {
  return (msg?.toolSteps || []).map((s: any, i: number) => ({
    key: s.toolCallId || `${s.tool || 'tool'}-${i}`,
    title: toolLabel(s.tool),
    arg: toolArgText(s) || undefined,
    status: stepStatus(s),
    collapsible: true,
    collapseIcon: false,
    content: toolDetailText(s),
  }));
}

function toolLabel(tool?: string): string {
  const key = props.toolLabels?.[tool || ''] || tool || '';
  return key.includes('.') ? t(key) : key;
}

/** 文档类型：优先用后端返回的 docType，旧数据缺省时按标题后缀推断 */
function docTypeOf(title: string, docType?: string): string {
  if (docType) return docType.toUpperCase();
  const lower = (title || '').toLowerCase();
  if (lower.endsWith('.md') || lower.endsWith('.markdown') || lower.endsWith('.mdx')) return 'MD';
  if (lower.endsWith('.txt')) return 'TXT';
  return '';
}

/** 引用来源（Sources + FileCardList），有文档 ID 时点击跳到知识库编辑页 */
function sourceItems(msg: any): FileCardProps[] {
  return (msg?.citations || []).map((c: any, i: number): FileCardProps => {
    const source = typeof c === 'string' ? { title: c } : (c || {});
    const title = source.title || source.name || '';
    const docType = docTypeOf(title, source.docType);
    const docId = citationDocId(source);
    return {
      key: source.sourceId ?? source.key ?? i,
      name: title,
      icon: docType === 'MD' ? 'markdown' : 'default',
      ...(docType ? { description: docType } : {}),
      ...(docId != null ? { onClick: () => openKnowledgeDoc(docId) } : {}),
    };
  });
}

/** sourceId 形如 doc:12，缺省时兼容直接返回的 docId */
function citationDocId(source: any): number | null {
  const raw = source.docId ?? String(source.sourceId ?? '').replace(/^doc:/, '');
  const id = Number(raw);
  return Number.isInteger(id) && id > 0 ? id : null;
}

function openKnowledgeDoc(docId: number) {
  router.push({name: 'KnowledgeEdit', query: {id: String(docId)}});
}

function suggestionItems(msg: any): any[] {
  return (msg?.suggestions || []).map((s: any, i: number) => ({
    key: `followup-${i}`,
    label: typeof s === 'string' ? s : (s.label ?? s.value ?? ''),
  }));
}

const promptItems = computed(() =>
  (props.suggestions || []).map((s: any, i: number) => {
    const item = typeof s === 'string' ? { label: s } : s;
    return {
      key: `prompt-${i}`,
      label: item.label ?? '',
      ...(item.description ? { description: item.description } : {}),
    };
  })
);

const emit = defineEmits<{
  cardEvent: [data: any];
  suggestion: [text: string];
  focusInput: [];
}>();

function onPromptClick({ data }: { data: { label?: any } }) {
  emit('suggestion', String(data.label ?? ''));
}

/** #card 插槽回传卡片事件（工作台卡片事件总线，插槽实现可自由选择是否使用） */
function onCardEvent(data: any) {
  emit('cardEvent', data);
}

const { t } = useI18n();
const router = useRouter();
const appStore = useAppStore();
const mdThemeClass = computed(() => (appStore.theme === 'dark' ? 'x-markdown-dark' : 'x-markdown-light'));

/** 操作区使用官方 Actions 预设组件，反馈值就地存在消息上 */
const actionItems = [{ key: 'copy' }, { key: 'feedback' }];

function setFeedback(msg: any, value: string) {
  if (msg) msg._feedback = value;
}

/** 追问建议使用官方 Prompts，点击后回填到输入框 */
function onFollowupClick({ data }: { data: any }) {
  emit('suggestion', String(data?.label ?? ''));
}
</script>

<style scoped>
.chat-panel { flex: 1; min-height: 0; display: flex; flex-direction: column; }
.chat-body { flex: 1; min-height: 0; position: relative; display: flex; flex-direction: column; }
.chat-panel :deep(.antd-bubble-list) { flex: 1; min-height: 0; height: 100%; }
.chat-panel :deep(.antd-bubble-list-scroll-box) { padding: 16px; }
.chat-panel :deep(.antd-bubble-list-scroll-content) { max-width: 860px; margin: 0 auto; width: 100%; }

.chat-panel :deep(.msg-user .antd-bubble-content) { background: var(--ant-color-primary); color: var(--ant-color-text-light-solid); }
.user-text { white-space: pre-wrap; word-break: break-word; }
.bubble-avatar { flex-shrink: 0; }
.bubble-avatar-ai { background: var(--ant-color-primary-bg); color: var(--ant-color-primary); }
.bubble-avatar-user { background: var(--ant-color-primary); color: var(--ant-color-text-light-solid); }
.chat-panel :deep(.msg-card) { padding-inline-end: 0; }
.chat-panel :deep(.msg-card .antd-bubble-content) { background: transparent; padding: 0; }

.msg-think { margin-bottom: 8px; }
.msg-tools { margin-bottom: 8px; }
.msg-pending { display: inline-flex; align-items: center; align-self: center; padding: 0 4px; }
.msg-tools :deep(.antd-thought-chain-node-box) { flex: 1; min-width: 0; }
.msg-tools :deep(.antd-thought-chain-node-header) { min-width: 0; }
.msg-tools :deep(.antd-thought-chain-node-collapsible) { min-width: 0; padding-inline-end: 0; }
.tool-step-arg { margin-left: 6px; font-size: 12px; color: var(--ant-color-text-tertiary); }
.msg-tools :deep(.tool-step-log) {
  margin: 0; padding: 6px 8px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px; line-height: 1.5;
  color: var(--ant-color-text-secondary);
  background: var(--ant-color-fill-tertiary);
  border-radius: 4px;
  white-space: pre-wrap; word-break: break-word;
  max-height: 160px; overflow: auto;
}
.think-text {
  white-space: pre-wrap; font-size: 12px; color: var(--ant-color-text-secondary);
  max-height: 240px; overflow-y: auto; overscroll-behavior: contain;
  padding-right: 4px; scrollbar-width: thin; scrollbar-color: var(--ant-color-border) transparent;
}
.msg-sources { margin-top: 8px; }
.msg-cards { display: flex; flex-direction: column; gap: 8px; margin-top: 8px; max-width: 640px; }
.chat-panel :deep(.msg-cards .entry-card),
.chat-panel :deep(.msg-card .entry-card),
.chat-panel :deep(.msg-cards .a2ui-query-card),
.chat-panel :deep(.msg-card .a2ui-query-card),
.chat-panel :deep(.msg-cards .x-showcase),
.chat-panel :deep(.msg-card .x-showcase),
.chat-panel :deep(.msg-cards .adopt-result-card),
.chat-panel :deep(.msg-card .adopt-result-card),
.chat-panel :deep(.msg-cards .adopt-workspace-card),
.chat-panel :deep(.msg-card .adopt-workspace-card),
.chat-panel :deep(.msg-cards .req-confirm-card),
.chat-panel :deep(.msg-card .req-confirm-card),
.chat-panel :deep(.msg-cards .cdc),
.chat-panel :deep(.msg-card .cdc) {
  box-shadow: var(--ant-box-shadow-tertiary, 0 1px 4px rgba(0, 0, 0, 0.06), 0 4px 12px rgba(0, 0, 0, 0.04));
}
.msg-extra { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; margin-top: 6px; }
.msg-followups { flex-basis: 100%; }
.msg-followups :deep(.antd-prompts-list) { padding: 0; }
.msg-followups :deep(.antd-prompts-item) { padding: 4px 10px; font-size: 12px; }
.skill-chip { margin-top: 4px; }
.skill-chip span {
  display: inline-flex; align-items: center; gap: 3px;
  font-size: 12px; padding: 1px 10px; border-radius: 10px;
  background: var(--ant-color-primary-bg); color: var(--ant-color-primary); cursor: default;
}
.skill-chip-disabled span { background: var(--ant-color-fill-secondary); color: var(--ant-color-text-tertiary); }
.msg-error { margin-top: 4px; font-size: 12px; color: var(--ant-color-error); display: flex; align-items: center; gap: 4px; }

.md-body { text-align: left; word-break: break-word; }

.empty-suggestions { display: flex; flex-direction: column; align-items: center; justify-content: center; height: 100%; gap: 12px; padding: 16px; }
.empty-suggestions :deep(.antd-welcome) { width: 100%; max-width: 520px; }
.welcome-icon { flex-shrink: 0; background: var(--ant-color-primary-bg); color: var(--ant-color-primary); font-size: 24px; border-radius: 12px; }
.empty-prompts { width: 100%; max-width: 520px; }
.empty-prompts :deep(.antd-prompts-list) { padding: 0; }
</style>
