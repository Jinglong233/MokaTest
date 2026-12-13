import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

// ==================== 演示数据（内存态，刷新页面后重置） ====================

let nextSessionId = 104;
let nextMessageId = 1000;

function buildRequirementsData() {
  return {
    keyword: '登录',
    items: [
      { id: 1, reqCode: 'REQ-001', title: '登录流程优化：支持短信验证码登录', status: '开发中', priority: '高', caseCount: 8, coverage: 75 },
      { id: 2, reqCode: 'REQ-002', title: '单点登录：接入企业 SSO', status: '待评审', priority: '中', caseCount: 5, coverage: 40 },
      { id: 3, reqCode: 'REQ-003', title: '登录失败重试与账号锁定策略', status: '已完成', priority: '高', caseCount: 12, coverage: 100 },
    ],
  };
}

function requirementCandidates() {
  return buildRequirementsData().items.map((r) => ({
    requirementId: r.id,
    reqCode: r.reqCode,
    title: r.title,
    status: r.status,
    priority: r.priority,
    caseCount: r.caseCount,
  }));
}

function reviewFor(reqId: number) {
  const meta = requirementCandidates().find((r) => r.requirementId === reqId);
  const base = buildReviewData();
  return meta ? { ...base, requirementId: meta.requirementId, reqCode: meta.reqCode, title: meta.title } : base;
}

/** 显式提及的需求：REQ-001 / 需求1 / 需求标题 */
function mentionedReqId(message: string): number | null {
  const candidates = requirementCandidates();
  const code = message.match(/REQ-?0*(\d+)/i);
  if (code) {
    const id = Number(code[1]);
    if (candidates.some((r) => r.requirementId === id)) return id;
  }
  const cn = message.match(/需求\s*(\d+)/);
  if (cn) {
    const id = Number(cn[1]);
    if (candidates.some((r) => r.requirementId === id)) return id;
  }
  const byTitle = candidates.find((r) => message.includes(r.title));
  return byTitle ? byTitle.requirementId : null;
}

function buildReviewData() {
  return {
    requirementId: 1,
    reqCode: 'REQ-001',
    title: '登录流程优化：支持短信验证码登录',
    score: 86,
    reviewedAt: '2026-12-10 10:00',
    dimensions: [
      { key: 'function', name: '功能覆盖', score: 92 },
      { key: 'exception', name: '异常场景', score: 78 },
      { key: 'boundary', name: '边界条件', score: 81 },
      { key: 'security', name: '安全与权限', score: 88 },
    ],
    issues: [
      { id: 'i1', severity: 'high', title: '缺少验证码过期场景', desc: '短信验证码有效期为 5 分钟，现有用例未覆盖过期后登录。', suggestion: '补充“验证码过期后登录失败并提示重新获取”用例。' },
      { id: 'i2', severity: 'medium', title: '未覆盖账号锁定后的解锁路径', desc: '连续 5 次失败锁定账号，缺少到期自动解锁与人工解锁用例。', suggestion: '补充自动解锁与管理员解锁两类场景。' },
      { id: 'i3', severity: 'low', title: 'SSO 登录缺少异常降级', desc: 'SSO 服务不可用时的降级登录路径未覆盖。', suggestion: '补充 SSO 超时后回退短信登录的用例。' },
    ],
  };
}

function apiCandidates() {
  return [
    { id: 11, name: '用户登录', method: 'POST', path: '/api/auth/login' },
    { id: 12, name: '发送短信验证码', method: 'POST', path: '/api/auth/sms/send' },
    { id: 13, name: 'SSO 回调', method: 'GET', path: '/api/auth/sso/callback' },
    { id: 14, name: '刷新令牌', method: 'POST', path: '/api/auth/token/refresh' },
  ];
}

function requirementDetail(id: number) {
  const meta = buildRequirementsData().items.find((r) => r.id === id);
  if (!meta) return null;
  const review = reviewFor(id);
  return {
    ...meta,
    requirementId: meta.id,
    description:
      `${meta.title}。支持账号密码与短信验证码两种登录方式，需要覆盖验证码有效期、` +
      '连续失败锁定、SSO 降级等异常场景，并保证登录链路埋点完整。',
    aiReviewScore: review.score,
    aiReviewStatus: 'SUCCESS',
  };
}

function testCasesFor(requirementId: number) {
  const meta = buildRequirementsData().items.find((r) => r.id === requirementId);
  const count = meta?.caseCount ?? 8;
  const results = ['PASS', 'FAIL', 'PASS', 'PASS', 'PENDING'];
  return Array.from({ length: Math.min(count, 20) }, (_, i) => ({
    id: requirementId * 100 + i + 1,
    caseCode: `TC-${requirementId}${String(i + 1).padStart(3, '0')}`,
    caseName: `${meta?.title || '需求'} - 场景 ${i + 1}`,
    priority: ['P0', 'P1', 'P2'][i % 3],
    lastResult: results[i % results.length],
    requirementId,
  }));
}


const sessions: any[] = [
  { id: 101, title: '登录相关需求梳理', updateTime: '2026-12-12 15:20', skillScene: '' },
  { id: 102, title: '用例评审建议', updateTime: '2026-12-11 09:05', skillScene: '' },
  { id: 103, title: 'X 组件演示', updateTime: '2026-12-13 10:30', skillScene: '' },
];

export const requirementListMockRoute: MockRoute = {
  method: 'get',
  url: '/api/qa/requirement/list',
  response: (config) => {
    const params: any = config.params || {};
    const page = Number(params.page) || 1;
    const pageSize = Number(params.pageSize) || 10;
    const keyword = String(params.keyword || '').trim();
    const items = buildRequirementsData().items;
    const filtered = keyword
      ? items.filter((i) => i.title.includes(keyword) || i.reqCode.includes(keyword))
      : items;
    return {
      records: filtered.slice((page - 1) * pageSize, page * pageSize),
      total: filtered.length,
      current: page,
      size: pageSize,
    };
  },
};

export const requirementDetailMockRoute: MockRoute = {
  method: 'get',
  url: /^\/api\/qa\/requirement\/\d+$/,
  response: (_config, path) => {
    const id = Number(path.split('/').pop());
    return requirementDetail(id) || {};
  },
};

export const testCaseListMockRoute: MockRoute = {
  method: 'get',
  url: '/api/qa/testCase/list',
  response: (config) => {
    const params: any = config.params || {};
    const requirementId = Number(params.requirementId) || 0;
    const page = Number(params.page) || 1;
    const pageSize = Number(params.pageSize) || 20;
    const all = requirementId ? testCasesFor(requirementId) : [];
    return {
      records: all.slice((page - 1) * pageSize, page * pageSize),
      total: all.length,
      current: page,
      size: pageSize,
    };
  },
};

// 本次流式期间即时落库的卡片 id：结束时用户/助手消息需插到卡片之前，保证回放顺序正确
const pendingCardIds: Record<number, number[]> = {};

const messagesBySession: Record<number, any[]> = {
  101: [
    { id: 1, role: 'user', content: '登录相关需求梳理' },
    {
      id: 2,
      role: 'assistant',
      content:
        '匹配到 2 条需求\n\n- 登录流程优化：支持短信验证码登录\n- 单点登录：接入企业 SSO\n\n' +
        '以上为检索结果，需要我展开其中一条吗？',
      thinking: '用户想梳理登录相关需求，先检索需求库再汇总结果。',
      toolSteps: [
        { tool: 'search_requirements', result: '命中 2 条需求', duration: '600' },
        { tool: 'search_cases', result: '命中 1 份关联用例', duration: '420' },
      ],
      citations: ['需求文档 A', '需求文档 B'],
      suggestions: ['展开登录流程优化', '基于这些需求生成用例'],
    },
    {
      id: 3,
      role: 'card',
      content: JSON.stringify({
        cardType: 'review-entry',
        data: {
          requirementId: 1,
          reqCode: 'REQ-001',
          title: '登录流程优化',
          lastScore: 86,
          lastTime: '2026-12-10 10:00',
          lastStatus: 'SUCCESS',
        },
      }),
    },
    {
      id: 11,
      role: 'card',
      content: JSON.stringify({
        cardType: 'requirement-results',
        data: { items: buildRequirementsData().items },
      }),
    },
  ],
  102: [
    { id: 4, role: 'user', content: '帮我评审一下登录需求的用例' },
    { id: 5, role: 'assistant', content: '已完成评审，共发现 **3 个** 建议改进点，详情可在评审记录中查看。' },
    {
      id: 12,
      role: 'card',
      content: JSON.stringify({
        cardType: 'review-entry',
        data: {
          requirementId: 1,
          reqCode: 'REQ-001',
          title: '登录流程优化',
          lastScore: 86,
          lastTime: '2026-12-10 10:00',
          lastStatus: 'SUCCESS',
        },
      }),
    },
  ],
  103: [
    { id: 6, role: 'user', content: '展示一下 AI 组件库的能力' },
    { id: 7, role: 'system', content: '以下内容为 Mock 演示数据，刷新页面后重置。' },
    {
      id: 8,
      role: 'assistant',
      content:
        '## 组件能力概览\n\n' +
        '下面的卡片演示了 **FileCard / Folder / CodeHighlighter / Mermaid** 等组件，' +
        '浏览器通知按钮会触发 `XNotification`。\n\n' +
        '当前对话还演示了思考过程、工具调用链、引用来源和追问建议。',
      thinking: '用户希望看到组件库的实际效果，需要准备文件、目录、代码、流程图和通知的演示数据。',
      toolSteps: [
        { tool: 'search_knowledge', result: '检索到 5 篇组件文档', duration: '380' },
        { tool: 'get_requirement_trace', result: '需求追踪链路已生成', duration: '260' },
      ],
      citations: ['Ant Design X 组件文档', 'QA 工作台设计稿'],
      suggestions: ['再演示一次通知', '这些组件如何接入真实数据'],
    },
    { id: 9, role: 'divider', content: '组件展示' },
    {
      id: 10,
      role: 'card',
      content: JSON.stringify({ cardType: 'x-showcase', data: {} }),
    },
  ],
};

function nowText(): string {
  const d = new Date();
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`;
}

function parseBody(config: AxiosRequestConfig): any {
  if (!config.data) return {};
  if (typeof config.data === 'string') {
    try {
      return JSON.parse(config.data);
    } catch {
      return {};
    }
  }
  return config.data;
}

function pathSessionId(path: string, tail: string): number {
  const m = path.match(new RegExp(`/session/(\\d+)/${tail}$`));
  return m ? Number(m[1]) : 0;
}

export const aiWorkbenchMockRoutes: MockRoute[] = [
  requirementListMockRoute,
  requirementDetailMockRoute,
  testCaseListMockRoute,
  {
    method: 'get',
    url: '/api/qa/ai/agent/sessions',
    response: () => sessions,
  },
  {
    method: 'post',
    url: '/api/qa/ai/agent/session',
    response: (config) => {
      const session = {
        id: nextSessionId++,
        title: parseBody(config).title || '新会话',
        updateTime: nowText(),
        skillScene: '',
      };
      sessions.unshift(session);
      messagesBySession[session.id] = [];
      return session;
    },
  },
  {
    method: 'delete',
    url: /^\/api\/qa\/ai\/agent\/session\/\d+$/,
    response: (_config, path) => {
      const id = Number(path.split('/').pop());
      const idx = sessions.findIndex((s) => s.id === id);
      if (idx >= 0) sessions.splice(idx, 1);
      delete messagesBySession[id];
      delete pendingCardIds[id];
      return {};
    },
  },
  {
    method: 'get',
    url: /^\/api\/qa\/ai\/agent\/session\/\d+\/messages$/,
    response: (_config, path) => messagesBySession[pathSessionId(path, 'messages')] || [],
  },
  {
    method: 'get',
    url: /^\/api\/qa\/ai\/agent\/session\/\d+\/stream-status$/,
    response: () => ({ active: false }),
  },
  {
    method: 'post',
    url: '/api/qa/ai/agent/chat/stop',
    response: () => ({ stopped: true }),
  },
  {
    method: 'post',
    url: /^\/api\/qa\/ai\/agent\/session\/\d+\/card$/,
    response: (config, path) => {
      const id = pathSessionId(path, 'card');
      const body = parseBody(config);
      const list = messagesBySession[id];
      if (list && body.cardType) {
        const content = JSON.stringify({ cardType: body.cardType, data: body.data });
        // 带 messageId 时原地更新（卡片状态回写，如需求选择、草稿入库）
        if (body.messageId) {
          const target = list.find((m) => m.id === body.messageId && m.role === 'card');
          if (target) {
            target.content = content;
            return body.messageId;
          }
        }
        const newId = nextMessageId++;
        list.push({ id: newId, role: 'card', content });
        // 卡片在流式过程中即时落库，记录顺序，结束时把用户/助手消息插到卡片之前
        (pendingCardIds[id] ||= []).push(newId);
        return newId;
      }
      return 0;
    },
  },
  {
    method: 'get',
    url: '/api/ai/skill-def/list',
    response: () => [
      { id: 1, name: '生成测试用例', scene: 'case_gen', enabled: 1 },
      { id: 2, name: '需求评审', scene: 'req_review', enabled: 1 },
      { id: 3, name: '接口用例生成', scene: 'api_case_gen', enabled: 0 },
    ],
  },
];

// ==================== SSE 流式回复 mock ====================
// streamAgentChat 走 fetch 而非 axios，需在 mock 模式下单独拦截，保证纯前端可演示完整交互。

const STREAM_URL_RE = /\/api\/qa\/ai\/agent\/chat$/;

type MockIntent = { reply: string; card?: { cardType: string; data: any } };

/** 写操作缺少目标需求时下发选择卡片，避免由后端猜测需求 */
function pickerIntent(action: 'casegen' | 'review', message: string): MockIntent {
  return {
    card: {
      cardType: 'requirement-pick',
      data: { action, query: message, candidates: requirementCandidates() },
    },
    reply: action === 'casegen'
      ? '开始生成前，需要先确认目标需求。请在下方卡片中选择一个需求，选择后将进入该需求的用例生成页。'
      : '开始评审前，需要先确认目标需求。请在下方卡片中选择一个需求，确认后即可发起用例评审。',
  };
}

/** 演示后端意图识别：根据用户消息与锚定上下文返回对应产物 */
function resolveIntent(message: string, body: any = {}): MockIntent | null {
  const m = message.trim();
  const explicitId = mentionedReqId(m);
  const anchorId = body?.anchorReqId != null && body.anchorReqId !== '' ? Number(body.anchorReqId) : null;
  const targetId = explicitId ?? (anchorId && requirementCandidates().some((r) => r.requirementId === anchorId) ? anchorId : null);
  if (/接口/.test(m)) {
    const apis = apiCandidates();
    const explicit = /为接口\s*([A-Za-z]+)?\s*(\/api\/\S+)/.exec(m);
    if (explicit) {
      const api = apis.find((a) => a.path === explicit[2]) || apis[0];
      return {
        card: { cardType: 'api-candidates', data: { apis: [api] } },
        reply: `已定位接口 **${api.method} ${api.path}**，点击下方卡片打开用例生成。`,
      };
    }
    return {
      card: { cardType: 'api-candidates', data: { apis } },
      reply: `找到 **${apis.length} 个** 候选接口，请在下方卡片中选择要生成用例的接口。`,
    };
  }
  if (/评审/.test(m)) {
    if (!targetId) return pickerIntent('review', m);
    const data = reviewFor(targetId);
    return {
      card: {
        cardType: 'review-entry',
        data: {
          requirementId: data.requirementId,
          reqCode: data.reqCode,
          title: data.title,
          lastScore: data.score,
          lastTime: data.reviewedAt,
          lastStatus: 'SUCCESS',
        },
      },
      reply: `评审完成：**${data.reqCode}** 综合得分 **${data.score} 分**，发现 **${data.issues.length} 个** 建议改进点，点击下方卡片查看完整评审。`,
    };
  }
  if (/生成.*用例|用例.*生成|编写.*用例/.test(m)) {
    // 聚合线已下线：多需求请求也收敛为「先选一个需求」，选择后进入专用生成页
    const multi = /多个需求|三个需求|3 ?个需求/.test(m) || /需求\s*\d+\s*[、,，和]\s*\d+/.test(m);
    if (multi) return pickerIntent('casegen', m);
    if (!targetId) return pickerIntent('casegen', m);
    const meta = requirementCandidates().find((r) => r.requirementId === targetId);
    if (!meta) return pickerIntent('casegen', m);
    return {
        card: {
        cardType: 'casegen-entry',
        data: {
          requirementId: meta.requirementId,
          reqCode: meta.reqCode,
          title: meta.title,
          caseCount: meta.caseCount,
        },
      },
      reply: `已定位需求 **${meta.reqCode}**。用例生成在专用生成页完成，点击下方卡片进入。`,
    };
  }
  if (/需求/.test(m)) {
    return {
      card: { cardType: 'requirement-results', data: { items: buildRequirementsData().items } },
      reply: '匹配到 **3 条** 需求，点击下方卡片中的「预览」查看需求详情，或直接进入用例生成。',
    };
  }
  return null;
}

function buildReply(message: string, intent: MockIntent | null): string {
  if (intent) return `## 处理结果\n\n${intent.reply}`;
  const q = message.length > 30 ? `${message.slice(0, 30)}…` : message;
  return [
    '## 检索结果',
    '',
    `已收到你的问题：**${q}**。`,
    '',
    '在当前项目中匹配到 **3 条** 相关内容：',
    '',
    '1. 登录流程优化：支持短信验证码登录',
    '2. 单点登录：接入企业 SSO',
    '3. 登录失败重试与账号锁定策略',
    '',
    '需要我展开其中某一条，或基于这些需求生成测试用例吗？',
  ].join('\n');
}

function buildFrames(body: any, intent: MockIntent | null): string[] {
  const sessionId = Number(body?.sessionId) || 0;
  const reply = buildReply(String(body?.message || '').trim(), intent);
  const frame = (event: string, data: string) => `event: ${event}\ndata: ${data}\n\n`;
  const chunks = reply.match(/[\s\S]{1,48}/g) || [reply];
  const frames = [
    frame('citations', JSON.stringify(['需求文档 A', '需求文档 B'])),
    frame('tool', 'search_requirements'),
    frame('tool_result', JSON.stringify({ tool: 'search_requirements', result: '命中 3 条需求', duration: '600' })),
    frame('tool', 'search_cases'),
    frame('tool_result', JSON.stringify({ tool: 'search_cases', result: '命中 2 份关联用例', duration: '420' })),
  ];
  if (intent?.card) {
    frames.push(frame('card', JSON.stringify(intent.card)));
  }
  frames.push(...chunks.map((c) => frame('delta', JSON.stringify(c))));
  frames.push(frame('done', JSON.stringify({ sessionId })));
  return frames;
}

function persistStreamResult(body: any, reply: string, intent: MockIntent | null) {
  const id = Number(body?.sessionId);
  const list = messagesBySession[id];
  if (!list) return;
  // 避免重复写入同一条用户消息（连续对话兜底）
  const last = list[list.length - 1];
  const adjacentSame = !!last && last.role === 'user' && last.content === body?.message;
  const newRows: any[] = [];
  if (!adjacentSame) {
    newRows.push({ id: nextMessageId++, role: 'user', content: String(body?.message || '') });
  }
  newRows.push({ id: nextMessageId++, role: 'assistant', content: reply });
  // 流式期间即时落库的卡片排在本轮用户/助手消息之后
  const pending = pendingCardIds[id] || [];
  const firstCardIdx = pending.length ? list.findIndex((m) => m.id === pending[0]) : -1;
  list.splice(firstCardIdx >= 0 ? firstCardIdx : list.length, 0, ...newRows);
  delete pendingCardIds[id];
  // 交互卡片由前端在收到 card 事件时持久化（带 messageId 支持原地更新），此处不重复写入
  const session = sessions.find((s) => s.id === id);
  if (session) {
    if (!session.title || session.title === '新会话') {
      session.title = String(body?.message || '').slice(0, 20) || '新会话';
    }
    session.updateTime = nowText();
  }
}

function createChatStream(body: any, signal?: AbortSignal | null): Response {
  const intent = resolveIntent(String(body?.message || ''), body);
  const frames = buildFrames(body, intent);
  const encoder = new TextEncoder();
  let timer: ReturnType<typeof setTimeout> | null = null;
  let stopped = false;

  const cleanup = () => {
    stopped = true;
    if (timer) {
      clearTimeout(timer);
      timer = null;
    }
  };

  const stream = new ReadableStream<Uint8Array>({
    start(controller) {
      let i = 0;
      const push = () => {
        if (stopped) return;
        if (i >= frames.length) {
          controller.close();
          persistStreamResult(body, buildReply(String(body?.message || '').trim(), intent), intent);
          return;
        }
        controller.enqueue(encoder.encode(frames[i++]));
        timer = setTimeout(push, 320);
      };
      timer = setTimeout(push, 260);
      signal?.addEventListener('abort', () => {
        if (stopped) return;
        cleanup();
        try {
          // 补发终态事件，避免调用方把 abort 误判为"未收到完成事件"
          controller.enqueue(encoder.encode('event: stopped\ndata: {}\n\n'));
          controller.close();
        } catch {
          /* already closed */
        }
        // 用户停止/切换会话时后端仍会落库已生成内容，mock 保持一致
        persistStreamResult(body, buildReply(String(body?.message || '').trim(), intent), intent);
      });
    },
    cancel() {
      cleanup();
    },
  });

  return new Response(stream, {
    status: 200,
    headers: { 'Content-Type': 'text/event-stream; charset=utf-8', 'Cache-Control': 'no-cache' },
  });
}

/** 在 mock 模式下接管 Agent 对话的 fetch 请求（仅匹配 /api/qa/ai/agent/chat） */
export function setupAiWorkbenchStreamMock(): void {
  const w = window as any;
  if (w.__mokaAiStreamMocked) return;
  w.__mokaAiStreamMocked = true;

  const originalFetch = window.fetch.bind(window);
  window.fetch = ((input: RequestInfo | URL, init?: RequestInit) => {
    const url = input instanceof Request ? input.url : String(input);
    const path = url.split('?')[0];
    if (!STREAM_URL_RE.test(path)) {
      return originalFetch(input as any, init);
    }
    let body: any = {};
    if (typeof init?.body === 'string') {
      try {
        body = JSON.parse(init.body);
      } catch {
        /* ignore */
      }
    }
    return Promise.resolve(createChatStream(body, init?.signal));
  }) as typeof fetch;
}
