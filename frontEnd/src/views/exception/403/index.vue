<template>
  <div class="container">
    <Breadcrumb :items="['menu.exception', 'menu.exception.403']" />
    <div class="content">
      <Result
        class="result"
        status="403"
        title="403"
        :sub-title="$t('exception.result.403.description')"
      >
        <template #extra>
          <Button key="back" type="primary" @click="router.back()">
            {{ $t('exception.result.403.back') }}
          </Button>
        </template>
      </Result>
    </div>
  </div>
</template>

<script lang="ts" setup>
import {useRouter} from 'vue-router';
import {Button, Result} from 'antdv-next';

const router = useRouter();
</script>

<script lang="ts">
  export default {
    name: '403',
  };
</script>

<style scoped lang="less">
  .container {
    padding: 0 20px 20px 20px;
    height: calc(100% - 40px);
    :deep(.content) {
      position: relative;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      height: 100%;
      text-align: center;
      background-color: #f7f8fa;
      border-radius: 4px;
    }
  }
</style>
