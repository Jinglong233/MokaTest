import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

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
      return {
        id: 1,
        username: 'admin',
        nickname: role === 'super_admin' ? '超管演示账号' : '普通用户演示账号',
        avatar: '',
        phone: '',
        email: 'mock@mokatest.local',
        status: 1,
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
