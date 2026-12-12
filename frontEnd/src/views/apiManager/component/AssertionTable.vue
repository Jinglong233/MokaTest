<!--
  API 断言规则配置表格组件

  功能说明：提供接口断言规则的可视化配置界面，支持配置响应体、响应头、状态码、响应时间等断言目标

  表格列：
    1. 启用      - 开关控制每条断言是否生效
    2. 断言目标  - BODY（响应体）、HEADER（响应头）、STATUS_CODE（状态码）、RESPONSE_TIME（响应时间）、CUSTOM（自定义）
    3. 字段      - 根据断言目标自动适配：JSONPath（BODY）、响应头名称（HEADER）、自动禁用（STATUS_CODE/RESPONSE_TIME）
    4. 断言关系  - 等于、不等于、包含、不包含、大于、小于、大于等于、小于等于、正则匹配
    5. 预期值    - 用于与实际值比较的预期结果
    6. 操作      - 删除单条断言规则

  智能适配：
    - STATUS_CODE / RESPONSE_TIME 类型不需要字段，自动禁用字段输入，关系限定为数值比较
    - HEADER 类型关系限定为等于、包含、正则
    - BODY / CUSTOM 类型支持全部关系

  事件：
    @change - 数据变更时触发，通知父组件更新修改状态

  暴露方法（通过 defineExpose）：
    - getData()      : 获取所有启用的有效断言规则
    - setData(data)  : 设置断言规则数据（初始化回显）
    - validateAll()  : 校验所有启用的规则，返回 { valid, message }

  @author JingLong
  @since 2026-05-26
-->
<template>
  <div class="assertion-table">
    <div class="assertion-table-scroll">
      <Table :columns="columns" :data-source="tableData" bordered :pagination="false" :row-key="getRowKey">
      <!-- 启用开关：false 表示启用，true 表示禁用（与提取规则保持一致） -->
      <template #bodyCell="{ column, record, index }">
      <template v-if="column.key === 'status'">
        <Switch
            size="small"
            :checked="!record.disabled"
            :disabled="disabled"
            @change="(val: boolean) => { record.disabled = !val; onDataChange(); }"
        />
      </template>
      <!-- 断言类型选择 -->
      <template v-else-if="column.key === 'assertType'">
        <Select
            :value="record.apiAssertType"
            :placeholder="$t('api.assertion.typePlaceholder')"
            size="small"
            style="width: 120px"
            :options="assertTypeSelectOptions"
            :disabled="disabled"
            @change="(val: ApiAssertType) => onAssertTypeChange(record, val)"
        />
      </template>
      <!-- 字段输入 -->
      <template v-else-if="column.key === 'field'">
        <Input
            :value="record.field"
            :placeholder="fieldPlaceholder(record.apiAssertType)"
            :disabled="isFieldDisabled(record.apiAssertType) || disabled"
            :status="fieldError(record) ? 'error' : undefined"
            size="small"
            @blur="validateRow(record)"
            @update:value="(val: string) => { record.field = val; onDataChange(); }"
        />
      </template>
      <!-- 断言关系选择 -->
      <template v-else-if="column.key === 'relationship'">
        <Select
            :value="record.assertRelationship"
            :placeholder="$t('api.assertion.relationshipPlaceholder')"
            size="small"
            style="width: 120px"
            :disabled="disabled"
            :options="relationshipSelectOptions(record.apiAssertType)"
            @change="(val: AssertRelationship) => { record.assertRelationship = val; onDataChange(); }"
        />
      </template>
      <!-- 预期值输入 -->
      <template v-else-if="column.key === 'assertValue'">
        <ExprSuggestInput
            v-model="record.assertValue"
            :placeholder="$t('api.assertion.valuePlaceholder')"
            :disabled="disabled"
            @update:model-value="onDataChange"
            @commit="() => { validateRow(record); onDataChange(); }"
        />
      </template>
      <!-- 操作列 -->
      <template v-else-if="column.key === 'operation'">
        <Button type="text" danger size="small" :disabled="disabled" @click="deleteRow(index)">
          {{ $t('qa.common.delete') }}
        </Button>
      </template>
      </template>
    </Table>
    </div>
    <Button type="dashed" block :disabled="disabled" @click="addRow" class="add-btn">
      {{ $t('api.assertion.add') }}
    </Button>
  </div>
</template>

<script setup lang="ts">
/**
 * API 断言规则配置组件脚本
 *
 * 设计思路：
 *   1. 表格内联编辑，用户直接在表格行中完成断言规则的增删改
 *   2. 断言目标变更时自动适配字段和关系选项，减少用户误配
 *   3. 启用/禁用通过 disabled 字段控制（true=禁用，false=启用），与提取规则保持一致的交互逻辑
 *   4. 校验在保存时统一触发（validateAll），避免打断用户输入体验
 *
 * 数据流：
 *   父组件通过 setData 初始化数据 -> 用户在表格中编辑 -> 触发 @change 通知父组件有修改
 *   -> 父组件保存时调用 validateAll 校验 -> 校验通过后调用 getData 获取有效数据
 */
import {ref, computed, watch} from 'vue'
import {Button, Input, Select, Switch, Table} from 'antdv-next'
import ExprSuggestInput from './ExprSuggestInput.vue'
import {AssertParameter} from '@/types/domain/api/requestModel/AssertParameter'
import {ApiAssertType} from '@/types/domain/api/apiEnum/ApiAssertType'
import {AssertRelationship} from '@/types/enum/condation/AssertRelationship'
import {useI18n} from 'vue-i18n'

/**
 * 表格列定义
 * slotName 对应 template 中的具名插槽
 */
const {t} = useI18n()

const columns = computed(() => [
  {title: t('api.sqlAssertion.colEnabled'), key: 'status', width: '8%'},
  {title: t('api.assertion.colType'), key: 'assertType', width: '14%'},
  {title: t('api.sqlAssertion.colField'), key: 'field', width: '22%'},
  {title: t('api.assertion.colRelationship'), key: 'relationship', width: '14%'},
  {title: t('api.assertion.colValue'), key: 'assertValue', width: '22%'},
  {title: t('qa.common.operation'), key: 'operation', width: '10%'}
])

const props = defineProps<{
  disabled?: boolean;
}>()

/** 表格数据源，每条数据对应一个 AssertParameter 实例 */
const tableData = ref<AssertParameter[]>([])

/** 断言目标选项列表（字符串枚举，Object.values 直接返回枚举值；SCHEMA 由响应定义自动产生，不允许手动配置） */
const assertTypeOptions = (Object.values(ApiAssertType) as ApiAssertType[])
    .filter(t => t !== ApiAssertType.SCHEMA)

/** 定义对外事件：change 在数据发生变更时触发；count 实时上报有效断言个数 */
const emit = defineEmits(['change', 'count'])

const rowKeyMap = new WeakMap<AssertParameter, number>()
let rowKeySeq = 0
const getRowKey = (record: AssertParameter) => {
  if (!rowKeyMap.has(record)) rowKeyMap.set(record, ++rowKeySeq)
  return rowKeyMap.get(record) as number
}

// 有效断言个数（预期值非空），用于外层 tab 徽标，实时上报
const meaningfulCount = computed(
    () => tableData.value.filter(r => r.assertValue != null && String(r.assertValue).trim() !== '').length
)
watch(meaningfulCount, (n) => emit('count', n), {immediate: true})

/**
 * 获取断言类型的中文标签
 */
const assertTypeLabel = (type: ApiAssertType): string => {
  const labels: Record<string, string> = {
    [ApiAssertType.BODY]: t('api.assertion.typeBody'),
    [ApiAssertType.HEADER]: t('api.assertion.typeHeader'),
    [ApiAssertType.STATUS_CODE]: t('api.assertion.typeStatusCode'),
    [ApiAssertType.RESPONSE_TIME]: t('api.assertion.typeResponseTime'),
    [ApiAssertType.CUSTOM]: t('api.assertion.typeCustom'),
    [ApiAssertType.SCHEMA]: t('api.assertion.typeSchema')
  }
  return labels[type] || type
}

/**
 * 获取断言关系的中文标签
 */
const relationshipLabel = (rel: AssertRelationship): string => {
  const labels: Record<string, string> = {
    [AssertRelationship.EQUALS]: t('api.condition.equals'),
    [AssertRelationship.NOT_EQUALS]: t('api.condition.notEquals'),
    [AssertRelationship.CONTAINS]: t('api.condition.contains'),
    [AssertRelationship.NOT_CONTAINS]: t('api.condition.notContains'),
    [AssertRelationship.GT]: t('api.condition.gt'),
    [AssertRelationship.LT]: t('api.condition.lt'),
    [AssertRelationship.GE]: t('api.condition.ge'),
    [AssertRelationship.LE]: t('api.condition.le'),
    [AssertRelationship.REGULAR]: t('api.condition.regex')
  }
  return labels[rel] || rel
}

/**
 * 根据断言类型返回字段输入框的占位提示
 */
const fieldPlaceholder = (type?: ApiAssertType): string => {
  switch (type) {
    case ApiAssertType.BODY:
      return t('api.assertion.phJsonPath')
    case ApiAssertType.HEADER:
      return t('api.assertion.phHeaderName')
    case ApiAssertType.STATUS_CODE:
      return t('api.extraction.noNeed')
    case ApiAssertType.RESPONSE_TIME:
      return t('api.assertion.phNoNeedMs')
    case ApiAssertType.CUSTOM:
      return t('api.assertion.phCustom')
    default:
      return t('api.assertion.phField')
  }
}

/**
 * 判断某断言类型是否需要填写字段
 * STATUS_CODE 和 RESPONSE_TIME 不需要字段
 */
const isFieldDisabled = (type?: ApiAssertType): boolean => {
  return type === ApiAssertType.STATUS_CODE || type === ApiAssertType.RESPONSE_TIME
}

/**
 * 根据断言类型返回可用的断言关系列表
 * 不同断言目标适用的比较关系不同
 */
const availableRelationships = (type?: ApiAssertType): AssertRelationship[] => {
  const all = [
    AssertRelationship.EQUALS,
    AssertRelationship.NOT_EQUALS,
    AssertRelationship.CONTAINS,
    AssertRelationship.NOT_CONTAINS,
    AssertRelationship.GT,
    AssertRelationship.LT,
    AssertRelationship.GE,
    AssertRelationship.LE,
    AssertRelationship.REGULAR
  ]
  switch (type) {
    case ApiAssertType.STATUS_CODE:
    case ApiAssertType.RESPONSE_TIME:
      // 状态码和响应时间只支持数值比较和等于
      return [
        AssertRelationship.EQUALS,
        AssertRelationship.NOT_EQUALS,
        AssertRelationship.GT,
        AssertRelationship.LT,
        AssertRelationship.GE,
        AssertRelationship.LE
      ]
    case ApiAssertType.HEADER:
      // 响应头支持等于、包含、正则
      return [
        AssertRelationship.EQUALS,
        AssertRelationship.NOT_EQUALS,
        AssertRelationship.CONTAINS,
        AssertRelationship.NOT_CONTAINS,
        AssertRelationship.REGULAR
      ]
    case ApiAssertType.BODY:
    case ApiAssertType.CUSTOM:
    default:
      return all
  }
}

const assertTypeSelectOptions = computed(() =>
    assertTypeOptions.map(type => ({label: assertTypeLabel(type), value: type}))
)

const relationshipSelectOptions = (type?: ApiAssertType) =>
    availableRelationships(type).map(rel => ({label: relationshipLabel(rel), value: rel}))

/**
 * 判断字段是否非法（用于标红输入框）
 * STATUS_CODE 和 RESPONSE_TIME 不需要字段，其他类型必填
 */
const fieldError = (record: AssertParameter): boolean => {
  if (isFieldDisabled(record.apiAssertType)) return false
  const field = record.field?.trim()
  if (!field) return false
  return false
}

/**
 * 判断预期值是否非法（用于标红输入框）
 */
const assertValueError = (record: AssertParameter): boolean => {
  const value = record.assertValue?.trim()
  if (!value) return false
  return false
}

/**
 * 校验单行数据是否有效
 * 返回错误信息，空字符串表示有效
 */
const validateRow = (record: AssertParameter): string => {
  // 字段校验（STATUS_CODE 和 RESPONSE_TIME 除外）
  if (!isFieldDisabled(record.apiAssertType)) {
    const field = record.field?.trim()
    if (!field) {
      return t('api.assertion.fieldRequired')
    }
  }

  // 预期值必填
  const value = record.assertValue?.trim()
  if (!value) {
    return t('api.assertion.valueRequired')
  }

  // 状态码预期值必须是数字
  if (record.apiAssertType === ApiAssertType.STATUS_CODE) {
    if (isNaN(Number(value))) {
      return t('api.assertion.statusCodeMustBeNumber')
    }
  }

  // 响应时间预期值必须是数字
  if (record.apiAssertType === ApiAssertType.RESPONSE_TIME) {
    if (isNaN(Number(value))) {
      return t('api.assertion.responseTimeMustBeNumber')
    }
  }

  return ''
}

/**
 * 断言类型变更时的处理
 * 1. STATUS_CODE / RESPONSE_TIME 清空字段
 * 2. 重置断言关系到默认值
 */
const onAssertTypeChange = (record: AssertParameter, type: ApiAssertType) => {
  record.apiAssertType = type
  if (isFieldDisabled(type)) {
    record.field = ''
  }
  // 自动选择一个合适的默认关系
  const available = availableRelationships(type)
  if (available.length > 0 && !available.includes(record.assertRelationship!)) {
    record.assertRelationship = available[0]
  }
  onDataChange()
}

/**
 * 添加一条新的断言规则
 * 默认使用 AssertParameter 构造方法的初始值（BODY + EQUALS）
 */
const addRow = () => {
  if (props.disabled) return;
  tableData.value.push(new AssertParameter())
  emit('change')
}

/**
 * 删除指定索引的断言规则
 * @param index 表格行索引
 */
const deleteRow = (index: number) => {
  if (props.disabled) return;
  tableData.value.splice(index, 1)
  emit('change')
}

/**
 * 数据变更时的统一处理
 * 触发 change 事件通知父组件，用于更新未保存修改标记
 */
const onDataChange = () => {
  emit('change')
}

/**
 * 获取有效的断言规则数据
 * 过滤掉禁用的和校验不通过的数据，供父组件保存时调用
 */
const getData = (): AssertParameter[] => {
  return tableData.value.filter(item => {
    // 跳过禁用的规则
    if (item.disabled) return false

    // 字段校验（STATUS_CODE 和 RESPONSE_TIME 除外）
    if (!isFieldDisabled(item.apiAssertType)) {
      const field = item.field?.trim()
      if (!field) return false
    }

    // 预期值必填
    const value = item.assertValue?.trim()
    if (!value) return false

    return true
  })
}

/**
 * 设置断言规则数据，用于父组件初始化回显
 * @param data 断言规则列表，为空数组时清空表格
 */
const setData = (data: AssertParameter[]) => {
  const incoming = data && data.length ? data : []
  // 父组件 v-model 回流时会用「过滤后的有效数据」再次 setData，若与当前有效数据一致，
  // 则保留当前编辑状态（含刚点「添加」、还没填写的空行），避免空行被清掉导致「第一次添加无反应」。
  if (JSON.stringify(incoming) === JSON.stringify(getData())) {
    return
  }
  tableData.value = [...incoming]
}

/**
 * 校验所有启用的断言规则
 * 返回校验结果和错误信息
 */
const validateAll = (): { valid: boolean; message: string } => {
  for (let i = 0; i < tableData.value.length; i++) {
    const record = tableData.value[i]
    // 跳过禁用的
    if (record.disabled) continue

    const error = validateRow(record)
    if (error) {
      return {valid: false, message: t('api.assertion.rowError', {row: i + 1, msg: error})}
    }
  }
  return {valid: true, message: ''}
}

/**
 * 暴露给父组件的方法
 * getData    : 获取所有启用的有效断言规则
 * setData    : 初始化表格数据
 * addRow     : 添加一条空规则
 * validateAll: 校验所有规则并返回结果
 */
defineExpose({getData, setData, addRow, validateAll})
</script>

<style scoped lang="less">
.assertion-table {
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.assertion-table-scroll {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.assertion-table .add-btn {
  flex-shrink: 0;
  margin-top: 10px;
}
</style>
