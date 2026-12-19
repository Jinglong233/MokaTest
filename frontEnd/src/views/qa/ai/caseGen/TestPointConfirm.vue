<template>
  <div class="tp-confirm">
    <div class="tc-header">
      <div class="tc-head-main">
        <span class="tc-step-badge">1</span>
        <div class="tc-head-text">
          <div class="tc-title-row">
            <span class="tc-title">{{ $t('qa.ai.caseGen.pointsTitle') }}</span>
            <Tag v-if="points.length" color="blue">{{ $t('qa.ai.caseGen.pointsCount', { count: points.length }) }}</Tag>
          </div>
          <div class="tc-hint">{{ $t('qa.ai.caseGen.pointsConfirmHint') }}</div>
        </div>
      </div>
      <Button size="small" type="text" :disabled="busy" @click="$emit('regenerate')">
        <template #icon><IconRefresh /></template>
        {{ $t('qa.ai.caseGen.regeneratePoints') }}
      </Button>
    </div>

    <div v-if="loading" class="tc-loading">
      <div class="tc-loader"><IconLoading spin /></div>
      <div class="tc-loading-title">{{ $t('qa.ai.caseGen.pointsLoading') }}</div>
      <div class="tc-loading-sub">{{ $t('qa.ai.caseGen.pointsLoadingHint') }}</div>
      <div class="tc-skeleton">
        <div v-for="i in 4" :key="i" class="tc-skeleton-card">
          <span class="tc-sk-idx" />
          <div class="tc-sk-lines">
            <span class="tc-sk-line tc-sk-line-main" :style="{ width: `${64 + (i % 2) * 14}%` }" />
            <span class="tc-sk-line" :style="{ width: `${24 + (i % 3) * 8}%` }" />
          </div>
        </div>
      </div>
    </div>

    <template v-else>
      <div v-if="refining" class="tc-refining">
        <IconLoading spin class="tc-refining-icon" />
        <span>{{ $t('qa.ai.caseGen.pointsRefining') }}</span>
      </div>
      <div class="tc-list">
        <div class="tc-grid">
          <div v-for="(p, idx) in points" :key="p.tpId || p._key || idx" class="tc-card" :class="{ excluded: !p.included }">
            <div class="tc-card-head">
              <Checkbox v-model:checked="p.included" :disabled="busy" :title="$t('qa.ai.caseGen.pointIncluded')" />
              <span class="tc-index">{{ idx + 1 }}</span>
              <div class="tc-card-main">
                <Input
                  v-model:value="p.title"
                  class="tc-title-input"
                  variant="borderless"
                  :placeholder="$t('qa.ai.caseGen.pointTitlePlaceholder')"
                  :disabled="busy"
                />
              </div>
              <Button
                class="tc-del"
                size="small"
                type="text"
                danger
                :disabled="busy"
                @click="$emit('remove', idx)"
              >
                <template #icon><IconDelete /></template>
              </Button>
            </div>
            <div class="tc-card-main tc-card-body">
              <TextArea
                v-model:value="p.description"
                class="tc-desc-input"
                variant="borderless"
                :auto-size="{ minRows: 1, maxRows: 3 }"
                :placeholder="$t('qa.ai.caseGen.pointDescriptionPlaceholder')"
                :disabled="busy"
              />
              <div v-if="p.sourceRefs?.length" class="tc-refs">
                <span class="tc-refs-label">{{ $t('qa.ai.caseGen.sourceRefsLabel') }}</span>
                <Tag v-for="(ref, ri) in p.sourceRefs" :key="ri" class="tc-ref-tag">{{ ref }}</Tag>
              </div>
            </div>
          </div>

          <div v-if="adding" class="tc-card tc-card-add">
            <span class="tc-index tc-index-add"><IconPlus /></span>
            <div class="tc-card-main">
              <Input
                ref="addInputRef"
                v-model:value="newTitle"
                class="tc-title-input"
                variant="borderless"
                autofocus
                :placeholder="$t('qa.ai.caseGen.addPointPlaceholder')"
                :disabled="busy"
                @press-enter="onAddEnter"
                @blur="onAddBlur"
              />
            </div>
          </div>
          <button
            v-else
            type="button"
            class="tc-add-tile"
            :disabled="busy"
            @click="startAdd"
          >
            <IconPlus />
            <span>{{ $t('qa.ai.caseGen.addPoint') }}</span>
          </button>
        </div>
        <div v-if="!points.length" class="tc-empty">{{ $t('qa.ai.caseGen.pointsEmpty') }}</div>
      </div>
      <div class="tc-footer">
        <span class="tc-footer-summary">{{ $t('qa.ai.caseGen.pointsFooterSummary', { count: includedCount }) }}</span>
        <Button
          type="primary"
          class="tc-confirm-btn"
          :loading="confirming"
          :disabled="busy || !includedCount"
          @click="$emit('confirm')"
        >
          {{ $t('qa.ai.caseGen.confirmGenerate') }}
        </Button>
      </div>
    </template>
  </div>
</template>

<script lang="ts">
export default { name: 'TestPointConfirm' };
</script>

<script setup lang="ts">
import { ref, computed, nextTick } from 'vue';
import { useI18n } from 'vue-i18n';
import { Button, Checkbox, Input, Tag, TextArea } from 'antdv-next';
import { IconDelete, IconLoading, IconPlus, IconRefresh } from '@/ui/icons';

const { t } = useI18n();

const props = withDefaults(defineProps<{
  points: any[];
  loading?: boolean;
  refining?: boolean;
  busy?: boolean;
  confirming?: boolean;
}>(), {
  points: () => [] as any[],
  loading: false,
  refining: false,
  busy: false,
  confirming: false,
});
const emit = defineEmits(['confirm', 'regenerate', 'add', 'remove']);

const adding = ref(false);
const newTitle = ref('');
const addInputRef = ref<any>();

const includedCount = computed(() => props.points.filter((p: any) => p.included !== false && String(p.title || '').trim()).length);

function startAdd() {
  if (props.busy) return;
  adding.value = true;
  nextTick(() => addInputRef.value?.focus?.());
}

function onAddEnter() {
  const title = newTitle.value.trim();
  if (!title || props.busy) return;
  emit('add', title);
  newTitle.value = '';
}

function onAddBlur() {
  const title = newTitle.value.trim();
  if (title && !props.busy) emit('add', title);
  newTitle.value = '';
  adding.value = false;
}
</script>

<style scoped>
.tp-confirm { flex: 1; display: flex; flex-direction: column; height: 100%; min-height: 0; }

.tc-header { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding: 14px 20px 12px; border-bottom: 1px solid var(--ant-color-border-secondary); flex-shrink: 0; }
.tc-head-main { display: flex; align-items: flex-start; gap: 10px; min-width: 0; }
.tc-step-badge { flex-shrink: 0; width: 24px; height: 24px; border-radius: 7px; background: var(--ant-color-primary); color: var(--ant-color-text-light-solid); font-size: 13px; font-weight: 600; display: inline-flex; align-items: center; justify-content: center; margin-top: 1px; }
.tc-head-text { min-width: 0; }
.tc-title-row { display: flex; align-items: center; gap: 8px; }
.tc-title { font-size: 15px; font-weight: 600; color: var(--ant-color-text); line-height: 1.5; }
.tc-hint { font-size: 12px; color: var(--ant-color-text-tertiary); margin-top: 2px; line-height: 1.5; }

.tc-loading { flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 4px; padding: 24px 20px; text-align: center; }
.tc-loader { width: 42px; height: 42px; border-radius: 12px; background: var(--ant-color-primary-bg); color: var(--ant-color-primary); font-size: 20px; display: flex; align-items: center; justify-content: center; margin-bottom: 10px; position: relative; }
.tc-loader::after { content: ''; position: absolute; inset: -5px; border-radius: 16px; border: 1px solid var(--ant-color-primary-border); animation: tc-breathe 1.6s ease-in-out infinite; }
@keyframes tc-breathe { 0%, 100% { opacity: 0.35; transform: scale(0.98); } 50% { opacity: 1; transform: scale(1); } }
.tc-loading-title { font-size: 14px; font-weight: 600; color: var(--ant-color-text); }
.tc-loading-sub { font-size: 12px; color: var(--ant-color-text-tertiary); }
.tc-skeleton { width: 100%; max-width: 720px; margin-top: 20px; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.tc-skeleton-card { display: flex; align-items: center; gap: 12px; min-height: 96px; padding: 18px 16px; border: 1px solid var(--ant-color-border-secondary); border-radius: 12px; background: var(--ant-color-fill-quaternary); }
.tc-sk-idx { flex-shrink: 0; width: 30px; height: 30px; border-radius: 9px; background: var(--ant-color-fill-secondary); }
.tc-sk-lines { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 8px; }
.tc-sk-line { height: 8px; border-radius: 4px; background: linear-gradient(90deg, var(--ant-color-fill-secondary) 25%, var(--ant-color-fill-tertiary) 37%, var(--ant-color-fill-secondary) 63%); background-size: 400% 100%; animation: tc-shimmer 1.4s ease infinite; }
.tc-sk-line-main { height: 10px; }
.tc-skeleton-card:nth-child(2) .tc-sk-line, .tc-skeleton-card:nth-child(2) .tc-sk-idx { animation-delay: 0.15s; }
.tc-skeleton-card:nth-child(3) .tc-sk-line, .tc-skeleton-card:nth-child(3) .tc-sk-idx { animation-delay: 0.3s; }
.tc-skeleton-card:nth-child(4) .tc-sk-line, .tc-skeleton-card:nth-child(4) .tc-sk-idx { animation-delay: 0.45s; }
@keyframes tc-shimmer { 0% { background-position: 100% 0; } 100% { background-position: -100% 0; } }

.tc-refining { display: flex; align-items: center; gap: 8px; padding: 7px 20px; font-size: 12px; color: var(--ant-color-primary); background: var(--ant-color-primary-bg); border-bottom: 1px solid var(--ant-color-primary-border); flex-shrink: 0; }
.tc-refining-icon { font-size: 13px; }

.tc-list { flex: 1; min-height: 0; overflow: auto; padding: 16px 24px 20px; }
.tc-grid { min-height: 100%; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); grid-auto-rows: minmax(96px, max-content); gap: 12px; }
.tc-card { display: flex; flex-direction: column; gap: 8px; padding: 14px 16px 14px 18px; border: 1px solid var(--ant-color-border-secondary); border-radius: 12px; background: var(--ant-color-bg-container); transition: border-color 0.15s ease, background 0.15s ease, box-shadow 0.15s ease; }
.tc-card:hover { border-color: var(--ant-color-primary-border); background: var(--ant-color-fill-quaternary); }
.tc-card:focus-within { border-color: var(--ant-color-primary); box-shadow: 0 0 0 2px var(--ant-color-primary-bg); }
.tc-card.excluded { opacity: 0.62; background: var(--ant-color-fill-tertiary); }
.tc-card-head { display: flex; align-items: center; gap: 10px; }
.tc-index { flex-shrink: 0; width: 28px; height: 28px; border-radius: 8px; background: var(--ant-color-primary-bg); color: var(--ant-color-primary); font-size: 13px; font-weight: 600; display: inline-flex; align-items: center; justify-content: center; }
.tc-card-main { flex: 1; min-width: 0; }
.tc-card-body { padding-left: 28px; }
.tc-title-input { padding: 0; }
.tc-title-input :deep(.ant-input) { padding: 2px 6px; font-size: 14px; font-weight: 500; line-height: 1.5; color: var(--ant-color-text); background: transparent; }
.tc-desc-input { padding: 0; }
.tc-desc-input :deep(.ant-input) { padding: 2px 6px; font-size: 12px; line-height: 1.6; color: var(--ant-color-text-secondary); background: transparent; resize: none; }
.tc-refs { display: flex; align-items: center; flex-wrap: wrap; gap: 4px; padding-left: 6px; margin-top: 4px; }
.tc-refs-label { font-size: 11px; color: var(--ant-color-text-tertiary); }
.tc-ref-tag { margin-inline-end: 0; font-size: 11px; line-height: 18px; }
.tc-del { flex-shrink: 0; opacity: 0; transition: opacity 0.15s ease; align-self: center; }
.tc-card:hover .tc-del, .tc-card:focus-within .tc-del { opacity: 1; }
@media (hover: none) { .tc-del { opacity: 1; } }

.tc-card-add { flex-direction: row; align-items: center; justify-content: flex-start; border-style: dashed; border-color: var(--ant-color-primary-border); background: var(--ant-color-primary-bg); }
.tc-card-add:hover { background: var(--ant-color-primary-bg); }
.tc-index-add { background: var(--ant-color-bg-container); }
.tc-add-tile { display: flex; align-items: center; justify-content: center; gap: 8px; min-height: 76px; border: 1px dashed var(--ant-color-border); border-radius: 12px; background: transparent; color: var(--ant-color-text-tertiary); font-size: 14px; cursor: pointer; transition: all 0.15s ease; }
.tc-add-tile:hover:not(:disabled) { color: var(--ant-color-primary); border-color: var(--ant-color-primary-border); background: var(--ant-color-primary-bg); }
.tc-add-tile:disabled { cursor: not-allowed; opacity: 0.6; }
.tc-empty { text-align: center; color: var(--ant-color-text-quaternary); font-size: 13px; padding: 28px 0 8px; }

.tc-footer { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 20px; border-top: 1px solid var(--ant-color-border-secondary); flex-shrink: 0; }
.tc-footer-summary { font-size: 12px; color: var(--ant-color-text-tertiary); }
.tc-confirm-btn { min-width: 136px; }

@media (max-width: 900px) {
  .tc-skeleton { grid-template-columns: 1fr; }
  .tc-list { padding: 14px 16px 16px; }
  .tc-grid { min-height: auto; grid-template-columns: 1fr; grid-auto-rows: auto; }
  .tc-card, .tc-add-tile { min-height: 76px; }
}
</style>
