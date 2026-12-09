import type { GlobalThemeOverrides } from 'naive-ui';

// 色值取自 @arco-design/web-vue/dist/arco.css 实测值，迁移期保证 Naive 组件
// 与存量 Arco 页面同一套视觉。移除 Arco 后此文件是唯一的主题定制入口。
const light = {
  primary: '#165DFF',
  primaryHover: '#4080FF',
  primaryPressed: '#0E42D2',
  success: '#00B42A',
  warning: '#FF7D00',
  error: '#F53F3F',
};

const dark = {
  primary: '#3C7EFF',
  primaryHover: '#306FFF',
  primaryPressed: '#689FFF',
  success: '#27C346',
  warning: '#FF9626',
  error: '#F76965',
};

export const lightThemeOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: light.primary,
    primaryColorHover: light.primaryHover,
    primaryColorPressed: light.primaryPressed,
    primaryColorSuppl: light.primary,
    infoColor: light.primary,
    infoColorHover: light.primaryHover,
    infoColorPressed: light.primaryPressed,
    infoColorSuppl: light.primary,
    successColor: light.success,
    warningColor: light.warning,
    errorColor: light.error,
    borderRadius: '2px',
    borderRadiusSmall: '2px',
  },
};

export const darkThemeOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: dark.primary,
    primaryColorHover: dark.primaryHover,
    primaryColorPressed: dark.primaryPressed,
    primaryColorSuppl: dark.primary,
    infoColor: dark.primary,
    infoColorHover: dark.primaryHover,
    infoColorPressed: dark.primaryPressed,
    infoColorSuppl: dark.primary,
    successColor: dark.success,
    warningColor: dark.warning,
    errorColor: dark.error,
    borderRadius: '2px',
    borderRadiusSmall: '2px',
  },
};
