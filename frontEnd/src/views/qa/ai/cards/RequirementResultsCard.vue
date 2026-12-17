<template>
  <div class="entry-card">
    <div class="rr-head">
      <span class="rr-title">{{ $t('qa.ai.cards.reqResultsTitle') }}</span>
      <Tag>{{ $t('qa.ai.cards.reqResultsCount', { count: items.length }) }}</Tag>
    </div>
    <div class="rr-list">
      <div
        v-for="item in items"
        :key="item.requirementId ?? item.id"
        class="rr-row"
        @click="emit('preview', item)"
      >
        <span class="rr-code" :title="item.reqCode">{{ item.reqCode }}</span>
        <div class="rr-main">
          <div class="rr-name" :title="item.title">{{ item.title }}</div>
          <div class="rr-meta">
            {{ $t('qa.ai.cards.reqCoverage', { count: item.caseCount ?? 0, coverage: item.coverage ?? 0 }) }}
          </div>
        </div>
        <span class="rr-tag-cell">
          <Tag v-if="item.status" class="rr-status">{{ requirementStatusText(item.status) }}</Tag>
        </span>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'RequirementResultsCard' };
</script>

<script setup lang="ts">
import { computed } from 'vue';
import { Tag } from 'antdv-next';
import { useI18n } from 'vue-i18n';

const props = defineProps<{
  data?: any;
  disabled?: boolean;
}>();

const emit = defineEmits<{
  preview: [item: any];
}>();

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

const items = computed(() => (Array.isArray(props.data?.items) ? props.data.items : []));
</script>

<style scoped>
.entry-card { padding: 12px 16px; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); max-width: 620px; }
.rr-head { display: flex; align-items: center; gap: 8px; margin-bottom: 6px; }
.rr-title { font-size: 13px; font-weight: 600; }
.rr-list { display: flex; flex-direction: column; }
.rr-row { display: grid; grid-template-columns: 104px minmax(0, 1fr) 72px; align-items: center; column-gap: 12px; padding: 8px; border-radius: 6px; cursor: pointer; }
.rr-row + .rr-row { border-top: 1px solid var(--ant-color-split); }
.rr-row:hover { background: var(--ant-color-fill-tertiary); }
.rr-code { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 12px; font-weight: 600; color: var(--ant-color-primary); }
.rr-main { min-width: 0; }
.rr-name { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; }
.rr-tag-cell { display: flex; align-items: center; min-width: 0; }
.rr-status { max-width: 100%; flex-shrink: 0; margin-inline-end: 0; }
.rr-meta { margin-top: 2px; font-size: 12px; color: var(--ant-color-text-tertiary); }
</style>
