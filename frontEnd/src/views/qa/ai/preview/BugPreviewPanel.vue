<template>
  <div class="rp">
    <div class="rp-head">
      <div class="rp-head-main">
        <div class="rp-code">{{ code || '-' }}</div>
        <div class="rp-title" :title="title">{{ title || '-' }}</div>
      </div>
      <Button type="text" size="small" :disabled="!bugId" :title="$t('qa.ai.preview.edit')" @click="goEdit">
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
            <span class="rp-k">{{ $t('qa.bug.status') }}</span>
            <Tag v-if="status" :color="statusColor">{{ statusText }}</Tag>
            <span v-else>-</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.severity') }}</span>
            <span>{{ severityText }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.priority') }}</span>
            <span>{{ detail?.priority || '-' }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.belongModule') }}</span>
            <span>{{ lookup.moduleName(detail?.moduleId) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.environment') }}</span>
            <span>{{ environmentText }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.reproduceRate') }}</span>
            <span>{{ reproduceRateText }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.foundVersion') }}</span>
            <span>{{ detail?.foundVersion || '-' }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.fixedVersion') }}</span>
            <span>{{ detail?.fixedVersion || '-' }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.deadline') }}</span>
            <span>{{ formatTime(detail?.deadline) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.reporter') }}</span>
            <span>{{ lookup.userName(detail?.reporterId) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.assignee') }}</span>
            <span>{{ lookup.userName(detail?.assigneeId) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.closeReason') }}</span>
            <span>{{ closeReasonText }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.createUser') }}</span>
            <span>{{ lookup.userName(detail?.createUserId) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.updateUser') }}</span>
            <span>{{ lookup.userName(detail?.updateUserId) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.createTime') }}</span>
            <span>{{ formatTime(detail?.createTime) }}</span>
          </div>
          <div class="rp-meta-item">
            <span class="rp-k">{{ $t('qa.bug.updateTime') }}</span>
            <span>{{ formatTime(detail?.updateTime) }}</span>
          </div>
          <div class="rp-meta-item rp-meta-wide">
            <span class="rp-k">{{ $t('qa.bug.tags') }}</span>
            <div v-if="tags.length" class="rp-tags">
              <Tag v-for="tag in tags" :key="tag" class="rp-tag">{{ tag }}</Tag>
            </div>
            <span v-else>-</span>
          </div>
        </div>

        <div class="rp-section">
          <div class="rp-section-title">{{ $t('qa.bug.description') }}</div>
          <div v-if="description" class="rp-desc rp-rich" v-html="description"></div>
          <div v-else class="rp-empty">{{ $t('qa.bug.noDescription') }}</div>
        </div>

        <div class="rp-section">
          <div class="rp-section-title">{{ $t('qa.bug.reproduce') }}</div>
          <div v-if="reproduceSteps" class="rp-desc rp-rich" v-html="reproduceSteps"></div>
          <div v-else class="rp-empty">{{ $t('qa.bug.noSteps') }}</div>
        </div>

        <div class="rp-section">
          <div class="rp-section-title">
            {{ $t('qa.bug.linkCase') }}
            <span class="rp-count">{{ linkedCases.length }}</span>
          </div>
          <div v-if="linkedCases.length" class="rp-cases">
            <div v-for="c in linkedCases" :key="c.id ?? c.caseCode" class="rp-case">
              <span class="rp-case-code">{{ c.caseCode || '-' }}</span>
              <span class="rp-case-name" :title="c.caseName">{{ c.caseName || '-' }}</span>
              <Tag v-if="c.priority" class="rp-case-tag">{{ c.priority }}</Tag>
              <span v-if="c.lastResult" class="rp-case-result">{{ c.lastResult }}</span>
            </div>
          </div>
          <div v-else class="rp-empty">{{ $t('qa.bug.noLinkedCases') }}</div>
        </div>
      </Spin>
    </div>
  </div>
</template>

<script lang="ts">
export default { name: 'BugPreviewPanel' };
</script>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { Button, Spin, Tag } from 'antdv-next';
import { CloseOutlined, EditOutlined } from '@ant-design/icons-vue';
import { useProjectStore } from '@/store';
import { getBugDetail, getBugLinkedCases } from '@/api/MyApi/qa';
import { formatTime, renderRich, splitTags } from './previewUtils';
import { usePreviewLookup } from './usePreviewLookup';

const props = defineProps<{ bug: any }>();
const emit = defineEmits<{ close: [] }>();

const { t } = useI18n();
const router = useRouter();
const projectStore = useProjectStore();
const lookup = usePreviewLookup(() => projectStore.projectId ?? undefined);

const detail = ref<any>(null);
const linkedCases = ref<any[]>([]);
const loading = ref(false);

const bugId = computed(() => Number(props.bug?.id ?? props.bug?.bugId ?? 0));

function goEdit() {
  if (!bugId.value) return;
  router.push({ name: 'BugEdit', params: { id: bugId.value } });
}
const code = computed(() => detail.value?.bugCode || props.bug?.bugCode || props.bug?.code || '');
const title = computed(() => detail.value?.title || props.bug?.title || props.bug?.name || '');
const status = computed(() => detail.value?.status || props.bug?.status || '');
const description = computed(() => renderRich(detail.value?.description));
const reproduceSteps = computed(() => renderRich(detail.value?.reproduceSteps));
const tags = computed(() => splitTags(detail.value?.tags));

const statusColor = computed(() => ((
  {
    NEW: 'red',
    CONFIRMED: 'orange',
    FIXING: 'gold',
    FIXED: 'blue',
    VERIFIED: 'cyan',
    CLOSED: 'default',
    REJECTED: 'default',
  } as Record<string, string>
)[status.value] || 'default'));

const statusText = computed(() => {
  const map: Record<string, string> = {
    NEW: 'qa.bug.status.new',
    CONFIRMED: 'qa.bug.status.confirmed',
    FIXING: 'qa.bug.status.fixing',
    FIXED: 'qa.bug.status.fixed',
    VERIFIED: 'qa.bug.status.verified',
    CLOSED: 'qa.bug.status.closed',
    REJECTED: 'qa.bug.status.rejected',
  };
  return map[status.value] ? t(map[status.value]) : status.value || '-';
});

const severityText = computed(() => {
  const map: Record<string, string> = {
    FATAL: 'qa.bug.severity.fatal',
    SERIOUS: 'qa.bug.severity.serious',
    NORMAL: 'qa.bug.severity.normal',
    TIPS: 'qa.bug.severity.tips',
  };
  const severity = detail.value?.severity;
  return map[severity] ? t(map[severity]) : severity || '-';
});

const environmentText = computed(() => {
  const map: Record<string, string> = {
    TEST: 'qa.bug.env.test',
    STAGING: 'qa.bug.env.staging',
    PROD: 'qa.bug.env.prod',
  };
  const env = detail.value?.environment;
  return map[env] ? t(map[env]) : env || '-';
});

const reproduceRateText = computed(() => {
  const map: Record<string, string> = {
    ALWAYS: 'qa.bug.rate.always',
    OFTEN: 'qa.bug.rate.often',
    SOMETIMES: 'qa.bug.rate.sometimes',
    RARE: 'qa.bug.rate.rare',
  };
  const rate = detail.value?.reproduceRate;
  return map[rate] ? t(map[rate]) : rate || '-';
});

const closeReasonText = computed(() => {
  const map: Record<string, string> = {
    FIXED: 'qa.bug.status.fixed',
    DUPLICATE: 'qa.bug.closeReason.duplicate',
    NOT_BUG: 'qa.bug.closeReason.notBug',
    CANNOT_REPRODUCE: 'qa.bug.closeReason.cannotReproduce',
    WONT_FIX: 'qa.bug.closeReason.wontFix',
  };
  const reason = detail.value?.closeReason;
  return map[reason] ? t(map[reason]) : reason || '-';
});

async function load() {
  const id = bugId.value;
  if (!id) return;
  loading.value = true;
  detail.value = null;
  linkedCases.value = [];
  const detailPromise = getBugDetail(id)
    .then((res: any) => { detail.value = res?.data || null; })
    .catch(() => {});
  const casesPromise = getBugLinkedCases(id)
    .then((res: any) => { linkedCases.value = Array.isArray(res?.data) ? res.data : []; })
    .catch(() => {});
  await Promise.all([detailPromise, casesPromise, lookup.load()]);
  loading.value = false;
}

watch(bugId, () => { load(); }, { immediate: true });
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
</style>
