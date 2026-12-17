<template>
  <div class="a2ui-card" :class="{ 'a2ui-card-disabled': disabled }">
    <XCardBox
      :commands="commands"
      :components="queryCatalogComponents"
      :on-action="handleAction"
    >
      <XCard :id="surfaceId" />
    </XCardBox>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import XCard, { XCardBox } from '@antdv-next/x-card';
import { queryCatalogComponents } from './a2ui/catalog';

defineOptions({ name: 'A2uiCard' });

const props = withDefaults(defineProps<{
  data?: { surfaceId?: string; commands?: any[] };
  disabled?: boolean;
}>(), {
  data: () => ({}),
  disabled: false,
});

const emit = defineEmits<{
  event: [payload: any];
}>();

const commands = computed(() => props.data?.commands || []);
const surfaceId = computed(() => props.data?.surfaceId || 'query-result');

function handleAction(payload: any) {
  if (props.disabled) return;
  emit('event', {
    cardType: 'a2ui',
    action: payload?.name,
    context: payload?.context || {},
  });
}
</script>

<style scoped>
.a2ui-card-disabled { opacity: 0.5; pointer-events: none; }
</style>
