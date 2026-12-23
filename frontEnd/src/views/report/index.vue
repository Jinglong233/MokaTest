<template>
  <div class="report-page">
    <Breadcrumb :items="['menu.testRun', 'menu.testRun.reportList']"/>
    <Card class="report-card general-card" :title="$t('menu.list.reportList')">
      <div class="report-toolbar">
        <Row :wrap="true" :gutter="[16, 12]" align="middle" class="filter-grid">
          <Col flex="280px">
            <div class="filter-field">
              <label class="filter-label">报告名称</label>
              <Input v-model:value="reportSearchForm.reportName" placeholder="输入报告名称"/>
            </div>
          </Col>
          <Col flex="280px">
            <div class="filter-field">
              <label class="filter-label">任务名称</label>
              <Input v-model:value="reportSearchForm.planName" placeholder="输入任务名称"/>
            </div>
          </Col>
          <Col flex="280px">
            <div class="filter-field">
              <label class="filter-label">任务类型</label>
              <Select
                  v-model:value="reportSearchForm.taskType"
                  :options="taskTypeOptions"
                  placeholder="选择任务类型"
                  allow-clear
              />
            </div>
          </Col>
          <Col flex="280px">
            <div class="filter-field">
              <label class="filter-label">状态</label>
              <Select
                  v-model:value="reportSearchForm.status"
                  :options="statusOptions"
                  placeholder="选择状态"
                  allow-clear
              />
            </div>
          </Col>
          <Col flex="auto">
            <div class="filter-actions">
              <Button type="primary" @click="search">
                <template #icon>
                  <SearchOutline/>
                </template>
                搜索
              </Button>
              <Button @click="reset">
                <template #icon>
                  <RefreshOutline/>
                </template>
                重置
              </Button>
            </div>
          </Col>
        </Row>
      </div>
      <div class="table-fill">
        <Table
            row-key="id"
            :loading="loading"
            :pagination="paginationConfig"
            :columns="columns"
            :data-source="renderData"
            table-layout="fixed"
        >
          <template #bodyCell="{ column, record, index }">
            <template v-if="column.key === 'index'">
              {{ index + 1 + (pagination.current - 1) * pagination.pageSize }}
            </template>
            <template v-else-if="column.key === 'taskType'">
              <Tag v-if="record.taskType === TaskType.NORMAL" color="blue">
                <ThumbsUpOutline style="margin-right: 4px"/>普通任务
              </Tag>
              <Tag v-else-if="record.taskType === TaskType.TIMING" color="blue">
                <TimeOutline style="margin-right: 4px"/>定时任务
              </Tag>
              <Tag v-else color="red">
                <HelpCircleOutline style="margin-right: 4px"/>未知类型
              </Tag>
            </template>
            <template v-else-if="column.key === 'status'">
              <Tag v-if="record.status === 1" color="blue">已完成</Tag>
              <Tag v-else color="blue">
                <Spin size="small" style="margin-right: 4px"/>进行中
              </Tag>
            </template>
            <template v-else-if="column.key === 'options'">
              <Space :size="4">
                <Button type="text" :disabled="record.status === 0" @click="getReportDetail(record.id)">查看</Button>
                <Popconfirm v-if="record.status === 1" title="确认删除该报告吗？" @confirm="handleDeleteReport(record.id)">
                  <Button type="text" danger>删除</Button>
                </Popconfirm>
              </Space>
            </template>
          </template>
        </Table>
      </div>
    </Card>
  </div>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'ReportList' };
</script>

<script lang="ts" setup>
import {computed, onActivated, reactive, ref, watch} from 'vue';
import {useI18n} from 'vue-i18n';
import {RefreshOutline, SearchOutline, ThumbsUpOutline, TimeOutline, HelpCircleOutline} from '@vicons/ionicons5';
import {
  App,
  Button,
  Card,
  Col,
  Input,
  Popconfirm,
  Row,
  Select,
  Space,
  Spin,
  Table,
  Tag,
} from 'antdv-next';
import useLoading from '@/hooks/loading';
import {reportPageList, deleteReport} from "@/api/MyApi/report";
import {useRouter} from "vue-router";
import {ReportQueryDTO} from "@/types/dto/queryDTO/ReportQueryDTO";
import {BasePageQueryDTO} from "@/types/dto/queryDTO/BasePageQueryDTO";
import {TaskType} from "@/types/enum/task/TaskType";
import {useProjectStore} from "@/store";

const router = useRouter();
const {loading, setLoading} = useLoading(true);
const {t} = useI18n();
const {message} = App.useApp();
const renderData = ref<any[]>([]);
const reportSearchForm = ref<ReportQueryDTO>(new ReportQueryDTO());

const taskTypeOptions = [
  { label: '定时任务', value: TaskType.TIMING },
  { label: '普通任务', value: TaskType.NORMAL },
];
const statusOptions = [
  { label: '已完成', value: 1 },
  { label: '进行中', value: 0 },
];

const basePagination: BasePageQueryDTO = {
  pageNum: 1,
  pageSize: 10,
};
const pagination = reactive({
  ...basePagination,
  current: 1,
  total: 0,
});

const paginationConfig = computed(() => ({
  current: pagination.current,
  pageSize: pagination.pageSize,
  total: pagination.total,
  showSizeChanger: true,
  showTotal: (total: number) => `共 ${total} 条`,
  onChange: (page: number, pageSize: number) => {
    if (pageSize && pageSize !== pagination.pageSize) {
      pagination.pageSize = pageSize;
    }
    onPageChange(page);
  },
}));

const columns = computed<any[]>(() => [
  { title: t('序号'), key: 'index', width: 70 },
  { title: '报告名称', key: 'reportName', dataIndex: 'reportName' },
  { title: '任务类型', key: 'taskType' },
  { title: '任务名称', key: 'planName', dataIndex: 'planName' },
  { title: '执行者', key: 'executionUserName', dataIndex: 'executionUserName' },
  { title: '状态', key: 'status' },
  { title: '操作', key: 'options' },
]);

const fetchData = async () => {
  setLoading(true);
  try {
    reportSearchForm.value.projectId = useProjectStore().getProjectId;
    const result = await reportPageList(reportSearchForm.value);
    renderData.value = result.data.records;
    pagination.current = result.data.current;
    pagination.total = result.data.total;
  } catch (err) {
    // you can report use errorHandler or other
  } finally {
    setLoading(false);
  }
};

const search = async () => {
  // 重新搜索必须回到第一页，避免停留在上次翻页的页码
  reportSearchForm.value.pageNum = 1;
  await fetchData();
};
const onPageChange = async (current: number) => {
  reportSearchForm.value.pageNum = current;
  await fetchData();
};

fetchData();

// 首页由 setup 时 fetchData 初始化；从报告详情返回或页签切回时重新拉取，避免看到旧状态
let activatedBefore = false;
onActivated(async () => {
  if (!activatedBefore) {
    activatedBefore = true;
    return;
  }
  await fetchData();
});
const reset = async () => {
  reportSearchForm.value = new ReportQueryDTO();
  await fetchData();
};


// 获取报告详情
const getReportDetail = (reportId: any) => {
  router.push({
    name: 'ReportDetail',
    params: {
      reportId,
    }
  })
}

// 删除报告
const handleDeleteReport = async (reportId: number) => {
  try {
    const res = await deleteReport(reportId);
    if (res.data === true) {
      message.success('删除成功');
      await fetchData();
    } else {
      message.error('删除失败');
    }
  } catch (e: any) {
    message.error(e?.response?.data?.msg || '删除失败');
  }
}

watch(
    () => useProjectStore().getProjectId,
    (newProjectId) => {
      // 当 projectId 变化时重新获取数据
      if (newProjectId) {
        fetchData();
      }
    },
    {immediate: true} // 立即执行一次
);
</script>


<style scoped lang="less">
.report-page {
  padding: 0 20px 20px;
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
}

.report-card {
  flex: 1;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.report-card :deep(.ant-card-body) {
  flex: 1;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.report-toolbar {
  flex: 0 0 auto;
  margin-bottom: 16px;
}

.filter-grid {
  margin: 0;
}

.filter-field {
  display: flex;
  align-items: center;
  gap: 8px;

  :deep(.ant-input-affix-wrapper),
  :deep(.ant-input),
  :deep(.ant-select) {
    flex: 1;
    min-width: 0;
  }
}

.filter-label {
  width: 72px;
  flex-shrink: 0;
  font-size: 13px;
  color: var(--color-text-2);
  text-align: right;
  white-space: nowrap;
}

.filter-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

</style>
