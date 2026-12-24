<template>
  <div ref="rootRef" class="api-response-pane">
    <div v-if="responseCollapsed" class="response-collapsed-bar" @mousedown="startResize">
      <span class="bar-title">
        <icon-up />
        {{ $t('api.page.backToResponse') }}
      </span>
      <div class="bar-meta" v-if="debugResult">
        <Tag :color="resultStatusColor">
          {{ resultStatusCode != null ? resultStatusCode : (resultIsError ? $t('api.page.errorTag') : '-') }}
        </Tag>
        <span v-if="resultTimeMs != null" class="meta-item">{{ resultTimeMs }} ms</span>
        <span v-if="resultSize" class="meta-item">{{ resultSize }}</span>
      </div>
      <span v-else class="bar-meta" style="color: var(--color-text-3);">{{ $t('api.page.noResult') }}</span>
    </div>

    <template v-else>
      <div class="response-resizer" @mousedown="startResize">
        <span class="resizer-grip" />
        <Tooltip :title="$t('api.page.collapseResponse')">
          <icon-down
              class="resizer-collapse"
              @mousedown.stop
              @click.stop="collapseResponse"
          />
        </Tooltip>
      </div>
      <div class="debug-result-region" :style="{ height: responseHeight + 'px' }">
        <ApiDebugResult :debug-result="debugResult" :api-type="apiType"/>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import {computed, ref, watch} from 'vue';
import {Tag, Tooltip} from 'antdv-next';
import ApiDebugResult from './ApiDebugResult.vue';

const props = defineProps<{
  debugResult?: any;
  apiType?: string;
}>();

const rootRef = ref<HTMLElement | null>(null);

const RESPONSE_DEFAULT_HEIGHT = 320;
const RESPONSE_MIN_HEIGHT = 120;
const FORM_MIN_HEIGHT = 140;
const COLLAPSE_THRESHOLD = 80;

const responseCollapsed = ref(false);
const responseHeight = ref(RESPONSE_DEFAULT_HEIGHT);
const lastResponseHeight = ref(RESPONSE_DEFAULT_HEIGHT);

const resultIsError = computed(() => props.debugResult?.status === 'error');
const resultStatusCode = computed(() => props.debugResult?.statusCode);
const resultStatusColor = computed(() => {
  const c = resultStatusCode.value;
  if (c == null) return resultIsError.value ? 'red' : 'default';
  if (c >= 200 && c < 300) return 'green';
  if (c >= 300 && c < 400) return 'orange';
  if (c >= 400) return 'red';
  return 'default';
});
const resultTimeMs = computed(() => props.debugResult?.responseTimeMs);
const resultSize = computed(() => {
  const b = props.debugResult?.responseBytes;
  if (b == null) return '';
  if (b < 1024) return b + ' B';
  if (b < 1024 * 1024) return (b / 1024).toFixed(2) + ' KB';
  return (b / 1024 / 1024).toFixed(2) + ' MB';
});

const collapseResponse = () => {
  if (responseHeight.value >= RESPONSE_MIN_HEIGHT) {
    lastResponseHeight.value = responseHeight.value;
  }
  responseCollapsed.value = true;
};
const expandResponse = () => {
  responseCollapsed.value = false;
  responseHeight.value = lastResponseHeight.value || RESPONSE_DEFAULT_HEIGHT;
};

const startResize = (e: MouseEvent) => {
  const container = rootRef.value?.parentElement;
  if (!container) return;
  const rect = container.getBoundingClientRect();
  const startY = e.clientY;
  let moved = false;
  let rafId = 0;

  const applyMove = (ev: MouseEvent) => {
    if (Math.abs(ev.clientY - startY) > 3) moved = true;
    const newHeight = rect.bottom - ev.clientY;
    if (newHeight < COLLAPSE_THRESHOLD) {
      responseCollapsed.value = true;
      return;
    }
    if (responseCollapsed.value) responseCollapsed.value = false;
    const maxHeight = rect.height - FORM_MIN_HEIGHT;
    const clamped = Math.min(Math.max(newHeight, RESPONSE_MIN_HEIGHT), maxHeight);
    responseHeight.value = clamped;
    lastResponseHeight.value = clamped;
  };

  const onMove = (ev: MouseEvent) => {
    if (rafId) return;
    rafId = requestAnimationFrame(() => {
      rafId = 0;
      applyMove(ev);
    });
  };
  const cleanup = () => {
    if (rafId) {
      cancelAnimationFrame(rafId);
      rafId = 0;
    }
    document.removeEventListener('mousemove', onMove);
    document.removeEventListener('mouseup', onUp);
    document.body.style.userSelect = '';
  };
  const onUp = () => {
    if (!moved && responseCollapsed.value) {
      expandResponse();
    }
    cleanup();
  };
  document.addEventListener('mousemove', onMove);
  document.addEventListener('mouseup', onUp);
  document.body.style.userSelect = 'none';
};

watch(() => props.debugResult, (val, old) => {
  if (val && val !== old) {
    responseCollapsed.value = false;
    if (responseHeight.value < RESPONSE_MIN_HEIGHT) {
      responseHeight.value = RESPONSE_DEFAULT_HEIGHT;
    }
  }
});
</script>

<style scoped>
.api-response-pane {
  flex-shrink: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.response-resizer {
  position: relative;
  flex-shrink: 0;
  height: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: row-resize;
  background: var(--color-fill-2);
  border-top: 1px solid var(--color-border-2);
  border-bottom: 1px solid var(--color-border-2);
  user-select: none;
}

.response-resizer:hover {
  background: var(--color-fill-3);
}

.resizer-grip {
  width: 40px;
  height: 3px;
  border-radius: 2px;
  background: var(--color-text-4);
}

.resizer-collapse {
  position: absolute;
  right: 12px;
  top: 50%;
  transform: translateY(-50%);
  cursor: pointer;
  color: var(--color-text-3);
  font-size: 14px;
}

.resizer-collapse:hover {
  color: rgb(var(--primary-6));
}

.debug-result-region {
  flex-shrink: 0;
  overflow: hidden;
  padding: 8px 12px;
  background: #fff;
}

.response-collapsed-bar {
  flex-shrink: 0;
  height: 32px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 16px;
  background: var(--color-fill-2);
  border-top: 1px solid var(--color-border-2);
  cursor: row-resize;
  transition: background 0.15s;
}

.response-collapsed-bar:hover {
  background: var(--color-fill-3);
}

.response-collapsed-bar .bar-title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-weight: 600;
  font-size: 13px;
  color: var(--color-text-1);
}

.response-collapsed-bar .bar-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12px;
  color: var(--color-text-3);
}

.response-collapsed-bar .meta-item {
  font-weight: 600;
  color: var(--color-text-2);
}
</style>
