<template>
  <div class="parameter-table">
    <Table :columns="columns" :data-source="tableData" bordered :pagination="false">
      <template #bodyCell="{ column, record, index }">
        <template v-if="column.key === 'status'">
          <Switch
            size="small"
            v-model:checked="record.disabled"
            :checked-value="false"
            :un-checked-value="true"
            :disabled="disabled"
            @change="() => handleUpdate(index, record)"
          />
        </template>
        <template v-else-if="column.key === 'name'">
          <Input
            v-model:value="record.name"
            :placeholder="$t('components.paramTable.name')"
            :disabled="disabled"
            @blur="() => handleUpdate(index, record)"
          />
        </template>
        <template v-else-if="column.key === 'value'">
          <Input
            v-model:value="record.value"
            :placeholder="$t('components.paramTable.value')"
            :disabled="disabled"
            @blur="() => handleUpdate(index, record)"
          />
        </template>
        <template v-else-if="column.key === 'operation'">
          <Space>
            <Button
              :disabled="disabled"
              type="text"
              danger
              size="small"
              @click="deleteRow(index)"
            >
              <template #icon>
                <icon-delete />
              </template>
            </Button>
          </Space>
        </template>
      </template>
    </Table>
    <Button :disabled="disabled" type="dashed" block @click="openAddModal" style="margin-top: 10px">
      <template #icon>
        <icon-plus />
      </template>
      {{ $t('components.paramTable.add') }}
    </Button>

    <!-- 添加参数弹窗 -->
    <Modal
      v-model:open="modalVisible"
      :title="$t('components.paramTable.add')"
      width="500px"
      @ok="handleModalOkWrapper"
      @cancel="handleModalCancel"
    >
      <Form :model="formData" layout="vertical">
        <FormItem :label="$t('components.paramTable.name')" required>
          <Input
            v-model:value="formData.name"
            :placeholder="$t('components.paramTable.namePlaceholder')"
            allow-clear
            :disabled="disabled"
          />
        </FormItem>
        <FormItem :label="$t('components.paramTable.value')">
          <Input
            v-model:value="formData.value"
            :placeholder="$t('components.paramTable.valuePlaceholder')"
            allow-clear
            :disabled="disabled"
          />
        </FormItem>
        <FormItem :label="$t('components.paramTable.status')">
          <Switch
            v-model:checked="formData.disabled"
            :checked-value="false"
            :un-checked-value="true"
            :disabled="disabled"
          />
          <span style="margin-left: 8px">{{
            formData.disabled ? $t('components.paramTable.disabled') : $t('components.paramTable.enabled')
          }}</span>
        </FormItem>
      </Form>
    </Modal>
  </div>
</template>

<script setup lang="ts">
  import { ref, computed } from 'vue';
  import { IconPlus, IconDelete } from '@arco-design/web-vue/es/icon';
  import { App, Button, Form, FormItem, Input, Modal, Space, Switch, Table } from 'antdv-next';
  import { useI18n } from 'vue-i18n';
  import { RequestParameter } from '@/types/domain/api/requestModel/RequestParameter';

  const { t } = useI18n();
  const { message, modal } = App.useApp();

  const props = defineProps<{
    fieldName: string;
    disabled?: boolean;
  }>();

  const columns = computed(() => [
    { title: t('components.paramTable.status'), key: 'status', width: '10%' },
    { title: t('components.paramTable.name'), key: 'name', width: '40%' },
    { title: t('components.paramTable.value'), key: 'value', width: '40%' },
    { title: t('qa.common.operation'), key: 'operation', width: '10%' },
  ]);

  const tableData = ref<any[]>([]);
  const modalVisible = ref(false);

  const formData = ref(new RequestParameter());

  const emit = defineEmits(['add', 'update', 'delete']);

  const openAddModal = () => {
    if (props.disabled) return;
    formData.value = new RequestParameter();
    modalVisible.value = true;
  };

  const deleteRow = (index: number) => {
    if (props.disabled) return;
    const row = tableData.value[index];
    modal.confirm({
      title: t('components.common.deleteTitle'),
      content: t('components.paramTable.deleteContent', { name: row.name }),
      onOk: () => {
        emit('delete', props.fieldName, index);
      },
    });
  };

  const handleUpdate = (index: number, record: any) => {
    if (props.disabled) return;
    emit('update', props.fieldName, index, {
      name: record.name,
      value: record.value,
      disabled: record.disabled,
    });
  };

  const handleModalOk = () => {
    if (props.disabled) return;
    if (!formData.value.name.trim()) {
      message.warning(t('components.paramTable.namePlaceholder'));
      return;
    }

    emit('add', props.fieldName, {
      name: formData.value.name,
      value: formData.value.value,
      disabled: formData.value.disabled,
    });
  };

  // Arco 弹窗点击确定后总会关闭，这里保持一致
  const handleModalOkWrapper = () => {
    handleModalOk();
    modalVisible.value = false;
  };

  const handleModalCancel = () => {
    modalVisible.value = false;
  };

  const getData = () => tableData.value;

  const setData = (data: any[]) => {
    tableData.value = data && data.length ? [...data] : [];
  };

  defineExpose({ getData, setData });
</script>

<style scoped lang="scss"></style>
