<template>
  <a-watermark :content="['MokaTest']" :alpha="1" :grayscale="true">
    <n-config-provider
        abstract
        :theme="isDark ? darkTheme : null"
        :theme-overrides="naiveThemeOverrides"
        :locale="naiveLocale"
        :date-locale="naiveDateLocale"
    >
      <a-config-provider :locale="locale">
        <router-view />
        <global-setting />
      </a-config-provider>
    </n-config-provider>
  </a-watermark>
</template>

<script lang="ts" setup>
  import { computed } from 'vue';
  import enUS from '@arco-design/web-vue/es/locale/lang/en-us';
  import zhCN from '@arco-design/web-vue/es/locale/lang/zh-cn';
  import {
    darkTheme,
    dateEnUS,
    dateZhCN,
    enUS as naiveEnUS,
    zhCN as naiveZhCN,
  } from 'naive-ui';
  import { darkThemeOverrides, lightThemeOverrides } from '@/ui/theme';
  import useAppStore from '@/store/modules/app';
  import GlobalSetting from '@/components/global-setting/index.vue';
  import useLocale from '@/hooks/locale';
  import dayjs from "dayjs";

  const { currentLocale } = useLocale();
  const locale = computed(() => {
    switch (currentLocale.value) {
      case 'zh-CN':
        return zhCN;
      case 'en-US':
        return enUS;
      default:
        return enUS;
    }
  });

  const appStore = useAppStore();
  const isDark = computed(() => appStore.theme === 'dark');
  const naiveLocale = computed(() =>
    currentLocale.value === 'zh-CN' ? naiveZhCN : naiveEnUS
  );
  const naiveDateLocale = computed(() =>
    currentLocale.value === 'zh-CN' ? dateZhCN : dateEnUS
  );
  const naiveThemeOverrides = computed(() =>
    isDark.value ? darkThemeOverrides : lightThemeOverrides
  );
</script>
