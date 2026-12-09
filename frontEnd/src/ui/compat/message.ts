import { computed } from 'vue';
import { createDiscreteApi, darkTheme } from 'naive-ui';
import type { ConfigProviderProps } from 'naive-ui';
import { darkThemeOverrides, lightThemeOverrides } from '@/ui/theme';
import useAppStore from '@/store/modules/app';

// Arco Message 同形门面，供迁移页在 setup 之外直接调用。
// createDiscreteApi 依赖 pinia 已就绪，本模块只能在被应用启动完成后的代码里 import。
const appStore = useAppStore();

const configProviderProps = computed<ConfigProviderProps>(() => ({
  theme: appStore.theme === 'dark' ? darkTheme : null,
  themeOverrides: appStore.theme === 'dark' ? darkThemeOverrides : lightThemeOverrides,
}));

const { message } = createDiscreteApi(['message'], { configProviderProps });

type MessageOptions = string | { content: string; duration?: number };

const dispatch = (
  fn: (content: string, options?: { duration?: number }) => void,
  options: MessageOptions
) => {
  if (typeof options === 'string') {
    fn(options);
  } else {
    fn(options.content, { duration: options.duration });
  }
};

export const Message = {
  success(options: MessageOptions) {
    dispatch(message.success, options);
  },
  error(options: MessageOptions) {
    dispatch(message.error, options);
  },
  warning(options: MessageOptions) {
    dispatch(message.warning, options);
  },
  info(options: MessageOptions) {
    dispatch(message.info, options);
  },
  loading(options: MessageOptions) {
    dispatch(message.loading, options);
  },
};
