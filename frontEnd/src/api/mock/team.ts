import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

export interface MockTeam {
  id: number;
  teamName: string;
  teamNumber: number;
  status: number;
  isPersonal: number;
  description: string;
  createdAt: string;
  ownerId: string;
  manageable: boolean;
}

export interface MockMember {
  userId: number;
  username: string;
  nickname: string;
  roleId: number;
  roleCode: string;
  roleName: string;
  status: number;
  joinTime: string;
  superAdmin: boolean;
  teamOwner: boolean;
}

// 删除/新建团队、成员增删改都直接改内存数据，让页面操作有真实反馈
let teams: MockTeam[] = [
  {
    id: 1,
    teamName: '演示测试团队',
    teamNumber: 6,
    status: 1,
    isPersonal: 0,
    description: 'Mock 演示团队 A',
    createdAt: '2026-09-01 10:00:00',
    ownerId: '1001',
    manageable: true,
  },
  {
    id: 2,
    teamName: '自动化平台组',
    teamNumber: 3,
    status: 1,
    isPersonal: 0,
    description: 'Mock 演示团队 B',
    createdAt: '2026-10-12 14:30:00',
    ownerId: '1',
    manageable: false,
  },
  {
    id: 3,
    teamName: '个人空间',
    teamNumber: 1,
    status: 1,
    isPersonal: 1,
    description: '默认个人团队',
    createdAt: '2026-11-20 09:00:00',
    ownerId: '1002',
    manageable: true,
  },
];

let members: Record<number, MockMember[]> = {
  1: [
    { userId: 1, username: 'admin', nickname: '超管演示账号', roleId: 3, roleCode: 'member', roleName: '普通成员', status: 1, joinTime: '2026-09-01 10:05:00', superAdmin: true, teamOwner: false },
    { userId: 1001, username: 'zhangsan', nickname: '张三', roleId: 2, roleCode: 'team_admin', roleName: '团队管理员', status: 1, joinTime: '2026-09-01 10:10:00', superAdmin: false, teamOwner: true },
    { userId: 1002, username: 'lisi', nickname: '李四', roleId: 3, roleCode: 'team_member', roleName: '普通成员', status: 1, joinTime: '2026-09-03 09:00:00', superAdmin: false, teamOwner: false },
    { userId: 1003, username: 'wangwu', nickname: '王五', roleId: 3, roleCode: 'team_member', roleName: '普通成员', status: 0, joinTime: '2026-09-10 14:20:00', superAdmin: false, teamOwner: false },
    { userId: 1004, username: 'zhaoliu', nickname: '赵六', roleId: 3, roleCode: 'team_member', roleName: '普通成员', status: 1, joinTime: '2026-10-11 11:11:00', superAdmin: false, teamOwner: false },
    { userId: 1005, username: 'sunqi', nickname: '孙七', roleId: 3, roleCode: 'team_member', roleName: '普通成员', status: 1, joinTime: '2026-11-02 16:40:00', superAdmin: false, teamOwner: false },
  ],
  2: [
    { userId: 1, username: 'admin', nickname: '超管演示账号', roleId: 3, roleCode: 'member', roleName: '普通成员', status: 1, joinTime: '2026-10-12 15:00:00', superAdmin: true, teamOwner: false },
    { userId: 1001, username: 'zhangsan', nickname: '张三', roleId: 3, roleCode: 'team_member', roleName: '普通成员', status: 1, joinTime: '2026-10-13 09:30:00', superAdmin: false, teamOwner: false },
    { userId: 1002, username: 'lisi', nickname: '李四', roleId: 3, roleCode: 'team_member', roleName: '普通成员', status: 1, joinTime: '2026-10-15 10:00:00', superAdmin: false, teamOwner: false },
  ],
  3: [
    { userId: 1002, username: 'lisi', nickname: '李四', roleId: 3, roleCode: 'team_member', roleName: '普通成员', status: 1, joinTime: '2026-11-20 09:00:00', superAdmin: false, teamOwner: true },
  ],
};

// 团队级可分配角色目录（用户管理页按 code 过滤 team 级）
const TEAM_ROLES: Array<{ id: number; name: string; code: string; scopeType: string }> = [
  { id: 2, name: '团队管理员', code: 'team_admin', scopeType: 'TEAM' },
  { id: 3, name: '普通成员', code: 'team_member', scopeType: 'TEAM' },
  { id: 4, name: '测试负责人', code: 'test_leader', scopeType: 'TEAM' },
];

export function teamMemberUserIds(teamId: number): number[] {
  return (members[teamId] || []).map((m) => m.userId);
}

// 邀请成员时把平台用户加进团队
function addMembersFromUserCatalog(teamId: number, userIds: number[]) {
  const catalog: Record<number, { username: string; nickname: string }> = {
    1: { username: 'admin', nickname: '超管演示账号' },
    1001: { username: 'zhangsan', nickname: '张三' },
    1002: { username: 'lisi', nickname: '李四' },
    1003: { username: 'wangwu', nickname: '王五' },
    1004: { username: 'zhaoliu', nickname: '赵六' },
    1005: { username: 'sunqi', nickname: '孙七' },
    2001: { username: 'qianba', nickname: '钱八' },
    2002: { username: 'mocker', nickname: '模拟账号' },
  };
  const list = members[teamId] || (members[teamId] = []);
  userIds.forEach((uid) => {
    if (list.some((m) => m.userId === uid) || !catalog[uid]) return;
    list.push({
      userId: uid,
      username: catalog[uid].username,
      nickname: catalog[uid].nickname,
      roleId: 3,
      roleCode: 'team_member',
      roleName: '普通成员',
      status: 1,
      joinTime: new Date().toISOString(),
      superAdmin: uid === 1,
      teamOwner: false,
    });
  });
}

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

export const teamMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/team/getTeamList',
    response: () => teams,
  },
  {
    method: 'get',
    url: /^\/api\/team\/members\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const teamId = Number(path.split('/').pop());
      return members[teamId] || [];
    },
  },
  {
    method: 'post',
    url: '/api/team/createTeam',
    response: (config: AxiosRequestConfig) => {
      const team = JSON.parse(config.data || '{}');
      teams = [
        ...teams,
        {
          id: Date.now(),
          teamName: team.teamName || '新团队',
          teamNumber: 1,
          status: 1,
          isPersonal: 0,
          description: team.description || '',
          createdAt: new Date().toISOString(),
          ownerId: String(team.ownerId || '1'),
          manageable: true,
        },
      ];
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/team/member/updateRole',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const list = members[Number(data.teamId)] || [];
      const target = list.find((m) => m.userId === Number(data.userId));
      const role = TEAM_ROLES.find((r) => r.id === Number(data.roleId));
      if (target && role) {
        target.roleId = role.id;
        target.roleCode = role.code;
        target.roleName = role.name;
      }
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/team/member/remove',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const teamId = Number(data.teamId);
      members[teamId] = (members[teamId] || []).filter(
        (m) => m.userId !== Number(data.userId)
      );
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/team/member/updateStatus',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const list = members[Number(data.teamId)] || [];
      const target = list.find((m) => m.userId === Number(data.userId));
      if (target) target.status = Number(data.status);
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/team/addTeamMember',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const teamId = Number(data.teamId);
      const userIds: number[] = (data.userList || []).map((id: string | number) => Number(id));
      addMembersFromUserCatalog(teamId, userIds);
      return true;
    },
  },
  {
    method: 'get',
    url: '/api/rbac/roles',
    response: () => TEAM_ROLES,
  },
  {
    method: 'get',
    url: '/api/rbac/user/permissions',
    response: () => PERMISSION_CODES,
  },
];
