<template>
  <div class="bl-panel">
    <div class="bl-head">
      <div class="bl-head-main">
        <div class="bl-title">浏览器实时直播</div>
        <div v-if="goal" class="bl-goal" :title="goal">{{ goal }}</div>
      </div>
      <Tag :color="tagColor">{{ statusText }}</Tag>
      <Button type="text" size="small" title="关闭直播面板" @click="emit('close')">
        <template #icon><CloseOutlined /></template>
      </Button>
    </div>

    <div v-if="tabs.length" class="bl-tabs">
      <div
        v-for="t in tabs"
        :key="t.tabId"
        class="bl-tab"
        :class="{ selected: t.tabId === visibleTabId }"
        :title="tabTip(t)"
        @click="onPickTab(t.tabId)"
      >
        <span class="bl-tab-dot" :class="{ current: t.tabId === activeTabId }" />
        <span class="bl-tab-label">{{ shortTitle(t) }}</span>
      </div>
    </div>

    <div class="bl-body">
      <div v-if="displayImage" class="bl-stage">
        <img :src="displayImage" alt="浏览器实时画面" />
        <svg
          v-if="cursor"
          class="bl-cursor"
          :style="{ left: cursor.x * 100 + '%', top: cursor.y * 100 + '%' }"
          viewBox="0 0 24 24"
          width="22"
          height="22"
        >
          <path d="M4 2 L4 19 L8.5 15 L11.5 21 L14.2 19.6 L11.2 13.8 L17.5 13.8 Z" fill="#fff" stroke="#1f2937" stroke-width="1.8" stroke-linejoin="round" />
        </svg>
        <span
          v-for="r in visibleRipples"
          :key="r.id"
          class="bl-ripple"
          :style="{ left: r.x * 100 + '%', top: r.y * 100 + '%' }"
        />
      </div>
      <div v-else class="bl-empty">{{ emptyTip }}</div>
    </div>
    <div v-if="tabs.length > 1" class="bl-foot">
      <span>蓝点 = Agent 控制页</span>
      <span v-if="manualViewing">· 你正在查看其它标签，Agent 切页不会打断</span>
      <a v-if="manualViewing" class="bl-follow-link" @click="followControl">跟随控制页</a>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { Button, Tag } from 'antdv-next';
import { CloseOutlined } from '@ant-design/icons-vue';
import { getBrowserLiveFrame, streamBrowserLiveFrames } from '@/api/MyApi/aiAgent';

const props = defineProps<{ token: string; active: boolean; goal?: string }>();
const emit = defineEmits<{ close: [] }>();

const status = ref('EXPLORING');
const tabs = ref<any[]>([]);
const activeTabId = ref('');
const visibleTabId = ref('');
const followMode = ref(true);
let timer: ReturnType<typeof setTimeout> | undefined;
let chain = 0;

const manualViewing = computed(() => !!visibleTabId.value && visibleTabId.value !== activeTabId.value);
const visibleTab = computed(() => tabs.value.find((t) => t.tabId === visibleTabId.value));
const visibleImage = computed(() => visibleTab.value?.image || '');

const mjpegUrl = ref('');
const mjpegBoundTab = ref('');
const mjpegReady = ref(false);
let mjpegGen = 0;
let mjpegAbort: AbortController | null = null;
let mjpegBlobUrl = '';

const displayImage = computed(() =>
  mjpegReady.value && mjpegBoundTab.value === visibleTabId.value ? mjpegUrl.value : visibleImage.value,
);

function stopMjpeg() {
  mjpegGen++;
  if (mjpegAbort) { mjpegAbort.abort(); mjpegAbort = null; }
  if (mjpegBlobUrl) { URL.revokeObjectURL(mjpegBlobUrl); mjpegBlobUrl = ''; }
  mjpegReady.value = false;
}

function restartMjpeg() {
  stopMjpeg();
  if (!props.token) return;
  const boundTab = visibleTabId.value;
  const myGen = mjpegGen;
  const ctrl = new AbortController();
  mjpegAbort = ctrl;
  streamBrowserLiveFrames(props.token, boundTab || undefined, (bytes) => {
    if (myGen !== mjpegGen || !bytes.length) return;
    const nextUrl = URL.createObjectURL(new Blob([bytes.buffer as ArrayBuffer], { type: 'image/jpeg' }));
    const oldUrl = mjpegBlobUrl;
    mjpegBlobUrl = nextUrl;
    mjpegUrl.value = nextUrl;
    mjpegBoundTab.value = boundTab;
    mjpegReady.value = true;
    if (oldUrl) URL.revokeObjectURL(oldUrl);
  }, ctrl.signal).catch(() => { /* 流中断时回退快照轮询 */ }).finally(() => {
    if (myGen === mjpegGen) {
      mjpegReady.value = false;
      later(() => { if (myGen === mjpegGen) restartMjpeg(); }, 1500);
    }
  });
}

watch(() => [props.token, visibleTabId.value], () => restartMjpeg());

const cursors = ref<Record<string, { x: number; y: number }>>({});
const ripples = ref<Array<{ id: number; tabId: string; x: number; y: number }>>([]);
const cursor = computed(() => cursors.value[visibleTabId.value] || null);
const visibleRipples = computed(() => ripples.value.filter((r) => r.tabId === visibleTabId.value));
let lastPointerSeq: number | null = null;
let rippleId = 0;
const timers = new Set<ReturnType<typeof setTimeout>>();
function later(fn: () => void, ms: number) {
  const id = setTimeout(() => { timers.delete(id); fn(); }, ms);
  timers.add(id);
}

/** 同一轮询批次里多个点击按 180ms 错开播放：先滑光标（CSS transition），再出点击波纹。 */
function playPointers(list: any[], tabIdFilter?: string) {
  list.filter((p) => !tabIdFilter || p.tabId === tabIdFilter).forEach((p, i) => {
    later(() => {
      if (!p.tabId) return;
      cursors.value = { ...cursors.value, [p.tabId]: { x: Number(p.x), y: Number(p.y) } };
      later(() => {
        const id = ++rippleId;
        ripples.value = [...ripples.value, { id, tabId: p.tabId, x: Number(p.x), y: Number(p.y) }];
        later(() => { ripples.value = ripples.value.filter((r) => r.id !== id); }, 700);
      }, 130);
    }, i * 180);
  });
}

const statusText = computed(() => {
  if (status.value === 'REPLAYING') return '回放验证中';
  if (status.value === 'FINISHED') return '已完成';
  if (status.value === 'FAILED') return '回放未通过';
  if (status.value === 'IDLE' && !props.active) return '等待开始';
  return '探索中';
});
const tagColor = computed(() => {
  if (status.value === 'FINISHED') return 'green';
  if (status.value === 'FAILED') return 'red';
  return 'processing';
});
const emptyTip = computed(() => {
  if (!tabs.value.length) return '正在打开浏览器，等待首帧画面…';
  if (manualViewing.value) {
    return '该标签页当前未被 Agent 控制，暂无缓存画面；切回蓝点标签可看实时画面';
  }
  return '正在截取当前标签页画面…';
});

function shortTitle(t: any): string {
  const raw = String(t.title || t.url || '');
  if (raw.startsWith('http')) {
    try {
      const u = new URL(raw);
      return u.pathname && u.pathname !== '/' ? `${u.host}${u.pathname}` : u.host;
    } catch { return raw; }
  }
  return raw || '标签页';
}
function tabTip(t: any): string {
  const base = t.url ? `${t.title || ''}（${t.url}）` : String(t.title || '');
  return t.tabId === activeTabId.value ? `${base} · Agent 当前控制页` : base;
}

function onPickTab(tabId: string) {
  visibleTabId.value = tabId;
  followMode.value = tabId === activeTabId.value;
}
function followControl() {
  followMode.value = true;
  visibleTabId.value = activeTabId.value;
}

async function pullOnce() {
  try {
    const res: any = await getBrowserLiveFrame(props.token, lastPointerSeq ?? undefined);
    const d = res?.data?.status ? res.data : res;
    if (!d) return;
    if (d.status) status.value = d.status;
    if (Array.isArray(d.tabs) && d.tabs.length) tabs.value = d.tabs;
    if (d.activeTabId) {
      activeTabId.value = d.activeTabId;
      if (followMode.value) visibleTabId.value = d.activeTabId;
    }
    if (!visibleTabId.value && tabs.value.length) visibleTabId.value = tabs.value[0].tabId;
    if (lastPointerSeq === null) {
      lastPointerSeq = Number(d.lastPointerSeq || 0);
    } else {
      const list = Array.isArray(d.pointers) ? d.pointers : [];
      const fresh = list.filter((p: any) => Number(p.seq) > (lastPointerSeq || 0)).sort((a: any, b: any) => a.seq - b.seq);
      if (fresh.length) playPointers(fresh);
      lastPointerSeq = Math.max(lastPointerSeq, Number(d.lastPointerSeq || 0));
    }
  } catch { /* 网络抖动丢一帧 */ }
}

async function tick(c: number, idleTicks: number) {
  await pullOnce();
  if (c !== chain) return;
  if (status.value === 'FINISHED' || status.value === 'FAILED') return;
  const nextIdle = status.value === 'IDLE' ? idleTicks + 1 : 0;
  if (nextIdle > 20 && !props.active) return;
  timer = setTimeout(() => tick(c, nextIdle), 1000);
}

watch(() => props.active, (now) => {
  chain++;
  if (timer) clearTimeout(timer);
  const c = chain;
  tick(c, 0);
  if (!now) {
    timer = setTimeout(() => { if (c === chain) pullOnce(); }, 350);
  }
}, { immediate: true });

onBeforeUnmount(() => {
  chain++;
  if (timer) clearTimeout(timer);
  timers.forEach((t) => clearTimeout(t));
  timers.clear();
  stopMjpeg();
});
</script>

<style scoped>
.bl-panel { height: 100%; display: flex; flex-direction: column; background: var(--ant-color-bg-container); }
.bl-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px;
  border-bottom: 1px solid var(--ant-color-border-secondary);
  flex-shrink: 0;
}
.bl-head-main { flex: 1; min-width: 0; }
.bl-title { font-weight: 600; font-size: 14px; color: var(--ant-color-text); }
.bl-goal {
  margin-top: 2px;
  font-size: 12px;
  color: var(--ant-color-text-tertiary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.bl-tabs {
  display: flex;
  align-items: stretch;
  overflow-x: auto;
  flex-shrink: 0;
  background: var(--ant-color-fill-tertiary);
  border-bottom: 1px solid var(--ant-color-border-secondary);
}
.bl-tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  min-width: 0;
  max-width: 180px;
  flex-shrink: 0;
  cursor: pointer;
  font-size: 12px;
  color: var(--ant-color-text-secondary);
  border-right: 1px solid var(--ant-color-border-secondary);
  user-select: none;
}
.bl-tab:hover { background: var(--ant-color-bg-container); }
.bl-tab.selected {
  background: var(--ant-color-bg-container);
  color: var(--ant-color-primary);
  box-shadow: inset 0 2px 0 var(--ant-color-primary);
}
.bl-tab-dot { width: 6px; height: 6px; border-radius: 50%; background: transparent; flex-shrink: 0; }
.bl-tab-dot.current { background: var(--ant-color-primary); }
.bl-tab-label { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.bl-body {
  flex: 1;
  min-height: 0;
  display: flex;
  align-items: flex-start;
  justify-content: center;
  background: #f0f2f5;
  overflow: auto;
}
.bl-stage { position: relative; width: 100%; line-height: 0; }
.bl-stage img { width: 100%; height: auto; display: block; }
.bl-cursor {
  position: absolute;
  margin-left: -2px;
  margin-top: -2px;
  pointer-events: none;
  z-index: 5;
  filter: drop-shadow(0 1px 3px rgba(0, 0, 0, 0.45));
  transition-property: left, top;
  transition-duration: 180ms;
  transition-timing-function: ease-out;
}
.bl-ripple {
  position: absolute;
  width: 12px;
  height: 12px;
  margin-left: -6px;
  margin-top: -6px;
  border-radius: 50%;
  border: 2px solid #2563eb;
  background: rgba(37, 99, 235, 0.22);
  pointer-events: none;
  z-index: 4;
  animation: bl-ripple-anim 0.65s ease-out forwards;
}
@keyframes bl-ripple-anim {
  0% { transform: scale(0.6); opacity: 1; }
  100% { transform: scale(4.5); opacity: 0; }
}
.bl-empty {
  margin: 120px 24px 0;
  font-size: 12px;
  line-height: 1.7;
  text-align: center;
  color: var(--ant-color-text-tertiary);
}
.bl-foot {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  padding: 6px 12px;
  font-size: 11px;
  color: var(--ant-color-text-tertiary);
  border-top: 1px solid var(--ant-color-border-secondary);
  flex-shrink: 0;
}
.bl-follow-link { color: var(--ant-color-primary); cursor: pointer; margin-left: 6px; }
</style>
