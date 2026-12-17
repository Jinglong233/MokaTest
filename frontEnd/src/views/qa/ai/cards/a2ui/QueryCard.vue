<template>
  <div class="a2ui-query-card">
    <div class="aqc-head">
      <span class="aqc-title">{{ title }}</span>
      <span v-if="kind !== 'trace'" class="aqc-count">{{ $t('qa.ai.cards.queryCount', { count }) }}</span>
    </div>
    <div class="aqc-body">
      <slot />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

defineOptions({ name: 'QueryCard', inheritAttrs: false });

const props = withDefaults(defineProps<{
  kind?: string;
  count?: number;
}>(), {
  kind: 'requirements',
  count: 0,
});

const TITLE_KEYS: Record<string, string> = {
  requirements: 'qa.ai.cards.queryReqTitle',
  cases: 'qa.ai.cards.queryCaseTitle',
  bugs: 'qa.ai.cards.queryBugTitle',
  apis: 'qa.ai.cards.queryApiTitle',
  knowledge: 'qa.ai.cards.queryKnowledgeTitle',
  trace: 'qa.ai.cards.queryTraceTitle',
};

const { t } = useI18n();
const title = computed(() => t(TITLE_KEYS[props.kind] || TITLE_KEYS.requirements));
</script>

<style scoped>
.a2ui-query-card { padding: 12px 16px; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); max-width: 640px; }
.aqc-head { display: flex; align-items: center; gap: 8px; margin-bottom: 6px; }
.aqc-title { font-size: 13px; font-weight: 600; }
.aqc-count { font-size: 12px; color: var(--ant-color-text-tertiary); }
.aqc-body { display: flex; flex-direction: column; }
</style>
