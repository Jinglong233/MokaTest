<template>
  <div class="a2ui-trace">
    <div class="at-head">
      <span class="at-code">{{ data?.code }}</span>
      <span class="at-name" :title="data?.title">{{ data?.title }}</span>
      <Tag v-if="data?.status" class="at-tag">{{ data.status }}</Tag>
      <Tag v-if="data?.priority" class="at-tag">{{ data.priority }}</Tag>
    </div>
    <div class="at-stats">
      <div class="at-stat">
        <span class="at-stat-label">{{ $t('qa.ai.cards.traceCases') }}</span>
        <span class="at-stat-value">{{ data?.caseCount ?? 0 }}</span>
      </div>
      <div class="at-stat">
        <span class="at-stat-label">{{ $t('qa.ai.cards.traceBugs') }}</span>
        <span class="at-stat-value">{{ data?.bugCount ?? 0 }}</span>
      </div>
    </div>
    <div v-if="requirement" class="at-actions">
      <Button size="small" @click="fire('requirement-preview', { requirement })">
        {{ $t('qa.ai.cards.preview') }}
      </Button>
      <Button size="small" type="primary" @click="fire('requirement-generate', { requirement })">
        {{ $t('qa.ai.cards.generateCases') }}
      </Button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { Button, Tag } from 'antdv-next';

defineOptions({ name: 'TraceCard', inheritAttrs: false });

const props = withDefaults(defineProps<{
  data?: any;
  onAction?: (name: string, context: Record<string, any>) => void;
}>(), {
  data: () => ({}),
  onAction: undefined,
});

const requirement = computed(() => {
  const id = Number(props.data?.requirementId);
  if (!Number.isInteger(id) || id <= 0) return null;
  return {
    requirementId: id,
    id,
    reqCode: props.data?.code || '',
    title: props.data?.title || '',
    status: props.data?.status || '',
    priority: props.data?.priority || '',
  };
});

function fire(name: string, context: Record<string, any>) {
  props.onAction?.(name, context);
}
</script>

<style scoped>
.a2ui-trace { display: flex; flex-direction: column; gap: 8px; }
.at-head { display: flex; align-items: center; gap: 8px; min-width: 0; }
.at-code { flex-shrink: 0; font-size: 12px; font-weight: 600; color: var(--ant-color-primary); }
.at-name { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; }
.at-tag { flex-shrink: 0; margin-inline-end: 0; }
.at-stats { display: flex; gap: 16px; }
.at-stat { display: flex; align-items: baseline; gap: 6px; }
.at-stat-label { font-size: 12px; color: var(--ant-color-text-tertiary); }
.at-stat-value { font-size: 15px; font-weight: 600; }
.at-actions { display: flex; gap: 6px; }
</style>
