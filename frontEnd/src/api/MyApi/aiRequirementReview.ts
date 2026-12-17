import axios from 'axios';
import { getToken } from '@/utils/auth';
import { useTeamStore } from '@/store/modules/team';
import { useProjectStore } from '@/store/modules/project';

/**
 * AI 需求评审接口。
 * 流式接口使用 fetch 读取事件流，普通接口走 axios 并复用全局拦截器。
 */

export type RequirementReviewStatus = 'RUNNING' | 'COMPLETED' | 'STOPPED' | 'FAILED';
export type RequirementReviewSeverity = 'BLOCKER' | 'MAJOR' | 'MINOR';
export type RequirementReviewFindingStatus = 'OPEN' | 'ADOPTED' | 'PENDING_CONFIRM' | 'IGNORED' | 'RESOLVED';
export type RequirementReviewSuggestionType = 'REWRITE' | 'CONFIRM';

export interface RequirementReviewFinding {
  findingId: string;
  category?: string;
  severity?: RequirementReviewSeverity | string;
  field?: 'title' | 'description' | string;
  quote?: string;
  description?: string;
  risk?: string;
  suggestionType?: RequirementReviewSuggestionType | string;
  suggestedText?: string | null;
  question?: string | null;
  sourceRefs?: string[];
  status?: RequirementReviewFindingStatus | string;
  confirmAnswer?: string | null;
  handledUserId?: number | null;
  handledTime?: string | null;
  previousFindingId?: string | null;
}

export interface RequirementReviewFindingUpdate {
  findingId: string;
  status: RequirementReviewFindingStatus | string;
  confirmAnswer?: string | null;
}

export interface RequirementReviewComparison {
  previousReviewNo: string;
  newFindings?: RequirementReviewFinding[];
  continuingFindings?: RequirementReviewFinding[];
  notDetectedFindings?: RequirementReviewFinding[];
}

export interface RequirementReviewSnapshotRequirement {
  id?: number;
  reqCode?: string;
  title?: string;
  description?: string;
  priority?: string;
  version?: number;
}

export interface RequirementReviewRelatedRequirement extends RequirementReviewSnapshotRequirement {
  relation?: 'PARENT' | 'CHILD' | string;
}

export interface RequirementReviewKnowledgeChunk {
  chunkId?: string;
  docId?: string;
  title?: string;
  docType?: string;
  chunkIndex?: number;
  chunkText?: string;
  similarity?: number;
}

export interface RequirementReviewInputSnapshot {
  requirement?: RequirementReviewSnapshotRequirement | null;
  relatedRequirements?: RequirementReviewRelatedRequirement[];
  knowledge?: RequirementReviewKnowledgeChunk[];
  requirementFingerprint?: string;
  capturedAt?: string;
}

export interface RequirementReviewDetail {
  reviewNo: string;
  requirementId: number;
  status: RequirementReviewStatus | string;
  statusLabel?: string;
  requirementChanged?: boolean;
  blockerCount?: number;
  majorCount?: number;
  minorCount?: number;
  totalCount?: number;
  openCount?: number;
  previousReviewId?: number | null;
  previousReviewNo?: string | null;
  comparison?: RequirementReviewComparison | null;
  inputSnapshot?: RequirementReviewInputSnapshot;
  findings?: RequirementReviewFinding[];
  lastError?: string | null;
  createUserId?: number | null;
  createTime?: string;
  updateTime?: string;
  activeStream?: boolean;
}

export interface RequirementReviewSummary {
  reviewNo: string;
  requirementId: number;
  status: RequirementReviewStatus | string;
  statusLabel?: string;
  requirementChanged?: boolean;
  blockerCount?: number;
  majorCount?: number;
  minorCount?: number;
  totalCount?: number;
  openCount?: number;
  previousReviewId?: number | null;
  lastError?: string | null;
  createUserId?: number | null;
  createTime?: string;
  updateTime?: string;
  activeStream?: boolean;
}

export interface RequirementReviewStreamCallbacks {
  onRecord?: (reviewNo: string) => void;
  onStage?: (stage: string) => void;
  onDelta?: (text: string) => void;
  onResult?: (detail: RequirementReviewDetail) => void;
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

const BASE = (import.meta.env.VITE_API_BASE_URL || '/') + 'api/qa/ai/requirement-review';

function reviewPath(reviewNo: string): string {
  return encodeURIComponent(reviewNo);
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

async function consumeEventStream(resp: Response, callbacks: RequirementReviewStreamCallbacks, signal?: AbortSignal) {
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
      const reviewNo = parsed?.reviewNo;
      if (reviewNo) callbacks.onRecord?.(String(reviewNo));
    } else if (eventName === 'stage') {
      const parsed = parseJson<any>(data, null);
      if (parsed?.stage) callbacks.onStage?.(String(parsed.stage));
    } else if (eventName === 'result') {
      terminalReceived = true;
      const parsed = parseJson<any>(data, null);
      if (parsed) callbacks.onResult?.(parsed);
      else callbacks.onError?.('结果解析失败');
    } else if (eventName === 'error') {
      terminalReceived = true;
      callbacks.onError?.(data || '评审失败');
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
    callbacks.onError?.('评审连接已中断，请刷新后重试');
  }
}

async function streamFetch(
  input: string,
  init: RequestInit,
  callbacks: RequirementReviewStreamCallbacks,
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
 * 发起需求评审并读取 SSE 事件流。
 * @param requirementId 需求 ID
 * @param callbacks 流式事件回调
 * @param signal 取消请求信号
 */
export function streamRequirementReview(
  requirementId: number,
  callbacks: RequirementReviewStreamCallbacks,
  signal?: AbortSignal,
) {
  return streamFetch(`${BASE}/stream`, {
    method: 'POST',
    headers: buildHeaders(),
    body: JSON.stringify({ requirementId }),
  }, callbacks, signal);
}

/**
 * 重连评审流或查询当前评审详情。
 * @param reviewNo 评审编号
 * @param callbacks 流式事件回调
 * @param signal 取消请求信号
 */
export function reconnectRequirementReviewStream(
  reviewNo: string,
  callbacks: RequirementReviewStreamCallbacks,
  signal?: AbortSignal,
) {
  return streamFetch(`${BASE}/stream?reviewNo=${reviewPath(reviewNo)}`, {
    method: 'GET',
    headers: { ...buildHeaders(false), Accept: 'text/event-stream' },
  }, callbacks, signal);
}

/**
 * 停止当前活跃评审流。
 * @param reviewNo 评审编号
 */
export function stopRequirementReview(reviewNo: string) {
  return axios.post(`${BASE}/stop`, null, { params: { reviewNo } });
}

/**
 * 查询需求评审记录列表。
 * @param requirementId 可选，按需求筛选
 */
export function listRequirementReviewRecords(requirementId?: number) {
  return axios.get(`${BASE}/records`, { params: requirementId ? { requirementId } : undefined });
}

/**
 * 查询评审详情。
 * @param reviewNo 评审编号
 */
export function getRequirementReviewDetail(reviewNo: string) {
  return axios.get(`${BASE}/record/${reviewPath(reviewNo)}`);
}

/**
 * 保存评审问题处理结果，请求体为更新数组本身。
 * @param reviewNo 评审编号
 * @param updates 要更新的问题处理状态与确认答复
 */
export function saveRequirementReviewFindings(reviewNo: string, updates: RequirementReviewFindingUpdate[]) {
  return axios.put(`${BASE}/record/${reviewPath(reviewNo)}/findings`, updates);
}

/**
 * 删除评审记录。
 * @param reviewNo 评审编号
 */
export function deleteRequirementReviewRecord(reviewNo: string) {
  return axios.delete(`${BASE}/record/${reviewPath(reviewNo)}`);
}
