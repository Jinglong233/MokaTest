<template>
  <div class="card adopt-workspace-card">
    <div class="card-header">
      <span class="card-tag">{{ $t('qa.ai.cards.adoptCases') }}</span>
      <span class="card-summary">{{ $t('qa.ai.cards.totalPending', { count: drafts.length }) }}</span>
    </div>

    <!-- 工具条 -->
    <div class="toolbar">
      <Checkbox v-model:checked="selectAll" @change="onToggleAllChange">{{ $t('qa.ai.common.selectAll') }}</Checkbox>
      <Popconfirm :title="$t('qa.ai.cards.batchAdoptConfirm', { count: selectedCount })" @confirm="batchAdopt">
        <Button type="primary" size="small" :loading="batching" :disabled="!selectedCount">{{ $t('qa.ai.cards.batchAdopt', { count: selectedCount }) }}</Button>
      </Popconfirm>
      <Select v-model:value="sortBy" size="small" style="width: 110px" :placeholder="$t('qa.ai.cards.sort')" :options="sortOptions" />
      <Select v-model:value="filter" size="small" style="width: 100px" :placeholder="$t('qa.ai.cards.filter')" :options="filterOptions" />
      <Input v-model:value="searchText" size="small" :placeholder="$t('qa.common.search')" style="width: 120px" allow-clear />
    </div>

    <!-- 用例列表 -->
    <div class="draft-list">
      <div v-for="(d, i) in filteredDrafts" :key="(d.draftId as any) || i" class="draft-row" :class="'row-' + (d._status || 'idle')">
        <!-- 待处理 -->
        <template v-if="(d._status || 'idle') === 'idle'">
          <Checkbox v-model:checked="d._selected" />
          <span class="draft-pri" :class="'pri-' + (d.priority || 'P2').toLowerCase()">{{ d.priority || 'P2' }}</span>
          <span class="draft-name" @click="d._expanded = !d._expanded">{{ d.caseName }}</span>
          <Button size="small" type="text" @click="adoptSingle(d)">{{ $t('qa.ai.cards.adopt') }}</Button>
          <Button size="small" type="text" @click="d._editing = true">{{ $t('qa.ai.common.edit') }}</Button>
          <Button size="small" type="text" danger @click="deleteDraft(d, i)">{{ $t('qa.common.delete') }}</Button>
        </template>

        <!-- 提交中 -->
        <template v-else-if="d._status === 'submitting'">
          <Spin size="small" />
          <span class="draft-name">{{ d.caseName }}</span>
        </template>

        <!-- 已采纳 -->
        <template v-else-if="d._status === 'adopted'">
          <IconCheckCircle class="row-icon-success" />
          <span class="draft-name">{{ d.caseName }}</span>
          <span class="case-code">{{ d._caseCode || '' }}</span>
        </template>

        <!-- 失败 -->
        <template v-else-if="d._status === 'failed'">
          <IconCloseCircle class="row-icon-error" />
          <span class="draft-name">{{ d.caseName }}</span>
          <span class="error-msg">{{ d._error }}</span>
          <Button size="small" type="text" @click="adoptSingle(d)">{{ $t('qa.ai.common.retry') }}</Button>
          <Button size="small" type="text" danger @click="deleteDraft(d, i)">{{ $t('qa.common.delete') }}</Button>
        </template>

        <!-- 编辑模式 -->
        <div v-if="d._editing" class="edit-mode">
          <Input v-model:value="d.caseName" size="small" :placeholder="$t('qa.ai.cards.caseNamePlaceholder')" />
          <div v-for="(s, si) in (d.testSteps || [])" :key="si" class="edit-step">
            <Input v-model:value="s.step" size="small" :placeholder="$t('qa.ai.cards.stepAction')" style="flex: 1" />
            <Input v-model:value="s.expected" size="small" :placeholder="$t('qa.ai.common.expected')" style="flex: 1" />
            <Button size="small" type="text" danger @click="d.testSteps.splice(si, 1)">x</Button>
          </div>
          <Button size="small" @click="d.testSteps = d.testSteps || []; d.testSteps.push({ step: '', expected: '' })">{{ $t('qa.ai.cards.addStep') }}</Button>
          <div class="edit-actions">
            <Button size="small" type="primary" @click="d._editing = false">{{ $t('qa.common.save') }}</Button>
            <Button size="small" @click="d._editing = false">{{ $t('qa.common.cancel') }}</Button>
          </div>
        </div>

        <!-- 展开步骤 -->
        <div v-if="d._expanded && !d._editing && (d._status || 'idle') === 'idle'" class="draft-detail">
          <div v-for="(s, si) in (d.testSteps || [])" :key="si" class="detail-step">
            <span class="step-num">{{ Number(si) + 1 }}</span>
            <span>{{ s.step }}</span>
            <span class="step-expected">{{ $t('qa.ai.cards.expectedWithColon', { text: s.expected }) }}</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 底部操作 -->
    <div class="bottom-bar">
      <span class="selected-count">{{ $t('qa.ai.cards.selectedCount', { count: selectedCount }) }}</span>
      <Button size="small" @click="confirmRegenerate">{{ $t('qa.ai.cards.regenerateAll') }}</Button>
      <Button size="small" @click="showFeedback = !showFeedback">{{ $t('qa.ai.cards.appendFeedback') }}</Button>
    </div>

    <!-- 追加反馈输入 -->
    <div v-if="showFeedback" class="feedback-box">
      <TextArea v-model:value="feedbackText" :placeholder="$t('qa.ai.cards.feedbackPlaceholder')" :auto-size="{ minRows: 2, maxRows: 4 }" />
      <Button type="primary" size="small" @click="submitFeedback" :disabled="!feedbackText.trim()">{{ $t('qa.ai.common.send') }}</Button>
    </div>

    <!-- 批量进度 -->
    <div v-if="batchProgress" class="batch-progress">
      <Progress :percent="batchProgress.percent" :show-info="false" :stroke-width="6" style="width: 120px" />
      <span>{{ $t('qa.ai.cards.batchProgress', { done: batchProgress.done, total: batchProgress.total, failed: batchProgress.failed }) }}</span>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'AdoptWorkspaceCard' };
</script>

<script setup lang="ts">
import { ref, computed, reactive } from 'vue';
import { useI18n } from 'vue-i18n';
import { App, Button, Checkbox, Input, Popconfirm, Progress, Select, Spin, TextArea } from 'antdv-next';
import { IconCheckCircle, IconCloseCircle } from '@/ui/icons';
import { adoptAiCases } from '@/api/MyApi/aiCase';

const { t } = useI18n();
const { message, modal } = App.useApp();

const props = defineProps<{ drafts: any[]; recordNo: string }>();
const emit = defineEmits<{ adopted: [result: any]; regenerate: []; appendGen: [instruction: string] }>();

// 初始化 drafts 状态
// 初始化 drafts 状态
props.drafts.forEach((d: any) => {
  if (!d._status) d._status = 'idle';
  if (d._selected === undefined) d._selected = true;
});

const selectAll = ref(true);
const sortBy = ref('priority');
const filter = ref('all');
const searchText = ref('');
const batching = ref(false);
const batchProgress = ref<{ percent: number; done: number; total: number; failed: number } | null>(null);
const showFeedback = ref(false);
const feedbackText = ref('');
const sortOptions = computed(() => [
  { label: t('qa.ai.cards.sortByPriority'), value: 'priority' },
  { label: t('qa.ai.cards.sortByName'), value: 'name' },
]);
const filterOptions = computed(() => [
  { label: t('qa.common.all'), value: 'all' },
  { label: t('qa.ai.cards.pending'), value: 'idle' },
  { label: t('qa.ai.common.adopted'), value: 'adopted' },
  { label: t('qa.ai.common.failed'), value: 'failed' },
]);

const selectedCount = computed(() => props.drafts.filter((d: any) => d._selected && (d._status || 'idle') === 'idle').length);

const filteredDrafts = computed(() => {
  let list = [...props.drafts];
  // 过滤
  if (filter.value !== 'all') list = list.filter((d: any) => (d._status || 'idle') === filter.value);
  // 搜索
  if (searchText.value.trim()) list = list.filter((d: any) => d.caseName?.includes(searchText.value));
  // 排序
  if (sortBy.value === 'priority') {
    const order: Record<string, number> = { P0: 0, P1: 1, P2: 2 };
    list.sort((a, b) => (order[a.priority || 'P2'] ?? 2) - (order[b.priority || 'P2'] ?? 2));
  } else {
    list.sort((a, b) => (a.caseName || '').localeCompare(b.caseName || ''));
  }
  return list;
});

function onToggleAllChange(e: any) {
  toggleAll(e.target.checked);
}

function toggleAll(val: any) {
  props.drafts.forEach((d: any) => { if ((d._status || 'idle') === 'idle') d._selected = val; });
}

async function adoptSingle(d: any) {
  d._status = 'submitting';
  try {
    const res: any = await adoptAiCases({ recordNo: props.recordNo, items: [{
      draftId: d.draftId, caseName: d.caseName, preCondition: d.preCondition,
      testSteps: d.testSteps, caseType: d.caseType, priority: d.priority, tags: d.tags, expectDuration: d.expectDuration,
    }] as any });
    const savedIds = res.data?.savedIds || [];
    if (savedIds.length > 0) {
      d._status = 'adopted';
      d._caseCode = res.data?.savedCodes?.[0] || '';
    } else {
      d._status = 'failed';
      d._error = t('qa.ai.common.adoptFailed');
    }
  } catch (e: any) {
    d._status = 'failed';
    d._error = e?.message || t('qa.ai.common.networkError');
  }
}

async function batchAdopt() {
  const selected = props.drafts.filter((d: any) => d._selected && (d._status || 'idle') === 'idle');
  if (!selected.length) return;
  batching.value = true;
  batchProgress.value = { percent: 0, done: 0, total: selected.length, failed: 0 };
  let success = 0, failed = 0;
  for (const d of selected) {
    d._status = 'submitting';
    d._selected = false;
    try {
      const res: any = await adoptAiCases({ recordNo: props.recordNo, items: [{
        draftId: d.draftId, caseName: d.caseName, preCondition: d.preCondition,
        testSteps: d.testSteps, caseType: d.caseType, priority: d.priority, tags: d.tags, expectDuration: d.expectDuration,
      }] as any });
      const savedIds = res.data?.savedIds || [];
      if (savedIds.length > 0) {
        d._status = 'adopted';
        d._caseCode = res.data?.savedCodes?.[0] || '';
        success++;
      } else {
        d._status = 'failed';
        d._error = t('qa.ai.cards.skipExists');
        failed++;
      }
    } catch (e: any) {
      d._status = 'failed';
      d._error = e?.message || t('qa.ai.common.networkError');
      failed++;
    }
    batchProgress.value.done++;
    batchProgress.value.failed = failed;
    batchProgress.value.percent = Math.round((batchProgress.value.done / batchProgress.value.total) * 100);
  }
  batching.value = false;
  if (failed === 0) message.success(t('qa.ai.cards.batchAdoptSuccess', { count: success }));
  else message.warning(t('qa.ai.cards.batchAdoptPartial', { success, failed }));
  emit('adopted', { success, failed, skipped: 0, details: [] });
}

function deleteDraft(d: any, i: number) {
  props.drafts.splice(i, 1);
  message.info({ content: t('qa.ai.cards.deletedOne', { count: 1 }), closable: true, duration: 5 });
}

function confirmRegenerate() {
  modal.confirm({ title: t('qa.ai.common.confirm'), content: t('qa.ai.cards.regenerateConfirm'), onOk: () => emit('regenerate') });
}

function submitFeedback() {
  if (!feedbackText.value.trim()) return;
  emit('appendGen', feedbackText.value);
  feedbackText.value = '';
  showFeedback.value = false;
}
</script>

<style scoped>
.adopt-workspace-card {
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  padding: 12px 16px;
  max-width: 100%;
}
.card-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
.card-tag { font-size: 12px; color: var(--ant-color-primary); font-weight: 600; }
.card-summary { font-size: 12px; color: var(--ant-color-text-tertiary); }
.toolbar { display: flex; gap: 8px; align-items: center; padding: 8px 0; border-bottom: 1px solid var(--ant-color-fill-secondary); flex-wrap: wrap; }
.draft-list { max-height: 400px; overflow-y: auto; }
.draft-row { display: flex; align-items: center; gap: 6px; padding: 8px 0; border-bottom: 1px solid var(--ant-color-fill-secondary); font-size: 13px; }
.row-adopted { background: var(--ant-color-success-bg); border-left: 3px solid var(--ant-color-success); padding-left: 8px; }
.row-failed { background: var(--ant-color-error-bg); border-left: 3px solid var(--ant-color-error); padding-left: 8px; }
.row-submitting { opacity: 0.6; }
.draft-pri { font-size: 11px; font-weight: 600; flex-shrink: 0; }
.pri-p0 { color: var(--ant-color-error); }
.pri-p1 { color: var(--ant-color-warning); }
.pri-p2 { color: var(--ant-color-text-tertiary); }
.draft-name { flex: 1; cursor: pointer; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.case-code { font-size: 11px; color: var(--ant-color-primary); }
.error-msg { font-size: 11px; color: var(--ant-color-error); }
.row-icon-success { color: var(--ant-color-success); flex-shrink: 0; }
.row-icon-error { color: var(--ant-color-error); flex-shrink: 0; }
.draft-detail { margin-top: 4px; padding-left: 28px; }
.detail-step { display: flex; gap: 8px; padding: 2px 0; font-size: 12px; }
.step-num { width: 18px; height: 18px; border-radius: 3px; background: var(--ant-color-fill-secondary); font-size: 11px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.step-expected { color: var(--ant-color-text-tertiary); }
.edit-mode { margin-top: 4px; padding: 8px; background: var(--ant-color-fill-tertiary); border-radius: 4px; }
.edit-step { display: flex; gap: 6px; margin-top: 4px; }
.edit-actions { display: flex; gap: 6px; margin-top: 8px; }
.bottom-bar { display: flex; justify-content: space-between; align-items: center; padding: 8px 0; border-top: 1px solid var(--ant-color-fill-secondary); }
.selected-count { font-size: 12px; color: var(--ant-color-text-tertiary); }
.feedback-box { display: flex; gap: 8px; margin-top: 8px; }
.batch-progress { margin-top: 8px; display: flex; align-items: center; gap: 8px; }
</style>
