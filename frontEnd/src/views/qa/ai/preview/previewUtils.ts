import { sanitizeHtml } from '@/utils/sanitize';

export function formatTime(value: any): string {
  if (value == null || value === '') return '-';
  if (typeof value === 'number') {
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? String(value) : date.toLocaleString();
  }
  return String(value).replace('T', ' ').slice(0, 19);
}

export function splitTags(value: any): string[] {
  if (Array.isArray(value)) {
    return value.map((item) => String(item).trim()).filter(Boolean);
  }
  if (typeof value === 'string') {
    const raw = value.trim();
    if (!raw) return [];
    try {
      const parsed = JSON.parse(raw);
      if (Array.isArray(parsed)) {
        return parsed.map((item) => String(item).trim()).filter(Boolean);
      }
    } catch { /* 非 JSON 时按逗号分隔处理 */ }
    return raw.split(',').map((item) => item.trim()).filter(Boolean);
  }
  return [];
}

export function renderRich(value: any): string {
  const text = value == null ? '' : String(value);
  if (!text.trim()) return '';
  if (/<[a-z][\s\S]*?>/i.test(text)) return sanitizeHtml(text);
  const escaped = text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
  return escaped.replace(/\n/g, '<br>');
}

export function parseIdList(value: any): number[] {
  if (!value) return [];
  let raw = value;
  if (typeof raw === 'string') {
    try {
      raw = JSON.parse(raw);
    } catch {
      return [];
    }
  }
  if (!Array.isArray(raw)) return [];
  return raw
    .map((item) => Number(item))
    .filter((id) => Number.isInteger(id) && id > 0);
}
