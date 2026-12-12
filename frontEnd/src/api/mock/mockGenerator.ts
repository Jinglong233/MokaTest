import type { AxiosRequestConfig } from 'axios';
import type { MockRoute } from './index';

const pick = (args: string) => args.split(',').map((item) => item.trim());

const unquote = (value: string) => value.replace(/^['"]|['"]$/g, '');

const now = () => {
  const d = new Date();
  const p = (n: number) => String(n).padStart(2, '0');
  return {
    date: `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`,
    time: `${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`,
    datetime: `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`,
  };
};

/** 按 @type(args) 表达式返回可读示例值，仅用于无后端时的预览 */
function sampleByExpression(expression: string): string {
  const match = expression.match(/^@(\w+)(?:\(([^)]*)\))?$/);
  const type = match?.[1] || 'name';
  const args = pick(match?.[2] || '');
  switch (type) {
    case 'fixed':
      return unquote(args[0] || '');
    case 'choice':
      return unquote((args[0] || 'A,B,C').split(',')[0]);
    case 'name':
    case 'cname':
      return args[0] === 'en' ? 'John Smith' : '张三';
    case 'ename':
      return 'John Smith';
    case 'phone':
      return '13800138000';
    case 'email':
      return 'test@example.com';
    case 'idCard':
      return '110101199001011234';
    case 'bankcard':
      return '6222020200112233445';
    case 'uuid':
      return '3f2504e0-4f89-11d3-9a0c-0305e82c3301';
    case 'company':
      return 'MokaTest 科技有限公司';
    case 'address':
      return '陕西省西安市雁塔区科技路 1 号';
    case 'boolean':
      return 'true';
    case 'int':
    case 'long': {
      const min = Number(args[0] ?? 0);
      const max = Number(args[1] ?? 100);
      return String(Math.floor(min + Math.random() * (max - min + 1)));
    }
    case 'float':
    case 'double': {
      const min = Number(args[0] ?? 0);
      const max = Number(args[1] ?? 100);
      const scale = Number(args[2] ?? 2);
      return (min + Math.random() * (max - min)).toFixed(scale);
    }
    case 'timestamp':
      return String(Date.now());
    case 'date':
      return now().date;
    case 'time':
      return now().time;
    case 'datetime':
      return now().datetime;
    case 'character': {
      const upper = args[0] === 'upper';
      const mixed = args[0] === 'mixed';
      const length = Number(args[1] ?? 10);
      const pool = mixed ? 'AbCdEfGhIjKlMnOp' : upper ? 'ABCDEFGHIJKLMNOP' : 'abcdefghijklmnop';
      return pool.repeat(Math.ceil(length / pool.length)).slice(0, length);
    }
    case 'text':
      return '这是一段示例文本';
    default:
      return 'mock-value';
  }
}

export const mockGeneratorMockRoutes: MockRoute[] = [
  {
    method: 'post',
    url: '/api/mock/generate',
    response: (config: AxiosRequestConfig) => {
      const data = JSON.parse(config.data || '{}');
      return sampleByExpression(String(data.expression || ''));
    },
  },
];
