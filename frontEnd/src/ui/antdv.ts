import { theme } from 'antdv-next';
import type { ThemeConfig } from 'antdv-next';

// 品牌蓝取自 logo，同时供全局 ConfigProvider 与 X 组件主题使用。
export const BRAND_PRIMARY = {
  light: '#2f6bff',
  dark: '#5c8dff',
} as const;

export const getAntdvThemeConfig = (isDark: boolean): ThemeConfig => ({
  algorithm: isDark ? theme.darkAlgorithm : theme.defaultAlgorithm,
  token: {
    colorPrimary: isDark ? BRAND_PRIMARY.dark : BRAND_PRIMARY.light,
  },
});
