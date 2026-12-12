import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

interface MockTemplateNode {
  id: number;
  teamId: number;
  projectId: number;
  parentId: number;
  nodeType: 'FOLDER' | 'TEMPLATE';
  templateName: string;
  description?: string;
  templateSchema?: Record<string, unknown>;
  isShared?: number;
  sort?: number;
  createTime?: string;
  updateTime?: string;
  children?: MockTemplateNode[];
}

const schema = (fields: Array<Record<string, unknown>>) => ({
  fieldName: 'root',
  fieldType: 'OBJECT',
  children: fields,
});

let nextId = 600;
let nodes: MockTemplateNode[] = [
  {
    id: 500,
    teamId: 1,
    projectId: 101,
    parentId: 0,
    nodeType: 'FOLDER',
    templateName: '业务数据模板',
    sort: 1,
  },
  {
    id: 501,
    teamId: 1,
    projectId: 101,
    parentId: 500,
    nodeType: 'TEMPLATE',
    templateName: '用户信息模板',
    description: '姓名、手机号、邮箱',
    isShared: 1,
    sort: 1,
    createTime: '2026-12-01 10:00:00',
    updateTime: '2026-12-01 10:00:00',
    templateSchema: schema([
      { fieldName: 'name', fieldType: 'STRING', ruleType: 'name' },
      { fieldName: 'phone', fieldType: 'STRING', ruleType: 'phone' },
      { fieldName: 'email', fieldType: 'STRING', ruleType: 'email' },
    ]),
  },
  {
    id: 502,
    teamId: 1,
    projectId: 101,
    parentId: 500,
    nodeType: 'TEMPLATE',
    templateName: '订单信息模板',
    description: '订单号、金额、状态',
    isShared: 1,
    sort: 2,
    createTime: '2026-12-02 10:00:00',
    updateTime: '2026-12-02 10:00:00',
    templateSchema: schema([
      { fieldName: 'orderNo', fieldType: 'STRING', ruleType: 'string' },
      { fieldName: 'amount', fieldType: 'FLOAT', ruleType: 'float' },
      { fieldName: 'status', fieldType: 'STRING', ruleType: 'choice', choices: '待支付,已支付,已取消' },
    ]),
  },
  {
    id: 503,
    teamId: 1,
    projectId: 101,
    parentId: 0,
    nodeType: 'TEMPLATE',
    templateName: '通用地址模板',
    description: '省市区 + 详细地址',
    isShared: 0,
    sort: 2,
    createTime: '2026-12-03 10:00:00',
    updateTime: '2026-12-03 10:00:00',
    templateSchema: schema([
      { fieldName: 'province', fieldType: 'STRING', ruleType: 'string' },
      { fieldName: 'city', fieldType: 'STRING', ruleType: 'string' },
      { fieldName: 'detail', fieldType: 'STRING', ruleType: 'string' },
    ]),
  },
];

const toTree = (list: MockTemplateNode[], parentId = 0): MockTemplateNode[] =>
  list
    .filter((item) => item.parentId === parentId)
    .map((item) => ({
      ...item,
      children: toTree(list, item.id),
    }));

const toTreeNode = (item: MockTemplateNode): Record<string, unknown> => ({
  id: item.id,
  name: item.templateName,
  parentId: item.parentId,
  nodeType: item.nodeType,
  description: item.description,
  isShared: item.isShared,
  updateTime: item.updateTime,
  sort: item.sort,
  children: item.children?.length ? item.children.map(toTreeNode) : undefined,
});

export const dataTemplateMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/dataTemplate/list',
    response: () => nodes.filter((item) => item.nodeType === 'TEMPLATE'),
  },
  {
    method: 'get',
    url: '/api/dataTemplate/folder/list',
    response: () =>
      toTree(nodes.filter((item) => item.nodeType === 'FOLDER')).map(toTreeNode),
  },
  {
    method: 'get',
    url: '/api/dataTemplate/tree',
    response: () => toTree(nodes).map(toTreeNode),
  },
  {
    method: 'post',
    url: '/api/dataTemplate/save',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const id = data.id ? Number(data.id) : nextId++;
      const existing = nodes.find((item) => item.id === id);
      if (existing) {
        Object.assign(existing, data, { id, nodeType: data.nodeType || existing.nodeType });
      } else {
        nodes.push({
          ...data,
          id,
          teamId: 1,
          projectId: 101,
          nodeType: 'TEMPLATE',
          createTime: '2026-12-12 10:00:00',
          updateTime: '2026-12-12 10:00:00',
        });
      }
      return id;
    },
  },
  {
    method: 'post',
    url: '/api/dataTemplate/folder/save',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const id = data.id ? Number(data.id) : nextId++;
      const existing = nodes.find((item) => item.id === id);
      if (existing) {
        Object.assign(existing, data, { id, nodeType: 'FOLDER' });
      } else {
        nodes.push({
          ...data,
          id,
          teamId: 1,
          projectId: 101,
          parentId: Number(data.parentId) || 0,
          nodeType: 'FOLDER',
          sort: nodes.length + 1,
        });
      }
      return id;
    },
  },
  {
    method: 'get',
    url: /^\/api\/dataTemplate\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      return nodes.find((item) => item.id === id) ?? null;
    },
  },
  {
    method: 'post',
    url: /^\/api\/dataTemplate\/delete\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      const remove = (targetId: number) => {
        nodes = nodes.filter((item) => {
          if (item.id === targetId) return false;
          return true;
        });
        nodes.forEach((item) => {
          if (item.parentId === targetId && item.nodeType === 'FOLDER') remove(item.id);
        });
      };
      remove(id);
      return true;
    },
  },
];
