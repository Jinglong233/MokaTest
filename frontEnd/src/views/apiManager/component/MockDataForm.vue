<template>
  <Form :model="form" layout="vertical">
    <FormItem :label="$t('api.mock.dataType')" name="type" required>
      <Cascader
          v-model:value="selectedCategoryPath"
          :options="mockCategories"
          :placeholder="$t('api.mock.dataTypePlaceholder')"
      />
      <template #extra>
        <span class="preview-expression">{{ previewExpression }}</span>
      </template>
    </FormItem>

    <FormItem v-if="showLocale" :label="$t('api.mock.locale')" name="locale">
      <Select
          v-model:value="form.locale"
          :placeholder="$t('api.common.pleaseSelect')"
          :options="[
            {label: $t('api.mock.localeZh'), value: 'zh'},
            {label: $t('api.mock.localeEn'), value: 'en'},
          ]"
      />
    </FormItem>

    <FormItem v-if="showCaseType" :label="$t('api.mock.caseType')" name="caseType">
      <Select
          v-model:value="form.caseType"
          :placeholder="$t('api.common.pleaseSelect')"
          :options="[
            {label: $t('api.mock.caseLower'), value: 'lower'},
            {label: $t('api.mock.caseUpper'), value: 'upper'},
            {label: $t('api.mock.caseNumber'), value: 'number'},
            {label: $t('api.mock.caseMixed'), value: 'mixed'},
          ]"
      />
    </FormItem>

    <FormItem v-if="showMinMax" :label="$t('api.mock.min')" name="min">
      <InputNumber v-model:value="form.min" :placeholder="$t('api.mock.min')"/>
    </FormItem>

    <FormItem v-if="showMinMax" :label="$t('api.mock.max')" name="max">
      <InputNumber v-model:value="form.max" :placeholder="$t('api.mock.max')"/>
    </FormItem>

    <FormItem v-if="showScale" :label="$t('api.mock.scale')" name="scale">
      <InputNumber v-model:value="form.scale" :min="0" :max="10" :placeholder="$t('api.mock.scale')"/>
    </FormItem>

    <FormItem v-if="showLength" :label="$t('api.mock.length')" name="length">
      <InputNumber v-model:value="form.length" :min="1" :max="1000" :placeholder="$t('api.mock.lengthPlaceholder')"/>
    </FormItem>

    <FormItem v-if="showFormat" :label="$t('api.mock.format')" name="format">
      <AutoComplete
          v-model:value="form.format"
          :placeholder="$t('api.mock.formatPlaceholder')"
          :options="formatPresets"
          allow-clear
      />
    </FormItem>

    <FormItem v-if="showChoices" :label="$t('api.mock.choices')" name="choices">
      <Input v-model:value="form.choices" :placeholder="$t('api.mock.choicesPlaceholder')"/>
    </FormItem>

    <FormItem v-if="showFixed" :label="$t('api.mock.fixedValue')" name="fixedValue" required>
      <Input v-model:value="form.fixedValue" :placeholder="$t('api.mock.fixedValueInputPlaceholder')"/>
    </FormItem>

    <FormItem v-if="showTemplate" :label="$t('api.template.selectTemplate')" name="templateId" required>
      <Select
          v-model:value="form.templateId"
          :placeholder="$t('api.template.selectPlaceholder')"
          :loading="templateLoading"
          :options="templateList.map((item) => ({label: item.templateName, value: item.id}))"
      />
    </FormItem>

    <FormItem :label="$t('api.mock.previewResult')">
      <Input :value="previewResult" readonly :placeholder="$t('api.mock.generating')">
        <template #suffix>
          <Button
              type="text"
              size="small"
              :loading="previewLoading"
              :disabled="previewLoading"
              @click="emit('refreshPreview')"
          >
            {{ $t('api.common.refresh') }}
          </Button>
        </template>
      </Input>
    </FormItem>
  </Form>
</template>

<script setup lang="ts">
import {computed} from 'vue';
import {AutoComplete, Button, Cascader, Form, FormItem, Input, InputNumber, Select} from 'antdv-next';
import {ParameterType} from '@/types/domain/api/apiEnum/ParameterType';
import {DataTemplate} from '@/types/domain/api/DataTemplate';
import {MockCategory} from './useMockDataForm';

interface Props {
  form: any;
  parameterType?: ParameterType;
  mockTypes: { value: string; label: string; types: ParameterType[] }[];
  mockCategories: MockCategory[];
  templateList: DataTemplate[];
  templateLoading: boolean;
  showLocale: boolean;
  showCaseType: boolean;
  showMinMax: boolean;
  showScale: boolean;
  showLength: boolean;
  showFormat: boolean;
  showChoices: boolean;
  showFixed: boolean;
  showTemplate: boolean;
  formatPresets: { value: string; label: string }[];
  previewExpression: string;
  previewResult: string;
  previewLoading: boolean;
}

const props = defineProps<Props>();
const emit = defineEmits<{
  (e: 'typeChange'): void;
  (e: 'refreshPreview'): void;
}>();

const selectedCategoryPath = computed({
  get: () => {
    const type = props.form.type;
    for (const category of props.mockCategories) {
      if (category.children.some(item => item.value === type)) {
        return [category.value, type];
      }
    }
    return [];
  },
  set: (val: any) => {
    if (Array.isArray(val) && val.length >= 2) {
      props.form.type = String(val[val.length - 1]);
      onTypeChange();
    } else if (typeof val === 'string' && val) {
      // 兼容 cascader 可能直接返回叶子值的情况
      props.form.type = val;
      onTypeChange();
    }
  },
});

const onTypeChange = () => {
  emit('typeChange');
};
</script>

<style scoped>
.preview-expression {
  color: var(--color-text-3);
  font-size: 12px;
}
</style>
