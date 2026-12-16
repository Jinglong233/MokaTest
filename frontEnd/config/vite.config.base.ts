import { resolve } from 'path';
import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';
import vueJsx from '@vitejs/plugin-vue-jsx';
import svgLoader from 'vite-svg-loader';
import fastResolvePlugin from './plugin/fastResolve';

const vueEntry = resolve(__dirname, '../node_modules/vue/dist/vue.esm-bundler.js');
const vueI18nEntry = resolve(__dirname, '../node_modules/vue-i18n/dist/vue-i18n.cjs.js');
const excludedDeps = ['mermaid'];
const includeDeps = [
  '@ant-design/icons-vue',
  '@antdv-next/x',
  '@antdv-next/x-markdown',
  '@vicons/ionicons5',
  '@vue-flow/background',
  '@vue-flow/controls',
  '@vue-flow/core',
  '@vue-flow/minimap',
  '@vueuse/core',
  '@wangeditor/editor',
  '@wangeditor/editor-for-vue',
  '@wangeditor/plugin-mention',
  'antdv-next',
  'antdv-next/dist/locale/en_US',
  'antdv-next/dist/locale/zh_CN',
  'axios',
  'dayjs',
  'echarts/charts',
  'echarts/components',
  'echarts/core',
  'echarts/renderers',
  'js-beautify',
  'lodash',
  'lodash-es',
  'lucide-vue-next',
  'markstream-vue',
  'mitt',
  'nprogress',
  'pinia',
  'pinia-plugin-persistedstate',
  'simple-mind-map/dist/simpleMindMap.esm.min.js',
  'sortablejs',
  'vue-echarts',
  'vue-router',
  'vxe-table',
  'vue',
  'vue-i18n',
  'xlsx',
  'zod',
  'zod/v4',
];

export default defineConfig({
  plugins: [vue(), vueJsx(), svgLoader({ svgoConfig: {} })],
  resolve: {
    preserveSymlinks: true,
    alias: [
      {
        find: '@',
        replacement: resolve(__dirname, '../src'),
      },
      {
        find: 'assets',
        replacement: resolve(__dirname, '../src/assets'),
      },
      {
        find: /^vue-i18n$/,
        replacement: vueI18nEntry, // Resolve the i18n warning issue
      },
      {
        find: /^vue$/,
        replacement: vueEntry, // compile template
      },
      {
        find: /^@antdv-next\/x-markdown\/themes\/([^/]+\.css)$/,
        replacement: resolve(__dirname, '../node_modules/@antdv-next/x-markdown/themes/$1'),
      },
    ],
    extensions: ['.ts', '.js'],
  },
  define: {
    'process.env': {},
  },
  optimizeDeps: {
    entries: [],
    include: includeDeps,
    exclude: excludedDeps,
    // antdv-next 的数值输入依赖使用 BigInt 字面量，Vite 3 默认 esbuild target 无法预构建。
    esbuildOptions: {
      target: 'esnext',
      plugins: [
        fastResolvePlugin({
          skip: excludedDeps,
          preferPaths: {
            vue: vueEntry,
            'vue-i18n': vueI18nEntry,
          },
        }),
      ],
    },
  },
  css: {
    preprocessorOptions: {
      less: {
        modifyVars: {
          hack: `true; @import (reference) "${resolve(
            'src/assets/style/breakpoint.less'
          )}";`,
        },
        javascriptEnabled: true,
      },
    },
  },
});
