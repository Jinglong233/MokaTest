<template>
  <Card size="small" class="record-step-list-card">
    <template #title>
      <span>{{ $t('scene.record.stepListTitle', { count: innerSteps.length }) }}</span>
    </template>
    <template #extra>
      <Button type="text" size="small" @click="toggleLastFive">
        {{ isLastFiveAllExpanded ? $t('scene.record.collapseLast5') : $t('scene.record.expandLast5') }}
      </Button>
    </template>

    <Alert v-if="warningList.length > 0" type="warning" style="margin-bottom: 12px"
    >
      <template #message>
        <div v-for="(w, i) in warningList" :key="i">{{ w }}</div>
      </template>
    </Alert>

    <div class="record-step-scroll" style="height: 380px; overflow: auto">
      <Collapse
        v-if="displayedSteps.length > 0"
        :bordered="false"
        v-model:active-key="expandedKeys"
      >
        <CollapsePanel v-for="(item, idx) in displayedSteps" :key="idx">
          <template #header>
            <Space size="small">
              <span class="record-step-index">{{ idx + 1 }}</span>
              <Tag>{{ item.stepType }}</Tag>
              <TypographyText
                class="record-step-name"
                ellipsis
              >
                {{ item.stepName }}
              </TypographyText>
            </Space>
          </template>

          <template #extra>
            <Space size="small">
              <Button
                type="text"
                size="small"
                @click.stop="moveUp(idx)"
                :disabled="idx === 0"
              >
                <template #icon>
                  <icon-up />
                </template>
              </Button>
              <Button
                type="text"
                size="small"
                @click.stop="moveDown(idx)"
                :disabled="idx === displayedSteps.length - 1"
              >
                <template #icon>
                  <icon-down />
                </template>
              </Button>
              <Button
                type="text"
                size="small"
                danger
                @click.stop="removeStep(idx)"
              >
                <template #icon>
                  <icon-delete />
                </template>
              </Button>
            </Space>
          </template>

          <div class="record-step-detail">
            <div v-if="item.meta" class="record-step-detail-item"
            >
              <span class="record-step-detail-label">{{ $t('scene.record.summaryLabel') }}</span>
              <span class="record-step-detail-value">{{ item.meta }}</span>
            </div>
            <div
              v-for="(value, key) in detailEntries(item)"
              :key="key"
              class="record-step-detail-item"
            >
              <span class="record-step-detail-label">{{ key }}：</span>
              <span class="record-step-detail-value">{{ value }}</span>
            </div>
          </div>
        </CollapsePanel>
      </Collapse>

      <Empty v-else :description="$t('scene.step.empty')" />
    </div>
  </Card>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import {
  IconUp,
  IconDown,
  IconDelete,
} from '@/ui/icons';
import { Alert, Button, Card, Collapse, CollapsePanel, Empty, Space, Tag, TypographyText } from 'antdv-next';
import type { RecordStepDraft } from '@/api/MyApi/record';

interface DisplayStep extends RecordStepDraft {
  meta?: string;
}

const props = defineProps<{
  steps: RecordStepDraft[];
  warnings?: string[];
}>();

const emit = defineEmits<{
  (e: 'update:steps', steps: RecordStepDraft[]): void;
}>();

const expandedKeys = ref<(number | string)[]>([]);
const { t } = useI18n();
const warningList = computed(() => props.warnings || []);

const innerSteps = computed({
  get: () => props.steps,
  set: (val) => emit('update:steps', val),
});

const displayedSteps = computed<DisplayStep[]>(() => {
  return innerSteps.value.map((item) => {
    const detail = item.stepDetail || {};
    const metaParts: string[] = [];

    const element = detail.element;
    if (element) {
      const target = element.customLocator || element.locator;
      if (target?.locatorType && target?.locatorValue) {
        metaParts.push(`${target.locatorType}=${target.locatorValue}`);
      }
    }

    if (detail.switchIframeType && detail.switchIframeType !== 'EXIT') {
      if (detail.url) metaParts.push(`URL=${detail.url}`);
      if (detail.iframeName) metaParts.push(`NAME=${detail.iframeName}`);
      if (detail.iframeId) metaParts.push(`ID=${detail.iframeId}`);
      if (detail.iframeIndex != null) metaParts.push(`INDEX=${detail.iframeIndex}`);
    }

    if (detail.inputValue != null) {
      metaParts.push(t('scene.record.metaValue', { value: item.isPassword ? '******' : detail.inputValue }));
    }
    if (detail.optionValue != null) {
      metaParts.push(t('scene.record.metaOption', { value: detail.optionValue }));
    }

    if (detail.url && detail.stepType === 'OPEN_PAGE') {
      metaParts.push(`URL=${detail.url}`);
    }

    return {
      ...item,
      meta: metaParts.join(' | '),
    };
  });
});

const lastFiveStart = computed(() => Math.max(0, displayedSteps.value.length - 5));
const lastFiveKeys = computed(() =>
  displayedSteps.value
    .map((_, idx) => idx)
    .slice(lastFiveStart.value)
);

const isLastFiveAllExpanded = computed(() =>
  lastFiveKeys.value.length > 0 &&
  lastFiveKeys.value.every((key) => expandedKeys.value.includes(key))
);

watch(
  () => displayedSteps.value.length,
  (len, prevLen) => {
    if (len > 0 && (!prevLen || len > prevLen)) {
      // 新导入或初次渲染后默认展开前 4 个
      expandedKeys.value = displayedSteps.value
        .map((_, idx) => idx)
        .slice(0, Math.min(4, len));
    } else if (len === 0) {
      expandedKeys.value = [];
    }
  },
  { immediate: true }
);

function toggleLastFive() {
  const keys = lastFiveKeys.value;
  if (keys.length === 0) return;
  if (isLastFiveAllExpanded.value) {
    expandedKeys.value = expandedKeys.value.filter(
      (key) => !keys.includes(key as number)
    );
  } else {
    const set = new Set(expandedKeys.value.map((k) => k as number));
    keys.forEach((key) => set.add(key));
    expandedKeys.value = Array.from(set);
  }
}

function removeStep(index: number) {
  const newSteps = [...innerSteps.value];
  newSteps.splice(index, 1);
  innerSteps.value = newSteps;
}

function moveUp(index: number) {
  if (index <= 0) return;
  const newSteps = [...innerSteps.value];
  const temp = newSteps[index];
  newSteps[index] = newSteps[index - 1];
  newSteps[index - 1] = temp;
  innerSteps.value = newSteps;
}

function moveDown(index: number) {
  if (index >= innerSteps.value.length - 1) return;
  const newSteps = [...innerSteps.value];
  const temp = newSteps[index];
  newSteps[index] = newSteps[index + 1];
  newSteps[index + 1] = temp;
  innerSteps.value = newSteps;
}

function detailEntries(item: RecordStepDraft): Record<string, string> {
  const detail = item.stepDetail || {};
  const entries: Record<string, string> = {};

  // 元素定位
  const element = detail.element;
  if (element) {
    const target = element.customLocator || element.locator;
    if (target?.locatorType && target?.locatorValue) {
      entries[t('scene.record.field.locatorType')] = target.locatorType;
      entries[t('scene.record.field.locatorValue')] = target.locatorValue;
    }
  }

  // iframe
  if (detail.switchIframeType) {
    entries[t('scene.record.field.iframeType')] = detail.switchIframeType;
    if (detail.iframeName) entries[t('scene.record.field.iframeName')] = detail.iframeName;
    if (detail.iframeId) entries['iframe ID'] = detail.iframeId;
    if (detail.iframeIndex != null) entries[t('scene.record.field.iframeIndex')] = String(detail.iframeIndex);
  }

  // 输入/选择值
  if (detail.inputValue != null) {
    entries[t('scene.record.field.inputValue')] = item.isPassword ? '******' : String(detail.inputValue);
  }
  if (detail.optionValue != null) {
    entries[t('scene.record.field.optionValue')] = String(detail.optionValue);
  }

  // URL
  if (detail.url) {
    entries['URL'] = detail.url;
  }

  // 等待/断言等通用字段
  if (detail.timeout != null) entries[t('scene.record.field.timeout')] = `${detail.timeout}ms`;
  if (detail.expectValue != null) entries[t('scene.record.field.expectValue')] = String(detail.expectValue);
  if (detail.variableName) entries[t('scene.record.field.variableName')] = detail.variableName;
  if (detail.attributeName) entries[t('scene.record.field.attributeName')] = detail.attributeName;

  return entries;
}
</script>

<style scoped>
.record-step-list-card :deep(.ant-card-body) {
  padding: 12px;
}

.record-step-index {
  display: inline-block;
  width: 20px;
  text-align: center;
  color: #86909c;
}

.record-step-name {
  max-width: 180px;
}

.record-step-detail {
  padding: 8px 12px;
  background: #f2f3f5;
  border-radius: 4px;
}

.record-step-detail-item {
  display: flex;
  gap: 8px;
  padding: 4px 0;
  font-size: 13px;
  line-height: 1.6;
  word-break: break-all;
}

.record-step-detail-label {
  flex-shrink: 0;
  color: #4e5969;
  font-weight: 500;
}

.record-step-detail-value {
  color: #1d2129;
}

.record-step-list-card :deep(.ant-collapse-extra) {
  align-items: center;
}
</style>
