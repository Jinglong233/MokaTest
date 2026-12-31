<template>
  <Card size="small" :class="['be-card', { 'be-card-active': editing }]" title="AI 浏览器探索草稿">
    <template #extra>
      <Space :size="4" class="be-extra">
        <Button type="link" size="small" title="复制步骤 JSON" @click="copySteps">{{ copied ? '已复制' : '复制' }}</Button>
        <Button size="small" type="primary" :disabled="!steps.length" @click="emit('preview', props.data)">
          {{ editing ? '回到编辑区' : (savedSceneId ? '查看 / 编辑' : '编辑草稿') }}
        </Button>
      </Space>
    </template>

    <Space direction="vertical" :size="8" class="be-body">
      <div class="be-status-row">
        <Tag :color="savedSceneId ? 'green' : statusTag.tagColor" style="margin-inline-end: 0">
          {{ savedSceneId ? '已入库' : statusTag.label }}
        </Tag>
        <Tag v-if="editing" color="processing" style="margin-inline-end: 0">正在右侧编辑</Tag>
        <TypographyText type="secondary" class="be-meta">
          {{ steps.length }} 步 · {{ data?.verifiedAssertions ?? 0 }} 断言 · {{ ((data?.durationMs || 0) / 1000).toFixed(1) }}s
        </TypographyText>
        <Button v-if="savedSceneId" type="link" size="small" class="be-scene-link" @click="goToScene">
          在 UI 场景查看
        </Button>
      </div>

      <TypographyText type="secondary" class="be-url" :title="data?.startUrl">起始页：{{ data?.startUrl || '-' }}</TypographyText>

      <div v-if="failureSummary" class="be-fail-box" :title="failureSummary">
        {{ failureSummary }}
      </div>

      <Space direction="vertical" :size="4" class="be-preview-list">
        <div v-for="(s, idx) in visibleSteps" :key="s.id ?? idx" class="be-preview-line">
          <TypographyText type="secondary" class="be-idx">{{ idx + 1 }}.</TypographyText>
          <Tag :color="isAssertStep(s) ? 'green' : 'blue'" class="be-type-tag" style="margin-inline-end: 0">{{ typeLabel(s.stepType) }}</Tag>
          <TypographyText class="be-line-name" :title="lineTooltip(s)">{{ lineText(s) }}</TypographyText>
        </div>
      </Space>

      <Button
        v-if="steps.length > COLLAPSED_COUNT"
        type="link"
        size="small"
        class="be-toggle-btn"
        @click="expanded = !expanded"
      >
        {{ expanded ? '收起步骤' : `展开全部 ${steps.length} 步（已隐藏 ${steps.length - COLLAPSED_COUNT} 步）` }}
      </Button>
      <TypographyText v-else-if="!steps.length" type="secondary" class="be-empty-hint">暂无步骤数据</TypographyText>
    </Space>
  </Card>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import { Button, Card, Space, Tag, TypographyText } from 'antdv-next';
import { getStepTypeChinese, StepType } from '@/types/enum/StepType';

defineOptions({ name: 'BrowserExploreCard' });

const props = withDefaults(defineProps<{
  data?: Record<string, any>;
  disabled?: boolean;
  editing?: boolean;
}>(), {
  data: () => ({}),
  disabled: false,
  editing: false,
});

const emit = defineEmits<{
  (e: 'preview', data: Record<string, any>): void;
}>();

const COLLAPSED_COUNT = 5;

const router = useRouter();
const copied = ref(false);
const expanded = ref(false);

const steps = computed(() => (Array.isArray(props.data?.steps) ? props.data.steps : []));
const visibleSteps = computed(() => expanded.value ? steps.value : steps.value.slice(0, COLLAPSED_COUNT));
const savedSceneId = computed(() => props.data?.savedSceneId ? Number(props.data.savedSceneId) : null);

const statusTag = computed(() => {
  switch (props.data?.status) {
    case 'VERIFIED': return { label: '平台引擎回放通过', tagColor: 'green' };
    case 'REPLAY_FAILED': return { label: '平台引擎回放未通过', tagColor: 'orange' };
    case 'CANCELLED': return { label: '已取消', tagColor: 'default' };
    case 'EXPLORATION_INCOMPLETE': return { label: '探索未完成', tagColor: 'orange' };
    default: return { label: '探索草稿', tagColor: 'blue' };
  }
});

const failureSummary = computed(() => {
  const status = String(props.data?.status || '');
  const jr: any = props.data?.javaReplayReport || props.data?.replayReport;
  const hasFailedRound = jr && jr.passed === false;
  if (status !== 'REPLAY_FAILED' && !hasFailedRound) return '';
  const rounds: any[] = Array.isArray(jr?.rounds) ? jr.rounds : [];
  const last = rounds.length ? rounds[rounds.length - 1] : null;
  const stepName = last?.failedStepName ? String(last.failedStepName) : '';
  const rawErr = last?.errorMessage ? String(last.errorMessage) : String(props.data?.message || '');
  const cleanErr = rawErr.split('\n')
    .map(l => l.trim())
    .filter(l => l && !l.startsWith('at '))
    .slice(0, 2)
    .join(' ');
  const text = `${stepName ? `失败步骤：${stepName} — ` : ''}${cleanErr}`;
  return text.length > 240 ? text.slice(0, 240) + '…' : text;
});

const typeLabel = (t: string) => getStepTypeChinese(t as StepType);

const isAssertStep = (s: any) => String(s?.stepType || '').toUpperCase() === 'ASSERT';

function parseDetail(s: any): Record<string, any> {
  const raw = s?.stepDetail;
  if (raw && typeof raw === 'object') return raw;
  if (typeof raw === 'string') {
    try {
      const parsed = JSON.parse(raw);
      return parsed && typeof parsed === 'object' ? parsed : {};
    } catch { return {}; }
  }
  return {};
}

function elementDesc(el: any): string {
  if (!el || typeof el !== 'object') return '';
  const lib = el.locator;
  const custom = el.customLocator;
  const loc = el.locatorSource === 'CUSTOM'
    ? (custom?.locatorValue ? custom : lib)
    : (lib?.locatorValue ? lib : custom);
  if (loc?.elementName) return String(loc.elementName);
  if (loc?.locatorValue) return `${loc.locatorType || ''}=${loc.locatorValue}`;
  if (el.elementName) return String(el.elementName);
  return '';
}

function stepExtra(s: any): string {
  const d = parseDetail(s);
  const type = String(s?.stepType || d.stepType || '').toUpperCase();
  switch (type) {
    case 'OPEN_PAGE':
      return d.url ? `地址：${d.url}` : '';
    case 'KEYBOARD': {
      if (d.inputType === 'KEYBOARD') return d.keyboardKey ? `按键：${d.keyboardKey}` : '';
      return d.inputValue != null && String(d.inputValue) !== '' ? `输入值：「${d.inputValue}」` : '';
    }
    case 'ASSERT': {
      if (d.assertText) return `预期文本：「${d.assertText}」`;
      if (d.exceptValue != null && String(d.exceptValue) !== '') return `预期值：「${d.exceptValue}」`;
      const asserts = Array.isArray(d.assertList) && d.assertList.length ? d.assertList : (s.assertList || []);
      return Array.isArray(asserts) && asserts.length ? `断言数：${asserts.length}` : '';
    }
    case 'WAIT':
      return d.waitTime != null ? `等待 ${d.waitTime}s` : '';
    default: {
      const elName = elementDesc(d.element);
      const title = String(s?.stepName || '');
      return elName && !title.includes(elName) ? `目标：${elName}` : '';
    }
  }
}

function lineText(s: any): string {
  const name = s?.stepName || typeLabel(s?.stepType);
  const extra = stepExtra(s);
  return extra ? `${name} · ${extra}` : name;
}

function lineTooltip(s: any): string {
  return lineText(s);
}

function goToScene() {
  if (!savedSceneId.value) return;
  router.push({ name: 'UiSceneList', query: { selectSceneId: String(savedSceneId.value) } });
}

async function copySteps() {
  try {
    await navigator.clipboard.writeText(JSON.stringify(steps.value, null, 2));
    copied.value = true;
    setTimeout(() => { copied.value = false; }, 1800);
  } catch { /* ignore clipboard error */ }
}
</script>

<style scoped>
.be-card {
  max-width: 640px;
  width: 100%;
  font-size: 13px;
  cursor: default;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.be-card-active {
  border-color: var(--ant-color-primary);
  box-shadow: 0 0 0 2px var(--ant-color-primary-bg);
}
.be-extra {
  flex-shrink: 0;
}
.be-body {
  width: 100%;
}
.be-status-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  min-width: 0;
}
.be-meta {
  font-size: 12px;
  flex-shrink: 0;
}
.be-scene-link {
  padding: 0;
  height: auto;
}
.be-url {
  display: block;
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.be-fail-box {
  padding: 6px 8px;
  border-radius: 4px;
  background: rgba(255, 77, 79, 0.06);
  border: 1px solid rgba(255, 77, 79, 0.25);
  color: #cf1322;
  font-size: 12px;
  line-height: 1.5;
  word-break: break-word;
}
.be-preview-list {
  width: 100%;
}
.be-preview-line {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.be-idx {
  width: 20px;
  flex-shrink: 0;
  font-size: 12px;
}
.be-type-tag {
  flex-shrink: 0;
}
.be-line-name {
  flex: 1;
  min-width: 0;
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.be-toggle-btn {
  align-self: flex-start;
  padding: 0;
  height: auto;
  font-size: 12px;
}
.be-empty-hint {
  font-size: 12px;
}
</style>
