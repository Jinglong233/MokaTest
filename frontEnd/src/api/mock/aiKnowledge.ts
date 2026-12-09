import dayjs from 'dayjs';
import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

// ===== AI 配置 =====
interface MockAiConfig {
  id: number;
  configName: string;
  baseUrl: string;
  chatModel: string;
  embeddingModel: string;
  thinkingMode: string;
  remark: string;
  enabled: number;
}

let aiConfigs: MockAiConfig[] = [
  {
    id: 1,
    configName: '项目专用-DeepSeek',
    baseUrl: 'https://api.deepseek.com/v1',
    chatModel: 'deepseek-chat',
    embeddingModel: 'text-embedding-3-small',
    thinkingMode: 'AUTO',
    remark: '用例生成主力模型',
    enabled: 1,
  },
  {
    id: 2,
    configName: '备用-通义',
    baseUrl: 'https://dashscope.aliyuncs.com/compatible-mode/v1',
    chatModel: 'qwen-plus',
    embeddingModel: 'text-embedding-v3',
    thinkingMode: 'DISABLED',
    remark: '',
    enabled: 0,
  },
];

// ===== 知识库 =====
interface MockKnowledgeDoc {
  id: number;
  title: string;
  docType: string;
  indexStatus: string;
  chunkCount: number;
  citeCount: number;
  updateTime: string;
}

let knowledgeDocs: MockKnowledgeDoc[] = [
  { id: 501, title: '支付系统设计说明', docType: 'MD', indexStatus: 'READY', chunkCount: 18, citeCount: 5, updateTime: '2026-12-06 15:30:00' },
  { id: 502, title: '登录模块业务规则', docType: 'MD', indexStatus: 'READY', chunkCount: 9, citeCount: 2, updateTime: '2026-12-04 10:00:00' },
  { id: 503, title: '接口约定与错误码表', docType: 'MD', indexStatus: 'INDEXING', chunkCount: 0, citeCount: 0, updateTime: '2026-12-09 09:20:00' },
  { id: 504, title: '历史导入的测试规范（旧版）', docType: 'TXT', indexStatus: 'FAILED', chunkCount: 0, citeCount: 0, updateTime: '2026-11-28 17:00:00' },
];

const knowledgeChunks = Array.from({ length: 4 }, (_, i) => ({
  id: 6000 + i,
  docId: 501,
  chunkIndex: i,
  chunkText: `支付系统设计说明分块 ${i + 1}：\n支付链路包含下单、回调、对账三个阶段……（mock 分块文本）`,
  tokenCount: 180 + i * 30,
  hasEmbedding: true,
}));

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
    url: '/api/ai/config/list',
    response: () => aiConfigs,
  },
  {
    method: 'post',
    url: '/api/ai/config/save',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      if (data.id) {
        const target = aiConfigs.find((c) => c.id === Number(data.id));
        if (target) Object.assign(target, data);
        return true;
      }
      const created = { ...data, id: Date.now(), enabled: data.enabled ? 1 : 0 };
      aiConfigs = [...aiConfigs, created];
      return created;
    },
  },
  {
    method: 'post',
    url: /^\/api\/ai\/config\/activate\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      aiConfigs.forEach((c) => {
        c.enabled = c.id === id ? 1 : 0;
      });
      return true;
    },
  },
  {
    method: 'post',
    url: /^\/api\/ai\/config\/deactivate\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      const target = aiConfigs.find((c) => c.id === id);
      if (target) target.enabled = 0;
      return true;
    },
  },
  {
    method: 'post',
    url: /^\/api\/ai\/config\/delete\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      aiConfigs = aiConfigs.filter((c) => c.id !== id);
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/ai/config/test',
    response: () => ({ msg: '连接成功（mock）' }),
  },
  {
    method: 'get',
    url: '/api/knowledge/list',
    response: (config: AxiosRequestConfig) => {
      const kw = String((config.params || {}).keyword || '').toLowerCase();
      const list = kw ? knowledgeDocs.filter((d) => d.title.toLowerCase().includes(kw)) : knowledgeDocs;
      return list;
    },
  },
  {
    method: 'get',
    url: '/api/knowledge/detail',
    response: (config: AxiosRequestConfig) => {
      const id = Number((config.params || {}).id);
      const doc = knowledgeDocs.find((d) => d.id === id);
      return doc
          ? { ...doc, content: `# ${doc.title}\n\n这是 mock 文档正文，包含分块与索引所需的文本内容。` }
          : null;
    },
  },
  {
    method: 'post',
    url: '/api/knowledge/save',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      if (data.id) {
        const target = knowledgeDocs.find((d) => d.id === Number(data.id));
        if (target) {
          target.title = data.title;
          target.indexStatus = 'INDEXING';
          target.updateTime = dayjs().format('YYYY-MM-DD HH:mm:ss');
        }
        return true;
      }
      const created = {
        id: Date.now(),
        title: data.title,
        docType: 'MD',
        indexStatus: 'INDEXING',
        chunkCount: 0,
        citeCount: 0,
        updateTime: dayjs().format('YYYY-MM-DD HH:mm:ss'),
      };
      knowledgeDocs = [created, ...knowledgeDocs];
      return created;
    },
  },
  {
    method: 'post',
    url: /^\/api\/knowledge\/delete\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      knowledgeDocs = knowledgeDocs.filter((d) => d.id !== id);
      return true;
    },
  },
  {
    method: 'get',
    url: '/api/knowledge/chunks',
    response: (config: AxiosRequestConfig) => {
      const docId = Number((config.params || {}).docId);
      return docId === 501 ? knowledgeChunks : [];
    },
  },
  {
    method: 'post',
    url: /^\/api\/knowledge\/rebuildIndex\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      const target = knowledgeDocs.find((d) => d.id === id);
      if (target) target.indexStatus = 'INDEXING';
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/knowledge/rebuildAll',
    response: () => {
      knowledgeDocs.forEach((d) => {
        d.indexStatus = 'INDEXING';
      });
      return true;
    },
  },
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
