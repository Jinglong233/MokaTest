<template>
  <Card size="small" variant="borderless" class="rv-card history-card" :title="$t('qa.ai.review.history')">
    <div v-if="loading && !records.length" class="history-empty">
      <Spin />
    </div>
    <div v-else-if="!records.length" class="history-empty">{{ $t('qa.ai.review.historyEmpty') }}</div>
    <Timeline v-else class="history-timeline">
      <TimelineItem
        v-for="h in records"
        :key="h.reviewNo"
        :color="reviewStatusColor(h.status)"
      >
        <div
          class="history-item"
          :class="{ active: h.reviewNo === selectedNo, disabled: busy }"
          @click="onSelect(h)"
        >
          <div class="history-item-head">
            <Tag :color="reviewStatusColor(h.status)">{{ reviewStatusText(h.status, h.statusLabel) }}</Tag>
            <span class="history-time">{{ h.createTime }}</span>
          </div>
          <div v-if="h.status === 'COMPLETED'" class="history-counts">
            <span>{{ $t('qa.ai.review.historyCounts', { total: h.totalCount || 0, open: h.openCount || 0 }) }}</span>
          </div>
          <div class="history-item-foot">
            <span v-if="h.status === 'COMPLETED'" class="history-severity">
              <span class="sev blocker">{{ $t('qa.ai.review.severity.BLOCKER') }} {{ h.blockerCount || 0 }}</span>
              <span class="sev major">{{ $t('qa.ai.review.severity.MAJOR') }} {{ h.majorCount || 0 }}</span>
              <span class="sev minor">{{ $t('qa.ai.review.severity.MINOR') }} {{ h.minorCount || 0 }}</span>
            </span>
            <Tag v-if="h.requirementChanged" color="orange">{{ $t('qa.ai.review.changedShort') }}</Tag>
          </div>
        </div>
      </TimelineItem>
    </Timeline>
  </Card>
</template>

<script setup lang="ts">
import { Card, Spin, Tag, Timeline, TimelineItem } from 'antdv-next';
import type { RequirementReviewSummary } from '@/api/MyApi/aiRequirementReview';
import { reviewStatusColor, reviewStatusText } from './constants';

const props = defineProps<{
  records: RequirementReviewSummary[];
  selectedNo?: string;
  busy?: boolean;
  loading?: boolean;
}>();

const emit = defineEmits<{
  select: [reviewNo: string];
}>();

function onSelect(record: RequirementReviewSummary) {
  if (props.busy || !record?.reviewNo) return;
  emit('select', record.reviewNo);
}
</script>

<style scoped>
.history-card { background: transparent; }
.history-card :deep(.ant-card-head) { padding: 0 4px; min-height: 36px; border-bottom: none; }
.history-card :deep(.ant-card-body) { padding: 0; }
.history-empty { padding: 18px 4px; text-align: center; font-size: 12px; color: var(--ant-color-text-tertiary); }
.history-timeline { padding-top: 4px; }
.history-timeline :deep(.ant-timeline-item:last-child) { padding-bottom: 0; }
.history-item {
  padding: 8px;
  margin-bottom: 6px;
  border-radius: 6px;
  border: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s;
}
.history-item:hover { border-color: var(--ant-color-primary-border); }
.history-item.active { border-color: var(--ant-color-primary); background: var(--ant-color-primary-bg); }
.history-item.disabled { cursor: not-allowed; opacity: 0.7; }
.history-item-head { display: flex; align-items: center; justify-content: space-between; gap: 6px; }
.history-time { font-size: 11px; color: var(--ant-color-text-tertiary); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.history-counts { margin-top: 4px; font-size: 12px; color: var(--ant-color-text-secondary); }
.history-item-foot { margin-top: 4px; display: flex; align-items: center; justify-content: space-between; gap: 6px; flex-wrap: wrap; }
.history-severity { display: flex; align-items: center; gap: 6px; font-size: 11px; color: var(--ant-color-text-tertiary); }
.sev.blocker { color: rgb(var(--red-6)); }
.sev.major { color: rgb(var(--orange-6)); }
.sev.minor { color: rgb(var(--blue-6)); }
</style>
