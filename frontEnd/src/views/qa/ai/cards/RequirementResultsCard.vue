<template>
  <div class="entry-card">
    <div class="rr-head">
      <span class="rr-title">{{ $t('qa.ai.cards.reqResultsTitle') }}</span>
      <Tag>{{ $t('qa.ai.cards.reqResultsCount', { count: items.length }) }}</Tag>
    </div>
    <div class="rr-list">
      <div v-for="item in items" :key="item.requirementId ?? item.id" class="rr-row">
        <div class="rr-main">
          <div class="rr-row-head">
            <span class="rr-code">{{ item.reqCode }}</span>
            <span class="rr-name" :title="item.title">{{ item.title }}</span>
            <Tag v-if="item.status" class="rr-status">{{ item.status }}</Tag>
          </div>
          <div class="rr-meta">
            {{ $t('qa.ai.cards.reqCoverage', { count: item.caseCount ?? 0, coverage: item.coverage ?? 0 }) }}
          </div>
        </div>
        <div class="rr-actions">
          <Button size="small" :disabled="disabled" @click="emit('preview', item)">
            {{ $t('qa.ai.cards.preview') }}
          </Button>
          <Button size="small" type="primary" :disabled="disabled" @click="emit('generate', item)">
            {{ $t('qa.ai.cards.generateCases') }}
          </Button>
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'RequirementResultsCard' };
</script>

<script setup lang="ts">
import { computed } from 'vue';
import { Button, Tag } from 'antdv-next';

const props = defineProps<{
  data?: any;
  disabled?: boolean;
}>();

const emit = defineEmits<{
  preview: [item: any];
  generate: [item: any];
}>();

const items = computed(() => (Array.isArray(props.data?.items) ? props.data.items : []));
</script>

<style scoped>
.entry-card { padding: 12px 16px; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); max-width: 620px; }
.rr-head { display: flex; align-items: center; gap: 8px; margin-bottom: 6px; }
.rr-title { font-size: 13px; font-weight: 600; }
.rr-list { display: flex; flex-direction: column; }
.rr-row { display: flex; align-items: center; gap: 12px; padding: 8px; border-radius: 6px; }
.rr-row + .rr-row { border-top: 1px solid var(--ant-color-split); }
.rr-row:hover { background: var(--ant-color-fill-tertiary); }
.rr-main { flex: 1; min-width: 0; }
.rr-row-head { display: flex; align-items: center; gap: 8px; min-width: 0; }
.rr-code { flex-shrink: 0; font-size: 12px; font-weight: 600; color: var(--ant-color-primary); }
.rr-name { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; }
.rr-status { flex-shrink: 0; margin-inline-end: 0; }
.rr-meta { margin-top: 2px; font-size: 12px; color: var(--ant-color-text-tertiary); }
.rr-actions { display: flex; align-items: center; gap: 6px; flex-shrink: 0; }
</style>
