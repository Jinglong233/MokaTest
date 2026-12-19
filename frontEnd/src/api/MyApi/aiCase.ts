import axios from 'axios';
import { getToken } from '@/utils/auth';
import { useTeamStore } from '@/store/modules/team';
import { useProjectStore } from '@/store/modules/project';

/**
 * AI 用例生成接口。
 * 流式接口使用 fetch 读取事件流，普通接口走 axios 并复用全局拦截器。
 */

export interface CaseGenTestPoint {
  tpId?: string;
  title: string;
  description?: string;
  sourceRefs?: string[];
  included?: boolean;
  sort?: number;
  caseStatus?: string | null;
  caseError?: string | null;
}

export interface CaseGenCaseDraft {
  draftId?: string;
  tpId: string;
  caseName: string;
  preCondition?: string | null;
  testSteps?: { step: string; expected: string }[];
  caseType?: string;
  priority?: string;
  tags?: string | null;
  status?: string;
  adoptedCaseId?: number | null;
}

export interface CaseGenTaskDetail {
  recordNo: string;
  requirementId: number;
  status: 'POINTS_GENERATING' | 'POINTS_PENDING_CONFIRM' | 'POINTS_CONFIRMED' | 'CASES_GENERATING' | 'CASES_PENDING_REVIEW' | 'COMPLETED' | string;
  statusLabel?: string;
  requirementChanged?: boolean;
  inputSnapshot?: any;
  testPointsDraft?: CaseGenTestPoint[];
  testPointsConfirmed?: CaseGenTestPoint[];
  caseDrafts?: CaseGenCaseDraft[];
  lastError?: string | null;
  pointsConfirmUserId?: number | null;
  pointsConfirmTime?: string | null;
  adoptUserId?: number | null;
  adoptTime?: string | null;
  createUserId?: number;
  createTime?: string;
  updateTime?: string;
  activeStream?: boolean;
  currentTpId?: string | null;
}

export interface CaseGenTaskSummary {
  recordNo: string;
  requirementId: number;
  status: string;
  statusLabel?: string;
  requirementChanged?: boolean;
  testPointCount?: number;
  includedPointCount?: number;
  activeDraftCount?: number;
  adoptedCaseCount?: number;
  lastError?: string | null;
  adoptTime?: string | null;
  createTime?: string;
  updateTime?: string;
  activeStream?: boolean;
}

export interface CaseGenStreamCallbacks {
  onRecord?: (recordNo: string) => void;
  onStage?: (stage: string) => void;
  onDelta?: (text: string) => void;
  onPointStart?: (data: { tpId: string; title: string }) => void;
  onCase?: (draft: CaseGenCaseDraft) => void;
  onPointDone?: (data: { tpId: string; status: string; caseCount: number; error?: string }) => void;
  onResult?: (detail: CaseGenTaskDetail) => void;
  onError?: (message: string) => void;
  onStopped?: (message: string) => void;
}

function buildHeaders(withJson = true): Record<string, string> {
  const headers: Record<string, string> = {};
  if (withJson) headers['Content-Type'] = 'application/json';
  const token = getToken();
  if (token) headers.Authorization = token as string;
  const teamId = useTeamStore().teamId;
  if (teamId) headers['X-Team-Id'] = String(teamId);
  const projectId = useProjectStore().projectId;
  if (projectId) headers['X-Project-Id'] = String(projectId);
  return headers;
}

const BASE = (import.meta.env.VITE_API_BASE_URL || '/') + 'api/qa/ai/case';

function recordPath(recordNo: string): string {
  return encodeURIComponent(recordNo);
}

function parseJson<T = any>(text: string, fallback: T): T {
  try {
    return JSON.parse(text) as T;
  } catch {
    return fallback;
  }
}

function errorFromBody(body: any, fallback: string): string {
  if (body && typeof body === 'object') return body.msg || body.message || fallback;
  return fallback;
}

async function readStreamError(resp: Response): Promise<string> {
  try {
    const text = await resp.text();
    if (!text) return `请求失败（HTTP ${resp.status}）`;
    const body = parseJson<any>(text, null);
    return errorFromBody(body, text || `请求失败（HTTP ${resp.status}）`);
  } catch {
    return `请求失败（HTTP ${resp.status}）`;
  }
}

async function consumeEventStream(resp: Response, callbacks: CaseGenStreamCallbacks, signal?: AbortSignal) {
  const contentType = resp.headers.get('content-type') || '';
  if (!resp.ok || !contentType.includes('text/event-stream')) {
    callbacks.onError?.(await readStreamError(resp));
    return;
  }
  if (!resp.body) {
    callbacks.onError?.('响应数据为空');
    return;
  }
  const reader = resp.body.getReader();
  const decoder = new TextDecoder('utf-8');
  let buffer = '';
  let terminalReceived = false;

  const dispatchFrame = (frame: string) => {
    let eventName = '';
    const dataLines: string[] = [];
    for (const line of frame.split('\n')) {
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim();
      } else if (line.startsWith('data:')) {
        const value = line.slice(5);
        dataLines.push(value.startsWith(' ') ? value.slice(1) : value);
      }
    }
    if (!eventName || !dataLines.length) return;
    const data = dataLines.join('\n');

    if (eventName === 'delta') {
      let text = data;
      try {
        const parsed = JSON.parse(data);
        text = typeof parsed === 'string' ? parsed : data;
      } catch {
        text = data;
      }
      callbacks.onDelta?.(text);
    } else if (eventName === 'record') {
      const parsed = parseJson<any>(data, null);
      const recordNo = parsed?.recordNo;
      if (recordNo) callbacks.onRecord?.(String(recordNo));
    } else if (eventName === 'stage') {
      const parsed = parseJson<any>(data, null);
      if (parsed?.stage) callbacks.onStage?.(String(parsed.stage));
    } else if (eventName === 'point_start') {
      const parsed = parseJson<any>(data, null);
      if (parsed) callbacks.onPointStart?.(parsed);
    } else if (eventName === 'case') {
      const parsed = parseJson<any>(data, null);
      if (parsed) callbacks.onCase?.(parsed);
    } else if (eventName === 'point_done') {
      const parsed = parseJson<any>(data, null);
      if (parsed) callbacks.onPointDone?.(parsed);
    } else if (eventName === 'result') {
      terminalReceived = true;
      const parsed = parseJson<any>(data, null);
      if (parsed) callbacks.onResult?.(parsed);
      else callbacks.onError?.('结果解析失败');
    } else if (eventName === 'error') {
      terminalReceived = true;
      callbacks.onError?.(data || '生成失败');
    } else if (eventName === 'stopped') {
      terminalReceived = true;
      callbacks.onStopped?.(data || '');
    }
  };

  for (;;) {
    if (signal?.aborted) return;
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    buffer = buffer.replace(/\r\n/g, '\n');
    let idx: number;
    while ((idx = buffer.indexOf('\n\n')) >= 0) {
      const frame = buffer.slice(0, idx);
      buffer = buffer.slice(idx + 2);
      dispatchFrame(frame);
    }
  }
  if (!terminalReceived) {
    callbacks.onError?.('连接已结束但未收到完成事件，请刷新后重试');
  }
}

async function streamFetch(
  input: string,
  init: RequestInit,
  callbacks: CaseGenStreamCallbacks,
  signal?: AbortSignal,
) {
  try {
    const resp = await fetch(input, { ...init, signal });
    await consumeEventStream(resp, callbacks, signal);
  } catch (e: any) {
    if (e?.name !== 'AbortError') {
      callbacks.onError?.(e?.message || '网络异常');
    }
  }
}

/**
 * 生成或调整测试点。
 * @param body 新建时传 requirementId，调整已有任务时传 recordNo，可附带调整指令 instruction
 * @param callbacks 流式事件回调
 * @param signal 取消请求信号
 */
export function streamTestPoints(
  body: { requirementId?: number; recordNo?: string; instruction?: string },
  callbacks: CaseGenStreamCallbacks,
  signal?: AbortSignal,
) {
  const payload: Record<string, any> = {};
  if (body.recordNo && body.recordNo.trim()) payload.recordNo = body.recordNo.trim();
  if (body.requirementId != null) payload.requirementId = body.requirementId;
  if (body.instruction && body.instruction.trim()) payload.instruction = body.instruction.trim();
  return streamFetch(`${BASE}/points/stream`, {
    method: 'POST',
    headers: buildHeaders(),
    body: JSON.stringify(payload),
  }, callbacks, signal);
}

/**
 * 保存测试点草稿，请求体为测试点数组本身。
 * @param recordNo 任务编号
 * @param testPoints 完整的测试点草稿列表
 */
export function saveTestPoints(recordNo: string, testPoints: CaseGenTestPoint[]) {
  return axios.put(`${BASE}/record/${recordPath(recordNo)}/testPoints`, testPoints);
}

/**
 * 确认测试点，确认服务端已保存的草稿。
 * @param recordNo 任务编号
 * @param confirmOutdated 需求已变化时是否确认按原需求快照继续
 */
export function confirmTestPoints(recordNo: string, confirmOutdated = false) {
  return axios.post(`${BASE}/record/${recordPath(recordNo)}/testPoints/confirm`, confirmOutdated ? { confirmOutdated: true } : {});
}

/**
 * 生成或调整用例草稿。
 * @param body 任务编号及可选的目标测试点、补充指令、需求变更确认
 * @param callbacks 流式事件回调
 * @param signal 取消请求信号
 */
export function streamCaseDrafts(
  body: { recordNo: string; targetTpId?: string; instruction?: string; confirmOutdated?: boolean },
  callbacks: CaseGenStreamCallbacks,
  signal?: AbortSignal,
) {
  const payload: Record<string, any> = { recordNo: body.recordNo };
  if (body.targetTpId) payload.targetTpId = body.targetTpId;
  if (body.instruction && body.instruction.trim()) payload.instruction = body.instruction.trim();
  if (body.confirmOutdated) payload.confirmOutdated = true;
  return streamFetch(`${BASE}/cases/stream`, {
    method: 'POST',
    headers: buildHeaders(),
    body: JSON.stringify(payload),
  }, callbacks, signal);
}

/**
 * 保存用例草稿，请求体为当前有效草稿数组本身。
 * @param recordNo 任务编号
 * @param drafts 当前有效用例草稿列表
 */
export function saveCaseDrafts(recordNo: string, drafts: CaseGenCaseDraft[]) {
  return axios.put(`${BASE}/record/${recordPath(recordNo)}/drafts`, drafts);
}

/**
 * 请求停止当前活跃生成流。
 * @param recordNo 任务编号
 * @param tpId 可选，用例逐点生成时传当前正在生成的测试点编号
 */
export function stopAiCaseStream(recordNo: string, tpId?: string) {
  return axios.post(`${BASE}/stop`, null, { params: tpId ? { recordNo, tpId } : { recordNo } });
}

/**
 * 重连任务生成流或查询当前阶段结果。
 * @param recordNo 任务编号
 * @param callbacks 流式事件回调
 * @param signal 取消请求信号
 */
export function reconnectAiCaseStream(recordNo: string, callbacks: CaseGenStreamCallbacks, signal?: AbortSignal) {
  return streamFetch(`${BASE}/stream?recordNo=${recordPath(recordNo)}`, {
    method: 'GET',
    headers: { ...buildHeaders(false), Accept: 'text/event-stream' },
  }, callbacks, signal);
}

/**
 * 查询任务详情。
 * @param recordNo 任务编号
 */
export function getAiCaseTask(recordNo: string) {
  return axios.get(`${BASE}/record/${recordPath(recordNo)}`);
}

/**
 * 查询任务列表。
 * @param requirementId 可选，按需求筛选
 */
export function listAiCaseRecords(requirementId?: number) {
  return axios.get(`${BASE}/records`, { params: requirementId ? { requirementId } : undefined });
}

/**
 * 采纳用例草稿为正式用例。
 * @param body 任务编号、要采纳的草稿编号列表及需求变更确认
 */
export function adoptAiCases(body: { recordNo: string; draftIds: string[]; confirmOutdated?: boolean }) {
  const payload: Record<string, any> = { recordNo: body.recordNo, draftIds: body.draftIds };
  if (body.confirmOutdated) payload.confirmOutdated = true;
  return axios.post(`${BASE}/adopt`, payload);
}

/**
 * 删除未产出正式用例的任务。
 * @param recordNo 任务编号
 */
export function deleteAiCaseRecord(recordNo: string) {
  return axios.delete(`${BASE}/record/${recordPath(recordNo)}`);
}
