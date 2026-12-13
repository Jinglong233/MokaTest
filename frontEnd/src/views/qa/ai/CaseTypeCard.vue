<template>
  <div class="entry-card">
    <div class="ct-title">{{ $t('qa.ai.cards.caseTypeTitle') }}</div>
    <div class="ct-options">
      <div class="ct-option" :class="{ 'ct-option-muted': disabled }" @click="onSelect('case')">
        <div class="ct-option-name">{{ $t('qa.ai.cards.caseTypeFunction') }}</div>
        <div class="ct-option-desc">{{ $t('qa.ai.cards.caseTypeFunctionDesc') }}</div>
      </div>
      <div class="ct-option" :class="{ 'ct-option-muted': disabled }" @click="onSelect('apiCase')">
        <div class="ct-option-name">{{ $t('qa.ai.cards.caseTypeApi') }}</div>
        <div class="ct-option-desc">{{ $t('qa.ai.cards.caseTypeApiDesc') }}</div>
      </div>
      <div class="ct-option ct-option-disabled">
        <div class="ct-option-name">
          {{ $t('qa.ai.cards.caseTypeUi') }}
          <Tag style="margin-left: 6px">{{ $t('qa.ai.cards.comingSoon') }}</Tag>
        </div>
        <div class="ct-option-desc">{{ $t('qa.ai.cards.caseTypeUiDesc') }}</div>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'CaseTypeCard' };
</script>

<script setup lang="ts">
import { Tag } from 'antdv-next';

const props = defineProps<{
  data?: any;
  disabled?: boolean;
}>();

const emit = defineEmits<{
  select: [type: string];
}>();

function onSelect(type: string) {
  if (props.disabled) return;
  emit('select', type);
}
</script>

<style scoped>
.entry-card { padding: 12px 16px; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); max-width: 480px; }
.ct-title { font-size: 14px; font-weight: 600; margin-bottom: 10px; }
.ct-options { display: flex; flex-direction: column; gap: 8px; }
.ct-option { padding: 8px 12px; border: 1px solid var(--ant-color-border-secondary); border-radius: 6px; cursor: pointer; transition: all 0.15s; }
.ct-option:hover { border-color: var(--ant-color-primary-hover); background: var(--ant-color-primary-bg); }
.ct-option-muted { opacity: 0.5; cursor: not-allowed; }
.ct-option-muted:hover { border-color: var(--ant-color-border-secondary); background: transparent; }
.ct-option-disabled { opacity: 0.5; cursor: not-allowed; }
.ct-option-disabled:hover { border-color: var(--ant-color-border-secondary); background: transparent; }
.ct-option-name { font-size: 13px; font-weight: 500; display: flex; align-items: center; }
.ct-option-desc { font-size: 12px; color: var(--ant-color-text-tertiary); margin-top: 2px; }
</style>
