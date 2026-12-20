<template>
  <Popover
    trigger="click"
    placement="right"
    :overlay-style="{ width: '420px', padding: '16px' }"
    @open-change="onVisibleChange"
  >
    <Tooltip :title="$t('api.mockAdv.title')">
      <Button type="text" size="small" :disabled="disabled">
        <template #icon>
          <icon-settings />
        </template>
      </Button>
    </Tooltip>
    <template #content>
      <div class="mock-advanced-form">
        <Row :gutter="[16, 12]">
          <Col :span="12">
            <div class="form-item">
              <label>{{ $t('api.mock.dataType') }}</label>
              <Select
                :value="localRule.fieldType"
                size="small"
                :disabled="disabled"
                :options="fieldTypeOptions"
                @change="(v) => updateField('fieldType', v as string)"
              />
            </div>
          </Col>
          <Col :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.ruleType') }}</label>
              <Select
                :value="localRule.ruleType"
                size="small"
                :disabled="disabled || isContainer"
                :options="applicableRuleTypes"
                @change="(v) => updateField('ruleType', v as string)"
              />
            </div>
          </Col>

          <Col :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.nullable') }}</label>
              <Switch
                :checked="localRule.nullable"
                size="small"
                :disabled="disabled"
                @change="(v: boolean) => updateField('nullable', v)"
              />
            </div>
          </Col>
          <Col :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.required') }}</label>
              <Switch
                :checked="localRule.required"
                size="small"
                :disabled="disabled"
                @change="(v: boolean) => updateField('required', v)"
              />
            </div>
          </Col>

          <Col :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.constant') }}</label>
              <Switch
                :checked="localRule.isConstant"
                size="small"
                :disabled="disabled || isContainer"
                @change="(v: boolean) => updateField('isConstant', v)"
              />
            </div>
          </Col>

          <Col v-if="showChoices" :span="24">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.choices') }}</label>
              <Input
                :value="localRule.choices"
                size="small"
                placeholder="A,B,C"
                :disabled="disabled"
                @update:value="(v: string) => updateField('choices', v)"
              />
            </div>
          </Col>

          <Col v-if="showFixedValue" :span="24">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.fixedValue') }}</label>
              <Input
                :value="localRule.fixedValue"
                size="small"
                :disabled="disabled"
                @update:value="(v: string) => updateField('fixedValue', v)"
              />
            </div>
          </Col>

          <Col v-if="showFormat" :span="24">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.format') }}</label>
              <AutoComplete
                :value="localRule.format"
                :placeholder="$t('api.mock.formatPlaceholder')"
                size="small"
                allow-clear
                :disabled="disabled"
                :options="formatPresets"
                @update:value="(v: string) => updateField('format', v)"
              />
            </div>
          </Col>

          <Col v-if="showTimestampUnit" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.unit') }}</label>
              <Select
                :value="localRule.format"
                size="small"
                :placeholder="$t('api.mockAdv.ms')"
                allow-clear
                :disabled="disabled"
                :options="timestampUnitOptions"
                @change="(v) => updateField('format', v as string)"
              />
            </div>
          </Col>

          <Col v-if="showCaseType" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mock.caseType') }}</label>
              <Select
                :value="localRule.caseType"
                size="small"
                :disabled="disabled"
                :options="caseTypeOptions"
                @change="(v) => updateField('caseType', v as string)"
              />
            </div>
          </Col>
          <Col v-if="showCaseType" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mock.length') }}</label>
              <InputNumber
                :value="localRule.length"
                size="small"
                :min="1"
                :max="1000"
                :disabled="disabled"
                @change="(v) => updateField('length', v as number)"
              />
            </div>
          </Col>

          <Col v-if="showLocale" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.locale') }}</label>
              <Select
                :value="localRule.locale"
                size="small"
                :disabled="disabled"
                :options="localeOptions"
                @change="(v) => updateField('locale', v as string)"
              />
            </div>
          </Col>

          <Col v-if="showLength" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.randomLength') }}</label>
              <InputNumber
                :value="localRule.length"
                size="small"
                :min="1"
                :max="1000"
                :disabled="disabled"
                @change="(v) => updateField('length', v as number)"
              />
            </div>
          </Col>
          <Col v-if="showLength" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.charset') }}</label>
              <Input
                :value="localRule.charset"
                size="small"
                placeholder="abcdefghijklmnopqrstuvwxyz0123456789"
                :disabled="disabled"
                @update:value="(v: string) => updateField('charset', v)"
              />
            </div>
          </Col>

          <Col v-if="showArrayConstraints" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.minItems') }}</label>
              <InputNumber
                :value="localRule.minItems"
                size="small"
                :min="0"
                :max="1000"
                :disabled="disabled"
                @change="(v) => updateField('minItems', v as number)"
              />
            </div>
          </Col>
          <Col v-if="showArrayConstraints" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.maxItems') }}</label>
              <InputNumber
                :value="localRule.maxItems"
                size="small"
                :min="0"
                :max="1000"
                :disabled="disabled"
                @change="(v) => updateField('maxItems', v as number)"
              />
            </div>
          </Col>
          <Col v-if="showArrayConstraints" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.uniqueItems') }}</label>
              <Switch
                :checked="localRule.uniqueItems"
                size="small"
                :disabled="disabled"
                @change="(v: boolean) => updateField('uniqueItems', v)"
              />
            </div>
          </Col>

          <Col v-if="showMinMaxLength" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.minLength') }}</label>
              <InputNumber
                :value="localRule.minLength"
                size="small"
                :min="0"
                :disabled="disabled"
                @change="(v) => updateField('minLength', v as number)"
              />
            </div>
          </Col>
          <Col v-if="showMinMaxLength" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.maxLength') }}</label>
              <InputNumber
                :value="localRule.maxLength"
                size="small"
                :min="0"
                :disabled="disabled"
                @change="(v) => updateField('maxLength', v as number)"
              />
            </div>
          </Col>

          <Col v-if="showPattern" :span="24">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.pattern') }}</label>
              <Input
                :value="localRule.pattern"
                size="small"
                :placeholder="$t('api.mockAdv.patternPlaceholder')"
                :disabled="disabled"
                @update:value="(v: string) => updateField('pattern', v)"
              />
            </div>
          </Col>

          <Col v-if="showMinMax" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mock.min') }}</label>
              <InputNumber
                :value="localRule.min"
                size="small"
                :disabled="disabled"
                @change="(v) => updateField('min', v as number)"
              />
            </div>
          </Col>
          <Col v-if="showMinMax" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mock.max') }}</label>
              <InputNumber
                :value="localRule.max"
                size="small"
                :disabled="disabled"
                @change="(v) => updateField('max', v as number)"
              />
            </div>
          </Col>

          <Col v-if="showScale" :span="12">
            <div class="form-item">
              <label>{{ $t('api.mockAdv.scale') }}</label>
              <InputNumber
                :value="localRule.scale"
                size="small"
                :min="0"
                :max="10"
                :disabled="disabled"
                @change="(v) => updateField('scale', v as number)"
              />
            </div>
          </Col>

          <Col v-if="showDefaultValue" :span="24">
            <div class="form-item">
              <label>{{ $t('api.sqlExtraction.colDefaultValue') }}</label>
              <Input
                :value="localRule.defaultValue"
                size="small"
                :placeholder="$t('api.mockAdv.defaultValuePlaceholder')"
                :disabled="disabled"
                @update:value="(v: string) => updateField('defaultValue', v)"
              />
            </div>
          </Col>

          <Col v-if="isTemplate" :span="24">
            <div class="form-item">
              <label>{{ $t('api.responseSchema.hiddenFields') }}</label>
              <Select
                :value="localRule.excludedFields"
                mode="tags"
                size="small"
                :placeholder="$t('api.mockAdv.excludedFieldsPlaceholder')"
                :disabled="disabled"
                allow-clear
                @update:value="(v) => updateField('excludedFields', v as string[])"
              />
            </div>
          </Col>
        </Row>
      </div>
    </template>
  </Popover>
</template>

<script setup lang="ts">
  import { computed, reactive, watch } from 'vue';
  import { AutoComplete, Button, Col, Input, InputNumber, Popover, Row, Select, Switch, Tooltip } from 'antdv-next';
  import { IconSettings } from '@/ui/icons';
  import { MockFieldRule } from '@/types/domain/api/requestModel/MockFieldRule';
  import { useI18n } from 'vue-i18n';

  interface Props {
    rule: MockFieldRule;
    disabled?: boolean;
  }

  const { t } = useI18n();

  const props = defineProps<Props>();

  const emit = defineEmits<{
    (e: 'update-field', field: keyof MockFieldRule, value: any): void;
  }>();

  const localRule = reactive<MockFieldRule>(new MockFieldRule());

  watch(
    () => props.rule,
    (newVal) => {
      Object.assign(localRule, newVal || new MockFieldRule());
    },
    { immediate: true, deep: true }
  );

  const fieldTypeOptions = [
    { label: 'string', value: 'STRING' },
    { label: 'int', value: 'INT' },
    { label: 'long', value: 'LONG' },
    { label: 'float', value: 'FLOAT' },
    { label: 'double', value: 'DOUBLE' },
    { label: 'boolean', value: 'BOOLEAN' },
    { label: 'Object', value: 'OBJECT' },
    { label: 'array', value: 'ARRAY' },
    { label: 'template', value: 'TEMPLATE' },
  ];

  const ruleTypeOptions = computed(() => [
    { label: t('api.mockType.cname'), value: 'cname', types: ['STRING'] },
    { label: t('api.mockType.ename'), value: 'ename', types: ['STRING'] },
    { label: t('api.mockType.name'), value: 'name', types: ['STRING'] },
    { label: t('api.mockType.phone'), value: 'phone', types: ['STRING'] },
    { label: t('api.mockType.email'), value: 'email', types: ['STRING'] },
    { label: t('api.mockType.idCard'), value: 'idCard', types: ['STRING'] },
    { label: t('api.mockType.bankcard'), value: 'bankcard', types: ['STRING'] },
    { label: t('api.mockType.character'), value: 'character', types: ['STRING'] },
    { label: t('api.mockType.text'), value: 'text', types: ['STRING'] },
    { label: 'UUID', value: 'uuid', types: ['STRING'] },
    { label: t('api.mockType.int'), value: 'int', types: ['INT'] },
    { label: t('api.mockType.long'), value: 'long', types: ['LONG'] },
    { label: t('api.mockType.float'), value: 'float', types: ['FLOAT'] },
    { label: t('api.mockType.double'), value: 'double', types: ['DOUBLE'] },
    { label: t('api.mockType.boolean'), value: 'boolean', types: ['BOOLEAN'] },
    { label: t('api.mockType.timestamp'), value: 'timestamp', types: ['STRING', 'INT', 'LONG'] },
    { label: t('api.mockType.date'), value: 'date', types: ['STRING'] },
    { label: t('api.mockType.datetime'), value: 'datetime', types: ['STRING'] },
    { label: t('api.mockType.time'), value: 'time', types: ['STRING'] },
    { label: t('api.mockType.choice'), value: 'choice', types: ['STRING'] },
    { label: t('api.mockType.company'), value: 'company', types: ['STRING'] },
    { label: t('api.mockType.address'), value: 'address', types: ['STRING'] },
    {
      label: t('api.mockType.fixed'),
      value: 'fixed',
      types: ['STRING', 'INT', 'LONG', 'FLOAT', 'DOUBLE', 'BOOLEAN'],
    },
    { label: t('api.mockType.null'), value: 'null', types: ['STRING', 'INT', 'LONG', 'FLOAT', 'DOUBLE', 'BOOLEAN', 'OBJECT'] },
  ]);

  const isContainer = computed(() => {
    const ft = localRule.fieldType;
    return ft === 'OBJECT' || ft === 'ARRAY';
  });

  const applicableRuleTypes = computed(() => {
    const ft = localRule.fieldType;
    if (!ft || ft === 'ARRAY' || ft === 'OBJECT') return [];
    return ruleTypeOptions.value.filter((rt) => rt.types.includes(ft));
  });

  const timestampUnitOptions = computed(() => [
    { label: t('api.mockAdv.msOption'), value: 'ms' },
    { label: t('api.mockAdv.sOption'), value: 's' },
    { label: t('api.mockAdv.nsOption'), value: 'ns' },
  ]);

  const caseTypeOptions = computed(() => [
    { label: t('api.mockAdv.lower'), value: 'lower' },
    { label: t('api.mockAdv.upper'), value: 'upper' },
    { label: t('api.mockType.catNumber'), value: 'number' },
    { label: t('api.mockAdv.mixed'), value: 'mixed' },
  ]);

  const localeOptions = computed(() => [
    { label: t('api.mock.localeZh'), value: 'zh' },
    { label: t('api.mock.localeEn'), value: 'en' },
  ]);

  const showChoices = computed(() => localRule.ruleType === 'choice');

  const showFixedValue = computed(
    () => localRule.isConstant && !isContainer.value
  );

  const showFormat = computed(() => {
    const rt = localRule.ruleType;
    return rt === 'date' || rt === 'datetime' || rt === 'time';
  });

  const formatPresets = computed(() => {
    switch (localRule.ruleType) {
      case 'date':
        return [
          { label: 'yyyy-MM-dd', value: 'yyyy-MM-dd' },
          { label: 'yyyy/MM/dd', value: 'yyyy/MM/dd' },
          { label: 'yyyyMMdd', value: 'yyyyMMdd' },
          { label: 'yyyy年MM月dd日', value: 'yyyy年MM月dd日' },
        ];
      case 'time':
        return [
          { label: 'HH:mm:ss', value: 'HH:mm:ss' },
          { label: 'HH:mm', value: 'HH:mm' },
          { label: 'HH时mm分ss秒', value: 'HH时mm分ss秒' },
          { label: 'HHmmss', value: 'HHmmss' },
        ];
      case 'datetime':
      default:
        return [
          { label: 'yyyy-MM-dd HH:mm:ss', value: 'yyyy-MM-dd HH:mm:ss' },
          { label: 'yyyy/MM/dd HH:mm:ss', value: 'yyyy/MM/dd HH:mm:ss' },
          { label: "yyyy-MM-dd'T'HH:mm:ss'Z'", value: "yyyy-MM-dd'T'HH:mm:ss'Z'" },
          { label: 'yyyy-MM-dd HH:mm:ss.SSS', value: 'yyyy-MM-dd HH:mm:ss.SSS' },
        ];
    }
  });

  const showLength = computed(() => localRule.ruleType === 'text');

  const showLocale = computed(() =>
    ['name', 'company', 'address'].includes(localRule.ruleType || '')
  );

  const showArrayConstraints = computed(() => localRule.fieldType === 'ARRAY');

  const showMinMaxLength = computed(() =>
    ['text', 'character'].includes(localRule.ruleType || '')
  );

  const showTimestampUnit = computed(() => localRule.ruleType === 'timestamp');

  const showCaseType = computed(() => localRule.ruleType === 'character');

  const showPattern = computed(() => localRule.fieldType === 'STRING');

  const showMinMax = computed(() => {
    const ft = localRule.fieldType;
    return ['INT', 'LONG', 'FLOAT', 'DOUBLE'].includes(ft || '');
  });

  const showScale = computed(() => {
    const ft = localRule.fieldType;
    return ft === 'FLOAT' || ft === 'DOUBLE';
  });

  const showDefaultValue = computed(() => !isContainer.value);

  const isTemplate = computed(() => localRule.fieldType === 'TEMPLATE');

  function updateField(field: keyof MockFieldRule, value: any) {
    (localRule as any)[field] = value;
    emit('update-field', field, value);
  }

  function onVisibleChange(visible: boolean) {
    if (!visible) {
      Object.assign(localRule, props.rule || new MockFieldRule());
    }
  }
</script>

<style scoped>
  .mock-advanced-form label {
    display: block;
    font-size: 12px;
    color: #666;
    margin-bottom: 4px;
  }

  .mock-advanced-form :deep(.ant-input),
  .mock-advanced-form :deep(.ant-input-affix-wrapper),
  .mock-advanced-form :deep(.ant-select),
  .mock-advanced-form :deep(.ant-input-number) {
    width: 100%;
  }
</style>
