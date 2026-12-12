<template>
  <div class="sql-assertion-table">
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
        <template v-else-if="column.key === 'columnName'">
          <Input
              :value="record.columnName"
              :placeholder="$t('api.sqlAssertion.columnNamePlaceholder')"
              size="small"
              :disabled="disabled"
              @update:value="(val: string) => { record.columnName = val; onDataChange(); }"
          />
        </template>
        <template v-else-if="column.key === 'jsonPath'">
          <Tooltip :title="$t('api.sqlAssertion.jsonPathTip')" placement="top">
            <Input
                :value="record.jsonPath"
                :placeholder="$t('api.sqlAssertion.jsonPathPlaceholder')"
                size="small"
                :disabled="disabled"
                @update:value="(val: string) => { record.jsonPath = val; onDataChange(); }"
            />
          </Tooltip>
        </template>
        <template v-else-if="column.key === 'condition'">
          <Select
              :value="record.condition"
              :placeholder="$t('api.sqlAssertion.conditionPlaceholder')"
              size="small"
              :disabled="disabled"
              :options="conditionOptions"
              style="width: 100%"
              @change="(val: string) => { record.condition = val; onDataChange(); }"
          />
        </template>
        <template v-else-if="column.key === 'expectedValue'">
          <Input
              :value="record.expectedValue"
              :placeholder="$t('api.sqlAssertion.expectedValuePlaceholder')"
              size="small"
              :disabled="disabled"
              @update:value="(val: string) => { record.expectedValue = val; onDataChange(); }"
          />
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
              :title="$t('api.sqlAssertion.confirmDelete')"
              placement="left"
              @confirm="deleteRow(index)"
          >
            <Button type="text" danger size="small" :disabled="disabled">{{ $t('qa.common.delete') }}</Button>
          </Popconfirm>
        </template>
      </template>
    </Table>
    <Button type="dashed" block :disabled="disabled" @click="addRow" class="add-btn">{{ $t('api.sqlAssertion.add') }}</Button>
  </div>
</template>

<script setup lang="ts">
import {ref, computed, watch} from 'vue'
import {useI18n} from 'vue-i18n'
import {Button, Input, InputNumber, Popconfirm, Select, Switch, Table, Tooltip} from 'antdv-next'
import {SqlAssertion} from '@/types/domain/api/requestModel/SqlAssertion'

const {t} = useI18n()

const conditionOptions = computed(() => [
  {label: t('api.condition.equals'), value: 'EQUALS'},
  {label: t('api.condition.notEquals'), value: 'NOT_EQUALS'},
  {label: t('api.condition.contains'), value: 'CONTAINS'},
  {label: t('api.condition.notContains'), value: 'NOT_CONTAINS'},
  {label: t('api.condition.gt'), value: 'GT'},
  {label: t('api.condition.lt'), value: 'LT'},
  {label: t('api.condition.ge'), value: 'GE'},
  {label: t('api.condition.le'), value: 'LE'},
  {label: t('api.condition.regex'), value: 'REGULAR'},
])

const columns = computed(() => [
  {title: t('api.sqlAssertion.colEnabled'), key: 'status', width: '60px'},
  {title: t('api.sqlAssertion.colField'), key: 'columnName'},
  {title: t('api.sqlAssertion.colJsonPath'), key: 'jsonPath', width: '150px'},
  {title: t('api.sqlAssertion.colCondition'), key: 'condition', width: '110px'},
  {title: t('api.sqlAssertion.colValue'), key: 'expectedValue'},
  {title: t('api.sqlAssertion.colRowIndex'), key: 'rowIndex', width: '80px'},
  {title: t('api.sqlAssertion.colDesc'), key: 'description'},
  {title: t('qa.common.operation'), key: 'operation', width: '70px'}
])

const props = defineProps<{ disabled?: boolean }>()
const tableData = ref<SqlAssertion[]>([])
const emit = defineEmits(['change', 'count'])

const rowKeyMap = new WeakMap<SqlAssertion, number>()
let rowKeySeq = 0
const getRowKey = (record: SqlAssertion) => {
  if (!rowKeyMap.has(record)) rowKeyMap.set(record, ++rowKeySeq)
  return rowKeyMap.get(record) as number
}

const meaningfulCount = computed(() => tableData.value.filter(r => r.columnName?.trim()).length)
watch(meaningfulCount, (n) => emit('count', n), {immediate: true})

const addRow = () => {
  tableData.value.push({ columnName: '', jsonPath: '', condition: 'EQUALS', expectedValue: '', rowIndex: 0, disabled: false, description: '' })
  onDataChange()
}
const deleteRow = (index: number) => { tableData.value.splice(index, 1); onDataChange() }
const onDataChange = () => emit('change', tableData.value.filter(r => r.columnName?.trim()))

const setData = (data: SqlAssertion[]) => { tableData.value = data ? data.map(r => ({...r})) : [] }
const getData = (): SqlAssertion[] => tableData.value.map(r => ({...r}))

/**
 * 保存前校验：完全空的行忽略（提交时会被过滤）；
 * 有任一字段填写但必填项不完整的行视为错误，拦截保存。
 */
const validateAll = (): { valid: boolean; message: string } => {
  for (let i = 0; i < tableData.value.length; i++) {
    const r = tableData.value[i]
    const hasAny = [r.columnName, r.jsonPath, r.expectedValue, r.description]
        .some(v => v != null && String(v).trim() !== '')
    if (!hasAny) continue
    if (!r.columnName?.trim()) {
      return {valid: false, message: t('api.sqlAssertion.rowFieldRequired', {row: i + 1})}
    }
    if (!r.condition) {
      return {valid: false, message: t('api.sqlAssertion.rowConditionRequired', {row: i + 1})}
    }
    if (r.expectedValue == null || String(r.expectedValue).trim() === '') {
      return {valid: false, message: t('api.sqlAssertion.rowExpectedRequired', {row: i + 1})}
    }
  }
  return {valid: true, message: ''}
}

defineExpose({setData, getData, validateAll})
</script>

<style scoped>
.sql-assertion-table { height: 100%; display: flex; flex-direction: column; overflow: hidden; }
.sql-assertion-table :deep(.ant-table-wrapper) { flex: 1; min-height: 0; }
.add-btn { margin-top: 8px; flex-shrink: 0; }
</style>
