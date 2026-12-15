import {getToken} from '@/utils/auth';
import {useTeamStore} from '@/store/modules/team';
import {useProjectStore} from '@/store/modules/project';

/**
 * 通用 AI 流式请求工具（fetch + ReadableStream）。
 *
 * 协议：Vercel AI SDK UI Message Stream v1（Data Stream Protocol）
 *   - 响应头 x-vercel-ai-ui-message-stream: v1
 *   - 每帧 data: <JSON>；终态 data: [DONE]；心跳 : ping
 *   - 业务事件为 data-* 自定义部分，统一在 data 字段携带载荷
 *
 * 本文件是唯一协议解析层；域适配层（aiAgent/aiCase/aiApiCase/aiSceneDerive）
 * 负责把 part 映射回各自既有回调，页面组件不感知协议。
 */

export interface AiStreamCallbacks {
    /** 流式增量文本 */
    onDelta?: (chunk: string) => void;
    /** Agent 工具调用开始（data 为 JSON 字符串 {tool,id}） */
    onTool?: (toolNameJson: string) => void;
    /** Agent 工具执行结果（duration/error 由后端输出对象展开，search_apis 额外携带 result） */
    onToolResult?: (data: { tool: string; result?: any; duration?: number; error?: any }) => void;
    /** 完成 */
    onDone?: (data: any) => void;
    /** RAG 引用溯源（检索命中的知识库文档标题列表） */
    onCitations?: (titles: string[]) => void;
    /** 复用缓存（需求未变更） */
    onReused?: (data: any) => void;
    /** 重试清屏 */
    onRestart?: () => void;
    /** 用户停止（后端确认） */
    onStopped?: () => void;
    /** 记录创建（流式早期下发 recordNo，供停止/重挂使用） */
    onRecord?: (recordNo: string) => void;
    /** 失败 */
    onError?: (message: string) => void;
    /** 全量恢复：断线重连后后端一次性推送已累积的全量文本 */
    onRestore?: (content: string) => void;
    /** 兜底自定义部分（评审并行化、用例生成阶段事件等） */
    onEvent?: (eventName: string, data: any) => void;
}

function buildHeaders(): Record<string, string> {
    const headers: Record<string, string> = {
        'Content-Type': 'application/json',
        'Accept': 'text/event-stream',
    };
    const token = getToken();
    if (token) headers.Authorization = token as string;
    const teamId = useTeamStore().teamId;
    if (teamId) headers['X-Team-Id'] = String(teamId);
    const projectId = useProjectStore().projectId;
    if (projectId) headers['X-Project-Id'] = String(projectId);
    return headers;
}

/** 所有 AI 流式端点统一 POST（含 resume/attach 类接口） */
export async function streamPost(
    url: string,
    body: any,
    callbacks: AiStreamCallbacks,
    signal?: AbortSignal,
) {
    try {
        const resp = await fetch(url, {
            method: 'POST',
            headers: buildHeaders(),
            body: JSON.stringify(body ?? {}),
            signal,
        });
        if (!resp.ok || !resp.body) {
            callbacks.onError?.(await readHttpError(resp));
            return;
        }
        await readEventStream(resp, callbacks);
    } catch (e: any) {
        if (e?.name !== 'AbortError') {
            callbacks.onError?.(e?.message || '网络异常');
        }
    }
}

/** HTTP 失败时尽量读取 SaResult 的 msg，而不是只报状态码 */
async function readHttpError(resp: Response): Promise<string> {
    try {
        const text = await resp.text();
        const payload = JSON.parse(text);
        if (payload?.msg) return payload.msg;
    } catch {
        // 非 JSON 响应
    }
    return `请求失败（HTTP ${resp.status}）`;
}

/** 读取 v1 流并逐部分分发 */
async function readEventStream(resp: Response, callbacks: AiStreamCallbacks) {
    const reader = resp.body!.getReader();
    const decoder = new TextDecoder('utf-8');
    let buffer = '';
    let terminalReceived = false;
    let errorReceived = false;
    let resumeReplay = false;
    const citations: string[] = [];
    const toolNames = new Map<string, string>();

    const dispatch = (part: any) => {
        const type = part?.type;
        if (!type) return;
        switch (type) {
            case 'start': {
                if (part.messageMetadata?.resumed) resumeReplay = true;
                return;
            }
            case 'text-delta': {
                const delta = part.delta ?? '';
                if (!delta) return;
                // 恢复流的第一段增量是后端回放的全量文本，直接替换而非追加
                if (resumeReplay) {
                    resumeReplay = false;
                    callbacks.onRestore?.(delta);
                } else {
                    callbacks.onDelta?.(delta);
                }
                return;
            }
            case 'reasoning-delta': {
                if (part.delta) callbacks.onEvent?.('thinking', part.delta);
                return;
            }
            case 'source-document': {
                if (part.title && !citations.includes(part.title)) {
                    citations.push(part.title);
                    callbacks.onCitations?.([...citations]);
                }
                return;
            }
            case 'tool-input-start': {
                if (part.toolCallId && part.toolName) toolNames.set(part.toolCallId, part.toolName);
                return;
            }
            case 'tool-input-available': {
                if (part.toolCallId && part.toolName) toolNames.set(part.toolCallId, part.toolName);
                callbacks.onTool?.(JSON.stringify({tool: part.toolName, id: part.toolCallId}));
                return;
            }
            case 'tool-output-available': {
                const tool = toolNames.get(part.toolCallId) || 'unknown';
                const output = part.output && typeof part.output === 'object' && !Array.isArray(part.output)
                    ? part.output
                    : {result: part.output};
                callbacks.onToolResult?.({tool, ...output});
                return;
            }
            case 'finish': {
                terminalReceived = true;
                if (!errorReceived && part.finishReason !== 'error') {
                    callbacks.onDone?.(part);
                }
                return;
            }
            case 'abort': {
                terminalReceived = true;
                callbacks.onStopped?.();
                return;
            }
            case 'error': {
                terminalReceived = true;
                errorReceived = true;
                callbacks.onError?.(part.errorText || '生成失败');
                return;
            }
            default:
                break;
        }

        // 平台业务部分：data-* → 既有域回调
        if (!type.startsWith('data-')) return;
        const payload = part.data;
        switch (type) {
            case 'data-status':
                callbacks.onEvent?.('status', payload);
                return;
            case 'data-progress':
                callbacks.onEvent?.('progress', payload);
                return;
            case 'data-snapshot':
                callbacks.onEvent?.('snapshot', payload);
                return;
            case 'data-record': {
                const recordNo = typeof payload === 'string' ? payload : payload?.recordNo;
                if (recordNo) callbacks.onRecord?.(recordNo);
                return;
            }
            case 'data-stage':
                callbacks.onEvent?.('stage', payload);
                return;
            case 'data-case':
                callbacks.onEvent?.('case', payload);
                return;
            case 'data-result':
                terminalReceived = true;
                callbacks.onEvent?.('result', payload);
                return;
            case 'data-dimensions':
                callbacks.onEvent?.('dimensions', payload);
                return;
            case 'data-round-start':
                callbacks.onEvent?.('round_start', payload);
                return;
            case 'data-round-done':
                callbacks.onEvent?.('round_done', payload);
                return;
            case 'data-point-start':
                callbacks.onEvent?.('point_start', payload);
                return;
            case 'data-point-done':
                callbacks.onEvent?.('point_done', payload);
                return;
            case 'data-audit':
                callbacks.onEvent?.('audit', payload);
                return;
            case 'data-review':
                callbacks.onEvent?.('review', payload);
                return;
            case 'data-expert-start':
                callbacks.onEvent?.('expert_start', payload);
                return;
            case 'data-expert-retry':
                callbacks.onEvent?.('expert_retry', payload);
                return;
            case 'data-expert-done':
                callbacks.onEvent?.('expert_done', payload);
                return;
            case 'data-aggregating':
                callbacks.onEvent?.('aggregating', payload);
                return;
            case 'data-reused':
                terminalReceived = true;
                callbacks.onReused?.(payload);
                return;
            case 'data-warning': {
                const msg = typeof payload === 'string' ? payload : (payload?.message || JSON.stringify(payload));
                callbacks.onEvent?.('warning', msg);
                return;
            }
            case 'data-skill-invalid':
                callbacks.onEvent?.('skill_invalid', payload);
                return;
            case 'data-expired':
                terminalReceived = true;
                callbacks.onEvent?.('expired', payload);
                return;
            default:
                // 前向兼容：未登记的 data-* 统一透传
                callbacks.onEvent?.(type, payload);
        }
    };

    try {
        for (;;) {
            const {done, value} = await reader.read();
            if (done) break;
            buffer += decoder.decode(value, {stream: true}).replace(/\r\n/g, '\n');

            let idx;
            while ((idx = buffer.indexOf('\n\n')) >= 0) {
                const frame = buffer.slice(0, idx);
                buffer = buffer.slice(idx + 2);

                const dataLines: string[] = [];
                for (const rawLine of frame.split('\n')) {
                    if (rawLine.startsWith(':')) continue; // 心跳注释
                    if (!rawLine.startsWith('data:')) continue; // v1 不使用 event: 行
                    let dataValue = rawLine.slice(5);
                    if (dataValue.startsWith(' ')) dataValue = dataValue.slice(1);
                    dataLines.push(dataValue);
                }
                if (dataLines.length === 0) continue;
                const data = dataLines.join('\n');
                if (data.trim() === '[DONE]') {
                    if (!terminalReceived) callbacks.onDone?.({type: 'finish', finishReason: 'stop'});
                    return;
                }
                try {
                    dispatch(JSON.parse(data));
                } catch {
                    callbacks.onError?.('数据帧解析失败');
                    await reader.cancel().catch(() => {});
                    return;
                }
            }
        }
        // 流结束但没有终态部分（典型：后端超时静默断流）
        if (!terminalReceived) {
            callbacks.onError?.('连接已结束但未收到完成事件，可能已超时，请重试');
        }
    } catch (e: any) {
        if (e?.name !== 'AbortError') {
            callbacks.onError?.(e?.message || '网络异常');
        }
    } finally {
        reader.releaseLock();
    }
}
