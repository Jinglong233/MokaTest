import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

// ===== 自定义函数 =====
interface MockCustomFunction {
  id: number;
  funcName: string;
  funcParams: string;
  funcCode: string;
  description: string;
}

let customFunctions: MockCustomFunction[] = [
  {
    id: 301,
    funcName: 'requestSign',
    funcParams: 'text,key',
    funcCode: '// 请求签名\nreturn context.utils.md5(text + key);',
    description: '接口签名计算',
  },
  {
    id: 302,
    funcName: 'randomPhone',
    funcParams: '',
    funcCode: "return '13' + String(Math.floor(Math.random() * 1000000000)).padStart(9, '0');",
    description: '生成随机手机号',
  },
];

export const aiKnowledgeMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/customFunction/list',
    response: () => customFunctions,
  },
  {
    method: 'post',
    url: '/api/customFunction/save',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      if (data.id) {
        const target = customFunctions.find((f) => f.id === Number(data.id));
        if (target) Object.assign(target, data);
        return true;
      }
      const created = { ...data, id: Date.now() };
      customFunctions = [...customFunctions, created];
      return created;
    },
  },
  {
    method: 'post',
    url: /^\/api\/customFunction\/delete\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      customFunctions = customFunctions.filter((f) => f.id !== id);
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/customFunction/testRun',
    response: () => ({
      success: true,
      value: '"mock-result-请以真实后端运行为准"',
      errorMessage: '',
      executionTimeMs: 3,
      consoleLogs: ['[mock] 试运行由前端 mock 层返回'],
    }),
  },
];
