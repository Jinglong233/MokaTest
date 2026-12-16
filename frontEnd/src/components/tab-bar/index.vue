<template>
  <div class="tab-bar-container">
    <Affix ref="affixRef" :offset-top="offsetTop">
      <div class="tab-bar-box">
        <div class="tab-bar-scroll">
          <div class="tags-wrap">
            <tab-item
              v-for="(tag, index) in tagList"
              :key="tag.fullPath"
              :index="index"
              :item-data="tag"
            />
          </div>
        </div>
        <div class="tag-bar-operation"></div>
      </div>
    </Affix>
  </div>
</template>

<script lang="ts" setup>
  import { ref, computed, watch, onUnmounted } from 'vue';
  import type { RouteLocationNormalized } from 'vue-router';
  import { Affix } from 'antdv-next';
  import {
    listenerRouteChange,
    removeRouteListener,
  } from '@/utils/route-listener';
  import { useAppStore, useTabBarStore } from '@/store';
  import tabItem from './tab-item.vue';

  const appStore = useAppStore();
  const tabBarStore = useTabBarStore();

  const affixRef = ref();
  const tagList = computed(() => {
    return tabBarStore.getTabList;
  });
  const offsetTop = computed(() => {
    return appStore.navbar ? 48 : 0;
  });

  watch(
    () => appStore.navbar,
    () => {
      affixRef.value.updatePosition();
    }
  );
  listenerRouteChange((route: RouteLocationNormalized) => {
    if (
      !route.meta.noAffix &&
      !tagList.value.some((tag) => tag.fullPath === route.fullPath)
    ) {
      tabBarStore.updateTabList(route);
    }
  }, true);

  onUnmounted(() => {
    removeRouteListener();
  });
</script>

<style scoped lang="less">
  .tab-bar-container {
    position: relative;
    background-color: var(--color-bg-2);
    .tab-bar-box {
      display: flex;
      height: 33px;
      padding: 0 0 0 20px;
      background-color: var(--color-bg-2);
      // 底边用内阴影而不是边框，页签激活时可盖住这 1px 与下方内容区连成一体
      box-shadow: inset 0 -1px 0 var(--color-border);
      .tab-bar-scroll {
        height: 33px;
        flex: 1;
        overflow: hidden;
        .tags-wrap {
          display: flex;
          align-items: flex-start;
          padding: 4px 0 0;
          height: 48px;
          white-space: nowrap;
          overflow-x: auto;

          :deep(.ant-tag) {
            display: inline-flex;
            align-items: center;
            flex-shrink: 0;
            margin-right: 4px;
            cursor: pointer;
          }
        }
      }
    }

    .tag-bar-operation {
      width: 100px;
      height: 33px;
    }
  }
</style>
