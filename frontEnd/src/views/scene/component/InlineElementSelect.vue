<!--
  步骤抽屉 / 工作流节点内的「元素选择」紧凑展示：
  - 平时只显示一个摘要标签（元素名 · 定位方式-定位值）
  - 点击弹出与抽屉完全一致的 ElementSelect 选择器进行编辑
  使用 a-modal 作为容器，保证「库选元素 / 自定义元素」两个 tab
  的目录树、元素列表都能正常渲染，同时避免 340px 选择面板撑长抽屉。
-->
<template>
  <div class="inline-element-trigger" :class="{ disabled }" @click.stop="open" @mousedown.stop>
    <span class="inline-element-text" :title="summary">{{ summary }}</span>
    <icon-edit v-if="!disabled" class="inline-element-edit"/>
  </div>

  <Modal
      v-model:open="visible"
      :title="$t('scene.element.selectTitle')"
      :width="640"
      :mask-closable="true"
      :ok-text="$t('scene.element.done')"
      :cancel-button-props="{ style: { display: 'none' } }"
      @ok="visible = false"
  >
    <ElementSelect
        v-if="visible"
        v-model="innerValue"
        :disabled="disabled"
        @change="handleChange"
    />
  </Modal>
</template>

<script setup lang="ts">
import {computed, ref} from 'vue';
import {useI18n} from 'vue-i18n';
import {IconEdit} from '@/ui/icons';
import {Modal} from 'antdv-next';
import ElementSelect from './ElementSelect.vue';

interface Props {
  modelValue?: any;
  disabled?: boolean;
}

const props = defineProps<Props>();
const { t } = useI18n();
const emits = defineEmits<{
  (e: 'update:modelValue', value: any): void;
  (e: 'change', value: any): void;
}>();

const visible = ref(false);

const open = () => {
  if (props.disabled) return;
  visible.value = true;
};

const innerValue = computed({
  get: () => props.modelValue,
  set: (val) => emits('update:modelValue', val),
});

const handleChange = () => {
  emits('change', props.modelValue);
};

// 摘要文案：库选元素优先「元素名 · 定位方式-定位值」，自定义元素为「定位方式-定位值」
const summary = computed(() => {
  const v = props.modelValue;
  if (!v || typeof v !== 'object') return t('scene.element.notSelected');

  const pick = (loc: any): string => {
    const value = loc?.locatorValue;
    if (!value || !String(value).trim()) return '';
    const type = loc?.locatorType ? `${String(loc.locatorType).toLowerCase()}-` : '';
    return `${type}${String(value).trim()}`;
  };

  if (v.locatorSource === 'CUSTOM') {
    return pick(v.customLocator) || t('scene.element.notSelected');
  }

  const detail = pick(v.locator);
  const name = String(v.locator?.elementName || '').trim();
  if (name && detail) return `${name} · ${detail}`;
  return name || detail || t('scene.element.notSelected');
});
</script>

<style scoped>
.inline-element-trigger {
  display: flex;
  align-items: center;
  gap: 6px;
  width: 100%;
  min-height: 32px;
  padding: 4px 11px;
  box-sizing: border-box;
  border: 1px solid var(--ant-color-border);
  border-radius: var(--ant-border-radius);
  background: var(--ant-color-bg-container);
  cursor: pointer;
  transition: border-color 0.2s ease;
}

.inline-element-trigger:hover {
  border-color: var(--ant-color-primary);
}

.inline-element-trigger.disabled {
  cursor: not-allowed;
  background: var(--ant-color-fill-quaternary);
}

.inline-element-text {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 14px;
  color: var(--ant-color-text);
}

.inline-element-trigger.disabled .inline-element-text {
  color: var(--ant-color-text-disabled);
}

.inline-element-edit {
  flex-shrink: 0;
  color: var(--ant-color-text-tertiary);
  font-size: 14px;
}
</style>
