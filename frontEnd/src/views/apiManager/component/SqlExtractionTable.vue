<template>
  <div class="sql-extraction-table">
    <Table :columns="columns" :data-source="tableData" bordered :pagination="false" size="small" :row-key="getRowKey">
      <template #bodyCell="{ column, record, index }">
        <template v-if="column.key === 'status'">
          <Switch
              size="small"
              :checked="!record.disabled"
              :disabled="disabled"
              @change="(val: boolean) => { record.disabled = !val; onDataChange(); }"
          />
        </template>
        <template v-else-if="column.key === 'variableName'">
          <Input
              :value="record.variableName"
              :placeholder="$t('api.sqlExtraction.variableNamePlaceholder')"
              size="small"
              :disabled="disabled"
              @update:value="(val: string) => { record.variableName = val; onDataChange(); }"
          />
        </template>
        <template v-else-if="column.key === 'columnName'">
          <Input
              :value="record.columnName"
              :placeholder="$t('api.sqlExtraction.columnNamePlaceholder')"
              size="small"
              :disabled="disabled"
              @update:value="(val: string) => { record.columnName = val; onDataChange(); }"
          />
        </template>
        <template v-else-if="column.key === 'jsonPath'">
          <Tooltip :title="$t('api.sqlExtraction.jsonPathTip')" placement="top">
            <Input
                :value="record.jsonPath"
                :placeholder="$t('api.sqlAssertion.jsonPathPlaceholder')"
                size="small"
                :disabled="disabled"
                @update:value="(val: string) => { record.jsonPath = val; onDataChange(); }"
            />
          </Tooltip>
        </template>
        <template v-else-if="column.key === 'rowIndex'">
          <InputNumber
              :value="record.rowIndex"
              :min="0"
              placeholder="0"
              size="small"
              :disabled="disabled"
              style="width: 100%"
              @change="(val: number | null) => { record.rowIndex = val as number; onDataChange(); }"
          />
        </template>
        <template v-else-if="column.key === 'defaultValue'">
          <Input
              :value="record.defaultValue"
              :placeholder="$t('api.sqlExtraction.defaultValuePlaceholder')"
              size="small"
              :disabled="disabled"
              @update:value="(val: string) => { record.defaultValue = val; onDataChange(); }"
          />
        </template>
        <template v-else-if="column.key === 'description'">
          <Input
              :value="record.description"
              :placeholder="$t('api.sqlAssertion.descPlaceholder')"
              size="small"
              :disabled="disabled"
              @update:value="(val: string) => { record.description = val; onDataChange(); }"
          />
        </template>
        <template v-else-if="column.key === 'operation'">
          <Popconfirm
              :title="$t('api.sqlExtraction.confirmDelete')"
              placement="left"
              @confirm="deleteRow(index)"
          >
            <Button type="text" danger size="small" :disabled="disabled">
              {{ $t('qa.common.delete') }}
            </Button>
          </Popconfirm>
        </template>
      </template>
    </Table>
    <Button type="dashed" block :disabled="disabled" @click="addRow" class="add-btn">
      {{ $t('api.sqlExtraction.add') }}
    </Button>
  </div>
</template>

<script setup lang="ts">
import {ref, computed, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {Button, Input, InputNumber, Popconfirm, Switch, Table, Tooltip} from 'antdv-next'
import {SqlExtraction} from '@/types/domain/api/requestModel/SqlExtraction'

const {t} = useI18n()

const columns = computed(() => [
  {title: t('api.sqlAssertion.colEnabled'), key: 'status', width: '70px'},
  {title: t('api.sqlExtraction.colVariableName'), key: 'variableName'},
  {title: t('api.sqlAssertion.colField'), key: 'columnName'},
  {title: t('api.sqlAssertion.colJsonPath'), key: 'jsonPath', width: '150px'},
  {title: t('api.sqlAssertion.colRowIndex'), key: 'rowIndex', width: '80px'},
  {title: t('api.sqlExtraction.colDefaultValue'), key: 'defaultValue'},
  {title: t('api.sqlAssertion.colDesc'), key: 'description'},
  {title: t('qa.common.operation'), key: 'operation', width: '80px'}
])

const props = defineProps<{
  disabled?: boolean;
}>()

const tableData = ref<SqlExtraction[]>([])
const emit = defineEmits(['change', 'count'])

const rowKeyMap = new WeakMap<SqlExtraction, number>()
let rowKeySeq = 0
const getRowKey = (record: SqlExtraction) => {
  if (!rowKeyMap.has(record)) rowKeyMap.set(record, ++rowKeySeq)
  return rowKeyMap.get(record) as number
}

const meaningfulCount = computed(
    () => tableData.value.filter(r => r.variableName != null && String(r.variableName).trim() !== '').length
)
watch(meaningfulCount, (n) => emit('count', n), {immediate: true})

const addRow = () => {
  tableData.value.push({
    variableName: '',
    columnName: '',
    jsonPath: '',
    rowIndex: 0,
    defaultValue: '',
    disabled: false,
    description: ''
  })
  onDataChange()
}

const deleteRow = (index: number) => {
  tableData.value.splice(index, 1)
  onDataChange()
}

const onDataChange = () => {
  emit('change', tableData.value.filter(r => r.variableName?.trim()))
}

const setData = (data: SqlExtraction[]) => {
  tableData.value = data ? data.map(r => ({...r})) : []
}

const getData = (): SqlExtraction[] => {
  return tableData.value.map(r => ({...r}))
}

/**
 * 保存前校验：完全空的行忽略（提交时会被过滤）；
 * 有任一字段填写但必填项不完整的行视为错误，拦截保存。
 */
const validateAll = (): { valid: boolean; message: string } => {
  for (let i = 0; i < tableData.value.length; i++) {
    const r = tableData.value[i]
    const hasAny = [r.variableName, r.columnName, r.jsonPath, r.defaultValue, r.description]
        .some(v => v != null && String(v).trim() !== '')
    if (!hasAny) continue
    if (!r.variableName?.trim()) {
      return {valid: false, message: t('api.sqlExtraction.rowVarRequired', {row: i + 1})}
    }
    if (!r.columnName?.trim()) {
      return {valid: false, message: t('api.sqlExtraction.rowFieldRequired', {row: i + 1})}
    }
  }
  return {valid: true, message: ''}
}

defineExpose({setData, getData, validateAll})
</script>

<style scoped>
.sql-extraction-table {
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.sql-extraction-table :deep(.ant-table-wrapper) {
  flex: 1;
  min-height: 0;
}

.add-btn {
  margin-top: 8px;
  flex-shrink: 0;
}
</style>
