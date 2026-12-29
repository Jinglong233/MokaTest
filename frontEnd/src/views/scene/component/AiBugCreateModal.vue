<template>
  <Modal
      :open="open"
      :title="$t('scene.assist.bugModalTitle')"
      width="1080px"
      :confirm-loading="saving"
      :mask-closable="false"
      :ok-text="$t('scene.common.ok')"
      @ok="submit"
      @cancel="emit('update:open', false)"
  >
    <div class="env-bar">
      <span class="env-label">{{ $t('scene.assist.bugEnv') }}</span>
      <Select v-model:value="environment" :options="envOptions" size="small" style="width: 180px;"/>
    </div>
    <div class="form-scroll">
      <BugForm v-if="open" :key="formKey" ref="formRef" :initial-data="initialData"/>
    </div>
  </Modal>
</template>

<script setup lang="ts">
import {ref, watch, computed} from 'vue';
import {useI18n} from 'vue-i18n';
import {Modal, Select} from 'antdv-next';
import {useProjectStore, useUserStore} from '@/store';
import BugForm from '@/views/qa/bug/components/BugForm.vue';
import type {AiInsightCard} from '../aiAssistModel';

const props = defineProps<{
  open: boolean;
  card?: AiInsightCard | null;
  defaultBugEnv?: 'TEST' | 'STAGING' | 'PROD';
}>();

const emit = defineEmits<{
  (e: 'update:open', value: boolean): void;
  (e: 'created', payload: {cardKey: string; bugId?: number | string}): void;
}>();

const {t} = useI18n();
const projectStore = useProjectStore();
const userStore = useUserStore();

const formRef = ref<any>(null);
const saving = ref(false);
const formKey = ref(1);
const initialData = ref<any>(null);
const environment = ref<'TEST' | 'STAGING' | 'PROD'>(props.defaultBugEnv || 'TEST');

const envOptions = computed(() => [
  {value: 'TEST', label: t('qa.bug.env.test')},
  {value: 'STAGING', label: t('qa.bug.env.staging')},
  {value: 'PROD', label: t('qa.bug.env.prod')},
]);

const escapeHtml = (s: any) => String(s ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
const toRichHtml = (s: string) => `<p>${escapeHtml(s).replace(/\n/g, '<br/>')}</p>`;

watch(() => props.open, (openVal) => {
  if (!openVal || !props.card) return;
  const card = props.card;
  const draft = card.bugDraft || {};
  const severities = ['FATAL', 'SERIOUS', 'NORMAL', 'TIPS'];
  const severity = severities.includes(draft.severity) ? draft.severity : 'NORMAL';
  environment.value = props.defaultBugEnv || 'TEST';

  const lines = [
    draft.description || card.diagnosis || card.triageDetail || '',
    card.oldType ? `相关定位：${card.oldType} = ${card.oldValue || ''}` : '',
  ].filter(Boolean).join('\n');

  const reproLines = draft.reproduceSteps
      ? String(draft.reproduceSteps)
      : [
          `场景调试步骤：${card.stepName || ''}`,
          card.stepId != null ? `步骤 ID：${card.stepId}` : '',
          `现象/诊断：${card.diagnosis || card.triageDetail || ''}`,
          card.oldType ? `旧定位：${card.oldType} = ${card.oldValue || ''}` : '',
          card.newType && card.hasFixProposal ? `AI 建议定位：${card.newType} = ${card.newValue || ''}` : '',
        ].filter(Boolean).join('\n');

  const uid = userStore.userInfo?.id;
  const uName = userStore.userInfo?.nickname || userStore.userInfo?.username;
  initialData.value = {
    projectId: projectStore.getProjectId,
    title: draft.title || `【UI 自动化】${card.stepName || '步骤异常'} - ${t('scene.assist.bugTitleSuffix')}`,
    description: toRichHtml(lines || card.diagnosis || ''),
    reproduceSteps: toRichHtml(reproLines),
    severity,
    status: 'NEW',
    tags: [],
    environment: environment.value,
    ...(uid ? {assigneeId: uid, assigneeName: uName} : {}),
  };
  formKey.value += 1;
});

const submit = async () => {
  if (saving.value) return;
  saving.value = true;
  try {
    const fd: any = formRef.value?.formData;
    const target = fd && fd.value ? fd.value : fd;
    if (target) target.environment = environment.value;
    const ok = await formRef.value?.save();
    if (ok) {
      emit('update:open', false);
      emit('created', {cardKey: props.card?.key || '', bugId: target?.id});
    }
  } finally {
    saving.value = false;
  }
};
</script>

<style scoped lang="less">
.env-bar {
  display: flex;
  align-items: center;
  margin-bottom: 12px;
}

.env-label {
  font-size: 12px;
  color: #4e5969;
}

.form-scroll {
  max-height: 66vh;
  overflow-y: auto;
}
</style>
