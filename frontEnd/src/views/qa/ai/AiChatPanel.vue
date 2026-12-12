<template>
  <div class="chat-panel">
    <div class="chat-body">
      <Bubble.List
        v-if="messages.length"
        class="chat-bubbles"
        :items="bubbleItems"
        auto-scroll
      >
        <template #avatar="{ item }">
          <Avatar v-if="item.role === 'user'" :size="28" class="user-avatar" shape="circle"><IconUser /></Avatar>
          <Avatar v-else :size="28" class="ai-avatar" shape="circle"><IconRobot /></Avatar>
        </template>
        <!-- 等待AI响应的loading气泡（用户发送后、第一个token到达前） -->
        <template #loading>
          <span class="thinking-dots">
            <span class="dot"></span>
            <span class="dot"></span>
            <span class="dot"></span>
          </span>
        </template>
        <template #content="{ item }">
          <!-- 卡片消息：fallback 渲染工作台内置卡片，调用方可用 #card 插槽完全接管 -->
          <template v-if="item.role === 'card'">
            <slot name="card" :msg="item.extraInfo?.msg" :on-card-event="onCardEvent">
              <CasegenEntryCard
                v-if="msgOf(item).cardType === 'casegen-workflow' || msgOf(item).cardType === 'req-confirm' || msgOf(item).cardType === 'test-points' || msgOf(item).cardType === 'gen-progress' || msgOf(item).cardType === 'adopt-workspace' || msgOf(item).cardType === 'adopt-result'"
                :data="msgOf(item).data" :disabled="msgOf(item).done || props.generating" />
              <ReviewEntryCard
                v-else-if="msgOf(item).cardType === 'review-entry'"
                :data="msgOf(item).data" :disabled="msgOf(item).done || props.generating" />
              <CaseTypeCard
                v-else-if="msgOf(item).cardType === 'case-type-select'"
                :data="msgOf(item).data" :disabled="msgOf(item).done || props.generating"
                @select="(type) => onCardEvent({ cardType: 'case-type-select', type })" />
              <ApiCandidateCard
                v-else-if="msgOf(item).cardType === 'api-candidates'"
                :data="msgOf(item).data" :disabled="msgOf(item).done || props.generating"
                @select="(api) => onCardEvent({ cardType: 'api-candidates', api })" />
              <CaseDraftConfirmCard
                v-else-if="msgOf(item).cardType === 'case-draft'"
                :data="msgOf(item).data" :disabled="msgOf(item).done || props.generating"
                @saved="(data) => onCardEvent({ cardType: 'case-draft', action: 'saved', data, msg: msgOf(item) })" />
            </slot>
          </template>
          <!-- AI 消息：markstream-vue 专为流式 Markdown 设计，增量 AST 解析 + 内置打字光标 -->
          <template v-else-if="item.role === 'assistant' && msgOf(item)">
            <div class="md-body">
              <MarkdownRender :content="msgOf(item).content || ''" :final="msgOf(item)._done" mode="chat"
                custom-id="ai-chat"
                :custom-html-tags="['tool-status']"
                :typewriter="!msgOf(item)._done"
                :code-block-props="{ showHeader: true, showTooltips: true }"
                @copy-code="handleCopyCode" />
            </div>
            <div v-if="msgOf(item).skillScene && props.skills?.length" class="skill-chip" :class="{ 'skill-chip-disabled': skillDisabled(msgOf(item).skillScene) }">
              <Tooltip :title="skillDisabled(msgOf(item).skillScene) ? $t('qa.ai.chat.skillDisabled') : $t('qa.ai.chat.skillDriven', { name: skillName(msgOf(item).skillScene) })">
                <span>⚡ {{ skillName(msgOf(item).skillScene) }}</span>
              </Tooltip>
            </div>
            <div v-if="msgOf(item).citations?.length" class="msg-citations">
              <IconBook /> {{ $t('qa.ai.chat.basis') }} <template v-for="(t, i) in msgOf(item).citations" :key="i">《{{ t }}》{{ i < msgOf(item).citations.length - 1 ? ' ' : '' }}</template>
            </div>
            <div v-if="msgOf(item)._error" class="msg-error">
              <IconExclamationCircle /> {{ msgOf(item)._errorMsg }}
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
            :title="$t('qa.ai.chat.suggestHint')"
            :items="promptItems"
            wrap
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
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';
import { App, Avatar, Tooltip } from 'antdv-next';
import { Bubble, Prompts, Welcome } from 'ant-design-x-vue';
import { IconBook, IconExclamationCircle, IconRobot, IconUser } from '@/ui/icons';
import MarkdownRender, { setCustomComponents } from 'markstream-vue';
import 'markstream-vue/index.css';
import CasegenEntryCard from './cards/CasegenEntryCard.vue';
import ReviewEntryCard from './cards/ReviewEntryCard.vue';
import CaseTypeCard from './CaseTypeCard.vue';
import ApiCandidateCard from './ApiCandidateCard.vue';
import CaseDraftConfirmCard from './CaseDraftConfirmCard.vue';
import ToolStatusNode from './ToolStatusNode.vue';

setCustomComponents('ai-chat', {
  'tool-status': ToolStatusNode,
});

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
    } else {
      list.push({ ...base, role: 'assistant', content: msg.content || '', class: 'msg-ai' });
    }
  });
  if (props.generating && !hasActiveAiMessage.value) {
    list.push({ key: 'thinking', role: 'assistant', class: 'msg-ai', loading: true });
  }
  return list;
});

function msgOf(item: any): any {
  return item?.extraInfo?.msg;
}

const promptItems = computed(() =>
  (props.suggestions || []).map((s, i) => ({ key: `prompt-${i}`, label: s }))
);

const emit = defineEmits<{
  cardEvent: [data: any];
  suggestion: [text: string];
}>();

function onPromptClick({ data }: { data: { label?: any } }) {
  emit('suggestion', String(data.label ?? ''));
}

/** #card 插槽回传卡片事件（工作台卡片事件总线，插槽实现可自由选择是否使用） */
function onCardEvent(data: any) {
  emit('cardEvent', data);
}

const { t } = useI18n();
const { message } = App.useApp();

/** markstream-vue copy-code 事件：用户点击代码块复制按钮时触发 */
function handleCopyCode(text: string) {
  navigator.clipboard.writeText(text).then(() => {
    message.success(t('qa.ai.common.copied'));
  });
}
</script>

<style scoped>
.chat-panel { flex: 1; min-height: 0; display: flex; flex-direction: column; }
.chat-body { flex: 1; min-height: 0; position: relative; display: flex; flex-direction: column; }
.chat-panel :deep(.ant-bubble-list) { flex: 1; min-height: 0; height: 100%; }
.chat-panel :deep(.ant-bubble-list-scroll-box) { padding: 16px; }
.chat-panel :deep(.ant-bubble-list-scroll-content) { max-width: 860px; margin: 0 auto; width: 100%; }

.user-avatar { background: rgb(var(--primary-6)); color: #fff; }
.ai-avatar { background: var(--color-fill-3); color: var(--color-text-2); }

.chat-panel :deep(.msg-user .ant-bubble-content) { background: rgb(var(--primary-6)); color: #fff; }
.user-text { white-space: pre-wrap; word-break: break-word; }
.chat-panel :deep(.msg-card) { padding-inline-end: 0; }
.chat-panel :deep(.msg-card .ant-bubble-content) { background: transparent; padding: 0; }

.msg-citations { margin-top: 4px; font-size: 12px; color: var(--color-text-3); display: flex; align-items: center; gap: 4px; flex-wrap: wrap; }
.skill-chip { margin-top: 4px; }
.skill-chip span {
  display: inline-flex; align-items: center; gap: 3px;
  font-size: 12px; padding: 1px 10px; border-radius: 10px;
  background: rgb(var(--primary-1)); color: rgb(var(--primary-6)); cursor: default;
}
.skill-chip-disabled span { background: var(--color-fill-2); color: var(--color-text-3); }
.msg-error { margin-top: 4px; font-size: 12px; color: rgb(var(--danger-6)); display: flex; align-items: center; gap: 4px; }
.thinking-dots { display: inline-flex; gap: 4px; padding: 4px 0; }
.thinking-dots .dot { width: 6px; height: 6px; border-radius: 50%; background: var(--color-text-3); animation: thinking-bounce 1.4s infinite ease-in-out; }
.thinking-dots .dot:nth-child(2) { animation-delay: 0.2s; }
.thinking-dots .dot:nth-child(3) { animation-delay: 0.4s; }
@keyframes thinking-bounce { 0%, 80%, 100% { transform: scale(0.6); opacity: 0.4; } 40% { transform: scale(1); opacity: 1; } }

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
.md-body :deep(blockquote) { margin: 6px 0; padding: 4px 12px; border-left: 3px solid var(--color-border-3); color: var(--color-text-3); }
.md-body :deep(a) { color: rgb(var(--primary-6)); text-decoration: none; }
.md-body :deep(a:hover) { text-decoration: underline; }
.md-body :deep(table) { border-collapse: collapse; margin: 8px 0; font-size: 12px; width: 100%; }
.md-body :deep(th), .md-body :deep(td) { border: 1px solid var(--color-border-2); padding: 4px 8px; text-align: left; }
.md-body :deep(th) { background: var(--color-fill-3); font-weight: 600; }
.md-body :deep(hr) { border: none; border-top: 1px solid var(--color-border-2); margin: 10px 0; }
.md-body :deep(pre) { background: var(--color-fill-3); padding: 10px; border-radius: 4px; overflow-x: auto; margin: 6px 0; font-size: 12px; line-height: 1.5; position: relative; }
.md-body :deep(pre code) { background: none; padding: 0; font-size: 12px; }
.md-body :deep(code) { background: var(--color-fill-3); padding: 2px 4px; border-radius: 2px; font-size: 12px; }
.md-body :deep(img) { max-width: 100%; border-radius: 4px; }

.empty-suggestions { display: flex; flex-direction: column; align-items: center; justify-content: center; height: 100%; gap: 12px; padding: 24px; }
</style>
