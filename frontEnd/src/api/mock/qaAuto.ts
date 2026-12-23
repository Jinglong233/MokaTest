import dayjs from 'dayjs';
import type { MockRoute } from './index';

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

// 计划中断（/api/task/stop）已对接后端，不再 mock
export const qaAutoMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: /^\/api\/auto\/overview\/\d+$/,
    response: () => ({ ...autoOverview }),
  },
];
