<template>
  <div class="a2ui-query-list">
    <template v-if="kind === 'requirements'">
      <div
        v-for="(item, idx) in items"
        :key="item.id ?? idx"
        class="aq-row aq-req-row"
        :class="{ 'aq-row-clickable': !!item.id }"
        @click="previewRequirement(item)"
      >
        <span class="aq-code" :title="item.code">{{ item.code }}</span>
        <span class="aq-name" :title="item.name">{{ item.name }}</span>
        <span class="aq-tag-cell">
          <Tag v-if="item.status" class="aq-tag">{{ requirementStatusText(item.status) }}</Tag>
        </span>
        <span class="aq-tag-cell">
          <Tag v-if="item.priority" class="aq-tag">{{ item.priority }}</Tag>
        </span>
      </div>
    </template>

    <template v-else-if="kind === 'cases'">
      <div
        v-for="(item, idx) in items"
        :key="item.id ?? idx"
        class="aq-row aq-case-row"
        :class="{ 'aq-row-clickable': !!item.id }"
        @click="previewCase(item)"
      >
        <span class="aq-code" :title="item.code">{{ item.code }}</span>
        <span class="aq-name" :title="item.name">{{ item.name }}</span>
        <span class="aq-tag-cell">
          <Tag v-if="item.type" class="aq-tag">{{ item.type }}</Tag>
        </span>
        <span class="aq-tag-cell">
          <Tag v-if="item.priority" class="aq-tag">{{ item.priority }}</Tag>
        </span>
      </div>
    </template>

    <template v-else-if="kind === 'bugs'">
      <div
        v-for="(item, idx) in items"
        :key="item.id ?? idx"
        class="aq-row aq-bug-row"
        :class="{ 'aq-row-clickable': !!item.id }"
        @click="previewBug(item)"
      >
        <span class="aq-code" :title="item.code">{{ item.code }}</span>
        <span class="aq-name" :title="item.name">{{ item.name }}</span>
        <span class="aq-tag-cell">
          <Tag v-if="item.severity" class="aq-tag">{{ item.severity }}</Tag>
        </span>
        <span class="aq-tag-cell">
          <Tag v-if="item.status" class="aq-tag">{{ item.status }}</Tag>
        </span>
      </div>
    </template>

    <template v-else-if="kind === 'apis'">
      <div
        v-for="(item, idx) in items"
        :key="item.id ?? idx"
        class="aq-row aq-row-clickable"
        @click="fire('api-select', { api: item })"
      >
        <span class="aq-method" :style="{ color: methodColor(item.method) }">{{ item.method || 'GET' }}</span>
        <div class="aq-main">
          <div class="aq-row-head">
            <span class="aq-name" :title="item.name">{{ item.name }}</span>
            <span class="aq-meta">{{ item.path }}</span>
          </div>
        </div>
      </div>
    </template>

    <template v-else-if="kind === 'knowledge'">
      <div
        v-for="(item, idx) in items"
        :key="item.chunkId ?? idx"
        class="aq-row aq-knowledge-row"
        :class="{ 'aq-row-clickable': hasDocId(item) }"
        @click="openDoc(item)"
      >
        <div class="aq-main">
          <div class="aq-row-head">
            <span class="aq-name" :title="item.title">{{ item.title }}</span>
            <Tag v-if="item.docType" class="aq-tag">{{ item.docType }}</Tag>
            <span v-if="item.similarity != null" class="aq-meta">{{ similarityText(item.similarity) }}</span>
          </div>
          <div v-if="item.chunkText" class="aq-snippet" :title="item.chunkText">{{ item.chunkText }}</div>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { Tag } from 'antdv-next';
import { useI18n } from 'vue-i18n';

defineOptions({ name: 'QueryList', inheritAttrs: false });

const { t } = useI18n();

const REQUIREMENT_STATUS_KEYS: Record<string, string> = {
  DRAFT: 'qa.requirement.status.draft',
  REVIEWING: 'qa.requirement.status.reviewing',
  CONFIRMED: 'qa.requirement.status.confirmed',
  DEVELOPING: 'qa.requirement.status.developing',
  TESTING: 'qa.requirement.status.testing',
  RELEASED: 'qa.requirement.status.released',
  CLOSED: 'qa.requirement.status.closed',
};

function requirementStatusText(status: string): string {
  const key = REQUIREMENT_STATUS_KEYS[String(status || '').toUpperCase()];
  return key ? t(key) : status;
}

const props = withDefaults(defineProps<{
  kind?: string;
  items?: any[];
  onAction?: (name: string, context: Record<string, any>) => void;
}>(), {
  kind: 'requirements',
  items: () => [],
  onAction: undefined,
});

function fire(name: string, context: Record<string, any>) {
  props.onAction?.(name, context);
}

function toRequirement(item: any) {
  return {
    requirementId: item.id,
    id: item.id,
    reqCode: item.code || '',
    title: item.name || '',
    status: item.status || '',
    priority: item.priority || '',
  };
}

function previewRequirement(item: any) {
  if (!item?.id) return;
  fire('requirement-preview', { requirement: toRequirement(item) });
}

function toCase(item: any) {
  return {
    id: item.id,
    caseCode: item.code || '',
    caseName: item.name || '',
    caseType: item.type || '',
    priority: item.priority || '',
  };
}

function previewCase(item: any) {
  if (!item?.id) return;
  fire('case-preview', { testCase: toCase(item) });
}

function toBug(item: any) {
  return {
    id: item.id,
    bugCode: item.code || '',
    title: item.name || '',
    severity: item.severity || '',
    status: item.status || '',
  };
}

function previewBug(item: any) {
  if (!item?.id) return;
  fire('bug-preview', { bug: toBug(item) });
}

function hasDocId(item: any): boolean {
  const id = Number(item?.docId);
  return Number.isInteger(id) && id > 0;
}

function openDoc(item: any) {
  if (!hasDocId(item)) return;
  fire('knowledge-open', { docId: Number(item.docId) });
}

function similarityText(value: number): string {
  const n = Number(value);
  if (!Number.isFinite(n)) return '';
  return `${Math.round(n * 100)}%`;
}

function methodColor(method?: string): string {
  switch ((method || 'GET').toUpperCase()) {
    case 'GET': return '#0e8a16';
    case 'POST': return '#0969da';
    case 'PUT': return '#9a6700';
    case 'DELETE': return '#cf222e';
    case 'PATCH': return '#8957e5';
    default: return '#666';
  }
}
</script>

<style scoped>
.a2ui-query-list { display: flex; flex-direction: column; }
.aq-row { display: flex; align-items: center; gap: 10px; padding: 8px; border-radius: 6px; min-width: 0; }
.aq-row + .aq-row { border-top: 1px solid var(--ant-color-split); }
.aq-row-clickable { cursor: pointer; transition: background 0.15s; }
.aq-row-clickable:hover { background: var(--ant-color-fill-tertiary); }
.aq-req-row { display: grid; grid-template-columns: 104px minmax(0, 1fr) 72px 52px; align-items: center; column-gap: 8px; }
.aq-case-row { display: grid; grid-template-columns: 104px minmax(0, 1fr) 96px 52px; align-items: center; column-gap: 8px; }
.aq-bug-row { display: grid; grid-template-columns: 104px minmax(0, 1fr) 56px 72px; align-items: center; column-gap: 8px; }
.aq-main { flex: 1; min-width: 0; }
.aq-row-head { display: flex; align-items: center; gap: 8px; min-width: 0; }
.aq-code { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 12px; font-weight: 600; color: var(--ant-color-primary); }
.aq-name { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; }
.aq-meta { flex-shrink: 0; font-size: 12px; color: var(--ant-color-text-tertiary); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.aq-tag-cell { display: flex; align-items: center; min-width: 0; }
.aq-tag { max-width: 100%; flex-shrink: 0; margin-inline-end: 0; }
.aq-method { width: 52px; flex-shrink: 0; font-size: 12px; font-weight: 700; }
.aq-knowledge-row { align-items: flex-start; }
.aq-snippet { margin-top: 2px; font-size: 12px; line-height: 1.45; color: var(--ant-color-text-secondary); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>
