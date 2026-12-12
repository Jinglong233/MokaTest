<template>
  <Space class="cell-actions">
    <Popover
        trigger="click"
        placement="left"
        :open="visible"
        destroy-tooltip-on-hide
        @open-change="(val: boolean) => emit('update:visible', val)"
    >
      <Button type="text" size="small" :disabled="disabled">Mock</Button>
      <template #content>
        <MockDataPopover
            :parameter-type="record?.type"
            :mock-config="record?.mockConfig"
            @select="(config: MockConfig) => emit('select', config)"
            @cancel="emit('cancel')"
        />
      </template>
    </Popover>
  </Space>
</template>

<script setup lang="ts">
import {Button, Popover, Space} from 'antdv-next';
import {RequestParameter} from '@/types/domain/api/requestModel/RequestParameter';
import {MockConfig} from '@/types/domain/api/requestModel/MockConfig';
import MockDataPopover from './MockDataPopover.vue';

interface Props {
  record?: RequestParameter;
  visible?: boolean;
  disabled?: boolean;
}

const props = defineProps<Props>();
const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
  (e: 'select', config: MockConfig): void;
  (e: 'cancel'): void;
}>();
</script>
