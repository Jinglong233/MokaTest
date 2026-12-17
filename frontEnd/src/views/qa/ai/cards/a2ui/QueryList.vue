<template>
  <div class="a2ui-query-list">
    <template v-if="kind === 'requirements'">
      <div v-for="(item, idx) in items" :key="item.id ?? idx" class="aq-row">
        <div class="aq-main">
          <div class="aq-row-head">
            <span class="aq-code">{{ item.code }}</span>
            <span class="aq-name" :title="item.name">{{ item.name }}</span>
            <Tag v-if="item.status" class="aq-tag">{{ item.status }}</Tag>
            <Tag v-if="item.priority" class="aq-tag">{{ item.priority }}</Tag>
          </div>
        </div>
        <div v-if="item.id" class="aq-actions">
          <Button size="small" @click="fire('requirement-preview', { requirement: toRequirement(item) })">
            {{ $t('qa.ai.cards.preview') }}
          </Button>
          <Button size="small" type="primary" @click="fire('requirement-generate', { requirement: toRequirement(item) })">
            {{ $t('qa.ai.cards.generateCases') }}
          </Button>
        </div>
      </div>
    </template>

    <template v-else-if="kind === 'cases'">
      <div v-for="(item, idx) in items" :key="item.id ?? idx" class="aq-row">
        <div class="aq-main">
          <div class="aq-row-head">
            <span class="aq-code">{{ item.code }}</span>
            <span class="aq-name" :title="item.name">{{ item.name }}</span>
            <Tag v-if="item.type" class="aq-tag">{{ item.type }}</Tag>
            <Tag v-if="item.priority" class="aq-tag">{{ item.priority }}</Tag>
          </div>
        </div>
      </div>
    </template>

    <template v-else-if="kind === 'bugs'">
      <div v-for="(item, idx) in items" :key="item.id ?? idx" class="aq-row">
        <div class="aq-main">
          <div class="aq-row-head">
            <span class="aq-code">{{ item.code }}</span>
            <span class="aq-name" :title="item.name">{{ item.name }}</span>
            <Tag v-if="item.severity" class="aq-tag">{{ item.severity }}</Tag>
            <Tag v-if="item.status" class="aq-tag">{{ item.status }}</Tag>
          </div>
        </div>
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
import { Button, Tag } from 'antdv-next';

defineOptions({ name: 'QueryList', inheritAttrs: false });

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
.aq-main { flex: 1; min-width: 0; }
.aq-row-head { display: flex; align-items: center; gap: 8px; min-width: 0; }
.aq-code { flex-shrink: 0; font-size: 12px; font-weight: 600; color: var(--ant-color-primary); }
.aq-name { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; }
.aq-meta { flex-shrink: 0; font-size: 12px; color: var(--ant-color-text-tertiary); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.aq-tag { flex-shrink: 0; margin-inline-end: 0; }
.aq-actions { display: flex; align-items: center; gap: 6px; flex-shrink: 0; }
.aq-method { width: 52px; flex-shrink: 0; font-size: 12px; font-weight: 700; }
.aq-knowledge-row { align-items: flex-start; }
.aq-snippet { margin-top: 2px; font-size: 12px; line-height: 1.45; color: var(--ant-color-text-secondary); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>
