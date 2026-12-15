import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

// ==================== 演示数据（内存态，刷新页面后重置） ====================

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

export const aiWorkbenchMockRoutes: MockRoute[] = [
  requirementListMockRoute,
  requirementDetailMockRoute,
  testCaseListMockRoute,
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
