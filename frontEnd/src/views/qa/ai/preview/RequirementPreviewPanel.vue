<template>
  <div class="rp">
    <div class="rp-head">
      <div class="rp-head-main">
        <div class="rp-code">{{ requirement?.reqCode || '-' }}</div>
        <div class="rp-title" :title="requirement?.title">{{ requirement?.title }}</div>
      </div>
      <Button type="text" size="small" :title="$t('qa.ai.preview.close')" @click="emit('close')">
        <template #icon><CloseOutlined /></template>
      </Button>
    </div>

    <div class="rp-scroll">
      <div class="rp-meta">
        <div class="rp-meta-item">
          <span class="rp-k">{{ $t('qa.ai.preview.status') }}</span>
          <Tag v-if="status">{{ status }}</Tag>
          <span v-else>-</span>
        </div>
        <div class="rp-meta-item">
          <span class="rp-k">{{ $t('qa.ai.preview.priority') }}</span>
          <span>{{ priority || '-' }}</span>
        </div>
        <div class="rp-meta-item">
          <span class="rp-k">{{ $t('qa.ai.preview.caseCount') }}</span>
          <span>{{ caseTotal }}</span>
        </div>
        <div class="rp-meta-item">
          <span class="rp-k">{{ $t('qa.ai.preview.review') }}</span>
          <span>{{ reviewText }}</span>
        </div>
      </div>

      <div class="rp-section">
        <div class="rp-section-title">{{ $t('qa.ai.preview.description') }}</div>
        <div v-if="description" class="rp-desc">{{ description }}</div>
        <div v-else class="rp-empty">{{ $t('qa.ai.preview.noDescription') }}</div>
      </div>

      <div class="rp-section">
        <div class="rp-section-title">
          {{ $t('qa.ai.preview.cases') }}
          <span class="rp-count">{{ caseTotal }}</span>
        </div>
        <Spin :spinning="casesLoading">
          <div v-if="cases.length" class="rp-cases">
            <div v-for="c in cases" :key="c.id ?? c.caseCode" class="rp-case">
              <span class="rp-case-name" :title="c.caseName">{{ c.caseName || c.name }}</span>
              <Tag v-if="c.priority" class="rp-case-tag">{{ c.priority }}</Tag>
              <span v-if="c.lastResult" class="rp-case-result">{{ c.lastResult }}</span>
            </div>
          </div>
          <div v-else class="rp-empty">{{ $t('qa.ai.preview.noCases') }}</div>
        </Spin>
      </div>
    </div>

    <div class="rp-footer">
      <Button @click="emit('review', requirement)">{{ $t('qa.ai.preview.startReview') }}</Button>
      <Button type="primary" @click="emit('generate', requirement)">{{ $t('qa.ai.preview.generate') }}</Button>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'RequirementPreviewPanel' };
</script>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { Button, Spin, Tag } from 'antdv-next';
import { CloseOutlined } from '@ant-design/icons-vue';
import { useProjectStore } from '@/store';
import { getRequirementDetail, getTestCaseList } from '@/api/MyApi/qa';

const props = defineProps<{ requirement: any }>();
const emit = defineEmits<{
  close: [];
  generate: [req: any];
  review: [req: any];
}>();

const { t } = useI18n();
const projectStore = useProjectStore();
const detail = ref<any>(null);
const cases = ref<any[]>([]);
const casesLoading = ref(false);

const reqId = computed(() => Number(props.requirement?.requirementId ?? props.requirement?.id ?? 0));
const status = computed(() => detail.value?.status || props.requirement?.status || '');
const priority = computed(() => detail.value?.priority || props.requirement?.priority || '');
const description = computed(() => detail.value?.description || '');
const caseTotal = computed(() => Number(detail.value?.caseCount ?? props.requirement?.caseCount ?? cases.value.length) || 0);
const reviewScore = computed(() => {
  const score = detail.value?.aiReviewScore ?? props.requirement?.lastScore;
  return score == null ? null : Number(score);
});
const reviewText = computed(() => (reviewScore.value == null
  ? t('qa.ai.preview.notReviewed')
  : t('qa.ai.preview.reviewScore', { score: reviewScore.value })));

async function load() {
  const id = reqId.value;
  if (!id) return;
  detail.value = null;
  cases.value = [];
  try {
    const res: any = await getRequirementDetail(id);
    detail.value = res?.data || null;
  } catch { /* 预览详情加载失败时退回卡片数据 */ }
  casesLoading.value = true;
  try {
    const res: any = await getTestCaseList(projectStore.projectId!, undefined, undefined, id, undefined, undefined, 1, 20);
    cases.value = res?.data?.records || [];
  } catch { /* ignore */ } finally {
    casesLoading.value = false;
  }
}

watch(reqId, () => { load(); }, { immediate: true });
</script>

<style scoped>
.rp { height: 100%; display: flex; flex-direction: column; background: var(--ant-color-bg-container); }
.rp-head {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 12px 12px 10px 16px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  flex-shrink: 0;
}
.rp-head-main { flex: 1; min-width: 0; }
.rp-code { font-size: 12px; font-weight: 600; color: var(--ant-color-primary); }
.rp-title { margin-top: 2px; font-size: 15px; font-weight: 600; line-height: 1.4; }
.rp-scroll { flex: 1; min-height: 0; overflow: auto; padding: 16px; }
.rp-meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
  padding: 12px;
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary);
}
.rp-meta-item { display: flex; align-items: center; gap: 8px; min-width: 0; font-size: 13px; }
.rp-k { flex-shrink: 0; font-size: 12px; color: var(--ant-color-text-tertiary); }
.rp-section { margin-top: 16px; }
.rp-section-title { font-size: 13px; font-weight: 600; display: flex; align-items: center; gap: 6px; }
.rp-count { font-size: 12px; font-weight: 400; color: var(--ant-color-text-tertiary); }
.rp-desc { margin-top: 8px; font-size: 13px; line-height: 1.7; color: var(--ant-color-text-secondary); white-space: pre-wrap; word-break: break-word; }
.rp-empty { margin-top: 8px; font-size: 12px; color: var(--ant-color-text-tertiary); }
.rp-cases { margin-top: 8px; display: flex; flex-direction: column; }
.rp-case { display: flex; align-items: center; gap: 8px; padding: 7px 4px; min-width: 0; }
.rp-case + .rp-case { border-top: 1px solid var(--ant-color-split); }
.rp-case-name { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; }
.rp-case-tag { flex-shrink: 0; margin-inline-end: 0; }
.rp-case-result { flex-shrink: 0; font-size: 12px; color: var(--ant-color-text-tertiary); }
.rp-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding: 12px 16px;
  border-top: 1px solid var(--ant-color-border-secondary);
  flex-shrink: 0;
}
</style>
