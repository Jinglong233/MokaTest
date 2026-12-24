<template>
  <Dropdown
    :trigger="['contextmenu']"
    :menu="actionMenu"
    @menu-click="onMenuClick"
  >
    <span class="tab-tag-trigger" @click="goto(itemData)">
      <Tag
        class="tab-tag"
        :class="{ 'link-activated': itemData.fullPath === $route.fullPath }"
        :closable="index !== 0"
        @close="tagClose(itemData, index)"
      >
        {{ $t(itemData.title) }}
      </Tag>
    </span>
  </Dropdown>
</template>

<script lang="ts" setup>
  import { PropType, computed, h } from 'vue';
  import { useRouter, useRoute } from 'vue-router';
  import { Dropdown, Tag } from 'antdv-next';
  import { IconClose, IconFolderDelete, IconRefresh, IconSwap, IconToLeft, IconToRight } from '@/ui/icons';
  import { useI18n } from 'vue-i18n';
  import { useTabBarStore } from '@/store';
  import type { TagProps } from '@/store/modules/tab-bar/types';
  import { DEFAULT_ROUTE_NAME, REDIRECT_ROUTE_NAME } from '@/router/constants';

  // eslint-disable-next-line no-shadow
  enum Eaction {
    reload = 'reload',
    current = 'current',
    left = 'left',
    right = 'right',
    others = 'others',
    all = 'all',
  }

  const props = defineProps({
    itemData: {
      type: Object as PropType<TagProps>,
      default() {
        return {};
      },
    },
    index: {
      type: Number,
      default: 0,
    },
  });

  const { t } = useI18n();
  const router = useRouter();
  const route = useRoute();
  const tabBarStore = useTabBarStore();

  const goto = (tag: TagProps) => {
    router.push({ ...tag });
  };
  const tagList = computed(() => {
    return tabBarStore.getTabList;
  });

  const disabledReload = computed(() => {
    return props.itemData.fullPath !== route.fullPath;
  });

  const disabledCurrent = computed(() => {
    return props.index === 0;
  });

  const disabledLeft = computed(() => {
    return [0, 1].includes(props.index);
  });

  const disabledRight = computed(() => {
    return props.index === tagList.value.length - 1;
  });

  const actionMenu = computed<any>(() => ({
    items: [
      {
        key: Eaction.reload,
        icon: h(IconRefresh),
        label: t('components.tabBar.reload'),
        disabled: disabledReload.value,
      },
      {
        key: Eaction.current,
        icon: h(IconClose),
        label: t('components.tabBar.closeCurrent'),
        disabled: disabledCurrent.value,
      },
      { type: 'divider', key: 'divider-left' },
      {
        key: Eaction.left,
        icon: h(IconToLeft),
        label: t('components.tabBar.closeLeft'),
        disabled: disabledLeft.value,
      },
      {
        key: Eaction.right,
        icon: h(IconToRight),
        label: t('components.tabBar.closeRight'),
        disabled: disabledRight.value,
      },
      { type: 'divider', key: 'divider-right' },
      {
        key: Eaction.others,
        icon: h(IconSwap),
        label: t('components.tabBar.closeOthers'),
      },
      {
        key: Eaction.all,
        icon: h(IconFolderDelete),
        label: t('components.tabBar.closeAll'),
      },
    ],
  }));

  const onMenuClick = (info: { key: string | number }) => {
    actionSelect(info.key);
  };

  const tagClose = (tag: TagProps, idx: number) => {
    tabBarStore.deleteTag(idx, tag);
    if (props.itemData.fullPath === route.fullPath) {
      const latest = tagList.value[idx - 1]; // 获取队列的前一个tab
      router.push({ name: latest.name });
    }
  };

  const findCurrentRouteIndex = () => {
    return tagList.value.findIndex((el) => el.fullPath === route.fullPath);
  };
  const actionSelect = async (value: any) => {
    const { itemData, index } = props;
    const copyTagList = [...tagList.value];
    if (value === Eaction.current) {
      tagClose(itemData, index);
    } else if (value === Eaction.left) {
      const currentRouteIdx = findCurrentRouteIndex();
      copyTagList.splice(1, props.index - 1);

      tabBarStore.freshTabList(copyTagList);
      if (currentRouteIdx < index) {
        router.push({ name: itemData.name });
      }
    } else if (value === Eaction.right) {
      const currentRouteIdx = findCurrentRouteIndex();
      copyTagList.splice(props.index + 1);

      tabBarStore.freshTabList(copyTagList);
      if (currentRouteIdx > index) {
        router.push({ name: itemData.name });
      }
    } else if (value === Eaction.others) {
      const filterList = tagList.value.filter((el, idx) => {
        return idx === 0 || idx === props.index;
      });
      tabBarStore.freshTabList(filterList);
      router.push({ name: itemData.name });
    } else if (value === Eaction.reload) {
      tabBarStore.deleteCache(itemData);
      await router.push({
        name: REDIRECT_ROUTE_NAME,
        params: {
          path: route.fullPath,
        },
      });
      tabBarStore.addCache(itemData.name);
    } else {
      tabBarStore.resetTabList();
      router.push({ name: DEFAULT_ROUTE_NAME });
    }
  };
</script>

<style scoped lang="less">
  .tab-tag-trigger {
    display: inline-flex;
    flex-shrink: 0;
    cursor: pointer;
  }

  .tab-tag {
    height: 29px;
    padding: 0 8px 0 12px;
    font-size: 13px;
    line-height: 1;
    color: var(--color-text-1);
    background-color: var(--color-fill-2);
    border: none;
    border-radius: 8px 8px 0 0;
    transition: color 0.15s, background-color 0.15s;

    &:hover {
      color: var(--color-text-1);
      background-color: var(--color-fill-3);
    }

    :deep(.ant-tag-close-icon) {
      margin-inline-start: 4px;
      font-size: 11px;
      color: var(--color-text-2);
      border-radius: 50%;
      transition: color 0.15s, background-color 0.15s;

      &:hover {
        color: var(--color-text-1);
        background-color: var(--color-fill-3);
      }
    }
  }
  .link-activated {
    font-weight: 600;
    color: rgb(var(--primary-7));
    background-color: rgb(var(--primary-2));

    &:hover {
      color: rgb(var(--primary-7));
      background-color: rgb(var(--primary-2));
    }
  }
</style>
