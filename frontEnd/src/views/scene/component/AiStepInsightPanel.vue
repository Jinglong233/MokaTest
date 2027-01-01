<template>
  <div v-if="renderPanel" class="ai-panel" :class="{compact: compact, temp: isTempStep}" @click.stop>
    <!-- 插入到步骤列表里的未入库临时步骤 -->
    <template v-if="isTempStep">
      <div class="main-line">
        <Tag color="purple" class="tag-margin">{{ $t('scene.inline.tempStepTag') }}</Tag>
        <Tag v-if="isFramePatchCard(card)" :color="verifyColor" class="tag-margin">{{ verifyLabel }}</Tag>
        <span v-if="compact" class="muted temp-follow-hint">{{ $t('scene.inline.tempOwnActionHint') }}</span>
        <span v-else-if="(groupCount || 0) > 1" class="muted">{{ $t('scene.inline.groupHint', {count: groupCount || 0}) }}</span>
        <div class="actions">
          <Tooltip :title="adoptDisabledTip">
            <Button size="small" type="primary" :disabled="!canAdoptNow" :loading="card.applying"
                    @click.stop="onAdopt(false)">
              {{ $t('scene.inline.adopt') }}
            </Button>
          </Tooltip>
          <Button size="small" type="link" :disabled="card.applying" @click.stop="onIgnore">
            {{ $t('scene.heal.ignore') }}
          </Button>
        </div>
      </div>
      <div v-if="!compact && card.verifyStatus === 'FAILED' && card.verifyError" class="err-text">{{ card.verifyError }}</div>
      <div v-if="!compact && isFramePatchCard(card)" class="muted small-note">{{ $t('scene.inline.patchGroupDetail') }}</div>
    </template>

    <!-- 普通 AI 修复 / 结构补丁关联步骤 / 诊断结论 -->
    <template v-else-if="card.status === 'pending' || (!compact && card.status === 'applied')">
      <!-- 已采纳：步骤条上不再显示，抽屉里仅保留一行可撤销提示 -->
      <template v-if="card.status === 'applied'">
        <div class="main-line">
          <Tag color="green" class="tag-margin">{{ $t('scene.inline.appliedTag') }}</Tag>
          <span class="muted">{{ appliedScopeText }}</span>
          <Button size="small" type="link" :loading="card.applying" @click.stop="emit('rollback', card)">
            {{ $t('scene.heal.rollback') }}
          </Button>
        </div>
      </template>

      <!-- 待处理 -->
      <template v-else>
        <div class="main-line">
          <template v-if="isFramePatchCard(card)">
            <Tag color="purple" class="tag-margin">{{ $t('scene.inline.patchTargetTag') }}</Tag>
            <Tag v-if="isFramePatchCard(card)" :color="verifyColor" class="tag-margin">{{ verifyLabel }}</Tag>
          </template>
          <template v-else-if="card.hasFixProposal">
            <Tag color="blue" class="tag-margin">{{ $t('scene.inline.aiFixTag') }}</Tag>
            <Tag color="green" class="tag-margin">{{ $t('scene.inline.tempEffectiveTag') }}</Tag>
          </template>
          <template v-else>
            <Tag :color="categoryColor(card.category)" class="tag-margin">{{ categoryText(card.category) }}</Tag>
          </template>

          <!-- 紧凑模式（步骤条）单行摘要 -->
          <Tooltip v-if="compact" :title="summaryFullText">
            <span class="compact-summary">{{ compactSummary }}</span>
          </Tooltip>

          <div class="actions">
            <template v-if="card.hasFixProposal">
              <Tooltip :title="adoptDisabledTip">
                <Button size="small" type="primary" :disabled="!canAdoptNow" :loading="card.applying"
                        @click.stop="onAdopt(false)">
                  {{ $t('scene.inline.adopt') }}
                </Button>
              </Tooltip>
              <Button v-if="!compact && isPausedOnFailure && !isRuntimeContinuedPatch && !card.patchItemKey" size="small" type="link"
                      :disabled="!canAdoptNow" @click.stop="onAdopt(true)">
                {{ $t('scene.inline.adoptAndRetry') }}
              </Button>
            </template>
            <Button v-if="!card.hasFixProposal && isPausedOnFailure" size="small" type="link" @click.stop="emit('retry-step', card)">
              {{ $t('scene.assist.retryStep') }}
            </Button>
            <Button v-if="!card.hasFixProposal && canCreateBug && !card.bugCreated" size="small" type="link"
                    @click.stop="emit('open-bug', card)">
              {{ $t('scene.assist.createBug') }}
            </Button>
            <Button size="small" type="link" :disabled="card.applying" @click.stop="onIgnore">
              {{ $t('scene.heal.ignore') }}
            </Button>
          </div>
        </div>

        <div v-if="compact && isRuntimeContinuedPatch" class="runtime-note">
          {{ updateTargetLocatorFalse ? $t('scene.inline.runtimeKeepLocatorNote') : $t('scene.inline.runtimeContinuedNote') }}
        </div>

        <!-- 抽屉完整模式补充详情 -->
        <template v-if="!compact">
          <div v-if="isRuntimeContinuedPatch && !updateTargetLocatorFalse" class="diag-text" style="color:#00b42a;">
            {{ $t('scene.inline.runtimeContinuedFullNote') }}
          </div>
          <div v-if="updateTargetLocatorFalse" class="diag-text" style="color:#00b42a;">
            {{ $t('scene.inline.runtimeKeepLocatorNote') }}
          </div>
          <div v-if="card.hasFixProposal && !updateTargetLocatorFalse" class="loc-box">
            <div class="loc-row"><span class="muted">{{ $t('scene.heal.oldLocator') }}</span><code class="old-code">{{ card.oldType }} = {{ card.oldValue }}</code></div>
            <div class="loc-row"><span class="muted">{{ $t('scene.heal.newLocator') }}</span><code class="new-code">{{ card.newType }} = {{ card.newValue }}</code></div>
          </div>
          <div class="diag-text">{{ card.diagnosis || card.triageDetail }}</div>
          <div v-if="card.healResultStatus === 'ACTION_HEALED_POST_ASSERT_FAILED'" class="warn-text">
            {{ $t('scene.heal.postAssertFailedNote') }}
          </div>
          <div v-if="card.verifyStatus === 'FAILED' && card.verifyError" class="err-text">{{ card.verifyError }}</div>
          <div v-if="card.verifyNote" class="diag-text" style="color:#165dff;">{{ card.verifyNote }}</div>
          <div v-if="card.traceFileId && isFramePatchCard(card)" style="margin-top: 4px;">
            <Button type="link" size="small" style="padding: 0;" @click.stop="openTrace(card.traceFileId!)">
              {{ $t('scene.assist.openTrace') }}
            </Button>
          </div>
          <div v-if="showScopeRadio" class="scope-line">
            <span class="muted">{{ $t('scene.assist.scopeLabel') }}</span>
            <RadioGroup :value="card.scope" size="small" @change="onScopeChange">
              <Radio value="CURRENT_STEP">{{ $t('scene.heal.scopeCurrentStep') }}</Radio>
              <Tooltip :title="canUpdateElement ? '' : $t('scene.assist.noElementPerm')">
                <Radio value="LIBRARY" :disabled="!canUpdateElement">{{ $t('scene.heal.scopeLibrary') }}</Radio>
              </Tooltip>
            </RadioGroup>
          </div>
        </template>
      </template>
    </template>
  </div>
</template>

<script setup lang="ts">
import {computed} from 'vue';
import {useI18n} from 'vue-i18n';
import {Button, Radio, RadioGroup, Tag, Tooltip} from 'antdv-next';
import usePermission from '@/hooks/permission';
import {
  type AiInsightCard,
  type HealScope,
  canApplyFix,
  isFramePatchCard,
} from '../aiAssistModel';

const props = defineProps<{
  card: AiInsightCard;
  isTempStep?: boolean;
  groupCount?: number;
  compact?: boolean;
  isPausedOnFailure?: boolean;
  patchItemKey?: string;
}>();

const emit = defineEmits<{
  (e: 'adopt', payload: {card: AiInsightCard; scope: HealScope; andRetry: boolean}): void;
  (e: 'adopt-patch-item', payload: {card: AiInsightCard; itemKey: string}): void;
  (e: 'dismiss-patch-item', payload: {card: AiInsightCard; itemKey: string}): void;
  (e: 'ignore', card: AiInsightCard): void;
  (e: 'rollback', card: AiInsightCard): void;
  (e: 'open-bug', card: AiInsightCard): void;
  (e: 'retry-step', card: AiInsightCard): void;
  (e: 'scope-change', payload: {key: string; scope: HealScope}): void;
}>();

const {t} = useI18n();
const permission = usePermission();

const canStepUpdate = computed(() => permission.hasPermission('auto:step:update'));
const canUpdateElement = computed(() => permission.hasPermission('auto:element:update'));
const canCreateBug = computed(() => permission.hasPermission('qa:bug:create'));

const renderPanel = computed(() => {
  if (props.isTempStep) return props.card.status === 'pending';
  if (props.card.status === 'pending') return true;
  return !props.compact && props.card.status === 'applied';
});

const verifyLabel = computed(() => {
  const v = props.card.verifyStatus;
  if (v === 'VERIFYING') return t('scene.inline.verifyingShort');
  if (v === 'FAILED') return t('scene.inline.verifyFailShort');
  return t('scene.inline.verifiedShort');
});

const verifyColor = computed(() => {
  const v = props.card.verifyStatus;
  if (v === 'VERIFYING') return 'orange';
  if (v === 'FAILED') return 'red';
  return 'green';
});

const effectiveItemKey = computed(() => props.patchItemKey || props.card.patchItemKey || '');

const canAdoptNow = computed(() => {
  if (!canStepUpdate.value) return false;
  if (effectiveItemKey.value) return props.card.status === 'pending' && !props.card.applying;
  return isRuntimeContinuedPatch.value
      ? props.card.status === 'pending'
      : canApplyFix(props.card);
});

const isRuntimeContinuedPatch = computed(() => isFramePatchCard(props.card)
    && props.card.healResultStatus === 'FRAME_PATCH_RUNTIME_APPLIED');

const updateTargetLocatorFalse = computed(() => isFramePatchCard(props.card)
    && props.card.updateTargetLocator === false);

const adoptDisabledTip = computed(() => {
  if (!canStepUpdate.value) return t('scene.assist.noStepPerm');
  if (effectiveItemKey.value) return '';
  if (isRuntimeContinuedPatch.value) return '';
  if (isFramePatchCard(props.card) && props.card.verifyStatus !== 'VERIFIED') {
    return props.card.verifyStatus === 'FAILED'
      ? (props.card.verifyError || t('scene.heal.patchFailed'))
      : t('scene.heal.verifyingPatch');
  }
  return '';
});

const appliedScopeText = computed(() => props.card.scopeUsed === 'LIBRARY'
    ? t('scene.heal.scopeLibrary')
    : t('scene.heal.scopeCurrentStep'));

const compactSummary = computed(() => {
  const c = props.card;
  if (updateTargetLocatorFalse.value) {
    return t('scene.inline.runtimeKeepLocatorNote');
  }
  if (isFramePatchCard(c)) {
    return `${c.oldType || ''}=${c.oldValue || ''} → ${c.newType || ''}=${c.newValue || ''}（${t('scene.inline.patchTargetHintShort')}）`;
  }
  if (c.hasFixProposal) {
    return `${c.oldType || ''}=${c.oldValue || ''} → ${c.newType || ''}=${c.newValue || ''}`;
  }
  return c.diagnosis || c.triageDetail || '';
});

const summaryFullText = computed(() => props.card.diagnosis
    ? `${compactSummary.value}\n${props.card.diagnosis}`
    : compactSummary.value);

const showScopeRadio = computed(() => !isFramePatchCard(props.card)
    && !props.card.patchItemKey
    && props.card.hasFixProposal
    && !!props.card.elementId
    && props.card.locatorSource !== 'CUSTOM');

const categoryText = (category: string) => {
  const map: Record<string, string> = {
    DATA: t('scene.triage.catData'),
    ENV: t('scene.triage.catEnv'),
    PRODUCT_BUG: t('scene.triage.catProductBug'),
    LOCATOR: t('scene.triage.catLocator'),
  };
  return map[category] || category || t('scene.triage.catLocator');
};

const categoryColor = (category: string) => {
  const map: Record<string, string> = {DATA: 'blue', ENV: 'orange', PRODUCT_BUG: 'red', LOCATOR: 'purple'};
  return map[category] || 'purple';
};

const onAdopt = (andRetry: boolean) => {
  if (!canAdoptNow.value) return;
  if (effectiveItemKey.value) {
    emit('adopt-patch-item', {card: props.card, itemKey: effectiveItemKey.value});
    return;
  }
  const scope: HealScope = isFramePatchCard(props.card) ? 'CURRENT_STEP' : props.card.scope;
  emit('adopt', {card: props.card, scope, andRetry});
};

const onIgnore = () => {
  if (effectiveItemKey.value) {
    emit('dismiss-patch-item', {card: props.card, itemKey: effectiveItemKey.value});
    return;
  }
  emit('ignore', props.card);
};

const onScopeChange = (e: any) => {
  const scope: HealScope = e?.target?.value === 'LIBRARY' ? 'LIBRARY' : 'CURRENT_STEP';
  emit('scope-change', {key: props.card.key, scope});
};

const openTrace = (fileId: string) => {
  const apiBase = import.meta.env.VITE_API_BASE_URL || `${window.location.protocol}//${window.location.host}/`;
  const traceFileUrl = `${apiBase.replace(/\/$/, '')}/api/file/trace?fileId=${encodeURIComponent(fileId)}`;
  window.open(`https://trace.playwright.dev/?trace=${encodeURIComponent(traceFileUrl)}`, '_blank');
};
</script>

<style scoped lang="less">
.ai-panel {
  margin-top: 6px;
  padding: 6px 8px;
  background: rgba(22, 93, 255, 0.04);
  border-left: 3px solid #165dff;
  border-radius: 4px;
  width: 100%;
  box-sizing: border-box;
}

.ai-panel.compact {
  background: transparent;
  padding: 2px 0 0 0;
  border-left: none;
}

.ai-panel.temp {
  background: rgba(114, 87, 247, 0.05);
  border-left: 3px solid #722ed1;
}

.ai-panel.temp.compact {
  background: transparent;
  border-left: none;
}

.main-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
}

.tag-margin {
  margin-inline-end: 0;
}

.actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

.compact-summary {
  font-size: 12px;
  color: #4e5969;
  flex: 1;
  min-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.muted {
  font-size: 12px;
  color: #86909c;
}

.small-note {
  margin-top: 4px;
}

.loc-box {
  margin-top: 6px;
}

.loc-row {
  font-size: 12px;
  line-height: 1.8;
}

.old-code {
  color: #f53f3f;
  word-break: break-all;
}

.new-code {
  color: #00b42a;
  word-break: break-all;
}

.diag-text {
  font-size: 12px;
  color: #4e5969;
  line-height: 1.6;
  white-space: pre-wrap;
  margin-top: 4px;
}

.warn-text {
  color: #ff7d00;
  font-size: 12px;
  margin-top: 4px;
}

.runtime-note {
  font-size: 12px;
  color: #00a854;
  margin-top: 4px;
}

.err-text {
  color: #f53f3f;
  font-size: 12px;
  margin-top: 4px;
}

.scope-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
}
</style>
