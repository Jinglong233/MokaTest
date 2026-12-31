import axios from 'axios';
import { streamUiMessagePost, UiMessageStreamCallbacks } from './aiStream';
import { getToken } from '@/utils/auth';
import { useTeamStore } from '@/store/modules/team';
import { useProjectStore } from '@/store/modules/project';

const BASE = (import.meta.env.VITE_API_BASE_URL || '/') + 'api/qa/ai/agent';

/** 创建会话（title 可选；不传时首轮对话自动取用户输入前 30 个字符） */
export function createAgentSession(title?: string) {
    return axios.post(`${BASE}/session`, title ? { title } : {});
}

/** 会话列表（当前项目未删除会话，按 updateTime 倒序） */
export function listAgentSessions() {
    return axios.get(`${BASE}/sessions`);
}

/** 删除会话（逻辑删除；生成中会先停止生成） */
export function deleteAgentSession(id: string) {
    return axios.delete(`${BASE}/session/${encodeURIComponent(id)}`);
}

/** 会话历史消息（已做重试投影，直接按返回列表渲染） */
export function getAgentMessages(sessionId: string) {
    return axios.get(`${BASE}/session/${encodeURIComponent(sessionId)}/messages`);
}

/** 查询浏览器探索/回放实时画面最新帧（token 即 run_browser_exploration 的 toolCallId） */
export function getBrowserLiveFrame(token: string, sinceSeq?: number) {
    return axios.get(`${BASE}/browser-live-frame`, { params: { token, ...(sinceSeq != null ? { sinceSeq } : {}) } });
}

/**
 * 实时画面二进制帧流（与后端约定：[4字节大端长度N][N字节JPEG]，N=0 为心跳保活）。
 * 用 fetch 带 Authorization 头流式读取，前端逐帧转 Blob URL 给原生 <img> 即时渲染。
 */
export async function streamBrowserLiveFrames(
    token: string,
    tabId: string | undefined,
    onFrame: (jpeg: Uint8Array) => void,
    signal: AbortSignal,
) {
    const headers: Record<string, string> = {};
    const auth = getToken();
    if (auth) headers.Authorization = auth as string;
    const teamId = useTeamStore().teamId;
    if (teamId) headers['X-Team-Id'] = String(teamId);
    const projectId = useProjectStore().projectId;
    if (projectId) headers['X-Project-Id'] = String(projectId);
    const url = `${BASE}/browser-live-mjpeg?token=${encodeURIComponent(token)}`
        + (tabId ? `&tabId=${encodeURIComponent(tabId)}` : '');
    const res = await fetch(url, { method: 'GET', headers, signal });
    if (!res.ok || !res.body) throw new Error(`live stream HTTP ${res.status}`);
    const reader = res.body.getReader();
    let buf = new Uint8Array(0);
    while (true) {
        const { value, done } = await reader.read();
        if (done) break;
        if (value && value.length) {
            const next = new Uint8Array(buf.length + value.length);
            next.set(buf, 0);
            next.set(value, buf.length);
            buf = next;
            while (buf.length >= 4) {
                const len = new DataView(buf.buffer, buf.byteOffset, 4).getUint32(0);
                if (len === 0) {
                    buf = buf.subarray(4);
                    continue;
                }
                if (len > 20 * 1024 * 1024) {
                    buf = buf.subarray(1); // 异常字节重同步，防止超大长度卡死
                    continue;
                }
                if (buf.length < 4 + len) break;
                const frame = buf.slice(4, 4 + len);
                buf = buf.subarray(4 + len);
                onFrame(frame);
            }
        }
    }
}

/** 停止生成（协作式取消；前端 abort 只断连接，不会终止后端生成） */
export function stopAgentChat(sessionId: string) {
    return axios.post(`${BASE}/chat/stop`, { sessionId });
}

/** 保存或更新会话卡片消息（传 messageId 时原地更新既有卡片，返回卡片消息 ID） */
export function saveCardMessage(sessionId: string, cardType: string, data: any, messageId?: string) {
    return axios.post(`${BASE}/session/${encodeURIComponent(sessionId)}/card`, { cardType, data, messageId });
}

/** 查询会话是否有进行中的生成（断线恢复探测） */
export function getStreamStatus(sessionId: string) {
    return axios.get(`${BASE}/session/${encodeURIComponent(sessionId)}/stream-status`);
}

export interface AgentChatBody {
    /** 会话 ID（字符串 UUID） */
    sessionId: string;
    /** 平台形态输入文本（与 messages 二选一） */
    message?: string;
    /** Vercel UIMessage 形态输入 */
    messages?: { id?: string; role: string; parts: { type: string; text?: string }[] }[];
    /** 客户端预分配的助手消息 ID（可缺省） */
    messageId?: string;
    /** 兼容字段，不参与生成逻辑 */
    partialContent?: string;
    /** 用户消息以展示卡片形式呈现时的卡片类型（传入后聊天历史不展示原始 prompt 用户气泡） */
    displayCardType?: string;
    /** 展示卡片的数据 */
    displayCardData?: any;
}

/** 流式对话（SSE，Vercel UI Message Stream v1） */
export function streamAgentChat(body: AgentChatBody, callbacks: UiMessageStreamCallbacks, signal?: AbortSignal) {
    return streamUiMessagePost(`${BASE}/chat`, body, callbacks, signal);
}

/** 恢复进行中的生成（SSE）：首个 text-delta 为全量文本（替换语义），后续增量追加 */
export function resumeStreamChat(body: { sessionId: string }, callbacks: UiMessageStreamCallbacks, signal?: AbortSignal) {
    return streamUiMessagePost(`${BASE}/chat/resume`, body, callbacks, signal);
}
