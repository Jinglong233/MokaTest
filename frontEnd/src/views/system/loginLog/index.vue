<template>
  <div class="login-log-page">
    <Card variant="borderless" class="log-card" title="登录日志">
      <!-- 筛选栏 -->
      <div class="filter-bar">
        <div class="filter-left">
          <div class="filter-field">
            <label class="filter-label">状态</label>
            <Select
              v-model:value="searchStatus"
              :options="statusOptions"
              placeholder="状态"
              allow-clear
            />
          </div>
          <div class="filter-field">
            <label class="filter-label">用户名</label>
            <Input
              v-model:value="searchKeyword"
              placeholder="搜索用户名或昵称"
              allow-clear
              @press-enter="handleSearch"
            />
          </div>
          <div class="filter-field">
            <label class="filter-label">IP</label>
            <Input
              v-model:value="searchIp"
              placeholder="搜索IP"
              allow-clear
              @press-enter="handleSearch"
            />
          </div>
          <div class="filter-field filter-field-range">
            <label class="filter-label">时间</label>
            <DateRangePicker
              v-model:value="searchTimeRange"
              show-time
              format="YYYY-MM-DD HH:mm:ss"
              allow-clear
            />
          </div>
          <div class="filter-actions">
            <Button type="primary" @click="handleSearch">
              <template #icon>
                <SearchOutline class="btn-icon"/>
              </template>
              查询
            </Button>
            <Button @click="handleReset">重置</Button>
          </div>
        </div>
        <div class="filter-right">
          <Button
            danger
            :disabled="selectedIds.length === 0"
            @click="handleBatchDelete"
          >
            <template #icon>
              <TrashOutline class="btn-icon"/>
            </template>
            批量删除
          </Button>
          <Popconfirm
            title="确定清空全部登录日志吗？该操作不可恢复！"
            ok-text="清空"
            cancel-text="取消"
            @confirm="handleClear"
          >
            <Button danger>
              <template #icon>
                <BrushOutline class="btn-icon"/>
              </template>
              清空
            </Button>
          </Popconfirm>
          <Button @click="handleExport">
            <template #icon>
              <DownloadOutline class="btn-icon"/>
            </template>
            导出
          </Button>
        </div>
      </div>

      <!-- 表格 -->
      <LoadError v-if="loadError" @retry="loadList"/>
      <div v-else class="table-fill">
        <Table
          class="log-table"
          :columns="columns"
          :data-source="logList"
          :loading="loading"
          :row-key="rowKey"
          :row-selection="{ selectedRowKeys: selectedIds, onChange: handleSelectionChange, fixed: true }"
          :scroll="{ x: 1130 }"
          :pagination="pagination"
          :row-class-name="rowClassName"
          @change="handleTableChange"
        />
      </div>
    </Card>
  </div>
</template>

<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import type { Component } from 'vue';
import type { Dayjs } from 'dayjs';
import {
  App,
  Button,
  Card,
  DateRangePicker,
  Input,
  Popconfirm,
  Select,
  Table,
  Tag,
  Tooltip,
} from 'antdv-next';
import type { TableColumnsType } from 'antdv-next';
import { BrushOutline, DownloadOutline, SearchOutline, TrashOutline } from '@vicons/ionicons5';
import dayjs from 'dayjs';
import {
  getLoginLogList,
  deleteLoginLog,
  batchDeleteLoginLog,
  clearLoginLog,
  exportLoginLog,
} from '@/api/MyApi/loginLog';
import { parseBrowser, parseOs } from '@/utils/uaParse';
import useLoadState from '@/hooks/useLoadState';
import LoadError from '@/components/load-error/index.vue';

const { message } = App.useApp();

const iconVNode = (icon: Component, style: Record<string, string> = {}) =>
  h(icon, { style: { width: '1em', height: '1em', ...style } });

const { loading, loadError, track } = useLoadState();
const logList = ref<any[]>([]);
const selectedIds = ref<number[]>([]);

const searchStatus = ref<string | null>(null);
const searchKeyword = ref('');
const searchIp = ref('');
const searchTimeRange = ref<[Dayjs, Dayjs] | null>(null);
const statusOptions = [
  { label: '成功', value: 'SUCCESS' },
  { label: '失败', value: 'FAIL' },
];

const pagination = reactive({
  current: 1,
  pageSize: 20,
  total: 0,
  showSizeChanger: true,
  pageSizeOptions: ['10', '20', '30', '50'],
  showQuickJumper: true,
  showTotal: (total: number) => `共 ${total} 条`,
});

interface LoginLogRow {
  id: number;
  operateTime: string;
  username: string;
  nickname: string;
  status: string;
  message: string;
  ip: string;
  ipRegion: string;
  userAgent: string;
}

const rowKey = (row: LoginLogRow) => row.id;

const rowClassName = (_row: LoginLogRow, index: number) => (index % 2 === 1 ? 'll-striped-row' : '');

const columns: TableColumnsType<LoginLogRow> = [
  { title: '时间', dataIndex: 'operateTime', key: 'operateTime', width: 165 },
  {
    title: '用户',
    key: 'username',
    width: 160,
    render(_, row) {
      const name = row.nickname || row.username || '-';
      const children: any[] = [h('span', null, name)];
      if (row.nickname && row.username) {
        children.push(h('span', { class: 'll-username' }, `(${row.username})`));
      }
      return h('div', { class: 'll-user' }, children);
    },
  },
  {
    title: '状态',
    key: 'status',
    width: 70,
    align: 'center',
    render(_, row) {
      const success = row.status === 'SUCCESS';
      return h(Tag, { color: success ? 'success' : 'error' }, { default: () => (success ? '成功' : '失败') });
    },
  },
  {
    title: '失败原因',
    key: 'message',
    width: 110,
    render(_, row) {
      return row.message
        ? h('span', { class: 'll-danger' }, row.message)
        : h('span', { class: 'll-muted' }, '-');
    },
  },
  {
    title: 'IP',
    key: 'ip',
    width: 130,
    render(_, row) {
      return h('span', { class: 'll-mono' }, row.ip || '-');
    },
  },
  {
    title: '归属地',
    key: 'ipRegion',
    width: 130,
    render(_, row) {
      return row.ipRegion
        ? h(Tag, { color: row.ipRegion === '内网IP' ? 'default' : 'processing' }, { default: () => row.ipRegion })
        : h('span', { class: 'll-muted' }, '-');
    },
  },
  {
    title: '浏览器',
    key: 'browser',
    width: 120,
    render(_, row) {
      return h(Tooltip, { title: row.userAgent }, {
        default: () => h('span', null, parseBrowser(row.userAgent)),
      });
    },
  },
  {
    title: '操作系统',
    key: 'os',
    width: 130,
    render(_, row) {
      return h(Tooltip, { title: row.userAgent }, {
        default: () => h('span', null, parseOs(row.userAgent)),
      });
    },
  },
  {
    title: '操作',
    key: 'operations',
    width: 80,
    align: 'center',
    fixed: 'right',
    render(_, row) {
      return h(
        Popconfirm,
        {
          title: '确定删除该条日志吗？',
          okText: '删除',
          cancelText: '取消',
          onConfirm: () => handleDelete(row),
        },
        {
          default: () => h(
            Tooltip,
            { title: '删除' },
            {
              default: () => h(
                Button,
                { size: 'small', type: 'text', danger: true },
                { icon: () => iconVNode(TrashOutline) }
              ),
            }
          ),
        }
      );
    },
  },
];

const buildParams = () => {
  const params: any = {
    status: searchStatus.value ?? undefined,
    keyword: searchKeyword.value || undefined,
    ip: searchIp.value || undefined,
  };
  if (searchTimeRange.value) {
    const [start, end] = searchTimeRange.value;
    params.startTime = dayjs(start).format('YYYY-MM-DD HH:mm:ss');
    params.endTime = dayjs(end).format('YYYY-MM-DD HH:mm:ss');
  }
  return params;
};

const loadList = async () => {
  const params: any = {
    ...buildParams(),
    pageNum: pagination.current,
    pageSize: pagination.pageSize,
  };
  const res: any = await track(getLoginLogList(params));
  if (res?.code === 200) {
    logList.value = res.data.list || [];
    pagination.total = res.data.total || 0;
    selectedIds.value = [];
  } else {
    loadError.value = true;
  }
};

const handleSelectionChange = (keys: (string | number)[]) => {
  selectedIds.value = keys.map((k) => Number(k));
};

const handleTableChange = (pagi: any) => {
  pagination.current = pagi.current;
  pagination.pageSize = pagi.pageSize;
  loadList();
};

const handleSearch = () => {
  pagination.current = 1;
  loadList();
};

const handleReset = () => {
  searchStatus.value = null;
  searchKeyword.value = '';
  searchIp.value = '';
  searchTimeRange.value = null;
  pagination.current = 1;
  loadList();
};

const handleDelete = async (record: any) => {
  const res: any = await deleteLoginLog(record.id);
  if (res?.code === 200) {
    message.success('删除成功');
    loadList();
  } else {
    message.error(res?.msg || '删除失败');
  }
};

const handleBatchDelete = async () => {
  if (selectedIds.value.length === 0) return;
  const res: any = await batchDeleteLoginLog(selectedIds.value);
  if (res?.code === 200) {
    message.success(`已删除 ${selectedIds.value.length} 条日志`);
    loadList();
  } else {
    message.error(res?.msg || '批量删除失败');
  }
};

const handleClear = async () => {
  const res: any = await clearLoginLog();
  if (res?.code === 200) {
    message.success('已清空登录日志');
    pagination.current = 1;
    loadList();
  } else {
    message.error(res?.msg || '清空失败');
  }
};

const handleExport = async () => {
  try {
    const res: any = await exportLoginLog(buildParams());
    const blobData = res.data || res;
    const blob = blobData instanceof Blob ? blobData : new Blob([blobData], {
      type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `login-log-${Date.now()}.xlsx`;
    a.click();
    URL.revokeObjectURL(url);
  } catch (e) {
    message.error('导出失败');
  }
};

onMounted(() => {
  loadList();
});
</script>

<style lang="less">
/* 表格 render 函数创建的元素不带 scoped 属性，样式挂全局（ll- 前缀防串页） */
.ll-muted {
  color: var(--color-text-3);
}

.ll-danger {
  color: #d03050;
}

.ll-mono {
  font-family: 'Menlo', 'Monaco', monospace;
}

.ll-user {
  display: inline-flex;
  align-items: baseline;
  gap: 4px;
}

.ll-username {
  color: var(--color-text-3);
  font-size: 12px;
}

.ll-striped-row > td {
  background: var(--color-fill-1);
}
</style>

<style scoped>
.login-log-page {
  width: 100%;
  height: 100%;
  padding: 4px 0 0;
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.log-card {
  border-radius: 12px;
  border: 1px solid var(--ant-color-border-secondary, rgba(15, 23, 42, 0.06));
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.04), 0 8px 24px rgba(15, 23, 42, 0.05);
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.log-card :deep(.ant-card-head) {
  flex-shrink: 0;
  min-height: 48px;
}

.log-card :deep(.ant-card-body) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.table-fill {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.filter-bar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px 16px;
  margin-bottom: 16px;
  flex-shrink: 0;
}

.filter-left {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px 16px;
  flex: 1;
  min-width: 0;
}

.filter-field {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 264px;
}

.filter-field-range {
  width: 544px;
}

.filter-label {
  width: 72px;
  flex-shrink: 0;
  font-size: 13px;
  color: var(--color-text-2);
  text-align: right;
  white-space: nowrap;
}

.filter-field :deep(.ant-input-affix-wrapper),
.filter-field :deep(.ant-input),
.filter-field :deep(.ant-select),
.filter-field :deep(.ant-picker) {
  flex: 1;
  min-width: 0;
}

.filter-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.btn-icon {
  width: 1em;
  height: 1em;
}
</style>
