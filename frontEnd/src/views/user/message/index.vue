<template>
  <div class="message-list-page">
    <Breadcrumb :items="['menu.user', 'menu.user.message']"/>

    <div class="message-layout">
      <Card class="sidebar-card" variant="borderless">
        <div class="sidebar-title">消息分类</div>
        <div
            v-for="g in sidebarGroups"
            :key="g.key"
            class="sidebar-item"
            :class="{ active: activeGroup === g.key }"
            @click="selectCategory(g.key)"
        >{{ g.title }}</div>
      </Card>
      <Card class="message-card" variant="borderless">
        <Tabs v-model:active-key="activeTab" class="message-tabs" @change="onTabChange">
          <TabPane key="all" tab="全部"/>
          <TabPane key="mention" tab="@我的"/>
          <TabPane key="unread" tab="未读"/>
          <TabPane key="read" tab="已读"/>
          <template #rightExtra>
            <Space :size="8">
              <Tooltip title="刷新">
                <Button type="text" @click="loadData()">
                  <template #icon>
                    <RefreshOutline/>
                  </template>
                </Button>
              </Tooltip>
              <Popconfirm title="确认删除选中的消息吗？" @confirm="handleBatchDelete">
                <Button danger :disabled="!selectedKeys.length">批量删除</Button>
              </Popconfirm>
              <Button type="primary" @click="handleAllRead">全部已读</Button>
            </Space>
          </template>
        </Tabs>
        <div class="table-fill">
          <Table
              :columns="columns"
              :data-source="messageList"
              :loading="loading"
              :pagination="paginationConfig"
              :row-selection="rowSelection"
              row-key="id"
              :scroll="{ x: 'max-content' }"
          >
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'isRead'">
                <Tag v-if="record.isRead">已读</Tag>
                <Tag v-else color="red">未读</Tag>
              </template>
              <template v-else-if="column.key === 'title'">
                <Tooltip :title="record.title">
                  <span
                      class="msg-title"
                      :class="{ 'is-unread': !record.isRead }"
                      @click="handleTitleClick(record)"
                  >{{ record.title }}</span>
                </Tooltip>
              </template>
              <template v-else-if="column.key === 'content'">
                <Tooltip :title="record.content">
                  <span class="msg-content">{{ record.content }}</span>
                </Tooltip>
              </template>
              <template v-else-if="column.key === 'bizType'">
                <Tag v-if="bizTypeMap[record.bizType]" :color="bizTypeMap[record.bizType].color">
                  {{ bizTypeMap[record.bizType].label }}
                </Tag>
                <span v-else class="cell-empty">-</span>
              </template>
              <template v-else-if="column.key === 'operations'">
                <Space :size="0">
                  <Button v-if="!record.isRead" size="small" type="text" @click="handleRead(record)">标为已读</Button>
                  <Popconfirm title="确认删除该消息吗？" @confirm="handleDelete(record.id)">
                    <Button size="small" type="text" danger>删除</Button>
                  </Popconfirm>
                </Space>
              </template>
            </template>
          </Table>
        </div>
      </Card>
    </div>
  </div>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'Message' };
</script>

<script lang="ts" setup>
import {computed, onMounted, reactive, ref} from 'vue';
import {RefreshOutline} from '@vicons/ionicons5';
import {App, Button, Card, Popconfirm, Space, Table, TabPane, Tabs, Tag, Tooltip} from 'antdv-next';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import {
  deleteMessage,
  markAllMessagesRead,
  markMessageRead,
  MessageRecord,
  queryMessageList,
} from '@/api/message';
import {useMessageNavigator} from '@/hooks/message-navigator';

const {navigate} = useMessageNavigator();
const {message} = App.useApp();
const loading = ref(false);
const messageList = ref<MessageRecord[]>([]);

const sidebarGroups = [
  {key: 'all', title: '全部消息'},
  {key: 'bug', title: 'BUG'},
  {key: 'requirement', title: '需求'},
  {key: 'testCase', title: '测试用例'},
];
const bizTypeMap: Record<string, { label: string; color: string }> = {
  bug: {label: 'BUG', color: 'red'},
  requirement: {label: '需求', color: 'blue'},
  testCase: {label: '测试用例', color: 'green'},
};
const activeGroup = ref('all');
const activeTab = ref('all');
const selectedKeys = ref<number[]>([]);

const columns = [
  {title: '状态', dataIndex: 'isRead', key: 'isRead', width: 80},
  {title: '标题', dataIndex: 'title', key: 'title', width: 260, ellipsis: true},
  {title: '内容', dataIndex: 'content', key: 'content', width: 360, ellipsis: true},
  {title: '业务类型', dataIndex: 'bizType', key: 'bizType', width: 110},
  {title: '时间', dataIndex: 'createTime', key: 'createTime', width: 180, ellipsis: true},
  {title: '操作', key: 'operations', width: 160, fixed: 'right' as const},
];

const rowSelection = computed(() => ({
  selectedRowKeys: selectedKeys.value,
  onChange: (keys: (string | number)[]) => {
    selectedKeys.value = keys.map(Number);
  },
}));

function selectCategory(group: string) {
  activeGroup.value = group;
  pagination.page = 1;
  loadData();
}

function onTabChange() {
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
});

const paginationConfig = computed(() => ({
  current: pagination.page,
  pageSize: pagination.pageSize,
  total: pagination.itemCount,
  showSizeChanger: true,
  pageSizeOptions: ['10', '20', '50', '100'],
  showTotal: (total: number) => `共 ${total} 条`,
  onChange: (page: number, pageSize: number) => {
    if (pageSize !== pagination.pageSize) {
      handlePageSizeChange(pageSize);
    } else {
      handlePageChange(page);
    }
  },
}));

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
  selectedKeys.value = [];
  loading.value = true;
  try {
    const p = getParams();
    const res: any = await queryMessageList(pagination.page, pagination.pageSize, p.isRead, p.bizType, p.isMention);
    messageList.value = res.data?.records || [];
    pagination.itemCount = res.data?.total || 0;
  } catch (e) {
    message.error('加载消息列表失败');
  } finally {
    loading.value = false;
  }
};

const reloadAfterRemoval = async (removedCount: number) => {
  if (removedCount > 0 && messageList.value.length <= removedCount && pagination.page > 1) {
    pagination.page -= 1;
  }
  await loadData();
};

const notifyUnreadChange = () => {
  window.dispatchEvent(new CustomEvent('message-read'));
};

const handleTitleClick = (record: MessageRecord) => {
  if (!record.isRead) {
    markMessageRead(record.id)
        .then(() => {
          record.isRead = 1;
          notifyUnreadChange();
        })
        .catch(() => {});
  }
  navigate(record);
};

const handleRead = async (record: MessageRecord) => {
  try {
    await markMessageRead(record.id);
    notifyUnreadChange();
    if (activeTab.value === 'unread') {
      await reloadAfterRemoval(1);
    } else {
      record.isRead = 1;
    }
    message.success('已标记为已读');
  } catch (e) {
    message.error('标记已读失败');
  }
};

const handleAllRead = async () => {
  try {
    await markAllMessagesRead();
    notifyUnreadChange();
    await loadData();
    message.success('全部已读');
  } catch (e) {
    message.error('全部已读失败');
  }
};

const handleBatchDelete = async () => {
  const ids = [...selectedKeys.value];
  if (!ids.length) return;
  try {
    await Promise.all(ids.map((id) => deleteMessage(id)));
    notifyUnreadChange();
    await reloadAfterRemoval(ids.length);
    message.success('批量删除成功');
  } catch (e) {
    await loadData();
    message.error('批量删除失败');
  }
};

const handleDelete = async (id: number) => {
  try {
    await deleteMessage(id);
    notifyUnreadChange();
    await reloadAfterRemoval(1);
    message.success('删除成功');
  } catch (e) {
    message.error('删除失败');
  }
};

onMounted(() => {
  loadData();
});
</script>

<style scoped lang="less">
.message-list-page {
  padding: 0 20px 20px;
  height: var(--page-container-height, calc(100vh - 60px));
  display: flex;
  flex-direction: column;
}

.message-layout {
  display: flex;
  flex: 1;
  min-height: 0;
  gap: 16px;
}

.sidebar-card {
  width: 160px;
  flex-shrink: 0;
  border-radius: 4px;
  box-shadow: none !important;

  :deep(.ant-card-body) {
    padding: 12px 8px;
  }

  .sidebar-title {
    padding: 0 12px 8px;
    font-size: 13px;
    font-weight: 600;
    color: var(--color-text-2);
  }

  .sidebar-item {
    padding: 8px 12px;
    margin-bottom: 4px;
    border-radius: 6px;
    font-size: 14px;
    color: var(--color-text-2);
    cursor: pointer;

    &:last-child {
      margin-bottom: 0;
    }

    &:hover {
      background: var(--color-fill-2);
    }

    &.active {
      background: rgba(22, 119, 255, 0.1);
      color: #1677ff;
      font-weight: 500;
    }
  }
}

.message-card {
  flex: 1;
  min-width: 0;
  min-height: 0;
  border-radius: 4px;
  display: flex;
  flex-direction: column;
  box-shadow: none !important;

  :deep(.ant-card-body) {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
    overflow: hidden;
    padding: 16px 20px 20px;
  }
}

.message-tabs {
  flex-shrink: 0;

  :deep(.ant-tabs-nav) {
    margin-bottom: 16px;
  }
}

.msg-title,
.msg-content {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: middle;
}

.msg-title {
  color: var(--color-text-1);
  cursor: pointer;

  &.is-unread {
    font-weight: 600;
  }

  &:hover {
    color: #1677ff;
  }
}

.cell-empty {
  color: #c9cdd4;
}
</style>
