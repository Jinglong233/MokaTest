<template>
  <template v-if="hasQuickInput">
    <!-- 固定值 -->
    <template v-if="rule.ruleType === 'fixed'">
      <Select
        v-if="rule.fieldType === 'BOOLEAN'"
        :value="rule.fixedValue"
        :placeholder="$t('api.mock.fixedValuePlaceholder')"
        size="small"
        :disabled="disabled"
        :options="[{label: 'true', value: 'true'}, {label: 'false', value: 'false'}]"
        :style="{ width: '120px' }"
        @change="(v) => updateField('fixedValue', v as string)"
      />
      <Input
        v-else
        :value="rule.fixedValue"
        :placeholder="$t('api.mock.mockDataPlaceholder')"
        size="small"
        :disabled="disabled"
        :style="{ width: '120px', minWidth: '80px' }"
        @update:value="(v) => updateField('fixedValue', v)"
      />
    </template>
  </template>
</template>

<script setup lang="ts">
  import { computed } from 'vue';
  import { Input, Select } from 'antdv-next';
  import { MockFieldRule } from '@/types/domain/api/requestModel/MockFieldRule';

  interface Props {
    rule: MockFieldRule;
    disabled?: boolean;
  }

  const props = defineProps<Props>();

  const emit = defineEmits<{
    (e: 'update-field', field: keyof MockFieldRule, value: any): void;
  }>();

  const hasQuickInput = computed(() => {
    if (props.rule.fieldType === 'OBJECT') return false;
    const rt = props.rule.ruleType;
    if (!rt) return false;
    return rt === 'fixed';
  });

  function updateField(field: keyof MockFieldRule, value: any) {
    emit('update-field', field, value);
  }
</script>
