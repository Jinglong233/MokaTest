import axios from 'axios';
import type { AxiosRequestConfig, AxiosResponse } from 'axios';
import { loginMockRoutes } from './login';
import { loginLogMockRoutes } from './loginLog';
import { userMockRoutes } from './user';
import { teamMockRoutes } from './team';
import { projectMockRoutes } from './project';
import { rbacMockRoutes } from './rbac';
import { operationLogMockRoutes } from './operationLog';
import { qaAutoMockRoutes } from './qaAuto';
import { aiKnowledgeMockRoutes } from './aiKnowledge';
import { planMockRoutes, planDetailMockRoutes } from './plan';
import { apiManagerMockRoutes } from './apiManager';
import { dataTemplateMockRoutes } from './dataTemplate';
import { mockGeneratorMockRoutes } from './mockGenerator';
import { aiWorkbenchMockRoutes } from './aiWorkbench';
import { aiCaseMockRoutes, aiCaseFetchMock } from './aiCase';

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
  ...rbacMockRoutes,
  ...operationLogMockRoutes,
  ...qaAutoMockRoutes,
  ...aiKnowledgeMockRoutes,
  ...planMockRoutes,
  ...planDetailMockRoutes,
  ...apiManagerMockRoutes,
  ...dataTemplateMockRoutes,
  ...mockGeneratorMockRoutes,
  ...aiWorkbenchMockRoutes,
  ...aiCaseMockRoutes,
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
  // baseURL 带尾斜杠时截断会丢掉路径前导斜杠，补齐后再匹配
  if (url && !url.startsWith('/')) url = `/${url}`;
  return url.split('?')[0];
}

export function setupMock(): void {
  if (!isMockEnabled()) return;
  const realAdapter = axios.defaults.adapter as any;
  axios.defaults.adapter = (config: AxiosRequestConfig) => {
    const path = normalizePath(config);
    const method = (config.method || 'get').toLowerCase();
    const route = routes.find((item) => {
      if (item.method !== method) return false;
      return typeof item.url === 'string' ? item.url === path : item.url.test(path);
    });
    if (!route) {
      // 未配置 mock 的接口（后端已就绪）直接发真实请求
      return realAdapter(config);
    }
    const payload = route.response(config, path);
    // handler 返回带数字 code 的普通对象视为完整业务信封（用于模拟失败分支），其余统一包 code 200
    const isEnvelope =
      payload instanceof Blob === false &&
      payload != null &&
      typeof payload === 'object' &&
      !Array.isArray(payload) &&
      typeof (payload as { code?: unknown }).code === 'number';
    const response: AxiosResponse = {
      data: isEnvelope
        ? payload
        : {
            status: 200,
            msg: 'ok (mock)',
            code: 200,
            data: payload,
          },
      status: 200,
      statusText: 'OK',
      headers: {},
      config,
    };
    return Promise.resolve(response);
  };
  // SSE 流式接口走原生 fetch，axios adapter 拦不到，这里补一层 fetch 拦截
  const win = window as any;
  if (!win.__mockFetchInstalled && typeof window.fetch === 'function') {
    win.__mockFetchInstalled = true;
    const realFetch = window.fetch.bind(window);
    window.fetch = ((input: RequestInfo | URL, init?: RequestInit) => {
      const mocked = aiCaseFetchMock(input, init);
      return mocked ? Promise.resolve(mocked) : realFetch(input, init);
    }) as typeof window.fetch;
  }
  console.log(`[mock] 已启用，共 ${routes.length} 条路由`);
}
