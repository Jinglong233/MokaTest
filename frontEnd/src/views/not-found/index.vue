<template>
  <div class="content">
    <Result status="404" title="404" sub-title="页面不存在或已被移除">
      <template #extra>
        <div class="operation-row">
          <Button type="primary" @click="back">返回首页</Button>
        </div>
      </template>
    </Result>
  </div>
</template>

<script lang="ts" setup>
  import { useRouter } from 'vue-router';
  import { Button, Result } from 'antdv-next';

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
