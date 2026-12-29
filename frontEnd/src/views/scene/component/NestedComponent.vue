<template>
  <div>
    <div style="padding: 10px;width: 100%">
      <Tree
            ref="treeRef"
            style="width: 100%"
            block-node
            :tree-data="displayList"
            :draggable="hasPendingAiTemp ? false : (draftMode ? !props.isDebugging : (hasStepUpdatePermission && !props.isDebugging))"
            :checkable="draftMode ? false : (hasStepUpdatePermission || hasStepDeletePermission)"
            :check-strictly="false"
            v-model:checked-keys="checkTreeNodes"
            :selected-keys="emptyTreeSelectedKeys"
            @dragstart="onNodeDragStart"
            @drop="onDrop"
            :fieldNames="{
            key: 'id',
            title: 'stepName',
            children: 'children',
            // disabled:'isDisable',
          }"
            @select="editStep"
        >
          <template #titleRender="el">
            <Card :style="{
                      width: '100%',
                      boxSizing: 'border-box',
                      margin: '0',
                      border: el.aiTemp ? '1px dashed #722ed1' : undefined,
                      backgroundColor: el.aiTemp ? 'rgba(114, 87, 247, 0.04)' : (el.isDisable === 1 ? 'rgba(0, 0, 0, 0.1)' : '')
                    }"
                    :class="{
                        'active': currentStep && currentStep.id === el.id,
                        'step-debug-success': getStepDebugStatus(el.id) === 'SUCCESS',
                        'step-debug-failure': draftMode ? (getStepDebugStatus(el.id) === 'FAILURE' || (stepDebugList.length === 0 && failedStepIds?.includes(Number(el.id)))) : getStepDebugStatus(el.id) === 'FAILURE',
                        'step-debug-skipped': getStepDebugStatus(el.id) === 'SKIPPED',
                        'drop-zone-before': containerDropState?.id === el.id && containerDropState.zone === 'before',
                        'drop-zone-inside': containerDropState?.id === el.id && containerDropState.zone === 'inside',
                        'drop-zone-after': containerDropState?.id === el.id && containerDropState.zone === 'after'
                    }"
                    @dragenter="onRowDragEnter(el, $event)"
                    @dragover="onRowDragOver(el, $event)"
                    @dragleave="onRowDragLeave(el, $event)"
                    @drop="onRowDrop(el, $event)"
            >
              <div style="display: flex;align-items: center;gap: 8px;width: 100%;">
                <!-- 序号 -->
                <div style="flex-shrink: 0; width: 32px;">
                  <Badge :count="el.orderIndex"/>
                </div>
                <!-- 中间内容区域 -->
                <div style="display: flex;align-items: center;gap: 8px;flex: 1;min-width: 0;">
                  <Avatar shape="square" :style="{ marginRight: '8px', backgroundColor: '#165DFF' }"
                            :size="28">
                    <icon-code-sandbox/>
                  </Avatar>
                  <Tag color="cyan">
                    {{ getStepTypeChinese(el.stepType) }}
                  </Tag>
                  <!-- 文本区域：有概览时步骤名限宽，把弹性空间让给概览 -->
                  <TypographyText
                      :style="{
                        minWidth: 0,
                        overflow: 'hidden',
                        textOverflow: 'ellipsis',
                        whiteSpace: 'nowrap',
                        flex: stepOverviewMap.get(el.id)?.segments.length ? '0 1 auto' : '1',
                        maxWidth: stepOverviewMap.get(el.id)?.segments.length ? '45%' : 'none'
                      }">
                    {{ el.stepName }}
                  </TypographyText>
                  <!-- 概览信息：迷你 tag 标签 + 灰色值分段展示，窄面板时优先截断，hover 看全文 -->
                  <Tooltip v-if="stepOverviewMap.get(el.id)?.segments.length"
                             :title="stepOverviewMap.get(el.id)?.text">
                    <div class="step-overview">
                      <template v-for="(seg, i) in stepOverviewMap.get(el.id)?.segments" :key="i">
                        <Tag color="default" class="step-overview-label">{{ seg.label }}</Tag>
                        <span class="step-overview-value">{{ seg.value }}</span>
                      </template>
                    </div>
                  </Tooltip>
                  <Tag v-if="draftMode && failedStepIds?.includes(Number(el.id))" color="red" style="flex-shrink: 0;">回放失败</Tag>
                  <Tag v-if="el.aiTemp" color="purple" style="flex-shrink: 0;">{{ $t('scene.inline.tempTagShort') }}</Tag>
                  <Tag v-if="el.isDisable === 1" color="default" style="flex-shrink: 0;">{{ $t('scene.step.disabled') }}</Tag>
                  <!-- 本步提取的变量（数据流可见） -->
                  <Tooltip v-if="getStepExtractVars(el).length" :title="$t('scene.step.extractVars') + getStepExtractVars(el).map((v) => '${'+v+'}').join('  ')">
                    <Tag color="blue" style="flex-shrink: 0;">
                      <template #icon><icon-export/></template>
                      {{ getStepExtractVars(el).length }}
                    </Tag>
                  </Tooltip>
                </div>
                <!--  调试状态与结果查看 -->
                <div
                    v-if="!el.aiTemp && ((isDebugging && el.isDisable===0 && !isStepDebugFinished(el.id) && !isCurrentStepHasResult(el.id)) || (stepDebugList && stepDebugList.length > 0))"
                    style="flex-shrink: 0; display: flex; align-items: center; gap: 8px; margin-left: 8px;"
                >
                  <Spin size="small"
                          v-if="isDebugging && el.isDisable===0 && !isStepDebugFinished(el.id) && !isCurrentStepHasResult(el.id)"/>
                  <template v-if="stepDebugList && stepDebugList.length > 0">
                    <!-- 缩略图 -->
                    <ScreenshotImage
                        v-if="getDebugScreenShotByStepId(el.id)"
                        width="80"
                        height="30"
                        :file-id="getDebugScreenShotByStepId(el.id)"
                        :image-style="{border: '1px solid #e5e5e5', borderRadius: '2px'}"
                    />
                    <!-- 有调试状态时：状态图标 + 查看结果，整体可点击 -->
                    <Tooltip v-if="getStepDebugStatus(el.id)" :title="$t('scene.step.viewDebugResultTip')">
                      <div class="debug-result-trigger" @click.stop="checkCurrentDebugResult(el.id, el.stepType)">
                        <icon-check-circle-fill v-if="getStepDebugStatus(el.id) === 'SUCCESS'"
                                                class="debug-status-icon debug-status-success"/>
                        <icon-close-circle-fill v-if="getStepDebugStatus(el.id) === 'FAILURE'"
                                                class="debug-status-icon debug-status-failure"/>
                        <icon-minus-circle v-if="getStepDebugStatus(el.id) === 'SKIPPED'"
                                           class="debug-status-icon debug-status-skipped"/>
                        <span class="debug-result-text">{{ $t('scene.step.viewResult') }}</span>
                      </div>
                    </Tooltip>
                  </template>
                </div>
                <div v-if="!el.aiTemp">
                  <Dropdown :trigger="['click']" placement="bottomLeft"
                            :menu="{ items: buildAddStepMenuItems(el) }"
                            @menu-click="(info) => handleAddStepMenuClick(el, info)">
                    <Tooltip :title="mutationsLocked ? $t('scene.debug.lockedAdd') : $t('scene.workflow.addStep')">
                      <Button shape="circle" type="text" :disabled="mutationsLocked" @click.stop>
                        <icon-plus-circle style="font-size: 20px"/>
                      </Button>
                    </Tooltip>
                  </Dropdown>
                </div>
                <!-- 行内快捷操作：单步运行、启用/禁用、复制、删除 -->
                <div v-if="!el.aiTemp" style="display: flex; align-items: center; flex-shrink: 0;">
                  <!-- UI 场景：执行到此步骤（未调试从头跑并停在该步骤前；暂停中继续跑到该步骤前再停） -->
                  <Tooltip v-if="!props.isApiScene && !draftMode"
                             :title="isStepLocked(el.id) ? $t('scene.step.lockedTarget') : $t('scene.workflow.runUntil')">
                    <Button type="text" shape="circle" size="small"
                              :disabled="mutationsLocked || isStepLocked(el.id)"
                              @click.stop="emits('runUntilStep', el)">
                      <template #icon>
                        <icon-thunderbolt style="color: #ff7d00"/>
                      </template>
                    </Button>
                  </Tooltip>
                  <!-- API 场景顶级步骤：单步 / 从此处执行 -->
                  <Dropdown v-if="props.isApiScene && (el.parentId == null || el.parentId === 0)"
                            :trigger="['click']" placement="bottomLeft"
                            :menu="{ items: runStepMenuItems }"
                            @menu-click="(info) => handleRunStepMenuClick(el, info)">
                    <Tooltip :title="$t('scene.step.runSingleTooltip')">
                      <Button type="text" shape="circle" size="small" :disabled="isDebugging" @click.stop>
                        <template #icon>
                          <icon-play-circle style="color: #00b42a"/>
                        </template>
                      </Button>
                    </Tooltip>
                  </Dropdown>
                  <Tooltip v-if="!draftMode" :title="isStepLocked(el.id) ? $t('scene.step.lockedModifyExecuted') : (el.isDisable === 0 ? $t('scene.step.disableThis') : $t('scene.step.enableThis'))">
                    <Button type="text" shape="circle" size="small"
                              :disabled="isStepLocked(el.id)"
                              @click.stop="disableStep(el.id)">
                      <template #icon>
                        <icon-eye v-if="el.isDisable === 0"/>
                        <icon-eye-invisible v-else style="color: #c9cdd4"/>
                      </template>
                    </Button>
                  </Tooltip>
                  <Tooltip :title="mutationsLocked ? $t('scene.step.lockedCopy') : $t('scene.step.copyThis')">
                    <Button type="text" shape="circle" size="small"
                              :disabled="mutationsLocked"
                              @click.stop="copyStep(el.id)">
                      <template #icon>
                        <icon-copy/>
                      </template>
                    </Button>
                  </Tooltip>
                  <Tooltip :title="isStepLocked(el.id) ? $t('scene.workflow.lockedDelete') : $t('scene.step.deleteThis')">
                    <Button type="text" shape="circle" size="small" danger
                              :disabled="isStepLocked(el.id)"
                              @click.stop="deleteStep(el.id)">
                      <template #icon>
                        <icon-delete/>
                      </template>
                    </Button>
                  </Tooltip>
                </div>
              </div>
              <!-- AI 修复/补丁项内嵌条：每条建议、每个临时步骤项各自有独立的采纳与忽略 -->
              <AiStepInsightPanel
                  v-for="aiCard in inlinePanelCards(el)"
                  :key="aiCard.key + '@' + el.id"
                  :card="aiCard"
                  :is-temp-step="!!el.aiTemp"
                  :patch-item-key="el.aiTemp ? (el.aiItemKey || undefined) : undefined"
                  :group-count="countInsertedTempSteps(aiCard)"
                  :compact="true"
                  :is-paused-on-failure="props.debugStatus === '失败挂起'"
                  @adopt="(p) => emits('ai-adopt', p)"
                  @adopt-patch-item="(p) => emits('ai-adopt-patch-item', p)"
                  @dismiss-patch-item="(p) => emits('ai-dismiss-patch-item', p)"
                  @ignore="(c) => emits('ai-ignore', c)"
                  @open-bug="(c) => emits('ai-open-bug', c)"
                  @retry-step="(c) => emits('ai-retry-step', c)"
              />
            </Card>
          </template>
        </Tree>
    </div>
    <!--   步骤右侧编辑抽屉-->
    <StepDetailDraw
        :width="520"
        ref="stepDetailFormRef"
        v-model:visible="stepFormVisible"
        :title="draftMode ? getStepTypeChinese((currentStepDetail as any)?.stepType || '') : `${getStepTypeChinese(currentStepDetail.stepType)}${!hasStepUpdatePermission ? $t('scene.workflow.readonly') : (isCurrentStepLocked ? $t('scene.workflow.debugReadonly') : '')}`"
        :form-fields="currentOperationFormConfig"
        :form-data="currentStepDetail"
        :show-setting-tab="showSettingTab"
        :scene-environment-id="props.sceneEnvironmentId"
        :submit-disabled="draftMode ? false : (!hasStepUpdatePermission || isCurrentStepLocked || isCurrentAiTemp)"
        :disabled="draftMode ? false : (!hasStepUpdatePermission || isCurrentStepLocked || isCurrentAiTemp)"
        :hide-submit="isCurrentAiTemp"
        @cancel="emits('reloadStepInfo')"
        @submit="handleSubmit"
    >
      <template #aiPanel>
        <AiStepInsightPanel
            v-for="c in drawerAiCards"
            :key="c.key + '@drawer'"
            :card="c"
            :is-temp-step="isCurrentAiTemp"
            :patch-item-key="drawerPatchItemKey"
            :group-count="countInsertedTempSteps(c)"
            :compact="false"
            :is-paused-on-failure="props.debugStatus === '失败挂起'"
            @adopt="(p) => emits('ai-adopt', p)"
            @adopt-patch-item="(p) => emits('ai-adopt-patch-item', p)"
            @dismiss-patch-item="(p) => emits('ai-dismiss-patch-item', p)"
            @ignore="(c) => emits('ai-ignore', c)"
            @rollback="(c) => emits('ai-rollback', c)"
            @open-bug="(c) => emits('ai-open-bug', c)"
            @retry-step="(c) => emits('ai-retry-step', c)"
            @scope-change="(p) => emits('ai-scope-change', p)"
        />
      </template>
    </StepDetailDraw>

    <!--    步骤右侧调试结果抽屉-->
    <StepDebugResultDraw :visible="debugResultDrawerVisible" :step-result="currentStepDebugResult"
                         @update:visible="debugResultDrawerVisible = $event"/>

    <!--    API步骤调试结果抽屉-->
    <ApiStepDebugResult
        v-if="currentApiStepResult"
        :visible="apiStepDebugResultVisible"
        :step-result="currentApiStepResult"
        @update:visible="apiStepDebugResultVisible = $event"
    />
  </div>
</template>

<script setup lang="ts">
import {computed, nextTick, ref, toRaw, toRef, watch} from 'vue'
import {useI18n} from 'vue-i18n';
import {App, Avatar, Badge, Button, Card, Dropdown, Spin, Tag, Tooltip, Tree, TypographyText} from 'antdv-next';
import {
  addStep,
  copyStepById,
  deleteStepById,
  getStepDetail,
  updateDisableStatus,
  updateStep,
  updateStepSort
} from "@/api/MyApi/step";
import StepDebugResultDraw from "@/views/scene/component/StepDebugResultDraw.vue";
import ApiStepDebugResult from "@/views/scene/component/ApiStepDebugResult.vue";
import ScreenshotImage from "@/views/scene/component/ScreenshotImage.vue";
import StepDetailDraw from "@/views/scene/component/StepDetailDraw.vue";
import AiStepInsightPanel from "@/views/scene/component/AiStepInsightPanel.vue";
import {
  type AiInsightCard,
  type HealScope,
  buildAiPreviewTree,
  buildPatchLocatorViewCards,
  countInsertedTempSteps,
} from "@/views/scene/aiAssistModel";
import {collectSkippedDescendantIds} from "@/views/scene/component/skippedSteps";
import {StepType} from "@/types/dto/StepDetailDTO";
import {TestStep} from "@/types/domain/TestStep";
import {STEP_REGISTRY} from "@/schema/stepFormConfig/FormConfig";
import {StepVO} from "@/types/vo/StepVO";
import {getStepTypeChinese, isSpecifiedStepType} from "@/types/enum/StepType";
import {useProjectStore} from "@/store";
import usePermission from "@/hooks/permission";
import {normalizeStepDetail} from '@/utils/stepDetail';
import {useDebugStepLock} from "@/views/scene/component/useDebugStepLock";

interface IList {
  id: number
  stepType: string
  stepName: string
  description?: string
  parentId: number
  orderIndex: number
  projectId?: string
  scenarioId?: string
  elementId?: string
  customElementType?: string
  customElementValue?: string
  isDisable?: number
  isPassword?: boolean
  stepDetail?: any
  children: IList[]
}

interface Props {
  modelValue: IList[];
  // 是否debug状态
  isDebugging: boolean;
  // 步骤调试列表
  stepDebugList: any[];
  // 场景id
  sceneId: number;
  checkedKeys: number[];
  // 是否是API场景
  isApiScene?: boolean;
  // 场景关联的环境ID
  sceneEnvironmentId?: number;
  // 调试状态（未运行/运行中/暂停/失败挂起）
  debugStatus?: string;
  // 失败挂起的失败步骤id（该步骤在挂起期间允许修改）
  pausedFailureStepId?: number | null;
  // AI 草稿本地模式：所有增删改、排序、复制只更新本地数组并 emit update:modelValue，不调后端接口
  draftMode?: boolean;
  // 草稿模式下需要标红标识的回放失败步骤本地 id
  failedStepIds?: number[];
  // AI 诊断/修复内嵌建议（正式场景步骤列表传入；AI 草稿卡片不传）
  aiCards?: AiInsightCard[];
}

const treeRef = ref();

const projectStore = useProjectStore();
const permission = usePermission();
const { t } = useI18n();
const { message, modal } = App.useApp();

const hasStepCreatePermission = computed(() => permission.hasPermission('auto:step:create'));
const hasStepUpdatePermission = computed(() => permission.hasPermission('auto:step:update'));
const hasStepDeletePermission = computed(() => permission.hasPermission('auto:step:delete'));

// 当前操作的表单配置
const currentOperationFormConfig = ref();

// 当前步骤详情
const currentStepDetail = ref<StepType>({});

// 控制流步骤不需要设置/断言/关联提取标签页（仅 API 场景）
const showSettingTab = computed(() => {
  if (!props.isApiScene) return true;
  const controlStepTypes = ['FOR', 'WHILE', 'IF', 'WAIT'];
  return !controlStepTypes.includes(currentStepDetail.value?.stepType);
});

// 当前步骤的调试结果
const currentStepDebugResult = ref();

// 调试结果抽屉开关
const debugResultDrawerVisible = ref(false);

// API步骤调试结果抽屉开关
const apiStepDebugResultVisible = ref(false);

// 当前API步骤的调试结果
const currentApiStepResult = ref();

// 当前完整步骤信息
const currentStep = ref<TestStep>({} as TestStep);


const props = defineProps<Props>()

const stepList = ref([...props.modelValue]);
const stepDebugList = ref<any[]>([]);

interface Emits {
  (e: 'update:modelValue', value: IList[]): void

  (e: 'refreshSceneStepList'): void

  (e: 'addAdjacentStep', step: TestStep, stepType: string, isChildren: boolean, source?: 'new' | 'import')

  (e: 'reloadStepInfo'): void

  (e: 'update:checkedKeys', value: number[]): void

  (e: 'runFromStep', step: TestStep): void

  (e: 'runSingleStep', step: TestStep): void

  (e: 'runUntilStep', step: IList): void

  (e: 'ai-adopt', payload: {card: AiInsightCard; scope: HealScope; andRetry: boolean}): void
  (e: 'ai-adopt-patch-item', payload: {card: AiInsightCard; itemKey: string}): void
  (e: 'ai-dismiss-patch-item', payload: {card: AiInsightCard; itemKey: string}): void
  (e: 'ai-ignore', card: AiInsightCard): void
  (e: 'ai-rollback', card: AiInsightCard): void
  (e: 'ai-open-bug', card: AiInsightCard): void
  (e: 'ai-retry-step', card: AiInsightCard): void
  (e: 'ai-scope-change', payload: {key: string; scope: HealScope}): void
}

const emits = defineEmits<Emits>()

const runStepMenuItems = computed(() => [
  {key: 'runSingleStep', label: t('scene.step.runOnlyThis')},
  {key: 'runFromStep', label: t('scene.step.runFromThis')},
]);

const handleRunStepMenuClick = (el: any, {key}: { key: string }) => {
  if (key === 'runSingleStep') {
    emits('runSingleStep', el);
  } else if (key === 'runFromStep') {
    emits('runFromStep', el);
  }
};

const buildAddStepMenuItems = (el: any) => {
  const buildScopeItems = (scope: 'adj' | 'child') => {
    if (props.isApiScene) {
      return [
        {key: `${scope}:api_request`, label: t('scene.action.httpRequest'), children: [
          {key: `${scope}:api_request:new`, label: t('scene.action.newApi')},
          {key: `${scope}:api_request:import`, label: t('scene.action.importApiCase')},
        ]},
        {key: `${scope}:sql`, label: t('scene.action.sqlQuery'), children: [
          {key: `${scope}:sql:new`, label: t('scene.action.newSql')},
          {key: `${scope}:sql:import`, label: t('scene.action.importSql')},
        ]},
        {key: `${scope}:for`, label: t('scene.action.forLoop')},
        {key: `${scope}:while`, label: t('scene.action.whileLoop')},
        {key: `${scope}:if`, label: t('scene.action.if')},
        {key: `${scope}:wait`, label: t('scene.action.wait')},
        {key: `${scope}:script`, label: t('scene.action.script')},
      ];
    }
    return [
      {key: `${scope}:browser`, label: t('scene.action.browserOp'), children: [
        {key: `${scope}:open_page`, label: t('scene.action.openPage')},
        {key: `${scope}:close_page`, label: t('scene.action.closePage')},
        {key: `${scope}:switch_tab`, label: t('scene.action.switchTab')},
        {key: `${scope}:forward`, label: t('scene.action.forward')},
        {key: `${scope}:back`, label: t('scene.action.back')},
        {key: `${scope}:refresh`, label: t('scene.action.refresh')},
      ]},
      {key: `${scope}:mouse`, label: t('scene.action.mouseOp'), children: [
        {key: `${scope}:click`, label: t('scene.action.click')},
        {key: `${scope}:hover`, label: t('scene.action.hover')},
        {key: `${scope}:drag`, label: t('scene.action.drag')},
      ]},
      {key: `${scope}:loop`, label: t('scene.action.loop'), children: [
        {key: `${scope}:for`, label: t('scene.action.forLoop')},
        {key: `${scope}:while`, label: t('scene.action.whileLoop')},
      ]},
      {key: `${scope}:wait`, label: t('scene.action.wait')},
      {key: `${scope}:api_request`, label: t('scene.action.httpRequest'), children: [
        {key: `${scope}:api_request:new`, label: t('scene.action.newApi')},
        {key: `${scope}:api_request:import`, label: t('scene.action.importApiCase')},
      ]},
      {key: `${scope}:sql`, label: t('scene.action.sqlQuery'), children: [
        {key: `${scope}:sql:new`, label: t('scene.action.newSql')},
        {key: `${scope}:sql:import`, label: t('scene.action.importSql')},
      ]},
      {key: `${scope}:extract`, label: t('scene.action.extract')},
      {key: `${scope}:keyboard`, label: t('scene.action.keyboardOp')},
      {key: `${scope}:element_dom_operation`, label: t('scene.action.elementDom')},
      {key: `${scope}:file_upload`, label: t('scene.action.fileUpload')},
      {key: `${scope}:assert`, label: t('scene.action.assert')},
      {key: `${scope}:if`, label: t('scene.action.if')},
      {key: `${scope}:script`, label: t('scene.action.script')},
      {key: `${scope}:iframe`, label: t('scene.action.iframe')},
      {key: `${scope}:dialog`, label: t('scene.action.dialog')},
    ];
  };
  const isContainer = el.stepType === 'WHILE' || el.stepType === 'FOR' || el.stepType === 'IF';
  const items: any[] = [
    {
      key: 'adjacent',
      label: props.isApiScene ? t('scene.workflow.addAdjacent') : t('scene.workflow.addAdjacentOp'),
      children: buildScopeItems('adj'),
    },
  ];
  if (isContainer) {
    items.push({
      key: 'child',
      label: props.isApiScene ? t('scene.workflow.addChild') : t('scene.workflow.addChildOp'),
      children: buildScopeItems('child'),
    });
  }
  if (props.draftMode) {
    return items.slice(0, 1).map((group) => ({
      ...group,
      children: (group.children || []).filter((item: any) => item.key !== 'adj:api_request' && item.key !== 'adj:sql'),
    }));
  }
  return items;
};

const handleAddStepMenuClick = (el: any, info: { key: string }) => {
  const [scope, stepType, source] = String(info.key).split(':');
  if (!scope || !stepType) return;
  emits('addAdjacentStep', el, stepType, scope === 'child', source as 'new' | 'import' | undefined);
};

// ===== 调试期间的步骤编辑锁定 =====
const debugStatusRef = computed(() => props.debugStatus || '未运行')
const pausedFailureStepIdRef = computed(() => props.pausedFailureStepId ?? null)
const {mutationsLocked, isStepLocked} = useDebugStepLock({
  isDebugging: toRef(props, 'isDebugging'),
  debugStatus: debugStatusRef,
  stepDebugList: toRef(props, 'stepDebugList'),
  pausedFailureStepId: pausedFailureStepIdRef,
  isApiScene: toRef(props, 'isApiScene'),
})

// 当前抽屉中步骤是否被调试锁定（只读）
const isCurrentStepLocked = computed(() => {
  return currentStep.value?.id != null && isStepLocked(currentStep.value.id)
})

// 调试锁定时给树节点禁用复选框，批量操作天然排除锁定步骤
const decorateTreeLock = (nodes: any[]): any[] => {
  return (nodes || []).map((node: any) => ({
    ...node,
    disableCheckbox: isStepLocked(node.id),
    children: Array.isArray(node.children) ? decorateTreeLock(node.children) : node.children,
  }))
}

// ===== 步骤间变量数据流（可见性） =====
// 读取某步骤 API 提取规则里配置的变量名
const getStepExtractVars = (el: any): string[] => {
  try {
    const detail = normalizeStepDetail(el?.stepDetail);
    const list = detail?.apiConfig?.associationExtraction;
    if (!Array.isArray(list)) return [];
    return list
        .map((r: any) => r?.variableName)
        .filter((n: any) => n != null && String(n).trim() !== '');
  } catch (e) {
    return [];
  }
};

// ===== 步骤概览（列表同行展示的摘要信息） =====
const parseStepDetail = (el: any): any => {
  try {
    return normalizeStepDetail(el?.stepDetail);
  } catch (e) {
    return null;
  }
};

const truncateText = (text: any, max = 24): string => {
  const s = text == null ? '' : String(text);
  return s.length > max ? `${s.slice(0, max)}…` : s;
};

// 元素描述：优先元素名，其次「定位类型=定位值」；locatorSource 为空的历史数据按后端「库选优先」规则取值
const resolveElementDesc = (element: any): string => {
  if (!element) return '';
  const lib = element.locator;
  const custom = element.customLocator;
  const loc = element.locatorSource === 'CUSTOM'
      ? (custom?.locatorValue ? custom : lib)
      : (lib?.locatorValue ? lib : custom);
  if (!loc) return '';
  if (loc.elementName) return loc.elementName;
  return loc.locatorValue ? `${loc.locatorType || ''}=${loc.locatorValue}` : '';
};

const TAB_MODE_LABEL: Record<string, string> = {
  FIRST: '第一个', LAST: '上一个', NEXT: '下一个', END: '最后一个'
};

const CLOSE_MODE_LABEL: Record<string, string> = {
  CURRENT: '当前页面', FIRST: '第一个页面', LAST: '上一个页面',
  NEXT: '下一个页面', END: '最后一个页面', ALL: '所有页面'
};

const DIALOG_OP_LABEL: Record<string, string> = {
  ACCEPT: '接受', DISMISS: '取消', MESSAGE: '获取消息'
};

// 概览分段：label 用迷你 tag 展示，value 用灰色小字展示
interface OverviewSegment {
  label: string;
  value: string;
}

// 值非空才保留分段
const seg = (label: string, value: any): OverviewSegment[] => {
  const v = value == null ? '' : String(value).trim();
  return v ? [{label, value: v}] : [];
};

// 按步骤类型构建概览分段；无可展示信息（BACK/FORWARD/REFRESH 等）返回空数组
const buildStepOverviewSegments = (el: any): OverviewSegment[] => {
  const d = parseStepDetail(el);
  if (!d) return [];
  switch (el.stepType) {
    case 'OPEN_PAGE':
      return seg('地址', d.url);
    case 'CLICK':
    case 'HOVER':
      return seg('元素', resolveElementDesc(d.element));
    case 'KEYBOARD':
      return [
        ...seg('元素', resolveElementDesc(d.element)),
        ...(d.inputType === 'KEYBOARD' ? seg('按键', d.keyboardKey) : seg('输入', d.inputValue)),
      ];
    case 'DRAG': {
      const from = resolveElementDesc(d.dragElement);
      const to = resolveElementDesc(d.targetElement);
      return seg('拖拽', from && to ? `${from} → ${to}` : '');
    }
    case 'WAIT':
      return seg('等待', d.waitTime != null ? `${d.waitTime}s` : '');
    case 'EXTRACT':
      return seg('提取', d.variableName ? `\${${d.variableName}}` : '');
    case 'IF':
      return Array.isArray(d.conditionList) && d.conditionList.length
          ? seg('条件', `${d.conditionList.length} 个`) : [];
    case 'WHILE': {
      if (!Array.isArray(d.conditionList) || !d.conditionList.length) return [];
      return [
        ...seg('条件', `${d.conditionList.length} 个`),
        ...seg('最多', d.maxLoopCount ? `${d.maxLoopCount} 次` : ''),
      ];
    }
    case 'FOR':
      if (d.cycleType === 'FILES') return seg('循环', d.cycleFile ? '按文件' : '');
      return seg('循环', d.cycleTimes ? `${d.cycleTimes} 次` : '');
    case 'IFRAME':
      switch (d.switchIframeType) {
        case 'EXIT': return seg('iframe', '退出');
        case 'URL': return seg('iframe', d.url);
        case 'NAME': return seg('iframe', d.iframeName);
        case 'ID': return seg('iframe', d.iframeId ? `#${d.iframeId}` : '');
        case 'INDEX': return seg('iframe', d.iframeIndex != null ? `第 ${d.iframeIndex} 个` : '');
        case 'ELEMENT': return seg('iframe', resolveElementDesc(d.element));
        default: return [];
      }
    case 'SWITCH_TAB':
      return seg('页签', d.switchTabMode === 'CUSTOM_INDEX'
          ? `#${d.customIndex ?? 0}`
          : TAB_MODE_LABEL[d.switchTabMode] || '');
    case 'CLOSE_PAGE':
      return seg('关闭', d.closePageMode === 'CUSTOM_INDEX'
          ? `页面 #${d.customIndex ?? 0}`
          : CLOSE_MODE_LABEL[d.closePageMode] || '');
    case 'FILE_UPLOAD':
      return [
        ...seg('元素', resolveElementDesc(d.element)),
        ...seg('文件', Array.isArray(d.fileIds) && d.fileIds.length ? `${d.fileIds.length} 个` : ''),
      ];
    case 'ELEMENT_DOM_OPERATION':
      switch (d.operationType) {
        case 'SET_ATTRIBUTE': return seg('属性', d.attributeName ? `${d.attributeName}=${d.attributeValue ?? ''}` : '');
        case 'REMOVE_ATTRIBUTE': return seg('移除属性', d.attributeName);
        case 'SET_STYLE': return seg('样式', d.styleName ? `${d.styleName}: ${d.styleValue ?? ''}` : '');
        case 'ADD_CLASS': return seg('+类', (d.classNames || []).join(' '));
        case 'REMOVE_CLASS': return seg('-类', (d.classNames || []).join(' '));
        case 'DISPATCH_EVENT': return seg('事件', d.eventType);
        default: return [];
      }
    case 'DIALOG':
      return seg('弹窗', [DIALOG_OP_LABEL[d.dialogOperationType] || '', d.dialogMessage].filter(Boolean).join(' '));
    case 'SCRIPT': {
      const firstLine = String(d.scriptContent || '').split('\n').map((l: string) => l.trim()).find(Boolean) || '';
      return seg('脚本', truncateText(firstLine, 24));
    }
    case 'API_REQUEST':
    case 'SQL': {
      const req = [d.apiConfig?.requestMethod, d.apiConfig?.requestPath].filter(Boolean).join(' ');
      return seg('接口', req || d.apiName || '');
    }
    default:
      return [];
  }
};

// 一次性遍历整棵树生成概览，避免模板里每个节点重复解析 stepDetail JSON
// text 为 tooltip 用的完整文案（值不截断，行内靠 CSS 省略）
const stepOverviewMap = computed(() => {
  const map = new Map<number, { segments: OverviewSegment[]; text: string }>();
  const walk = (nodes: any[]) => {
    (nodes || []).forEach((n: any) => {
      const segments = buildStepOverviewSegments(n);
      map.set(n.id, {
        segments,
        text: segments.map((s) => `${s.label} ${s.value}`).join('  ·  '),
      });
      if (Array.isArray(n.children)) walk(n.children);
    });
  };
  walk(props.modelValue);
  return map;
});

const list = computed({
  get: () => props.modelValue,
  set: value => emits('update:modelValue', value)
})

// 树展示数据：先叠加调试锁装饰，再在展示副本上注入 AI 临时预览步骤（不改 modelValue）
const displayList = computed(() => {
  const base = props.isDebugging ? decorateTreeLock(props.modelValue as any[]) : props.modelValue;
  if (props.draftMode || !props.aiCards || props.aiCards.length === 0) return base;
  return buildAiPreviewTree(base as any[], props.aiCards);
})

const hasPendingAiTemp = computed(() =>
  (props.aiCards || []).some(c => c.patchKind === 'IFRAME' && c.status === 'pending')
)

const aiCardBySuggestionId = computed(() => {
  const map = new Map<string, AiInsightCard>();
  for (const c of props.aiCards || []) {
    if (c.suggestionId) map.set(c.suggestionId, c);
  }
  return map;
})

const aiTempNodeMap = computed(() => {
  const map = new Map<number, any>();
  const walk = (nodes: any[]) => {
    for (const n of nodes || []) {
      if (n?.aiTemp) map.set(Number(n.id), n);
      if (Array.isArray(n?.children)) walk(n.children);
    }
  };
  walk(displayList.value as any[]);
  return map;
})

const patchLocatorViewCards = computed(() => buildPatchLocatorViewCards(props.aiCards || []));

const inlinePanelCards = (el: any): AiInsightCard[] => {
  if (!el) return [];
  if (el.aiTemp) {
    const card = aiCardBySuggestionId.value.get(el.aiGroupId);
    return card && card.status === 'pending' ? [card] : [];
  }
  const ownCards = (props.aiCards || []).filter(c =>
      !c.patchKind && c.stepId != null && Number(c.stepId) === Number(el.id) && c.status === 'pending');
  const locItems = patchLocatorViewCards.value.filter(c => Number(c.stepId) === Number(el.id));
  return [...ownCards, ...locItems];
};

const isCurrentAiTemp = computed(() => Boolean((currentStep.value as any)?.aiTemp));

const drawerAiCards = computed<AiInsightCard[]>(() => {
  if (props.draftMode) return [];
  const cs: any = currentStep.value || {};
  if (cs.aiTemp && cs.aiGroupId) {
    const card = aiCardBySuggestionId.value.get(cs.aiGroupId);
    return card && card.status === 'pending' ? [card] : [];
  }
  const id = cs.id != null ? Number(cs.id) : null;
  if (id == null || Number.isNaN(id)) return [];
  const ownCards = (props.aiCards || []).filter(c => !c.patchKind && c.stepId != null && Number(c.stepId) === id
      && (c.status === 'pending' || (c.status === 'applied' && !!c.suggestionId)));
  const locItems = patchLocatorViewCards.value.filter(c => Number(c.stepId) === id);
  return [...ownCards, ...locItems];
});

const drawerPatchItemKey = computed<string | undefined>(() => {
  const cs: any = currentStep.value || {};
  return cs.aiTemp && cs.aiItemKey ? String(cs.aiItemKey) : undefined;
});

watch(drawerAiCards, (cards) => {
  if (isCurrentAiTemp.value && (!cards || cards.length === 0)) {
    stepFormVisible.value = false;
  }
});


// 选择的树节点
const checkTreeNodes = computed({
  get: () => props.checkedKeys,
  set: value => emits('update:checkedKeys', (value || []).filter((id: number) => Number(id) > 0))
})

// 行选中态无业务含义（点击即打开抽屉，当前行由 Card .active 标识）：
// 受控为空，避免 Tree 选中底色在行的左右内边距处露出两条浅色竖带
const emptyTreeSelectedKeys: number[] = []

// 递归在调试结果中查找指定步骤（支持 childrenResults）
// 注意：使用 == 比较，兼容 number/string 类型差异
const findStepInDebugResults = (arr: any[], stepId: string | number): any | null => {
  for (const item of arr) {
    if (item.step && item.step.id == stepId) {
      return item;
    }
    if (item.childrenResults && item.childrenResults.length > 0) {
      const found = findStepInDebugResults(item.childrenResults, stepId);
      if (found) return found;
    }
  }
  return null;
};

// 调试结果缓存 Map：stepId → 结果项（含 childrenResults）
// 用于 O(1) 查找，避免每次渲染都递归搜索
const debugResultMap = computed(() => {
  const map = new Map<string | number, any>();
  const traverse = (arr: any[]) => {
    for (const item of arr) {
      if (item.step?.id != null && !map.has(item.step.id)) {
        map.set(item.step.id, item);
      }
      if (item.childrenResults?.length > 0) {
        traverse(item.childrenResults);
      }
    }
  };
  if (stepDebugList.value?.length > 0) {
    traverse(stepDebugList.value);
  }
  return map;
});

// 判断步骤是否执行完毕
// IF 条件不成立被跳过的子步骤不会有结果推送，按已结束（跳过）处理，否则一直显示加载中
const skippedDescendantIds = computed(() =>
    collectSkippedDescendantIds(stepDebugList.value, props.modelValue as any[]));

const isStepDebugFinished = (stepId: string | number) => {
  if (skippedDescendantIds.value.has(stepId)) {
    return true;
  }
  if (props.stepDebugList.length === 0) {
    return false;
  }
  return debugResultMap.value.has(stepId);
}


// 判断步骤是否调试成功
const getStepDebugStatus = (stepId: string | number) => {
  if (stepDebugList.value.length === 0) {
    return undefined;
  }

  const item = debugResultMap.value.get(stepId);
  if (!item) {
    // 容器条件不成立被跳过的后代步骤：按 SKIPPED 展示
    if (skippedDescendantIds.value.has(stepId)) return 'SKIPPED';
    return undefined;
  }

  // 如果有 childrenResults（API 场景的循环/条件步骤）
  if (item.childrenResults && item.childrenResults.length > 0) {
    if (item.childrenResults.some((r: any) => (r.result?.status || r.status) === 'FAILURE')) return 'FAILURE';
    if (item.childrenResults.every((r: any) => (r.result?.status || r.status) === 'SUCCESS')) return 'SUCCESS';
    if (item.childrenResults.every((r: any) => (r.result?.status || r.status) === 'SKIPPED')) return 'SKIPPED';
    return 'FAILURE';
  }

  // 原有 UI 场景的循环判断逻辑
  if (item.isLoop > 0) {
    if (item.iterations && Object.keys(item.iterations).length > 0) {
      const iterationValues = Object.values(item.iterations);
      if (iterationValues.some((iter: any) => iter.status === 'FAILURE')) return 'FAILURE';
      if (iterationValues.every((iter: any) => iter.status === 'SKIPPED')) return 'SKIPPED';
      if (iterationValues.every((iter: any) => iter.status === 'SUCCESS')) return 'SUCCESS';
      return 'FAILURE';
    }
    return 'SKIPPED';
  }

  const hasResult = item.result && Object.keys(item.result).length > 0;
  if (!hasResult) return 'SKIPPED';
  return item.result.status;
};


// 当前步骤是否有结果
const isCurrentStepHasResult = (stepId: string | number) => {
  if (!stepId || stepDebugList.value.length === 0) {
    return false;
  }

  const item = debugResultMap.value.get(stepId);
  if (!item) return false;

  if (item.childrenResults && item.childrenResults.length > 0) return true;
  if (item.result && Object.keys(item.result).length > 0) return true;
  if (item.iterations && Object.keys(item.iterations).length > 0) return true;
  return false;
}


// 查看当前步骤的调试结果
const checkCurrentDebugResult = (stepId: string | number, stepType?: string) => {
  if (stepDebugList.value.length === 0) {
    return false;
  }

  const result = debugResultMap.value.get(stepId);
  if (!result) return;

  // API/SQL请求步骤 或 包含子结果的循环/条件步骤 使用 ApiStepDebugResult
  const isApiOrLoop = stepType === 'API_REQUEST' || stepType === 'SQL'
      || result.step?.stepType === 'API_REQUEST' || result.step?.stepType === 'SQL'
      || ['FOR', 'WHILE', 'IF'].includes(stepType || result.step?.stepType);

  if (isApiOrLoop) {
    // 需要补充步骤的stepDetail信息（用于重新发送时获取apiRequestId）
    const stepInfo = stepList.value.find((s: any) => s.id == stepId);
    if (stepInfo) {
      result.step.stepDetail = normalizeStepDetail(stepInfo.stepDetail);
    }

    // 如果该步骤是子步骤（在父步骤的 childrenResults 中），收集它的所有执行记录
    const isTopLevel = stepDebugList.value.some((s: any) => s.step?.id == stepId);
    if (!isTopLevel) {
      const allExecutions: any[] = [];
      stepDebugList.value.forEach((s: any) => {
        if (s.childrenResults) {
          s.childrenResults.forEach((r: any) => {
            if (r.step?.id == stepId) {
              allExecutions.push(r);
            }
          });
        }
      });
      // 如果有多次执行，把执行记录包装成 childrenResults 供迭代查看
      if (allExecutions.length > 1) {
        currentApiStepResult.value = {
          step: result.step,
          result: result.result,
          childrenResults: allExecutions
        };
        apiStepDebugResultVisible.value = true;
        return;
      }
    }

    currentApiStepResult.value = result;
    apiStepDebugResultVisible.value = true;
  } else {
    debugResultDrawerVisible.value = true;
    currentStepDebugResult.value = result;
  }
}

const findLocalNode = (nodes: any[], id: number): any | null => {
  for (const n of nodes || []) {
    if (Number(n.id) === Number(id)) return n;
    if (Array.isArray(n.children)) {
      const hit = findLocalNode(n.children, id);
      if (hit) return hit;
    }
  }
  return null;
};

const deleteLocalStepNode = (nodes: any[], id: number): boolean => {
  for (let i = 0; i < (nodes || []).length; i++) {
    if (Number(nodes[i].id) === Number(id)) {
      nodes.splice(i, 1);
      return true;
    }
    if (Array.isArray(nodes[i].children) && deleteLocalStepNode(nodes[i].children, id)) return true;
  }
  return false;
};

const reindexLocalOrder = (nodes: any[]) => {
  (nodes || []).forEach((n, i) => {
    n.orderIndex = i + 1;
    n.parentId = 0;
    if (Array.isArray(n.children) && n.children.length) {
      n.children = [];
    }
  });
};

const deleteStep = (id: number) => {
  if (props.draftMode) {
    modal.confirm({
      title: t('qa.common.confirmDelete'),
      content: () => t('scene.step.deleteContent'),
      cancelText: t('qa.common.cancel'),
      okText: t('scene.common.ok'),
      onOk: () => {
        const data = JSON.parse(JSON.stringify(props.modelValue || []));
        deleteLocalStepNode(data, Number(id));
        reindexLocalOrder(data);
        emits('update:modelValue', data);
      }
    });
    return;
  }
  if (isStepLocked(id)) {
    message.warning(t('scene.workflow.lockedDelete'))
    return;
  }
  modal.confirm({
    title: t('qa.common.confirmDelete'),
    content: () => t('scene.step.deleteContent'),
    cancelText: t('qa.common.cancel'),
    okText: t('scene.common.ok'),
    onOk: async () => {
      const result = await deleteStepById(id);
      if (result.data) {
        message.success({
          content: t('scene.common.deleteSuccess'),
          duration: 1
        })
        // 重新加载步骤列表
        emits('refreshSceneStepList')
      } else {
        message.error({
          content: t('scene.common.deleteFailed'),
          duration: 1
        })
      }
    }
  });
}

const disableStep = async (id: number) => {
  if (isStepLocked(id)) {
    message.warning(t('scene.step.lockedModifyExecuted'))
    return;
  }
  // 获取当前步骤详情
  const result = await getStepDetail(id);
  const temp = result.data;
  let name = temp.isDisable;
  const update = await updateDisableStatus(id);
  if (update.data === true) {
    message.success({
      content: name === 0 ? t('scene.step.disableSuccess') : t('scene.step.enableSuccess'),
      duration: 1
    })
  } else {
    message.error({
      content: name === 0 ? t('scene.step.disableFailed') : t('scene.step.enableFailed'),
      duration: 1
    })
  }
  emits('refreshSceneStepList');
}

const stepFormVisible = ref(false);

// 编辑步骤
const editStep = async (stepId: number[], info?: { selected?: boolean }) => {
  // 点击已选中节点会触发取消选择（selectedKeys 为空），此时不发详情请求
  if (info?.selected === false) return;
  const id = Number(stepId?.[0]);
  if (!id || Number.isNaN(id)) return;
  if (props.draftMode || id < 0) {
    const node = props.draftMode ? findLocalNode(props.modelValue as any[], id) : aiTempNodeMap.value.get(id);
    if (!node) return;
    currentStep.value = {...node} as any;
    const detail = JSON.parse(JSON.stringify(normalizeStepDetail(node.stepDetail) || {}));
    detail.stepType = node.stepType;
    if (!detail.stepName) detail.stepName = node.stepName;
    detail.orderIndex = node.orderIndex;
    currentStepDetail.value = detail;
    currentOperationFormConfig.value = STEP_REGISTRY[node.stepType as keyof typeof STEP_REGISTRY] || [];
    stepFormVisible.value = true;
    return;
  }
  stepFormVisible.value = true;
  try {
    // 获取当前步骤详情
    const result = await getStepDetail(id);
    currentStep.value = result.data;
    currentStepDetail.value = {};
    const rawDetail = result.data?.stepDetail;
    currentStepDetail.value = {...(normalizeStepDetail(rawDetail) || {})};
    // 详情以库中 JSON 为准，但不能缺失步骤类型：旧数据/导入步骤的 stepDetail 可能没有 stepType，
    // 抽屉据此选择专用编辑器（API/SQL/脚本），缺失会退回空配置的动态表单
    currentStepDetail.value.stepType = result.data.stepType;
    if (!currentStepDetail.value.stepName) {
      currentStepDetail.value.stepName = result.data.stepName;
    }
    // 插入一个步骤顺序数据
    currentStepDetail.value.orderIndex = result.data.orderIndex;
    currentOperationFormConfig.value = STEP_REGISTRY[result.data.stepType];
  } catch (e) {
    stepFormVisible.value = false;
    message.error(t('scene.workflow.getDetailFail'));
  }
}

// 添加/编辑步骤
const handleSubmit = async (stepDetail: any) => {
  if (props.draftMode) {
    const targetId = Number(currentStep.value?.id);
    const data = JSON.parse(JSON.stringify(props.modelValue || []));
    const target = findLocalNode(data, targetId);
    if (!target) return;
    const detail = JSON.parse(JSON.stringify(stepDetail || {}));
    detail.stepType = target.stepType;
    detail.stepName = detail.stepName || target.stepName;
    delete detail.parentId;
    delete detail.orderIndex;
    target.stepName = detail.stepName;
    target.stepDetail = detail;
    emits('update:modelValue', data);
    message.success({content: t('scene.common.updateSuccess'), duration: 1});
    return;
  }
  // AI 临时预览步骤不入库，禁止走普通 updateStep 保存
  if (isCurrentAiTemp.value) return;
  // 调试锁定兜底：运行中或已执行步骤不允许保存
  if (mutationsLocked.value || isCurrentStepLocked.value) {
    message.warning(t('scene.debug.lockedModify'))
    return;
  }
  let testStep = new TestStep();
  testStep.stepName = stepDetail.stepName;
  testStep.stepType = stepDetail.stepType;
  testStep.parentId = stepDetail.parentId != null && stepDetail.parentId !== ''
      ? Number(stepDetail.parentId)
      : 0;
  delete stepDetail.parentId;
  testStep.stepDetail = stepDetail;

  // 判断是否是新增
  if (currentStep.value.id != null) {
    // 有id就是更新
    testStep.id = currentStep.value.id;
    testStep.projectId = currentStep.value.projectId;
    testStep.scenarioId = currentStep.value.scenarioId;
    const result = await updateStep(testStep);
    if (result.data) {
      message.success({
        content: t('scene.common.updateSuccess'),
        duration: 1
      })
      // 重新加载步骤列表
      emits('refreshSceneStepList')
    }
  } else {
    // 没有id就是新增
    testStep.projectId = projectStore.getProjectId;
    testStep.scenarioId = props.sceneId.id;
    const result = await addStep(testStep);
    // 插入成功，重新加载步骤列表

    if (result.data) {
      message.success({
        content: t('scene.common.addSuccess'),
        duration: 1
      })
      // 重新加载步骤列表
      emits('refreshSceneStepList')

    }
  }

}


// ===== 拖拽排序 =====
// antd Tree 对没有子节点的容器行只会判定"前/后插入"，这里在容器行（FOR/WHILE/IF）上
// 用原生 drag 事件接管投放：行上 30% 前插、中间 40% 成为子步骤、行下 30% 后插
const dragSourceId = ref<number | null>(null);
const containerDropState = ref<{ id: number; zone: 'before' | 'inside' | 'after' } | null>(null);

const isContainerStepRow = (stepType?: string) => isSpecifiedStepType(String(stepType || ''));

const findStepTreeNode = (nodes: StepVO[] | undefined, targetId: number): StepVO | undefined => {
  if (!nodes || nodes.length === 0) return undefined;
  for (const item of nodes) {
    if (item.id === targetId) return item;
    const found = findStepTreeNode(item.children, targetId);
    if (found) return found;
  }
  return undefined;
};

const containsStepNode = (node: StepVO, targetId: number): boolean => {
  return (node.children || []).some((child) => child.id === targetId || containsStepNode(child, targetId));
};

const findStepNodeIndex = (nodes: StepVO[] | undefined, targetId: number): number | undefined => {
  if (!nodes || nodes.length === 0) return undefined;
  for (let i = 0; i < nodes.length; i += 1) {
    const item = nodes[i];
    if (item.id === targetId) return i;
    const found = findStepNodeIndex(item.children, targetId);
    if (found !== undefined) return found;
  }
  return undefined;
};

const onNodeDragStart = (info: any) => {
  const id = Number(info?.node?.id ?? info?.node?.key);
  if (hasPendingAiTemp.value) return;
  dragSourceId.value = Number.isNaN(id) ? null : id;
  // 取消拖拽（Esc/空白处释放）时 Tree 不一定发 dragend，用 window 兜底清理
  window.addEventListener('dragend', onNodeDragEnd, {once: true});
};

const onNodeDragEnd = () => {
  dragSourceId.value = null;
  containerDropState.value = null;
};

const resolveRowDropZone = (event: DragEvent, el: HTMLElement): 'before' | 'inside' | 'after' => {
  const rect = el.getBoundingClientRect();
  const offsetY = event.clientY - rect.top;
  if (offsetY < rect.height * 0.3) return 'before';
  if (offsetY > rect.height * 0.7) return 'after';
  return 'inside';
};

// 容器行投放是否有效：不能投到自己或自己的子孙里
const isValidContainerDrop = (el: any): boolean => {
  if (dragSourceId.value == null) return false;
  const source = findStepTreeNode(stepList.value, dragSourceId.value);
  if (!source) return false;
  return source.id !== Number(el.id) && !containsStepNode(source, Number(el.id));
};

const onRowDragEnter = (el: any, event: DragEvent) => {
  if (!isContainerStepRow(el.stepType) || dragSourceId.value == null) return;
  event.preventDefault();
  event.stopPropagation();
};

const onRowDragOver = (el: any, event: DragEvent) => {
  if (!isContainerStepRow(el.stepType) || dragSourceId.value == null) return;
  // 容器行完全接管投放判定，阻止事件进入 antd Tree 的几何计算
  event.preventDefault();
  event.stopPropagation();
  if (!isValidContainerDrop(el)) {
    if (containerDropState.value?.id === el.id) containerDropState.value = null;
    return;
  }
  const zone = resolveRowDropZone(event, event.currentTarget as HTMLElement);
  if (containerDropState.value?.id !== el.id || containerDropState.value?.zone !== zone) {
    containerDropState.value = {id: el.id, zone};
  }
};

const onRowDragLeave = (el: any, event: DragEvent) => {
  if (!isContainerStepRow(el.stepType)) return;
  if (containerDropState.value?.id !== el.id) return;
  const current = event.currentTarget as HTMLElement;
  const related = event.relatedTarget as Node | null;
  if (related && current.contains(related)) return;
  containerDropState.value = null;
};

const onRowDrop = async (el: any, event: DragEvent) => {
  if (!isContainerStepRow(el.stepType)) return; // 非容器行交给 antd Tree 原生处理
  const sourceId = dragSourceId.value;
  if (sourceId == null) return;
  event.preventDefault();
  event.stopPropagation();
  const zone = resolveRowDropZone(event, event.currentTarget as HTMLElement);
  containerDropState.value = null;
  const dragNode = findStepTreeNode(stepList.value, sourceId);
  if (!dragNode || dragNode.id === Number(el.id)) return;
  if (containsStepNode(dragNode, Number(el.id))) {
    message.warning({content: t('scene.step.dragIntoSelf'), duration: 1});
    return;
  }
  const dropNode = findStepTreeNode(stepList.value, Number(el.id));
  if (!dropNode) return;
  await applyStepDrop(dragNode, dropNode, zone === 'before' ? -1 : zone === 'inside' ? 0 : 1);
};

const onDrop = async (params: any) => {
  await doDrop(params);
};

const doDrop = async (params: any) => {
  if (hasPendingAiTemp.value) return;
  const {dragNode, node, dropPosition} = params;
  if (!dragNode || !node || typeof dropPosition !== 'number') {
    console.error('拖拽参数不完整');
    return;
  }
  if (dragNode.id === node.id) return;
  // antd 发出的 dropPosition = 相对位置(-1/0/1) + 目标节点同级索引，归一化成 -1/0/1
  const siblingIndex = Number(String(node.pos || '').split('-').pop() || 0);
  const position = dropPosition - (Number.isNaN(siblingIndex) ? 0 : siblingIndex);
  const drag = findStepTreeNode(stepList.value, Number(dragNode.id ?? dragNode.key));
  const drop = findStepTreeNode(stepList.value, Number(node.id ?? node.key));
  if (!drag || !drop) return;
  await applyStepDrop(drag, drop, position);
};

// 移除被拖拽的节点
const removeStepNode = (nodes: StepVO[], removeId: number) => {
  nodes.forEach((item, index) => {
    if (item.id === removeId) {
      nodes.splice(index, 1);
    } else if (item.children && item.children.length > 0) {
      removeStepNode(item.children, removeId);
    }
  });
};

// 更新同级顺序
const updateStepOrderIndex = (nodes: StepVO[]) => {
  if (!nodes || nodes.length === 0) return;
  nodes.forEach((item, index) => {
    item.orderIndex = index + 1;
    updateStepOrderIndex(item.children || []);
  });
};

// 作为子步骤插入到容器末尾
const insertChildStepNode = (nodes: StepVO[], targetId: number, insertNode: StepVO) => {
  const targetNode = findStepTreeNode(nodes, targetId);
  if (!targetNode) return;
  const childNode = JSON.parse(JSON.stringify(insertNode)) as StepVO;
  childNode.parentId = Number(targetNode.id);
  targetNode.children = targetNode.children || [];
  targetNode.children.push(childNode);
};

// 插入到目标的兄弟位置
const insertSiblingStepNode = (nodes: StepVO[], parentId: number, dropNode: StepVO, insertNode: StepVO, dropPosition: number) => {
  const childNode = JSON.parse(JSON.stringify(insertNode)) as StepVO;
  const insertIndex = findStepNodeIndex(nodes, Number(dropNode.id)) ?? 0;
  if (!parentId) {
    if (dropPosition === 1) {
      nodes.splice(insertIndex + 1, 0, childNode);
    } else if (dropPosition === -1) {
      nodes.splice(insertIndex, 0, childNode);
    }
    childNode.parentId = 0;
    return;
  }
  const targetNode = findStepTreeNode(nodes, parentId);
  if (!targetNode) return;
  childNode.parentId = parentId;
  targetNode.children = targetNode.children || [];
  if (dropPosition === 1) {
    targetNode.children.splice(insertIndex + 1, 0, childNode);
  } else if (dropPosition === -1) {
    targetNode.children.splice(insertIndex, 0, childNode);
  }
};

// 统一投放执行：antd 原生 drop 与容器行自定义 drop 共用
const applyStepDrop = async (dragNode: StepVO, dropNode: StepVO, dropPosition: number) => {
  if (props.isDebugging) {
    message.warning(t('scene.debug.lockedReorder'));
    return;
  }
  if (dragNode.id === dropNode.id) return;
  // 不能把步骤放进自己的子孙节点里，否则会形成环
  if (containsStepNode(dragNode, Number(dropNode.id))) {
    message.warning({content: t('scene.step.dragIntoSelf'), duration: 1});
    return;
  }
  if (props.draftMode && dropPosition === 0) {
    message.info({content: 'AI 草稿按平级步骤顺序回放与保存，请拖到步骤前/后位置', duration: 2});
    return;
  }
  if (dropPosition === 0 && !isSpecifiedStepType(String(dropNode.stepType || ''))) {
    message.warning({content: t('scene.step.unsupportedDrag'), duration: 1});
    return;
  }
  const data = JSON.parse(JSON.stringify(stepList.value)) as StepVO[];
  if (dropPosition !== 0) {
    // 顶级步骤不能插进非容器步骤的嵌套层级里（antd 左拖降级场景）
    const targetParent = findStepTreeNode(data, Number(dropNode.parentId || 0));
    if (Number(dragNode.parentId || 0) === 0 && targetParent && Number(targetParent.parentId || 0) !== 0
        && !isSpecifiedStepType(String(targetParent.stepType || ''))) {
      message.warning({content: t('scene.step.unsupportedDrag'), duration: 1});
      return;
    }
  }
  removeStepNode(data, Number(dragNode.id));
  updateStepOrderIndex(data);
  if (dropPosition === 0) {
    insertChildStepNode(data, Number(dropNode.id), dragNode);
  } else {
    insertSiblingStepNode(data, Number(dropNode.parentId || 0), dropNode, dragNode, dropPosition);
  }
  updateStepOrderIndex(data);
  if (props.draftMode) {
    emits('update:modelValue', data as any);
    message.success({content: t('scene.common.updateSuccess'), duration: 1});
    return;
  }
  const axiosResponse = await updateStepSort(data);
  if (axiosResponse.data) {
    message.success({content: t('scene.common.updateSuccess'), duration: 1});
  } else {
    message.error({content: t('scene.common.updateFailed'), duration: 1});
  }
  emits('refreshSceneStepList');
};

const copyStep = async (copyId: number) => {
  if (!copyId) return;
  if (props.draftMode) {
    const data = JSON.parse(JSON.stringify(props.modelValue || []));
    const idx = data.findIndex((n: any) => Number(n.id) === Number(copyId));
    if (idx < 0) return;
    const copy = JSON.parse(JSON.stringify(data[idx]));
    const minId = data.reduce((m: number, n: any) => Math.min(m, Number(n.id) || 0), 0);
    copy.id = minId - 1;
    copy.stepName = `${copy.stepName}-副本`;
    if (copy.stepDetail && typeof copy.stepDetail === 'object') {
      copy.stepDetail.stepName = copy.stepName;
    }
    copy.parentId = 0;
    copy.children = [];
    data.splice(idx + 1, 0, copy);
    reindexLocalOrder(data);
    emits('update:modelValue', data);
    message.success({content: t('scene.common.copySuccess'), duration: 1});
    return;
  }
  if (mutationsLocked.value) {
    message.warning(t('scene.step.lockedCopy'))
    return;
  }
  const result = await copyStepById(copyId);
  if (result.data) {
    message.success({
      content: t('scene.common.copySuccess'),
      duration: 1
    })
    emits('refreshSceneStepList',)
  } else {
    message.error({
      content: t('scene.common.copyFailed'),
      duration: 2
    })
  }
}

// 获取对应场景的截图
const getDebugScreenShotByStepId = (stepId: number): string | undefined => {
  if (!stepId || !stepDebugList.value || stepDebugList.value.length <= 0) {
    return undefined;
  }

  const foundItem = stepDebugList.value.find((item: any) => {
    const parsed = item;
    return parsed?.step?.id === stepId && ((parsed?.isLoop > 0 && parsed?.iterations) || (parsed?.isLoop === 0 && parsed?.result));
  });

  if (foundItem) {
    // 判断isLoop如果>0，那就取iterations（是一个map）最后一个元素的value
    if (foundItem?.isLoop > 0 && foundItem?.iterations) {
      const iterationValues = Object.values(foundItem.iterations);
      if (iterationValues.length > 0) {
        // 取最后一个元素的value
        const lastIteration = iterationValues[iterationValues.length - 1] as any;
        return lastIteration?.screenshotPath || undefined;
      }
    }
    // 如果isLoop=0，那就返回result中的screenshotPath
    else if (foundItem?.isLoop === 0 && foundItem?.result) {
      return foundItem?.result?.screenshotPath || undefined;
    }
    // 如果不符合上述条件，返回原始的screenshotPath
    else {
      return foundItem?.screenshotPath;
    }
  }
  return undefined;
}


watch(() => stepFormVisible.value, (newVal: any) => {
  // 只要newVal关闭，就清空当前步骤信息
  if (!newVal) {
    currentStep.value = {};
    currentStepDetail.value = {};
  }
})

watch(() => props.modelValue, (newVal) => {
  stepList.value = newVal;
}, {deep: true})

watch(() => props.stepDebugList, async (newVal) => {
  stepDebugList.value = newVal;
  // 如果 API 步骤调试抽屉正在打开，同步更新为最新结果（解决 replaceOrPush 后引用失效问题）
  if (apiStepDebugResultVisible.value && currentApiStepResult.value?.step?.id != null) {
    const latest = findStepInDebugResults(stepDebugList.value, String(currentApiStepResult.value.step.id));
    if (latest) {
      currentApiStepResult.value = latest;
    }
  }
}, {deep: true})

defineExpose({
  openLocalStepEditor: (id: number) => editStep([id], {selected: true}),
});

</script>

<style scoped>
.container {
  margin-bottom: 20px;
  height: 100%;
  width: 100%;
}

.active {
  border: 1px solid #409EFF;
  background-color: #ecf5ff;
}


/* 隐藏 antd 默认拖拽手柄；整行仍可拖动 */
:deep(.ant-tree-draggable-icon) {
  display: none;
}

/* 勾选框按整行高度垂直居中：antd 默认按单行标题高度做顶部对齐，
   步骤行是更高的 Card，需要覆盖 */
:deep(.ant-tree .ant-tree-checkbox) {
  align-self: center;
  margin-block-start: 0;
}

/* 去掉 Tree 节点容器的悬停/选中底色：它只在 Card 左右 8px 内边距处露出，
   看起来像步骤行两侧各有一段"阴影" */
:deep(.ant-tree .ant-tree-node-content-wrapper:hover) {
  background-color: transparent;
}

:deep(.ant-tree .ant-tree-node-content-wrapper.ant-tree-node-selected) {
  background-color: transparent;
}

:deep(.ant-card) {
  width: 100% !important;
  margin: 0 !important;
}

:deep(.ant-card-body) {
  padding: 12px !important;
}

.step-overview {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 4px;
  overflow: hidden;
}

.step-overview-label {
  flex-shrink: 0;
}

.step-overview-value {
  flex: 0 1 auto;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #86909c;
  font-size: 12px;
}

.debug-result-trigger {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  padding: 4px 10px;
  border-radius: 4px;
  transition: background-color 0.2s;
  user-select: none;
  white-space: nowrap;
}

.debug-result-trigger:hover {
  background-color: #f2f3f5;
}

.debug-status-icon {
  font-size: 18px;
}

.debug-status-success {
  color: #3cc071;
}

.debug-status-failure {
  color: #f53f3f;
}

.debug-status-skipped {
  color: #86909c;
}

.debug-result-text {
  color: #4e5969;
  font-size: 13px;
}

/* ===== 调试状态卡片边框条 ===== */
/* 已执行完的步骤：整条边框显示状态色（成功绿/失败红/跳过灰） */
:deep(.ant-card).step-debug-success {
  border-color: #3cc071;
}

:deep(.ant-card).step-debug-failure {
  border-color: #f53f3f;
}

:deep(.ant-card).step-debug-skipped {
  border-color: #a9aeb8;
}

/* ===== 容器行拖拽投放反馈（FOR/WHILE/IF 行自管理投放区） ===== */
:deep(.ant-card).drop-zone-before {
  box-shadow: inset 0 2px 0 0 var(--ant-color-primary);
}

:deep(.ant-card).drop-zone-after {
  box-shadow: inset 0 -2px 0 0 var(--ant-color-primary);
}

:deep(.ant-card).drop-zone-inside {
  border-color: var(--ant-color-primary);
  background-color: var(--ant-color-primary-bg);
  box-shadow: inset 0 0 0 1px var(--ant-color-primary);
}

</style>
