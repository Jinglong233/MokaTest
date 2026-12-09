import dayjs from 'dayjs';
import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

// ===== QA 概览 =====
const qaOverview = {
  reqTotal: 128,
  caseTotal: 356,
  bugTotal: 23,
  openBugTotal: 9,
  planTotal: 6,
  bugBySeverity: { FATAL: 1, SERIOUS: 4, NORMAL: 13, TIPS: 5 },
  bugByStatus: { NEW: 3, CONFIRMED: 4, FIXING: 2, FIXED: 6, VERIFIED: 4, CLOSED: 2, REJECTED: 2 },
  recentBugs: [
    { id: 8001, bugCode: 'BUG-0231', title: '登录页偶现白屏', severity: 'SERIOUS', status: 'FIXING', reporterName: '李四', createTime: '2026-12-08 16:40:00' },
    { id: 8002, bugCode: 'BUG-0230', title: '导出报告文件名乱码', severity: 'NORMAL', status: 'NEW', reporterName: '张三', createTime: '2026-12-07 10:12:00' },
    { id: 8003, bugCode: 'BUG-0229', title: '用例筛选联动失效', severity: 'TIPS', status: 'VERIFIED', reporterName: '王五', createTime: '2026-12-05 14:30:00' },
  ],
  recentRequirements: [
    { id: 9001, reqCode: 'REQ-0118', title: '登录页改版（二稿）', priority: 'P1', status: 'TESTING', createTime: '2026-12-06 09:00:00' },
    { id: 9002, reqCode: 'REQ-0117', title: '报告导出支持自定义字段', priority: 'P2', status: 'DEVELOPING', createTime: '2026-12-03 15:20:00' },
    { id: 9003, reqCode: 'REQ-0116', title: '用例批量导入优化', priority: 'P0', status: 'REVIEWING', createTime: '2026-11-30 11:00:00' },
  ],
  recentPlans: [
    { id: 9301, planName: '冒烟回归计划', status: 'RUNNING', caseTotal: 48, pass: 31, fail: 3, block: 1, unexec: 13, executeRate: 73 },
    { id: 9302, planName: '支付链路全量回归', status: 'COMPLETED', caseTotal: 120, pass: 112, fail: 5, block: 2, unexec: 1, executeRate: 99 },
  ],
};

// ===== 自动化概览 =====
const autoOverview = {
  uiSceneCount: 23,
  apiSceneCount: 42,
  apiCaseCount: 156,
  planTotal: 6,
  todayExecuteCount: 18,
  uiAvgPassRate30d: 92,
  sevenDayTrend: Array.from({ length: 7 }, (_, i) => {
    const d = dayjs().subtract(6 - i, 'day');
    return {
      date: d.format('YYYY-MM-DD'),
      displayDate: d.format('MM/DD'),
      success: 8 + ((i * 5) % 11),
      fail: (i % 3) + 1,
    };
  }),
  runningQueue: [
    { id: 1, reportName: '冒烟回归-第 38 次运行', reportCategory: 'UI', planName: '冒烟回归计划', planId: 9301, progress: 62 },
    { id: 2, reportName: '支付链路 API 巡检', reportCategory: 'API', planName: '支付链路全量回归', planId: 9302, progress: 28 },
  ],
};

// 中断任务后移除队列条目，页面有真实反馈
let runningQueue = [...autoOverview.runningQueue];

export const qaAutoMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: /^\/api\/qa\/overview\/\d+$/,
    response: () => qaOverview,
  },
  {
    method: 'get',
    url: /^\/api\/auto\/overview\/\d+$/,
    response: () => ({ ...autoOverview, runningQueue }),
  },
  {
    method: 'post',
    url: /^\/api\/task\/stop\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const planId = Number(path.split('/').pop());
      runningQueue = runningQueue.filter((q) => q.planId !== planId);
      return true;
    },
  },
];
