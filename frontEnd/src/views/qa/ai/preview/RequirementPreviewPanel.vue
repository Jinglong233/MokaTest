<template>
  <div class="rp">
    <div class="rp-head">
      <div class="rp-head-main">
        <div class="rp-code">{{ code || '-' }}</div>
        <div class="rp-title" :title="title">{{ title || '-' }}</div>
      </div>
      <Button type="text" size="small" :disabled="!reqId" :title="$t('qa.ai.preview.edit')" @click="goEdit">
        <template #icon><EditOutlined /></template>
        {{ $t('qa.ai.preview.edit') }}
      </Button>
      <Button type="text" size="small" :title="$t('qa.ai.preview.close')" @click="emit('close')">
        <template #icon><CloseOutlined /></template>
      </Button>
    </div>

    <div class="rp-scroll">
      <Spin :spinning="loading">
        <div class="rp-meta">
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.ai.preview.status') }}</span>
            <Tag v-if="status" :color="statusColor">{{ statusText }}</Tag>
            <span v-else>-</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.ai.preview.priority') }}</span>
            <span>{{ priority || '-' }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.requirement.reqType') }}</span>
            <span>{{ reqTypeText }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.requirement.source') }}</span>
            <span>{{ sourceText }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.requirement.module') }}</span>
            <span>{{ moduleText }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.requirement.targetVersion') }}</span>
            <span>{{ detail?.version || '-' }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.requirement.expectReleaseTime') }}</span>
            <span>{{ formatTime(detail?.expectReleaseTime) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.requirement.owner') }}</span>
            <span>{{ lookup.userName(detail?.ownerId) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.requirement.creator') }}</span>
            <span>{{ lookup.userName(detail?.createUserId) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.requirement.participants') }}</span>
            <span>{{ participantsText }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.testCase.createTime') }}</span>
            <span>{{ formatTime(detail?.createTime) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.testCase.updateTime') }}</span>
            <span>{{ formatTime(detail?.updateTime) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.ai.preview.caseCount') }}</span>
            <span>{{ caseTotal }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.requirement.tab.bugs') }}</span>
            <span>{{ bugTotal }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.ai.preview.review') }}</span>
            <span>{{ reviewText }}</span>
          </div>
          <div class="rp-meta-item rp-meta-wide">
            <span class="rp-k">{{ $t('qa.requirement.tags') }}</span>
            <div v-if="tags.length" class="rp-tags">
              <Tag v-for="tag in tags" :key="tag" class="rp-tag">{{ tag }}</Tag>
            </div>
            <span v-else>-</span>
          </div>
        </div>

        <div class="rp-section">
          <div class="rp-section-title">{{ $t('qa.ai.preview.description') }}</div>
          <div v-if="description" class="rp-desc rp-rich" v-html="description"></div>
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
                <span class="rp-case-code">{{ c.caseCode || '-' }}</span>
                <span class="rp-case-name" :title="c.caseName">{{ c.caseName || c.name || '-' }}</span>
                <Tag v-if="c.priority" class="rp-case-tag">{{ c.priority }}</Tag>
                <span v-if="c.lastResult" class="rp-case-result">{{ c.lastResult }}</span>
              </div>
            </div>
            <div v-else class="rp-empty">{{ $t('qa.ai.preview.noCases') }}</div>
          </Spin>
        </div>

        <div class="rp-section">
          <div class="rp-section-title">
            {{ $t('qa.requirement.tab.bugs') }}
            <span class="rp-count">{{ bugTotal }}</span>
          </div>
          <div v-if="relatedBugs.length" class="rp-cases">
            <div v-for="b in relatedBugs" :key="b.id ?? b.bugCode" class="rp-case">
              <span class="rp-case-code">{{ b.bugCode || '-' }}</span>
              <span class="rp-case-name" :title="b.title">{{ b.title || '-' }}</span>
              <Tag v-if="b.severity" class="rp-case-tag">{{ b.severity }}</Tag>
              <span v-if="b.status" class="rp-case-result">{{ b.status }}</span>
            </div>
          </div>
          <div v-else class="rp-empty">{{ $t('qa.requirement.noBugs') }}</div>
        </div>
      </Spin>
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
import { useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { Button, Spin, Tag } from 'antdv-next';
import { CloseOutlined, EditOutlined } from '@ant-design/icons-vue';
import { useProjectStore } from '@/store';
import { getRequirementDetail, getRequirementTraceability, getTestCaseList } from '@/api/MyApi/qa';
import { formatTime, parseIdList, renderRich, splitTags } from './previewUtils';
import { usePreviewLookup } from './usePreviewLookup';

const props = defineProps<{ requirement: any }>();
const emit = defineEmits<{
  close: [];
  generate: [req: any];
  review: [req: any];
}>();

const { t } = useI18n();
const router = useRouter();
const projectStore = useProjectStore();
const lookup = usePreviewLookup(() => projectStore.projectId ?? undefined);

const detail = ref<any>(null);
const trace = ref<any>(null);
const cases = ref<any[]>([]);
const casesLoading = ref(false);
const loading = ref(false);

const reqId = computed(() => Number(props.requirement?.requirementId ?? props.requirement?.id ?? 0));

function goEdit() {
  if (!reqId.value) return;
  router.push({ name: 'RequirementEdit', params: { id: reqId.value } });
}
const code = computed(() => detail.value?.reqCode || props.requirement?.reqCode || props.requirement?.code || '');
const title = computed(() => detail.value?.title || props.requirement?.title || '');
const status = computed(() => detail.value?.status || props.requirement?.status || '');
const priority = computed(() => detail.value?.priority || props.requirement?.priority || '');
const description = computed(() => renderRich(detail.value?.description));
const tags = computed(() => splitTags(detail.value?.tags));

const statusColor = computed(() => ((
  {
    DRAFT: 'default',
    REVIEWING: 'cyan',
    CONFIRMED: 'blue',
    DEVELOPING: 'processing',
    TESTING: 'orange',
    RELEASED: 'green',
    CLOSED: 'default',
  } as Record<string, string>
)[status.value] || 'default'));

const statusText = computed(() => {
  const map: Record<string, string> = {
    DRAFT: 'qa.requirement.status.draft',
    REVIEWING: 'qa.requirement.status.reviewing',
    CONFIRMED: 'qa.requirement.status.confirmed',
    DEVELOPING: 'qa.requirement.status.developing',
    TESTING: 'qa.requirement.status.testing',
    RELEASED: 'qa.requirement.status.released',
    CLOSED: 'qa.requirement.status.closed',
  };
  return map[status.value] ? t(map[status.value]) : status.value;
});

const reqTypeText = computed(() => {
  const map: Record<string, string> = {
    FEATURE: 'qa.requirement.type.feature',
    BUGFIX: 'qa.requirement.type.bugfix',
    OPTIMIZE: 'qa.requirement.type.optimize',
    TECH_DEBT: 'qa.requirement.type.techDebt',
  };
  return map[detail.value?.reqType] ? t(map[detail.value.reqType]) : detail.value?.reqType || '-';
});

const sourceText = computed(() => {
  const map: Record<string, string> = {
    CLIENT: 'qa.requirement.source.client',
    INTERNAL: 'qa.requirement.source.internal',
    COMPETITOR: 'qa.requirement.source.competitor',
    ONLINE: 'qa.requirement.source.online',
  };
  return map[detail.value?.source] ? t(map[detail.value.source]) : detail.value?.source || '-';
});

const moduleText = computed(() => lookup.moduleName(detail.value?.moduleId));
const participantsText = computed(() => {
  const ids = parseIdList(detail.value?.participants);
  return ids.length ? ids.map((id) => lookup.userName(id)).join('、') : '-';
});

const caseTotal = computed(() => Number(
  trace.value?.caseCount ?? detail.value?.caseCount ?? props.requirement?.caseCount ?? cases.value.length,
) || 0);
const relatedBugs = computed(() => {
  const map = new Map<any, any>();
  for (const c of cases.value) {
    for (const b of Array.isArray(c?.bugs) ? c.bugs : []) {
      if (b?.id != null) map.set(b.id, b);
    }
  }
  for (const b of Array.isArray(trace.value?.directBugs) ? trace.value.directBugs : []) {
    if (b?.id != null) map.set(b.id, b);
  }
  return Array.from(map.values());
});
const bugTotal = computed(() => Number(trace.value?.bugCount ?? relatedBugs.value.length) || 0);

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
  loading.value = true;
  detail.value = null;
  trace.value = null;
  cases.value = [];
  const detailPromise = getRequirementDetail(id)
    .then((res: any) => { detail.value = res?.data || null; })
    .catch(() => {});
  casesLoading.value = true;
  const tracePromise = getRequirementTraceability(id)
    .then((res: any) => {
      const data = res?.data || null;
      trace.value = data;
      cases.value = Array.isArray(data?.testCases) ? data.testCases : [];
    })
    .catch(async () => {
      try {
        const res: any = await getTestCaseList(projectStore.projectId!, undefined, undefined, id, undefined, undefined, 1, 20);
        cases.value = res?.data?.records || [];
      } catch { /* 详情加载失败时保留卡片基础信息 */ }
    });
  await Promise.all([detailPromise, tracePromise, lookup.load()]);
  casesLoading.value = false;
  loading.value = false;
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
.rp-title { margin-top: 2px; font-size: 15px; font-weight: 600; line-height: 1.4; word-break: break-word; }
.rp-scroll { flex: 1; min-height: 0; overflow: auto; padding: 16px; }
.rp-meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
  padding: 12px;
  border-radius: 8px;
  background: var(--ant-color-fill-tertiary);
}
.rp-meta-item { display: flex; align-items: flex-start; gap: 8px; min-width: 0; font-size: 13px; line-height: 1.5; }
.rp-meta-item > span:last-child { min-width: 0; word-break: break-word; }
.rp-meta-wide { grid-column: 1 / -1; }
.rp-k { flex-shrink: 0; font-size: 12px; color: var(--ant-color-text-tertiary); }
.rp-tags { display: flex; flex-wrap: wrap; gap: 4px; min-width: 0; }
.rp-tag { margin-inline-end: 0; }
.rp-section { margin-top: 16px; }
.rp-section-title { font-size: 13px; font-weight: 600; display: flex; align-items: center; gap: 6px; }
.rp-count { font-size: 12px; font-weight: 400; color: var(--ant-color-text-tertiary); }
.rp-desc { margin-top: 8px; font-size: 13px; line-height: 1.7; color: var(--ant-color-text-secondary); white-space: pre-wrap; word-break: break-word; }
.rp-rich :deep(p) { margin: 0 0 6px; }
.rp-rich :deep(p:last-child) { margin-bottom: 0; }
.rp-rich :deep(ul), .rp-rich :deep(ol) { padding-left: 20px; margin: 4px 0; }
.rp-rich :deep(img) { max-width: 100%; height: auto; border-radius: 4px; }
.rp-empty { margin-top: 8px; font-size: 12px; color: var(--ant-color-text-tertiary); }
.rp-cases { margin-top: 8px; display: flex; flex-direction: column; }
.rp-case { display: flex; align-items: center; gap: 8px; padding: 7px 4px; min-width: 0; }
.rp-case + .rp-case { border-top: 1px solid var(--ant-color-split); }
.rp-case-code { flex-shrink: 0; font-size: 12px; font-weight: 600; color: var(--ant-color-primary); }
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
