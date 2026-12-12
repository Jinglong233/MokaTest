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
        <AdConfigProvider :theme="antdvThemeConfig" :locale="antdvLocale">
          <AdApp>
            <router-view />
            <global-setting />
          </AdApp>
        </AdConfigProvider>
      </a-config-provider>
    </n-config-provider>
  </a-watermark>
</template>

<script lang="ts" setup>
  import { computed } from 'vue';
  import arcoEnUS from '@arco-design/web-vue/es/locale/lang/en-us';
  import arcoZhCN from '@arco-design/web-vue/es/locale/lang/zh-cn';
  import {
    App as AdApp,
    ConfigProvider as AdConfigProvider,
  } from 'antdv-next';
  import antdvEnUS from 'antdv-next/dist/locale/en_US';
  import antdvZhCN from 'antdv-next/dist/locale/zh_CN';
  import {
    darkTheme,
    dateEnUS,
    dateZhCN,
    enUS as naiveEnUS,
    zhCN as naiveZhCN,
  } from 'naive-ui';
  import { getAntdvThemeConfig } from '@/ui/antdv';
  import { darkThemeOverrides, lightThemeOverrides } from '@/ui/theme';
  import useAppStore from '@/store/modules/app';
  import GlobalSetting from '@/components/global-setting/index.vue';
  import useLocale from '@/hooks/locale';
  import dayjs from "dayjs";

  const { currentLocale } = useLocale();
  const locale = computed(() => {
    switch (currentLocale.value) {
      case 'zh-CN':
        return arcoZhCN;
      case 'en-US':
        return arcoEnUS;
      default:
        return arcoEnUS;
    }
  });

  const appStore = useAppStore();
  const isDark = computed(() => appStore.theme === 'dark');
  const antdvLocale = computed(() =>
    currentLocale.value === 'zh-CN' ? antdvZhCN : antdvEnUS
  );
  const antdvThemeConfig = computed(() => getAntdvThemeConfig(isDark.value));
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
