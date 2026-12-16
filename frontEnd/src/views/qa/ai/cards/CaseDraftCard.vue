<template>
  <div class="cdc" :class="[mode, `p-${(draft.priority || 'P2').toLowerCase()}`, { 'cdc-streaming': mode === 'streaming', 'cdc-dup': draft.dupWithExisting }]">
    <!-- 头部 -->
    <div class="cdc-header" @click="onHeaderClick">
      <Checkbox v-if="mode === 'adopt' && isPending" v-model:checked="draft._selected" @click.stop />
      <Tag :color="tagColor">{{ draft.priority || 'P2' }}</Tag>
      <Tag v-if="draft.caseType">{{ typeLabel }}</Tag>
      <span class="cdc-name">{{ draft.caseName }}</span>
      <Tag v-if="draft.dupWithExisting" color="orange">{{ $t('qa.ai.cards.duplicate') }}</Tag>
      <!-- 操作区 -->
      <div v-if="mode === 'adopt' && isPending && !editing" class="cdc-ops" @click.stop>
        <Button size="small" @click="editing = true">{{ $t('qa.ai.common.edit') }}</Button>
        <Button size="small" type="primary" @click="$emit('adopt-single', draft)">{{ $t('qa.ai.cards.adopt') }}</Button>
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
      <span v-if="mode === 'streaming'" class="cdc-live-hint">{{ $t('qa.ai.cards.streaming') }}</span>
      <!-- 折叠条 -->
      <span v-if="draft.testSteps?.length && !editing" class="cdc-toggle" @click.stop="expanded = !expanded">
        {{ expanded ? $t('qa.ai.common.collapse') : $t('qa.ai.cards.stepsCount', { count: draft.testSteps.length }) }}
      </span>
    </div>
    <!-- 编辑模式 -->
    <div v-if="editing && isPending" class="cdc-edit" @click.stop>
      <Input v-model:value="draft.caseName" size="small" :placeholder="$t('qa.testCase.name')" />
      <div class="cdc-edit-row"><span class="cdc-edit-label">{{ $t('qa.testCase.preCondition') }}</span>
        <TextArea v-model:value="draft.preCondition" :auto-size="{ minRows: 1, maxRows: 3 }" size="small" /></div>
      <div v-for="(s, si) in (draft.testSteps || [])" :key="si" class="cdc-edit-step">
        <Input v-model:value="s.step" size="small" :placeholder="$t('qa.ai.cards.stepActionFull')" style="flex:1" />
        <Input v-model:value="s.expected" size="small" :placeholder="$t('qa.testCase.expected')" style="flex:1" />
        <Button size="small" type="text" danger @click="draft.testSteps.splice(si, 1)">{{ $t('qa.common.delete') }}</Button>
      </div>
      <Button size="small" @click="draft.testSteps = draft.testSteps || []; draft.testSteps.push({ step: '', expected: '' })">{{ $t('qa.ai.cards.addStep') }}</Button>
      <div class="cdc-edit-row"><span class="cdc-edit-label">{{ $t('qa.ai.cards.tags') }}</span>
        <Input v-model:value="draft.tags" size="small" style="max-width: 300px" /></div>
      <div class="cdc-edit-actions">
        <Button size="small" type="primary" @click="saveEdit">{{ $t('qa.common.save') }}</Button>
        <Button size="small" @click="editing = false">{{ $t('qa.common.cancel') }}</Button>
      </div>
    </div>
    <!-- 只读内容 -->
    <template v-if="!editing">
      <div v-if="draft.preCondition && expanded" class="cdc-pre">
        <span class="cdc-pre-label">{{ $t('qa.testCase.preCondition') }}</span>{{ draft.preCondition }}
      </div>
      <div v-if="expanded && draft.testSteps?.length" class="cdc-steps">
        <div v-for="(s, si) in draft.testSteps" :key="si" class="cdc-step">
          <span class="cdc-step-num">{{ si + 1 }}</span>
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
    </template>
  </div>
</template>

<script lang="ts">
export default { name: 'CaseDraftCard', inheritAttrs: false };
</script>

<script setup lang="ts">
import { ref, computed } from 'vue';
import { useI18n } from 'vue-i18n';
import { Button, Checkbox, Input, Spin, Tag, TextArea } from 'antdv-next';
import { IconCheckCircle, IconCloseCircle } from '@/ui/icons';

const { t } = useI18n();

const props = defineProps<{
  draft: any;
  mode: 'streaming' | 'adopt' | 'adopted' | 'failed';
}>();
const emit = defineEmits(['adopt-single', 'delete', 'edited']);

const expanded = ref(false);
const editing = ref(false);

const isPending = computed(() => (props.draft._adoptStatus || 'pending') === 'pending');
const tagColor = computed(() => {
  const p = (props.draft.priority || 'P2').toUpperCase();
  if (p === 'P0') return 'red';
  if (p === 'P1') return 'orange';
  return 'blue';
});

const TYPE_KEY_MAP: Record<string, string> = { FUNCTION: 'qa.ai.caseType.FUNCTION', API: 'qa.ai.caseType.API', PERFORMANCE: 'qa.ai.caseType.PERFORMANCE', COMPATIBILITY: 'qa.ai.caseType.COMPATIBILITY', SMOKE: 'qa.ai.caseType.SMOKE' };
const typeLabel = computed(() => (TYPE_KEY_MAP[props.draft.caseType] ? t(TYPE_KEY_MAP[props.draft.caseType]) : props.draft.caseType || ''));

function onHeaderClick() {
  if (!editing.value && isPending.value && props.mode !== 'streaming') {
    expanded.value = !expanded.value;
  } else if (props.mode === 'streaming') {
    expanded.value = !expanded.value;
  }
}

function saveEdit() {
  editing.value = false;
  emit('edited', props.draft);
}
</script>

<style scoped>
.cdc { position: relative; border: 1px solid var(--ant-color-border-secondary); border-radius: 10px; padding: 14px 16px; margin-bottom: 8px; background: var(--ant-color-bg-container); box-shadow: var(--ant-box-shadow-tertiary); transition: border-color 0.15s ease, box-shadow 0.15s ease; overflow: hidden; }
.cdc::before { content: ''; position: absolute; left: 0; top: 0; bottom: 0; width: 3px; background: var(--ant-color-primary); }
.cdc.p-p1::before { background: var(--ant-color-warning); }
.cdc.p-p0::before { background: var(--ant-color-error); }
.cdc:hover { border-color: var(--ant-color-primary-border); box-shadow: var(--ant-box-shadow-secondary, var(--ant-box-shadow-tertiary)); }
.cdc-streaming { border-color: var(--ant-color-primary-border); animation: cdc-breathe 1.5s ease-in-out infinite; }
.cdc-dup { border-color: var(--ant-color-warning-border); background: var(--ant-color-warning-bg); }
@keyframes cdc-breathe { 0%,100% { box-shadow: 0 0 0 0 var(--ant-color-primary-border); } 50% { box-shadow: 0 0 0 4px var(--ant-color-primary-bg); } }
.cdc-header { display: flex; align-items: center; gap: 8px; }
.cdc-name { font-size: 14px; font-weight: 600; color: var(--ant-color-text); flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cdc-ops { display: flex; gap: 6px; flex-shrink: 0; }
.cdc-icon-ok { color: var(--ant-color-success); flex-shrink: 0; } .cdc-icon-err { color: var(--ant-color-error); flex-shrink: 0; }
.cdc-err-msg { font-size: 12px; color: var(--ant-color-error); }
.cdc-live-hint { font-size: 12px; color: var(--ant-color-primary); }
.cdc-toggle { font-size: 12px; color: var(--ant-color-text-secondary); cursor: pointer; flex-shrink: 0; padding: 2px 8px; border-radius: 10px; background: var(--ant-color-fill-secondary); }
.cdc-toggle:hover { color: var(--ant-color-primary); background: var(--ant-color-primary-bg); }

.cdc-pre { font-size: 13px; line-height: 1.6; color: var(--ant-color-text-secondary); margin-top: 12px; padding-top: 12px; border-top: 1px dashed var(--ant-color-border-secondary); display: flex; gap: 8px; }
.cdc-pre-label { color: var(--ant-color-text-tertiary); flex-shrink: 0; font-weight: 500; }

.cdc-steps { display: flex; flex-direction: column; gap: 12px; margin-top: 12px; padding-top: 12px; border-top: 1px dashed var(--ant-color-border-secondary); }
.cdc-step { display: flex; gap: 10px; }
.cdc-step-num { flex-shrink: 0; width: 24px; height: 24px; border-radius: 50%; background: var(--ant-color-primary-bg); font-size: 12px; display: flex; align-items: center; justify-content: center; font-weight: 600; color: var(--ant-color-primary); }
.cdc-step-body { flex: 1; min-width: 0; }
.cdc-step-act { font-size: 13px; line-height: 1.6; color: var(--ant-color-text); }
.cdc-step-exp { font-size: 13px; line-height: 1.6; color: var(--ant-color-text-secondary); border-left: 3px solid var(--ant-color-success-border); padding-left: 8px; margin-top: 6px; display: flex; gap: 4px; }
.cdc-step-exp-tag { font-size: 11px; padding: 1px 6px; border-radius: 3px; background: var(--ant-color-success-bg); color: var(--ant-color-success); flex-shrink: 0; font-weight: 500; }

.cdc-covers { display: flex; gap: 4px; flex-wrap: wrap; margin-top: 12px; }

.cdc-edit { display: flex; flex-direction: column; gap: 10px; margin-top: 12px; padding-top: 12px; border-top: 1px dashed var(--ant-color-border-secondary); }
.cdc-edit-row { display: flex; align-items: flex-start; gap: 8px; }
.cdc-edit-label { font-size: 13px; color: var(--ant-color-text-tertiary); width: 64px; flex-shrink: 0; padding-top: 6px; }
.cdc-edit-step { display: flex; gap: 6px; align-items: center; }
.cdc-edit-actions { display: flex; gap: 8px; justify-content: flex-end; }
</style>
