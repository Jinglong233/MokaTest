<template>
  <div class="workbench-page" v-if="projectStore.hasProjectSelected">
    <Breadcrumb :items="['menu.qa.aiWorkbench']" />
    <div class="copilot-shell" :class="{ 'preview-open': !!previewTarget, 'api-gen-open': previewTarget?.kind === 'apiCaseGenerate', 'browser-live-open': previewTarget?.kind === 'browserLive' }">
      <!-- 对话面板 -->
      <div class="copilot-panel">
        <div class="copilot-panel-inner">
          <div class="copilot-header">
            <span class="copilot-heading">✨ {{ $t('qa.ai.workbench.copilotName') }}</span>
            <div class="copilot-head-actions">
              <Popover
                trigger="click"
                placement="bottomRight"
                :open="historyOpen"
                :overlay-style="{ width: '300px', padding: 0 }"
                @open-change="onHistoryOpenChange"
              >
                <template #content>
                  <div class="copilot-history">
                    <Spin :spinning="sessionsLoading">
          <Conversations
                        class="copilot-history-list"
            :items="conversationItems"
            :active-key="activeConversationKey"
            :creation="conversationCreation"
            :menu="conversationMenu"
            :styles="{ root: { padding: 0 } }"
                        @active-change="onHistoryConversationChange"
          />
        </Spin>
      </div>
                </template>
                <Button type="text" size="small" :title="$t('qa.ai.workbench.history')">
                  <template #icon><CommentOutlined /></template>
                </Button>
              </Popover>
              <Button type="text" size="small" :title="$t('qa.ai.workbench.newSession')" @click="newSession()">
                <template #icon><PlusOutlined /></template>
              </Button>
            </div>
          </div>

          <Splitter class="chat-main-splitter" style="width: 100%">
            <SplitterPanel key="chat" default-size="45%" :min="320">
              <div class="chat-pane-col">
                <div class="copilot-body">
                  <AiChatPanel
                      :messages="messages"
                      :generating="generating"
                      :suggestions="suggestions"
                      @suggestion="useSuggestion"
                      @cardEvent="onCardEvent"
                      @focus-input="senderRef?.focus?.()"
                  />
                </div>

                <div class="copilot-sender">
                  <div v-if="anchor" class="anchor-context">
                    <Tag
                        color="processing"
                        closable
                        :title="`${anchor.code} ${anchor.title}`"
                        @close="setAnchor(null)"
                    >
                      <ThunderboltOutlined class="anchor-context-icon" />
                      <span class="anchor-context-text">{{ $t('qa.ai.workbench.anchorChip', { code: anchor.code }) }}</span>
                    </Tag>
                  </div>
                  <div v-if="!uiAutoFormVisible && uiAutoFormChipVisible" class="anchor-context">
                    <Tag color="blue" closable @close.stop="closeUiAutoFormDraft">
                      <CompassOutlined class="anchor-context-icon" />
                      <span class="anchor-context-text uaf-chip-text" title="点击继续填写 UI 自动化表单" @click="openUiAutoForm()">UI 自动化表单（点击继续填写）</span>
                    </Tag>
                  </div>
                  <UiAutomationForm
                      v-if="uiAutoFormVisible"
                      :key="uiAutoFormRenderKey"
                      :initial-values="uiAutoFormDraft"
                      :submitting="generating"
                      @submit="onUiAutomationSubmit"
                      @collapse="onUiAutomationCollapse"
                  />
                  <Sender
                      v-else
                      ref="senderRef"
                      v-model:value="inputText"
                      :loading="generating"
                      :placeholder="$t('qa.ai.workbench.inputPlaceholder')"
                      @submit="onSenderSubmit"
                      @cancel="stopGenerating"
                  >
                    <template #header>
                      <SenderHeader
                          :open="attachmentsOpen"
                          :title="$t('qa.ai.workbench.attachmentTitle')"
                          :styles="{ content: { padding: 0 } }"
                          @open-change="onAttachmentsOpenChange"
                      >
                        <Attachments
                            :items="attachments"
                            :placeholder="attachmentPlaceholder"
                            :before-upload="beforeUploadAttachment"
                            :get-drop-container="() => senderRef?.nativeElement"
                            @change="onAttachmentChange"
                        />
                      </SenderHeader>
                    </template>
                    <template #prefix>
                      <Button type="text" title="添加附件" @click="toggleAttachments">
                        <template #icon><PaperClipOutlined /></template>
                      </Button>
                      <Button type="text" title="填写 UI 自动化表单" @click="openUiAutoFormFromInput">
                        <template #icon><CompassOutlined /></template>
                      </Button>
                    </template>
                  </Sender>
                </div>
              </div>
            </SplitterPanel>
            <SplitterPanel v-if="browserDraftTarget" key="draft" :min="360">
              <div class="draft-pane-col">
                <AiDraftWorkbench
                    ref="workbenchDraftWorkbenchRef"
                    :default-skip-verify="true"
                    :default-parent-id="0"
                    :show-close="true"
                    @saved="onAiDraftSavedInWorkbench"
                    @closed="onBrowserDraftClosed"
                    @draft-sync="onBrowserDraftSync"
                />
              </div>
            </SplitterPanel>
          </Splitter>
      </div>
    </div>

      <!-- 详情预览区：默认收起，点击对话卡片后从右侧同平面展开 -->
      <div class="preview-panel">
        <div class="preview-panel-inner">
          <RequirementPreviewPanel
            v-if="previewTarget?.kind === 'requirement'"
            :requirement="previewTarget.item"
            @close="closePreview"
            @generate="onPreviewGenerate"
            @review="onPreviewReview"
          />
          <CasePreviewPanel
            v-else-if="previewTarget?.kind === 'case'"
            :test-case="previewTarget.item"
            @close="closePreview"
          />
          <BugPreviewPanel
            v-else-if="previewTarget?.kind === 'bug'"
            :bug="previewTarget.item"
            @close="closePreview"
          />
          <ApiCaseTypeGenPanel
            v-else-if="previewTarget?.kind === 'apiCaseGenerate'"
            :key="previewTarget.item.apiId"
            :api-id="previewTarget.item.apiId"
            :api-label="previewTarget.item.label"
            :api-method="previewTarget.item.method"
            :api-base="apiGenBase"
            @close="closePreview"
          />
          <BrowserLivePanel
            v-else-if="previewTarget?.kind === 'browserLive'"
            :key="previewTarget.item.token"
            :token="previewTarget.item.token"
            :active="browserLiveActive(previewTarget.item.token)"
            :goal="browserLiveGoal(previewTarget.item.token)"
            @close="closePreview"
          />
        </div>
      </div>
    </div>

    <!-- AI 工作台全部操作在卡片内闭环，不再使用抽屉或弹窗 -->
  </div>
  <NoProjectPlaceholder v-else />
</template>

<script lang="ts">
  export default { name: 'AiWorkbench' };
</script>

<script setup lang="ts">
import { ref, computed, nextTick, onMounted, onBeforeUnmount, h, reactive, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { useRouter } from 'vue-router';
import { App, Button, Popover, Spin, Splitter, SplitterPanel, Tag } from 'antdv-next';
import {
  CloudUploadOutlined,
  CommentOutlined,
  CompassOutlined,
  PaperClipOutlined,
  PlusOutlined,
  ThunderboltOutlined,
} from '@ant-design/icons-vue';
import { Attachments, Conversations, Sender, SenderHeader } from '@antdv-next/x';
import { IconPlus, IconDelete } from '@/ui/icons';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import NoProjectPlaceholder from '@/components/no-project-placeholder/index.vue';
import AiChatPanel from './AiChatPanel.vue';
import UiAutomationForm from './UiAutomationForm.vue';
import type { UiAutomationSubmitParams } from './UiAutomationForm.vue';
import AiDraftWorkbench from '@/views/scene/component/AiDraftWorkbench.vue';
import type { AiBrowserStartParams } from '@/views/scene/component/useAiBrowserDraft';
import RequirementPreviewPanel from './preview/RequirementPreviewPanel.vue';
import CasePreviewPanel from './preview/CasePreviewPanel.vue';
import BugPreviewPanel from './preview/BugPreviewPanel.vue';
import BrowserLivePanel from './preview/BrowserLivePanel.vue';
import { BROWSER_LIVE_OPEN_EVENT } from '@/api/MyApi/aiBrowserExplore';
import ApiCaseTypeGenPanel from '@/components/ai-generate/ApiCaseTypeGenPanel.vue';
import { useProjectStore } from '@/store';
import { createAgentSession, listAgentSessions, deleteAgentSession, getAgentMessages, streamAgentChat, saveCardMessage, stopAgentChat, getStreamStatus, resumeStreamChat } from '@/api/MyApi/aiAgent';
import type { AgentChatBody } from '@/api/MyApi/aiAgent';
import { buildQueryCard, isQueryTool } from './cards/a2ui/buildQueryCard';

const { t } = useI18n();
const router = useRouter();
const { message, modal } = App.useApp();

const projectStore = useProjectStore();

const sessions = ref<any[]>([]);
const sessionsLoading = ref(false);
const currentSessionId = ref<string | null>(null);
const messages = ref<any[]>([]);
const inputText = ref('');
const generating = ref(false);
// 官方 Sender.Header 模式：回形针按钮控制附件面板开合；附件仅做前端演示
const attachments = ref<any[]>([]);
const attachmentsOpen = ref(false);
const historyOpen = ref(false);
// 详情预览：默认收起，点击对话卡片后从右侧同平面展开
type PreviewTarget = { kind: 'requirement' | 'case' | 'bug' | 'apiCaseGenerate' | 'browserLive'; item: any };
const previewTarget = ref<PreviewTarget | null>(null);
const browserDraftTarget = ref<{ key?: string | number; cardMsg: any; data: any } | null>(null);
const senderRef = ref<any>();
// 需求锚定：写操作（生成/评审）默认作用于锚定需求，未锚定时由意图识别或确认卡决定
type Anchor = { id: number; code: string; title: string };
const anchor = ref<Anchor | null>(null);
const uiAutoFormVisible = ref(false);
const uiAutoFormChipVisible = ref(false);
const uiAutoFormDraft = ref<Partial<AiBrowserStartParams>>({});
const uiAutoFormRenderKey = ref(0);
let suppressedUiIntentText = '';

function resetUiAutoFormState() {
  uiAutoFormVisible.value = false;
  uiAutoFormChipVisible.value = false;
  uiAutoFormDraft.value = {};
  suppressedUiIntentText = '';
}

function extractFirstUrl(text: string): string {
  const m = (text || '').match(/https?:\/\/[^\s，。；、"'<>）)]+/i);
  return m ? m[0] : '';
}

function shouldAutoOpenUiAutoForm(text: string): boolean {
  if (!text || text === suppressedUiIntentText) return false;
  if (/ui\s*自动化|浏览器自动化|浏览器探索|自动化探索/i.test(text)) return true;
  if (!extractFirstUrl(text)) return false;
  return /点击|填写|输入|登录|保存|提交|操作网页|页面流程|验证.{0,12}(出现|包含|显示)/.test(text);
}

function openUiAutoForm(preset?: Partial<AiBrowserStartParams>) {
  suppressedUiIntentText = '';
  uiAutoFormDraft.value = { ...uiAutoFormDraft.value, ...(preset || {}) };
  uiAutoFormRenderKey.value += 1;
  uiAutoFormVisible.value = true;
  uiAutoFormChipVisible.value = false;
}

function openUiAutoFormFromInput() {
  const raw = inputText.value.trim();
  const url = extractFirstUrl(raw);
  const preset: Partial<AiBrowserStartParams> = {};
  if (url) preset.startUrl = url;
  if (raw) preset.goal = raw;
  openUiAutoForm(preset);
}

function onSenderSubmit(value?: string) {
  const text = (value ?? inputText.value).trim();
  if (text && !generating.value && shouldAutoOpenUiAutoForm(text)) {
    const url = extractFirstUrl(text);
    openUiAutoForm({ ...(url ? { startUrl: url } : {}), goal: text });
    return;
  }
  sendMessage(value);
}

function onUiAutomationCollapse(values: AiBrowserStartParams) {
  suppressedUiIntentText = (inputText.value || values.goal).trim();
  uiAutoFormDraft.value = { ...values };
  uiAutoFormVisible.value = false;
  uiAutoFormChipVisible.value = !!(values.startUrl || values.goal || values.environmentId || values.authSceneId);
  nextTick(() => senderRef.value?.focus?.());
}

function closeUiAutoFormDraft() {
  uiAutoFormChipVisible.value = false;
  uiAutoFormDraft.value = {};
  suppressedUiIntentText = inputText.value.trim();
}

async function onUiAutomationSubmit(params: UiAutomationSubmitParams) {
  if (generating.value) return;
  localStorage.setItem('moka_ai_browser_last_url', params.startUrl);
  resetUiAutoFormState();
  const lines = [
    '请调用 run_browser_exploration 工具执行以下 UI 自动化浏览器探索任务：',
    `- startUrl（起始页面URL）：${params.startUrl}`,
    `- goal（操作步骤与预期结果）：${params.goal}`,
  ];
  if (params.environmentId != null) {
    lines.push(`- environmentId（运行环境ID）：${params.environmentId}`);
  }
  if (params.authSceneId != null) {
    lines.push(`- authSceneId（登录认证场景ID）：${params.authSceneId}`);
  }
  lines.push('请严格使用上述参数值调用工具，不要自行修改 startUrl、environmentId 或 authSceneId。');
  const cardData: Record<string, any> = {
    startUrl: params.startUrl,
    goal: params.goal,
  };
  if (params.environmentId != null) cardData.environmentId = params.environmentId;
  if (params.environmentName) cardData.environmentName = params.environmentName;
  if (params.authSceneId != null) cardData.authSceneId = params.authSceneId;
  if (params.authSceneName) cardData.authSceneName = params.authSceneName;
  await sendMessage(lines.join('\n'), { cardType: 'browser-explore-request', data: cardData });
}

function setAnchor(r: any | null) {
  anchor.value = r
    ? { id: Number(r.id ?? r.requirementId), code: r.reqCode || '', title: r.title || '' }
    : null;
}

// 主工作区仅保留按需预览：不再自动注册制品，也不再有画布标签

function openRequirementPreview(item: any) {
  if (!item) return;
  previewTarget.value = { kind: 'requirement', item: { ...item } };
}

function openCasePreview(item: any) {
  if (!item) return;
  previewTarget.value = { kind: 'case', item: { ...item } };
}

function openBugPreview(item: any) {
  if (!item) return;
  previewTarget.value = { kind: 'bug', item: { ...item } };
}

const apiGenBase = computed(() => {
  const t = previewTarget.value;
  if (!t || t.kind !== 'apiCaseGenerate') return undefined;
  return {
    apiName: t.item.name || t.item.label || '',
    requestMethod: t.item.method || 'GET',
    requestPath: t.item.path || '',
  };
});

function closePreview() {
  previewTarget.value = null;
  browserDraftTarget.value = null;
}

function closeBrowserDraft() {
  browserDraftTarget.value = null;
}

const workbenchDraftWorkbenchRef = ref<InstanceType<typeof AiDraftWorkbench> | null>(null);
let lastLoadedDraftCardUid: number | null = null;
let browserCardPersistTimer: ReturnType<typeof setTimeout> | null = null;

watch(browserDraftTarget, (cur, prev) => {
  if (prev?.cardMsg && prev.cardMsg !== cur?.cardMsg) prev.cardMsg._editing = false;
  if (cur?.cardMsg) {
    cur.cardMsg._editing = true;
  } else {
    lastLoadedDraftCardUid = null;
    if (browserCardPersistTimer) {
      clearTimeout(browserCardPersistTimer);
      browserCardPersistTimer = null;
    }
  }
});

function loadCardIntoWorkbench(cardMsg: any) {
  if (!cardMsg?.data) return;
  if (browserCardPersistTimer) {
    clearTimeout(browserCardPersistTimer);
    browserCardPersistTimer = null;
  }
  const data = cardMsg.data;
  lastLoadedDraftCardUid = cardMsg._uid ?? null;
  browserDraftTarget.value = { key: cardMsg._uid || Date.now(), cardMsg, data };
  nextTick(() => {
    workbenchDraftWorkbenchRef.value?.loadExternalDraft({
      goal: data.goal || '',
      startUrl: data.startUrl || '',
      steps: Array.isArray(data.steps) ? data.steps : [],
      storageStatePath: data.storageStatePath || undefined,
      environmentId: data.environmentId || undefined,
      authSceneId: data.authSceneId || undefined,
      savedSceneId: data.savedSceneId || undefined,
      savedFingerprint: data.savedFingerprint || undefined,
      defaultSkipVerify: true,
    });
  });
}

function openDraftForCard(cardMsg: any) {
  previewTarget.value = null;
  if (lastLoadedDraftCardUid != null && lastLoadedDraftCardUid === cardMsg._uid && browserDraftTarget.value) {
    nextTick(() => workbenchDraftWorkbenchRef.value?.activateWorkspace?.());
    return;
  }
  if (browserDraftTarget.value) {
    const st = workbenchDraftWorkbenchRef.value?.getUnsavedState?.();
    if (st?.dirty || st?.running) {
      modal.confirm({
        title: st.dirty ? '切换草稿卡片？' : '探索仍在进行中',
        content: st.dirty
          ? '当前右侧草稿有未保存的修改，切换到另一张卡片后这些修改将丢失。是否继续切换？'
          : '当前草稿的浏览器探索还在进行中，切换后将不再展示该任务进度。是否继续切换？',
        okText: '继续切换',
        cancelText: '取消',
        onOk: () => loadCardIntoWorkbench(cardMsg),
      });
      return;
    }
  }
  loadCardIntoWorkbench(cardMsg);
}

function onAiDraftSavedInWorkbench(payload: { sceneId: number; steps?: any[]; savedFingerprint?: string }) {
  const target = browserDraftTarget.value;
  const cardMsg = target?.cardMsg;
  if (cardMsg) {
    if (browserCardPersistTimer) {
      clearTimeout(browserCardPersistTimer);
      browserCardPersistTimer = null;
    }
    onPersistBrowserCard(cardMsg, {
      ...cardMsg.data,
      savedSceneId: payload.sceneId,
      savedFingerprint: payload.savedFingerprint,
      ...(Array.isArray(payload.steps) ? { steps: payload.steps } : {}),
    });
    if (target) target.data = cardMsg.data;
  }
}

function onBrowserDraftSync(payload: Record<string, any>) {
  const target = browserDraftTarget.value;
  const cardMsg = target?.cardMsg;
  if (!target || !cardMsg || !payload) return;
  const nextData = { ...cardMsg.data, ...payload };
  cardMsg.data = nextData;
  target.data = nextData;
  if (browserCardPersistTimer) clearTimeout(browserCardPersistTimer);
  browserCardPersistTimer = setTimeout(() => {
    browserCardPersistTimer = null;
    onPersistBrowserCard(cardMsg, cardMsg.data);
  }, 1200);
}

function onBrowserDraftClosed(payload?: { steps?: any[]; status?: string; verifiedAssertions?: number; savedSceneId?: number; savedFingerprint?: string }) {
  const target = browserDraftTarget.value;
  if (browserCardPersistTimer) {
    clearTimeout(browserCardPersistTimer);
    browserCardPersistTimer = null;
  }
  if (target?.cardMsg && payload) {
    const nextData: Record<string, any> = { ...target.cardMsg.data };
    if (Array.isArray(payload.steps)) nextData.steps = payload.steps;
    if (payload.status) nextData.status = payload.status;
    if (typeof payload.verifiedAssertions === 'number') nextData.verifiedAssertions = payload.verifiedAssertions;
    if (payload.savedSceneId) nextData.savedSceneId = payload.savedSceneId;
    if (payload.savedFingerprint) nextData.savedFingerprint = payload.savedFingerprint;
    onPersistBrowserCard(target.cardMsg, nextData);
    target.data = nextData;
  }
  closeBrowserDraft();
}

function onPreviewGenerate(item: any) {
  goCaseGen(Number(item?.requirementId ?? item?.id));
}

function onPreviewReview(item: any) {
  const reqId = Number(item?.requirementId ?? item?.id);
  if (!reqId) return;
  router.push({ name: 'AiReview', query: { reqId: String(reqId), from: 'AiWorkbench' } });
}

function onHistoryOpenChange(open: boolean) {
  historyOpen.value = open;
}

function onHistoryConversationChange(key: string) {
  historyOpen.value = false;
  onConversationChange(key);
}

const attachmentPlaceholder = (type: string): any =>
  type === 'drop'
    ? { title: t('qa.ai.workbench.dropFileHere') }
    : {
        icon: h(CloudUploadOutlined),
        title: t('qa.ai.workbench.attachmentsPlaceholder'),
        description: t('qa.ai.workbench.attachmentsPlaceholderDesc'),
      };

function toggleAttachments() {
  attachmentsOpen.value = !attachmentsOpen.value;
}

function onAttachmentsOpenChange(open: boolean) {
  attachmentsOpen.value = open;
}

/** 附件仅做前端演示，返回 false 阻止真实上传 */
function beforeUploadAttachment() {
  return false;
}

function onAttachmentChange(info: any) {
  attachments.value = info?.fileList || [];
}
let abortCtrl: AbortController | null = null;

// 消息稳定 key：index key 在中间插入消息时会导致 Vue 复用错 DOM
let msgUid = 0;
function pushMsg(msg: any) {
  msg._uid = ++msgUid;
  messages.value.push(msg);
}

// rAF 节流的 delta 追加：每帧最多追加一次，避免高频 delta 导致 markdown 重复解析卡顿
let pendingDelta = '';
let deltaRaf: number | null = null;

/** 同步刷新 pendingDelta 到消息（onDone/onError/onStopped 前必须调用，否则末尾 token 丢失） */
function flushPendingDelta() {
  if (deltaRaf !== null) { cancelAnimationFrame(deltaRaf); deltaRaf = null; }
  if (!pendingDelta) return;
  const last = messages.value[messages.value.length - 1];
  if (last && last.role === 'assistant' && !last._done) {
    last.content += pendingDelta;
  }
  pendingDelta = '';
}

function appendDelta(t: string) {
  pendingDelta += t;
  if (deltaRaf !== null) return;
  deltaRaf = requestAnimationFrame(() => {
    deltaRaf = null;
    const last = messages.value[messages.value.length - 1];
    if (last && last.role === 'assistant' && !last._done) {
      last.content += pendingDelta;
    } else {
      pushMsg({ role: 'assistant', content: pendingDelta, _done: false });
    }
    pendingDelta = '';
  });
}

/** 确保存在进行中的 assistant 消息，返回该消息 */
function ensureAssistant(sessionId?: string): any | null {
  if (sessionId != null && sessionId !== currentSessionId.value) return null;
  const last = messages.value[messages.value.length - 1];
  if (last && last.role === 'assistant' && !last._done) return last;
  const msg = { role: 'assistant', content: '', _done: false };
  pushMsg(msg);
  return msg;
}

/** 按 toolCallId 找到或创建工具步骤（同一工具调用的三帧关联到同一步） */
function toolStepOf(target: any, toolCallId: string, toolName?: string): any {
  if (!target.toolSteps) target.toolSteps = [];
  let step = target.toolSteps.find((s: any) => s.toolCallId === toolCallId);
  if (!step) {
    step = { toolCallId, tool: toolName || '', status: 'loading' };
    target.toolSteps.push(step);
  } else if (toolName && !step.tool) {
    step.tool = toolName;
  }
  return step;
}

/** 浏览器工具一旦开始执行，自动在右侧详情栏展开直播（结束不自动关，保留最后一帧） */
function openBrowserLivePreview(token?: string, goal?: string) {
  if (!token) return;
  if (previewTarget.value?.kind === 'browserLive' && previewTarget.value.item.token === token) return;
  previewTarget.value = { kind: 'browserLive', item: { token, goal: goal || '' } };
}

const onOpenBrowserLive = (e: Event) => {
  const d = (e as CustomEvent<{ token?: string; goal?: string }>).detail;
  openBrowserLivePreview(d?.token, d?.goal);
};
onMounted(() => window.addEventListener(BROWSER_LIVE_OPEN_EVENT, onOpenBrowserLive));
onBeforeUnmount(() => window.removeEventListener(BROWSER_LIVE_OPEN_EVENT, onOpenBrowserLive));

function findBrowserToolStep(token: string): any {
  return messages.value.flatMap((m) => m?.toolSteps || [])
    .find((x: any) => x?.toolCallId === token && x?.tool === 'run_browser_exploration') || null;
}

function browserLiveActive(token: string): boolean {
  const s = findBrowserToolStep(token);
  return !!s && s.status === 'loading' && !s.error;
}

function browserLiveGoal(token: string): string {
  if (previewTarget.value?.kind === 'browserLive' && previewTarget.value.item.goal) return previewTarget.value.item.goal;
  return findBrowserToolStep(token)?.input?.goal || '';
}

function applyToolStart(target: any, info: { toolCallId: string; toolName: string }) {
  const step = toolStepOf(target, info.toolCallId, info.toolName);
  if (info.toolName) step.tool = info.toolName;
  step.status = 'loading';
  if (step.tool === 'run_browser_exploration') openBrowserLivePreview(step.toolCallId);
}

function applyToolInput(target: any, info: { toolCallId: string; toolName?: string; input?: any }) {
  const step = toolStepOf(target, info.toolCallId, info.toolName);
  if (info.toolName) step.tool = info.toolName;
  step.input = info.input;
  if (step.tool === 'run_browser_exploration') openBrowserLivePreview(step.toolCallId);
}

/** 卡片去重标识：A2UI 用工具调用 key，需求类按 requirementId，接口候选按首个接口 ID，草稿按用例名 */
function cardKey(cardType: string, data: any): string {
  if (data?.key) return `${cardType}:${data.key}`;
  if (data?.requirementId != null) return `${cardType}:${data.requirementId}`;
  if (Array.isArray(data?.apis)) return `${cardType}:${data.apis.map((a: any) => a?.id).join(',')}`;
  if (data?.caseName) return `${cardType}:${data.caseName}`;
  return cardType;
}

/** 向本轮回复追加卡片并持久化（历史还原传入 existingKeys 避免与已保存卡片重复） */
function appendCard(target: any, cardType: string, data: any, persist = true, existingKeys?: Set<string>): any | null {
  const key = cardKey(cardType, data);
  if (existingKeys?.has(key)) return null;
  if (!target._cards) target._cards = [];
  if (target._cards.some((c: any) => cardKey(c.cardType, c.data) === key)) return null;
  const card: any = {
    _uid: ++msgUid,
    role: 'card',
    cardType,
    data,
    _done: true,
  };
  target._cards.push(card);
  existingKeys?.add(key);
  if (persist && currentSessionId.value) {
    card._savePromise = saveCardMessage(currentSessionId.value, cardType, data)
      .then((res: any) => {
        if (res?.data) card._messageId = res.data;
      })
      .catch(() => {});
  }
  return card;
}

/** 按工具结果派生工作台卡片：查询结果转 A2UI 动态卡片，生成/评审入口、用例类型选择、接口用例入口、用例草稿 */
function attachToolCard(
  target: any,
  tool: string,
  rawResult: unknown,
  persist = true,
  existingKeys?: Set<string>,
  context: { input?: any; toolCallId?: string } = {},
) {
  let result: any = rawResult;
  if (typeof rawResult === 'string') {
    try {
      result = JSON.parse(rawResult);
    } catch {
      return;
    }
  }
  if (!result) return;
  if (isQueryTool(tool)) {
    const card = buildQueryCard(tool, result, context);
    if (card) appendCard(target, 'a2ui', card, false, existingKeys);
    return;
  }
  if (tool === 'run_browser_exploration') {
    if (result.status) {
      appendCard(target, 'browser-explore', result, true, existingKeys);
    }
  } else if (tool === 'start_case_generation') {
    if (result.mode === 'casegen' && result.requirementId) {
      appendCard(target, 'casegen-workflow', {
        requirementId: result.requirementId,
        reqCode: result.reqCode || '',
        title: result.title || '',
        caseCount: result.caseCount ?? null,
      }, persist, existingKeys);
    }
  } else if (tool === 'start_requirement_review') {
    if (result.mode === 'review' && result.requirementId) {
      appendCard(target, 'review-entry', {
        requirementId: result.requirementId,
        reqCode: result.reqCode || '',
        title: result.title || '',
        lastScore: result.lastScore ?? null,
        lastTime: result.lastTime ?? null,
        lastStatus: result.lastStatus ?? null,
      }, persist, existingKeys);
    }
  } else if (tool === 'start_api_case_generation') {
    if (result.apiId) {
      appendCard(target, 'api-candidates', {
        apis: [{ id: result.apiId, name: result.name, method: result.method, path: result.path }],
      }, persist, existingKeys);
      if (persist) {
        openApiCaseGenerate({ id: result.apiId, name: result.name, method: result.method, path: result.path });
      }
    }
  } else if (tool === 'create_test_case') {
    if (result.caseName) {
      appendCard(target, 'case-draft', result, persist, existingKeys);
    }
  }
}

function applyToolResult(target: any, info: {
  toolCallId: string;
  toolName?: string;
  output?: { duration?: number; error?: boolean; result?: string } & Record<string, any>;
}) {
  const out = info.output || {};
  const step = toolStepOf(target, info.toolCallId, info.toolName);
  if (info.toolName) step.tool = info.toolName;
  step.error = !!out.error;
  step.status = out.error ? 'error' : 'success';
  if (out.duration != null) step.duration = out.duration;
  if (out.result !== undefined) step.result = out.result;
  if (!out.error && out.result !== undefined) {
    attachToolCard(target, step.tool, out.result, true, undefined, { input: step.input, toolCallId: step.toolCallId });
  }
}

/** 历史消息的工具步骤还原为与实时流一致的步骤结构 */
/** 从历史 search_knowledge 工具结果还原引用来源（按 docId 去重，与实时 source-document 帧结构一致） */
function appendKnowledgeCitations(msg: any, rawResult: unknown) {
  let hits: any = rawResult;
  if (typeof rawResult === 'string') {
    try {
      hits = JSON.parse(rawResult);
    } catch {
      return;
    }
  }
  if (!Array.isArray(hits) || !hits.length) return;
  if (!msg.citations) msg.citations = [];
  const seen = new Set<string>(msg.citations.map((c: any) => c.sourceId || c.title));
  for (const hit of hits) {
    const docId = Number(hit?.docId);
    const title = hit?.title;
    if (!title || !Number.isInteger(docId) || docId <= 0) continue;
    const sourceId = `doc:${docId}`;
    if (seen.has(sourceId)) continue;
    seen.add(sourceId);
    msg.citations.push({
      sourceId,
      title,
      ...(hit.docType ? {docType: hit.docType} : {}),
    });
  }
}

function restoreToolSteps(rawSteps: any[]): any[] {
  return (rawSteps || []).map((s: any, i: number) => {
    const step: any = {
      toolCallId: s.toolCallId || `tool-${i}`,
      tool: s.toolName || '',
      status: s.error ? 'error' : 'success',
      error: !!s.error,
    };
    if (s.input !== undefined) step.input = s.input;
    if (s.result !== undefined) step.result = s.result;
    return step;
  });
}

const suggestions = computed(() => [
  { label: t('qa.ai.workbench.suggestion1'), description: t('qa.ai.workbench.suggestion1Desc') },
  { label: t('qa.ai.workbench.suggestion3'), description: t('qa.ai.workbench.suggestion3Desc') },
  { label: t('qa.ai.workbench.suggestion6'), description: t('qa.ai.workbench.suggestion6Desc') },
]);

// ==================== 会话管理 ====================
const conversationItems = computed<any[]>(() =>
  sessions.value.map((s: any) => ({
    key: String(s.id),
    label: h('div', { class: 'conv-label' }, [
      h('span', { class: 'conv-title' }, s.title || t('qa.ai.workbench.newSession')),
      h('span', { class: 'conv-meta' }, s.updateTime?.slice(0, 16) || ''),
    ]),
  }))
);
const activeConversationKey = computed(() =>
  currentSessionId.value != null ? String(currentSessionId.value) : undefined
);
const conversationCreation = computed<any>(() => ({
  label: t('qa.ai.workbench.newSession'),
  icon: h(IconPlus),
  onClick: () => newSession(),
}));
const conversationMenu = (item: any) => ({
  items: [
    { key: 'delete', label: t('qa.ai.workbench.deleteSession'), icon: h(IconDelete), danger: true },
  ],
  onClick: ({ key, domEvent }: any) => {
    domEvent?.stopPropagation?.();
    if (key !== 'delete') return;
    const s = sessions.value.find((x: any) => String(x.id) === item.key);
    if (s) confirmDeleteSession(s);
  },
});

function confirmDeleteSession(s: any) {
  modal.confirm({
    title: t('qa.ai.workbench.deleteSessionConfirm'),
    okText: t('qa.ai.common.ok'),
    cancelText: t('qa.ai.common.cancel'),
    okType: 'danger',
    onOk: () => deleteSession(s),
  });
}

function onConversationChange(key: string) {
  if (String(currentSessionId.value) === key) return;
  const s = sessions.value.find((x: any) => String(x.id) === key);
  if (s) selectSession(s);
}

function useSuggestion(text: string) {
  inputText.value = text;
}

// ==================== 卡片事件（AiChatPanel fallback 卡片经 cardEvent 回传） ====================
function openApiCaseGenerate(api: any) {
  if (!api?.id) return;
  const label = [api.method, api.name].filter(Boolean).join(' ') || api.path || '';
  previewTarget.value = { kind: 'apiCaseGenerate', item: { apiId: api.id, label, name: api.name || '', method: api.method || 'GET', path: api.path || '' } };
}

function goCaseGen(reqId: number) {
  if (!reqId) return;
  router.push({ name: 'AiCaseGen', query: { reqId: String(reqId), from: 'AiWorkbench' } });
}

function onPersistBrowserCard(cardMsg: any, data: any) {
  if (!cardMsg || !data) return;
  cardMsg.data = data;
  const sessionId = currentSessionId.value;
  if (!sessionId) return;
  saveCardMessage(sessionId, 'browser-explore', data, cardMsg._messageId)
    .then((res: any) => {
      if (res?.data && !cardMsg._messageId) cardMsg._messageId = res.data;
    })
    .catch(() => {});
}

function onCardEvent(payload: any) {
  if (payload?.cardType === 'browser-explore') {
    const cardMsg = payload.msg;
    if (!cardMsg?.data) return;
    if (payload.action === 'preview') {
      openDraftForCard(cardMsg);
    }
    return;
  }
  // A2UI 查询结果卡片：预览/生成需求、选接口、打开知识文档
  if (payload?.cardType === 'a2ui') {
    const ctx = payload.context || {};
    if (payload.action === 'requirement-preview' && ctx.requirement) {
      openRequirementPreview(ctx.requirement);
      return;
    }
    if (payload.action === 'case-preview' && ctx.testCase) {
      openCasePreview(ctx.testCase);
      return;
    }
    if (payload.action === 'bug-preview' && ctx.bug) {
      openBugPreview(ctx.bug);
      return;
    }
    if (payload.action === 'requirement-generate' && ctx.requirement) {
      goCaseGen(Number(ctx.requirement.requirementId ?? ctx.requirement.id));
      return;
    }
    if (payload.action === 'api-select' && ctx.api?.id) {
      openApiCaseGenerate(ctx.api);
      return;
    }
    if (payload.action === 'knowledge-open' && ctx.docId != null) {
      const docId = Number(ctx.docId);
      if (Number.isInteger(docId) && docId > 0) {
        router.push({ name: 'KnowledgeEdit', query: { id: String(docId) } });
      }
      return;
    }
  }
  // 需求检索卡：预览 → 展开主区预览面板；生成用例 → 跳专用生成页
  if (payload?.cardType === 'requirement-results' && payload.requirement) {
    if (payload.action === 'preview') {
      openRequirementPreview(payload.requirement);
      return;
    }
    if (payload.action === 'generate') {
      goCaseGen(Number(payload.requirement.requirementId ?? payload.requirement.id));
      return;
    }
  }
  // 需求确认卡：写入锚定并跳转专用生成页（工作台不再内嵌生成画布）
  if (payload?.cardType === 'requirement-pick' && payload.requirement) {
    const req = payload.requirement;
    setAnchor({ id: req.requirementId, reqCode: req.reqCode, title: req.title });
    if (payload.msg?.data) payload.msg.data._picked = req.requirementId;
    goCaseGen(Number(req.requirementId));
    return;
  }
  // 接口候选卡片：直接唤起接口用例生成弹窗（不经过 LLM）
  if (payload?.cardType === 'api-candidates' && payload.api?.id) {
    openApiCaseGenerate(payload.api);
    return;
  }
  // 用例草稿卡入库成功：就地更新卡片数据并回写持久化（刷新后保持已保存态）
  if (payload?.cardType === 'case-draft' && payload.action === 'saved') {
    const cardMsg = payload.msg;
    if (cardMsg) cardMsg.data = payload.data;
    const sessionId = currentSessionId.value;
    if (sessionId) {
      (async () => {
        try {
          await cardMsg?._savePromise;
        } catch { /* 首次保存失败时按新建处理 */ }
        await saveCardMessage(sessionId, 'case-draft', payload.data, cardMsg?._messageId).catch(() => {});
      })();
    }
    return;
  }
}

async function loadSessions() {
  sessionsLoading.value = true;
  try {
    const res: any = await listAgentSessions();
    sessions.value = res.data || [];
  } catch { /* ignore */ } finally {
    sessionsLoading.value = false;
  }
}

function newSession() {
  // 当前已是未使用的新会话（无消息且未在生成中）：阻止重复新建，直接提示并聚焦输入框
  if (!generating.value && messages.value.length === 0) {
    message.info('当前已是新会话，直接输入问题即可');
    resetUiAutoFormState();
    nextTick(() => senderRef.value?.focus?.());
    return;
  }
  // 切回本地未落库的新会话：复用 sendMessage 的懒创建逻辑，首条消息发出时才在后端建会话，避免产生空会话
  if (abortCtrl) { abortCtrl.abort(); abortCtrl = null; }
  if (deltaRaf !== null) { cancelAnimationFrame(deltaRaf); deltaRaf = null; }
  pendingDelta = '';
  generating.value = false;
  currentSessionId.value = null;
  messages.value = [];
  closePreview();
  anchor.value = null;
  resetUiAutoFormState();
  historyOpen.value = false;
  senderRef.value?.focus?.();
}

/** 拉取会话历史消息（后端已做重试投影，直接按返回顺序渲染） */
async function loadMessages(sessionId: string) {
  const res: any = await getAgentMessages(sessionId);
  const list = res.data || [];
  if (sessionId !== currentSessionId.value) return;
  const mapped = list.map((m: any) => {
    if (m.role === 'card') {
      let cardType = 'unknown';
      let data: any = {};
      try {
        const parsed = JSON.parse(m.content || '{}');
        cardType = parsed.cardType || cardType;
        data = parsed.data || {};
      } catch { /* 非法卡片 JSON 按空卡片渲染 */ }
      return { role: 'card', cardType, data, _done: true, _messageId: m.id, _uid: ++msgUid };
    }
    const msg: any = {
      role: m.role,
      content: m.content || '',
      thinking: m.thinking || '',
      toolName: m.toolName,
      toolResult: m.toolResult,
      _messageId: m.id,
      _error: !!m.errorMsg,
      _errorMsg: m.errorMsg,
      _done: true,
      _uid: ++msgUid,
    };
    if (Array.isArray(m.citations) && m.citations.length) {
      msg.citations = m.citations.map((c: any) => ({
        ...(c.sourceId ? {sourceId: c.sourceId} : {}),
        ...(c.title ? {title: c.title} : {}),
        ...(c.docType ? {docType: c.docType} : {}),
      }));
    }
    const steps = restoreToolSteps(m.toolSteps);
    if (steps.length) msg.toolSteps = steps;
    return msg;
  });
  // 先从工具步骤把卡片还原进所属 AI 回复内，避免独立气泡与回复文本割裂，同时还原知识库引用来源
  for (const msg of mapped) {
    if (msg.role !== 'assistant' || !msg.toolSteps) continue;
    for (const step of msg.toolSteps) {
      if (!step.error && step.result !== undefined) {
        if (step.tool === 'search_knowledge') {
          appendKnowledgeCitations(msg, step.result);
        }
        attachToolCard(msg, step.tool, step.result, false, undefined, { input: step.input, toolCallId: step.toolCallId });
      }
    }
  }
  // 匹配到 AI 回复内卡片的已保存卡片消息：回填更新数据与 _messageId 后并入该回复，不再单独渲染
  const folded = new Set<any>();
  mapped.forEach((item: any, idx: number) => {
    if (item.role !== 'card') return;
    const key = cardKey(item.cardType, item.data);
    let bestInner: any = null;
    let bestDist = Infinity;
    mapped.forEach((cand: any, candIdx: number) => {
      if (cand.role !== 'assistant' || !cand._cards?.length) return;
      const inner = cand._cards.find((c: any) => cardKey(c.cardType, c.data) === key && !c._mergedSaved);
      if (!inner) return;
      const dist = Math.abs(candIdx - idx);
      if (dist < bestDist) {
        bestDist = dist;
        bestInner = inner;
      }
    });
    if (bestInner) {
      bestInner.data = { ...bestInner.data, ...item.data };
      if (item._messageId) bestInner._messageId = item._messageId;
      bestInner._mergedSaved = true;
      folded.add(item);
    }
  });
  messages.value = mapped.filter((item: any) => !folded.has(item));
}

async function selectSession(s: any) {
  // 中断任何进行中的 SSE
  if (abortCtrl) { abortCtrl.abort(); abortCtrl = null; }
  // 清理 rAF pending delta，防止回调在会话切换后追加内容到新消息
  if (deltaRaf !== null) { cancelAnimationFrame(deltaRaf); deltaRaf = null; }
  pendingDelta = '';
  generating.value = false;

  currentSessionId.value = s.id;
  messages.value = [];
  closePreview();
  anchor.value = null;
  resetUiAutoFormState();
  // 推荐顺序：先探测生成状态，再拉历史消息；active 时接回恢复流
  let active = false;
  let activeMessageId: string | undefined;
  try {
    const statusRes: any = await getStreamStatus(s.id);
    active = !!statusRes.data?.active;
    activeMessageId = statusRes.data?.messageId;
  } catch { /* ignore */ }
  if (s.id !== currentSessionId.value) return;
  try {
    await loadMessages(s.id);
  } catch { /* ignore */ }
  if (s.id !== currentSessionId.value) return;
  if (active) {
    // 有进行中的回复：创建 assistant 占位消息，建立恢复 SSE 连接
    pushMsg({ role: 'assistant', content: '', _done: false, _messageId: activeMessageId });
    generating.value = true;
    resumeStream(s.id);
  }
}

async function deleteSession(s: any) {
  try {
    await deleteAgentSession(s.id);
    sessions.value = sessions.value.filter((x: any) => x.id !== s.id);
    if (currentSessionId.value === s.id) {
      currentSessionId.value = null;
      messages.value = [];
      closePreview();
      anchor.value = null;
      resetUiAutoFormState();
    }
  } catch {
    message.error(t('qa.ai.workbench.deleteFailed'));
  }
}

// ==================== 消息发送 ====================
async function sendMessage(value?: string, displayCard?: { cardType: string; data: any }) {
  const text = (value ?? inputText.value).trim();
  if (!text || generating.value) return;
  if (!displayCard && (text === 'mock' || text.includes('思考链'))) {
    inputText.value = '';
    playThinkingChainMock(text);
    return;
  }
  // 先置生成态：首个会话建会话期间即显示 loading，并阻止重复提交
  generating.value = true;
  // 无会话时自动创建（输入即开始，无需先点「新会话」）
  if (!currentSessionId.value) {
    try {
      const res: any = await createAgentSession();
      sessions.value.unshift(res.data);
      currentSessionId.value = res.data.id;
      messages.value = [];
    } catch {
      generating.value = false;
      message.error(t('qa.ai.workbench.createSessionFailed'));
      return;
    }
  }
  inputText.value = '';
  let pushedMsg: any;
  if (displayCard) {
    pushedMsg = { role: 'card', cardType: displayCard.cardType, data: displayCard.data, _done: true };
  } else {
    pushedMsg = { role: 'user', content: text };
  }
  pushMsg(pushedMsg);
  startStream(text, displayCard, pushedMsg);
}

// ==================== 思考链 Mock ====================

let mockTimers: number[] = [];

function stopMockTimers() {
  mockTimers.forEach((id) => clearTimeout(id));
  mockTimers = [];
}

/** 输入 mock 或「思考链」触发：模拟思考过程、工具调用链与最终回复 */
function playThinkingChainMock(text: string) {
  stopMockTimers();
  pushMsg({ role: 'user', content: text });
  const msg: any = reactive({
    role: 'assistant',
    content: '',
    thinking: '',
    toolSteps: [],
    _done: false,
  });
  pushMsg(msg);
  generating.value = true;
  const thinkingChunks = [
    '用户想看思考链的展示效果。',
    '先检索与登录相关的需求，确认可用的需求信息；',
    '再查询关联的测试用例，检查覆盖情况；',
    '最后整理结果并给出回答。',
  ];
  const runTools = () => {
    if (!generating.value) return;
    msg.toolSteps.push({
      toolCallId: 'mock-1',
      tool: 'search_requirements',
      status: 'loading',
      input: { keyword: '登录' },
    });
    mockTimers.push(window.setTimeout(() => {
      if (!generating.value) return;
      Object.assign(msg.toolSteps[0], {
        status: 'success',
        result: '{"total":2,"requirements":[{"id":1,"reqCode":"REQ-001","title":"用户登录支持短信验证码"}]}',
      });
      msg.toolSteps.push({
        toolCallId: 'mock-2',
        tool: 'search_cases',
        status: 'loading',
        input: { requirementId: 1 },
      });
      mockTimers.push(window.setTimeout(() => {
        if (!generating.value) return;
        Object.assign(msg.toolSteps[1], {
          status: 'success',
          result: '{"total":3,"cases":[{"id":101,"name":"手机号格式校验"},{"id":102,"name":"验证码错误提示"}]}',
        });
        msg.content = '已找到 **1 条登录相关需求** 和 **3 条关联测试用例**：\n\n- 需求 `REQ-001`：用户登录支持短信验证码\n- 用例：手机号格式校验、验证码错误提示、验证码过期重发\n\n需要继续查看详情或补充用例吗？';
        msg._done = true;
        generating.value = false;
      }, 800));
    }, 700));
  };
  let index = 0;
  const appendThinking = () => {
    if (!generating.value) return;
    if (index >= thinkingChunks.length) {
      runTools();
      return;
    }
    msg.thinking += thinkingChunks[index++];
    mockTimers.push(window.setTimeout(appendThinking, 350));
  };
  mockTimers.push(window.setTimeout(appendThinking, 300));
}

// ==================== Agent 对话（Vercel UI Message Stream v1） ====================

interface AgentStreamFlowOptions {
  sessionId: string;
  /** 发起前已推入的本地消息（用户气泡或展示卡片，流前校验失败时回滚） */
  rollbackUserMsg?: any;
  rollbackText?: string;
  rollbackCardData?: Record<string, any>;
}

function runAgentStream(body: AgentChatBody, opts: AgentStreamFlowOptions) {
  const streamSessionId = opts.sessionId;
  abortCtrl = new AbortController();

  streamAgentChat(
    body,
    {
      onStart: (info) => {
        if (streamSessionId !== currentSessionId.value) return;
        const target = ensureAssistant(streamSessionId);
        if (target && info?.messageId) target._messageId = info.messageId;
      },
      onDelta: (delta) => {
        if (streamSessionId !== currentSessionId.value) return;
        appendDelta(delta);
      },
      onReasoningDelta: (delta) => {
        if (streamSessionId !== currentSessionId.value) return;
        const target = ensureAssistant(streamSessionId);
        if (target) target.thinking = (target.thinking || '') + delta;
      },
      onToolStart: (info) => {
        if (streamSessionId !== currentSessionId.value) return;
        const target = ensureAssistant(streamSessionId);
        if (target) applyToolStart(target, info);
      },
      onToolInput: (info) => {
        if (streamSessionId !== currentSessionId.value) return;
        const target = ensureAssistant(streamSessionId);
        if (target) applyToolInput(target, info);
      },
      onToolResult: (info) => {
        if (streamSessionId !== currentSessionId.value) return;
        const target = ensureAssistant(streamSessionId);
        if (target) applyToolResult(target, info);
      },
      onCitations: (citations) => {
        if (streamSessionId !== currentSessionId.value) return;
        const target = ensureAssistant(streamSessionId);
        if (target) target.citations = citations;
      },
      onDone: () => {
        if (streamSessionId !== currentSessionId.value) return;
        flushPendingDelta();
        generating.value = false;
        const last = messages.value[messages.value.length - 1];
        if (last && last.role === 'assistant') last._done = true;
        loadSessions();
      },
      onStopped: () => {
        if (streamSessionId !== currentSessionId.value) return;
        flushPendingDelta();
        generating.value = false;
        const last = messages.value[messages.value.length - 1];
        if (last && last.role === 'assistant' && !last._done) {
          last._done = true;
          last._stopped = true;
        }
      },
      onError: (msg) => {
        if (streamSessionId !== currentSessionId.value) return;
        flushPendingDelta();
        generating.value = false;
        const errMsg = msg || t('qa.ai.workbench.generateFailed');
        const last = messages.value[messages.value.length - 1];
        if (last && last.role === 'assistant' && !last._done) {
          last._done = true;
          last._error = true;
          last._errorMsg = errMsg;
        } else if (last && last.role === 'assistant' && last._error) {
          if (!last._errorMsg) last._errorMsg = errMsg;
        } else {
          pushMsg({ role: 'assistant', content: '', _done: true, _error: true, _errorMsg: errMsg });
        }
        message.error(errMsg);
      },
      onRejected: (msg) => {
        // 流前校验失败（非 SSE）：用户消息未落库，回滚本地已推入消息并恢复输入
        if (streamSessionId !== currentSessionId.value) return;
        generating.value = false;
        if (opts.rollbackUserMsg) {
          const idx = messages.value.findIndex((m: any) => m._uid === opts.rollbackUserMsg._uid);
          if (idx >= 0) messages.value.splice(idx, 1);
          if (opts.rollbackText && !inputText.value) inputText.value = opts.rollbackText;
          if (opts.rollbackCardData) {
            uiAutoFormDraft.value = { ...opts.rollbackCardData };
            uiAutoFormChipVisible.value = true;
          }
        }
        message.error(msg || t('qa.ai.workbench.generateFailed'));
      },
    },
    abortCtrl.signal,
  );
}

function startStream(text: string, displayCard?: { cardType: string; data: any }, rollbackMsg?: any) {
  if (!currentSessionId.value) return;
  const streamSessionId = currentSessionId.value;
  generating.value = true;
  const lastMsg = messages.value[messages.value.length - 1];
  runAgentStream(
    {
      sessionId: streamSessionId,
      message: text,
      ...(displayCard ? { displayCardType: displayCard.cardType, displayCardData: displayCard.data } : {}),
    },
    {
      sessionId: streamSessionId,
      rollbackUserMsg: rollbackMsg ?? (lastMsg?.role === 'user' ? lastMsg : undefined),
      rollbackText: displayCard ? '' : text,
      rollbackCardData: displayCard?.data,
    },
  );
}

// ==================== 停止/继续 ====================

function stopGenerating() {
  stopMockTimers();
  // 先 flush 未刷新的 delta 到 content，再清理 rAF，确保已生成内容完整
  flushPendingDelta();
  // Agent 对话：先通知后端协作式取消（前端 abort 只断连接，后端 LLM 还在跑会烧 token）
  if (currentSessionId.value) stopAgentChat(currentSessionId.value).catch(() => {});
  if (abortCtrl) { abortCtrl.abort(); abortCtrl = null; }
  generating.value = false;
  const last = messages.value[messages.value.length - 1];
  if (last && last.role === 'assistant' && !last._done) {
    last._done = true;
    last._stopped = true;
    if (!last.content) last.content = t('qa.ai.workbench.stoppedContent');
  }
}

/** 断线恢复：首条 text-delta 为截至目前的全量文本（替换语义），后续增量追加 */
function resumeStream(sessionId: string) {
  abortCtrl = new AbortController();
  let firstDelta = true;
  let firstReasoning = true;
  resumeStreamChat(
    { sessionId },
    {
      onStart: (info) => {
        if (sessionId !== currentSessionId.value) return;
        const last = messages.value[messages.value.length - 1];
        if (last && last.role === 'assistant' && !last._done && info?.messageId) {
          last._messageId = info.messageId;
        }
      },
      onDelta: (delta) => {
        if (sessionId !== currentSessionId.value) return;
        if (firstDelta) {
          firstDelta = false;
          if (deltaRaf !== null) { cancelAnimationFrame(deltaRaf); deltaRaf = null; }
          pendingDelta = '';
          const target = ensureAssistant(sessionId);
          if (target) target.content = delta;
        } else {
          appendDelta(delta);
        }
      },
      onReasoningDelta: (delta) => {
        if (sessionId !== currentSessionId.value) return;
        const target = ensureAssistant(sessionId);
        if (!target) return;
        if (firstReasoning) {
          firstReasoning = false;
          target.thinking = delta;
        } else {
          target.thinking = (target.thinking || '') + delta;
        }
      },
      onToolStart: (info) => {
        if (sessionId !== currentSessionId.value) return;
        const target = ensureAssistant(sessionId);
        if (target) applyToolStart(target, info);
      },
      onToolInput: (info) => {
        if (sessionId !== currentSessionId.value) return;
        const target = ensureAssistant(sessionId);
        if (target) applyToolInput(target, info);
      },
      onToolResult: (info) => {
        if (sessionId !== currentSessionId.value) return;
        const target = ensureAssistant(sessionId);
        if (target) applyToolResult(target, info);
      },
      onCitations: (citations) => {
        if (sessionId !== currentSessionId.value) return;
        const target = ensureAssistant(sessionId);
        if (target) target.citations = citations;
      },
      onDone: () => {
        if (sessionId !== currentSessionId.value) return;
        flushPendingDelta();
        generating.value = false;
        const last = messages.value[messages.value.length - 1];
        if (last && last.role === 'assistant') last._done = true;
        loadSessions();
      },
      onStopped: () => {
        if (sessionId !== currentSessionId.value) return;
        flushPendingDelta();
        generating.value = false;
        const last = messages.value[messages.value.length - 1];
        if (last && last.role === 'assistant' && !last._done) {
          last._done = true;
          last._stopped = true;
          if (!last.content) last.content = t('qa.ai.workbench.stoppedContent');
        }
      },
      onError: (msg) => {
        if (sessionId !== currentSessionId.value) return;
        flushPendingDelta();
        generating.value = false;
        const last = messages.value[messages.value.length - 1];
        if (last && last.role === 'assistant' && !last._done) {
          last._done = true;
          last._error = true;
          last._errorMsg = msg || t('qa.ai.workbench.resumeFailed');
          message.error(last._errorMsg);
        } else {
          message.error(msg || t('qa.ai.workbench.resumeFailed'));
        }
      },
      onRejected: (msg) => {
        // 探测后生成恰好结束：回退到历史消息接口对齐展示
        if (sessionId !== currentSessionId.value) return;
        generating.value = false;
        if ((msg || '').includes('没有进行中的生成')) {
          loadMessages(sessionId).catch(() => {});
          return;
        }
        message.error(msg || t('qa.ai.workbench.resumeFailed'));
      },
    },
    abortCtrl.signal,
  );
}

/** Esc 收起预览（弹窗/抽屉打开时让位给它们） */
function onKeydown(e: KeyboardEvent) {
  if (e.key !== 'Escape' || !previewTarget.value) return;
  const overlay = document.querySelector('.ant-modal-wrap, .ant-drawer-open') as HTMLElement | null;
  if (overlay && overlay.offsetParent !== null) return;
  closePreview();
}

onMounted(() => {
  loadSessions();
  window.addEventListener('keydown', onKeydown);
});

onBeforeUnmount(() => {
  stopMockTimers();
  window.removeEventListener('keydown', onKeydown);
});
</script>

<style scoped>
.workbench-page {
  padding: 0 20px 20px;
  height: var(--page-container-height, calc(100vh - 60px));
  display: flex;
  flex-direction: column;
}
.copilot-shell {
  --preview-w: 480px;
  display: flex;
  flex: 1;
  min-height: 0;
  margin-top: 8px;
}
/* 预览区：默认收起，点击对话卡片后从右侧同平面展开 */
.preview-panel {
  width: 0;
  margin-left: 0;
  flex-shrink: 0;
  overflow: hidden;
  transition: width 0.25s ease, margin-left 0.25s ease;
}
.copilot-shell.preview-open .preview-panel {
  width: var(--preview-w);
  margin-left: 12px;
}
.preview-panel-inner {
  width: var(--preview-w);
  height: 100%;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  box-shadow: var(--ant-box-shadow-tertiary);
  overflow: hidden;
}
.copilot-shell.preview-open.api-gen-open {
  --preview-w: min(1020px, 64vw);
}
.copilot-shell.preview-open.browser-live-open {
  --preview-w: min(760px, 48vw);
}
.chat-main-splitter {
  flex: 1;
  min-height: 0;
}
.chat-pane-col {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.draft-pane-col {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border-left: 1px solid var(--ant-color-border-secondary);
}
.chat-main-splitter :deep(.ant-splitter-bar) {
  width: 6px;
}
@media (max-width: 1440px) {
  .copilot-shell.preview-open.api-gen-open { --preview-w: 62vw; }
}

@media (max-width: 1280px) {
  .copilot-shell { --preview-w: 400px; }
  .copilot-shell.preview-open.api-gen-open { --preview-w: 60vw; }
  .copilot-shell.preview-open.browser-live-open { --preview-w: 56vw; }
}
@media (max-width: 1024px) {
  .copilot-shell { --preview-w: 340px; }
}
.copilot-panel {
  flex: 1;
  min-width: 0;
  display: flex;
}
.copilot-panel-inner {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--ant-color-bg-container);
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  box-shadow: var(--ant-box-shadow-tertiary);
  overflow: hidden;
}
.copilot-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 8px 8px 16px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  flex-shrink: 0;
}
.copilot-heading { font-size: 14px; font-weight: 600; }
.copilot-head-actions { display: flex; align-items: center; }
.copilot-body {
  flex: 1;
  min-height: 0;
  display: flex;
  overflow: hidden;
}
.copilot-sender {
  flex-shrink: 0;
  padding: 4px 12px 12px;
}
.anchor-context { padding: 0 4px 6px; }
.anchor-context :deep(.ant-tag) {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  max-width: 260px;
  margin: 0;
}
.anchor-context-icon { font-size: 12px; }
.anchor-context-text { max-width: 190px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.uaf-chip-text { cursor: pointer; }
.sender-footer { display: flex; justify-content: flex-end; padding: 2px 4px 0; }

.copilot-history {
  height: 360px;
  padding: 8px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.copilot-history :deep(.ant-spin),
.copilot-history :deep(.ant-spin-container) {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
}
.copilot-history-list { flex: 1; min-height: 0; overflow: auto; }
.conv-label { display: flex; align-items: center; gap: 8px; width: 100%; min-width: 0; }
.conv-title { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; }
.conv-meta { flex-shrink: 0; font-size: 11px; color: var(--ant-color-text-tertiary); }
</style>
