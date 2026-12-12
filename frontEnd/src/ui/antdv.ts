import { theme } from 'antdv-next';
import type { ThemeConfig } from 'antdv-next';

// 品牌蓝取自 logo，迁移期仅作用于 antdv-next 组件，旧 Arco/Naive 页面沿用原有绿色。
export const getAntdvThemeConfig = (isDark: boolean): ThemeConfig => ({
  algorithm: isDark ? theme.darkAlgorithm : theme.defaultAlgorithm,
  token: {
    colorPrimary: isDark ? '#5c8dff' : '#2f6bff',
  },
});
