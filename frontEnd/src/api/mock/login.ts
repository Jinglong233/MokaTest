import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

export const loginMockRoutes: MockRoute[] = [
  {
    method: 'post',
    url: '/api/user/menu',
    // 路由守卫会对非白名单页面拉取服务端菜单；mock 返回空让前端走本地静态路由
    response: () => [],
  },
];
