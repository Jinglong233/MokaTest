import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

interface MockApiNode {
  id: number;
  parentId: number;
  projectId: number;
  teamId: number;
  apiName: string;
  apiNode: 'FOLDER' | 'INTERFACE';
  requestMethod?: string;
  requestPath?: string;
  apiType?: 'HTTP' | 'SQL';
  sort?: number;
  sqlConfig?: { dbConnectionName?: string; sql?: string };
  children?: MockApiNode[];
}

let nextId = 3000;

const rootFolder = (children: MockApiNode[]): MockApiNode => ({
  id: 0,
  parentId: -1,
  projectId: 101,
  teamId: 1,
  apiName: '全部接口',
  apiNode: 'FOLDER',
  sort: 0,
  children,
});

let folderChildren: MockApiNode[] = [
  {
    id: 1001,
    parentId: 0,
    projectId: 101,
    teamId: 1,
    apiName: '用户中心',
    apiNode: 'FOLDER',
    sort: 1,
    children: [
      {
        id: 2001,
        parentId: 1001,
        projectId: 101,
        teamId: 1,
        apiName: '用户登录',
        apiNode: 'INTERFACE',
        apiType: 'HTTP',
        requestMethod: 'POST',
        requestPath: '/api/user/login',
        sort: 1,
      },
      {
        id: 2002,
        parentId: 1001,
        projectId: 101,
        teamId: 1,
        apiName: '获取当前用户信息',
        apiNode: 'INTERFACE',
        apiType: 'HTTP',
        requestMethod: 'GET',
        requestPath: '/api/user/info',
        sort: 2,
      },
    ],
  },
  {
    id: 1002,
    parentId: 0,
    projectId: 101,
    teamId: 1,
    apiName: '订单服务',
    apiNode: 'FOLDER',
    sort: 2,
    children: [
      {
        id: 2003,
        parentId: 1002,
        projectId: 101,
        teamId: 1,
        apiName: '创建订单',
        apiNode: 'INTERFACE',
        apiType: 'HTTP',
        requestMethod: 'POST',
        requestPath: '/api/order/create',
        sort: 1,
      },
      {
        id: 2004,
        parentId: 1002,
        projectId: 101,
        teamId: 1,
        apiName: '查询订单列表',
        apiNode: 'INTERFACE',
        apiType: 'HTTP',
        requestMethod: 'GET',
        requestPath: '/api/order/list',
        sort: 2,
      },
    ],
  },
  {
    id: 1003,
    parentId: 0,
    projectId: 101,
    teamId: 1,
    apiName: '数据查询',
    apiNode: 'FOLDER',
    sort: 3,
    children: [
      {
        id: 2005,
        parentId: 1003,
        projectId: 101,
        teamId: 1,
        apiName: '统计近 7 天订单量',
        apiNode: 'INTERFACE',
        apiType: 'SQL',
        sqlConfig: { dbConnectionName: 'mock-mysql', sql: 'select count(*) from orders' },
        sort: 1,
      },
    ],
  },
  {
    id: 2006,
    parentId: 0,
    projectId: 101,
    teamId: 1,
    apiName: '健康检查',
    apiNode: 'INTERFACE',
    apiType: 'HTTP',
    requestMethod: 'GET',
    requestPath: '/api/health',
    sort: 4,
  },
];

const getTree = (): MockApiNode[] => [rootFolder(folderChildren)];

const walk = (
  nodes: MockApiNode[],
  fn: (node: MockApiNode, parent: MockApiNode | null, list: MockApiNode[]) => void,
  parent: MockApiNode | null = null,
) => {
  nodes.forEach((node) => {
    fn(node, parent, nodes);
    if (node.children?.length) walk(node.children, fn, node);
  });
};

const findNode = (id: number): MockApiNode | undefined => {
  let found: MockApiNode | undefined;
  walk(folderChildren, (node) => {
    if (node.id === id) found = node;
  });
  return found;
};

const folderTree = (): MockApiNode[] => {
  const onlyFolders = (nodes: MockApiNode[]): MockApiNode[] =>
    nodes
      .filter((node) => node.apiNode === 'FOLDER')
      .map((node) => ({
        ...node,
        children: node.children ? onlyFolders(node.children) : undefined,
      }));
  return [rootFolder(onlyFolders(folderChildren))];
};

const toDetail = (node: MockApiNode) => ({
  id: node.id,
  parentId: node.parentId,
  projectId: node.projectId,
  teamId: node.teamId,
  apiName: node.apiName,
  apiNode: node.apiNode,
  requestMethod: node.requestMethod || 'GET',
  requestPath: node.requestPath || '/api/example',
  requestHeader: [],
  cookies: [],
  query: [],
  body: { mode: 'NONE', formData: [], xWwwFormUrlencoded: [], json: '', xml: '' },
  envInfo: { serve: {} },
  apiType: node.apiType || 'HTTP',
  sqlConfig: node.sqlConfig,
  sort: node.sort || 0,
  associationExtraction: [],
  preScript: [],
  postScript: [],
  mockResponse: {
    enabled: false,
    statusCode: 200,
    headers: [],
    body: '',
    bodyMode: 'RAW',
    rules: null,
    delayMs: 0,
  },
  responseSchema: {},
  authConfig: { authType: 'NONE', keyIn: 'header' },
  responseExamples: [],
  apiResultAssert: [],
  sourceDratId: 0,
});

// 接口用例（sourceDratId 指向所属接口），供「用例列表 / 编辑用例抽屉」演示
let nextCaseId = 4001;
const findCase = (id: number) => caseStore.find((item) => item.id === id);
const caseStore: Array<Record<string, any>> = [
  {
    ...toDetail(findNode(2001)!),
    id: 4000,
    apiName: '用户登录-正常用例',
    sourceDratId: 2001,
    createTime: '2026-12-01 10:00:00',
    updateTime: '2026-12-01 10:00:00',
  },
];

export const apiManagerMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/interface/folderList',
    response: () => folderTree(),
  },
  {
    method: 'get',
    url: '/api/interface/apiListTree',
    response: () => getTree(),
  },
  {
    method: 'get',
    url: '/api/interface/getApiById',
    response: (config: AxiosRequestConfig) => {
      const id = Number((config.params || {}).id);
      const node = findNode(id);
      return node ? toDetail(node) : null;
    },
  },
  {
    method: 'post',
    url: '/api/interface/save',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      // 用例保存：sourceDratId 指向所属接口，独立存储，不进入接口树
      if (data.sourceDratId) {
        const caseId = data.id ? Number(data.id) : nextCaseId++;
        const existingCase = findCase(caseId);
        if (existingCase) {
          Object.assign(existingCase, data, { id: caseId });
        } else {
          caseStore.push({
            ...data,
            id: caseId,
            createTime: '2026-12-12 10:00:00',
          });
        }
        return caseId;
      }
      const id = data.id ? Number(data.id) : nextId++;
      const existing = findNode(id);
      if (existing) {
        existing.apiName = data.apiName || existing.apiName;
        existing.requestMethod = data.requestMethod || existing.requestMethod;
        existing.requestPath = data.requestPath || existing.requestPath;
        existing.sort = data.sort ?? existing.sort;
        const targetParentId = Number(data.parentId);
        if (
          data.apiNode === 'FOLDER' &&
          !Number.isNaN(targetParentId) &&
          targetParentId !== existing.parentId
        ) {
          const targetParent =
            targetParentId === 0 ? undefined : findNode(targetParentId);
          const isDescendant = (node: MockApiNode): boolean =>
            !!node.children?.some(
              (child) => child.id === targetParentId || isDescendant(child)
            );
          if (
            (targetParentId === 0 || targetParent?.apiNode === 'FOLDER') &&
            targetParentId !== existing.id &&
            !isDescendant(existing)
          ) {
            walk(folderChildren, (node, _parent, list) => {
              const index = list.findIndex((item) => item.id === existing.id);
              if (index > -1) list.splice(index, 1);
            });
            existing.parentId = targetParentId;
            if (targetParent) {
              targetParent.children = targetParent.children || [];
              existing.sort = targetParent.children.length + 1;
              targetParent.children.push(existing);
            } else {
              existing.sort = folderChildren.length + 1;
              folderChildren.push(existing);
            }
          }
        }
      } else {
        const created: MockApiNode = {
          id,
          parentId: Number(data.parentId) || 0,
          projectId: 101,
          teamId: 1,
          apiName: data.apiName || (data.apiNode === 'FOLDER' ? '新建目录' : '未命名接口'),
          apiNode: data.apiNode === 'FOLDER' ? 'FOLDER' : 'INTERFACE',
          apiType: data.apiType || 'HTTP',
          requestMethod: data.requestMethod || 'GET',
          requestPath: data.requestPath || '/api/example',
          sort: data.sort || 1,
          sqlConfig: data.sqlConfig,
          children: data.apiNode === 'FOLDER' ? [] : undefined,
        };
        if (created.parentId === 0) {
          folderChildren.push(created);
        } else {
          const parent = findNode(created.parentId);
          if (parent) {
            parent.children = parent.children || [];
            parent.children.push(created);
          }
        }
      }
      return id;
    },
  },
  {
    method: 'get',
    url: '/api/interface/deleteApi',
    response: (config: AxiosRequestConfig) => {
      const id = Number((config.params || {}).id);
      const caseIndex = caseStore.findIndex((item) => item.id === id);
      if (caseIndex > -1) {
        caseStore.splice(caseIndex, 1);
        return true;
      }
      walk(folderChildren, (node, _parent, list) => {
        const index = list.findIndex((item) => item.id === id);
        if (index > -1) list.splice(index, 1);
      });
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/interface/updateApiSort',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '[]');
      if (Array.isArray(data)) folderChildren = data;
      return true;
    },
  },
  {
    method: 'get',
    url: '/api/interface/copyApi',
    response: (config: AxiosRequestConfig) => {
      const id = Number((config.params || {}).id);
      const node = findNode(id);
      if (!node) return null;
      const copy: MockApiNode = {
        ...JSON.parse(JSON.stringify(node)),
        id: nextId++,
        apiName: `${node.apiName} 副本`,
        parentId: node.parentId,
      };
      if (node.parentId === 0) {
        folderChildren.push(copy);
      } else {
        const parent = findNode(node.parentId);
        if (parent) {
          parent.children = parent.children || [];
          parent.children.push(copy);
        }
      }
      return toDetail(copy);
    },
  },
  {
    method: 'get',
    url: '/api/interface/debug',
    response: () => ({
      status: 'error',
      errorMessage: 'Mock 模式下未连接后端，接口调试不可用',
    }),
  },
  {
    method: 'post',
    url: '/api/interface/saveCase',
    response: () => true,
  },
  {
    method: 'get',
    url: '/api/interface/cases',
    response: (config: AxiosRequestConfig) => {
      const sourceId = Number((config.params || {}).sourceId);
      return caseStore.filter((item) => Number(item.sourceDratId) === sourceId);
    },
  },
  {
    method: 'get',
    url: '/api/interface/interfaceCaseTree',
    response: () => [],
  },
];
