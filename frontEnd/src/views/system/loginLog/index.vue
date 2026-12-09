<template>
  <div class="login-log-page">
    <n-card class="general-card" title="登录日志">
      <!-- 筛选栏 -->
      <n-flex justify="space-between" :wrap="true" style="margin-bottom: 16px">
        <n-flex :wrap="true">
          <n-select
            v-model:value="searchStatus"
            :options="statusOptions"
            placeholder="状态"
            clearable
            style="width: 100px"
          />
          <n-input
            v-model:value="searchKeyword"
            placeholder="搜索用户名或昵称"
            clearable
            style="width: 180px"
            @keydown.enter="handleSearch"
          />
          <n-input
            v-model:value="searchIp"
            placeholder="搜索IP"
            clearable
            style="width: 150px"
            @keydown.enter="handleSearch"
          />
          <n-date-picker
            v-model:value="searchTimeRange"
            type="datetimerange"
            clearable
            style="width: 340px"
          />
          <n-button type="primary" @click="handleSearch">
            <template #icon>
              <n-icon :component="SearchOutline"/>
            </template>
            查询
          </n-button>
          <n-button @click="handleReset">重置</n-button>
        </n-flex>
        <n-flex :wrap="true">
          <n-button
              type="error"
              secondary
              :disabled="selectedIds.length === 0"
              @click="handleBatchDelete"
          >
            <template #icon>
              <n-icon :component="TrashOutline"/>
            </template>
            批量删除
          </n-button>
          <n-popconfirm @positive-click="handleClear">
            <template #trigger>
              <n-button type="error" secondary>
                <template #icon>
                  <n-icon :component="BrushOutline"/>
                </template>
                清空
              </n-button>
            </template>
            确定清空全部登录日志吗？该操作不可恢复！
          </n-popconfirm>
          <n-button @click="handleExport">
            <template #icon>
              <n-icon :component="DownloadOutline"/>
            </template>
            导出
          </n-button>
        </n-flex>
      </n-flex>

      <!-- 表格 -->
      <LoadError v-if="loadError" @retry="loadList"/>
      <n-data-table
          v-else
          v-model:checked-row-keys="selectedIds"
          remote
          striped
          :columns="columns"
          :data="logList"
          :loading="loading"
          :pagination="pagination"
          :row-key="rowKey"
          :max-height="tableHeight"
          :scroll-x="1300"
          @update:page="handlePageChange"
          @update:page-size="handlePageSizeChange"
      />
    </n-card>
  </div>
</template>

<script setup lang="ts">
import {h, onMounted, onUnmounted, reactive, ref} from 'vue';
import {NButton, NIcon, NPopconfirm, NTag, NTooltip} from 'naive-ui';
import type {DataTableColumns, PaginationInfo} from 'naive-ui';
import {BrushOutline, DownloadOutline, SearchOutline, TrashOutline} from '@vicons/ionicons5';
import dayjs from 'dayjs';
import {Message} from '@/ui/compat/message';
import {
  getLoginLogList,
  deleteLoginLog,
  batchDeleteLoginLog,
  clearLoginLog,
  exportLoginLog,
} from '@/api/MyApi/loginLog';
import {parseBrowser, parseOs} from '@/utils/uaParse';
import useLoadState from '@/hooks/useLoadState';
import LoadError from '@/components/load-error/index.vue';

const {loading, loadError, track} = useLoadState();
const logList = ref<any[]>([]);
const selectedIds = ref<number[]>([]);

// 表格体高度 = 视口高 - 顶栏/卡片头/筛选栏/分页器等固定占位，窗口变化时重算
const tableHeight = ref(500);
const calcTableHeight = () => {
  tableHeight.value = Math.max(300, window.innerHeight - 330);
};

const searchStatus = ref<string | null>(null);
const searchKeyword = ref('');
const searchIp = ref('');
const searchTimeRange = ref<[number, number] | null>(null);
const statusOptions = [
  {label: '成功', value: 'SUCCESS'},
  {label: '失败', value: 'FAIL'},
];

const pagination = reactive({
  page: 1,
  pageSize: 20,
  itemCount: 0,
  showSizePicker: true,
  pageSizes: [10, 20, 30, 50],
  showQuickJumper: true,
  prefix: ({itemCount}: PaginationInfo) => `共 ${itemCount} 条`,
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

const columns: DataTableColumns<LoginLogRow> = [
  {type: 'selection'},
  {title: '时间', key: 'operateTime', width: 165},
  {
    title: '用户',
    key: 'username',
    width: 170,
    render(row) {
      const name = row.nickname || row.username || '-';
      const children = [h('span', null, name)];
      if (row.nickname && row.username) {
        children.push(h('span', {style: 'color: #86909c; font-size: 12px'}, `(${row.username})`));
      }
      return h('div', {style: 'display: inline-flex; align-items: baseline; gap: 4px'}, children);
    },
  },
  {
    title: '状态',
    key: 'status',
    width: 80,
    align: 'center',
    render(row) {
      const success = row.status === 'SUCCESS';
      return h(
          NTag,
          {size: 'small', type: success ? 'success' : 'error'},
          {default: () => (success ? '成功' : '失败')}
      );
    },
  },
  {
    title: '失败原因',
    key: 'message',
    width: 130,
    render(row) {
      return row.message
          ? h('span', {style: 'color: #f53f3f'}, row.message)
          : h('span', {style: 'color: #86909c'}, '-');
    },
  },
  {
    title: 'IP',
    key: 'ip',
    width: 130,
    render(row) {
      return h('span', {style: 'font-family: monospace'}, row.ip || '-');
    },
  },
  {
    title: '归属地',
    key: 'ipRegion',
    width: 160,
    render(row) {
      return row.ipRegion
          ? h(
              NTag,
              {size: 'small', type: row.ipRegion === '内网IP' ? 'default' : 'info'},
              {default: () => row.ipRegion}
          )
          : h('span', {style: 'color: #86909c'}, '-');
    },
  },
  {
    title: '浏览器',
    key: 'browser',
    width: 110,
    render(row) {
      return h(
          NTooltip,
          {placement: 'top-start'},
          {
            trigger: () => h('span', null, parseBrowser(row.userAgent)),
            default: () => row.userAgent,
          }
      );
    },
  },
  {
    title: '操作系统',
    key: 'os',
    width: 110,
    render(row) {
      return h(
          NTooltip,
          {placement: 'top-start'},
          {
            trigger: () => h('span', null, parseOs(row.userAgent)),
            default: () => row.userAgent,
          }
      );
    },
  },
  {
    title: '操作',
    key: 'operations',
    width: 80,
    align: 'center',
    fixed: 'right',
    render(row) {
      return h(
          NPopconfirm,
          {onPositiveClick: () => handleDelete(row)},
          {
            trigger: () =>
                h(
                    NButton,
                    {size: 'small', type: 'error', quaternary: true},
                    {icon: () => h(NIcon, {component: TrashOutline})}
                ),
            default: () => '确定删除该条日志吗？',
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
  if (searchTimeRange.value && searchTimeRange.value.length === 2) {
    // date-picker 返回时间戳，统一格式化成 MySQL 可识别的字符串
    params.startTime = dayjs(searchTimeRange.value[0]).format('YYYY-MM-DD HH:mm:ss');
    params.endTime = dayjs(searchTimeRange.value[1]).format('YYYY-MM-DD HH:mm:ss');
  }
  return params;
};

const loadList = async () => {
  const params: any = {
    ...buildParams(),
    pageNum: pagination.page,
    pageSize: pagination.pageSize,
  };
  const res: any = await track(getLoginLogList(params));
  if (res?.code === 200) {
    logList.value = res.data.list || [];
    pagination.itemCount = res.data.total || 0;
    selectedIds.value = [];
  } else {
    loadError.value = true;
  }
};

const handleSearch = () => {
  pagination.page = 1;
  loadList();
};

const handleReset = () => {
  searchStatus.value = null;
  searchKeyword.value = '';
  searchIp.value = '';
  searchTimeRange.value = null;
  pagination.page = 1;
  loadList();
};

const handleDelete = async (record: any) => {
  const res: any = await deleteLoginLog(record.id);
  if (res?.code === 200) {
    Message.success('删除成功');
    loadList();
  } else {
    Message.error(res?.msg || '删除失败');
  }
};

const handleBatchDelete = async () => {
  if (selectedIds.value.length === 0) return;
  const res: any = await batchDeleteLoginLog(selectedIds.value);
  if (res?.code === 200) {
    Message.success(`已删除 ${selectedIds.value.length} 条日志`);
    loadList();
  } else {
    Message.error(res?.msg || '批量删除失败');
  }
};

const handleClear = async () => {
  const res: any = await clearLoginLog();
  if (res?.code === 200) {
    Message.success('已清空登录日志');
    pagination.page = 1;
    loadList();
  } else {
    Message.error(res?.msg || '清空失败');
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
    Message.error('导出失败');
  }
};

const handlePageChange = (page: number) => {
  pagination.page = page;
  loadList();
};

const handlePageSizeChange = (pageSize: number) => {
  pagination.pageSize = pageSize;
  pagination.page = 1;
  loadList();
};

onMounted(() => {
  calcTableHeight();
  window.addEventListener('resize', calcTableHeight);
  loadList();
});

onUnmounted(() => {
  window.removeEventListener('resize', calcTableHeight);
});
</script>

<style scoped>
.login-log-page {
  padding: 16px;
}

.text-ellipsis {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
