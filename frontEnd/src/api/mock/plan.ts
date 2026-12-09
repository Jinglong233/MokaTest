import dayjs from 'dayjs';
import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

interface MockPlan {
  id: number;
  planName: string;
  description: string;
  projectId: string;
  taskType: string;
  planCategory: string;
  executionType: string;
  cronExpression: string;
  isActive: number;
  status: string;
  createdAt: string;
  updatedAt: string;
}

let plans: MockPlan[] = [
  {
    id: 9301,
    planName: '冒烟回归计划',
    description: '每次发布前跑核心链路',
    projectId: '101',
    taskType: 'TIMING',
    planCategory: 'API',
    executionType: 'PARALLEL',
    cronExpression: '0 0 9 * * 1-5',
    isActive: 1,
    status: 'READY',
    createdAt: '2026-11-20 10:00:00',
    updatedAt: '2026-12-08 17:30:00',
  },
  {
    id: 9302,
    planName: '支付链路全量回归',
    description: '支付模块 120 条用例全量回归',
    projectId: '101',
    taskType: 'NORMAL',
    planCategory: 'API',
    executionType: 'ORDER',
    cronExpression: '',
    isActive: 0,
    status: 'COMPLETED',
    createdAt: '2026-11-05 14:00:00',
    updatedAt: '2026-12-05 11:30:00',
  },
  {
    id: 9303,
    planName: '登录 UI 冒烟',
    description: '登录/工作台/报表主链路冒烟',
    projectId: '101',
    taskType: 'NORMAL',
    planCategory: 'UI',
    executionType: 'ORDER',
    cronExpression: '',
    isActive: 0,
    status: 'READY',
    createdAt: '2026-12-01 09:00:00',
    updatedAt: '2026-12-06 16:00:00',
  },
  {
    id: 9304,
    planName: '每日接口巡检',
    description: '对公开接口做可用性巡检',
    projectId: '101',
    taskType: 'TIMING',
    planCategory: 'API',
    executionType: 'PARALLEL',
    cronExpression: '0 0 */2 * * *',
    isActive: 1,
    status: 'RUNNING',
    createdAt: '2026-12-03 10:00:00',
    updatedAt: '2026-12-09 08:00:00',
  },
];

export const planMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/plan/allPlan',
    response: (config: AxiosRequestConfig) => {
      const projectId = String((config.params || {}).projectId || '');
      return projectId ? plans.filter((p) => p.projectId === projectId) : plans;
    },
  },
  {
    method: 'get',
    url: '/api/plan/getPlanById',
    response: (config: AxiosRequestConfig) => {
      const id = Number((config.params || {}).id);
      return plans.find((p) => p.id === id) || null;
    },
  },
  {
    method: 'post',
    url: '/api/plan/addPlan',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      const created = {
        ...data,
        id: Date.now(),
        isActive: 0,
        status: 'READY',
        createdAt: dayjs().format('YYYY-MM-DD HH:mm:ss'),
        updatedAt: dayjs().format('YYYY-MM-DD HH:mm:ss'),
      };
      plans = [created, ...plans];
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/plan/updatePlan',
    response: () => true,
  },
  {
    method: 'get',
    url: '/api/plan/deletePlan',
    response: (config: AxiosRequestConfig) => {
      const id = Number((config.params || {}).id);
      plans = plans.filter((p) => p.id !== id);
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/plan/updatePlanRunningConfig',
    response: () => true,
  },
  {
    method: 'post',
    url: /^\/api\/task\/execute\/\d+$/,
    response: () => true,
  },
  {
    method: 'post',
    url: /^\/api\/task\/active\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      const target = plans.find((p) => p.id === id);
      if (target) target.isActive = 1;
      return true;
    },
  },
];
