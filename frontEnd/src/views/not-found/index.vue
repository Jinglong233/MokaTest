<template>
  <div class="content">
    <n-result status="info" title="404" description="页面不存在或已被移除">
      <template #footer>
        <div class="operation-row">
          <n-button type="primary" @click="back">返回首页</n-button>
        </div>
      </template>
    </n-result>
  </div>
</template>

<script lang="ts" setup>
  import { useRouter } from 'vue-router';

  const router = useRouter();
  const back = () => {
    router.push('/team/workspace');
  };
</script>

<style scoped lang="less">
  .content {
    position: absolute;
    top: 50%;
    left: 50%;
    transform: translate(-50%, -50%);
    text-align: center;
  }
</style>
