# Naive UI 迁移·第一批（地基 + login 试点页）设计

日期：2026-12-09
分支：frontend_dev（独立 worktree `D:\ideaTest\MokaTest-frontend`）
前置调研：UI 库选型结论见会话记录（Arco 维护停滞 → 迁 Naive UI，双库共存、分批推进）

## 目标

1. 建立 Naive UI 在现有工程中的运行地基（双库共存），后续批次按本批模板复制推进。
2. 迁移 login 页作为试点，验证视觉、交互、暗色、消息提示全链路。
3. 引入前端 Mock 层，使页面可以脱离后端独立运行与验证。

## 工作区

- 主工作区挂在 backend_dev 且有并行会话在途修改，禁止切换分支。
- 使用独立 worktree：`git worktree add D:\ideaTest\MokaTest-frontend frontend_dev`。
- 依赖在新 worktree 单独 `yarn install`；新增依赖 `naive-ui`、`@vicons/ionicons5`。

## Mock 层（axios adapter 短路）

- 目录：`frontEnd/src/api/mock/`
  - `index.ts`：`setupMock()` 在 mock 开启时替换 `axios.defaults.adapter`；按「method + 去掉 baseURL 的路径」精确匹配路由表，未命中的请求放行原始 adapter 并打 warn。
  - `login.ts`：登录域 mock 路由。
- 开关：`.env.mock` 中 `VITE_USE_MOCK='true'`，`yarn dev --mode mock` 启用；关闭开关即回真实后端，页面与 api 层代码零改动。
- 返回体按 `HttpResponse` 结构构造（`{status, code:200, msg, data}`），现有响应拦截器无感知。
- login 域路由：
  - `POST /api/user/login` → `{ token }`
  - `POST /api/user/getInfo` → UserState；role 由 localStorage `mock:role` 控制（`super_admin` / `user`），用于验证两条登录跳转分支。

## Naive UI 地基（双库共存）

- 依赖：`naive-ui`（2.45.x）、`@vicons/ionicons5`。Vue 已是 3.5.34（yarn.lock 锁定），满足 naive 要求，无需升级。
- 挂载：`App.vue` 在 `a-config-provider` 外层包 `n-config-provider`（locale、dateLocale、theme、themeOverrides），Arco 侧原样保留。
- 主题对齐：`src/ui/theme.ts` 提供 `lightThemeOverrides` / `darkThemeOverrides`，色值取自 `@arco-design/web-vue/dist/arco.css` 实测值（主色 #165DFF 系、圆角 2px），保证迁移期新旧页面视觉一致。
- 暗色联动：`app store.theme` 为唯一事实源；`n-config-provider` 与离散 API 共同读取，`body[arco-theme]` 机制保留给 Arco 组件。
- Message 门面：`src/ui/compat/message.ts` 用 `createDiscreteApi(['message'])` 导出与 Arco 同形的 `Message.success/error/warning/info/loading`（接受字符串或 `{content, duration}`）。仅新迁移代码使用；既有 91 个 Message 调用文件与 `interceptor.ts` 本批不动。
- token 桥接：`src/assets/style/arco-token-bridge.less` 定义 Arco 命名的全局 CSS 变量（品牌色 rgb 三元组 + 中性色，亮暗两套，值与 arco.css 一致）。共存期由 Arco 样式供值、此文件值相同无冲突；移除 Arco 后由它接住全部 `var(--xxx)` 引用。

## 试点页 login

- `views/login/index.vue`：无 Arco 组件，不动。
- `views/login/components/login-form.vue`：按映射表转换。
  - `a-form @submit={errors,values}` → `n-form` + 按钮 `@click` + `validate()`（异常即校验失败）；输入框 `@keydown.enter` 提交保持回车习惯。
  - `a-form-item field/rules(hide-label)` → `n-form-item path/:rule`（trigger `['input','blur']`）。
  - `a-input` / `a-input-password` → `n-input`（password 用 `type="password"` + `show-password-on="click"` + `clearable`），prefix 图标改 `@vicons/ionicons5`（PersonOutline / LockClosedOutline）。
  - `a-checkbox :model-value/@change` → `n-checkbox v-model:checked`。
  - `a-link` → `n-button text type="primary"`。
  - `a-button long` → `n-button block`。
  - `Message` → `@/ui/compat/message` 门面。
  - 样式：`:deep(.arco-*)` 类名换 `.n-*`，44px/8px 控件节奏保留。
- Footer 组件与 `App.vue` 的 `a-watermark` 不动（全站共用，留后续批次）。

## 验证清单（`yarn dev --mode mock`）

1. /login 渲染 naive 表单，主色为 Arco 蓝（非 naive 默认绿）。
2. 空提交 → 表单项校验错误文案；回车提交路径可用。
3. 登录成功 → `Message.success` + 按角色跳转（`mock:role` 切换验证两个分支）。
4. 跳转后的主框架（Arco 页面）正常渲染 → 双库共存无冲突。
5. global-setting 切暗色 → login 页 naive 组件与全局 token 同步变暗。
6. mock 未命中路由 → 控制台 warn 且请求按原路径放行。

## 本批不做

91 个 Message 调用文件、`interceptor.ts`、全局图标 shim、Row/Col shim、表格/选择器批量转换、Footer、`arco-locale` localStorage 键名——留给后续批次。
