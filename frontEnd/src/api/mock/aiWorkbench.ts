import type { MockRoute } from './index';

export const aiWorkbenchMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/ai/skill-def/list',
    response: () => [
      { id: 1, name: '生成测试用例', scene: 'case_gen', enabled: 1 },
      { id: 2, name: '需求评审', scene: 'req_review', enabled: 1 },
      { id: 3, name: '接口用例生成', scene: 'api_case_gen', enabled: 0 },
    ],
  },
];
