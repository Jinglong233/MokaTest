<template>
  <div class="rp">
    <div class="rp-head">
      <div class="rp-head-main">
        <div class="rp-code">{{ code || '-' }}</div>
        <div class="rp-title" :title="title">{{ title || '-' }}</div>
      </div>
      <Button type="text" size="small" :disabled="!caseId" :title="$t('qa.ai.preview.edit')" @click="goEdit">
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
            <span class="rp-k">{{ $t('qa.testCase.status') }}</span>
            <Tag v-if="status" :color="statusColor">{{ statusText }}</Tag>
            <span v-else>-</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.testCase.priority') }}</span>
            <span>{{ detail?.priority || '-' }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.testCase.type') }}</span>
            <span>{{ caseTypeText }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.testCase.module') }}</span>
            <span>{{ detail?.moduleName || '-' }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.testCase.lastResult') }}</span>
            <span>{{ lastResultText }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.testCase.lastExecuteTime') }}</span>
            <span>{{ formatTime(detail?.lastExecuteTime) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.testCase.createUser') }}</span>
            <span>{{ detail?.createUserName || '-' }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.testCase.updateUser') }}</span>
            <span>{{ detail?.updateUserName || '-' }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.testCase.createTime') }}</span>
            <span>{{ formatTime(detail?.createTime) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.testCase.updateTime') }}</span>
            <span>{{ formatTime(detail?.updateTime) }}</span>
          </div>
          <div class="rp-meta-item rp-meta-wide">
            <span class="rp-k">{{ $t('qa.testCase.tags') }}</span>
            <div v-if="tags.length" class="rp-tags">
              <Tag v-for="tag in tags" :key="tag" class="rp-tag">{{ tag }}</Tag>
            </div>
            <span v-else>-</span>
          </div>
        </div>

        <div class="rp-section">
          <div class="rp-section-title">{{ $t('qa.testCase.preCondition') }}</div>
          <div v-if="preCondition" class="rp-desc rp-rich" v-html="preCondition"></div>
          <div v-else class="rp-empty">{{ $t('qa.testCase.none') }}</div>
        </div>

        <div class="rp-section">
          <div class="rp-section-title">
            {{ $t('qa.testCase.steps') }}
            <span class="rp-count">{{ steps.length }}</span>
          </div>
          <div v-if="steps.length" class="rp-steps">
            <div v-for="(step, idx) in steps" :key="idx" class="rp-step">
              <div class="rp-step-no">{{ idx + 1 }}</div>
              <div class="rp-step-body">
                <div class="rp-rich" v-html="renderStep(step?.step)"></div>
                <div class="rp-step-expected-label">{{ $t('qa.testCase.expected') }}</div>
                <div class="rp-rich" v-html="renderStep(step?.expected)"></div>
              </div>
            </div>
          </div>
          <div v-else class="rp-empty">{{ $t('qa.testCase.noSteps') }}</div>
        </div>
      </Spin>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'CasePreviewPanel' };
</script>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { Button, Spin, Tag } from 'antdv-next';
import { CloseOutlined, EditOutlined } from '@ant-design/icons-vue';
import { getTestCaseDetail } from '@/api/MyApi/qa';
import { parseJsonArray } from '@/utils/qa';
import { formatTime, renderRich, splitTags } from './previewUtils';

const props = defineProps<{ testCase: any }>();
const emit = defineEmits<{ close: [] }>();

const { t } = useI18n();
const router = useRouter();
const detail = ref<any>(null);
const loading = ref(false);

const caseId = computed(() => Number(props.testCase?.id ?? props.testCase?.caseId ?? 0));

function goEdit() {
  if (!caseId.value) return;
  router.push({ name: 'TestCaseEdit', params: { id: caseId.value } });
}
const code = computed(() => detail.value?.caseCode || props.testCase?.caseCode || props.testCase?.code || '');
const title = computed(() => detail.value?.caseName || props.testCase?.caseName || props.testCase?.name || '');
const status = computed(() => detail.value?.status || props.testCase?.status || '');
const preCondition = computed(() => renderRich(detail.value?.preCondition));
const tags = computed(() => splitTags(detail.value?.tags));
const steps = computed(() => parseJsonArray<any>(detail.value?.testSteps));

const statusColor = computed(() => ((
  {
    DRAFT: 'default',
    REVIEWING: 'cyan',
    REVIEWED: 'green',
    DEPRECATED: 'default',
  } as Record<string, string>
)[status.value] || 'default'));

const statusText = computed(() => {
  const map: Record<string, string> = {
    DRAFT: 'qa.testCase.status.draft',
    REVIEWING: 'qa.testCase.status.reviewing',
    REVIEWED: 'qa.testCase.status.reviewed',
    DEPRECATED: 'qa.testCase.status.deprecated',
  };
  return map[status.value] ? t(map[status.value]) : status.value || '-';
});

const caseTypeText = computed(() => {
  const type = detail.value?.caseType;
  const map: Record<string, string> = {
    FUNCTION: 'qa.requirement.caseType.function',
    API: 'qa.requirement.caseType.api',
    PERFORMANCE: 'qa.requirement.caseType.performance',
    COMPATIBILITY: 'qa.requirement.caseType.compatibility',
    SMOKE: 'qa.requirement.caseType.smoke',
  };
  return map[type] ? t(map[type]) : type || '-';
});

const lastResultText = computed(() => {
  const result = detail.value?.lastResult;
  const map: Record<string, string> = {
    PASS: 'qa.testCase.result.pass',
    FAIL: 'qa.testCase.result.fail',
    BLOCK: 'qa.testCase.result.block',
    NA: 'qa.testCase.result.na',
  };
  return map[String(result || '').toUpperCase()] ? t(map[String(result).toUpperCase()]) : result || '-';
});

function renderStep(value: any): string {
  const rendered = renderRich(value);
  return rendered || '<span>-</span>';
}

async function load() {
  const id = caseId.value;
  if (!id) return;
  loading.value = true;
  detail.value = null;
  try {
    const res: any = await getTestCaseDetail(id);
    detail.value = res?.data || null;
  } catch { /* 详情加载失败时保留卡片基础信息 */ } finally {
    loading.value = false;
  }
}

watch(caseId, () => { load(); }, { immediate: true });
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
.rp-steps { margin-top: 8px; display: flex; flex-direction: column; gap: 8px; }
.rp-step { display: flex; gap: 10px; padding: 10px; border-radius: 6px; background: var(--ant-color-fill-tertiary); }
.rp-step-no {
  width: 22px;
  height: 22px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 600;
  color: var(--ant-color-primary);
  background: var(--ant-color-bg-container);
  border-radius: 50%;
}
.rp-step-body { flex: 1; min-width: 0; font-size: 13px; line-height: 1.6; word-break: break-word; }
.rp-step-expected-label { margin-top: 6px; font-size: 12px; color: var(--ant-color-text-tertiary); }
</style>
