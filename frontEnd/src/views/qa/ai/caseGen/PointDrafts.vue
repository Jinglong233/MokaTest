<template>
  <div class="point-drafts">
    <aside v-if="allPoints.length" class="pd-points-card">
      <div class="pd-points-head">
        <span class="pd-points-label">{{ $t('qa.ai.caseGen.testPoints') }}</span>
        <span class="pd-points-hint">{{ $t('qa.ai.caseGen.testPointsFilterHint') }}</span>
      </div>
      <div class="pd-points-list" role="tablist">
        <button
          type="button"
          class="pd-point-card"
          :class="{ active: !activePoint }"
          @click="$emit('select-point', null)"
        >
          <span class="pd-point-icon pd-point-all-icon"><IconFile /></span>
          <span class="pd-point-body">
            <span class="pd-point-title">{{ $t('qa.ai.caseGen.allPoints') }}</span>
            <span class="pd-point-meta">
              <span class="pd-point-status">{{ $t('qa.ai.caseGen.draftsCount', { count: totalAllDrafts }) }}</span>
            </span>
          </span>
        </button>
        <button
          v-for="point in allPoints"
          :key="point.tpId"
          type="button"
          class="pd-point-card"
          :class="[`st-${pointStatus(point).toLowerCase()}`, { active: activePoint?.tpId === point.tpId }]"
          :title="filterTitle(point)"
          @click="$emit('select-point', point)"
        >
          <span class="pd-point-icon">
            <IconCheckCircle v-if="pointStatus(point) === 'READY'" />
            <IconLoading v-else-if="pointStatus(point) === 'GENERATING'" spin />
            <IconCloseCircle v-else-if="pointStatus(point) === 'FAILED'" />
            <IconMinus v-else />
          </span>
          <span class="pd-point-body">
            <span class="pd-point-title">{{ point.title }}</span>
            <span class="pd-point-meta">
              <span class="pd-point-status">{{ pointStatusText(point) }}</span>
              <span v-if="draftCounts?.[point.tpId]" class="pd-point-draft-count">{{ $t('qa.ai.common.items', { count: draftCounts[point.tpId] }) }}</span>
            </span>
          </span>
          <span v-if="pointStatus(point) === 'FAILED'" class="pd-point-warn">!</span>
        </button>
      </div>
      <div v-if="activePoint?.caseError" class="pd-point-error">
        <IconExclamationCircle />
        <span class="pd-point-error-label">{{ $t('qa.ai.caseGen.pointStatus.failed') }}</span>
        <span>{{ activePoint.caseError }}</span>
      </div>
    </aside>

    <section class="pd-cases-card">
      <div class="pd-toolbar">
        <div class="pd-toolbar-title">
          <span class="pd-title">{{ headerTitle }}</span>
          <span class="pd-summary">{{ $t('qa.ai.caseGen.draftsCount', { count: filteredDrafts.length }) }}</span>
        </div>
        <div class="pd-head-actions">
          <RadioGroup v-model:value="adoptFilter" size="small">
            <RadioButton value="all">{{ $t('qa.ai.caseGen.filterAll') }}</RadioButton>
            <RadioButton value="adopted">{{ $t('qa.ai.caseGen.filterAdopted') }}</RadioButton>
            <RadioButton value="unadopted">{{ $t('qa.ai.caseGen.filterUnadopted') }}</RadioButton>
          </RadioGroup>
          <Button
            v-if="activePoint && activePoint.included !== false && status !== 'CASES_GENERATING' && !streaming"
            size="small"
            :disabled="busy || status === 'COMPLETED'"
            @click="$emit('regenerate-point', activePoint)"
          >
            <template #icon><IconRefresh /></template>
            {{ $t('qa.ai.caseGen.regeneratePoint') }}
          </Button>
        </div>
      </div>

      <div ref="scrollRef" class="pd-scroll">
        <div v-if="streaming" class="pd-stream-state">
          <IconLoading spin />
          <span>{{ streamingTitle ? $t('qa.ai.caseGen.streamingPoint', { title: streamingTitle }) : $t('qa.ai.caseGen.generatingCases') }}</span>
          <span v-if="visibleStreaming.length" class="pd-stream-count">{{ $t('qa.ai.caseGen.draftsCount', { count: visibleStreaming.length }) }}</span>
        </div>
        <div v-if="hasRows" class="pd-list">
          <template v-if="streaming">
            <div v-for="(d, i) in visibleStreaming" :key="'s' + (d.draftId || i)" class="pd-stream-row">
              <CaseDraftCard :draft="d" mode="streaming" :source-title="sourceTitleOf(d)" />
            </div>
          </template>
          <CaseDraftCard
            v-for="(d, i) in pagedDrafts"
            :key="d.draftId || i"
            :draft="d"
            :mode="readonly ? 'adopted' : 'review'"
            :source-title="sourceTitleOf(d)"
            @delete="$emit('delete', d)"
            @edited="$emit('edited', d)"
            @open-case="$emit('open-case', $event)"
          />
        </div>
        <div v-else-if="!streaming" class="pd-empty">
          {{ emptyText }}
        </div>
      </div>

      <div v-if="filteredDrafts.length" class="pd-pager">
        <span class="pd-pager-total">{{ $t('qa.ai.caseGen.draftsCount', { count: filteredDrafts.length }) }}</span>
        <Pagination
          v-model:current="currentPage"
          v-model:page-size="pageSize"
          :total="filteredDrafts.length"
          :page-size-options="[10, 20, 50]"
          show-size-changer
          size="small"
        />
      </div>

      <div v-if="status === 'CASES_PENDING_REVIEW'" class="pd-footer">
        <div class="pd-footer-left">
          <Checkbox
            :checked="allSelected"
            :indeterminate="someSelected && !allSelected"
            :disabled="busy || !selectableDrafts.length"
            @change="onToggleAll"
          >{{ $t('qa.ai.common.selectAll') }}</Checkbox>
          <span class="pd-selected">{{ $t('qa.ai.caseGen.selectedCount', { count: selectedCount }) }}</span>
        </div>
        <div class="pd-footer-actions">
          <Button
            v-if="hasUnfinishedPoints"
            type="text"
            size="small"
            :disabled="busy"
            @click="$emit('start-cases')"
          >
            {{ $t('qa.ai.caseGen.continueCases') }}
          </Button>
          <Button
            v-if="selectedCount > 0 && selectedCount < selectableDrafts.length"
            type="text"
            size="small"
            :disabled="busy || !selectableDrafts.length || !canAdopt"
            :title="canAdopt ? '' : $t('qa.ai.caseGen.adoptNoPermission')"
            @click="$emit('adopt-all')"
          >
            {{ $t('qa.ai.caseGen.adoptAll') }}
          </Button>
          <Button
            type="primary"
            size="small"
            :loading="adopting"
            :disabled="primaryAdoptDisabled"
            :title="canAdopt ? '' : $t('qa.ai.caseGen.adoptNoPermission')"
            @click="onPrimaryAdopt"
          >
            {{ selectedCount > 0 ? $t('qa.ai.caseGen.adoptSelected') : $t('qa.ai.caseGen.adoptAll') }}
          </Button>
        </div>
      </div>
      <div v-else-if="status === 'POINTS_CONFIRMED'" class="pd-footer">
        <span class="pd-footer-hint">{{ $t('qa.ai.caseGen.confirmedPointsHint') }}</span>
        <Button
          type="primary"
          size="small"
          :loading="streaming"
          :disabled="busy"
          @click="$emit('start-cases')"
        >
          {{ $t('qa.ai.caseGen.startCases') }}
        </Button>
      </div>
    </section>
  </div>
</template>

<script lang="ts">
export default { name: 'PointDrafts' };
</script>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { Button, Checkbox, Pagination, RadioButton, RadioGroup } from 'antdv-next';
import {
  IconCheckCircle,
  IconCloseCircle,
  IconExclamationCircle,
  IconFile,
  IconLoading,
  IconMinus,
  IconRefresh,
} from '@/ui/icons';
import CaseDraftCard from '../cards/CaseDraftCard.vue';

const { t } = useI18n();

const props = withDefaults(defineProps<{
  drafts: any[];
  allPoints?: any[];
  activePoint?: any;
  draftCounts?: Record<string, number>;
  streamingDrafts?: any[];
  streaming?: boolean;
  streamingTitle?: string;
  status?: string;
  busy?: boolean;
  adopting?: boolean;
  canAdopt?: boolean;
}>(), {
  allPoints: () => [] as any[],
  draftCounts: () => ({}),
  streamingDrafts: () => [] as any[],
  streaming: false,
  streamingTitle: '',
  status: '',
  busy: false,
  adopting: false,
  canAdopt: true,
});
const emit = defineEmits(['edited', 'delete', 'regenerate-point', 'start-cases', 'adopt-selected', 'adopt-all', 'toggle-select-all', 'select-point', 'open-case']);

const headerTitle = computed(() => props.activePoint?.title || t('qa.ai.caseGen.workspaceTitle'));

const readonly = computed(() => props.status !== 'CASES_PENDING_REVIEW');

const adoptFilter = ref<'all' | 'adopted' | 'unadopted'>('all');

const pointDrafts = computed(() => (props.activePoint
  ? props.drafts.filter((d: any) => d.tpId === props.activePoint.tpId)
  : props.drafts));

const filteredDrafts = computed(() => {
  let base = pointDrafts.value;
  if (adoptFilter.value === 'adopted') base = base.filter((d: any) => !!d.adoptedCaseId);
  else if (adoptFilter.value === 'unadopted') base = base.filter((d: any) => !d.adoptedCaseId);
  if (props.activePoint || !props.allPoints.length) return base;
  const order = new Map<string, number>();
  props.allPoints.forEach((p: any, idx: number) => {
    if (p.tpId) order.set(p.tpId, idx);
  });
  return base.slice().sort((a: any, b: any) => {
    const ai = order.has(a.tpId) ? order.get(a.tpId)! : Number.MAX_SAFE_INTEGER;
    const bi = order.has(b.tpId) ? order.get(b.tpId)! : Number.MAX_SAFE_INTEGER;
    return ai - bi;
  });
});

const visibleStreaming = computed(() => {
  let list = props.activePoint
    ? props.streamingDrafts.filter((d: any) => d.tpId === props.activePoint.tpId)
    : props.streamingDrafts;
  if (adoptFilter.value === 'adopted') list = list.filter((d: any) => !!d.adoptedCaseId);
  else if (adoptFilter.value === 'unadopted') list = list.filter((d: any) => !d.adoptedCaseId);
  return [...list].reverse();
});

const currentPage = ref(1);
const pageSize = ref(10);
const totalPages = computed(() => Math.max(1, Math.ceil(filteredDrafts.value.length / pageSize.value)));
const pagedDrafts = computed(() => {
  const page = Math.min(currentPage.value, totalPages.value);
  const start = (page - 1) * pageSize.value;
  return filteredDrafts.value.slice(start, start + pageSize.value);
});

watch(() => [props.activePoint?.tpId, props.status, adoptFilter.value], () => {
  currentPage.value = 1;
});
watch(totalPages, (max) => {
  if (currentPage.value > max) currentPage.value = max;
});
watch([currentPage, pageSize], () => {
  nextTick(() => scrollRef.value?.scrollTo({ top: 0, behavior: 'smooth' }));
});

const hasRows = computed(() => (props.streaming && visibleStreaming.value.length > 0) || filteredDrafts.value.length > 0);

const selectableDrafts = computed(() => props.drafts.filter((d: any) => !d.adoptedCaseId));
const selectedCount = computed(() => selectableDrafts.value.filter((d: any) => d._selected).length);
const allSelected = computed(() => selectableDrafts.value.length > 0 && selectedCount.value === selectableDrafts.value.length);
const someSelected = computed(() => selectedCount.value > 0 && !allSelected.value);

const primaryAdoptDisabled = computed(() => props.busy
  || !props.canAdopt
  || (selectedCount.value === 0 && !selectableDrafts.value.length));

const totalAllDrafts = computed(() => Object.values(props.draftCounts || {}).reduce((sum, n) => sum + Number(n || 0), 0));

const hasUnfinishedPoints = computed(() => props.allPoints.some((p: any) => p.included !== false && !['READY', 'GENERATING'].includes(String(p.caseStatus || 'PENDING').toUpperCase())));

const emptyText = computed(() => {
  if (adoptFilter.value !== 'all' && pointDrafts.value.length > 0 && !filteredDrafts.value.length) return t('qa.ai.caseGen.noMatch');
  if (props.status === 'POINTS_CONFIRMED') return t('qa.ai.caseGen.confirmedPointsReady');
  if (props.status === 'COMPLETED') return t('qa.ai.caseGen.completedEmpty');
  if (props.activePoint) return t('qa.ai.caseGen.draftsHere');
  return t('qa.ai.caseGen.noDrafts');
});

const STATUS_KEY_MAP: Record<string, string> = {
  PENDING: 'qa.ai.caseGen.pointStatus.pending',
  GENERATING: 'qa.ai.caseGen.pointStatus.generating',
  READY: 'qa.ai.caseGen.pointStatus.ready',
  FAILED: 'qa.ai.caseGen.pointStatus.failed',
  SKIPPED: 'qa.ai.caseGen.pointStatus.skipped',
};

function pointStatus(point: any): string {
  return String(point?.caseStatus || 'PENDING').toUpperCase();
}

function pointStatusText(point: any): string {
  const status = pointStatus(point);
  return STATUS_KEY_MAP[status] ? t(STATUS_KEY_MAP[status]) : status;
}

function filterTitle(point: any): string {
  const base = `${point.title} · ${pointStatusText(point)}`;
  return point.caseError ? `${base} · ${point.caseError}` : base;
}

function sourceTitleOf(draft: any) {
  if (props.activePoint) return '';
  return props.allPoints.find((p: any) => p.tpId === draft.tpId)?.title || '';
}

function onToggleAll(e: any) {
  emit('toggle-select-all', !!e?.target?.checked);
}

function onPrimaryAdopt() {
  if (selectedCount.value > 0) emit('adopt-selected');
  else emit('adopt-all');
}

const scrollRef = ref<HTMLElement>();
watch(() => props.streamingDrafts.length, (len) => {
  if (!len || !props.streaming) return;
  nextTick(() => scrollRef.value?.scrollTo({ top: 0, behavior: 'smooth' }));
});
</script>

<style scoped>
.point-drafts { display: flex; gap: 12px; height: 100%; min-height: 0; }

.pd-points-card { width: 272px; flex-shrink: 0; display: flex; flex-direction: column; min-height: 0; background: var(--ant-color-bg-container); border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; box-shadow: var(--ant-box-shadow-tertiary); overflow: hidden; }
.pd-cases-card { flex: 1; min-width: 0; min-height: 0; display: flex; flex-direction: column; background: var(--ant-color-bg-container); border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; box-shadow: var(--ant-box-shadow-tertiary); overflow: hidden; }

.pd-toolbar { flex-shrink: 0; display: flex; align-items: center; flex-wrap: wrap; gap: 10px; padding: 12px 16px 10px; border-bottom: 1px solid var(--ant-color-border-secondary); background: var(--ant-color-bg-container); }
.pd-toolbar-title { display: flex; align-items: center; gap: 10px; min-width: 0; }
.pd-title { font-size: 15px; font-weight: 600; color: var(--ant-color-text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; min-width: 0; }
.pd-summary { flex-shrink: 0; font-size: 12px; line-height: 20px; padding: 0 8px; border-radius: 10px; background: var(--ant-color-primary-bg); color: var(--ant-color-primary); font-weight: 500; }
.pd-head-actions { margin-left: auto; display: flex; align-items: center; justify-content: flex-end; flex-wrap: wrap; gap: 8px; flex-shrink: 0; }

.pd-points-head { display: flex; align-items: center; gap: 8px; flex-shrink: 0; padding: 12px 14px 10px; border-bottom: 1px solid var(--ant-color-border-secondary); }
.pd-points-label { font-size: 13px; font-weight: 600; color: var(--ant-color-text); }
.pd-points-hint { font-size: 12px; color: var(--ant-color-text-tertiary); }
.pd-points-list { flex: 1; min-height: 0; display: flex; flex-direction: column; gap: 8px; overflow-y: auto; padding: 10px; background: var(--ant-color-fill-quaternary); }

.pd-point-card { display: flex; align-items: center; gap: 8px; flex: 0 0 auto; width: 100%; min-height: 52px; padding: 8px 10px; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); box-shadow: var(--ant-box-shadow-tertiary); color: var(--ant-color-text); text-align: left; font-family: inherit; cursor: pointer; transition: border-color 0.15s ease, box-shadow 0.15s ease, background 0.15s ease; }
.pd-point-card:hover { border-color: var(--ant-color-primary-border); box-shadow: var(--ant-box-shadow-secondary, var(--ant-box-shadow-tertiary)); }
.pd-point-card.active { border-color: var(--ant-color-primary-border); background: var(--ant-color-primary-bg); box-shadow: var(--ant-box-shadow-secondary, var(--ant-box-shadow-tertiary)); }
.pd-point-card.st-generating { border-color: var(--ant-color-primary-border); animation: pd-filter-pulse 1.6s ease-in-out infinite; }
.pd-point-card.st-failed { border-color: var(--ant-color-error-border); }
@keyframes pd-filter-pulse { 0%, 100% { box-shadow: var(--ant-box-shadow-tertiary); } 50% { box-shadow: 0 0 0 3px var(--ant-color-primary-bg); } }

.pd-point-icon { display: inline-flex; align-items: center; justify-content: center; width: 24px; height: 24px; flex-shrink: 0; border-radius: 50%; background: var(--ant-color-fill-secondary); color: var(--ant-color-text-quaternary); font-size: 14px; }
.pd-point-all-icon { color: var(--ant-color-primary); background: var(--ant-color-primary-bg); }
.pd-point-card.st-ready .pd-point-icon { color: var(--ant-color-success); background: var(--ant-color-success-bg); }
.pd-point-card.st-generating .pd-point-icon { color: var(--ant-color-primary); background: var(--ant-color-primary-bg); }
.pd-point-card.st-failed .pd-point-icon { color: var(--ant-color-error); background: var(--ant-color-error-bg); }

.pd-point-body { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 3px; }
.pd-point-title { font-size: 13px; font-weight: 500; line-height: 1.35; color: var(--ant-color-text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pd-point-card.active .pd-point-title { color: var(--ant-color-primary); }
.pd-point-meta { display: flex; align-items: center; gap: 6px; font-size: 11px; line-height: 16px; color: var(--ant-color-text-tertiary); min-width: 0; }
.pd-point-status { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pd-point-card.st-ready .pd-point-status { color: var(--ant-color-success); }
.pd-point-card.st-generating .pd-point-status { color: var(--ant-color-primary); }
.pd-point-card.st-failed .pd-point-status { color: var(--ant-color-error); }
.pd-point-draft-count { flex-shrink: 0; color: var(--ant-color-text-tertiary); }
.pd-point-warn { flex-shrink: 0; width: 16px; height: 16px; line-height: 16px; text-align: center; border-radius: 50%; background: var(--ant-color-error); color: var(--ant-color-text-light-solid); font-size: 10px; font-weight: 600; }

.pd-point-error { display: flex; align-items: center; gap: 6px; flex-shrink: 0; padding: 6px 14px; border-top: 1px solid var(--ant-color-error-border); background: var(--ant-color-error-bg); color: var(--ant-color-error); font-size: 12px; }
.pd-point-error-label { font-weight: 500; flex-shrink: 0; }
.pd-point-error span:last-child { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

.pd-scroll { flex: 1; min-height: 0; overflow: auto; background: var(--ant-color-fill-quaternary); }
.pd-stream-state { position: sticky; top: 0; z-index: 2; display: flex; align-items: center; gap: 6px; padding: 9px 16px; background: var(--ant-color-primary-bg); border-bottom: 1px solid var(--ant-color-primary-border); box-shadow: var(--ant-box-shadow-tertiary); font-size: 12px; font-weight: 500; color: var(--ant-color-primary); }
.pd-stream-count { margin-left: auto; font-weight: 400; color: var(--ant-color-primary); opacity: 0.8; }
.pd-list { display: flex; flex-direction: column; gap: 8px; padding: 12px 16px; }
.pd-stream-row { animation: stream-in 0.35s ease; }
@keyframes stream-in { from { opacity: 0; transform: translateY(8px); } to { opacity: 1; transform: none; } }
.pd-empty { text-align: center; color: var(--ant-color-text-tertiary); padding: 64px 0; font-size: 13px; }

.pd-pager { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 8px 16px; background: var(--ant-color-bg-container); border-top: 1px solid var(--ant-color-border-secondary); flex-shrink: 0; flex-wrap: wrap; }
.pd-pager-total { font-size: 12px; color: var(--ant-color-text-tertiary); }

.pd-footer { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 10px 16px; border-top: 1px solid var(--ant-color-border-secondary); background: var(--ant-color-bg-container); box-shadow: 0 -2px 8px rgba(0, 0, 0, 0.04); flex-shrink: 0; flex-wrap: wrap; }
.pd-footer-left { display: flex; align-items: center; gap: 10px; }
.pd-selected { font-size: 12px; color: var(--ant-color-text-tertiary); }
.pd-footer-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.pd-footer-hint { font-size: 12px; color: var(--ant-color-text-tertiary); }
@media (max-width: 1100px) {
  .pd-points-card { width: 232px; }
}
</style>
