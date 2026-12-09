import { computed } from 'vue';
import { createDiscreteApi, darkTheme } from 'naive-ui';
import type { ConfigProviderProps } from 'naive-ui';
import { darkThemeOverrides, lightThemeOverrides } from '@/ui/theme';
import useAppStore from '@/store/modules/app';

// Arco Modal 同形门面，供迁移页在 setup 之外直接调用。
// createDiscreteApi 依赖 pinia 已就绪，本模块只能在被应用启动完成后的代码里 import。
const appStore = useAppStore();

const configProviderProps = computed<ConfigProviderProps>(() => ({
  theme: appStore.theme === 'dark' ? darkTheme : null,
  themeOverrides: appStore.theme === 'dark' ? darkThemeOverrides : lightThemeOverrides,
}));

const { dialog } = createDiscreteApi(['dialog'], { configProviderProps });

interface ModalOptions {
  title?: string;
  content?: string;
  okText?: string;
  cancelText?: string;
  onOk?: () => void | Promise<void>;
  onCancel?: () => void;
}

const open = (type: 'warning' | 'success', options: ModalOptions) => {
  dialog[type]({
    title: options.title,
    content: options.content,
    positiveText: options.okText || '确定',
    // success 只留确认按钮；warning 双按钮
    negativeText: type === 'success' ? undefined : options.cancelText || '取消',
    onPositiveClick: async () => {
      await options.onOk?.();
    },
    onNegativeClick: () => {
      options.onCancel?.();
    },
  });
};

export const Modal = {
  confirm(options: ModalOptions) {
    open('warning', options);
  },
  warning(options: ModalOptions) {
    open('warning', options);
  },
  success(options: ModalOptions) {
    open('success', options);
  },
};
