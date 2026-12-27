<template>
  <Card size="small" class="be-card" title="AI 浏览器探索草稿">
    <template #extra>
      <Space :size="6">
        <Button size="small" @click="copySteps">{{ copied ? '已复制' : '复制步骤' }}</Button>
        <Button size="small" type="primary" :disabled="!steps.length" @click="emit('preview', props.data)">
          {{ savedSceneId ? '查看 / 继续编辑' : '编辑并保存' }}
        </Button>
      </Space>
    </template>

    <Space direction="vertical" :size="8" class="be-body">
      <div class="be-status-row">
        <Tag :color="savedSceneId ? 'green' : statusTag.tagColor" style="margin-inline-end: 0">
          {{ savedSceneId ? '已入库' : statusTag.label }}
        </Tag>
        <TypographyText type="secondary" class="be-meta">
          {{ steps.length }} 步 · {{ data?.verifiedAssertions ?? 0 }} 断言 · {{ ((data?.durationMs || 0) / 1000).toFixed(1) }}s
        </TypographyText>
        <Button v-if="savedSceneId" type="link" size="small" style="padding: 0; height: auto" @click="goToScene">
          在 UI 场景查看
        </Button>
      </div>

      <TypographyText type="secondary" class="be-url" :title="data?.startUrl">起始页：{{ data?.startUrl || '-' }}</TypographyText>

      <Space direction="vertical" :size="4" class="be-preview-list">
        <div v-for="(s, idx) in previewSteps" :key="idx" class="be-preview-line">
          <TypographyText type="secondary" class="be-idx">{{ idx + 1 }}.</TypographyText>
          <Tag color="blue" style="margin-inline-end: 0">{{ typeLabel(s.stepType) }}</Tag>
          <TypographyText class="be-line-name" :title="s.stepName">{{ s.stepName }}</TypographyText>
        </div>
      </Space>

      <TypographyText v-if="steps.length > previewSteps.length" type="secondary" class="be-more-hint">
        … 其余 {{ steps.length - previewSteps.length }} 步，点击「编辑并保存」在右侧面板查看与调整
      </TypographyText>
    </Space>
  </Card>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import { Button, Card, Space, Tag, TypographyText } from 'antdv-next';
import { getStepTypeChinese, StepType } from '@/types/enum/StepType';

defineOptions({ name: 'BrowserExploreCard' });

const props = withDefaults(defineProps<{
  data?: Record<string, any>;
  disabled?: boolean;
}>(), {
  data: () => ({}),
  disabled: false,
});

const emit = defineEmits<{
  (e: 'preview', data: Record<string, any>): void;
}>();

const router = useRouter();
const copied = ref(false);

const steps = computed(() => (Array.isArray(props.data?.steps) ? props.data.steps : []));
const previewSteps = computed(() => steps.value.slice(0, 3));
const savedSceneId = computed(() => props.data?.savedSceneId ? Number(props.data.savedSceneId) : null);

const statusTag = computed(() => {
  switch (props.data?.status) {
    case 'VERIFIED': return { label: '现场验证通过', tagColor: 'green' };
    case 'REPLAY_FAILED': return { label: '回放未通过', tagColor: 'orange' };
    case 'CANCELLED': return { label: '已取消', tagColor: 'default' };
    default: return { label: '探索完成', tagColor: 'blue' };
  }
});

const typeLabel = (t: string) => getStepTypeChinese(t as StepType);

function goToScene() {
  if (!savedSceneId.value) return;
  router.push({ name: 'UiSceneList', query: { selectSceneId: String(savedSceneId.value) } });
}

async function copySteps() {
  try {
    await navigator.clipboard.writeText(JSON.stringify(steps.value, null, 2));
    copied.value = true;
    setTimeout(() => { copied.value = false; }, 1800);
  } catch { /* ignore clipboard error */ }
}
</script>

<style scoped>
.be-card {
  max-width: 640px;
  font-size: 13px;
  cursor: default;
}
.be-body {
  width: 100%;
}
.be-status-row {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.be-meta {
  font-size: 12px;
  flex-shrink: 0;
}
.be-url {
  display: block;
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.be-preview-list {
  width: 100%;
}
.be-preview-line {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.be-idx {
  width: 18px;
  flex-shrink: 0;
  font-size: 12px;
}
.be-line-name {
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.be-more-hint {
  font-size: 12px;
}
</style>
