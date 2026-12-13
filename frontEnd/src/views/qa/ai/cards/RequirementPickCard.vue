<template>
  <div class="entry-card">
    <div class="rp-head">
      <span class="rp-title">{{ $t('qa.ai.cards.pickTitle') }}</span>
      <span class="rp-desc">
        {{ data?.action === 'review' ? $t('qa.ai.cards.pickReviewDesc') : $t('qa.ai.cards.pickCasegenDesc') }}
      </span>
    </div>
    <div v-if="candidates.length" class="rp-options">
      <div
        v-for="r in candidates"
        :key="r.requirementId"
        class="rp-option"
        :class="{
          'rp-option-picked': picked === r.requirementId,
          'rp-option-muted': disabled || (picked != null && picked !== r.requirementId),
        }"
        @click="pick(r)"
      >
        <div class="rp-main">
          <span class="rp-code">{{ r.reqCode }}</span>
          <span class="rp-name">{{ r.title }}</span>
        </div>
        <div class="rp-meta">
          <span>{{ r.status }}</span>
          <span class="rp-sep">·</span>
          <span>{{ $t('qa.requirement.priority') }} {{ r.priority }}</span>
          <span class="rp-sep">·</span>
          <span>{{ $t('qa.ai.cards.existingCases', { count: r.caseCount ?? 0 }) }}</span>
        </div>
        <span class="rp-action">
          {{ picked === r.requirementId ? $t('qa.ai.cards.picked') : $t('qa.ai.cards.pickAction') }}
        </span>
      </div>
    </div>
    <div v-else class="rp-empty">{{ $t('qa.ai.cards.pickEmpty') }}</div>
    <div class="rp-hint">
      {{ $t(data?.action === 'review' ? 'qa.ai.cards.pickReviewHint' : 'qa.ai.cards.pickCasegenHint') }}
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'RequirementPickCard' };
</script>

<script setup lang="ts">
import { computed, ref } from 'vue';

const props = defineProps<{
  data?: any;
  disabled?: boolean;
}>();

const emit = defineEmits<{
  select: [requirement: any];
}>();

const candidates = computed<any[]>(() => props.data?.candidates || []);
const picked = ref<number | null>(props.data?._picked ?? null);

function pick(r: any) {
  if (props.disabled || picked.value != null) return;
  picked.value = r.requirementId;
  emit('select', r);
}
</script>

<style scoped>
.entry-card { padding: 12px 16px; border: 1px solid var(--ant-color-border-secondary); border-radius: 8px; background: var(--ant-color-bg-container); max-width: 480px; }
.rp-head { display: flex; flex-direction: column; gap: 2px; margin-bottom: 10px; }
.rp-title { font-size: 14px; font-weight: 600; }
.rp-desc { font-size: 12px; color: var(--ant-color-text-tertiary); }
.rp-options { display: flex; flex-direction: column; gap: 8px; }
.rp-option {
  position: relative;
  padding: 8px 12px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 6px;
  cursor: pointer;
  transition: border-color 0.15s, background 0.15s;
}
.rp-option:hover { border-color: var(--ant-color-primary-hover); background: var(--ant-color-primary-bg); }
.rp-option-picked { border-color: var(--ant-color-primary-hover); background: var(--ant-color-primary-bg); cursor: default; }
.rp-option-muted { opacity: 0.5; cursor: not-allowed; }
.rp-option-muted:hover { border-color: var(--ant-color-border-secondary); background: transparent; }
.rp-main { display: flex; align-items: center; gap: 6px; min-width: 0; padding-right: 52px; }
.rp-code { flex-shrink: 0; font-size: 12px; font-weight: 600; color: var(--ant-color-primary); }
.rp-name { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; font-weight: 500; }
.rp-meta { margin-top: 2px; font-size: 12px; color: var(--ant-color-text-tertiary); }
.rp-sep { margin: 0 4px; color: var(--ant-color-text-quaternary); }
.rp-action { position: absolute; top: 10px; right: 12px; font-size: 12px; color: var(--ant-color-primary); }
.rp-empty { padding: 12px 0; font-size: 13px; color: var(--ant-color-text-tertiary); }
.rp-hint { margin-top: 8px; font-size: 12px; color: var(--ant-color-text-tertiary); }
</style>
