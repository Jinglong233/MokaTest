<template>
  <div>
    <n-spin :show="false" style="width: 100%">
      <n-card class="general-card">
        <n-grid cols="2 m:4" responsive="screen" :x-gap="16">
          <n-grid-item v-for="(item, idx) in renderData" :key="idx">
            <div class="stat-item">
              <span class="statistic-prefix" :style="{ background: item.prefix.background }">
                <n-icon :component="item.prefix.icon" :style="{ color: item.prefix.iconColor }"/>
              </span>
              <div class="statistic-main">
                <div class="statistic-title">{{ item.title }}</div>
                <div class="statistic-value">
                  {{ item.value }} <span class="statistic-suffix">{{ item.suffix }}</span>
                </div>
                <div v-if="item.hasItem" class="boxes-container">
                  <n-tooltip>
                    <template #trigger>
                      <div class="box box-1">{{ item.hasItem.success }}</div>
                    </template>
                    成功数量
                  </n-tooltip>
                  <n-tooltip>
                    <template #trigger>
                      <div class="box box-2">{{ item.hasItem.error }}</div>
                    </template>
                    失败数量
                  </n-tooltip>
                  <n-tooltip>
                    <template #trigger>
                      <div class="box box-3">{{ item.hasItem.skip }}</div>
                    </template>
                    跳过数量
                  </n-tooltip>
                </div>
              </div>
            </div>
          </n-grid-item>
        </n-grid>
      </n-card>
    </n-spin>
  </div>
</template>

<script lang="ts" setup>
import {computed} from 'vue';
import {useI18n} from 'vue-i18n';
import {
  CheckmarkCircleOutline,
  TimeOutline,
  GitNetworkOutline,
  ListOutline,
} from '@vicons/ionicons5';
import useThemes from '@/hooks/themes';


const props = defineProps({
  reportDetail: Object,
});

const {t} = useI18n();
const {isDark} = useThemes();
type StatusTriple = { success: any; error: any; skip: any };
const renderData = computed<Array<{
  title: string;
  value: any;
  prefix: { icon: any; background: string; iconColor: string };
  suffix: string;
  hasItem: StatusTriple | null;
}>>(() => [
  {
    title: t('report.reportOverview.executionDuration'),
    value: (props.reportDetail?.executionDuration || 0) / 1000,
    prefix: {
      icon: TimeOutline,
      background: isDark.value ? '#593E2F' : '#FFE4BA',
      iconColor: isDark.value ? '#F29A43' : '#F77234',
    },
    suffix: '秒',
    hasItem: null,
  },
  {
    title: t('report.reportOverview.sceneNumber'),
    value: props.reportDetail?.sceneNumber ?? 0,
    prefix: {
      icon: GitNetworkOutline,
      background: isDark.value ? '#3D5A62' : '#E8FFFB',
      iconColor: isDark.value ? '#6ED1CE' : '#33D1C9',
    },
    suffix: '个',
    hasItem: null,
  },
  {
    title: t('report.reportOverview.stepNumber'),
    value: props.reportDetail?.stepNumber ?? 0,
    prefix: {
      icon: ListOutline,
      background: isDark.value ? '#354276' : '#E8F3FF',
      iconColor: isDark.value ? '#4A7FF7' : '#2080f0',
    },
    suffix: '个',
    hasItem: {
      success: props.reportDetail?.stepSuccessNumber ?? 0,
      error: props.reportDetail?.stepErrorNumber ?? 0,
      skip: props.reportDetail?.stepSkipNumber ?? 0,
    },
  },
  {
    title: t('report.reportOverview.assertNumber'),
    value: props.reportDetail?.assertNumber ?? 0,
    prefix: {
      icon: CheckmarkCircleOutline,
      background: isDark.value ? '#3F385E' : '#F5E8FF',
      iconColor: isDark.value ? '#8558D3' : '#722ed1',
    },
    suffix: '个',
    hasItem: {
      success: props.reportDetail?.assertSuccessNumber ?? 0,
      error: props.reportDetail?.assertErrorNumber ?? 0,
      skip: props.reportDetail?.assertSkipNumber ?? 0,
    },
  },
]);
</script>

<style scoped lang="less">
.stat-item {
  display: flex;
  align-items: center;
  gap: 8px;
}

.statistic-title {
  color: var(--color-text-2);
  font-weight: bold;
  font-size: 13px;
}

.statistic-value {
  display: flex;
  align-items: baseline;
  font-size: 24px;
  font-weight: 700;
  color: var(--color-text-1);
}

.statistic-suffix {
  font-size: 13px;
  font-weight: 400;
  color: var(--color-text-3);
}

.statistic-prefix {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  color: var(--color-white);
  font-size: 16px;
  border-radius: 6px;
}

.boxes-container {
  display: flex;
  gap: 4px;
  margin-top: 4px;
}

.box {
  width: 25px;
  height: 25px;
  display: flex;
  justify-content: center;
  align-items: center;
  font-size: 0.9rem;
  color: #1d2129;
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.12);
}

.box-1 {
  background-color: #a8e6cf;
}

.box-2 {
  background-color: #ffaaa5;
}

.box-3 {
  background-color: #d9d9d9;
}
</style>
