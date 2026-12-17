<template>
  <div class="result-area">
    <Alert v-if="detail.requirementChanged" type="warning" show-icon class="rv-banner" :message="$t('qa.ai.review.requirementChangedBanner')">
      <template #action>
        <Button v-if="!streaming" size="small" type="link" @click="$emit('re-review')">
          {{ $t('qa.ai.review.reReview') }}
        </Button>
      </template>
    </Alert>

    <Card size="small" variant="borderless" class="rv-card">
      <div class="result-meta">
        <Tag :color="reviewStatusColor(detail.status)">{{ reviewStatusText(detail.status, detail.statusLabel) }}</Tag>
        <span v-if="detail.createTime" class="meta-text">{{ $t('qa.ai.review.meta.createTime') }}{{ detail.createTime }}</span>
        <span v-if="detail.previousReviewNo" class="meta-text">{{ $t('qa.ai.review.meta.previousReview') }}{{ detail.previousReviewNo }}</span>
      </div>
      <div class="stat-grid">
        <div class="stat-cell total">
          <div class="stat-num">{{ totalCount }}</div>
          <div class="stat-label">{{ $t('qa.ai.review.stats.total') }}</div>
        </div>
        <div class="stat-cell blocker">
          <div class="stat-num">{{ detail.blockerCount || 0 }}</div>
          <div class="stat-label">{{ $t('qa.ai.review.stats.blocker') }}</div>
        </div>
        <div class="stat-cell major">
          <div class="stat-num">{{ detail.majorCount || 0 }}</div>
          <div class="stat-label">{{ $t('qa.ai.review.stats.major') }}</div>
        </div>
        <div class="stat-cell minor">
          <div class="stat-num">{{ detail.minorCount || 0 }}</div>
          <div class="stat-label">{{ $t('qa.ai.review.stats.minor') }}</div>
        </div>
        <div class="stat-cell open">
          <div class="stat-num">{{ detail.openCount || 0 }}</div>
          <div class="stat-label">{{ $t('qa.ai.review.stats.open') }}</div>
        </div>
      </div>
    </Card>

    <Card v-if="comparison" size="small" variant="borderless" class="rv-card" :title="$t('qa.ai.review.comparison.title')">
      <Space wrap :size="[8, 8]" class="comparison-tags">
        <Tag color="blue">{{ $t('qa.ai.review.comparison.new') }} {{ comparison.newFindings?.length || 0 }}</Tag>
        <Tag color="orange">{{ $t('qa.ai.review.comparison.continuing') }} {{ comparison.continuingFindings?.length || 0 }}</Tag>
        <Tag>{{ $t('qa.ai.review.comparison.notDetected') }} {{ comparison.notDetectedFindings?.length || 0 }}</Tag>
        <span class="comparison-prev">{{ $t('qa.ai.review.comparison.previousReviewNo', { no: comparison.previousReviewNo || detail.previousReviewNo || '-' }) }}</span>
      </Space>
      <div v-if="notDetectedFindings.length" class="not-detected-section">
        <div class="section-subtitle">{{ $t('qa.ai.review.comparison.notDetectedTitle') }}</div>
        <div v-for="f in notDetectedFindings" :key="f.findingId" class="not-detected-item">
          <Space wrap :size="[6, 6]">
            <Tag :color="severityColor(f.severity)">{{ severityText(f.severity) }}</Tag>
            <Tag v-if="f.category">{{ f.category }}</Tag>
            <Tag :color="findingStatusColor(f.status)">{{ findingStatusText(f.status) }}</Tag>
          </Space>
          <div class="not-detected-desc">{{ f.description }}</div>
          <div v-if="f.quote" class="not-detected-quote">“{{ f.quote }}”</div>
        </div>
      </div>
    </Card>

    <Card size="small" variant="borderless" class="rv-card" :title="$t('qa.ai.review.findingsTitle', { count: findings.length })">
      <div v-if="!findings.length" class="findings-empty">{{ $t('qa.ai.review.findingsEmpty') }}</div>
      <ReviewFindingCard
        v-for="f in findings"
        :key="f.findingId"
        :finding="f"
        :handling="handlingId === f.findingId"
        :disabled="!!handlingId || !!readonly"
        :readonly="!!readonly"
        :round-tag="roundTagOf(f)"
        @locate="handleLocate"
        @adopt="handleAdopt"
        @save-finding="handleSaveFinding"
      />
    </Card>

    <Card v-if="hasSnapshot" size="small" variant="borderless" class="rv-card" :title="$t('qa.ai.review.snapshot.title')">
      <Collapse :bordered="false">
        <CollapsePanel key="snapshot">
          <template #header>{{ $t('qa.ai.review.snapshot.expand') }}</template>
          <div v-if="snapshot.capturedAt" class="snapshot-meta">
            {{ $t('qa.ai.review.snapshot.capturedAt') }}{{ formatTime(snapshot.capturedAt) }}
          </div>
          <div v-if="snapshotReq" class="snapshot-block">
            <div class="snapshot-label">{{ $t('qa.ai.review.snapshot.requirement') }}</div>
            <div class="snapshot-req">
              <span v-if="snapshotReq.reqCode" class="snapshot-code">{{ snapshotReq.reqCode }}</span>
              <span class="snapshot-title">{{ snapshotReq.title }}</span>
            </div>
            <Space wrap :size="[12, 4]" class="snapshot-attrs">
              <span v-if="snapshotReq.priority">{{ $t('qa.ai.review.snapshot.priority') }}：{{ snapshotReq.priority }}</span>
              <span v-if="snapshotReq.version != null">{{ $t('qa.ai.review.snapshot.version') }}：{{ snapshotReq.version }}</span>
            </Space>
            <div v-if="plainDescription" class="snapshot-desc">{{ plainDescription }}</div>
          </div>
          <div class="snapshot-block">
            <div class="snapshot-label">{{ $t('qa.ai.review.snapshot.related') }}</div>
            <div v-if="!related.length" class="snapshot-empty">{{ $t('qa.ai.review.snapshot.noRelated') }}</div>
            <ul v-else class="snapshot-list">
              <li v-for="r in related" :key="`${r.id}-${r.reqCode}`">
                <span v-if="r.relation" class="snapshot-relation">{{ r.relation }}</span>
                <span v-if="r.reqCode" class="snapshot-code">{{ r.reqCode }}</span>
                {{ r.title }}
              </li>
            </ul>
          </div>
          <div class="snapshot-block">
            <div class="snapshot-label">{{ $t('qa.ai.review.snapshot.knowledge') }}</div>
            <div v-if="!knowledge.length" class="snapshot-empty">{{ $t('qa.ai.review.snapshot.noKnowledge') }}</div>
            <ul v-else class="snapshot-list">
              <li v-for="(k, idx) in knowledge" :key="k.chunkId || idx">
                <div class="snapshot-knowledge-title">
                  {{ k.title || '-' }}
                  <span v-if="k.docType" class="snapshot-doc-type">{{ k.docType }}</span>
                </div>
                <div v-if="k.chunkText" class="snapshot-chunk">{{ k.chunkText }}</div>
              </li>
            </ul>
          </div>
        </CollapsePanel>
      </Collapse>
    </Card>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';
import { Alert, Button, Card, Collapse, CollapsePanel, Space, Tag } from 'antdv-next';
import ReviewFindingCard from './ReviewFindingCard.vue';
import type {
  RequirementReviewDetail,
  RequirementReviewFinding,
  RequirementReviewFindingStatus,
  RequirementReviewInputSnapshot,
} from '@/api/MyApi/aiRequirementReview';
import {
  reviewStatusColor,
  reviewStatusText,
  severityColor,
  severityText,
  findingStatusColor,
  findingStatusText,
} from './constants';

const props = defineProps<{
  detail: RequirementReviewDetail;
  handlingId?: string | null;
  streaming?: boolean;
  readonly?: boolean;
}>();

const emit = defineEmits<{
  locate: [finding: RequirementReviewFinding];
  adopt: [finding: RequirementReviewFinding];
  'save-finding': [finding: RequirementReviewFinding, status: RequirementReviewFindingStatus, answer?: string];
  're-review': [];
}>();

const { t } = useI18n();

const findings = computed<RequirementReviewFinding[]>(() =>
  Array.isArray(props.detail.findings) ? props.detail.findings : [],
);
const totalCount = computed(() => props.detail.totalCount ?? findings.value.length);
const comparison = computed(() => props.detail.comparison || null);
const notDetectedFindings = computed<RequirementReviewFinding[]>(() =>
  Array.isArray(comparison.value?.notDetectedFindings) ? comparison.value!.notDetectedFindings! : [],
);

const snapshot = computed<RequirementReviewInputSnapshot>(() => props.detail.inputSnapshot || {});
const snapshotReq = computed(() => snapshot.value.requirement || null);
const related = computed(() => (Array.isArray(snapshot.value.relatedRequirements) ? snapshot.value.relatedRequirements : []));
const knowledge = computed(() => (Array.isArray(snapshot.value.knowledge) ? snapshot.value.knowledge : []));
const hasSnapshot = computed(() => !!(
  snapshotReq.value || related.value.length || knowledge.value.length || snapshot.value.capturedAt
));
const plainDescription = computed(() => {
  const html = snapshotReq.value?.description || '';
  return String(html)
    .replace(/<[^>]+>/g, ' ')
    .replace(/&nbsp;/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
});

function roundTagOf(f: RequirementReviewFinding) {
  if (!comparison.value) return null;
  return f.previousFindingId
    ? { color: 'orange', label: t('qa.ai.review.comparison.continuing') }
    : { color: 'blue', label: t('qa.ai.review.comparison.new') };
}

function formatTime(value?: string) {
  if (!value) return '';
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

function handleLocate(f: RequirementReviewFinding) {
  emit('locate', f);
}

function handleAdopt(f: RequirementReviewFinding) {
  emit('adopt', f);
}

function handleSaveFinding(f: RequirementReviewFinding, status: RequirementReviewFindingStatus, answer?: string) {
  emit('save-finding', f, status, answer);
}
</script>

<style scoped>
.result-area { padding: 0 2px; }
.rv-banner { margin-bottom: 10px; }
.rv-card + .rv-card { margin-top: 10px; }
.result-meta { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 12px; }
.meta-text { font-size: 12px; color: var(--ant-color-text-tertiary); }
.stat-grid { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 10px; }
.stat-cell { padding: 10px 8px; border-radius: 6px; background: var(--ant-color-fill-quaternary); text-align: center; }
.stat-num { font-size: 24px; line-height: 1.2; font-weight: 700; color: var(--ant-color-text); }
.stat-label { margin-top: 4px; font-size: 12px; color: var(--ant-color-text-tertiary); }
.stat-cell.blocker .stat-num { color: rgb(var(--red-6)); }
.stat-cell.major .stat-num { color: rgb(var(--orange-6)); }
.stat-cell.minor .stat-num { color: rgb(var(--blue-6)); }
.comparison-tags { align-items: center; }
.comparison-prev { font-size: 12px; color: var(--ant-color-text-tertiary); }
.not-detected-section { margin-top: 12px; padding-top: 10px; border-top: 1px dashed var(--ant-color-border-secondary); }
.section-subtitle { font-size: 13px; font-weight: 600; color: var(--ant-color-text); margin-bottom: 8px; }
.not-detected-item { padding: 8px 0; border-bottom: 1px solid var(--ant-color-fill-quaternary); }
.not-detected-item:last-child { border-bottom: none; padding-bottom: 0; }
.not-detected-desc { margin-top: 4px; font-size: 13px; line-height: 1.6; color: var(--ant-color-text); }
.not-detected-quote { margin-top: 2px; font-size: 12px; font-style: italic; color: var(--ant-color-text-tertiary); word-break: break-word; }
.findings-empty { padding: 18px 0; text-align: center; font-size: 13px; color: var(--ant-color-text-tertiary); }
.snapshot-meta { font-size: 12px; color: var(--ant-color-text-tertiary); margin-bottom: 8px; }
.snapshot-block + .snapshot-block { margin-top: 12px; }
.snapshot-label { font-size: 12px; font-weight: 600; color: var(--ant-color-text-secondary); margin-bottom: 4px; }
.snapshot-req { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.snapshot-code { font-size: 12px; color: var(--ant-color-text-tertiary); }
.snapshot-title { font-size: 13px; font-weight: 600; color: var(--ant-color-text); }
.snapshot-attrs { margin-top: 4px; font-size: 12px; color: var(--ant-color-text-secondary); }
.snapshot-desc { margin-top: 4px; font-size: 12px; line-height: 1.6; color: var(--ant-color-text-secondary); white-space: pre-wrap; word-break: break-word; max-height: 160px; overflow-y: auto; }
.snapshot-empty { font-size: 12px; color: var(--ant-color-text-tertiary); }
.snapshot-list { margin: 0; padding-left: 18px; font-size: 12px; line-height: 1.7; color: var(--ant-color-text-secondary); }
.snapshot-relation { margin-right: 4px; padding: 0 4px; border-radius: 2px; background: var(--ant-color-fill-quaternary); color: var(--ant-color-text-tertiary); }
.snapshot-knowledge-title { color: var(--ant-color-text); }
.snapshot-doc-type { margin-left: 6px; font-size: 11px; color: var(--ant-color-text-tertiary); }
.snapshot-chunk { color: var(--ant-color-text-secondary); white-space: pre-wrap; word-break: break-word; }
@media (max-width: 720px) {
  .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
