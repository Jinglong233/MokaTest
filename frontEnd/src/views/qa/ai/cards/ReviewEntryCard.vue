<template>
  <div class="entry-card">
    <div class="ec-header">
      <IconCheckCircle class="ec-icon" />
      <div class="ec-info">
        <div class="ec-title">{{ data?.reqCode || data?.title || $t('qa.ai.cards.reviewTitle') }}</div>
        <div v-if="data?.lastScore != null" class="ec-subtitle">
          {{ $t('qa.ai.cards.lastReview', { score: data.lastScore, time: data.lastTime }) }}
        </div>
        <div v-else class="ec-subtitle">{{ $t('qa.ai.cards.neverReviewed') }}</div>
      </div>
      <Tag v-if="data?.lastStatus === 'SUCCESS'" color="green">{{ $t('qa.ai.cards.reviewed') }}</Tag>
      <Tag v-else-if="data?.lastStatus === 'RUNNING'" color="blue">{{ $t('qa.ai.review.expertRunning') }}</Tag>
      <Tag v-else-if="data?.lastStatus === 'STOPPED'" color="orange">{{ $t('qa.ai.cards.unfinished') }}</Tag>
    </div>
    <div class="ec-actions">
      <Button type="primary" @click="navigate">
        {{ data?.lastStatus === 'RUNNING' ? $t('qa.ai.cards.viewProgress') : $t('qa.ai.cards.goReview') }}
      </Button>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'ReviewEntryCard' };
</script>

<script setup lang="ts">
import { useRouter } from 'vue-router';
import { Button, Tag } from 'antdv-next';
import { IconCheckCircle } from '@/ui/icons';

const props = defineProps<{
  data: any;
  disabled?: boolean;
}>();

const router = useRouter();

function navigate() {
  const reqId = props.data?.requirementId || props.data?.id || 0;
  if (reqId) {
    router.push({ name: 'AiReview', query: { reqId: String(reqId), from: 'AiWorkbench' } });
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
.ec-actions { margin-top: 10px; }
</style>
