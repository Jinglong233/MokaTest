<template>
  <div class="point-chat">
    <div class="pc-header">
      <span class="pc-icon"><IconRobot /></span>
      <div class="pc-head-text">
        <div class="pc-title-row">
          <span class="pc-title">{{ title }}</span>
          <span v-if="generating && liveText" class="pc-live">
            <IconLoading spin class="pc-live-spin" />
            <span class="pc-live-text">{{ liveText }}</span>
          </span>
        </div>
        <div v-if="hint" class="pc-hint">{{ hint }}</div>
      </div>
    </div>
    <div class="pc-body">
      <BubbleList
        v-if="bubbleItems.length"
        ref="bubbleListRef"
        class="pc-bubbles"
        :items="bubbleItems"
        :auto-scroll="true"
      >
        <template #contentRender="{ item }">
          <template v-if="item.role === 'user'">
            <div class="user-text">{{ msgOf(item)?.content }}</div>
          </template>
          <template v-else-if="msgOf(item)">
            <Think
              v-if="msgOf(item).thinking"
              class="msg-think"
              :title="msgOf(item)._done ? $t('qa.ai.chat.thinkingTitle') : $t('qa.ai.chat.thinking')"
              :default-expanded="false"
              :loading="!msgOf(item)._done"
            >
              <div class="think-text">{{ msgOf(item).thinking }}</div>
            </Think>
            <div v-if="msgOf(item).content" class="md-body">
              <XMarkdown
                :content="msgOf(item).content || ''"
                :class-name="mdThemeClass"
                paragraph-tag="div"
                :streaming="!msgOf(item)._done"
              />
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
            </div>
          </template>
        </template>
      </BubbleList>
    </div>
    <Prompts
      v-if="promptItems.length && !generating"
      class="pc-suggestions"
      :items="promptItems"
      wrap
      @item-click="onSuggestionClick"
    >
      <template #iconRender="{ item }">
        <IconPlusCircle v-if="item.key === 'suggestion-0'" style="color: #52c41a" />
        <IconSafe v-else-if="item.key === 'suggestion-1'" style="color: #1890ff" />
        <IconThunderbolt v-else-if="item.key === 'suggestion-2'" style="color: #fa8c16" />
        <IconUserGroup v-else style="color: #722ed1" />
      </template>
    </Prompts>
    <div class="pc-sender">
      <Sender
        v-model:value="inputModel"
        :loading="generating"
        :placeholder="placeholder"
        @submit="onSend"
        @cancel="$emit('stop')"
      />
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'PointChat' };
</script>

<script setup lang="ts">
import { ref, computed, nextTick, h } from 'vue';
import { Avatar } from 'antdv-next';
import { Actions, ActionsCopy, ActionsFeedback, BubbleList, Prompts, Sender, Think } from '@antdv-next/x';
import { XMarkdown } from '@antdv-next/x-markdown';
import '@antdv-next/x-markdown/themes/index.css';
import '@antdv-next/x-markdown/themes/light.css';
import '@antdv-next/x-markdown/themes/dark.css';
import { IconLoading, IconPlusCircle, IconRobot, IconSafe, IconThunderbolt, IconUser, IconUserGroup } from '@/ui/icons';
import { useAppStore } from '@/store';

const props = withDefaults(defineProps<{
  messages: any[];
  generating: boolean;
  placeholder?: string;
  title?: string;
  hint?: string;
  liveText?: string;
  suggestions?: string[];
}>(), {
  placeholder: '',
  title: '',
  hint: '',
  liveText: '',
  suggestions: () => [] as string[],
});
const emit = defineEmits(['send', 'stop']);

const inputModel = ref('');
const bubbleListRef = ref<any>();
const appStore = useAppStore();
const mdThemeClass = computed(() => (appStore.theme === 'dark' ? 'x-markdown-dark' : 'x-markdown-light'));

const hasActiveAiMsg = computed(() => {
  const last = props.messages[props.messages.length - 1];
  return last && last.role === 'assistant';
});

/** 已创建但尚未产出内容的助手消息：气泡显示 loading */
function isPendingAssistant(msg: any): boolean {
  if (!props.generating || !msg || msg.role !== 'assistant') return false;
  return !msg._done && !msg._isQa && !msg.content && !msg.thinking;
}

const bubbleItems = computed(() => {
  const list: any[] = [];
  props.messages.forEach((msg, idx) => {
    const base: any = { key: msg._uid ?? idx, extraInfo: { msg } };
    if (msg.role === 'user') {
      list.push({
        ...base,
        role: 'user',
        placement: 'end',
        class: 'msg-user',
        avatar: h(Avatar, { size: 32, class: 'bubble-avatar bubble-avatar-user', icon: h(IconUser) }),
      });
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
  if (props.generating && !hasActiveAiMsg.value) {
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

// 自动滚动由 BubbleList 的 auto-scroll 负责；流式增量时只在用户仍停留在底部时才跟随
function isNearBottom(): boolean {
  const box = bubbleListRef.value?.scrollBoxNativeElement as HTMLElement | undefined;
  if (!box) return true;
  return Math.abs(box.scrollTop) <= 60;
}
function scrollToBottom() {
  if (!isNearBottom()) return;
  nextTick(() => bubbleListRef.value?.scrollTo({ top: 'bottom', behavior: 'auto' }));
}
function forceScrollToBottom() {
  nextTick(() => bubbleListRef.value?.scrollTo({ top: 'bottom', behavior: 'auto' }));
}
function onSend(value?: string) {
  const text = (value ?? inputModel.value).trim();
  if (!text || props.generating) return;
  emit('send', text);
  inputModel.value = '';
}

function onSuggestionClick({ data }: { data: { label?: any } }) {
  if (props.generating) return;
  emit('send', String(data?.label ?? ''));
}

const promptItems = computed(() =>
  props.suggestions.map((s, i) => ({ key: `suggestion-${i}`, label: s }))
);

const actionItems = [{ key: 'copy' }, { key: 'feedback' }];

function setFeedback(msg: any, value: string) {
  if (msg) msg._feedback = value;
}

defineExpose({ scrollToBottom, forceScrollToBottom });
</script>

<style scoped>
.point-chat { display: flex; flex-direction: column; height: 100%; min-height: 0; }
.pc-header { display: flex; align-items: center; gap: 10px; padding: 10px 14px; flex-shrink: 0; border-bottom: 1px solid var(--ant-color-border-secondary); }
.pc-icon { flex-shrink: 0; width: 26px; height: 26px; border-radius: 8px; background: var(--ant-color-primary-bg); color: var(--ant-color-primary); display: inline-flex; align-items: center; justify-content: center; font-size: 14px; }
.pc-head-text { flex: 1; min-width: 0; }
.pc-title-row { display: flex; align-items: center; gap: 8px; min-width: 0; }
.pc-title { flex-shrink: 0; font-size: 14px; font-weight: 600; color: var(--ant-color-text); line-height: 1.4; }
.pc-live { display: inline-flex; align-items: center; gap: 5px; min-width: 0; font-size: 12px; color: var(--ant-color-primary); }
.pc-live-spin { flex-shrink: 0; }
.pc-live-text { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pc-hint { font-size: 12px; color: var(--ant-color-text-tertiary); margin-top: 2px; line-height: 1.5; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pc-body { flex: 1; min-height: 0; display: flex; flex-direction: column; overflow: hidden; }
.pc-body :deep(.antd-bubble-list) { flex: 1; min-height: 0; height: 100%; display: flex; flex-direction: column; }
.pc-body :deep(.antd-bubble-list-scroll-box) { flex: 1; min-height: 0; height: 100%; padding: 12px 14px; box-sizing: border-box; }
.pc-body :deep(.antd-bubble-list-scroll-content) { width: 100%; }
.pc-suggestions { padding: 0 12px 8px; flex-shrink: 0; }
.pc-suggestions :deep(.antd-prompts-list) { padding: 0; gap: 6px; }
.pc-suggestions :deep(.antd-prompts-item) { padding: 2px 10px; font-size: 13px; line-height: 22px; border-radius: 12px; }
.pc-bubbles :deep(.msg-user .antd-bubble-content) { background: var(--ant-color-primary); color: var(--ant-color-text-light-solid); }
.user-text { white-space: pre-wrap; word-break: break-word; }
.bubble-avatar { flex-shrink: 0; }
.bubble-avatar-ai { background: var(--ant-color-primary-bg); color: var(--ant-color-primary); }
.bubble-avatar-user { background: var(--ant-color-primary); color: var(--ant-color-text-light-solid); }
.msg-think { margin-bottom: 8px; }
.think-text {
  white-space: pre-wrap; font-size: 13px; color: var(--ant-color-text-secondary);
  max-height: 240px; overflow-y: auto; overscroll-behavior: contain;
  padding-right: 4px; scrollbar-width: thin; scrollbar-color: var(--ant-color-border) transparent;
}
.msg-extra { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; margin-top: 6px; }
.md-body { text-align: left; word-break: break-word; }
.pc-sender { flex-shrink: 0; padding: 4px 10px 12px; }
</style>
