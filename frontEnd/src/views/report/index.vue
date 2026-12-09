<template>
  <div class="report-page">
    <Breadcrumb :items="['menu.testRun', 'menu.testRun.reportList']"/>
    <n-card class="report-card general-card" :title="$t('menu.list.reportList')">
      <div class="report-toolbar">
        <n-flex :wrap="false" align="flex-start">
          <n-form
              :model="reportSearchForm"
              label-placement="left"
              :label-width="70"
              style="flex: 1; min-width: 0"
          >
            <n-grid cols="1 m:2 l:4" responsive="screen" :x-gap="16">
              <n-grid-item>
                <n-form-item path="reportName" label="报告名称" :show-feedback="false">
                  <n-input v-model:value="reportSearchForm.reportName" placeholder="输入报告名称"/>
                </n-form-item>
              </n-grid-item>
              <n-grid-item>
                <n-form-item path="planName" label="任务名称" :show-feedback="false">
                  <n-input v-model:value="reportSearchForm.planName" placeholder="输入任务名称"/>
                </n-form-item>
              </n-grid-item>
              <n-grid-item>
                <n-form-item path="taskType" label="任务类型" :show-feedback="false">
                  <n-select
                      v-model:value="reportSearchForm.taskType"
                      :options="taskTypeOptions"
                      placeholder="选择任务类型"
                      clearable
                  />
                </n-form-item>
              </n-grid-item>
              <n-grid-item>
                <n-form-item path="status" label="状态" :show-feedback="false">
                  <n-select
                      v-model:value="reportSearchForm.status"
                      :options="statusOptions"
                      placeholder="选择状态"
                      clearable
                  />
                </n-form-item>
              </n-grid-item>
            </n-grid>
          </n-form>
          <n-space vertical :size="18">
            <n-button type="primary" @click="search">
              <template #icon>
                <n-icon :component="SearchOutline"/>
              </template>
              搜索
            </n-button>
            <n-button @click="reset">
              <template #icon>
                <n-icon :component="RefreshOutline"/>
              </template>
              重置
            </n-button>
          </n-space>
        </n-flex>
      </div>
      <div class="table-wrapper">
        <n-data-table
            row-key="id"
            remote
            :loading="loading"
            :pagination="pagination"
            :columns="columns"
            :data="renderData"
            :bordered="false"
            :max-height="'100%'"
            @update:page="onPageChange"
        />
      </div>
    </n-card>
  </div>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'ReportList' };
</script>

<script lang="ts" setup>
import {computed, h, reactive, ref, watch} from 'vue';
import {useI18n} from 'vue-i18n';
import {RefreshOutline, SearchOutline, ThumbsUpOutline, TimeOutline, HelpCircleOutline} from '@vicons/ionicons5';
import {NButton, NIcon, NPopconfirm, NSpace, NSpin, NTag} from 'naive-ui';
import type {DataTableColumns, PaginationInfo} from 'naive-ui';
import useLoading from '@/hooks/loading';
import {reportPageList, deleteReport} from "@/api/MyApi/report";
import {useRouter} from "vue-router";
import {ReportQueryDTO} from "@/types/dto/queryDTO/ReportQueryDTO";
import {BasePageQueryDTO} from "@/types/dto/queryDTO/BasePageQueryDTO";
import {TaskType} from "@/types/enum/task/TaskType";
import {useProjectStore} from "@/store";
import PERMISSIONS from "@/constants/permissions";
import {Message} from "@/ui/compat/message";

const router = useRouter();
const {loading, setLoading} = useLoading(true);
const {t} = useI18n();
const renderData = ref<any[]>([]);
const reportSearchForm = ref<ReportQueryDTO>(new ReportQueryDTO());

const taskTypeOptions = [
  { label: '定时任务', value: TaskType.TIMING },
  { label: '普通任务', value: TaskType.NORMAL },
];
const statusOptions = [
  { label: '已完成', value: '1' },
  { label: '进行中', value: '0' },
];

const basePagination: BasePageQueryDTO = {
  pageNum: 1,
  pageSize: 10,
};
const pagination = reactive({
  ...basePagination,
  current: 1,
  total: 0,
  showSizePicker: true,
  prefix: ({ itemCount }: PaginationInfo) => `共 ${itemCount} 条`,
});

const columns = computed<DataTableColumns<any>>(() => [
  {
    title: t('序号'),
    key: 'index',
    width: 70,
    render(_row, rowIndex) {
      return String(rowIndex + 1 + (pagination.current - 1) * pagination.pageSize);
    },
  },
  {
    title: '报告名称',
    key: 'reportName',
  },
  {
    title: '任务类型',
    key: 'taskType',
    render(row) {
      const mkTag = (icon: any, text: string) =>
          h(NTag, { type: 'info', size: 'small' }, {
            icon: () => h(NIcon, { component: icon }),
            default: () => text,
          });
      if (row.taskType === TaskType.NORMAL) return mkTag(ThumbsUpOutline, '普通任务');
      if (row.taskType === TaskType.TIMING) return mkTag(TimeOutline, '定时任务');
      return h(NTag, { type: 'error', size: 'small' }, {
        icon: () => h(NIcon, { component: HelpCircleOutline }),
        default: () => '未知类型',
      });
    },
  },
  {
    title: '任务名称',
    key: 'planName',
  },
  {
    title: '执行者',
    key: 'executionUserName',
  },
  {
    title: '状态',
    key: 'status',
    render(row) {
      if (row.status === 1) return h(NTag, { type: 'info', size: 'small' }, { default: () => '已完成' });
      return h(NTag, { type: 'info', size: 'small' }, {
        icon: () => h(NSpin, { size: 14 }),
        default: () => '进行中',
      });
    },
  },
  {
    title: '操作',
    key: 'options',
    render(row) {
      const children = [
        h(NButton, { text: true, disabled: row.status === 0, onClick: () => getReportDetail(row.id) },
            { default: () => '查看' }),
      ];
      if (row.status === 1) {
        children.push(
            h(NPopconfirm, { onPositiveClick: () => handleDeleteReport(row.id) }, {
              trigger: () => h(NButton, { text: true, type: 'error' }, { default: () => '删除' }),
              default: () => '确认删除该报告吗？',
            })
        );
      }
      return h(NSpace, { size: 4, wrap: false }, { default: () => children });
    },
  },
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
  pagination.pageNum = 1;
  await fetchData();
};
const onPageChange = async (current: number) => {
  reportSearchForm.value.pageNum = current;
  await fetchData();
};

fetchData();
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
      Message.success('删除成功');
      await fetchData();
    } else {
      Message.error('删除失败');
    }
  } catch (e: any) {
    Message.error(e?.response?.data?.msg || '删除失败');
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

.report-card :deep(.n-card__content) {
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

.table-wrapper {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

</style>
