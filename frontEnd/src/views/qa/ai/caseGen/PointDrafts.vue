<template>
  <div class="point-drafts">
    <div class="pd-header">
      <span class="pd-title">{{ tpTitle || $t('qa.ai.caseGen.selectPoint') }}</span>
      <span class="pd-summary">{{ $t('qa.ai.caseGen.pendingCount', { count: drafts.length }) }}</span>
    </div>
    <div v-if="streamingDrafts.length" class="pd-streaming">
      <div v-for="(d, i) in streamingDrafts" :key="'s'+i" class="stream-item">
        <div v-if="streamDimTitle(d)" class="stream-dim">{{ $t('qa.ai.caseGen.fromDimension', { title: streamDimTitle(d) }) }}</div>
        <CaseDraftCard :draft="d" mode="streaming" />
      </div>
    </div>
    <div class="pd-scroll">
      <div v-if="drafts.length" class="pd-list">
        <div v-for="(d, i) in drafts" :key="d.draftId || i" class="pd-item">
          <span v-if="d._round" class="round-badge">R{{ d._round }}</span>
          <CaseDraftCard
            :draft="d"
            mode="adopt"
            @adopt-single="$emit('adopt-single', d)"
            @delete="$emit('delete', d)"
            @edited="$emit('edited', d)"
          />
        </div>
      </div>
      <div v-else-if="!streamingDrafts.length && !adoptedDrafts.length" class="pd-empty">
        {{ tpTitle ? $t('qa.ai.caseGen.draftsHere') : $t('qa.ai.caseGen.selectPointLeft') }}
      </div>
    </div>
    <div v-if="adoptedDrafts.length" class="pd-adopted">
      <div class="pd-adopted-header" @click="adoptedCollapsed = !adoptedCollapsed">
        <IconCheckCircle style="color: var(--ant-color-success); font-size: 12px" />
        <span class="pd-adopted-title">{{ $t('qa.ai.common.adopted') }}</span>
        <span class="pd-adopted-count">{{ $t('qa.ai.common.items', { count: adoptedDrafts.length }) }}</span>
        <span class="pd-adopted-toggle">{{ adoptedCollapsed ? $t('qa.ai.common.expand') : $t('qa.ai.common.collapse') }}</span>
      </div>
      <div v-show="!adoptedCollapsed" class="pd-adopted-list">
        <div v-for="(d, i) in adoptedDrafts" :key="'a'+i" class="pd-adopted-item">
          <IconCheckCircle style="color: var(--ant-color-success); font-size: 10px; flex-shrink: 0" />
          <span class="pd-adopted-name">{{ d.caseName }}</span>
          <span v-if="d._caseCode" class="pd-adopted-code">{{ d._caseCode }}</span>
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'PointDrafts' };
</script>

<script setup lang="ts">
import { ref } from 'vue';
import { IconCheckCircle } from '@/ui/icons';
import CaseDraftCard from '../cards/CaseDraftCard.vue';

const props = withDefaults(defineProps<{
  drafts: any[];
  adoptedDrafts?: any[];
  streamingDrafts: any[];
  tpTitle?: string;
  adopting?: boolean;
  dimensions?: any[];
}>(), {
  adoptedDrafts: () => [] as any[],
  dimensions: () => [] as any[],
});
defineEmits(['adopt-single', 'delete', 'edited']);

const adoptedCollapsed = ref(true);

// streaming 草稿标注来源维度名（coverPoints[0] → dimensions 查 title）
function streamDimTitle(draft: any): string {
  const tpId = (draft.coverPoints || [])[0];
  if (!tpId) return '';
  return props.dimensions.find((d: any) => d.id === tpId)?.title || '';
}
</script>

<style scoped>
.point-drafts { display: flex; flex-direction: column; height: 100%; min-height: 0; background: var(--ant-color-fill-quaternary); }
.pd-header { display: flex; align-items: center; gap: 10px; padding: 14px 18px; background: var(--ant-color-bg-container); border-bottom: 1px solid var(--ant-color-border-secondary); flex-shrink: 0; }
.pd-title { font-size: 15px; font-weight: 600; color: var(--ant-color-text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pd-summary { flex-shrink: 0; font-size: 12px; line-height: 20px; padding: 0 8px; border-radius: 10px; background: var(--ant-color-primary-bg); color: var(--ant-color-primary); font-weight: 500; }
.pd-streaming { padding: 12px 16px; background: var(--ant-color-primary-bg); border-bottom: 1px solid var(--ant-color-primary-border); flex-shrink: 0; max-height: 30%; overflow-y: auto; }
.stream-item { animation: stream-in 0.35s ease; margin-bottom: 8px; }
.stream-item:last-child { margin-bottom: 0; }
.stream-dim { display: inline-block; font-size: 11px; line-height: 18px; padding: 0 6px; border-radius: 4px; background: var(--ant-color-bg-container); color: var(--ant-color-primary); margin: 0 0 6px; }
@keyframes stream-in { from { opacity: 0; transform: translateY(8px); } to { opacity: 1; transform: none; } }
.pd-scroll { flex: 1; min-height: 0; overflow: auto; }
.pd-list { padding: 14px 16px; display: flex; flex-direction: column; gap: 12px; }
.pd-list .cdc { margin-bottom: 0; }
.pd-item { position: relative; }
.round-badge { position: absolute; top: 10px; right: 12px; z-index: 1; font-size: 10px; font-weight: 600; color: var(--ant-color-primary); background: var(--ant-color-primary-bg); border: 1px solid var(--ant-color-primary-border); border-radius: 8px; padding: 0 6px; line-height: 16px; }
.pd-empty { text-align: center; color: var(--ant-color-text-tertiary); padding: 64px 0; font-size: 13px; }
.pd-adopted { border-top: 1px solid var(--ant-color-border-secondary); background: var(--ant-color-bg-container); padding: 10px 16px; flex-shrink: 0; }
.pd-adopted-header { display: flex; align-items: center; gap: 6px; cursor: pointer; font-size: 12px; color: var(--ant-color-text-secondary); }
.pd-adopted-title { font-weight: 600; }
.pd-adopted-count { color: var(--ant-color-text-tertiary); font-size: 11px; }
.pd-adopted-toggle { margin-left: auto; font-size: 11px; color: var(--ant-color-primary); }
.pd-adopted-list { display: flex; flex-direction: column; gap: 4px; margin-top: 8px; }
.pd-adopted-item { display: flex; align-items: center; gap: 6px; padding: 4px 0; font-size: 12px; }
.pd-adopted-name { color: var(--ant-color-text-secondary); flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pd-adopted-code { font-size: 11px; color: var(--ant-color-success); flex-shrink: 0; }
</style>
