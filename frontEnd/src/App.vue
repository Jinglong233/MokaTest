<template>
  <Watermark :content="['MokaTest']">
    <AdConfigProvider :theme="antdvThemeConfig" :locale="antdvLocale">
      <AdApp>
        <router-view />
        <global-setting />
      </AdApp>
    </AdConfigProvider>
  </Watermark>
</template>

<script lang="ts" setup>
  import { computed } from 'vue';
  import {
    App as AdApp,
    ConfigProvider as AdConfigProvider,
    Watermark,
  } from 'antdv-next';
  import antdvEnUS from 'antdv-next/dist/locale/en_US';
  import antdvZhCN from 'antdv-next/dist/locale/zh_CN';
  import { getAntdvThemeConfig } from '@/ui/antdv';
  import useAppStore from '@/store/modules/app';
  import GlobalSetting from '@/components/global-setting/index.vue';
  import useLocale from '@/hooks/locale';

  const { currentLocale } = useLocale();

  const appStore = useAppStore();
  const isDark = computed(() => appStore.theme === 'dark');
  const antdvLocale = computed(() =>
    currentLocale.value === 'zh-CN' ? antdvZhCN : antdvEnUS
  );
  const antdvThemeConfig = computed(() => getAntdvThemeConfig(isDark.value));
</script>
