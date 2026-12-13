<template>
  <div class="card req-confirm-card" :class="{ 'card-loading': loading }">
    <div class="card-header">
      <span class="card-tag">{{ $t('qa.ai.cards.reqConfirm') }}</span>
      <span v-if="reqData.aiReviewScore != null" class="card-score" :class="scoreClass">{{ $t('qa.ai.review.scoreSuffix', { score: reqData.aiReviewScore }) }}</span>
    </div>

    <!-- loading 态 -->
    <div v-if="loading" class="card-body loading-body">
      <Spin />
      <div class="loading-tip">{{ $t('qa.ai.cards.analyzingReq') }}</div>
    </div>

    <!-- 正常态 -->
    <template v-else>
      <!-- 内联换需求输入 -->
      <div v-if="changingReq" class="change-req-box">
        <Input v-model:value="newReqId" :placeholder="$t('qa.ai.cards.reqIdPlaceholder')" size="small" @keydown.enter="confirmChangeReq" @keydown.esc="changingReq = false" />
        <Button type="primary" size="small" @click="confirmChangeReq">{{ $t('qa.ai.common.ok') }}</Button>
        <Button size="small" @click="changingReq = false">{{ $t('qa.common.cancel') }}</Button>
      </div>

      <div v-else class="card-body">
        <div class="req-title">{{ reqData.title || $t('qa.ai.cards.unknownReq') }}</div>
        <div class="req-meta">
          <span class="meta-item">{{ reqData.reqCode || '--' }}</span>
          <span class="meta-sep">|</span>
          <span class="meta-item">{{ reqData.status || '--' }}</span>
          <span class="meta-sep">|</span>
          <span class="meta-item">{{ $t('qa.requirement.priority') }} {{ reqData.priority || '--' }}</span>
          <span class="meta-sep">|</span>
          <span class="meta-item">{{ $t('qa.ai.cards.existingCases', { count: reqData.caseCount ?? 0 }) }}</span>
        </div>
      </div>

      <div v-if="!changingReq" class="card-actions">
        <Button type="primary" size="small" :disabled="disabled" @click="$emit('start')">{{ $t('qa.ai.cards.startGen') }}</Button>
        <Button size="small" :disabled="disabled" @click="changingReq = true">{{ $t('qa.ai.cards.changeReq') }}</Button>
      </div>
    </template>
  </div>
</template>

<script lang="ts">
export default { name: 'ReqConfirmCard' };
</script>

<script setup lang="ts">
import { ref, computed } from 'vue';
import { Button, Input, Spin } from 'antdv-next';
const props = defineProps<{ reqData: any; disabled?: boolean; loading?: boolean }>();
const emit = defineEmits<{ start: []; cancel: []; changeReq: [reqId: string] }>();

const changingReq = ref(false);
const newReqId = ref('');

const scoreClass = computed(() => {
  const s = props.reqData.aiReviewScore;
  if (s == null) return '';
  if (s >= 70) return 'score-good';
  if (s >= 50) return 'score-warn';
  return 'score-bad';
});

function confirmChangeReq() {
  if (!newReqId.value.trim()) return;
  emit('changeReq', newReqId.value.trim());
  changingReq.value = false;
  newReqId.value = '';
}
</script>

<style scoped>
.req-confirm-card {
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  padding: 12px 16px;
  max-width: 100%;
  transition: border-color 0.2s;
}
.card-loading { border-color: var(--ant-color-primary-hover); }
.card-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
.card-tag { font-size: 12px; color: var(--ant-color-primary); font-weight: 600; }
.card-score { font-size: 12px; font-weight: 600; }
.score-good { color: var(--ant-color-success); }
.score-warn { color: var(--ant-color-warning); }
.score-bad { color: var(--ant-color-error); }
.loading-body { padding: 24px 0; text-align: center; }
.loading-tip { margin-top: 8px; font-size: 13px; color: var(--ant-color-text-tertiary); }
.change-req-box { display: flex; gap: 6px; align-items: center; margin-bottom: 8px; }
.req-title { font-size: 14px; font-weight: 500; margin-bottom: 4px; }
.req-meta { font-size: 12px; color: var(--ant-color-text-tertiary); display: flex; gap: 4px; flex-wrap: wrap; }
.meta-sep { color: var(--ant-color-text-quaternary); }
.card-actions { margin-top: 10px; display: flex; gap: 8px; }
</style>
