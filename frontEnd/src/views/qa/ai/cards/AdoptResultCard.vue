<template>
  <div class="card adopt-result-card">
    <div class="card-header">
      <span class="card-tag">{{ $t('qa.ai.cards.adoptResult') }}</span>
      <span class="result-summary">
        <span class="r-success">{{ $t('qa.ai.cards.successCount', { count: result.success }) }}</span>
        <span v-if="result.failed" class="r-failed">{{ $t('qa.ai.cards.failedCount', { count: result.failed }) }}</span>
        <span v-if="result.skipped" class="r-skipped">{{ $t('qa.ai.cards.skippedCount', { count: result.skipped }) }}</span>
      </span>
    </div>
    <div class="card-body">
      <div v-for="(d, i) in (result.details || [])" :key="i" class="detail-item">
        <span class="detail-status" :class="'st-' + d.status">
          {{ d.status === 'success' ? '✓' : d.status === 'failed' ? '✗' : '−' }}
        </span>
        <span class="detail-name">{{ d.caseName }}</span>
        <span v-if="d.caseCode" class="detail-code">{{ d.caseCode }}</span>
        <span v-if="d.reason" class="detail-reason">{{ d.reason }}</span>
      </div>
    </div>
    <div v-if="result.failed" class="card-actions">
      <Button size="small" @click="$emit('retryFailed')">{{ $t('qa.ai.cards.retryFailed') }}</Button>
      <Button size="small" @click="$emit('viewCases')">{{ $t('qa.ai.cards.viewSaved') }}</Button>
    </div>
    <div v-else class="card-actions">
      <Button size="small" @click="$emit('viewCases')">{{ $t('qa.ai.cards.viewSaved') }}</Button>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'AdoptResultCard' };
</script>

<script setup lang="ts">
import { Button } from 'antdv-next';

defineProps<{ result: { success: number; failed: number; skipped: number; details: any[] } }>();
defineEmits<{ retryFailed: []; viewCases: [] }>();
</script>

<style scoped>
.adopt-result-card {
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  padding: 12px 16px;
  max-width: 90%;
}
.card-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
.card-tag { font-size: 12px; color: var(--ant-color-primary); font-weight: 600; }
.result-summary { display: flex; gap: 8px; font-size: 12px; }
.r-success { color: var(--ant-color-success); font-weight: 600; }
.r-failed { color: var(--ant-color-error); font-weight: 600; }
.r-skipped { color: var(--ant-color-text-tertiary); }
.detail-item { display: flex; align-items: center; gap: 6px; padding: 3px 0; font-size: 13px; }
.detail-status { width: 18px; text-align: center; flex-shrink: 0; font-weight: 700; }
.st-success { color: var(--ant-color-success); }
.st-failed { color: var(--ant-color-error); }
.st-skipped { color: var(--ant-color-text-tertiary); }
.detail-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.detail-code { font-size: 11px; color: var(--ant-color-primary); flex-shrink: 0; }
.detail-reason { font-size: 11px; color: var(--ant-color-text-tertiary); flex-shrink: 0; }
.card-actions { margin-top: 10px; display: flex; gap: 8px; }
</style>
