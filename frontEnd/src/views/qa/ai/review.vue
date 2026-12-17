<template>
  <div class="review-page" v-if="projectStore.hasProjectSelected">
    <div class="rv-header">
      <Space>
        <Button size="small" @click="goBack">
          <template #icon><IconLeft /></template>
          {{ $t('qa.ai.common.back') }}
        </Button>
        <span class="rv-req-code">{{ reqData?.reqCode }}</span>
        <span class="rv-req-title">{{ reqData?.title }}</span>
      </Space>
      <Space size="small">
        <Button v-if="reqData" size="small" @click="sourceVisible = !sourceVisible">
          <template #icon><IconFile /></template>
          {{ sourceVisible ? $t('qa.ai.review.hideSource') : $t('qa.ai.review.showSource') }}
        </Button>
        <Button v-if="!streaming" type="primary" size="small" :disabled="initializing || !reqId" @click="startReview">
          {{ $t('qa.ai.review.start') }}
        </Button>
        <Popconfirm
          v-else
          :title="$t('qa.ai.review.stopConfirm')"
          :ok-text="$t('qa.ai.common.ok')"
          :cancel-text="$t('qa.common.cancel')"
          :disabled="!activeReviewNo || stopping"
          @confirm="handleStop"
        >
          <Button size="small" danger :loading="stopping" :disabled="!activeReviewNo">
            {{ $t('qa.ai.review.stopReview') }}
          </Button>
        </Popconfirm>
        <Button v-if="detail" size="small" :disabled="streaming || initializing" @click="exportReport">
          <template #icon><IconDownload /></template>
          {{ $t('qa.ai.review.export') }}
        </Button>
        <Button
          v-if="detail"
          size="small"
          danger
          :disabled="deleting"
          :loading="deleting"
          @click="confirmDeleteCurrent"
        >
          <template #icon><IconDelete /></template>
          {{ $t('qa.ai.review.deleteRecord') }}
        </Button>
      </Space>
    </div>

    <div class="rv-body">
      <div class="rv-history-panel">
        <ReviewHistory
          :records="historyRecords"
          :selected-no="selectedReviewNo"
          :busy="streaming"
          :loading="historyLoading"
          @select="handleSelectHistory"
        />
      </div>

      <div class="rv-main">
        <div v-if="streaming" class="rv-streaming-wrap">
          <div class="rv-streaming-panel">
            <div class="rv-streaming-head">
              <Spin />
              <div class="rv-streaming-text">
                <div class="rv-streaming-title">
                  {{ stopping ? $t('qa.ai.review.stopping') : $t('qa.ai.review.running') }}
                </div>
                <div class="rv-streaming-sub">
                  {{ $t('qa.ai.review.stream.waiting') }} · {{ $t('qa.ai.review.stream.elapsed', { time: elapsedText }) }}
                </div>
              </div>
              <Button size="small" danger :loading="stopping" :disabled="!activeReviewNo" @click="handleStop">
                {{ $t('qa.ai.review.stopReview') }}
              </Button>
            </div>
            <details v-if="streamDeltaText" class="rv-stream-process">
              <summary>{{ $t('qa.ai.review.stream.process') }}</summary>
              <pre>{{ streamDeltaText }}</pre>
            </details>
          </div>
        </div>

        <div v-else-if="initializing || detailLoading" class="rv-loading">
          <Spin />
        </div>

        <template v-else-if="detail">
          <div v-if="detail.status === 'COMPLETED'" class="rv-result">
            <ReviewResult
              :detail="detail"
              :handling-id="handlingFindingId"
              :streaming="streaming"
              :readonly="isHistoryRecord"
              @locate="locateFinding"
              @adopt="adoptFinding"
              @save-finding="handleSaveFinding"
              @re-review="startReview"
            />
          </div>
          <div v-else class="rv-result">
            <Alert
              v-if="detail.requirementChanged"
              type="warning"
              show-icon
              class="rv-banner"
              :message="$t('qa.ai.review.requirementChangedBanner')"
            >
              <template #action>
                <Button size="small" type="link" @click="startReview">{{ $t('qa.ai.review.reReview') }}</Button>
              </template>
            </Alert>
            <Card size="small" variant="borderless" class="rv-card">
              <div class="rv-state-head">
                <Tag :color="reviewStatusColor(detail.status)">{{ reviewStatusText(detail.status, detail.statusLabel) }}</Tag>
                <span v-if="detail.createTime" class="rv-state-time">{{ detail.createTime }}</span>
              </div>
              <div class="rv-state-hint">
                <template v-if="detail.status === 'FAILED'">{{ $t('qa.ai.review.failureHint') }}</template>
                <template v-else-if="detail.status === 'STOPPED'">{{ $t('qa.ai.review.stoppedHint') }}</template>
                <template v-else>{{ $t('qa.ai.review.running') }}</template>
              </div>
              <Alert
                v-if="detail.status === 'FAILED' && detail.lastError"
                type="error"
                show-icon
                class="rv-state-error"
                :message="detail.lastError"
              />
              <div class="rv-state-actions">
                <Button type="primary" size="small" @click="startReview">{{ $t('qa.ai.review.start') }}</Button>
              </div>
            </Card>
          </div>
        </template>

        <Empty v-else :description="$t('qa.ai.review.emptyHint')">
          <Button type="primary" @click="startReview">{{ $t('qa.ai.review.start') }}</Button>
        </Empty>
      </div>

      <transition name="slide">
        <div v-show="sourceVisible" class="rv-source-panel">
          <RequirementSource
            ref="sourceRef"
            :title="reqData?.title"
            :html="reqData?.description"
            :saving="sourceSaving"
            @save="handleSaveSource"
          />
        </div>
      </transition>
    </div>
  </div>
  <NoProjectPlaceholder v-else />
</template>

<script lang="ts">
export default { name: 'AiReview' };
</script>

<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, nextTick, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { App, Alert, Button, Card, Empty, Popconfirm, Space, Spin, Tag } from 'antdv-next';
import { IconLeft, IconDownload, IconDelete, IconFile } from '@/ui/icons';
import NoProjectPlaceholder from '@/components/no-project-placeholder/index.vue';
import { useProjectStore } from '@/store';
import { getRequirementDetail, updateRequirement } from '@/api/MyApi/qa';
import {
  streamRequirementReview,
  reconnectRequirementReviewStream,
  stopRequirementReview,
  listRequirementReviewRecords,
  getRequirementReviewDetail,
  saveRequirementReviewFindings,
  deleteRequirementReviewRecord,
} from '@/api/MyApi/aiRequirementReview';
import type {
  RequirementReviewDetail,
  RequirementReviewFinding,
  RequirementReviewFindingStatus,
  RequirementReviewFindingUpdate,
  RequirementReviewStreamCallbacks,
  RequirementReviewSummary,
} from '@/api/MyApi/aiRequirementReview';
import ReviewResult from './review/ReviewResult.vue';
import ReviewHistory from './review/ReviewHistory.vue';
import RequirementSource from './review/RequirementSource.vue';
import {
  reviewStatusColor,
  reviewStatusText,
  severityText,
  fieldText,
  findingStatusText,
  suggestionText,
} from './review/constants';

const route = useRoute();
const router = useRouter();
const projectStore = useProjectStore();
const { t } = useI18n();
const { message, modal } = App.useApp();

const reqId = computed(() => {
  const n = Number(route.query.reqId);
  return Number.isNaN(n) ? 0 : n;
});
const reqData = ref<any>(null);
const historyRecords = ref<RequirementReviewSummary[]>([]);
const historyLoading = ref(false);
const detail = ref<RequirementReviewDetail | null>(null);
const detailLoading = ref(false);
const initializing = ref(true);
const selectedReviewNo = ref('');
const streamReviewNo = ref('');
const activeReviewNo = computed(() => streamReviewNo.value || selectedReviewNo.value);
const latestReviewNo = computed(() => historyRecords.value[0]?.reviewNo || '');
const isHistoryRecord = computed(() => !!detail.value?.reviewNo && detail.value.reviewNo !== latestReviewNo.value);
const streaming = ref(false);
const stopping = ref(false);
const deleting = ref(false);
const handlingFindingId = ref<string | null>(null);
const streamDeltaText = ref('');
const elapsedSeconds = ref(0);

const sourceRef = ref<any>();
const sourceVisible = ref(false);
const sourceSaving = ref(false);

let abortCtrl: AbortController | null = null;
let streamSeq = 0;
let detailSeq = 0;
let streamStartAt = 0;
let elapsedTimer: number | undefined;
let stopFallbackTimer: number | undefined;

const elapsedText = computed(() => {
  const m = Math.floor(elapsedSeconds.value / 60);
  const s = elapsedSeconds.value % 60;
  return `${m}:${String(s).padStart(2, '0')}`;
});

function goBack() {
  const from = route.query.from as string;
  router.push({ name: from || 'Requirement' });
}

function clearElapsedTimer() {
  if (elapsedTimer) {
    window.clearInterval(elapsedTimer);
    elapsedTimer = undefined;
  }
}

function clearStopFallback() {
  if (stopFallbackTimer) {
    window.clearTimeout(stopFallbackTimer);
    stopFallbackTimer = undefined;
  }
}

function startElapsed() {
  clearElapsedTimer();
  streamStartAt = Date.now();
  elapsedSeconds.value = 0;
  elapsedTimer = window.setInterval(() => {
    elapsedSeconds.value = Math.floor((Date.now() - streamStartAt) / 1000);
  }, 1000);
}

function resetStreamRuntime() {
  streaming.value = false;
  stopping.value = false;
  clearElapsedTimer();
  clearStopFallback();
  abortCtrl = null;
  streamReviewNo.value = '';
  streamDeltaText.value = '';
}

function abortStreamConnection() {
  streamSeq++;
  if (abortCtrl) {
    abortCtrl.abort();
    abortCtrl = null;
  }
  resetStreamRuntime();
}

function settleStreamRuntime() {
  streamSeq++;
  resetStreamRuntime();
}

function applyDetail(d: RequirementReviewDetail | null) {
  detail.value = d;
  if (d?.reviewNo) selectedReviewNo.value = d.reviewNo;
}

// ==================== 数据加载 ====================

async function loadRequirement() {
  const id = reqId.value;
  if (!id) return;
  try {
    const res: any = await getRequirementDetail(id);
    if (reqId.value !== id) return;
    reqData.value = res?.data || null;
  } catch {
    if (reqId.value === id) reqData.value = null;
  }
}

async function fetchHistory(silent = false): Promise<RequirementReviewSummary[]> {
  if (!reqId.value) return historyRecords.value;
  if (!silent) historyLoading.value = true;
  try {
    const res: any = await listRequirementReviewRecords(reqId.value);
    const list: RequirementReviewSummary[] = Array.isArray(res?.data) ? res.data : [];
    historyRecords.value = list;
    return list;
  } catch {
    return historyRecords.value;
  } finally {
    if (!silent) historyLoading.value = false;
  }
}

function refreshHistorySilently() {
  return fetchHistory(true);
}

async function fetchDetail(no: string): Promise<RequirementReviewDetail | null> {
  try {
    const res: any = await getRequirementReviewDetail(no);
    return res?.data || null;
  } catch {
    return null;
  }
}

async function openRecord(no: string) {
  if (!no || streaming.value) return;
  selectedReviewNo.value = no;
  detailLoading.value = true;
  const seq = ++detailSeq;
  const d = await fetchDetail(no);
  if (seq !== detailSeq || selectedReviewNo.value !== no || streaming.value) return;
  detailLoading.value = false;
  if (!d) {
    detail.value = null;
    return;
  }
  detail.value = d;
  if (d.status === 'RUNNING' && d.activeStream) {
    startReconnect(d.reviewNo || no);
  }
}

function handleSelectHistory(no: string) {
  if (!no || streaming.value) return;
  if (no === selectedReviewNo.value && detail.value?.reviewNo === no) return;
  void openRecord(no);
}

async function reloadAfterStreamEnd(targetNo?: string) {
  const list = await fetchHistory(true);
  let no = targetNo || '';
  if (no && !list.some((r) => r.reviewNo === no)) no = '';
  if (!no) no = list[0]?.reviewNo || '';
  if (no) {
    await openRecord(no);
  } else {
    detailSeq++;
    detailLoading.value = false;
    detail.value = null;
    selectedReviewNo.value = '';
  }
}

// ==================== 评审流 ====================

function buildStreamCallbacks(seq: number): RequirementReviewStreamCallbacks {
  return {
    onRecord: (no: string) => {
      if (seq !== streamSeq || !no) return;
      streamReviewNo.value = no;
      selectedReviewNo.value = no;
      void refreshHistorySilently();
    },
    onStage: (_stage: string) => {
      if (seq !== streamSeq) return;
    },
    onDelta: (text: string) => {
      if (seq !== streamSeq) return;
      streamDeltaText.value += text;
    },
    onResult: (d: RequirementReviewDetail) => {
      if (seq !== streamSeq) return;
      handleStreamResult(d);
    },
    onError: (msg: string) => {
      if (seq !== streamSeq) return;
      void handleStreamError(msg);
    },
    onStopped: () => {
      if (seq !== streamSeq) return;
      void handleStreamStopped();
    },
  };
}

function handleStreamResult(d: RequirementReviewDetail) {
  settleStreamRuntime();
  if (!d) return;
  applyDetail(d);
  void refreshHistorySilently();
}

async function handleStreamError(msg: string) {
  const targetNo = streamReviewNo.value || selectedReviewNo.value;
  settleStreamRuntime();
  message.error(t('qa.ai.review.failed', { msg: msg || t('qa.ai.review.unknownError') }));
  await reloadAfterStreamEnd(targetNo);
}

async function handleStreamStopped() {
  const targetNo = streamReviewNo.value || selectedReviewNo.value;
  settleStreamRuntime();
  message.info(t('qa.ai.review.stoppedToast'));
  await reloadAfterStreamEnd(targetNo);
}

function startReview() {
  if (!reqId.value || streaming.value || initializing.value) return;
  abortStreamConnection();
  detailSeq++;
  detailLoading.value = false;
  detail.value = null;
  selectedReviewNo.value = '';
  handlingFindingId.value = null;
  streaming.value = true;
  stopping.value = false;
  startElapsed();
  const seq = ++streamSeq;
  abortCtrl = new AbortController();
  streamRequirementReview(reqId.value, buildStreamCallbacks(seq), abortCtrl.signal);
}

function startReconnect(no: string) {
  if (!no) return;
  abortStreamConnection();
  streamReviewNo.value = no;
  selectedReviewNo.value = no;
  streaming.value = true;
  stopping.value = false;
  startElapsed();
  const seq = ++streamSeq;
  abortCtrl = new AbortController();
  reconnectRequirementReviewStream(no, buildStreamCallbacks(seq), abortCtrl.signal);
}

async function handleStop() {
  const no = activeReviewNo.value;
  if (!no || stopping.value) return;
  stopping.value = true;
  const seqAtStop = streamSeq;
  try {
    await stopRequirementReview(no);
    clearStopFallback();
    stopFallbackTimer = window.setTimeout(async () => {
      stopFallbackTimer = undefined;
      if (seqAtStop !== streamSeq || !streaming.value) return;
      const d = await fetchDetail(no);
      if (seqAtStop !== streamSeq) return;
      if (d && (d.status !== 'RUNNING' || !d.activeStream)) {
        abortStreamConnection();
        applyDetail(d);
        message.info(t('qa.ai.review.stoppedToast'));
        void refreshHistorySilently();
      } else {
        stopping.value = false;
      }
    }, 5000);
  } catch {
    stopping.value = false;
  }
}

// ==================== 问题处理与原文编辑 ====================

async function persistFinding(
  f: RequirementReviewFinding,
  status: RequirementReviewFindingStatus,
  answer?: string,
): Promise<boolean> {
  const no = detail.value?.reviewNo;
  if (!no || handlingFindingId.value || isHistoryRecord.value) return false;
  handlingFindingId.value = f.findingId;
  try {
    const update: RequirementReviewFindingUpdate = { findingId: f.findingId, status };
    if (status !== 'OPEN') update.confirmAnswer = answer ?? '';
    const res: any = await saveRequirementReviewFindings(no, [update]);
    if (res?.data && detail.value?.reviewNo === no) detail.value = res.data;
    void refreshHistorySilently();
    return true;
  } catch {
    return false;
  } finally {
    if (handlingFindingId.value === f.findingId) handlingFindingId.value = null;
  }
}

async function handleSaveFinding(
  f: RequirementReviewFinding,
  status: RequirementReviewFindingStatus,
  answer?: string,
) {
  const ok = await persistFinding(f, status, answer);
  if (ok) message.success(t('qa.ai.review.finding.handleSuccess'));
}

async function adoptFinding(f: RequirementReviewFinding) {
  if (!f.suggestedText || isHistoryRecord.value) return;
  const applied = sourceRef.value?.fillRewrite(f.field, f.suggestedText, f.quote);
  sourceVisible.value = true;
  if (!applied) return;
  if (f.status === 'ADOPTED') {
    message.success(t('qa.ai.review.finding.adoptedBackfill'));
    return;
  }
  const ok = await persistFinding(f, 'ADOPTED', f.confirmAnswer ?? '');
  if (ok) message.success(t('qa.ai.review.finding.adoptedBackfill'));
}

function locateFinding(f: RequirementReviewFinding) {
  if (!f.quote) return;
  sourceVisible.value = true;
  nextTick(() => sourceRef.value?.locateQuote(f.quote));
}

async function handleSaveSource(payload: { title: string; description: string }) {
  if (!reqData.value) return;
  sourceSaving.value = true;
  try {
    await updateRequirement({ ...reqData.value, title: payload.title, description: payload.description });
    reqData.value.title = payload.title;
    reqData.value.description = payload.description;
    sourceRef.value?.exitEdit();
    message.success(t('qa.ai.review.sourceSaved'));
    void refreshHistorySilently();
    if (!streaming.value && selectedReviewNo.value) {
      const no = selectedReviewNo.value;
      const d = await fetchDetail(no);
      if (d && !streaming.value && selectedReviewNo.value === no && detail.value?.reviewNo === no) detail.value = d;
    }
  } catch {
    message.error(t('qa.ai.review.saveFailed'));
  } finally {
    sourceSaving.value = false;
  }
}

// ==================== 删除记录 ====================

async function handleDeleteRecord(record: RequirementReviewSummary) {
  if (!record?.reviewNo || deleting.value) return;
  deleting.value = true;
  try {
    const deletingActiveStream = streaming.value && record.reviewNo === activeReviewNo.value;
    await deleteRequirementReviewRecord(record.reviewNo);
    if (deletingActiveStream) abortStreamConnection();
    message.success(t('qa.ai.review.deleteSuccess'));
    if (selectedReviewNo.value === record.reviewNo) {
      detail.value = null;
      selectedReviewNo.value = '';
    }
    const list = await fetchHistory(true);
    if (!selectedReviewNo.value) {
      const latest = list[0];
      if (latest) await openRecord(latest.reviewNo);
      else {
        detail.value = null;
        detailLoading.value = false;
      }
    }
  } catch {
  } finally {
    deleting.value = false;
  }
}

function confirmDeleteCurrent() {
  if (!detail.value) return;
  const target: RequirementReviewSummary = {
    reviewNo: detail.value.reviewNo,
    requirementId: detail.value.requirementId,
    status: detail.value.status,
    createTime: detail.value.createTime,
  };
  modal.confirm({
    title: t('qa.ai.review.deleteConfirmTitle'),
    content: t('qa.ai.review.deleteConfirmContent'),
    okText: t('qa.common.delete'),
    okButtonProps: { danger: true },
    cancelText: t('qa.common.cancel'),
    onOk: () => handleDeleteRecord(target),
  });
}

// ==================== 导出报告 ====================

function exportReport() {
  const d = detail.value;
  if (!d) return;
  const req = reqData.value || {};
  const esc = (s: any) => (s == null ? '' : String(s)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;'));
  const findings = Array.isArray(d.findings) ? d.findings : [];
  const renderFinding = (f: RequirementReviewFinding) => {
    const lines: string[] = [];
    lines.push(`<div class="f-head"><span class="sev">${esc(severityText(f.severity))}</span><span class="muted">${esc(f.category || '')} · ${esc(fieldText(f.field))} · ${esc(suggestionText(f.suggestionType))} · ${esc(findingStatusText(f.status))}</span></div>`);
    if (f.quote) lines.push(`<div class="quote">“${esc(f.quote)}”</div>`);
    lines.push(`<div><b>${esc(t('qa.ai.review.finding.issueLabel'))}：</b>${esc(f.description)}</div>`);
    if (f.risk) lines.push(`<div><b>${esc(t('qa.ai.review.finding.riskLabel'))}：</b>${esc(f.risk)}</div>`);
    if (f.suggestionType === 'REWRITE' && f.suggestedText) {
      lines.push(`<div><b>${esc(t('qa.ai.review.finding.suggestionLabel'))}：</b><pre>${esc(f.suggestedText)}</pre></div>`);
    }
    if (f.question) lines.push(`<div><b>${esc(t('qa.ai.review.finding.questionLabel'))}：</b>${esc(f.question)}</div>`);
    if (f.confirmAnswer) lines.push(`<div><b>${esc(t('qa.ai.review.finding.answerLabel'))}</b>${esc(f.confirmAnswer)}</div>`);
    if (f.sourceRefs?.length) lines.push(`<div><b>${esc(t('qa.ai.review.finding.refsLabel'))}</b>${esc(f.sourceRefs.join('、'))}</div>`);
    return `<div class="finding">${lines.join('')}</div>`;
  };
  const findingsHtml = findings.length
    ? findings.map(renderFinding).join('')
    : `<p class="muted">${esc(t('qa.ai.review.report.noFindings'))}</p>`;
  const comparison = d.comparison;
  const notDetected = Array.isArray(comparison?.notDetectedFindings) ? comparison!.notDetectedFindings! : [];
  const comparisonHtml = comparison
    ? `<h2>${esc(t('qa.ai.review.comparison.title'))}</h2><p>${esc(t('qa.ai.review.comparison.new'))} ${comparison.newFindings?.length || 0} · ${esc(t('qa.ai.review.comparison.continuing'))} ${comparison.continuingFindings?.length || 0} · ${esc(t('qa.ai.review.comparison.notDetected'))} ${notDetected.length}</p>${notDetected.length ? `<h2>${esc(t('qa.ai.review.report.notDetected'))}</h2>${notDetected.map(renderFinding).join('')}` : ''}`
    : '';
  const now = new Date();
  const fallbackTime = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')} ${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
  const html = `<!DOCTYPE html><html lang="zh"><head><meta charset="utf-8"><title>${esc(t('qa.ai.review.report.title'))} - ${esc(req.title || d.inputSnapshot?.requirement?.title || '')}</title>
<style>*{margin:0;padding:0;box-sizing:border-box}body{font-family:-apple-system,'PingFang SC','Microsoft YaHei',sans-serif;padding:32px;color:#1d2129;max-width:900px;margin:0 auto}h1{font-size:22px;margin-bottom:4px}.meta{font-size:12px;color:#86909c;margin-bottom:20px}.overview{display:flex;gap:16px;margin-bottom:20px;padding:16px;background:#f7f8fa;border-radius:8px}.stat{flex:1;text-align:center}.stat .num{font-size:26px;font-weight:700}.stat .lbl{font-size:12px;color:#86909c;margin-top:2px}.finding{padding:12px 0;border-bottom:1px solid #e5e6eb;font-size:13px;line-height:1.7}.f-head{display:flex;align-items:center;gap:8px;margin-bottom:4px}.sev{color:#fff;background:#4e5969;font-size:11px;padding:1px 8px;border-radius:4px}.muted{font-size:12px;color:#86909c}.quote{margin:4px 0;padding:6px 10px;background:#f7f8fa;border-radius:4px;color:#4e5969;font-style:italic}.finding pre{margin-top:4px;padding:8px 10px;background:#f7f8fa;border-radius:4px;white-space:pre-wrap;word-break:break-word;font-family:inherit}h2{font-size:16px;margin:22px 0 10px;padding-bottom:6px;border-bottom:2px solid #e5e6eb}@media print{body{padding:16px}}</style></head><body>
<h1>${esc(t('qa.ai.review.report.title'))}</h1>
<div class="meta">${esc(req.reqCode || d.inputSnapshot?.requirement?.reqCode || '')} | ${esc(req.title || d.inputSnapshot?.requirement?.title || '')} | ${esc(t('qa.ai.review.report.reviewTime'))}${esc(d.createTime || fallbackTime)} | ${esc(t('qa.ai.review.report.reviewNo'))}${esc(d.reviewNo)}</div>
<div class="overview">
<div class="stat"><div class="num">${d.totalCount ?? findings.length}</div><div class="lbl">${esc(t('qa.ai.review.stats.total'))}</div></div>
<div class="stat"><div class="num" style="color:#f53f3f">${d.blockerCount || 0}</div><div class="lbl">${esc(t('qa.ai.review.stats.blocker'))}</div></div>
<div class="stat"><div class="num" style="color:#ff7d00">${d.majorCount || 0}</div><div class="lbl">${esc(t('qa.ai.review.stats.major'))}</div></div>
<div class="stat"><div class="num" style="color:#165dff">${d.minorCount || 0}</div><div class="lbl">${esc(t('qa.ai.review.stats.minor'))}</div></div>
<div class="stat"><div class="num">${d.openCount || 0}</div><div class="lbl">${esc(t('qa.ai.review.stats.open'))}</div></div>
</div>
<h2>${esc(t('qa.ai.review.report.findings'))}</h2>
${findingsHtml}
${comparisonHtml}
</body></html>`;
  const w = window.open('', '_blank');
  if (!w) {
    message.warning(t('qa.ai.review.allowPopup'));
    return;
  }
  w.document.write(html);
  w.document.close();
  w.onload = () => { setTimeout(() => w.print(), 300); };
}

// ==================== 生命周期 ====================

async function init() {
  const id = reqId.value;
  if (!id) {
    initializing.value = false;
    return;
  }
  initializing.value = true;
  try {
    await loadRequirement();
    if (reqId.value !== id) return;
    const list = await fetchHistory();
    if (reqId.value !== id) return;
    const latest = list[0];
    if (latest?.reviewNo) {
      selectedReviewNo.value = latest.reviewNo;
      const d = await fetchDetail(latest.reviewNo);
      if (reqId.value !== id) return;
      if (d && selectedReviewNo.value === latest.reviewNo) {
        detail.value = d;
        if (d.status === 'RUNNING' && d.activeStream) {
          startReconnect(d.reviewNo || latest.reviewNo);
        }
      }
    }
  } finally {
    if (reqId.value === id) initializing.value = false;
  }
}

function resetForRequirement() {
  abortStreamConnection();
  detailSeq++;
  initializing.value = false;
  detailLoading.value = false;
  deleting.value = false;
  handlingFindingId.value = null;
  sourceSaving.value = false;
  reqData.value = null;
  detail.value = null;
  historyRecords.value = [];
  selectedReviewNo.value = '';
  sourceVisible.value = false;
  sourceRef.value?.exitEdit?.();
}

watch(reqId, (next, prev) => {
  if (!next || next === prev) return;
  resetForRequirement();
  void init();
});

onMounted(() => {
  if (reqId.value) void init();
  else initializing.value = false;
});

onBeforeUnmount(() => {
  detailSeq++;
  abortStreamConnection();
});
</script>

<style scoped>
.review-page {
  position: relative;
  height: var(--page-container-height, calc(100vh - 60px));
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.rv-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-shrink: 0;
  padding: 0 16px;
  min-height: 48px;
  background: var(--ant-color-bg-container);
  border-bottom: 1px solid var(--ant-color-border-secondary);
}
.rv-req-code { font-size: 12px; color: var(--ant-color-text-tertiary); }
.rv-req-title { font-size: 16px; font-weight: 600; color: var(--ant-color-text); }
.rv-body { flex: 1; min-height: 0; display: flex; overflow: hidden; background: var(--ant-color-bg-layout); }
.rv-history-panel {
  width: 260px;
  flex-shrink: 0;
  padding: 8px;
  border-right: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
  overflow-y: auto;
}
.rv-main { flex: 1; min-width: 0; overflow-y: auto; padding: 16px; }
.rv-source-panel {
  width: 50%;
  flex-shrink: 0;
  border-left: 1px solid var(--ant-color-border-secondary);
  overflow-y: auto;
  background: var(--ant-color-bg-container);
}
.rv-result { width: 100%; }
.rv-loading { display: flex; align-items: center; justify-content: center; height: 240px; color: var(--ant-color-text-secondary); }
.rv-streaming-wrap { width: 100%; }
.rv-streaming-panel {
  padding: 20px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  background: var(--ant-color-bg-container);
  box-shadow: var(--ant-box-shadow-tertiary);
}
.rv-streaming-head { display: flex; align-items: center; gap: 12px; }
.rv-streaming-text { flex: 1; min-width: 0; }
.rv-streaming-title { font-size: 14px; font-weight: 600; color: var(--ant-color-text); }
.rv-streaming-sub { margin-top: 2px; font-size: 12px; color: var(--ant-color-text-tertiary); }
.rv-stream-process { margin-top: 16px; }
.rv-stream-process summary { cursor: pointer; font-size: 12px; color: var(--ant-color-text-secondary); user-select: none; }
.rv-stream-process pre {
  margin: 8px 0 0;
  padding: 10px 12px;
  max-height: 260px;
  overflow: auto;
  border-radius: 6px;
  background: var(--ant-color-fill-quaternary);
  font-size: 12px;
  line-height: 1.5;
  white-space: pre-wrap;
  word-break: break-word;
  color: var(--ant-color-text-secondary);
}
.rv-banner { margin-bottom: 10px; }
.rv-card { border-radius: 8px; }
.rv-state-head { display: flex; align-items: center; gap: 10px; }
.rv-state-time { font-size: 12px; color: var(--ant-color-text-tertiary); }
.rv-state-hint { margin-top: 10px; font-size: 13px; line-height: 1.6; color: var(--ant-color-text-secondary); }
.rv-state-error { margin-top: 10px; }
.rv-state-actions { margin-top: 12px; }
</style>
