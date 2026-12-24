<template>
  <div class="tp-panel">
    <!-- 顶栏：非弹窗内嵌工具栏 -->
    <Flex justify="space-between" align="center" wrap gap="small" class="tp-topbar">
      <Space :size="8" wrap>
        <span class="robot-badge"><ThunderboltOutlined /></span>
        <span class="tp-title">AI 接口用例生成</span>
        <Tag v-if="apiLabel" color="processing" class="api-tag" :title="apiLabel">{{ apiLabel }}</Tag>
        <Tag v-if="apiChanged" color="orange">接口定义已变更</Tag>
      </Space>
      <Space :size="8" wrap>
        <Button type="primary" size="small" :loading="generating" :disabled="!canStartGen" @click="openTypeDrawer()">生成新用例</Button>
        <Button type="text" size="small" title="关闭" @click="emit('close')">
          <template #icon><CloseOutlined/></template>
        </Button>
      </Space>
    </Flex>

    <Flex vertical gap="small" class="tp-body">
      <Flex v-if="generating" align="center" gap="small" class="streaming-bar">
        <Spin size="small"/>
        <TypographyText type="secondary" class="streaming-text">
          {{ activeInstruction || '正在生成用例' }} · 已生成 {{ drafts.length }} 条草稿{{ streamTailText ? ' · ' + streamTailText : '' }}
        </TypographyText>
        <Button type="link" size="small" danger class="stop-btn" @click="handleStop">停止</Button>
      </Flex>

      <!-- 单一草稿池表格（核心工作区） -->
      <Card size="small" class="pool-card" :styles="{ body: { padding: 0 } }">
        <Flex justify="space-between" align="center" wrap gap="small" class="pool-toolbar">
          <Space wrap :size="10">
            <TypographyText>共 {{ drafts.length }} 条</TypographyText>
            <TypographyText type="success">已采纳 {{ adoptedCount }} 条</TypographyText>
            <TypographyText type="secondary">试跑通过 {{ trialPassedCount }}/{{ trialDoneCount }}</TypographyText>
            <Tag v-if="dirtyIds.length" color="warning">有未同步的行内改名</Tag>
            <Button v-if="dirtyIds.length" type="link" size="small" :loading="draftSaving" @click="syncDirtyDrafts">
              保存草稿修改
            </Button>
          </Space>
          <Space wrap :size="8">
            <Popconfirm v-if="isWriteMethod" title="试跑会发送真实请求，非 GET 方法可能写入数据，确认试跑？" @confirm="runTrial()">
              <Button size="small" :loading="trialRunning" :disabled="!canTrial || !allServerDrafts.length || generating">
                批量试跑
              </Button>
            </Popconfirm>
            <Tooltip v-else :title="canTrial ? '' : '需要 auto:api:create 与 auto:api:execute 权限'">
              <Button size="small" :loading="trialRunning" :disabled="!canTrial || !allServerDrafts.length || generating" @click="runTrial()">
                批量试跑
              </Button>
            </Tooltip>
            <Button size="small" :disabled="!trialDoneCount" @click="selectTrialPassed">仅选试跑通过</Button>
            <Button type="primary" size="small" :loading="adopting" :disabled="!selectedUnadoptedCount || generating" @click="handleAdopt()">
              批量采纳（{{ selectedUnadoptedCount }}）
            </Button>
          </Space>
        </Flex>

        <div class="pool-table-box">
          <Table
              size="middle"
              :columns="draftColumns"
              :data-source="drafts"
              row-key="draftId"
              :pagination="false"
              :row-selection="rowSelection"
              :on-row="onDraftRow"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'type'">
                <Tag color="blue" :title="record.category || ''">{{ typeLabelOf(record.caseType) }}</Tag>
              </template>

              <template v-else-if="column.key === 'caseName'">
                <Space :size="4">
                  <span v-if="record.adoptedCaseId == null" @click.stop>
                    <Input
                      :value="draftDisplayName(record)"
                      size="small"
                      class="name-input"
                      @update:value="(v: string) => onDraftNameInput(record, v)"
                      @change="markDirty(record.draftId)"
                    />
                  </span>
                  <span v-else class="adopted-name">{{ draftDisplayName(record) }}</span>
                  <Tag v-if="record.adoptedCaseId != null" color="success">已入库 #{{ record.adoptedCaseId }}</Tag>
                </Space>
              </template>

              <template v-else-if="column.key === 'summary'">
                <Space :size="6" wrap>
                  <Tag v-if="record.changeType === 'NEW'" color="green">新增</Tag>
                  <Tag v-else-if="record.changeType === 'MODIFIED'" color="orange">修改</Tag>
                  <span class="summary-text" :title="record.description || overrideSummary(record)">{{ overrideSummary(record) }}</span>
                </Space>
              </template>

              <template v-else-if="column.key === 'trial'">
                <template v-if="trialResults[record.draftId]">
                  <Tag :color="trialResults[record.draftId].passed ? 'success' : 'error'">
                    {{ trialResults[record.draftId].passed ? '通过' : '未通过' }}
                  </Tag>
                  <span class="trial-sub">{{ trialResults[record.draftId].statusCode ?? '-' }} · {{ trialResults[record.draftId].responseTimeMs ?? '-' }}ms</span>
                </template>
                <span v-else class="muted">-</span>
              </template>

            </template>
          </Table>
          <div v-if="!drafts.length && !generating" class="empty-pool-tip">
            <TypographyText type="secondary">暂无草稿，点击上方「选择类型并生成」开始</TypographyText>
          </div>
        </div>
      </Card>
    </Flex>

    <!-- 类型选择抽屉：生成 / 重新生成时让用户勾选类型 -->
    <CaseTypeSelectDrawer
        v-model:open="typeDrawerOpen"
        mode="generate"
        :groups="typeGroups"
        :initial-types="drawerInitialTypes"
        @confirm="onTypeDrawerConfirm"
    />

    <!-- 草稿详情编辑抽屉（PUT /drafts 保存到草稿池） -->
    <!-- 复用用例列表同款编辑抽屉（ApiDebugForm + 调试结果区） -->
    <ApiCaseEditDrawer ref="draftEditDrawerRef" :disabled="generating" @saved="onSharedDraftDrawerSaved" />

  </div>
</template>

<script setup lang="ts">
import {computed, onBeforeUnmount, onMounted, ref} from 'vue';
import {
  App, Button, Card, Flex, Input, Popconfirm, Space, Spin, Table, Tag, Tooltip, TypographyText,
} from 'antdv-next';
import {CloseOutlined, ThunderboltOutlined} from '@ant-design/icons-vue';
import {useI18n} from 'vue-i18n';
import usePermission from '@/hooks/permission';
import {
  type ApiCaseDetail, type ApiCaseDraft, type CaseTypeGroup, type TrialRunItem,
  adoptAiApiCases, attachAiApiCaseStream, generateApiCaseStream, getAiApiCaseRecord,
  listApiCaseTypes, saveAiApiCaseDrafts, stopAiApiCaseStream,
  trialRunAiApiCases,
} from '@/api/MyApi/aiApiCase';
import CaseTypeSelectDrawer, {type TypeSelectPayload} from './CaseTypeSelectDrawer.vue';
import ApiCaseEditDrawer from '@/views/apiManager/component/ApiCaseEditDrawer.vue';
import {Body} from '@/types/domain/api/requestModel/Body';
import {BodyMode} from '@/types/domain/api/apiEnum/BodyMode';
import {RequestParameter} from '@/types/domain/api/requestModel/RequestParameter';
import {AssertParameter} from '@/types/domain/api/requestModel/AssertParameter';
import {ApiExtraction} from '@/types/domain/api/requestModel/ApiExtraction';
import {ApiAssertType} from '@/types/domain/api/apiEnum/ApiAssertType';
import {ExtractType} from '@/types/domain/api/apiEnum/ExtractType';
import {AssertRelationship} from '@/types/enum/condation/AssertRelationship';
import {ApiNodeType} from '@/types/domain/api/apiEnum/ApiNodeType';

const props = defineProps<{
  apiId: number;
  apiLabel?: string;
  apiMethod?: string;
  apiBase?: Record<string, any>;
}>();

const emit = defineEmits<{
  (e: 'close'): void;
  (e: 'adopted', caseIds: number[]): void;
}>();

const {message, modal} = App.useApp();
const permission = usePermission();

const typeGroups = ref<CaseTypeGroup[]>([]);

const detail = ref<ApiCaseDetail | null>(null);
const recordNo = ref('');
const generating = ref(false);
const streamingText = ref('');
const activeInstruction = ref('');

const sessionCaseTypes = ref<string[]>([]);
const sessionEnvId = ref<number | undefined>(undefined);

const selectedIds = ref<string[]>([]);
const dirtyIds = ref<string[]>([]);

const trialResults = ref<Record<string, TrialRunItem>>({});
const trialRunning = ref(false);
const adopting = ref(false);
const draftSaving = ref(false);

const typeDrawerOpen = ref(false);

const draftEditDrawerRef = ref<any>(null);


let abortCtrl: AbortController | null = null;
let disposed = false;

const typeLabelMap = computed<Record<string, string>>(() => {
  const map: Record<string, string> = {};
  typeGroups.value.forEach((g) => (g.children || []).forEach((c) => { map[c.code] = c.label; }));
  return map;
});

function typeLabelOf(code: string) {
  return typeLabelMap.value[code] || code || '-';
}

const apiChanged = computed(() => !!detail.value?.apiChanged);
const canStartGen = computed(() => props.apiId > 0 && !generating.value);



const poolItems = ref<ApiCaseDraft[]>([]);
const allServerDrafts = computed<ApiCaseDraft[]>(() => poolItems.value);
const drafts = computed<ApiCaseDraft[]>(() => allServerDrafts.value);
const adoptedCount = computed(() => allServerDrafts.value.filter((d) => d.adoptedCaseId != null).length);
const trialDoneCount = computed(() => Object.keys(trialResults.value).length);
const trialPassedCount = computed(() => Object.values(trialResults.value).filter((t) => t.passed).length);
const selectedUnadoptedCount = computed(() =>
  allServerDrafts.value.filter((d) => selectedIds.value.includes(d.draftId) && d.adoptedCaseId == null).length);

const draftColumns = [
  {title: '类型', key: 'type', width: 120},
  {title: '用例名称', key: 'caseName', width: 260},
  {title: '变更 / 断言摘要', key: 'summary', ellipsis: true},
  {title: '试跑状态', key: 'trial', width: 145},
];

const rowSelection = computed(() => ({
  selectedRowKeys: selectedIds.value,
  onChange: (keys: Array<string | number>) => {
    selectedIds.value = (Array.isArray(keys) ? keys : []).map(String);
  },
  getCheckboxProps: (record: ApiCaseDraft) => ({disabled: record.adoptedCaseId != null}),
}));

const canTrial = computed(() =>
  permission.hasPermission('auto:api:create') && permission.hasPermission('auto:api:execute'));
const isWriteMethod = computed(() => String(props.apiMethod || 'GET').toUpperCase() !== 'GET');

const streamTailText = computed(() => {
  const text = streamingText.value.trim();
  return text ? `：${text.slice(-48)}` : '';
});

function countOf(val: any): number {
  if (!val) return 0;
  if (Array.isArray(val)) return val.length;
  return Number(val) || 0;
}

function draftDisplayName(draft: ApiCaseDraft) {
  return draft.apiName || draft.caseName || '';
}

function onDraftNameInput(draft: ApiCaseDraft, value: string) {
  draft.apiName = value;
  draft.caseName = value;
  markDirty(draft.draftId);
}

function overrideSummary(draft: ApiCaseDraft) {
  if (draft.overrides) {
    const parts: string[] = [];
    const ov = draft.overrides || {};
    if (ov.bodyJson) parts.push('Body 覆盖');
    if (ov.setQuery?.length) parts.push(`Query 改 ${ov.setQuery.length}`);
    if (ov.setHeaders?.length) parts.push(`Header 改 ${ov.setHeaders.length}`);
    parts.push(`${(draft.assertions || draft.apiResultAssert || []).length} 条断言`);
    return parts.join(' · ');
  }
  const qCount = draft.query?.length || 0;
  const assertCount = (draft.apiResultAssert || []).length;
  const bodyMode = draft.body?.mode && draft.body.mode !== 'NONE' ? `${draft.body.mode} Body` : '';
  return [`Query ${qCount} 个`, bodyMode, `${assertCount} 条断言`].filter(Boolean).join(' · ');
}

function isCode500Outdated(err: any) {
  return Number(err?.code) === 500 && String(err?.msg || '').includes('接口定义已更新');
}

function toastAxiosError(err: any, fallback: string) {
  // 项目拦截器对业务 code != 200 已统一弹过 message.error，避免重复弹两次
  if (err && typeof err.code === 'number') return;
  message.error(err?.msg || err?.message || fallback);
}

// ==================== 初始化与历史会话 ====================

async function loadTypes() {
  try {
    const res: any = await listApiCaseTypes();
    typeGroups.value = Array.isArray(res.data) ? res.data : [];
  } catch (err) {
    toastAxiosError(err, '加载用例类型失败');
  }
}

// ==================== 类型选择抽屉（生成 / 重新生成） ====================

function openTypeDrawer() {
  if (generating.value || !props.apiId) return;
  typeDrawerOpen.value = true;
}

const drawerInitialTypes = computed(() =>
  sessionCaseTypes.value.length ? [...sessionCaseTypes.value] : []);

function onTypeDrawerConfirm(payload: TypeSelectPayload) {
  sessionCaseTypes.value = [...payload.caseTypes];

  activeInstruction.value = payload.instruction || `按所选 ${payload.caseTypes.length} 个类型生成用例`;
  recordNo.value = '';
  detail.value = null;
  poolItems.value = [];
  selectedIds.value = [];
  dirtyIds.value = [];
  runStreamTask(
    (cb, sig) => generateApiCaseStream({
      apiId: props.apiId,
      caseTypes: payload.caseTypes,
      instruction: payload.instruction,
    }, cb, sig),
    {autoSelect: true},
  );
}

// ==================== SSE 流式执行（data-result 走 onResult 回调） ====================

// ==================== 实时草稿池合并规则（3 条规则 + 重连清池） ====================
// 1) start 且 resumed=true（或 data-progress stage=RESET_POOL）→ 清空本地池；
// 2) data-case → 按 data.draftId upsert（有则替换，无则追加）；
// 3) data-progress 且 stage=REMOVE → 按 data.draftIds 过滤移除。
function clearLocalPool() {
  poolItems.value = [];
  selectedIds.value = [];
  dirtyIds.value = [];
}

function upsertPoolCase(item: ApiCaseDraft) {
  if (!item || !item.draftId) return;
  const idx = poolItems.value.findIndex((d) => d.draftId === item.draftId);
  if (idx >= 0) {
    const prev = poolItems.value[idx];
    // 服务端未显式返回 adoptedCaseId 时保留本地已有的已采纳标记
    const next = {...item, adoptedCaseId: item.adoptedCaseId ?? prev.adoptedCaseId};
    poolItems.value.splice(idx, 1, next);
  } else {
    poolItems.value.push({...item});
    if (item.adoptedCaseId == null && !selectedIds.value.includes(item.draftId)) {
      selectedIds.value = [...selectedIds.value, item.draftId];
    }
  }
}

function handlePoolStreamEvent(event: string, data: any) {
  if (event === 'data-case') {
    upsertPoolCase(data?.case ?? data);
    return;
  }
  if (event === 'data-progress') {
    if (data?.stage === 'RESET_POOL') {
      clearLocalPool();
    } else if (data?.stage === 'REMOVE') {
      const removeSet = new Set((data?.draftIds || []).map(String));
      if (!removeSet.size) return;
      poolItems.value = poolItems.value.filter((d) => !removeSet.has(d.draftId));
      selectedIds.value = selectedIds.value.filter((id) => !removeSet.has(id));
      dirtyIds.value = dirtyIds.value.filter((id) => !removeSet.has(id));
    }
  }
}

function runStreamTask(starter: (cb: any, signal: AbortSignal) => void, opts: { autoSelect?: boolean; isAttach?: boolean }) {
  abortCtrl?.abort();
  const ctrl = new AbortController();
  abortCtrl = ctrl;
  generating.value = true;
  if (!opts.isAttach) streamingText.value = '';

  const stale = () => disposed || abortCtrl !== ctrl;
  starter({
    onStart: (info: { resumed?: boolean }) => {
      if (stale()) return;
      // 重连回放（start resumed=true）：先清空本地池，随后按顺序回放 data-case/data-progress
      if (info?.resumed) clearLocalPool();
    },
    onEvent: (event: string, data: any) => {
      if (stale()) return;
      handlePoolStreamEvent(event, data);
    },
    onRecord: (no: string) => {
      if (stale()) return;
      if (no) recordNo.value = no;
    },
    onDelta: (text: string) => {
      if (stale()) return;
      streamingText.value += text;
    },
    onRestore: (full: string) => {
      if (stale()) return;
      streamingText.value = full;
    },
    onResult: async (payload: any) => {
      if (stale()) return;
      generating.value = false;
      const no = payload?.recordNo || recordNo.value;
      if (no) recordNo.value = no;
      const skipCount = countOf(payload?.skippedDuplicates);
      if (!payload?.idle && skipCount > 0) {
        message.info(`已自动跳过 ${skipCount} 条与已有用例/池内参数重复的草稿`);
      }
      if (no) await loadDetailFresh(no, {preserveSelection: true});
      streamingText.value = '';
    },
    onError: async (msg: string) => {
      if (stale()) return;
      generating.value = false;
      message.error(msg || '生成失败');
      if (recordNo.value) await loadDetailFresh(recordNo.value, {preserveSelection: true});
    },
    onStopped: async () => {
      if (stale()) return;
      generating.value = false;
      message.info('已停止生成');
      if (recordNo.value) await loadDetailFresh(recordNo.value, {preserveSelection: true});
    },
    onDone: async () => {
      if (stale() || !generating.value) return;
      generating.value = false;
      if (recordNo.value) await loadDetailFresh(recordNo.value, {preserveSelection: true});
      streamingText.value = '';
    },
  }, ctrl.signal);
}

async function handleStop() {
  const no = recordNo.value;
  if (!no) return;
  try {
    await stopAiApiCaseStream(no);
  } catch (err) {
    toastAxiosError(err, '停止生成失败');
  }
}

// ==================== 详情刷新与草稿保存 ====================

async function loadDetailFresh(no: string, opts: { autoSelect?: boolean; preserveSelection?: boolean } = {}) {
  try {
    const res: any = await getAiApiCaseRecord(no);
    const d: ApiCaseDetail = res.data;
    if (!d) return;
    detail.value = d;
    poolItems.value = [...(d.drafts || [])];
    recordNo.value = d.recordNo;
    sessionCaseTypes.value = [...(d.caseTypes || sessionCaseTypes.value)];
    if (d.envId !== undefined) sessionEnvId.value = d.envId;
    dirtyIds.value = [];

    const available = allServerDrafts.value.filter((x) => x.adoptedCaseId == null).map((x) => x.draftId);
    if (opts.preserveSelection) {
      const availSet = new Set(available);
      selectedIds.value = selectedIds.value.filter((id) => availSet.has(id));
    } else {
      selectedIds.value = available;
    }
  } catch (err) {
    toastAxiosError(err, '刷新草稿详情失败');
  }
}

function markDirty(draftId: string) {
  if (!dirtyIds.value.includes(draftId)) dirtyIds.value.push(draftId);
}

/** PUT /drafts 直接传草稿数组，服务端返回最新完整详情覆盖本地 */
async function syncDirtyDrafts(): Promise<boolean> {
  if (!recordNo.value || !dirtyIds.value.length) return true;
  draftSaving.value = true;
  try {
    const toSave = allServerDrafts.value.filter((d) => dirtyIds.value.includes(d.draftId));
    const res: any = await saveAiApiCaseDrafts(recordNo.value, toSave);
    if (res?.data) {
      await loadDetailFresh(recordNo.value, {preserveSelection: true});
      return true;
    }
    return false;
  } catch (err) {
    toastAxiosError(err, '保存草稿修改失败');
    return false;
  } finally {
    draftSaving.value = false;
  }
}

function toRequestParam(item: any): RequestParameter {
  const p = new RequestParameter();
  p.name = item?.name || '';
  p.value = item?.value !== undefined && item?.value !== null ? String(item.value) : '';
  p.disabled = !!item?.disabled;
  return p;
}

function applyParams(baseList: any[], setList?: any[], removeNames?: string[]): RequestParameter[] {
  const removeSet = new Set((removeNames || []).map(String));
  const out = (Array.isArray(baseList) ? baseList : [])
      .filter((x) => x && x.name && !removeSet.has(String(x.name)))
      .map(toRequestParam);
  (setList || []).forEach((sp: any) => {
    if (!sp?.name) return;
    const key = String(sp.name);
    const found = out.find((x) => x.name === key);
    if (found) {
      found.value = sp.value !== undefined && sp.value !== null ? String(sp.value) : '';
    } else {
      out.push(toRequestParam(sp));
    }
  });
  return out;
}

function toAssertParam(item: any): AssertParameter {
  const ap = new AssertParameter();
  const rawType = String(item?.apiAssertType || 'BODY').toUpperCase();
  ap.apiAssertType = rawType === 'STATUS_CODE' ? ApiAssertType.STATUS_CODE : ApiAssertType.BODY;
  if (Object.values(ApiAssertType).includes(rawType as ApiAssertType)) ap.apiAssertType = rawType as ApiAssertType;
  const rawRel = String(item?.assertRelationship || 'EQUALS').toUpperCase();
  const relMap: Record<string, AssertRelationship> = {
    EQ: AssertRelationship.EQUALS,
    EQUAL: AssertRelationship.EQUALS,
    NE: AssertRelationship.NOT_EQUALS,
    NEQ: AssertRelationship.NOT_EQUALS,
  };
  ap.assertRelationship = Object.values(AssertRelationship).includes(rawRel as AssertRelationship)
      ? (rawRel as AssertRelationship)
      : (relMap[rawRel] || AssertRelationship.EQUALS);
  ap.field = item?.field || '';
  ap.assertValue = item?.assertValue !== undefined && item?.assertValue !== null ? String(item.assertValue) : '';
  ap.disabled = false;
  return ap;
}

function toExtraction(item: any): ApiExtraction {
  const ex = new ApiExtraction();
  const rawType = String(item?.type || 'JSON_PATH').toUpperCase();
  ex.type = Object.values(ExtractType).includes(rawType as ExtractType) ? (rawType as ExtractType) : ExtractType.JSON_PATH;
  ex.expression = item?.expression || '';
  ex.variableName = item?.variableName || '';
  ex.defaultValue = item?.defaultValue || '';
  ex.disabled = false;
  return ex;
}

/** 草稿转 ApiDebugForm 入参：优先使用服务端物化的 request，否则用当前接口基础数据叠加 overrides */
function draftToCaseDtoForForm(draft: ApiCaseDraft) {
  // 后端 data.case 本身就是扁平 AddApiInterfaceDTO，直接以其字段为底稿
  const flatSource = draft.request && typeof draft.request === 'object'
      ? {...draft, ...draft.request}
      : {...draft};
  const base = JSON.parse(JSON.stringify(flatSource));
  const fallback = props.apiBase || {};
  const body = new Body();
  if (base.body && typeof base.body === 'object') Object.assign(body, base.body);
  else if (fallback.body && typeof fallback.body === 'object') Object.assign(body, JSON.parse(JSON.stringify(fallback.body)));

  // 若仍是早期 overrides 结构则叠加 overrides，否则扁平 draft 字段已是物化结果
  const ov = draft.overrides;
  if (ov) {
    if (ov.bodyJson !== undefined && ov.bodyJson !== '') {
      body.mode = BodyMode.JSON;
      body.json = ov.bodyJson;
      body.schemaBinding = undefined;
    }
  }

  const baseQuery = !ov ? base.query : applyParams(base.query, ov.setQuery, ov.removeQueryNames);
  const baseHeader = !ov ? base.requestHeader : applyParams(base.requestHeader, ov.setHeaders, ov.removeHeaderNames);

  const rawAsserts = Array.isArray(draft.apiResultAssert)
      ? draft.apiResultAssert
      : (Array.isArray(draft.assertions) ? draft.assertions : (base.apiResultAssert || []));
  const rawExtracts = Array.isArray(draft.associationExtraction)
      ? draft.associationExtraction
      : (Array.isArray(draft.extractions) ? draft.extractions : (base.associationExtraction || []));

  return {
    ...base,
    id: undefined,
    apiNode: base.apiNode || ApiNodeType.INTERFACE,
    apiName: draftDisplayName(draft) || base.apiName || '',
    requestMethod: base.requestMethod || fallback.requestMethod || props.apiMethod || 'GET',
    requestPath: base.requestPath || fallback.requestPath || '',
    sourceDratId: Number(props.apiBase?.id || props.apiId),
    envInfo: base.envInfo || fallback.envInfo || undefined,
    authConfig: base.authConfig || fallback.authConfig || undefined,
    query: Array.isArray(baseQuery) ? baseQuery.map(toRequestParam) : [],
    requestHeader: Array.isArray(baseHeader) ? baseHeader.map(toRequestParam) : [],
    body,
    apiResultAssert: rawAsserts.map(toAssertParam),
    associationExtraction: rawExtracts.map(toExtraction),
  };
}

function onDraftRow(record: ApiCaseDraft) {
  return { onClick: () => openDraftEdit(record) };
}

function openDraftEdit(record: ApiCaseDraft) {
  if (!recordNo.value) {
    message.warning('请先生成草稿后再编辑');
    return;
  }
  draftEditDrawerRef.value?.openDraft(draftToCaseDtoForForm(record), record, recordNo.value);
}

async function onSharedDraftDrawerSaved(payload: any) {
  if (payload?.mode !== 'draft') return;
  if (payload.detail) {
    const nextDetail = Array.isArray(payload.detail)
      ? ({ ...(detail.value || {}), drafts: payload.detail } as ApiCaseDetail)
      : payload.detail;
    detail.value = nextDetail;
    poolItems.value = [...(nextDetail.drafts || allServerDrafts.value)];
    if (payload.detail.caseTypes) sessionCaseTypes.value = [...payload.detail.caseTypes];
  } else if (recordNo.value) {
    await loadDetailFresh(recordNo.value, {preserveSelection: true});
  }
  if (payload.draftRef?.draftId) {
    dirtyIds.value = dirtyIds.value.filter((id) => id !== payload.draftRef.draftId);
  }
  computeSelectionAfterPoolChange();
}

function computeSelectionAfterPoolChange() {
  const availSet = new Set(allServerDrafts.value.filter((x) => x.adoptedCaseId == null).map((x) => x.draftId));
  selectedIds.value = selectedIds.value.filter((id) => availSet.has(id));
}

// ==================== 试跑（passed 按断言判断） ====================

async function runTrial(draftIds?: string[]) {
  if (!canTrial.value) {
    message.warning('试跑需要同时具备 auto:api:create 与 auto:api:execute 权限');
    return;
  }
  if (!recordNo.value) {
    message.warning('请先生成草稿后再试跑');
    return;
  }
  trialRunning.value = true;
  try {
    const res: any = await trialRunAiApiCases({
      recordNo: recordNo.value,
      draftIds: draftIds?.length ? draftIds : undefined,
      envId: sessionEnvId.value,
    });
    const list: TrialRunItem[] = Array.isArray(res.data) ? res.data : [];
    const next = {...trialResults.value};
    list.forEach((item) => {
      if (item?.draftId) next[item.draftId] = item;
    });
    trialResults.value = next;
    const passCount = list.filter((x) => x.passed).length;
    message.success(`试跑完成：${passCount}/${list.length} 通过`);
  } catch (err) {
    toastAxiosError(err, '试跑失败');
  } finally {
    trialRunning.value = false;
  }
}

function selectTrialPassed() {
  const ids = drafts.value
    .filter((d) => d.adoptedCaseId == null && trialResults.value[d.draftId]?.passed)
    .map((d) => d.draftId);
  if (!ids.length) {
    message.info('当前还没有试跑通过的草稿');
    return;
  }
  selectedIds.value = ids;
}

// ==================== 采纳 ====================

async function handleAdopt() {
  const ids = selectedIds.value.filter((id) =>
    allServerDrafts.value.some((d) => d.draftId === id && d.adoptedCaseId == null));
  if (!ids.length) {
    message.warning('请先勾选要采纳的草稿');
    return;
  }
  if (dirtyIds.value.length) {
    const ok = await syncDirtyDrafts();
    if (!ok) return;
  }
  const items = allServerDrafts.value.filter((d) => ids.includes(d.draftId) && d.adoptedCaseId == null);
  await doAdopt(items, false);
}

async function doAdopt(items: ApiCaseDraft[], confirmOutdated: boolean) {
  if (!recordNo.value || !items.length) return;
  adopting.value = true;
  try {
    const res: any = await adoptAiApiCases({
      recordNo: recordNo.value,
      items,
      ...(confirmOutdated ? {confirmOutdated: true} : {}),
    });
    const data = res.data || {};
    await loadDetailFresh(recordNo.value, {preserveSelection: true});
    computeSelectionAfterPoolChange();

    const savedIds: number[] = Array.isArray(data.savedIds) ? data.savedIds : [];
    const skippedCount = Number(data.skippedCount || 0);
    let msg = `成功入库 ${savedIds.length || (data.adoptedDraftIds?.length || 0)} 条用例`;
    if (skippedCount > 0 || data.duplicateNames?.length || data.duplicateDrafts?.length) {
      const names = [...(data.duplicateNames || [])];
      message.warning(`${msg}；跳过 ${skippedCount || names.length} 条（重复或同名：${names.slice(0, 3).join('、')}${names.length > 3 ? ' 等' : ''}）`);
    } else {
      message.success(msg);
    }
    emit('adopted', savedIds);
  } catch (err: any) {
    if (isCode500Outdated(err)) {
      modal.confirm({
        title: '接口已修改',
        content: '接口定义已修改，是否仍按当前预览草稿入库？',
        okText: '仍要入库',
        cancelText: '取消',
        onOk: () => doAdopt(items, true),
      });
    } else {
      toastAxiosError(err, '采纳草稿失败');
    }
  } finally {
    adopting.value = false;
  }
}

// ==================== 生命周期 ====================

onMounted(async () => {
  await loadTypes();
});

onBeforeUnmount(() => {
  disposed = true;
  // 契约：关闭面板只 abort 断本地连接，不调 /stop（后端继续跑完落库）
  abortCtrl?.abort();
});
</script>

<script lang="ts">
export default {name: 'ApiCaseTypeGenPanel'};
</script>

<style lang="less" scoped>
.tp-panel {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  background: var(--ant-color-bg-layout, var(--ant-color-fill-quaternary));
  overflow: hidden;
}

.tp-topbar {
  flex-shrink: 0;
  padding: 8px 14px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  background: var(--ant-color-bg-container);
}

.robot-badge {
  width: 26px;
  height: 26px;
  border-radius: 6px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--ant-color-primary-bg);
  color: var(--ant-color-primary);
}

.tp-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ant-color-text);
}

.api-tag {
  margin-inline-end: 0;
  max-width: 280px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tp-body {
  flex: 1;
  min-height: 0;
  padding: 10px 12px;
  overflow: hidden;
}

.hint-text {
  font-size: 12px;
}

.streaming-bar {
  flex-shrink: 0;
  padding: 6px 10px;
  border-radius: 6px;
  background: var(--ant-color-primary-bg);
}

.stop-btn {
  flex-shrink: 0;
  height: auto;
  padding: 0;
}

.streaming-text {
  flex: 1;
  min-width: 0;
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pool-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border-color: var(--ant-color-border-secondary);
}

.pool-card :deep(.ant-card-body) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.pool-toolbar {
  flex-shrink: 0;
  padding: 8px 12px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
}

.pool-table-box {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

.name-input {
  width: 175px;
}

.adopted-name {
  font-size: 13px;
}

.summary-text {
  font-size: 12px;
  color: var(--ant-color-text-secondary);
}

.trial-sub {
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
}

.muted,
.empty-text {
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
}

.op-btn {
  height: 24px;
  padding-inline: 4px;
  font-size: 12px;
}

.empty-pool-tip {
  padding: 28px 0;
  text-align: center;
}

.resp-pre {
  margin: 0;
  padding: 10px;
  max-height: 360px;
  overflow: auto;
  border-radius: 6px;
  background: var(--ant-color-fill-tertiary);
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
