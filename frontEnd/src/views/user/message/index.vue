<template>
  <div class="message-list-page">
    <Breadcrumb :items="['menu.user', 'menu.user.message']"/>

    <div class="message-layout">
      <n-card class="sidebar-card" :bordered="false">
        <div
          v-for="g in sidebarGroups"
          :key="g.key"
          class="sidebar-item"
          :class="{ active: activeGroup === g.key }"
          @click="selectCategory(g.key)"
        >{{ g.title }}</div>
      </n-card>
      <n-card class="general-card">
        <template #header>
          我的消息
        </template>
        <template #header-extra>
          <n-space :size="8">
            <n-button quaternary circle @click="loadData()">
              <n-icon :component="RefreshOutline"/>
            </n-button>
            <n-popconfirm @positive-click="handleBatchDelete">
              <template #trigger>
                <n-button type="error" secondary :disabled="!selectedKeys.length">批量删除</n-button>
              </template>
              确认删除选中的消息吗？
            </n-popconfirm>
            <n-button type="primary" @click="handleAllRead">全部已读</n-button>
          </n-space>
        </template>

        <n-tabs v-model:value="activeTab" @update:value="onTabChange">
          <n-tab-pane name="all" tab="全部"/>
          <n-tab-pane name="mention" tab="@我的"/>
          <n-tab-pane name="unread" tab="未读"/>
          <n-tab-pane name="read" tab="已读"/>
        </n-tabs>
        <n-data-table
            v-model:checked-row-keys="selectedKeys"
            remote
            :columns="columns"
            :data="messageList"
            :loading="loading"
            :pagination="pagination"
            :row-key="rowKey"
            @update:page="handlePageChange"
            @update:page-size="handlePageSizeChange"
        />
      </n-card>
    </div>
  </div>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'Message' };
</script>

<script lang="ts" setup>
import {ref, reactive, onMounted, h} from 'vue';
import type {VNodeChild} from 'vue';
import {NButton, NPopconfirm, NSpace, NTag} from 'naive-ui';
import type {DataTableColumns, PaginationInfo} from 'naive-ui';
import {RefreshOutline} from '@vicons/ionicons5';
import {useRouter} from 'vue-router';
import {Message} from '@/ui/compat/message';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import {
  queryMessageList,
  markMessageRead,
  markAllMessagesRead,
  deleteMessage,
  MessageRecord,
} from '@/api/message';
import {useMessageNavigator} from '@/hooks/message-navigator';

const router = useRouter();
const {navigate} = useMessageNavigator();
const loading = ref(false);
const messageList = ref<MessageRecord[]>([]);

const sidebarGroups = [
  { key: 'all', title: '全部消息' },
  { key: 'testPlan', title: '测试计划' },
  { key: 'bug', title: 'BUG池' },
  { key: 'requirement', title: '需求池' },
  { key: 'testCase', title: '测试用例' },
];
const activeGroup = ref('all');
const activeTab = ref('all');
const selectedKeys = ref<number[]>([]);

const rowKey = (row: MessageRecord) => row.id;

const columns: DataTableColumns<MessageRecord> = [
  {
    title: '状态', key: 'isRead', width: 90,
    render(row) {
      return row.isRead
          ? h(NTag, { size: 'small' }, { default: () => '已读' })
          : h(NTag, { size: 'small', type: 'error' }, { default: () => '未读' });
    },
  },
  {
    title: '标题', key: 'title',
    render(row) {
      return h(
          NButton,
          { text: true, type: 'primary', style: { fontWeight: row.isRead ? 'normal' : 'bold' }, onClick: () => navigate(row) },
          { default: () => row.title }
      );
    },
  },
  {
    title: '内容', key: 'content',
    render(row) {
      return h('span', { class: 'msg-content', title: row.content }, row.content);
    },
  },
  {
    title: '业务类型', key: 'bizType', width: 110,
    render(row) {
      if (row.bizType === 'bug') return h(NTag, { size: 'small', type: 'error' }, { default: () => 'BUG' });
      if (row.bizType === 'requirement') return h(NTag, { size: 'small', type: 'info' }, { default: () => '需求' });
      return h('span', { style: 'color: #86909c' }, '-');
    },
  },
  { title: '时间', key: 'createTime', width: 170 },
  {
    title: '操作', key: 'operations', width: 180, fixed: 'right',
    render(row) {
      const children: VNodeChild[] = [];
      if (!row.isRead) {
        children.push(
            h(NButton, { size: 'small', quaternary: true, onClick: () => handleRead(row) },
                { default: () => '标为已读' })
        );
      }
      children.push(
          h(NPopconfirm, { onPositiveClick: () => handleDelete(row.id) }, {
            trigger: () =>
                h(NButton, { size: 'small', quaternary: true, type: 'error' }, { default: () => '删除' }),
            default: () => '确认删除该消息吗？',
          })
      );
      return h(NSpace, { size: 4, wrap: false }, { default: () => children });
    },
  },
];

function selectCategory(group: string) {
  activeGroup.value = group;
  selectedKeys.value = [];
  pagination.page = 1;
  loadData();
}

function onTabChange() {
  selectedKeys.value = [];
  pagination.page = 1;
  loadData();
}

function getParams() {
  const params: { bizType?: string; isRead?: number; isMention?: boolean } = {};
  if (activeGroup.value !== 'all') params.bizType = activeGroup.value;
  if (activeTab.value === 'unread') params.isRead = 0;
  else if (activeTab.value === 'read') params.isRead = 1;
  if (activeTab.value === 'mention') params.isMention = true;
  return params;
}

const pagination = reactive({
  page: 1,
  pageSize: 10,
  itemCount: 0,
  showSizePicker: true,
  pageSizes: [10, 20, 30],
  prefix: ({ itemCount }: PaginationInfo) => `共 ${itemCount} 条`,
});

const handlePageChange = (page: number) => {
  pagination.page = page;
  loadData();
};

const handlePageSizeChange = (pageSize: number) => {
  pagination.pageSize = pageSize;
  pagination.page = 1;
  loadData();
};

const loadData = async () => {
  loading.value = true;
  try {
    const p = getParams();
    const res: any = await queryMessageList(pagination.page, pagination.pageSize, p.isRead, p.bizType, p.isMention);
    if (res.data) {
      messageList.value = (res.data.records || []).map((item: MessageRecord) => ({
        ...item,
      }));
      pagination.itemCount = res.data.total || 0;
    }
  } catch (e) {
    Message.error('加载消息列表失败');
  } finally {
    loading.value = false;
  }
};

const handleRead = async (record: MessageRecord) => {
  try {
    await markMessageRead(record.id);
    record.isRead = 1;
    window.dispatchEvent(new CustomEvent('message-read'));
    Message.success('已标记为已读');
  } catch (e) {
    Message.error('标记已读失败');
  }
};

const handleAllRead = async () => {
  try {
    await markAllMessagesRead();
    messageList.value.forEach((item) => (item.isRead = 1));
    window.dispatchEvent(new CustomEvent('message-read'));
    Message.success('全部已读');
  } catch (e) {
    Message.error('全部已读失败');
  }
};

const handleBatchDelete = async () => {
  try {
    await Promise.all(selectedKeys.value.map((id) => deleteMessage(id)));
    messageList.value = messageList.value.filter((item) => !selectedKeys.value.includes(item.id));
    selectedKeys.value = [];
    window.dispatchEvent(new CustomEvent('message-read'));
    Message.success('批量删除成功');
  } catch (e) {
    Message.error('批量删除失败');
  }
};

const handleDelete = async (id: number) => {
  try {
    await deleteMessage(id);
    messageList.value = messageList.value.filter((item) => item.id !== id);
    window.dispatchEvent(new CustomEvent('message-read'));
    Message.success('删除成功');
  } catch (e) {
    Message.error('删除失败');
  }
};

onMounted(() => {
  loadData();
});
</script>

<style scoped lang="less">
.message-list-page {
  padding: 20px;
  height: calc(100vh - 40px);
  display: flex;
  flex-direction: column;
}

.message-layout {
  display: flex;
  flex: 1;
  min-height: 0;
}

.sidebar-card {
  width: 140px;
  flex-shrink: 0;

  :deep(.n-card-content) {
    padding: 8px 0;
    height: 100%;
    border-right: 1px solid var(--color-neutral-3);
  }

  .sidebar-item {
    padding: 8px 16px;
    font-size: 13px;
    color: var(--color-text-2);
    cursor: pointer;
    &:hover {
      background: var(--color-fill-2);
    }
    &.active {
      background: var(--color-primary-light-1);
      color: rgb(var(--primary-6));
      font-weight: 500;
    }
  }
}

.general-card {
  flex: 1;
  border-radius: 4px;
}

:deep(.msg-content) {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

</style>
