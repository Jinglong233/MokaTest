<template>
  <Modal :open="vis" @cancel="handleCancel" width="auto">
    <Tabs style="width: 1050px" centered :styles="{ body: { height: '600px', overflow: 'auto' } }">
      <TabPane key="1" :tab="$t('scene.debugImage.tabScreenshot')">
        <ImagePreviewGroup v-if="props.imageList && props.imageList.length > 0">
          <div style="display: flex; flex-wrap: wrap; gap: 8px;">
            <template v-for="(image,index) in props.imageList" :key="image.id">
              <ScreenshotImage
                  v-if="image.result && image.result.screenshotPath"
                  width="200"
                  :file-id="image.result.screenshotPath"
                  :image-style="{flexShrink: 0, border: '1px solid #c2c8d5'}"
              />
              <ScreenshotImage
                  v-if="image.iterations && Object.keys(image.iterations).length > 0"
                  width="200"
                  :file-id="image.iterations[Object.keys(image.iterations).length].screenshotPath"
                  :image-style="{flexShrink: 0, border: '1px solid #c2c8d5'}"
              />
            </template>
          </div>
        </ImagePreviewGroup>
      </TabPane>
      <TabPane key="2" :tab="$t('scene.debugImage.tabVideo')">
      </TabPane>
    </Tabs>

  </Modal>
</template>

<script setup lang="ts">

import {ref, watch} from "vue";
import {ImagePreviewGroup, Modal, TabPane, Tabs} from 'antdv-next';
import ScreenshotImage from "@/views/scene/component/ScreenshotImage.vue";

const props = defineProps({
  visible: {
    type: Boolean,
    default: () => false,
  },
  imageList: {
    type: Array,
    default: () => [],
  },
});

const emit = defineEmits(['update:visible'])
const imageList = ref([...props.imageList]);
const vis = ref(props.visible);
const handleCancel = () => {
  emit('update:visible', false)
}

watch(() => props.visible, (val) => {
  vis.value = val;
}, {
  deep: true,
  immediate: true
});

const extractNumberFromFilename = (imageName: any) => {
  const match = imageName.match(/_(\d+)\./);
  return match ? match[1] : null;
}


watch(() => props.imageList, (val) => {
  imageList.value = [...val];
}, {
  immediate: true
});
</script>

<style scoped>

</style>