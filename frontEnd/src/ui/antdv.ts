import { theme } from 'antdv-next';
import type { ThemeConfig } from 'antdv-next';

// 品牌蓝取自 logo，同时供全局 ConfigProvider 与 X 组件主题使用。
export const BRAND_PRIMARY = {
  light: '#2f6bff',
  dark: '#5c8dff',
} as const;

// 全局字体栈：西文字体优先，中文回退到系统自带 UI 字体（与 global.less 保持一致）
export const APP_FONT_FAMILY =
  "-apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei UI', 'Microsoft YaHei', 'Noto Sans SC', sans-serif";

export const getAntdvThemeConfig = (isDark: boolean): ThemeConfig => {
  const algorithm = isDark ? theme.darkAlgorithm : theme.defaultAlgorithm;
  const token = {
    colorPrimary: isDark ? BRAND_PRIMARY.dark : BRAND_PRIMARY.light,
    fontFamily: APP_FONT_FAMILY,
  };
  const base = theme.getDesignToken({ algorithm, token });
  return {
    algorithm,
    token,
    components: {
      // 表格靠底色对比分层（表头、悬停行、选中行），去掉表头竖向分隔线
      Table: {
        headerBg: base.colorFillSecondary,
        headerColor: base.colorTextHeading,
        headerSplitColor: 'transparent',
        headerBorderRadius: 8,
        rowHoverBg: base.colorFillTertiary,
        rowSelectedBg: base.colorPrimaryBg,
        rowSelectedHoverBg: base.controlItemBgActiveHover,
        rowExpandedBg: base.colorFillTertiary,
        footerBg: base.colorFillSecondary,
        footerColor: base.colorTextHeading,
      },
    },
  };
};
