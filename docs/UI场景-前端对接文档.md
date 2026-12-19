# UI 场景前端对接文档

- 状态：implemented（待联调）

> 实施状态（2026-12-17）：本文覆盖 UI 场景页面（`/ui-automation` 下的场景列表与元素库）关联的 4 组后端接口：场景管理、步骤管理、元素库管理、录制导入，共 41 个端点。服务后端 context-path 为 `/api`，本文路径均已带 `/api` 前缀。鉴权、请求头、统一响应壳沿用平台现有约定；字段、错误文案与业务规则以当前后端实现为准。

> 范围说明：场景接口同时服务 UI/API 场景树，本文以 UI 场景页面使用路径为主；场景分类字段 `sceneCategory` 取 `UI` / `API` / `MIXED`，UI 页面固定使用 `UI`。场景、步骤、元素均通过业务字段 `projectId` 显式筛选或挂载，后端不按 `X-Project-Id` 自动过滤列表数据，前端必须以当前项目 ID 作为参数/请求体字段传入。`POST /api/scene/debugScene` 当前实现为占位（仅校验参数后返回成功且 `data` 为空），不可用于实际调试，见「待确认事项」。

## 接口清单

### 场景管理

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 查询场景/目录树 | `GET /api/scene/allSceneList` | `auto:scene:view` | application/json |
| 查询目录树 | `GET /api/scene/folderList` | `auto:scene:view` | application/json |
| 添加场景/目录 | `POST /api/scene/addScene` | `auto:scene:create` | application/json |
| 更新场景/目录 | `POST /api/scene/updateScene` | `auto:scene:update` | application/json |
| 删除场景/目录 | `GET /api/scene/deleteFolderOrScene` | `auto:scene:delete` | application/json |
| 复制场景 | `GET /api/scene/copyScene` | `auto:scene:create` | application/json |
| 查询场景详情 | `GET /api/scene/getSceneById` | `auto:scene:view` | application/json |
| 按 ID 列表查询场景 | `POST /api/scene/getSceneListByIds` | `auto:scene:view` | application/json |
| 更新场景排序 | `POST /api/scene/updateSceneSort` | `auto:scene:update` | application/json |
| 更新场景配置 | `POST /api/scene/updateSceneSetting` | `auto:scene:update` | application/json |
| 导入录制产物场景 | `POST /api/scene/importScene` | `auto:scene:create` | application/json |
| 批量导出场景 JSON | `POST /api/scene/exportScenes` | `auto:scene:view` | application/json |
| 批量导入场景 JSON | `POST /api/scene/importScenesJson` | `auto:scene:create` | application/json |
| 调试场景（占位） | `POST /api/scene/debugScene` | `auto:scene:execute` | application/json |

### 步骤管理

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 查询场景步骤树 | `GET /api/step/stepList` | `auto:step:view` | application/json |
| 查询步骤详情 | `GET /api/step/stepDetail` | `auto:step:view` | application/json |
| 添加步骤 | `POST /api/step/addStep` | `auto:step:create` | application/json |
| 添加相邻步骤 | `POST /api/step/addAdjacentStep` | `auto:step:create` | application/json |
| 查询场景步骤平铺列表 | `GET /api/step/getStepBySceneId` | `auto:step:view` | application/json |
| 更新步骤 | `POST /api/step/updateStep` | `auto:step:update` | application/json |
| 删除步骤 | `GET /api/step/deleteStep` | `auto:step:delete` | application/json |
| 更新步骤排序 | `POST /api/step/updateStepSort` | `auto:step:update` | application/json |
| 复制步骤 | `GET /api/step/copyStep` | `auto:step:create` | application/json |
| 禁用/恢复步骤 | `GET /api/step/disableStep` | `auto:step:update` | application/json |
| 批量启用步骤 | `POST /api/step/batchEnableStep` | `auto:step:update` | application/json |
| 批量禁用步骤 | `POST /api/step/batchDisableStep` | `auto:step:update` | application/json |
| 批量删除步骤 | `POST /api/step/batchDeleteStep` | `auto:step:delete` | application/json |
| 导入已有场景步骤 | `POST /api/step/importExistSceneStep` | `auto:step:create` | application/json |

### 元素库管理

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 分页查询元素 | `POST /api/element/pageElementList` | `auto:element:view` | application/json |
| 查询元素列表（非分页） | `POST /api/element/getElementList` | `auto:element:view` | application/json |
| 查询项目全部元素 | `GET /api/element/allElementList` | `auto:element:view` | application/json |
| 查询元素目录树 | `GET /api/element/folderList` | `auto:element:view` | application/json |
| 查询目录下元素 | `POST /api/element/getElementListByFolderId` | `auto:element:view` | application/json |
| 添加目录/元素 | `POST /api/element/add` | `auto:element:create` | application/json |
| 更新目录/元素 | `POST /api/element/update` | `auto:element:update` | application/json |
| 删除目录/元素 | `GET /api/element/deleteElementOrFolder` | `auto:element:delete` | application/json |
| 批量删除元素 | `POST /api/element/deleteElementBatch` | `auto:element:delete` | application/json |
| 查询元素详情 | `GET /api/element/getElementById` | `auto:element:view` | application/json |
| 更新元素/目录排序 | `POST /api/element/updateElementSort` | `auto:element:update` | application/json |

### 录制导入

| 接口 | 方法与路径 | 权限 | 响应类型 |
|---|---|---|---|
| 上传录制文件解析草稿 | `POST /api/record/import` | `auto:scene:create` | application/json |
| 保存录制草稿生成场景 | `POST /api/record/save` | `auto:scene:create` | application/json |

## 共同约定

**响应外壳与错误码**：全部接口响应媒体类型为 `application/json`，统一外壳 `{ code, msg, data }`。以响应体 `code` 判断结果，HTTP 状态不承载业务语义（业务失败 HTTP 状态仍为 200，以 body 的 `code`/`msg` 判断）。

| code | 含义 | 说明 |
|---:|---|---|
| `200` | 成功 | `msg` 为 `成功` |
| `403` | 无权限 | `msg` 固定为 `无权执行该操作`，不透出内部权限编码 |
| `11011` | 未登录 / 登录失效 | 按 Sa-Token 未登录异常码返回，前端按登录失效处理 |
| `500` | 业务失败 / 服务器异常 | 参数缺失、业务校验失败、实体不存在等，`msg` 为后端异常文案，可能为中文提示或框架原始英文异常信息 |

所有接口均需登录并校验权限：未登录返回 `11011`，无权限返回 `403`；各接口「错误场景」表不再重复列出这两类通用错误。失败时 `data` 一般为 `null`。若后端抛出未预期异常（例如枚举名非法、必填字段为 `null` 触发空指针），统一由 `GlobalExceptionHandler` 返回 `code=500`，`msg` 可能不是可读中文文案。

**请求头**：

| Header | 必填 | 含义、默认值与约束 |
|---|---|---|
| `Authorization` | 是 | 登录接口返回的 token 原值，不加 `Bearer ` 前缀 |
| `X-Team-Id` | 是 | 当前团队 ID，权限上下文按团队维度解析 |
| `X-Project-Id` | 是 | 当前项目 ID，参与权限上下文解析；本模块列表/详情数据仍以接口显式传入的 `projectId` 字段为准 |

**HTTP 方法口径**：部分接口后端使用 `@RequestMapping` 未限定方法（`allSceneList`、`stepList`、`stepDetail`、`getStepBySceneId`、`allElementList`、`element/folderList`），前端统一按本文标注的 `GET`/`POST` 调用即可；返回结构不因此变化。

**ID 与类型约定**：

- 场景 ID、步骤 ID、元素 ID、父目录/父步骤 ID 为整数（`number`）；`parentId=0` 表示根目录或顶层步骤。
- 场景、步骤实体中的 `projectId`、`scenarioId`、`createUserId`、`updateUserId` 为字符串；场景查询参数中 `allSceneList.projectId` 后端按整数接收，`folderList.projectId` 与元素库各接口的 `projectId` 按字符串接收。业务上都是项目数字 ID，前端按现有字符串传入即可（需为纯数字字符串）。
- 时间字段：场景/步骤实体时间字段未加格式化注解，按默认日期序列化输出（可能为时间戳或框架默认格式，前端只展示或忽略详情中的时间字段即可）；元素实体的 `createdAt`、`updatedAt`、`deletedAt` 格式为 `yyyy-MM-dd HH:mm:ss`（GMT+8）。素材导出/导入的 `exportedAt`、`localDateTime` 为本地 ISO-8601 字符串（如 `2026-12-17T10:30:00`）。
- 布尔结果接口的 `data` 为 `true`/`false`，删除不存在对象时多数删除接口返回 `true`（幂等删除）。

**`sceneSetting` 是 JSON 字符串**：`Scene.sceneSetting`、`SceneVO.sceneSetting`、导出文件 `meta.sceneSetting` 均为字符串（内容为场景配置 JSON 的序列化文本），不是 JSON 对象；前端读取时需 `JSON.parse`，保存时需 `JSON.stringify` 后传入。`updateSceneSetting` 请求体中的 `sceneSetting` 也是字符串。`addScene`、`importScene` 会自动写入默认配置并忽略请求体中的 `sceneSetting`。

**业务归属与校验口径**：

- 场景、步骤、元素接口多数只按主键操作，不校验记录是否属于当前 `X-Project-Id`/当前用户；前端应保证传入的 `sceneId`、`stepId`、`elementId` 属于当前项目，跨项目 ID 由前端避免传入。
- 步骤写操作（新增、相邻新增、更新、删除、排序、复制、禁用/恢复、批量启用/禁用/删除、导入步骤）在场景处于调试运行态（`RUNNING`/`STEPPING`）时被拒绝，返回 `500`「场景正在调试运行中，请先暂停后再修改步骤」；暂停/失败挂起态放行。读取接口不受限制。

## 交互流程与关键规则

### 场景树与目录

- `allSceneList` 返回只包含一个元素的数组：虚拟根节点 `id=0`、`name=根目录`、`sceneType=FOLDER`，实际目录与场景在 `children` 下。树构建到 `SCENE` 节点停止递归（场景节点 `children` 为空数组）；节点按 `sort` 升序。传入 `sceneCategory=UI` 时仅返回 UI 分类的目录与场景。
- `folderList` 返回结构相同，但只包含 `sceneType=FOLDER` 的目录节点，虚拟根 `id=0`；用于选择父目录、移动场景等下拉树。
- 新建场景/目录时 `sort` 由后端按同父级数量 +1 计算；`sceneType` 取 `SCENE` 或 `FOLDER`。目录未传 `sceneCategory` 时默认 `UI`；场景请显式传 `UI`。
- 删除目录或场景会递归处理：物理删除其下所有场景的步骤记录，逻辑删除所有场景/子目录，并对被删节点同父级的后续节点排序前移。接口只接收 `sceneId`，不接收项目 ID。
- 更新排序接口接收整棵树（不是扁平数组），后端递归打平后逐节点 `updateById`，节点至少携带 `id`、`sort`；如需同时调整父子关系可携带 `parentId`。
- `copyScene` 复制场景本身及其全部步骤（步骤 `parentId` 会重映射到新步骤 ID）；新场景名称为原名称加「副本」，排在同父级最后。
- 导出 `exportScenes` 会清洗敏感/环境字段：`sceneSetting` 中去掉 `apiEnvConfig`，清空 `apiSceneConfig.environmentId`、`environmentName`；步骤详情中的库元素引用导出为元素摘要（含名称、描述、主定位、完整定位链），移除录制冗余字段 `locatorCandidates`/`recorded`；`API_REQUEST`/`SQL` 步骤清空 `apiRequestId` 及 `apiConfig` 上的 `id`/`parentId`/`projectId`/`teamId`/`sourceDratId`/`envInfo`；`FILE_UPLOAD` 步骤 `fileIds` 置空数组。
- 批量导入 `importScenesJson` 与导出结构配套使用：场景分类优先级为「请求 `sceneCategory` > 导出 `meta.sceneCategory` > 默认 `UI`」，且结果只保留 `API` 或 `UI`（传 `MIXED` 等非 `API` 值会归一为 `UI`）；步骤 ID 重生成，`parentId` 按导出原 ID 映射重建；导入会剔除元素引用指向来源环境的 `id`/`projectId`，勾选 `syncElementsToLibrary` 时按元素库查重/新建并回填真实库元素 ID。
- 录制产物导入 `importScene` 面向录制插件，请求体为 `{scene, stepList}`；`scene` 中 `name`、`description`、`parentId`、`projectId` 必传，后端固定创建 `UI` 场景并新建默认配置，步骤 ID 全部清空后挂到新场景。

### 步骤树与排序

- `stepList` 返回树形结构：顶层为 `parentId=0` 的步骤，子步骤放在 `children`，同级按 `orderIndex` 升序；无步骤返回 `[]`。步骤树节点包含 `stepDetail`，列表页无需再逐个拉详情。
- `getStepBySceneId` 返回该场景全部步骤的扁平数组，仅按 `orderIndex` 排序（不做父子嵌套），用于需要按执行顺序处理的场景。
- `getStepDetail` 返回单条 `TestStep` 对象（不是数组；现有前端封装写的 `TestStep[]` 类型不准确，请按对象处理）。
- 添加步骤（`addStep`）未传排序时由后端按「同场景 + 同父步骤」现有数量 +1 作为 `orderIndex`；`addAdjacentStep` 支持在目标步骤后插入同级步骤（后续同级步骤 `orderIndex` 后移）或添加为目标步骤的子步骤（`isChildren=true`，追加到子列表末尾）。
- 删除单个步骤会递归删除其全部子步骤并重排同级剩余步骤；批量删除不会递归补齐子步骤，调用方需把待删子步骤 ID 一并传入。
- 复制步骤只复制当前步骤本身（含 `stepDetail`），不递归复制子步骤；副本插入原同级列表后统一重排 `orderIndex`。
- 禁用/恢复单个步骤会递归联动其所有子步骤为相同状态；批量启用/禁用仅更新传入的步骤 ID 本身，不递归子步骤。
- `updateStepSort` 接收整棵步骤树（`StepVO[]`），后端递归打平后 `insertOrUpdate`；请传完整节点字段（至少 `id`、`scenarioId`、`parentId`、`orderIndex`），避免因字段缺失产生非预期覆盖。
- 步骤 `stepType` 取 `StepType` 枚举：`CLICK`、`HOVER`、`ASSERT`、`CLOSE_PAGE`、`OPEN_PAGE`、`FORWARD`、`BACK`、`REFRESH`、`DRAG`、`EXTRACT`、`KEYBOARD`、`SWITCH_TAB`、`WAIT`、`IF`、`WHILE`、`FOR`、`IFRAME`、`DIALOG`、`FILE_UPLOAD`、`ELEMENT_DOM_OPERATION`、`API_REQUEST`、`SQL`、`SCRIPT`。
- `stepDetail` 为按步骤类型变化的对象，公共字段为 `stepName`、`setting`、`assertList`、`extractList`（各类型专属字段见「步骤详情结构」）。后端按 JSON 原样存取，不强制校验内部字段，前端编辑保存时请保持完整对象。

### 元素库与定位链

- 每个元素/目录的 `elementType` 取 `FOLDER` 或 `ELEMENT`（严格大写）。目录树 `folderList` 返回虚拟根 `id=0`、`elementName=根目录`、`elementType=FOLDER`；子目录按 `sort` 升序嵌套。
- 元素定位类型 `locatorType` 取 `ElementLocatorType`：`XPATH`、`TEXT`、`TEXT_CONTAINS`、`PLACEHOLDER`、`ROLE`、`TEST_ID`、`LABEL`、`TITLE`、`ALT`、`CSS`（以枚举名为准）。
- 元素支持定位候选链 `locatorChain`：有序数组 `[{ type, value, score? }]`，第一项为主定位，必须与 `locatorType`/`locatorValue` 保持一致。写入（`add`/`update`）时：链非空则以后端链第一项覆盖主定位；链为空但有主定位则自动合成单元素链；读取详情（`getElementById`）时若存量数据无链也会返回合成后的链。前端编辑元素时建议同时提交 `locatorChain` 或主定位字段，不要只改其中一个。
- `add` 目录时后端自动按同父级目录数量 +1 计算 `sort`；元素需要前端按需传入 `sort`。`update` 为按 ID 更新（未传字段不变）。
- 删除目录会递归逻辑删除其所有子目录与子元素，并调整同父级后续目录排序；删除元素会逻辑删除并重排同父级元素排序。批量删除接口只删除传入 ID 本身，不递归子节点，且重排按第一项元素的 `projectId` 查询同父级元素，建议仅用于同项目同目录下的元素批量删除。

### 元素同步联动（导入/录制保存）

`importScenesJson`、`importScene`、`record/save` 支持 `syncElementsToLibrary` 与 `elementParentId`：

- 目标元素库目录解析：`elementParentId` 大于 0 且存在、为目录、属于当前项目时直接使用；否则降级为「与场景所属目录同名」的元素库顶层目录（不存在则自动创建）；场景在根目录（`parentId=0`）时落到元素库根目录（目录 ID `0`）。
- 步骤详情中承载元素引用的键为 `element`、`dragElement`、`targetElement`。同步时按「同名 + 同主定位」在目标目录下查重：命中则复用库元素，未命中则新建库元素（带完整定位链）；随后把步骤中元素引用重映射为真实库元素 `id`，`locatorSource` 置为 `LIBRARY`，并保留/补齐 `customLocator` 对象。
- 不勾选同步时，步骤内元素快照原样保存，不创建元素库记录（导出再导入时来源库元素 `id`/`projectId` 仍会被剔除）。

### 录制导入与保存

- 上传录制 JSON（`record/import`）只做解析转换、不落库，返回草稿步骤与警告/跳过统计；前端展示后由用户确认，再调用 `record/save` 保存为新建场景或追加到已有场景（继续录制）。
- 事件按 `seq` 升序转换（无 `seq` 的事件排在后面，保持原顺序）；单个事件转换失败写入 `warnings` 并继续处理其它事件；`NAVIGATE` 事件不生成步骤，仅计入 `skipped.navigateEvents`。
- 转换产出步骤类型：`OPEN_PAGE`（`OPEN_URL`）、`CLICK`（`CLICK`/`DBLCLICK`/`RIGHT_CLICK`/`SELECT`）、`KEYBOARD`（`INPUT`/`KEY_PRESS`）、`IFRAME`（`IFRAME_ENTER`/`IFRAME_EXIT`）、`CLOSE_PAGE`（`CLOSE_PAGE`）。草稿 `stepDetail` 带 `recorded: true` 标记，`setting` 为录制默认配置（`isSetting=0`、`timeout=0`、错误策略 `IGNORE`、不截图）。
- 录制转换时元素优先在当前项目元素库中按候选定位匹配：命中则步骤使用库元素快照（`locatorSource=LIBRARY`），未命中则使用自定义定位（`locatorSource=CUSTOM`，主定位取候选链首项）。`isPassword=true` 的草稿仅用于前端预览打码，不改变保存后的数据。
- `record/save` 请求带 `batchId` 时幂等：同一 `batchId`（入口类型 `RECORD_SAVE`）重复提交直接返回首次生成的 `sceneId`，不重复建场景/步骤。新建模式忽略 `sceneId`；追加模式要求场景存在且属于请求 `projectId`，新步骤追加到该场景顶层末尾（`parentId=0`），不会修改场景名称/目录。
- 保存时每个草稿必须满足：`stepType` 非空且为合法 `StepType` 枚举名，`stepDetail` 非空；后端会把步骤统一挂到场景顶层（`parentId=0`），按传入顺序排 `orderIndex`。

## 数据结构

### 场景视图对象 SceneVO 与场景实体 Scene

场景树接口返回 `SceneVO`；场景详情、按 ID 列表返回 `Scene` 实体（字段比 `SceneVO` 多时间、创建人、逻辑删除字段，少 `children`）。

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `id` | number | 场景/目录 ID；树中虚拟根为 `0` |
| `projectId` | string | 所属项目 ID |
| `parentId` | number | 父目录 ID；顶层为 `0`；`allSceneList`/`folderList` 虚拟根 `id=0` |
| `name` | string | 场景/目录名称 |
| `description` | string/null | 描述 |
| `sort` | number | 同级排序值，越小越靠前 |
| `sceneType` | string | `SCENE` 场景 / `FOLDER` 目录；虚拟根为 `FOLDER` |
| `sceneSetting` | string/null | 场景配置 JSON 字符串，不是对象；默认见「场景配置」 |
| `sceneCategory` | string | 场景分类：`UI` / `API` / `MIXED` |
| `children` | SceneVO[] | 仅 `SceneVO` 有；场景节点为空数组，目录节点为子节点数组 |
| `createAt` | string/number/null | 仅场景实体 `Scene` 有，创建时间（默认序列化） |
| `createUserId` | string/null | 仅 `Scene` 有，创建人 ID |
| `updateUserId` | string/null | 仅 `Scene` 有，更新人 ID |
| `isDeleted` | number | 仅 `Scene` 有，逻辑删除标记：`0` 未删除 / `1` 已删除 |
| `deletedAt` | string/number/null | 仅 `Scene` 有，删除时间 |

### 场景配置 SceneSetting

`sceneSetting` 字符串解析后的结构（Gson 序列化，未赋值字段可能省略）：

| 字段 | 类型 | 默认值 / 说明 |
|---|---|---|
| `sceneBrowserConfig` | object | 浏览器配置 |
| `sceneBrowserConfig.browserType` | string | 默认 `CHROME`，可选 `CHROME` / `FIREFOX` / `IE` / `EDGE` / `SAFARI` |
| `sceneBrowserConfig.runningType` | string | 默认 `HEADLESS`，可选 `HEADLESS` / `NORMAL` |
| `sceneBrowserConfig.windowSize` | string | 默认 `2560x1440` |
| `sceneBrowserConfig.deviceType` | string | 默认 `PC`，可选 `MOBILE` / `PC` |
| `sceneBrowserConfig.windowMode` | string | 默认 `CUSTOMSIZE`，可选 `MAXIMIZE` / `CUSTOMSIZE` |
| `setting` | object | 默认步骤/场景执行设置，见下表 |
| `apiEnvConfig` | object/null | API 场景环境配置；导出时被置空 |
| `apiSceneConfig` | object/null | API 场景配置；导出时清空 `environmentId`、`environmentName` |

`setting` 默认值：

| 字段 | 类型 | 默认值 / 说明 |
|---|---|---|
| `isSetting` | number | `1` 是否开启场景级设置 |
| `preExecuteWaitingTime` | number | `0` 预执行等待时间 |
| `waitingTimeAfterExecution` | number | `0` 执行后等待时间 |
| `timeout` | number | `15` 超时时间 |
| `pauseTimeout` | number | `30` 调试暂停超时（分钟），`0` 表示不超时 |
| `errorHandlingStrategy` | string | `STOP` 停止 / `RETRY` 重试 / `IGNORE` 忽略；默认 `STOP` |
| `screenshotConfiguration` | string | `SCREENSHOT` 截图 / `NOT_SCREENSHOT` 不截图 / `SCREENSHOT_EXCEPTION` 异常截图；默认 `SCREENSHOT` |
| `pageInformation` | string | 默认空字符串 |

### 步骤视图对象 StepVO 与步骤实体 TestStep

`stepList` 返回 `StepVO` 树；`stepDetail`、`getStepBySceneId` 返回 `TestStep`（`StepVO` 是 `TestStep` 字段子集加 `children` 与元素展示字段）。

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `id` | number | 步骤 ID |
| `stepType` | string | 步骤类型，取值见 `StepType` 枚举表 |
| `stepName` | string | 步骤名称 |
| `description` | string/null | 步骤描述 |
| `parentId` | number | 父步骤 ID，顶层为 `0` |
| `orderIndex` | number | 同级执行顺序，从 1 递增 |
| `projectId` | string | 所属项目 ID |
| `scenarioId` | string | 所属场景 ID（注意为字符串） |
| `isDisable` | number | `0` 启用 / `1` 禁用 |
| `stepDetail` | object | 步骤详情 JSON 对象，结构随 `stepType` 变化 |
| `createdAt` | string/number/null | 仅 `TestStep` 有，创建时间 |
| `updatedAt` | string/number/null | 仅 `TestStep` 有，更新时间 |
| `createUserId` | string/null | 仅 `TestStep` 有，创建人 ID |
| `updateUserId` | string/null | 仅 `TestStep` 有，更新人 ID |
| `children` | StepVO[] | 仅 `StepVO` 有，子步骤数组 |
| `elementId` | string/null | 仅 `StepVO` 有，关联元素 ID（列表展示用字段） |
| `customElementType` | object/null | 仅 `StepVO` 有，自定义元素类型（列表展示用字段） |
| `customElementValue` | string/null | 仅 `StepVO` 有，自定义元素值（列表展示用字段） |

`StepVO` 的 `elementId`、`customElementType`、`customElementValue` 目前后端未在查询中填充，实际值通常为 `null`；元素定位信息以 `stepDetail` 内 `element` 结构为准。

### 步骤详情结构

`stepDetail` 公共字段：`stepName`（string）、`setting`（object，结构同场景配置中的 `setting`）、`assertList`（断言数组）、`extractList`（提取数组），以及以下按 `stepType` 的专属字段：

| 步骤类型 | 专属字段（后端 DTO 字段名） |
|---|---|
| `CLICK` | `stepType`、`clickType`（`SINGLE_CLICK`/`DOUBLE_CLICK`/`RIGHT_CLICK`/`LONG_PRESS`/`SELECT`）、`element`（ElementDTO）、`optionValue` |
| `HOVER` | `element` |
| `OPEN_PAGE` | `url`、`recover`（是否覆盖输入） |
| `BACK` / `FORWARD` / `REFRESH` | 无额外字段 |
| `CLOSE_PAGE` | `closePageMode`（`CURRENT`/`FIRST`/`LAST`/`NEXT`/`END`/`ALL`/`CUSTOM_INDEX`）、`customIndex` |
| `SWITCH_TAB` | `switchTabMode`（`FIRST`/`LAST`/`NEXT`/`END`/`CUSTOM_INDEX`）、`customIndex` |
| `KEYBOARD` | `element`、`inputType`（`NORMAL`/`KEYBOARD`）、`keyboardKey`（`ENTER`/`DELETE`/`SPACE`/`BACKSPACE`/`PRESS_INPUT`）、`inputValue`、`isAdditional` |
| `DRAG` | `dragElement`、`targetElement` |
| `IFRAME` | `switchIframeType`（`ID`/`NAME`/`INDEX`/`EXIT`/`URL`/`ELEMENT`）、`element`、`url`、`iframeName`、`iframeIndex`、`iframeId` |
| `ASSERT` | `assertType`（`ELEMENT_EXIST`/`ELEMENT_NOT_EXIST`/`TEXT_EXIST`/`TEXT_NOT_EXIST`/`ELEMENT_ARRTRIBUTE`/`PAGE_ARRTRIBUTE`/`CUSTOM`）、`element`、`assertText`、`elementAttribute`、`assertRelationship`（`EQUALS`/`NOT_EQUALS`/`CONTAINS`/`NOT_CONTAINS`/`GT`/`LT`/`GE`/`LE`/`REGULAR`）、`exceptValue`、`pageAttribute`（`PAGE_NAME`/`PAGE_URL`/`PAGE_TITLE`） |
| `EXTRACT` | `variableName`、`extractType`（`ELEMENT`/`PAGE`/`RESPONSE`/`HEADER`/`COOKIE`/`VARIABLE`/`JAVASCRIPT`）、`element`、`elementExtractType`（`TEXT`/`ATTRIBUTE`/`HTML`/`VALUE`/`COUNT`）、`elementAttribute`、`pageExtractType`（`URL`/`TITLE`/`TEXT`/`COOKIE`）、`cookieName` |
| `WAIT` | `waitType`（`TIME`）、`waitTime` |
| `IF` | `conditionList`（AssertStepDTO[]）、`conditionalRelationship`（`AND`/`OR`） |
| `WHILE` | `conditionalRelationship`、`conditionList`、`maxLoopCount` |
| `FOR` | `cycleType`（`TIMES`/`FILES`）、`cycleTimes`、`cycleFile` |
| `DIALOG` | `dialogOperationType`（`ACCEPT`/`DISMISS`/`MESSAGE`）、`dialogMessage` |
| `FILE_UPLOAD` | `element`、`fileIds`（string[]） |
| `ELEMENT_DOM_OPERATION` | `operationType`（`SET_ATTRIBUTE`/`REMOVE_ATTRIBUTE`/`SET_STYLE`/`ADD_CLASS`/`REMOVE_CLASS`/`DISPATCH_EVENT`）、`element`、`attributeName`、`attributeValue`、`styleName`、`styleValue`、`stylePriority`、`classNames`、`eventType`、`eventBubbles`、`eventCancelable` |
| `API_REQUEST` | `apiRequestId`、`apiName`、`apiConfig`（API 请求配置对象） |
| `SQL` | 同接口/SQL 配置字段（后端按 stepDetail 原样存取，导出/导入时会清理 `apiRequestId` 与 `apiConfig` 标识字段） |
| `SCRIPT` | `scriptContent` |

`element`、`dragElement`、`targetElement` 的步骤内结构为 `ElementDTO`：

| 字段 | 类型 | 说明 |
|---|---|---|
| `locator` | object | 库选元素（Element 结构快照）；`locatorSource=LIBRARY` 时生效 |
| `customLocator` | object | 自定义定位元素（Element 结构）；`locatorSource=CUSTOM` 时生效 |
| `locatorSource` | string | `LIBRARY` 库选 / `CUSTOM` 自定义；为空为历史数据，按「库选优先」 |

元素快照内常用字段：`id`、`elementName`、`locatorType`、`locatorValue`、`locatorChain`（`{type,value,score?}[]`）、`projectId`、`description`。

### 元素实体 Element 与元素视图对象 ElementVO

`Element` 用于元素详情、查询列表、分页记录；`ElementVO` 用于目录树与排序接口（字段为 `Element` 子集 + `children`）。

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `id` | number | 元素/目录 ID；虚拟根目录为 `0` |
| `parentId` | number | 父目录 ID；顶层为 `0` |
| `elementName` | string | 元素/目录名称；虚拟根为 `根目录` |
| `elementType` | string | `FOLDER` 目录 / `ELEMENT` 元素 |
| `locatorType` | string/null | 主定位类型，取值见 `ElementLocatorType`；目录可为空 |
| `locatorValue` | string/null | 主定位值 |
| `locatorChain` | array/null | 定位候选链 `[{ type, value, score? }]`，第一项为主定位；`ElementVO` 无此字段 |
| `sort` | number | 同级排序值 |
| `description` | string/null | 描述 |
| `projectId` | string | 所属项目 ID |
| `createdAt` | string | `yyyy-MM-dd HH:mm:ss`（GMT+8） |
| `updatedAt` | string | `yyyy-MM-dd HH:mm:ss`（GMT+8） |
| `createUserId` | string/null | 创建人 ID |
| `updateUserId` | string/null | 更新人 ID |
| `isShared` | number/null | 是否共享元素：`1` 共享 / `0` 私有（当前查询不按该字段过滤） |
| `isDeleted` | number | 逻辑删除标记：`0` 未删除 / `1` 已删除 |
| `deletedAt` | string/null | 删除时间 `yyyy-MM-dd HH:mm:ss` |
| `children` | ElementVO[] | 仅 `ElementVO` 有，目录树子节点 |

### 元素定位类型与角色

- `ElementLocatorType`：`XPATH`、`TEXT`、`TEXT_CONTAINS`、`PLACEHOLDER`、`ROLE`、`TEST_ID`、`LABEL`、`TITLE`、`ALT`、`CSS`。
- `ROLE` 定位的 `locatorValue` 可使用角色（大小写不敏感）：`button`、`textbox`、`link`、`checkbox`、`radio`、`heading`、`combobox`、`searchbox`、`menuitem`、`option`、`img`、`listitem`、`table`、`row`、`cell`、`dialog`、`alert`、`progressbar`、`slider` 等。
- `LocatorCandidate`：`type`（string，定位类型名）、`value`（string，定位值）、`score`（number，可选，录制候选置信度）。

### 元素查询条件 ElementQueryDTO

`pageElementList`、`getElementList` 请求体字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `pageNum` | number | 页码，仅分页接口使用；建议显式传入正整数 |
| `pageSize` | number | 每页条数，仅分页接口使用；不传或 ≤0 默认 `10`，上限 `200` |
| `parentId` | number | 父目录 ID，精确匹配 |
| `elementName` | string | 元素名称，模糊匹配（like） |
| `elementType` | string | 精确匹配 `FOLDER` / `ELEMENT`（严格枚举名） |
| `locatorType` | string | 精确匹配定位类型枚举名 |
| `description` | string | 当前后端未参与过滤 |
| `projectId` | string | 所属项目 ID，精确匹配；建议必传 |
| `isShared` | number | 当前后端未参与过滤 |

分页响应 `data` 为 MyBatis-Plus `Page` 结构，常用字段：`records`（Element[]）、`total`（number）、`size`（number）、`current`（number）、`pages`（number）。

### 场景导出/导入数据结构

`exportScenes` 响应的 `data`（`SceneBatchExportDTO`）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `version` | string | 固定 `1.0` |
| `exportType` | string | 固定 `scene-batch` |
| `exportedAt` | string | 导出时间，本地 ISO-8601 字符串 |
| `scenes` | array | `SceneExportDTO[]` |

`SceneExportDTO`：

| 字段 | 类型 | 说明 |
|---|---|---|
| `version` | string | 固定 `1.0` |
| `exportType` | string | 固定 `scene` |
| `exportedAt` | string | 导出时间 |
| `meta` | object | `SceneExportMeta`：`name`、`description`、`sceneCategory`、`sceneSetting`（JSON 字符串，已清洗环境字段） |
| `steps` | array | `StepExportDTO[]` |

`StepExportDTO`：`id`（原步骤 ID，仅用于导入时重建父子映射）、`stepType`、`stepName`、`description`、`parentId`、`orderIndex`、`isDisable`、`stepDetail`。

`importScenesJson` 请求体（`SceneBatchImportDTO`）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sceneDataList` | array | 是 | `SceneExportDTO[]`，非空 |
| `projectId` | string | 是 | 目标项目 ID，非空 |
| `parentId` | number | 否 | 导入到哪个目录下，默认 `0`（根目录） |
| `sceneCategory` | string | 否 | 目标分类；优先于导出 `meta.sceneCategory`，仅 `API` 保留，其余归一为 `UI` |
| `syncElementsToLibrary` | boolean | 否 | `true` 时同步步骤内元素到元素库并重映射引用 |
| `elementParentId` | number | 否 | 元素库目标目录 ID；缺省按场景所属目录同名目录，无则自动创建 |
| `importBatchId` | string | 否 | 幂等批次 ID，重复提交返回 `true` 且不重复导入 |

`importScene` 请求体为 Map：`scene` 对象字段 `name`、`description`、`parentId`、`projectId` 必填，可选 `importBatchId`、`syncElementsToLibrary`、`elementParentId`；`stepList` 为 `TestStep[]`，步骤 ID 会被清空后挂到新场景。

### 录制相关结构

录制文件 `RecordFileDTO`（`record/import` 上传文件内容）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `version` | string | 支持 `1.0`、`1.1` |
| `generator` | string | 录制器标识 |
| `recordedAt` | string | 录制时间，ISO-8601 |
| `startUrl` | string | 起始地址 |
| `skipped` | object | 录制侧跳过统计 |
| `events` | array | 录制事件数组，1 至 500 条 |

`events[]` 字段：`seq`（排序号）、`action`（见支持动作）、`url`、`from`、`element`（`{elementName, candidates:[{locatorType, locatorValue, score}]}`）、`value`、`valueText`、`key`、`isPassword`、`switchIframeType`、`iframeName`、`iframeId`、`iframeIndex`、`closePageMode`、`customIndex`、`frameUrl`。支持动作：`OPEN_URL`、`CLICK`、`DBLCLICK`、`RIGHT_CLICK`、`INPUT`、`SELECT`、`KEY_PRESS`、`NAVIGATE`、`IFRAME_ENTER`、`IFRAME_EXIT`、`CLOSE_PAGE`。

录制草稿 `RecordStepDraftVO`：`stepType`（string）、`stepName`（string）、`stepDetail`（object，含 `recorded: true`）、`isPassword`（boolean，仅预览打码）。

`record/import` 响应 `data`（`RecordImportResultVO`）：`steps`（RecordStepDraftVO[]）、`warnings`（string[]）、`skipped`（object，键含 `iframeEvents`、`navigateEvents`）。

`record/save` 请求体（`RecordSaveDTO`）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | string | 是 | 项目 ID，非空 |
| `steps` | array | 是 | 确认后的 `RecordStepDraftVO[]`，非空 |
| `sceneId` | number | 否 | 传入表示继续录制，追加到该已有场景；不传表示新建场景 |
| `name` | string | 新建时是 | 新建场景名称；追加模式忽略 |
| `parentId` | number | 否 | 新建场景的目标目录，默认 `0` |
| `description` | string | 否 | 新建场景描述 |
| `batchId` | string | 否 | 客户端 UUID 幂等键；重复提交返回首次生成的 `sceneId` |
| `syncElementsToLibrary` | boolean | 否 | 是否同步步骤内元素到元素库 |
| `elementParentId` | number | 否 | 元素库目标目录 ID；缺省按场景所属目录同名目录 |

## 场景管理接口

### 查询场景/目录树

- **接口信息**：`GET /api/scene/allSceneList`；权限 `auto:scene:view`；响应 `application/json`。
- **接口用途**：获取指定项目、指定场景分类下的完整目录与场景树，供场景列表页左侧树/主树展示。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | number | 是 | 项目 ID，纯数字 |
| `sceneCategory` | string | 否 | 分类过滤：`UI` / `API` / `MIXED`；不传统一返回全部分类 |

- **请求示例**：

```http
GET /api/scene/allSceneList?projectId=12&sceneCategory=UI
```

- **响应说明**：`data` 为 `SceneVO[]`，数组仅含一个虚拟根节点（`id=0`、`name=根目录`），`children` 下为目录/场景树；场景节点不再展开子节点。完整字段见「场景视图对象 SceneVO」。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 0,
      "projectId": null,
      "parentId": null,
      "name": "根目录",
      "description": null,
      "sort": 0,
      "sceneType": "FOLDER",
      "sceneSetting": null,
      "sceneCategory": null,
      "children": [
        {
          "id": 21,
          "projectId": "12",
          "parentId": 0,
          "name": "登录模块",
          "description": null,
          "sort": 1,
          "sceneType": "FOLDER",
          "sceneSetting": null,
          "sceneCategory": "UI",
          "children": [
            {
              "id": 35,
              "projectId": "12",
              "parentId": 21,
              "name": "账号密码登录",
              "description": "验证正常登录流程",
              "sort": 1,
              "sceneType": "SCENE",
              "sceneSetting": "{\"sceneBrowserConfig\":{\"browserType\":\"CHROME\",\"runningType\":\"HEADLESS\",\"windowSize\":\"2560x1440\",\"deviceType\":\"PC\",\"windowMode\":\"CUSTOMSIZE\"},\"setting\":{\"isSetting\":1,\"preExecuteWaitingTime\":0,\"waitingTimeAfterExecution\":0,\"timeout\":15,\"pauseTimeout\":30,\"errorHandlingStrategy\":\"STOP\",\"screenshotConfiguration\":\"SCREENSHOT\",\"pageInformation\":\"\"}}",
              "sceneCategory": "UI",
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
| 缺少 `projectId`（Spring 参数绑定失败或为空） | 参数缺失时 `code=500`，`msg` 为参数绑定异常信息；业务层校验文案为「缺少项目id」 |

- **业务限制**：返回顺序：根节点 `children` 按 `sort` 升序；递归在 `SCENE` 节点停止；虚拟根 `projectId`/`sceneSetting` 等字段未赋值，前端不要依赖。

### 查询目录树

- **接口信息**：`GET /api/scene/folderList`；权限 `auto:scene:view`；响应 `application/json`。
- **接口用途**：只返回目录（`sceneType=FOLDER`）树，供选择目标目录、移动场景等场景使用。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | string | 是 | 项目 ID，非空 |
| `sceneCategory` | string | 否 | 分类过滤 |

- **请求示例**：

```http
GET /api/scene/folderList?projectId=12&sceneCategory=UI
```

- **响应说明**：`data` 为 `SceneVO[]`，仅一个虚拟根节点（`id=0`、`name=根目录`、`sceneType=FOLDER`），`children` 为目录树；只含 `FOLDER` 节点。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 0,
      "name": "根目录",
      "sort": 0,
      "sceneType": "FOLDER",
      "children": [
        {
          "id": 21,
          "projectId": "12",
          "parentId": 0,
          "name": "登录模块",
          "sort": 1,
          "sceneType": "FOLDER",
          "sceneCategory": "UI",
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
| `projectId` 为空或空字符串 | `code=500`，`msg` 为「缺少项目id」 |

- **业务限制**：只返回目录，不返回场景节点；顶层目录未显式排序，前端如需严格顺序可按 `sort` 二次排序。

### 添加场景/目录

- **接口信息**：`POST /api/scene/addScene`；权限 `auto:scene:create`；请求/响应 `application/json`。
- **接口用途**：在指定项目、指定父目录下新建场景或目录。
- **请求参数**（Body，`Scene`）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | string | 是 | 所属项目 ID |
| `parentId` | number | 是 | 父目录 ID，顶层传 `0` |
| `name` | string | 是 | 名称 |
| `sceneType` | string | 是 | `SCENE` / `FOLDER` |
| `sceneCategory` | string | 否 | 分类：`UI` / `API` / `MIXED`；`FOLDER` 未传时默认 `UI` |
| `description` | string | 否 | 描述 |
| `sort` | number | 否 | 后端会覆盖为同父级数量 +1 |
| `sceneSetting` | string | 否 | 后端会覆盖为默认配置 JSON 字符串，不能通过本接口保存自定义配置 |

- **请求示例**：

```json
{
  "projectId": "12",
  "parentId": 21,
  "name": "账号密码登录",
  "sceneType": "SCENE",
  "sceneCategory": "UI",
  "description": "验证正常登录流程"
}
```

- **响应说明**：`data` 为 `boolean`，`true` 表示插入成功。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少场景信息」 |
| `sceneType` 非法（非 `SCENE` / `FOLDER`） | `code=500`，`msg` 为枚举解析异常信息 |
| `parentId`/`projectId` 缺失导致查询异常 | `code=500`，可能为框架异常文案 |

- **业务限制**：`sort` 按同 `parentId`（若传了 `sceneCategory` 则同时按分类）的现有记录数 +1 计算；新建场景会发布项目统计更新事件；新场景默认配置由后端生成，保存后如需修改请调用 `updateSceneSetting`。

### 更新场景/目录

- **接口信息**：`POST /api/scene/updateScene`；权限 `auto:scene:update`；请求/响应 `application/json`。
- **接口用途**：更新场景/目录的名称、描述、父目录、排序、配置等字段（按 ID 更新）。
- **请求参数**（Body，`Scene`）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `id` | number | 是 | 场景/目录 ID |
| `name` | string | 否 | 新名称 |
| `description` | string | 否 | 新描述 |
| `parentId` | number | 否 | 新父目录 ID（移动节点） |
| `sort` | number | 否 | 新排序值 |
| `sceneSetting` | string | 否 | 配置 JSON 字符串（不加 `@TableField(updateStrategy)`，传空字符串会更新为空串，建议用专门的 `updateSceneSetting`） |
| `sceneCategory` | string | 否 | 分类 |

- **请求示例**：

```json
{
  "id": 35,
  "name": "账号密码登录（主流程）",
  "description": "验证正常登录与异常提示"
}
```

- **响应说明**：`data` 为 `boolean`，`true` 表示至少更新一行。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少场景信息」 |
| ID 不存在 | `code=200`，`data=false`（更新 0 行） |

- **业务限制**：内部直接 `updateById`，未校验项目归属；移动场景到新目录后不会自动重排原/新父级下其它节点排序，前端如调整父级请同时调用 `updateSceneSort`。

### 删除场景/目录

- **接口信息**：`GET /api/scene/deleteFolderOrScene`；权限 `auto:scene:delete`；响应 `application/json`。
- **接口用途**：删除目录或场景；目录会递归删除全部子目录与场景，场景会物理删除其步骤记录并逻辑删除场景本身。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sceneId` | number | 是 | 场景/目录 ID |

- **请求示例**：

```http
GET /api/scene/deleteFolderOrScene?sceneId=35
```

- **响应说明**：`data` 为 `boolean`，固定 `true`（对象不存在也返回 `true`）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `sceneId` 为空 | `code=500`，`msg` 为「缺少场景id」 |
| `sceneId` 非数字 | `code=500`，参数绑定异常文案 |

- **业务限制**：递归删除范围通过数据库递归查询确定；被删节点同父级后续节点的排序会前移；操作不校验项目归属，前端确保 ID 属于当前项目；删除后不可通过接口恢复。

### 复制场景

- **接口信息**：`GET /api/scene/copyScene`；权限 `auto:scene:create`；响应 `application/json`。
- **接口用途**：复制一个场景及其全部步骤，生成新场景。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sceneId` | number | 是 | 源场景 ID |

- **请求示例**：

```http
GET /api/scene/copyScene?sceneId=35
```

- **响应说明**：`data` 为 `boolean`，`true` 表示复制成功；新场景 ID 需重新查询列表获得。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `sceneId` 为空 | `code=500`，`msg` 为「缺少场景id」 |
| 源场景不存在 | `code=500`，`msg` 为「场景不存在」 |
| 插入新场景或步骤失败 | `code=500`，`msg` 为「场景复制失败」 |

- **业务限制**：新场景名称为原名称加「副本」，排在同父级末尾；步骤复制保持层级关系（`parentId` 重映射），步骤 ID 重新生成；步骤的 `stepDetail` 原样复制；会发布项目统计更新事件。

### 查询场景详情

- **接口信息**：`GET /api/scene/getSceneById`；权限 `auto:scene:view`；响应 `application/json`。
- **接口用途**：按场景 ID 查询场景实体详情（含 `sceneSetting` 字符串等字段）。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sceneId` | number | 是 | 场景 ID |

- **请求示例**：

```http
GET /api/scene/getSceneById?sceneId=35
```

- **响应说明**：`data` 为 `Scene` 对象，字段见「场景视图对象 SceneVO 与场景实体 Scene」。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": {
    "id": 35,
    "projectId": "12",
    "parentId": 21,
    "name": "账号密码登录",
    "description": "验证正常登录流程",
    "sort": 1,
    "sceneType": "SCENE",
    "sceneSetting": "{\"sceneBrowserConfig\":{\"browserType\":\"CHROME\",\"runningType\":\"HEADLESS\",\"windowSize\":\"2560x1440\",\"deviceType\":\"PC\",\"windowMode\":\"CUSTOMSIZE\"}}",
    "sceneCategory": "UI",
    "createAt": "2026-12-17T02:30:00.000Z",
    "createUserId": "7",
    "updateUserId": "7",
    "isDeleted": 0,
    "deletedAt": null
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `sceneId` 缺失或非数字 | `code=500`，参数绑定异常文案 |
| 场景不存在或已逻辑删除 | `code=200`，`data=null` |

- **业务限制**：不做项目归属校验；`sceneSetting` 为 JSON 字符串，前端使用前需解析。

### 按 ID 列表查询场景

- **接口信息**：`POST /api/scene/getSceneListByIds`；权限 `auto:scene:view`；请求/响应 `application/json`。
- **接口用途**：按给定场景 ID 数组批量查询场景实体，按请求顺序返回。
- **请求参数**（Body）：`number[]`，场景 ID 数组。

- **请求示例**：

```json
[35, 36]
```

- **响应说明**：`data` 为 `Scene[]`；仅返回存在且未删除的记录，按请求数组顺序排列；空数组或全不存在返回 `[]`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 35,
      "projectId": "12",
      "parentId": 21,
      "name": "账号密码登录",
      "sort": 1,
      "sceneType": "SCENE",
      "sceneCategory": "UI",
      "sceneSetting": "{}"
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体非数组或元素类型非法 | `code=500`，JSON 解析异常文案 |

- **业务限制**：不校验项目归属；不存在的 ID 直接忽略，不报错。

### 更新场景排序

- **接口信息**：`POST /api/scene/updateSceneSort`；权限 `auto:scene:update`；请求/响应 `application/json`。
- **接口用途**：拖拽排序后保存场景/目录树的新顺序。
- **请求参数**（Body，`SceneVO[]` 树）：每个节点至少携带 `id`、`sort`，可带 `parentId`；子节点放 `children`。
- **请求示例**：

```json
[
  {
    "id": 35,
    "parentId": 21,
    "sort": 1,
    "children": []
  },
  {
    "id": 36,
    "parentId": 21,
    "sort": 2,
    "children": []
  }
]
```

- **响应说明**：`data` 为 `boolean`；空数组返回 `true`；有节点时按批量更新结果汇总返回。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体非数组 | `code=500`，参数解析异常文案 |

- **业务限制**：后端递归打平整棵树后逐节点 `updateById`，非树形/漏传子节点会导致漏更新；请传完整层级树而不是仅当前拖动的两个节点。

### 更新场景配置

- **接口信息**：`POST /api/scene/updateSceneSetting`；权限 `auto:scene:update`；请求/响应 `application/json`。
- **接口用途**：更新场景运行配置（浏览器类型、运行模式、超时、截图、错误策略等）。
- **请求参数**（Body，`Map`）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sceneId` | number/string | 是 | 场景 ID |
| `sceneSetting` | string | 是 | 完整配置 JSON 字符串，结构见「场景配置 SceneSetting」 |

- **请求示例**：

```json
{
  "sceneId": 35,
  "sceneSetting": "{\"sceneBrowserConfig\":{\"browserType\":\"EDGE\",\"runningType\":\"NORMAL\",\"windowSize\":\"1920x1080\",\"deviceType\":\"PC\",\"windowMode\":\"CUSTOMSIZE\"},\"setting\":{\"isSetting\":1,\"preExecuteWaitingTime\":0,\"waitingTimeAfterExecution\":1,\"timeout\":15,\"pauseTimeout\":30,\"errorHandlingStrategy\":\"STOP\",\"screenshotConfiguration\":\"SCREENSHOT_EXCEPTION\",\"pageInformation\":\"\"}}"
}
```

- **响应说明**：`data` 为 `boolean`；请求体为空 map 返回 `true`；`sceneSetting` 为空字符串/缺失时逻辑异常或返回 `true`（见业务限制）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `sceneId` 缺失导致空指针 | `code=500`，`msg` 可能为框架空指针异常信息 |
| 场景不存在 | `code=500`，`msg` 为「场景不存在」 |

- **业务限制**：后端仅整体替换 `sceneSetting` 字符串，不校验内部 JSON 合法性，请前端保证传入完整、合法配置；请求体缺少 `sceneSetting` 键时后端 `.toString()` 会空指针返回 500；`sceneSetting` 为空字符串时直接返回 `true` 不更新；不校验项目归属。

### 导入录制产物场景

- **接口信息**：`POST /api/scene/importScene`；权限 `auto:scene:create`；请求/响应 `application/json`。
- **接口用途**：接收录制插件/外部工具产出的场景与步骤数据，创建 UI 场景并导入步骤（支持幂等与元素同步）。
- **请求参数**（Body，Map）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `scene` | object | 是 | 场景信息：`name`、`description`、`parentId`、`projectId` 必填；可选 `importBatchId`、`syncElementsToLibrary`、`elementParentId` |
| `stepList` | array | 否 | `TestStep[]` 步骤列表；步骤 ID 会被置空 |

- **请求示例**：

```json
{
  "scene": {
    "name": "录制场景",
    "description": "插件录制导入",
    "parentId": 0,
    "projectId": "12",
    "importBatchId": "4d2c8e1a-6f0b-4f7e-9c1a-2b3d4e5f6a7b",
    "syncElementsToLibrary": true
  },
  "stepList": [
    {
      "stepType": "OPEN_PAGE",
      "stepName": "打开页面",
      "parentId": 0,
      "orderIndex": 1,
      "isDisable": 0,
      "projectId": "12",
      "scenarioId": "0",
      "stepDetail": {
        "stepType": "OPEN_PAGE",
        "stepName": "打开页面",
        "url": "https://example.com/login",
        "recover": 1,
        "setting": {
          "isSetting": 0,
          "preExecuteWaitingTime": 0,
          "waitingTimeAfterExecution": 0,
          "timeout": 0,
          "pauseTimeout": 0,
          "errorHandlingStrategy": "IGNORE",
          "screenshotConfiguration": "NOT_SCREENSHOT",
          "pageInformation": ""
        },
        "recorded": true
      }
    }
  ]
}
```

- **响应说明**：`data` 为 `boolean`，`true` 表示导入成功或幂等命中已有批次。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少场景信息」 |
| `scene` 缺失或必填字段缺失 | `code=500`，通常为空指针/类型转换异常文案 |
| 场景插入失败 | `code=500`，`msg` 为「添加场景失败」 |

- **业务限制**：固定创建 `sceneType=SCENE`、`sceneCategory=UI` 的场景并写入默认配置；`importBatchId` 在 `CRX_IMPORT` 入口下幂等，重复提交返回 `true`；`sort` 按请求 `parentId` 下现有场景数量 +1（查询未带项目/分类条件）；步骤统一清空 ID 后挂到新场景；传入 `syncElementsToLibrary=true` 时对 `stepDetail` 中 `element`/`dragElement`/`targetElement` 做元素库同步并重映射。

### 批量导出场景 JSON

- **接口信息**：`POST /api/scene/exportScenes`；权限 `auto:scene:view`；请求/响应 `application/json`。
- **接口用途**：把选中的场景及其步骤导出为可跨环境迁移的 JSON 包。
- **请求参数**（Body）：`number[]`，待导出场景 ID 数组，非空。
- **请求示例**：

```json
[35, 36]
```

- **响应说明**：`data` 为 `SceneBatchExportDTO`，结构见「场景导出/导入数据结构」；导出内容已做环境字段与元素引用清洗。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": {
    "version": "1.0",
    "exportType": "scene-batch",
    "exportedAt": "2026-12-17T10:30:00",
    "scenes": [
      {
        "version": "1.0",
        "exportType": "scene",
        "exportedAt": "2026-12-17T10:30:00",
        "meta": {
          "name": "账号密码登录",
          "description": "验证正常登录流程",
          "sceneCategory": "UI",
          "sceneSetting": "{\"sceneBrowserConfig\":{\"browserType\":\"CHROME\",\"runningType\":\"HEADLESS\",\"windowSize\":\"2560x1440\",\"deviceType\":\"PC\",\"windowMode\":\"CUSTOMSIZE\"}}"
        },
        "steps": [
          {
            "id": 101,
            "stepType": "OPEN_PAGE",
            "stepName": "打开页面",
            "description": null,
            "parentId": 0,
            "orderIndex": 1,
            "isDisable": 0,
            "stepDetail": {
              "stepType": "OPEN_PAGE",
              "stepName": "打开页面",
              "url": "https://example.com/login",
              "recover": 1
            }
          }
        ]
      }
    ]
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `sceneIds` 为 `null` 或空数组 | `code=500`，`msg` 为「缺少场景ID」 |
| 某个场景不存在 | `code=500`，`msg` 为「场景不存在」 |

- **业务限制**：按传入 ID 顺序逐个导出；单个场景不存在会使整个导出失败；导出文件可按现状直接回传给 `importScenesJson`；步骤内库元素引用导出为元素摘要并保留原 `id` 仅作参考，导入时会剔除该 `id`/`projectId`。

### 批量导入场景 JSON

- **接口信息**：`POST /api/scene/importScenesJson`；权限 `auto:scene:create`；请求/响应 `application/json`。
- **接口用途**：从 MokaTest 场景导出 JSON 批量导入场景与步骤到当前项目指定目录，可选同步元素到元素库。
- **请求参数**（Body，`SceneBatchImportDTO`）：字段见「场景导出/导入数据结构」中的 `SceneBatchImportDTO` 表。

- **请求示例**：

```json
{
  "parentId": 21,
  "projectId": "12",
  "sceneCategory": "UI",
  "syncElementsToLibrary": true,
  "importBatchId": "8c1f0e2d-3b4a-4c5d-9e6f-7a8b9c0d1e2f",
  "sceneDataList": [
    {
      "version": "1.0",
      "exportType": "scene",
      "meta": {
        "name": "账号密码登录",
        "description": "验证正常登录流程",
        "sceneCategory": "UI",
        "sceneSetting": "{}"
      },
      "steps": [
        {
          "id": 101,
          "stepType": "CLICK",
          "stepName": "点击登录按钮",
          "parentId": 0,
          "orderIndex": 1,
          "isDisable": 0,
          "stepDetail": {
            "stepType": "CLICK",
            "stepName": "点击登录按钮",
            "clickType": "SINGLE_CLICK",
            "element": {
              "locator": {
                "id": 501,
                "elementName": "登录按钮",
                "locatorType": "XPATH",
                "locatorValue": "//button[text()='登录']"
              },
              "customLocator": {},
              "locatorSource": "LIBRARY"
            }
          }
        }
      ]
    }
  ]
}
```

- **响应说明**：`data` 为 `boolean`，`true` 表示导入成功或幂等命中。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `sceneDataList` 为 `null` 或空数组 | `code=500`，`msg` 为「缺少场景数据」 |
| `projectId` 为空 | `code=500`，`msg` 为「缺少项目ID」 |
| 某个场景缺少 `meta` | `code=500`，`msg` 为「缺少场景元数据」 |

- **业务限制**：`importBatchId` 在 `SCENE_IMPORT` 入口下幂等；场景按数组顺序追加到 `parentId` 目录末尾（`sort` 从该目录现有数量 +1 递增）；分类优先级 `sceneCategory` 请求值 > `meta.sceneCategory` > `UI`，且仅 `API` 保留其余归一 `UI`；步骤原 `id` 不落库，仅用于重建 `parentId` 映射；元素引用导入时剔除来源 `locator.id` 与 `projectId`，开启同步时按「同名 + 同主定位」复用或新建元素并回填真实库元素 ID；导入成功后发布项目统计更新事件。

### 调试场景（占位）

- **接口信息**：`POST /api/scene/debugScene`；权限 `auto:scene:execute`；请求/响应 `application/json`。
- **接口用途**：后端当前为占位实现（`SceneServiceImpl.debugScene` 校验参数后直接 `return null`），不会启动调试，也不返回调试会话信息。
- **请求参数**（Body）：直接传场景 ID 数字（`@RequestBody Integer`），不是 `{ "sceneId": ... }` 对象。
- **请求示例**：

```json
35
```

- **响应说明**：`data` 当前恒为 `null`；`code=200` 仅表示请求到达后端，不代表场景开始执行。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": null
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少场景id」 |

- **业务限制**：当前不可用于前端调试功能；场景调试请使用现有调试/执行模块接口（不在本文范围）。在「待确认事项」确认前前端不要接入本端点。

## 步骤管理接口

### 查询场景步骤树

- **接口信息**：`GET /api/step/stepList`；权限 `auto:step:view`；响应 `application/json`。
- **接口用途**：获取场景下的步骤树，用于场景编辑页步骤列表展示与编辑。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sceneId` | number | 是 | 场景 ID |

- **请求示例**：

```http
GET /api/step/stepList?sceneId=35
```

- **响应说明**：`data` 为 `StepVO[]` 树；顶层为 `parentId=0` 的步骤，子步骤在 `children`，同级按 `orderIndex` 升序；无步骤返回 `[]`；每个节点包含 `stepDetail`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 101,
      "stepType": "OPEN_PAGE",
      "stepName": "打开登录页",
      "description": null,
      "parentId": 0,
      "orderIndex": 1,
      "projectId": "12",
      "scenarioId": "35",
      "isDisable": 0,
      "stepDetail": {
        "stepType": "OPEN_PAGE",
        "stepName": "打开登录页",
        "url": "https://example.com/login",
        "recover": 1
      },
      "children": [
        {
          "id": 102,
          "stepType": "CLICK",
          "stepName": "点击登录按钮",
          "parentId": 101,
          "orderIndex": 1,
          "projectId": "12",
          "scenarioId": "35",
          "isDisable": 0,
          "stepDetail": {
            "stepType": "CLICK",
            "stepName": "点击登录按钮",
            "clickType": "SINGLE_CLICK"
          },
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
| `sceneId` 缺失 | `code=500`，`msg` 为「缺少场景id」 |
| 场景不存在或已删除 | `code=500`，`msg` 为「场景不存在」 |

- **业务限制**：只查询 `scenario_id = sceneId` 的记录；顶层步骤按 `parentId == 0` 判断；如果历史数据 `parentId` 为 `null` 可能触发空指针返回 500。

### 查询步骤详情

- **接口信息**：`GET /api/step/stepDetail`；权限 `auto:step:view`；响应 `application/json`。
- **接口用途**：按步骤 ID 查询单条步骤完整实体（含 `stepDetail`）。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `stepId` | number | 是 | 步骤 ID |

- **请求示例**：

```http
GET /api/step/stepDetail?stepId=101
```

- **响应说明**：`data` 为 `TestStep` 对象（不是数组）；字段见「步骤视图对象 StepVO 与步骤实体 TestStep」。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": {
    "id": 101,
    "stepType": "OPEN_PAGE",
    "stepName": "打开登录页",
    "description": null,
    "parentId": 0,
    "orderIndex": 1,
    "projectId": "12",
    "scenarioId": "35",
    "isDisable": 0,
    "stepDetail": {
      "stepType": "OPEN_PAGE",
      "stepName": "打开登录页",
      "url": "https://example.com/login",
      "recover": 1
    },
    "createdAt": "2026-12-17T02:30:00.000Z",
    "updatedAt": "2026-12-17T02:30:00.000Z",
    "createUserId": "7",
    "updateUserId": "7"
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `stepId` 缺失 | `code=500`，`msg` 为「缺少步骤id」 |
| 步骤不存在或已删除 | `code=500`，`msg` 为「步骤不存在」 |

- **业务限制**：现有前端 `getStepDetail` 的泛型写作 `TestStep[]`，实际返回是单个对象，前端需按对象解析（或修正类型定义）。不校验项目归属。

### 添加步骤

- **接口信息**：`POST /api/step/addStep`；权限 `auto:step:create`；请求/响应 `application/json`。
- **接口用途**：在场景末尾（或指定父步骤末尾）新增一个步骤。
- **请求参数**（Body，`TestStep`）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `scenarioId` | string | 是 | 所属场景 ID（传字符串形式数字） |
| `parentId` | number | 是 | 父步骤 ID，顶层传 `0` |
| `stepType` | string | 是 | 步骤类型枚举名 |
| `stepName` | string | 是 | 步骤名称 |
| `projectId` | string | 是 | 项目 ID |
| `stepDetail` | object | 是 | 步骤详情对象 |
| `isDisable` | number | 否 | 默认按数据库默认值，建议显式传 `0` |
| `description` | string | 否 | 描述 |
| `orderIndex` | number | 否 | 后端会按同场景同父级数量 +1 覆盖 |

- **请求示例**：

```json
{
  "scenarioId": "35",
  "parentId": 0,
  "stepType": "CLICK",
  "stepName": "点击登录按钮",
  "projectId": "12",
  "isDisable": 0,
  "stepDetail": {
    "stepType": "CLICK",
    "stepName": "点击登录按钮",
    "clickType": "SINGLE_CLICK",
    "element": {
      "locator": {
        "id": 501,
        "elementName": "登录按钮",
        "locatorType": "XPATH",
        "locatorValue": "//button[text()='登录']"
      },
      "customLocator": {},
      "locatorSource": "LIBRARY"
    }
  }
}
```

- **响应说明**：`data` 为 `boolean`，`true` 表示插入成功；新步骤 ID 需重新通过 `stepList` 获取。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少步骤信息」 |
| 场景正在调试运行 | `code=500`，`msg` 为「场景正在调试运行中，请先暂停后再修改步骤」 |

- **业务限制**：创建人/更新人当前后端固定写 `"1"`（历史 TODO），不取登录用户；`orderIndex` 按同场景 + 同父步骤现有记录数 +1；`scenarioId` 为空时调试锁跳过；无项目归属校验。

### 添加相邻步骤

- **接口信息**：`POST /api/step/addAdjacentStep`；权限 `auto:step:create`；请求/响应 `application/json`。
- **接口用途**：在目标步骤后紧邻插入同级的步骤，或把新步骤插入为目标步骤的子步骤。
- **请求参数**（Body，`AddAdjacentStepDTO`）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `targetStepId` | string | 是 | 目标步骤 ID，非空字符串 |
| `addStep` | TestStep | 是 | 待插入步骤对象，字段同 `addStep`，需含 `scenarioId`、`projectId`、`parentId`（非子步骤时使用）、`stepType`、`stepName`、`stepDetail` |
| `isChildren` | boolean | 是 | `true` 作为目标步骤的子步骤插入；`false`/`null` 在目标步骤后插入同级步骤 |

- **请求示例**：

```json
{
  "targetStepId": "101",
  "isChildren": false,
  "addStep": {
    "scenarioId": "35",
    "projectId": "12",
    "parentId": 0,
    "stepType": "CLICK",
    "stepName": "点击登录按钮",
    "isDisable": 0,
    "stepDetail": {
      "stepType": "CLICK",
      "stepName": "点击登录按钮",
      "clickType": "SINGLE_CLICK"
    }
  }
}
```

- **响应说明**：`data` 为 `boolean`，`true` 表示插入成功。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `targetStepId` 为空或 `addStep` 为 `null` | `code=500`，`msg` 为「缺少步骤信息」 |
| 目标步骤不存在 | `code=500`，`msg` 为「目标步骤不存在，ID: {targetStepId}」 |
| 场景正在调试运行 | `code=500`，`msg` 为「场景正在调试运行中，请先暂停后再修改步骤」 |

- **业务限制**：非子步骤插入时把同 `parentId` + `scenarioId` + `projectId` 中 `orderIndex` 大于目标步骤的步骤统一 +1；子步骤插入时后端将 `addStep.parentId` 强制改为 `targetStepId` 并追加到子列表末尾；创建/更新人固定 `"1"`。

### 查询场景步骤平铺列表

- **接口信息**：`GET /api/step/getStepBySceneId`；权限 `auto:step:view`；响应 `application/json`。
- **接口用途**：获取场景下所有步骤的平铺数组（按 `orderIndex` 排序），用于执行序展示或导出前的轻量读取。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `sceneId` | number | 是 | 场景 ID |

- **请求示例**：

```http
GET /api/step/getStepBySceneId?sceneId=35
```

- **响应说明**：`data` 为 `TestStep[]`，按 `orderIndex` 升序（不按父子树嵌套）；无步骤返回 `[]`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 101,
      "stepType": "OPEN_PAGE",
      "stepName": "打开登录页",
      "parentId": 0,
      "orderIndex": 1,
      "projectId": "12",
      "scenarioId": "35",
      "isDisable": 0,
      "stepDetail": {
        "stepType": "OPEN_PAGE",
        "stepName": "打开登录页",
        "url": "https://example.com/login"
      }
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `sceneId` 缺失 | `code=500`，`msg` 为「缺少场景id」 |

- **业务限制**：不校验场景是否存在，只按 `scenario_id` 查询；只按 `orderIndex` 全局排序（子步骤与父步骤混排），需要层级结构请用 `stepList`。

### 更新步骤

- **接口信息**：`POST /api/step/updateStep`；权限 `auto:step:update`；请求/响应 `application/json`。
- **接口用途**：更新步骤字段（名称、类型、父步骤、排序、禁用状态、`stepDetail` 等），按 ID 更新。
- **请求参数**（Body，`TestStep`）：至少携带 `id`；其余按需携带，未传字段不会被覆盖（MyBatis-Plus 默认忽略 `null`）。
- **请求示例**：

```json
{
  "id": 101,
  "stepName": "打开登录页（主入口）",
  "stepType": "OPEN_PAGE",
  "description": "登录入口",
  "stepDetail": {
    "stepType": "OPEN_PAGE",
    "stepName": "打开登录页（主入口）",
    "url": "https://example.com/login",
    "recover": 1
  }
}
```

- **响应说明**：`data` 为 `boolean`，`true` 表示至少更新一行。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` 或缺少 `id` | `code=500`，`msg` 为「缺少必要参数」 |
| 步骤所属场景正在调试运行 | `code=500`，`msg` 为「场景正在调试运行中，请先暂停后再修改步骤」 |

- **业务限制**：调试锁优先取数据库现有步骤的 `scenarioId`，请求体可不传 `scenarioId`；`updateById` 部分更新，传 `null` 不会清空字段（需清空请传空字符串/空对象）；不校验项目归属。

### 删除步骤

- **接口信息**：`GET /api/step/deleteStep`；权限 `auto:step:delete`；响应 `application/json`。
- **接口用途**：删除指定步骤及其全部子步骤，并重排同级剩余步骤。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `stepId` | number | 是 | 步骤 ID |

- **请求示例**：

```http
GET /api/step/deleteStep?stepId=101
```

- **响应说明**：`data` 为 `boolean`，成功删除返回 `true`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `stepId` 缺失 | `code=500`，`msg` 为「缺少步骤id」 |
| 步骤不存在 | `code=500`，`msg` 为「步骤不存在，ID: {stepId}」 |
| 删除父步骤失败 | `code=500`，`msg` 为「删除父步骤失败，步骤ID: {stepId}」 |
| 场景正在调试运行 | `code=500`，`msg` 为「场景正在调试运行中，请先暂停后再修改步骤」 |

- **业务限制**：递归物理删除所有后代步骤；删除后对同 `parentId` + 同 `scenarioId` 剩余步骤按 `orderIndex` 重排为 1..n；不校验项目归属。

### 更新步骤排序

- **接口信息**：`POST /api/step/updateStepSort`；权限 `auto:step:update`；请求/响应 `application/json`。
- **接口用途**：拖拽调整步骤层级/顺序后批量保存整棵步骤树。
- **请求参数**（Body，`StepVO[]` 树）：节点至少携带 `id`、`scenarioId`、`parentId`、`orderIndex`，可带 `children`；建议传完整 `StepVO` 字段。
- **请求示例**：

```json
[
  {
    "id": 101,
    "scenarioId": "35",
    "parentId": 0,
    "orderIndex": 1,
    "children": [
      {
        "id": 102,
        "scenarioId": "35",
        "parentId": 101,
        "orderIndex": 1,
        "children": []
      }
    ]
  }
]
```

- **响应说明**：`data` 为 `boolean`，空数组返回 `true`；批量保存结果全部成功返回 `true`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体非数组 | `code=500`，JSON 解析异常文案 |
| 第一个节点所属场景正在调试运行 | `code=500`，`msg` 为「场景正在调试运行中，请先暂停后再修改步骤」 |

- **业务限制**：调试锁只检查数组第一个节点的 `scenarioId`，请确保传入步骤属于同一场景；后端打平整棵树后 `insertOrUpdate`，带 `id` 的更新、不带 `id` 的可能插入新记录，拖拽排序时请传现有步骤的完整树；不校验项目归属。

### 复制步骤

- **接口信息**：`GET /api/step/copyStep`；权限 `auto:step:create`；响应 `application/json`。
- **接口用途**：复制单个步骤为新步骤（同一父步骤下），并重排同级顺序。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `copyId` | number | 是 | 被复制步骤 ID |

- **请求示例**：

```http
GET /api/step/copyStep?copyId=101
```

- **响应说明**：`data` 为 `boolean`，`true` 表示复制成功；新步骤 ID 需重新查询步骤列表获得。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `copyId` 缺失 | `code=500`，`msg` 为「缺少步骤id」 |
| 步骤不存在 | `code=500`，`msg` 为「复制步骤不存在，ID: {copyId}」 |
| 场景正在调试运行 | `code=500`，`msg` 为「场景正在调试运行中，请先暂停后再修改步骤」 |

- **业务限制**：只复制当前步骤本身（含 `stepDetail`），不递归复制子步骤；副本保留原 `orderIndex` 参与同级重排；创建/更新时间等字段沿用原实体后由插入生成；不校验项目归属。

### 禁用/恢复步骤

- **接口信息**：`GET /api/step/disableStep`；权限 `auto:step:update`；响应 `application/json`。
- **接口用途**：切换单个步骤的禁用/启用状态，并递归联动其所有子步骤。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `testStepId` | number | 是 | 步骤 ID（注意参数名不是 `stepId`） |

- **请求示例**：

```http
GET /api/step/disableStep?testStepId=101
```

- **响应说明**：`data` 为 `boolean`，`true` 表示切换成功；当前值为 `1` 时恢复为 `0`，否则置为 `1`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 步骤不存在 | `code=500`，`msg` 为「步骤不存在，ID: {testStepId}」 |
| 场景正在调试运行 | `code=500`，`msg` 为「场景正在调试运行中，请先暂停后再修改步骤」 |

- **业务限制**：递归把当前步骤及全部后代步骤设为相同 `isDisable` 值；返回批量结果汇总。

### 批量启用步骤

- **接口信息**：`POST /api/step/batchEnableStep`；权限 `auto:step:update`；请求/响应 `application/json`。
- **接口用途**：批量将步骤设为启用（`isDisable=0`）。
- **请求参数**（Body）：`number[]`，步骤 ID 数组。
- **请求示例**：

```json
[101, 102]
```

- **响应说明**：`data` 为 `boolean`；空数组或 ID 都不存在返回 `true`；正常返回 `true`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少参数」 |
| 任一所属场景正在调试运行 | `code=500`，`msg` 为「场景正在调试运行中，请先暂停后再修改步骤」 |

- **业务限制**：只更新传入的步骤本身，不递归子步骤；不校验项目归属。

### 批量禁用步骤

- **接口信息**：`POST /api/step/batchDisableStep`；权限 `auto:step:update`；请求/响应 `application/json`。
- **接口用途**：批量将步骤设为禁用（`isDisable=1`）。
- **请求参数**（Body）：`number[]`，步骤 ID 数组。
- **请求示例**：

```json
[101, 102]
```

- **响应说明**：`data` 为 `boolean`；空数组或 ID 都不存在返回 `true`；正常返回 `true`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少参数」 |
| 任一所属场景正在调试运行 | `code=500`，`msg` 为「场景正在调试运行中，请先暂停后再修改步骤」 |

- **业务限制**：只更新传入的步骤本身，不递归子步骤；不校验项目归属。

### 批量删除步骤

- **接口信息**：`POST /api/step/batchDeleteStep`；权限 `auto:step:delete`；请求/响应 `application/json`。
- **接口用途**：批量删除指定步骤 ID，并重排各受影响父级下的同级步骤顺序。
- **请求参数**（Body）：`number[]`，待删除步骤 ID 数组。
- **请求示例**：

```json
[101, 102, 103]
```

- **响应说明**：`data` 为 `boolean`；空数组或 ID 都不存在返回 `true`；正常返回 `true`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少参数」 |
| 任一所属场景正在调试运行 | `code=500`，`msg` 为「场景正在调试运行中，请先暂停后再修改步骤」 |

- **业务限制**：本接口不会递归删除子步骤，前端需把待删除的子步骤 ID 一并传入，否则会留下孤儿步骤；重排查询使用第一项步骤的 `scenarioId`/`projectId`，批量删除请确保都在同一场景同一项目；不校验项目归属。

### 导入已有场景步骤

- **接口信息**：`POST /api/step/importExistSceneStep`；权限 `auto:step:create`；请求/响应 `application/json`。
- **接口用途**：把同项目其它场景的步骤或整个场景的步骤复制到目标场景末尾。
- **请求参数**（Body，`ImportExistSceneStepDTO`）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `targetSceneId` | number | 是 | 目标场景 ID |
| `sourceStepIds` | number[] | 否 | 精确导入的源步骤 ID 集合；非空时优先按步骤导入 |
| `sourceSceneIds` | number[] | 否 | 按整个源场景导入其全部步骤；仅当 `sourceStepIds` 为空时生效 |

- **请求示例（按步骤导入）**：

```json
{
  "targetSceneId": 35,
  "sourceStepIds": [201, 202]
}
```

- **请求示例（按场景导入）**：

```json
{
  "targetSceneId": 35,
  "sourceSceneIds": [40, 41]
}
```

- **响应说明**：`data` 为 `boolean`，`true` 表示导入完成；源步骤/场景不存在时可能直接返回 `true`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少参数」 |
| `targetSceneId` 为空 | `code=500`，`msg` 为「缺少目标场景ID」 |
| 目标场景不存在 | `code=500`，`msg` 为「目标场景不存在」 |
| 源步骤/源场景不属于目标场景所在项目 | `code=500`，`msg` 分别为「只能导入同一项目下的步骤」/「只能导入同一项目下的场景」 |
| 源步骤和源场景都为空 | `code=500`，`msg` 为「缺少源场景ID或源步骤ID」 |
| 目标场景正在调试运行 | `code=500`，`msg` 为「场景正在调试运行中，请先暂停后再修改步骤」 |

- **业务限制**：`sourceStepIds` 优先于 `sourceSceneIds`；选择子步骤时后端自动补齐其直属父步骤以保持层级（若父步骤的父级未被选中，父步骤作为顶层追加）；导入后的新顶层步骤 `orderIndex` 续排到目标场景现有步骤之后；步骤 ID 重生成且 `scenarioId` 指向目标场景；不校验项目归属以外的前端权限。

## 元素库管理接口

### 分页查询元素

- **接口信息**：`POST /api/element/pageElementList`；权限 `auto:element:view`；请求/响应 `application/json`。
- **接口用途**：按条件分页搜索元素/目录，用于元素库列表与搜索弹窗。
- **请求参数**（Body，`ElementQueryDTO`）：字段见「元素查询条件 ElementQueryDTO」；`pageNum`、`pageSize` 建议显式传入。

- **请求示例**：

```json
{
  "pageNum": 1,
  "pageSize": 20,
  "projectId": "12",
  "parentId": 501,
  "elementName": "登录",
  "elementType": "ELEMENT",
  "locatorType": "XPATH"
}
```

- **响应说明**：`data` 为 MyBatis-Plus `Page` 对象：`records`（`Element[]`）、`total`、`size`、`current`、`pages`；按 `createdAt` 倒序。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": {
    "records": [
      {
        "id": 601,
        "parentId": 501,
        "elementName": "登录按钮",
        "elementType": "ELEMENT",
        "locatorType": "XPATH",
        "locatorValue": "//button[text()='登录']",
        "locatorChain": [
          { "type": "XPATH", "value": "//button[text()='登录']", "score": 0.95 }
        ],
        "sort": 1,
        "description": "登录页提交按钮",
        "projectId": "12",
        "createdAt": "2026-12-17 10:30:00",
        "updatedAt": "2026-12-17 10:30:00",
        "createUserId": "7",
        "updateUserId": "7",
        "isShared": 0,
        "isDeleted": 0,
        "deletedAt": null
      }
    ],
    "total": 1,
    "size": 20,
    "current": 1,
    "pages": 1
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少参数」 |
| `elementType` / `locatorType` 非法枚举值 | `code=500`，枚举解析异常文案 |
| `pageNum` 缺失导致分页对象构造异常 | `code=500`，框架异常文案 |

- **业务限制**：`pageSize` 上限 200、默认 10；`description`、`isShared` 字段当前不参与过滤（`isShared` 过滤代码已注释）；建议始终传 `projectId` 限制项目范围。

### 查询元素列表（非分页）

- **接口信息**：`POST /api/element/getElementList`；权限 `auto:element:view`；请求/响应 `application/json`。
- **接口用途**：按条件查询全部匹配元素/目录（不分页），用于下拉、批量操作等场景。
- **请求参数**（Body，`ElementQueryDTO`）：同分页查询条件，忽略 `pageNum`/`pageSize`。
- **请求示例**：

```json
{
  "projectId": "12",
  "elementType": "ELEMENT",
  "locatorType": "XPATH"
}
```

- **响应说明**：`data` 为 `Element[]`，匹配条件同分页接口，未显式排序。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 601,
      "parentId": 501,
      "elementName": "登录按钮",
      "elementType": "ELEMENT",
      "locatorType": "XPATH",
      "locatorValue": "//button[text()='登录']",
      "locatorChain": [
        { "type": "XPATH", "value": "//button[text()='登录']", "score": 0.95 }
      ],
      "sort": 1,
      "description": "登录页提交按钮",
      "projectId": "12"
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少参数」 |
| 枚举值非法 | `code=500`，枚举解析异常文案 |

- **业务限制**：不分页、无条数上限保护，建议带 `projectId` 与必要过滤条件；未显式排序。

### 查询项目全部元素

- **接口信息**：`GET /api/element/allElementList`；权限 `auto:element:view`；响应 `application/json`。
- **接口用途**：获取当前项目下全部 `ELEMENT` 类型记录（不含目录），供选择元素/关联元素弹窗使用。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | string | 是 | 项目 ID，非空 |

- **请求示例**：

```http
GET /api/element/allElementList?projectId=12
```

- **响应说明**：`data` 为 `Element[]`，只包含 `elementType=ELEMENT` 的记录（无目录），含 `locatorChain` 等完整字段。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 601,
      "parentId": 501,
      "elementName": "登录按钮",
      "elementType": "ELEMENT",
      "locatorType": "XPATH",
      "locatorValue": "//button[text()='登录']",
      "locatorChain": [
        { "type": "XPATH", "value": "//button[text()='登录']" }
      ],
      "sort": 1,
      "projectId": "12"
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `projectId` 缺失或为空串 | `code=500`，`msg` 为「缺少项目Id」 |

- **业务限制**：只返回 `ELEMENT`，不含 `FOLDER`；未排序；不带分页。

### 查询元素目录树

- **接口信息**：`GET /api/element/folderList`；权限 `auto:element:view`；响应 `application/json`。
- **接口用途**：获取元素库的目录树（只含 `FOLDER`），用于元素库左侧目录树与目录选择。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | string | 是 | 项目 ID，非空 |

- **请求示例**：

```http
GET /api/element/folderList?projectId=12
```

- **响应说明**：`data` 为 `ElementVO[]`，仅一个虚拟根节点（`id=0`、`elementName=根目录`、`elementType=FOLDER`），`children` 为目录子树，子目录按 `sort` 升序。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 0,
      "parentId": null,
      "elementName": "根目录",
      "elementType": "FOLDER",
      "locatorType": null,
      "locatorValue": null,
      "description": null,
      "sort": 0,
      "children": [
        {
          "id": 501,
          "parentId": 0,
          "elementName": "登录模块",
          "elementType": "FOLDER",
          "locatorType": null,
          "locatorValue": null,
          "description": null,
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
| `projectId` 缺失或为空串 | `code=500`，`msg` 为「缺少项目Id」 |

- **业务限制**：顶层目录按 `sort` 排序；虚拟根节点不含 `projectId` 等字段；元素不在此接口返回。

### 查询目录下元素

- **接口信息**：`POST /api/element/getElementListByFolderId`；权限 `auto:element:view`；请求/响应 `application/json`。
- **接口用途**：获取指定目录下直属的元素（`ELEMENT`）列表。
- **请求参数**（Body，字符串 Map）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `folderId` | string | 是 | 目录 ID（字符串） |
| `projectId` | string | 是 | 项目 ID（字符串） |

- **请求示例**：

```json
{
  "folderId": "501",
  "projectId": "12"
}
```

- **响应说明**：`data` 为 `Element[]`，仅 `parent_id=folderId`、`project_id=projectId`、`element_type=ELEMENT` 的记录；未显式排序；目录无元素返回 `[]`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": [
    {
      "id": 601,
      "parentId": 501,
      "elementName": "登录按钮",
      "elementType": "ELEMENT",
      "locatorType": "XPATH",
      "locatorValue": "//button[text()='登录']",
      "projectId": "12",
      "sort": 1
    }
  ]
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `folderId` 或 `projectId` 缺失 | `code=500`，`msg` 为「缺少必要参数」 |

- **业务限制**：只返回该目录的直接元素，不包含子目录及其元素；不校验目录是否存在。

### 添加目录/元素

- **接口信息**：`POST /api/element/add`；权限 `auto:element:create`；请求/响应 `application/json`。
- **接口用途**：在元素库新建目录或元素。
- **请求参数**（Body，`Element`）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `projectId` | string | 是 | 所属项目 ID |
| `parentId` | number | 是 | 父目录 ID，根目录传 `0` |
| `elementName` | string | 是 | 名称 |
| `elementType` | string | 是 | `FOLDER` / `ELEMENT`（严格大写枚举名） |
| `locatorType` | string | 元素必填 | 主定位类型（`ElementLocatorType` 枚举名） |
| `locatorValue` | string | 元素必填 | 主定位值 |
| `locatorChain` | array | 否 | 定位候选链，结构 `[{type,value,score?}]`；非空时第一项会覆盖主定位，空时由主定位合成 |
| `description` | string | 否 | 描述 |
| `sort` | number | 否 | 排序；目录会自动计算，元素按需传 |
| `isShared` | number | 否 | `1` 共享 / `0` 私有 |

- **请求示例**：

```json
{
  "projectId": "12",
  "parentId": 501,
  "elementName": "登录按钮",
  "elementType": "ELEMENT",
  "locatorType": "XPATH",
  "locatorValue": "//button[text()='登录']",
  "locatorChain": [
    { "type": "XPATH", "value": "//button[text()='登录']", "score": 0.95 },
    { "type": "TEXT", "value": "登录", "score": 0.8 }
  ],
  "description": "登录页提交按钮",
  "sort": 1,
  "isShared": 0
}
```

- **响应说明**：`data` 为 `boolean`，`true` 表示插入成功；新 ID 需重新查询。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少参数」 |
| `elementType` 缺失或非法 | `code=500`，枚举解析异常文案 |
| 定位字段缺失导致写入失败 | `code=500`，数据库/参数异常文案 |

- **业务限制**：`elementType` 使用 `ElementType.valueOf((String))` 强转校验，传小写或非字符串会抛异常；目录 `sort` 由后端按同父级目录数量 +1；创建/更新人取当前登录用户；写入前自动执行定位链同步。

### 更新目录/元素

- **接口信息**：`POST /api/element/update`；权限 `auto:element:update`；请求/响应 `application/json`。
- **接口用途**：按 ID 更新目录或元素信息（名称、描述、定位、定位链、排序等）。
- **请求参数**（Body，`Element`）：至少携带 `id`；按需传 `elementName`、`parentId`、`description`、`locatorType`、`locatorValue`、`locatorChain`、`sort`、`isShared`。
- **请求示例**：

```json
{
  "id": 601,
  "elementName": "登录按钮（主流程）",
  "locatorType": "CSS",
  "locatorValue": "button.login-submit",
  "locatorChain": [
    { "type": "CSS", "value": "button.login-submit", "score": 0.98 },
    { "type": "XPATH", "value": "//button[text()='登录']", "score": 0.9 }
  ],
  "description": "登录页提交按钮"
}
```

- **响应说明**：`data` 为 `boolean`，`true` 表示至少更新一行。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少参数」 |
| ID 不存在 | `code=200`，`data=false` |

- **业务限制**：未传字段不会被覆盖（MyBatis-Plus 非空更新）；传入 `locatorChain` 非空时会同步覆盖 `locatorType`/`locatorValue`，请保证链第一项与主定位一致；`updateUserId` 自动取当前登录用户；不校验项目归属。

### 删除目录/元素

- **接口信息**：`GET /api/element/deleteElementOrFolder`；权限 `auto:element:delete`；响应 `application/json`。
- **接口用途**：删除指定目录或元素；目录会递归逻辑删除其全部子目录与元素。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `elementId` | number | 是 | 目录/元素 ID |

- **请求示例**：

```http
GET /api/element/deleteElementOrFolder?elementId=501
```

- **响应说明**：`data` 为 `boolean`，固定 `true`（不存在或已删除也返回 `true`）。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `elementId` 缺失 | `code=500`，`msg` 为「缺少参数」 |
| 逻辑删除失败 | `code=500`，`msg` 为「删除失败」 |

- **业务限制**：逻辑删除并记录 `deletedAt`；目录递归删除所有后代；删除目录时会把同父级后续 `FOLDER` 的 `sort` 减 1；不递归重排元素；不校验项目归属。

### 批量删除元素

- **接口信息**：`POST /api/element/deleteElementBatch`；权限 `auto:element:delete`；请求/响应 `application/json`。
- **接口用途**：批量逻辑删除元素（或按传入 ID 删除记录），并重排每个受影响父目录下的元素顺序。
- **请求参数**（Body）：`number[]`，元素 ID 数组。
- **请求示例**：

```json
[601, 602]
```

- **响应说明**：`data` 为 `boolean`；空数组或 ID 都不存在返回 `true`；正常返回 `true`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体非数组 | `code=500`，JSON 解析异常文案 |

- **业务限制**：只逻辑删除传入 ID 本身，不会递归删除目录子节点；重排只处理 `element_type=ELEMENT` 的同父级记录，且项目取第一项元素的 `projectId`，请确保批量项同项目；不校验项目归属。

### 查询元素详情

- **接口信息**：`GET /api/element/getElementById`；权限 `auto:element:view`；响应 `application/json`。
- **接口用途**：按 ID 查询元素/目录完整详情，供元素编辑弹窗回显。
- **请求参数**（Query）：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `elementId` | number | 是 | 元素/目录 ID |

- **请求示例**：

```http
GET /api/element/getElementById?elementId=601
```

- **响应说明**：`data` 为 `Element` 对象；若记录无 `locatorChain`，后端会由 `locatorType`/`locatorValue` 合成单元素链后返回；不存在返回 `null`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": {
    "id": 601,
    "parentId": 501,
    "elementName": "登录按钮",
    "elementType": "ELEMENT",
    "locatorType": "XPATH",
    "locatorValue": "//button[text()='登录']",
    "locatorChain": [
      { "type": "XPATH", "value": "//button[text()='登录']" }
    ],
    "sort": 1,
    "description": "登录页提交按钮",
    "projectId": "12",
    "createdAt": "2026-12-17 10:30:00",
    "updatedAt": "2026-12-17 10:30:00",
    "createUserId": "7",
    "updateUserId": "7",
    "isShared": 0,
    "isDeleted": 0,
    "deletedAt": null
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| `elementId` 缺失 | `code=500`，`msg` 为「缺少参数」 |

- **业务限制**：不做项目归属校验；历史无链数据返回的 `locatorChain` 由当前主定位合成，不含额外候选。

### 更新元素/目录排序

- **接口信息**：`POST /api/element/updateElementSort`；权限 `auto:element:update`；请求/响应 `application/json`。
- **接口用途**：拖拽调整元素库目录/元素顺序后批量保存。
- **请求参数**（Body，`ElementVO[]` 树）：节点至少携带 `id`、`sort`，可带 `parentId`，子节点放 `children`。
- **请求示例**：

```json
[
  {
    "id": 501,
    "sort": 1,
    "children": [
      { "id": 601, "sort": 1, "children": [] },
      { "id": 602, "sort": 2, "children": [] }
    ]
  }
]
```

- **响应说明**：`data` 为 `boolean`；空数组返回 `true`；批量更新全部成功返回 `true`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": true
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体非数组 | `code=500`，JSON 解析异常文案 |

- **业务限制**：后端递归打平整棵树后逐节点 `updateById`；请传完整树形结构（含子节点），漏传的子节点不会被更新；不校验项目归属。

## 录制导入接口

### 上传录制文件解析草稿

- **接口信息**：`POST /api/record/import`；权限 `auto:scene:create`；请求 `multipart/form-data`；响应 `application/json`。
- **接口用途**：上传录制插件生成的 JSON 文件，转换为平台步骤草稿（不落库、不创建场景），供前端预览确认。
- **请求参数**（multipart FormData）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `file` | File | 是 | 录制 JSON 文件，扩展名 `.json`，大小 ≤ 2MB |
| `projectId` | number | 是 | 项目 ID，用于匹配元素库与生成元素引用 |

- **请求示例**：

```http
POST /api/record/import
Content-Type: multipart/form-data; boundary=----WebKitFormBoundary

------WebKitFormBoundary
Content-Disposition: form-data; name="file"; filename="record.json"
Content-Type: application/json

{"version":"1.1","events":[{"seq":1,"action":"OPEN_URL","url":"https://example.com/login"},{"seq":2,"action":"CLICK","element":{"elementName":"登录按钮","candidates":[{"locatorType":"XPATH","locatorValue":"//button[text()='登录']","score":95}]}}]}
------WebKitFormBoundary
Content-Disposition: form-data; name="projectId"

12
------WebKitFormBoundary--
```

- **响应说明**：`data` 为 `RecordImportResultVO`：`steps` 为草稿步骤数组，`warnings` 为转换警告文案，`skipped` 为跳过统计（`iframeEvents`、`navigateEvents`）。草稿 `stepDetail` 按事件转换结果填充；命中元素库时 `locatorSource=LIBRARY`，否则 `CUSTOM`。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": {
    "steps": [
      {
        "stepType": "OPEN_PAGE",
        "stepName": "打开页面 https://example.com/login",
        "stepDetail": {
          "stepType": "OPEN_PAGE",
          "stepName": "打开页面 https://example.com/login",
          "url": "https://example.com/login",
          "recover": 1,
          "setting": {
            "isSetting": 0,
            "preExecuteWaitingTime": 0,
            "waitingTimeAfterExecution": 0,
            "timeout": 0,
            "pauseTimeout": 0,
            "errorHandlingStrategy": "IGNORE",
            "screenshotConfiguration": "NOT_SCREENSHOT",
            "pageInformation": ""
          },
          "recorded": true
        },
        "isPassword": false
      },
      {
        "stepType": "CLICK",
        "stepName": "点击 登录按钮",
        "stepDetail": {
          "stepType": "CLICK",
          "stepName": "点击 登录按钮",
          "clickType": "SINGLE_CLICK",
          "element": {
            "locator": {},
            "customLocator": {
              "elementName": "登录按钮",
              "locatorType": "XPATH",
              "locatorValue": "//button[text()='登录']",
              "locatorChain": [
                { "type": "XPATH", "value": "//button[text()='登录']", "score": 95.0 }
              ]
            },
            "locatorSource": "CUSTOM"
          },
          "setting": {
            "isSetting": 0,
            "preExecuteWaitingTime": 0,
            "waitingTimeAfterExecution": 0,
            "timeout": 0,
            "pauseTimeout": 0,
            "errorHandlingStrategy": "IGNORE",
            "screenshotConfiguration": "NOT_SCREENSHOT",
            "pageInformation": ""
          },
          "recorded": true
        },
        "isPassword": false
      }
    ],
    "warnings": [],
    "skipped": {
      "iframeEvents": 0,
      "navigateEvents": 0
    }
  }
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 文件为空或缺失 | `code=500`，`msg` 为「上传文件不能为空」 |
| 文件超过 2MB | `code=500`，`msg` 为「录制文件大小超过 2MB 上限」 |
| 文件名非 `.json` | `code=500`，`msg` 为「请上传 .json 格式的录制文件」 |
| 文件内容为空 | `code=500`，`msg` 为「录制文件内容为空」 |
| 读取文件失败 | `code=500`，`msg` 为「读取录制文件失败：{原因}」 |
| JSON 解析失败 | `code=500`，`msg` 为「录制文件 JSON 解析失败：{原因}」 |
| 版本不支持 | `code=500`，`msg` 为「不支持的录制文件版本：{version}，请升级插件」 |
| 无事件 | `code=500`，`msg` 为「录制文件中没有事件」 |
| 事件超过 500 条 | `code=500`，`msg` 为「录制事件数超过 500 条上限」 |
| 单个事件为空/缺少 action/action 不支持 | `code=500`，`msg` 为「第 N 个事件为空」/「第 N 个事件缺少 action 字段」/「第 N 个事件包含不支持的 action：X」 |
| 候选缺少 locatorType 或 locatorType 非法 | `code=500`，`msg` 为「第 N 个事件的第 M 个候选缺少 locatorType」/「第 N 个事件的候选定位类型不合法：X」 |
| 元素名/URL/值/定位值超长 | `code=500`，对应中文长度提示（如「第 N 个事件的 url 超过 2048 字符」） |

- **业务限制**：仅解析不落库；只支持版本 `1.0`/`1.1`、事件数 1~500、动作白名单（`OPEN_URL`/`CLICK`/`DBLCLICK`/`RIGHT_CLICK`/`INPUT`/`SELECT`/`KEY_PRESS`/`NAVIGATE`/`IFRAME_ENTER`/`IFRAME_EXIT`/`CLOSE_PAGE`）、候选定位类型必须为 `ElementLocatorType` 枚举名；`NAVIGATE` 不生成步骤只计数；转换中的单事件异常会进入 `warnings` 而不是整体失败。

### 保存录制草稿生成场景

- **接口信息**：`POST /api/record/save`；权限 `auto:scene:create`；请求/响应 `application/json`。
- **接口用途**：保存用户确认后的录制草稿：新建 UI 场景并写入步骤，或把步骤追加到已有场景（继续录制）。
- **请求参数**（Body，`RecordSaveDTO`）：字段见「录制相关结构」中的 `RecordSaveDTO` 表；`steps` 中每项需含 `stepType`、`stepName`、`stepDetail`。

- **请求示例（新建场景）**：

```json
{
  "projectId": "12",
  "name": "录制-账号登录",
  "parentId": 0,
  "description": "插件录制生成",
  "batchId": "b1f2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d",
  "syncElementsToLibrary": true,
  "steps": [
    {
      "stepType": "OPEN_PAGE",
      "stepName": "打开页面 https://example.com/login",
      "isPassword": false,
      "stepDetail": {
        "stepType": "OPEN_PAGE",
        "stepName": "打开页面 https://example.com/login",
        "url": "https://example.com/login",
        "recover": 1,
        "setting": {
          "isSetting": 0,
          "preExecuteWaitingTime": 0,
          "waitingTimeAfterExecution": 0,
          "timeout": 0,
          "pauseTimeout": 0,
          "errorHandlingStrategy": "IGNORE",
          "screenshotConfiguration": "NOT_SCREENSHOT",
          "pageInformation": ""
        },
        "recorded": true
      }
    }
  ]
}
```

- **请求示例（继续录制追加）**：

```json
{
  "projectId": "12",
  "sceneId": 35,
  "batchId": "b1f2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d",
  "syncElementsToLibrary": false,
  "steps": [
    {
      "stepType": "CLICK",
      "stepName": "点击 登录按钮",
      "stepDetail": {
        "stepType": "CLICK",
        "stepName": "点击 登录按钮",
        "clickType": "SINGLE_CLICK",
        "element": {
          "locator": {},
          "customLocator": {
            "elementName": "登录按钮",
            "locatorType": "XPATH",
            "locatorValue": "//button[text()='登录']"
          },
          "locatorSource": "CUSTOM"
        }
      }
    }
  ]
}
```

- **响应说明**：`data` 为 `number`，即新建或追加的目标场景 ID；带 `batchId` 重复提交返回首次生成的场景 ID。
- **成功响应示例**：

```json
{
  "code": 200,
  "msg": "成功",
  "data": 35
}
```

- **错误场景**：

| 场景 | 响应 |
|---|---|
| 请求体为 `null` | `code=500`，`msg` 为「缺少保存信息」 |
| `projectId` 为空 | `code=500`，`msg` 为「缺少项目 ID」 |
| `steps` 为空 | `code=500`，`msg` 为「步骤列表不能为空」 |
| 新建场景未填 `name` | `code=500`，`msg` 为「缺少场景名称」 |
| 追加时目标场景不存在 | `code=500`，`msg` 为「目标场景不存在」 |
| 追加时场景不属于请求项目 | `code=500`，`msg` 为「目标场景不属于当前项目」 |
| 草稿 `stepType` 为空/非法 | `code=500`，`msg` 为「步骤类型不能为空」/「非法的步骤类型：X」 |
| 草稿 `stepDetail` 为 `null` | `code=500`，`msg` 为「步骤详情不能为空」 |

- **业务限制**：新建模式创建 `sceneType=SCENE`、`sceneCategory=UI` 场景并写入默认 `sceneSetting`，`sort` 按同父级同分类数量 +1；追加模式忽略 `name`/`parentId`/`description`，只追加顶层步骤（`parentId=0`）且不发布项目统计更新事件；幂等键按 `batchId` + 入口 `RECORD_SAVE` 记录，重复提交返回首次场景 ID；同步元素时目标目录按 `elementParentId`（合法目录）优先，否则场景同目录同名元素库目录（自动创建），场景在根目录则落到元素库根目录；步骤内 `element`/`dragElement`/`targetElement` 会被同步并重映射为库元素 ID。

## 待确认事项

1. `POST /api/scene/debugScene` 当前是占位实现（`SceneServiceImpl.debugScene` 返回 `null`），不执行调试也不返回会话信息；需确认前端调试按钮是否应改接现有调试/执行模块接口，或在后续版本补齐该端点。
2. 步骤 `addStep`、相邻添加的 `createUserId`/`updateUserId` 后端当前固定写入 `"1"`（代码保留 TODO），元素与场景接口已取当前登录用户；如页面展示创建人/更新人，需确认是否接受或后端补齐。
3. 多个场景/步骤/元素接口只按主键操作、不校验当前项目归属，且 `stepList` 等读取接口不校验 `sceneId` 所属项目；目前依赖前端传当前项目数据，需确认是否要在后端补项目归属校验。
4. `getSceneById`、`getElementById` 在记录不存在时返回 `data=null` 且 `code=200`，删除接口对不存在记录返回 `true`，与部分列表/更新接口的报错口径不同；前端需按本文字段判空与展示，如需统一成错误码请确认。
5. `folderList`（场景目录树）顶层目录未显式按 `sort` 排序；`getElementList`、`getElementListByFolderId`、`allElementList` 未显式排序，页面如需稳定顺序请前端按 `sort`/`name` 二次排序。
6. `Scene` 实体后端未包含前端 `Scene` 类型里的 `deriveFrom` 字段；该字段是否属于 AI 派生场景专用接口而非场景管理接口，需与 AI 派生场景接口对齐（不在本文范围）。
7. 场景/步骤实体的时间字段（`Scene.createAt`、`TestStep.createdAt/updatedAt`）后端未配置统一格式化注解，返回格式取决于 Jackson 默认配置；前端若展示时间需与后端确认统一格式或按字符串/时间戳兼容处理。
8. `updateSceneSetting` 请求体缺少 `sceneSetting` 键时后端会因 `.toString()` 空指针返回 500；建议前端始终传完整 JSON 字符串，或后端补齐参数校验，需确认。
9. 元素定位类型 `TEXT` 与 `TEXT_CONTAINS` 的语义区分：执行引擎仅对历史无 `locatorSource` 快照做 `TEXT → TEXT_CONTAINS` 兼容，新数据请明确使用 `TEXT_CONTAINS` 表示文本包含；前端元素编辑控件需按此对齐枚举选项。
10. 录制草稿 `isPassword` 仅为预览打码标记，保存后仍以原始 `stepDetail` 存储；如要求密码值不落库或加密存储，需另行确认（当前后端未做脱敏持久化）。
