<template>
  <div class="container">
    <Breadcrumb
        :items="['menu.plan', 'menu.plan.planDetail']"
    />
    <Card class="plan-header-card">
      <template #title>
        <div class="plan-header-title">
          <Button @click="router.back()">
            <template #icon>
              <IconLeft/>
            </template>
            返回
          </Button>
          <span class="plan-name" :title="plan.planName">{{ plan.planName || '计划详情' }}</span>
          <Tag :color="plan.planCategory === PlanCategory.API ? 'blue' : 'green'">
            {{ PlanCategoryDesc[plan.planCategory || PlanCategory.UI] }}
          </Tag>
          <Tag :color="plan.taskType === TaskType.TIMING ? 'blue' : 'orange'">
            {{ plan.taskType === TaskType.TIMING ? '定时任务' : '普通任务' }}
          </Tag>
          <Tag :color="plan.status === 'IN_PROGRESS' ? 'processing' : 'default'">
            {{ getTaskExecuteStatusDescription(plan.status || '') }}
          </Tag>
        </div>
      </template>
      <template #extra>
        <Space align="center" :size="8">
          <Button v-permission="'auto:plan:update'" v-if="plan.planCategory !== PlanCategory.API" @click="editPlanConfig()">
            <template #icon>
              <SettingsOutline/>
            </template>
            运行配置
          </Button>
          <Button @click="refresh()">
            <template #icon>
              <RefreshOutline/>
            </template>
            刷新
          </Button>
          <Button v-permission="'auto:plan:execute'" type="primary" :loading="executing" @click="execution()">
            执行
          </Button>
        </Space>
      </template>
      <div class="plan-header-meta">
        <span><span class="meta-label">创建时间</span>{{ plan.createdAt || '-' }}</span>
        <span><span class="meta-label">更新时间</span>{{ plan.updatedAt || '-' }}</span>
      </div>
    </Card>
    <Row :gutter="12" class="plan-body">
      <Col :xs="24" :lg="8" style="height: 100%; min-height: 0; margin-bottom: 12px;">
        <Card class="plan-detail-config-card">
          <template #title>
            <Space :size="8">
              基本信息
              <Tag v-if="isFormDirty" color="orange">未保存</Tag>
            </Space>
          </template>
          <template #extra>
            <Button
                v-permission="'auto:plan:update'"
                type="primary"
                :disabled="!isFormDirty"
                :loading="saving"
                @click="update()"
            >保存</Button>
          </template>
          <Form ref="planFormRef" :model="planForm" layout="vertical" :rules="rules" style="flex: 1; min-height: 0; overflow-y: auto;">
            <FormItem name="planName" label="任务名称">
              <Input v-model:value="planForm.planName"/>
            </FormItem>
            <FormItem name="description" label="任务描述">
              <TextArea v-model:value="planForm.description"/>
            </FormItem>
            <FormItem name="taskType" label="任务类型">
              <RadioGroup v-model:value="planForm.taskType">
                <Radio value="NORMAL">普通任务</Radio>
                <Radio value="TIMING">定时任务</Radio>
              </RadioGroup>
            </FormItem>
            <FormItem v-if="planForm.taskType === TaskType.TIMING" name="cronExpression" label="Cron 表达式">
              <CronConfig v-model="planForm.cronExpression"/>
            </FormItem>
            <FormItem name="executionType" label="执行类型">
              <RadioGroup v-model:value="planForm.executionType">
                <Radio value="ORDER">顺序执行</Radio>
                <Radio value="PARALLEL">并发执行</Radio>
              </RadioGroup>
            </FormItem>
            <FormItem v-if="plan.planCategory !== PlanCategory.API" name="sceneStatusExtract" label="场景状态提取">
              <TreeSelect
                  :tree-data="sceneTreeOptions"
                  :field-names="{ value: 'id', label: 'name', children: 'children' }"
                  placeholder="请选择需要状态的场景"
                  style="width: 300px"
                  v-model:value="planForm.sceneStatusExtract"
                  allow-clear
              />
            </FormItem>
            <FormItem name="webhookEnabled" label="执行后通知">
              <Switch
                  v-model:checked="planForm.webhookEnabled"
                  :checked-value="1"
                  :un-checked-value="0"
                  checked-children="开启"
                  un-checked-children="关闭"
                  @change="handleWebhookEnabledChange"
              />
            </FormItem>
            <FormItem
                v-if="planForm.webhookEnabled === 1"
                name="webhookIds"
                label="通知配置"
            >
              <Select
                  v-model:value="webhookIdsArray"
                  placeholder="请选择要通知的 Webhook 配置（多选）"
                  mode="multiple"
                  allow-clear
                  :max-tag-count="3"
                  :options="webhookSelectOptions"
              />
            </FormItem>
          </Form>
        </Card>
      </Col>
      <Col :xs="24" :lg="16" style="height: 100%; min-height: 0;">
        <Card class="plan-detail-scene-card">
          <template #title>关联场景（{{ selectedSceneList.length }}）</template>
          <template #extra>
            <Button v-permission="'auto:plan:update'" type="primary" @click="openAddScene()">
              <template #icon>
                <AddOutline/>
              </template>
              添加场景
            </Button>
          </template>
          <div ref="sceneTableWrap" class="scene-table-wrap table-fill">
            <Table
                row-key="id"
                :columns="sceneColumns"
                :data-source="selectedSceneList"
                :pagination="false"
            >
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'options'">
                  <Space :size="8">
                    <Button size="small" type="primary" @click="handleEditScene(record)">编辑</Button>
                    <Popconfirm title="确认从计划中移除该场景吗？" @confirm="handleRemoveScene(record)">
                      <Button size="small" danger>移除</Button>
                    </Popconfirm>
                  </Space>
                </template>
              </template>
            </Table>
          </div>
        </Card>
      </Col>
    </Row>
    <Modal
        v-model:open="addSceneVisible"
        title="添加场景"
        :width="1000"
        ok-text="确定"
        cancel-text="取消"
        @ok="handleAddSceneOkWrapper"
    >
      <Table row-key="id" :columns="addSceneColumns" :data-source="sceneList"
             :row-selection="rowSelection"
             :scroll="{ y: 480 }"/>
    </Modal>


    <!--    计划运行配置-->
    <Modal
        v-model:open="planRunningConfigVisible"
        title="任务运行配置"
        :width="700"
        ok-text="确定"
        cancel-text="取消"
        @ok="handlePlanConfigWrapper"
    >
      <Form
          layout="horizontal"
          label-align="start"
          ref="updatePlanRunningConfigFormRef" :model="updatePlanRunningConfigForm"
          :rules="updatePlanRunningConfigFormRules"
          :label-col="{ style: { width: '120px' } }"
          :wrapper-col="{ style: { flex: '1' } }"
      >
        <Tabs default-active-key="run" :styles="{ body: { height: '300px', overflow: 'auto' } }">
          <TabPane key="run" tab="运行配置">
            <FormItem name="sceneBrowserConfig.browserType" label="浏览器类型" required>
              <Select v-model:value="updatePlanRunningConfigForm.sceneBrowserConfig.browserType" :options="browserTypeOptions"/>
            </FormItem>
            <FormItem name="sceneBrowserConfig.runningType" label="运行模式" required>
              <Select v-model:value="updatePlanRunningConfigForm.sceneBrowserConfig.runningType" :options="runningTypeOptions"/>
            </FormItem>
            <FormItem name="sceneBrowserConfig.windowMode" label="窗口模式" required>
              <Select v-model:value="updatePlanRunningConfigForm.sceneBrowserConfig.windowMode" :options="windowModeOptions"/>
            </FormItem>
            <FormItem name="sceneBrowserConfig.deviceType" label="设备类型" required>
              <Select v-model:value="updatePlanRunningConfigForm.sceneBrowserConfig.deviceType" :options="deviceTypeOptions"/>
            </FormItem>

            <FormItem v-if="updatePlanRunningConfigForm.sceneBrowserConfig.windowMode === 'CUSTOMSIZE'"
                         name="sceneBrowserConfig.windowSize" label="窗口大小"
                         required>
              <Input v-model:value="updatePlanRunningConfigForm.sceneBrowserConfig.windowSize"/>
            </FormItem>
          </TabPane>
          <TabPane key="step" tab="步骤通用配置">
            <FormItem name="setting.timeout" label="超时时间" required>
              <InputNumber :precision="0" :min="0"
                              v-model:value="updatePlanRunningConfigForm.setting.timeout" addon-after="秒"/>
            </FormItem>
            <FormItem name="setting.preExecuteWaitingTime" label="执行前等待时间" required>
              <InputNumber :precision="0" :min="0"
                              v-model:value="updatePlanRunningConfigForm.setting.preExecuteWaitingTime" addon-after="秒"/>
            </FormItem>
            <FormItem name="setting.waitingTimeAfterExecution" label="执行后等待时间" required>
              <InputNumber :precision="0" :min="0"
                              v-model:value="updatePlanRunningConfigForm.setting.waitingTimeAfterExecution" addon-after="秒"/>
            </FormItem>
            <FormItem name="setting.screenshotConfiguration" label="截图策略" required>
              <Select v-model:value="updatePlanRunningConfigForm.setting.screenshotConfiguration" :options="screenshotOptions"/>
            </FormItem>
            <FormItem name="setting.errorHandlingStrategy" label="错误处理策略" required>
              <Select v-model:value="updatePlanRunningConfigForm.setting.errorHandlingStrategy" :options="errorHandlingOptions"/>
            </FormItem>
          </TabPane>
        </Tabs>
      </Form>
    </Modal>

    <!-- 执行面板 -->
    <Drawer
        :size="600"
        v-model:open="executionPanelVisible"
        :mask="{ enabled: true, closable: false }"
        :title="executionReport.status === 1 ? (executionSummary.failure > 0 ? `执行完成（${executionSummary.failure} 个步骤失败）` : '执行完成') : '执行中'"
    >
      <div v-if="executionReport.status === 0" class="execution-running">
        <Spin size="small"/>
        <span style="margin-left: 8px">任务执行中...</span>
      </div>
      <div v-else-if="executionReport.status === 1" class="execution-complete">
        <!-- 完成态按步骤结果分三支：全过/有失败/全部失败，绝不把失败渲染成成功 -->
        <Result v-if="executionSummary.verdict === 'success'" status="success" title="执行完成，全部通过">
          <template #extra>
            <Button type="primary" @click="viewReportDetail">查看完整报告</Button>
          </template>
        </Result>
        <Result v-else-if="executionSummary.verdict === 'warning'" status="warning" :title="`执行完成，${executionSummary.failure} 个步骤失败`"
                :sub-title="`通过 ${executionSummary.success} / 失败 ${executionSummary.failure} / 跳过 ${executionSummary.skipped}，共 ${executionSummary.total} 步`">
          <template #extra>
            <Button type="primary" @click="viewReportDetail">查看失败详情</Button>
          </template>
        </Result>
        <Result v-else status="error" :title="`执行完成，全部 ${executionSummary.failure} 个步骤失败`">
          <template #extra>
            <Button type="primary" @click="viewReportDetail">查看失败详情</Button>
          </template>
        </Result>
      </div>

      <!-- 场景列表 -->
      <div class="scene-list" style="margin-top: 16px">
        <div
            v-for="(scene, sceneIndex) in executionSceneList"
            :key="scene.sceneId"
            class="scene-item"
            style="margin-bottom: 16px; border: 1px solid #e5e6eb; border-radius: 4px; padding: 12px"
        >
          <div class="scene-header" style="font-weight: bold; margin-bottom: 8px; display: flex; align-items: center; gap: 4px">
            <CodeSlashOutline/>
            {{ scene.sceneName }}
          </div>
          <div v-if="scene.steps.length === 0" class="scene-empty" style="color: #86909c">
            等待执行...
          </div>
          <div v-else class="step-list">
            <div
                v-for="(step, stepIndex) in scene.steps"
                :key="step.id || stepIndex"
                class="step-item"
                style="display: flex; align-items: center; padding: 4px 0"
            >
              <div class="step-status" style="width: 24px; text-align: center">
                <CheckmarkCircleOutline v-if="getStepRunStatus(step, sceneIndex, stepIndex) === 'SUCCESS'"
                        style="color: #18a058"/>
                <CloseCircleOutline v-else-if="getStepRunStatus(step, sceneIndex, stepIndex) === 'FAILURE'"
                        style="color: #d03050"/>
                <RemoveCircleOutline v-else-if="getStepRunStatus(step, sceneIndex, stepIndex) === 'SKIPPED'"
                        style="color: #86909c"/>
                <SyncOutline v-else-if="getStepRunStatus(step, sceneIndex, stepIndex) === 'RUNNING'"
                        style="color: #2080f0" class="spin-icon"/>
                <TimeOutline v-else style="color: #c9cdd4"/>
              </div>
              <div class="step-name" style="flex: 1; margin-left: 8px; font-size: 13px">
                {{ step.step?.stepName || step.stepName || '未知步骤' }}
              </div>
              <div class="step-time" style="color: #86909c; font-size: 12px">
                <span v-if="step.result?.timeConsuming">{{ step.result.timeConsuming }}ms</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </Drawer>
  </div>

</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'PlanDetail' };
</script>

<script lang="ts" setup>

import {computed, nextTick, onBeforeUnmount, onMounted, ref, watch} from "vue";
import {useRoute, useRouter} from "vue-router";
import {
  AddOutline,
  CheckmarkCircleOutline,
  CloseCircleOutline,
  CodeSlashOutline,
  RefreshOutline,
  RemoveCircleOutline,
  SettingsOutline,
  SyncOutline,
  TimeOutline,
} from '@vicons/ionicons5';
import { IconLeft } from '@/ui/icons';
import {
  App,
  Button,
  Card,
  Col,
  Drawer,
  Form,
  FormItem,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Radio,
  RadioGroup,
  Result,
  Row,
  Select,
  Space,
  Spin,
  Switch,
  Table,
  TabPane,
  Tabs,
  Tag,
  TextArea,
} from 'antdv-next';
import TreeSelect from '@/components/common/SafeTreeSelect.vue';
import Sortable from 'sortablejs';
import {getPlanById, updatePlan, updatePlanRunningConfig} from "@/api/MyApi/plan";
import {listPlanWebhooks} from "@/api/MyApi/planWebhook";
import {Plan} from "@/types/domain/Plan";
import {SceneVO} from "@/types/vo/SceneVO";
import {getAllSceneList, getSceneListByIds, updateSceneSetting} from "@/api/MyApi/scene";
import {executionTask} from "@/api/MyApi/task";
import {getReportDetail} from "@/api/MyApi/report";
import CronConfig from "@/views/plan/components/CronConfig.vue";
import {StepExecutionType} from "@/types/enum/StepExecutionType";
import {TaskType} from "@/types/enum/task/TaskType";
import {getTaskExecuteStatusDescription} from "@/types/enum/task/TaskExecuteStatus";
import {PlanCategory, PlanCategoryDesc} from "@/types/enum/plan/PlanCategory";
import {useProjectStore} from "@/store";
import {SceneSetting} from "@/types/domain/SceneSetting";
import {confirmIfDirty, useDirtyGuard} from "@/hooks/useDirtyGuard";

const {message, modal} = App.useApp();

const planRunningConfigVisible = ref(false);
const updatePlanRunningConfigForm = ref<any>({setting: {}, sceneBrowserConfig: {}});
const updatePlanRunningConfigFormRef = ref<any>(null)

const sceneTreeData = ref([]);
const sceneTableWrap = ref<HTMLElement | null>(null);

const browserTypeOptions = [
  { label: '谷歌', value: 'CHROME' },
  { label: '微软Edge', value: 'EDGE' },
  { label: '火狐', value: 'FIREFOX' },
  { label: 'safari', value: 'SAFARI' },
  { label: 'IE浏览器', value: 'IE' },
];
const runningTypeOptions = [
  { label: '正常模式', value: 'NORMAL' },
  { label: '无头模式', value: 'HEADLESS' },
];
const windowModeOptions = [
  { label: '窗口最大化', value: 'MAXIMIZE' },
  { label: '自定义尺寸', value: 'CUSTOMSIZE' },
];
const deviceTypeOptions = [
  { label: '移动端', value: 'MOBILE' },
  { label: 'PC端', value: 'PC' },
];
const screenshotOptions = [
  { label: '不截图', value: 'NOT_SCREENSHOT' },
  { label: '当前步骤截图', value: 'SCREENSHOT' },
  { label: '出现异常截图', value: 'SCREENSHOT_EXCEPTION' },
];
const errorHandlingOptions = [
  { label: '忽略', value: 'IGNORE' },
  { label: '终止', value: 'STOP' },
];

const sceneTreeOptions = computed(() => sceneTreeData.value as any[]);

const projectStore = useProjectStore();
const selectedKeys = ref<number[]>([]);
const planFormRef = ref<any>(null);

// ========== 执行面板相关 ==========
const executionPanelVisible = ref(false);
const executionReportId = ref<number | null>(null);
const executionReport = ref<any>({});
const executionTimer = ref<ReturnType<typeof setTimeout> | null>(null);
const executionSceneList = ref<any[]>([]);
// 缓存当前正在执行的步骤索引，避免 getStepRunStatus 双重循环 O(n²)
const currentRunningIndex = ref<{ sceneIdx: number; stepIdx: number }>({ sceneIdx: -1, stepIdx: -1 });

// 打开执行面板
const openExecutionPanel = (reportId: number) => {
  executionReportId.value = reportId;
  executionPanelVisible.value = true;

  // 用计划已选场景构建初始骨架，避免刷新后未执行的场景丢失
  executionSceneList.value = selectedSceneList.value.map(scene => ({
    sceneId: scene.id,
    sceneName: scene.name,
    steps: []
  }));

  loadExecutionReport();
  // 启动1秒轮询，使用 setTimeout 递归确保每次请求完成后再发下一次
  if (executionTimer.value) clearTimeout(executionTimer.value);
  const doPoll = async () => {
    if (!executionPanelVisible.value) return; // 抽屉关闭后停止
    try {
      await loadExecutionReport();
    } catch (e) {
      // 请求异常时继续轮询，避免网络抖动导致轮询中断
      console.error('轮询报告异常', e);
    }
    if (executionReport.value.status === 0) {
      executionTimer.value = setTimeout(doPoll, 1000);
    }
  };
  doPoll();
};

// 关闭执行面板
const closeExecutionPanel = () => {
  executionPanelVisible.value = false;
  if (executionTimer.value) {
    clearTimeout(executionTimer.value);
    executionTimer.value = null;
  }
};

// 加载执行中的报告
const loadExecutionReport = async () => {
  if (!executionReportId.value) return;
  try {
    const result = await getReportDetail(executionReportId.value);
    executionReport.value = result.data;
    if (executionReport.value.scenes) {
      const scenes = JSON.parse(executionReport.value.scenes);
      const reportSceneMap = new Map<string, any[]>();
      Object.entries(scenes).forEach(([key, steps]: [string, any]) => {
        const sceneId = key.split('_')[0];
        reportSceneMap.set(sceneId, Array.isArray(steps) ? steps : []);
      });

      // 用报告结果更新已有场景的步骤，保留骨架中未开始的场景
      executionSceneList.value = executionSceneList.value.map(scene => {
        const reportSteps = reportSceneMap.get(String(scene.sceneId));
        if (reportSteps) {
          return { ...scene, steps: reportSteps };
        }
        return scene;
      });
    }

    // 计算当前正在执行的步骤索引（缓存，避免 getStepRunStatus 双重循环）
    let found = false;
    for (let s = 0; s < executionSceneList.value.length; s++) {
      const scene = executionSceneList.value[s];
      for (let i = 0; i < scene.steps.length; i++) {
        if (!scene.steps[i].result) {
          currentRunningIndex.value = { sceneIdx: s, stepIdx: i };
          found = true;
          break;
        }
      }
      if (found) break;
    }
    if (!found) {
      currentRunningIndex.value = { sceneIdx: -1, stepIdx: -1 };
    }

    // 状态变为已完成，停止轮询并清理 sessionStorage
    if (executionReport.value.status === 1 && executionTimer.value) {
      clearTimeout(executionTimer.value);
      executionTimer.value = null;
      sessionStorage.removeItem('planExecution_' + plan.value.id);
    }
  } catch (e) {
    console.error('加载报告失败', e);
  }
};

// 获取步骤状态（用于渲染）
const getStepRunStatus = (step: any, sceneIndex: number, stepIndex: number) => {
  if (step.result && step.result.status) {
    return step.result.status;  // SUCCESS / FAILURE / SKIPPED
  }
  const running = currentRunningIndex.value;
  if (running.sceneIdx === sceneIndex && running.stepIdx === stepIndex) return 'RUNNING';
  const reportStatus = executionReport.value.status;
  if (reportStatus !== 0) return 'PENDING';  // 非执行中状态，未执行的显示等待
  return 'PENDING';
};

// 执行结果汇总：决定完成态渲染（成功/有失败/全部失败），不再只看 report.status
const executionSummary = computed(() => {
  let success = 0;
  let failure = 0;
  let skipped = 0;
  executionSceneList.value.forEach((scene, si) => {
    (scene.steps || []).forEach((step: any, i: number) => {
      const st = getStepRunStatus(step, si, i);
      if (st === 'FAILURE') failure += 1;
      else if (st === 'SUCCESS') success += 1;
      else if (st === 'SKIPPED') skipped += 1;
    });
  });
  const total = success + failure + skipped;
  const verdict = failure === 0 ? 'success' : success === 0 && skipped === 0 ? 'error' : 'warning';
  return { success, failure, skipped, total, verdict };
});

// 查看报告详情
const viewReportDetail = () => {
  if (executionReportId.value) {
    window.open(`/report/reportDetail/${executionReportId.value}`, '_blank');
  }
};

const addSceneColumns = [
  { title: '场景名称', key: 'name', dataIndex: 'name' },
  { title: '场景描述', key: 'description', dataIndex: 'description' },
  { title: '目录', key: 'parentFolder', dataIndex: 'parentFolder' },
];

const sceneColumns = [
  { title: '场景名称', key: 'name', dataIndex: 'name', width: 160 },
  { title: '场景描述', key: 'description', dataIndex: 'description' },
  { title: '创建时间', key: 'createAt', dataIndex: 'createAt' },
  { title: '操作', key: 'options', width: 180 },
];

const rowSelection = computed(() => ({
  selectedRowKeys: selectedKeys.value,
  onChange: (keys: any[]) => {
    selectedKeys.value = keys;
  },
}));

// naive 表格无内置拖拽，用 sortablejs 挂在表体上做行排序
let sceneSortable: Sortable | null = null;
const initSceneSortable = async () => {
  await nextTick();
  const tbody = sceneTableWrap.value?.querySelector('.ant-table-tbody');
  if (!tbody) return;
  if (sceneSortable) {
    sceneSortable.destroy();
    sceneSortable = null;
  }
  if (!selectedSceneList.value.length) return;
  sceneSortable = Sortable.create(tbody as HTMLElement, {
    animation: 150,
    handle: '.ant-table-row',
    onEnd: ({ oldIndex, newIndex }: { oldIndex: number; newIndex: number }) => {
      if (oldIndex == null || newIndex == null || oldIndex === newIndex) return;
      const list = [...selectedSceneList.value];
      const [moved] = list.splice(oldIndex, 1);
      list.splice(newIndex, 0, moved);
      selectedSceneList.value = list;
      handleRowDragEnd(list);
    },
  });
};

// 行拖拽落点：与原 a-table @change 等价（长度>1 才持久化排序）
const handleRowDragEnd = async (newData: any[]) => {
  if (newData.length > 1) {
    const ids = newData.map((item: any) => item.id);
    plan.value.params = JSON.stringify(ids);
    const result = await updatePlan(plan.value);
    if (result.data) {
      message.success({ content: '更新成功', duration: 1 });
      await reloadSelectScenes();
    } else {
      message.error({ content: result.msg, duration: 1 });
    }
  }
};

watch(() => selectedSceneList.value.length, () => {
  initSceneSortable();
});

const reloadSceneTree = async () => {
  try {
    const projectId = projectStore.getProjectId;
    const category = plan.value.planCategory || PlanCategory.UI;
    const result = await getAllSceneList(projectId, category);
    sceneTreeData.value = result.data;
  } catch (e) {
    console.error('加载场景树失败', e);
  }
};
/**
 * plan.params 列是 PG jsonb：接口可能返回 jsonb 包装对象（{type, value: "[...]"}）或数组，
 * 统一还原成 JSON 字符串，供执行、回显与回传使用
 */
const normalizeParams = (params: any): string | null => {
  if (params == null) return null;
  if (typeof params === 'string') return params;
  if (Array.isArray(params)) return params.length ? JSON.stringify(params) : null;
  if (typeof params === 'object' && 'value' in params) {
    const raw = (params as any).value;
    if (raw == null) return null;
    if (typeof raw === 'string') return raw;
    if (Array.isArray(raw)) return raw.length ? JSON.stringify(raw) : null;
  }
  return null;
};

const reloadPlan = async () => {
  // 获取计划id
  if (!route.params.planId) {
    router.back();
    return;
  }
  // 获取计划详情；计划不存在时后端返回 data=null 不报错，需判空
  const result = await getPlanById(route.params.planId);
  if (!result.data) {
    message.warning({ content: '计划不存在或已删除', duration: 2 });
    router.replace({ name: 'PlanList' });
    return;
  }
  plan.value = result.data;
  plan.value.params = normalizeParams(plan.value.params);
  // 解析 webhookIds
  parseWebhookIds(plan.value.webhookIds);
}
const reloadSelectScenes = async () => {
  if (plan.value.params) {
    selectedSceneList.value = JSON.parse(plan.value.params);
    const result = await getSceneListByIds(selectedSceneList.value);
    if (result.data) {
      selectedSceneList.value = result.data;
    }
  }
}

const router = useRouter();
const route = useRoute();

// 计划数据
const plan = ref<Plan>(new Plan());

// 计划表单
const planForm = ref<Plan>(new Plan());

// Webhook 配置选项（多选下拉框用，包含禁用项）
const webhookOptions = ref<Array<{ label: string; value: number; enabled: boolean }>>([]);
// Webhook 多选值（数组，提交时转为逗号分隔字符串）
const webhookIdsArray = ref<number[]>([]);

// select options 形态（禁用项转 disabled）
const webhookSelectOptions = computed(() =>
    webhookOptions.value.map((o) => ({
      label: o.enabled ? o.label : `${o.label}（已禁用）`,
      value: o.value,
      disabled: !o.enabled,
    }))
);

/**
 * 加载项目下的 Webhook 配置选项（包含禁用的，用于展示）
 */
const loadWebhookOptions = async () => {
  try {
    const res = await listPlanWebhooks(projectStore.getProjectId);
    const list = res.data || [];
    webhookOptions.value = list.map((item: any) => ({
      label: `${item.name} (${item.type})`,
      value: item.id,
      enabled: item.enabled,
    }));
  } catch (e) {
    console.error('加载 Webhook 配置失败', e);
  }
};

/**
 * 打开「执行后通知」时若选项为空（首屏加载失败等），补拉一次 Webhook 配置
 */
const handleWebhookEnabledChange = (val: any) => {
  if (val === 1 && webhookOptions.value.length === 0) {
    loadWebhookOptions();
  }
};

/**
 * 解析计划的 webhookIds 字符串为数组
 */
const parseWebhookIds = (webhookIds?: string | null) => {
  if (!webhookIds || webhookIds.trim() === '') {
    webhookIdsArray.value = [];
    return;
  }
  webhookIdsArray.value = webhookIds
    .split(',')
    .map((s: string) => parseInt(s.trim(), 10))
    .filter((n: number) => !isNaN(n));
};

/**
 * 将 webhookIdsArray 转为逗号分隔字符串
 * 清空选择必须提交空字符串：省略字段后端按「不修改」处理，不会清除关联
 */
const buildWebhookIds = () => {
  if (!webhookIdsArray.value || webhookIdsArray.value.length === 0) {
    return '';
  }
  return webhookIdsArray.value.join(',');
};

// ===== 未保存状态（脏检查）：表单可编辑字段的轻量快照 =====
const saving = ref(false);
const executing = ref(false);
const savedFormSnapshot = ref('');

const pickEditable = () => JSON.stringify({
  planName: planForm.value.planName || '',
  description: planForm.value.description || '',
  taskType: planForm.value.taskType || '',
  cronExpression: planForm.value.cronExpression || '',
  executionType: planForm.value.executionType || '',
  sceneStatusExtract: planForm.value.sceneStatusExtract ?? null,
  webhookEnabled: planForm.value.webhookEnabled ?? 0,
  webhookIds: buildWebhookIds(),
});

const takeFormSnapshot = () => {
  savedFormSnapshot.value = pickEditable();
};

const isFormDirty = computed(() =>
    savedFormSnapshot.value !== '' && savedFormSnapshot.value !== pickEditable()
);

/**
 * 用最新 plan 重置表单并重建快照（加载/保存/刷新后调用）
 */
const resetFormFromPlan = () => {
  planForm.value = {...plan.value};
  takeFormSnapshot();
};

// 路由离开 / 浏览器关闭时拦截未保存修改
useDirtyGuard(() => isFormDirty.value);

onMounted(async () => {
  await reloadPlan();
  // 场景树与 Webhook 选项互不依赖：并行加载，单个失败不阻塞另一个（串行时前一个抛错会导致后者不发请求）
  await Promise.allSettled([reloadSceneTree(), loadWebhookOptions()]);
  // 拷贝一份计划数据并建立未保存检查的基线
  resetFormFromPlan();

  // 判断计划是否有已选择的场景
  if (plan.value.params) {
    selectedSceneList.value = JSON.parse(plan.value.params);
    const result = await getSceneListByIds(selectedSceneList.value);
    if (result.data) {
      selectedSceneList.value = result.data;
    }
  }

  // 刷新恢复：检查是否有执行中的报告
  const savedReportId = sessionStorage.getItem('planExecution_' + plan.value.id);
  if (savedReportId) {
    try {
      const reportRes = await getReportDetail(Number(savedReportId));
      if (reportRes.data && reportRes.data.status === 0) {
        openExecutionPanel(Number(savedReportId));
      } else {
        // 报告已完成或不存在，清理标记
        sessionStorage.removeItem('planExecution_' + plan.value.id);
      }
    } catch (e) {
      sessionStorage.removeItem('planExecution_' + plan.value.id);
    }
  }
  await initSceneSortable();
})

onBeforeUnmount(() => {
  closeExecutionPanel();
  if (sceneSortable) {
    sceneSortable.destroy();
    sceneSortable = null;
  }
});

// 添加场景弹窗
const addSceneVisible = ref(false);

// 场景列表
const sceneList = ref<SceneVO[]>([])

// 当前已选择的场景列表
const selectedSceneList = ref<SceneVO[]>([])

// 打开添加场景弹窗
const openAddScene = async () => {
  addSceneVisible.value = true;
  const category = plan.value.planCategory || PlanCategory.UI;
  const result = await getAllSceneList(projectStore.getProjectId, category);
  const temp = result.data;
  sceneList.value = extractScenesWithParentFolder(temp)
  // 清空所有的selectedKeys,重新根据plan的parms赋值（未添加场景时 params 为 null）
  selectedKeys.value = plan.value.params ? JSON.parse(plan.value.params as string) : [];
}

// 组合场景目录结构
const extractScenesWithParentFolder = (data: SceneVO[], parentPath = ''): any[] => {
  const result = [];

  for (const item of data) {
    // 构建当前项的完整路径
    const currentPath = parentPath ? `${parentPath}/${item.name}` : item.name;

    if (item.sceneType === 'SCENE') {
      // 如果是场景，添加到结果中，并设置parentFolder
      result.push({
        ...item,
        parentFolder: parentPath || '' // 如果没有父级路径则为空字符串
      });
    }

    // 递归处理子项
    if (item.children && item.children.length > 0) {
      const childResults = extractScenesWithParentFolder(item.children, currentPath);
      result.push(...childResults);
    }
  }

  return result;
}

// 确认添加场景
const handleAddSceneOk = async () => {
  // 前端预校验：所选场景类型必须与计划类型一致
  const planCategory = plan.value.planCategory || PlanCategory.UI;
  const invalid = selectedKeys.value.some((id: any) => {
    const scene = sceneList.value.find((s: any) => s.id === id);
    return scene && (scene.sceneCategory || PlanCategory.UI) !== planCategory;
  });
  if (invalid) {
    message.warning({
      content: '所选场景类型与计划类型不一致',
      duration: 1
    });
    return false;
  }

  // 更新plan数据
  plan.value.params = JSON.stringify(selectedKeys.value);
  const result = await updatePlan(plan.value);
  if (result.data) {
    message.success({
      content: '更新成功',
      duration: 1
    })
    await reloadSelectScenes();
    return true;
  }
  message.error({
    content: result.msg,
    duration: 1
  })
  return false;
}

const handleAddSceneOkWrapper = async () => {
  const ok = await handleAddSceneOk();
  if (ok !== false) {
    addSceneVisible.value = false;
  }
}

const handleEditScene = (record: SceneVO) => {
  const sceneId = Number(record?.id);
  if (!Number.isFinite(sceneId) || sceneId <= 0) {
    message.warning({content: '未获取到场景信息，无法跳转编辑', duration: 1});
    return;
  }
  confirmIfDirty(isFormDirty.value, () => {
    router.push({
      name: record.sceneCategory === 'API' ? 'ApiSceneList' : 'UiSceneList',
      query: {
        selectSceneId: sceneId
      }
    })
  }, modal, '进入场景编辑将丢失当前未保存的修改，确定继续吗？');
}

const handleRemoveScene = async (record: SceneVO) => {
  if (plan.value.params && JSON.parse(plan.value.params as string).includes(record.id)) {
    plan.value.params = JSON.stringify(JSON.parse(plan.value.params as string).filter((id: number) => id !== record.id));
  }
  const result = await updatePlan(plan.value);
  if (result.data) {
    message.success({
      content: '更新成功',
      duration: 1
    })
  } else {
    message.error({
      content: result.msg,
      duration: 1
    })
  }
  await reloadSelectScenes();
}
// 提交校验
const rules = {
  planName: [
    {
      required: true,
      message: '任务名称不能为空',
      trigger: ['input', 'blur'],
    },
  ],
  description: [
    {
      max: 100,
      message: '任务描述不能超过100个字符',
      trigger: ['input', 'blur'],
    }
  ],
  cronExpression: [
    {
      required: true,
      message: '任务执行表达式不能为空',
      trigger: ['input', 'blur'],
    },
  ],
  taskType: [
    {
      required: true,
      message: '任务执行类型不能为空',
      trigger: ['change', 'blur'],
    },
  ],
  executionType: [
    {
      required: true,
      message: '任务执行类型不能为空',
      trigger: ['change', 'blur'],
    },
  ],
}


// 保存基本信息；返回是否保存成功（执行前自动保存依赖返回值）
const update = async () => {
  if (!isFormDirty.value) {
    return true;
  }
  try {
    await planFormRef.value?.validate();
  } catch {
    return false;
  }
  saving.value = true;
  try {
    planForm.value.params = plan.value.params;
    planForm.value.webhookIds = buildWebhookIds();
    const result = await updatePlan(planForm.value);
    if (result.data) {
      message.success({
        content: '保存成功',
        duration: 1
      })
      await reloadPlan();
      resetFormFromPlan();
      await reloadSelectScenes();
      return true;
    }
    message.error({
      content: result.msg || '保存失败',
      duration: 1
    })
    return false;
  } finally {
    saving.value = false;
  }
}

// 刷新：有未保存修改时先确认
const refresh = async () => {
  confirmIfDirty(isFormDirty.value, async () => {
    await reloadPlan();
    resetFormFromPlan();
    await reloadSelectScenes();
  }, modal, '刷新将丢弃当前未保存的修改，确定继续吗？');
}

// 执行
const execution = async () => {
  if (executing.value) return;

  // 有未保存修改时先保存，确保按页面当前配置执行
  if (isFormDirty.value) {
    const saved = await update();
    if (!saved) {
      message.warning({
        content: '有未保存的修改且校验未通过，请修正后再执行',
        duration: 2
      })
      return;
    }
  }

  // 判断场景是否为空，为空的时候，不允许执行
  if (!plan.value.params || JSON.parse(plan.value.params).length <= 0) {
    message.warning({
      content: '请先添加场景',
      duration: 1
    })
    return;
  }

  // 防重复执行：检查是否已有执行中的报告
  const savedReportId = sessionStorage.getItem('planExecution_' + plan.value.id);
  if (savedReportId) {
    try {
      const reportRes = await getReportDetail(Number(savedReportId));
      if (reportRes.data && reportRes.data.status === 0) {
        // 还在执行中，直接 reopen 抽屉，不创建新执行
        openExecutionPanel(Number(savedReportId));
        message.info({
          content: '已有执行中的任务，继续查看进度',
          duration: 2
        });
        return;
      }
      // 已完成，清理标记
      sessionStorage.removeItem('planExecution_' + plan.value.id);
    } catch (e) {
      sessionStorage.removeItem('planExecution_' + plan.value.id);
    }
  }

  executing.value = true;
  try {
    const result = await executionTask(plan.value.id);
    if (result.data) {
      const reportId = result.data;
      // 写入 sessionStorage，刷新后可恢复
      sessionStorage.setItem('planExecution_' + plan.value.id, String(reportId));
      // 页面内打开执行面板，实时查看执行进度
      openExecutionPanel(reportId);
      message.success({
        content: '已开始执行',
        duration: 2
      })
    }
  } finally {
    executing.value = false;
  }
}

// 计划配置
const editPlanConfig = () => {
  planRunningConfigVisible.value = true;
  updatePlanRunningConfigFormRef.value?.clearValidate?.();
  updatePlanRunningConfigForm.value = JSON.parse(plan.value.planRunningSetting as string);
}

// 返回 false 阻止弹窗关闭
const handlePlanConfigBeforeOk = async () => {
  try {
    await updatePlanRunningConfigFormRef.value?.validate();
  } catch {
    message.error({ content: '检验失败', duration: 1 });
    return false;
  }
  const result = await updatePlanRunningConfig(plan.value.id, JSON.stringify(updatePlanRunningConfigForm.value));
  if (result.data === true) {
    message.success({ content: '保存成功', duration: 1 });
    // 只同步本地运行配置字符串，避免整页 reload 冲掉未保存的表单修改
    plan.value.planRunningSetting = JSON.stringify(updatePlanRunningConfigForm.value);
    return true;
  }
  message.error({ content: '保存失败', duration: 1 });
  return false;
}

const handlePlanConfigWrapper = async () => {
  const ok = await handlePlanConfigBeforeOk();
  if (ok !== false) {
    planRunningConfigVisible.value = false;
  }
}

// 编辑计划运行配置表单 提交检验规则
// 嵌套规则与 FormItem 的点号 name 对应（antd 按路径取值）
const updatePlanRunningConfigFormRules = {
  sceneBrowserConfig: {
    browserType: [
      { required: true, message: '请选择浏览器类型', trigger: ['change', 'blur'] },
    ],
    runningType: [
      { required: true, message: '请选择运行类型', trigger: ['change', 'blur'] },
    ],
    windowMode: [
      { required: true, message: '请选择窗口模式', trigger: ['change', 'blur'] },
    ],
    windowSize: [
      {
        required: true,
        // antdv-next 要求自定义校验返回 Promise，不能用 Error/true 返回值风格
        validator: async (_rule: any, value: string) => {
          if (updatePlanRunningConfigForm.value.sceneBrowserConfig?.windowMode === 'MAXIMIZE') {
            return;
          }
          if (!value || value.trim() === '') {
            throw new Error('请输入尺寸');
          }
          if (!/^(?!0)\d{1,4}x(?!0)\d{1,4}$/.test(value)) {
            throw new Error('请输入合法的屏幕尺寸');
          }
        },
        trigger: ['input', 'blur'],
      }
    ],
  },
  setting: {
    timeout: [
      { required: true, message: '请输入超时时间', trigger: ['input', 'blur'] },
    ],
    preExecuteWaitingTime: [
      { required: true, message: '请输入执行前等待时间', trigger: ['input', 'blur'] },
    ],
    waitingTimeAfterExecution: [
      { required: true, message: '请输入执行后等待时间', trigger: ['input', 'blur'] },
    ],
    screenshotConfiguration: [
      { required: true, message: '请选择截图策略', trigger: ['change', 'blur'] },
    ],
    errorHandlingStrategy: [
      { required: true, message: '请选择异常处理策略', trigger: ['change', 'blur'] },
    ],
  },
};

</script>

<style scoped>

.container {
  display: flex;
  flex-direction: column;
  height: var(--page-container-height, calc(100vh - 60px));
}

.plan-header-card {
  flex-shrink: 0;
}

.plan-header-title {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.plan-name {
  font-size: 16px;
  font-weight: 600;
  color: #1d2129;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 40vw;
}

.plan-header-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
  font-size: 13px;
  color: #4e5969;
}

.meta-label {
  margin-right: 4px;
  color: #86909c;
}

.plan-body {
  flex: 1;
  min-height: 0;
  margin-top: 12px;
}

.plan-detail-config-card,
.plan-detail-scene-card {
  height: 100%;
  display: flex;
  flex-direction: column;
}

.plan-detail-config-card :deep(.ant-card-body),
.plan-detail-scene-card :deep(.ant-card-body) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.scene-table-wrap {
  flex: 1;
  min-height: 0;
}

.execution-running {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  color: #2080f0;
  font-size: 14px;
}

.execution-complete {
  padding: 10px 0;
}

.scene-item {
  transition: all 0.3s;
}

.scene-item:hover {
  border-color: var(--ant-color-primary);
}

.step-item {
  transition: background-color 0.2s;
}

.step-item:hover {
  background-color: #f2f3f5;
}

.spin-icon {
  animation: plan-spin 1s linear infinite;
}

@keyframes plan-spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

</style>
