type JsonObject = Record<string, any>;

const ENVELOPE_KEYS = new Set(['null', 'type', 'value']);

/** PG jsonb 信封：{"null":false,"type":"jsonb","value":"<JSON 字符串>"} */
const isJsonbEnvelope = (value: unknown): value is { type: 'jsonb'; value: string } => {
  if (value == null || typeof value !== 'object' || Array.isArray(value)) return false;
  const record = value as JsonObject;
  return record.type === 'jsonb'
      && typeof record.value === 'string'
      && Object.keys(record).every((key) => ENVELOPE_KEYS.has(key));
};

/**
 * 归一化步骤详情：历史数据可能被多层 PG jsonb 信封包裹（每次保存多包一层），
 * 真实详情藏在最内层 value 字符串里。逐层剥离后返回详情对象，兼容双重 JSON 编码。
 */
export function normalizeStepDetail(raw: unknown): any {
  let detail: any = raw;
  for (let depth = 0; depth < 10; depth += 1) {
    if (typeof detail === 'string') {
      try {
        detail = JSON.parse(detail || '{}');
      } catch (e) {
        return null;
      }
      continue;
    }
    if (isJsonbEnvelope(detail)) {
      detail = detail.value;
      continue;
    }
    break;
  }
  if (detail == null || typeof detail !== 'object' || Array.isArray(detail)) {
    return detail ?? null;
  }
  // 信封字段曾被展开合并进详情的历史脏数据：真实详情仍在内层 value 字符串中
  if (detail.type === 'jsonb' && typeof detail.value === 'string') {
    try {
      const inner = JSON.parse(detail.value);
      if (inner != null && typeof inner === 'object' && !Array.isArray(inner)) {
        detail = {...inner, ...detail};
      }
    } catch (e) {
      // 内层不是 JSON 时保留展开后的字段
    }
    delete detail['null'];
    delete detail.type;
    delete detail.value;
  }
  return detail;
}