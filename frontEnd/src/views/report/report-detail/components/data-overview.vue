<template>
  <Row :gutter="[12, 12]" class="report-stats" align="stretch">
    <Col v-for="(item, idx) in renderData" :key="idx" :xs="12" :md="6">
      <div class="stat-item">
        <span class="stat-icon" :style="{ background: item.background, color: item.iconColor }">
          <component :is="item.icon"/>
        </span>
        <div class="stat-main">
          <div class="stat-title">{{ item.title }}</div>
          <div class="stat-value">
            {{ item.value }}<span class="stat-unit">{{ item.unit }}</span>
          </div>
          <div class="stat-sub">
            <template v-if="item.sub">
              <span class="sub-ok">成功 {{ item.sub.success }}</span>
              <span class="sub-err">失败 {{ item.sub.error }}</span>
              <span class="sub-skip">跳过 {{ item.sub.skip }}</span>
            </template>
          </div>
        </div>
      </div>
    </Col>
  </Row>
</template>

<script lang="ts" setup>
import {computed} from 'vue';
import {useI18n} from 'vue-i18n';
import {
  CheckmarkCircleOutline,
  GitNetworkOutline,
  ListOutline,
  TimeOutline,
} from '@vicons/ionicons5';
import {Col, Row} from 'antdv-next';

const props = defineProps({
  reportDetail: Object,
});

const {t} = useI18n();

const duration = computed(() => {
  const ms = Number((props.reportDetail as any)?.executionDuration || 0);
  if (ms <= 0) return {value: '0', unit: '秒'};
  if (ms < 1000) return {value: String(Math.round(ms)), unit: '毫秒'};
  const seconds = ms / 1000;
  return {value: seconds >= 100 ? String(Math.round(seconds)) : seconds.toFixed(1), unit: '秒'};
});

const renderData = computed<Array<{
  title: string;
  value: any;
  unit: string;
  icon: any;
  background: string;
  iconColor: string;
  sub: { success: any; error: any; skip: any } | null;
}>>(() => {
  const detail = props.reportDetail as any;
  return [
    {
      title: t('report.reportOverview.executionDuration'),
      value: duration.value.value,
      unit: duration.value.unit,
      icon: TimeOutline,
      background: '#fdf3e3',
      iconColor: '#f0a020',
      sub: null,
    },
    {
      title: t('report.reportOverview.sceneNumber'),
      value: detail?.sceneNumber ?? 0,
      unit: '个',
      icon: GitNetworkOutline,
      background: '#e8f3fd',
      iconColor: '#2080f0',
      sub: null,
    },
    {
      title: t('report.reportOverview.stepNumber'),
      value: detail?.stepNumber ?? 0,
      unit: '个',
      icon: ListOutline,
      background: '#e8f7ef',
      iconColor: '#18a058',
      sub: {
        success: detail?.stepSuccessNumber ?? 0,
        error: detail?.stepErrorNumber ?? 0,
        skip: detail?.stepSkipNumber ?? 0,
      },
    },
    {
      title: t('report.reportOverview.assertNumber'),
      value: detail?.assertNumber ?? 0,
      unit: '个',
      icon: CheckmarkCircleOutline,
      background: '#f5e8ff',
      iconColor: '#722ed1',
      sub: {
        success: detail?.assertSuccessNumber ?? 0,
        error: detail?.assertErrorNumber ?? 0,
        skip: detail?.assertSkipNumber ?? 0,
      },
    },
  ];
});
</script>

<style scoped lang="less">
.stat-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px 16px;
  height: 100%;
  border-radius: 8px;
  background: #f7f8fa;
}

.stat-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: 6px;
  font-size: 16px;
}

.stat-main {
  min-width: 0;
}

.stat-title {
  font-size: 13px;
  color: #4e5969;
}

.stat-value {
  display: flex;
  align-items: baseline;
  font-size: 24px;
  font-weight: 700;
  color: #1d2129;
  line-height: 1.3;
}

.stat-unit {
  margin-left: 2px;
  font-size: 13px;
  font-weight: 400;
  color: #86909c;
}

.stat-sub {
  display: flex;
  gap: 10px;
  min-height: 18px;
  font-size: 12px;
  color: #86909c;
}

.sub-ok {
  color: #18a058;
}

.sub-err {
  color: #d03050;
}
</style>