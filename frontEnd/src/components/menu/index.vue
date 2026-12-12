<template>
  <Menu
      class="app-menu"
      :mode="antMode"
      :items="menuItems"
      :selected-keys="selectedKey"
      :open-keys="openKeys"
      :inline-collapsed="inlineCollapsed"
      :inline-indent="34"
      :style="{ height: '100%', width: '100%', borderInlineEnd: 'none' }"
      @click="onMenuClick"
      @open-change="onOpenChange"
  />
</template>

<script lang="ts" setup>
import {computed, getCurrentInstance, h, ref} from 'vue';
import {useI18n} from 'vue-i18n';
import {useRoute, useRouter, RouteRecordRaw} from 'vue-router';
import type {RouteMeta} from 'vue-router';
import {Badge, Menu} from 'antdv-next';
import {useAppStore} from '@/store';
import useReviewTodoStore from '@/store/modules/review-todo';
import {listenerRouteChange} from '@/utils/route-listener';
import {openWindow, regexUrl} from '@/utils';
import useMenuTree from './use-menu-tree';

const props = defineProps<{
  mode?: 'vertical' | 'horizontal';
}>();

const {t, locale} = useI18n();
const appStore = useAppStore();
const reviewTodoStore = useReviewTodoStore();
// 评审待办徽标挂在「用例管理」菜单项上（评审已并入用例管理 tab，静默失败，无权限时不显示）
reviewTodoStore.refresh();
const reviewTodoCount = computed(() => reviewTodoStore.count);
const router = useRouter();
const route = useRoute();
const {menuTree} = useMenuTree();

const topMenu = computed(() => appStore.topMenu);
const menuMode = computed(() => props.mode || (topMenu.value ? 'horizontal' : 'vertical'));
const antMode = computed(() => (menuMode.value === 'horizontal' ? 'horizontal' : 'inline'));
const inlineCollapsed = computed(() => {
  if (antMode.value !== 'inline') return undefined;
  if (appStore.device === 'desktop') return appStore.menuCollapse;
  return false;
});
const openKeys = ref<string[]>([]);
const selectedKey = ref<string[]>([]);

const routeMap = new Map<string, RouteRecordRaw>();

const appContext = getCurrentInstance()?.appContext;
const toPascal = (name: string) =>
    name.split('-').map((part) => part.charAt(0).toUpperCase() + part.slice(1)).join('');
// 菜单图标名来自路由 meta.icon（如 icon-apps），按 Arco 全局注册名解析为组件
const renderIcon = (name?: string) => {
  if (!name) return undefined;
  const component = appContext?.components?.[toPascal(name)];
  return component ? h(component) : undefined;
};

const menuItems = computed<any[]>(() => {
  // 读取 locale 以在语言切换时重建菜单文案
  locale.value;
  routeMap.clear();

  const travel = (routes: RouteRecordRaw[]): any[] =>
      routes.map((element) => {
        routeMap.set(element.name as string, element);
        const icon = renderIcon(element.meta?.icon);
        const title = element.meta?.locale ? t(element.meta.locale) : '';

        if (element.children && element.children.length !== 0) {
          return {
            key: element.name,
            icon,
            label: title,
            children: travel(element.children),
          };
        }

        const label =
            element.name === 'TestCase' && reviewTodoCount.value > 0
                ? h(Badge, {count: reviewTodoCount.value, overflowCount: 99}, {default: () => title})
                : title;
        return {key: element.name, icon, label};
      });

  return travel(menuTree.value);
});

const goto = (item: RouteRecordRaw) => {
  // Open external link
  if (regexUrl.test(item.path)) {
    openWindow(item.path);
    selectedKey.value = [item.name as string];
    return;
  }
  // Eliminate external link side effects
  const {hideInMenu, activeMenu} = item.meta as RouteMeta;
  if (route.name === item.name && !hideInMenu && !activeMenu) {
    selectedKey.value = [item.name as string];
    return;
  }
  // Trigger router change
  router.push({
    name: item.name,
  });
};

const onMenuClick = (info: {key: string | number}) => {
  const item = routeMap.get(String(info.key));
  if (item) goto(item);
};

const onOpenChange = (keys: string[]) => {
  openKeys.value = keys;
};

const findMenuOpenKeys = (target: string) => {
  const result: string[] = [];
  let isFind = false;
  const backtrack = (item: RouteRecordRaw, keys: string[]) => {
    if (item.name === target) {
      isFind = true;
      result.push(...keys);
      return;
    }
    if (item.children?.length) {
      item.children.forEach((el) => {
        backtrack(el, [...keys, el.name as string]);
      });
    }
  };
  menuTree.value.forEach((el: RouteRecordRaw) => {
    if (isFind) return; // Performance optimization
    backtrack(el, [el.name as string]);
  });
  return result;
};
listenerRouteChange((newRoute) => {
  const {activeMenu, hideInMenu} = newRoute.meta;

  if ((!hideInMenu || activeMenu)) {
    const menuOpenKeys = findMenuOpenKeys(
        (activeMenu || newRoute.name) as string
    );

    const keySet = new Set([...menuOpenKeys, ...openKeys.value]);
    openKeys.value = [...keySet];

    selectedKey.value = [
      activeMenu || menuOpenKeys[menuOpenKeys.length - 1],
    ];
  }
}, true);
</script>

<style lang="less" scoped>
.app-menu.ant-menu-inline-collapsed {
  width: 100%;
  min-width: 0;
}

.app-menu :deep(.ant-menu-item-icon) {
  font-size: 18px;
}
</style>
