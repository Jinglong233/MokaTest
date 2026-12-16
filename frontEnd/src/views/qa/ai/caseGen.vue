<template>
  <XProvider :theme="xTheme" :locale="xLocale">
  <div class="case-gen-page" v-if="projectStore.hasProjectSelected">
    <Breadcrumb :items="['menu.ai', 'menu.qa.aiCaseGen']" />
    <div class="cg-header">
      <div class="cg-header-top">
        <Space>
          <Button size="small" @click="goBack"><template #icon><IconLeft /></template> {{ $t('qa.ai.common.back') }}</Button>
          <span class="cg-req-code">{{ reqSummary?.reqCode }}</span>
          <span class="cg-req-title">{{ reqSummary?.title }}</span>
        </Space>
        <div class="cg-coverage-bar">
          <GenProgressBar
            v-if="generating && streamMode !== 'refine'"
            :stage="streamMode === 'points' ? 'points' : genStage"
            :dimensions="workbench.dimensions"
            :current-title="currentGenTitle"
            :generating="generating"
            :start-time="genStartTime"
            @stop="stopGeneration"
          />
          <template v-else-if="!inPlanMode">
            <template v-if="workbench.dimensions.length">
              <span class="cb-ok">{{ $t('qa.ai.caseGen.covered', { covered: coveredCount, total: workbench.dimensions.length }) }}</span>
              <span v-if="issueCount" class="cb-warn">{{ $t('qa.ai.caseGen.issues', { count: issueCount }) }}</span>
              <span v-if="pendingCount" class="cb-pending">{{ $t('qa.ai.caseGen.pendingGen', { count: pendingCount }) }}</span>
            </template>
            <span v-else class="cb-empty">{{ $t('qa.ai.caseGen.autoList') }}</span>
          </template>
        </div>
      </div>
      <div class="cg-header-steps">
        <Steps size="small" :current="stepCurrent" :items="stepItems" />
      </div>
    </div>

    <div class="cg-body">
      <div class="cg-workspace">
        <TestPointConfirm
          v-if="inPlanMode"
          :points="workbench.dimensions"
          :loading="planningPoints && generating"
          :refining="generating && streamMode === 'refine'"
          :busy="generating"
          :confirming="savingPoints"
          @add="addTestPoint"
          @remove="removeTestPoint"
          @confirm="confirmTestPoints"
          @regenerate="regenerateTestPoints"
        />
        <div v-else class="cg-gen-layout">
          <TestPointSidebar
            :dimensions="workbench.dimensions"
            :active-tp-id="activeTpId"
            :draft-counts="draftCounts"
            @select="selectTestPoint"
            @retry="retryDimension"
          />
          <div class="cg-drafts">
            <PointDrafts
              :drafts="filteredDrafts"
              :adopted-drafts="filteredAdopted"
              :streaming-drafts="workbench.streamingDrafts"
              :tp-title="activeDim?.title"
              :adopting="adopting"
              :dimensions="workbench.dimensions"
              @adopt-single="adoptSingle"
              @delete="deleteDraft"
              @edited="onDraftEdited"
            />
          </div>
        </div>
      </div>
      <div v-if="inPlanMode" class="cg-copilot">
        <PointChat
          ref="pointChatRef"
          :messages="planMessages"
          :generating="generating"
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
  </div>
  <NoProjectPlaceholder v-else />
  </XProvider>
</template>

<script lang="ts">
export default { name: 'AiCaseGen' };
</script>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, onBeforeUnmount } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { App, Button, Space, Steps } from 'antdv-next';
import { theme as antdTheme } from 'ant-design-vue';
import { XProvider, zh_CN as xZhCN, en_US as xEnUS } from 'ant-design-x-vue';
import { IconLeft } from '@/ui/icons';
import { APP_FONT_FAMILY, BRAND_PRIMARY } from '@/ui/antdv';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import NoProjectPlaceholder from '@/components/no-project-placeholder/index.vue';
import { useAppStore, useProjectStore } from '@/store';
import TestPointSidebar from './caseGen/TestPointSidebar.vue';
import PointDrafts from './caseGen/PointDrafts.vue';
import PointChat from './caseGen/PointChat.vue';
import GenProgressBar from './caseGen/GenProgressBar.vue';
import TestPointConfirm from './caseGen/TestPointConfirm.vue';
import {
  streamCases, streamPoints, saveTestPoints, getRecordState, getReqSummary,
  adoptAiCases, stopAiCaseStream, saveDrafts, archiveRecord,
  listAiCaseRecords, attachAiCaseStream,
} from '@/api/MyApi/aiCase';

const route = useRoute();
const router = useRouter();
const appStore = useAppStore();
const projectStore = useProjectStore();
const { t, locale } = useI18n();
const { message } = App.useApp();

// X 组件主题：沿用全局亮暗模式，品牌色与 antdv-next 对齐
const xTheme = computed(() => ({
  algorithm: appStore.theme === 'dark' ? antdTheme.darkAlgorithm : antdTheme.defaultAlgorithm,
  token: {
    colorPrimary: appStore.theme === 'dark' ? BRAND_PRIMARY.dark : BRAND_PRIMARY.light,
    borderRadius: 6,
    fontFamily: APP_FONT_FAMILY,
  },
}));
const xLocale = computed(() => (locale.value === 'en-US' ? xEnUS : xZhCN));

const reqId = computed(() => { const n = Number(route.query.reqId); return Number.isNaN(n) ? 0 : n; });
// 工作台卡片跳转可能只带 recordNo（不带 reqId）
const queryRecordNo = String(route.query.recordNo || '');

const recordNo = ref('');
const reqSummary = ref<any>(null);
const generating = ref(false);
const adopting = ref(false);
let abortCtrl: AbortController | null = null;

const workbench = reactive({
  dimensions: [] as any[],
  drafts: [] as any[],
  adoptedDrafts: [] as any[],
  streamingDrafts: [] as any[],
  audit: null as any,
  coverage: null as any,
  converged: false,
  citations: [] as any[],
});
const archivedAudit = ref<any>(null);
const isConverged = computed(() => archivedAudit.value && !archivedAudit.value.stale && archivedAudit.value.overallVerdict === 'SUFFICIENT');

const activeTpId = ref<string>('');
const activeDim = computed(() => workbench.dimensions.find((d: any) => d.id === activeTpId.value));
// BUG#6 修复：按测试点存储对话消息，切换不丢历史
const pointMessagesMap = ref<Record<string, any[]>>({});
const pointMessages = computed(() => pointMessagesMap.value[activeTpId.value] || []);
let msgUid = 0;
function pushMsg(msg: any) { msg._uid = ++msgUid; const arr = pointMessagesMap.value[activeTpId.value] || (pointMessagesMap.value[activeTpId.value] = []); arr.push(msg); }

// 测试点确认阶段：规划/确认/对话调整共用一条对话流，确认后才进入逐点生成
const planningPoints = ref(false);
const confirmingPoints = ref(false);
const savingPoints = ref(false);
const streamMode = ref<'' | 'points' | 'refine' | 'cases'>('');
const planMessages = ref<any[]>([]);
function pushPlanMsg(msg: any) { msg._uid = ++msgUid; planMessages.value.push(msg); }
const inPlanMode = computed(() => planningPoints.value || confirmingPoints.value);
const stepCurrent = computed(() => (inPlanMode.value ? 0 : 1));
const stepItems = computed(() => [
  {
    title: t('qa.ai.caseGen.stepConfirmPoints'),
    content: t('qa.ai.caseGen.stepConfirmPointsDesc'),
  },
  {
    title: t('qa.ai.caseGen.stepGenerateCases'),
    content: t('qa.ai.caseGen.stepGenerateCasesDesc'),
  },
]);
const chatPlaceholder = computed(() => (planningPoints.value
  ? t('qa.ai.caseGen.planningPlaceholder')
  : t('qa.ai.caseGen.confirmChatPlaceholder')));
const planSuggestions = computed(() => [
  t('qa.ai.caseGen.planSuggestionAddException'),
  t('qa.ai.caseGen.planSuggestionAddPermission'),
  t('qa.ai.caseGen.planSuggestionRemoveToken'),
  t('qa.ai.caseGen.planSuggestionAddThirdParty'),
]);

const pointChatRef = ref<InstanceType<typeof PointChat>>();

// ==================== 进度看板状态 ====================
// 进度指挥条：阶段 / 开始时间 / 当前生成维度名
const genStage = ref('');
const genStartTime = ref(0);
const currentGenTitle = ref('');
const chatLiveText = computed(() => {
  if (streamMode.value === 'points') return t('qa.ai.caseGen.planningPlaceholder');
  if (streamMode.value === 'refine') return t('qa.ai.caseGen.pointsRefining');
  return '';
});
function resetProgress() {
  genStage.value = '';
  currentGenTitle.value = '';
}

// 维度 → 草稿产出计数（按 coverPoints 聚合，含流式与已采纳）
const draftCounts = computed(() => {
  const map: Record<string, number> = {};
  const all = [...workbench.drafts, ...workbench.streamingDrafts, ...workbench.adoptedDrafts];
  for (const d of all) {
    for (const p of d.coverPoints || []) map[p] = (map[p] || 0) + 1;
  }
  return map;
});

// 添加测试点

// 覆盖统计
const coveredCount = computed(() => workbench.dimensions.filter((d: any) => d.status === 'COVERED').length);
const issueCount = computed(() => workbench.dimensions.filter((d: any) => d.status === 'ISSUE' || d.status === 'FAILED').length);
const pendingCount = computed(() => workbench.dimensions.filter((d: any) => d.status === 'PENDING' || d.status === 'GENERATING').length);

// 按选中测试点过滤草稿
const filteredDrafts = computed(() => {
  if (!activeTpId.value || activeTpId.value === '_init') return workbench.drafts;
  return workbench.drafts.filter((d: any) => (d.coverPoints || []).includes(activeTpId.value));
});
const filteredAdopted = computed(() => {
  if (!activeTpId.value || activeTpId.value === '_init') return workbench.adoptedDrafts;
  return workbench.adoptedDrafts.filter((d: any) => (d.coverPoints || []).includes(activeTpId.value));
});

function goBack() {
  if (String(route.query.from) === 'AiWorkbench') router.push({ name: 'AiWorkbench' });
  else router.push({ name: 'Requirement' });
}

function selectTestPoint(dim: any) {
  if (inPlanMode.value) return;
  // BUG#4 修复：生成中切换测试点先停止生成
  if (generating.value) stopGeneration();
  activeTpId.value = dim.id;
  if (!pointMessagesMap.value[dim.id]) pointMessagesMap.value[dim.id] = [];
}

// ==================== 测试点规划 / 确认 / 对话调整 ====================
function normalizePoints(data: any): any[] {
  const raw = data?.testPoints || data?.points || data?.dimensions || data?.data?.testPoints || [];
  return (Array.isArray(raw) ? raw : [])
    .map((p: any, idx: number) => ({
      id: p.id || p.tpId || `tp-${idx + 1}`,
      title: String(p.title || p.name || '').trim(),
      category: p.category || 'FUNCTION',
      status: p.status || 'PENDING',
    }))
    .filter((p: any) => p.title);
}

function startPlanningPoints(opts: { display?: string; keepRecord?: boolean } = {}) {
  if (generating.value) return;
  if (!opts.keepRecord) recordNo.value = '';
  planningPoints.value = true;
  confirmingPoints.value = false;
  streamMode.value = 'points';
  generating.value = true;
  abortCtrl = new AbortController();
  genStartTime.value = Date.now();
  resetProgress();
  workbench.dimensions = [];
  workbench.drafts = [];
  workbench.adoptedDrafts = [];
  workbench.streamingDrafts = [];
  workbench.audit = null;
  workbench.converged = false;
  activeTpId.value = '';
  planMessages.value = [];
  pushPlanMsg({ role: 'user', content: opts.display || '生成用例' });
  const assistantMsg = ref<any>({ role: 'assistant', content: '', _done: false, _placeholder: true });
  pushPlanMsg(assistantMsg.value);

  streamPoints({
    requirementId: reqId.value,
    instruction: '生成测试点',
    count: 4,
    ...(opts.keepRecord && recordNo.value ? { recordNo: recordNo.value } : {}),
  } as any, {
    onRecord: (no: string) => { if (no) recordNo.value = no; },
    onDelta: (text: string) => {
      if (assistantMsg.value._placeholder) {
        assistantMsg.value.content = text;
        assistantMsg.value._placeholder = false;
      } else {
        assistantMsg.value.content += text;
      }
      pointChatRef.value?.scrollToBottom();
    },
    onDone: (data: any) => {
      const pts = normalizePoints(data);
      workbench.dimensions = pts;
      planningPoints.value = false;
      confirmingPoints.value = true;
      generating.value = false;
      streamMode.value = '';
      resetProgress();
      assistantMsg.value._done = true;
      assistantMsg.value._placeholder = false;
      if (!assistantMsg.value.content) assistantMsg.value.content = t('qa.ai.caseGen.pointsReady', { count: pts.length });
      pointChatRef.value?.forceScrollToBottom();
    },
    onError: (msg: string) => {
      planningPoints.value = false;
      confirmingPoints.value = true;
      generating.value = false;
      streamMode.value = '';
      resetProgress();
      assistantMsg.value._done = true;
      assistantMsg.value._placeholder = false;
      assistantMsg.value.content = t('qa.ai.caseGen.pointsFailed', { msg });
      pointChatRef.value?.forceScrollToBottom();
    },
    onStopped: () => {
      planningPoints.value = false;
      confirmingPoints.value = true;
      generating.value = false;
      streamMode.value = '';
      resetProgress();
      assistantMsg.value._done = true;
      assistantMsg.value._placeholder = false;
      assistantMsg.value._stopped = true;
      if (!assistantMsg.value.content) assistantMsg.value.content = t('qa.ai.caseGen.genStopped');
      pointChatRef.value?.forceScrollToBottom();
    },
  }, abortCtrl.signal);
}

function refineTestPoints(text: string) {
  if (generating.value) return;
  pushPlanMsg({ role: 'user', content: text });
  const assistantMsg = ref<any>({ role: 'assistant', content: '', _done: false, _placeholder: true });
  pushPlanMsg(assistantMsg.value);
  generating.value = true;
  streamMode.value = 'refine';
  abortCtrl = new AbortController();

  streamPoints({
    requirementId: reqId.value,
    recordNo: recordNo.value,
    instruction: text,
    testPoints: workbench.dimensions.map((d: any) => ({
      id: d.id, title: d.title, category: d.category, status: d.status || 'PENDING',
    })),
  } as any, {
    onRecord: (no: string) => { if (no) recordNo.value = no; },
    onDelta: (chunk: string) => {
      if (assistantMsg.value._placeholder) {
        assistantMsg.value.content = chunk;
        assistantMsg.value._placeholder = false;
      } else {
        assistantMsg.value.content += chunk;
      }
      pointChatRef.value?.scrollToBottom();
    },
    onDone: (data: any) => {
      const pts = normalizePoints(data);
      if (pts.length) workbench.dimensions = pts;
      generating.value = false;
      streamMode.value = '';
      confirmingPoints.value = true;
      planningPoints.value = false;
      resetProgress();
      assistantMsg.value._done = true;
      assistantMsg.value._placeholder = false;
      if (!assistantMsg.value.content) assistantMsg.value.content = t('qa.ai.caseGen.pointsUpdated', { count: workbench.dimensions.length });
      pointChatRef.value?.forceScrollToBottom();
    },
    onError: (msg: string) => {
      generating.value = false;
      streamMode.value = '';
      ensuringPlanPanel();
      resetProgress();
      assistantMsg.value._done = true;
      assistantMsg.value._placeholder = false;
      assistantMsg.value.content = t('qa.ai.caseGen.pointsFailed', { msg });
      pointChatRef.value?.forceScrollToBottom();
    },
    onStopped: () => {
      generating.value = false;
      streamMode.value = '';
      ensuringPlanPanel();
      resetProgress();
      assistantMsg.value._done = true;
      assistantMsg.value._placeholder = false;
      assistantMsg.value._stopped = true;
      if (!assistantMsg.value.content) assistantMsg.value.content = t('qa.ai.caseGen.genStopped');
      pointChatRef.value?.forceScrollToBottom();
    },
  }, abortCtrl.signal);
}

function ensuringPlanPanel() {
  planningPoints.value = false;
  confirmingPoints.value = true;
}

let customPointSeq = 0;
function addTestPoint(title: string) {
  const text = title.trim();
  if (!text) return;
  workbench.dimensions.push({
    id: `tp-custom-${Date.now().toString(36)}-${++customPointSeq}`,
    title: text,
    category: 'FUNCTION',
    status: 'PENDING',
  });
}

function removeTestPoint(idx: number) {
  workbench.dimensions.splice(idx, 1);
}

function regenerateTestPoints() {
  if (generating.value) return;
  startPlanningPoints({ display: t('qa.ai.caseGen.regeneratePoints'), keepRecord: true });
}

async function confirmTestPoints() {
  if (generating.value || savingPoints.value) return;
  const points = workbench.dimensions.filter((d: any) => String(d.title || '').trim());
  if (!points.length) { message.warning(t('qa.ai.caseGen.confirmNeedPoint')); return; }
  if (!recordNo.value) { message.warning(t('qa.ai.caseGen.generatePointsFirst')); return; }
  savingPoints.value = true;
  try {
    await saveTestPoints(recordNo.value, points.map((d: any) => ({
      id: d.id, title: String(d.title).trim(), category: d.category || 'FUNCTION', status: 'PENDING',
    })));
    workbench.dimensions = points.map((d: any) => ({ ...d, title: String(d.title).trim(), status: 'PENDING' }));
    savingPoints.value = false;
    planningPoints.value = false;
    confirmingPoints.value = false;
    message.success(t('qa.ai.caseGen.pointsConfirmed'));
    activeTpId.value = '_init';
    pointMessagesMap.value['_init'] = [...planMessages.value];
    pushMsg({ role: 'user', content: t('qa.ai.caseGen.confirmGenerateMsg') });
    startStream({ recordNo: recordNo.value, instruction: '生成用例' });
  } catch (e: any) {
    savingPoints.value = false;
    message.error(t('qa.ai.caseGen.savePointsFailed', { msg: e?.message || t('qa.ai.common.networkError') }));
  }
}

function enterConfirmMode(content?: string) {
  planningPoints.value = false;
  confirmingPoints.value = true;
  activeTpId.value = '';
  planMessages.value = [];
  const text = content || t('qa.ai.caseGen.pointsRestored', { count: workbench.dimensions.length });
  pushPlanMsg({ role: 'assistant', content: text, _done: true });
}

// ==================== 发送（仅用于测试点调整） ====================
function onPointSend(text: string) {
  if (!text.trim() || generating.value || !inPlanMode.value) return;
  refineTestPoints(text);
}

// ==================== SSE 回调共享工厂 ====================
// startStream 与 reattachStream 共用的事件处理：阶段/维度/逐点进度驱动进度条。
// writeToBubble：保留逐点/问答流的助手消息内容写入。
function createStreamHandlers(assistantMsg: any, opts: { writeToBubble: boolean }) {
  return {
    onStage: (stage: string) => {
      genStage.value = stage;
      if (opts.writeToBubble) {
        if (stage === 'gen') assistantMsg.value.content = t('qa.ai.caseGen.generatingCases');
        if (stage === 'context') assistantMsg.value.content = t('qa.ai.caseGen.analyzingDims');
        if (stage === 'audit') assistantMsg.value.content = t('qa.ai.caseGen.auditing');
      }
      pointChatRef.value?.scrollToBottom();
    },
    onThinking: (text: string) => {
      if (!text) return;
      assistantMsg.value.thinking = (assistantMsg.value.thinking || '') + text;
      pointChatRef.value?.scrollToBottom();
    },
    onDimensions: (dims: any[]) => {
      workbench.dimensions = dims || workbench.dimensions;
      if (!activeTpId.value && workbench.dimensions.length) activeTpId.value = workbench.dimensions[0].id;
    },
    onPointStart: (d: any) => {
      const dim = workbench.dimensions.find((x: any) => x.id === d.tpId);
      if (dim) dim.status = 'GENERATING';
      currentGenTitle.value = d.title || '';
      if (opts.writeToBubble && d.tpId === activeTpId.value) assistantMsg.value.content = t('qa.ai.caseGen.generatingDim', { title: d.title });
      pointChatRef.value?.scrollToBottom();
    },
    onPointDone: (d: any) => {
      const dim = workbench.dimensions.find((x: any) => x.id === d.tpId);
      if (dim) dim.status = d.failed ? 'FAILED' : 'COVERED';
    },
    onCase: (draft: any) => {
      workbench.streamingDrafts.push(draft);
    },
    onAudit: (audit: any) => {
      workbench.audit = { ...audit, time: new Date().toLocaleTimeString() };
    },
  };
}

/** onResult 公共落库：草稿池/维度/审计（含 poolDrafts 为空时 streamingDrafts 兜底） */
function applyResultData(data: any) {
  if (data.poolDrafts && data.poolDrafts.length > 0) {
    workbench.drafts = data.poolDrafts.map((x: any) => ({ ...x, _selected: true, _adoptStatus: null, _round: x._round || 1 }));
  } else if (workbench.streamingDrafts.length > 0) {
    workbench.drafts = workbench.streamingDrafts.map((x: any) => ({ ...x, _selected: true, _adoptStatus: null, _round: x._round || 1 }));
  }
  if (data.dimensions) workbench.dimensions = data.dimensions;
  if (data.audit) workbench.audit = { ...data.audit, time: new Date().toLocaleTimeString() };
  workbench.streamingDrafts = [];
  workbench.citations = data.citations || [];
  workbench.converged = false;
}

/** 完成总结文案：逐点路径显示当前测试点草稿数，批量路径显示全局维度统计 */
function dimSummaryText(data: any): string {
  if (data.type === 'point') {
    const count = data.pointCaseCount || 0;
    return t('qa.ai.caseGen.pointDraftsDone', { count });
  }
  const dimTotal = workbench.dimensions.length;
  const dimCovered = coveredCount.value;
  const issueC = issueCount.value;
  return dimTotal
    ? (issueC
      ? t('qa.ai.caseGen.dimSummaryWithIssue', { total: dimTotal, covered: dimCovered, issues: issueC })
      : t('qa.ai.caseGen.dimSummary', { total: dimTotal, covered: dimCovered }))
    : t('qa.ai.caseGen.draftsGenerated', { count: workbench.drafts.length });
}

function startStream(body: any) {
  generating.value = true;
  streamMode.value = 'cases';
  abortCtrl = new AbortController();
  genStartTime.value = Date.now();
  resetProgress();
  const isPointMode = !!body.targetTpId;
  const assistantMsg = ref<any>({
    role: 'assistant', content: '', _done: false, _placeholder: true,
    _isQa: false,
  });
  pushMsg(assistantMsg.value);
  workbench.streamingDrafts = [];
  const shared = createStreamHandlers(assistantMsg, { writeToBubble: isPointMode });

  streamCases(body, {
    onRecord: (no: string) => { recordNo.value = no || ''; },
    ...shared,
    onDelta: (text: string) => {
      // Agent 流式文字：替换占位符或追加
      if (assistantMsg.value._placeholder) {
        assistantMsg.value.content = text;
        assistantMsg.value._placeholder = false;
      } else {
        assistantMsg.value.content += text;
      }
      pointChatRef.value?.scrollToBottom();
    },
    onTool: (d: any) => {
      // Agent 工具调用开始：插入状态行（不干扰后续 delta 文字）
      assistantMsg.value._placeholder = false;
      assistantMsg.value.content += `\n\n> ${t('qa.ai.tool.genericPending', { name: d.tool })}\n\n`;
      pointChatRef.value?.scrollToBottom();
    },
    onResult: (data: any) => {
      generating.value = false;
      streamMode.value = '';
      resetProgress();
      assistantMsg.value._done = true;
      if (data.type === 'qa') {
        assistantMsg.value._isQa = true;
        pointChatRef.value?.forceScrollToBottom();
        return;
      }
      applyResultData(data);
      if ((!activeTpId.value || activeTpId.value === '_init') && workbench.dimensions.length) {
        activeTpId.value = workbench.dimensions[0].id;
        if (!pointMessagesMap.value[activeTpId.value]) pointMessagesMap.value[activeTpId.value] = [];
      }
      // 只有当 delta 未写入文字时才覆盖（V2 批量路径），逐点路径的 delta 文字保留
      if (assistantMsg.value._placeholder) {
        assistantMsg.value.content = dimSummaryText(data);
      }
      pointChatRef.value?.forceScrollToBottom();
    },
    onError: (msg: string) => {
      // 断线重连：检测“连接已结束”自动重连
      if (recordNo.value && msg.includes('连接已结束')) {
        reattachStream(assistantMsg);
        return;
      }
      generating.value = false;
      streamMode.value = '';
      resetProgress();
      assistantMsg.value._done = true;
      assistantMsg.value.content = t('qa.ai.caseGen.genFailed', { msg });
      message.error(assistantMsg.value.content);
      pointChatRef.value?.forceScrollToBottom();
    },
    onStopped: () => {
      generating.value = false;
      streamMode.value = '';
      resetProgress();
      assistantMsg.value._done = true;
      if (workbench.streamingDrafts.length) {
        workbench.drafts = [...workbench.drafts, ...workbench.streamingDrafts.map((d: any) => ({ ...d, _selected: true, _adoptStatus: null }))];
        assistantMsg.value.content = t('qa.ai.caseGen.genStoppedWithDrafts', { count: workbench.streamingDrafts.length });
        workbench.streamingDrafts = [];
      } else {
        assistantMsg.value.content = t('qa.ai.caseGen.genStopped');
      }
      message.info(assistantMsg.value.content);
      pointChatRef.value?.forceScrollToBottom();
    },
  }, abortCtrl.signal);
}

function stopGeneration() {
  const wasPlan = inPlanMode.value;
  if (recordNo.value) {
    // 逐点对话停止：带上当前 tpId，后端按 recordNo_tpId 精确取消该测试点的生成缓冲
    const tpId = activeTpId.value && activeTpId.value !== '_init' && !wasPlan ? activeTpId.value : undefined;
    stopAiCaseStream(recordNo.value, tpId).catch(() => {});
  }
  if (abortCtrl) { abortCtrl.abort(); abortCtrl = null; }
  generating.value = false;
  streamMode.value = '';
  resetProgress();
  const msgs = wasPlan ? planMessages.value : pointMessages.value;
  const last = msgs[msgs.length - 1];
  if (last && last.role === 'assistant' && !last._done) {
    last._done = true;
    last._stopped = true;
    last._placeholder = false;
    if (!last.content || last.content === t('qa.ai.caseGen.generating')) last.content = t('qa.ai.caseGen.genStopped');
  }
  if (wasPlan) {
    planningPoints.value = false;
    confirmingPoints.value = true;
  }
  pointChatRef.value?.forceScrollToBottom();
}

/** 断线重连：通过 attachAiCaseStream 恢复 SSE 连接，后端回放 buffer 事件 */
function reattachStream(assistantMsg: any) {
  if (!recordNo.value) return;
  abortCtrl = new AbortController();
  const shared = createStreamHandlers(assistantMsg, { writeToBubble: false });
  attachAiCaseStream(recordNo.value, {
    onRestore: (fullText: string) => {
      // 后端回放全量已累积文本，恢复 assistant 消息内容
      if (fullText) {
        assistantMsg.value.content = fullText;
        assistantMsg.value._placeholder = false;
      }
      pointChatRef.value?.scrollToBottom();
    },
    ...shared,
    onResult: (data: any) => {
      generating.value = false;
      streamMode.value = '';
      resetProgress();
      assistantMsg.value._done = true;
      applyResultData(data);
      if ((!activeTpId.value || activeTpId.value === '_init') && workbench.dimensions.length) {
        activeTpId.value = workbench.dimensions[0].id;
        if (!pointMessagesMap.value[activeTpId.value]) pointMessagesMap.value[activeTpId.value] = [];
      }
      assistantMsg.value.content = dimSummaryText(data);
      pointChatRef.value?.forceScrollToBottom();
    },
    onError: (msg: string) => {
      if (msg === '__STOPPED__') {
        // 后端确认已停止：必须复位生成状态，否则永久卡在生成中
        generating.value = false;
        streamMode.value = '';
        resetProgress();
        assistantMsg.value._done = true;
        assistantMsg.value._stopped = true;
        return;
      }
      generating.value = false;
      streamMode.value = '';
      resetProgress();
      assistantMsg.value._done = true;
      assistantMsg.value.content = t('qa.ai.caseGen.resumeFailed', { msg });
      message.error(assistantMsg.value.content);
      pointChatRef.value?.forceScrollToBottom();
    },
    onExpired: () => {
      generating.value = false;
      streamMode.value = '';
      resetProgress();
      // 记录已结束/缓冲已过期：清掉"正在生成…"占位气泡，从 DB 恢复最终状态
      assistantMsg.value._done = true;
      if (assistantMsg.value._placeholder) {
        for (const key of Object.keys(pointMessagesMap.value)) {
          const arr = pointMessagesMap.value[key];
          const idx = arr.indexOf(assistantMsg.value);
          if (idx >= 0) { arr.splice(idx, 1); break; }
        }
      }
      getRecordState(recordNo.value).then((res: any) => {
        if (res.data) restoreFromRecord(res.data);
      }).catch(() => {});
    },
  }, abortCtrl.signal);
}

/** FAILED 维度重试：对该维度发逐点重生 */
function retryDimension(dim: any) {
  if (generating.value || !recordNo.value) return;
  activeTpId.value = dim.id;
  if (!pointMessagesMap.value[dim.id]) pointMessagesMap.value[dim.id] = [];
  const text = t('qa.ai.caseGen.retryInstruction', { title: dim.title });
  pushMsg({ role: 'user', content: text });
  startStream({ recordNo: recordNo.value, targetTpId: dim.id, instruction: text });
}

// ==================== 采纳 ====================
async function adoptSingle(draft: any) {
  draft._adoptStatus = 'submitting';
  try {
    const res: any = await adoptAiCases({
      recordNo: recordNo.value,
      items: [{ draftId: draft.draftId, caseName: draft.caseName, preCondition: draft.preCondition, testSteps: draft.testSteps, caseType: draft.caseType, priority: draft.priority, tags: draft.tags, expectDuration: draft.expectDuration }] as any,
    });
    const saved = (res.data?.savedList || []).find((s: any) => s.draftId === draft.draftId);
    if (saved) {
      draft._adoptStatus = 'success'; draft._caseCode = saved.caseCode || '';
      const idx = workbench.drafts.indexOf(draft);
      if (idx >= 0) { workbench.drafts.splice(idx, 1); workbench.adoptedDrafts.push(draft); if (recordNo.value) saveDrafts(recordNo.value, workbench.drafts).catch(() => {}); }
      pushMsg({ role: 'assistant', content: t('qa.ai.caseGen.adoptedMsg', { name: draft.caseName, code: saved.caseCode || '' }), _done: true });
    } else {
      draft._adoptStatus = 'skipped'; draft._skipReason = t('qa.ai.caseGen.alreadyAdopted');
    }
    pointChatRef.value?.forceScrollToBottom();
  } catch (e: any) {
    draft._adoptStatus = 'failed'; message.error(e?.message || t('qa.ai.common.adoptFailed'));
  }
}

function deleteDraft(draft: any) {
  const idx = workbench.drafts.indexOf(draft);
  if (idx >= 0) workbench.drafts.splice(idx, 1);
  if (recordNo.value) saveDrafts(recordNo.value, workbench.drafts).catch(() => {});
}

function onDraftEdited(draft: any) {
  draft.manuallyEdited = true;
  if (recordNo.value) {
    saveDrafts(recordNo.value, workbench.drafts).catch((e: any) => {
      message.error(t('qa.ai.caseGen.draftSaveFailed', { msg: e?.message || t('qa.ai.common.networkError') }));
    });
  }
}

// ==================== 恢复 ====================
// 同一记录只重建一次对话消息（onMounted 恢复与 onExpired 兜底可能重复触发）
let restoredRecordNo = '';
async function restoreFromRecord(state: any) {
  if (!state) return;
  const alreadyRestored = !!state.recordNo && state.recordNo === restoredRecordNo;
  if (state.recordNo) restoredRecordNo = state.recordNo;
  recordNo.value = state.recordNo || '';
  // BUG#2 修复：优先用后端派生的 dimensions（含 COVERED/FAILED 状态），不用原始 testPoints
  if (state.dimensions) {
    workbench.dimensions = state.dimensions;
  } else if (state.stagePayload) {
    try {
      const payload = JSON.parse(state.stagePayload);
      if (payload.testPoints) {
        workbench.dimensions = payload.testPoints.map((x: any) => typeof x === 'string' ? JSON.parse(x) : x);
      }
    } catch {}
  }
  if (workbench.dimensions.length && !activeTpId.value) activeTpId.value = workbench.dimensions[0].id;
  // 对话历史留存：从 rounds 重建按测试点存储的消息（同一记录只重建一次，防重复）
  if (!alreadyRestored && state.rounds && Array.isArray(state.rounds)) {
    for (const round of state.rounds) {
      // #17: 从 instruction 前缀 [TP:xxx] 解析 tpId，没标记的归到 _init
      const tpMatch = String(round.instruction || '').match(/^\[TP:(.+?)\]/);
      const tpId = tpMatch ? tpMatch[1] : (round.tpId || '_init');
      const cleanInstruction = tpMatch ? String(round.instruction).replace(/^\[TP:.+?\]/, '') : round.instruction;
      if (round.instruction) {
        if (!pointMessagesMap.value[tpId]) pointMessagesMap.value[tpId] = [];
        pointMessagesMap.value[tpId].push({ role: 'user', content: String(cleanInstruction), _done: true, _uid: ++msgUid });
      }
      if (round.status === 'DONE' && round.type === 'gen') {
        if (!pointMessagesMap.value[tpId]) pointMessagesMap.value[tpId] = [];
        const d = round.drafts instanceof Array ? round.drafts : [];
        pointMessagesMap.value[tpId].push({ role: 'assistant', content: t('qa.ai.caseGen.draftsGenerated', { count: d.length }), _done: true, _uid: ++msgUid });
      } else if (round.status === 'FAILED') {
        if (!pointMessagesMap.value[tpId]) pointMessagesMap.value[tpId] = [];
        pointMessagesMap.value[tpId].push({ role: 'assistant', content: t('qa.ai.caseGen.genFailedPlain'), _done: true, _uid: ++msgUid });
      } else if (round.status === 'STOPPED') {
        const tpId = round.tpId || '_init';
        if (!pointMessagesMap.value[tpId]) pointMessagesMap.value[tpId] = [];
        pointMessagesMap.value[tpId].push({ role: 'assistant', content: t('qa.ai.caseGen.genStopped'), _done: true, _uid: ++msgUid });
      } else if (round.type === 'qa' && round.rawText) {
        const tpId = round.tpId || '_init';
        if (!pointMessagesMap.value[tpId]) pointMessagesMap.value[tpId] = [];
        pointMessagesMap.value[tpId].push({ role: 'assistant', content: String(round.rawText), _done: true, _isQa: true, _uid: ++msgUid });
      }
    }
  }
  if (state.stagePayload) {
    try {
      const payload = JSON.parse(state.stagePayload);
      if (payload.pool) {
        // pool 中的草稿都是未采纳的（后端 removeAdoptedFromPool 已清理）
        workbench.drafts = payload.pool.map((x: any) => {
          const d = typeof x === 'string' ? JSON.parse(x) : x;
          return { ...d, _selected: true, _adoptStatus: null };
        });
      }
    } catch {}
  }
}

/** 判断记录是否仍在生成中（决定静态恢复后是否重连续流，而不是另起新生成） */
function isGeneratingState(state: any): boolean {
  if (!state) return false;
  if (state.currentStage === 'CASE_GEN' || state.currentStage === 'POINTS_GEN') return true;
  const latest = state.latestRound;
  return !!latest && latest.status === 'RUNNING';
}

/** 记录仍在生成中：静态恢复落库内容后重连续流（不另起新生成，避免同一需求并行两个生成任务） */
function resumeActiveStream() {
  generating.value = true;
  streamMode.value = 'cases';
  planningPoints.value = false;
  confirmingPoints.value = false;
  genStartTime.value = Date.now();
  resetProgress();
  if (!activeTpId.value) activeTpId.value = '_init';
  if (!pointMessagesMap.value[activeTpId.value]) pointMessagesMap.value[activeTpId.value] = [];
  const assistantMsg = ref<any>({
    role: 'assistant', content: '', _done: false, _placeholder: true,
    _isQa: false,
  });
  pushMsg(assistantMsg.value);
  reattachStream(assistantMsg);
}

onMounted(async () => {
  if (reqId.value) {
    try {
      const res: any = await getReqSummary(reqId.value);
      reqSummary.value = res.data;
      archivedAudit.value = res.data?.archivedAudit || null;
    } catch {}
    // 检查是否有活跃记录（断线恢复）；卡片跳转带了 recordNo 时优先匹配该记录
    try {
      const recordsRes: any = await listAiCaseRecords(reqId.value);
      const records = recordsRes.data || [];
      const active = records.find((r: any) => r.status === 'ACTIVE' && (!queryRecordNo || r.recordNo === queryRecordNo))
        || records.find((r: any) => r.status === 'ACTIVE');
      if (active) {
        const stateRes: any = await getRecordState(active.recordNo);
        restoreFromRecord(stateRes.data);
        // 仍在生成中：重连 SSE 续流后直接返回，绝不触发新生成
        if (isGeneratingState(stateRes.data)) {
          resumeActiveStream();
          return;
        }
        // 测试点草案已生成待确认：恢复确认面板与对话，不自动开始生成用例
        if (stateRes.data?.currentStage === 'POINTS_CONFIRM') {
          enterConfirmMode();
          return;
        }
        // 有可恢复的测试点/草稿时跳过自动触发（正常断线恢复）；陈旧空记录继续触发
        if (workbench.dimensions.length > 0 || workbench.drafts.length > 0) return;
      }
    } catch {}
    // 新需求：先由 AI 生成测试点草案，用户确认或对话调整后再开始生成用例
    startPlanningPoints();
    return;
  }
  // 仅带 recordNo 进入（工作台卡片跳转）：按记录恢复状态；进行中则重连续流。
  // 无 reqId 时后端现有接口拿不到需求摘要，头部需求信息留空，且绝不自动发起新生成
  if (queryRecordNo) {
    try {
      const stateRes: any = await getRecordState(queryRecordNo);
      if (stateRes.data) {
        restoreFromRecord(stateRes.data);
        if (isGeneratingState(stateRes.data)) {
          resumeActiveStream();
        } else if (stateRes.data.currentStage === 'POINTS_CONFIRM') {
          enterConfirmMode();
        }
      }
    } catch {}
  }
});

onBeforeUnmount(() => { if (abortCtrl) abortCtrl.abort(); });
</script>

<style scoped>
.case-gen-page { padding: 0 20px 20px; height: var(--page-container-height, calc(100vh - 60px)); display: flex; flex-direction: column; }
.cg-header { display: flex; flex-direction: column; flex-shrink: 0; margin-top: 8px; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); box-shadow: var(--ant-box-shadow-tertiary); overflow: hidden; }
.cg-header-top { display: flex; justify-content: space-between; align-items: center; padding: 0 16px; height: 48px; }
.cg-header-steps { padding: 8px 20px 10px; border-top: 1px solid var(--ant-color-border-secondary); background: var(--ant-color-fill-quaternary); }
.cg-req-code { font-size: 12px; color: var(--ant-color-text-tertiary); }
.cg-req-title { font-size: 16px; font-weight: 600; color: var(--ant-color-text); }
.cg-coverage-bar { flex: 1; display: flex; align-items: center; justify-content: center; gap: 12px; font-size: 12px; margin: 0 16px; min-width: 0; }
.cb-ok { color: var(--ant-color-success); font-weight: 600; }
.cb-warn { color: var(--ant-color-warning); }
.cb-pending { color: var(--ant-color-text-tertiary); }
.cb-empty { color: var(--ant-color-text-quaternary); }
.cg-body { flex: 1; min-height: 0; display: flex; gap: 12px; margin-top: 12px; overflow: hidden; }
.cg-workspace { flex: 1; min-width: 0; display: flex; flex-direction: column; overflow: hidden; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); box-shadow: var(--ant-box-shadow-tertiary); }
.cg-gen-layout { flex: 1; min-height: 0; display: flex; overflow: hidden; }
.cg-drafts { flex: 1; min-width: 0; min-height: 0; overflow: hidden; }
.cg-copilot { width: 380px; flex-shrink: 0; display: flex; flex-direction: column; overflow: hidden; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); box-shadow: var(--ant-box-shadow-tertiary); }
@media (max-width: 1100px) {
  .cg-copilot { width: 320px; }
}
</style>
