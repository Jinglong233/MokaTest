<template>
  <div class="plan-page">
    <Breadcrumb :items="['menu.testRun', 'menu.testRun.planList']"/>
    <Card class="plan-card" variant="borderless">
      <template #title>
        <div class="plan-card-header">
          <span class="plan-card-title">{{ $t('menu.plan.planList') }}</span>
          <Input
              v-model:value="searchKeyword"
              placeholder="输入任务名称搜索"
              allow-clear
              style="width: 240px"
          />
        </div>
      </template>
      <template #extra>
        <Button type="primary" @click="openAddPlan">
          <template #icon>
            <AddOutline/>
          </template>
          新建任务
        </Button>
      </template>

      <!-- 统计卡片 -->
      <Row :gutter="[16, 16]" class="stat-row">
        <Col :xs="12" :md="6">
          <Card class="stat-card" variant="borderless">
            <div class="stat-value">{{ planList.length }}</div>
            <div class="stat-label">总任务</div>
          </Card>
        </Col>
        <Col :xs="12" :md="6">
          <Card class="stat-card stat-normal" variant="borderless">
            <div class="stat-value">{{ normalCount }}</div>
            <div class="stat-label">普通任务</div>
          </Card>
        </Col>
        <Col :xs="12" :md="6">
          <Card class="stat-card stat-timing" variant="borderless">
            <div class="stat-value">{{ timingCount }}</div>
            <div class="stat-label">定时任务</div>
          </Card>
        </Col>
        <Col :xs="12" :md="6">
          <Card class="stat-card stat-active" variant="borderless">
            <div class="stat-value">{{ activeCount }}</div>
            <div class="stat-label">启用中</div>
          </Card>
        </Col>
      </Row>

      <Tabs class="plan-tabs" default-active-key="1">
        <TabPane key="1" :tab="$t('menu.plan.planList.all')">
          <PlanCard :plan-list="filteredPlanList" @reloadPlanList="reloadPlanList"/>
        </TabPane>
      </Tabs>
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
import {computed, onMounted, ref, watch} from "vue";
import {AddOutline} from '@vicons/ionicons5';
import {App, Button, Card, Col, Form, FormItem, Input, Modal, Radio, RadioGroup, Row, TabPane, Tabs, TextArea} from 'antdv-next';
import {getAllPlan} from "@/api/MyApi/plan";
import PlanCard from "@/views/plan/components/plan-card.vue";
import {useProjectStore} from "@/store";
import {add} from "@/api/MyApi/plan";
import {Plan} from "@/types/domain/Plan";
import CronConfig from "@/views/plan/components/CronConfig.vue";
import {TaskType} from "@/types/enum/task/TaskType";
import {PlanCategory} from "@/types/enum/plan/PlanCategory";

const planList = ref<Plan[]>([]);
const searchKeyword = ref('');
const {message} = App.useApp();

const filteredPlanList = computed(() => {
  const kw = searchKeyword.value.trim().toLowerCase();
  if (!kw) return planList.value;
  return planList.value.filter((p) => (p.planName || '').toLowerCase().includes(kw));
});

const projectStore = useProjectStore();

const reloadPlanList = async () => {
  const result = await getAllPlan(projectStore.getProjectId);
  planList.value = result.data || [];
}

const normalCount = computed(() => planList.value.filter((p) => p.taskType === TaskType.NORMAL).length);
const timingCount = computed(() => planList.value.filter((p) => p.taskType === TaskType.TIMING).length);
const activeCount = computed(() => planList.value.filter((p) => p.isActive === 1).length);

onMounted(async () => {
  await reloadPlanList();
})

watch(
    () => projectStore.getProjectId,
    (newProjectId) => {
      if (newProjectId) {
        reloadPlanList();
      }
    },
    {immediate: true}
);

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

  addPlanForm.value.projectId = projectStore.getProjectId;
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
  height: 100%;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;

  :deep(.ant-card-body) {
    flex: 1;
    height: 100%;
    min-height: 0;
    overflow: hidden;
    display: flex;
    flex-direction: column;
  }
}

.plan-card-header {
  display: flex;
  align-items: center;
  gap: 16px;
}

.plan-card-title {
  font-size: 16px;
  font-weight: 600;
}

.stat-row {
  margin-bottom: 16px;
}

.stat-card {
  text-align: center;
  border-radius: 8px;
  background: linear-gradient(135deg, #f5f7fa 0%, #e4e7ed 100%);

  .stat-value {
    font-size: 28px;
    font-weight: 700;
    color: #1d2129;
    line-height: 1.2;
  }

  .stat-label {
    margin-top: 4px;
    font-size: 13px;
    color: #4e5969;
  }

  &.stat-normal {
    background: linear-gradient(135deg, #e8f7ef 0%, #c9f7d6 100%);

    .stat-value {
      color: #18a058;
    }
  }

  &.stat-timing {
    background: linear-gradient(135deg, #fdf3e3 0%, #ffe4ba 100%);

    .stat-value {
      color: #f0a020;
    }
  }

  &.stat-active {
    background: linear-gradient(135deg, #e8f3fd 0%, #cbe3ff 100%);

    .stat-value {
      color: #2080f0;
    }
  }
}

.plan-tabs {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.plan-tabs :deep(.ant-tabs-content-holder) {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: #c9cdd4 transparent;
}

:deep(.list-wrap) {
  .list-row {
    align-items: stretch;

    .list-col {
      margin-bottom: 16px;
    }
  }
}
</style>
