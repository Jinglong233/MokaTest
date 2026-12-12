import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

export interface MockRole {
  id: number;
  name: string;
  code: string;
  description?: string;
  isSystem: number;
  scopeType?: string;
}

// 角色目录：系统预设（isSystem=1，只读展示）+ 自定义模板（可增删改）
let roles: MockRole[] = [
  { id: 2, name: '团队管理员', code: 'team_admin', description: '拥有本团队全部权限，管理员身份由团队设置决定', isSystem: 1, scopeType: 'TEAM' },
  { id: 5, name: '普通成员', code: 'team_member', description: '团队门票：本身不含业务权限，项目内权限由项目角色模板决定', isSystem: 1, scopeType: 'TEAM' },
  { id: 6, name: '项目管理员', code: 'project_admin', description: '由项目所有者决定，拥有该项目全部权限', isSystem: 1, scopeType: 'PROJECT' },
  { id: 7, name: '项目成员', code: 'project_member', description: '内置只读成员，全项目查看权限', isSystem: 1, scopeType: 'PROJECT' },
  { id: 101, name: '测试负责人', code: 'test_leader', description: '需求/用例/计划管理与流转，报告查看', isSystem: 0, scopeType: 'TEMPLATE' },
  { id: 102, name: '接口测试模板', code: 'tpl_api', description: 'API 场景与环境、全局变量管理', isSystem: 0, scopeType: 'TEMPLATE' },
  { id: 103, name: 'UI 测试模板', code: 'tpl_ui', description: 'UI 场景与元素库管理', isSystem: 0, scopeType: 'TEMPLATE' },
];

export function findRole(id: number): MockRole | undefined {
  return roles.find((r) => r.id === id);
}

// ===== 权限树（BUTTON 叶子按模块归组，与页面的 moduleMapping 对齐）=====
const ACTION_LABELS: Record<string, string> = {
  view: '查看',
  create: '新增',
  update: '编辑',
  delete: '删除',
  transition: '流转',
};

const MODULE_DEFS: Array<{
  prefix: string;
  title: string;
  short: string;
  actions: string[];
}> = [
  { prefix: 'project', title: '项目管理', short: '项目', actions: ['view', 'create', 'update', 'delete'] },
  { prefix: 'qa:requirement', title: '需求管理', short: '需求', actions: ['view', 'create', 'update', 'delete', 'transition'] },
  { prefix: 'qa:bug', title: 'BUG管理', short: 'BUG', actions: ['view', 'create', 'update', 'delete'] },
  { prefix: 'qa:testcase', title: '用例管理', short: '用例', actions: ['view', 'create', 'update', 'delete'] },
  { prefix: 'qa:testplan', title: '测试计划', short: '测试计划', actions: ['view', 'create', 'update', 'delete'] },
  { prefix: 'qa:module', title: '模块管理', short: '模块', actions: ['view', 'create', 'update', 'delete'] },
  { prefix: 'auto:scene', title: 'UI场景', short: 'UI场景', actions: ['view', 'create', 'update', 'delete'] },
  { prefix: 'auto:api', title: 'API接口', short: 'API接口', actions: ['view', 'create', 'update', 'delete'] },
  { prefix: 'auto:plan', title: '自动化任务', short: '自动化任务', actions: ['view', 'create', 'update', 'delete'] },
  { prefix: 'auto:element', title: '元素库', short: '元素库', actions: ['view', 'create', 'update', 'delete'] },
  { prefix: 'auto:env', title: '环境管理', short: '环境', actions: ['view', 'create', 'update', 'delete'] },
  { prefix: 'auto:globalvar', title: '全局变量', short: '全局变量', actions: ['view', 'create', 'update', 'delete'] },
  { prefix: 'report', title: '测试报告', short: '测试报告', actions: ['view', 'update'] },
];

let permId = 1000;
const permissionTree = MODULE_DEFS.map((mod, mIdx) => ({
  name: mod.title,
  code: mod.prefix,
  type: 'MENU',
  sort: mIdx,
  children: mod.actions.map((action, aIdx) => ({
    id: permId++,
    name: `${ACTION_LABELS[action]}${mod.short}`,
    code: `${mod.prefix}:${action}`,
    type: 'BUTTON',
    sort: mIdx * 10 + aIdx,
  })),
}));

const permissionIdByCode: Record<string, number> = {};
permissionTree.forEach((mod) => {
  (mod.children || []).forEach((p) => {
    permissionIdByCode[p.code] = p.id;
  });
});

const collectIds = (codes: string[]) =>
  codes.map((c) => permissionIdByCode[c]).filter((id) => id != null) as number[];

// 各角色已分配权限（自定义模板给差异化子集）
const rolePermissionIds: Record<number, number[]> = {
  101: collectIds([
    'qa:requirement:view', 'qa:requirement:create', 'qa:requirement:update', 'qa:requirement:transition',
    'qa:testcase:view', 'qa:testcase:create', 'qa:testcase:update',
    'qa:testplan:view', 'qa:testplan:update',
    'report:view',
  ]),
  102: collectIds([
    'auto:api:view', 'auto:api:create', 'auto:api:update',
    'auto:env:view', 'auto:env:update',
    'auto:globalvar:view',
    'project:view',
  ]),
  103: collectIds([
    'auto:scene:view', 'auto:scene:create', 'auto:scene:update',
    'auto:element:view', 'auto:element:update',
    'project:view',
  ]),
};

// 宽权限集合，普通角色也能看到各管理入口（编码取自 src/constants/permissions.ts）
const PERMISSION_CODES = [
  'team:member:manage',
  'team:role:manage',
  'team:delete',
  'project:view',
  'project:create',
  'project:update',
  'project:delete',
  'qa:requirement:view',
  'qa:requirement:create',
  'qa:requirement:update',
  'qa:requirement:delete',
  'qa:requirement:transition',
];

export const rbacMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/rbac/roles',
    // 返回副本模拟 HTTP 序列化，避免页面拿到同一个数组引用后原地修改不触发刷新
    response: () => roles.map((r) => ({ ...r })),
  },
  {
    method: 'post',
    url: '/api/rbac/role/create',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      roles = [
        ...roles,
        {
          id: Date.now(),
          name: data.name || '新角色',
          code: data.code || `tpl_${Date.now()}`,
          description: data.description || '',
          isSystem: 0,
          scopeType: 'TEMPLATE',
        },
      ];
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/rbac/role/update',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const target = roles.find((r) => r.id === Number(data.id));
      if (target) {
        target.name = data.name || target.name;
        target.description = data.description ?? target.description;
      }
      return true;
    },
  },
  {
    method: 'post',
    url: /^\/api\/rbac\/role\/delete\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      roles = roles.filter((r) => r.id !== id);
      delete rolePermissionIds[id];
      return true;
    },
  },
  {
    method: 'get',
    url: /^\/api\/rbac\/role\/permissions\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const roleId = Number(path.split('/').pop());
      return rolePermissionIds[roleId] || [];
    },
  },
  {
    method: 'post',
    url: '/api/rbac/role/assignPermissions',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      rolePermissionIds[Number(data.roleId)] = (data.permissionIds || []).map((id: any) => Number(id));
      return true;
    },
  },
  {
    method: 'get',
    url: '/api/rbac/permissions/tree',
    response: () => permissionTree,
  },
  {
    method: 'get',
    url: '/api/rbac/user/permissions',
    response: () => PERMISSION_CODES,
  },
];
