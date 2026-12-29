<template>
  <Card size="small" class="ber-card" title="UI 自动化探索">
    <template #extra>
      <Tag color="blue" style="margin-inline-end: 0">已提交参数</Tag>
    </template>
    <Space direction="vertical" :size="8" class="ber-body">
      <div class="ber-row">
        <TypographyText type="secondary" class="ber-label">指定网址</TypographyText>
        <TypographyText class="ber-value ber-url" :title="data?.startUrl">{{ data?.startUrl || '-' }}</TypographyText>
      </div>
      <div class="ber-row">
        <TypographyText type="secondary" class="ber-label">运行环境</TypographyText>
        <TypographyText class="ber-value">{{ envText }}</TypographyText>
      </div>
      <div class="ber-row">
        <TypographyText type="secondary" class="ber-label">登录认证</TypographyText>
        <TypographyText class="ber-value">{{ authText }}</TypographyText>
      </div>
      <div class="ber-row ber-goal-row">
        <TypographyText type="secondary" class="ber-label">操作步骤</TypographyText>
        <TypographyText class="ber-value ber-goal">{{ data?.goal || '-' }}</TypographyText>
      </div>
    </Space>
  </Card>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { Card, Space, Tag, TypographyText } from 'antdv-next';

defineOptions({ name: 'BrowserExploreRequestCard' });

const props = withDefaults(defineProps<{
  data?: Record<string, any>;
  disabled?: boolean;
}>(), {
  data: () => ({}),
  disabled: false,
});

const envText = computed(() => {
  if (props.data?.environmentName) return props.data.environmentName;
  if (props.data?.environmentId != null) return `环境 #${props.data.environmentId}`;
  return '未指定';
});

const authText = computed(() => {
  if (props.data?.authSceneName) return props.data.authSceneName;
  if (props.data?.authSceneId != null) return `认证场景 #${props.data.authSceneId}`;
  return '未指定';
});
</script>

<style scoped>
.ber-card {
  max-width: 640px;
  font-size: 13px;
  cursor: default;
}
.ber-body {
  width: 100%;
}
.ber-row {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  min-width: 0;
  line-height: 20px;
}
.ber-label {
  flex-shrink: 0;
  width: 60px;
  font-size: 12px;
}
.ber-value {
  flex: 1;
  min-width: 0;
  font-size: 12px;
}
.ber-url {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ber-goal {
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
