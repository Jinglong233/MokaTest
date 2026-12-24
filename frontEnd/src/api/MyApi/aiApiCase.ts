import axios from 'axios';
import {streamUiMessagePost} from './aiStream';

const BASE = (import.meta.env.VITE_API_BASE_URL || '/') + 'api/ai/apiCase';

export interface FixedParam {
    in: 'query' | 'header' | 'body';
    name: string;
    value: string;
}

export interface ParamItem {
    name: string;
    value: string;
}

export interface TrialFeedback {
    draftId: string;
    caseName: string;
    passed?: boolean;
    statusCode?: number;
    assertionSummary?: string;
    responseSnippet?: string;
}

export interface ApiCaseStreamCallbacks {
    onStart?: (info: { messageId?: string; sessionId?: string; resumed?: boolean }) => void;
    onRecord?: (recordNo: string) => void;
    onEvent?: (event: string, data: any) => void;
    onDelta?: (chunk: string) => void;
    onRestore?: (fullText: string) => void;
    /** data-result 帧 payload（含 idle 标记、drafts、reply、addCount 等） */
    onResult?: (payload: any) => void;
    onError?: (message: string) => void;
    onStopped?: () => void;
    onDone?: () => void;
}

function toStreamCallbacks(cb: ApiCaseStreamCallbacks) {
    return {
        onStart: cb.onStart,
        onRecord: cb.onRecord,
        onDelta: cb.onDelta,
        onRestore: cb.onRestore,
        onError: cb.onError,
        onStopped: cb.onStopped,
        onDone: cb.onDone,
        // 流前参数校验失败返回普通 JSON SaResult 时，后端中文 msg 透传为 onError
        onRejected: (msg: string) => cb.onError?.(msg),
        onEvent: (event: string, data: any) => {
            if (event === 'result') cb.onResult?.(data);
            else cb.onEvent?.(event, data);
        },
    };
}

// ==================== 类型定义 ====================

export interface CaseTypeLeaf {
    code: string;
    label: string;
    group: string;
    groupLabel: string;
    hint?: string;
}

export interface CaseTypeGroup {
    group: string;
    label: string;
    children: CaseTypeLeaf[];
}

export interface ApiCaseOverrides {
    setQuery?: ParamItem[];
    removeQueryNames?: string[];
    setHeaders?: ParamItem[];
    removeHeaderNames?: string[];
    setCookies?: ParamItem[];
    removeCookieNames?: string[];
    bodyJson?: string;
    clearAuth?: boolean;
}

export interface ApiCaseAssertion {
    apiAssertType: string;
    field?: string;
    assertRelationship: string;
    assertValue: string;
}

export interface ApiCaseExtraction {
    type: string;
    expression?: string;
    variableName: string;
    defaultValue?: string;
}

export interface ApiCaseDraft {
    draftId: string;
    caseType: string;
    /** 后端 data-case 为扁平 AddApiInterfaceDTO 形态，名称为 apiName */
    apiName?: string;
    caseName?: string;
    category?: string;
    description?: string;
    requestMethod?: string;
    requestPath?: string;
    query?: any[];
    requestHeader?: any[];
    cookies?: any[];
    body?: any;
    apiResultAssert?: any[];
    associationExtraction?: any[];
    authConfig?: any;
    adoptedCaseId?: number | null;
    changeType?: 'NEW' | 'MODIFIED' | string;
    warnings?: string[];
    /** 兼容早期嵌套契约字段 */
    overrides?: ApiCaseOverrides;
    assertions?: ApiCaseAssertion[];
    extractions?: ApiCaseExtraction[];
    request?: any;
    [key: string]: any;
}

export interface ApiCaseRound {
    round?: number;
    instruction?: string;
    status?: string;
    reply?: string;
    error?: string;
    rawText?: string;
    addCount?: number;
    updateCount?: number;
    removeCount?: number;
    skippedDuplicates?: any;
    uncertainties?: string[];
    warnings?: string[];
    createTime?: string;
    [key: string]: any;
}

export interface ApiCaseDetail {
    recordNo: string;
    apiId: number;
    status: 'ACTIVE' | 'GENERATING' | string;
    envId?: number;
    fixedParams: FixedParam[];
    caseTypes: string[];
    inputSummary: string;
    apiChanged?: boolean;
    drafts: ApiCaseDraft[];
    rounds: ApiCaseRound[];
    adoptedMap?: Record<string, number>;
    lastRawText?: string;
    lastError?: string;
}

export interface CaseRecordSummary {
    recordNo: string;
    status: string;
    inputSummary: string;
    draftCount?: number;
    roundCount?: number;
    lastError?: string;
    createTime?: string;
    updateTime?: string;
}

export interface TrialRunItem {
    draftId: string;
    caseName: string;
    passed: boolean;
    statusCode?: number;
    responseTimeMs?: number;
    assertionResults?: any[];
    responseBody?: string;
    errorMessage?: string;
}

export interface AdoptResultData {
    savedIds?: number[];
    adoptedDraftIds?: string[];
    skippedCount?: number;
    duplicateNames?: string[];
    duplicateDrafts?: any[];
}

// ==================== 非流式接口（统一 SaResult，拦截器后 res.data 为业务数据） ====================

export function listApiCaseTypes() {
    return axios.get(`${BASE}/caseTypes`);
}

export function listAiApiCaseRecords(apiId: number) {
    return axios.get(`${BASE}/records`, {params: {apiId}});
}

export function getAiApiCaseRecord(recordNo: string) {
    return axios.get(`${BASE}/record/${encodeURIComponent(recordNo)}`);
}

/** 保存草稿到服务端草稿池：注意直接传数组（不要包 {drafts}），后端语义为合并未提及项保留 */
export function saveAiApiCaseDrafts(recordNo: string, drafts: ApiCaseDraft[]) {
    return axios.put(`${BASE}/record/${encodeURIComponent(recordNo)}/drafts`, drafts);
}

export function trialRunAiApiCases(body: { recordNo: string; draftIds?: string[]; items?: any[]; envId?: number }) {
    return axios.post(`${BASE}/trialRun`, body);
}

export function adoptAiApiCases(body: { recordNo: string; items: ApiCaseDraft[]; confirmOutdated?: boolean }) {
    return axios.post(`${BASE}/adopt`, body);
}

export function stopAiApiCaseStream(recordNo: string) {
    return axios.post(`${BASE}/stop`, null, {params: {recordNo}});
}

export function deleteAiApiCaseRecord(recordNo: string) {
    return axios.post(`${BASE}/deleteRecord`, null, {params: {recordNo}});
}

// ==================== SSE 流式接口（data: <JSON> + [DONE]，统一走 streamUiMessagePost） ====================

export function generateApiCaseStream(
    body: {
        apiId: number;
        caseTypes: string[];
        instruction?: string;
        count?: number;
        envId?: number;
        fixedParams?: FixedParam[];
    },
    cb: ApiCaseStreamCallbacks,
    signal?: AbortSignal,
) {
    return streamUiMessagePost(`${BASE}/generate`, body, toStreamCallbacks(cb), signal);
}

export function appendApiCaseStream(
    body: {
        recordNo: string;
        instruction?: string;
        caseTypes?: string[];
        trialFeedback?: TrialFeedback[];
        envId?: number;
        fixedParams?: FixedParam[];
    },
    cb: ApiCaseStreamCallbacks,
    signal?: AbortSignal,
) {
    return streamUiMessagePost(`${BASE}/append`, body, toStreamCallbacks(cb), signal);
}

export function regenerateApiCaseStream(
    recordNo: string,
    cb: ApiCaseStreamCallbacks,
    signal?: AbortSignal,
    extraBody?: Record<string, any>,
) {
    return streamUiMessagePost(
        `${BASE}/regenerate?recordNo=${encodeURIComponent(recordNo)}`,
        extraBody || {},
        toStreamCallbacks(cb),
        signal,
    );
}

export function attachAiApiCaseStream(recordNo: string, cb: ApiCaseStreamCallbacks, signal?: AbortSignal) {
    return streamUiMessagePost(`${BASE}/stream`, {recordNo}, toStreamCallbacks(cb), signal);
}
