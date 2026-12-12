<template>
  <Breadcrumb class="container-breadcrumb">
    <BreadcrumbItem>
      <icon-apps />
    </BreadcrumbItem>
    <BreadcrumbItem v-for="item in items" :key="item">
      {{ $t(item) }}
    </BreadcrumbItem>
  </Breadcrumb>
</template>

<script lang="ts" setup>
  import { PropType } from 'vue';
  import { Breadcrumb, BreadcrumbItem } from 'antdv-next';

  defineProps({
    items: {
      type: Array as PropType<string[]>,
      default() {
        return [];
      },
    },
  });
</script>

<style scoped lang="less">
  .container-breadcrumb {
    margin: 8px 0;
    :deep(.ant-breadcrumb li) {
      color: #86909c;
      &:last-child {
        color: #1d2129;
      }
    }
  }
</style>
