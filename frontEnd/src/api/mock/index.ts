import axios from 'axios';
import type { AxiosAdapter, AxiosRequestConfig, AxiosResponse } from 'axios';
import { loginMockRoutes } from './login';
import { loginLogMockRoutes } from './loginLog';
import { userMockRoutes } from './user';
import { teamMockRoutes } from './team';
import { projectMockRoutes } from './project';

export interface MockRoute {
  method: 'get' | 'post' | 'put' | 'delete';
  /** 去掉 baseURL 后的路径，字符串精确匹配，正则匹配动态路径段 */
  url: string | RegExp;
  /** 返回业务 data 载荷，外层 HttpResponse 结构由 setupMock 统一构造 */
  response: (config: AxiosRequestConfig, path: string) => unknown;
}

const routes: MockRoute[] = [
  ...loginMockRoutes,
  ...loginLogMockRoutes,
  ...userMockRoutes,
  ...teamMockRoutes,
  ...projectMockRoutes,
];

export function isMockEnabled(): boolean {
  return import.meta.env.VITE_USE_MOCK === 'true';
}

function normalizePath(config: AxiosRequestConfig): string {
  let url = config.url || '';
  const base = axios.defaults.baseURL || '';
  if (base && url.startsWith(base)) {
    url = url.slice(base.length);
  }
  return url.split('?')[0];
}

export function setupMock(): void {
  if (!isMockEnabled()) return;
  const originalAdapter = axios.defaults.adapter as AxiosAdapter;
  axios.defaults.adapter = (config: AxiosRequestConfig) => {
    const path = normalizePath(config);
    const method = (config.method || 'get').toLowerCase();
    const route = routes.find((item) => {
      if (item.method !== method) return false;
      return typeof item.url === 'string' ? item.url === path : item.url.test(path);
    });
    if (!route) {
      console.warn(`[mock] 未命中 ${method.toUpperCase()} ${path}，放行真实请求`);
      return originalAdapter(config);
    }
    const response: AxiosResponse = {
      data: {
        status: 200,
        msg: 'ok (mock)',
        code: 200,
        data: route.response(config, path),
      },
      status: 200,
      statusText: 'OK',
      headers: {},
      config,
    };
    return Promise.resolve(response);
  };
  console.log(`[mock] 已启用，共 ${routes.length} 条路由`);
}
