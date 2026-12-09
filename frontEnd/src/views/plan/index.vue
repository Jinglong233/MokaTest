<template>
  <div class="plan-page">
    <Breadcrumb :items="['menu.testRun', 'menu.testRun.planList']"/>
    <n-card class="plan-card" :bordered="false">
      <template #header>
        <div class="plan-card-header">
          <span class="plan-card-title">{{ $t('menu.plan.planList') }}</span>
          <n-input
              v-model:value="searchKeyword"
              placeholder="输入任务名称搜索"
              clearable
              style="width: 240px"
          />
        </div>
      </template>
      <template #header-extra>
        <n-button v-permission="'auto:plan:create'" type="primary" @click="openAddPlan">
          <template #icon>
            <n-icon :component="AddOutline"/>
          </template>
          新建任务
        </n-button>
      </template>

      <!-- 统计卡片 -->
      <n-grid cols="2 m:4" responsive="screen" :x-gap="16" :y-gap="16" class="stat-row">
        <n-grid-item>
          <n-card class="stat-card" :bordered="false">
            <div class="stat-value">{{ planList.length }}</div>
            <div class="stat-label">总任务</div>
          </n-card>
        </n-grid-item>
        <n-grid-item>
          <n-card class="stat-card stat-normal" :bordered="false">
            <div class="stat-value">{{ normalCount }}</div>
            <div class="stat-label">普通任务</div>
          </n-card>
        </n-grid-item>
        <n-grid-item>
          <n-card class="stat-card stat-timing" :bordered="false">
            <div class="stat-value">{{ timingCount }}</div>
            <div class="stat-label">定时任务</div>
          </n-card>
        </n-grid-item>
        <n-grid-item>
          <n-card class="stat-card stat-active" :bordered="false">
            <div class="stat-value">{{ activeCount }}</div>
            <div class="stat-label">启用中</div>
          </n-card>
        </n-grid-item>
      </n-grid>

      <n-tabs class="plan-tabs" default-value="1">
        <n-tab-pane name="1" :tab="$t('menu.plan.planList.all')">
          <PlanCard :plan-list="filteredPlanList" @reloadPlanList="reloadPlanList"/>
        </n-tab-pane>
      </n-tabs>
    </n-card>

    <!-- 新建任务弹窗 -->
    <n-modal
        v-model:show="addPlanVisible"
        preset="dialog"
        title="新建任务"
        style="width: 600px"
        positive-text="确定"
        negative-text="取消"
        @positive-click="handleSubmitPlan"
    >
      <n-form ref="addPlanFormRef" :model="addPlanForm" label-placement="top" :rules="rules">
        <n-form-item path="planName" label="任务名称">
          <n-input v-model:value="addPlanForm.planName" placeholder="请输入任务名称"/>
        </n-form-item>
        <n-form-item path="description" label="任务描述">
          <n-input v-model:value="addPlanForm.description" type="textarea" placeholder="请输入任务描述"/>
        </n-form-item>
        <n-form-item path="taskType" label="任务类型">
          <n-radio-group v-model:value="addPlanForm.taskType">
            <n-radio value="NORMAL">普通任务</n-radio>
            <n-radio value="TIMING">定时任务</n-radio>
          </n-radio-group>
        </n-form-item>
        <n-form-item path="planCategory" label="计划类型">
          <n-radio-group v-model:value="addPlanForm.planCategory">
            <n-radio value="UI">UI 自动化</n-radio>
            <n-radio value="API">API 自动化</n-radio>
          </n-radio-group>
        </n-form-item>
        <n-form-item v-if="addPlanForm.taskType === TaskType.TIMING" path="cronExpression" label="Cron 表达式">
          <CronConfig v-model="addPlanForm.cronExpression"/>
        </n-form-item>
        <n-form-item path="executionType" label="执行类型">
          <n-radio-group v-model:value="addPlanForm.executionType">
            <n-radio value="ORDER">顺序执行</n-radio>
            <n-radio value="PARALLEL">并发执行</n-radio>
          </n-radio-group>
        </n-form-item>
      </n-form>
    </n-modal>
  </div>
</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'PlanList' };
</script>

<script lang="ts" setup>
import {computed, onMounted, ref, watch} from "vue";
import {AddOutline} from '@vicons/ionicons5';
import type {FormInst} from 'naive-ui';
import {getAllPlan} from "@/api/MyApi/plan";
import PlanCard from "@/views/plan/components/plan-card.vue";
import {useProjectStore} from "@/store";
import {Message} from "@/ui/compat/message";
import {add} from "@/api/MyApi/plan";
import {Plan} from "@/types/domain/Plan";
import CronConfig from "@/views/plan/components/CronConfig.vue";
import {TaskType} from "@/types/enum/task/TaskType";
import {PlanCategory} from "@/types/enum/plan/PlanCategory";

const planList = ref<Plan[]>([]);
const searchKeyword = ref('');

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
const addPlanFormRef = ref<FormInst | null>(null);

const openAddPlan = () => {
  addPlanFormRef.value?.restoreValidation?.();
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
      Message.success({ content: '添加成功', duration: 1000 });
      await reloadPlanList();
      return true;
    }
    Message.error({ content: '添加失败', duration: 1000 });
    return false;
  } catch (e) {
    Message.error({ content: '添加失败', duration: 1000 });
    return false;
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

  :deep(.n-card__content) {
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
    color: var(--color-text-1);
    line-height: 1.2;
  }

  .stat-label {
    margin-top: 4px;
    font-size: 13px;
    color: var(--color-text-2);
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

.plan-tabs :deep(.n-tabs-pane-wrapper) {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: var(--color-text-4) transparent;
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
