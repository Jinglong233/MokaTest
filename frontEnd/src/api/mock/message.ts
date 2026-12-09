import dayjs from 'dayjs';
import type { MockRoute } from './index';

const messages = Array.from({ length: 6 }, (_, i) => ({
  id: 7000 + i,
  title: [
    'BUG 指派提醒',
    '需求状态变更',
    '测试计划执行完成',
    '评审邀请',
    '用例评论回复',
    '系统公告',
  ][i],
  content: [
    '「登录页偶现白屏」已指派给你处理',
    '「登录页改版（二稿）」已从开发中流转到测试中',
    '「冒烟回归计划」执行完成：通过 48 / 失败 2',
    '张三 邀请你评审「支付网关接口回归」需求',
    '李四 在「登录-密码错误提示」用例下回复了你',
    '平台将于本周末进行例行维护，届时服务暂停 30 分钟',
  ][i],
  isRead: i > 1,
  createTime: dayjs(Date.now() - (i + 1) * 3 * 60 * 60 * 1000).format('YYYY-MM-DD HH:mm'),
}));

export const messageMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/qa/message/list',
    response: (config) => {
      const params = (config.params || {}) as Record<string, number>;
      const pageSize = Number(params.pageSize) || 10;
      const pageNum = Number(params.page) || 1;
      const start = (pageNum - 1) * pageSize;
      return {
        records: messages.slice(start, start + pageSize),
        total: messages.length,
      };
    },
  },
  {
    method: 'get',
    url: '/api/qa/message/unreadCount',
    response: () => messages.filter((m) => !m.isRead).length,
  },
];
