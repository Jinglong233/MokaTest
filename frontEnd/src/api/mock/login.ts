import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';
import { getMockCurrentUser } from './user';

export const loginMockRoutes: MockRoute[] = [
  {
    method: 'post',
    url: '/api/user/login',
    response: () => ({ token: `mock-token-${Date.now()}` }),
  },
  {
    method: 'post',
    url: '/api/user/getInfo',
    response: () => {
      // localStorage 切换角色，验证登录后两条跳转分支
      const role = localStorage.getItem('mock:role') === 'user' ? 'user' : 'super_admin';
      // 与 user mock 共用同一份内存用户，个人设置的修改可回显
      const current = getMockCurrentUser();
      return {
        id: current?.id ?? 1,
        username: current?.username ?? 'admin',
        nickname: current?.nickname ?? '超管演示账号',
        avatar: current?.avatar ?? '',
        phone: current?.phone ?? '',
        email: current?.email ?? 'mock@mokatest.local',
        status: current?.status ?? 1,
        role,
      };
    },
  },
  {
    method: 'post',
    url: '/api/user/menu',
    // 路由守卫会对非白名单页面拉取服务端菜单；mock 返回空让前端走本地静态路由
    response: () => [],
  },
];
