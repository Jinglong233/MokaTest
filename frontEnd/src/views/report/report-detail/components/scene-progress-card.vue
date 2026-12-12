<template>
  <Card
      class="scene-progress-card"
      :class="{ active }"
      style="cursor: pointer; margin-bottom: 10px;"
      @click="emits('select')"
  >
    <template #title>
      <span style="font-size: 13px;">场景名称：{{ sceneKey.split('_')[1] }}</span>
    </template>
    <template #extra>
      <Button type="text" size="small" @click.stop="emits('detail')">
        详情
      </Button>
    </template>
    <Space :size="12" align="center">
      <Progress
          type="circle"
          :percent="calcPercent(summary.SUCCESS)"
          stroke-color="#18a058"
          :stroke-width="8"
          :width="100"
      >
        <span class="progress-label">{{ summary.SUCCESS }} 成</span>
      </Progress>
      <Progress
          type="circle"
          :percent="calcPercent(summary.FAILURE)"
          stroke-color="#d03050"
          :stroke-width="8"
          :width="100"
      >
        <span class="progress-label">{{ summary.FAILURE }} 败</span>
      </Progress>
      <Progress
          type="circle"
          :percent="calcPercent(summary.SKIPPED)"
          stroke-color="#86909c"
          :stroke-width="8"
          :width="100"
      >
        <span class="progress-label">{{ summary.SKIPPED }} 跳</span>
      </Progress>
    </Space>
  </Card>
</template>

<script lang="ts" setup>
import {Button, Card, Progress, Space} from 'antdv-next';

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
  background-color: #e8f3ff;
}

.progress-label {
  font-size: 11px;
  color: #86909c;
}
</style>
