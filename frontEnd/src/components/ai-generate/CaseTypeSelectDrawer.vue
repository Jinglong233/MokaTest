<template>
  <Drawer
      v-model:open="drawerOpen"
      :size="660"
      destroy-on-hidden
      :title="mode === 'regenerate' ? $t('components.aiCaseGen.drawerRegenTitle') : $t('components.aiCaseGen.drawerGenTitle')"
  >
    <Flex vertical gap="middle" class="drawer-body">
      <Card size="small">
        <template #title>
          <Space :size="8">
            <span>{{ $t('components.aiCaseGen.typeTreeTitle') }}</span>
            <Tag color="red">{{ $t('components.aiCaseGen.requiredTag') }}</Tag>
          </Space>
        </template>
        <template #extra>
          <TypographyText type="secondary" class="count-text">
            {{ $t('components.aiCaseGen.selectedTypesCount', { count: checkedTypes.length }) }}
          </TypographyText>
        </template>

        <Space wrap class="quick-bar">
          <Button size="small" @click="selectRecommended">{{ $t('components.aiCaseGen.recommendedBtn') }}</Button>
          <Button size="small" @click="selectAll">{{ $t('components.aiCaseGen.selectAllTypes') }}</Button>
          <Button size="small" @click="checkedTypes = []">{{ $t('components.aiCaseGen.clearTypes') }}</Button>
        </Space>

        <div class="tree-box">
          <Tree
              v-if="treeData.length"
              checkable
              block-node
              default-expand-all
              :tree-data="treeData"
              :checked-keys="checkedTypes"
              @update:checked-keys="onTreeCheck"
          />
          <Empty v-else :description="$t('components.aiCaseGen.typeTreeLoading')" />
        </div>
      </Card>

      <Form layout="vertical" class="param-form">
        <FormItem :label="mode === 'regenerate' ? $t('components.aiCaseGen.regenExtraLabel') : $t('components.aiCaseGen.extraReqLabel')">
          <TextArea v-model:value="instructionVal" :rows="3" :placeholder="$t('components.aiCaseGen.extraReqPh')" />
        </FormItem>
      </Form>
    </Flex>

    <template #footer>
      <Flex justify="space-between" align="center" gap="small">
        <TypographyText v-if="!checkedTypes.length" type="danger" class="warn-text">
          {{ $t('components.aiCaseGen.needOneType') }}
        </TypographyText>
        <TypographyText v-else type="secondary" class="count-text">
          {{ $t('components.aiCaseGen.selectedTypesCount', { count: checkedTypes.length }) }}
        </TypographyText>
        <Space>
          <Button @click="drawerOpen = false">{{ $t('components.aiCaseGen.cancelBtn') }}</Button>
          <Button type="primary" :disabled="!checkedTypes.length" @click="onConfirm">
            {{ mode === 'regenerate' ? $t('components.aiCaseGen.confirmRegenBtn') : $t('components.aiCaseGen.confirmGenBtn') }}
          </Button>
        </Space>
      </Flex>
    </template>
  </Drawer>
</template>

<script setup lang="ts">
import {computed, ref, watch} from 'vue';
import {
  Button, Card, Drawer, Empty, Flex, Form, FormItem, Space, Tag, TextArea, Tree, TypographyText,
} from 'antdv-next';
import type {CaseTypeGroup} from '@/api/MyApi/aiApiCase';

export interface TypeSelectPayload {
  caseTypes: string[];
  instruction?: string;
}

const RECOMMENDED_TYPES = [
  'POSITIVE_VALID',
  'REQUIRED_MISSING',
  'INVALID_VALUE',
  'BOUNDARY_VALUE',
  'STRING_TOO_LONG',
];

const props = defineProps<{
  open: boolean;
  mode: 'generate' | 'regenerate';
  groups: CaseTypeGroup[];
  initialTypes?: string[];
  initialInstruction?: string;
}>();

const emit = defineEmits<{
  (e: 'update:open', v: boolean): void;
  (e: 'confirm', payload: TypeSelectPayload): void;
}>();

const drawerOpen = computed({
  get: () => props.open,
  set: (v: boolean) => emit('update:open', v),
});

const checkedTypes = ref<string[]>([]);
const instructionVal = ref('');

const allLeafCodes = computed(() => {
  const set = new Set<string>();
  props.groups.forEach((g) => g.children?.forEach((c) => set.add(c.code)));
  return set;
});

const treeData = computed(() =>
  props.groups.map((g) => ({
    title: g.label || g.group,
    key: `group:${g.group}`,
    children: (g.children || []).map((c) => ({
      title: c.label,
      key: c.code,
    })),
  })),
);

function recommendedValidCodes(): string[] {
  const valid = RECOMMENDED_TYPES.filter((c) => allLeafCodes.value.has(c));
  if (valid.length) return valid;
  return [...allLeafCodes.value].slice(0, 5);
}

watch(
  () => props.open,
  (isOpen) => {
    if (!isOpen) return;
    const init = (props.initialTypes || []).filter((c) => allLeafCodes.value.has(c));
    checkedTypes.value = init.length ? [...new Set(init)] : recommendedValidCodes();
    instructionVal.value = props.initialInstruction || '';
  },
);

function onTreeCheck(keys: any) {
  const arr = Array.isArray(keys) ? keys : keys?.checked || [];
  checkedTypes.value = arr.map(String).filter((k: string) => allLeafCodes.value.has(k));
}

function selectRecommended() {
  checkedTypes.value = recommendedValidCodes();
}

function selectAll() {
  checkedTypes.value = [...allLeafCodes.value];
}

function onConfirm() {
  if (!checkedTypes.value.length) return;
  emit('confirm', {
    caseTypes: [...checkedTypes.value],
    instruction: instructionVal.value.trim() || undefined,
  });
  emit('update:open', false);
}
</script>

<style lang="less" scoped>
.drawer-body {
  padding-bottom: 8px;
}

.count-text {
  font-size: 13px;
}

.quick-bar {
  margin-bottom: 10px;
}

.tree-box {
  max-height: 330px;
  overflow-y: auto;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 6px;
  padding: 6px 4px;
}

.param-form :deep(.ant-form-item) {
  margin-bottom: 12px;
}

.warn-text {
  font-size: 13px;
}
</style>
