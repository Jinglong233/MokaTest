<template>
  <Modal
    :open="visible"
    :title="$t('api.swagger.title')"
    :mask-closable="false"
    :keyboard="false"
    :confirm-loading="loading"
    @ok="handleSubmit"
    @cancel="handleClose"
    @update:open="(v: boolean) => emit('update:visible', v)"
  >
    <template #footer>
      <template v-if="result">
        <Button type="primary" @click="handleClose">{{ t('api.common.confirm') }}</Button>
      </template>
      <template v-else>
        <Button @click="handleClose">{{ t('qa.common.cancel') }}</Button>
        <Button type="primary" :loading="loading" @click="handleSubmit">{{ t('api.swagger.startImport') }}</Button>
      </template>
    </template>
    <Spin :spinning="loading" :description="$t('api.swagger.importing')">
      <template v-if="!result">
        <Tabs v-model:active-key="activeTab" :styles="{ body: { height: '112px', overflow: 'auto' } }">
          <TabPane key="file" :tab="$t('api.swagger.tabFile')">
            <Form :model="formState" layout="vertical">
              <FormItem :label="$t('api.swagger.fileLabel')" required>
                <Upload
                  :auto-upload="false"
                  :max-count="1"
                  accept=".json,.yaml,.yml"
                  :show-upload-list="false"
                  :before-upload="() => false"
                  @change="handleFileChange"
                >
                  <Button>
                    <template #icon><icon-upload /></template>
                    {{ $t('api.swagger.chooseFile') }}
                  </Button>
                </Upload>
                <div v-if="fileName" class="file-name">{{ $t('api.swagger.fileSelected', {name: fileName}) }}</div>
              </FormItem>
            </Form>
          </TabPane>
          <TabPane key="url" :tab="$t('api.swagger.tabUrl')">
            <Form :model="formState" layout="vertical">
              <FormItem label="Swagger URL" required>
                <Input
                  :value="url"
                  placeholder="https://petstore.swagger.io/v2/swagger.json"
                  allow-clear
                  @update:value="(val: string) => (url = val)"
                />
              </FormItem>
            </Form>
          </TabPane>
        </Tabs>

        <Form :model="formState" layout="vertical" class="import-options">
          <FormItem :label="$t('api.swagger.targetFolder')">
            <TreeSelect
              :value="parentId"
              :tree-data="folderList"
              :placeholder="$t('api.swagger.targetFolderPlaceholder')"
              :field-names="{ label: 'apiName', value: 'id' }"
              allow-clear
              style="width: 100%"
              @update:value="(val: number) => (parentId = val)"
            />
          </FormItem>
          <FormItem :label="$t('api.swagger.groupByTags')">
            <Switch :checked="groupByTags" @change="(val: boolean) => (groupByTags = val)" />
            <span class="switch-tip">{{ $t('api.swagger.groupByTagsTip') }}</span>
          </FormItem>
          <FormItem :label="$t('api.swagger.overwrite')">
            <Switch :checked="overwrite" @change="(val: boolean) => (overwrite = val)" />
            <span class="switch-tip">{{ $t('api.swagger.overwriteTip') }}</span>
          </FormItem>
        </Form>
      </template>

      <template v-else>
        <Alert type="success" :message="$t('api.swagger.done')" show-icon>
          <template #description>
            {{ $t('api.swagger.doneContent', {interfaceCount: result.interfaceCount, overwrittenCount: result.overwrittenCount, folderCount: result.folderCount, skippedCount: result.skippedCount}) }}
          </template>
        </Alert>
        <Table
          v-if="result.skippedCount > 0"
          class="skipped-table"
          :data-source="result.skipped || []"
          :pagination="false"
          size="small"
          :bordered="true"
          :columns="skippedColumns"
          :row-key="(r: any) => r.path + r.method"
        />
      </template>
    </Spin>
  </Modal>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { Alert, App, Button, Form, FormItem, Input, Modal, Spin, Switch, Table, TabPane, Tabs, Upload } from 'antdv-next';
import TreeSelect from '@/components/common/SafeTreeSelect.vue';
import { IconUpload } from '@/ui/icons';
import { importSwagger } from '@/api/MyApi/apiInterface';
import { ApiFolderTreeVO } from '@/types/domain/api/vo/ApiFolderTreeVO';
import { SwaggerImportResultVO } from '@/types/domain/api/vo/SwaggerImportResultVO';
import { useProjectStore } from '@/store';
import useTeamStore from '@/store/modules/team';
import { useI18n } from 'vue-i18n';

const { t } = useI18n();
const { message } = App.useApp();

const props = defineProps<{
  visible: boolean;
  folderList: ApiFolderTreeVO[];
}>();

const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'success'): void;
}>();

const projectStore = useProjectStore();
const teamStore = useTeamStore();

const activeTab = ref<'file' | 'url'>('file');
const file = ref<File | null>(null);
const fileName = computed(() => file.value?.name || '');
const url = ref('');
const parentId = ref<number>(0);
const groupByTags = ref(true);
const overwrite = ref(false);
const loading = ref(false);
const result = ref<SwaggerImportResultVO | null>(null);

// 用于 Form 绑定，避免单个字段校验
const formState = reactive({
  activeTab,
  url,
  parentId,
  groupByTags,
  overwrite,
});

const skippedColumns = computed(() => [
  { title: t('api.swagger.colPath'), dataIndex: 'path' },
  { title: t('api.swagger.colMethod'), dataIndex: 'method', width: 80 },
  { title: t('api.swagger.colReason'), dataIndex: 'reason' },
]);

const reset = () => {
  activeTab.value = 'file';
  file.value = null;
  url.value = '';
  parentId.value = 0;
  groupByTags.value = true;
  overwrite.value = false;
  result.value = null;
  loading.value = false;
};

watch(
  () => props.visible,
  (v) => {
    if (v) {
      reset();
    }
  }
);

const handleFileChange = (info: any) => {
  const item = info?.fileList?.[info.fileList.length - 1] || info?.file;
  file.value = item?.originFileObj || null;
};

const handleSubmit = async () => {
  if (result.value) {
    handleClose();
    return;
  }

  if (activeTab.value === 'file' && !file.value) {
    message.error(t('api.swagger.fileRequired'));
    return;
  }
  if (activeTab.value === 'url' && !url.value.trim()) {
    message.error(t('api.swagger.urlRequired'));
    return;
  }

  const formData = new FormData();
  formData.append('projectId', String(projectStore.getProjectId ?? ''));
  formData.append('teamId', String(teamStore.getTeamId ?? 0));
  formData.append('parentId', String(parentId.value ?? 0));
  formData.append('groupByTags', String(groupByTags.value));
  formData.append('overwrite', String(overwrite.value));
  if (activeTab.value === 'file' && file.value) {
    formData.append('file', file.value);
  } else {
    formData.append('url', url.value.trim());
  }

  loading.value = true;
  try {
    const res: any = await importSwagger(formData);
    if (res.code === 200) {
      result.value = res.data as SwaggerImportResultVO;
      message.success(t('api.swagger.importSuccess'));
      emit('success');
    } else {
      message.error(res.msg || t('api.swagger.importFailed'));
    }
  } catch (err: any) {
    message.error(err?.msg || err?.response?.data?.msg || err?.message || t('api.swagger.importError'));
  } finally {
    loading.value = false;
  }
};

const handleClose = () => {
  emit('update:visible', false);
};
</script>

<style scoped>
.file-name {
  margin-top: 8px;
  color: var(--color-text-2);
  font-size: 12px;
}
.import-options {
  margin-top: 16px;
}
.switch-tip {
  margin-left: 8px;
  color: var(--color-text-3);
  font-size: 12px;
}
.skipped-table {
  margin-top: 16px;
}
</style>
