<template>
  <div class="message-list-page">
    <Breadcrumb :items="['menu.user', 'menu.user.message']"/>

    <div class="message-layout">
      <Card class="sidebar-card" variant="borderless">
        <div
          v-for="g in sidebarGroups"
          :key="g.key"
          class="sidebar-item"
          :class="{ active: activeGroup === g.key }"
          @click="selectCategory(g.key)"
        >{{ g.title }}</div>
      </Card>
      <Card class="general-card">
        <template #title>
          我的消息
        </template>
        <template #extra>
          <Space :size="8">
            <Button type="text" shape="circle" @click="loadData()">
              <template #icon>
                <RefreshOutline/>
              </template>
            </Button>
            <Popconfirm title="确认删除选中的消息吗？" @confirm="handleBatchDelete">
              <Button danger :disabled="!selectedKeys.length">批量删除</Button>
            </Popconfirm>
            <Button type="primary" @click="handleAllRead">全部已读</Button>
          </Space>
        </template>

        <Tabs v-model:active-key="activeTab" @change="onTabChange">
          <TabPane key="all" tab="全部"/>
          <TabPane key="mention" tab="@我的"/>
          <TabPane key="unread" tab="未读"/>
          <TabPane key="read" tab="已读"/>
        </Tabs>
        <div class="table-fill">
        <Table
            :columns="columns"
            :data-source="messageList"
            :loading="loading"
            :pagination="paginationConfig"
            :row-selection="rowSelection"
            row-key="id"
            table-layout="fixed"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'isRead'">
              <Tag v-if="record.isRead">已读</Tag>
              <Tag v-else color="red">未读</Tag>
            </template>
            <template v-else-if="column.key === 'title'">
              <Button
                  type="link"
                  style="padding: 0"
                  :style="{ fontWeight: record.isRead ? 'normal' : 'bold' }"
                  @click="navigate(record)"
              >{{ record.title }}</Button>
            </template>
            <template v-else-if="column.key === 'content'">
              <span class="msg-content" :title="record.content">{{ record.content }}</span>
            </template>
            <template v-else-if="column.key === 'bizType'">
              <Tag v-if="record.bizType === 'bug'" color="red">BUG</Tag>
              <Tag v-else-if="record.bizType === 'requirement'" color="blue">需求</Tag>
              <span v-else style="color: #86909c">-</span>
            </template>
            <template v-else-if="column.key === 'operations'">
              <Space :size="4">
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
import {ref, reactive, computed, onMounted} from 'vue';
import {RefreshOutline} from '@vicons/ionicons5';
import {App, Button, Card, Popconfirm, Space, Table, TabPane, Tabs, Tag} from 'antdv-next';
import {useRouter} from 'vue-router';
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
const {message} = App.useApp();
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

const columns = [
  { title: '状态', key: 'isRead', width: 90 },
  { title: '标题', key: 'title' },
  { title: '内容', key: 'content' },
  { title: '业务类型', key: 'bizType', width: 110 },
  { title: '时间', key: 'createTime', dataIndex: 'createTime', width: 170 },
  { title: '操作', key: 'operations', width: 180, fixed: 'right' },
];

const rowSelection = computed(() => ({
  selectedRowKeys: selectedKeys.value,
  onChange: (keys: any[]) => {
    selectedKeys.value = keys as number[];
  },
}));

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
});

const paginationConfig = computed(() => ({
  current: pagination.page,
  pageSize: pagination.pageSize,
  total: pagination.itemCount,
  showSizeChanger: true,
  pageSizeOptions: ['10', '20', '30'],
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
    message.error('加载消息列表失败');
  } finally {
    loading.value = false;
  }
};

const handleRead = async (record: MessageRecord) => {
  try {
    await markMessageRead(record.id);
    record.isRead = 1;
    window.dispatchEvent(new CustomEvent('message-read'));
    message.success('已标记为已读');
  } catch (e) {
    message.error('标记已读失败');
  }
};

const handleAllRead = async () => {
  try {
    await markAllMessagesRead();
    messageList.value.forEach((item) => (item.isRead = 1));
    window.dispatchEvent(new CustomEvent('message-read'));
    message.success('全部已读');
  } catch (e) {
    message.error('全部已读失败');
  }
};

const handleBatchDelete = async () => {
  try {
    await Promise.all(selectedKeys.value.map((id) => deleteMessage(id)));
    messageList.value = messageList.value.filter((item) => !selectedKeys.value.includes(item.id));
    selectedKeys.value = [];
    window.dispatchEvent(new CustomEvent('message-read'));
    message.success('批量删除成功');
  } catch (e) {
    message.error('批量删除失败');
  }
};

const handleDelete = async (id: number) => {
  try {
    await deleteMessage(id);
    messageList.value = messageList.value.filter((item) => item.id !== id);
    window.dispatchEvent(new CustomEvent('message-read'));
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

  :deep(.ant-card-body) {
    padding: 8px 0;
    height: 100%;
    border-right: 1px solid #e5e6eb;
  }

  .sidebar-item {
    padding: 8px 16px;
    font-size: 13px;
    color: #4e5969;
    cursor: pointer;
    &:hover {
      background: #f2f3f5;
    }
    &.active {
      background: #e8f3ff;
      color: #1677ff;
      font-weight: 500;
    }
  }
}

.general-card {
  flex: 1;
  min-width: 0;
  min-height: 0;
  border-radius: 4px;
  display: flex;
  flex-direction: column;

  :deep(.ant-card-body) {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
    overflow: hidden;
  }
}

:deep(.msg-content) {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

</style>
