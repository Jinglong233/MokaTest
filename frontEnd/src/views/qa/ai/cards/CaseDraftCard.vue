<template>
  <div class="cdc" :class="[mode, `p-${(draft.priority || 'P2').toLowerCase()}`, { 'cdc-streaming': mode === 'streaming', 'cdc-dup': draft.dupWithExisting, 'cdc-expanded': expanded }]">
    <!-- 头部 -->
    <div v-if="!editing" class="cdc-header" :class="{ 'cdc-header-clickable': headerClickable }" @click="onHeaderClick">
      <Checkbox v-if="isSelectable && isPending" v-model:checked="draft._selected" :disabled="!!draft.adoptedCaseId" @click.stop />
      <Tag :color="tagColor">{{ draft.priority || 'P2' }}</Tag>
      <Tag v-if="draft.caseType">{{ typeLabel }}</Tag>
      <span class="cdc-name" :title="draft.caseName">{{ draft.caseName }}</span>
      <Tag v-if="draft.dupWithExisting" color="orange">{{ $t('qa.ai.cards.duplicate') }}</Tag>
      <Tag v-if="draft.adoptedCaseId" color="green">{{ $t('qa.ai.caseGen.adoptedCaseTag', { id: draft.adoptedCaseId }) }}</Tag>
      <span v-if="sourceTitle" class="cdc-source" :title="sourceTitle">{{ sourceTitle }}</span>
      <!-- 操作区 -->
      <div v-if="isSelectable && isPending && !draft.adoptedCaseId" class="cdc-ops" @click.stop>
        <Button size="small" type="text" @click="startEdit">{{ $t('qa.ai.common.edit') }}</Button>
        <Button v-if="mode === 'adopt'" size="small" type="primary" @click="$emit('adopt-single', draft)">{{ $t('qa.ai.cards.adopt') }}</Button>
        <Button size="small" type="text" danger @click="$emit('delete', draft)">{{ $t('qa.common.delete') }}</Button>
      </div>
      <template v-else-if="draft._adoptStatus === 'success'">
        <IconCheckCircle class="cdc-icon-ok" />
        <Tag color="green">{{ $t('qa.ai.cards.saved', { code: draft._caseCode }) }}</Tag>
      </template>
      <template v-else-if="draft._adoptStatus === 'failed'">
        <IconCloseCircle class="cdc-icon-err" />
        <span class="cdc-err-msg">{{ draft._error }}</span>
        <Button size="small" type="text" @click.stop="$emit('adopt-single', draft)">{{ $t('qa.ai.common.retry') }}</Button>
      </template>
      <Spin v-else-if="draft._adoptStatus === 'submitting'" size="small" />
      <Button v-if="draft.adoptedCaseId" size="small" type="text" @click.stop="$emit('open-case', draft.adoptedCaseId)">
        {{ $t('qa.ai.caseGen.viewCase') }}
      </Button>
      <span v-if="mode === 'streaming'" class="cdc-live-hint">{{ $t('qa.ai.cards.streaming') }}</span>
      <!-- 折叠条 -->
      <span v-if="draft.testSteps?.length" class="cdc-toggle" @click.stop="expanded = !expanded">
        {{ expanded ? $t('qa.ai.common.collapse') : $t('qa.ai.cards.stepsCount', { count: draft.testSteps.length }) }}
      </span>
    </div>
    <!-- 编辑模式 -->
    <div v-if="editing && isPending" class="cdc-edit" @click.stop>
      <div class="cdc-edit-head">
        <span class="cdc-edit-title">{{ $t('qa.ai.cards.editCaseTitle') }}</span>
        <div class="cdc-edit-actions">
          <Button size="small" @click="editing = false">{{ $t('qa.common.cancel') }}</Button>
          <Button size="small" type="primary" @click="saveEdit">{{ $t('qa.common.save') }}</Button>
        </div>
      </div>
      <div class="cdc-edit-field">
        <span class="cdc-edit-label">{{ $t('qa.testCase.name') }}</span>
        <Input v-model:value="draft.caseName" :placeholder="$t('qa.ai.cards.caseNamePlaceholder')" />
      </div>
      <div class="cdc-edit-field">
        <span class="cdc-edit-label">{{ $t('qa.testCase.preCondition') }}</span>
        <TextArea v-model:value="draft.preCondition" :auto-size="{ minRows: 2, maxRows: 4 }" />
      </div>
      <div class="cdc-edit-field">
        <span class="cdc-edit-label">{{ $t('qa.ai.cards.stepsLabel') }}</span>
        <div class="cdc-edit-steps">
          <div v-for="(s, si) in (draft.testSteps || [])" :key="si" class="cdc-edit-step">
            <span class="cdc-edit-step-no">{{ Number(si) + 1 }}</span>
            <div class="cdc-edit-step-fields">
              <Input v-model:value="s.step" :placeholder="$t('qa.ai.cards.stepActionFull')" />
              <Input v-model:value="s.expected" :placeholder="$t('qa.testCase.expected')" />
            </div>
            <Button size="small" type="text" danger @click="removeStep(Number(si))">{{ $t('qa.common.delete') }}</Button>
          </div>
          <div>
            <Button size="small" @click="addStep">{{ $t('qa.ai.cards.addStep') }}</Button>
          </div>
        </div>
      </div>
      <div class="cdc-edit-meta">
        <div class="cdc-edit-field cdc-edit-field-compact">
          <span class="cdc-edit-label">{{ $t('qa.ai.caseGen.priorityLabel') }}</span>
          <Select v-model:value="draft.priority" style="width: 112px" :options="priorityOptions" />
        </div>
        <div class="cdc-edit-field cdc-edit-field-grow">
          <span class="cdc-edit-label">{{ $t('qa.ai.cards.tags') }}</span>
          <Select
            v-model:value="editTags"
            mode="tags"
            :placeholder="$t('qa.testCase.tagsPlaceholder')"
            allow-clear
            style="width: 100%"
          />
        </div>
      </div>
    </div>
    <!-- 只读内容 -->
    <template v-if="!editing">
      <div v-if="draft.preCondition && expanded" class="cdc-pre">
        <span class="cdc-pre-label">{{ $t('qa.testCase.preCondition') }}</span>{{ draft.preCondition }}
      </div>
      <div v-if="expanded && draft.testSteps?.length" class="cdc-steps">
        <div v-for="(s, si) in draft.testSteps" :key="si" class="cdc-step">
          <span class="cdc-step-num">{{ Number(si) + 1 }}</span>
          <div class="cdc-step-body">
            <div class="cdc-step-act">{{ s.step }}</div>
            <div v-if="s.expected" class="cdc-step-exp">
              <span class="cdc-step-exp-tag">{{ $t('qa.ai.common.expected') }}</span>{{ s.expected }}
            </div>
          </div>
        </div>
      </div>
      <div v-if="expanded && draft.coverPoints?.length" class="cdc-covers">
        <Tag v-for="cp in draft.coverPoints" :key="cp" color="blue">{{ cp }}</Tag>
      </div>
      <div v-if="expanded && expandedTags.length" class="cdc-extra-meta">
        <span class="cdc-extra-tags">
          <span class="cdc-extra-label">{{ $t('qa.ai.cards.tags') }}</span>
          <span class="cdc-tag-list">
            <Tag v-for="tag in expandedTags" :key="tag">{{ tag }}</Tag>
          </span>
        </span>
      </div>
    </template>
  </div>
</template>

<script lang="ts">
export default { name: 'CaseDraftCard', inheritAttrs: false };
</script>

<script setup lang="ts">
import { ref, computed } from 'vue';
import { useI18n } from 'vue-i18n';
import { Button, Checkbox, Input, Select, Spin, Tag, TextArea } from 'antdv-next';
import { IconCheckCircle, IconCloseCircle } from '@/ui/icons';

const { t } = useI18n();

const props = withDefaults(defineProps<{
  draft: any;
  mode: 'streaming' | 'adopt' | 'adopted' | 'failed' | 'review';
  sourceTitle?: string;
}>(), {
  sourceTitle: '',
});
const emit = defineEmits(['adopt-single', 'delete', 'edited', 'open-case']);

const expanded = ref(false);
const editing = ref(false);
const editTags = ref<string[]>([]);
const expandedTags = computed(() => parseTags(props.draft.tags));

function parseTags(value: any): string[] {
  if (Array.isArray(value)) return value.map((tag) => String(tag).trim()).filter(Boolean);
  if (typeof value !== 'string') return [];
  return value.split(/[,，]/).map((tag) => tag.trim()).filter(Boolean);
}

function startEdit() {
  editTags.value = parseTags(props.draft.tags);
  editing.value = true;
}

const isSelectable = computed(() => props.mode === 'adopt' || props.mode === 'review');
const isPending = computed(() => (props.draft._adoptStatus || 'pending') === 'pending');
const tagColor = computed(() => {
  const p = (props.draft.priority || 'P2').toUpperCase();
  if (p === 'P0') return 'red';
  if (p === 'P1') return 'orange';
  return 'blue';
});
const priorityOptions = ['P0', 'P1', 'P2'].map((value) => ({ value, label: value }));

const TYPE_KEY_MAP: Record<string, string> = { FUNCTION: 'qa.ai.caseType.FUNCTION', API: 'qa.ai.caseType.API', PERFORMANCE: 'qa.ai.caseType.PERFORMANCE', COMPATIBILITY: 'qa.ai.caseType.COMPATIBILITY', SMOKE: 'qa.ai.caseType.SMOKE' };
const typeLabel = computed(() => (TYPE_KEY_MAP[props.draft.caseType] ? t(TYPE_KEY_MAP[props.draft.caseType]) : props.draft.caseType || ''));

const headerClickable = computed(() => {
  if (editing.value) return false;
  if (props.mode === 'streaming') return true;
  return isPending.value;
});

function onHeaderClick() {
  if (!editing.value && isPending.value && props.mode !== 'streaming') {
    expanded.value = !expanded.value;
  } else if (props.mode === 'streaming') {
    expanded.value = !expanded.value;
  }
}

function saveEdit() {
  props.draft.tags = Array.from(new Set(editTags.value.map((tag) => tag.trim()).filter(Boolean))).join(',');
  editing.value = false;
  emit('edited', props.draft);
}

function addStep() {
  if (!props.draft.testSteps) props.draft.testSteps = [];
  props.draft.testSteps.push({ step: '', expected: '' });
}

function removeStep(index: number) {
  props.draft.testSteps.splice(index, 1);
}
</script>

<style scoped>
.cdc { position: relative; padding: 14px 16px; background: var(--ant-color-bg-container); border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; box-shadow: var(--ant-box-shadow-tertiary); transition: border-color 0.15s ease, box-shadow 0.15s ease, background 0.15s ease; }
.cdc:hover { border-color: var(--ant-color-primary-border); box-shadow: var(--ant-box-shadow-secondary, var(--ant-box-shadow-tertiary)); }
.cdc-streaming { background: var(--ant-color-primary-bg); border-color: var(--ant-color-primary-border); }
.cdc-streaming:hover { background: var(--ant-color-primary-bg); border-color: var(--ant-color-primary-border); }
.cdc-dup { background: var(--ant-color-warning-bg); border-color: var(--ant-color-warning-border); }
.cdc-dup:hover { background: var(--ant-color-warning-bg); border-color: var(--ant-color-warning-border); }
.cdc-expanded { border-color: var(--ant-color-primary-border); box-shadow: 0 0 0 2px var(--ant-color-primary-bg), var(--ant-box-shadow-secondary, var(--ant-box-shadow-tertiary)); }
.cdc-expanded:hover { border-color: var(--ant-color-primary-border); }
.cdc-expanded::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 3px; border-radius: 8px 0 0 8px; background: var(--ant-color-primary); }
.cdc-expanded .cdc-toggle { color: var(--ant-color-primary); background: var(--ant-color-primary-bg); }
.cdc-header { display: flex; align-items: center; gap: 10px; min-height: 28px; }
.cdc-header-clickable { cursor: pointer; }
.cdc-header :deep(.ant-tag) { margin-inline-end: 0; }
.cdc-name { font-size: 14px; line-height: 22px; font-weight: 500; color: var(--ant-color-text); flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cdc-source { flex-shrink: 0; max-width: 160px; font-size: 11px; line-height: 18px; padding: 0 6px; border-radius: 4px; background: var(--ant-color-fill-secondary); color: var(--ant-color-text-tertiary); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cdc-ops { display: flex; align-items: center; gap: 2px; flex-shrink: 0; }
.cdc-icon-ok { color: var(--ant-color-success); flex-shrink: 0; } .cdc-icon-err { color: var(--ant-color-error); flex-shrink: 0; }
.cdc-err-msg { font-size: 12px; color: var(--ant-color-error); }
.cdc-live-hint { font-size: 12px; color: var(--ant-color-primary); flex-shrink: 0; }
.cdc-toggle { font-size: 12px; color: var(--ant-color-text-secondary); cursor: pointer; flex-shrink: 0; white-space: nowrap; padding: 2px 8px; border-radius: 10px; background: var(--ant-color-fill-secondary); }
.cdc-toggle:hover { color: var(--ant-color-primary); background: var(--ant-color-primary-bg); }

.cdc-pre { font-size: 13px; line-height: 1.6; color: var(--ant-color-text-secondary); margin-top: 10px; padding-top: 10px; border-top: 1px dashed var(--ant-color-border-secondary); display: flex; gap: 8px; }
.cdc-pre-label { color: var(--ant-color-text-tertiary); flex-shrink: 0; font-weight: 500; }

.cdc-steps { display: flex; flex-direction: column; gap: 12px; margin-top: 10px; padding-top: 10px; border-top: 1px dashed var(--ant-color-border-secondary); }
.cdc-step { display: flex; gap: 10px; }
.cdc-step-num { flex-shrink: 0; width: 24px; height: 24px; border-radius: 50%; background: var(--ant-color-primary-bg); font-size: 12px; display: flex; align-items: center; justify-content: center; font-weight: 600; color: var(--ant-color-primary); }
.cdc-step-body { flex: 1; min-width: 0; }
.cdc-step-act { font-size: 13px; line-height: 1.6; color: var(--ant-color-text); }
.cdc-step-exp { font-size: 13px; line-height: 1.6; color: var(--ant-color-text-secondary); border-left: 3px solid var(--ant-color-success-border); padding-left: 8px; margin-top: 6px; display: flex; gap: 4px; }
.cdc-step-exp-tag { font-size: 11px; padding: 1px 6px; border-radius: 3px; background: var(--ant-color-success-bg); color: var(--ant-color-success); flex-shrink: 0; font-weight: 500; }

.cdc-covers { display: flex; gap: 4px; flex-wrap: wrap; margin-top: 10px; }
.cdc-extra-meta { display: flex; gap: 14px; flex-wrap: wrap; margin-top: 8px; font-size: 12px; color: var(--ant-color-text-secondary); }
.cdc-extra-label { color: var(--ant-color-text-tertiary); margin-right: 6px; }
.cdc-extra-tags { display: inline-flex; align-items: center; flex-wrap: wrap; gap: 4px; }
.cdc-tag-list { display: inline-flex; flex-wrap: wrap; gap: 4px; }
.cdc-tag-list :deep(.ant-tag) { margin-inline-end: 0; }

.cdc-edit { display: flex; flex-direction: column; gap: 14px; }
.cdc-edit-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding-bottom: 10px; border-bottom: 1px solid var(--ant-color-border-secondary); }
.cdc-edit-title { font-size: 14px; font-weight: 600; color: var(--ant-color-text); }
.cdc-edit-actions { display: flex; align-items: center; gap: 8px; flex-shrink: 0; }
.cdc-edit-field { display: flex; flex-direction: column; gap: 6px; min-width: 0; }
.cdc-edit-label { font-size: 12px; font-weight: 500; color: var(--ant-color-text-secondary); }
.cdc-edit-steps { display: flex; flex-direction: column; gap: 8px; }
.cdc-edit-step { display: flex; align-items: flex-start; gap: 8px; }
.cdc-edit-step-no { flex-shrink: 0; width: 24px; height: 24px; margin-top: 2px; border-radius: 50%; background: var(--ant-color-primary-bg); color: var(--ant-color-primary); font-size: 12px; font-weight: 600; display: inline-flex; align-items: center; justify-content: center; }
.cdc-edit-step-fields { flex: 1; min-width: 0; display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 8px; }
.cdc-edit-step-fields :deep(.ant-input), .cdc-edit-step-fields :deep(.ant-input-affix-wrapper) { width: 100%; }
.cdc-edit-field :deep(.ant-input), .cdc-edit-field :deep(.ant-input-affix-wrapper) { width: 100%; }
.cdc-edit-meta { display: flex; align-items: flex-end; gap: 12px; flex-wrap: wrap; }
.cdc-edit-field-compact { flex: 0 0 auto; }
.cdc-edit-field-grow { flex: 1 1 200px; min-width: 180px; }
@media (max-width: 900px) {
  .cdc-edit-step-fields { grid-template-columns: minmax(0, 1fr); }
}
</style>
