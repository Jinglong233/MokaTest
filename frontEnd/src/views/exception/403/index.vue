<template>
  <div class="container">
    <Breadcrumb :items="['menu.exception', 'menu.exception.403']" />
    <div class="content">
      <n-result
        class="result"
        status="warning"
        title="403"
        :description="$t('exception.result.403.description')"
      >
        <template #footer>
          <n-button key="back" type="primary" @click="router.back()">
            {{ $t('exception.result.403.back') }}
          </n-button>
        </template>
      </n-result>
    </div>
  </div>
</template>

<script lang="ts" setup>
import {useRouter} from 'vue-router';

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
      background-color: var(--color-bg-1);
      border-radius: 4px;
    }
  }
</style>
