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
      <Bubble.List
        v-if="bubbleItems.length"
        ref="bubbleListRef"
        class="pc-bubbles"
        :items="bubbleItems"
        :auto-scroll="true"
      >
        <template #content="{ item }">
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
                paragraph-tag="div"
                :streaming="{ hasNextChunk: !msgOf(item)._done, enableAnimation: true }"
              />
            </div>
            <div v-if="msgOf(item)._done && msgOf(item).content" class="msg-extra">
              <Actions :items="actionItems(msgOf(item))" />
            </div>
          </template>
        </template>
      </Bubble.List>
    </div>
    <div v-if="suggestions.length && !generating" class="pc-suggestions">
      <button
        v-for="s in suggestions"
        :key="s"
        type="button"
        class="pc-suggestion"
        @click="onSuggestion(s)"
      >
        {{ s }}
      </button>
    </div>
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
import { ref, computed, h, nextTick } from 'vue';
import { Actions, Bubble, Sender, Think } from 'ant-design-x-vue';
import { XMarkdown } from '@ant-design-x-vue/x-markdown';
import '@ant-design-x-vue/x-markdown/themes/light.css';
import '@ant-design-x-vue/x-markdown/themes/dark.css';
import { IconLoading, IconRobot } from '@/ui/icons';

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
      list.push({ ...base, role: 'user', placement: 'end', class: 'msg-user' });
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
  if (props.generating && !hasActiveAiMsg.value) {
    list.push({ key: 'thinking', role: 'assistant', variant: 'borderless', class: 'msg-ai', loading: true });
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

function onSuggestion(text: string) {
  if (props.generating) return;
  emit('send', text);
}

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
.pc-body :deep(.ant-bubble-list) { flex: 1; min-height: 0; height: 100%; display: flex; flex-direction: column; }
.pc-body :deep(.ant-bubble-list-scroll-box) { flex: 1; min-height: 0; height: 100%; padding: 12px 14px; box-sizing: border-box; }
.pc-body :deep(.ant-bubble-list-scroll-content) { width: 100%; }
.pc-suggestions { display: flex; flex-wrap: wrap; gap: 6px; padding: 0 12px 8px; flex-shrink: 0; }
.pc-suggestion { border: 1px solid var(--ant-color-border-secondary); background: var(--ant-color-fill-secondary); color: var(--ant-color-text-secondary); border-radius: 12px; padding: 2px 10px; font-size: 13px; line-height: 22px; cursor: pointer; transition: all 0.15s ease; }
.pc-suggestion:hover { border-color: var(--ant-color-primary-border); color: var(--ant-color-primary); background: var(--ant-color-primary-bg); }
.pc-bubbles :deep(.msg-user .ant-bubble-content) { background: var(--ant-color-primary); color: var(--ant-color-text-light-solid); }
.user-text { white-space: pre-wrap; word-break: break-word; }
.msg-think { margin-bottom: 8px; }
.think-text {
  white-space: pre-wrap; font-size: 13px; color: var(--ant-color-text-secondary);
  max-height: 240px; overflow-y: auto; overscroll-behavior: contain;
  padding-right: 4px; scrollbar-width: thin; scrollbar-color: var(--ant-color-border) transparent;
}
.msg-extra { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; margin-top: 6px; }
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
.pc-sender { flex-shrink: 0; padding: 4px 10px 12px; }
</style>
