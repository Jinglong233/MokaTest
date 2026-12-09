import dayjs from 'dayjs';
import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

interface MockMessage {
  id: number;
  title: string;
  content: string;
  bizType: string;
  isRead: number;
  isMention: boolean;
  bizId: number;
  createTime: string;
}

let messages: MockMessage[] = Array.from({ length: 6 }, (_, i) => ({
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
  bizType: ['bug', 'requirement', 'testPlan', 'requirement', 'testCase', ''][i],
  isRead: i > 1 ? 1 : 0,
  isMention: i === 1 || i === 4,
  bizId: 8000 + i,
  createTime: dayjs(Date.now() - (i + 1) * 3 * 60 * 60 * 1000).format('YYYY-MM-DD HH:mm'),
}));

export const messageMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/qa/message/list',
    response: (config: AxiosRequestConfig) => {
      const params = (config.params || {}) as Record<string, number | string | boolean>;
      let list = messages;
      if (params.isRead !== undefined && params.isRead !== null && params.isRead !== '') {
        list = list.filter((m) => m.isRead === Number(params.isRead));
      }
      if (params.bizType) {
        list = list.filter((m) => m.bizType === params.bizType);
      }
      if (params.isMention) {
        list = list.filter((m) => m.isMention);
      }
      const pageSize = Number(params.pageSize) || 10;
      const pageNum = Number(params.page) || 1;
      const start = (pageNum - 1) * pageSize;
      return {
        records: list.slice(start, start + pageSize),
        total: list.length,
        current: pageNum,
        size: pageSize,
      };
    },
  },
  {
    method: 'get',
    url: '/api/qa/message/unreadCount',
    response: () => messages.filter((m) => !m.isRead).length,
  },
  {
    method: 'post',
    url: /^\/api\/qa\/message\/read\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      const target = messages.find((m) => m.id === id);
      if (target) target.isRead = 1;
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/qa/message/readAll',
    response: () => {
      messages.forEach((m) => {
        m.isRead = 1;
      });
      return true;
    },
  },
  {
    method: 'post',
    url: /^\/api\/qa\/message\/delete\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      messages = messages.filter((m) => m.id !== id);
      return true;
    },
  },
];
