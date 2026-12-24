# API 测试前端对接文档

- 状态：implemented（待联调）

> 实施状态（2026-12-17）：本文覆盖 API 测试页面（菜单 `/interface-test` 下的接口管理、API 场景、环境配置、数据模板、自定义函数）关联的后端接口：接口管理、API 场景调试、环境管理、全局变量、自定义函数、数据模板、Mock 辅助、文件上传共 45 个 HTTP 端点及 1 个 WebSocket 端点。服务后端 context-path 为 `/api`，本文路径均已带 `/api` 前缀。字段、错误文案与业务规则以当前后端实现为准。

> 范围说明：API 场景的增删改查、步骤管理与目录树复用 UI 自动化的 `SceneController` / `StepController`，本文只列出所用端点并说明 API 场景差异，完整八段式说明见《UI场景-前端对接文档》。接口管理、环境、全局变量、数据模板、自定义函数、Mock 与文件上传为 API 测试专属或共用端点。各业务数据大多通过请求体/入参中的 `projectId`、`teamId` 显式归属，前端需传当前项目/团队 ID；数据模板与自定义函数接口会额外校验当前用户对目标项目的访问权限。

## 页面与接口归属

| 页面路由 | 前端页面 | 使用接口组 | 主要权限 |
|---|---|---|---|
| `/interface-test/apiList` | `views/apiManager/index.vue` | 接口管理、Mock 辅助、文件上传、API 场景调试（步骤内接口） | `auto:api:*`、`auto:scene:execute` |
| `/interface-test/sceneList` | `views/scene/api/index.vue`（复用 `views/scene/index.vue`，固定 `sceneCategory=API`） | 场景/步骤复用接口、API 场景调试 | `auto:scene:*`、`auto:step:*` |
| `/interface-test/envConfig` | `views/env/index.vue` | 环境管理、数据库连接测试 | `auto:env:*` |
| `/interface-test/dataTemplate` | `views/dataTemplate/index.vue` | 数据模板 | `auto:template:*` |
| `/interface-test/customFunction` | `views/customFunction/index.vue` | 自定义函数 | `auto:function:*` |

## 接口清单

### 接口管理

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 保存接口/目录 | `POST /api/interface/save` | `auto:api:update` | application/json |
| 查询接口目录树 | `GET /api/interface/folderList` | `auto:api:view` | application/json |
| 查询接口与目录完整树 | `GET /api/interface/apiListTree` | `auto:api:view` | application/json |
| 删除接口/目录 | `GET /api/interface/deleteApi` | `auto:api:delete` | application/json |
| 更新接口树排序 | `POST /api/interface/updateApiSort` | `auto:api:update` | application/json |
| 查询接口详情 | `GET /api/interface/getApiById` | `auto:api:view` | application/json |
| 复制接口 | `GET /api/interface/copyApi` | `auto:api:create` | application/json |
| 导入 Swagger/OpenAPI | `POST /api/interface/importSwagger` | `auto:api:create` | application/json |
| 按接口 ID 调试 | `GET /api/interface/debug` | `auto:api:execute` | application/json |
| 保存接口用例 | `POST /api/interface/saveCase` | `auto:api:update` | application/json |
| 查询接口下的用例 | `GET /api/interface/cases` | `auto:api:view` | application/json |
| 查询接口与用例关系树 | `GET /api/interface/interfaceCaseTree` | `auto:api:view` | application/json |
| 按请求配置直接调试 | `POST /api/interface/debugByConfig` | `auto:api:execute` | application/json |

### API 场景调试

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 调试 API 场景（同步返回） | `POST /api/apiScene/debug` | `auto:scene:execute` | application/json |
| API 场景实时调试 | `WS /api/ws/apiSceneDebug` | 握手未校验登录/权限，见「待确认事项」 | text（JSON 字符串） |

### 复用场景/步骤接口（API 场景）

场景管理（`/api/scene/*`，权限 `auto:scene:*`）：`allSceneList`、`folderList`、`addScene`、`updateScene`、`deleteFolderOrScene`、`copyScene`、`getSceneById`、`getSceneListByIds`、`updateSceneSort`、`updateSceneSetting`、`exportScenes`、`importScenesJson`。

步骤管理（`/api/step/*`，权限 `auto:step:*`）：`stepList`、`stepDetail`、`addStep`、`addAdjacentStep`、`getStepBySceneId`、`updateStep`、`deleteStep`、`updateStepSort`、`copyStep`、`disableStep`、`batchEnableStep`、`batchDisableStep`、`batchDeleteStep`、`importExistSceneStep`。

完整方法与入参见《UI场景-前端对接文档》。API 场景页固定传 `sceneCategory=API`；场景配置中的 `apiSceneConfig`、`apiEnvConfig` 以及 `API_REQUEST`/`SQL` 步骤详情结构见本文「数据结构」与「API 场景管理与调试」。

### 环境管理

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 保存/更新环境 | `POST /api/env/saveOrUpdate` | `auto:env:update` | application/json |
| 查询团队环境列表 | `GET /api/env/getEnvList` | `auto:env:view` | application/json |
| 删除环境 | `GET /api/env/delete` | `auto:env:delete` | application/json |
| 复制环境 | `GET /api/env/copy` | `auto:env:create` | application/json |
| 测试数据库连接 | `POST /api/env/db/testConnection` | `auto:env:update` | application/json |

### 全局变量

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 保存/更新全局变量 | `POST /api/globalVar/saveOrUpdate` | `auto:globalvar:update` | application/json |
| 查询团队全局变量列表 | `GET /api/globalVar/getGlobalArgList` | `auto:globalvar:view` | application/json |
| 删除全局变量 | `GET /api/globalVar/deleteById` | `auto:globalvar:delete` | application/json |

### 自定义函数

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 保存/更新函数 | `POST /api/customFunction/save` | `auto:function:update` | application/json |
| 查询项目函数列表 | `GET /api/customFunction/list` | `auto:function:view` | application/json |
| 查询函数详情 | `GET /api/customFunction/{id}` | `auto:function:view` | application/json |
| 删除函数 | `POST /api/customFunction/delete/{id}` | `auto:function:delete` | application/json |
| 试运行函数 | `POST /api/customFunction/testRun` | `auto:function:view` | application/json |

### 数据模板

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 保存/更新模板 | `POST /api/dataTemplate/save` | `auto:template:update` | application/json |
| 保存/更新文件夹 | `POST /api/dataTemplate/folder/save` | `auto:template:update` | application/json |
| 查询项目模板列表 | `GET /api/dataTemplate/list` | `auto:template:view` | application/json |
| 查询项目文件夹树 | `GET /api/dataTemplate/folder/list` | `auto:template:view` | application/json |
| 查询项目混合树 | `GET /api/dataTemplate/tree` | `auto:template:view` | application/json |
| 查询节点详情 | `GET /api/dataTemplate/{id}` | `auto:template:view` | application/json |
| 删除节点 | `POST /api/dataTemplate/delete/{id}` | `auto:template:delete` | application/json |
| 删除文件夹 | `POST /api/dataTemplate/folder/delete/{id}` | `auto:template:delete` | application/json |
| 拖拽排序/移动节点 | `POST /api/dataTemplate/sort` | `auto:template:update` | application/json |
| 复制模板 | `POST /api/dataTemplate/copy/{id}` | `auto:template:create` | application/json |
| 生成单条数据 | `POST /api/dataTemplate/generate` | `auto:template:view` | application/json |
| 批量生成数据 | `POST /api/dataTemplate/batchGenerate` | `auto:template:view` | application/json |
| 批量生成并导出文件 | `POST /api/dataTemplate/batchGenerate/export` | `auto:template:view` | 文件流 / application/json |

### Mock 辅助

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 按 Mock 表达式生成单值 | `POST /api/mock/generate` | `auto:api:view` | application/json |
| 按响应定义预览 Mock Body | `POST /api/mock/previewSchema` | `auto:api:view` | application/json |

### 文件上传

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 上传临时文件（FILE 类型参数） | `POST /api/file/upload` | `auto:api:update` / `auto:scene:update` / `auto:step:update` 任一 | application/json |
| 上传富文本图片 | `POST /api/file/uploadImage` | 无权限注解 | application/json（非统一壳） |
| 删除富文本图片 | `POST /api/file/deleteImage` | 无权限注解 | application/json |

## 共同约定

**响应外壳与错误码**：除数据模板导出接口与 WebSocket 外，接口响应媒体类型为 `application/json`。绝大多数接口统一外壳 `{ code, msg, data }`（SaResult）；`POST /api/apiScene/debug` 使用 ResponseVO 外壳，字段同为 `{ code, msg, data }`，成功 `msg` 为 `成功`。以响应体 `code` 判断结果，HTTP 状态不承载业务语义。

| code | 含义 | 说明 |
|---:|---|---|
| `200` | 成功 | SaResult 使用 `SaResult.ok()` 时 `msg` 为 `ok`；带自定义文案的成功场景见各接口说明；`/api/apiScene/debug` 的 `msg` 为 `成功` |
| `403` | 无权限 | 未捕获 `NotPermissionException` 固定返回 `msg=无权执行该操作`；数据模板/自定义函数项目权限不足时返回 `code=500` 及各自文案 |
| `11011` | 未登录 / 登录失效 | Sa-Token 未登录异常码，前端按登录失效处理 |
| `500` | 业务失败 / 服务器异常 | 参数缺失、业务校验失败、实体不存在等；`msg` 为后端文案，少数 `SaResult.error()` 未带文案时 `msg` 为空，前端需兜底提示 |

所有带权限注解的接口均需登录；未登录返回 `11011`，无权限返回 `403`，各接口「错误场景」不再重复列出。失败时 `data` 一般为 `null`；例外：`/api/interface/debug` 与 `/api/interface/debugByConfig` 在请求方法不受支持时返回 `code=500` 且 `data` 为 `status=error` 的 `TestHttpResponse`（`msg` 可能为空）。

**请求头**：

| Header | 必填 | 含义、默认值与约束 |
|---|---|---|
| `Authorization` | 是 | 登录接口返回的 token 原值，不加 `Bearer ` 前缀 |
| `X-Team-Id` | 建议必带 | 当前团队 ID，参与权限上下文解析 |
| `X-Project-Id` | 建议必带 | 当前项目 ID，参与权限上下文解析；API 模块列表/详情数据仍以接口显式传入的 `projectId`、`teamId` 为准 |

**HTTP 方法口径**：接口管理、环境管理、全局变量、Mock 控制器多数使用 `@RequestMapping` 未限定方法，前端按本文标注的 `GET`/`POST` 调用即可，后端不因方法不同改变行为。文件上传为 `multipart/form-data`，字段名固定 `file`；Axios 需让浏览器自动带 boundary，前端现有封装显式设置 `Content-Type: multipart/form-data`。

**ID、布尔与时间类型**：本模块主键、`projectId`、`teamId`、`parentId`、`envId`、`templateId` 等均为整数（`number`），`parentId=0` 表示根目录。`saveOrUpdate` 类接口成功时 `data` 返回对象主键数字（环境、全局变量、接口）或对象本体（数据模板、自定义函数），前端现有封装声明的 `boolean` 与后端实际返回不一致，见「待确认事项」。时间字段（`createTime`、`updateTime`、`deletedAt`）未单独加格式化注解，按平台全局 Jackson 日期配置输出，前端只展示或忽略即可。

**变量语法**：接口请求的 URL、Query、Header、Cookie、Body 及脚本中支持 `${变量名}` 与 `{{变量名}}` 占位替换；提取规则（`associationExtraction` / SQL 提取）产出的变量通过 `variableName` 写入变量池供后续请求引用。自定义函数调用语法为 `{{__CUSTOM(id, args)__}}`、`@custom(id, args)` 或脚本上下文 `context.utils.custom(id, ...)`。

**变量、Header/Cookie、断言的合并优先级**（单接口调试、API 场景共用同一套口径）：

- 变量优先级由低到高：全局变量 `VARIABLE` < 环境变量（启用项） < 场景变量（启用项） < 单接口请求已有变量。单接口调试合并环境时先放环境 `envVar`，再 `putAll` 请求的 `envInfo.envVariables`，同名以请求级为准；API 场景先构造「全局 < 环境 < 场景变量」的共享变量池，再注入步骤请求并覆盖请求中同名 `envVariables`（场景变量覆盖步骤请求变量）；步骤提取出的变量写入共享变量池供后续步骤使用。
- Header/Cookie 优先级由低到高：全局参数 < 环境 < 场景 < 接口/请求。后端按「低优先级在前」拼接后按名称去重，保留高优先级一条；Header 名称大小写不敏感；禁用项不参与合并并在结果中保留。
- 断言优先级：全局 `ASSERT` 类型参数 → 场景 `sceneAssertions`（来源 `SCENE`）→ 接口 `apiResultAssert`（来源 `API`）；响应定义开启校验时自动追加一条 `assertType=SCHEMA` 的 `AssertResult`。
- 单接口调试链路：先按 `envInfo.envId`（>0 才生效）实时查库合并当前环境配置，再合并全局参数。环境 Header/Cookie 以数据库当前启用的配置替换 `envInfo` 里的旧快照；环境缺失时按无环境继续执行。

**项目内容访问边界**：数据模板与自定义函数接口对目标 `projectId` 校验当前用户项目权限（超管或项目成员权限），无权限返回各自文案；接口管理、环境、全局变量、API 场景接口只按权限注解和主键操作，不做项目归属二次校验，前端不要跨项目传 ID。

**URL 安全校验**：`importSwagger`（填写 `url` 时）与 `debugByConfig`（`requestPath` 非空且不含 `${`/`{{` 时）会做静态 URL 校验：仅允许 `http://`/`https://`，需能解析主机名；作为测试平台**不拦截 localhost 与内网地址**。`/interface/debug` 不执行该静态校验。

**数据模板导出响应**：`batchGenerate/export` 成功时直接写文件流并设置 `Content-Disposition: attachment;filename=...`（文件名未 URL 编码）；模板不存在或无权限时不返回文件，而是 HTTP 200 + `application/json;charset=utf-8` 的 `{"code":500,"msg":"模板不存在"}` 或 `{"code":403,"msg":"无权限访问该模板"}`。前端以 `responseType: 'blob'` 接收后需按 `Content-Type` 判断是文件还是 JSON 错误。

## 交互流程与关键规则

### 接口目录、接口与用例

- `folderList` 返回只含一个虚拟根节点的数组：`id=0`、`apiName=根目录`、`apiNode=FOLDER`、`sort=0`，实际目录在 `children` 下；仅文件夹节点。
- `apiListTree` 结构相同，但包含目录与接口节点；节点按 `sort` 升序（`null` 排最后），按 `parentId` 组装父子；`parentId` 找不到父节点的节点不会出现在根列表中。
- `interfaceCaseTree` 不返回虚拟根，直接返回接口数组，每个接口节点的 `children` 为其用例节点；用例节点只设置 `id`、`apiName`、`apiNode=INTERFACE`、`apiType`，不设置 `sort`、`requestMethod`。
- 接口节点与用例节点共用 `api_request` 表：用例通过 `sourceDratId` 指向来源接口 ID；普通接口 `sourceDratId` 为 `null` 或 `0`。用例不出现在 `apiListTree` / `folderList` 的目录树中（前端需保证不被普通树接口混入）。
- 保存接口/目录统一走 `/interface/save`：`id` 为空新增、非空更新；新增时后端按同 `projectId` + `parentId` 下记录数 +1 生成 `sort`；不校验名称重复、项目归属或节点必填字段，前端需自行校验。`apiNode` 取 `FOLDER` 或 `INTERFACE`。
- 删除目录会递归逻辑删除该目录及全部后代，并删除后代中所有用例（`source_drat_id` 属于被删节点集合）及该目录下用例；删除接口会删除其下所有用例并逻辑删除接口自身。被删同父级中 `sort` 大于被删节点的兄弟节点 `sort` 前移。接口/目录不存在时直接返回成功（幂等）。有删除用例/接口时发布项目统计更新事件。
- 复制接口会复制全部字段（含 `envInfo`、`sourceDratId`、断言、提取、脚本等），`id` 置空、名称追加 `_副本`，不调整排序、不校验归属。
- `updateApiSort` 接收树形数组（可含 `children`），后端递归打平所有子节点后逐条更新 `id`、`parentId`、`sort` 等可拷贝字段；空数组直接成功；任一更新失败返回「更新失败」。虚拟根 `id=0` 不会被更新。
- 保存用例 `saveCase` 必传 `sourceDratId`，后端强制清空 `id`、`parentId=0`、`sort=0` 作为新记录插入，成功后发布项目 API 数 +1 事件。
- 接口调试结果中的断言、提取、响应定义校验都会写入返回的 `TestHttpResponse`；接口自身的提取规则来源为 `API`，全局断言来源为 `GLOBAL`。

### Swagger / OpenAPI 导入

- 请求为 `multipart/form-data`：表单字段绑定 `SwaggerImportDTO`（`projectId`、`teamId`、`parentId`、`groupByTags`、`overwrite`、`url`），文件可选项字段名 `file`。`file` 非空时优先读文件内容（UTF-8），否则按 `url` 远程解析；两者都为空返回「请上传 Swagger 文件或填写 URL」。
- 仅导入 `GET` / `POST` / `PUT` / `DELETE` 四种方法，其他方法计入 `skipped`，原因「不支持的请求方法」。
- 路径变量 `{var}` 转为 `{{var}}`；接口名取 `summary` → `operationId` → `METHOD path`，截断到 100 字符；文件夹取第一个 tag（截断 100 字符）否则「未分类」。
- `groupByTags` 默认 `true`：按 tag 在目标父目录下查找同名 FOLDER，不存在则创建；`parentId` 默认 `0`；`teamId` 默认 `0`。
- 已存在判定：同 `projectId` + `parentId` + `requestMethod` + `requestPath` 的未删除接口。`overwrite=false` 时跳过并记录原因「接口已存在」；`overwrite=true` 时覆盖更新接口名称、方法、路径、Header/Query/Cookie、Body、响应示例、Mock 响应、更新时间/人，`baseUrl` 非空时覆盖 `envInfo.baseUrl`，保留 `id`、`sort`、创建信息、来源、父目录及用户已有断言/提取/脚本。
- 新建接口类型固定 `HTTP`、`apiNode=INTERFACE`，断言/提取/脚本初始化为空数组；`servers[0].url` 非空时写入新建接口（及覆盖时）的 `envInfo.baseUrl`。
- `folderCount` 只统计本次新建的文件夹数量，不含复用已有文件夹。

### 单接口调试与按配置调试

- `GET /interface/debug?id=`：按 ID 读取接口配置（不存在返回「接口不存在」）→ 合并环境（若 `envInfo.envId>0`）→ 合并全局参数 → 按 `apiType` 选执行器（`SQL` 走 SQL 执行器；其余按 `requestMethod` 选 HTTP 执行器）→ 执行请求 → 执行 `associationExtraction` 提取 → 执行 `apiResultAssert` 断言 → 若响应定义开启校验则追加 SCHEMA 断言结果 → 返回 `TestHttpResponse`。
- `POST /interface/debugByConfig`：不查库，直接按请求体 `ApiRequest` 执行，流程同上；适用于保存前调试/未保存草稿，返回 `apiId`/`apiName` 取自请求体（可能为空）。
- 方法缺失或不受支持时返回 `code=500`，`data` 仍为 `TestHttpResponse`：`status="error"`、`errorMessage="请求方法不能为空"` 或 `"Unsupported request method: <method>"`，`msg` 为空字符串/空，前端需读取 `data.errorMessage`。
- 网络层失败（超时、连接失败等）由执行器包装为 `TestHttpResponse` 正常返回（`code=200`），通过 `data.status`（`success`/`failed`/`error`）与 `data.errorMessage` 判断，不要只看 `code`。
- `debug` 不校验 URL 安全性；`debugByConfig` 在 `requestPath` 非空且不含 `${`/`{{` 时，用「绝对路径优先，否则 `envInfo.baseUrl` + 相对路径」拼出最终 URL 做静态校验，返回 `code=500` 且 `msg` 为校验文案；含占位符时跳过静态校验，由执行器替换变量后处理。
- 响应结构校验异常被捕获记录日志，不影响主流程返回。

### API 场景管理与调试

- API 场景的树、目录、场景配置、导出/导入与步骤增删改查全部复用 `/api/scene/*`、`/api/step/*`，页面固定 `sceneCategory=API`。与 UI 场景一致的规则（树、排序、复制、步骤运行态写保护、`sceneSetting` 为 JSON 字符串等）见《UI场景-前端对接文档》。
- API 场景额外使用 `sceneSetting` 中的 `apiSceneConfig`（场景级 Header/Cookie/变量/断言、环境选择）与 `apiEnvConfig`（场景接口执行环境快照，导出时会清空）；结构见「数据结构」。
- 场景调试支持步骤类型：`API_REQUEST`、`SQL`、`WAIT`、`SCRIPT`、`IF`、`FOR`、`WHILE`。顶级步骤按 `orderIndex` 升序执行，跳过 `isDisable=1` 的步骤；任一步骤失败（`success=false`）立即停止后续顶级步骤（固定开启失败停止）；场景整体最长执行 5 分钟，超时追加一个 `status=FAILURE`、`errorMessage="场景执行超时，已超过最大允许时间"` 的结果并终止。
- `POST /api/apiScene/debug` 为同步调试，等待场景全部执行完成后一次性返回 `ApiSceneDebugResult`；场景没有步骤时返回 `stepResults=[]`、`overallSuccess=true`、`message="场景下没有步骤"`，正常执行时 `message` 为空。
- 每个步骤结果包含 `success`、`status`（`SUCCESS`/`FAILURE`/`SKIPPED`）、`errorMessage`、`response`、`startTime`/`endTime`（毫秒时间戳）、`assertionResults`、`extractedVariables`、`childrenResults` 以及计算属性 `timeConsuming`（`endTime-startTime`）。`SKIPPED` 结果 `success=true`。
- `WAIT` 步骤：等待 `waitTime` 秒，成功时仍把「等待 N 秒」放在 `errorMessage`；被中断时 `errorMessage="等待被中断"`。
- `SCRIPT` 步骤：`scriptContent` 为空时跳过执行且成功；执行失败或脚本断言失败时 `success=false`，`errorMessage` 带错误与日志；成功时 `errorMessage` 为控制台日志拼接或「脚本执行成功」。
- `IF` / `FOR` / `WHILE` 控制流：条件字段与 UI 场景文档一致；`FOR` 次数与 `WHILE` 最大循环次数默认 1，范围钳制到 1~9999；子步骤失败会终止本控制流内后续子步骤；父结果 `success` 为全部子结果成功，成功时 `errorMessage` 分别说明「条件满足，执行子步骤」「条件不满足，跳过子步骤」「循环 N 次」「循环 N 次（最大 M）」，`childrenResults` 为子步骤结果列表（`FOR`/`WHILE` 为各轮平铺结果）。
- `API_REQUEST` 步骤：优先解析 `stepDetail.apiConfig` 为 `ApiRequest`，否则按 `apiRequestId` 查库；详情为空返回「步骤详情为空」，无配置返回「未配置API请求」，接口不存在返回「API接口不存在: ID」。执行前依次合并场景配置、环境配置、全局参数、共享变量（全局变量 + 环境变量 + 场景变量，步骤变量覆盖同名）；若场景配置了 `apiSceneConfig` 但 `environmentId` 为空，会强制清空请求的 `envInfo.baseUrl`/`serve`/`envId`/`envName`（场景未选环境时不使用步骤自带服务地址）。HTTP 响应非 2xx 时 `success=false`，`errorMessage` 为「HTTP状态码: N」；断言失败时为「断言失败: 失败数/总数」。
- `SQL` 步骤：优先解析 `stepDetail.apiConfig`，否则用 `stepDetail.sqlConfig` 构造 SQL 请求，最后按 `apiRequestId` 查库；缺少详情/接口/语句分别返回「SQL 步骤详情为空」「SQL 接口不存在: ID」「未配置 SQL 语句或接口引用」；失败时 `errorMessage` 为执行器返回的错误或「SQL 执行失败」，断言失败为「断言失败: 失败数/总数」，异常为「SQL 步骤执行异常: ...」。
- 步骤执行抛异常时返回 `steps` 中该步骤结果 `success=false`、`errorMessage="步骤执行异常: ..."`；不支持的步骤类型返回 `SKIPPED`、`errorMessage="不支持的步骤类型: <type>"`。
- 步骤变量在步骤间共享：`API_REQUEST` / `SQL` 提取出的变量会写入共享变量池，后续步骤可引用。

### API 场景 WebSocket 实时调试

- 连接地址：`${wsBase}/api/ws/apiSceneDebug`（`ws://` 或 `wss://`），允许跨域 `*`；握手拦截器当前不校验登录/权限（见「待确认事项」）。
- 客户端发送文本命令：
  - `start_<sceneId>`：从头执行整个场景；
  - `from_<sceneId>_<stepId>`：从指定顶级步骤（传入子步骤 ID 时先归一到其顶级祖先）开始执行，含该步；
  - `only_<sceneId>_<stepId>`：仅执行指定顶级步骤（优先于 `from_`）；
  - `q`：中断当前执行线程（连接关闭同样会中断）。
- 服务端消息均为经 FastJSON 序列化的文本：控制消息是 JSON 字符串（如 `"启动成功"`、`"执行结束"`、`"启动失败：已有执行中的调试"`、`"启动失败: <msg>"`、`"执行异常: <msg>"`），步骤结果是 `ApiStepResult` JSON 对象。前端解析后必须**先判断是否为对象**（`typeof parsed === 'object'`）再按步骤结果处理，不能先对字符串做 `includes("执行异常")` 判断，否则失败步骤的 `errorMessage` 含「执行异常」时会被误判为控制消息。
- 每条连接同一时刻只允许一个调试线程；重复发送启动命令返回 `"启动失败：已有执行中的调试"`。执行期间顺序为：`"启动成功"` → 每个顶级步骤完成的 `ApiStepResult` 对象（控制流父步骤在子步骤全部结束后一次性推送完整 `childrenResults`）→ `"执行结束"`；异常时推送 `"执行异常: ..."`。
- 场景为空时服务端不发步骤结果，直接 `"启动成功"` → `"执行结束"`。执行线程被 `q` 或连接关闭中断时，在下一个顶级步骤开始前检查中断并停止，不再推送后续步骤。
- 条件步骤/循环步骤执行过程中，仅通过 WebSocket 额外推送父步骤的中间进度快照（`errorMessage="执行中，已完成 N 个子步骤"`，子结果为无 `response` 的轻量结果），最终再推送完整结果；同步调试接口无此中间快照。
- 执行流程、超时、失败即停、步骤类型规则与同步调试一致。

### 环境管理

- 环境按 `teamId` 归属，列表返回该团队未删除环境；无分页、无显式排序。保存时 `id` 为空新增并写创建人/时间，非空更新并写更新人/时间；`envName`、`teamId`、`cookies`、`headers`、`envVar`、`serve`、`dbs` 等字段原样保存，不校验名称重复。
- 复制环境复制全部字段，名称追加 `_副本`，清空 `id`/更新时间/更新人，重新写创建人/时间；成功返回新环境 ID。
- 删除为逻辑删除并写 `deletedAt`；环境不存在返回「环境不存在」。
- 数据库连接测试 `db/testConnection` 不落库，按 `DataBaseParameter` 即时尝试连接，返回 `DbTestResult`。

### 全局变量

- 全局变量按 `teamId` 归属，按 `teamId` 列表查询，无分页。`type` 取 `HEADER` / `COOKIE` / `VARIABLE` / `ASSERT`；`ASSERT` 类型的断言配置放 `globalAssert`；`disabled=true` 的参数不参与请求合并。
- 保存/更新统一 `saveOrUpdate`，`id` 为空新增、非空更新；不校验名称重复、不写创建/更新时间。删除为逻辑删除。

### 自定义函数

- 函数按 `projectId` 归属，列表按 `sort` 升序、同 `sort` 按 `id` 升序；列表/详情/保存/删除/试运行均校验项目访问权限。
- 保存校验顺序与文案：请求体为空「函数数据不能为空」→ `projectId` 空「所属项目不能为空」→ `teamId` 空「所属团队不能为空」→ 无项目权限「无权限访问该项目」→ `funcName` 空「函数名称不能为空」→ 名称含 `,()（），` 中任一字「函数名称不能包含逗号和括号」→ 同项目同名（排除自身）「当前项目已存在同名函数，请换一个名称」→ `funcCode` 空「函数体不能为空」→ `funcParams` 不合法「参数定义不合法：只支持逗号分隔的标识符（字母/数字/下划线/$，字母开头）」。
- 参数定义 `funcParams` 为空串时归一化为空；只保留合法标识符（正则 `[A-Za-z_$][A-Za-z0-9_$]*`），非法字符导致整个参数定义校验失败。`funcName` 去首尾空格后保存。
- 新增时 `sort` 为空取项目内最大 `sort`+1（无数据为 0），写创建/更新人及时间；更新时校验函数存在与函数原项目权限，写更新人/时间，清空创建字段。
- 试运行 `testRun`：请求体 `{id, args}`，`id` 支持数字或字符串形式的数字，`args` 非数组时按空数组处理；在沙箱中执行返回 `{success, value, errorMessage, consoleLogs, executionTimeMs}`。注意该接口权限为 `auto:function:view`。

### 数据模板

- 数据模板与文件夹共表，`nodeType` 取 `FOLDER` / `TEMPLATE`；`parentId=0` 表示根目录。
- 模板保存校验：请求体空「模板数据不能为空」→ `projectId` 空「所属项目不能为空」→ `teamId` 空「所属团队不能为空」→ 无项目权限「无权限访问该项目」→ 名称为空「模板名称不能为空」→ 父目录不为 0 时校验存在/未删除/类型为目录（「所属文件夹不存在」）及同项目（「所属文件夹与模板不在同一项目」）→ 继承校验：`extendsId` 等于自身「模板不能继承自身」、父模板缺失或非模板「继承的父模板不存在」、跨项目「继承的父模板与模板不在同一项目」、继承链成环「模板继承存在循环引用」→ 新建同目录重名「该目录下已存在同名模板」；更新时校验节点存在「模板不存在」、节点类型「该节点不是模板」、跨项目变更需对原项目有权限「无权限访问该模板原所属项目」、同目录重名「该目录下已存在同名模板」。
- 保存模板时 `nodeType` 强制为 `TEMPLATE`；名称去首尾空格；新建时 `isShared` 为空默认 `1`，`sort` 为空取同项目同父目录最大 `sort`+1；更新时保留创建信息。成功返回完整模板对象。
- 文件夹保存校验：请求体空「文件夹数据不能为空」→ `projectId` 空「所属项目不能为空」→ 无项目权限「无权限访问该项目」→ 名称为空「文件夹名称不能为空」→ 更新时不能设为自身子级「不能将文件夹设置为自身子级」、不能移动到自身或后代内「不能将文件夹移动到自身或其子文件夹内」、原节点不存在或非文件夹「文件夹不存在」→ 父目录存在/未删除/为目录「父文件夹不存在」、同项目「父文件夹与当前文件夹不在同一项目」→ 同目录重名「该目录下已存在同名文件夹」。保存时强制 `nodeType=FOLDER`，清空 `templateSchema`/`isShared`/`description`；新建时 `sort` 为空取同目录最大 `sort`+1。
- 列表 `list` 只返回项目下未删除的 `TEMPLATE` 节点，按 `updateTime` 降序；`folder/list` 与 `tree` 都返回只含一个虚拟根节点的数组：`{id:0,name:"根目录",parentId:0,nodeType:"FOLDER",sort:0,children:[...]}`。`folder/list` 只包含文件夹节点（虚拟根 `children` 为文件夹树）；`tree` 包含文件夹与模板混合树。树节点按 `sort` 升序（`null` 排最后），文件夹节点的 `templateCount` 递归统计其下所有模板数量。
- 详情 `GET /dataTemplate/{id}` 可返回模板或文件夹原始 `DataTemplate`，不限制节点类型；不存在返回「模板不存在」。
- 复制仅支持 `TEMPLATE`：源节点不存在或非模板返回「模板不存在或不是数据模板」；复制同项目、同父目录、同描述、`templateSchema`、`isShared`，名称依次生成「原名 副本」「原名 副本(2)」「原名 副本(3)」…，`sort` 取目录末尾；不复制 `extendsId`；成功返回新模板对象。
- 删除 `delete/{id}` 与 `folder/delete/{id}` 走同一服务逻辑：节点不存在「节点不存在」，无权限「无权限访问该节点」；文件夹递归逻辑删除所有后代（含模板与子文件夹），模板仅删自身；删除后同父级中 `sort` 大于被删节点的节点前移。成功 `msg=删除成功`、`data=null`。
- 排序/移动 `sort` 接收整棵树数组：递归打平并按树中位置重置每个节点的 `parentId` 与 `sort`（从 0 递增）；空数组直接「排序完成」；所有已存在节点必须属于同一项目（「排序节点必须属于同一项目」）且当前用户有权限（「无权限访问该项目」）；移动节点时校验目标父文件夹存在「父文件夹不存在」、同项目「父文件夹与节点不在同一项目」、文件夹不能移入自身或后代「不能将文件夹移动到自身或其子文件夹内」。不存在的节点 ID 被跳过。
- 生成单条 `generate?id=`：模板不存在（或非模板）「模板不存在」，无权限「无权限访问该模板」；`templateSchema` 为空返回 `{}`；生成结果为 Map 直接返回，否则包装为 `{"value": <result>}`。
- 批量生成 `batchGenerate?id=&count=`：`count` 为空或 `<=0` 时按 1 条；`count>1000` 返回「单次生成数量不能超过 1000」；返回数据 Map 数组。
- 批量导出 `batchGenerate/export?id=&count=&format=`：`count` 为空或 `<=0` 按 1，`count>1000` **钳制为 1000**（不报错）；`format` 去空格转大写，默认 `JSON`，支持 `JSON`/`CSV`/`EXCEL`；文件名 `<模板名>_<count>_<当前毫秒时间戳>`，扩展名分别 `.json`/`.csv`/`.xlsx`。CSV 首行为首条数据的列名逗号拼接，值含逗号/引号/换行时加引号并转义引号；JSON 使用格式化输出；EXCEL 使用首条数据生成表头。模板不存在/无权限时返回 JSON 错误体（不是文件流）。

### Mock 辅助

- `generate` 按请求体 `expression` 调用 Mock/模板表达式生成单个字符串值；`expression` 为空/`null` 时返回成功且 `data=""`。
- `previewSchema` 按 `ResponseSchema` 解析有效结构并调用 Mock 生成器生成 JSON 字符串（`data` 为字符串，前端需 `JSON.parse`）。`responseSchema` 为空或 `mode` 为空/`NONE` 返回「未配置响应定义」；模板不存在或内联 `schema` 为空返回「响应定义未配置有效的结构（模板不存在或内联 schema 为空）」。

### 文件上传

- `/api/file/upload` 上传临时文件，`file` 为 multipart 字段名；单文件大小超过 10MB 返回「文件大小不能超过 10MB」（注意框架全局 `MaxUploadSizeExceededException` 另有文案「上传文件大小超过…」）；成功 `msg=上传成功`，`data={fileId, fileName}`。接口参数 `type=FILE` 时前端把 `fileId` 写入该参数行的 `value`。
- `/api/file/uploadImage` 是富文本编辑器上传接口，返回 wangEditor 结构 `{errno:0,data:{url,alt,href}}` 或 `{errno:1,message:"图片上传失败：..."}`，不使用 `{code,msg,data}` 外壳；返回的 `url` 为 `/api/file/download?fileId=...`。
- `/api/file/deleteImage` 请求体为 `fileId` 字符串数组；空数组返回成功且 `msg=无文件需要删除`、`data=null`；非空返回 `msg=删除完成`、`data={successCount, failCount}`。
- 旧接口 `GET /api/file/image?fileId=` 仍保留下载文件，但注释约定统一使用 `/api/file/download?fileId=`（该下载端点由存储模块提供，不在本文接口清单内）。

## 数据结构

### 接口实体 ApiRequest / 保存入参 AddApiInterfaceDTO

两者字段一致（`AddApiInterfaceDTO` 不含审计字段与删除字段，`ApiRequest` 另含 `createTime`、`createUserId`、`updateTime`、`updateUserId`、`isDeleted`、`deletedAt`）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | number | 主键，新增不传 |
| `parentId` | number | 父目录 ID，`0` 为根目录 |
| `projectId` / `teamId` | number | 所属项目 / 团队 |
| `apiName` | string | 接口/目录名称 |
| `apiNode` | string | `FOLDER` 目录 / `INTERFACE` 接口（用例也为 `INTERFACE`） |
| `apiType` | string | `HTTP` / `SQL` / `TCP` / `WEBSOCKET` |
| `requestMethod` | string | `POST` / `GET` / `PUT` / `DELETE` / `PATCH`，HTTP 接口使用 |
| `requestPath` | string | 请求路径，可相对路径或完整 URL，可含 `${var}` / `{{var}}` |
| `requestHeader` | RequestParameter[] | 请求头 |
| `cookies` | RequestParameter[] | Cookie |
| `query` | RequestParameter[] | Query 参数 |
| `body` | Body | 请求体 |
| `envInfo` | RequestExecuteInfo | 环境信息/服务地址/请求级变量/环境 Header 与 Cookie |
| `sqlConfig` | SqlConfig | SQL 接口配置 |
| `sort` | number | 同级排序 |
| `associationExtraction` | ApiExtraction[] | 响应提取规则 |
| `preScript` / `postScript` | ScriptItem[] | 前置/后置脚本，按 `sort` 升序执行，仅 `enabled=true` 执行 |
| `mockResponse` | MockResponse | Mock 响应配置 |
| `authConfig` | AuthConfig | 接口鉴权配置 |
| `responseExamples` | ApiResponseExample[] | 响应示例（含 Swagger 导入生成） |
| `responseSchema` | ResponseSchema | 响应结构定义（模板/内联/覆盖/校验） |
| `apiResultAssert` | AssertParameter[] | 接口断言 |
| `sourceDratId` | number | 用例的来源接口 ID；普通接口为 `null` 或 `0` |

### 接口树节点 ApiFolderTreeVO

字段：`id`、`parentId`、`projectId`、`teamId`、`apiName`、`apiNode`、`requestMethod`（字符串）、`apiType`（字符串）、`sort`、`createTime`、`createUserId`、`updateTime`、`updateUserId`、`children: ApiFolderTreeVO[]`。`requestMethod`、`apiType` 在树接口中为字符串，不用枚举对象。

### 请求参数与请求体

`RequestParameter`：`name`、`value`、`type`（`STRING` / `INTEGER` / `NUMBER` / `BOOLEAN` / `JSON` / `FILE` / `ARRAY`）、`description`、`disabled`（boolean）、`mockConfig`（MockConfig，可空；为 `null` 时 JSON 可不输出）。

`Body`：`mode`（`NONE` / `FORM_DATA` / `X_WWW_FORM_URLENCODED` / `JSON` / `XML` / `BINARY`）、`formData: RequestParameter[]`、`xWwwFormUrlencoded: RequestParameter[]`、`json`（string）、`xml`（string）、`schemaBinding: ResponseSchema`（`mode=JSON` 且配置后按定义生成 JSON 请求体，优先于手写 `json`，忽略 `validateEnabled`）。

`RequestExecuteInfo`：`database`（预留）、`envId`（`null`/`0` 表示未选环境）、`envName`、`baseUrl`（服务地址，与相对路径拼接）、`serve: ServeParameter`（`{id,name,address}`，预留）、`envVariables: Map<String,String>`、`envCookies: RequestParameter[]`、`envHeaders: RequestParameter[]`。

`AuthConfig`：`authType`（`NONE` / `BEARER` / `BASIC` / `API_KEY`，默认 `NONE`）、`token`、`username`、`password`、`keyName`、`keyValue`、`keyIn`（`header` / `query`，默认 `header`）。`token`/`username`/`password`/`keyValue` 支持 `${var}`；执行时机在变量替换后、发送请求前；优先级低于手写 Header 同名项。

`ApiExtraction`：`type`（`JSON_PATH` / `REGEX` / `HEADER` / `COOKIE` / `STATUS_CODE`）、`expression`、`variableName`、`defaultValue`、`description`、`disabled`（默认 `false`）。

`AssertParameter`：`apiAssertType`（`HEADER` / `BODY` / `STATUS_CODE` / `RESPONSE_TIME` / `CUSTOM` / `SCHEMA`）、`field`、`assertRelationship`、`assertValue`、`disabled`（默认 `false`）、`source`（运行时填充 `GLOBAL`/`ENVIRONMENT`/`SCENE`/`API`，不持久化）。

`ScriptItem`：`id`（前端生成 UUID）、`name`、`content`（JavaScript）、`enabled`（默认 `true`）、`sort`（默认 `0`）。

`ApiResponseExample`：`statusCode`（number）、`description`、`contentType`、`headers: RequestParameter[]`、`body`（RAW 文本）、`bodyMode`（默认 `RAW`，当前仅支持 RAW）。

### 响应定义、Mock 与 SQL 配置

`ResponseSchema`：`mode`（`NONE` / `TEMPLATE` / `INLINE`，默认 `NONE`）、`templateId`（number）、`schema`（MockFieldRule，内联结构）、`hiddenFields: string[]`、`overrideFields: MockFieldRule[]`、`validateEnabled`（boolean，默认 `true`）。

`MockResponse`：`enabled`（boolean）、`statusCode`（默认 `200`）、`headers: RequestParameter[]`、`body`、`bodyMode`（默认 `RAW`）、`rules: MockFieldRule`、`delayMs`（number）。

`MockConfig`（参数 Mock 配置）：`type`（规则名）、`caseType`、`locale`、`min`、`max`、`scale`、`length`、`format`、`choices`、`fixedValue`、`templateId`。

`MockFieldRule`（模板/响应定义/Mock 规则统一节点）：`fieldName`、`description`、`fieldType`（`STRING` / `INT` / `LONG` / `FLOAT` / `DOUBLE` / `BOOLEAN` / `ARRAY` / `OBJECT` / `TEMPLATE`）、`nullable`、`required`、`isEnum`（弃用）、`isConstant`、`ruleType`（`name` / `phone` / `email` / `int` / `long` / `float` / `double` / `date` / `uuid` / `text` / `choice` / `idCard` / `company` / `address` / `fixed` / `template` / `null` 等）、`fixedValue`、`minItems`、`maxItems`、`uniqueItems`、`templateId`、`excludedFields: string[]`、`format`、`minLength`、`maxLength`、`min`、`max`、`scale`、`pattern`、`defaultValue`、`choices`、`charset`、`caseType`、`length`、`locale`、`children: MockFieldRule[]`（`OBJECT` 属性或 `ARRAY` 元素对象属性）；旧字段 `params`、`arrayLength`、`arrayElementType` 已废弃，顶层字段优先。对象/数组/TEMPLATE 引用结构使用 `children`、`minItems`/`maxItems`、`uniqueItems`、`templateId`、`excludedFields` 描述。

`SqlConfig`：`sql`（string）、`dbConnectionName`、`dbConfig: DataBaseParameter`、`timeout`（默认 30 秒）、`maxRows`（默认 1000）、`params: SqlParam[]`、`sqlExtractions: SqlExtraction[]`、`sqlAssertions: SqlAssertion[]`。

- `SqlParam`：`name`、`value`、`type`（`STRING` / `INT` / `FLOAT` / `DATE`）。
- `SqlExtraction`：`variableName`、`columnName`、`jsonPath`、`rowIndex`、`defaultValue`、`disabled`、`description`。
- `SqlAssertion`：`columnName`、`jsonPath`、`condition`（`EQUALS` / `NOT_EQUALS` / `CONTAINS` / `NOT_CONTAINS` / `GT` / `LT` / `GE` / `LE` / `REGULAR`）、`expectedValue`、`rowIndex`、`disabled`、`description`。

### 调试结果 TestHttpResponse

| 字段 | 类型 | 说明 |
|---|---|---|
| `apiId` / `apiName` | number / string | 被调试接口标识（按配置调试未保存时可能为空） |
| `uuid` | string | 本次执行唯一 ID |
| `status` | string | `success` 成功 / `failed` 业务失败或断言失败 / `error` 执行错误 |
| `errorMessage` | string | 错误说明 |
| `requestUrl` | string | 最终请求 URL |
| `requestMethod` | string | 请求方法（SQL 为 `SQL`） |
| `requestHeaders` | Map<string,string> | 实际发送的请求头 |
| `requestBody` | byte[] | 请求体字节（前端展示需注意序列化形式） |
| `rawRequestHeader` | string | 原始请求头文本 |
| `requestBytes` | number | 请求体字节数 |
| `statusCode` | number | HTTP 状态码 |
| `responseStatusMsg` | string | HTTP 状态消息 |
| `responseHeaders` | Map<string,string> | 响应头 |
| `cookies` | Map<string,string> | 响应 Cookie |
| `rawBody` | byte[] | 原始响应体字节 |
| `bodyAsString` | string | 响应体文本（场景步骤响应对象中提供） |
| `rawResponseHeader` | string | 原始响应头文本 |
| `responseTimeMs` | number | 耗时毫秒 |
| `responseBytes` | number | 响应字节数 |
| `finalUrl` | string | 重定向后的最终 URL |
| `redirectHistory` | string[] | 重定向历史 |
| `remoteIp` | string | 远端 IP |
| `executorIp` | string | 执行机 IP |
| `assertionResults` | AssertResult[] | 断言及 schema 校验结果 |
| `extractedVariables` | Map<string,Object> | 提取变量 |
| `extractionDetails` | ExtractionDetail[] | 每条提取规则详情 |
| `globalVariableTrack` | Map<string,Object> | 全局变量追踪 |
| `variableTrack` | object | 变量替换追踪 |
| `scriptConsoleLog` | string[] | 脚本控制台日志 |
| `scriptAssertions` | object[] | 脚本断言结果 |
| `exception` | object | 异常信息（可空） |
| `requestStartTime` / `requestEndTime` | number | 请求起止时间戳（毫秒） |

`AssertResult`：`success`（Boolean）、`assertTip`、`assertType`、`assertRelationship`、`actualValue`、`source`（`GLOBAL` / `ENVIRONMENT` / `SCENE` / `API`）。

`ExtractionDetail`：`variableName`、`value`、`type`、`expression`、`source`、`success`、`errorMessage`。

### API 场景调试结构

`SceneSetting`：`sceneBrowserConfig`、`setting`、`apiEnvConfig: RequestExecuteInfo`、`apiSceneConfig: ApiSceneConfig`。`Scene.sceneSetting` 是 JSON 字符串，读写需 `JSON.parse` / `JSON.stringify`。

`ApiSceneConfig`：`sceneHeaders: RequestParameter[]`、`sceneCookies: RequestParameter[]`、`sceneVariables: RequestParameter[]`、`sceneAssertions: AssertParameter[]`、`environmentId`（number）、`environmentName`（string）。

API 场景步骤详情（`TestStep.stepDetail` 为 JSON 字符串）：

- `API_REQUEST`：`{ apiRequestId?: number, apiName?: string, apiConfig?: ApiRequest }`；`apiConfig` 优先。
- `SQL`：与 `API_REQUEST` 相同字段，可内含 `apiConfig`，或直接使用步骤内的 `sqlConfig`（`SqlConfig`）等字段；后端按步骤详情反序列化后组装 SQL 请求。
- `WAIT`：`{ waitType: "TIME", waitTime: number }`（秒）。
- `SCRIPT`：`{ scriptContent: string }`。
- `IF`：`{ conditionList: AssertStepDTO[], conditionalRelationship: "AND" | "OR" }`。
- `WHILE`：`{ conditionList: AssertStepDTO[], conditionalRelationship: "AND" | "OR", maxLoopCount: number }`。
- `FOR`：`{ cycleType: "TIMES" | "FILES", cycleTimes: number, cycleFile?: string }`。
- 条件项 `AssertStepDTO`：`assertText`（变量名）、`exceptValue`（期望值）、`assertRelationship`（默认 `EQUALS`，支持 `EQUALS` / `NOT_EQUALS` / `CONTAINS` / `NOT_CONTAINS` / `GT` / `LT` / `GE` / `LE` / `REGULAR`）。

`ApiSceneDebugResult`（同步调试 `data` 或 WS 中聚合结构）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `stepResults` | ApiStepResult[] | 顶级步骤结果列表 |
| `overallSuccess` | boolean | 所有步骤结果 `success` 均为 true，空列表为 true |
| `message` | string | 正常执行为空；无步骤时为「场景下没有步骤」 |

`ApiStepResult`：

| 字段 | 类型 | 说明 |
|---|---|---|
| `stepId` / `stepName` | number / string | 步骤标识 |
| `success` | boolean | 步骤是否成功（`SKIPPED` 也为 true） |
| `status` | string | `SUCCESS` / `FAILURE` / `SKIPPED` |
| `errorMessage` | string | 错误说明；成功时部分步骤也放执行说明/日志 |
| `response` | ApiStepResponseVO | 请求响应详情，非请求步骤/轻量进度快照可为空 |
| `startTime` / `endTime` | number | 起止毫秒时间戳 |
| `timeConsuming` | number | 计算字段 `endTime-startTime` |
| `assertionResults` | AssertResult[] | 本步骤断言结果汇总 |
| `extractedVariables` | Map<string,Object> | 本步骤提取的变量 |
| `childrenResults` | ApiStepResult[] | IF/FOR/WHILE 子步骤结果（FOR/WHILE 为各轮平铺） |

`ApiStepResponseVO`：`apiId`、`apiName`、`status`、`requestUrl`、`requestMethod`、`requestHeaders`（Map）、`requestBody`（UTF-8 字符串）、`statusCode`、`responseStatusMsg`、`responseHeaders`（Map）、`cookies`（Map）、`bodyAsString`、`responseBytes`、`responseTimeMs`、`requestBytes`、`assertionResults`、`extractedVariables`、`extractionDetails`、`variableTrack`、`scriptConsoleLog`、`scriptAssertions`、`errorMessage`。

### 环境、全局变量与数据库连接

`Environment`（保存入参 `AddEnvDTO` 与其字段一致）：`id`、`envName`、`teamId`、`cookies: RequestParameter[]`、`headers: RequestParameter[]`、`envVar: RequestParameter[]`、`serve: ServeParameter[]`、`dbs: DataBaseParameter[]`、`createTime`、`createUserId`、`updateTime`、`updateUserId`、`isDeleted`、`deletedAt`。

`DataBaseParameter`：`dataBaseType`（`MYSQL` / `ORACLE` / `SQLSERVER` / `POSTGRESQL` / `DB2` / `H2` / `MARIADB` / `SQLITE` / `OTHER`）、`name`、`dbName`、`value`、`ip`、`port`、`userName`、`password`、`charset`、`description`。

`DbTestResult`：`success`（boolean）、`message`（成功为「连接成功」或失败原因）、`dbVersion`（string）、`latencyMs`（number）。

`GlobalVar`（保存入参 `AddGlobalVarDTO` 同）：`id`、`teamId`、`type`（`HEADER` / `COOKIE` / `VARIABLE` / `ASSERT`）、`description`、`name`、`value`、`globalAssert: AssertParameter[]`（`type=ASSERT` 时使用）、`disabled`（boolean）、`isDeleted`、`deletedAt`。

### 自定义函数

`CustomFunction`：`id`、`teamId`、`projectId`、`funcName`、`funcParams`（逗号分隔参数名）、`funcCode`（JS 函数体）、`description`、`sort`、`createUserId`、`updateUserId`、`createTime`、`updateTime`、`isDeleted`、`deletedAt`。

`testRun` 结果 `data`：`success`（boolean）、`value`（执行返回值）、`errorMessage`（失败信息，可空）、`consoleLogs`（string[]）、`executionTimeMs`（number）。

### 数据模板

`DataTemplate`：`id`、`teamId`、`projectId`、`parentId`、`nodeType`（`FOLDER` / `TEMPLATE`）、`templateName`、`description`、`templateSchema`（MockFieldRule 根节点，仅 TEMPLATE）、`extendsId`（继承父模板 ID，可空）、`isShared`（1 共享 / 0 私有，仅 TEMPLATE）、`sort`、`createUserId`、`updateUserId`、`createTime`、`updateTime`、`isDeleted`、`deletedAt`。

`DataTemplateTreeNode`：`id`、`name`、`parentId`、`nodeType`、`description`、`isShared`、`updateTime`、`sort`、`templateCount`（文件夹递归统计模板数）、`children: DataTemplateTreeNode[]`。

### Swagger 导入

`SwaggerImportDTO`（multipart 表单字段）：`projectId`（number，必填）、`teamId`（number，可空默认 0）、`parentId`（number，默认 0）、`groupByTags`（boolean，可空默认 true）、`overwrite`（boolean，默认 false）、`url`（string，与文件二选一）；文件字段 `file`（MultipartFile，字段名 `file`）。

`SwaggerImportResultVO`：`folderCount`（本次新建文件夹数）、`interfaceCount`（新建接口数）、`skippedCount`（跳过数）、`overwrittenCount`（覆盖数）、`skipped: [{path, method, reason}]`。

### 枚举速查

| 枚举 | 取值 |
|---|---|
| `ApiType` | `HTTP` / `SQL` / `TCP` / `WEBSOCKET` |
| `ApiNodeType` | `INTERFACE` / `FOLDER` |
| `RequestMethod` | `POST` / `GET` / `PUT` / `DELETE` / `PATCH` |
| `AuthType` | `NONE` / `BEARER` / `BASIC` / `API_KEY` |
| `BodyMode` | `NONE` / `FORM_DATA` / `X_WWW_FORM_URLENCODED` / `JSON` / `XML` / `BINARY` |
| `ApiAssertType` | `HEADER` / `BODY` / `STATUS_CODE` / `RESPONSE_TIME` / `CUSTOM` / `SCHEMA` |
| `ExtractType` | `JSON_PATH` / `REGEX` / `HEADER` / `COOKIE` / `STATUS_CODE` |
| `GlobalRequestVarType` | `HEADER` / `COOKIE` / `VARIABLE` / `ASSERT` |
| `ParameterType` | `STRING` / `INTEGER` / `NUMBER` / `BOOLEAN` / `JSON` / `FILE` / `ARRAY` |
| `DataTemplateNodeType` | `FOLDER` / `TEMPLATE` |
| `RuleSource` | `GLOBAL` / `ENVIRONMENT` / `SCENE` / `API` |
| `RequestStatus`（TestHttpResponse.status） | `success` / `failed` / `error` |
| `StepExecutionType`（步骤 status） | `SUCCESS` / `FAILURE` / `SKIPPED` |
| `DataBaseType` | `MYSQL` / `ORACLE` / `SQLSERVER` / `POSTGRESQL` / `DB2` / `H2` / `MARIADB` / `SQLITE` / `OTHER` |
## 接口管理接口

### 保存接口或目录

- **接口信息**：`POST /api/interface/save`（后端未限定方法）；权限 `auto:api:update`；响应 `application/json`。
- **接口用途**：新增或更新接口节点、目录节点（同一入口）。
- **请求参数**（请求体 `AddApiInterfaceDTO`）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 否 | 为空新增，非空更新 |
| `parentId` | number | 是 | 父目录 ID，根目录为 0 |
| `projectId` / `teamId` | number | 是 | 所属项目 / 团队 |
| `apiName` | string | 是 | 节点名称 |
| `apiNode` | string | 是 | `FOLDER` 或 `INTERFACE` |
| `apiType` | string | 是 | `HTTP` / `SQL` / `TCP` / `WEBSOCKET` |
| `requestMethod` | string | 接口节点使用 | `POST` / `GET` / `PUT` / `DELETE` / `PATCH` |
| `requestPath` | string | 否 | 请求路径，支持变量占位 |
| `requestHeader` / `cookies` / `query` | RequestParameter[] | 否 | 参数列表 |
| `body` | Body | 否 | 请求体 |
| `envInfo` | RequestExecuteInfo | 否 | 环境信息 |
| `sqlConfig` | SqlConfig | 否 | SQL 接口配置 |
| `sort` | number | 否 | 新增时后端自动改写为同父级数量 +1 |
| `associationExtraction` / `apiResultAssert` | 数组 | 否 | 提取规则 / 断言 |
| `preScript` / `postScript` | ScriptItem[] | 否 | 前置 / 后置脚本 |
| `authConfig` / `mockResponse` / `responseExamples` / `responseSchema` | 对象/数组 | 否 | 鉴权、Mock 响应、响应示例、响应结构 |
| `sourceDratId` | number | 否 | 来源接口 ID，普通接口不传或传 0 |

- **请求示例**：

```json
{
  "parentId": 0,
  "projectId": 12,
  "teamId": 3,
  "apiName": "用户登录",
  "apiNode": "INTERFACE",
  "apiType": "HTTP",
  "requestMethod": "POST",
  "requestPath": "/api/login",
  "requestHeader": [
    { "name": "Content-Type", "value": "application/json", "type": "STRING", "disabled": false }
  ],
  "query": [],
  "cookies": [],
  "body": {
    "mode": "JSON",
    "json": "{\"username\":\"{{username}}\",\"password\":\"{{password}}\"}"
  },
  "envInfo": {
    "envId": 5,
    "envName": "测试环境",
    "baseUrl": "https://api-test.example.com",
    "envVariables": {},
    "envHeaders": [],
    "envCookies": []
  },
  "apiResultAssert": [
    { "apiAssertType": "STATUS_CODE", "field": "", "assertRelationship": "EQUALS", "assertValue": "200", "disabled": false }
  ],
  "associationExtraction": [
    { "type": "JSON_PATH", "expression": "$.data.token", "variableName": "token", "description": "登录 token", "disabled": false }
  ]
}
```

- **响应说明**：`data` 为接口/目录主键（number）；成功 `msg` 为 `ok`。
- **成功响应示例**：

```json
{ "code": 200, "msg": "ok", "data": 1001 }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为空 | `code=500`，`msg=缺少参数` |
| 数据库写入失败 | `code=500`，`msg=保存失败` |
| 枚举值非法等字段错误 | 可能由框架/全局异常处理返回 `code=500` 及异常信息 |

- **业务限制**：后端不校验名称重复、父子关系、项目归属及必填业务字段，前端需保证数据合法；新增时 `sort` 会被覆盖为「同 `projectId` + `parentId` 下记录数 + 1」；`id` 非空时按主键 `insertOrUpdate` 整对象覆盖保存，未传字段可能被置空；写操作记录当前登录用户 ID。

### 查询接口目录树

- **接口信息**：`GET /api/interface/folderList`；权限 `auto:api:view`；响应 `application/json`。
- **接口用途**：查询项目下的目录树，用于选择父目录、展示目录结构。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | number | 是 | 项目 ID |

- **请求示例**：

```http
GET /api/interface/folderList?projectId=12
```

- **响应说明**：`data` 为 `ApiFolderTreeVO[]`，仅含一个虚拟根节点（`id=0`、`apiName=根目录`、`apiNode=FOLDER`、`sort=0`），真实目录挂在其 `children` 下；按 `sort` 升序（`null` 排最后）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": 0,
      "apiName": "根目录",
      "apiNode": "FOLDER",
      "sort": 0,
      "children": [
        {
          "id": 21,
          "parentId": 0,
          "projectId": 12,
          "teamId": 3,
          "apiName": "认证模块",
          "apiNode": "FOLDER",
          "sort": 1,
          "children": []
        }
      ]
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `projectId` | 参数绑定失败，`code=500`，`msg` 为框架参数异常信息 |

- **业务限制**：只返回 `FOLDER` 节点；不校验当前用户对 `projectId` 的项目访问权限；`parentId=0` 的目录才进入根列表，父节点不存在的节点不会出现在结果中。

### 查询接口与目录完整树

- **接口信息**：`GET /api/interface/apiListTree`；权限 `auto:api:view`；响应 `application/json`。
- **接口用途**：查询项目下的目录 + 接口完整树（不含接口用例），用于接口管理页左侧/主树展示。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | number | 是 | 项目 ID |

- **请求示例**：

```http
GET /api/interface/apiListTree?projectId=12
```

- **响应说明**：结构同 `folderList`，虚拟根节点 `children` 下同时包含 `FOLDER` 与 `INTERFACE` 节点；每层按 `sort` 升序。接口节点带 `requestMethod`、`apiType`（字符串）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": 0,
      "apiName": "根目录",
      "apiNode": "FOLDER",
      "sort": 0,
      "children": [
        {
          "id": 1001,
          "parentId": 0,
          "projectId": 12,
          "teamId": 3,
          "apiName": "用户登录",
          "apiNode": "INTERFACE",
          "requestMethod": "POST",
          "apiType": "HTTP",
          "sort": 1,
          "children": []
        }
      ]
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `projectId` | 参数绑定失败，`code=500` |

- **业务限制**：树查询 SQL 是否过滤用例由 Mapper 实现决定，接口约定为接口与目录树；用例专用树请调用 `/api/interface/interfaceCaseTree`。不校验项目访问权限。

### 删除接口或目录

- **接口信息**：`GET /api/interface/deleteApi`；权限 `auto:api:delete`；响应 `application/json`。
- **接口用途**：删除接口、目录及其关联用例。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 节点 ID |

- **请求示例**：

```http
GET /api/interface/deleteApi?id=1001
```

- **响应说明**：成功 `msg=删除成功`、`data=null`。
- **成功响应示例**：

```json
{ "code": 200, "msg": "删除成功", "data": null }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `id` | 参数绑定失败，`code=500` |
| 节点类型不是 `FOLDER`/`INTERFACE` | `code=500`，`msg=不支持的节点类型` |
| 删除接口自身逻辑删除失败 | `code=500`，`msg=删除失败` |

- **业务限制**：节点不存在时直接返回 `删除成功`（幂等）。目录删除会收集自身及全部后代，删除后代中 `source_drat_id` 属于该集合的用例与节点记录，并逻辑删除目录节点；接口删除会删除 `source_drat_id=该接口 ID` 的全部用例并逻辑删除接口。同父级 `sort` 大于被删节点的兄弟节点排序前移。存在被删用例/接口时发布项目统计事件；操作带事务。

### 更新接口树排序

- **接口信息**：`POST /api/interface/updateApiSort`（后端未限定方法）；权限 `auto:api:update`；响应 `application/json`。
- **接口用途**：拖拽后保存接口/目录树的顺序与父子关系。
- **请求参数**（请求体 `ApiFolderTreeVO[]`，树形结构）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `[]` | ApiFolderTreeVO[] | 是 | 树形数组，可带 `children`；每个节点至少含 `id`，可带 `parentId`、`sort` 及接口其他字段 |

- **请求示例**：

```json
[
  {
    "id": 0,
    "apiName": "根目录",
    "children": [
      { "id": 21, "parentId": 0, "sort": 0, "apiNode": "FOLDER", "children": [] },
      { "id": 1001, "parentId": 0, "sort": 1, "apiNode": "INTERFACE" }
    ]
  }
]
```

- **响应说明**：成功 `msg=更新成功`、`data=null`；失败 `msg=更新失败`。
- **成功响应示例**：

```json
{ "code": 200, "msg": "更新成功", "data": null }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 任一批量更新返回空结果 | `code=500`，`msg=更新失败` |

- **业务限制**：后端递归遍历 `children` 打平节点并逐条 `updateById`，虚拟根 `id=0` 不会被包含；空数组/空树直接成功；树节点中的字段会被整体更新到对应记录，前端建议只传必要字段或传完整节点，避免把其他字段覆盖为 `null`。

### 查询接口详情

- **接口信息**：`GET /api/interface/getApiById`；权限 `auto:api:view`；响应 `application/json`。
- **接口用途**：获取单个接口/目录/用例的完整配置用于编辑页回显。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 节点 ID |

- **请求示例**：

```http
GET /api/interface/getApiById?id=1001
```

- **响应说明**：`data` 为完整 `ApiRequest`（字段见「接口实体 ApiRequest」）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "id": 1001,
    "parentId": 0,
    "projectId": 12,
    "teamId": 3,
    "apiName": "用户登录",
    "apiNode": "INTERFACE",
    "apiType": "HTTP",
    "requestMethod": "POST",
    "requestPath": "/api/login",
    "requestHeader": [],
    "cookies": [],
    "query": [],
    "body": { "mode": "JSON", "json": "{}" },
    "envInfo": { "envId": 5, "baseUrl": "https://api-test.example.com", "envVariables": {} },
    "sort": 1,
    "associationExtraction": [],
    "apiResultAssert": [],
    "sourceDratId": null
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `id` 为空 | `code=500`，`msg=缺少参数` |
| 节点不存在（含已删除） | `code=500`，`msg=接口不存在` |

- **业务限制**：不限制节点类型；不校验项目归属与用户访问权限。

### 复制接口

- **接口信息**：`GET /api/interface/copyApi`；权限 `auto:api:create`；响应 `application/json`。
- **接口用途**：复制接口（或节点）为新记录。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 被复制节点 ID |

- **请求示例**：

```http
GET /api/interface/copyApi?id=1001
```

- **响应说明**：成功 `msg=复制成功`，`data` 为新节点 ID（number）。
- **成功响应示例**：

```json
{ "code": 200, "msg": "复制成功", "data": 1088 }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `id` 为空 | `code=500`，`msg=缺少参数` |
| 节点不存在 | `code=500`，`msg=接口不存在` |
| 写入失败 | `code=500`，`msg=复制失败` |

- **业务限制**：复制全部字段（包括 `sourceDratId`、`envInfo`、`sort`、断言/提取/脚本等），`id` 置空、名称追加 `_副本`，重新写创建/更新时间与当前用户；不调整排序、不校验项目归属、不递归复制目录子节点或接口用例。

### 导入 Swagger 或 OpenAPI

- **接口信息**：`POST /api/interface/importSwagger`（`multipart/form-data`）；权限 `auto:api:create`；响应 `application/json`。
- **接口用途**：从上传的 OpenAPI/Swagger 文件或远程 URL 批量导入接口及按 tag 分组的文件夹。
- **请求参数**（表单字段）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | number | 是 | 所属项目 ID |
| `teamId` | number | 否 | 所属团队 ID，默认 `0` |
| `parentId` | number | 否 | 目标父目录 ID，默认 `0` |
| `groupByTags` | boolean | 否 | 是否按 tag 自动创建/复用文件夹，默认 `true` |
| `overwrite` | boolean | 否 | 已存在接口时是否覆盖，默认 `false` |
| `url` | string | 否 | Swagger 文档 URL，与 `file` 二选一；填写时先做 URL 安全校验 |
| `file` | file | 否 | Swagger/OpenAPI 文件，优先于 `url` |

- **请求示例**：

```bash
curl -X POST "http://localhost:7529/api/interface/importSwagger" \
  -H "Authorization: <token>" \
  -F "projectId=12" \
  -F "teamId=3" \
  -F "parentId=0" \
  -F "groupByTags=true" \
  -F "overwrite=false" \
  -F "file=@openapi.json"
```

- **响应说明**：`data` 为 `SwaggerImportResultVO`；有导入内容时 `msg=导入成功`，OpenAPI `paths` 为空时 `msg=未解析到任何接口` 且返回空计数结果。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "导入成功",
  "data": {
    "folderCount": 2,
    "interfaceCount": 8,
    "skippedCount": 1,
    "overwrittenCount": 2,
    "skipped": [
      { "path": "/api/export", "method": "PATCH", "reason": "不支持的请求方法" }
    ]
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `projectId` 为空 | `code=500`，`msg=缺少项目ID` |
| 文件与 `url` 都为空 | `code=500`，`msg=请上传 Swagger 文件或填写 URL` |
| `url` 不合法 | `code=500`，`msg=URL 校验失败：<校验原因>`（如 `URL 校验失败：只允许 http:// 或 https:// 协议`） |
| 解析失败（无有效 OpenAPI） | `code=500`，`msg=Swagger 解析失败：<解析消息>` 或 `Swagger 解析失败：解析失败` |
| 解析抛异常 | `code=500`，`msg=Swagger 解析异常：<异常信息>` |

- **业务限制**：仅支持 `GET`/`POST`/`PUT`/`DELETE`；路径 `{var}` 转为 `{{var}}`；接口名与文件夹名截断 100 字符；已存在判定为同项目、同父目录、同方法、同路径的未删除接口，`overwrite=true` 时仅覆盖接口定义相关字段并保留用户断言/提取/脚本；`folderCount` 仅统计新建文件夹；远程 URL 解析支持 OpenAPI 解析器的 `$ref` 解析；整个导入在事务内执行。

### 按接口 ID 调试

- **接口信息**：`GET /api/interface/debug`；权限 `auto:api:execute`；响应 `application/json`。
- **接口用途**：按已保存接口 ID 发起真实请求并返回断言、提取、响应校验结果。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 接口 ID |

- **请求示例**：

```http
GET /api/interface/debug?id=1001
```

- **响应说明**：成功 `code=200`、`msg=ok`，`data` 为 `TestHttpResponse`（字段见「调试结果 TestHttpResponse」）。请求是否成功看 `data.status` 与 `data.errorMessage`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "apiId": 1001,
    "apiName": "用户登录",
    "uuid": "8f0c9c0e-5a1f-4e3e-9d2f-1a2b3c4d5e6f",
    "status": "success",
    "requestUrl": "https://api-test.example.com/api/login",
    "requestMethod": "POST",
    "requestHeaders": { "Content-Type": "application/json" },
    "statusCode": 200,
    "responseStatusMsg": "OK",
    "responseHeaders": { "Content-Type": "application/json" },
    "cookies": {},
    "responseTimeMs": 128,
    "responseBytes": 256,
    "requestBytes": 42,
    "assertionResults": [
      { "success": true, "assertTip": "断言通过", "assertType": "STATUS_CODE", "assertRelationship": "EQUALS", "actualValue": "200", "source": "API" }
    ],
    "extractedVariables": { "token": "abc123" },
    "extractionDetails": [
      { "variableName": "token", "value": "abc123", "type": "JSON_PATH", "expression": "$.data.token", "source": "API", "success": true }
    ],
    "errorMessage": null
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `id` 缺失 | 参数绑定失败，`code=500` |
| 接口不存在 | `code=500`，`msg=接口不存在` |
| HTTP 接口方法为 `null` 或不受支持 | `code=500`，`msg` 为空，`data` 为 `{uuid, status:"error", errorMessage:"Unsupported request method: <method>"}` |
| 网络错误/超时/SQL 执行失败 | `code=200`，通过 `data.status`（`failed`/`error`）与 `data.errorMessage` 判断 |

- **业务限制**：执行前实时合并环境（`envInfo.envId>0`）与全局参数；`apiType=SQL` 走 SQL 执行器；`/debug` 不执行静态 URL 安全校验；未配置执行器时仍返回 `code=500` 且带错误 `data`；断言、提取、响应定义校验异常不会中断主响应返回。

### 保存接口用例

- **接口信息**：`POST /api/interface/saveCase`（后端未限定方法）；权限 `auto:api:update`；响应 `application/json`。
- **接口用途**：基于某个接口配置保存一条接口用例（不加入普通接口树）。
- **请求参数**（请求体 `AddApiInterfaceDTO`）：字段同「保存接口或目录」，其中 `sourceDratId` 必填。
- **请求示例**：

```json
{
  "parentId": 0,
  "projectId": 12,
  "teamId": 3,
  "apiName": "用户登录-密码错误",
  "apiNode": "INTERFACE",
  "apiType": "HTTP",
  "requestMethod": "POST",
  "requestPath": "/api/login",
  "sourceDratId": 1001,
  "body": { "mode": "JSON", "json": "{\"username\":\"u1\",\"password\":\"wrong\"}" },
  "apiResultAssert": [
    { "apiAssertType": "STATUS_CODE", "field": "", "assertRelationship": "EQUALS", "assertValue": "401", "disabled": false }
  ]
}
```

- **响应说明**：成功 `msg=保存用例成功`，`data` 为新用例 ID（number）。
- **成功响应示例**：

```json
{ "code": 200, "msg": "保存用例成功", "data": 1099 }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为空 | `code=500`，`msg=缺少参数` |
| `sourceDratId` 为空 | `code=500`，`msg=缺少来源接口ID` |
| 插入失败 | `code=500`，`msg=保存用例失败` |

- **业务限制**：后端忽略请求体 `id`，强制 `id=null`、`parentId=0`、`sort=0`，作为新记录插入并写创建/更新时间与当前用户；成功且 `projectId` 非空时发布项目统计 API 数 +1 事件；不校验 `sourceDratId` 对应接口是否存在。

### 查询接口下的用例列表

- **接口信息**：`GET /api/interface/cases`；权限 `auto:api:view`；响应 `application/json`。
- **接口用途**：列出某接口来源下的全部用例，按创建时间升序。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sourceId` | number | 是 | 来源接口 ID（对应用例的 `sourceDratId`） |

- **请求示例**：

```http
GET /api/interface/cases?sourceId=1001
```

- **响应说明**：`data` 为 `ApiRequest[]`（用例完整配置列表），按 `createTime` 升序。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": 1099,
      "apiName": "用户登录-密码错误",
      "apiNode": "INTERFACE",
      "apiType": "HTTP",
      "requestMethod": "POST",
      "requestPath": "/api/login",
      "parentId": 0,
      "sort": 0,
      "sourceDratId": 1001
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `sourceId` 为空 | `code=500`，`msg=缺少参数` |

- **业务限制**：仅按 `source_drat_id` 精确匹配，未过滤已删除记录由 MyBatis-Plus 逻辑删除拦截器处理；不校验项目访问权限。

### 查询接口与用例关系树

- **接口信息**：`GET /api/interface/interfaceCaseTree`；权限 `auto:api:view`；响应 `application/json`。
- **接口用途**：以接口为父节点、用例为子节点展示用例管理树。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | number | 是 | 项目 ID |

- **请求示例**：

```http
GET /api/interface/interfaceCaseTree?projectId=12
```

- **响应说明**：`data` 为 `ApiFolderTreeVO[]`，**不包含虚拟根**；每个接口节点 `children` 为其用例节点。接口按 `sort` 升序，用例按 `createTime` 升序分组挂载；用例节点仅含 `id`、`apiName`、`apiNode`、`apiType`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": 1001,
      "apiName": "用户登录",
      "apiNode": "INTERFACE",
      "apiType": "HTTP",
      "sort": 1,
      "children": [
        {
          "id": 1099,
          "apiName": "用户登录-密码错误",
          "apiNode": "INTERFACE",
          "apiType": "HTTP"
        }
      ]
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `projectId` 为空 | `code=500`，`msg=缺少参数` |

- **业务限制**：接口节点不设置 `projectId`/`teamId`/`requestMethod` 等字段，用例节点不设置 `sort`；无接口时返回空数组；不校验项目访问权限。

### 按请求配置直接调试

- **接口信息**：`POST /api/interface/debugByConfig`（后端未限定方法）；权限 `auto:api:execute`；响应 `application/json`。
- **接口用途**：不查数据库，直接按请求体里的接口配置发起调试（保存前试跑、编辑页调试）。
- **请求参数**（请求体 `ApiRequest`）：字段同「接口实体 ApiRequest」，常用 `apiType`、`requestMethod`、`requestPath`、`requestHeader`、`query`、`cookies`、`body`、`envInfo`、`sqlConfig`、`associationExtraction`、`apiResultAssert`、`responseSchema`、`teamId`、`projectId`。

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `requestMethod` | string | HTTP 接口必填 | 缺失返回带错误 `data` 的 500 |
| `requestPath` | string | 是 | 绝对 URL 或相对路径；相对路径与 `envInfo.baseUrl` 拼接 |
| `envInfo` | RequestExecuteInfo | 否 | `envId` 用于合并环境变量/Header/Cookie，`baseUrl` 拼相对路径 |
| `apiType` | string | 否 | 为 `SQL` 时走 SQL 配置调试 |

- **请求示例**：

```json
{
  "projectId": 12,
  "teamId": 3,
  "apiType": "HTTP",
  "requestMethod": "POST",
  "requestPath": "/api/login",
  "requestHeader": [],
  "query": [],
  "cookies": [],
  "body": { "mode": "JSON", "json": "{\"username\":\"tester\"}" },
  "envInfo": {
    "envId": 5,
    "envName": "测试环境",
    "baseUrl": "https://api-test.example.com",
    "envVariables": {},
    "envHeaders": [],
    "envCookies": []
  },
  "associationExtraction": [],
  "apiResultAssert": []
}
```

- **响应说明**：成功 `code=200`、`msg=ok`，`data` 为 `TestHttpResponse`；流程与 `debug` 一致（环境合并 → 全局参数合并 → 执行器 → 提取 → 断言 → 响应结构校验）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "uuid": "0d3d2e3c-9d31-4a51-b8d4-6e5f7a8b9c0d",
    "status": "success",
    "requestUrl": "https://api-test.example.com/api/login",
    "requestMethod": "POST",
    "statusCode": 200,
    "responseStatusMsg": "OK",
    "responseHeaders": { "Content-Type": "application/json" },
    "responseTimeMs": 96,
    "assertionResults": [],
    "extractedVariables": {},
    "errorMessage": null
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为空 | `code=500`，`msg=缺少API配置参数` |
| 最终 URL 校验不通过（`requestPath` 非空且不含 `${`/`{{`） | `code=500`，`msg` 为校验文案：`URL 不能为空` / `只允许 http:// 或 https:// 协议` / `URL 格式不正确，无法解析主机名` / `URL 格式不正确：<异常信息>` |
| HTTP 请求方法为 `null` | `code=500`，`msg` 为空，`data` 为 `{uuid, status:"error", errorMessage:"请求方法不能为空"}` |
| 请求方法不受支持 | `code=500`，`msg` 为空，`data` 为 `{uuid, status:"error", errorMessage:"Unsupported request method: <method>"}` |
| 网络错误/超时 | `code=200`，看 `data.status` 与 `data.errorMessage` |

- **业务限制**：URL 静态校验以 `requestPath` 是否包含 `${` 或 `{{` 为跳过条件；校验错误直接作为 `msg` 返回（不带 `URL 校验失败：` 前缀）；环境与全局参数只修改内存中的请求副本，不回写数据库；请求体可携带未持久化的 `id`/`apiName` 用于回显。

## API 场景调试接口

### 调试 API 场景（同步返回）

- **接口信息**：`POST /api/apiScene/debug`；权限 `auto:scene:execute`；响应 `application/json`（ResponseVO 外壳）。
- **接口用途**：同步执行纯 API 场景并一次性返回所有已执行步骤的结果。
- **请求参数**（请求体 `DebugApiSceneDTO`）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sceneId` | number | 是 | API 场景 ID |

- **请求示例**：

```json
{ "sceneId": 35 }
```

- **响应说明**：`code=200`、`msg=成功`，`data` 为 `ApiSceneDebugResult`（`stepResults`、`overallSuccess`、`message`），结构见「API 场景调试结构」。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": {
    "stepResults": [
      {
        "stepId": 501,
        "stepName": "登录",
        "success": true,
        "status": "SUCCESS",
        "errorMessage": null,
        "timeConsuming": 132,
        "startTime": 1765958400000,
        "endTime": 1765958400132,
        "assertionResults": [
          { "success": true, "assertTip": "断言通过", "assertType": "STATUS_CODE", "assertRelationship": "EQUALS", "actualValue": "200", "source": "API" }
        ],
        "extractedVariables": { "token": "abc123" },
        "response": {
          "apiId": 1001,
          "apiName": "用户登录",
          "status": "success",
          "requestUrl": "https://api-test.example.com/api/login",
          "requestMethod": "POST",
          "requestHeaders": { "Content-Type": "application/json" },
          "statusCode": 200,
          "responseStatusMsg": "OK",
          "responseHeaders": { "Content-Type": "application/json" },
          "cookies": {},
          "bodyAsString": "{\"code\":200,\"data\":{\"token\":\"abc123\"}}",
          "responseBytes": 46,
          "responseTimeMs": 132,
          "requestBytes": 42,
          "assertionResults": [],
          "extractedVariables": { "token": "abc123" },
          "extractionDetails": [],
          "scriptConsoleLog": [],
          "errorMessage": null
        },
        "childrenResults": []
      }
    ],
    "overallSuccess": true,
    "message": null
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 未登录 / 无 `auto:scene:execute` 权限 | `11011` / `403`（通用） |
| 场景不存在 / `sceneId` 缺失 | 按空步骤或数据库查询异常处理；前端应确保传有效场景 ID |
| 单步请求/断言/脚本失败 | 仍返回 `code=200`，对应步骤 `success=false`、`status=FAILURE`，`overallSuccess=false` |

- **业务限制**：场景执行固定「任一步骤失败即停止后续顶级步骤」；顶级步骤按 `orderIndex` 升序，跳过禁用步骤；最长执行 5 分钟，超时追加 FAILURE 结果并终止；执行逻辑与 WebSocket 实时调试一致，但不推送中间进度；全局参数按步骤中接口的 `teamId`（缺失时按首个 API_REQUEST 步骤的 `apiConfig.teamId` 或 `apiRequestId` 查库）解析；该接口返回普通 JSON，非 SSE。

### API 场景实时调试（WebSocket）

- **接口信息**：`WS /api/ws/apiSceneDebug`；权限：握手拦截器当前直接放行，未校验登录/权限（见「待确认事项」）；消息格式：文本帧，JSON 字符串。
- **接口用途**：实时执行 API 场景并向当前会话逐步推送步骤结果，支持从指定步骤开始、仅执行指定步骤和中断。
- **连接示例**：

```js
const ws = new WebSocket(`${wsBase}/api/ws/apiSceneDebug`);
ws.onopen = () => {
  ws.send(`start_${sceneId}`);          // 从头执行
  // ws.send(`from_${sceneId}_${stepId}`); // 从某步开始（含）
  // ws.send(`only_${sceneId}_${stepId}`); // 仅执行该步
};
ws.onmessage = (event) => {
  const parsed = JSON.parse(event.data);
  if (parsed && typeof parsed === 'object') {
    // ApiStepResult 步骤结果（含控制流父步骤中间进度快照）
  } else if (parsed === '启动成功') {
    // 调试线程已启动
  } else if (parsed === '执行结束') {
    // 本次执行结束
  } else if (typeof parsed === 'string' && parsed.startsWith('执行异常: ')) {
    // 执行线程异常，取冒号后的信息
  } else if (typeof parsed === 'string' && parsed.startsWith('启动失败')) {
    // 启动失败：已有执行中的调试 / 启动失败: <解析异常>
  }
};
// 停止：ws.send('q') 或关闭连接
```

- **请求参数**（客户端命令文本）：

| 命令 | 说明 |
|---|---|
| `start_<sceneId>` | 从第一个顶级步骤开始执行整个场景 |
| `from_<sceneId>_<stepId>` | 从 `stepId` 所在顶级步骤（含）开始执行；`stepId` 可为子步骤，后端归一到顶级祖先 |
| `only_<sceneId>_<stepId>` | 仅执行 `stepId` 所在顶级步骤，优先于 `from_` |
| `q` | 中断当前会话的执行线程 |

- **响应说明**（服务端推送文本）：

| 消息 | 说明 |
|---|---|
| `"启动成功"` | JSON 字符串，执行线程已启动 |
| `ApiStepResult` JSON 对象 | 每完成一个顶级步骤推送一条；控制流父步骤含 `childrenResults`；执行中还会推送轻量中间进度快照（`errorMessage="执行中，已完成 N 个子步骤"`，子步骤无 `response`） |
| `"执行结束"` | JSON 字符串，所有步骤执行完毕或线程中断后退出循环 |
| `"执行异常: <msg>"` | JSON 字符串，执行线程抛异常 |
| `"启动失败：已有执行中的调试"` | JSON 字符串，同一连接已有执行线程 |
| `"启动失败: <msg>"` | JSON 字符串，启动命令处理异常 |
| `"未知命令"` | 服务端仅记录日志，不向客户端返回消息 |

- **成功交互示例**：

```text
客户端 -> start_35
服务端 -> "启动成功"
服务端 -> {"stepId":501,"stepName":"登录","success":true,"status":"SUCCESS","response":{...},"childrenResults":[],...}
服务端 -> {"stepId":502,"stepName":"下单","success":true,"status":"SUCCESS","childrenResults":[...],...}
服务端 -> "执行结束"
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 场景无步骤 | 连接保持，收到 `"启动成功"` 后直接 `"执行结束"`，无步骤结果 |
| 同连接重复发送启动命令 | 收到 `"启动失败：已有执行中的调试"`，不影响正在执行的线程 |
| 场景步骤执行失败 | 推送该步骤 `success=false`、`status=FAILURE` 结果，停止后续顶级步骤，再推送 `"执行结束"` |
| 场景超时（超过 5 分钟） | 推送超时 FAILURE 步骤结果（`errorMessage="场景执行超时，已超过最大允许时间"`），然后 `"执行结束"` |
| 连接关闭 / 发送 `q` | 中断执行线程；已推送的结果保留，前端自行标记中断 |

- **业务限制**：同一会话同一时间仅一个执行线程；所有推送消息都是 JSON 序列化文本，控制消息是 JSON 字符串（带双引号）；前端解析后必须先按 `typeof parsed === 'object'` 区分步骤结果与字符串控制消息，不能先做字符串 `includes` 判断；`from_`/`only_` 传入子步骤 ID 时作用于其顶级祖先步骤；单步执行时全局变量、环境变量初始化逻辑与完整执行一致（但仅初始化一次，不包含前面步骤提取的变量）；握手无登录/权限校验，前端仍应按当前用户权限控制入口。
## 环境管理接口

### 保存或更新环境

- **接口信息**：`POST /api/env/saveOrUpdate`（后端未限定方法）；权限 `auto:env:update`；响应 `application/json`。
- **接口用途**：新增或更新环境配置（名称、团队、变量、Header、Cookie、服务地址、数据库连接配置）。
- **请求参数**（请求体 `AddEnvDTO`，字段继承 `Environment`）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 否 | 为空新增，非空更新 |
| `envName` | string | 否 | 环境名称；后端不校验非空与重名 |
| `teamId` | number | 否 | 所属团队 ID |
| `envVar` | RequestParameter[] | 否 | 环境变量列表（`name`、`value`、`type`、`description`、`disabled` 等） |
| `headers` | RequestParameter[] | 否 | 环境 Header 列表 |
| `cookies` | RequestParameter[] | 否 | 环境 Cookie 列表 |
| `serve` | ServeParameter[] | 否 | 服务地址列表（`id`、`name`、`address`） |
| `dbs` | DataBaseParameter[] | 否 | 数据库连接配置列表（`dataBaseType`、`name`、`dbName`、`ip`、`port`、`userName`、`password`、`charset` 等） |

- **请求示例**：

```json
{
  "envName": "测试环境",
  "teamId": 3,
  "envVar": [
    { "name": "baseHost", "value": "https://api-test.example.com", "type": "STRING", "description": "接口域名", "disabled": false }
  ],
  "headers": [
    { "name": "X-Tenant", "value": "t1", "type": "STRING", "disabled": false }
  ],
  "cookies": [],
  "serve": [
    { "name": "用户服务", "address": "https://api-test.example.com" }
  ],
  "dbs": [
    {
      "dataBaseType": "POSTGRESQL",
      "name": "测试库",
      "dbName": "app_test",
      "ip": "127.0.0.1",
      "port": "5432",
      "userName": "postgres",
      "password": "secret"
    }
  ]
}
```

- **响应说明**：成功 `msg=ok`，`data` 为环境主键（number）。
- **成功响应示例**：

```json
{ "code": 200, "msg": "ok", "data": 5 }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg=缺少参数` |
| 写入失败 | `code=500`，`msg` 为空 |
| 更新不存在的 `id` | 取决于 `insertOrUpdate` 结果，返回失败（`msg` 为空）或成功，前端以列表刷新为准 |

- **业务限制**：新增时写 `createTime`、`createUserId`，更新时写 `updateTime`、`updateUserId`；不校验 `envName`、`teamId`、列表内容；不校验项目归属与团队归属；更新为整对象覆盖 `BeanUtil.copyProperties` 后 `insertOrUpdate`，未传字段可能被置空，前端更新时请回传完整配置；`dbs` 中连接参数以列表整体 JSON 存储。

### 查询团队环境列表

- **接口信息**：`GET /api/env/getEnvList`；权限 `auto:env:view`；响应 `application/json`。
- **接口用途**：查询指定团队下全部未删除环境，用于环境选择下拉、环境配置列表。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `teamId` | number | 是 | 团队 ID |

- **请求示例**：

```http
GET /api/env/getEnvList?teamId=3
```

- **响应说明**：`data` 为 `Environment[]`，无排序条件，顺序由数据库返回。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": 5,
      "envName": "测试环境",
      "teamId": 3,
      "cookies": [],
      "headers": [{ "name": "X-Tenant", "value": "t1", "type": "STRING", "disabled": false }],
      "envVar": [{ "name": "baseHost", "value": "https://api-test.example.com", "type": "STRING", "disabled": false }],
      "serve": [{ "id": 1, "name": "用户服务", "address": "https://api-test.example.com" }],
      "dbs": [],
      "createTime": "2026-12-17T10:00:00.000+00:00",
      "createUserId": 7,
      "updateTime": null,
      "updateUserId": null
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `teamId` | `code=500`，`msg=缺少团队id` |

- **业务限制**：已逻辑删除环境不返回；仅按 `teamId` 过滤，不校验团队/项目访问权限。

### 删除环境

- **接口信息**：`GET /api/env/delete`；权限 `auto:env:delete`；响应 `application/json`。
- **接口用途**：逻辑删除环境。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 环境 ID |

- **请求示例**：

```http
GET /api/env/delete?id=5
```

- **响应说明**：成功 `msg=删除成功`、`data=null`。
- **成功响应示例**：

```json
{ "code": 200, "msg": "删除成功", "data": null }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `id` | `code=500`，`msg=缺少参数` |
| 环境不存在或已删除 | `code=500`，`msg=环境不存在` |
| 删除失败 | `code=500`，`msg=删除失败` |

- **业务限制**：逻辑删除（`is_deleted`、`deleted_at`）；不处理引用该环境的接口快照、场景配置或已有连接池缓存；不做项目归属校验。

### 复制环境

- **接口信息**：`GET /api/env/copy`；权限 `auto:env:create`；响应 `application/json`。
- **接口用途**：复制一份环境配置用于快速创建相似环境。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 被复制的环境 ID（后端变量名为 `targetId`，绑定参数名仍为 `id`） |

- **请求示例**：

```http
GET /api/env/copy?id=5
```

- **响应说明**：成功 `msg=复制成功`，`data` 为新环境 ID（number）。
- **成功响应示例**：

```json
{ "code": 200, "msg": "复制成功", "data": 6 }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `id` | `code=500`，`msg=缺少目标id` |
| 被复制环境不存在 | `code=500`，`msg=目标环境不存在` |
| 写入失败 | `code=500`，`msg=复制失败` |

- **业务限制**：复制全部字段，`envName` 追加 `_副本`，`id` 置空，重写 `createUserId`、`createTime` 并清空更新人与更新时间；不校验名称唯一、团队归属；复制出的环境 `isDeleted` 取决于原记录（正常未删除）。

### 测试数据库连接

- **接口信息**：`POST /api/env/db/testConnection`；权限 `auto:env:update`；响应 `application/json`。
- **接口用途**：用环境配置中的单条数据库连接参数测试连通性，不落库、不复用连接池。
- **请求参数**（请求体 `DataBaseParameter`）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `dataBaseType` | string | 否 | `MYSQL` / `MARIADB` / `POSTGRESQL` / `SQLSERVER` / `ORACLE` / `DB2` / `H2` / `SQLITE` / `OTHER`；缺省 `MYSQL`，`OTHER` 走默认 MySQL URL |
| `name` | string | 否 | 连接名称，仅用于日志/结果展示 |
| `dbName` | string | 否 | 数据库名；SQLite 时为数据库文件路径 |
| `ip` | string | 否 | 主机，缺省 `localhost` |
| `port` | string | 否 | 端口，缺省按数据库类型（3306/5432/1433/1521 等） |
| `userName` / `password` | string | 否 | 账号 / 密码 |
| `charset` | string | 否 | 字符集（当前 JDBC URL 构造未使用） |
| `description` | string | 否 | 描述 |

- **请求示例**：

```json
{
  "dataBaseType": "POSTGRESQL",
  "name": "测试库",
  "dbName": "app_test",
  "ip": "127.0.0.1",
  "port": "5432",
  "userName": "postgres",
  "password": "secret"
}
```

- **响应说明**：`data` 为 `DbTestResult`：`success`（boolean）、`message`、`dbVersion`（成功时数据库版本）、`latencyMs`（number）。连接失败仍返回 `code=200`，通过 `data.success=false` 与 `data.message` 判断。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "success": true,
    "message": "连接成功",
    "dbVersion": "PostgreSQL 18.0",
    "latencyMs": 35
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg=缺少数据库连接参数` |
| 数据库连不上 / 认证失败 / 驱动异常 | `code=200`，`data.success=false`，`data.message` 为异常信息（如 `Connection refused`） |
| `isValid(5)` 返回 false | `data.success=false`，`message=连接验证失败：isValid 返回 false` |

- **业务限制**：每次测试新建 JDBC 连接，用完即关，不进连接池、不写库；后端不校验字段必填；驱动缺失时尝试由 `DriverManager` 自动发现；`SQLITE` 不使用 `ip`/`port`。

## 全局变量接口

### 保存或更新全局变量

- **接口信息**：`POST /api/globalVar/saveOrUpdate`（后端未限定方法）；权限 `auto:globalvar:update`；响应 `application/json`。
- **接口用途**：新增或更新团队级全局参数（Header、Cookie、变量、断言）。
- **请求参数**（请求体 `AddGlobalVarDTO`，字段继承 `GlobalVar`）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 否 | 为空新增，非空更新 |
| `teamId` | number | 否 | 所属团队 ID |
| `type` | string | 否 | `HEADER` / `COOKIE` / `VARIABLE` / `ASSERT` |
| `name` | string | 否 | 参数名称 |
| `value` | string | 否 | 参数值（`type=ASSERT` 时通常不用） |
| `description` | string | 否 | 描述 |
| `disabled` | boolean | 否 | 是否禁用，默认 `false` |
| `globalAssert` | AssertParameter[] | `type=ASSERT` 时使用 | 全局断言列表 |

- **请求示例**：

```json
{
  "teamId": 3,
  "type": "VARIABLE",
  "name": "tenantId",
  "value": "1001",
  "description": "默认租户",
  "disabled": false
}
```

- **响应说明**：成功 `msg=成功`，`data` 为全局变量主键（number）。
- **成功响应示例**：

```json
{ "code": 200, "msg": "成功", "data": 11 }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg=缺少参数` |
| 写入失败 | `code=500`，`msg=失败` |

- **业务限制**：后端不校验 `name`、`type`、`teamId` 与重名；无创建/更新审计字段；更新为整对象 `insertOrUpdate`，未传字段可能被置空；不校验团队归属。

### 查询团队全局变量列表

- **接口信息**：`GET /api/globalVar/getGlobalArgList`；权限 `auto:globalvar:view`；响应 `application/json`。
- **接口用途**：查询团队下全部未删除全局参数，用于全局参数配置页与调试合并。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `teamId` | number | 是 | 团队 ID |

- **请求示例**：

```http
GET /api/globalVar/getGlobalArgList?teamId=3
```

- **响应说明**：`data` 为 `GlobalVar[]`，无排序条件。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 11,
      "teamId": 3,
      "type": "VARIABLE",
      "name": "tenantId",
      "value": "1001",
      "description": "默认租户",
      "disabled": false
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `teamId` | `code=500`，`msg=缺少团队id` |

- **业务限制**：已逻辑删除项不返回；仅按 `teamId` 过滤，不校验团队访问权限。

### 删除全局变量

- **接口信息**：`GET /api/globalVar/deleteById`；权限 `auto:globalvar:delete`；响应 `application/json`。
- **接口用途**：逻辑删除全局参数。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 全局变量 ID |

- **请求示例**：

```http
GET /api/globalVar/deleteById?id=11
```

- **响应说明**：成功 `msg=删除成功`、`data=null`。
- **成功响应示例**：

```json
{ "code": 200, "msg": "删除成功", "data": null }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `id` | `code=500`，`msg=缺少参数` |
| 记录不存在或已删除 | `code=500`，`msg=全局变量不存在` |
| 删除失败 | `code=500`，`msg=删除失败` |

- **业务限制**：逻辑删除（`is_deleted`、`deleted_at`）；不影响已缓存请求副本；不校验团队归属。

## 自定义函数接口

### 保存或更新函数

- **接口信息**：`POST /api/customFunction/save`；权限 `auto:function:update`；响应 `application/json`。
- **接口用途**：新增或更新项目级自定义函数（名称、参数定义、函数体）。
- **请求参数**（请求体 `CustomFunction`）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 否 | 为空新增，非空更新 |
| `teamId` | number | 是 | 所属团队 ID，不能为空 |
| `projectId` | number | 是 | 所属项目 ID，不能为空且当前用户需有项目权限 |
| `funcName` | string | 是 | 函数名称，去首尾空格；不能包含逗号、半角/全角括号（`,` `(` `)` `，` `（` `）`） |
| `funcParams` | string | 否 | 逗号分隔的合法 JS 标识符（字母/数字/下划线/`$`，字母或 `_`/`$` 开头）；空值规范化为空串 |
| `funcCode` | string | 是 | 函数体代码，不能为空 |
| `description` | string | 否 | 描述 |
| `sort` | number | 否 | 新增且为空时自动取项目内最大 `sort + 1`（无则 0） |

- **请求示例**：

```json
{
  "teamId": 3,
  "projectId": 12,
  "funcName": "randomPhone",
  "funcParams": "prefix",
  "funcCode": "return prefix + Math.floor(Math.random() * 90000000 + 10000000);",
  "description": "生成手机号"
}
```

- **响应说明**：成功 `msg=保存成功`，`data` 为保存后的 `CustomFunction` 对象（含新 ID、规范化后的 `funcParams`、创建/更新时间与用户）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "保存成功",
  "data": {
    "id": 21,
    "teamId": 3,
    "projectId": 12,
    "funcName": "randomPhone",
    "funcParams": "prefix",
    "funcCode": "return prefix + Math.floor(Math.random() * 90000000 + 10000000);",
    "description": "生成手机号",
    "sort": 0,
    "createUserId": 7,
    "updateUserId": 7,
    "createTime": "2026-12-17T10:00:00.000+00:00",
    "updateTime": "2026-12-17T10:00:00.000+00:00"
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg=函数数据不能为空` |
| 缺少 `projectId` | `code=500`，`msg=所属项目不能为空` |
| 缺少 `teamId` | `code=500`，`msg=所属团队不能为空` |
| 当前用户无目标项目权限 | `code=500`，`msg=无权限访问该项目` |
| `funcName` 为空或全空白 | `code=500`，`msg=函数名称不能为空` |
| `funcName` 含逗号或括号 | `code=500`，`msg=函数名称不能包含逗号和括号` |
| 同项目已存在同名函数（更新排除自身） | `code=500`，`msg=当前项目已存在同名函数，请换一个名称` |
| `funcCode` 为空或全空白 | `code=500`，`msg=函数体不能为空` |
| `funcParams` 含非法片段 | `code=500`，`msg=参数定义不合法：只支持逗号分隔的标识符（字母/数字/下划线/$，字母开头）` |
| 更新时 `id` 不存在 | `code=500`，`msg=函数不存在` |
| 更新时无原函数所属项目权限 | `code=500`，`msg=无权限访问该函数` |

- **业务限制**：需当前用户为超管或具备目标项目成员权限；更新时同时校验传入 `projectId` 与数据库中函数原所属项目的访问权限；更新不修改创建人/创建时间；同名唯一性在项目内判定（已排除逻辑删除记录）；`funcParams` 会去空白并丢弃空段；统计失败未检查，异常由全局异常处理兜底。

### 查询项目函数列表

- **接口信息**：`GET /api/customFunction/list`；权限 `auto:function:view`；响应 `application/json`。
- **接口用途**：列出项目内未删除自定义函数，用于函数管理页与表达式提示。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | number | 是 | 项目 ID |

- **请求示例**：

```http
GET /api/customFunction/list?projectId=12
```

- **响应说明**：`data` 为 `CustomFunction[]`，按 `sort` 升序、`id` 升序。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": 21,
      "teamId": 3,
      "projectId": 12,
      "funcName": "randomPhone",
      "funcParams": "prefix",
      "funcCode": "return prefix + Math.floor(Math.random() * 90000000 + 10000000);",
      "description": "生成手机号",
      "sort": 0
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `projectId` | 参数绑定失败，`code=500` |
| `projectId` 为空 | `code=500`，`msg=项目id不能为空` |
| 无项目访问权限 | `code=500`，`msg=无权限访问该项目` |

- **业务限制**：需超管或项目成员权限；只返回指定项目记录。

### 查询函数详情

- **接口信息**：`GET /api/customFunction/{id}`；权限 `auto:function:view`；响应 `application/json`。
- **接口用途**：查询单个自定义函数完整内容用于编辑回显。
- **请求参数**（路径参数）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 函数 ID |

- **请求示例**：

```http
GET /api/customFunction/21
```

- **响应说明**：`data` 为 `CustomFunction` 对象。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "id": 21,
    "teamId": 3,
    "projectId": 12,
    "funcName": "randomPhone",
    "funcParams": "prefix",
    "funcCode": "return prefix + Math.floor(Math.random() * 90000000 + 10000000);",
    "description": "生成手机号",
    "sort": 0
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `id` 非数字 | 参数绑定失败，`code=500` |
| `id` 为空 | `code=500`，`msg=函数id不能为空` |
| 函数不存在或已删除 | `code=500`，`msg=函数不存在` |
| 无原函数所属项目权限 | `code=500`，`msg=无权限访问该函数` |

- **业务限制**：按函数原 `projectId` 校验访问权限。

### 删除函数

- **接口信息**：`POST /api/customFunction/delete/{id}`；权限 `auto:function:delete`；响应 `application/json`。
- **接口用途**：逻辑删除自定义函数。
- **请求参数**（路径参数）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 函数 ID |

- **请求示例**：

```http
POST /api/customFunction/delete/21
```

- **响应说明**：成功 `msg=删除成功`、`data=null`。
- **成功响应示例**：

```json
{ "code": 200, "msg": "删除成功", "data": null }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `id` 非数字 | 参数绑定失败，`code=500` |
| `id` 为空 | `code=500`，`msg=函数id不能为空` |
| 函数不存在或已删除 | `code=500`，`msg=函数不存在` |
| 无原函数所属项目权限 | `code=500`，`msg=无权限访问该函数` |

- **业务限制**：逻辑删除；接口/步骤中已引用该函数的表达式不会自动清理，执行时按原样保留并记录告警日志；保存更新校验要求原函数项目权限。

### 试运行函数

- **接口信息**：`POST /api/customFunction/testRun`；权限 `auto:function:view`；响应 `application/json`。
- **接口用途**：用调用方传入的示例参数在沙箱中执行已保存的函数体并返回结果与日志。
- **请求参数**（请求体 `Map<String, Object>`）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number/string | 是 | 函数 ID，后端按 `String.valueOf` 转 `Integer` |
| `args` | array | 否 | 示例参数数组，顺序对应 `funcParams`；非数组或缺失时按空数组执行 |

- **请求示例**：

```json
{
  "id": 21,
  "args": ["138"]
}
```

- **响应说明**：接口调用成功固定 `code=200`、`msg=ok`；函数执行是否成功看 `data.success`。`data` 字段：`success`（boolean）、`value`（返回值，类型随函数返回）、`errorMessage`（执行失败信息）、`consoleLogs`（函数内控制台日志数组）、`executionTimeMs`（number，执行耗时）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "success": true,
    "value": "13812345678",
    "errorMessage": null,
    "consoleLogs": ["generated phone"],
    "executionTimeMs": 18
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `id` | `code=500`，`msg=函数id不能为空` |
| 函数不存在或已删除 | `code=500`，`msg=函数不存在` |
| 无原函数所属项目权限 | `code=500`，`msg=无权限访问该函数` |
| 函数体抛错 / 返回非法值 | `code=200`，`data.success=false`，`data.errorMessage` 为错误信息 |

- **业务限制**：试运行执行已保存的函数体，不会保存传入的 `args` 或修改函数；沙箱执行受执行器限制，不能访问平台外部资源；`args` 传非数组对象会被当作空数组，不会报错。
## 数据模板接口

> 数据模板接口对目标 `projectId` 校验当前用户项目权限（超管或项目成员权限），无权限返回 `code=500` 及各自文案，`batchGenerate/export` 通过 HTTP 200 的 JSON 体返回错误。`DataTemplate` 节点字段：`id`、`teamId`、`projectId`、`parentId`、`nodeType`（`FOLDER` / `TEMPLATE`）、`templateName`、`description`、`templateSchema`（MockFieldRule 规则树对象）、`extendsId`、`isShared`、`sort`、`createUserId`、`updateUserId`、`createTime`、`updateTime`。

### 保存或更新模板

- **接口信息**：`POST /api/dataTemplate/save`；权限 `auto:template:update`；响应 `application/json`。
- **接口用途**：新增或更新数据模板节点。
- **请求参数**（请求体 `DataTemplate`）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 否 | 为空新增，非空更新 |
| `projectId` | number | 是 | 所属项目，需有项目权限 |
| `teamId` | number | 是 | 所属团队 |
| `parentId` | number | 否 | 所属文件夹，缺省 `0`；`>0` 时必须是同项目未删除的 `FOLDER` |
| `templateName` | string | 是 | 模板名称，去首尾空格；同一 `projectId + parentId` 下未删除模板不能重名 |
| `description` | string | 否 | 描述 |
| `templateSchema` | MockFieldRule | 否 | 模板字段规则树，结构见「响应定义、Mock 与 SQL 配置」 |
| `extendsId` | number | 否 | 继承的父模板 ID；必须是同项目模板、不能是自身、继承链不能成环 |
| `isShared` | number | 否 | 新增时缺省 `1`（共享）；更新时按传入值整体更新 |
| `sort` | number | 否 | 新增为空时自动取同项目同父级最大 `sort + 1`（无则 0） |

- **请求示例**：

```json
{
  "projectId": 12,
  "teamId": 3,
  "parentId": 0,
  "templateName": "用户数据",
  "description": "生成用户接口测试数据",
  "isShared": 1,
  "templateSchema": {
    "fieldName": "root",
    "fieldType": "OBJECT",
    "required": true,
    "children": [
      { "fieldName": "id", "fieldType": "INTEGER", "required": true },
      { "fieldName": "name", "fieldType": "STRING", "required": true }
    ]
  }
}
```

- **响应说明**：成功 `msg=保存成功`，`data` 为保存后的 `DataTemplate` 对象（含新 ID、强制 `nodeType=TEMPLATE`、规范化后的名称等）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "保存成功",
  "data": {
    "id": 301,
    "teamId": 3,
    "projectId": 12,
    "parentId": 0,
    "nodeType": "TEMPLATE",
    "templateName": "用户数据",
    "description": "生成用户接口测试数据",
    "templateSchema": {
      "fieldName": "root",
      "fieldType": "OBJECT",
      "required": true,
      "children": [
        { "fieldName": "id", "fieldType": "INTEGER", "required": true },
        { "fieldName": "name", "fieldType": "STRING", "required": true }
      ]
    },
    "isShared": 1,
    "sort": 0,
    "createUserId": 7,
    "updateUserId": 7
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg=模板数据不能为空` |
| 缺少 `projectId` | `code=500`，`msg=所属项目不能为空` |
| 缺少 `teamId` | `code=500`，`msg=所属团队不能为空` |
| 无目标项目权限 | `code=500`，`msg=无权限访问该项目` |
| `templateName` 为空或全空白 | `code=500`，`msg=模板名称不能为空` |
| `parentId>0` 对应节点不存在、已删除或不是文件夹 | `code=500`，`msg=所属文件夹不存在` |
| 所属文件夹与模板不在同一项目 | `code=500`，`msg=所属文件夹与模板不在同一项目` |
| 更新时 `extendsId` 等于自身 `id` | `code=500`，`msg=模板不能继承自身` |
| `extendsId` 对应节点不存在或不是模板 | `code=500`，`msg=继承的父模板不存在` |
| 父模板与模板不在同一项目 | `code=500`，`msg=继承的父模板与模板不在同一项目` |
| 继承链成环 | `code=500`，`msg=模板继承存在循环引用` |
| 新增或更新时同目录已有同名模板 | `code=500`，`msg=该目录下已存在同名模板` |
| 更新时 `id` 不存在 | `code=500`，`msg=模板不存在` |
| 更新时 `id` 对应节点是文件夹 | `code=500`，`msg=该节点不是模板` |
| 更新时把模板改挂到无权限的原项目 | `code=500`，`msg=无权限访问该模板原所属项目` |

- **业务限制**：新增/更新均强制 `nodeType=TEMPLATE`；新增写创建人/创建时间，更新保留创建人/创建时间并写更新人/更新时间；更新时若 `projectId` 与数据库原项目不同，会额外校验原项目权限；`parentId` 缺省 0；`extendsId` 只校验非空；名称唯一性不跨目录、不跨节点类型（与同名文件夹不冲突）；已删除节点与模板不会参与重名/继承判断（`selectById` 自动过滤逻辑删除）。

### 保存或更新文件夹

- **接口信息**：`POST /api/dataTemplate/folder/save`；权限 `auto:template:update`；响应 `application/json`。
- **接口用途**：新增或更新数据模板文件夹（移动目录也走此接口传新 `parentId`）。
- **请求参数**（请求体 `DataTemplate`）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 否 | 为空新增，非空更新 |
| `projectId` | number | 是 | 所属项目，需有项目权限 |
| `parentId` | number | 否 | 父文件夹，缺省 `0`；`>0` 时须为同项目未删除 `FOLDER` |
| `templateName` | string | 是 | 文件夹名称，去首尾空格；同一 `projectId + parentId` 下未删除文件夹不能重名 |
| `teamId` | number | 否 | 团队 ID，按传入值保存 |
| `sort` | number | 否 | 新增为空时自动取同项目同父级最大 `sort + 1`（无则 0） |

- **请求示例**：

```json
{
  "projectId": 12,
  "teamId": 3,
  "parentId": 0,
  "templateName": "用户模块"
}
```

- **响应说明**：成功 `msg=保存成功`，`data` 为保存后的文件夹对象；后端强制 `nodeType=FOLDER` 并清空 `templateSchema`、`isShared`、`description`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "保存成功",
  "data": {
    "id": 300,
    "teamId": 3,
    "projectId": 12,
    "parentId": 0,
    "nodeType": "FOLDER",
    "templateName": "用户模块",
    "templateSchema": null,
    "isShared": null,
    "description": null,
    "sort": 0,
    "createUserId": 7,
    "updateUserId": 7
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg=文件夹数据不能为空` |
| 缺少 `projectId` | `code=500`，`msg=所属项目不能为空` |
| 无项目权限 | `code=500`，`msg=无权限访问该项目` |
| `templateName` 为空或全空白 | `code=500`，`msg=文件夹名称不能为空` |
| 更新时 `parentId` 等于自身 `id` | `code=500`，`msg=不能将文件夹设置为自身子级` |
| 更新时移动到自身后代下 | `code=500`，`msg=不能将文件夹移动到自身或其子文件夹内` |
| 更新时 `id` 不存在或不是文件夹 | `code=500`，`msg=文件夹不存在` |
| `parentId>0` 对应节点不存在、已删除或不是文件夹 | `code=500`，`msg=父文件夹不存在` |
| 父文件夹与当前文件夹不在同一项目 | `code=500`，`msg=父文件夹与当前文件夹不在同一项目` |
| 同目录已存在同名文件夹 | `code=500`，`msg=该目录下已存在同名文件夹` |

- **业务限制**：不校验 `teamId` 必填；新增/更新都会把 `templateSchema`、`isShared`、`description` 置 `null`；更新保留创建人/时间；循环校验在节点存在性校验之前，使用传入 `id` 与 `parentId` 沿库中父链判断。

### 查询项目模板列表

- **接口信息**：`GET /api/dataTemplate/list`；权限 `auto:template:view`；响应 `application/json`。
- **接口用途**：列出项目内全部未删除模板（不含文件夹）。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | number | 是 | 项目 ID |

- **请求示例**：

```http
GET /api/dataTemplate/list?projectId=12
```

- **响应说明**：`data` 为 `DataTemplate[]`，按 `update_time` 倒序。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": 301,
      "teamId": 3,
      "projectId": 12,
      "parentId": 0,
      "nodeType": "TEMPLATE",
      "templateName": "用户数据",
      "description": "生成用户接口测试数据",
      "templateSchema": { "fieldName": "root", "fieldType": "OBJECT", "children": [] },
      "isShared": 1,
      "sort": 0,
      "updateTime": "2026-12-17T10:00:00.000+00:00"
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `projectId` | 参数绑定失败，`code=500` |
| `projectId` 为空 | `code=500`，`msg=项目id不能为空` |
| 无项目权限 | `code=500`，`msg=无权限访问该项目` |

- **业务限制**：仅返回 `TEMPLATE` 节点；不返回文件夹节点；需要项目权限。

### 查询项目文件夹树

- **接口信息**：`GET /api/dataTemplate/folder/list`；权限 `auto:template:view`；响应 `application/json`。
- **接口用途**：查询仅包含文件夹的递归树，用于选择模板所属文件夹。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | number | 是 | 项目 ID |

- **请求示例**：

```http
GET /api/dataTemplate/folder/list?projectId=12
```

- **响应说明**：`data` 为只含一个虚拟根节点的 `DataTemplateTreeNode[]`：`id=0`、`name=根目录`、`parentId=0`、`nodeType=FOLDER`、`sort=0`，真实文件夹挂在 `children` 下；每层按 `sort` 升序（`null` 排最后）。节点字段：`id`、`name`、`parentId`、`nodeType`、`description`、`isShared`、`updateTime`、`sort`、`children`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": 0,
      "name": "根目录",
      "parentId": 0,
      "nodeType": "FOLDER",
      "sort": 0,
      "children": [
        {
          "id": 300,
          "name": "用户模块",
          "parentId": 0,
          "nodeType": "FOLDER",
          "description": null,
          "isShared": null,
          "updateTime": "2026-12-17T10:00:00.000+00:00",
          "sort": 0,
          "children": []
        }
      ]
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `projectId` | 参数绑定失败，`code=500` |
| `projectId` 为空 | `code=500`，`msg=项目id不能为空` |
| 无项目权限 | `code=500`，`msg=无权限访问该项目` |

- **业务限制**：仅 `FOLDER` 节点进入树，`TEMPLATE` 节点被排除且其名称不会造成模板节点干扰；不提供 `templateCount` 有效值（因树中无模板节点，文件夹该字段为 0 或按空树计算）。

### 查询项目混合树

- **接口信息**：`GET /api/dataTemplate/tree`；权限 `auto:template:view`；响应 `application/json`。
- **接口用途**：查询文件夹 + 模板的混合树，用于数据模板管理页左侧目录树。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | number | 是 | 项目 ID |

- **请求示例**：

```http
GET /api/dataTemplate/tree?projectId=12
```

- **响应说明**：`data` 为只含一个虚拟根节点的 `DataTemplateTreeNode[]`，结构同 `folder/list`，但 `children` 同时包含 `FOLDER` 与 `TEMPLATE` 节点；`TEMPLATE` 节点不设置 `templateCount`，`FOLDER` 节点的 `templateCount` 为自身及所有后代文件夹下模板总数（递归累计）；每层按 `sort` 升序。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": 0,
      "name": "根目录",
      "parentId": 0,
      "nodeType": "FOLDER",
      "sort": 0,
      "templateCount": 1,
      "children": [
        {
          "id": 300,
          "name": "用户模块",
          "parentId": 0,
          "nodeType": "FOLDER",
          "description": null,
          "isShared": null,
          "sort": 0,
          "templateCount": 1,
          "children": [
            {
              "id": 301,
              "name": "用户数据",
              "parentId": 300,
              "nodeType": "TEMPLATE",
              "description": "生成用户接口测试数据",
              "isShared": 1,
              "updateTime": "2026-12-17T10:00:00.000+00:00",
              "sort": 0,
              "children": []
            }
          ]
        }
      ]
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `projectId` | 参数绑定失败，`code=500` |
| `projectId` 为空 | `code=500`，`msg=项目id不能为空` |
| 无项目权限 | `code=500`，`msg=无权限访问该项目` |

- **业务限制**：`DataTemplateTreeNode` 中 `name` 对应实体的 `templateName`，不返回 `templateSchema`，需要模板规则请调用详情接口；虚拟根 `templateCount` 为全项目模板总数；使用递归 CTE 仅加载 `parent_id=0` 可达的未删除节点，孤儿节点不会出现。

### 查询节点详情

- **接口信息**：`GET /api/dataTemplate/{id}`；权限 `auto:template:view`；响应 `application/json`。
- **接口用途**：查询模板或文件夹节点完整信息，模板编辑页回显 `templateSchema`。
- **请求参数**（路径参数）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 节点 ID |

- **请求示例**：

```http
GET /api/dataTemplate/301
```

- **响应说明**：`data` 为完整 `DataTemplate` 对象，不区分节点类型。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "id": 301,
    "teamId": 3,
    "projectId": 12,
    "parentId": 300,
    "nodeType": "TEMPLATE",
    "templateName": "用户数据",
    "description": "生成用户接口测试数据",
    "templateSchema": {
      "fieldName": "root",
      "fieldType": "OBJECT",
      "required": true,
      "children": []
    },
    "extendsId": null,
    "isShared": 1,
    "sort": 0,
    "createUserId": 7,
    "updateUserId": 7,
    "createTime": "2026-12-17T10:00:00.000+00:00",
    "updateTime": "2026-12-17T10:00:00.000+00:00"
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `id` 非数字 | 参数绑定失败，`code=500` |
| `id` 为空 | `code=500`，`msg=模板id不能为空` |
| 节点不存在或已删除 | `code=500`，`msg=模板不存在` |
| 无节点所属项目权限 | `code=500`，`msg=无权限访问该模板` |

- **业务限制**：路径参数无法为空，`id为空` 为 service 防御分支；文件夹节点同样可通过此接口查询；按节点原 `projectId` 校验权限。

### 删除节点

- **接口信息**：`POST /api/dataTemplate/delete/{id}`；权限 `auto:template:delete`；响应 `application/json`。
- **接口用途**：删除模板节点或文件夹节点（文件夹递归逻辑删除后代）。
- **请求参数**（路径参数）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 节点 ID |

- **请求示例**：

```http
POST /api/dataTemplate/delete/301
```

- **响应说明**：成功 `msg=删除成功`、`data=null`。
- **成功响应示例**：

```json
{ "code": 200, "msg": "删除成功", "data": null }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `id` 非数字 | 参数绑定失败，`code=500` |
| `id` 为空 | `code=500`，`msg=id不能为空` |
| 节点不存在或已删除 | `code=500`，`msg=节点不存在` |
| 无节点所属项目权限 | `code=500`，`msg=无权限访问该节点` |

- **业务限制**：逻辑删除（`is_deleted=1`、`deleted_at`、`update_time`、`update_user_id`）；删除文件夹时递归标记自身及全部后代（递归 SQL 含自身，后代不再区分类型），后代各自的子级排序不会逐个重排；仅被删节点原父级下 `sort` 大于被删节点 `sort` 的同级节点 `sort` 统一减 1；事务内执行。

### 删除文件夹

- **接口信息**：`POST /api/dataTemplate/folder/delete/{id}`；权限 `auto:template:delete`；响应 `application/json`。
- **接口用途**：语义上用于删除文件夹（文件夹及全部后代逻辑删除）；后端与 `/delete/{id}` 调用同一服务，不校验节点类型。
- **请求参数**（路径参数）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 文件夹节点 ID |

- **请求示例**：

```http
POST /api/dataTemplate/folder/delete/300
```

- **响应说明**：成功 `msg=删除成功`、`data=null`。
- **成功响应示例**：

```json
{ "code": 200, "msg": "删除成功", "data": null }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `id` 非数字 | 参数绑定失败，`code=500` |
| 节点不存在或已删除 | `code=500`，`msg=节点不存在` |
| 无节点所属项目权限 | `code=500`，`msg=无权限访问该节点` |

- **业务限制**：与 `/delete/{id}` 完全等价，即使传入模板 ID 也能删除；若传入文件夹，则按节点类型 `FOLDER` 分支递归删除后代并校正同级排序。

### 拖拽排序或移动节点

- **接口信息**：`POST /api/dataTemplate/sort`；权限 `auto:template:update`；响应 `application/json`。
- **接口用途**：保存拖拽后的树顺序与父子关系（移动文件夹/模板到新目录）。
- **请求参数**（请求体 `DataTemplateTreeNode[]`，树形数组）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `[]` | DataTemplateTreeNode[] | 是 | 根级树节点数组；`children` 递归表示子级；后端按数组下标生成 `sort`、按嵌套关系生成 `parentId`，请求中传入的 `parentId`/`sort` 会被覆盖；`id` 为空或 0 的节点忽略 |

- **请求示例**：

```json
[
  {
    "id": 300,
    "name": "用户模块",
    "children": [
      { "id": 301, "name": "用户数据", "children": [] }
    ]
  },
  {
    "id": 302,
    "name": "订单数据",
    "children": []
  }
]
```

- **响应说明**：成功 `msg=排序完成`、`data=null`。
- **成功响应示例**：

```json
{ "code": 200, "msg": "排序完成", "data": null }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 有效节点跨多个项目 | `code=500`，`msg=排序节点必须属于同一项目` |
| 无任何可识别节点 / 无权限 | `code=500`，`msg=无权限访问该项目` |
| 目标父节点不存在、已删除或不是文件夹 | `code=500`，`msg=父文件夹不存在` |
| 父文件夹与节点不在同一项目 | `code=500`，`msg=父文件夹与节点不在同一项目` |
| 把文件夹移动到自身或后代下 | `code=500`，`msg=不能将文件夹移动到自身或其子文件夹内` |

- **业务限制**：空数组直接返回 `排序完成`；先全量校验所有存在的节点是否同项目及权限，再逐条校验父节点合法性；不存在的 ID 被跳过；只更新节点的 `parentId`、`sort`、`updateTime`、`updateUserId`，不改名称/规则等其他字段；拖拽接口需提交完整树（包含未变化的兄弟节点），否则未提交节点的位置不会被调整；事务内执行。

### 复制模板

- **接口信息**：`POST /api/dataTemplate/copy/{id}`；权限 `auto:template:create`；响应 `application/json`。
- **接口用途**：复制数据模板为同目录下的新模板。
- **请求参数**（路径参数）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 被复制的模板 ID |

- **请求示例**：

```http
POST /api/dataTemplate/copy/301
```

- **响应说明**：成功 `msg=复制成功`，`data` 为新模板对象（含新 ID）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "复制成功",
  "data": {
    "id": 303,
    "teamId": 3,
    "projectId": 12,
    "parentId": 300,
    "nodeType": "TEMPLATE",
    "templateName": "用户数据 副本",
    "description": "生成用户接口测试数据",
    "templateSchema": { "fieldName": "root", "fieldType": "OBJECT", "children": [] },
    "isShared": 1,
    "sort": 1,
    "createUserId": 7,
    "updateUserId": 7
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `id` 非数字 | 参数绑定失败，`code=500` |
| `id` 为空 | `code=500`，`msg=模板id不能为空` |
| 节点不存在、已删除或不是模板 | `code=500`，`msg=模板不存在或不是数据模板` |
| 无模板所属项目权限 | `code=500`，`msg=无权限访问该模板` |

- **业务限制**：复制 `teamId`、`projectId`、`parentId`、`description`、`templateSchema`、`isShared`，**不复制 `extendsId`**（副本不继承父模板）；名称在原名称后追加 ` 副本`，重名时依次使用 ` 副本(2)`、` 副本(3)`；`sort` 取同项目同父级最大值 + 1；写当前用户为创建人/更新人。

### 生成单条数据

- **接口信息**：`POST /api/dataTemplate/generate`；权限 `auto:template:view`；响应 `application/json`。
- **接口用途**：按模板规则树生成一条随机数据，用于模板预览或脚本取值参考。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 模板 ID |

- **请求示例**：

```http
POST /api/dataTemplate/generate?id=301
```

- **响应说明**：`data` 为生成的数据对象（Map）；规则根节点不是 `OBJECT` 时返回 `{ "value": <生成值> }`；`templateSchema` 为空时返回 `{}`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": {
    "id": 58213,
    "name": "张伟"
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `id` | 参数绑定失败，`code=500` |
| 模板不存在、已删除或节点不是模板 | `code=500`，`msg=模板不存在` |
| 无模板所属项目权限 | `code=500`，`msg=无权限访问该模板` |

- **业务限制**：每次调用随机生成，结果不落库；模板继承链会在生成时解析合并（父模板为基础，子模板同名字段覆盖）；未配置规则树返回空对象；不校验 `templateSchema` 内容合法性以外的业务约束。

### 批量生成数据

- **接口信息**：`POST /api/dataTemplate/batchGenerate`；权限 `auto:template:view`；响应 `application/json`。
- **接口用途**：按模板生成多条随机数据，用于表格预览/复制。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 模板 ID |
| `count` | number | 是 | 生成条数；`null` 或 `<=0` 时按 1 条处理；`>1000` 返回错误 |

- **请求示例**：

```http
POST /api/dataTemplate/batchGenerate?id=301&count=5
```

- **响应说明**：`data` 为生成数据对象数组。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    { "id": 58213, "name": "张伟" },
    { "id": 58214, "name": "李娜" }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 缺少 `id` 或 `count` | 参数绑定失败，`code=500` |
| `count>1000` | `code=500`，`msg=单次生成数量不能超过 1000` |
| 模板不存在、已删除或节点不是模板 | `code=500`，`msg=模板不存在` |
| 无模板所属项目权限 | `code=500`，`msg=无权限访问该模板` |

- **业务限制**：数量上限校验先于模板存在性校验；`count<=0` 或缺失值不会报错（缺失 Query 参数会先触发参数绑定错误）；返回条数等于归一化后的 `count`；数据不落库。

### 批量生成并导出文件

- **接口信息**：`POST /api/dataTemplate/batchGenerate/export`；权限 `auto:template:view`；响应**文件流或 `application/json` 错误体**。
- **接口用途**：按模板批量生成数据并直接下载 CSV / Excel / JSON 文件。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 模板 ID |
| `count` | number | 是 | 生成条数；`null` 或 `<=0` 按 1 处理；`>1000` 时**截断为 1000**（与 `batchGenerate` 报错不同） |
| `format` | string | 是 | `CSV` / `EXCEL` / `JSON`（不区分大小写，前后空格忽略）；空串或其他值走 JSON 默认分支 |

- **请求示例**：

```ts
// 前端以 blob 接收，按响应 Content-Type 区分文件与 JSON 错误
const res = await axios.post('/api/dataTemplate/batchGenerate/export', null, {
  params: { id: 301, count: 5, format: 'EXCEL' },
  responseType: 'blob',
});
const contentType = res.headers['content-type'] || '';
if (contentType.includes('application/json')) {
  // 错误体为 HTTP 200 JSON，需 blob.text() 后 JSON.parse 读取 code/msg
} else {
  // 正常文件，触发下载；文件名可从 Content-Disposition 的 filename= 截取（未 URL 编码）
}
```

- **响应说明**（成功）：

| `format` | Content-Type | 文件名（`Content-Disposition: attachment;filename=...`） | 内容 |
|---|---|---|---|
| `CSV` | `text/csv;charset=utf-8` | `<模板名>_<count>_<时间戳毫秒>.csv` | 首行为首条数据的字段名，逗号分隔；字段值含 `,`/`"`/换行时用双引号包裹并将 `"` 转义为 `""` |
| `EXCEL` | `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;charset=utf-8` | `<模板名>_<count>_<时间戳毫秒>.xlsx` | 首行表头，后续数据行 |
| `JSON`（及默认分支） | `application/json;charset=utf-8` | `<模板名>_<count>_<时间戳毫秒>.json` | 格式化 JSON 数组 |

- **成功响应示例**（文件流不可平铺展示；以下为错误体结构）：

```json
{ "code": 500, "msg": "模板不存在" }
```

- **错误场景**（以下均为 **HTTP 200** + `Content-Type: application/json;charset=utf-8`，无统一 `data` 字段）：

| 场景 | 响应体 |
|---|---|
| 缺少 `id`/`count`/`format` | 参数绑定失败，HTTP 400，非 JSON 外壳 |
| 模板不存在、已删除或不是模板 | `{"code":500,"msg":"模板不存在"}` |
| 无模板所属项目权限 | `{"code":403,"msg":"无权限访问该模板"}` |

- **业务限制**：成功时无 `{code,msg,data}` 外壳，直接写文件流；响应体可能为空数组（模板无规则时每行 `{}`，CSV 仅表头行）；文件名直接拼接 `templateName`，未做 URL 编码，中文名由浏览器自行处理；`count>1000` 静默截断为 1000，前端应在调用前校验并提示；导出接口校验模板存在性与项目权限，权限错误用 `403` 体现在 JSON 体内而非统一异常；前端必须按 `Content-Type` 解析错误，不能直接把 blob 当成功文件下载。

## Mock 辅助接口

### 按 Mock 表达式生成单值

- **接口信息**：`POST /api/mock/generate`（后端未限定方法）；权限 `auto:api:view`；响应 `application/json`。
- **接口用途**：按 Mock/Template 表达式生成单个值，用于参数值编辑器的「生成」按钮。
- **请求参数**（请求体 `Map<String, String>`）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `expression` | string | 否 | Mock/模板表达式；缺失或 `null` 时返回空串 |

- **请求示例**：

```json
{ "expression": "{{@phone}}" }
```

- **响应说明**：`data` 为生成值字符串（解析结果按字符串返回）。
- **成功响应示例**：

```json
{ "code": 200, "msg": "ok", "data": "13812345678" }
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `expression` 缺失或为 `null` | `code=200`，`data=""` |
| 表达式解析异常 | 由解析器返回原表达式/空值等结果，接口通常仍返回 `code=200`；极端异常由全局异常处理兜底 |

- **业务限制**：不做项目/接口归属校验；表达式解析复用后端自行实现，与数据模板生成共用同一处理器；无状态、不写库。

### 按响应定义预览 Mock Body

- **接口信息**：`POST /api/mock/previewSchema`（后端未限定方法）；权限 `auto:api:view`；响应 `application/json`。
- **接口用途**：按接口响应定义（`ResponseSchema`）生成一段 Mock JSON 字符串，用于接口响应定义/Mock 响应预览。
- **请求参数**（请求体 `ResponseSchema`）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `mode` | string | 是 | `NONE` / `TEMPLATE` / `INLINE`；缺省 `NONE`，为 `NONE` 报错 |
| `templateId` | number | `mode=TEMPLATE` 时必填 | 绑定的数据模板 ID |
| `schema` | MockFieldRule | `mode=INLINE` 时使用 | 内联规则树 |
| `hiddenFields` | string[] | 否 | `TEMPLATE` 模式下隐藏的字段名 |
| `overrideFields` | MockFieldRule[] | 否 | `TEMPLATE` 模式下覆盖的字段规则 |
| `validateEnabled` | boolean | 否 | 仅校验流程使用，预览接口不读取 |

- **请求示例**：

```json
{
  "mode": "INLINE",
  "schema": {
    "fieldName": "root",
    "fieldType": "OBJECT",
    "children": [
      { "fieldName": "code", "fieldType": "INTEGER" },
      { "fieldName": "message", "fieldType": "STRING" }
    ]
  }
}
```

- **响应说明**：`data` 为 JSON 字符串（非对象）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "ok",
  "data": "{\"code\":123,\"message\":\"abc\"}"
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` 或 `mode` 为 `null`/`NONE` | `code=500`，`msg=未配置响应定义` |
| `INLINE` 模式 `schema` 为空，或 `TEMPLATE` 模式模板不存在/已删除/跨项目/`schema` 为空 | `code=500`，`msg=响应定义未配置有效的结构（模板不存在或内联 schema 为空）` |

- **业务限制**：`TEMPLATE` 模式解析模板时校验当前线程的项目上下文，跨项目模板不可用；`previewSchema` 生成时模板继承链与隐藏/覆盖字段生效；接口无状态、不写库；前端收到字符串后需自行 `JSON.parse` 再展示/格式化。

## 文件上传相关接口

### 上传临时文件

- **接口信息**：`POST /api/file/upload`（`multipart/form-data`）；权限 `auto:api:update` / `auto:scene:update` / `auto:step:update` 任一（OR）；响应 `application/json`。
- **接口用途**：上传接口参数中 `type=FILE` 的文件，返回 `fileId` 作为参数值保存；在调试时由执行器按 `fileId` 读取并随请求发送。
- **请求参数**（表单字段）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `file` | file | 是 | 待上传文件，字段名固定 `file`；大小上限 10MB |

- **请求示例**：

```ts
const formData = new FormData();
formData.append('file', selectedFile);
await axios.post('/api/file/upload', formData, {
  headers: { 'Content-Type': 'multipart/form-data' },
});
```

- **响应说明**：成功 `msg=上传成功`，`data` 为 `{ fileId, fileName }`；`fileName` 为去掉 UUID 前缀后的原始文件名。前端提交接口参数时把 `RequestParameter.value` 设为 `fileId`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "上传成功",
  "data": {
    "fileId": "9a8b7c6d-1234-4abc-8def-1234567890ab_测试数据.xlsx",
    "fileName": "测试数据.xlsx"
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 文件大小超过 10MB | `code=500`，`msg=文件大小不能超过 10MB` |
| 文件为空（0 字节或未选择文件内容） | `code=500`，`msg=文件不能为空` |
| 上传 IO 异常 | `code=500`，`msg=文件上传失败：<异常信息>` |
| 统一存储上传失败 | 服务自动回退本地磁盘并仍返回成功，不报错 |

- **业务限制**：底层委托统一 `FileStorageService`（本地/MinIO/OSS 等），上传成功后删除本地临时文件；统一存储失败时回退到本地 `uploads` 目录并缓存，`fileId` 仍可用于后续调试下载；`multipart` 请求不要手动固定 boundary，前端 Axios 需兼容自动 boundary（现有封装显式设置 `Content-Type: multipart/form-data`）；该接口返回的 `fileId` 只是参数值，不对应数据模板/项目权限检查。

### 上传富文本图片

- **接口信息**：`POST /api/file/uploadImage`（`multipart/form-data`）；无权限注解；响应 `application/json`（非统一 `{code,msg,data}` 外壳，为 wangEditor 约定格式）。
- **接口用途**：上传富文本/Markdown 编辑器中的图片，返回可访问的图片代理 URL。
- **请求参数**（表单字段）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `file` | file | 是 | 图片文件，字段名固定 `file` |

- **请求示例**：

```ts
const formData = new FormData();
formData.append('file', imageFile);
const res = await axios.post('/api/file/uploadImage', formData, {
  headers: { 'Content-Type': 'multipart/form-data' },
});
// res.data: { errno: 0, data: { url, alt, href } }
```

- **响应说明**：成功 `errno=0`，`data.url` 为后端图片代理下载地址 `/api/file/download?fileId=<URL 编码后的 fileId>`，`data.alt` 为原始文件名，`data.href` 固定空串。
- **成功响应示例**：

```json
{
  "errno": 0,
  "data": {
    "url": "/api/file/download?fileId=9a8b7c6d-1234-4abc-8def-1234567890ab_photo.png",
    "alt": "photo.png",
    "href": ""
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 图片为空 | `errno=1`，`message=文件不能为空` |
| 上传 IO 异常 | `errno=1`，`message=图片上传失败：<异常信息>` |

- **业务限制**：不做文件大小校验（区别于 `/file/upload` 的 10MB 限制）；无权限注解，只要请求能到达即可上传；`data.url` 是相对路径代理地址，展示时按当前站点域名拼接；`/api/file/download` 由存储模块提供，图片回显也可直接使用该地址；旧接口 `GET /api/file/image?fileId=...` 仍存在但已废弃，新代码统一用 `data.url`。

### 删除富文本图片

- **接口信息**：`POST /api/file/deleteImage`；无权限注解；响应 `application/json`。
- **接口用途**：批量删除富文本中已移除的图片文件。
- **请求参数**（请求体 `string[]`）：`fileId` 字符串数组。

- **请求示例**：

```json
[
  "9a8b7c6d-1234-4abc-8def-1234567890ab_photo.png"
]
```

- **响应说明**：空数组或 `null` 时 `msg=无文件需要删除`、`data=null`；非空时 `msg=删除完成`，`data` 为 `{ successCount, failCount }`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "删除完成",
  "data": { "successCount": 1, "failCount": 0 }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `[]` 或 `null` | `code=200`，`msg=无文件需要删除`，`data=null` |
| 某个 `fileId` 不存在或删除异常 | 不中断循环，计入 `failCount`；仍返回 `code=200`、`msg=删除完成` |

- **业务限制**：逐个调用 `FileStorageService.delete` 并清理本地缓存，不校验文件归属/项目/登录权限；无权限注解；前端应只在确认图片不再被引用时调用，避免误删共享文件。

## 待确认事项

1. **前端封装返回类型与后端实际不一致**：`frontEnd/src/api/MyApi/environment.ts` 的 `saveOrUpdate`、`deleteEnvById`、`copyEnv` 声明为 `boolean`，后端 `saveOrUpdate`/`copy` 的 `data` 分别是环境 ID（number），删除为 `null`；`apiInterface.ts` 的 `deleteApi`/`updateApiTreeList` 声明为 `boolean`，`copyApi` 声明为 `AddApiInterfaceDTO`，而后端 `copyApi` 返回新 ID（number）；联调时请按本文「响应说明」取值，或同步修正前端类型。
2. **前端遗留的 `TestHttpResponse` 类型字段过期**：`frontEnd/src/types/domain/api/model/TestHttpResponse.java` 中字段（如 `headers`、`rawBody`、`finalUrl`、`requestBody` 等）与后端实际 JSON 字段（如 `responseHeaders`、`bodyAsString`、`statusCode` 等）不完全对应，前端请以本文「调试结果 TestHttpResponse」结构为准。
3. **接口场景调试的 WebSocket 鉴权缺口**：`ApiSceneDebugWebSocketHandler` 握手拦截器当前未校验登录与 `auto:scene:execute` 权限，权限控制仅靠前端入口按钮控制；需确认是否补充握手鉴权（如 token 校验、场景权限校验）。
4. **接口管理与环境/全局变量的项目边界**：`API`、`Environment`、`GlobalVar` 控制器只依赖 `@SaCheckPermission` 与主键/`teamId` 操作，不做目标项目/团队归属校验，前端需避免跨项目传 ID；是否需要后端补项目权限校验待确认。
5. **部分失败分支 `SaResult.error()` 无文案**：如环境 `saveOrUpdate` 写入失败、接口调试方法不受支持/为空等返回 `code=500` 且 `msg` 为空（`debug`/`debugByConfig` 方法不支持时错误在 `data.errorMessage`），前端错误提示需准备兜底文案。
6. **数据模板导出数量超限行为不一致**：`batchGenerate` 对 `count>1000` 返回错误，`batchGenerate/export` 对 `count>1000` 静默截断为 1000；前端是否统一在调用前拦截并提示待确认。
7. **导出文件名未编码**：`Content-Disposition` 使用 `attachment;filename=<模板名>_<count>_<时间戳>.<ext>` 未做 RFC 5987 编码，中文模板名在部分浏览器可能显示乱码或截断；需确认是否由前端自行解析文件名并重命名下载。
8. **`debugByConfig` 对含变量占位符的 URL 跳过安全校验**：`requestPath` 含 `${` 或 `{{` 时跳过静态 URL 校验，最终执行时若变量替换后仍非法，错误会体现在调试结果而不是 `msg`；前端保存前是否需额外校验待确认。
9. **已复用场景/步骤接口的文档边界**：API 场景的增删改查与步骤管理复用《UI场景-前端对接文档》，其中场景配置 `sceneSetting` 以字符串传递、更新某些字段为空时的处理等问题同样适用于 API 场景；本文只补充 API 场景固定 `sceneCategory=API` 及 `API_REQUEST`/`SQL` 步骤结构，其他以该文档为准。
10. **旧接口 `GET /api/file/image` 仍保留**：富文本图片上传返回的 `url` 指向 `/api/file/download?fileId=...`（存储模块提供），旧 `/api/file/image` 尚未移除但已标记废弃，前端是否统一不再兼容旧地址待确认。
