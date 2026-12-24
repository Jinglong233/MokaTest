<template>
  <AntTreeSelect
      ref="innerRef"
      v-bind="$attrs"
      :value="value"
      :tree-data="treeData"
      :field-names="fieldNames"
      :tree-expanded-keys="mergedExpandedKeys"
      @tree-expand="handleTreeExpand"
      @open-change="handleOpenChange"
  >
    <template v-for="(_, slotName) in $slots" :key="slotName" #[slotName]="slotProps">
      <slot :name="slotName" v-bind="slotProps || {}"/>
    </template>
  </AntTreeSelect>
</template>

<script setup lang="ts">
import {computed, ref, useAttrs, watch} from 'vue';
import {TreeSelect as AntTreeSelect} from 'antdv-next';

defineOptions({name: 'SafeTreeSelect', inheritAttrs: false});

const props = defineProps<{
  value?: any;
  treeData?: any[];
  fieldNames?: Record<string, any>;
  treeExpandedKeys?: Array<string | number>;
  treeDefaultExpandedKeys?: Array<string | number>;
}>();

const attrs = useAttrs();
const innerRef = ref<any>(null);
const manualExpanded = ref<Array<string | number> | null>(null);
const extraExpanded = ref<Array<string | number>>([]);

const valueField = computed(() => props.fieldNames?.value || 'value');
const childrenField = computed(() => props.fieldNames?.children || 'children');

const unwrapVal = (v: any) => (v && typeof v === 'object' && 'value' in v ? v.value : v);

function collectValueAncestors(): Array<string | number> {
  const raw = props.value;
  const list = Array.isArray(raw) ? raw : raw === undefined || raw === null ? [] : [raw];
  const targets = new Set(list.map(unwrapVal));
  if (!targets.size) return [];
  const ancestors = new Set<string | number>();
  const walk = (nodes: any[], trail: Array<string | number>) => {
    for (const node of nodes || []) {
      const key = node?.[valueField.value];
      if (targets.has(key)) trail.forEach((k) => ancestors.add(k));
      const children = node?.[childrenField.value];
      if (Array.isArray(children) && children.length) walk(children, [...trail, key]);
    }
  };
  walk(props.treeData || [], []);
  return [...ancestors];
}

const mergedExpandedKeys = computed(() => {
  const base = props.treeExpandedKeys
      ?? manualExpanded.value
      ?? props.treeDefaultExpandedKeys
      ?? [];
  return Array.from(new Set([...base, ...extraExpanded.value]));
});

function syncExtraExpanded() {
  extraExpanded.value = collectValueAncestors();
}

function handleTreeExpand(keys: Array<string | number>) {
  manualExpanded.value = [...(keys || [])];
  extraExpanded.value = [];
}

function handleOpenChange(open: boolean) {
  if (open) {
    syncExtraExpanded();
    manualExpanded.value = null;
  }
}

watch(() => props.value, syncExtraExpanded, {immediate: true});
watch(() => props.treeData, syncExtraExpanded);
watch(() => attrs.open, (open) => {
  if (open) handleOpenChange(true);
});

const focus = (...args: any[]) => innerRef.value?.focus?.(...args);
const blur = (...args: any[]) => innerRef.value?.blur?.(...args);

defineExpose({focus, blur, innerRef});
</script>
