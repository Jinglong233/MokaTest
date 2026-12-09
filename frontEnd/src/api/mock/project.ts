import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

interface MockProject {
  id: number;
  projectName: string;
  description: string;
  teamId: string;
  status: string;
  apiTotal: number;
  uiTotal: number;
  planTotal: number;
  createdAt: string;
  updatedAt: string;
  createUserId: string;
  createUserName: string;
  myRoleName?: string;
  myRoleCode?: string;
}

let projects: MockProject[] = [
  {
    id: 101,
    projectName: 'MokaTest 主站',
    description: '核心测试平台回归项目',
    teamId: '1',
    status: 'normal',
    apiTotal: 86,
    uiTotal: 23,
    planTotal: 12,
    createdAt: '2026-08-01 09:00:00',
    updatedAt: '2026-12-08 17:40:00',
    createUserId: '1',
    createUserName: '超管演示账号',
    myRoleName: '项目管理员',
    myRoleCode: 'project_admin',
  },
  {
    id: 102,
    projectName: '支付网关接口回归',
    description: '支付链路核心接口自动化',
    teamId: '1',
    status: 'normal',
    apiTotal: 42,
    uiTotal: 0,
    planTotal: 5,
    createdAt: '2026-09-15 11:20:00',
    updatedAt: '2026-12-07 10:12:00',
    createUserId: '1001',
    createUserName: '张三',
    myRoleName: '创建者',
    myRoleCode: 'creator',
  },
  {
    id: 103,
    projectName: '控制台 UI 冒烟',
    description: '登录/工作台/报表主链路冒烟',
    teamId: '1',
    status: 'disabled',
    apiTotal: 8,
    uiTotal: 17,
    planTotal: 3,
    createdAt: '2026-10-02 15:00:00',
    updatedAt: '2026-11-30 09:45:00',
    createUserId: '1002',
    createUserName: '李四',
  },
  {
    id: 201,
    projectName: '平台组内部工具',
    description: '内部工具的接口回归集',
    teamId: '2',
    status: 'normal',
    apiTotal: 21,
    uiTotal: 4,
    planTotal: 2,
    createdAt: '2026-10-20 10:30:00',
    updatedAt: '2026-12-06 16:05:00',
    createUserId: '1',
    createUserName: '超管演示账号',
    myRoleName: '成员',
    myRoleCode: 'member',
  },
  {
    id: 202,
    projectName: '数据看板校验',
    description: '报表数据一致性校验场景',
    teamId: '2',
    status: 'normal',
    apiTotal: 12,
    uiTotal: 6,
    planTotal: 1,
    createdAt: '2026-11-05 14:00:00',
    updatedAt: '2026-12-05 11:30:00',
    createUserId: '1001',
    createUserName: '张三',
    myRoleName: '创建者',
    myRoleCode: 'creator',
  },
  {
    id: 301,
    projectName: '我的草稿项目',
    description: '个人空间里的示例项目',
    teamId: '3',
    status: 'normal',
    apiTotal: 3,
    uiTotal: 1,
    planTotal: 0,
    createdAt: '2026-11-21 09:10:00',
    updatedAt: '2026-11-28 18:20:00',
    createUserId: '1002',
    createUserName: '李四',
    myRoleName: '创建者',
    myRoleCode: 'creator',
  },
];

export const projectMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/project/allProject',
    response: () => projects,
  },
  {
    method: 'get',
    url: /^\/api\/project\/getProjectListByTeamId\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const teamId = path.split('/').pop() as string;
      return projects.filter((p) => String(p.teamId) === teamId);
    },
  },
  {
    method: 'post',
    url: '/api/project/addProject',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const created: MockProject = {
        id: Date.now(),
        projectName: data.projectName || '未命名项目',
        description: data.description || '',
        teamId: String(data.teamId || ''),
        status: 'normal',
        apiTotal: 0,
        uiTotal: 0,
        planTotal: 0,
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString(),
        createUserId: '1',
        createUserName: '超管演示账号',
        myRoleName: '项目管理员',
        myRoleCode: 'project_admin',
      };
      projects = [...projects, created];
      return created;
    },
  },
  {
    method: 'post',
    url: /^\/api\/project\/deleteProject\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      projects = projects.filter((p) => p.id !== id);
      return true;
    },
  },
  {
    method: 'get',
    url: /^\/api\/project\/getProjectById\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      return projects.find((p) => p.id === id) || null;
    },
  },
  {
    method: 'get',
    url: /^\/api\/project\/member\/roleOptions\/\d+$/,
    // 项目级可分配角色模板（页面按 scopeType=TEMPLATE 过滤）
    response: () => [
      { id: 101, name: '接口测试模板', code: 'tpl_api', scopeType: 'TEMPLATE' },
      { id: 102, name: 'UI 测试模板', code: 'tpl_ui', scopeType: 'TEMPLATE' },
      { id: 3, name: '普通成员', code: 'team_member', scopeType: 'TEAM' },
    ],
  },
  {
    method: 'get',
    url: /^\/api\/project\/member\/list\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const projectId = Number(path.split('/').pop());
      // 项目 101（MokaTest 主站）有完整成员；其他项目复用两人
      if (projectId === 101) {
        return [
          { userId: 1, username: 'admin', nickname: '超管演示账号', roleId: 3, roleCode: 'team_member', roleName: '普通成员', projectOwner: false, teamAdmin: false, teamCreator: true, projectCreator: true, status: 1 },
          { userId: 1001, username: 'zhangsan', nickname: '张三', roleId: 101, roleCode: 'tpl_api', roleName: '接口测试模板', projectOwner: true, teamAdmin: false, teamCreator: false, projectCreator: false, status: 1 },
          { userId: 1002, username: 'lisi', nickname: '李四', roleId: 102, roleCode: 'tpl_ui', roleName: 'UI 测试模板', projectOwner: false, teamAdmin: false, teamCreator: false, projectCreator: false, status: 1 },
          { userId: 1004, username: 'zhaoliu', nickname: '赵六', roleId: 3, roleCode: 'team_member', roleName: '普通成员', projectOwner: false, teamAdmin: false, teamCreator: false, projectCreator: false, status: 1 },
        ];
      }
      return [
        { userId: 1, username: 'admin', nickname: '超管演示账号', roleId: 3, roleCode: 'team_member', roleName: '普通成员', projectOwner: true, teamAdmin: false, teamCreator: true, projectCreator: true, status: 1 },
      ];
    },
  },
  {
    method: 'post',
    url: '/api/project/member/assign',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      if (Number(data.projectId) === 101) {
        // mock 静态成员表，assign 后成员列表不会变，真实反馈靠接口成功提示
      }
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/project/member/remove',
    response: () => true,
  },
  {
    method: 'get',
    url: /^\/api\/project\/member\/isAdmin\/\d+$/,
    response: () => true,
  },
];
