import type { GlobalThemeOverrides } from 'naive-ui';

// 主题基线：naive 原生色板（2026-12-09 拍板，此前迁移期为视觉无感曾对齐 Arco 色板）。
// 需要定制主题时在此集中覆盖（亮/暗两套），全局生效；配套的 Arco token 桥接
// 见 src/assets/style/arco-token-bridge.less。
export const lightThemeOverrides: GlobalThemeOverrides = {};

export const darkThemeOverrides: GlobalThemeOverrides = {};
