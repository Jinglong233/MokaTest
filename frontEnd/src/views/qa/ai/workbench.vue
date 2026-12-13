<template>
  <XProvider :theme="xTheme" :locale="xLocale">
  <div class="workbench-page" v-if="projectStore.hasProjectSelected">
    <Breadcrumb :items="['menu.ai', 'menu.qa.aiWorkbench']" />
    <div class="copilot-shell" :class="{ 'preview-open': !!previewReq }">
      <!-- 需求预览区：默认收起，点击对话卡片「预览」后伸缩展开 -->
      <div class="preview-panel">
        <div class="preview-panel-inner">
          <RequirementPreviewPanel
            v-if="previewReq"
            :requirement="previewReq"
            @close="closePreview"
            @generate="onPreviewGenerate"
            @review="onPreviewReview"
          />
        </div>
      </div>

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

          <div class="copilot-body">
        <AiChatPanel
          :messages="messages"
          :generating="generating"
          :suggestions="suggestions"
          :skills="allSkills"
          @suggestion="useSuggestion"
          @cardEvent="onCardEvent"
        />
        </div>

          <div class="copilot-sender">
            <div v-if="anchor" class="anchor-context">
              <span class="anchor-context-chip" :title="`${anchor.code} ${anchor.title}`">
                <ThunderboltOutlined />
                <span class="anchor-context-text">{{ $t('qa.ai.workbench.anchorChip', { code: anchor.code }) }}</span>
                <button
                  type="button"
                  class="anchor-context-clear"
                  :title="$t('qa.ai.workbench.anchorClear')"
                  @click="setAnchor(null)"
                >×</button>
              </span>
            </div>
          <Sender
              ref="senderRef"
            v-model:value="inputText"
            :loading="generating"
              :placeholder="$t('qa.ai.workbench.inputPlaceholder')"
            @submit="sendMessage"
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
                    @change="onAttachmentChange"
                />
                </SenderHeader>
              </template>
              <template #prefix>
                <Button type="text" @click="toggleAttachments">
                  <template #icon><PaperClipOutlined /></template>
                </Button>
              </template>
              <template #footer>
                <div class="sender-footer">
                  <SenderSwitch
                    :value="deepThink"
                    @change="onDeepThinkChange"
                  >
                    <template #checkedChildren>{{ $t('qa.ai.workbench.deepThink') }}</template>
                    <template #unCheckedChildren>{{ $t('qa.ai.workbench.quickMode') }}</template>
                  </SenderSwitch>
              </div>
            </template>
          </Sender>
        </div>
      </div>
    </div>
    </div>

    <!-- AI 工作台全部操作在卡片内闭环，不再使用抽屉 -->

    <!-- 接口候选卡片点击后直接唤起：接口用例生成弹窗（场景四，不经过 LLM） -->
    <AiGenerateChatModal ref="aiCaseModalRef" scene="apiCase" :entity-id="aiCaseApiId" />
  </div>
  <NoProjectPlaceholder v-else />
  </XProvider>
</template>

<script lang="ts">
  export default { name: 'AiWorkbench' };
</script>

<script setup lang="ts">
import { ref, reactive, computed, nextTick, onMounted, onBeforeUnmount, h } from 'vue';
import { useI18n } from 'vue-i18n';
import { useRouter } from 'vue-router';
import { App, Button, Popover, Spin } from 'antdv-next';
import { theme as antdTheme } from 'ant-design-vue';
import {
  CloudUploadOutlined,
  CommentOutlined,
  PaperClipOutlined,
  PlusOutlined,
  ThunderboltOutlined,
} from '@ant-design/icons-vue';
import { Attachments, Conversations, Sender, SenderHeader, SenderSwitch, XProvider, zh_CN as xZhCN, en_US as xEnUS } from 'ant-design-x-vue';
import { IconPlus, IconDelete } from '@/ui/icons';
import Breadcrumb from '@/components/breadcrumb/index.vue';
import NoProjectPlaceholder from '@/components/no-project-placeholder/index.vue';
import AiChatPanel from './AiChatPanel.vue';
import RequirementPreviewPanel from './preview/RequirementPreviewPanel.vue';
import AiGenerateChatModal from '@/components/ai-generate/AiGenerateChatModal.vue';
import { useAppStore, useProjectStore } from '@/store';
import { createAgentSession, listAgentSessions, deleteAgentSession, getAgentMessages, streamAgentChat, saveCardMessage, stopAgentChat, getStreamStatus, resumeStreamChat } from '@/api/MyApi/aiAgent';
import { listSkillDefinitions } from '@/api/MyApi/ai';
import { BRAND_PRIMARY } from '@/ui/antdv';

const { t, locale } = useI18n();
const router = useRouter();
const { message, modal } = App.useApp();

const appStore = useAppStore();
const projectStore = useProjectStore();

// X 组件主题：沿用全局亮暗模式，品牌色与 antdv-next 对齐
const xTheme = computed(() => ({
  algorithm: appStore.theme === 'dark' ? antdTheme.darkAlgorithm : antdTheme.defaultAlgorithm,
  token: {
    colorPrimary: appStore.theme === 'dark' ? BRAND_PRIMARY.dark : BRAND_PRIMARY.light,
    borderRadius: 6,
  },
}));
const xLocale = computed(() => (locale.value === 'en-US' ? xEnUS : xZhCN));

const sessions = ref<any[]>([]);
const sessionsLoading = ref(false);
const currentSessionId = ref<number | null>(null);
const messages = ref<any[]>([]);
const inputText = ref('');
const generating = ref(false);
// 官方 Sender.Header 模式：回形针按钮控制附件面板开合；附件仅做前端演示
const deepThink = ref(false);
const attachments = ref<any[]>([]);
const attachmentsOpen = ref(false);
const historyOpen = ref(false);
// 需求预览：默认收起，由对话卡片「预览」按钮触发伸缩展开
const previewReq = ref<any>(null);
const senderRef = ref<any>();
// 需求锚定：写操作（生成/评审）默认作用于锚定需求，未锚定时由意图识别或确认卡决定
type Anchor = { id: number; code: string; title: string };
const anchor = ref<Anchor | null>(null);

function setAnchor(r: any | null) {
  anchor.value = r
    ? { id: Number(r.id ?? r.requirementId), code: r.reqCode || '', title: r.title || '' }
    : null;
}

function anchorFromData(data: any) {
  const id = Number(data?.requirementId);
  if (!id) return;
  anchor.value = { id, code: data.reqCode || '', title: data.title || '' };
}

/** 会话恢复：从最近的确认卡回选结果恢复锚定 */
function restoreAnchorFromMessages() {
  if (anchor.value) return;
  for (let i = messages.value.length - 1; i >= 0; i--) {
    const m = messages.value[i];
    const picked = m?.data?._picked;
    if (m?.role === 'card' && m.cardType === 'requirement-pick' && picked) {
      const candidate = (m.data.candidates || []).find((c: any) => c.requirementId === picked);
      if (candidate) anchorFromData(candidate);
      return;
    }
  }
}

// 主工作区仅保留按需预览：不再自动注册制品，也不再有画布标签


function openPreview(item: any) {
  if (!item) return;
  previewReq.value = { ...item };
}

function closePreview() {
  previewReq.value = null;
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

const attachmentPlaceholder = (type: string) =>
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

function onDeepThinkChange(value: boolean) {
  deepThink.value = value;
}

/** 附件仅做前端演示，返回 false 阻止真实上传 */
function beforeUploadAttachment() {
  return false;
}

function onAttachmentChange(info: any) {
  attachments.value = info?.fileList || [];
}
let abortCtrl: AbortController | null = null;
// RAG 引用缓冲：onRetrieved 在首个 delta 之前触发，此时 assistant 消息还没建，先暂存再挂载
let pendingCitations: string[] | null = null;

// 消息稳定 key：index key 在中间插入工具卡片时会导致 Vue 复用错 DOM（v-html 渲染错乱）
let msgUid = 0;
function pushMsg(msg: any) {
  msg._uid = ++msgUid;
  messages.value.push(msg);
}

/** 把缓冲的引用挂到消息上（无缓冲则不动） */
function attachPendingCitations(msg: any) {
  if (msg && pendingCitations?.length) {
    msg.citations = pendingCitations;
    pendingCitations = null;
  }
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

function appendDelta(t: string, withCitations = false) {
  pendingDelta += t;
  if (deltaRaf !== null) return;
  deltaRaf = requestAnimationFrame(() => {
    deltaRaf = null;
    const last = messages.value[messages.value.length - 1];
    if (last && last.role === 'assistant' && !last._done) {
      last.content += pendingDelta;
      if (withCitations) attachPendingCitations(last);
    } else {
      const msg = { role: 'assistant', content: pendingDelta, _done: false, skillScene: boundSkillScene.value || undefined };
      pushMsg(msg);
      if (withCitations) attachPendingCitations(msg);
    }
    pendingDelta = '';
  });
}

/** 确保存在进行中的 assistant 消息（工具调用先于文本到达时用于承载 ThoughtChain） */
function currentAssistant(): any {
  const last = messages.value[messages.value.length - 1];
  if (last && last.role === 'assistant' && !last._done) return last;
  const msg = { role: 'assistant', content: '', _done: false, skillScene: boundSkillScene.value || undefined };
  pushMsg(msg);
  return msg;
}

// 快捷指令：选择器 UI 暂时移除，保留全量列表用于消息上的指令归因展示
const allSkills = ref<any[]>([]);           // 全量（含禁用，名称 fallback 用）
const selectedSkillScene = ref<string>('');

// §7.2 会话级绑定：已绑定的 skillScene（从 session 恢复）
const boundSkillScene = ref<string>('');
const skillBound = computed(() => !!boundSkillScene.value);

const suggestions = computed(() => [
  t('qa.ai.workbench.suggestion1'),
  t('qa.ai.workbench.suggestion2'),
  t('qa.ai.workbench.suggestion3'),
  t('qa.ai.workbench.suggestion4'),
  t('qa.ai.workbench.suggestion5'),
  t('qa.ai.workbench.suggestion6'),
]);

// ==================== 会话管理 ====================
const conversationItems = computed(() =>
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
const conversationCreation = computed(() => ({
  label: t('qa.ai.workbench.newSession'),
  icon: h(IconPlus),
  onClick: () => newSession(),
}));
const conversationMenu = (item: any) => ({
  items: [
    { key: 'delete', label: t('qa.ai.workbench.deleteSession'), icon: h(IconDelete), danger: true },
  ],
  onClick: ({ key }: any) => {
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
const aiCaseModalRef = ref<InstanceType<typeof AiGenerateChatModal>>();
const aiCaseApiId = ref(0);

function goCaseGen(reqId: number) {
  if (!reqId) return;
  router.push({ name: 'AiCaseGen', query: { reqId: String(reqId), from: 'AiWorkbench' } });
}

function onCardEvent(payload: any) {
  // 需求检索卡：预览 → 展开主区预览面板；生成用例 → 跳专用生成页
  if (payload?.cardType === 'requirement-results' && payload.requirement) {
    if (payload.action === 'preview') {
      openPreview(payload.requirement);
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
    if (payload.msg?.data) {
      payload.msg.data._picked = req.requirementId;
      if (currentSessionId.value && payload.msg._messageId) {
        saveCardMessage(currentSessionId.value, 'requirement-pick', payload.msg.data, payload.msg._messageId).catch(() => {});
      }
    }
    goCaseGen(Number(req.requirementId));
    return;
  }
  // 类型选择卡片：替用户发送明确消息，走正常 LLM 路由
  if (payload?.cardType === 'case-type-select') {
    inputText.value = payload.type === 'apiCase'
      ? t('qa.ai.workbench.genApiCases')
      : t('qa.ai.workbench.genFunctionCases');
    sendMessage();
    return;
  }
  // 接口候选卡片：直接唤起接口用例生成弹窗（不经过 LLM）
  if (payload?.cardType === 'api-candidates' && payload.api?.id) {
    aiCaseApiId.value = payload.api.id;
    nextTick(() => aiCaseModalRef.value?.open());
    return;
  }
  // 用例草稿卡入库成功：就地更新卡片数据并回写持久化（刷新后保持已保存态）
  if (payload?.cardType === 'case-draft' && payload.action === 'saved') {
    if (payload.msg) payload.msg.data = payload.data;
    if (currentSessionId.value) {
      saveCardMessage(currentSessionId.value, 'case-draft', payload.data, payload.msg?._messageId).catch(() => {});
    }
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

async function newSession() {
  try {
    const res: any = await createAgentSession();
    sessions.value.unshift(res.data);
    selectSession(res.data);
  } catch {
    message.error(t('qa.ai.workbench.createSessionFailed'));
  }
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
  boundSkillScene.value = '';
  selectedSkillScene.value = '';
  // §3.7② 会话能力快照：优先从 session 恢复绑定状态
  if (s.skillScene) {
    boundSkillScene.value = s.skillScene;
    selectedSkillScene.value = s.skillScene;
  }
  try {
    const res: any = await getAgentMessages(s.id);
    const list = res.data || [];
    // 兼容旧数据：session 无快照时从消息历史恢复
    if (!boundSkillScene.value) {
      const boundMsg = list.find((m: any) => m.role === 'user' && m.skillScene);
      if (boundMsg) {
        boundSkillScene.value = boundMsg.skillScene;
        selectedSkillScene.value = boundMsg.skillScene;
      }
    }
    messages.value = list.map((m: any) => {
      // 卡片消息从 content JSON 恢复
      if (m.role === 'card') {
        try {
          const parsed = JSON.parse(m.content);
          return { role: 'card', cardType: parsed.cardType, data: parsed.data, _done: true, _uid: ++msgUid, _messageId: m.id };
        } catch { return { role: 'card', cardType: 'unknown', data: {}, _done: true, _uid: ++msgUid, _messageId: m.id }; }
      }
      return {
        role: m.role,
        content: m.content || '',
        skillScene: m.skillScene,
        thinking: m.thinking,
        toolSteps: m.toolSteps,
        citations: m.citations,
        suggestions: m.suggestions,
        toolName: m.toolName,
        toolResult: m.toolResult,
        toolArgs: m.toolArgs,
        error: m.toolResult?.startsWith('{"error"') || (m.toolResult?.startsWith('工具 ') && m.toolResult?.includes('本次调用失败')) || m.toolResult === '工具不存在' || m.toolResult === '无权调用',
        _error: !!m.errorMsg, _errorMsg: m.errorMsg,
        _done: true, _pending: false, _collapsed: true, _uid: ++msgUid,
      };
    });
    // 历史里卡片是独立行，展示时全部并入同回合 AI 消息，避免回放后与回复割裂
    const merged: any[] = [];
    for (const m of messages.value) {
      if (m.role === 'card') {
        let host: any = null;
        for (let i = merged.length - 1; i >= 0; i--) {
          if (merged[i].role === 'user') break;
          if (merged[i].role === 'assistant') { host = merged[i]; break; }
        }
        if (!host) {
          host = { role: 'assistant', content: '', _done: true, _uid: ++msgUid };
          merged.push(host);
        }
        if (!host._cards) host._cards = [];
        host._cards.push(m);
        continue;
      }
      merged.push(m);
    }
    messages.value = merged;
    restoreAnchorFromMessages();
    // 旧版卡片兼容：旧数据可能有 drafts/genStreaming 等字段，CasegenEntryCard 会自动忽略
    // 检查是否有进行中的流式回复（断线恢复）
    try {
      const statusRes: any = await getStreamStatus(s.id);
      if (statusRes.data?.active) {
        // 有进行中的回复：创建 assistant 占位消息，建立恢复 SSE 连接
        pushMsg({ role: 'assistant', content: '', _done: false, _uid: ++msgUid, skillScene: boundSkillScene.value || undefined });
        generating.value = true;
        resumeStream(s.id);
        return;
      }
    } catch { /* ignore */ }
  } catch { /* ignore */ }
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
    }
  } catch {
    message.error(t('qa.ai.workbench.deleteFailed'));
  }
}

// ==================== 消息发送 ====================
async function sendMessage(value?: string) {
  const text = (value ?? inputText.value).trim();
  if (!text || generating.value) return;
  // 无会话时自动创建（输入即开始，无需先点「新会话」）
  if (!currentSessionId.value) {
    try {
      const res: any = await createAgentSession();
      sessions.value.unshift(res.data);
      currentSessionId.value = res.data.id;
      messages.value = [];
      boundSkillScene.value = '';
    } catch {
      message.error(t('qa.ai.workbench.createSessionFailed'));
      return;
    }
  }
  inputText.value = '';
  // §3.5 首次发送带 skill → 绑定会话；已绑定 → 后端校验一致性
  let scene = selectedSkillScene.value || undefined;
  if (scene && !skillBound.value) {
    boundSkillScene.value = scene; // 首次绑定
  }
  if (skillBound.value) {
    scene = boundSkillScene.value || undefined; // 已绑定：用绑定的值
  }
  pushMsg({ role: 'user', content: text, skillScene: scene });
  // 统一走 Agent 通道（快捷指令通过 skillScene 参数后端注入 system prompt）
  startStream(text, scene);
}

// ==================== Agent 模式（普通对话） ====================
/** 入口型卡片：作为 AI 消息的一部分展示，而不是回复结束后的独立气泡 */

/** 当前回合的 AI 消息（没有则补一条空消息承接卡片） */
function entryHostAssistant(): any {
  for (let i = messages.value.length - 1; i >= 0; i--) {
    const m = messages.value[i];
    if (m.role === 'user') break;
    if (m.role === 'assistant') return m;
  }
  const msg = reactive({
    role: 'assistant',
    content: '',
    _done: !generating.value,
    _uid: ++msgUid,
    skillScene: boundSkillScene.value || undefined,
  });
  pushMsg(msg);
  return msg;
}

function attachCard(cardType: string, data: any) {
  const card = reactive({
    role: 'card',
    cardType,
    data: data || {},
    _done: true,
    _uid: ++msgUid,
    _messageId: undefined as number | undefined,
  });
  const host = entryHostAssistant();
  if (!host._cards) host._cards = [];
  host._cards.push(card);
  if (currentSessionId.value) {
    saveCardMessage(currentSessionId.value, cardType, card.data)
      .then((res: any) => { card._messageId = res?.data; })
      .catch(() => {});
  }
  return card;
}

/** 卡片是否已存在（含并入 AI 消息的入口卡），避免同一意图重复下发 */
function hasEntryCard(cardType: string, requirementId?: number) {
  return messages.value.some((m: any) => {
    const match = (c: any) => c?.cardType === cardType
      && (requirementId == null || Number(c.data?.requirementId) === requirementId);
    return match(m) || (m._cards || []).some(match);
  });
}

/** 后端下发的交互卡片：并入本轮 AI 回复并持久化，选择后通过 messageId 原地更新 */
function renderStreamCard(data: any) {
  if (!data?.cardType) return;
  attachCard(data.cardType, data.data);
}

/** 需求检索结果卡（真实后端返回结构化 items 时使用；mock 走 card 事件） */
function pushRequirementResults(items: any[]) {
  if (hasEntryCard('requirement-results')) return;
  attachCard('requirement-results', { items });
}

function startStream(text: string, skillScene?: string) {
  if (!currentSessionId.value) return;
  const streamSessionId = currentSessionId.value; // 闭包捕获：回调时校验会话是否已切换
  generating.value = true;
  abortCtrl = new AbortController();
  streamAgentChat(
    { sessionId: streamSessionId, message: text, skillScene, anchorReqId: anchor.value?.id, anchorReqCode: anchor.value?.code },
    {
      onDelta: (t) => appendDelta(t, true),
      onToolEnd: (data) => {
        // 工具结果进 ThoughtChain，不再拼接进 markdown
        const toolMsg = currentAssistant();
        if (!toolMsg.toolSteps) toolMsg.toolSteps = [];
        toolMsg.toolSteps.push({
          tool: data.tool,
          result: data.result,
          duration: data.duration,
          error: !!data.error,
        });
        attachPendingCitations(toolMsg);
        // Agent 识别到生成意图 → 入口卡片并入本轮回复（状态橱窗+跳转入口，不包含生成逻辑）
        if (data.tool === 'start_case_generation' && data.result) {
          try {
            const summary = typeof data.result === 'string' ? JSON.parse(data.result) : data.result;
            if (summary.mode === 'casegen' && summary.requirementId) {
              if (hasEntryCard('casegen-workflow')) {
                            return;
              }
              attachCard('casegen-workflow', { requirementId: summary.requirementId, reqCode: summary.reqCode || '', title: summary.title || '', caseCount: summary.caseCount ?? null });
                      }
          } catch { /* ignore */ }
        }
        // Agent 识别到评审意图 → 评审入口卡片并入本轮回复
        if (data.tool === 'start_requirement_review' && data.result) {
          try {
            const summary = typeof data.result === 'string' ? JSON.parse(data.result) : data.result;
            if (summary.mode === 'review' && summary.requirementId) {
              if (hasEntryCard('review-entry', summary.requirementId)) {
                            return;
              }
              attachCard('review-entry', { requirementId: summary.requirementId, reqCode: summary.reqCode || '', title: summary.title || '', lastScore: summary.lastScore ?? null, lastTime: summary.lastTime || null, lastStatus: summary.lastStatus || null });
                      }
          } catch { /* ignore */ }
        }
        // 需求检索结果 → 结构化需求项推结果卡（可预览）；纯文本结果仍只进工具链
        if (data.tool === 'search_requirements' && data.result) {
          try {
            const parsed = typeof data.result === 'string' ? JSON.parse(data.result) : data.result;
            const items = Array.isArray(parsed) ? parsed : parsed?.items;
            if (Array.isArray(items) && items.length) pushRequirementResults(items);
          } catch { /* ignore */ }
        }
        // 生成用例意图但类型不明 → 推类型选择卡片
        if (data.tool === 'ask_case_gen_type') {
          const ctCard = reactive({
            role: 'card',
            cardType: 'case-type-select',
            data: {},
            _done: true,
          });
          pushMsg(ctCard);
          if (currentSessionId.value) saveCardMessage(currentSessionId.value, 'case-type-select', ctCard.data).catch(() => {});
              }
        // 接口用例意图 → 推接口候选卡片；无候选时推文本提示
        if (data.tool === 'search_apis' && data.result) {
          try {
            const apis = typeof data.result === 'string' ? JSON.parse(data.result) : data.result;
            if (Array.isArray(apis) && apis.length) {
              const apiCard = reactive({
                role: 'card',
                cardType: 'api-candidates',
                data: { apis },
                _done: true,
              });
              pushMsg(apiCard);
              if (currentSessionId.value) saveCardMessage(currentSessionId.value, 'api-candidates', apiCard.data).catch(() => {});
                      } else if (Array.isArray(apis)) {
              pushMsg({ role: 'assistant', content: t('qa.ai.cards.noApisFound'), _done: true });
                      }
          } catch { /* ignore */ }
        }
        // 用户文字选定了接口 → 推单接口候选卡片（可持久化点击）并立即自动打开生成弹窗
        if (data.tool === 'start_api_case_generation' && data.result) {
          try {
            const api = typeof data.result === 'string' ? JSON.parse(data.result) : data.result;
            if (api && api.apiId) {
              const apiCard = reactive({
                role: 'card',
                cardType: 'api-candidates',
                data: { apis: [{ id: api.apiId, name: api.name, method: api.method, path: api.path }] },
                _done: true,
              });
              pushMsg(apiCard);
              if (currentSessionId.value) saveCardMessage(currentSessionId.value, 'api-candidates', apiCard.data).catch(() => {});
                        aiCaseApiId.value = api.apiId;
              nextTick(() => aiCaseModalRef.value?.open());
            }
          } catch { /* ignore */ }
        }
        // create_test_case 草稿 → 推可编辑草稿卡片（用户确认后才调 save 入库）
        if (data.tool === 'create_test_case' && data.result) {
          try {
            const draft = typeof data.result === 'string' ? JSON.parse(data.result) : data.result;
            if (draft && draft.caseName) {
              const draftCard = reactive({
                role: 'card',
                cardType: 'case-draft',
                data: draft,
                _done: true,
                _messageId: undefined as number | undefined,
              });
              pushMsg(draftCard);
              if (currentSessionId.value) {
                saveCardMessage(currentSessionId.value, 'case-draft', draftCard.data)
                  .then((res: any) => { draftCard._messageId = res?.data; })
                  .catch(() => {});
              }
                      }
          } catch { /* ignore */ }
        }
          },
      onCitations: (titles) => {
        const last = messages.value[messages.value.length - 1];
        if (last && last.role === 'assistant') {
          last.citations = titles;
        } else {
          pendingCitations = titles; // assistant 消息还没建，先缓冲
        }
      },
      onDone: () => {
        flushPendingDelta();
        generating.value = false;
        const last = messages.value[messages.value.length - 1];
        if (last && last.role === 'assistant') {
          last._done = true;
          attachPendingCitations(last);
          // Mock 模式补充追问建议，演示 Suggestion 组件（真实后端可下发同名字段）
          if (import.meta.env.VITE_USE_MOCK === 'true') {
            last.suggestions = [
              t('qa.ai.chat.followupDemo1'),
              t('qa.ai.chat.followupDemo2'),
              t('qa.ai.chat.followupDemo3'),
            ];
          }
        }
        pendingCitations = null;
            loadSessions();
      },
      onStopped: () => {
        // 后端确认停止（前端已乐观置停，这里兜底）
        flushPendingDelta();
        generating.value = false;
        pendingCitations = null;
      },
      onError: (msg) => {
        flushPendingDelta();
        generating.value = false;
        pendingCitations = null;
        // 会话隔离：流式中途切了会话则丢弃错误，不污染新会话视图
        if (streamSessionId !== currentSessionId.value) return;
        let last = messages.value[messages.value.length - 1];
        if (!last || last.role !== 'assistant') {
          last = { role: 'assistant', content: '', skillScene: boundSkillScene.value || undefined };
          pushMsg(last);
        }
        last._done = true;
        last._error = true;
        last._errorMsg = msg || t('qa.ai.workbench.generateFailed');
        message.error(last._errorMsg);
      },
      onSkillInvalid: (data) => {
        // P2-1 模板不存在/禁用 → 移除绑定状态
        boundSkillScene.value = '';
        selectedSkillScene.value = '';
        message.warning(data.msg || t('qa.ai.workbench.skillInvalid'));
      },
      onCard: (data) => {
        // 会话隔离：流式中途切了会话则丢弃卡片
        if (streamSessionId !== currentSessionId.value) return;
        renderStreamCard(data);
      },
    },
    abortCtrl.signal,
  );
}

// ==================== 快捷指令（chip 模式，后端注入） ====================

// selectedSkillScene 选中后持续生效，用户可 allow-clear 移除

async function loadCustomSkills() {
  try {
    const res: any = await listSkillDefinitions();
    if (res.code === 200) {
      allSkills.value = res.data || [];
    } else {
      console.warn('[快捷指令] 加载失败:', res.code, res.msg);
    }
  } catch (e: any) {
    console.warn('[快捷指令] 加载异常:', e?.message || e);
  }
}

// ==================== 停止/继续/重新生成 ====================

function stopGenerating() {
  // 先 flush 未刷新的 delta 到 content，再清理 rAF，确保已生成内容完整
  flushPendingDelta();
  // Agent/Skill 对话：先通知后端协作式取消（前端 abort 只断连接，后端 LLM 还在跑会烧 token）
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

/** 断线恢复：建立恢复 SSE 连接，后端一次性回放 fullText（restore），后续 delta 正常追加 */
function resumeStream(sessionId: number) {
  abortCtrl = new AbortController();
  resumeStreamChat(
    { sessionId },
    {
      onRestore: (fullContent: string) => {
        // 后端一次性推送全量已累积文本，直接替换 content（不追加，避免重复）
        const last = messages.value[messages.value.length - 1];
        if (last && last.role === 'assistant' && !last._done) {
          last.content = fullContent;
        }
        // 清空 pendingDelta：恢复后的后续 delta 正常追加
        pendingDelta = '';
        if (deltaRaf !== null) { cancelAnimationFrame(deltaRaf); deltaRaf = null; }
          },
      onDelta: (t) => appendDelta(t, true),
      onDone: () => {
        flushPendingDelta();
        generating.value = false;
        const last = messages.value[messages.value.length - 1];
        if (last && last.role === 'assistant') last._done = true;
            loadSessions();
      },
      onError: (msg) => {
        flushPendingDelta();
        generating.value = false;
        if (sessionId !== currentSessionId.value) return;
        let last = messages.value[messages.value.length - 1];
        if (!last || last.role !== 'assistant') {
          last = { role: 'assistant', content: '', skillScene: boundSkillScene.value || undefined };
          pushMsg(last);
        }
        last._done = true;
        last._error = true;
        last._errorMsg = msg || t('qa.ai.workbench.resumeFailed');
        message.error(last._errorMsg);
      },
      onCard: (data) => {
        if (sessionId !== currentSessionId.value) return;
        renderStreamCard(data);
      },
    },
    abortCtrl.signal,
  );
}

/** Esc 收起预览（弹窗/抽屉打开时让位给它们） */
function onKeydown(e: KeyboardEvent) {
  if (e.key !== 'Escape' || !previewReq.value) return;
  const overlay = document.querySelector('.ant-modal-wrap, .ant-drawer-open') as HTMLElement | null;
  if (overlay && overlay.offsetParent !== null) return;
  closePreview();
}

onMounted(() => {
  loadSessions();
  loadCustomSkills();
  window.addEventListener('keydown', onKeydown);
});

onBeforeUnmount(() => {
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
  display: flex;
  flex: 1;
  min-height: 0;
  margin-top: 8px;
}
/* 预览区：默认收起，点击对话卡片「预览」后伸缩展开 */
.preview-panel {
  width: 0;
  margin-right: 0;
  flex-shrink: 0;
  overflow: hidden;
  transition: width 0.25s ease, margin-right 0.25s ease;
}
.copilot-shell.preview-open .preview-panel {
  width: 480px;
  margin-right: 12px;
}
.preview-panel-inner {
  width: 480px;
  height: 100%;
  border: 1px solid var(--ant-color-border-secondary);
  border-radius: 8px;
  box-shadow: var(--ant-box-shadow-tertiary);
  overflow: hidden;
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
}
.copilot-sender {
  flex-shrink: 0;
  padding: 4px 12px 12px;
}
.anchor-context { padding: 0 4px 6px; }
.anchor-context-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  max-width: 260px;
  height: 22px;
  padding: 0 4px 0 8px;
  border-radius: 11px;
  background: var(--ant-color-primary-bg);
  color: var(--ant-color-primary);
  font-size: 12px;
}
.anchor-context-text { max-width: 190px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.anchor-context-clear {
  flex-shrink: 0;
  width: 16px;
  height: 16px;
  border: none;
  border-radius: 50%;
  background: transparent;
  color: var(--ant-color-primary);
  cursor: pointer;
  font-size: 12px;
  line-height: 1;
  padding: 0;
}
.anchor-context-clear:hover { background: var(--ant-color-primary-border); }
.sender-footer { display: flex; justify-content: flex-end; padding: 2px 4px 0; }

.copilot-history {
  height: 360px;
  padding: 8px;
  display: flex;
  flex-direction: column;
}
.copilot-history :deep(.ant-spin-nested-loading),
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
