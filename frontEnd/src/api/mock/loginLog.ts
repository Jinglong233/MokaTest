import dayjs from 'dayjs';
import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

interface LoginLogRow {
  id: number;
  operateTime: string;
  username: string;
  nickname: string;
  status: 'SUCCESS' | 'FAIL';
  message: string;
  ip: string;
  ipRegion: string;
  userAgent: string;
}

const USERS = [
  { username: 'zhangsan', nickname: '张三' },
  { username: 'lisi', nickname: '李四' },
  { username: 'admin', nickname: '超管演示账号' },
  { username: 'wangwu', nickname: '' },
];
const REGIONS = ['内网IP', '北京市 北京市', '上海市 上海市', '广东省 深圳市', '浙江省 杭州市'];
const UAS = [
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
  'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Safari/605.1.15',
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:132.0) Gecko/20100101 Firefox/132.0',
];
const FAIL_REASONS = ['密码错误', '账号已禁用', '验证码过期', '账号不存在'];

function buildRows(): LoginLogRow[] {
  const now = Date.now();
  // 300 条、每 5 分钟一条、新在前；成功/失败、归属地、UA 周期分布
  return Array.from({ length: 300 }, (_, i) => {
    const user = USERS[i % USERS.length];
    const fail = i % 6 === 0;
    return {
      id: 10000 + i,
      operateTime: dayjs(now - (i + 1) * 5 * 60 * 1000).format('YYYY-MM-DD HH:mm:ss'),
      username: user.username,
      nickname: user.nickname,
      status: (fail ? 'FAIL' : 'SUCCESS') as LoginLogRow['status'],
      message: fail ? FAIL_REASONS[i % FAIL_REASONS.length] : '',
      ip: `192.168.${Math.floor(i / 50) % 10}.${(i % 50) + 10}`,
      ipRegion: REGIONS[i % REGIONS.length],
      userAgent: UAS[i % UAS.length],
    };
  });
}

// 删除/清空直接改内存数据，让页面操作有真实反馈
let rows: LoginLogRow[] = buildRows();

function filterRows(params: Record<string, string>) {
  let list = rows;
  if (params.status) {
    list = list.filter((r) => r.status === params.status);
  }
  if (params.keyword) {
    const kw = params.keyword.toLowerCase();
    list = list.filter(
      (r) => r.username.toLowerCase().includes(kw) || r.nickname.toLowerCase().includes(kw)
    );
  }
  if (params.ip) {
    list = list.filter((r) => r.ip.includes(params.ip));
  }
  if (params.startTime && params.endTime) {
    // operateTime 是 YYYY-MM-DD HH:mm:ss 格式，可直接字典序比较
    list = list.filter((r) => r.operateTime >= params.startTime && r.operateTime <= params.endTime);
  }
  return list;
}

export const loginLogMockRoutes: MockRoute[] = [
  {
    method: 'get',
    url: '/api/loginLog/list',
    response: (config: AxiosRequestConfig) => {
      const params = (config.params || {}) as Record<string, string>;
      const list = filterRows(params);
      const pageNum = Number(params.pageNum) || 1;
      const pageSize = Number(params.pageSize) || 20;
      const start = (pageNum - 1) * pageSize;
      return {
        list: list.slice(start, start + pageSize),
        total: list.length,
      };
    },
  },
  {
    method: 'post',
    url: /^\/api\/loginLog\/delete\/\d+$/,
    response: (_config: AxiosRequestConfig, path: string) => {
      const id = Number(path.split('/').pop());
      rows = rows.filter((r) => r.id !== id);
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/loginLog/batchDelete',
    response: (config: AxiosRequestConfig) => {
      const ids: number[] = JSON.parse(config.data || '[]');
      rows = rows.filter((r) => !ids.includes(r.id));
      return true;
    },
  },
  {
    method: 'post',
    url: '/api/loginLog/clear',
    response: () => {
      rows = [];
      return true;
    },
  },
  {
    method: 'get',
    url: '/api/loginLog/export',
    response: (config: AxiosRequestConfig) => {
      const params = (config.params || {}) as Record<string, string>;
      const header = '时间,用户,状态,失败原因,IP,归属地';
      const body = filterRows(params)
        .map((r) =>
          [r.operateTime, r.nickname || r.username, r.status === 'SUCCESS' ? '成功' : '失败', r.message, r.ip, r.ipRegion].join(',')
        )
        .join('\n');
      return new Blob([`${header}\n${body}`], { type: 'text/csv' });
    },
  },
];
