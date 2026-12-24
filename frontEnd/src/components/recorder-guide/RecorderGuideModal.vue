<template>
  <!-- 录制插件获取引导弹窗（关注公众号回复关键词） -->
  <Modal
      :open="visible"
      :title="$t('components.recorderGuide.title')"
      :footer="false"
      :width="420"
      @cancel="handleCancel"
  >
    <RecorderGuideContent />
  </Modal>
</template>

<script lang="ts" setup>
import { Modal } from 'antdv-next';
import RecorderGuideContent from './RecorderGuideContent.vue';

defineProps<{
  visible: boolean;
}>();

const emit = defineEmits<{
  (e: 'update:visible', value: boolean): void;
}>();

const handleCancel = () => {
  emit('update:visible', false);
};
</script>
