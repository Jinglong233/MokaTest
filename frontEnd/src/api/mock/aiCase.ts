import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

/**
 * AI 用例生成页面 mock
 *
 * 非流式接口走 axios mock 路由；
 * 流式 SSE 接口（cases/stream、stream）由 fetch 直连，在 setupMock 中挂 fetch 拦截返回模拟 SSE。
 */

interface MockDimension {
  id: string;
  title: string;
  category: string;
  status: string;
}

interface MockDraft {
  draftId: string;
  caseName: string;
  preCondition?: string;
  testSteps?: { step: string; expected: string }[];
  caseType?: string;
  priority?: string;
  tags?: string;
  expectDuration?: number;
  coverPoints?: string[];
  dupWithExisting?: boolean;
  _round?: number;
}

interface MockRecord {
  recordNo: string;
  requirementId: number | string;
  status: 'ACTIVE' | 'COMPLETED';
  currentStage: string;
  dimensions: MockDimension[];
  pool: MockDraft[];
  adopted: any[];
  rounds: any[];
  latestRound: any;
  audit: any;
  text: string;
  stagePayload: string;
}

const records = new Map<string, MockRecord>();
let recordSeq = 0;
let draftSeq = 0;
let caseCodeSeq = 1000;

function clone<T>(value: T): T {
  return JSON.parse(JSON.stringify(value));
}

function parseJsonData<T>(data: any, fallback: T): T {
  if (data == null || data === '') return fallback;
  if (typeof data === 'string') {
    try {
      return JSON.parse(data) as T;
    } catch {
      return fallback;
    }
  }
  return data as T;
}

// ==================== 模拟数据 ====================

const DIMENSION_SEEDS = [
  { id: 'tp-1', title: '正常登录流程验证', category: 'FUNCTION' },
  { id: 'tp-2', title: '密码错误与账号锁定', category: 'EXCEPTION' },
  { id: 'tp-3', title: '越权与权限校验', category: 'PERMISSION' },
  { id: 'tp-4', title: '会话过期与令牌安全', category: 'SECURITY' },
];

interface DraftSeed {
  caseName: string;
  priority: string;
  caseType: string;
  preCondition: string;
  tags: string;
  steps: [string, string][];
  dup?: boolean;
}

const DRAFT_SEEDS: Record<string, DraftSeed[]> = {
  'tp-1': [
    {
      caseName: '正常账号密码登录成功',
      priority: 'P0',
      caseType: 'FUNCTION',
      preCondition: '已注册有效账号并处于登录页',
      tags: '登录,冒烟',
      steps: [
        ['输入已注册账号和正确密码', '账号与密码校验通过'],
        ['点击「登录」按钮', '登录成功并跳转到工作台首页'],
        ['查看顶部用户信息', '展示当前登录用户昵称与头像'],
      ],
    },
    {
      caseName: '勾选记住我后重新打开浏览器保持登录',
      priority: 'P2',
      caseType: 'FUNCTION',
      preCondition: '账号可正常登录',
      tags: '登录,会话',
      steps: [
        ['勾选「记住我」并完成登录', '登录成功'],
        ['关闭浏览器后重新访问系统', '无需再次输入密码，直接进入工作台'],
      ],
    },
  ],
  'tp-2': [
    {
      caseName: '连续输错 5 次密码锁定账号',
      priority: 'P1',
      caseType: 'EXCEPTION',
      preCondition: '存在可登录的测试账号',
      tags: '登录,异常',
      steps: [
        ['连续 5 次输入错误密码并提交', '前 4 次提示密码错误，第 5 次提示账号已锁定'],
        ['使用正确密码再次登录', '仍提示账号已锁定，并告知解锁方式'],
      ],
    },
    {
      caseName: '空密码提交登录校验',
      priority: 'P2',
      caseType: 'FUNCTION',
      preCondition: '处于登录页',
      tags: '登录,校验',
      steps: [['输入账号，密码留空后点击登录', '提示请输入密码，不发起登录请求']],
    },
  ],
  'tp-3': [
    {
      caseName: '普通成员访问管理员接口返回 403',
      priority: 'P1',
      caseType: 'PERMISSION',
      preCondition: '已登录普通成员账号',
      tags: '权限,越权',
      steps: [
        ['直接请求管理员用户管理接口', '返回 403 无权限提示，不返回敏感数据'],
        ['查看页面提示', '展示无权限说明并保持当前页面'],
      ],
    },
    {
      caseName: '跨项目访问资源被拒绝',
      priority: 'P1',
      caseType: 'PERMISSION',
      preCondition: '用户仅属于项目 A',
      tags: '权限,隔离',
      dup: true,
      steps: [['携带项目 A 的上下文访问项目 B 的用例详情', '返回无权限，不泄露项目 B 数据']],
    },
  ],
  'tp-4': [
    {
      caseName: 'Token 过期后自动跳转登录页',
      priority: 'P1',
      caseType: 'FUNCTION',
      preCondition: '已登录且令牌已过期',
      tags: '登录,会话',
      steps: [['停留至令牌过期后点击任意菜单', '接口返回登录失效，跳转登录页并保留原地址']],
    },
    {
      caseName: '退出登录后旧 Token 立即失效',
      priority: 'P1',
      caseType: 'FUNCTION',
      preCondition: '用户已登录',
      tags: '登录,安全',
      steps: [
        ['点击退出登录', '清理本地会话并返回登录页'],
        ['使用退出前的旧 Token 请求接口', '返回登录失效，拒绝访问'],
      ],
    },
  ],
};

const SUPPLEMENTAL_SEEDS: DraftSeed[] = [
  {
    caseName: '补充场景校验',
    priority: 'P1',
    caseType: 'FUNCTION',
    preCondition: '已有该测试点的前置数据',
    tags: '补充,回归',
    steps: [
      ['按补充场景执行关键操作', '结果符合预期'],
      ['检查关联提示与数据状态', '无异常报错'],
    ],
  },
  {
    caseName: '边界输入验证',
    priority: 'P2',
    caseType: 'FUNCTION',
    preCondition: '已准备边界测试数据',
    tags: '补充,边界',
    steps: [['输入边界值并提交', '系统按规则校验并给出正确反馈']],
  },
];

function reqSummaryOf(reqId: number | string) {
  return {
    reqCode: 'REQ-2026-0042',
    title: '用户登录与权限管理优化（Mock）',
    requirementId: reqId,
    archivedAudit: null,
  };
}

function defaultAudit(dimCount: number) {
  return {
    overallVerdict: 'SUFFICIENT',
    coverageRate: 100,
    coveredPoints: dimCount,
    totalPoints: dimCount,
    summary: '所有测试点均已覆盖，未发现明显遗漏',
  };
}

function makeDraft(tpId: string, seed: DraftSeed, round: number): MockDraft {
  return {
    draftId: `MOCK-D-${++draftSeq}`,
    caseName: seed.caseName,
    preCondition: seed.preCondition,
    testSteps: seed.steps.map(([step, expected]) => ({ step, expected })),
    caseType: seed.caseType,
    priority: seed.priority,
    tags: seed.tags,
    expectDuration: 120,
    coverPoints: [tpId],
    dupWithExisting: !!seed.dup,
    _round: round,
  };
}

function createRecord(requirementId: number | string): MockRecord {
  const record: MockRecord = {
    recordNo: `CG-MOCK-${String(++recordSeq).padStart(3, '0')}`,
    requirementId,
    status: 'ACTIVE',
    currentStage: 'POINTS_GEN',
    dimensions: [],
    pool: [],
    adopted: [],
    rounds: [],
    latestRound: { roundNo: 1, type: 'gen', status: 'RUNNING' },
    audit: null,
    text: '',
    stagePayload: JSON.stringify({ pool: [], testPoints: [] }),
  };
  records.set(record.recordNo, record);
  return record;
}

function syncStagePayload(record: MockRecord) {
  record.stagePayload = JSON.stringify({
    pool: clone(record.pool),
    testPoints: clone(record.dimensions),
  });
}

function markStopped(recordNo: string) {
  const record = records.get(recordNo);
  if (!record || record.status !== 'ACTIVE') return;
  record.status = 'COMPLETED';
  record.currentStage = 'COMPLETED';
  record.latestRound = { ...(record.latestRound || {}), status: 'STOPPED' };
  record.dimensions.forEach((dim) => {
    if (dim.status === 'GENERATING') dim.status = 'PENDING';
  });
  syncStagePayload(record);
}

// ==================== SSE 模拟 ====================

interface SseStep {
  delay: number;
  event?: string;
  data?: any | (() => any);
  fn?: () => void;
}

function resolveStepData(data: SseStep['data']) {
  return typeof data === 'function' ? data() : data;
}

function createSseResponse(
  steps: SseStep[],
  signal: AbortSignal | null | undefined,
  onAbort?: () => void,
): Response {
  const encoder = new TextEncoder();
  const stream = new ReadableStream<Uint8Array>({
    start(controller) {
      let index = 0;
      let stopped = false;
      let timer: ReturnType<typeof setTimeout> | undefined;

      const cleanup = () => {
        if (timer) clearTimeout(timer);
        signal?.removeEventListener('abort', handleAbort);
      };

      const handleAbort = () => {
        if (stopped) return;
        stopped = true;
        cleanup();
        onAbort?.();
        const err = new Error('The operation was aborted');
        err.name = 'AbortError';
        try {
          controller.error(err);
        } catch {
          // 流可能已关闭
        }
      };

      if (signal?.aborted) {
        handleAbort();
        return;
      }
      signal?.addEventListener('abort', handleAbort);

      const next = () => {
        if (stopped) return;
        if (index >= steps.length) {
          stopped = true;
          cleanup();
          try {
            controller.close();
          } catch {
            // 流可能已关闭
          }
          return;
        }
        const step = steps[index++];
        timer = setTimeout(() => {
          if (stopped) return;
          try {
            step.fn?.();
            if (step.event) {
              const raw = resolveStepData(step.data);
              const text = typeof raw === 'string' ? raw : JSON.stringify(raw ?? {});
              const payload = text
                .split('\n')
                .map((line) => `data:${line}`)
                .join('\n');
              controller.enqueue(encoder.encode(`event:${step.event}\n${payload}\n\n`));
            }
            next();
          } catch (e) {
            stopped = true;
            cleanup();
            try {
              controller.error(e);
            } catch {
              // 流可能已关闭
            }
          }
        }, step.delay);
      };
      next();
    },
  });
  return new Response(stream, {
    status: 200,
    headers: {
      'Content-Type': 'text/event-stream; charset=utf-8',
      'Cache-Control': 'no-cache',
    },
  });
}

function seedsForDimension(dim: MockDimension): DraftSeed[] {
  const predefined = DRAFT_SEEDS[dim.id];
  if (predefined?.length) return predefined;
  return [
    {
      caseName: `${dim.title} - 主流程验证`,
      priority: 'P1',
      caseType: dim.category || 'FUNCTION',
      preCondition: `已准备「${dim.title}」所需前置条件`,
      tags: '生成,主流程',
      steps: [
        ['按测试点描述执行核心操作', '系统正常响应，结果符合预期'],
        ['检查页面提示与数据状态', '展示正确且无异常报错'],
      ],
    },
    {
      caseName: `${dim.title} - 异常分支校验`,
      priority: 'P2',
      caseType: 'EXCEPTION',
      preCondition: `已构造「${dim.title}」对应异常条件`,
      tags: '生成,异常',
      steps: [['提交异常数据或执行异常操作', '系统正确拦截并给出明确提示']],
    },
  ];
}

function buildBatchSteps(record: MockRecord, instruction: string): SseStep[] {
  const steps: SseStep[] = [];
  const add = (delay: number, event?: string, data?: SseStep['data'], fn?: () => void) => {
    steps.push({ delay, event, data, fn });
  };

  const hasSavedDims = record.dimensions.length > 0;
  const dims: MockDimension[] = (hasSavedDims
    ? clone(record.dimensions).map((d) => ({ id: d.id, title: d.title, category: d.category || 'FUNCTION' }))
    : DIMENSION_SEEDS.map((seed) => ({ ...seed })))
    .map((d) => ({ ...d, status: 'PENDING' }));
  record.pool = [];
  record.adopted = [];
  record.rounds = [];
  record.audit = null;
  record.status = 'ACTIVE';
  record.latestRound = { roundNo: 1, type: 'gen', status: 'RUNNING' };

  add(150, 'record', { recordNo: record.recordNo });
  add(120, 'stage', { stage: 'gen' });
  add(450, 'thinking', hasSavedDims
    ? '\n正在按确认的测试点逐点生成用例…'
    : '正在解析需求背景、业务规则与验收要点…\n正在拆解测试点与覆盖维度…');
  add(750, 'dimensions', dims, () => {
    record.dimensions = dims;
    record.currentStage = 'CASE_GEN';
  });

  dims.forEach((dim, dimIdx) => {
    const seeds = seedsForDimension(dim);
    add(dimIdx === 0 ? 280 : 360, 'point_start', { tpId: dim.id, title: dim.title }, () => {
      dim.status = 'GENERATING';
    });
    add(200, 'thinking', `\n正在围绕「${dim.title}」生成测试用例…`);
    seeds.forEach((seed, seedIdx) => {
      const draft = makeDraft(dim.id, seed, 1);
      add(seedIdx === 0 ? 380 : 420, 'case', clone(draft), () => {
        record.pool.push(draft);
      });
    });
    add(220, 'point_done', { tpId: dim.id, title: dim.title, caseCount: seeds.length }, () => {
      dim.status = 'COVERED';
    });
  });

  add(280, 'stage', { stage: 'audit' });
  add(20, 'thinking', '\n正在审查覆盖度与重复用例…');
  const audit = defaultAudit(dims.length);
  add(700, 'audit', audit, () => {
    record.audit = audit;
  });
  add(550, 'result', () => ({
    poolDrafts: clone(record.pool),
    dimensions: clone(record.dimensions),
    audit: record.audit,
    citations: [],
  }), () => {
    record.status = 'COMPLETED';
    record.currentStage = 'COMPLETED';
    record.latestRound = { roundNo: 1, type: 'gen', status: 'DONE' };
    record.rounds.push({
      roundNo: 1,
      instruction: instruction || '生成用例',
      type: 'gen',
      status: 'DONE',
      drafts: clone(record.pool),
    });
    syncStagePayload(record);
  });

  return steps;
}

function cleanTopic(raw: string): string {
  return raw
    .replace(/^[\s,，。.:：;；、]+/, '')
    .replace(/^(一下|一些|一个|个|点|下|条)\s*/, '')
    .replace(/[\s,，。.:：;；、]+$/, '')
    .trim();
}

function inferCategory(text: string): string {
  if (/权限|越权|角色|授权/.test(text)) return 'PERMISSION';
  if (/安全|加密|令牌|token|csrf|xss/i.test(text)) return 'SECURITY';
  if (/异常|失败|错误|超时|锁定/.test(text)) return 'EXCEPTION';
  if (/边界|上限|下限|最大|最小|长度/.test(text)) return 'BOUNDARY';
  return 'FUNCTION';
}

const CATEGORY_LABELS: Record<string, string> = {
  FUNCTION: '功能',
  BOUNDARY: '边界',
  EXCEPTION: '异常',
  PERMISSION: '权限',
  SECURITY: '安全',
};

function buildPointsSteps(record: MockRecord, body: any): SseStep[] {
  const steps: SseStep[] = [];
  const add = (delay: number, event?: string, data?: SseStep['data'], fn?: () => void) => {
    steps.push({ delay, event, data, fn });
  };
  const instruction = String(body.instruction || '').trim();
  const isRefine = Array.isArray(body.testPoints);
  record.status = 'ACTIVE';
  record.currentStage = 'POINTS_GEN';
  record.latestRound = { ...(record.latestRound || { roundNo: 1 }), type: 'points', status: 'RUNNING' };

  if (!isRefine) {
    record.dimensions = [];
    record.pool = [];
    record.adopted = [];
    record.rounds = [];
    record.audit = null;
    record.text = '';
    const dims: MockDimension[] = DIMENSION_SEEDS.map((seed) => ({ ...seed, status: 'PENDING' }));
    add(140, 'record', { recordNo: record.recordNo });
    add(90, 'delta', '正在分析需求背景与验收要点，梳理需要覆盖的测试点…');
    add(520, 'delta', `\n\n结合需求涉及的场景，初步拆解出 ${dims.length} 个测试点：\n${dims.map((d, i) => `${i + 1}. ${d.title}`).join('\n')}\n\n请在上方确认、增删或修改测试点；也可以继续告诉我需要补充或去掉的点，确认后再开始生成用例。`);
    add(600, 'done', { recordNo: record.recordNo, testPoints: clone(dims) }, () => {
      record.dimensions = dims;
      record.currentStage = 'POINTS_CONFIRM';
      record.latestRound = { roundNo: 1, type: 'points', status: 'DONE' };
      syncStagePayload(record);
    });
    return steps;
  }

  const current: MockDimension[] = (Array.isArray(body.testPoints) ? body.testPoints : [])
    .map((p: any, idx: number) => ({
      id: p.id || p.tpId || `tp-${idx + 1}`,
      title: String(p.title || p.name || '').trim(),
      category: p.category || 'FUNCTION',
      status: 'PENDING',
    }))
    .filter((p: MockDimension) => p.title);
  const nextDims: MockDimension[] = clone(current);
  let reply = '';
  const delMatch = instruction.match(/(?:删掉|删除|去掉|移除)\s*(.+)/);
  if (delMatch) {
    const topic = cleanTopic(delMatch[1]);
    const targetIdx = nextDims.findIndex((d) => topic && (d.title.includes(topic) || topic.includes(d.title)));
    if (targetIdx >= 0) {
      const removed = nextDims[targetIdx];
      nextDims.splice(targetIdx, 1);
      reply = `已移除测试点「${removed.title}」，当前保留 ${nextDims.length} 个测试点。还需要调整可以继续告诉我，确认无误后点击「确认并生成用例」。`;
    } else {
      reply = `没有找到与「${topic || instruction}」匹配的测试点，可以直接在上方列表中删除，或换个关键词再告诉我。`;
    }
  } else {
    const addMatch = instruction.match(/(?:补充|增加|新增|添加|加上|再加|补一个|加一个|补|加)\s*(.+)/);
    const topicRaw = addMatch ? cleanTopic(addMatch[1]) : cleanTopic(instruction);
    let title = '';
    if (/第三方/.test(instruction)) title = '第三方登录与授权回调验证';
    else if (topicRaw) {
      const suffix = /(验证|测试|场景)$/.test(topicRaw) ? '' : '验证';
      title = `${topicRaw}${suffix}`;
    }
    const dedup = !!title && nextDims.some((d) => d.title === title);
    if (title && !dedup) {
      const category = inferCategory(title);
      const added: MockDimension = {
        id: `tp-refine-${Date.now().toString(36)}-${nextDims.length + 1}`,
        title,
        category,
        status: 'PENDING',
      };
      nextDims.push(added);
      reply = `已补充测试点「${added.title}」，归类为「${CATEGORY_LABELS[category] || category}」，当前共 ${nextDims.length} 个测试点。确认无误后点击「确认并生成用例」即可开始生成。`;
    } else if (dedup) {
      reply = `测试点「${title}」已经在列表中了，当前共 ${nextDims.length} 个测试点。可以直接在上方修改标题或分类，确认后开始生成用例。`;
    } else {
      reply = `收到，当前保留 ${nextDims.length} 个测试点。可以说「补充 XXX」或「去掉 XXX」，也可以在上方列表手动编辑，确认后开始生成用例。`;
    }
  }

  add(120, 'record', { recordNo: record.recordNo });
  const chunks = reply.length > 24 ? [reply.slice(0, 24), reply.slice(24)] : [reply];
  chunks.forEach((chunk, idx) => {
    add(idx === 0 ? 260 : 320, 'delta', chunk);
  });
  add(320, 'done', { recordNo: record.recordNo, testPoints: clone(nextDims) }, () => {
    record.dimensions = nextDims;
    record.currentStage = 'POINTS_CONFIRM';
    record.latestRound = { ...(record.latestRound || { roundNo: 1 }), type: 'points', status: 'DONE' };
    syncStagePayload(record);
  });
  return steps;
}

function buildPointSteps(record: MockRecord, targetTpId: string, instruction: string): SseStep[] {
  const dim = record.dimensions.find((item) => item.id === targetTpId);
  if (!dim) return [];

  const steps: SseStep[] = [];
  const add = (delay: number, event?: string, data?: SseStep['data'], fn?: () => void) => {
    steps.push({ delay, event, data, fn });
  };

  record.status = 'ACTIVE';
  record.currentStage = 'CASE_GEN';
  record.latestRound = { ...(record.latestRound || { roundNo: 1, type: 'gen' }), status: 'RUNNING' };

  const firstDelta = `正在结合测试点「${dim.title}」补充用例…`;
  const secondDelta = '\n已确认需要补充 2 条用例，正在生成…';

  add(120, 'stage', { stage: 'gen' });
  add(20, 'point_start', { tpId: dim.id, title: dim.title }, () => {
    dim.status = 'GENERATING';
  });
  add(320, 'delta', firstDelta, () => {
    record.text += firstDelta;
  });
  add(450, 'delta', secondDelta, () => {
    record.text += secondDelta;
  });

  const newDrafts: MockDraft[] = [];
  SUPPLEMENTAL_SEEDS.forEach((seed, seedIdx) => {
    const draft = makeDraft(dim.id, {
      ...seed,
      caseName: `${dim.title} - ${seed.caseName}`,
      caseType: dim.category,
    }, 2);
    newDrafts.push(draft);
    add(seedIdx === 0 ? 500 : 450, 'case', clone(draft), () => {
      record.pool.push(draft);
    });
  });

  add(260, 'point_done', { tpId: dim.id, title: dim.title, caseCount: newDrafts.length }, () => {
    dim.status = 'COVERED';
  });
  const audit = record.audit || defaultAudit(record.dimensions.length);
  add(260, 'audit', audit, () => {
    record.audit = audit;
  });
  add(420, 'result', () => ({
    type: 'point',
    pointCaseCount: newDrafts.length,
    poolDrafts: clone(record.pool),
    dimensions: clone(record.dimensions),
    audit,
    citations: [],
  }), () => {
    record.status = 'COMPLETED';
    record.currentStage = 'COMPLETED';
    record.latestRound = { roundNo: 1, type: 'gen', status: 'DONE' };
    record.rounds.push({
      roundNo: 1,
      instruction: instruction || '',
      tpId: dim.id,
      type: 'gen',
      status: 'DONE',
      drafts: clone(newDrafts),
    });
    syncStagePayload(record);
  });

  return steps;
}

function buildAttachSteps(recordNo: string): SseStep[] {
  const record = records.get(recordNo);
  if (!record) {
    return [{ delay: 150, event: 'expired', data: {} }];
  }
  const steps: SseStep[] = [];
  if (record.text) {
    steps.push({ delay: 100, event: 'restore', data: record.text });
  }
  if (record.dimensions.length) {
    steps.push({ delay: 60, event: 'dimensions', data: clone(record.dimensions) });
  }
  const active = record.status === 'ACTIVE';
  steps.push({
    delay: 400,
    event: 'result',
    data: () => ({
      poolDrafts: clone(record.pool),
      dimensions: clone(record.dimensions),
      audit: record.audit || defaultAudit(record.dimensions.length),
      citations: [],
    }),
    fn: active
      ? () => {
          record.status = 'COMPLETED';
          record.currentStage = 'COMPLETED';
          record.latestRound = { ...(record.latestRound || { roundNo: 1, type: 'gen' }), status: 'DONE' };
          record.rounds.push({
            roundNo: 1,
            instruction: '',
            type: 'gen',
            status: 'DONE',
            drafts: clone(record.pool),
          });
          syncStagePayload(record);
        }
      : undefined,
  });
  return steps;
}

function serializeRecord(record: MockRecord) {
  return {
    recordNo: record.recordNo,
    status: record.status,
    currentStage: record.currentStage,
    latestRound: record.latestRound,
    dimensions: clone(record.dimensions),
    rounds: clone(record.rounds),
    stagePayload: record.stagePayload,
  };
}

// ==================== axios 接口 ====================

function pathRecordNo(path: string, suffix = '') {
  const pattern = suffix
    ? new RegExp(`/record/([^/]+)/${suffix}$`)
    : /\/record\/([^/]+)$/;
  return decodeURIComponent(path.match(pattern)?.[1] || '');
}

export const aiCaseMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: /^\/api\/qa\/ai\/case\/req-summary\/[^/]+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const reqId = path.split('/').pop() || '';
      return reqSummaryOf(reqId);
    },
  },
  {
    method: 'get',
    url: '/api/qa/ai/case/records',
    response: (config: AxiosRequestConfig) => {
      const requirementId = (config.params || {}).requirementId;
      return [...records.values()]
        .filter((item) => String(item.requirementId) === String(requirementId))
        .map(serializeRecord);
    },
  },
  {
    method: 'get',
    url: /^\/api\/qa\/ai\/case\/record\/[^/]+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const record = records.get(pathRecordNo(path));
      return record ? serializeRecord(record) : null;
    },
  },
  {
    method: 'put',
    url: /^\/api\/qa\/ai\/case\/record\/[^/]+\/drafts$/,
    response: (config: AxiosRequestConfig, path: string) => {
      const record = records.get(pathRecordNo(path, 'drafts'));
      if (record) {
        record.pool = parseJsonData<any[]>(config.data, []);
        syncStagePayload(record);
      }
      return true;
    },
  },
  {
    method: 'put',
    url: /^\/api\/qa\/ai\/case\/record\/[^/]+\/testPoints$/,
    response: (config: AxiosRequestConfig, path: string) => {
      const record = records.get(pathRecordNo(path, 'testPoints'));
      if (record) {
        const points = parseJsonData<any[]>(config.data, []);
        record.dimensions = points.map((point: any) => ({
          id: point.id || point.tpId,
          title: point.title || point.name || '',
          category: point.category || 'FUNCTION',
          status: point.status || 'PENDING',
        }));
        record.status = 'ACTIVE';
        record.currentStage = 'POINTS_CONFIRM';
        syncStagePayload(record);
      }
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/qa/ai/case/adopt',
    response: (config: AxiosRequestConfig) => {
      const body = parseJsonData<any>(config.data, {});
      const record = records.get(String(body.recordNo || ''));
      const items = Array.isArray(body.items) ? body.items : [];
      const savedList = items.map((item: any) => {
        const caseCode = `TC-${++caseCodeSeq}`;
        if (record) {
          const idx = record.pool.findIndex((draft) => draft.draftId === item.draftId);
          if (idx >= 0) record.pool.splice(idx, 1);
          record.adopted.push({ ...item, caseCode });
        }
        return { draftId: item.draftId, caseCode };
      });
      if (record) syncStagePayload(record);
      return { savedList };
    },
  },
  {
    method: 'post',
    url: '/api/qa/ai/case/stop',
    response: (config: AxiosRequestConfig) => {
      const recordNo = String((config.params || {}).recordNo || '');
      if (recordNo) markStopped(recordNo);
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/qa/ai/case/archive',
    response: (config: AxiosRequestConfig) => {
      const recordNo = String((config.params || {}).recordNo || '');
      const record = records.get(recordNo);
      if (record) {
        record.status = 'COMPLETED';
        syncStagePayload(record);
      }
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/qa/ai/case/deleteRecord',
    response: (config: AxiosRequestConfig) => {
      const recordNo = String((config.params || {}).recordNo || '');
      records.delete(recordNo);
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/qa/ai/case/auditCoverage',
    response: (config: AxiosRequestConfig) => {
      const body = parseJsonData<any>(config.data, {});
      const record = records.get(String(body.recordNo || ''));
      const audit = record?.audit || defaultAudit(record?.dimensions.length || 0);
      if (record) {
        record.audit = audit;
        syncStagePayload(record);
      }
      return audit;
    },
  },
];

// ==================== fetch SSE 拦截 ====================

export function aiCaseFetchMock(input: RequestInfo | URL, init?: RequestInit): Response | null {
  const url = typeof input === 'string'
    ? input
    : input instanceof URL
      ? input.toString()
      : input.url;
  let parsed: URL;
  try {
    parsed = new URL(url, 'http://localhost');
  } catch {
    return null;
  }
  const path = parsed.pathname;
  const method = (init?.method || 'GET').toUpperCase();
  const signal = init?.signal;

  if (method === 'POST' && path.endsWith('/api/qa/ai/case/points/stream')) {
    const body = parseJsonData<any>(typeof init?.body === 'string' ? init.body : '', {});
    let record = body.recordNo ? records.get(String(body.recordNo)) : undefined;
    if (!record) record = createRecord(body.requirementId ?? 0);
    return createSseResponse(
      buildPointsSteps(record, body),
      signal,
      () => markStopped(record!.recordNo),
    );
  }

  if (method === 'POST' && path.endsWith('/api/qa/ai/case/cases/stream')) {
    const body = parseJsonData<any>(typeof init?.body === 'string' ? init.body : '', {});
    if (body.targetTpId) {
      const record = body.recordNo ? records.get(String(body.recordNo)) : undefined;
      if (!record) {
        return createSseResponse(
          [{ delay: 120, event: 'error', data: '会话不存在（Mock）' }],
          signal,
        );
      }
      const steps = buildPointSteps(record, String(body.targetTpId), String(body.instruction || ''));
      if (!steps.length) {
        return createSseResponse(
          [{ delay: 120, event: 'error', data: '测试点不存在（Mock）' }],
          signal,
        );
      }
      return createSseResponse(steps, signal, () => markStopped(record.recordNo));
    }
    const record = createRecord(body.requirementId ?? 0);
    return createSseResponse(
      buildBatchSteps(record, String(body.instruction || '')),
      signal,
      () => markStopped(record.recordNo),
    );
  }

  if (method === 'GET' && path.endsWith('/api/qa/ai/case/stream')) {
    const recordNo = parsed.searchParams.get('recordNo') || '';
    return createSseResponse(buildAttachSteps(recordNo), signal);
  }

  return null;
}
