<template>
  <Modal
      v-model:open="visible"
      :title="$t('api.template.insertTitle')"
      :ok-button-props="{ disabled: !canInsert }"
      @ok="handleOk"
      @cancel="handleCancel"
  >
    <Spin :spinning="loading" :description="$t('api.common.loading')">
      <Form :model="form" layout="vertical">
        <FormItem :label="$t('api.template.selectTemplate')" name="templateId" required>
          <Select
              v-model:value="form.templateId"
              :placeholder="$t('api.template.selectPlaceholder')"
              :options="templateOptions"
          />
        </FormItem>

        <FormItem :label="$t('api.template.genMode')">
          <RadioGroup v-model:value="form.mode">
            <Radio value="single">{{ $t('api.template.single') }}</Radio>
            <Radio v-if="allowBatch !== false" value="batch">{{ $t('api.template.batch') }}</Radio>
          </RadioGroup>
        </FormItem>

        <FormItem v-if="form.mode === 'batch'" :label="$t('api.template.count')">
          <InputNumber v-model:value="form.count" :min="1" :max="1000"/>
        </FormItem>

        <FormItem :label="$t('api.template.preview')">
          <Input :value="previewExpression" readonly/>
        </FormItem>
      </Form>
    </Spin>
  </Modal>
</template>

<script setup lang="ts">
import {computed, reactive, ref, watch} from 'vue';
import {App, Form, FormItem, Input, InputNumber, Modal, Radio, RadioGroup, Select, Spin} from 'antdv-next';
import {useI18n} from 'vue-i18n';
import {DataTemplate} from '@/types/domain/api/DataTemplate';
import {getDataTemplateList} from '@/api/MyApi/dataTemplate';
import useProjectStore from '@/store/modules/project';

interface Props {
  visible?: boolean;
  allowBatch?: boolean;
}

const {t} = useI18n();
const {message} = App.useApp();

const props = defineProps<Props>();
const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'select', expression: string): void;
}>();

const visible = computed({
  get: () => props.visible ?? false,
  set: (val) => emit('update:visible', val)
});

const projectStore = useProjectStore();
const templateList = ref<DataTemplate[]>([]);
const loading = ref(false);

const form = reactive({
  templateId: undefined as number | undefined,
  mode: 'single' as 'single' | 'batch',
  count: 5
});

const canInsert = computed(() => !!form.templateId);

const templateOptions = computed(() =>
  templateList.value.map((item) => ({label: item.templateName, value: item.id}))
);

const previewExpression = computed(() => {
  if (!form.templateId) return '';
  if (form.mode === 'batch') {
    return `{{__TEMPLATE_BATCH(${form.templateId}, ${form.count})__}}`;
  }
  return `{{__TEMPLATE(${form.templateId})__}}`;
});

const loadTemplates = async () => {
  const projectId = projectStore.getProjectId;
  if (!projectId) return;
  loading.value = true;
  try {
    const {data} = await getDataTemplateList(projectId);
    templateList.value = data || [];
  } catch (e) {
    message.error(t('api.template.loadFailed'));
  } finally {
    loading.value = false;
  }
};

watch(() => visible.value, (val) => {
  if (val) {
    loadTemplates();
    form.templateId = undefined;
    form.mode = 'single';
    form.count = 5;
  }
});

const handleOk = () => {
  emit('select', previewExpression.value);
  visible.value = false;
};

const handleCancel = () => {
  visible.value = false;
};
</script>
