<template>
  <div v-if="count > 0" class="qa-batch-bar">
    <div class="qa-batch-info">
      <span class="qa-batch-dot" />
      <span class="qa-batch-count">{{ $t('qa.common.selectedCount', { count }) }}</span>
    </div>
    <div class="qa-batch-actions">
      <slot />
    </div>
    <Button type="link" class="qa-batch-clear" @click="emit('clear')">
      {{ $t('qa.common.clearSelection') }}
    </Button>
  </div>
</template>

<script setup lang="ts">
import { Button } from 'antdv-next';

defineProps<{
  count: number;
}>();

const emit = defineEmits<{
  clear: [];
}>();
</script>

<style scoped>
.qa-batch-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
  min-height: 36px;
  padding: 6px 12px;
  margin-bottom: 8px;
  background: var(--ant-color-primary-bg);
  border: 1px solid var(--ant-color-primary-border);
  border-radius: 6px;
  flex-shrink: 0;
}

.qa-batch-info {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.qa-batch-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--ant-color-primary);
}

.qa-batch-count {
  font-size: 13px;
  font-weight: 600;
  color: var(--ant-color-primary);
  white-space: nowrap;
}

.qa-batch-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.qa-batch-actions :deep(.ant-btn) {
  min-width: auto;
}

.qa-batch-clear {
  margin-left: auto;
  padding-inline: 4px;
  flex-shrink: 0;
}
</style>
