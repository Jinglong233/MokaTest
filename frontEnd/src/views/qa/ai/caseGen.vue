<template>
  <div class="case-gen-page" v-if="projectStore.hasProjectSelected">
    <Breadcrumb :items="['menu.qa.aiWorkbench', 'menu.qa.aiCaseGen']" />
    <div class="cg-header">
      <div class="cg-header-top">
        <Space>
          <Button size="small" @click="goBack"><template #icon><IconLeft /></template> {{ $t('qa.ai.common.back') }}</Button>
          <span class="cg-req-code">{{ reqInfo.reqCode }}</span>
          <span class="cg-req-title">{{ reqInfo.title }}</span>
        </Space>
        <div class="cg-header-actions">
          <GenProgressBar
            v-if="streaming"
            :stage="streamKind === 'points' ? 'points' : 'cases'"
            :dimensions="progressDimensions"
            :current-title="currentLeadTitle"
            :generating="streaming"
            :start-time="genStartTime"
            @stop="stopGeneration"
          />
          <Tag v-else-if="status" :color="statusColor">{{ statusLabel }}</Tag>
          <Button size="small" :disabled="streaming" @click="openHistory">
            <template #icon><IconClockCircle /></template>
            {{ $t('qa.ai.caseGen.taskHistory') }}
          </Button>
          <Button size="small" :disabled="streaming || initializing" @click="confirmNewTask">
            {{ $t('qa.ai.caseGen.newTask') }}
          </Button>
          <Button
            v-if="canDeleteCurrent"
            size="small"
            danger
            :loading="deleting"
            :disabled="streaming || deleting"
            @click="deleteCurrentTask"
          >
            <template #icon><IconDelete /></template>
            {{ $t('qa.ai.caseGen.deleteTask') }}
          </Button>
        </div>
      </div>
      <div class="cg-header-steps">
        <Steps size="small" title-placement="vertical" :current="stepCurrent" :items="stepItems" />
      </div>
    </div>

    <div v-if="detail?.requirementChanged || (detail?.lastError && !streaming)" class="cg-alerts">
      <Alert
        v-if="detail?.requirementChanged"
        type="warning"
        show-icon
        :message="$t('qa.ai.caseGen.requirementChangedBanner')"
      />
      <Alert
        v-if="detail?.lastError && !streaming"
        type="error"
        show-icon
        :message="detail.lastError"
      />
    </div>

    <div v-if="initializing" class="cg-initializing">
      <Spin />
    </div>
    <div v-else class="cg-body">
      <div class="cg-workspace" :class="{ 'cg-workspace-cases': !isPointsStage && !showEmptyState }">
        <div v-if="showEmptyState" class="cg-empty">
          <div class="cg-empty-title">{{ $t('qa.ai.caseGen.emptyTaskTitle') }}</div>
          <div class="cg-empty-sub">{{ $t('qa.ai.caseGen.emptyTaskHint') }}</div>
          <Button v-if="canStartNew" type="primary" @click="startNewTask">
            {{ $t('qa.ai.caseGen.startPoints') }}
          </Button>
        </div>
        <template v-else>
          <div v-if="status === 'COMPLETED'" class="cg-completed">
            <IconCheckCircle class="cg-completed-icon" />
            <div class="cg-completed-text">
              <div class="cg-completed-title">{{ $t('qa.ai.caseGen.completedTitle') }}</div>
              <div class="cg-completed-sub">{{ $t('qa.ai.caseGen.completedSummary', { count: adoptedDrafts.length }) }}</div>
            </div>
          </div>

          <TestPointConfirm
            v-if="isPointsStage"
            :points="draftPoints"
            :loading="!draftPoints.length && streaming && streamKind === 'points'"
            :refining="!!draftPoints.length && streaming && streamKind === 'points'"
            :busy="pointsBusy"
            :confirming="savingPoints || confirmingPoints"
            @add="addTestPoint"
            @remove="removeTestPoint"
            @confirm="handleConfirmPoints"
            @regenerate="regenerateTestPoints"
          />
          <div v-else class="cg-gen-layout">
            <div class="cg-drafts">
              <PointDrafts
                :drafts="reviewDrafts"
                :all-points="confirmedPoints"
                :active-point="activePoint"
                :draft-counts="draftCounts"
                :streaming-drafts="streamingDrafts"
                :streaming="streaming && streamKind === 'cases'"
                :streaming-title="currentLeadTitle"
                :status="status"
                :busy="casesBusy"
                :adopting="adopting"
                :can-adopt="canAdopt"
                @select-point="selectTestPoint"
                @toggle-select-all="toggleSelectAll"
                @edited="onDraftEdited"
                @delete="deleteDraft"
                @regenerate-point="regeneratePoint"
                @start-cases="onStartCases"
                @adopt-selected="onAdoptClick(false)"
                @adopt-all="onAdoptClick(true)"
                @open-case="openCaseEdit"
              />
            </div>
          </div>
        </template>
      </div>

      <div v-if="isPointsStage && !showEmptyState" class="cg-copilot">
        <PointChat
          ref="pointChatRef"
          :messages="planMessages"
          :generating="streaming && streamKind === 'points'"
          :placeholder="chatPlaceholder"
          :title="$t('qa.ai.caseGen.planChatTitle')"
          :hint="$t('qa.ai.caseGen.planChatHint')"
          :live-text="chatLiveText"
          :suggestions="planSuggestions"
          @send="onPointSend"
          @stop="stopGeneration"
        />
      </div>
    </div>

    <Modal
      v-model:open="outdatedModal.open"
      :title="outdatedModal.title"
      :footer="null"
      :mask-closable="false"
      width="460px"
    >
      <div class="cg-outdated-content">{{ outdatedModal.content }}</div>
      <div class="cg-outdated-actions">
        <Button @click="onOutdatedNewTask">{{ $t('qa.ai.caseGen.createNewTask') }}</Button>
        <Button type="primary" @click="onOutdatedContinue">{{ $t('qa.ai.caseGen.continueWithOriginal') }}</Button>
      </div>
    </Modal>

    <Modal
      v-model:open="historyOpen"
      :title="$t('qa.ai.caseGen.taskHistoryTitle')"
      :footer="null"
      width="660px"
      destroy-on-close
    >
      <div class="cg-history">
        <div v-if="historyLoading" class="cg-history-state"><Spin /></div>
        <div v-else-if="!historyRecords.length" class="cg-history-state">{{ $t('qa.ai.caseGen.taskHistoryEmpty') }}</div>
        <div
          v-for="r in historyRecords"
          :key="r.recordNo"
          class="cg-history-item"
          :class="{ current: r.recordNo === recordNo }"
        >
          <div class="cg-history-main">
            <div class="cg-history-top">
              <Tag :color="statusColorOf(r.status)">{{ statusTextOf(r.status) || r.statusLabel }}</Tag>
              <span v-if="r.recordNo === recordNo" class="cg-history-current">{{ $t('qa.ai.caseGen.currentTask') }}</span>
              <span v-if="r.requirementChanged" class="cg-history-changed">{{ $t('qa.ai.caseGen.requirementChangedShort') }}</span>
              <span class="cg-history-time">{{ r.updateTime || r.createTime }}</span>
            </div>
            <div class="cg-history-meta">
              <span>{{ $t('qa.ai.caseGen.historyPoints', { total: r.testPointCount || 0, included: r.includedPointCount || 0 }) }}</span>
              <span>{{ $t('qa.ai.caseGen.historyDrafts', { count: r.activeDraftCount || 0 }) }}</span>
              <span v-if="r.adoptedCaseCount">{{ $t('qa.ai.caseGen.historyAdopted', { count: r.adoptedCaseCount }) }}</span>
            </div>
            <div v-if="r.lastError" class="cg-history-error" :title="r.lastError">{{ r.lastError }}</div>
          </div>
          <div class="cg-history-actions">
            <Button
              size="small"
              :disabled="streaming"
              @click="openHistoryRecord(r)"
            >{{ $t('qa.ai.caseGen.openTask') }}</Button>
            <Button
              size="small"
              danger
              :disabled="isHistoryDeleteDisabled(r)"
              :title="historyDeleteTitle(r)"
              @click="deleteHistoryRecord(r)"
            >{{ $t('qa.common.delete') }}</Button>
          </div>
        </div>
      </div>
    </Modal>
  </div>
  <NoProjectPlaceholder v-else />
</template>

<script lang="ts">
export default { name: 'AiCaseGen' };
</script>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, onBeforeUnmount } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { App, Alert, Button, Modal, Space, Spin, Steps, Tag } from 'antdv-next';
import { IconCheckCircle, IconClockCircle, IconDelete, IconLeft } from '@/ui/icons';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import NoProjectPlaceholder from '@/components/no-project-placeholder/index.vue';
import { usePermissionStore, useProjectStore } from '@/store';
import { QA_TEST_CASE_CREATE } from '@/constants/permissions';
import { getRequirementDetail } from '@/api/MyApi/qa';
import PointDrafts from './caseGen/PointDrafts.vue';
import PointChat from './caseGen/PointChat.vue';
import GenProgressBar from './caseGen/GenProgressBar.vue';
import TestPointConfirm from './caseGen/TestPointConfirm.vue';
import {
  streamTestPoints,
  saveTestPoints,
  confirmTestPoints as confirmTestPointsApi,
  streamCaseDrafts,
  saveCaseDrafts,
  stopAiCaseStream,
  reconnectAiCaseStream,
  getAiCaseTask,
  listAiCaseRecords,
  adoptAiCases,
  deleteAiCaseRecord,
} from '@/api/MyApi/aiCase';
import type { CaseGenStreamCallbacks, CaseGenTaskDetail } from '@/api/MyApi/aiCase';

const route = useRoute();
const router = useRouter();
const projectStore = useProjectStore();
const permissionStore = usePermissionStore();
const { t } = useI18n();
const { message, modal } = App.useApp();

const reqId = computed(() => {
  const n = Number(route.query.reqId);
  return Number.isNaN(n) ? 0 : n;
});
const queryRecordNo = String(route.query.recordNo || '');

const initializing = ref(true);
const recordNo = ref('');
const detail = ref<CaseGenTaskDetail | null>(null);
const requirementInfo = ref<any>(null);
const draftPoints = ref<any[]>([]);
const reviewDrafts = ref<any[]>([]);
const streamingDrafts = ref<any[]>([]);
const activeTpId = ref('');
const livePointUpdates = reactive<Record<string, any>>({});
const planMessages = ref<any[]>([]);

const streaming = ref(false);
const streamKind = ref<'' | 'points' | 'cases'>('');
const streamStage = ref('');
const stopping = ref(false);
const genStartTime = ref(0);
const currentLeadTitle = ref('');
const currentTpId = ref('');
const reconnectAttempts = ref(0);

const savingPoints = ref(false);
const confirmingPoints = ref(false);
const savingDrafts = ref(false);
const adopting = ref(false);
const deleting = ref(false);

const historyOpen = ref(false);
const historyLoading = ref(false);
const historyRecords = ref<any[]>([]);

let abortCtrl: AbortController | null = null;
let stopTimer: number | undefined;
let msgUid = 0;
let pointKeySeq = 0;
let pointDraftSeq = 0;

const outdatedModal = reactive({
  open: false,
  mode: '' as '' | 'confirmPoints' | 'startCases' | 'adopt',
  title: '',
  content: '',
  payload: null as any,
});

const STATUS_KEY_MAP: Record<string, string> = {
  POINTS_GENERATING: 'qa.ai.caseGen.status.pointsGenerating',
  POINTS_PENDING_CONFIRM: 'qa.ai.caseGen.status.pointsPendingConfirm',
  POINTS_CONFIRMED: 'qa.ai.caseGen.status.pointsConfirmed',
  CASES_GENERATING: 'qa.ai.caseGen.status.casesGenerating',
  CASES_PENDING_REVIEW: 'qa.ai.caseGen.status.casesPendingAdopt',
  COMPLETED: 'qa.ai.caseGen.status.completed',
};
const STATUS_COLOR_MAP: Record<string, string> = {
  POINTS_GENERATING: 'blue',
  POINTS_PENDING_CONFIRM: 'orange',
  POINTS_CONFIRMED: 'cyan',
  CASES_GENERATING: 'blue',
  CASES_PENDING_REVIEW: 'gold',
  COMPLETED: 'green',
};

const status = computed(() => String(detail.value?.status || ''));
const statusLabel = computed(() => {
  if (!status.value) return '';
  const key = STATUS_KEY_MAP[status.value];
  if (key) return t(key);
  return detail.value?.statusLabel || status.value;
});
const statusColor = computed(() => STATUS_COLOR_MAP[status.value] || 'default');

function statusTextOf(s: string) {
  const key = STATUS_KEY_MAP[s];
  return key ? t(key) : s || '';
}
function statusColorOf(s: string) {
  return STATUS_COLOR_MAP[s] || 'default';
}

const reqInfo = computed<any>(() => detail.value?.inputSnapshot?.requirement || requirementInfo.value || {});

const isGeneratingStatus = (s: string) => s === 'POINTS_GENERATING' || s === 'CASES_GENERATING';

const isPointsStage = computed(() => {
  if (streaming.value) return streamKind.value === 'points';
  return !status.value || status.value === 'POINTS_GENERATING' || status.value === 'POINTS_PENDING_CONFIRM';
});

const showEmptyState = computed(() => !recordNo.value && !detail.value && !streaming.value && !initializing.value);
const canStartNew = computed(() => !!(reqId.value || detail.value?.requirementId || requirementInfo.value?.id));

const pointsBusy = computed(() => streaming.value || savingPoints.value || confirmingPoints.value);
const casesBusy = computed(() => streaming.value || savingDrafts.value || adopting.value);

const canAdopt = computed(() => permissionStore.hasPermission(QA_TEST_CASE_CREATE));

const stepCurrent = computed(() => {
  const s = status.value;
  if (!s || s === 'POINTS_GENERATING' || s === 'POINTS_PENDING_CONFIRM') return 0;
  if (s === 'POINTS_CONFIRMED' || s === 'CASES_GENERATING') return 1;
  return 2;
});
const stepItems = computed(() => [
  { title: t('qa.ai.caseGen.stepConfirmPoints'), content: t('qa.ai.caseGen.stepConfirmPointsDesc') },
  { title: t('qa.ai.caseGen.stepGenerateCases'), content: t('qa.ai.caseGen.stepGenerateCasesDesc') },
  { title: t('qa.ai.caseGen.stepAdopt'), content: t('qa.ai.caseGen.stepAdoptDesc') },
]);

const confirmedPoints = computed(() => (detail.value?.testPointsConfirmed || [])
  .filter((p: any) => p.included !== false)
  .map((p: any) => ({ ...p, ...(livePointUpdates[p.tpId] || {}) })));

const activePoint = computed(() => confirmedPoints.value.find((p: any) => p.tpId === activeTpId.value));

const progressDimensions = computed(() => confirmedPoints.value.map((p: any) => ({
  status: p.caseStatus || 'PENDING',
  title: p.title,
})));

const draftCounts = computed(() => {
  const map: Record<string, number> = {};
  for (const d of [...reviewDrafts.value, ...streamingDrafts.value]) {
    if (d.tpId) map[d.tpId] = (map[d.tpId] || 0) + 1;
  }
  return map;
});

const adoptedDrafts = computed(() => reviewDrafts.value.filter((d: any) => !!d.adoptedCaseId));

const chatPlaceholder = computed(() => (streaming.value && streamKind.value === 'points'
  ? t('qa.ai.caseGen.planningPlaceholder')
  : t('qa.ai.caseGen.confirmChatPlaceholder')));
const chatLiveText = computed(() => {
  if (!streaming.value || streamKind.value !== 'points') return '';
  return draftPoints.value.length ? t('qa.ai.caseGen.pointsRefining') : t('qa.ai.caseGen.planningPlaceholder');
});
const planSuggestions = computed(() => [
  t('qa.ai.caseGen.planSuggestionAddException'),
  t('qa.ai.caseGen.planSuggestionAddPermission'),
  t('qa.ai.caseGen.planSuggestionRemoveToken'),
  t('qa.ai.caseGen.planSuggestionAddThirdParty'),
]);

const pointChatRef = ref<InstanceType<typeof PointChat>>();

function errMsg(e: any) {
  return e?.msg || e?.message || t('qa.ai.common.networkError');
}

function pushPlanMsg(msg: any) {
  msg._uid = ++msgUid;
  planMessages.value.push(msg);
  return msg;
}

function clearLive() {
  for (const key of Object.keys(livePointUpdates)) delete livePointUpdates[key];
}

function clearStopTimer() {
  if (stopTimer) {
    window.clearTimeout(stopTimer);
    stopTimer = undefined;
  }
}

function finishStream() {
  clearStopTimer();
  streaming.value = false;
  stopping.value = false;
  streamKind.value = '';
  streamStage.value = '';
  currentTpId.value = '';
  currentLeadTitle.value = '';
  abortCtrl = null;
}

function normalizePoint(p: any): any {
  return {
    ...p,
    title: String(p.title || ''),
    description: String(p.description || ''),
    sourceRefs: Array.isArray(p.sourceRefs) ? p.sourceRefs : [],
    included: p.included !== false,
    _key: p.tpId || `pt-${++pointKeySeq}`,
  };
}

function normalizeCaseDraft(d: any, selected: boolean): any {
  return {
    ...d,
    testSteps: Array.isArray(d.testSteps)
      ? d.testSteps.map((s: any) => ({ step: String(s?.step || ''), expected: String(s?.expected || '') }))
      : [],
    adoptedCaseId: d.adoptedCaseId || null,
    _selected: selected,
  };
}

function applyDetail(task: any, opts: { preserveSelection?: boolean } = {}) {
  if (!task) return;
  const prevSelection = new Map(reviewDrafts.value.map((d: any) => [d.draftId, d._selected]));
  recordNo.value = task.recordNo || recordNo.value;
  detail.value = task;
  const s = String(task.status || '');
  if (['POINTS_GENERATING', 'POINTS_PENDING_CONFIRM', 'POINTS_CONFIRMED'].includes(s)) {
    const points = Array.isArray(task.testPointsDraft) ? task.testPointsDraft : [];
    draftPoints.value = points.map(normalizePoint);
  }
  if (Array.isArray(task.caseDrafts)) {
    const selectable = s === 'CASES_PENDING_REVIEW';
    reviewDrafts.value = task.caseDrafts
      .filter((d: any) => d.status !== 'SUPERSEDED')
      .map((d: any) => {
        const selected = opts.preserveSelection && prevSelection.has(d.draftId)
          ? !!prevSelection.get(d.draftId)
          : (selectable && !d.adoptedCaseId);
        return normalizeCaseDraft(d, selected);
      });
  } else if (!opts.preserveSelection) {
    reviewDrafts.value = [];
  }
}

async function fetchTask(no: string, silent = false): Promise<CaseGenTaskDetail | null> {
  try {
    const res: any = await getAiCaseTask(no);
    const task = res?.data;
    if (!task) throw new Error('empty');
    return task;
  } catch (e: any) {
    if (!silent) message.error(t('qa.ai.caseGen.taskLoadFailed', { msg: errMsg(e) }));
    return null;
  }
}

function serializeTestPoints() {
  return draftPoints.value.map((p: any, idx: number) => ({
    ...(p.tpId ? { tpId: p.tpId } : {}),
    title: String(p.title || '').trim(),
    description: String(p.description || '').trim(),
    sourceRefs: Array.isArray(p.sourceRefs) ? p.sourceRefs : [],
    included: p.included !== false,
    sort: p.sort != null ? p.sort : idx + 1,
  }));
}

async function persistTestPoints(opts: { silent?: boolean } = {}): Promise<boolean> {
  if (!recordNo.value) return false;
  const included = draftPoints.value.filter((p: any) => p.included !== false);
  if (!included.length) {
    if (!opts.silent) message.warning(t('qa.ai.caseGen.confirmNeedPoint'));
    return false;
  }
  if (included.some((p: any) => !String(p.title || '').trim())) {
    message.warning(t('qa.ai.caseGen.pointTitleRequired'));
    return false;
  }
  savingPoints.value = true;
  try {
    const res: any = await saveTestPoints(recordNo.value, serializeTestPoints());
    if (res?.data) applyDetail(res.data);
    return true;
  } catch (e: any) {
    message.error(t('qa.ai.caseGen.savePointsFailed', { msg: errMsg(e) }));
    return false;
  } finally {
    savingPoints.value = false;
  }
}

function serializeDraft(d: any) {
  const steps = (Array.isArray(d.testSteps) ? d.testSteps : [])
    .map((s: any) => ({ step: String(s?.step || '').trim(), expected: String(s?.expected || '').trim() }))
    .filter((s: any) => s.step || s.expected);
  return {
    ...(d.draftId ? { draftId: String(d.draftId) } : {}),
    tpId: String(d.tpId || ''),
    caseName: String(d.caseName || '').trim(),
    preCondition: String(d.preCondition || ''),
    testSteps: steps,
    caseType: d.caseType || 'FUNCTION',
    priority: d.priority || 'P1',
    tags: d.tags ?? null,
  };
}

async function persistDrafts(opts: { preserveSelection?: boolean } = {}): Promise<boolean> {
  if (!recordNo.value || savingDrafts.value) return false;
  savingDrafts.value = true;
  try {
    const res: any = await saveCaseDrafts(recordNo.value, reviewDrafts.value.map(serializeDraft));
    if (res?.data) applyDetail(res.data, { preserveSelection: opts.preserveSelection });
    return true;
  } catch (e: any) {
    message.error(t('qa.ai.caseGen.draftSaveFailed', { msg: errMsg(e) }));
    return false;
  } finally {
    savingDrafts.value = false;
  }
}

function startNewTask() {
  if (streaming.value) return;
  const rid = reqId.value || detail.value?.requirementId || requirementInfo.value?.id || 0;
  if (!rid) {
    message.warning(t('qa.ai.caseGen.missingRequirement'));
    return;
  }
  resetTaskForNew();
  const userMsg = t('qa.ai.caseGen.generatePointsUserMsg');
  pushPlanMsg(reactive({ role: 'user', content: userMsg, _done: true }));
  startPointsRequest({ requirementId: rid });
}

function resetTaskForNew() {
  clearStopTimer();
  if (abortCtrl) abortCtrl.abort();
  abortCtrl = null;
  finishStream();
  recordNo.value = '';
  detail.value = null;
  draftPoints.value = [];
  reviewDrafts.value = [];
  streamingDrafts.value = [];
  activeTpId.value = '';
  planMessages.value = [];
  clearLive();
  reconnectAttempts.value = 0;
  genStartTime.value = 0;
  msgUid = 0;
  pointKeySeq = 0;
  pointDraftSeq = 0;
}

function startPointsRequest(opts: { requirementId?: number; recordNo?: string; instruction?: string; assistantMsg?: any }) {
  streaming.value = true;
  streamKind.value = 'points';
  streamStage.value = 'TEST_POINTS';
  stopping.value = false;
  reconnectAttempts.value = 0;
  genStartTime.value = Date.now();
  abortCtrl = new AbortController();
  const assistantMsg = opts.assistantMsg
    || pushPlanMsg(reactive({ role: 'assistant', content: '', _done: false, _placeholder: true }));
  streamTestPoints(
    { requirementId: opts.requirementId, recordNo: opts.recordNo, instruction: opts.instruction },
    buildStreamCallbacks('points', assistantMsg),
    abortCtrl.signal,
  );
}

function addTestPoint(title: string) {
  const text = String(title || '').trim();
  if (!text) return;
  draftPoints.value.push({
    _key: `new-${++pointDraftSeq}`,
    title: text,
    description: '',
    sourceRefs: [],
    included: true,
    sort: draftPoints.value.length + 1,
  });
}

function removeTestPoint(idx: number) {
  draftPoints.value.splice(idx, 1);
}

function regenerateTestPoints() {
  if (pointsBusy.value || !recordNo.value) return;
  void onPointSend(t('qa.ai.caseGen.regeneratePoints'));
}

async function onPointSend(text: string) {
  const content = String(text || '').trim();
  if (!content || streaming.value || savingPoints.value) return;
  if (status.value !== 'POINTS_PENDING_CONFIRM') return;
  if (!recordNo.value) {
    message.warning(t('qa.ai.caseGen.generatePointsFirst'));
    return;
  }
  const saved = await persistTestPoints({ silent: true });
  if (!saved) return;
  pushPlanMsg(reactive({ role: 'user', content, _done: true }));
  startPointsRequest({ recordNo: recordNo.value, instruction: content });
}

function handleConfirmPoints() {
  if (pointsBusy.value) return;
  if (!recordNo.value) {
    message.warning(t('qa.ai.caseGen.generatePointsFirst'));
    return;
  }
  void (async () => {
    const saved = await persistTestPoints();
    if (!saved) return;
    if (detail.value?.requirementChanged) {
      openOutdatedModal('confirmPoints', null);
      return;
    }
    askConfirmPointsLock(false);
  })();
}

function askConfirmPointsLock(confirmOutdated: boolean) {
  modal.confirm({
    title: t('qa.ai.caseGen.confirmPointsLockTitle'),
    content: t('qa.ai.caseGen.confirmPointsLockContent'),
    okText: t('qa.ai.common.confirm'),
    cancelText: t('qa.common.cancel'),
    onOk: () => doConfirmPoints(confirmOutdated),
  });
}

async function doConfirmPoints(confirmOutdated: boolean) {
  if (!recordNo.value || confirmingPoints.value) return;
  confirmingPoints.value = true;
  try {
    const res: any = await confirmTestPointsApi(recordNo.value, confirmOutdated);
    if (res?.data) applyDetail(res.data);
    message.success(t('qa.ai.caseGen.pointsConfirmed'));
    confirmingPoints.value = false;
    startCasesStream({ confirmOutdated });
  } catch (e: any) {
    message.error(t('qa.ai.caseGen.confirmPointsFailed', { msg: errMsg(e) }));
  } finally {
    confirmingPoints.value = false;
  }
}

function openOutdatedModal(mode: typeof outdatedModal.mode, payload: any) {
  outdatedModal.mode = mode;
  outdatedModal.title = t('qa.ai.caseGen.requirementChangedTitle');
  outdatedModal.content = t('qa.ai.caseGen.requirementChangedContent');
  outdatedModal.payload = payload;
  outdatedModal.open = true;
}

function onOutdatedContinue() {
  const mode = outdatedModal.mode;
  const payload = outdatedModal.payload;
  outdatedModal.open = false;
  if (mode === 'confirmPoints') {
    askConfirmPointsLock(true);
  } else if (mode === 'startCases') {
    startCasesStream({ ...(payload || {}), confirmOutdated: true });
  } else if (mode === 'adopt') {
    void doAdopt(payload, true);
  }
}

function onOutdatedNewTask() {
  outdatedModal.open = false;
  startNewTask();
}

function startCasesStream(opts: { targetTpId?: string; instruction?: string; confirmOutdated?: boolean } = {}) {
  if (streaming.value || !recordNo.value) return;
  if (detail.value?.requirementChanged && !opts.confirmOutdated) {
    openOutdatedModal('startCases', { ...opts });
    return;
  }
  streaming.value = true;
  streamKind.value = 'cases';
  streamStage.value = 'CASES';
  stopping.value = false;
  reconnectAttempts.value = 0;
  genStartTime.value = Date.now();
  currentTpId.value = '';
  currentLeadTitle.value = '';
  streamingDrafts.value = [];
  clearLive();
  if (opts.targetTpId) activeTpId.value = opts.targetTpId;
  abortCtrl = new AbortController();
  streamCaseDrafts({
    recordNo: recordNo.value,
    targetTpId: opts.targetTpId,
    instruction: opts.instruction,
    confirmOutdated: opts.confirmOutdated,
  }, buildStreamCallbacks('cases'), abortCtrl.signal);
}

function onStartCases() {
  startCasesStream();
}

function regeneratePoint(point: any) {
  if (casesBusy.value || !recordNo.value || !point?.tpId) return;
  if (point.included === false) return;
  const instruction = String(point.caseStatus || '').toUpperCase() === 'FAILED'
    ? t('qa.ai.caseGen.retryInstruction', { title: point.title || '' })
    : t('qa.ai.caseGen.regeneratePointInstruction', { title: point.title || '' });
  activeTpId.value = point.tpId;
  startCasesStream({ targetTpId: point.tpId, instruction });
}

function selectTestPoint(point: any) {
  activeTpId.value = point?.tpId || '';
}

async function stopGeneration() {
  if (!recordNo.value || stopping.value) return;
  stopping.value = true;
  const tpId = streamKind.value === 'cases' && currentTpId.value ? currentTpId.value : undefined;
  try {
    await stopAiCaseStream(recordNo.value, tpId);
    message.info(t('qa.ai.caseGen.stopRequested'));
    clearStopTimer();
    stopTimer = window.setTimeout(async () => {
      stopTimer = undefined;
      if (!streaming.value || !stopping.value) return;
      const task = await fetchTask(recordNo.value, true);
      if (!task) return;
      if (!task.activeStream && !isGeneratingStatus(String(task.status || ''))) {
        if (abortCtrl) abortCtrl.abort();
        abortCtrl = null;
        finishStream();
        clearLive();
        applyDetail(task);
      } else {
        stopping.value = false;
      }
    }, 5000);
  } catch (e: any) {
    stopping.value = false;
    message.error(t('qa.ai.caseGen.stopFailed', { msg: errMsg(e) }));
  }
}

function connectReconnect(task: any, assistantMsg?: any) {
  if (!task?.recordNo) return;
  const s = String(task.status || '');
  const kind: 'points' | 'cases' = (s === 'POINTS_GENERATING' || s === 'POINTS_PENDING_CONFIRM'
    || (task.activeStream && s.startsWith('POINTS'))) ? 'points' : 'cases';
  streaming.value = true;
  streamKind.value = kind;
  streamStage.value = kind === 'points' ? 'TEST_POINTS' : 'CASES';
  stopping.value = false;
  if (!genStartTime.value) genStartTime.value = Date.now();
  if (kind === 'cases') currentTpId.value = task.currentTpId || '';
  abortCtrl = new AbortController();
  reconnectAiCaseStream(task.recordNo, buildStreamCallbacks(kind, assistantMsg), abortCtrl.signal);
}

function buildStreamCallbacks(kind: 'points' | 'cases', assistantMsg?: any): CaseGenStreamCallbacks {
  let finished = false;
  const settle = () => {
    if (finished) return false;
    finished = true;
    return true;
  };
  return {
    onRecord: (no: string) => {
      if (no) recordNo.value = no;
    },
    onStage: (stage: string) => {
      streamStage.value = stage;
    },
    onPointStart: (data: any) => {
      if (kind !== 'cases' || !data?.tpId) return;
      currentTpId.value = data.tpId;
      currentLeadTitle.value = data.title || '';
      livePointUpdates[data.tpId] = { caseStatus: 'GENERATING', caseError: '' };
    },
    onCase: (draft: any) => {
      if (kind !== 'cases' || !draft) return;
      if (draft.draftId && streamingDrafts.value.some((d: any) => d.draftId === draft.draftId)) return;
      const cloned = normalizeCaseDraft(draft, false);
      cloned._selected = false;
      streamingDrafts.value.push(cloned);
    },
    onPointDone: (data: any) => {
      if (kind !== 'cases' || !data?.tpId) return;
      livePointUpdates[data.tpId] = {
        caseStatus: data.status || 'READY',
        caseError: data.error || '',
      };
      if (currentTpId.value === data.tpId) {
        currentTpId.value = '';
        currentLeadTitle.value = '';
      }
    },
    onResult: (task: any) => {
      if (!settle()) return;
      finishStream();
      clearLive();
      reassortSelectionDefaults(task);
      applyDetail(task);
      if (kind === 'points') {
        reconnectAttempts.value = 0;
        if (assistantMsg) {
          assistantMsg._done = true;
          assistantMsg._placeholder = false;
          assistantMsg.content = t('qa.ai.caseGen.pointsReady', { count: draftPoints.value.length });
        }
        pointChatRef.value?.forceScrollToBottom();
      }
    },
    onError: (msg: string) => {
      if (!settle()) return;
      handleStreamError(kind, assistantMsg, msg);
    },
    onStopped: (msg: string) => {
      if (!settle()) return;
      finishStream();
      clearLive();
      const text = msg || t('qa.ai.caseGen.genStopped');
      if (kind === 'points') {
        if (assistantMsg) {
          assistantMsg._done = true;
          assistantMsg._placeholder = false;
          assistantMsg._stopped = true;
          assistantMsg.content = text;
        }
        pointChatRef.value?.forceScrollToBottom();
      }
      message.info(text);
      void refreshAfterTerminal();
    },
  };
}

function reassortSelectionDefaults(task: any) {
  const selectable = String(task?.status || '') === 'CASES_PENDING_REVIEW';
  if (!Array.isArray(task?.caseDrafts)) return;
  task.caseDrafts = task.caseDrafts.map((d: any) => ({
    ...d,
    _selected: selectable && !d.adoptedCaseId,
  }));
}

async function handleStreamError(kind: 'points' | 'cases', assistantMsg: any, msg: string) {
  finishStream();
  clearLive();
  if (kind === 'points' && assistantMsg) {
    assistantMsg._done = true;
    assistantMsg._placeholder = false;
    assistantMsg.content = t('qa.ai.caseGen.pointsFailed', { msg });
    pointChatRef.value?.forceScrollToBottom();
  }
  message.error(kind === 'cases' ? t('qa.ai.caseGen.casesFailed', { msg }) : msg);

  if (recordNo.value && reconnectAttempts.value < 2) {
    reconnectAttempts.value += 1;
    const task = await fetchTask(recordNo.value, true);
    if (task && (task.activeStream || isGeneratingStatus(String(task.status || '')))) {
      if (kind === 'points' && assistantMsg) {
        assistantMsg._done = false;
        assistantMsg._placeholder = true;
        assistantMsg.content = '';
      }
      applyDetail(task, { preserveSelection: true });
      connectReconnect(task, kind === 'points' ? assistantMsg : undefined);
      return;
    }
    if (task) {
      applyDetail(task);
      clearLive();
    }
    return;
  }
  await refreshAfterTerminal();
}

async function refreshAfterTerminal() {
  if (!recordNo.value) return;
  const task = await fetchTask(recordNo.value, true);
  if (!task) return;
  clearLive();
  reassortSelectionDefaults(task);
  applyDetail(task);
}

async function loadTask(no: string, opts: { silent?: boolean } = {}): Promise<boolean> {
  const task = await fetchTask(no, !!opts.silent);
  if (!task) return false;
  clearStopTimer();
  abortCtrl = null;
  finishStream();
  clearLive();
  streamingDrafts.value = [];
  activeTpId.value = '';
  planMessages.value = [];
  reconnectAttempts.value = 0;
  genStartTime.value = 0;
  msgUid = 0;
  pointKeySeq = 0;
  pointDraftSeq = 0;
  reassortSelectionDefaults(task);
  applyDetail(task);

  const s = String(task.status || '');
  const activePoints = task.activeStream && s.startsWith('POINTS');
  if (s === 'POINTS_PENDING_CONFIRM' && !task.activeStream) {
    pushPlanMsg(reactive({
      role: 'assistant',
      content: t('qa.ai.caseGen.pointsRestored', { count: draftPoints.value.length }),
      _done: true,
    }));
  } else if (s === 'POINTS_GENERATING' || activePoints) {
    if (s === 'POINTS_GENERATING') {
      pushPlanMsg(reactive({ role: 'user', content: t('qa.ai.caseGen.generatePointsUserMsg'), _done: true }));
    }
    const placeholder = pushPlanMsg(reactive({ role: 'assistant', content: '', _done: false, _placeholder: true }));
    connectReconnect(task, placeholder);
  } else if (task.activeStream || isGeneratingStatus(s)) {
    connectReconnect(task);
  }
  return true;
}

function selectDraftsForReview() {
  return reviewDrafts.value.filter((d: any) => d._selected && !d.adoptedCaseId);
}

function toggleSelectAll(checked: boolean) {
  for (const d of reviewDrafts.value) {
    if (!d.adoptedCaseId) d._selected = checked;
  }
}

async function onDraftEdited() {
  if (casesBusy.value) return;
  await persistDrafts({ preserveSelection: true });
}

async function deleteDraft(draft: any) {
  if (casesBusy.value) return;
  const idx = reviewDrafts.value.indexOf(draft);
  if (idx < 0) return;
  reviewDrafts.value.splice(idx, 1);
  const ok = await persistDrafts({ preserveSelection: true });
  if (!ok) {
    reviewDrafts.value.splice(Math.min(idx, reviewDrafts.value.length), 0, draft);
  }
}

function onAdoptClick(all: boolean) {
  if (casesBusy.value || !recordNo.value) return;
  if (status.value !== 'CASES_PENDING_REVIEW') return;
  if (!canAdopt.value) {
    message.warning(t('qa.ai.caseGen.adoptNoPermission'));
    return;
  }
  const selected = selectDraftsForReview();
  const count = all ? reviewDrafts.value.filter((d: any) => !d.adoptedCaseId).length : selected.length;
  if (!count) {
    message.warning(t('qa.ai.caseGen.noDrafts'));
    return;
  }
  modal.confirm({
    title: t('qa.ai.caseGen.adoptConfirmTitle'),
    content: t('qa.ai.caseGen.adoptConfirmContent', { count }),
    okText: t('qa.ai.caseGen.adoptSelected'),
    cancelText: t('qa.common.cancel'),
    onOk: () => performAdoptFlow(all ? 'all' : 'selected', selected.map((d: any) => String(d.draftId || ''))),
  });
}

async function performAdoptFlow(scope: 'selected' | 'all', selectedIds: string[]) {
  if (!recordNo.value) return;
  const saved = await persistDrafts({ preserveSelection: true });
  if (!saved) return;
  const list = scope === 'all'
    ? reviewDrafts.value.filter((d: any) => !d.adoptedCaseId)
    : reviewDrafts.value.filter((d: any) => !d.adoptedCaseId && selectedIds.includes(String(d.draftId || '')));
  const draftIds = Array.from(new Set(list.map((d: any) => String(d.draftId || '')).filter(Boolean)));
  if (!draftIds.length) {
    message.warning(t('qa.ai.caseGen.noDrafts'));
    return;
  }
  requestAdopt({ recordNo: recordNo.value, draftIds }, false);
}

function requestAdopt(payload: { recordNo: string; draftIds: string[] }, confirmOutdated: boolean) {
  if (detail.value?.requirementChanged && !confirmOutdated) {
    openOutdatedModal('adopt', payload);
    return;
  }
  void doAdopt(payload, confirmOutdated);
}

async function doAdopt(payload: { recordNo: string; draftIds: string[] }, confirmOutdated: boolean) {
  if (adopting.value) return;
  adopting.value = true;
  try {
    const res: any = await adoptAiCases({ ...payload, confirmOutdated });
    const data = res?.data || {};
    const adopted = Array.isArray(data.adopted) ? data.adopted : [];
    const count = adopted.length || payload.draftIds.length;
    for (const d of reviewDrafts.value) {
      const hit = adopted.find((a: any) => a.draftId === d.draftId);
      if (hit?.caseId != null) d.adoptedCaseId = hit.caseId;
      d._selected = false;
    }
    message.success(t('qa.ai.caseGen.adoptSuccess', { count }));
    if (recordNo.value) {
      try {
        const taskRes: any = await getAiCaseTask(recordNo.value);
        if (taskRes?.data) {
          applyDetail(taskRes.data);
          clearLive();
        }
      } catch {
        if (detail.value) {
          detail.value.status = data.status || 'COMPLETED';
          detail.value.statusLabel = t('qa.ai.caseGen.status.completed');
        }
      }
    }
  } catch (e: any) {
    message.error(t('qa.ai.caseGen.adoptFailed', { msg: errMsg(e) }));
  } finally {
    adopting.value = false;
  }
}

function openCaseEdit(id: any) {
  router.push({ name: 'TestCaseEdit', params: { id } });
}

const canDeleteCurrent = computed(() => !!recordNo.value && !!detail.value
  && status.value !== 'COMPLETED' && adoptedDrafts.value.length === 0);

function confirmNewTask() {
  if (streaming.value) return;
  const rid = reqId.value || detail.value?.requirementId || requirementInfo.value?.id || 0;
  if (!rid) {
    message.warning(t('qa.ai.caseGen.missingRequirement'));
    return;
  }
  if (!recordNo.value && !detail.value) {
    startNewTask();
    return;
  }
  modal.confirm({
    title: t('qa.ai.caseGen.newTaskConfirmTitle'),
    content: t('qa.ai.caseGen.newTaskConfirmContent'),
    okText: t('qa.ai.caseGen.createNewTask'),
    cancelText: t('qa.common.cancel'),
    onOk: () => startNewTask(),
  });
}

function deleteCurrentTask() {
  if (!recordNo.value) return;
  deleteHistoryRecord({ recordNo: recordNo.value });
}

function resetAllState() {
  clearStopTimer();
  if (abortCtrl) abortCtrl.abort();
  abortCtrl = null;
  finishStream();
  recordNo.value = '';
  detail.value = null;
  draftPoints.value = [];
  reviewDrafts.value = [];
  streamingDrafts.value = [];
  activeTpId.value = '';
  planMessages.value = [];
  clearLive();
  reconnectAttempts.value = 0;
  genStartTime.value = 0;
}

function deleteHistoryRecord(r: any) {
  if (isHistoryDeleteDisabled(r)) return;
  modal.confirm({
    title: t('qa.ai.caseGen.deleteTaskConfirmTitle'),
    content: t('qa.ai.caseGen.deleteTaskConfirmContent'),
    okText: t('qa.common.delete'),
    okButtonProps: { danger: true },
    cancelText: t('qa.common.cancel'),
    onOk: async () => {
      const isCurrent = r.recordNo === recordNo.value;
      if (isCurrent) deleting.value = true;
      try {
        await deleteAiCaseRecord(String(r.recordNo));
        message.success(t('qa.ai.caseGen.deleteTaskSuccess'));
        if (isCurrent) resetAllState();
        if (historyOpen.value) await loadHistory();
      } catch (e: any) {
        message.error(t('qa.ai.caseGen.deleteTaskFailed', { msg: errMsg(e) }));
      } finally {
        deleting.value = false;
      }
    },
  });
}

function isHistoryDeleteDisabled(r: any) {
  if (r.status === 'COMPLETED' || Number(r.adoptedCaseCount || 0) > 0) return true;
  if (streaming.value && r.recordNo === recordNo.value) return true;
  return false;
}
function historyDeleteTitle(r: any) {
  if (r.status === 'COMPLETED' || Number(r.adoptedCaseCount || 0) > 0) return t('qa.ai.caseGen.deleteCompletedBlocked');
  if (streaming.value && r.recordNo === recordNo.value) return t('qa.ai.caseGen.stopBeforeDelete');
  return '';
}

async function openHistory() {
  historyOpen.value = true;
  await loadHistory();
}

async function loadHistory() {
  historyLoading.value = true;
  try {
    const rid = reqId.value || detail.value?.requirementId || requirementInfo.value?.id || 0;
    const res: any = await listAiCaseRecords(rid || undefined);
    historyRecords.value = Array.isArray(res?.data) ? res.data : [];
  } catch (e: any) {
    message.error(t('qa.ai.caseGen.taskHistoryLoadFailed', { msg: errMsg(e) }));
  } finally {
    historyLoading.value = false;
  }
}

async function openHistoryRecord(r: any) {
  if (streaming.value) {
    message.warning(t('qa.ai.caseGen.switchBlockedWhileGenerating'));
    return;
  }
  historyOpen.value = false;
  await loadTask(String(r.recordNo));
}

async function loadRequirementInfo(id: number) {
  if (!id) return;
  try {
    const res: any = await getRequirementDetail(id);
    requirementInfo.value = res?.data || null;
  } catch {}
}

function goBack() {
  if (String(route.query.from) === 'AiWorkbench') router.push({ name: 'AiWorkbench' });
  else router.push({ name: 'Requirement' });
}

onMounted(async () => {
  initializing.value = true;
  try {
    if (reqId.value) void loadRequirementInfo(reqId.value);
    if (queryRecordNo) {
      const ok = await loadTask(queryRecordNo, { silent: true });
      if (ok) return;
    }
    if (reqId.value) {
      let records: any[] = [];
      try {
        const res: any = await listAiCaseRecords(reqId.value);
        records = Array.isArray(res?.data) ? res.data : [];
      } catch {}
      const latest = records[0];
      if (latest) {
        const ok = await loadTask(latest.recordNo, { silent: true });
        if (ok) return;
      }
    }
  } finally {
    initializing.value = false;
  }
});

onBeforeUnmount(() => {
  clearStopTimer();
  if (abortCtrl) abortCtrl.abort();
});
</script>

<style scoped>
.case-gen-page { padding: 0 20px 20px; height: var(--page-container-height, calc(100vh - 60px)); display: flex; flex-direction: column; }
.cg-header { display: flex; flex-direction: column; flex-shrink: 0; margin-top: 8px; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); box-shadow: var(--ant-box-shadow-tertiary); overflow: hidden; }
.cg-header-top { display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 0 16px; min-height: 48px; }
.cg-header-steps { display: flex; justify-content: center; border-top: 1px solid var(--ant-color-border-secondary); background: var(--ant-color-fill-quaternary); padding: 8px 20px 10px; }
.cg-header-steps :deep(.ant-steps) { width: 75%; }
.cg-req-code { font-size: 12px; color: var(--ant-color-text-tertiary); }
.cg-req-title { font-size: 16px; font-weight: 600; color: var(--ant-color-text); }
.cg-header-actions { flex: 1; min-width: 0; display: flex; align-items: center; justify-content: flex-end; gap: 8px; }
.cg-alerts { display: flex; flex-direction: column; gap: 8px; margin-top: 10px; flex-shrink: 0; }
.cg-initializing { flex: 1; display: flex; align-items: center; justify-content: center; }
.cg-body { flex: 1; min-height: 0; display: flex; gap: 12px; margin-top: 12px; overflow: hidden; }
.cg-workspace { flex: 1; min-width: 0; display: flex; flex-direction: column; overflow: hidden; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); box-shadow: var(--ant-box-shadow-tertiary); }
.cg-workspace-cases { border: none; border-radius: 0; background: transparent; box-shadow: none; overflow: visible; }
.cg-gen-layout { flex: 1; min-height: 0; display: flex; overflow: visible; }
.cg-drafts { flex: 1; min-width: 0; min-height: 0; overflow: visible; }
.cg-copilot { width: 380px; flex-shrink: 0; display: flex; flex-direction: column; overflow: hidden; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); box-shadow: var(--ant-box-shadow-tertiary); }
.cg-empty { flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 10px; padding: 24px; text-align: center; }
.cg-empty-title { font-size: 15px; font-weight: 600; color: var(--ant-color-text); }
.cg-empty-sub { font-size: 13px; color: var(--ant-color-text-tertiary); }
.cg-completed { display: flex; align-items: center; gap: 10px; padding: 10px 16px; background: var(--ant-color-success-bg); border-bottom: 1px solid var(--ant-color-success-border); flex-shrink: 0; flex-wrap: wrap; }
.cg-completed-icon { color: var(--ant-color-success); font-size: 20px; flex-shrink: 0; }
.cg-completed-text { min-width: 0; }
.cg-completed-title { font-size: 14px; font-weight: 600; color: var(--ant-color-text); }
.cg-completed-sub { font-size: 12px; color: var(--ant-color-text-secondary); margin-top: 2px; }
.cg-outdated-content { font-size: 13px; line-height: 1.7; color: var(--ant-color-text-secondary); margin-bottom: 18px; }
.cg-outdated-actions { display: flex; justify-content: flex-end; gap: 8px; }
.cg-history { display: flex; flex-direction: column; gap: 10px; max-height: 60vh; overflow: auto; }
.cg-history-state { display: flex; align-items: center; justify-content: center; min-height: 140px; font-size: 13px; color: var(--ant-color-text-tertiary); }
.cg-history-item { display: flex; align-items: center; gap: 12px; padding: 12px 14px; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); }
.cg-history-item.current { border-color: var(--ant-color-primary-border); background: var(--ant-color-primary-bg); }
.cg-history-main { flex: 1; min-width: 0; }
.cg-history-top { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; }
.cg-history-current { font-size: 12px; color: var(--ant-color-primary); font-weight: 500; }
.cg-history-changed { font-size: 12px; color: var(--ant-color-warning); }
.cg-history-time { margin-left: auto; font-size: 12px; color: var(--ant-color-text-tertiary); }
.cg-history-meta { display: flex; flex-wrap: wrap; gap: 12px; margin-top: 6px; font-size: 12px; color: var(--ant-color-text-secondary); }
.cg-history-error { margin-top: 4px; font-size: 12px; color: var(--ant-color-error); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cg-history-actions { display: flex; flex-direction: column; gap: 6px; flex-shrink: 0; }
@media (max-width: 1100px) {
  .cg-copilot { width: 320px; }
}
</style>
