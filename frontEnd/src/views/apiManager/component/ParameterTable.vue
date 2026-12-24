<template>
  <div class="parameter-table">
    <div class="parameter-table-scroll">
      <Table
          :columns="columns"
          :data-source="tableData"
          :bordered="true"
          :pagination="false"
          :row-key="getRowKey"
      >
        <template #bodyCell="{ column, record, index }">
          <template v-if="column.key === 'status'">
            <Switch
                size="small"
                :checked="!record.disabled"
                :disabled="disabled"
                @change="(val: boolean) => { record.disabled = !val; onDataChange(); }"
            />
          </template>
          <template v-else-if="column.key === 'name'">
            <AutoComplete
                v-if="isHeaderLikeContext"
                :value="record.name"
                :placeholder="$t('api.param.namePlaceholder')"
                :disabled="disabled"
                :options="commonHeaderOptions"
                style="width: 100%"
                @update:value="(val: string) => { record.name = val; onDataChange(); }"
            />
            <Input
                v-else
                :value="record.name"
                :placeholder="$t('api.param.namePlaceholder')"
                :maxlength="50"
                show-count
                :disabled="disabled"
                @update:value="(val: string) => { record.name = val; onNameInput(record, val); }"
            />
          </template>
          <template v-else-if="column.key === 'type'">
            <Select
                :value="record.type"
                size="small"
                :disabled="disabled"
                :options="typeOptions"
                :style="{ width: '100%' }"
                @change="(val: ParameterType) => { record.type = val; onTypeChange(record); }"
            />
          </template>
          <template v-else-if="column.key === 'value'">
            <div v-if="isMockPlaceholder(record)" class="mock-placeholder-cell">
              <Tag
                  class="mock-placeholder-tag"
                  :closable="!disabled"
                  @click="openMockPopover(index)"
                  @close="clearMockConfig(record)"
              >
                {{ getMockPlaceholderLabel(record) }}
              </Tag>
            </div>
            <div v-else-if="isFileType(record)" class="file-cell">
              <Button
                  type="text"
                  size="small"
                  :loading="fileUploading && selectedRowIndex === index"
                  :disabled="disabled"
                  @click="openFileSelector(index)"
              >
                {{ record.value ? $t('api.param.reselectFile') : $t('api.param.selectFile') }}
              </Button>
              <span v-if="record.value" class="file-name" :title="getFileName(record.value)">
                {{ getFileName(record.value) }}
              </span>
            </div>
            <div v-else-if="isBooleanType(record)" class="complex-cell">
              <Switch
                  :checked="record.value === 'true'"
                  :disabled="disabled"
                  size="small"
                  @change="(val: string | number | boolean) => onBooleanChange(record, val)"
              />
              <ParameterMockActions
                  :record="record"
                  :visible="mockPopoverVisibleMap[index]"
                  :disabled="disabled"
                  @update:visible="(val: boolean) => mockPopoverVisibleMap[index] = val"
                  @select="(config: MockConfig) => onMockDataSelect(record, config, index)"
                  @cancel="closeMockPopover(index)"
              />
            </div>
            <ExprSuggestInput
                v-else-if="isIntegerType(record) || isNumberType(record)"
                :model-value="record.value"
                :placeholder="isIntegerType(record) ? $t('api.param.integerPlaceholder') : $t('api.param.numberPlaceholder')"
                :disabled="disabled"
                @update:model-value="(val: string) => { record.value = val; onDataChange(); }"
            >
              <template #suffix>
                <ParameterMockActions
                    :record="record"
                    :visible="mockPopoverVisibleMap[index]"
                    :disabled="disabled"
                    @update:visible="(val: boolean) => mockPopoverVisibleMap[index] = val"
                    @select="(config: MockConfig) => onMockDataSelect(record, config, index)"
                    @cancel="closeMockPopover(index)"
                />
              </template>
            </ExprSuggestInput>
            <TextArea
                v-else-if="isJsonType(record)"
                :value="record.value"
                :disabled="disabled"
                :placeholder="$t('api.param.jsonPlaceholder')"
                :auto-size="{ minRows: 1, maxRows: 4 }"
                @update:value="(val: string) => { record.value = val; onDataChange(); }"
            />
            <div v-else-if="isArrayType(record)" class="array-cell">
              <div
                  v-for="(item, itemIndex) in getArrayDisplayValue(record)"
                  :key="itemIndex"
                  class="array-item"
              >
                <Input
                    :value="item"
                    :placeholder="$t('api.param.itemPlaceholder')"
                    :disabled="disabled"
                    size="small"
                    @update:value="(val: string) => onArrayItemChange(record, itemIndex, val)"
                >
                  <template #suffix>
                    <ParameterMockActions
                        :record="record"
                        :visible="arrayItemMockVisibleMap[getArrayItemMockKey(index, itemIndex)]"
                        :disabled="disabled"
                        @update:visible="(val: boolean) => arrayItemMockVisibleMap[getArrayItemMockKey(index, itemIndex)] = val"
                        @select="(config: MockConfig) => onArrayItemMockSelect(record, config, itemIndex, index)"
                        @cancel="closeArrayItemMockPopover(index, itemIndex)"
                    />
                  </template>
                </Input>
                <Button
                    type="text"
                    size="small"
                    :disabled="disabled"
                    @click="addArrayItem(record, itemIndex)"
                >
                  <template #icon>
                    <icon-plus />
                  </template>
                </Button>
                <Button
                    v-if="getArrayDisplayValue(record).length > 1"
                    type="text"
                    size="small"
                    danger
                    :disabled="disabled"
                    @click="removeArrayItem(record, itemIndex)"
                >
                  <template #icon>
                    <icon-close />
                  </template>
                </Button>
              </div>
            </div>
            <ExprSuggestInput
                v-else
                :model-value="record.value"
                :placeholder="$t('api.param.valuePlaceholder')"
                :disabled="disabled"
                @update:model-value="(val: string) => { record.value = val; onDataChange(); }"
            >
              <template #suffix>
                <ParameterMockActions
                    :record="record"
                    :visible="mockPopoverVisibleMap[index]"
                    :disabled="disabled"
                    @update:visible="(val: boolean) => mockPopoverVisibleMap[index] = val"
                    @select="(config: MockConfig) => onMockDataSelect(record, config, index)"
                    @cancel="closeMockPopover(index)"
                />
              </template>
            </ExprSuggestInput>
          </template>
          <template v-else-if="column.key === 'description'">
            <Input
                :value="record.description"
                :placeholder="$t('api.param.descPlaceholder')"
                :disabled="disabled"
                @update:value="(val: string) => { record.description = val; onDataChange(); }"
            />
          </template>
          <template v-else-if="column.key === 'operation'">
            <Button type="text" danger :disabled="disabled" @click="deleteRow(index)">{{ $t('qa.common.delete') }}</Button>
          </template>
        </template>
      </Table>
    </div>
    <Button type="dashed" block :disabled="disabled" @click="addRow" class="add-btn">
      {{ $t('api.param.add') }}
    </Button>
    <input
        ref="fileInputRef"
        type="file"
        style="display: none"
        @change="handleFileChange"
    />
  </div>
</template>

<script setup lang="ts">
import {ref, computed, watch} from 'vue'
import {App, AutoComplete, Button, Input, Select, Switch, Table, Tag, TextArea} from 'antdv-next'
import {RequestParameter} from '@/types/domain/api/requestModel/RequestParameter'
import {MockConfig} from '@/types/domain/api/requestModel/MockConfig'
import {ParameterType} from '@/types/domain/api/apiEnum/ParameterType'
import ParameterMockActions from './ParameterMockActions.vue'
import ExprSuggestInput from './ExprSuggestInput.vue'
import {uploadFile} from '@/api/MyApi/fileUpload'
import {useI18n} from 'vue-i18n'

const {t} = useI18n()
const {message} = App.useApp()

const parameterTypeOptions = [
  {value: ParameterType.STRING, label: 'string'},
  {value: ParameterType.INTEGER, label: 'integer'},
  {value: ParameterType.NUMBER, label: 'number'},
  {value: ParameterType.BOOLEAN, label: 'boolean'},
  {value: ParameterType.JSON, label: 'json'},
  {value: ParameterType.ARRAY, label: 'array'},
]

const parameterTypeOptionsWithFile = [
  ...parameterTypeOptions,
  {value: ParameterType.FILE, label: 'file'},
]

/**
 * 将后端枚举字符串（如 'STRING'）映射为前端 ParameterType 数值
 * 兼容已存储的数值、undefined 等旧数据
 */
const normalizeParameterType = (type: any): ParameterType => {
  if (type === undefined || type === null) {
    return ParameterType.STRING
  }
  if (typeof type === 'number') {
    return type in ParameterType ? type : ParameterType.STRING
  }
  const upperType = String(type).toUpperCase()
  const mapped = (ParameterType as any)[upperType]
  if (typeof mapped === 'number') {
    return mapped
  }
  return ParameterType.STRING
}

const commonHeaderNames = [
  'Accept',
  'Accept-Charset',
  'Accept-Encoding',
  'Accept-Language',
  'Authorization',
  'Cache-Control',
  'Connection',
  'Content-Length',
  'Content-Type',
  'Cookie',
  'Host',
  'If-Match',
  'If-Modified-Since',
  'If-None-Match',
  'If-Unmodified-Since',
  'Origin',
  'Pragma',
  'Referer',
  'User-Agent',
  'X-Auth-Token',
  'X-Forwarded-For',
  'X-Requested-With',
]

const commonHeaderOptions = computed(() =>
    commonHeaderNames.map(name => ({label: name, value: name}))
)

const isHeaderLikeContext = computed(() =>
    props.context === 'header' || props.context === 'mockHeader'
)

const columns = computed(() => {
  if (props.context === 'header' || props.context === 'cookie' || props.context === 'mockHeader') {
    return [
      {title: t('api.param.colStatus'), key: 'status', width: 60},
      {title: t('api.param.colName'), key: 'name', width: 200},
      {title: t('api.param.colValue'), key: 'value', width: 240},
      {title: t('api.param.colDesc'), key: 'description', width: 160},
      {title: t('qa.common.operation'), key: 'operation', width: 80}
    ]
  }
  return [
    {title: t('api.param.colStatus'), key: 'status', width: 60},
    {title: t('api.param.colType'), key: 'type', width: 100},
    {title: t('api.param.colName'), key: 'name', width: 160},
    {title: t('api.param.colValue'), key: 'value', width: 220},
    {title: t('api.param.colDesc'), key: 'description', width: 160},
    {title: t('qa.common.operation'), key: 'operation', width: 80}
  ]
})

type ParameterContext = 'header' | 'cookie' | 'query' | 'formData' | 'xWwwFormUrlencoded' | 'variable' | 'mockHeader'

const props = defineProps<{
  disabled?: boolean;
  allowFileType?: boolean;
  context?: ParameterContext;
}>()

const typeOptions = computed(() => {
  let options = props.allowFileType ? parameterTypeOptionsWithFile : parameterTypeOptions
  // Query 参数只支持 STRING / INTEGER / NUMBER / BOOLEAN / ARRAY
  if (props.context === 'query') {
    options = options.filter(opt =>
        opt.value === ParameterType.STRING ||
        opt.value === ParameterType.INTEGER ||
        opt.value === ParameterType.NUMBER ||
        opt.value === ParameterType.BOOLEAN ||
        opt.value === ParameterType.ARRAY
    )
  }
  // Header / Cookie / Mock 响应头只支持 STRING，隐藏类型列
  if (props.context === 'header' || props.context === 'cookie' || props.context === 'mockHeader') {
    options = options.filter(opt => opt.value === ParameterType.STRING)
  }
  // 场景变量不支持 FILE
  if (props.context === 'variable') {
    options = options.filter(opt => opt.value !== ParameterType.FILE)
  }
  return options
})

const tableData = ref<RequestParameter[]>([])
const emit = defineEmits(['change', 'count'])

// 有效参数个数（参数名非空），用于外层 tab 徽标显示，随增删改实时上报
const meaningfulCount = computed(
    () => tableData.value.filter(r => r.name != null && String(r.name).trim() !== '').length
)
watch(meaningfulCount, (n) => emit('count', n), {immediate: true})

const selectedRowIndex = ref<number | null>(null)
// 表格行 key：记录本身无稳定 id，用 WeakMap 保证增删改期间 key 稳定（不依赖易变的行下标）
const rowKeyMap = new WeakMap<RequestParameter, number>()
let rowKeySeq = 0
const getRowKey = (record: RequestParameter) => {
  if (!rowKeyMap.has(record)) rowKeyMap.set(record, ++rowKeySeq)
  return rowKeyMap.get(record) as number
}
const mockPopoverVisibleMap = ref<Record<number, boolean>>({})
// array 类型每个元素独立的 Mock 弹窗显隐状态（key: rowIndex-itemIndex）
const arrayItemMockVisibleMap = ref<Record<string, boolean>>({})
const fileInputRef = ref<HTMLInputElement | null>(null)
const fileUploading = ref(false)

const getArrayItemMockKey = (rowIndex: number, itemIndex: number): string => `${rowIndex}-${itemIndex}`

const onMockDataSelect = (record: RequestParameter, config: MockConfig, rowIndex: number) => {
  applyMockConfig(record, config);
  mockPopoverVisibleMap.value[rowIndex] = false;
};

const closeMockPopover = (rowIndex: number) => {
  mockPopoverVisibleMap.value[rowIndex] = false;
};

const applyMockConfig = (record: RequestParameter, config: MockConfig) => {
  record.mockConfig = JSON.parse(JSON.stringify(config));
  record.value = MOCK_PLACEHOLDER;
  console.log('[MockConfig] applyMockConfig', record.name, record.mockConfig, record.value);
  onDataChange();
};

const MOCK_PLACEHOLDER = '{{__MOCK__}}';

const isMockPlaceholder = (record: RequestParameter) => record.value === MOCK_PLACEHOLDER;

const getMockPlaceholderLabel = (record: RequestParameter) => {
  return buildMockExpression(record.mockConfig);
};

function buildMockExpression(config?: MockConfig): string {
  if (!config?.type) return MOCK_PLACEHOLDER;

  function needsQuote(value: string): boolean {
    return /[\s,():'"\\]/.test(value) || value === '';
  }

  function formatArg(value: any): string {
    if (value === undefined || value === null) return '';
    const str = String(value);
    if (needsQuote(str)) {
      return `'${str}'`;
    }
    return str;
  }

  const type = config.type;
  const args: string[] = [];

  switch (type) {
    case 'fixed':
      return `@fixed(${formatArg(config.fixedValue)})`;
    case 'template':
      return config.templateId ? `@template(${config.templateId})` : '@template()';
    case 'name':
    case 'company':
    case 'address':
      args.push(formatArg(config.locale || 'zh'));
      break;
    case 'character':
      args.push(formatArg(config.caseType || 'lower'));
      if (config.length !== undefined && config.length !== null) {
        args.push(formatArg(config.length));
      }
      break;
    case 'text':
      if (config.length !== undefined && config.length !== null) {
        args.push(formatArg(config.length));
      }
      break;
    case 'int':
    case 'long':
      args.push(formatArg(config.min ?? 0));
      args.push(formatArg(config.max ?? 100));
      break;
    case 'float':
    case 'double':
      args.push(formatArg(config.min ?? 0));
      args.push(formatArg(config.max ?? 100));
      if (config.scale !== undefined && config.scale !== null) {
        args.push(formatArg(config.scale));
      }
      break;
    case 'date':
    case 'datetime':
    case 'time':
      args.push(formatArg(config.format || 'yyyy-MM-dd HH:mm:ss'));
      break;
    case 'choice':
      args.push(formatArg(config.choices || ''));
      break;
  }

  if (args.length === 0) {
    return `@${type}()`;
  }
  return `@${type}(${args.join(', ')})`;
}

const openMockPopover = (rowIndex: number) => {
  mockPopoverVisibleMap.value[rowIndex] = true;
};

const clearMockConfig = (record: RequestParameter) => {
  record.mockConfig = undefined;
  record.value = '';
  onDataChange();
};

const insertExpression = (record: RequestParameter, expression: string) => {
  if (record.type === ParameterType.ARRAY) {
    const arr = parseJsonArray(record.value)
    arr.push(expression)
    record.value = JSON.stringify(arr)
  } else {
    const currentValue = record.value || ''
    if (!currentValue) {
      record.value = expression
    } else {
      const separator = currentValue.endsWith(' ') ? '' : ' '
      record.value = currentValue + separator + expression
    }
  }
  onDataChange()
};

const onTypeChange = (record: RequestParameter) => {
  // 类型切换后清空旧值，防止脏数据导致前端解析报错
  switch (record.type) {
    case ParameterType.BOOLEAN:
      record.value = 'true'
      break
    case ParameterType.INTEGER:
    case ParameterType.NUMBER:
      record.value = '0'
      break
    case ParameterType.JSON:
      record.value = '{}'
      break
    case ParameterType.ARRAY:
      record.value = '[""]'  // 默认一个空元素
      break
    case ParameterType.FILE:
      record.value = ''
      break
    case ParameterType.STRING:
    default:
      record.value = ''
      break
  }
  onDataChange()
}

const onBooleanChange = (record: RequestParameter, val: boolean | string | number) => {
  record.value = String(val === true || val === 'true')
  onDataChange()
}

// ==================== ARRAY 类型处理 ====================

const parseJsonArray = (value?: string): string[] => {
  if (!value) return []
  try {
    const parsed = JSON.parse(value)
    return Array.isArray(parsed) ? parsed.map(String) : []
  } catch {
    return []
  }
}

const getArrayValue = (record: RequestParameter): string[] => {
  return parseJsonArray(record.value)
}

// 用于 UI 展示：至少保留一个空元素输入框，避免无输入框可操作
const getArrayDisplayValue = (record: RequestParameter): string[] => {
  const arr = getArrayValue(record)
  return arr.length > 0 ? arr : ['']
}

const onArrayItemChange = (record: RequestParameter, index: number, val: string) => {
  const arr = getArrayValue(record)
  arr[index] = val
  record.value = JSON.stringify(arr)
  onDataChange()
}

const addArrayItem = (record: RequestParameter, index: number) => {
  const arr = getArrayValue(record)
  // 如果实际数组为空（UI 展示了一个兜底空元素），先补一个空元素再往后插入
  if (arr.length === 0) {
    arr.splice(0, 0, '')
  }
  arr.splice(index + 1, 0, '')
  record.value = JSON.stringify(arr)
  onDataChange()
}

const removeArrayItem = (record: RequestParameter, index: number) => {
  const arr = getArrayValue(record)
  arr.splice(index, 1)
  record.value = JSON.stringify(arr)
  onDataChange()
}

// array 元素级 Mock：把 @expression 写入对应下标的元素
const onArrayItemMockSelect = (record: RequestParameter, config: MockConfig, itemIndex: number, rowIndex: number) => {
  const expression = buildMockExpression(config)
  const arr = getArrayValue(record)
  arr[itemIndex] = expression
  record.value = JSON.stringify(arr)
  arrayItemMockVisibleMap.value[getArrayItemMockKey(rowIndex, itemIndex)] = false
  onDataChange()
}

const closeArrayItemMockPopover = (rowIndex: number, itemIndex: number) => {
  arrayItemMockVisibleMap.value[getArrayItemMockKey(rowIndex, itemIndex)] = false
}

const isStringType = (record: RequestParameter) => record.type === undefined || record.type === ParameterType.STRING
const isIntegerType = (record: RequestParameter) => record.type === ParameterType.INTEGER
const isNumberType = (record: RequestParameter) => record.type === ParameterType.NUMBER
const isBooleanType = (record: RequestParameter) => record.type === ParameterType.BOOLEAN
const isJsonType = (record: RequestParameter) => record.type === ParameterType.JSON
const isFileType = (record: RequestParameter) => record.type === ParameterType.FILE
const isArrayType = (record: RequestParameter) => record.type === ParameterType.ARRAY

const openFileSelector = (rowIndex: number) => {
  selectedRowIndex.value = rowIndex
  fileInputRef.value?.click()
}

const handleFileChange = async (event: Event) => {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file || selectedRowIndex.value === null) return

  const record = tableData.value[selectedRowIndex.value]
  if (!record) return

  fileUploading.value = true
  try {
    const res: any = await uploadFile(file)
    if (res.code === 200 && res.data) {
      record.value = res.data.fileId
      onDataChange()
      message.success(t('api.param.uploadSuccess'))
    } else {
      message.error(res.msg || t('api.param.uploadFailed'))
    }
  } catch (e) {
    message.error(t('api.param.uploadError'))
  } finally {
    fileUploading.value = false
    input.value = ''
  }
}

const getFileName = (fileId?: string) => {
  if (!fileId) return ''
  const parts = fileId.split('_')
  return parts.length > 1 ? decodeURIComponent(parts[parts.length - 1]) : fileId
}

const addRow = () => {
  if (props.disabled) return;
  tableData.value.push(new RequestParameter())
  emit('change')
}

const deleteRow = (index: number) => {
  if (props.disabled) return;
  tableData.value.splice(index, 1)
  emit('change')
}

const onDataChange = () => {
  emit('change')
}

/**
 * 参数名输入处理：过滤非法字符，只允许中文、英文、数字、下划线
 * Header / Mock 响应头除外：允许标准 HTTP token 字符（含连字符）
 */
const onNameInput = (record: RequestParameter, value: string) => {
  if (isHeaderLikeContext.value) {
    return;
  }
  const filtered = value.replace(/[^一-龥a-zA-Z0-9_]/g, '');
  if (filtered !== value) {
    record.name = filtered;
  }
  onDataChange();
};

/**
 * 校验所有启用的参数
 * 规则：
 *   1. 参数名必填、长度1-50、只能包含中文/英文/数字/下划线
 *   2. ARRAY 类型值必须是合法 JSON 数组
 */
const validateAll = (): { valid: boolean; message: string } => {
  for (let i = 0; i < tableData.value.length; i++) {
    const record = tableData.value[i];
    if (record.disabled) continue;

    const name = record.name?.trim();
    if (!name) {
      return { valid: false, message: t('api.param.rowNameRequired', {row: i + 1}) };
    }
    if (name.length > 50) {
      return { valid: false, message: t('api.param.rowNameTooLong', {row: i + 1}) };
    }
    if (isHeaderLikeContext.value) {
      // HTTP header 名按 RFC 7230 token 规则校验：字母/数字 + !#$%&'*+-.^_`|~
      const headerRegex = /^[A-Za-z0-9!#$%&'*+\-.^_`|~]+$/;
      if (!headerRegex.test(name)) {
        return { valid: false, message: t('api.param.rowNameInvalidHeader', {row: i + 1}) };
      }
    } else {
      const regex = /^[一-龥a-zA-Z0-9_]+$/;
      if (!regex.test(name)) {
        return { valid: false, message: t('api.param.rowNameInvalid', {row: i + 1}) };
      }
    }

    if (record.type === ParameterType.ARRAY) {
      try {
        const parsed = JSON.parse(record.value || '[]')
        if (!Array.isArray(parsed)) {
          return { valid: false, message: t('api.param.rowArrayNotArray', {row: i + 1}) };
        }
      } catch {
        return { valid: false, message: t('api.param.rowArrayInvalidJson', {row: i + 1}) };
      }
    }
  }
  return { valid: true, message: '' };
};

const getData = () => tableData.value.map(item => ({
  ...item,
  // 后端枚举按名称反序列化，前端 TypeScript enum 编译为数字，
  // 保存时需转为字符串名称，否则后端 fastjson 报 "parse enum ParameterType error, value: 0.0"
  type: typeof item.type === 'number' && item.type in ParameterType
    ? (ParameterType as any)[item.type]
    : item.type,
}))
const setData = (data: any[]) => {
  if (data && data.length) {
    const mapped = data.map(item => {
      // 后端返回枚举名（如 'STRING'）时转为前端枚举数值
      let type = normalizeParameterType(item.type)
      let value = item.value

      // 根据上下文规范化不支持的类型
      if (props.context === 'query' && (
          type === ParameterType.JSON ||
          type === ParameterType.FILE
      )) {
        type = ParameterType.STRING
      }
      if ((props.context === 'header' || props.context === 'cookie' || props.context === 'mockHeader') &&
          type !== ParameterType.STRING) {
        type = ParameterType.STRING
      }
      if (props.context === 'variable' && type === ParameterType.FILE) {
        type = ParameterType.STRING
      }

      // ARRAY 值非法时兜底，防止前端解析报错
      if (type === ParameterType.ARRAY) {
        try {
          const parsed = JSON.parse(value || '[]')
          if (!Array.isArray(parsed)) value = '[]'
        } catch {
          value = '[]'
        }
      }

      return {
        ...item,
        type,
        value,
        disabled: item.disabled ?? false,
      }
    })
    // 按索引复用原行对象：保持 WeakMap 行 key 稳定，避免输入过程中表格行与输入框被卸载重建、丢失焦点
    const existing = tableData.value
    tableData.value = mapped.map((nextItem, i) => {
      const prev = existing[i] as Record<string, any> | undefined
      if (!prev) return nextItem
      Object.keys(prev).forEach((key) => {
        if (!(key in nextItem)) delete prev[key]
      })
      Object.assign(prev, nextItem)
      return prev as RequestParameter
    })
  } else {
    tableData.value = []
  }
}

defineExpose({getData, setData, addRow, validateAll})
</script>

<style scoped lang="less">
.parameter-table {
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.parameter-table-scroll {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.parameter-table .add-btn {
  flex-shrink: 0;
  margin-top: 10px;
}

:deep(.ant-table-cell) {
  padding: 6px 8px !important;
}

:deep(.ant-table table) {
  table-layout: fixed;
}

:deep(.ant-table-tbody > tr > td) {
  overflow: hidden;
}

:deep(.ant-table-cell) .ant-input,
:deep(.ant-table-cell) .ant-select,
:deep(.ant-table-cell) .ant-textarea,
:deep(.ant-table-cell) .ant-input-number {
  width: 100%;
}

.file-cell {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.file-cell .file-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--color-text-2);
  font-size: 13px;
}

.complex-cell {
  display: flex;
  flex-direction: row;
  align-items: center;
  gap: 4px;
  min-width: 0;
}

.complex-cell > .ant-input-number {
  flex: 1;
  min-width: 0;
}

.complex-cell > .ant-switch {
  flex-shrink: 0;
}

.complex-cell .cell-actions {
  flex-shrink: 0;
}

.array-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.array-item {
  display: flex;
  align-items: center;
  gap: 4px;
}

.array-item .ant-input {
  flex: 1;
  min-width: 0;
}

.array-item .ant-btn {
  flex-shrink: 0;
  padding: 0 4px;
}

.mock-placeholder-cell {
  display: flex;
  align-items: center;
  min-height: 32px;
}

.mock-placeholder-tag {
  cursor: pointer;
  user-select: none;
}

.mock-placeholder-tag :deep(.ant-tag-close-icon) {
  margin-left: 4px;
}
</style>
