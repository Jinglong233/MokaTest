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
              @change="() => handleUpdate(record, index)"
          />
        </template>
        <template v-else-if="column.key === 'name'">
          <span class="param-name">{{ record.name }}</span>
        </template>
        <template v-else-if="column.key === 'value'">
          <span class="param-value">{{ record.value }}</span>
        </template>
        <template v-else-if="column.key === 'operation'">
          <Space>
            <Button :disabled="disabled" type="text" size="small" @click="editRow(index)">
              <template #icon>
                <icon-edit/>
              </template>
            </Button>
            <Button :disabled="disabled" type="text" danger size="small" @click="deleteRow(index)">
              <template #icon>
                <icon-delete/>
              </template>
            </Button>
          </Space>
        </template>
      </template>
    </Table>
    <Button :disabled="disabled" type="dashed" block @click="openAddModal" style="margin-top: 10px">
      <template #icon>
        <icon-plus/>
      </template>
      {{ $t('components.paramTable.add') }}
    </Button>

    <!-- 添加/编辑参数弹窗 -->
    <Modal
        v-model:open="modalVisible"
        :title="modalTitle"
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
          <Switch v-model:checked="formData.disabled" :checked-value="false" :un-checked-value="true" :disabled="disabled"/>
          <span style="margin-left: 8px">{{ formData.disabled ? $t('components.paramTable.disabled') : $t('components.paramTable.enabled') }}</span>
        </FormItem>
      </Form>
    </Modal>
  </div>
</template>

<script setup lang="ts">
import {ref, reactive, watch, computed} from 'vue'
import {IconPlus, IconEdit, IconDelete} from '@arco-design/web-vue/es/icon'
import {App, Button, Form, FormItem, Input, Modal, Space, Switch, Table} from 'antdv-next'
import {useI18n} from 'vue-i18n'
import {GlobalRequestVarType} from "@/types/domain/api/apiEnum/GlobalRequestVarType";

const {t} = useI18n()
const {message, modal} = App.useApp()

const props = defineProps<{
  type?: GlobalRequestVarType
  teamId?: number
  data?: any[]
  disabled?: boolean
}>()

const columns = computed(() => [
  {title: t('components.paramTable.status'), key: 'status', width: '10%'},
  {title: t('components.paramTable.name'), key: 'name', width: '35%'},
  {title: t('components.paramTable.value'), key: 'value', width: '35%'},
  {title: t('qa.common.operation'), key: 'operation', width: '20%'}
])

const tableData = ref<any[]>([])
const modalVisible = ref(false)
const editIndex = ref(-1)
const editId = ref<number | null>(null)

const modalTitle = computed(() =>
    editIndex.value >= 0 ? t('components.paramTable.edit') : t('components.paramTable.add'))

const formData = reactive({
  name: '',
  value: '',
  disabled: false
})

const emit = defineEmits(['add', 'update', 'delete'])

// 监听外部传入的数据
watch(() => props.data, (newData) => {
  if (newData) {
    tableData.value = [...newData]
  }
}, {immediate: true, deep: true})

const openAddModal = () => {
  editIndex.value = -1
  editId.value = null
  formData.name = ''
  formData.value = ''
  formData.disabled = false
  modalVisible.value = true
}

const editRow = (index: number) => {
  const row = tableData.value[index]
  if (row) {
    editIndex.value = index
    editId.value = row.id
    formData.name = row.name
    formData.value = row.value
    formData.disabled = row.disabled || false
    modalVisible.value = true
  }
}

const deleteRow = (index: number) => {
  if (props.disabled) return
  const row = tableData.value[index]
  modal.confirm({
    title: t('components.common.deleteTitle'),
    content: t('components.paramTable.deleteContent', {name: row.name}),
    onOk: () => {
      if (props.type && row.id) {
        // 全局参数：触发删除事件
        emit('delete', props.type, row.id)
      }
      tableData.value.splice(index, 1)
      message.success(t('components.common.deleteSuccess'))
    }
  })
}

const handleUpdate = (record: any, index: number) => {
  if (props.disabled) return
  if (props.type && record.id) {
    // 全局参数：触发更新事件
    emit('update', props.type, record.id, {
      name: record.name,
      value: record.value,
      disabled: record.disabled
    })
  }
}

const handleModalOk = () => {
  if (props.disabled) return
  if (!formData.name.trim()) {
    message.warning(t('components.paramTable.namePlaceholder'))
    return
  }

  if (editIndex.value >= 0) {
    // 编辑模式
    const updatedData = {
      ...tableData.value[editIndex.value],
      name: formData.name,
      value: formData.value,
      disabled: formData.disabled
    }
    tableData.value[editIndex.value] = updatedData

    if (props.type && editId.value) {
      // 全局参数：触发更新事件
      emit('update', props.type, editId.value, {
        name: formData.name,
        value: formData.value,
        disabled: formData.disabled
      })
    }
    message.success(t('components.paramTable.updateSuccess'))
  } else {

    if (props.type) {
      // 全局参数：触发新增事件
      emit('add', props.type, {
        name: formData.name,
        value: formData.value,
        disabled: formData.disabled
      })
    } else {
      // 环境参数：直接添加
      tableData.value.push({
        id: null,
        name: formData.name,
        value: formData.value,
        disabled: formData.disabled
      })
      message.success(t('components.common.addSuccess'))
    }
  }
}

// Arco 弹窗点击确定后总会关闭，这里保持一致
const handleModalOkWrapper = () => {
  handleModalOk()
  modalVisible.value = false
}

const handleModalCancel = () => {
  modalVisible.value = false
}

const getData = () => tableData.value

const setData = (data: any[]) => {
  tableData.value = data && data.length ? [...data] : []
}

const addRow = (param?: { name: string; value: string; disabled?: boolean }) => {
  if (param) {
    if (props.type) {
      // 全局参数：触发新增事件
      emit('add', props.type, {
        name: param.name,
        value: param.value,
        disabled: param.disabled || false
      })
    } else {
      tableData.value.push({
        name: param.name,
        value: param.value,
        disabled: param.disabled !== undefined ? param.disabled : false
      })
    }
  } else {
    openAddModal()
  }
}

defineExpose({getData, setData, addRow, openAddModal})
</script>

<style scoped lang="scss">
.parameter-table {
  .param-name,
  .param-value {
    word-break: break-all;
    white-space: normal;
    line-height: 1.5;
  }
}
</style>
