<template>
  <div class="response-schema-panel">
    <div class="form-item">
      <div class="form-label">{{ $t('api.responseSchema.modeLabel') }}</div>
      <RadioGroup
          :value="local.mode"
          :disabled="disabled"
          @change="(e) => updateField('mode', e.target.value as ResponseSchema['mode'])"
      >
        <Radio value="NONE">{{ $t('api.responseSchema.modeNone') }}</Radio>
        <Radio value="TEMPLATE">{{ $t('api.responseSchema.modeTemplate') }}</Radio>
        <Radio value="INLINE">{{ $t('api.responseSchema.modeInline') }}</Radio>
      </RadioGroup>
    </div>

    <!-- 绑定数据模板 -->
    <template v-if="local.mode === 'TEMPLATE'">
      <div class="form-item">
        <div class="form-label">{{ $t('api.responseSchema.templateLabel') }}<span class="required-mark">*</span></div>
        <Select
            :value="local.templateId"
            :placeholder="$t('api.template.selectPlaceholder')"
            :disabled="disabled"
            allow-clear
            :options="templateList.map((tmpl) => ({label: tmpl.templateName, value: tmpl.id}))"
            @change="(v) => updateField('templateId', v as number)"
        />
      </div>

      <div class="form-item">
        <div class="form-label">{{ $t('api.responseSchema.hiddenFields') }}</div>
        <Select
            :value="local.hiddenFields"
            mode="tags"
            :placeholder="$t('api.responseSchema.hiddenFieldsPlaceholder')"
            :disabled="disabled"
            allow-clear
            style="width: 100%"
            @change="(v) => updateField('hiddenFields', v as string[])"
        />
      </div>

      <div class="form-item">
        <div class="form-label">
          {{ $t('api.responseSchema.overrideFields') }}
          <span class="override-tip">{{ $t('api.responseSchema.overrideTip') }}</span>
        </div>
        <MockFieldTreeNode
            v-model="overrideRoot"
            :template-list="templateList"
            :disabled="disabled"
            :root-label="$t('api.responseSchema.overrideFields')"
            @change="emitUpdate"
        />
      </div>
    </template>

    <!-- 内联定义 -->
    <template v-else-if="local.mode === 'INLINE'">
      <div class="form-item">
        <div class="form-label">{{ $t('api.responseSchema.schemaLabel') }}</div>
        <MockFieldTreeNode
            :model-value="inlineSchema"
            :template-list="templateList"
            :disabled="disabled"
            :root-label="$t('api.responseSchema.rootLabel')"
            @update:model-value="(v) => updateField('schema', v)"
        />
      </div>
    </template>

    <div class="form-item" v-if="!hideValidate">
      <div class="form-label">{{ $t('api.responseSchema.validateLabel') }}</div>
      <div class="validate-row">
        <Switch
            :checked="local.validateEnabled"
            :disabled="disabled"
            @change="(v) => updateField('validateEnabled', v as boolean)"
        />
        <span class="validate-tip">{{ $t('api.responseSchema.validateTip') }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
  import { ref, reactive, computed, watch, onMounted } from 'vue';
  import { App, Radio, RadioGroup, Select, Switch } from 'antdv-next';
  import { useI18n } from 'vue-i18n';
  import { ResponseSchema } from '@/types/domain/api/requestModel/ResponseSchema';
  import { MockFieldRule } from '@/types/domain/api/requestModel/MockFieldRule';
  import { DataTemplate } from '@/types/domain/api/DataTemplate';
  import { getDataTemplateList } from '@/api/MyApi/dataTemplate';
  import useProjectStore from '@/store/modules/project';
  import MockFieldTreeNode from './MockFieldTreeNode.vue';

  interface Props {
    modelValue?: ResponseSchema;
    disabled?: boolean;
    templateList?: DataTemplate[];
    /** 隐藏「执行时校验响应结构」开关（请求 Body 绑定场景用，校验只对响应有意义） */
    hideValidate?: boolean;
  }

  const props = withDefaults(defineProps<Props>(), {
    disabled: false,
  });

  const emit = defineEmits<{
    (e: 'update:modelValue', value: ResponseSchema): void;
    (e: 'change'): void;
  }>();

  const { t } = useI18n();
  const { message } = App.useApp();

  const projectStore = useProjectStore();

  // 父组件未传模板列表时自行加载（与 TemplateDataSelector 一致）
  const innerTemplateList = ref<DataTemplate[]>([]);
  const templateList = computed(() => props.templateList ?? innerTemplateList.value);

  const loadTemplates = async () => {
    const projectId = projectStore.getProjectId;
    if (!projectId) return;
    try {
      const {data} = await getDataTemplateList(projectId);
      innerTemplateList.value = data || [];
    } catch (e) {
      message.error(t('api.template.loadFailed'));
    }
  };

  onMounted(() => {
    if (!props.templateList) {
      loadTemplates();
    }
  });

  const local = reactive<ResponseSchema>(new ResponseSchema());

  watch(
    () => props.modelValue,
    (newVal) => {
      const merged = new ResponseSchema();
      Object.assign(merged, newVal || {});
      if (!merged.hiddenFields) merged.hiddenFields = [];
      if (!merged.overrideFields) merged.overrideFields = [];
      Object.assign(local, merged);
    },
    { immediate: true, deep: true }
  );

  function updateField(field: keyof ResponseSchema, value: any) {
    (local as any)[field] = value;
    emitUpdate();
  }

  function emitUpdate() {
    emit('update:modelValue', JSON.parse(JSON.stringify(local)) as ResponseSchema);
    emit('change');
  }

  // 覆盖字段：包装成一个 OBJECT 根节点，children 即 overrideFields，双向同步
  const overrideRoot = computed<MockFieldRule>({
    get: () => {
      const root = new MockFieldRule(true);
      root.children = (local.overrideFields || []).map((r) =>
        JSON.parse(JSON.stringify(r))
      );
      return root;
    },
    set: (root: MockFieldRule) => {
      local.overrideFields = (root?.children || []).map((r) =>
        JSON.parse(JSON.stringify(r))
      );
      emitUpdate();
    },
  });

  // 内联定义：schema 为空时给一个 OBJECT 根节点
  const inlineSchema = computed<MockFieldRule>(() => {
    if (local.schema) return local.schema;
    return new MockFieldRule(true);
  });
</script>

<style scoped>
  .response-schema-panel {
    width: 100%;
  }

  .form-item {
    margin-bottom: 16px;
  }

  .form-label {
    font-size: 13px;
    color: var(--color-text-1);
    margin-bottom: 6px;
  }

  .required-mark {
    color: #f53f3f;
    margin-left: 2px;
  }

  .override-tip {
    font-size: 12px;
    color: var(--color-text-3);
    font-weight: normal;
  }

  .validate-row {
    display: flex;
    align-items: center;
  }

  .validate-tip {
    margin-left: 8px;
    font-size: 12px;
    color: var(--color-text-3);
  }
</style>
