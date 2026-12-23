<template>
  <div class="plan-page">
    <Breadcrumb :items="['menu.testRun', 'menu.testRun.planList']"/>
    <Card class="plan-card" variant="borderless">
      <template #title>
        <span class="plan-card-title">{{ $t('menu.plan.planList') }}</span>
      </template>
      <template #extra>
        <Button type="primary" @click="openAddPlan">
          <template #icon>
            <AddOutline/>
          </template>
          新建任务
        </Button>
      </template>

      <div class="plan-filter-bar">
        <Space :size="12" wrap>
          <Input
              v-model:value="searchKeyword"
              placeholder="输入任务名称搜索"
              allow-clear
              style="width: 220px"
          >
            <template #prefix>
              <SearchOutline/>
            </template>
          </Input>
          <Select
              v-model:value="filterTaskType"
              :options="taskTypeOptions"
              placeholder="任务类型"
              allow-clear
              style="width: 150px"
          />
          <Select
              v-model:value="filterPlanCategory"
              :options="planCategoryOptions"
              placeholder="计划分类"
              allow-clear
              style="width: 150px"
          />
          <Select
              v-model:value="filterIsActive"
              :options="isActiveOptions"
              placeholder="启用状态"
              allow-clear
              style="width: 150px"
          />
          <Button @click="resetFilters">
            <template #icon>
              <RefreshOutline/>
            </template>
            重置
          </Button>
        </Space>
      </div>

      <div class="table-fill">
        <Table
            row-key="id"
            :columns="columns"
            :data-source="filteredPlanList"
            :pagination="paginationConfig"
            :loading="loading"
            :scroll="{ x: 'max-content' }"
        >
          <template #bodyCell="{ column, record }">
            <template v-if="column.key === 'planName'">
              <div class="plan-name-cell">
                <span class="plan-name" @click="editPlan(record)">{{ record.planName }}</span>
                <span v-if="record.description" class="plan-desc">{{ record.description }}</span>
              </div>
            </template>
            <template v-else-if="column.key === 'taskType'">
              <Tag :color="record.taskType === TaskType.TIMING ? 'blue' : 'orange'">
                {{ getTaskTypeDescription(record.taskType) }}
              </Tag>
            </template>
            <template v-else-if="column.key === 'planCategory'">
              <Tag :color="record.planCategory === PlanCategory.API ? 'blue' : 'green'">
                {{ record.planCategory === PlanCategory.API ? 'API 自动化' : 'UI 自动化' }}
              </Tag>
            </template>
            <template v-else-if="column.key === 'executionType'">
              {{ getSceneExecuteTypeDescription(record.executionType) }}
            </template>
            <template v-else-if="column.key === 'frequency'">
              <span v-if="record.taskType === TaskType.TIMING">
                {{ record.cronExpression ? parseCronToChinese(record.cronExpression) : '未配置' }}
              </span>
              <span v-else class="cell-empty">-</span>
            </template>
            <template v-else-if="column.key === 'status'">
              {{ getTaskExecuteStatusDescription(record.status || '') }}
            </template>
            <template v-else-if="column.key === 'isActive'">
              <Switch
                  v-if="record.taskType === TaskType.TIMING"
                  :checked="record.isActive === 1"
                  :loading="record.id != null && !!activeLoading[record.id]"
                  size="small"
                  @change="(checked: boolean) => handleActivePlan(record, checked)"
              />
              <span v-else class="cell-empty">-</span>
            </template>
            <template v-else-if="column.key === 'options'">
              <Space :size="0">
                <Button size="small" type="text" @click="editPlan(record)">编辑</Button>
                <Popconfirm title="确认删除该任务吗？" @confirm="handleDeletePlan(record)">
                  <Button size="small" type="text" danger>删除</Button>
                </Popconfirm>
              </Space>
            </template>
          </template>
        </Table>
      </div>
    </Card>

    <!-- 新建任务弹窗 -->
    <Modal
        v-model:open="addPlanVisible"
        title="新建任务"
        width="600px"
        ok-text="确定"
        cancel-text="取消"
        @ok="handleModalOk"
    >
      <Form ref="addPlanFormRef" :model="addPlanForm" layout="vertical" :rules="rules">
        <FormItem name="planName" label="任务名称">
          <Input v-model:value="addPlanForm.planName" placeholder="请输入任务名称"/>
        </FormItem>
        <FormItem name="description" label="任务描述">
          <TextArea v-model:value="addPlanForm.description" placeholder="请输入任务描述"/>
        </FormItem>
        <FormItem name="taskType" label="任务类型">
          <RadioGroup v-model:value="addPlanForm.taskType">
            <Radio value="NORMAL">普通任务</Radio>
            <Radio value="TIMING">定时任务</Radio>
          </RadioGroup>
        </FormItem>
        <FormItem name="planCategory" label="计划类型">
          <RadioGroup v-model:value="addPlanForm.planCategory">
            <Radio value="UI">UI 自动化</Radio>
            <Radio value="API">API 自动化</Radio>
          </RadioGroup>
        </FormItem>
        <FormItem v-if="addPlanForm.taskType === TaskType.TIMING" name="cronExpression" label="Cron 表达式">
          <CronConfig v-model="addPlanForm.cronExpression"/>
        </FormItem>
        <FormItem name="executionType" label="执行类型">
          <RadioGroup v-model:value="addPlanForm.executionType">
            <Radio value="ORDER">顺序执行</Radio>
            <Radio value="PARALLEL">并发执行</Radio>
          </RadioGroup>
        </FormItem>
      </Form>
    </Modal>
  </div>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'PlanList' };
</script>

<script lang="ts" setup>
import {computed, onActivated, ref, watch} from "vue";
import {useRouter} from "vue-router";
import {AddOutline, RefreshOutline, SearchOutline} from '@vicons/ionicons5';
import {
  App,
  Button,
  Card,
  Form,
  FormItem,
  Input,
  Modal,
  Popconfirm,
  Radio,
  RadioGroup,
  Select,
  Space,
  Switch,
  Table,
  Tag,
  TextArea
} from 'antdv-next';
import {add, deletePlan, getAllPlan} from "@/api/MyApi/plan";
import {activeTask, cancelTask} from "@/api/MyApi/task";
import {useProjectStore} from "@/store";
import {Plan} from "@/types/domain/Plan";
import CronConfig from "@/views/plan/components/CronConfig.vue";
import {getTaskTypeDescription, TaskType} from "@/types/enum/task/TaskType";
import {getSceneExecuteTypeDescription} from "@/types/enum/task/SceneExecuteType";
import {getTaskExecuteStatusDescription} from "@/types/enum/task/TaskExecuteStatus";
import {PlanCategory} from "@/types/enum/plan/PlanCategory";
import {parseCronToChinese} from "@/utils/cronParser";

const router = useRouter();
const {message} = App.useApp();
const projectStore = useProjectStore();

const planList = ref<Plan[]>([]);
const loading = ref(false);
const searchKeyword = ref('');
const filterTaskType = ref<TaskType>();
const filterPlanCategory = ref<string>();
const filterIsActive = ref<number>();
const currentPage = ref(1);
const pageSize = ref(10);
const activeLoading = ref<Record<number, boolean>>({});

const reloadPlanList = async () => {
  loading.value = true;
  try {
    const result = await getAllPlan(projectStore.getProjectId);
    planList.value = result.data || [];
  } finally {
    loading.value = false;
  }
}

const taskTypeOptions = [
  {label: '普通任务', value: TaskType.NORMAL},
  {label: '定时任务', value: TaskType.TIMING},
];

const planCategoryOptions = [
  {label: 'UI 自动化', value: PlanCategory.UI},
  {label: 'API 自动化', value: PlanCategory.API},
];

const isActiveOptions = [
  {label: '启用中', value: 1},
  {label: '未启用', value: 0},
];

const filteredPlanList = computed(() => {
  const kw = searchKeyword.value.trim().toLowerCase();
  return planList.value.filter((p) => {
    if (kw && !(p.planName || '').toLowerCase().includes(kw)) return false;
    if (filterTaskType.value && p.taskType !== filterTaskType.value) return false;
    if (filterPlanCategory.value && p.planCategory !== filterPlanCategory.value) return false;
    if (filterIsActive.value !== undefined && p.isActive !== filterIsActive.value) return false;
    return true;
  });
});

const resetFilters = () => {
  searchKeyword.value = '';
  filterTaskType.value = undefined;
  filterPlanCategory.value = undefined;
  filterIsActive.value = undefined;
};

const columns = [
  {title: '任务名称', dataIndex: 'planName', key: 'planName', width: 240, ellipsis: true},
  {title: '任务类型', dataIndex: 'taskType', key: 'taskType', width: 110},
  {title: '计划分类', dataIndex: 'planCategory', key: 'planCategory', width: 110},
  {title: '执行方式', dataIndex: 'executionType', key: 'executionType', width: 100},
  {title: '执行频率', dataIndex: 'cronExpression', key: 'frequency', width: 180, ellipsis: true},
  {title: '状态', dataIndex: 'status', key: 'status', width: 100},
  {title: '启用', dataIndex: 'isActive', key: 'isActive', width: 80},
  {title: '更新时间', dataIndex: 'updatedAt', key: 'updatedAt', width: 180, ellipsis: true},
  {title: '操作', key: 'options', width: 140, fixed: 'right' as const},
];

const paginationConfig = computed(() => ({
  current: currentPage.value,
  pageSize: pageSize.value,
  total: filteredPlanList.value.length,
  showSizeChanger: true,
  pageSizeOptions: ['10', '20', '50', '100'],
  showTotal: (total: number) => `共 ${total} 条`,
  onChange: (page: number, size: number) => {
    if (size !== pageSize.value) {
      pageSize.value = size;
      currentPage.value = 1;
    } else {
      currentPage.value = page;
    }
  },
}));

// 筛选或搜索变化时回到第一页
watch([searchKeyword, filterTaskType, filterPlanCategory, filterIsActive], () => {
  currentPage.value = 1;
});

// 首次进入由下方 projectId watch 初始化；从详情返回或页签切回时重新拉取，避免展示旧数据
let activatedBefore = false;
onActivated(async () => {
  if (!activatedBefore) {
    activatedBefore = true;
    return;
  }
  await reloadPlanList();
});

watch(
    () => projectStore.getProjectId,
    (newProjectId) => {
      if (newProjectId) {
        reloadPlanList();
      }
    },
    {immediate: true}
);

const editPlan = (record: Plan) => {
  if (record.id == null) return;
  router.push({
    name: 'PlanDetail',
    params: {planId: record.id},
  });
};

const handleDeletePlan = async (record: Plan) => {
  if (record.id == null) return;
  try {
    const res = await deletePlan(record.id);
    if (res.data === true) {
      message.success('删除成功');
      await reloadPlanList();
    } else {
      message.error('删除失败');
    }
  } catch (e) {
    // 拦截器已统一提示错误信息
  }
};

const handleActivePlan = async (record: Plan, checked: boolean) => {
  if (record.id == null) return;
  const planId = record.id;
  activeLoading.value[planId] = true;
  try {
    const api = checked ? activeTask : cancelTask;
    const result = await api(planId);
    if (result.data) {
      message.success({content: checked ? '任务已激活' : '任务已停止', duration: 1});
    } else {
      // 停止时 data=false 只代表没有可取消的调度，最终以刷新后的状态为准
      message.warning({content: '操作未生效，已刷新最新状态', duration: 2});
    }
  } catch (e) {
    // 拦截器已统一提示错误信息
  } finally {
    activeLoading.value[planId] = false;
    await reloadPlanList();
  }
};

// 新建任务
const addPlanVisible = ref(false);
const addPlanForm = ref<Plan>(new Plan());
const addPlanFormRef = ref<any>(null);

const openAddPlan = () => {
  addPlanFormRef.value?.clearValidate?.();
  addPlanForm.value = new Plan();
  addPlanForm.value.planCategory = PlanCategory.UI;
  addPlanVisible.value = true;
}

// 返回 false 阻止弹窗关闭
const handleSubmitPlan = async () => {
  try {
    await addPlanFormRef.value?.validate();
  } catch {
    return false;
  }

  addPlanForm.value.projectId = projectStore.getProjectId ?? undefined;
  try {
    const result = await add(addPlanForm.value);
    if (result.data) {
      message.success({ content: '添加成功', duration: 1 });
      await reloadPlanList();
      return true;
    }
    message.error({ content: '添加失败', duration: 1 });
    return false;
  } catch (e) {
    message.error({ content: '添加失败', duration: 1 });
    return false;
  }
}

const handleModalOk = async () => {
  const ok = await handleSubmitPlan();
  if (ok !== false) {
    addPlanVisible.value = false;
  }
}

const rules = {
  planName: [{ required: true, message: '任务名称不能为空', trigger: ['input', 'blur'] }],
  description: [{ max: 100, message: '任务描述不能超过100个字符', trigger: ['input', 'blur'] }],
  taskType: [{ required: true, message: '任务类型不能为空', trigger: ['change', 'blur'] }],
  planCategory: [{ required: true, message: '计划类型不能为空', trigger: ['change', 'blur'] }],
  executionType: [{ required: true, message: '任务执行类型不能为空', trigger: ['change', 'blur'] }],
}
</script>

<style scoped lang="less">
.plan-page {
  padding: 0 20px 20px;
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
}

.plan-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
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

.plan-card-title {
  font-size: 16px;
  font-weight: 600;
}

.plan-filter-bar {
  flex-shrink: 0;
  margin-bottom: 16px;
}

.plan-name-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.plan-name {
  color: #1d2129;
  font-weight: 500;
  cursor: pointer;

  &:hover {
    color: #1677ff;
  }
}

.plan-desc {
  font-size: 12px;
  color: #86909c;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cell-empty {
  color: #c9cdd4;
}
</style>