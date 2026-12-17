<template>
  <div class="a2ui-query-empty">{{ $t('qa.ai.cards.queryEmpty') }}</div>
</template>

<script setup lang="ts">
defineOptions({ name: 'QueryEmpty', inheritAttrs: false });
</script>

<style scoped>
.a2ui-query-empty { padding: 10px 8px; font-size: 12px; color: var(--ant-color-text-tertiary); }
</style>
