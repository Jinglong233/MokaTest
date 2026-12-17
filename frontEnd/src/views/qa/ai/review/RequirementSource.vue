<template>
  <Card size="small" variant="borderless" class="rv-card source-card">
    <template #title>{{ $t('qa.ai.review.source.title') }}</template>
    <template #extra>
      <Space :size="4">
        <Button
          v-if="!editing"
          size="small"
          type="text"
          @click="enterEdit"
        >
          {{ $t('qa.ai.common.edit') }}
        </Button>
        <template v-else>
          <Button size="small" type="primary" :loading="saving" @click="onSave">{{ $t('qa.common.save') }}</Button>
          <Button size="small" @click="cancelEdit">{{ $t('qa.common.cancel') }}</Button>
        </template>
      </Space>
    </template>
    <div class="source-hint">
      {{ editing ? $t('qa.ai.review.source.hintEditing') : $t('qa.ai.review.source.hint') }}
    </div>
    <!-- RichEditor：只读预览 / 编辑双态，与需求池同一组件保证渲染一致 -->
    <div ref="wrapRef" class="source-wrap">
      <template v-if="editing">
        <div class="source-field-label">{{ $t('qa.ai.review.source.titleLabel') }}</div>
        <Input
          v-model:value="titleDraft"
          :placeholder="$t('qa.ai.review.source.titlePlaceholder')"
        />
      </template>
      <template v-else>
        <div class="source-field-label">{{ $t('qa.ai.review.source.titleLabel') }}</div>
        <div class="source-title-preview">{{ title || $t('qa.ai.review.source.empty') }}</div>
      </template>
      <div class="source-field-label source-desc-label">{{ $t('qa.ai.review.source.descriptionLabel') }}</div>
      <RichEditor
        v-model="editHtml"
        :readonly="!editing"
        :auto-height="true"
        :placeholder="$t('qa.ai.review.source.empty')"
      />
    </div>
  </Card>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { App, Button, Card, Input, Space } from 'antdv-next';
import RichEditor from '@/components/rich-editor/index.vue';

const { t } = useI18n();
const { message } = App.useApp();

const props = defineProps<{
  title?: string;
  html?: string;
  /** 保存中（父组件控制） */
  saving?: boolean;
}>();

const emit = defineEmits<{
  save: [payload: { title: string; description: string }];
}>();

const wrapRef = ref<HTMLElement>();
const editing = ref(false);
const titleDraft = ref(props.title || '');
const editHtml = ref(props.html || '');

watch(() => props.html, (v) => {
  if (!editing.value) editHtml.value = v || '';
});

watch(() => props.title, (v) => {
  if (!editing.value) titleDraft.value = v || '';
});

function enterEdit() {
  titleDraft.value = props.title || '';
  editHtml.value = props.html || '';
  editing.value = true;
}

function cancelEdit() {
  editing.value = false;
  titleDraft.value = props.title || '';
  editHtml.value = props.html || '';
}

function onSave() {
  const title = String(titleDraft.value || '').trim();
  if (!title) {
    message.warning(t('qa.ai.review.source.titleRequired'));
    return;
  }
  emit('save', { title, description: editHtml.value });
}

/** 保存成功后由父组件调用，退出编辑态 */
function exitEdit() {
  editing.value = false;
}

/** 将改写建议替换到编辑态对应字段的原引用片段，由父组件在采纳时调用 */
function fillRewrite(field: string | undefined, text: string, quote?: string) {
  if (!editing.value) {
    titleDraft.value = props.title || '';
    editHtml.value = props.html || '';
    editing.value = true;
  }
  if (field === 'title') {
    const next = replaceTextQuote(titleDraft.value, quote || '', text);
    if (next == null) {
      message.warning(t('qa.ai.review.source.rewriteTargetNotFound'));
      return false;
    }
    titleDraft.value = next;
    return true;
  }
  const next = replaceHtmlQuote(editHtml.value, quote || '', text);
  if (next == null) {
    message.warning(t('qa.ai.review.source.rewriteTargetNotFound'));
    return false;
  }
  editHtml.value = next;
  return true;
}

/** 规范化（去所有空白，与后端 quote 校验的 normalize 对齐） */
function normalize(s: string) {
  return s.replace(/\s+/g, '');
}

/** 清除上一次高亮 */
function clearMarks() {
  const root = wrapRef.value;
  if (!root) return;
  root.querySelectorAll('mark.quote-hit').forEach((mark) => {
    const parent = mark.parentNode;
    if (!parent) return;
    while (mark.firstChild) parent.insertBefore(mark.firstChild, mark);
    parent.removeChild(mark);
    parent.normalize();
  });
}

interface TextNodeInfo { node: Text; start: number; end: number }

function findNormalizedRange(rawText: string, quote: string): { start: number; end: number } | null {
  const normToRaw: number[] = [];
  let normText = '';
  for (let i = 0; i < rawText.length; i++) {
    if (!/\s/.test(rawText[i])) {
      normToRaw.push(i);
      normText += rawText[i];
    }
  }
  const nq = normalize(quote);
  if (!nq) return null;
  const hit = normText.indexOf(nq);
  if (hit < 0) return null;
  return { start: normToRaw[hit], end: normToRaw[hit + nq.length - 1] + 1 };
}

function replaceTextQuote(rawText: string, quote: string, replacement: string): string | null {
  const range = findNormalizedRange(rawText, quote);
  if (!range) return null;
  return rawText.slice(0, range.start) + replacement + rawText.slice(range.end);
}

function replaceHtmlQuote(html: string, quote: string, replacement: string): string | null {
  const tpl = document.createElement('template');
  tpl.innerHTML = html || '';
  const walker = document.createTreeWalker(tpl.content, NodeFilter.SHOW_TEXT);
  const nodes: TextNodeInfo[] = [];
  let rawText = '';
  let n = walker.nextNode();
  while (n) {
    const text = n.textContent || '';
    nodes.push({ node: n as Text, start: rawText.length, end: rawText.length + text.length });
    rawText += text;
    n = walker.nextNode();
  }
  const range = findNormalizedRange(rawText, quote);
  if (!range) return null;
  let inserted = false;
  for (const info of nodes) {
    const s = Math.max(range.start, info.start);
    const e = Math.min(range.end, info.end);
    if (s >= e) continue;
    const node = info.node;
    const localStart = s - info.start;
    const localEnd = e - info.start;
    const value = node.textContent || '';
    if (!inserted) {
      node.textContent = value.slice(0, localStart) + replacement + value.slice(localEnd);
      inserted = true;
    } else {
      node.textContent = value.slice(0, localStart) + value.slice(localEnd);
    }
  }
  return tpl.innerHTML;
}

/**
 * quote 定位：TreeWalker 遍历文本节点 → 规范化文本匹配 → 偏移映射回 DOM → mark 高亮
 * 编辑态下不可用（避免污染编辑器文档模型）
 */
function locateQuote(quote: string) {
  if (editing.value) {
    message.info(t('qa.ai.review.source.locateEditing'));
    return;
  }
  const root = wrapRef.value;
  if (!root || !quote) {
    message.warning(t('qa.ai.review.source.quoteNotFound'));
    return;
  }
  clearMarks();

  const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT);
  const nodes: TextNodeInfo[] = [];
  let rawText = '';
  let n = walker.nextNode();
  while (n) {
    const text = n.textContent || '';
    nodes.push({ node: n as Text, start: rawText.length, end: rawText.length + text.length });
    rawText += text;
    n = walker.nextNode();
  }

  const range = findNormalizedRange(rawText, quote);
  if (!range) {
    message.warning(t('qa.ai.review.source.quoteNotPrecise'));
    return;
  }
  const rawStart = range.start;
  const rawEnd = range.end;

  let firstMark: HTMLElement | null = null;
  for (const info of nodes) {
    const s = Math.max(rawStart, info.start);
    const e = Math.min(rawEnd, info.end);
    if (s >= e) continue;
    const textNode = info.node;
    const mark = document.createElement('mark');
    mark.className = 'quote-hit';
    const mid = textNode.splitText(s - info.start);
    mid.splitText(e - s);
    mark.appendChild(mid.cloneNode(true));
    textNode.parentNode?.replaceChild(mark, mid);
    if (!firstMark) firstMark = mark;
  }

  if (firstMark) {
    firstMark.scrollIntoView({ behavior: 'smooth', block: 'center' });
    setTimeout(() => clearMarks(), 3000);
  }
}

defineExpose({ locateQuote, enterEdit, exitEdit, fillRewrite });
</script>

<style scoped>
.source-card { height: 100%; overflow-y: auto; }
.source-hint { font-size: 11px; color: var(--ant-color-text-tertiary); margin-bottom: 8px; }
.source-wrap { font-size: 13px; }
.source-field-label { font-size: 12px; color: var(--ant-color-text-tertiary); margin-bottom: 4px; }
.source-desc-label { margin-top: 12px; }
.source-title-preview { font-size: 14px; font-weight: 600; color: var(--ant-color-text); margin-bottom: 4px; word-break: break-word; }
.source-wrap :deep(mark.quote-hit) {
  background: rgb(var(--gold-2));
  padding: 1px 2px;
  border-radius: 2px;
  transition: background 0.5s;
}
</style>
