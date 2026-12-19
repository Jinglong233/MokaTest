<template>
  <div class="entry-card">
    <div class="ec-header">
      <IconFile class="ec-icon" />
      <div class="ec-info">
        <div class="ec-title">{{ data?.reqCode || data?.title || $t('qa.ai.cards.casegenTitle') }}</div>
        <div v-if="data?.reqCode && data?.title" class="ec-subtitle">{{ data.title }}</div>
        <div v-if="data?.caseCount != null" class="ec-subtitle">{{ $t('qa.ai.cards.existingCases', { count: data.caseCount }) }}</div>
      </div>
      <Tag v-if="status === 'converged'" color="green">{{ $t('qa.ai.cards.statusDone') }}</Tag>
      <Tag v-else-if="status === 'generating'" color="blue">{{ $t('qa.ai.cards.statusGenerating') }}</Tag>
      <Tag v-else-if="status === 'pending'" color="orange">{{ $t('qa.ai.cards.pendingAdopt') }}</Tag>
    </div>
    <!-- 状态摘要 -->
    <div v-if="statusText" class="ec-status">{{ statusText }}</div>
    <!-- 操作按钮 -->
    <div class="ec-actions">
      <Button v-if="!recordNo" type="primary" @click="navigate('generate')">
        {{ $t('qa.ai.cards.goGenerate') }}
      </Button>
      <Button v-else-if="status === 'converged'" @click="navigate('view')">
        {{ $t('qa.ai.cards.viewDetail') }}
      </Button>
      <Button v-else type="primary" @click="navigate('resume')">
        {{ $t('qa.ai.cards.viewProgress') }}
      </Button>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'CasegenEntryCard' };
</script>

<script setup lang="ts">
import { ref, onMounted, computed } from 'vue';
import { useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { Button, Tag } from 'antdv-next';
import { IconFile } from '@/ui/icons';
import { listAiCaseRecords } from '@/api/MyApi/aiCase';

const { t } = useI18n();

const props = defineProps<{
  data: any;
  disabled?: boolean;
}>();

const router = useRouter();
const recordNo = ref('');
const status = ref<'idle' | 'generating' | 'pending' | 'converged'>('idle');
const statusText = ref('');
const reqId = computed(() => props.data?.requirementId || props.data?.reqId || 0);

function isGeneratingRecord(r: any) {
  const s = String(r?.status || '');
  return !!r?.activeStream || s === 'POINTS_GENERATING' || s === 'CASES_GENERATING';
}

onMounted(async () => {
  if (!reqId.value) return;
  try {
    const res: any = await listAiCaseRecords(reqId.value);
    const records = Array.isArray(res.data) ? res.data : [];
    const latest = records[0];
    if (!latest) {
      status.value = 'idle';
      statusText.value = '';
      return;
    }
    recordNo.value = latest.recordNo || '';
    if (isGeneratingRecord(latest)) {
      status.value = 'generating';
      statusText.value = latest.statusLabel || t('qa.ai.cards.aiGenerating');
    } else if (latest.status === 'COMPLETED') {
      status.value = 'converged';
      statusText.value = latest.statusLabel || t('qa.ai.cards.statusDone');
    } else {
      status.value = 'pending';
      const label = latest.statusLabel || t('qa.ai.cards.draftsPending');
      const pool = latest.activeDraftCount
        ? t('qa.ai.cards.poolSuffix', { count: latest.activeDraftCount })
        : '';
      statusText.value = `${label}${pool}`;
    }
  } catch { /* ignore */ }
});

function navigate(mode: string) {
  if (mode === 'generate') {
    router.push({ name: 'AiCaseGen', query: { reqId: reqId.value, from: 'AiWorkbench' } });
  } else {
    router.push({ name: 'AiCaseGen', query: { reqId: reqId.value, recordNo: recordNo.value, from: 'AiWorkbench' } });
  }
}
</script>

<style scoped>
.entry-card { padding: 12px 16px; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); }
.ec-header { display: flex; align-items: center; gap: 8px; }
.ec-icon { color: var(--ant-color-primary); font-size: 18px; flex-shrink: 0; }
.ec-info { flex: 1; min-width: 0; }
.ec-title { font-size: 14px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ec-subtitle { font-size: 12px; color: var(--ant-color-text-tertiary); }
.ec-status { font-size: 12px; color: var(--ant-color-text-secondary); margin-top: 6px; }
.ec-actions { margin-top: 10px; display: flex; gap: 8px; }
</style>
