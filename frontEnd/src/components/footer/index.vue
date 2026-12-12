<template>
  <LayoutFooter class="footer">
    <span class="footer-copyright">Copyright © {{ currentYear }} MokaTest</span>
    <Divider type="vertical" />
    <a
      class="footer-icp"
      href="https://beian.miit.gov.cn/"
      target="_blank"
      rel="noopener noreferrer"
    >
      陕ICP备2026020620号-1
    </a>
  </LayoutFooter>
</template>

<script lang="ts" setup>
  import { computed } from 'vue';
  import { Divider, LayoutFooter } from 'antdv-next';

  const currentYear = computed(() => new Date().getFullYear());
</script>

<style lang="less" scoped>
  .footer {
    display: flex;
    align-items: center;
    justify-content: center;
    height: 40px;
    color: var(--color-text-2);
    text-align: center;
    padding: 0 16px;
    font-size: 13px;
    margin-bottom: 0;

    .footer-copyright {
      color: var(--color-text-3);
    }

    .footer-icp {
      color: var(--color-text-2);
      text-decoration: none;

      &:hover {
        color: rgb(var(--primary-6));
      }
    }

    :deep(.ant-divider-vertical) {
      margin: 0 6px;
      border-inline-start-color: var(--color-text-4);
      height: 12px;
    }
  }
</style>
