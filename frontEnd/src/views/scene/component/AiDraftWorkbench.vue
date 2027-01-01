<template>
  <div v-if="draft && !workspaceVisible" style="padding: 8px 16px 0; flex-shrink: 0;">
    <Alert type="info" show-icon>
      <template #message>
        <Space :size="8" align="center" wrap>
          <span>{{ draft.running ? 'AI 浏览器探索后台进行中' : '有一份未保存的 AI 草稿' }}：{{ draft.sceneName }}</span>
          <Button type="link" size="small" style="padding: 0" @click="workspaceVisible = true">回到草稿工作台</Button>
        </Space>
      </template>
    </Alert>
  </div>

  <AiDraftWorkspace
      v-else-if="draft && workspaceVisible"
      :draft="draft"
      :footer-actions="draftFooterActions"
      :replaying="replaying"
      :saving="saving"
      :live-step-results="liveStepResults"
      :show-close="showClose"
      @patch-meta="manager.patchMeta"
      @replace-steps="manager.replaceSteps"
      @add-adjacent-step="onAddAdjacentStep"
      @replay="handleReplay"
      @open-scene-config="openSceneConfigModal"
      @open-save="openSaveModal"
      @save-as-new="handleSaveAsNew"
      @close-panel="handleClosePanel"
      @discard="handleDiscard"
      @re-explore="openReExploreDialog"
  />

  <AiBrowserExploreModal
      v-model:visible="paramModalVisible"
      :env-list="envList"
      :scene-tree="sceneTree"
      :initial-params="paramInitial"
      :starting="starting"
      @start="onParamStart"
  />

  <AiDraftSaveModal
      v-if="draft"
      v-model:visible="saveModalVisible"
      :default-name="draft.sceneName"
      :default-description="draft.description"
      :step-count="draft.steps.length"
      :verified-ready="!draft.dirty && draft.status === 'VERIFIED' && !!draft.report?.passed"
      :default-save-mode="draft.saveMode"
      :default-parent-id="draft.parentId"
      :default-target-scene-id="draft.targetSceneId"
      :default-sync-elements="draft.syncElements"
      :folder-options="folderList"
      :scene-tree="sceneTree"
      :saving="saving"
      :running="draft.running"
      :default-skip-verify="!!draft.skipVerifyDefault"
      :skip-verify-label="draft.external ? '直接保存（跳过回放验证）' : '强制保存（跳过保存前回放验证）'"
      @confirm="handleConfirmSave"
  />

  <AiDraftSceneConfigModal
      v-model:visible="sceneConfigModalVisible"
      :env-list="envList"
      :initial-setting="draft?.sceneSetting"
      :initial-environment-id="draft?.environmentId"
      @confirm="onSceneConfigConfirm"
  />

  <StepDetailDraw
      :width="520"
      v-model:visible="addDrawerVisible"
      :title="getStepTypeChinese(addDetail.stepType)"
      :form-fields="addFormConfig"
      :form-data="addDetail"
      :show-setting-tab="true"
      :scene-environment-id="draft?.environmentId"
      :submit-disabled="false"
      :disabled="false"
      @submit="onAddSubmit"
  />
</template>

<script lang="ts" setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { Alert, App, Button, Space } from 'antdv-next';
import AiDraftWorkspace from './AiDraftWorkspace.vue';
import AiDraftSaveModal, { type AiDraftSaveFormValues } from './AiDraftSaveModal.vue';
import AiDraftSceneConfigModal from './AiDraftSceneConfigModal.vue';
import AiBrowserExploreModal from './AiBrowserExploreModal.vue';
import StepDetailDraw from './StepDetailDraw.vue';
import { defaultDraftSetting, draftStepsFingerprint, serializeDraftSteps, useAiBrowserDraft, type AiBrowserStartParams } from './useAiBrowserDraft';
import type { RecordStepDraft } from '@/api/MyApi/record';
import { getStepConfig } from '@/schema/stepFormConfig/FormConfig';
import { createStep } from '@/types/dto/StepDetailDTO';
import { getStepTypeChinese } from '@/types/enum/StepType';
import { getEnvList } from '@/api/MyApi/environment';
import { getAllSceneList, getFolderList } from '@/api/MyApi/scene';
import { useProjectStore } from '@/store';
import useTeamStore from '@/store/modules/team';

defineOptions({ name: 'AiDraftWorkbench' });

const props = withDefaults(defineProps<{
  defaultParentId?: number;
  defaultSkipVerify?: boolean;
  showClose?: boolean;
}>(), {
  defaultParentId: 0,
  defaultSkipVerify: false,
  showClose: false,
});

const emit = defineEmits<{
  (e: 'saved', payload: { sceneId: number; mode: 'new' | 'append'; steps: RecordStepDraft[]; savedFingerprint?: string }): void;
  (e: 'closed', payload?: { steps?: RecordStepDraft[]; status?: string; verifiedAssertions?: number; savedSceneId?: number; savedFingerprint?: string }): void;
  (e: 'draft-sync', payload: { steps: RecordStepDraft[]; status?: string; verifiedAssertions?: number; dirty?: boolean; savedSceneId?: number; savedFingerprint?: string }): void;
  (e: 'workspaceActiveChange', active: boolean): void;
}>();

const { t } = useI18n();
const { message } = App.useApp();
const projectStore = useProjectStore();
const teamStore = useTeamStore();

const isEmbedded = computed(() => props.defaultSkipVerify);
const manager = useAiBrowserDraft({
  autoRestore: !isEmbedded.value,
  persistSession: !isEmbedded.value,
});
const { draft, workspaceVisible, replaying, liveStepResults, saving, starting } = manager;

const workspaceActive = computed(() => !!(draft.value && workspaceVisible.value));
watch(workspaceActive, (v) => emit('workspaceActiveChange', v), { immediate: true });

let syncTimer: ReturnType<typeof setTimeout> | null = null;
let lastSyncSignature = '';

function currentSyncSignature() {
  const d = draft.value;
  if (!d) return '';
  return `${d.status}|${d.verifiedAssertions}|${d.savedSceneId ?? ''}|${d.dirty ? 1 : 0}|${draftStepsFingerprint(d.steps || [])}`;
}

watch(currentSyncSignature, (sig) => {
  if (!sig) return;
  const hadPrev = !!lastSyncSignature;
  lastSyncSignature = sig;
  if (!hadPrev) return;
  if (syncTimer) clearTimeout(syncTimer);
  syncTimer = setTimeout(() => {
    syncTimer = null;
    const d = draft.value;
    if (!d) return;
    emit('draft-sync', {
      steps: serializeDraftSteps(d.steps || []),
      status: d.status,
      verifiedAssertions: d.verifiedAssertions,
      dirty: d.dirty,
      savedSceneId: d.savedSceneId,
      savedFingerprint: d.savedFingerprint,
    });
  }, 400);
});

onBeforeUnmount(() => {
  if (syncTimer) {
    clearTimeout(syncTimer);
    syncTimer = null;
  }
});

const envList = ref<any[]>([]);
const folderList = ref<any[]>([]);
const sceneTree = ref<any[]>([]);

const paramModalVisible = ref(false);
const paramInitial = ref<Partial<AiBrowserStartParams> | null>(null);
const paramParentId = ref<number | null>(null);
const saveModalVisible = ref(false);
const savingAsNew = ref(false);

async function loadResourceLists() {
  const pid = Number(projectStore.getProjectId || 0);
  const tasks: Promise<any>[] = [];
  if (teamStore.getTeamId) {
    tasks.push(getEnvList(Number(teamStore.getTeamId)).then((r: any) => { envList.value = r?.data || []; }).catch(() => {}));
  }
  if (pid) {
    tasks.push(getFolderList(String(pid), 'UI').then((r: any) => { folderList.value = r?.data || []; }).catch(() => {}));
    tasks.push(getAllSceneList(String(pid), 'UI').then((r: any) => { sceneTree.value = r?.data || []; }).catch(() => {}));
  }
  await Promise.allSettled(tasks);
}

async function openNewTaskDialog(parentId?: number, preset?: Partial<AiBrowserStartParams> | null) {
  paramParentId.value = parentId !== undefined ? Number(parentId) : (props.defaultParentId ?? null);
  paramInitial.value = preset ?? null;
  await loadResourceLists();
  paramModalVisible.value = true;
}

async function openReExploreDialog() {
  const d = draft.value;
  const preset: Partial<AiBrowserStartParams> | null = d
      ? { startUrl: d.startUrl, goal: d.goal, environmentId: d.environmentId, authSceneId: d.authSceneId }
      : null;
  await openNewTaskDialog(d?.parentId ?? props.defaultParentId, preset);
}

const onParamStart = async (params: AiBrowserStartParams) => {
  const defaultParentId = paramParentId.value !== null ? paramParentId.value : (props.defaultParentId ?? 0);
  const ok = await manager.startTask(params, defaultParentId);
  if (ok) {
    paramModalVisible.value = false;
    workspaceVisible.value = true;
  }
};

const loadExternalDraft = async (input: {
  goal?: string;
  startUrl?: string;
  steps: any[];
  sceneName?: string;
  description?: string;
  storageStatePath?: string;
  environmentId?: number;
  authSceneId?: number;
  defaultSkipVerify?: boolean;
  savedSceneId?: number;
  savedFingerprint?: string;
  defaultParentId?: number;
}) => {
  manager.loadExternal({
    ...input,
    defaultSkipVerify: input.defaultSkipVerify ?? props.defaultSkipVerify,
  });
  workspaceVisible.value = true;
  await loadResourceLists();
};

const deactivateWorkspace = () => {
  if (workspaceVisible.value) workspaceVisible.value = false;
};

async function handleReplay() {
  const ok = await manager.replayDraft();
  if (ok) message.success('回放验证通过');
  else message.warning('回放验证未通过，请查看失败提示（可点击「详情」查看完整报错）');
}

const sceneConfigModalVisible = ref(false);
const openSceneConfigModal = async () => {
  await loadResourceLists();
  sceneConfigModalVisible.value = true;
};
const onSceneConfigConfirm = (payload: { sceneSetting: Record<string, any>; environmentId?: number }) => {
  manager.patchSceneConfig(payload.sceneSetting, payload.environmentId);
  message.success('场景配置已保存，点「回放验证」将按该配置执行');
};

function openSaveModal() {
  savingAsNew.value = false;
  saveModalVisible.value = true;
}

function handleSaveAsNew() {
  savingAsNew.value = true;
  saveModalVisible.value = true;
}

async function handleConfirmSave(values: AiDraftSaveFormValues) {
  const isExternal = !!draft.value?.external;
  const asNewCopy = isExternal && (!!draft.value?.savedSceneId || savingAsNew.value);
  manager.patchMeta({
    saveMode: values.saveMode,
    sceneName: values.sceneName,
    parentId: values.parentId,
    targetSceneId: values.targetSceneId,
    description: values.description,
    syncElements: values.syncElements,
  });
  const sceneId = await manager.saveDraft(values.skipVerify, asNewCopy);
  if (sceneId && sceneId > 0) {
    saveModalVisible.value = false;
    savingAsNew.value = false;
    const savedSteps = serializeDraftSteps(draft.value?.steps || []);
    message.success(values.saveMode === 'append'
        ? `已追加到目标 UI 场景（ID：${sceneId}）`
        : `已保存到 UI 场景（ID：${sceneId}）`);
    if (!isExternal) manager.clearAfterSave();
    emit('saved', {
      sceneId,
      mode: values.saveMode,
      steps: savedSteps,
      savedFingerprint: draft.value?.savedFingerprint,
    });
  }
}

async function handleDiscard() {
  saveModalVisible.value = false;
  addDrawerVisible.value = false;
  await manager.discard();
  emit('closed');
}

function handleClosePanel() {
  saveModalVisible.value = false;
  addDrawerVisible.value = false;
  const steps = serializeDraftSteps(draft.value?.steps || []);
  emit('closed', {
    steps,
    status: draft.value?.status,
    verifiedAssertions: draft.value?.verifiedAssertions,
    savedSceneId: draft.value?.savedSceneId,
    savedFingerprint: draft.value?.savedFingerprint,
  });
}

// ===== 底部添加步骤栏按钮（外观与正式场景一致，全部走本地新增抽屉） =====
const openAddByType = (rawType: string, afterId?: number | null) => {
  insertAfterId = afterId ?? null;
  openAddDrawer(rawType);
};

const draftFooterActions = computed(() => [
  {
    key: 'browser', label: t('scene.action.browserOp'), icon: 'icon-compass', style: 'background-color:rgb(255, 230, 230)',
    children: [
      { label: t('scene.action.openPage'), onClick: () => openAddByType('open_page') },
      { label: t('scene.action.closePage'), onClick: () => openAddByType('close_page') },
      { label: t('scene.action.switchTab'), onClick: () => openAddByType('switch_tab') },
      { label: t('scene.action.forward'), onClick: () => openAddByType('forward') },
      { label: t('scene.action.back'), onClick: () => openAddByType('back') },
      { label: t('scene.action.refresh'), onClick: () => openAddByType('refresh') },
    ],
  },
  {
    key: 'mouse', label: t('scene.action.mouseOp'), icon: 'icon-interaction', style: 'background-color:rgb(230, 255, 230)',
    children: [
      { label: t('scene.action.click'), onClick: () => openAddByType('click') },
      { label: t('scene.action.hover'), onClick: () => openAddByType('hover') },
      { label: t('scene.action.drag'), onClick: () => openAddByType('drag') },
    ],
  },
  { key: 'keyboard', label: t('scene.action.keyboardOp'), icon: 'icon-command', style: 'background-color:rgb(230, 255, 255)', onClick: () => openAddByType('keyboard') },
  { key: 'assert', label: t('scene.action.assert'), icon: 'icon-check-circle', style: 'background-color:rgb(240, 230, 255)', onClick: () => openAddByType('assert') },
  { key: 'wait', label: t('scene.action.wait'), icon: 'icon-clock-circle', style: 'background-color:rgb(255, 255, 230)', onClick: () => openAddByType('wait') },
  { key: 'extract', label: t('scene.action.extract'), icon: 'icon-export', style: 'background-color:rgb(255, 230, 255)', onClick: () => openAddByType('extract') },
  { key: 'iframe', label: t('scene.action.iframe'), icon: 'icon-layout', style: 'background-color:rgb(255, 230, 240)', onClick: () => openAddByType('iframe') },
  { key: 'dialog', label: t('scene.action.dialog'), icon: 'icon-message', style: 'background-color:rgb(255, 230, 240)', onClick: () => openAddByType('dialog') },
]);

// ===== 新增步骤抽屉（编辑已有步骤由 NestedComponent 内置抽屉处理） =====
const addDrawerVisible = ref(false);
const addFormConfig = ref<any[]>([]);
const addDetail = ref<any>({});
let insertAfterId: number | null = null;

const onAddAdjacentStep = (el: any, stepType: string) => {
  if (String(stepType).toLowerCase() === 'api_request' || String(stepType).toLowerCase() === 'sql') {
    message.info('AI 草稿暂不支持直接添加接口/SQL步骤，保存为正式场景后可添加');
    return;
  }
  insertAfterId = el?.id != null ? Number(el.id) : null;
  openAddDrawer(stepType);
};

function openAddDrawer(rawType: string) {
  const lower = String(rawType).toLowerCase();
  const type = lower.toUpperCase();
  const base = JSON.parse(JSON.stringify(createStep(lower as any) || {}));
  base.stepType = type;
  base.stepName = base.stepName || getStepTypeChinese(type as any);
  base.setting = base.setting || defaultDraftSetting();
  base.assertList = Array.isArray(base.assertList) ? base.assertList : [];
  base.extractList = Array.isArray(base.extractList) ? base.extractList : [];
  delete base.parentId;
  addFormConfig.value = getStepConfig(type as any) || [];
  addDetail.value = base;
  addDrawerVisible.value = true;
}

const onAddSubmit = (detail: any) => {
  const type = String(detail.stepType || addDetail.value.stepType || '').toUpperCase();
  detail.stepType = type;
  detail.stepName = detail.stepName || getStepTypeChinese(type as any);
  const list = draft.value?.steps || [];
  const idx = insertAfterId != null ? list.findIndex((s: any) => Number(s.id) === insertAfterId) : -1;
  manager.insertStep(
      { stepType: type, stepName: detail.stepName, stepDetail: detail },
      idx >= 0 ? idx : undefined,
  );
};

function activateWorkspace() {
  if (draft.value) workspaceVisible.value = true;
}

function getUnsavedState() {
  return { dirty: !!draft.value?.dirty, running: !!draft.value?.running };
}

defineExpose({
  openNewTaskDialog,
  loadExternalDraft,
  deactivateWorkspace,
  activateWorkspace,
  getUnsavedState,
});
</script>
