import {onBeforeUnmount, ref} from 'vue';
import {App} from 'antdv-next';
import type {RecordStepDraft} from '@/api/MyApi/record';
import {
  cancelBrowserExploreTask,
  createBrowserExploreTask,
  getBrowserExploreTask,
  replayBrowserExploreTask,
  saveBrowserExploreTask,
  saveBrowserDraftDirect,
  validateBrowserDraft,
  getDraftLiveProgress,
  BROWSER_LIVE_OPEN_EVENT,
} from '@/api/MyApi/aiBrowserExplore';

export interface AiDraftStep extends RecordStepDraft {
  id: number;
  parentId: number;
  orderIndex: number;
  isDisable: number;
  children: AiDraftStep[];
}

export interface AiBrowserStartParams {
  startUrl: string;
  goal: string;
  environmentId?: number;
  authSceneId?: number;
}

export interface AiBrowserDraft {
  taskId: string;
  running: boolean;
  status: string;
  stage: string;
  goal: string;
  startUrl: string;
  environmentId?: number;
  authSceneId?: number;
  steps: AiDraftStep[];
  sceneName: string;
  description: string;
  saveMode: 'new' | 'append';
  parentId: number;
  targetSceneId?: number;
  syncElements: boolean;
  report: any;
  errorMessage: string;
  mcpMessage: string;
  verifiedAssertions: number;
  dirty: boolean;
  durationMs: number;
  modelRounds: number;
  inputTokens: number;
  outputTokens: number;
  expired?: boolean;
  external?: boolean;
  savedSceneId?: number;
  savedFingerprint?: string;
  storageStatePath?: string;
  skipVerifyDefault?: boolean;
  sceneSetting?: Record<string, any>;
}

export function defaultDraftSceneSetting(): Record<string, any> {
  return {
    sceneBrowserConfig: {
      browserType: 'CHROME',
      runningType: 'HEADLESS',
      windowMode: 'CUSTOMSIZE',
      windowSize: '1440x900',
      deviceType: 'PC',
    },
    setting: {
      timeout: 15,
      preExecuteWaitingTime: 0,
      waitingTimeAfterExecution: 0,
      screenshotConfiguration: 'SCREENSHOT',
      errorHandlingStrategy: 'STOP',
    },
  };
}

export function buildEffectiveSceneSetting(d: Pick<AiBrowserDraft, 'sceneSetting' | 'environmentId'>): Record<string, any> {
  const defaults = defaultDraftSceneSetting();
  const raw: Record<string, any> = d.sceneSetting || {};
  const rawEnv = raw.apiSceneConfig?.environmentId;
  const envId = rawEnv !== undefined && rawEnv !== null ? rawEnv : d.environmentId;
  return {
    ...raw,
    sceneBrowserConfig: {...defaults.sceneBrowserConfig, ...(raw.sceneBrowserConfig || {})},
    setting: {...defaults.setting, ...(raw.setting || {})},
    apiSceneConfig: {
      ...(raw.apiSceneConfig || {}),
      environmentId: envId !== undefined ? envId : null,
    },
  };
}

export interface DraftMetaPatch {
  sceneName?: string;
  description?: string;
  saveMode?: 'new' | 'append';
  parentId?: number;
  targetSceneId?: number;
  syncElements?: boolean;
}

export function defaultDraftSetting() {
  return {
    isSetting: 1,
    preExecuteWaitingTime: 0,
    waitingTimeAfterExecution: 0,
    timeout: 15,
    pauseTimeout: 30,
    errorHandlingStrategy: 'STOP',
    screenshotConfiguration: 'SCREENSHOT',
    pageInformation: '',
  };
}

let localIdSeq = 0;
const nextLocalId = () => --localIdSeq;

const reindexOrder = (list: AiDraftStep[]) => {
  list.forEach((s, i) => {
    s.orderIndex = i + 1;
    s.parentId = 0;
    s.children = [];
  });
  return list;
};

const normalizeOne = (s: any): AiDraftStep => {
  const detail = s?.stepDetail && typeof s.stepDetail === 'object' ? {...s.stepDetail} : {};
  const stepType = String(s?.stepType || detail.stepType || '').toUpperCase();
  const stepName = detail.stepName || s?.stepName || stepType;
  delete detail.parentId;
  delete detail.orderIndex;
  return {
    id: Number.isFinite(Number(s?.id)) && Number(s?.id) !== 0 ? Number(s.id) : nextLocalId(),
    stepType,
    stepName,
    parentId: 0,
    orderIndex: 0,
    isDisable: 0,
    children: [],
    stepDetail: {
      ...detail,
      stepType,
      stepName,
      setting: detail.setting || defaultDraftSetting(),
    },
  };
};

export function normalizeDraftSteps(list: any[]): AiDraftStep[] {
  if (!Array.isArray(list)) return [];
  return reindexOrder(list.map((s) => normalizeOne({...s, id: nextLocalId()})));
}

const serializeSteps = (steps: AiDraftStep[]): RecordStepDraft[] => steps.map((s) => {
  const detail = {...s.stepDetail};
  delete detail.parentId;
  delete detail.orderIndex;
  const stepName = s.stepDetail?.stepName || s.stepName;
  return {
    stepType: s.stepType,
    stepName,
    stepDetail: {
      ...detail,
      stepType: s.stepType,
      stepName,
      setting: detail.setting || defaultDraftSetting(),
    },
  };
});

export function serializeDraftSteps(steps: AiDraftStep[]): RecordStepDraft[] {
  return serializeSteps(Array.isArray(steps) ? steps : []);
}

export function draftStepsFingerprint(steps: AiDraftStep[]): string {
  return JSON.stringify(serializeDraftSteps(steps));
}

const buildDefaultName = (goal: string) => {
  const clean = (goal || '').replace(/https?:\/\/\S+/g, '').replace(/[^一-龥a-zA-Z0-9]/g, '');
  return ('AI浏览器-' + (clean.slice(0, 16) || '自动生成')).slice(0, 50);
};

const STORAGE_KEY = 'moka_ai_browser_draft_session_v1';

export function useAiBrowserDraft(options: { autoRestore?: boolean; persistSession?: boolean } = {}) {
  const {message} = App.useApp();
  const persistEnabled = options.persistSession !== false;
  let externalBatchId = nextExternalBatch();
  const draft = ref<AiBrowserDraft | null>(null);
  const workspaceVisible = ref(false);
  const replaying = ref(false);
  const liveStepResults = ref<any[]>([]);
  const saving = ref(false);
  const starting = ref(false);

  let pollTimer: ReturnType<typeof setTimeout> | null = null;
  let pollActive = false;
  let pollInFlight = false;

  const clearStorage = () => {
    if (!persistEnabled) return;
    try {
      sessionStorage.removeItem(STORAGE_KEY);
    } catch {
      // 忽略隐私模式写入异常
    }
  };

  const persist = () => {
    if (!persistEnabled) return;
    try {
      const d = draft.value;
      if (!d) {
        clearStorage();
        return;
      }
      const payload = {
        taskId: d.taskId,
        goal: d.goal,
        startUrl: d.startUrl,
        environmentId: d.environmentId,
        authSceneId: d.authSceneId,
        steps: serializeSteps(d.steps),
        sceneName: d.sceneName,
        description: d.description,
        saveMode: d.saveMode,
        parentId: d.parentId,
        targetSceneId: d.targetSceneId,
        syncElements: d.syncElements,
        report: d.report,
        status: d.status,
        dirty: d.dirty,
        verifiedAssertions: d.verifiedAssertions,
        durationMs: d.durationMs,
        mcpMessage: d.mcpMessage,
      };
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
    } catch {
      // sessionStorage 超限或不可用时忽略，不影响主流程
    }
  };

  const stopPolling = () => {
    pollActive = false;
    if (pollTimer !== null) {
      clearTimeout(pollTimer);
      pollTimer = null;
    }
  };

  const schedulePoll = (delay = 1500) => {
    if (!pollActive) return;
    if (pollTimer !== null) clearTimeout(pollTimer);
    pollTimer = setTimeout(pollOnce, delay);
  };

  const applyTaskView = (data: any, options: { updateSteps: boolean; silent?: boolean }) => {
    const d = draft.value;
    if (!d || !data) return;
    d.expired = false;
    const prevStatus = d.status;
    d.status = data.status || d.status;
    d.stage = data.stage || d.stage;
    d.durationMs = data.durationMs ?? d.durationMs;
    d.modelRounds = data.modelRounds ?? d.modelRounds;
    d.inputTokens = data.inputTokens ?? d.inputTokens;
    d.outputTokens = data.outputTokens ?? d.outputTokens;
    d.errorMessage = data.errorMessage || '';
    d.mcpMessage = data.mcpMessage || '';
    if (data.verifiedAssertions !== undefined && data.verifiedAssertions !== null) {
      d.verifiedAssertions = data.verifiedAssertions;
    }
    d.report = data.javaReplayReport || data.replayReport || d.report;

    if (data.status === 'RUNNING' || data.status === 'QUEUED') {
      d.running = true;
      persist();
      schedulePoll();
      return;
    }

    d.running = false;
    stopPolling();
    if (options.updateSteps && Array.isArray(data.steps)) {
      d.steps = normalizeDraftSteps(data.steps);
      d.dirty = false;
    }
    persist();
    if (prevStatus !== data.status && workspaceVisible.value && !options.silent) {
      if (data.status === 'VERIFIED') message.success('AI 草稿已生成并通过平台引擎回放验证');
      else if (data.status === 'REPLAY_FAILED') message.warning('探索完成，但 Java 引擎回放未通过，可在工作台修改草稿');
    }
  };

  const pollOnce = async () => {
    if (!pollActive || !draft.value || pollInFlight) return;
    pollInFlight = true;
    try {
      const res: any = await getBrowserExploreTask(draft.value.taskId);
      const data = res.data;
      if (!draft.value) return;
      if (data.status === 'CANCELLED') {
        stopPolling();
        draft.value = null;
        workspaceVisible.value = false;
        clearStorage();
        message.info('已取消本次 AI 浏览器探索');
        return;
      }
      applyTaskView(data, {updateSteps: true});
    } catch (e: any) {
      if (draft.value) {
        draft.value.running = false;
        draft.value.errorMessage = e?.message || '查询探索进度失败';
      }
      stopPolling();
      persist();
    } finally {
      pollInFlight = false;
    }
  };

  const reconcileRestoredTask = async (taskId: string) => {
    try {
      const res: any = await getBrowserExploreTask(taskId);
      const d = draft.value;
      if (!d || d.taskId !== taskId) return;
      const data = res.data;
      if (data.status === 'RUNNING' || data.status === 'QUEUED') {
        d.expired = false;
        d.running = true;
        d.stage = data.stage || d.stage;
        pollActive = true;
        schedulePoll(500);
        persist();
        return;
      }
      if (!d.dirty) {
        applyTaskView(data, {updateSteps: true, silent: true});
      } else {
        d.running = false;
        d.report = data.javaReplayReport || data.replayReport || d.report;
        d.verifiedAssertions = data.verifiedAssertions ?? d.verifiedAssertions;
        persist();
      }
    } catch {
      const d = draft.value;
      if (!d || d.taskId !== taskId) return;
      d.running = false;
      d.expired = true;
      stopPolling();
      persist();
      message.warning('本地草稿已恢复，但后端原探索任务已过期（可能重启过后端）；重新探索后可继续验证和保存');
    }
  };

  const restoreFromStorage = () => {
    let raw: any = null;
    try {
      const text = sessionStorage.getItem(STORAGE_KEY);
      if (!text) return;
      raw = JSON.parse(text);
    } catch {
      return;
    }
    if (!raw || typeof raw.taskId !== 'string' || !raw.taskId) return;
    draft.value = {
      taskId: raw.taskId,
      running: false,
      status: raw.status || 'REPLAY_FAILED',
      stage: '已从会话缓存恢复草稿',
      goal: raw.goal || '',
      startUrl: raw.startUrl || '',
      environmentId: raw.environmentId,
      authSceneId: raw.authSceneId,
      steps: normalizeDraftSteps(raw.steps),
      sceneName: raw.sceneName || buildDefaultName(raw.goal || ''),
      description: raw.description || '',
      saveMode: raw.saveMode === 'append' ? 'append' : 'new',
      parentId: Number(raw.parentId ?? 0),
      targetSceneId: raw.targetSceneId ? Number(raw.targetSceneId) : undefined,
      syncElements: raw.syncElements !== false,
      report: raw.report || null,
      errorMessage: '',
      mcpMessage: raw.mcpMessage || '',
      verifiedAssertions: raw.verifiedAssertions || 0,
      dirty: !!raw.dirty,
      durationMs: raw.durationMs || 0,
      modelRounds: 0,
      inputTokens: 0,
      outputTokens: 0,
      expired: false,
    };
    workspaceVisible.value = true;
    reconcileRestoredTask(raw.taskId);
  };

  const startTask = async (params: AiBrowserStartParams, defaultParentId = 0) => {
    if (starting.value) return false;
    starting.value = true;
    try {
      const res: any = await createBrowserExploreTask({
        goal: params.goal.trim(),
        startUrl: params.startUrl.trim(),
        environmentId: params.environmentId || undefined,
        authSceneId: params.authSceneId || undefined,
      });
      const taskId = res.data.taskId;
      window.dispatchEvent(new CustomEvent(BROWSER_LIVE_OPEN_EVENT, { detail: { token: taskId, goal: params.goal?.trim() } }));
      localStorage.setItem('moka_ai_browser_last_url', params.startUrl.trim());
      const previous = draft.value;
      stopPolling();
      if (previous?.running && previous.taskId !== taskId) {
        cancelBrowserExploreTask(previous.taskId).catch(() => {});
      }
      draft.value = {
        taskId,
        running: true,
        status: res.data.status || 'QUEUED',
        stage: '任务已提交，等待调度',
        goal: params.goal.trim(),
        startUrl: params.startUrl.trim(),
        environmentId: params.environmentId,
        authSceneId: params.authSceneId,
        steps: [],
        sceneName: buildDefaultName(params.goal),
        description: '',
        saveMode: 'new',
        parentId: Number(defaultParentId ?? 0),
        targetSceneId: undefined,
        syncElements: true,
        report: null,
        errorMessage: '',
        mcpMessage: '',
        verifiedAssertions: 0,
        dirty: false,
        durationMs: 0,
        modelRounds: 0,
        inputTokens: 0,
        outputTokens: 0,
        expired: false,
      };
      workspaceVisible.value = true;
      persist();
      pollActive = true;
      schedulePoll(500);
      return true;
    } catch {
      return false;
    } finally {
      starting.value = false;
    }
  };

  const replayDraft = async () => {
    const d = draft.value;
    if (!d || replaying.value || d.running || !d.steps.length) return false;
    if (!d.external && d.expired) {
      message.warning('后端原探索任务已过期，无法执行回放，请点击「重新探索」重新生成任务');
      return false;
    }
    const liveToken = 'rl_' + Date.now().toString(36) + Math.random().toString(36).slice(2, 8);
    window.dispatchEvent(new CustomEvent(BROWSER_LIVE_OPEN_EVENT, { detail: { token: liveToken, goal: d.goal } }));
    const stepLocalIds = d.steps.map((s) => Number(s.id));
    liveStepResults.value = [];
    let liveBusy = false;
    const liveTimer = setInterval(async () => {
      if (liveBusy) return;
      liveBusy = true;
      try {
        const lr: any = await getDraftLiveProgress(liveToken);
        const items = lr?.data?.results;
        if (Array.isArray(items)) liveStepResults.value = [...items];
      } catch {
        // 单次进度轮询失败忽略，不影响回放主流程
      } finally {
        liveBusy = false;
      }
    }, 500);

    replaying.value = true;
    try {
      const effectiveSceneSetting = buildEffectiveSceneSetting(d);
      const effectiveEnvId = effectiveSceneSetting.apiSceneConfig.environmentId || undefined;
      if (d.external) {
        const res: any = await validateBrowserDraft({
          steps: serializeSteps(d.steps),
          storageStatePath: d.storageStatePath,
          environmentId: effectiveEnvId,
          authSceneId: d.authSceneId,
          liveToken,
          stepLocalIds,
          sceneSetting: effectiveSceneSetting,
        });
        if (!draft.value) return false;
        const data = res.data || {};
        d.status = data.status || (data.passed ? 'VERIFIED' : 'REPLAY_FAILED');
        d.report = data.javaReplayReport || data.replayReport || null;
        d.verifiedAssertions = data.verifiedAssertions ?? d.verifiedAssertions;
        d.errorMessage = data.errorMessage || '';
        d.dirty = false;
        persist();
        return !!data.passed;
      }
      const res: any = await replayBrowserExploreTask(d.taskId, serializeSteps(d.steps), {
        liveToken, stepLocalIds, sceneSetting: effectiveSceneSetting,
      });
      if (!draft.value) return false;
      d.status = res.data?.status || d.status;
      d.stage = res.data?.stage || d.stage;
      d.report = res.data?.javaReplayReport || res.data?.replayReport || null;
      d.verifiedAssertions = res.data?.verifiedAssertions ?? d.verifiedAssertions;
      d.errorMessage = res.data?.errorMessage || '';
      d.dirty = false;
      persist();
      return d.status === 'VERIFIED';
    } catch {
      return false;
    } finally {
      clearInterval(liveTimer);
      replaying.value = false;
    }
  };

  const saveDraft = async (skipVerify = false, asNewCopy = false): Promise<number | null> => {
    const d = draft.value;
    if (!d || saving.value || d.running || !d.steps.length) return null;
    if (d.expired) {
      message.warning('后端原探索任务已过期，无法直接保存，请点击「重新探索」重新生成任务');
      return null;
    }
    if (d.saveMode === 'new' && !d.sceneName.trim()) {
      message.warning('请输入场景名称');
      return null;
    }
    if (d.saveMode === 'append' && !d.targetSceneId) {
      message.warning('请选择要追加的目标场景');
      return null;
    }
    saving.value = true;
    try {
      const effectiveSceneSetting = buildEffectiveSceneSetting(d);
      const effectiveEnvId = effectiveSceneSetting.apiSceneConfig.environmentId || undefined;
      if (d.external) {
        const res: any = await saveBrowserDraftDirect({
          name: d.saveMode === 'new' ? d.sceneName.trim() : undefined,
          description: d.description || undefined,
          parentId: d.saveMode === 'new' ? Number(d.parentId ?? 0) : undefined,
          sceneId: d.saveMode === 'append' ? d.targetSceneId : undefined,
          syncElementsToLibrary: d.syncElements,
          skipVerify,
          steps: serializeSteps(d.steps),
          batchId: asNewCopy ? nextExternalBatch() : externalBatchId,
          storageStatePath: d.storageStatePath,
          environmentId: effectiveEnvId,
          authSceneId: d.authSceneId,
          sceneSetting: effectiveSceneSetting,
        });
        externalBatchId = nextExternalBatch();
        const savedId = Number(res.data?.sceneId || 0) || null;
        if (savedId) {
          d.savedSceneId = savedId;
          d.savedFingerprint = draftStepsFingerprint(d.steps);
        }
        return savedId;
      }
      const res: any = await saveBrowserExploreTask(d.taskId, {
        name: d.saveMode === 'new' ? d.sceneName.trim() : undefined,
        description: d.description || undefined,
        parentId: d.saveMode === 'new' ? Number(d.parentId ?? 0) : undefined,
        sceneId: d.saveMode === 'append' ? d.targetSceneId : undefined,
        syncElementsToLibrary: d.syncElements,
        steps: serializeSteps(d.steps),
        skipVerify: skipVerify || undefined,
        sceneSetting: effectiveSceneSetting,
      });
      return Number(res.data?.sceneId || 0) || null;
    } catch {
      try {
        const view: any = await getBrowserExploreTask(d.taskId);
        applyTaskView(view.data, {updateSteps: false, silent: true});
        if (draft.value) {
          draft.value.dirty = false;
          persist();
        }
      } catch {
        // 忽略刷新失败
      }
      return null;
    } finally {
      saving.value = false;
    }
  };

  const patchMeta = (patch: DraftMetaPatch) => {
    if (!draft.value) return;
    Object.assign(draft.value, patch);
    persist();
  };

  const patchSceneConfig = (sceneSetting: Record<string, any>, environmentId?: number) => {
    if (!draft.value) return;
    draft.value.sceneSetting = sceneSetting;
    draft.value.environmentId = environmentId !== undefined ? environmentId : undefined;
    if (draft.value.sceneSetting.apiSceneConfig) {
      draft.value.sceneSetting = {
        ...draft.value.sceneSetting,
        apiSceneConfig: {
          ...draft.value.sceneSetting.apiSceneConfig,
          environmentId: environmentId !== undefined ? environmentId : null,
        },
      };
    }
    draft.value.dirty = true;
    persist();
  };

  const replaceSteps = (list: AiDraftStep[]) => {
    if (!draft.value) return;
    const next = (Array.isArray(list) ? list : []).map((s) => ({
      ...s,
      id: Number(s.id) || nextLocalId(),
      stepDetail: s.stepDetail || {},
      children: [],
    })) as AiDraftStep[];
    draft.value.steps = reindexOrder(next);
    draft.value.dirty = true;
    persist();
  };

  const insertStep = (step: RecordStepDraft, afterIndex?: number) => {
    const d = draft.value;
    if (!d) return;
    const item = normalizeOne({...step, id: nextLocalId()});
    const pos = afterIndex !== undefined && afterIndex >= 0
        ? Math.min(afterIndex + 1, d.steps.length)
        : d.steps.length;
    d.steps.splice(pos, 0, item);
    reindexOrder(d.steps);
    d.dirty = true;
    persist();
  };

  const discard = async () => {
    const d = draft.value;
    stopPolling();
    clearStorage();
    if (d?.running) {
      try {
        await cancelBrowserExploreTask(d.taskId);
      } catch {
        // 取消请求失败不阻塞本地清理
      }
    }
    draft.value = null;
    workspaceVisible.value = false;
  };

  const clearAfterSave = () => {
    stopPolling();
    clearStorage();
    draft.value = null;
    workspaceVisible.value = false;
  };

  const loadExternal = (input: {
    goal?: string;
    startUrl?: string;
    steps: any[];
    sceneName?: string;
    description?: string;
    storageStatePath?: string;
    environmentId?: number;
    authSceneId?: number;
    defaultSkipVerify?: boolean;
    savedSceneId?: number;
    savedFingerprint?: string;
    defaultParentId?: number;
  }) => {
    stopPolling();
    externalBatchId = nextExternalBatch();
    const normalizedSteps = normalizeDraftSteps(input.steps);
    draft.value = {
      taskId: '',
      external: true,
      savedSceneId: input.savedSceneId,
      savedFingerprint: input.savedSceneId
          ? (input.savedFingerprint !== undefined ? input.savedFingerprint : draftStepsFingerprint(normalizedSteps))
          : undefined,
      running: false,
      status: input.savedSceneId ? 'VERIFIED' : 'EXTERNAL_DRAFT',
      stage: '草稿已加载',
      goal: input.goal || '',
      startUrl: input.startUrl || '',
      environmentId: input.environmentId,
      authSceneId: input.authSceneId,
      steps: normalizedSteps,
      sceneName: input.sceneName || buildDefaultName(input.goal || ''),
      description: input.description || '',
      saveMode: 'new',
      parentId: Number(input.defaultParentId ?? 0),
      targetSceneId: undefined,
      syncElements: true,
      report: null,
      errorMessage: '',
      mcpMessage: '',
      verifiedAssertions: 0,
      dirty: !input.savedSceneId,
      durationMs: 0,
      modelRounds: 0,
      inputTokens: 0,
      outputTokens: 0,
      expired: false,
      storageStatePath: input.storageStatePath,
      skipVerifyDefault: input.defaultSkipVerify !== undefined ? input.defaultSkipVerify : true,
    };
    workspaceVisible.value = true;
  };

  if (options.autoRestore !== false) restoreFromStorage();

  onBeforeUnmount(() => stopPolling());

  return {
    draft,
    workspaceVisible,
    replaying,
    liveStepResults,
    saving,
    starting,
    startTask,
    replayDraft,
    saveDraft,
    patchMeta,
    patchSceneConfig,
    replaceSteps,
    insertStep,
    discard,
    clearAfterSave,
    loadExternal,
  };
}

function nextExternalBatch(): string {
  const raw = (typeof crypto !== 'undefined' && crypto.randomUUID) ? crypto.randomUUID() : `${Date.now()}-${Math.random()}`;
  return 'ext' + raw.replace(/[^a-zA-Z0-9]/g, '');
}
