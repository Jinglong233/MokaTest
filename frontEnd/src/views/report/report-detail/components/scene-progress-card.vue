<template>
  <n-card
      class="scene-progress-card"
      :class="{ active }"
      style="cursor: pointer; margin-bottom: 10px;"
      @click="emits('select')"
  >
    <template #header>
      <span style="font-size: 13px;">场景名称：{{ sceneKey.split('_')[1] }}</span>
    </template>
    <template #header-extra>
      <n-button quaternary size="tiny" @click.stop="emits('detail')">
        详情
      </n-button>
    </template>
    <n-space :size="12" align="center">
      <n-progress
          type="circle"
          :percentage="calcPercent(summary.SUCCESS)"
          color="#18a058"
          :stroke-width="8"
      >
        <span class="progress-label">{{ summary.SUCCESS }} 成</span>
      </n-progress>
      <n-progress
          type="circle"
          :percentage="calcPercent(summary.FAILURE)"
          color="#d03050"
          :stroke-width="8"
      >
        <span class="progress-label">{{ summary.FAILURE }} 败</span>
      </n-progress>
      <n-progress
          type="circle"
          :percentage="calcPercent(summary.SKIPPED)"
          color="#86909c"
          :stroke-width="8"
      >
        <span class="progress-label">{{ summary.SKIPPED }} 跳</span>
      </n-progress>
    </n-space>
  </n-card>
</template>

<script lang="ts" setup>
const props = defineProps<{
  sceneKey: string;
  summary: { SUCCESS: number; FAILURE: number; SKIPPED: number };
  active?: boolean;
}>();

const emits = defineEmits<{
  (e: 'select'): void;
  (e: 'detail'): void;
}>();

const calcPercent = (count: number) => {
  const total = props.summary.SUCCESS + props.summary.FAILURE + props.summary.SKIPPED;
  if (!total) return 0;
  return Math.round((count / total) * 100);
};
</script>

<style scoped>
.scene-progress-card.active {
  border-color: #2080f0;
  background-color: var(--color-primary-light-1);
}

.progress-label {
  font-size: 11px;
  color: var(--color-text-3);
}
</style>
