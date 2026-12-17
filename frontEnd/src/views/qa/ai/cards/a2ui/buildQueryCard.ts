import type { XCardCommand } from '@antdv-next/x-card';
import { QUERY_CATALOG_ID } from './catalog';

export type QueryToolName =
  | 'search_requirements'
  | 'search_cases'
  | 'search_bugs'
  | 'get_requirement_trace'
  | 'search_apis'
  | 'search_knowledge';

export interface QueryCardPayload {
  key: string;
  surfaceId: string;
  commands: XCardCommand[];
}

export interface QueryCardContext {
  input?: any;
  toolCallId?: string;
}

const QUERY_TOOLS = new Set<string>([
  'search_requirements',
  'search_cases',
  'search_bugs',
  'get_requirement_trace',
  'search_apis',
  'search_knowledge',
]);

export function isQueryTool(tool: string): boolean {
  return QUERY_TOOLS.has(tool);
}

function rowsOf(result: any, key: string): any[] | null {
  if (Array.isArray(result)) return result;
  if (result && Array.isArray(result[key])) return result[key];
  return null;
}

function toId(value: any): number | null {
  const id = Number(value);
  return Number.isInteger(id) && id > 0 ? id : null;
}

function buildListPayload(tool: string, kind: string, rows: any[], ctx: QueryCardContext): QueryCardPayload {
  const surfaceId = 'query-result';
  const components: any[] = [
    {
      id: 'root',
      component: 'QueryCard',
      kind,
      count: rows.length,
      children: rows.length ? ['list'] : ['empty'],
    },
  ];
  if (rows.length) {
    components.push({
      id: 'list',
      component: 'QueryList',
      kind,
      items: { path: '/items' },
    });
  } else {
    components.push({ id: 'empty', component: 'QueryEmpty' });
  }
  return {
    key: toolCardKey(tool, ctx, rows),
    surfaceId,
    commands: [
      { version: 'v0.9', createSurface: { surfaceId, catalogId: QUERY_CATALOG_ID } },
      { version: 'v0.9', updateComponents: { surfaceId, components } },
      { version: 'v0.9', updateDataModel: { surfaceId, path: '/items', value: rows } },
    ],
  };
}

function buildTracePayload(rows: any[], ctx: QueryCardContext): QueryCardPayload {
  const result = rows[0] || {};
  const requirementId = toId(result.requirementId ?? result.id ?? ctx.input?.requirementId);
  const data = {
    requirementId,
    code: result.reqCode ?? result.code ?? '',
    title: result.title ?? '',
    status: result.status ?? '',
    priority: result.priority ?? '',
    caseCount: Number(result.caseCount ?? 0),
    bugCount: Number(result.bugCount ?? 0),
  };
  const surfaceId = 'query-result';
  return {
    key: toolCardKey('get_requirement_trace', ctx, result),
    surfaceId,
    commands: [
      { version: 'v0.9', createSurface: { surfaceId, catalogId: QUERY_CATALOG_ID } },
      {
        version: 'v0.9',
        updateComponents: {
          surfaceId,
          components: [
            { id: 'root', component: 'QueryCard', kind: 'trace', count: 1, children: ['trace'] },
            { id: 'trace', component: 'TraceCard', data: { path: '/trace' } },
          ],
        },
      },
      { version: 'v0.9', updateDataModel: { surfaceId, path: '/trace', value: data } },
    ],
  };
}

function toolCardKey(tool: string, ctx: QueryCardContext, result: any): string {
  if (ctx.toolCallId) return `${tool}:${ctx.toolCallId}`;
  let suffix = '';
  try { suffix = JSON.stringify(result); } catch { suffix = String(result); }
  return `${tool}:${suffix}`;
}

/** 把查询工具返回的 JSON 转成 A2UI v0.9 指令；错误 JSON 或无法解析的结果返回 null */
export function buildQueryCard(tool: string, result: any, ctx: QueryCardContext = {}): QueryCardPayload | null {
  if (!result) return null;
  if (!Array.isArray(result) && typeof result === 'object' && typeof result.error === 'string' && result.error.trim()) {
    return null;
  }
  if (tool === 'search_requirements') {
    const raw = rowsOf(result, 'requirements');
    if (!raw) return null;
    const rows = raw.map((item: any) => ({
      id: toId(item?.id ?? item?.requirementId),
      code: item?.reqCode ?? item?.code ?? '',
      name: item?.title ?? item?.name ?? '',
      status: item?.status ?? '',
      priority: item?.priority ?? '',
    }));
    return buildListPayload(tool, 'requirements', rows, ctx);
  }
  if (tool === 'search_cases') {
    const raw = rowsOf(result, 'cases');
    if (!raw) return null;
    const rows = raw.map((item: any) => ({
      id: toId(item?.id),
      code: item?.caseCode ?? item?.code ?? '',
      name: item?.caseName ?? item?.name ?? item?.title ?? '',
      type: item?.caseType ?? item?.type ?? '',
      priority: item?.priority ?? '',
    }));
    return buildListPayload(tool, 'cases', rows, ctx);
  }
  if (tool === 'search_bugs') {
    const raw = rowsOf(result, 'bugs');
    if (!raw) return null;
    const rows = raw.map((item: any) => ({
      id: toId(item?.id),
      code: item?.bugCode ?? item?.code ?? '',
      name: item?.title ?? item?.name ?? '',
      severity: item?.severity ?? '',
      status: item?.status ?? '',
    }));
    return buildListPayload(tool, 'bugs', rows, ctx);
  }
  if (tool === 'search_apis') {
    const raw = rowsOf(result, 'apis');
    if (!raw) return null;
    const rows = raw.map((item: any) => ({
      id: toId(item?.id),
      name: item?.name ?? item?.apiName ?? '',
      method: item?.method ?? item?.requestMethod ?? 'GET',
      path: item?.path ?? item?.requestPath ?? '',
    }));
    return buildListPayload(tool, 'apis', rows, ctx);
  }
  if (tool === 'get_requirement_trace') {
    if (Array.isArray(result) || (!result.reqCode && !result.title)) return null;
    return buildTracePayload([result], ctx);
  }
  if (tool === 'search_knowledge') {
    const raw = rowsOf(result, 'hits');
    if (!raw) return null;
    const rows = raw.map((item: any) => ({
      chunkId: item?.chunkId ?? null,
      docId: toId(item?.docId),
      title: item?.title ?? '',
      docType: item?.docType ?? '',
      chunkIndex: item?.chunkIndex ?? null,
      chunkText: item?.chunkText ?? item?.content ?? '',
      similarity: item?.similarity ?? null,
    }));
    return buildListPayload(tool, 'knowledge', rows, ctx);
  }
  return null;
}
