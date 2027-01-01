<template>
  <div class="ai-draft-workspace">
    <div class="ai-draft-header">
      <div class="ai-draft-header-top">
        <Space :size="8" align="center" wrap>
          <Tag color="purple" style="margin-inline-end: 0">AI 草稿</Tag>
          <Input
              :value="draft.sceneName"
              style="width: 280px"
              :maxlength="60"
              placeholder="场景名称（保存时可修改）"
              :disabled="draft.running"
              @update:value="(v: string) => patchMeta({ sceneName: v })"
          />
          <Tag v-if="draft.savedSceneId" :color="isSavedClean ? 'green' : 'orange'" style="margin-inline-end: 0">
            {{ isSavedClean ? `已入库 #${draft.savedSceneId}` : `已入库 #${draft.savedSceneId}（步骤有修改）` }}
          </Tag>
          <Tag v-if="draft.running" color="processing" style="margin-inline-end: 0">探索生成中</Tag>
          <Tag v-else-if="draft.status === 'VERIFIED' && !draft.dirty" color="green" style="margin-inline-end: 0">回放验证通过</Tag>
          <Tag v-else-if="draft.status === 'FAILED'" color="red" style="margin-inline-end: 0">探索失败</Tag>
          <Tag v-else-if="draft.status === 'REPLAY_FAILED'" color="red" style="margin-inline-end: 0">回放未通过</Tag>
          <Tag v-else color="orange" style="margin-inline-end: 0">待验证</Tag>
        </Space>

        <Space :size="8" align="center">
          <Button :disabled="draft.running || saving || replaying" @click="emit('reExplore')">重新探索</Button>
          <Tooltip :title="sceneConfigTooltip">
            <Button :disabled="draft.running || saving || replaying" @click="emit('openSceneConfig')">
              场景配置
            </Button>
          </Tooltip>
          <Button
              :loading="replaying"
              :disabled="draft.running || draft.expired || saving || !draft.steps.length"
              @click="emit('replay')"
          >
            <template #icon><IconPlayCircle /></template>
            {{ replaying ? '回放验证中…' : '回放验证' }}
          </Button>
          <Button
              v-if="isSavedClean"
              type="primary"
              :disabled="draft.running || saving || replaying"
              @click="goToSavedScene"
          >查看已保存场景</Button>
          <Button
              v-else
              type="primary"
              :disabled="draft.running || draft.expired || saving || replaying || !draft.steps.length"
              @click="emit('openSave')"
          >{{ draft.savedSceneId ? '保存修改为新场景' : '保存为场景' }}</Button>
          <Dropdown :trigger="['click']" placement="bottomRight" :disabled="saving" :menu="{ items: moreMenuItems }" @menu-click="onMoreMenuClick">
            <Button type="text" shape="circle" title="更多操作" :disabled="saving">
              <template #icon><IconMore /></template>
            </Button>
          </Dropdown>
          <Button
              v-if="showClose"
              type="text"
              shape="circle"
              title="关闭面板（步骤修改会保留到卡片）"
              :disabled="saving"
              @click="emit('closePanel')"
          >
            <template #icon><IconClose /></template>
          </Button>
        </Space>
      </div>

    </div>

    <div class="ai-draft-mini-tip">
      <Spin v-if="draft.running || replaying" size="small" />
      <component :is="statusIcon" v-else :style="{ color: statusBar.iconColor, fontSize: '13px', flexShrink: 0 }" />
      <span class="ai-draft-mini-text" :style="{ color: statusBar.textColor }" :title="statusBar.brief">{{ statusBar.brief }}</span>
      <Button type="link" size="small" style="padding: 0 2px; height: 20px; font-size: 12px; flex-shrink: 0" @click="detailModalVisible = true">详情</Button>
    </div>

    <Modal
        v-model:open="detailModalVisible"
        title="状态详情"
        :width="680"
        :styles="{ body: { maxHeight: 'calc(100vh - 220px)', overflowY: 'auto' } }"
    >
      <Descriptions size="small" bordered :column="2" style="margin-bottom: 14px">
        <DescriptionsItem label="当前状态">{{ statusBar.label }}</DescriptionsItem>
        <DescriptionsItem label="步骤数">{{ draft.steps.length }} 步（{{ draft.verifiedAssertions || 0 }} 个断言）</DescriptionsItem>
        <DescriptionsItem label="回放结果" v-if="draft.report">
          {{ draft.report.passed ? '通过' : '未通过' }}（{{ draft.report.passedRounds ?? 0 }}/{{ draft.report.requiredRounds ?? 1 }} 轮）
        </DescriptionsItem>
        <DescriptionsItem label="耗时" v-if="draft.report">{{ (Number(draft.durationMs || 0) / 1000).toFixed(2) }} 秒</DescriptionsItem>
        <DescriptionsItem label="起始页面" :span="2">{{ draft.startUrl || '-' }}</DescriptionsItem>
      </Descriptions>

      <div v-if="rounds.length" style="margin-bottom: 12px">
        <TypographyText strong style="font-size: 13px">各轮回放记录</TypographyText>
        <div style="margin-top: 6px; font-size: 12px; color: #4e5969; line-height: 1.9">
          <div v-for="(r, i) in rounds" :key="i">
            第 {{ r.round }} 轮：{{ r.passed ? '通过' : '失败' }} · 完成 {{ r.completedSteps }} 步 · {{ (Number(r.durationMs || 0) / 1000).toFixed(2) }}s
          </div>
        </div>
      </div>

      <div v-if="detailMessage">
        <TypographyText strong style="font-size: 13px">详细信息</TypographyText>
        <pre class="ai-draft-detail-pre">{{ detailMessage }}</pre>
      </div>
      <div v-if="!detailMessage" style="margin-top: 8px; font-size: 12px; color: #86909c">
        当前状态正常，无异常报错信息。
      </div>

      <template #footer>
        <Button v-if="failedRound" type="primary" @click="handleLocateFromModal">定位并修改失败步骤</Button>
        <Button @click="detailModalVisible = false" :type="failedRound ? 'default' : 'primary'">关闭</Button>
      </template>
    </Modal>

    <div class="ai-draft-steps-scroll">
      <NestedComponent
          v-if="!draft.running"
          ref="nestedRef"
          :model-value="draft.steps"
          :scene-id="0"
          :is-debugging="!!replaying"
          :step-debug-list="liveStepResults || []"
          v-model:checked-keys="checkedKeys"
          :is-api-scene="false"
          :scene-environment-id="draft.environmentId"
          :draft-mode="true"
          :failed-step-ids="failedStepIds"
          @update:model-value="(list: any) => emit('replaceSteps', list)"
          @add-adjacent-step="(step: any, type: string, isChild: boolean, source?: any) => emit('addAdjacentStep', step, type, isChild, source)"
          @refresh-scene-step-list="() => {}"
          @reload-step-info="() => {}"
      />
    </div>

    <div class="ai-draft-footer-wrap">
      <div class="step-footer-card">
        <div class="footer-btn-bar" ref="draftFooterBarRef">
          <template v-for="(action, index) in actionsList" :key="action.key">
            <Dropdown v-if="action.children && index < visibleActionCount" :trigger="['click']" placement="top"
                      :menu="{ items: childMenuItems(action) }"
                      @menu-click="(info: any) => runChildAction(action, info)">
              <Button :style="action.style" :disabled="actionsDisabled">
                <component :is="action.icon"/>
                {{ action.label }}
                <IconDown/>
              </Button>
            </Dropdown>
            <Button v-else-if="index < visibleActionCount" :type="action.type" :style="action.style"
                    :disabled="actionsDisabled" @click="action.onClick">
              <component :is="action.icon"/>
              {{ action.label }}
            </Button>
          </template>
          <Dropdown v-if="overflowActions.length > 0" :trigger="['click']" placement="top"
                    :menu="{ items: overflowMenuItems }" @menu-click="handleOverflowMenuClick">
            <Button :disabled="actionsDisabled">
              <IconMore/>
              更多操作
              <IconDown/>
            </Button>
          </Dropdown>
          <div class="footer-measure-bar" ref="draftMeasureBarRef" aria-hidden="true">
            <span v-for="action in actionsList" :key="'m-' + action.key" class="footer-measure-item">
              <Button :type="action.type" :style="action.style">
                <component :is="action.icon"/>
                {{ action.label }}
                <IconDown v-if="action.children"/>
              </Button>
            </span>
            <span class="footer-measure-item footer-measure-more">
              <Button><IconMore/> 更多操作 <IconDown/></Button>
            </span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts" setup>
import {computed, nextTick, onBeforeUnmount, ref, watch} from 'vue';
import {useRouter} from 'vue-router';
import {App, Button, Descriptions, DescriptionsItem, Dropdown, Input, Modal, Space, Spin, Tag, Tooltip, TypographyText} from 'antdv-next';
import {IconCheckCircleFill, IconClose, IconCloseCircleFill, IconDown, IconExclamationCircleFill, IconInfoCircleFill, IconMore, IconPlayCircle} from '@/ui/icons';
import NestedComponent from './NestedComponent.vue';
import {draftStepsFingerprint, type AiBrowserDraft, type DraftMetaPatch} from './useAiBrowserDraft';

type DraftFooterAction = {
  key: string;
  label: string;
  icon?: string;
  type?: any;
  style?: string;
  onClick?: () => void;
  children?: { label: string; onClick?: () => void }[];
};

const props = withDefaults(defineProps<{
  draft: AiBrowserDraft;
  footerActions?: DraftFooterAction[];
  replaying?: boolean;
  saving?: boolean;
  liveStepResults?: any[];
  showClose?: boolean;
}>(), {
  footerActions: undefined,
  replaying: false,
  saving: false,
  liveStepResults: () => [],
  showClose: false,
});

const detailModalVisible = ref(false);

const sceneConfigTooltip = computed(() => {
  const ss: any = props.draft.sceneSetting || {};
  const bc = ss.sceneBrowserConfig || {};
  const st = ss.setting || {};
  const runMode = bc.runningType === 'NORMAL' ? '有头模式' : '无头模式';
  return `当前场景配置：浏览器 ${bc.browserType || 'CHROME'} · ${runMode} · 超时 ${st.timeout ?? 15}s · 策略 ${st.errorHandlingStrategy || 'STOP'}；环境 #${props.draft.environmentId ?? '-'}`;
});

const emit = defineEmits<{
  (e: 'patchMeta', patch: DraftMetaPatch): void;
  (e: 'replaceSteps', steps: any): void;
  (e: 'addAdjacentStep', step: any, stepType: string, isChildren: boolean, source?: any): void;
  (e: 'replay'): void;
  (e: 'openSceneConfig'): void;
  (e: 'openSave'): void;
  (e: 'saveAsNew'): void;
  (e: 'closePanel'): void;
  (e: 'discard'): void;
  (e: 'reExplore'): void;
}>();

const {modal} = App.useApp();
const router = useRouter();
const nestedRef = ref<InstanceType<typeof NestedComponent> | null>(null);
const checkedKeys = ref<number[]>([]);

const patchMeta = (patch: DraftMetaPatch) => emit('patchMeta', patch);

const isSavedClean = computed(() =>
    !!props.draft.savedSceneId
    && !!props.draft.savedFingerprint
    && props.draft.savedFingerprint === draftStepsFingerprint(props.draft.steps),
);

const moreMenuItems = computed(() => {
  const items: any[] = [];
  if (props.draft.savedSceneId) {
    items.push({key: 'saveAsNew', label: '另存为新场景…'});
  }
  items.push({key: 'discard', label: '放弃当前 AI 草稿', danger: true});
  return items;
});

const goToSavedScene = () => {
  if (!props.draft.savedSceneId) return;
  router.push({name: 'UiSceneList', query: {selectSceneId: String(props.draft.savedSceneId)}});
};

const onMoreMenuClick = ({key}: { key: string }) => {
  if (key === 'saveAsNew') {
    modal.confirm({
      title: '另存为一个新场景？',
      content: `将基于当前草稿步骤再创建一份独立的 UI 场景，不会修改或覆盖已入库场景（#${props.draft.savedSceneId}）。`,
      okText: '继续设置并保存',
      cancelText: '取消',
      onOk: () => emit('saveAsNew'),
    });
    return;
  }
  if (key !== 'discard') return;
  modal.confirm({
    title: '放弃这份 AI 草稿吗？',
    content: '当前草稿里未保存的步骤修改都会丢失；若后台仍在探索，也会一并取消。',
    okText: '放弃草稿',
    okButtonProps: {danger: true},
    cancelText: '保留',
    onOk: () => emit('discard'),
  });
};

const rounds = computed<any[]>(() => Array.isArray(props.draft.report?.rounds) ? props.draft.report.rounds : []);

const failedRound = computed<any>(() => {
  if (props.draft.dirty || props.draft.status === 'VERIFIED') return null;
  const failed = rounds.value.filter((r: any) => !r.passed);
  return failed.length ? failed[failed.length - 1] : null;
});

const failedStepIds = computed<number[]>(() => {
  const name = failedRound.value?.failedStepName;
  if (!name) return [];
  const hit = props.draft.steps.find((s) => s.stepName === name || s.stepDetail?.stepName === name);
  return hit ? [Number(hit.id)] : [];
});

const statusBar = computed<{
  label: string;
  brief: string;
  iconColor: string;
  textColor: string;
  icon: any;
}>(() => {
  const d = props.draft;
  if (d.expired) {
    return {label: '任务已过期', brief: '本地草稿已恢复，后端原探索任务已过期，请点击「重新探索」重新生成', iconColor: '#faad14', textColor: '#d48806', icon: IconExclamationCircleFill};
  }
  if (props.replaying) {
    return {label: '验证中', brief: '正在执行平台 Java 引擎回放验证…', iconColor: '#1677ff', textColor: '#4e5969', icon: IconInfoCircleFill};
  }
  if (d.running) {
    return {label: '探索中', brief: d.stage || 'AI 正在浏览器中探索…', iconColor: '#1677ff', textColor: '#4e5969', icon: IconInfoCircleFill};
  }
  if (d.status === 'FAILED') {
    return {label: '探索失败', brief: '浏览器探索执行失败，可点击「详情」查看原因', iconColor: '#ff4d4f', textColor: '#cf1322', icon: IconCloseCircleFill};
  }
  if (failedRound.value) {
    return {label: '回放未通过', brief: `回放未通过：失败于步骤「${failedRound.value.failedStepName || '未知步骤'}」`, iconColor: '#ff4d4f', textColor: '#cf1322', icon: IconCloseCircleFill};
  }
  if (d.dirty) {
    return {label: '待验证', brief: '尚未完成回放验证（保存时可选直接保存或先验证）', iconColor: '#faad14', textColor: '#86909c', icon: IconExclamationCircleFill};
  }
  if (d.status === 'VERIFIED' && d.report?.passed) {
    return {label: '验证通过', brief: `回放验证通过（耗时 ${(Number(d.durationMs || 0) / 1000).toFixed(1)}s）`, iconColor: '#52c41a', textColor: '#4e5969', icon: IconCheckCircleFill};
  }
  return {label: '未完成', brief: '尚未完成回放验证', iconColor: '#faad14', textColor: '#86909c', icon: IconExclamationCircleFill};
});

const statusIcon = computed(() => statusBar.value.icon);

const detailMessage = computed(() => {
  const d = props.draft;
  if (failedRound.value) {
    return `失败步骤：${failedRound.value.failedStepName || '未知步骤'}\n\n错误详情：\n${failedRound.value.errorMessage || '未知错误'}`;
  }
  if (d.status === 'FAILED') return d.errorMessage || d.mcpMessage || '未知错误';
  if (d.dirty) return '当前草稿尚未完成 Java 引擎回放验证。可点「回放验证」立即验证，或点「保存为场景」在弹窗中选择直接保存或先验证后保存。';
  if (d.mcpMessage && d.status !== 'VERIFIED') return d.mcpMessage;
  return '';
});

const locateFailed = () => {
  const id = failedStepIds.value[0];
  if (id == null || id === undefined) return;
  nestedRef.value?.openLocalStepEditor(id);
};

const handleLocateFromModal = () => {
  detailModalVisible.value = false;
  locateFailed();
};

// ===== 底部添加步骤栏：与正式场景一致的单行量宽 + 「更多操作」收纳 =====
const FOOTER_BTN_GAP = 8;
const actionsList = computed<DraftFooterAction[]>(() => props.footerActions || []);
const actionsDisabled = computed(() => props.draft.running || !!props.saving || !!props.replaying);
const draftFooterBarRef = ref<HTMLElement | null>(null);
const draftMeasureBarRef = ref<HTMLElement | null>(null);
const actionWidths = ref<number[]>([]);
const moreBtnWidth = ref(0);
const visibleActionCount = ref(Number.MAX_SAFE_INTEGER);

const overflowActions = computed<DraftFooterAction[]>(() => {
  if (visibleActionCount.value >= actionsList.value.length) return [];
  return actionsList.value.slice(visibleActionCount.value);
});

const childMenuItems = (action: DraftFooterAction) =>
    (action.children || []).map((child) => ({key: child.label, label: child.label}));

const runChildAction = (action: DraftFooterAction, {key}: { key: string }) => {
  action.children?.find((child) => child.label === key)?.onClick?.();
};

const overflowMenuItems = computed(() => overflowActions.value.map((action) => ({
  key: action.key,
  label: action.label,
  children: action.children
      ? action.children.map((child) => ({key: `${action.key}:${child.label}`, label: child.label}))
      : undefined,
})));

const handleOverflowMenuClick = ({key}: { key: string }) => {
  const raw = String(key);
  const idx = raw.indexOf(':');
  if (idx < 0) {
    overflowActions.value.find((action) => action.key === raw)?.onClick?.();
    return;
  }
  const action = overflowActions.value.find((item) => item.key === raw.slice(0, idx));
  action?.children?.find((child) => child.label === raw.slice(idx + 1))?.onClick?.();
};

const updateVisibleActionCount = () => {
  const bar = draftFooterBarRef.value;
  if (!bar || actionWidths.value.length === 0) return;
  const containerWidth = bar.clientWidth;
  if (containerWidth <= 0) return;
  const widths = actionWidths.value;
  let used = 0;
  let count = widths.length;
  for (let i = 0; i < widths.length; i++) {
    const itemWidth = widths[i] + FOOTER_BTN_GAP;
    const reserve = i === widths.length - 1 ? 0 : moreBtnWidth.value + FOOTER_BTN_GAP;
    if (used + itemWidth + reserve > containerWidth) {
      count = i;
      break;
    }
    used += itemWidth;
  }
  visibleActionCount.value = count;
};

const measureFooterActions = async () => {
  await nextTick();
  const bar = draftMeasureBarRef.value;
  if (!bar) return;
  const items = Array.from(bar.querySelectorAll('.footer-measure-item')) as HTMLElement[];
  if (items.length === 0) return;
  const moreItem = bar.querySelector('.footer-measure-more') as HTMLElement | null;
  moreBtnWidth.value = moreItem ? moreItem.offsetWidth : 0;
  actionWidths.value = items
      .filter((el) => !el.classList.contains('footer-measure-more'))
      .map((el) => el.offsetWidth);
  updateVisibleActionCount();
};

let draftFooterResizeObserver: ResizeObserver | null = null;

watch(() => draftFooterBarRef.value, (el) => {
  if (draftFooterResizeObserver) {
    draftFooterResizeObserver.disconnect();
    draftFooterResizeObserver = null;
  }
  if (el) {
    measureFooterActions();
    draftFooterResizeObserver = new ResizeObserver(() => updateVisibleActionCount());
    draftFooterResizeObserver.observe(el);
  }
}, {flush: 'post', immediate: true});

watch(actionsList, () => {
  visibleActionCount.value = Number.MAX_SAFE_INTEGER;
  measureFooterActions();
}, {deep: true});

onBeforeUnmount(() => {
  if (draftFooterResizeObserver) {
    draftFooterResizeObserver.disconnect();
    draftFooterResizeObserver = null;
  }
});
</script>

<style scoped>
.ai-draft-workspace {
  display: flex;
  flex-direction: column;
  width: 100%;
  height: 100%;
  min-height: 0;
  min-width: 0;
  overflow: hidden;
  background: #fff;
}
.ai-draft-header {
  flex-shrink: 0;
  padding: 14px 20px 10px;
  background: #fff;
  border-bottom: 1px solid #f0f0f0;
}
.ai-draft-header-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}
.ai-draft-mini-tip {
  flex-shrink: 0;
  margin: 6px 20px 2px;
  min-height: 24px;
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  line-height: 20px;
}
.ai-draft-mini-text {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
}
.ai-draft-detail-pre {
  margin-top: 6px;
  padding: 10px 12px;
  border-radius: 6px;
  background: #f7f8fa;
  font-size: 12px;
  color: #4e5969;
  max-height: 320px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
  font-family: inherit;
  line-height: 1.6;
}
.ai-draft-steps-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  background: #fff;
}
.ai-draft-footer-wrap {
  flex-shrink: 0;
  background: #fff;
  padding: 6px 12px 10px;
}
.step-footer-card {
  margin: 0;
  padding: 10px 12px;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
}
.footer-btn-bar {
  display: flex;
  align-items: center;
  flex-wrap: nowrap;
  gap: 8px;
  overflow: hidden;
}
.footer-measure-bar {
  position: absolute;
  height: 0;
  overflow: hidden;
  visibility: hidden;
  pointer-events: none;
  white-space: nowrap;
  display: flex;
  gap: 8px;
}
.footer-measure-item {
  flex-shrink: 0;
}
</style>
