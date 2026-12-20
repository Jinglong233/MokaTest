<template>
  <div class="api-case-list">
    <!-- 操作栏 -->
    <div class="case-list-header">
      <div class="case-count">{{ $t('api.case.totalCount', {count: caseList.length}) }}</div>
      <Space>
        <slot name="actions" />
        <Button type="primary" @click="refreshCases">
          <template #icon><RefreshOutline class="case-btn-icon" /></template>
          {{ $t('api.common.refresh') }}
        </Button>
      </Space>
    </div>

    <!-- 用例表格：占满容器宽高，分页 sticky 常驻右下角 -->
    <div class="case-table-wrapper">
      <Table
        :columns="columns"
        :data-source="caseList"
        :loading="loading"
        :pagination="pagination"
        :bordered="false"
        size="small"
        row-key="id"
      >
        <template #emptyText>
          <Empty :description="$t('api.case.empty')" />
        </template>
      </Table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, watch } from 'vue'
import { App, Button, Empty, Space, Table, Tag } from 'antdv-next'
import type { TableColumnsType } from 'antdv-next'
import { CreateOutline, RefreshOutline, TrashOutline } from '@vicons/ionicons5'
import { getCases, deleteApi } from '@/api/MyApi/apiInterface'
import usePermission from '@/hooks/permission'
import { ApiRequest } from '@/types/domain/api/ApiRequest'
import { useI18n } from 'vue-i18n'

interface Props {
  sourceId?: number
}

const { t } = useI18n()
const { message, modal } = App.useApp()

const props = defineProps<Props>()
const emit = defineEmits<{
  (e: 'editCase', data: ApiRequest): void
}>()

const permission = usePermission()
const hasApiUpdatePermission = computed(() => permission.hasPermission('auto:api:update'))
const hasApiDeletePermission = computed(() => permission.hasPermission('auto:api:delete'))

const caseList = ref<ApiRequest[]>([])
const loading = ref(false)

// 分页常驻右下角
const pagination = reactive({
  pageSize: 10,
  showSizeChanger: false,
  position: ['bottomRight'],
})

const loadCases = async () => {
  if (!props.sourceId) return
  loading.value = true
  try {
    const res = await getCases(props.sourceId)
    if (res.code === 200) {
      caseList.value = res.data || []
    }
  } catch (e) {
    console.error('加载用例列表失败', e)
  } finally {
    loading.value = false
  }
}

const refreshCases = () => {
  loadCases()
}

const deleteCase = async (id?: number) => {
  if (!id) return
  const res = await deleteApi(id)
  if (res.code === 200) {
    message.success({ content: t('api.common.deleteSuccess'), duration: 2 })
    loadCases()
  } else {
    message.error({ content: res.msg || t('api.common.deleteFailed'), duration: 2 })
  }
}

const confirmDeleteCase = (item: ApiRequest) => {
  modal.confirm({
    title: t('api.case.confirmDeleteTitle'),
    content: t('api.case.confirmDeleteContent', {name: item.apiName || t('api.case.unnamed')}),
    okText: t('qa.common.delete'),
    cancelText: t('qa.common.cancel'),
    okButtonProps: { danger: true },
    onOk: () => {
      deleteCase(item.id)
    }
  })
}

const editCase = (item: ApiRequest) => {
  emit('editCase', item)
}

const formatTime = (time?: Date | string) => {
  if (!time) return ''
  const date = new Date(time)
  return date.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}

const getMethodColor = (method?: string) => {
  switch ((method || 'GET').toUpperCase()) {
    case 'GET': return '#0e8a16'
    case 'POST': return '#0969da'
    case 'PUT': return '#9a6700'
    case 'DELETE': return '#cf222e'
    case 'PATCH': return '#8957e5'
    default: return '#666'
  }
}

const iconVNode = (icon: any) => h(icon, { style: { width: '1em', height: '1em' } })

const columns = computed<TableColumnsType<ApiRequest>>(() => [
  {
    title: t('api.case.colName'),
    dataIndex: 'apiName',
    width: 240,
    render: (_, record) =>
      h('span', { class: 'case-name-cell' }, record.apiName || t('api.case.unnamed')),
  },
  {
    title: t('api.case.colMethod'),
    dataIndex: 'requestMethod',
    width: 100,
    align: 'center',
    render: (_, record) =>
      h(
        Tag,
        {
          style: {
            backgroundColor: getMethodColor(record.requestMethod),
            borderColor: getMethodColor(record.requestMethod),
            color: '#fff',
          },
        },
        {
          default: () => record.requestMethod || 'GET',
        }
      ),
  },
  {
    title: t('api.case.colCreateTime'),
    dataIndex: 'createTime',
    width: 160,
    render: (_, record) => formatTime(record.createTime),
  },
  {
    title: t('api.case.colUpdateTime'),
    dataIndex: 'updateTime',
    width: 160,
    render: (_, record) => formatTime(record.updateTime),
  },
  {
    title: t('qa.common.operation'),
    width: 120,
    align: 'center',
    render: (_, record) => {
      const actions = []
      if (hasApiUpdatePermission.value) {
        actions.push(
          h(
            Button,
            { type: 'text', size: 'small', onClick: () => editCase(record) },
            { icon: () => iconVNode(CreateOutline), default: () => t('api.common.edit') }
          )
        )
      }
      if (hasApiDeletePermission.value) {
        actions.push(
          h(
            Button,
            {
              type: 'text',
              size: 'small',
              danger: true,
              onClick: () => confirmDeleteCase(record),
            },
            { icon: () => iconVNode(TrashOutline) }
          )
        )
      }
      return h(Space, null, { default: () => actions })
    },
  },
])

onMounted(() => {
  loadCases()
})

watch(() => props.sourceId, () => {
  loadCases()
})

defineExpose({
  refreshCases,
  loadCases,
})
</script>

<style scoped lang="less">
.api-case-list {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.case-list-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 16px;
  border-bottom: 1px solid #e5e5e5;
  flex-shrink: 0;

  .case-count {
    font-size: 13px;
    color: #666;
  }
}

.case-table-wrapper {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 8px;
}

/* 分页钉在容器右下角：不随表体滚动离开视野 */
.case-table-wrapper :deep(.ant-table-pagination) {
  position: sticky;
  bottom: 0;
  z-index: 2;
  margin: 8px 0 0;
  padding: 8px 0;
  background: #fff;
}

.case-name-cell {
  font-weight: 500;
  color: #333;
}

.case-btn-icon {
  width: 1em;
  height: 1em;
}
</style>
