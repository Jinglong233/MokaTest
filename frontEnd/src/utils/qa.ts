/**
 * 解析后端 JSON 数组字段：兼容数组、JSON 字符串及数据库 JSON 列包装对象
 */
export function parseJsonArray<T = any>(raw: unknown): T[] {
  let current = raw;
  for (let depth = 0; depth < 4; depth++) {
    if (Array.isArray(current)) return current as T[];
    if (typeof current === 'string') {
      if (!current) return [];
      try {
        current = JSON.parse(current);
      } catch {
        return [];
      }
      continue;
    }
    if (current && typeof current === 'object' && 'value' in (current as Record<string, unknown>)) {
      current = (current as { value?: unknown }).value;
      continue;
    }
    return [];
  }
  return Array.isArray(current) ? (current as T[]) : [];
}
