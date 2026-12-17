/** 评审状态、严重级、处理状态与语言文案映射 — 需求评审组件共享 */
import i18n from '@/locale';

function t(key: string): string {
  return i18n.global.t(key);
}

export function reviewStatusColor(status?: string) {
  if (status === 'RUNNING') return 'blue';
  if (status === 'COMPLETED') return 'green';
  if (status === 'STOPPED') return 'orange';
  return 'red';
}

export function reviewStatusText(status?: string, statusLabel?: string) {
  if (!status) return statusLabel || '';
  const key = `qa.ai.review.status.${status}`;
  const value = t(key);
  return value === key ? (statusLabel || status) : value;
}

export function severityColor(severity?: string) {
  if (severity === 'BLOCKER') return 'red';
  if (severity === 'MINOR') return 'blue';
  return 'orange';
}

export function severityText(severity?: string) {
  if (severity === 'BLOCKER') return t('qa.ai.review.severity.BLOCKER');
  if (severity === 'MINOR') return t('qa.ai.review.severity.MINOR');
  return t('qa.ai.review.severity.MAJOR');
}

export function findingStatusColor(status?: string) {
  if (status === 'ADOPTED') return 'green';
  if (status === 'RESOLVED') return 'cyan';
  if (status === 'PENDING_CONFIRM') return 'blue';
  if (status === 'IGNORED') return 'default';
  return 'orange';
}

export function findingStatusText(status?: string) {
  if (!status) return '';
  const key = `qa.ai.review.findingStatus.${status}`;
  const value = t(key);
  return value === key ? status : value;
}

export function suggestionColor(suggestionType?: string) {
  return suggestionType === 'REWRITE' ? 'purple' : 'gold';
}

export function suggestionText(suggestionType?: string) {
  if (suggestionType === 'REWRITE') return t('qa.ai.review.suggestion.REWRITE');
  return t('qa.ai.review.suggestion.CONFIRM');
}

export function fieldText(field?: string) {
  if (field === 'title') return t('qa.ai.review.field.title');
  return t('qa.ai.review.field.description');
}
