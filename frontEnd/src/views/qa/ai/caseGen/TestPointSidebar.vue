<template>
  <div class="tp-sidebar">
    <div class="tp-header">
      <span class="tp-title">{{ $t('qa.ai.caseGen.testPoints') }}</span>
      <span v-if="dimensions.length" class="tp-count">{{ coveredCount }}/{{ dimensions.length }}</span>
    </div>
    <div style="flex: 1; min-height: 0; overflow: auto;">
      <div ref="listRef" class="tp-list">
        <div
          v-for="dim in dimensions"
          :key="dim.id"
          class="tp-item"
          :class="{ active: dim.id === activeTpId, generating: dim.status === 'GENERATING' }"
          :data-dim-id="dim.id"
          @click="onSelect(dim)"
        >
          <span class="tp-icon">
            <IconCheckCircle v-if="dim.status === 'COVERED'" style="color: var(--ant-color-success)" />
            <IconLoading v-else-if="dim.status === 'GENERATING'" spin style="color: var(--ant-color-primary)" />
            <IconExclamationCircle v-else-if="dim.status === 'ISSUE'" style="color: var(--ant-color-warning)" />
            <IconCloseCircle v-else-if="dim.status === 'FAILED'" style="color: var(--ant-color-error)" />
            <IconMinus v-else style="color: var(--ant-color-text-quaternary)" />
          </span>
          <div class="tp-info">
            <div class="tp-name">
              {{ dim.title }}
              <span v-if="dim.status === 'COVERED' && draftCounts?.[dim.id]" class="tp-dim-count">· {{ $t('qa.ai.common.items', { count: draftCounts[dim.id] }) }}</span>
            </div>
            <div v-if="dim.category" class="tp-cat">{{ categoryText(dim.category) }}</div>
          </div>
          <Button
            v-if="dim.status === 'FAILED'"
            type="text"
            size="small"
            class="tp-retry"
            @click.stop="$emit('retry', dim)"
          >{{ $t('qa.ai.common.retry') }}</Button>
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'TestPointSidebar' };
</script>

<script setup lang="ts">
import { ref, computed, watch, nextTick } from 'vue';
import { Button } from 'antdv-next';
import { useI18n } from 'vue-i18n';
import { IconCheckCircle, IconExclamationCircle, IconCloseCircle, IconLoading, IconMinus } from '@/ui/icons';

const { t } = useI18n();

const props = withDefaults(defineProps<{
  dimensions: any[];
  activeTpId?: string;
  draftCounts?: Record<string, number>;
}>(), {
  draftCounts: () => ({}),
});
const emit = defineEmits(['select', 'retry']);

function onSelect(dim: any) {
  emit('select', dim);
}

const coveredCount = computed(() => props.dimensions.filter((d: any) => d.status === 'COVERED').length);

// 生成中的维度自动滚动跟随
const listRef = ref<HTMLElement>();
const generatingId = computed(() => props.dimensions.find((d: any) => d.status === 'GENERATING')?.id || '');
watch(generatingId, (id) => {
  if (!id) return;
  nextTick(() => {
    const el = listRef.value?.querySelector(`[data-dim-id="${CSS.escape(id)}"]`);
    el?.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
  });
});

const CATEGORY_KEY_MAP: Record<string, string> = {
  FUNCTION: 'qa.ai.caseGen.category.FUNCTION', BOUNDARY: 'qa.ai.caseGen.category.BOUNDARY', EXCEPTION: 'qa.ai.caseGen.category.EXCEPTION', PERMISSION: 'qa.ai.caseGen.category.PERMISSION', SECURITY: 'qa.ai.caseGen.category.SECURITY',
};
function categoryText(c: string) { return CATEGORY_KEY_MAP[c] ? t(CATEGORY_KEY_MAP[c]) : c || ''; }
</script>

<style scoped>
.tp-sidebar { width: 248px; flex-shrink: 0; display: flex; flex-direction: column; border-right: 1px solid var(--ant-color-border-secondary); background: var(--ant-color-fill-quaternary); height: 100%; overflow: hidden; }
.tp-header { display: flex; align-items: center; justify-content: space-between; padding: 14px 16px; border-bottom: 1px solid var(--ant-color-border-secondary); background: var(--ant-color-bg-container); flex-shrink: 0; }
.tp-title { font-size: 13px; font-weight: 600; color: var(--ant-color-text); }
.tp-count { font-size: 12px; font-weight: 600; line-height: 20px; padding: 0 8px; border-radius: 10px; background: var(--ant-color-primary-bg); color: var(--ant-color-primary); }
.tp-list { padding: 10px; }
.tp-item { position: relative; display: flex; align-items: center; gap: 8px; padding: 10px 10px 10px 12px; border-radius: 8px; border: 1px solid transparent; cursor: pointer; margin-bottom: 4px; transition: background 0.15s ease, border-color 0.15s ease, box-shadow 0.15s ease; }
.tp-item:hover { background: var(--ant-color-bg-container); border-color: var(--ant-color-border-secondary); }
.tp-item.active { background: var(--ant-color-bg-container); border-color: var(--ant-color-primary-border); box-shadow: var(--ant-box-shadow-tertiary); }
.tp-item.active::before { content: ''; position: absolute; left: 0; top: 10px; bottom: 10px; width: 3px; border-radius: 0 3px 3px 0; background: var(--ant-color-primary); }
.tp-item.generating { background: var(--ant-color-bg-container); border-color: var(--ant-color-primary-border); animation: tp-pulse 1.6s ease-in-out infinite; }
@keyframes tp-pulse { 0%, 100% { box-shadow: 0 0 0 0 var(--ant-color-primary-bg); } 50% { box-shadow: 0 0 0 3px var(--ant-color-primary-bg); } }
.tp-icon { flex-shrink: 0; display: inline-flex; font-size: 14px; }
.tp-info { flex: 1; min-width: 0; }
.tp-name { font-size: 13px; line-height: 1.45; color: var(--ant-color-text-secondary); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.tp-item.active .tp-name { color: var(--ant-color-text); font-weight: 600; }
.tp-dim-count { color: var(--ant-color-success); font-size: 11px; font-weight: 500; }
.tp-cat { display: inline-block; margin-top: 4px; font-size: 11px; line-height: 18px; padding: 0 6px; border-radius: 4px; background: var(--ant-color-fill-secondary); color: var(--ant-color-text-tertiary); }
.tp-retry { flex-shrink: 0; font-size: 11px; }
.tp-add { padding: 8px 12px; border-top: 1px solid var(--ant-color-border-secondary); flex-shrink: 0; }
</style>
