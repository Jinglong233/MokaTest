<template>
  <div class="result-area">
    <!-- confidence/reused 横幅 -->
    <Alert v-if="reused" type="info" class="rv-banner">
      {{ $t('qa.ai.review.reusedTip') }}
      <Button type="text" size="small" @click="$emit('force-review')">{{ $t('qa.ai.review.forceReview') }}</Button>
    </Alert>
    <Alert v-if="review.confidence === 'LOW'" type="warning" class="rv-banner">
      {{ $t('qa.ai.review.lowConfidence') }}
    </Alert>

    <!-- 评分总览 -->
    <Card size="small" variant="borderless" class="rv-card">
      <Row align="middle" :gutter="20">
        <Col flex="120px">
          <Statistic :title="$t('qa.ai.review.overallScore')" :value="review.overall ?? 0" suffix="/100"
            :value-style="{ fontSize: '32px', fontWeight: 800, color: scoreColorStr(review.overall) }" />
        </Col>
        <Col flex="200px">
          <div ref="radarRef" class="radar-chart" />
        </Col>
        <Col flex="1">
          <div class="dim-score-grid">
            <div v-for="d in dims" :key="d.key" class="dim-score-item">
              <Statistic :value="review.scores?.[d.key] ?? 0"
                :value-style="{ fontSize: '16px', fontWeight: 700, color: scoreColorStr(review.scores?.[d.key]) }" />
              <span class="dim-score-label">{{ d.label }}</span>
            </div>
          </div>
        </Col>
      </Row>
    </Card>

    <!-- 检查表明细（证据面板，默认折叠，维度行带缺失计数） -->
    <Card v-if="review.checklist?.length" size="small" variant="borderless" class="rv-card" :title="$t('qa.ai.review.checklistTitle')">
      <Collapse :bordered="false">
        <CollapsePanel v-for="d in dims" :key="d.key">
          <template #header>
            <span>{{ d.label }}</span>
            <Tag v-if="missingCount(d.key)" color="red">{{ $t('qa.ai.review.missingCount', { count: missingCount(d.key) }) }}</Tag>
            <Tag :color="scoreTagColor(review.scores?.[d.key])">{{ review.scores?.[d.key] ?? '—' }}</Tag>
          </template>
          <div class="check-list">
            <div v-for="item in (checklistByDim[d.key] || [])" :key="item.id" class="check-item">
              <Space size="small" wrap>
                <Tag :color="answerColor(item.answer)">{{ answerText(item.answer) }}</Tag>
                <span>{{ checklistText(item.id) }}</span>
                <Tag v-if="item.evidenceInvalid" color="red">{{ $t('qa.ai.review.evidenceInvalid') }}</Tag>
              </Space>
              <div v-if="item.quote">
                <TypographyLink @click="$emit('locate', item.quote)">"{{ item.quote }}"</TypographyLink>
              </div>
            </div>
          </div>
        </CollapsePanel>
      </Collapse>
    </Card>

    <!-- AI 总评（markstream-vue 渲染 Markdown） -->
    <Card v-if="review.summary" size="small" variant="borderless" class="rv-card" :title="$t('qa.ai.review.summaryTitle')">
      <MarkdownRender :content="review.summary || ''" :final="true" custom-id="ai-review" />
    </Card>

  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, nextTick, onBeforeUnmount } from 'vue';
import * as echarts from 'echarts/core';
import MarkdownRender from 'markstream-vue';
import 'markstream-vue/index.css';
import { Alert, Button, Card, Col, Collapse, CollapsePanel, Row, Space, Statistic, Tag, TypographyLink } from 'antdv-next';
import { checklistText, getDims, dimOfId, answerColor, answerText, scoreColorStr, scoreTagColor } from './constants';

const props = defineProps<{
  review: any;
  risks: any[];
  reused: boolean;
}>();

const emit = defineEmits<{
  locate: [quote: string];
  'force-review': [];
}>();

const radarRef = ref<HTMLElement>();
let chart: echarts.ECharts | null = null;

const dims = computed(() => getDims());

function missingCount(dimKey: string) {
  return (checklistByDim.value[dimKey] || []).filter((it: any) => it.answer !== 'YES').length;
}

const checklistByDim = computed(() => {
  const map: Record<string, any[]> = {};
  for (const item of (props.review.checklist || [])) {
    const dim = dimOfId(item.id);
    if (!map[dim]) map[dim] = [];
    map[dim].push(item);
  }
  return map;
});

function renderRadar() {
  if (!radarRef.value || !props.review.scores) return;
  if (!chart) chart = echarts.init(radarRef.value);
  chart.setOption({
    radar: { indicator: getDims().map(d => ({ name: d.label, max: 100 })), radius: 50, splitArea: { areaStyle: { opacity: 0 } } },
    series: [{ type: 'radar', data: [{ value: getDims().map(d => props.review.scores?.[d.key] ?? 0), areaStyle: { opacity: 0.2 }, lineStyle: { width: 1.5 } }] }],
  });
}

watch(() => props.review, () => {
  nextTick(() => renderRadar());
}, { immediate: true });

onBeforeUnmount(() => {
  if (chart) { chart.dispose(); chart = null; }
});
</script>

<style scoped>
.result-area { padding: 0 2px; }
.rv-banner { margin-bottom: 10px; }
.rv-card + .rv-card { margin-top: 10px; }
.dim-score-grid { display: grid; grid-template-columns: repeat(3, 1fr); row-gap: 6px; column-gap: 6px; }
.dim-score-item { display: flex; flex-direction: column; align-items: center; padding: 4px; }
.dim-score-label { font-size: 11px; color: var(--color-text-3); margin-top: 2px; }
.radar-chart { width: 200px; height: 160px; }
.check-list { display: flex; flex-direction: column; }
.check-item { padding: 6px 0; border-bottom: 1px solid var(--color-fill-2); }
.summary-text { white-space: pre-wrap; word-break: break-word; font-size: 12px; line-height: 1.5; color: var(--color-text-2); }
</style>
