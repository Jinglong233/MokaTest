<template>
  <div class="scene-row" :class="{ active }" @click="emits('select')">
    <span class="scene-status" :class="statusClass">
      <CheckmarkCircleOutline v-if="status === 'success'"/>
      <CloseCircleOutline v-else-if="status === 'failure'"/>
      <RemoveCircleOutline v-else-if="status === 'skipped'"/>
      <TimeOutline v-else/>
    </span>
    <div class="scene-main">
      <div class="scene-name" :title="sceneName">{{ sceneName }}</div>
      <div class="scene-counts">
        <span class="ok">成功 {{ summary.SUCCESS }}</span>
        <span class="err">失败 {{ summary.FAILURE }}</span>
        <span class="skip">跳过 {{ summary.SKIPPED }}</span>
      </div>
    </div>
    <Button type="link" size="small" class="scene-detail-btn" @click.stop="emits('detail')">场景详情</Button>
  </div>
</template>

<script lang="ts" setup>
import {computed} from 'vue';
import {
  CheckmarkCircleOutline,
  CloseCircleOutline,
  RemoveCircleOutline,
  TimeOutline,
} from '@vicons/ionicons5';
import {Button} from 'antdv-next';

const props = defineProps<{
  sceneKey: string;
  summary: { SUCCESS: number; FAILURE: number; SKIPPED: number };
  active?: boolean;
}>();

const emits = defineEmits<{
  (e: 'select'): void;
  (e: 'detail'): void;
}>();

// key 形如 "{sceneId}_{sceneName}"，场景名本身可能含下划线
const sceneName = computed(() => props.sceneKey.split('_').slice(1).join('_'));

const status = computed(() => {
  const {SUCCESS, FAILURE, SKIPPED} = props.summary;
  if (FAILURE > 0) return 'failure';
  if (SUCCESS + FAILURE + SKIPPED === 0) return 'pending';
  if (SKIPPED > 0) return 'skipped';
  return 'success';
});

const statusClass = computed(() => status.value);
</script>

<style scoped lang="less">
.scene-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  margin-bottom: 8px;
  border: 1px solid #e5e6eb;
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
  transition: border-color 0.2s, background-color 0.2s;

  &:hover {
    border-color: #c9cdd4;
  }

  &.active {
    border-color: #1677ff;
    background: #f0f6ff;
  }
}

.scene-status {
  display: inline-flex;
  align-items: center;
  font-size: 18px;

  &.success {
    color: #18a058;
  }

  &.failure {
    color: #d03050;
  }

  &.skipped {
    color: #86909c;
  }

  &.pending {
    color: #c9cdd4;
  }
}

.scene-main {
  flex: 1;
  min-width: 0;
}

.scene-name {
  font-size: 13px;
  font-weight: 500;
  color: #1d2129;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.scene-counts {
  display: flex;
  gap: 10px;
  margin-top: 2px;
  font-size: 12px;
  color: #86909c;

  .ok {
    color: #18a058;
  }

  .err {
    color: #d03050;
  }
}

.scene-detail-btn {
  flex-shrink: 0;
  padding: 0;
}
</style>