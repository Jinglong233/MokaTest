<template>
  <UploadDragger
    accept=".json"
    :show-upload-list="false"
    :before-upload="onBeforeUpload"
  >
    <div class="record-upload-area">
      <icon-upload style="font-size: 32px; color: var(--color-text-3)" />
      <div style="margin-top: 8px">{{ $t('scene.record.uploadTitle') }}</div>
      <div style="font-size: 12px; color: var(--color-text-3)"
        >{{ $t('scene.record.uploadDesc') }}</div
      >
    </div>
  </UploadDragger>
</template>

<script setup lang="ts">
import { App, UploadDragger } from 'antdv-next';
import { IconUpload } from '@arco-design/web-vue/es/icon';
import { useI18n } from 'vue-i18n';
import {
  importRecord,
  RecordStepDraft,
  RecordImportResult,
} from '@/api/MyApi/record';

const { t } = useI18n();
const { message } = App.useApp();

const props = defineProps<{
  projectId: string;
}>();

const emit = defineEmits<{
  (
    e: 'stepsChange',
    steps: RecordStepDraft[],
    warnings: string[],
    skipped: Record<string, number>
  ): void;
}>();

function reset() {
  emit('stepsChange', [], [], {});
}

function onBeforeUpload(file: File) {
  handleFile(file);
  return false;
}

async function handleFile(rawFile: File) {
  if (!rawFile) {
    return;
  }
  if (rawFile.size > 2 * 1024 * 1024) {
    message.error(t('scene.record.fileTooLarge'));
    return;
  }
  try {
    const result = await importRecord(rawFile, props.projectId);
    const data: RecordImportResult = result.data;
    // warnings / skipped 一并上抛，供步骤列表顶部 alert 展示
    emit('stepsChange', data.steps || [], data.warnings || [], data.skipped || {});
  } catch (err: any) {
    message.error(err?.response?.data?.msg || err?.message || t('scene.record.parseFailed'));
  }
}

defineExpose({
  reset,
});
</script>

<style scoped>
.record-upload-area {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 100%;
  padding: 48px 0;
  border: 1px dashed var(--color-border-2);
  border-radius: 4px;
  background: var(--color-fill-1);
}
</style>
