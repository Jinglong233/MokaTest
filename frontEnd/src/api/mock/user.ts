import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';
import { teamMemberUserIds } from './team';

interface MockUser {
  id: number;
  username: string;
  nickname: string;
  createTime: string;
  role: string;
  status: number;
  email: string;
  phone: string;
  avatar?: string;
  teams: Array<{ teamName: string; roleName: string; roleCode: string; status: number }>;
}

let users: MockUser[] = [
  {
    id: 1,
    username: 'admin',
    nickname: '超管演示账号',
    createTime: '2026-06-15 09:00:00',
    role: 'super_admin',
    status: 1,
    email: 'mock@mokatest.local',
    phone: '',
    teams: [],
  },
  {
    id: 1001,
    username: 'zhangsan',
    nickname: '张三',
    createTime: '2026-08-20 14:10:00',
    role: 'user',
    status: 1,
    email: 'zhangsan@mock.local',
    phone: '',
    teams: [
      { teamName: '演示测试团队', roleName: '团队管理员', roleCode: 'team_admin', status: 1 },
      { teamName: '自动化平台组', roleName: '普通成员', roleCode: 'team_member', status: 1 },
    ],
  },
  {
    id: 1002,
    username: 'lisi',
    nickname: '李四',
    createTime: '2026-09-05 10:30:00',
    role: 'user',
    status: 1,
    email: 'lisi@mock.local',
    phone: '',
    teams: [
      { teamName: '演示测试团队', roleName: '普通成员', roleCode: 'team_member', status: 1 },
      { teamName: '个人空间', roleName: '普通成员', roleCode: 'team_member', status: 1 },
    ],
  },
  {
    id: 1003,
    username: 'wangwu',
    nickname: '王五',
    createTime: '2026-10-18 16:20:00',
    role: 'user',
    status: 0,
    email: '',
    phone: '',
    teams: [{ teamName: '演示测试团队', roleName: '普通成员', roleCode: 'team_member', status: 0 }],
  },
  {
    id: 2001,
    username: 'qianba',
    nickname: '钱八',
    createTime: '2026-11-25 11:00:00',
    role: 'user',
    status: 1,
    email: '',
    phone: '',
    teams: [],
  },
  {
    id: 2002,
    username: 'mocker',
    nickname: '模拟账号',
    createTime: '2026-12-01 09:40:00',
    role: 'user',
    status: 1,
    email: '',
    phone: '',
    teams: [],
  },
];

function randomPassword() {
  return `Mk${Math.random().toString(36).slice(2, 10)}`;
}

// 供 /api/user/getInfo 读取，个人设置的修改在 mock 会话内可回显
export function getMockCurrentUser(): MockUser | undefined {
  return users.find((u) => u.id === 1);
}

export const userMockRoutes: MockRoute[] = [
  {
    method: 'post',
    url: '/api/user/getUserList',
    response: () => users,
  },
  {
    method: 'post',
    url: '/api/user/getUserListByPage',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const kw = String(data.username || '').toLowerCase();
      const list = kw
        ? users.filter((u) => u.username.toLowerCase().includes(kw) || u.nickname.toLowerCase().includes(kw))
        : users;
      return { records: list, total: list.length };
    },
  },
  {
    method: 'get',
    url: '/api/user/getInviteUserList',
    response: (config: AxiosRequestConfig) => {
      const teamId = Number(config.params?.teamId);
      const inTeam = new Set(teamMemberUserIds(teamId));
      return users.filter((u) => !inTeam.has(u.id) && u.role !== 'super_admin');
    },
  },
  {
    method: 'post',
    url: '/api/user/adminCreateUser',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const created = {
        id: Date.now(),
        username: data.username || `user_${Date.now()}`,
        nickname: data.nickname || '',
        role: 'user',
        status: 1,
        createTime: new Date().toISOString(),
        email: data.email || '',
        phone: data.phone || '',
        teams: [],
      };
      users = [...users, created];
      return { username: created.username, password: randomPassword() };
    },
  },
  {
    method: 'post',
    url: '/api/user/adminResetPwd',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const target = users.find((u) => u.id === Number(data.userId));
      return { username: target?.username || '-', password: randomPassword() };
    },
  },
  {
    method: 'post',
    url: '/api/user/updateUserStatus',
    response: (config: AxiosRequestConfig) => {
      const params = config.params || {};
      const target = users.find((u) => u.id === Number(params.userId));
      if (target) target.status = Number(params.status);
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/user/updateUserInfo',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const target = users.find((u) => u.id === Number(data.id));
      if (target) {
        if (data.nickname !== undefined) target.nickname = data.nickname;
        if (data.email !== undefined) target.email = data.email;
        if (data.phone !== undefined) target.phone = data.phone;
      }
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/user/uploadAvatar',
    response: () => {
      // 内联 SVG 占位头像（免外部依赖）
      const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="100" height="100"><rect width="100" height="100" fill="#2f6bff"/><text x="50" y="58" font-size="40" fill="#fff" text-anchor="middle">M</text></svg>`;
      const dataUrl = `data:image/svg+xml;utf8,${encodeURIComponent(svg)}`;
      const current = getMockCurrentUser();
      if (current) current.avatar = dataUrl;
      return dataUrl;
    },
  },
  {
    method: 'post',
    url: '/api/user/updatePwd',
    response: (config: AxiosRequestConfig) => {
      const params = config.params || {};
      // oldPwd 传 wrong 可验证「原密码不正确」失败分支
      if (String(params.oldPwd) === 'wrong') {
        return { code: 500, msg: '原密码不正确', data: null };
      }
      return true;
    },
  },
];
