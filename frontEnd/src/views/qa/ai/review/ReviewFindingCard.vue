<template>
  <div class="finding-card" :class="`sev-${finding.severity || 'MAJOR'}`">
    <div class="finding-head">
      <Space wrap :size="[6, 6]">
        <Tag :color="severityColor(finding.severity)">{{ severityText(finding.severity) }}</Tag>
        <Tag v-if="finding.category">{{ finding.category }}</Tag>
        <Tag>{{ fieldText(finding.field) }}</Tag>
        <Tag :color="suggestionColor(finding.suggestionType)">{{ suggestionText(finding.suggestionType) }}</Tag>
        <Tag v-if="roundTag" :color="roundTag.color">{{ roundTag.label }}</Tag>
        <Tag :color="findingStatusColor(finding.status)">{{ findingStatusText(finding.status) }}</Tag>
      </Space>
    </div>

    <div v-if="finding.quote" class="finding-quote" @click="$emit('locate', finding)">
      “{{ finding.quote }}”
    </div>

    <div class="finding-block">
      <div class="finding-label">{{ $t('qa.ai.review.finding.issueLabel') }}</div>
      <div class="finding-text">{{ finding.description }}</div>
    </div>

    <div v-if="finding.risk" class="finding-block">
      <div class="finding-label">{{ $t('qa.ai.review.finding.riskLabel') }}</div>
      <div class="finding-text">{{ finding.risk }}</div>
    </div>

    <div v-if="isRewrite && finding.suggestedText" class="finding-block">
      <div class="finding-label-row">
        <span class="finding-label">{{ $t('qa.ai.review.finding.suggestionLabel') }}</span>
        <Button type="text" size="small" @click="copyText(finding.suggestedText)">
          <template #icon><IconCopy /></template>
          {{ $t('qa.ai.review.finding.copy') }}
        </Button>
      </div>
      <pre class="finding-suggested">{{ finding.suggestedText }}</pre>
    </div>

    <div v-if="!isRewrite && finding.question" class="finding-block">
      <div class="finding-label">{{ $t('qa.ai.review.finding.questionLabel') }}</div>
      <div class="finding-text">{{ finding.question }}</div>
    </div>

    <div v-if="!isRewrite && finding.confirmAnswer && finding.status !== 'OPEN'" class="finding-answer">
      <span class="finding-label">{{ $t('qa.ai.review.finding.answerLabel') }}</span>
      <span>{{ finding.confirmAnswer }}</span>
    </div>
    <div v-if="isRewrite && finding.confirmAnswer" class="finding-answer">
      <span class="finding-label">{{ $t('qa.ai.review.finding.answerLabel') }}</span>
      <span>{{ finding.confirmAnswer }}</span>
    </div>

    <div v-if="finding.sourceRefs?.length" class="finding-refs">
      <span class="finding-label">{{ $t('qa.ai.review.finding.refsLabel') }}</span>
      <Space wrap :size="[4, 4]">
        <Tag v-for="ref in finding.sourceRefs" :key="ref">{{ ref }}</Tag>
      </Space>
    </div>

    <div v-if="!isRewrite && !readonly" class="finding-confirm-input">
      <TextArea
        v-model:value="draftAnswer"
        :placeholder="$t('qa.ai.review.finding.confirmPlaceholder')"
        :auto-size="{ minRows: 2, maxRows: 4 }"
        :disabled="handling"
      />
    </div>

    <div v-if="!readonly" class="finding-actions">
      <Space wrap :size="[6, 6]">
        <template v-if="isRewrite">
          <Button
            type="primary"
            size="small"
            :loading="handling && actingAction === 'adopt'"
            :disabled="disabled"
            @click="act('adopt', () => $emit('adopt', finding))"
          >
            {{ $t('qa.ai.review.finding.adopt') }}
          </Button>
        </template>
        <template v-else>
          <Button
            size="small"
            :loading="handling && actingAction === 'pending'"
            :disabled="disabled"
            @click="act('pending', () => $emit('save-finding', finding, 'PENDING_CONFIRM', draftAnswer))"
          >
            {{ $t('qa.ai.review.finding.pendingConfirm') }}
          </Button>
        </template>
        <Button
          v-if="finding.status !== 'RESOLVED'"
          size="small"
          :loading="handling && actingAction === 'resolve'"
          :disabled="disabled"
          @click="act('resolve', () => $emit('save-finding', finding, 'RESOLVED', isRewrite ? existingAnswer() : draftAnswer))"
        >
          {{ $t('qa.ai.review.finding.resolve') }}
        </Button>
        <Button
          v-if="finding.status !== 'IGNORED'"
          size="small"
          :loading="handling && actingAction === 'ignore'"
          :disabled="disabled"
          @click="act('ignore', () => $emit('save-finding', finding, 'IGNORED', existingAnswer()))"
        >
          {{ $t('qa.ai.review.finding.ignore') }}
        </Button>
        <Button
          v-if="finding.status !== 'OPEN'"
          size="small"
          :loading="handling && actingAction === 'reopen'"
          :disabled="disabled"
          @click="act('reopen', () => $emit('save-finding', finding, 'OPEN'))"
        >
          {{ $t('qa.ai.review.finding.reopen') }}
        </Button>
      </Space>
    </div>

    <div v-if="finding.handledTime && finding.status !== 'OPEN'" class="finding-handled">
      {{ $t('qa.ai.review.finding.handledAt', { time: finding.handledTime }) }}
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { App, Button, Space, Tag, TextArea } from 'antdv-next';
import { IconCopy } from '@/ui/icons';
import type { RequirementReviewFinding, RequirementReviewFindingStatus } from '@/api/MyApi/aiRequirementReview';
import {
  severityColor,
  severityText,
  suggestionColor,
  suggestionText,
  fieldText,
  findingStatusColor,
  findingStatusText,
} from './constants';

const props = defineProps<{
  finding: RequirementReviewFinding;
  handling?: boolean;
  disabled?: boolean;
  readonly?: boolean;
  roundTag?: { label: string; color: string } | null;
}>();

const emit = defineEmits<{
  locate: [finding: RequirementReviewFinding];
  adopt: [finding: RequirementReviewFinding];
  'save-finding': [finding: RequirementReviewFinding, status: RequirementReviewFindingStatus, answer?: string];
}>();

const { t } = useI18n();
const { message } = App.useApp();
const draftAnswer = ref(props.finding.confirmAnswer || '');
const actingAction = ref<string | null>(null);

const isRewrite = computed(() => props.finding.suggestionType === 'REWRITE');

watch(() => props.finding.confirmAnswer, (value) => {
  const next = value || '';
  if (next !== draftAnswer.value) draftAnswer.value = next;
});

watch(() => props.handling, (value) => {
  if (!value) actingAction.value = null;
});

function existingAnswer() {
  return props.finding.confirmAnswer || '';
}

function act(action: string, run: () => void) {
  if (props.disabled || props.handling || props.readonly) return;
  actingAction.value = action;
  run();
}

async function copyText(text?: string | null) {
  if (!text) return;
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text);
    } else {
      const el = document.createElement('textarea');
      el.value = text;
      el.style.position = 'fixed';
      el.style.opacity = '0';
      document.body.appendChild(el);
      el.select();
      document.execCommand('copy');
      document.body.removeChild(el);
    }
    message.success(t('qa.ai.review.finding.copied'));
  } catch {
    message.error(t('qa.ai.common.failed'));
  }
}
</script>

<style scoped>
.finding-card {
  border: 1px solid var(--ant-color-border-secondary);
  border-left: 3px solid var(--ant-color-primary);
  border-radius: 8px;
  padding: 12px 14px;
  background: var(--ant-color-bg-container);
}
.finding-card + .finding-card { margin-top: 10px; }
.finding-card.sev-BLOCKER { border-left-color: rgb(var(--red-6)); }
.finding-card.sev-MAJOR { border-left-color: rgb(var(--orange-6)); }
.finding-card.sev-MINOR { border-left-color: rgb(var(--blue-6)); }
.finding-head { margin-bottom: 8px; }
.finding-quote {
  margin-bottom: 10px;
  padding: 6px 10px;
  border-radius: 4px;
  background: var(--ant-color-fill-quaternary);
  color: var(--ant-color-text-secondary);
  font-size: 12px;
  font-style: italic;
  cursor: pointer;
  word-break: break-word;
}
.finding-quote:hover { color: var(--ant-color-primary); }
.finding-block { margin-top: 8px; }
.finding-label-row { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.finding-label { font-size: 12px; color: var(--ant-color-text-tertiary); }
.finding-text { margin-top: 2px; font-size: 13px; line-height: 1.6; color: var(--ant-color-text); white-space: pre-wrap; word-break: break-word; }
.finding-suggested {
  margin: 4px 0 0;
  padding: 8px 10px;
  border-radius: 4px;
  background: var(--ant-color-fill-quaternary);
  font-size: 12px;
  line-height: 1.6;
  color: var(--ant-color-text);
  white-space: pre-wrap;
  word-break: break-word;
  font-family: inherit;
}
.finding-answer { margin-top: 8px; font-size: 13px; line-height: 1.6; color: var(--ant-color-text); }
.finding-refs { margin-top: 8px; display: flex; align-items: flex-start; gap: 6px; flex-wrap: wrap; }
.finding-confirm-input { margin-top: 10px; }
.finding-actions { margin-top: 10px; }
.finding-handled { margin-top: 8px; font-size: 11px; color: var(--ant-color-text-tertiary); }
</style>
