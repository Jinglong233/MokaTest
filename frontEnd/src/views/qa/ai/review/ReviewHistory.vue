<template>
  <Card size="small" :bordered="false" class="rv-card" :title="$t('qa.ai.review.history')">
    <Timeline>
      <!-- 进行中虚拟条目 -->
      <TimelineItem v-if="streaming" color="blue">
        <div class="history-item" :class="{ active: selectedId === 'streaming' }" @click="$emit('select', 'streaming')">
          <span class="history-time">{{ $t('qa.ai.review.inProgress') }}</span>
          <Tag color="blue">{{ streamProgress.done }}/{{ streamProgress.total }}</Tag>
        </div>
      </TimelineItem>

      <TimelineItem
        v-for="(h, i) in history"
        :key="h.id"
        :color="selectedId === h.id ? 'blue' : 'gray'"
      >
        <div class="history-item" :class="{ active: selectedId === h.id }" @click="$emit('select', h.id)">
          <span class="history-time">{{ h.createTime?.slice(0, 16) }}</span>
          <Tag :color="scoreTagColor(h.overallScore)">{{ h.overallScore != null ? $t('qa.ai.review.scoreSuffix', { score: h.overallScore }) : '-' }}</Tag>
          <span v-if="i < history.length - 1 && h.overallScore != null && history[i + 1].overallScore != null"
            class="score-diff"
            :class="scoreDiffClass(h.overallScore, history[i + 1].overallScore)">
            {{ scoreDiffText(h.overallScore, history[i + 1].overallScore) }}
          </span>
          <Popconfirm :title="$t('qa.ai.review.deleteConfirm')" @confirm="handleDelete(h)">
            <Button size="small" type="text" class="history-del-btn" @click.stop>
              <template #icon><IconDelete /></template>
            </Button>
          </Popconfirm>
        </div>
      </TimelineItem>
    </Timeline>

    <Button v-if="hasMore" size="small" block @click="$emit('load-more')" :loading="loadingMore">
      {{ $t('qa.ai.review.loadMore') }}
    </Button>
  </Card>
</template>

<script setup lang="ts">
import { Button, Card, Popconfirm, Tag, Timeline, TimelineItem } from 'antdv-next';
import { IconDelete } from '@arco-design/web-vue/es/icon';

defineProps<{
  history: any[];
  selectedId: number | string | undefined;
  streaming: boolean;
  streamProgress: { done: number; total: number };
  hasMore: boolean;
  loadingMore: boolean;
}>();

const emit = defineEmits<{
  select: [id: number | string];
  delete: [id: number];
  'load-more': [];
}>();

function handleDelete(h: any) {
  if (h && h.id) emit('delete', h.id);
}

function scoreTagColor(score: number | null | undefined) {
  if (score == null) return 'default';
  if (score >= 70) return 'green';
  if (score >= 50) return 'orange';
  return 'red';
}
function scoreDiffClass(curr: number, prev: number) {
  const diff = curr - prev;
  if (diff > 0) return 'diff-up';
  if (diff < 0) return 'diff-down';
  return '';
}
function scoreDiffText(curr: number, prev: number) {
  const diff = curr - prev;
  if (diff > 0) return `↑${diff}`;
  if (diff < 0) return `↓${Math.abs(diff)}`;
  return '–';
}
</script>

<style scoped>
.history-item {
  display: flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  padding: 2px 0;
}
.history-item.active {
  font-weight: 600;
}
.history-time {
  font-size: 12px;
  color: var(--color-text-2);
}
.score-diff {
  font-size: 11px;
  font-weight: 700;
}
.diff-up {
  color: rgb(var(--green-6));
}
.diff-down {
  color: rgb(var(--red-6));
}
.history-del-btn {
  margin-left: auto;
  opacity: 0;
  transition: opacity 0.2s;
}
.history-item:hover .history-del-btn {
  opacity: 1;
}
</style>
