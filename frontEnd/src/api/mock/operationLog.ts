import dayjs from 'dayjs';
import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

interface MockOpLog {
  id: number;
  operateTime: string;
  module: string;
  operateType: string;
  targetType: string;
  targetName: string;
  targetId: number;
  description: string;
  responseCode: number;
  responseMsg: string;
  ip: string;
  durationMs: number;
  operatorId: number;
  operatorName: string;
  userAgent: string;
  requestParams: string;
}

const OPERATORS = [
  { id: 1, name: '超管演示账号' },
  { id: 1001, name: '张三' },
  { id: 1002, name: '李四' },
  { id: 1004, name: '赵六' },
];

const UAS = [
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
  'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Safari/605.1.15',
];

const MODULE_OPTIONS = [
  { value: 'project', label: '项目管理' },
  { value: 'team', label: '团队管理' },
  { value: 'qa', label: '质量管理' },
  { value: 'auto', label: '自动化测试' },
  { value: 'report', label: '测试报告' },
  { value: 'user', label: '用户管理' },
];

const TYPE_OPTIONS = [
  { value: 'CREATE', label: '新增' },
  { value: 'UPDATE', label: '编辑' },
  { value: 'DELETE', label: '删除' },
  { value: 'EXECUTE', label: '执行' },
  { value: 'TRANSITION', label: '流转' },
  { value: 'BIND', label: '绑定' },
  { value: 'UNBIND', label: '解绑' },
  { value: 'IMPORT', label: '导入' },
  { value: 'EXPORT', label: '导出' },
  { value: 'LOGIN', label: '登录' },
  { value: 'LOGOUT', label: '登出' },
  { value: 'BATCH_DELETE', label: '批量删除' },
];

const TARGET_TYPE_OPTIONS = [
  { value: 'project', label: '项目' },
  { value: 'team', label: '团队' },
  { value: 'teamMember', label: '团队成员' },
  { value: 'projectMember', label: '项目成员' },
  { value: 'requirement', label: '需求' },
  { value: 'bug', label: 'BUG' },
  { value: 'testCase', label: '测试用例' },
  { value: 'testCaseSet', label: '用例集' },
  { value: 'testPlan', label: '测试计划' },
  { value: 'user', label: '用户' },
];

// 变更/字段列表/纯文本三类 description 模板，循环拼装
const STEPS_JSON = JSON.stringify([
  { step: '<p>输入正确用户名和错误密码，点击登录</p>', expected: '<p>提示「用户名或密码错误」且不跳转</p>' },
  { step: '<p>连续输错 5 次后再次尝试</p>', expected: '<p>提示账号已锁定</p>' },
]);

const TEMPLATES: Array<() => Partial<MockOpLog>> = [
  () => ({
    module: 'qa', operateType: 'UPDATE', targetType: 'requirement',
    targetName: '登录页改版（二稿）', targetId: 9001,
    description: JSON.stringify([
      { field: 'title', label: '标题', old: '登录页改版（一稿）', ne: '登录页改版（二稿）' },
      { field: 'status', label: '状态', old: 'DEVELOPING', ne: 'TESTING' },
      { field: 'ownerId', label: '负责人', old: 1001, ne: 1002 },
    ]),
  }),
  () => ({
    module: 'qa', operateType: 'CREATE', targetType: 'testCase',
    targetName: '登录-密码错误提示', targetId: 9101,
    description: JSON.stringify([
      { field: 'caseName', label: '用例名称', value: '登录-密码错误提示' },
      { field: 'caseType', label: '用例类型', value: 'FUNCTION' },
      { field: 'priority', label: '优先级', value: 'HIGH' },
      { field: 'testSteps', label: '测试步骤', value: STEPS_JSON },
    ]),
  }),
  () => ({
    module: 'qa', operateType: 'DELETE', targetType: 'bug',
    targetName: '偶现登录白屏', targetId: 9201,
    description: JSON.stringify([
      { field: 'title', label: '标题', value: '偶现登录白屏' },
      { field: 'severity', label: '严重程度', value: 'NORMAL' },
      { field: 'closeReason', label: '关闭原因', value: 'CANNOT_REPRODUCE' },
    ]),
  }),
  () => ({
    module: 'project', operateType: 'BIND', targetType: 'projectMember',
    targetName: '张三', targetId: 1001,
    description: '分配角色「接口测试模板」',
  }),
  () => ({
    module: 'auto', operateType: 'EXECUTE', targetType: 'testPlan',
    targetName: '冒烟回归计划', targetId: 9301,
    description: '触发执行测试计划',
  }),
  () => ({
    module: 'user', operateType: 'LOGIN', targetType: 'user',
    targetName: 'admin', targetId: 1,
    description: '账号登录成功',
  }),
  () => ({
    module: 'team', operateType: 'UPDATE', targetType: 'team',
    targetName: '演示测试团队', targetId: 1,
    description: JSON.stringify([
      { field: 'teamName', label: '团队名称', old: '演示团队', ne: '演示测试团队' },
      { field: 'description', label: '团队描述', old: '', ne: 'Mock 演示团队 A' },
    ]),
  }),
];

let opLogs: MockOpLog[] = Array.from({ length: 220 }, (_, i) => {
  const template = TEMPLATES[i % TEMPLATES.length]();
  const operator = OPERATORS[i % OPERATORS.length];
  const failed = i % 11 === 0;
  return {
    id: 50000 + i,
    operateTime: dayjs(Date.now() - (i + 1) * 11 * 60 * 1000).format('YYYY-MM-DD HH:mm:ss'),
    module: template.module || '',
    operateType: template.operateType || '',
    targetType: template.targetType || '',
    targetName: template.targetName || '',
    targetId: template.targetId || 0,
    description: template.description || '',
    responseCode: failed ? 500 : 200,
    responseMsg: failed ? '服务器内部错误' : '',
    ip: `192.168.${Math.floor(i / 40) % 10}.${(i % 40) + 10}`,
    durationMs: 30 + (i % 17) * 45,
    operatorId: operator.id,
    operatorName: operator.name,
    userAgent: UAS[i % UAS.length],
    requestParams: JSON.stringify({ pageNum: 1, pageSize: 20, source: 'mock' }),
    ...template,
  };
});

function filterLogs(params: Record<string, string>) {
  let list = opLogs;
  if (params.module) list = list.filter((l) => l.module === params.module);
  if (params.operateType) list = list.filter((l) => l.operateType === params.operateType);
  if (params.targetType) list = list.filter((l) => l.targetType === params.targetType);
  if (params.operatorId) list = list.filter((l) => l.operatorId === Number(params.operatorId));
  if (params.status) {
    const ok = params.status === 'SUCCESS';
    list = list.filter((l) => (l.responseCode === 200) === ok);
  }
  if (params.ip) list = list.filter((l) => l.ip.includes(params.ip));
  if (params.keyword) {
    const kw = params.keyword.toLowerCase();
    list = list.filter((l) => l.targetName.toLowerCase().includes(kw) || l.description.toLowerCase().includes(kw));
  }
  if (params.startTime && params.endTime) {
    list = list.filter((l) => l.operateTime >= params.startTime && l.operateTime <= params.endTime);
  }
  return list;
}

export const operationLogMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/operationLog/list',
    response: (config: AxiosRequestConfig) => {
      const params = (config.params || {}) as Record<string, string>;
      const list = filterLogs(params);
      const pageNum = Number(params.pageNum) || 1;
      const pageSize = Number(params.pageSize) || 20;
      const start = (pageNum - 1) * pageSize;
      return { list: list.slice(start, start + pageSize), total: list.length };
    },
  },
  {
    method: 'get',
    url: /^\/api\/operationLog\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      return opLogs.find((l) => l.id === id) || null;
    },
  },
  {
    method: 'get',
    url: '/api/operationLog/moduleOptions',
    response: () => MODULE_OPTIONS,
  },
  {
    method: 'get',
    url: '/api/operationLog/typeOptions',
    response: () => TYPE_OPTIONS,
  },
  {
    method: 'get',
    url: '/api/operationLog/targetTypeOptions',
    response: () => TARGET_TYPE_OPTIONS,
  },
  {
    method: 'post',
    url: /^\/api\/operationLog\/delete\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      opLogs = opLogs.filter((l) => l.id !== id);
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/operationLog/batchDelete',
    response: (config: AxiosRequestConfig) => {
      const ids: number[] = JSON.parse(config.data || '[]');
      opLogs = opLogs.filter((l) => !ids.includes(l.id));
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/operationLog/clear',
    response: () => {
      opLogs = [];
      return true;
    },
  },
  {
    method: 'get',
    url: '/api/operationLog/export',
    response: (config: AxiosRequestConfig) => {
      const params = (config.params || {}) as Record<string, string>;
      const header = '时间,操作人,模块,类型,对象,状态,IP';
      const body = filterLogs(params)
        .map((l) =>
          [l.operateTime, l.operatorName, l.module, l.operateType, l.targetName, l.responseCode === 200 ? '成功' : '失败', l.ip].join(',')
        )
        .join('\n');
      return new Blob([`${header}\n${body}`], { type: 'text/csv' });
    },
  },
];
