<template>
  <div class="container" style="height: 100%">
    <Breadcrumb
        :items="['menu.plan', 'menu.plan.planDetail']"
    />
    <n-space vertical :size="16" style="width: 100%">
      <n-card>
        <template #header>
          <n-space align="center">
            <n-button quaternary @click="router.back()">
              <template #icon>
                <n-icon :component="ArrowUndoOutline"/>
              </template>
              返回
            </n-button>
            <n-icon :component="PersonOutline" style="color: #3cc071"/>
            创建者：
            <n-avatar :size="32" round>
              <img
                  alt="avatar"
                  src="https://p1-arco.byteimg.com/tos-cn-i-uwbnlip3yd/3ee5f13fb09879ecb5185e440cef6eb9.png~tplv-uwbnlip3yd-webp.webp"
              />
            </n-avatar>
            「{{ plan.createUserId }}」
            任务名称：[{{ plan.planName }}]
            <n-tag :type="plan.planCategory === PlanCategory.API ? 'info' : 'success'" size="small">{{ PlanCategoryDesc[plan.planCategory || PlanCategory.UI] }}</n-tag>
            <n-icon :component="CalendarClearOutline" style="color: #0960bd"/>
            创建时间：【{{ plan.createdAt }}】
            更新时间：【{{ plan.updatedAt }}】
          </n-space>
        </template>
        <template #header-extra>
          <n-space align="center">
            <n-button v-permission="'auto:plan:update'" v-if="plan.planCategory !== PlanCategory.API" type="primary" @click="editPlanConfig()">
              <template #icon>
                <n-icon :component="SettingsOutline"/>
              </template>
              任务配置
            </n-button>
            <n-button type="primary" @click="refresh()">
              <template #icon>
                <n-icon :component="RefreshOutline"/>
              </template>
              刷新
            </n-button>
            <n-button v-permission="'auto:plan:execute'" type="primary" secondary @click="execution()">
              执行
            </n-button>
          </n-space>
        </template>
      </n-card>
    </n-space>
    <n-grid cols="1 l:3" responsive="screen" :x-gap="12" style="margin-top: 12px; height: calc(100% - 120px); min-height: 0;">
      <n-grid-item style="height: 100%; min-height: 0;">
        <n-card title="任务配置" style="height: 100%; display: flex; flex-direction: column;">
          <template #header-extra>
            <n-button v-permission="'auto:plan:update'" type="primary" @click="update()">保存</n-button>
          </template>
          <n-form ref="planFormRef" :model="planForm" label-placement="top" :rules="rules" style="overflow-y: auto;">
            <n-form-item path="planName" label="任务名称">
              <n-input v-model:value="planForm.planName"/>
            </n-form-item>
            <n-form-item path="description" label="任务描述">
              <n-input v-model:value="planForm.description" type="textarea"/>
            </n-form-item>
            <n-form-item path="taskType" label="任务类型">
              <n-radio-group v-model:value="planForm.taskType">
                <n-radio value="NORMAL">普通任务</n-radio>
                <n-radio value="TIMING">定时任务</n-radio>
              </n-radio-group>
            </n-form-item>
            <n-form-item v-if="planForm.taskType === TaskType.TIMING" path="cronExpression" label="参数">
              <CronConfig v-model="planForm.cronExpression"/>
            </n-form-item>
            <n-form-item path="executionType" label="执行类型">
              <n-radio-group v-model:value="planForm.executionType">
                <n-radio value="ORDER">顺序执行</n-radio>
                <n-radio value="PARALLEL">并发执行</n-radio>
              </n-radio-group>
            </n-form-item>
            <n-form-item v-if="plan.planCategory !== PlanCategory.API" path="sceneStatusExtract" label="场景状态提取">
              <n-tree-select
                  :options="sceneTreeOptions"
                  key-field="id"
                  label-field="name"
                  children-field="children"
                  placeholder="请选择需要状态的场景"
                  style="width: 300px"
                  v-model:value="planForm.sceneStatusExtract"
                  clearable
                  :node-props="treeNodeProps"
              />
            </n-form-item>
            <n-form-item path="webhookEnabled" label="执行后通知">
              <n-switch
                  v-model:value="planForm.webhookEnabled"
                  :checked-value="1"
                  :unchecked-value="0"
              >
                <template #checked>开启</template>
                <template #unchecked>关闭</template>
              </n-switch>
            </n-form-item>
            <n-form-item
                v-if="planForm.webhookEnabled === 1"
                path="webhookIds"
                label="通知配置"
            >
              <n-select
                  v-model:value="webhookIdsArray"
                  placeholder="请选择要通知的 Webhook 配置（多选）"
                  multiple
                  clearable
                  :max-tag-count="3"
                  :options="webhookSelectOptions"
              />
            </n-form-item>
          </n-form>
        </n-card>
      </n-grid-item>
      <n-grid-item span="2" style="height: 100%; min-height: 0;">
        <n-card style="height: 100%; display: flex; flex-direction: column;">
          <template #header>
            <n-button v-permission="'auto:plan:update'" type="primary" @click="openAddScene()">
              添加场景
              <template #icon>
                <n-icon :component="AddOutline"/>
              </template>
            </n-button>
          </template>
          <n-data-table
              row-key="id"
              ref="sceneTableRef"
              :columns="sceneColumns"
              :data="selectedSceneList"
              :flex-height="true"
              style="height: 100%"
              :pagination="false"
          />
        </n-card>
      </n-grid-item>
    </n-grid>
    <n-modal :show="addSceneVisible" preset="dialog" title="添加场景" style="width: 1000px"
             positive-text="确定" negative-text="取消"
             @positive-click="handleAddSceneOk"
             @negative-click="addSceneVisible = false"
             @update:show="(v: boolean) => { if (!v) addSceneVisible = false; }">
      <n-data-table row-key="id" :columns="addSceneColumns" :data="sceneList"
                    v-model:checked-row-keys="selectedKeys"
                    :max-height="480"/>
    </n-modal>


    <!--    计划运行配置-->
    <n-modal v-model:show="planRunningConfigVisible" preset="dialog" title="任务运行配置"
             style="width: 700px"
             positive-text="确定" negative-text="取消"
             @positive-click="handlePlanConfigBeforeOk">
      <n-form
          label-placement="left"
          ref="updatePlanRunningConfigFormRef" :model="updatePlanRunningConfigForm"
          :rules="updatePlanRunningConfigFormRules"
          label-width="120"
      >
        <n-tabs default-value="run">
          <n-tab-pane name="run" tab="运行配置">
            <n-form-item path="sceneBrowserConfig.browserType" label="浏览器类型" required>
              <n-select v-model:value="updatePlanRunningConfigForm.sceneBrowserConfig.browserType" :options="browserTypeOptions"/>
            </n-form-item>
            <n-form-item path="sceneBrowserConfig.runningType" label="运行模式" required>
              <n-select v-model:value="updatePlanRunningConfigForm.sceneBrowserConfig.runningType" :options="runningTypeOptions"/>
            </n-form-item>
            <n-form-item path="sceneBrowserConfig.windowMode" label="窗口模式" required>
              <n-select v-model:value="updatePlanRunningConfigForm.sceneBrowserConfig.windowMode" :options="windowModeOptions"/>
            </n-form-item>
            <n-form-item path="sceneBrowserConfig.deviceType" label="设备类型" required>
              <n-select v-model:value="updatePlanRunningConfigForm.sceneBrowserConfig.deviceType" :options="deviceTypeOptions"/>
            </n-form-item>

            <n-form-item v-if="updatePlanRunningConfigForm.sceneBrowserConfig.windowMode === 'CUSTOMSIZE'"
                         path="sceneBrowserConfig.windowSize" label="窗口大小"
                         required>
              <n-input v-model:value="updatePlanRunningConfigForm.sceneBrowserConfig.windowSize"/>
            </n-form-item>
          </n-tab-pane>
          <n-tab-pane name="step" tab="步骤通用配置">
            <n-form-item path="setting.timeout" label="超时时间" required>
              <n-input-number :precision="0" :min="0"
                              v-model:value="updatePlanRunningConfigForm.setting.timeout">
                <template #suffix>
                  秒
                </template>
              </n-input-number>
            </n-form-item>
            <n-form-item path="setting.preExecuteWaitingTime" label="执行前等待时间" required>
              <n-input-number :precision="0" :min="0"
                              v-model:value="updatePlanRunningConfigForm.setting.preExecuteWaitingTime">
                <template #suffix>
                  秒
                </template>
              </n-input-number>
            </n-form-item>
            <n-form-item path="setting.waitingTimeAfterExecution" label="执行后等待时间" required>
              <n-input-number :precision="0" :min="0"
                              v-model:value="updatePlanRunningConfigForm.setting.waitingTimeAfterExecution">
                <template #suffix>
                  秒
                </template>
              </n-input-number>
            </n-form-item>
            <n-form-item path="setting.screenshotConfiguration" label="截图策略" required>
              <n-select v-model:value="updatePlanRunningConfigForm.setting.screenshotConfiguration" :options="screenshotOptions"/>
            </n-form-item>
            <n-form-item path="setting.errorHandlingStrategy" label="错误处理策略" required>
              <n-select v-model:value="updatePlanRunningConfigForm.setting.errorHandlingStrategy" :options="errorHandlingOptions"/>
            </n-form-item>
          </n-tab-pane>
        </n-tabs>
      </n-form>
    </n-modal>

    <!-- 执行面板 -->
    <n-drawer
        :width="600"
        v-model:show="executionPanelVisible"
        :mask-closable="false"
    >
      <n-drawer-content closable
          :title="executionReport.status === 1 ? (executionSummary.failure > 0 ? `执行完成（${executionSummary.failure} 个步骤失败）` : '执行完成') : '执行中'"
      >
        <div v-if="executionReport.status === 0" class="execution-running">
          <n-spin size="small"/>
          <span style="margin-left: 8px">任务执行中...</span>
        </div>
        <div v-else-if="executionReport.status === 1" class="execution-complete">
          <!-- 完成态按步骤结果分三支：全过/有失败/全部失败，绝不把失败渲染成成功 -->
          <n-result v-if="executionSummary.verdict === 'success'" status="success" title="执行完成，全部通过">
            <template #footer>
              <n-button type="primary" @click="viewReportDetail">查看完整报告</n-button>
            </template>
          </n-result>
          <n-result v-else-if="executionSummary.verdict === 'warning'" status="warning" :title="`执行完成，${executionSummary.failure} 个步骤失败`">
            <template #description>
              通过 {{ executionSummary.success }} / 失败 {{ executionSummary.failure }} / 跳过 {{ executionSummary.skipped }}，共 {{ executionSummary.total }} 步
            </template>
            <template #footer>
              <n-button type="primary" @click="viewReportDetail">查看失败详情</n-button>
            </template>
          </n-result>
          <n-result v-else status="error" :title="`执行完成，全部 ${executionSummary.failure} 个步骤失败`">
            <template #footer>
              <n-button type="primary" @click="viewReportDetail">查看失败详情</n-button>
            </template>
          </n-result>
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
              <n-icon :component="CodeSlashOutline"/>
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
                  <n-icon v-if="getStepRunStatus(step, sceneIndex, stepIndex) === 'SUCCESS'"
                          :component="CheckmarkCircleOutline" style="color: #18a058"/>
                  <n-icon v-else-if="getStepRunStatus(step, sceneIndex, stepIndex) === 'FAILURE'"
                          :component="CloseCircleOutline" style="color: #d03050"/>
                  <n-icon v-else-if="getStepRunStatus(step, sceneIndex, stepIndex) === 'SKIPPED'"
                          :component="RemoveCircleOutline" style="color: #86909c"/>
                  <n-icon v-else-if="getStepRunStatus(step, sceneIndex, stepIndex) === 'RUNNING'"
                          :component="SyncOutline" style="color: #2080f0" class="spin-icon"/>
                  <n-icon v-else :component="TimeOutline" style="color: #c9cdd4"/>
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
      </n-drawer-content>
    </n-drawer>
  </div>

</template>

<script lang="ts">
  // 组件名需与路由 name 一致，供页签 keep-alive :include 匹配缓存
  export default { name: 'PlanDetail' };
</script>

<script lang="ts" setup>

import {computed, h, nextTick, onBeforeUnmount, onMounted, ref, watch} from "vue";
import {useRoute, useRouter} from "vue-router";
import {
  AddOutline,
  ArrowUndoOutline,
  CalendarClearOutline,
  CheckmarkCircleOutline,
  CloseCircleOutline,
  CodeSlashOutline,
  PersonOutline,
  RefreshOutline,
  RemoveCircleOutline,
  SettingsOutline,
  SyncOutline,
  TimeOutline,
} from '@vicons/ionicons5';
import {NButton, NSpace} from 'naive-ui';
import type {DataTableColumns, FormInst} from 'naive-ui';
import Sortable from 'sortablejs';
import {getPlanById, updatePlan, updatePlanRunningConfig} from "@/api/MyApi/plan";
import {listPlanWebhooks} from "@/api/MyApi/planWebhook";
import {Plan} from "@/types/domain/Plan";
import {SceneVO} from "@/types/vo/SceneVO";
import {getAllSceneList, getSceneListByIds, updateSceneSetting} from "@/api/MyApi/scene";
import {Message} from "@/ui/compat/message";
import {executionTask} from "@/api/MyApi/task";
import {getReportDetail} from "@/api/MyApi/report";
import CronConfig from "@/views/plan/components/CronConfig.vue";
import {StepExecutionType} from "@/types/enum/StepExecutionType";
import {TaskType} from "@/types/enum/task/TaskType";
import {PlanCategory, PlanCategoryDesc} from "@/types/enum/plan/PlanCategory";
import {useProjectStore} from "@/store";
import {SceneSetting} from "@/types/domain/SceneSetting";


const planRunningConfigVisible = ref(false);
const updatePlanRunningConfigForm = ref<any>({setting: {}, sceneBrowserConfig: {}});
const updatePlanRunningConfigFormRef = ref<FormInst | null>(null)

const sceneTreeData = ref([]);
const sceneTableRef = ref<any>(null);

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

// 树选择仅叶子可选（文件夹不可选）；icon 按节点类型渲染
const sceneTreeOptions = computed(() => sceneTreeData.value as any[]);
const treeNodeProps = ({ option }: { option: any }) => ({
  'data-scene-type': option.sceneType,
});

const projectStore = useProjectStore();
const selectedKeys = ref<number[]>([]);
const planFormRef = ref<FormInst | null>(null);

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

const addSceneColumns: DataTableColumns<any> = [
  { title: '场景名称', key: 'name' },
  { title: '场景描述', key: 'description' },
  { title: '目录', key: 'parentFolder' },
];

const sceneColumns: DataTableColumns<any> = [
  { title: '场景名称', key: 'name', minWidth: 160 },
  { title: '场景描述', key: 'description' },
  { title: '创建时间', key: 'createAt' },
  {
    title: '操作', key: 'options', width: 180,
    render(row) {
      return h(NSpace, { size: 8 }, {
        default: () => [
          h(NButton, { size: 'small', type: 'primary', onClick: () => handleEditScene(row) }, { default: () => '编辑' }),
          h(NButton, { size: 'small', type: 'error', secondary: true, onClick: () => handleRemoveScene(row) }, { default: () => '移除' }),
        ],
      });
    },
  },
];

// naive 表格无内置拖拽，用 sortablejs 挂在表体上做行排序
let sceneSortable: Sortable | null = null;
const initSceneSortable = async () => {
  await nextTick();
  const tableEl = sceneTableRef.value?.$el as HTMLElement | undefined;
  const tbody = tableEl?.querySelector('.n-data-table-tbody');
  if (!tbody) return;
  if (sceneSortable) {
    sceneSortable.destroy();
    sceneSortable = null;
  }
  if (!selectedSceneList.value.length) return;
  sceneSortable = Sortable.create(tbody as HTMLElement, {
    animation: 150,
    handle: '.n-data-table-tr',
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
      Message.success({ content: '更新成功', duration: 1000 });
      await reloadSelectScenes();
    } else {
      Message.error({ content: result.msg, duration: 1000 });
    }
  }
};

watch(() => selectedSceneList.value.length, () => {
  initSceneSortable();
});

const reloadSceneTree = async () => {
  const projectId = projectStore.getProjectId;
  const category = plan.value.planCategory || PlanCategory.UI;
  const result = await getAllSceneList(projectId, category);
  sceneTreeData.value = result.data;
}
const reloadPlan = async () => {
  // 获取计划id
  if (!route.params.planId) {
    router.back();
  }
  // 获取计划详情
  const result = await getPlanById(route.params.planId);
  plan.value = result.data;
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

// naive select options 形态（禁用项转 disabled）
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
 * 解析计划的 webhookIds 字符串为数组
 */
const parseWebhookIds = (webhookIds?: string) => {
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
 */
const buildWebhookIds = () => {
  if (!webhookIdsArray.value || webhookIdsArray.value.length === 0) {
    return undefined;
  }
  return webhookIdsArray.value.join(',');
};
onMounted(async () => {
  await reloadPlan();
  await reloadSceneTree();
  await loadWebhookOptions();
  // 拷贝一份计划数据
  planForm.value = {...plan.value};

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
  // 清空所有的selectedKeys,重新根据plan的parms赋值
  selectedKeys.value = JSON.parse(plan.value.params);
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
    Message.warning({
      content: '所选场景类型与计划类型不一致',
      duration: 1000
    });
    return false;
  }

  // 更新plan数据
  plan.value.params = JSON.stringify(selectedKeys.value);
  const result = await updatePlan(plan.value);
  if (result.data) {
    Message.success({
      content: '更新成功',
      duration: 1000
    })
    await reloadSelectScenes();
    return true;
  }
  Message.error({
    content: result.msg,
    duration: 1000
  })
  return false;
}

const handleEditScene = (record: SceneVO) => {
  router.push({
    name: record.sceneCategory === 'API' ? 'ApiSceneList' : 'UiSceneList',
    query: {
      selectSceneId: record.id
    }
  })
}

const handleRemoveScene = async (record: SceneVO) => {
  if (plan.value.params && JSON.parse(plan.value.params as string).includes(record.id)) {
    plan.value.params = JSON.stringify(JSON.parse(plan.value.params as string).filter((id: number) => id !== record.id));
  }
  const result = await updatePlan(plan.value);
  if (result.data) {
    Message.success({
      content: '更新成功',
      duration: 1000
    })
  } else {
    Message.error({
      content: result.msg,
      duration: 1000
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


// 更新计划信息
const update = async () => {
  try {
    await planFormRef.value?.validate();
  } catch {
    return;
  }
  planForm.value.params = plan.value.params;
  planForm.value.webhookIds = buildWebhookIds();
  const result = await updatePlan(planForm.value);
  if (result.data) {
    Message.success({
      content: '更新成功',
      duration: 1000
    })
    await reloadPlan();
    // 更新一遍计划表单的数据
    planForm.value = {...plan.value};
    await reloadSelectScenes();
  } else {
    Message.error({
      content: result.msg,
      duration: 1000
    })
  }
}

// 刷新
const refresh = async () => {
  await reloadPlan();
  planForm.value = {...plan.value};
  await reloadSelectScenes();
}

// 执行
const execution = async () => {
  // 判断场景是否为空，为空的时候，不允许执行
  if (!JSON.parse(plan.value.params) || JSON.parse(plan.value.params).length <= 0) {
    Message.warning({
      content: '请先添加场景',
      duration: 1000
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
        Message.info({
          content: '已有执行中的任务，继续查看进度',
          duration: 2000
        });
        return;
      }
      // 已完成，清理标记
      sessionStorage.removeItem('planExecution_' + plan.value.id);
    } catch (e) {
      sessionStorage.removeItem('planExecution_' + plan.value.id);
    }
  }

  const result = await executionTask(plan.value.id);
  if (result.data) {
    const reportId = result.data;
    // 写入 sessionStorage，刷新后可恢复
    sessionStorage.setItem('planExecution_' + plan.value.id, String(reportId));
    // 页面内打开执行面板，实时查看执行进度
    openExecutionPanel(reportId);
    Message.success({
      content: '已开始执行',
      duration: 2000
    })
  }
}

// 计划配置
const editPlanConfig = () => {
  planRunningConfigVisible.value = true;
  updatePlanRunningConfigFormRef.value?.restoreValidation?.();
  updatePlanRunningConfigForm.value = JSON.parse(plan.value.planRunningSetting as string);
}

// 返回 false 阻止弹窗关闭
const handlePlanConfigBeforeOk = async () => {
  try {
    await updatePlanRunningConfigFormRef.value?.validate();
  } catch {
    Message.error({ content: '检验失败', duration: 1000 });
    return false;
  }
  const result = await updatePlanRunningConfig(plan.value.id, JSON.stringify(updatePlanRunningConfigForm.value));
  if (result.data === true) {
    Message.success({ content: '保存成功', duration: 1000 });
    // 重置当前计划
    await reloadPlan();
    return true;
  }
  Message.error({ content: '保存失败', duration: 1000 });
  return false;
}

// 编辑计划运行配置表单 提交检验规则
const updatePlanRunningConfigFormRules = {
  'sceneBrowserConfig.browserType': [
    { required: true, message: '请选择浏览器类型', trigger: ['change', 'blur'] },
  ],
  'sceneBrowserConfig.runningType': [
    { required: true, message: '请选择运行类型', trigger: ['change', 'blur'] },
  ],
  'sceneBrowserConfig.windowMode': [
    { required: true, message: '请选择窗口模式', trigger: ['change', 'blur'] },
  ],
  'sceneBrowserConfig.windowSize': [
    {
      required: true,
      validator: (_rule: any, value: string) => {
        if (updatePlanRunningConfigForm.value.sceneBrowserConfig?.windowMode === 'MAXIMIZE') {
          return true;
        }
        if (!value || value.trim() === '') {
          return new Error('请输入尺寸');
        }
        if (!/^(?!0)\d{1,4}x(?!0)\d{1,4}$/.test(value)) {
          return new Error('请输入合法的屏幕尺寸');
        }
        return true;
      },
      trigger: ['input', 'blur'],
    }
  ],
  'setting.timeout': [
    { required: true, message: '请输入超时时间', trigger: ['input', 'blur'] },
  ],
  'setting.preExecuteWaitingTime': [
    { required: true, message: '请输入执行前等待时间', trigger: ['input', 'blur'] },
  ],
  'setting.waitingTimeAfterExecution': [
    { required: true, message: '请输入执行后等待时间', trigger: ['input', 'blur'] },
  ],
  'setting.screenshotConfiguration': [
    { required: true, message: '请选择截图策略', trigger: ['change', 'blur'] },
  ],
  'setting.errorHandlingStrategy': [
    { required: true, message: '请选择异常处理策略', trigger: ['change', 'blur'] },
  ],
};

</script>

<style scoped>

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
  border-color: #18a058;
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
