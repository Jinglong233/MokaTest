# AI 配置前端对接文档

- 状态：implemented

> 实施状态（2026-12-15）：5 个接口已实施并提交（`d45e20b`），服务后端 context-path 为 `/api`，本文路径均已带 `/api` 前缀。本文仅覆盖 AI 模型配置模块；字段、默认值与错误文案以当前后端代码为准。

> 范围说明：AI 模型配置面向拥有 `project:aiconfig:update` 权限的用户（平台级 + 项目级两级配置，CHAT / EMBEDDING 分型）。模型解析采用「项目级默认 → 平台级默认」两级回落，列表返回的密钥为脱敏值。联调中若发现字段与本文冲突，以当前后端实现为准。

## 接口清单

| 编号 | 接口 | 方法与路径 | 权限 |
|---:|---|---|---|
| 1 | 配置列表 | `GET /api/ai/config/list` | `project:aiconfig:update` |
| 2 | 新增 / 编辑配置 | `POST /api/ai/config/save` | `project:aiconfig:update` |
| 3 | 删除配置 | `POST /api/ai/config/delete?id={id}` | `project:aiconfig:update` |
| 4 | 设为默认配置 | `POST /api/ai/config/setDefault?id={id}` | `project:aiconfig:update` |
| 5 | 连通性测试 | `POST /api/ai/config/test` | `project:aiconfig:update` |

## 共同约定

**响应外壳与错误码**：所有接口响应媒体类型均为 `application/json`，统一外壳 `{ code, msg, data }`。以响应体 `code` 判断结果，HTTP 状态不承载业务语义（业务失败 HTTP 状态仍为 200，以 body 的 `code`/`msg` 判断）。

| code | 含义 | 说明 |
|---:|---|---|
| `200` | 成功 | `msg` 为 `ok` 或操作结果文案（如 `删除成功`、`设置成功`） |
| `403` | 无权限 | `msg` 固定为 `无权执行该操作`，不透出内部权限编码 |
| `11011` | 未登录 / 登录失效 | 按 Sa-Token 未登录异常码返回，前端按登录失效处理 |
| `500` | 业务失败 | 参数校验、业务校验或模型调用失败，`msg` 为可直接展示的中文文案（模型调用失败时含底层错误摘要） |

所有接口均需登录并校验权限：未登录返回 `11011`，无权限返回 `403`；各接口「错误场景」表不再重复列出这两类通用错误。失败时 `data` 为 `null`。

**请求头**：

| Header | 必填 | 含义、默认值与约束 |
|---|---|---|
| `Authorization` | 是 | 登录接口返回的 token 原值，不加 `Bearer ` 前缀 |
| `X-Team-Id` | 建议必带 | 当前团队 ID，供权限上下文解析 |
| `X-Project-Id` | 列表范围用 | 当前项目 ID。列表带该头返回「本项目 + 平台级」，不带仅返回平台级；新建/编辑时配置适用范围由请求体 `projectId` 显式决定，不会被该头自动填充 |

**ID 类型**：配置 `id`、`projectId` 为整数（`number`）；时间格式统一为 `yyyy-MM-dd HH:mm:ss`。

**权限口径**：全部端点要求 `project:aiconfig:update`（超管/团队管理员默认拥有，普通成员需在团队内授权）。

**配置范围与两级回落**：`projectId = null` 为平台级配置（兜底）；`projectId` 非空为项目级配置（只对所属项目生效）。调用模型时优先取「当前项目的同类型默认配置」，取不到再回落到「平台级同类型默认配置」。`isDefault` 的唯一性按「同 `projectId` + 同 `configType`」范围成立，平台级与项目级各自独立，同一类型可能同时存在一条平台默认和一条项目默认。

**配置类型枚举**（`configType`）：

| 取值 | 含义 | 说明 |
|---|---|---|
| `CHAT` | 对话模型 | 供 AI 对话等生成场景使用，支持 `thinkingMode` |
| `EMBEDDING` | 向量模型 | 供向量化场景使用，`thinkingMode` 无效 |

**思考模式枚举**（`thinkingMode`，仅 `CHAT` 有效）：

| 取值 | 含义与后端行为 |
|---|---|
| `DISABLED` | 尝试关闭模型思考：GLM 系（端点含 `zhipu`/`bigmodel` 或模型名含 `glm`）注入 `thinking.type=disabled`；`qwen3` 模型注入 `enable_thinking=false`；`reasoner` / `deepseek-r1` / `qwq` / `o1-` / `o3-` 系列无法关闭，仅记录告警；其他模型不注入 |
| `AUTO` | 不做额外注入（缺省值） |
| `ENABLED` | 不做额外注入；当前版本无独立注入参数 |

**前端表单约定**：列表按 `configType` 分组为「对话模型 / 向量模型」展示，默认项加标识，并区分平台级与项目级（`projectId` 为 `null` 即平台级）；新增/编辑弹窗内「测试连通性」直接提交表单当前值，无需先保存；编辑时 API Key 输入框留空表示不修改密钥，禁止把列表返回的脱敏值回传保存。

## 1. 配置列表

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | GET |
| 请求路径 | `/api/ai/config/list` |
| 登录要求 | 是 |
| 允许权限 | `project:aiconfig:update` |
| Content-Type | 无请求体；无 Query 参数 |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

查询当前可见范围内的 AI 模型配置。携带 `X-Project-Id` 时返回本项目配置 + 平台级配置；不携带时仅返回平台级配置。列表中的 `apiKey` 为脱敏值，用于配置管理页回显与编辑定位。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `X-Project-Id` | number（Header） | 否 | 当前项目 ID；带该头返回「本项目 + 平台级」，不带仅返回平台级 |

### 请求示例

```http
GET /api/ai/config/list HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

`data` 为配置数组，按 `configType` 升序（`CHAT` 在 `EMBEDDING` 前）→ `isDefault` 降序（默认在前）→ `id` 升序排列。

| 字段 | 类型 | 业务含义、取值与空值处理 |
|---|---|---|
| `id` | number | 配置主键，供保存/删除/设默认使用 |
| `projectId` | number/null | `null` = 平台级配置；非空 = 所属项目 ID |
| `configName` | string/null | 展示名，如「平台-DeepSeek」 |
| `configType` | string | `CHAT` / `EMBEDDING` |
| `baseUrl` | string | OpenAI 兼容端点 |
| `apiKey` | string | 脱敏值：密钥为空返回 `""`；长度 ≤ 4 返回 `****`；否则返回「前 4 位 + `****`」。不可作为真实密钥回传 |
| `modelName` | string | 对话模型名或向量模型名 |
| `thinkingMode` | string/null | `AUTO` / `DISABLED` / `ENABLED`，仅 CHAT 有效；未配置返回 `AUTO` 或 `null` |
| `isDefault` | number | `1` 默认 / `0` 非默认；同一 `projectId` + `configType` 范围内至多一条默认 |
| `remark` | string/null | 备注 |
| `createUserId` | number/null | 创建人 ID，只读 |
| `updateUserId` | number/null | 更新人 ID，只读 |
| `createTime` | string | 创建时间 `yyyy-MM-dd HH:mm:ss` |
| `updateTime` | string | 更新时间 `yyyy-MM-dd HH:mm:ss` |

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": 1,
      "projectId": null,
      "configName": "平台-DeepSeek",
      "configType": "CHAT",
      "baseUrl": "https://api.deepseek.com/v1",
      "apiKey": "sk-a****",
      "modelName": "deepseek-chat",
      "thinkingMode": "DISABLED",
      "isDefault": 1,
      "remark": "平台兜底",
      "createUserId": 1,
      "updateUserId": null,
      "createTime": "2026-12-10 15:20:31",
      "updateTime": "2026-12-10 15:20:31"
    },
    {
      "id": 12,
      "projectId": 1,
      "configName": "项目-BGE",
      "configType": "EMBEDDING",
      "baseUrl": "https://api.siliconflow.cn/v1",
      "apiKey": "sk-b****",
      "modelName": "BAAI/bge-m3",
      "thinkingMode": "AUTO",
      "isDefault": 1,
      "remark": null,
      "createUserId": 7,
      "updateUserId": null,
      "createTime": "2026-12-12 09:10:00",
      "updateTime": "2026-12-12 09:10:00"
    }
  ]
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 403 | 当前用户无 `project:aiconfig:update` 权限 |

### 业务限制

列表是「平台级 + 当前项目级」的合并只读视图：同一 `configType` 下平台级与项目级各自可有一条默认，两者 `isDefault` 同时为 `1` 属于正常现象，前端应结合 `projectId` 区分适用范围并分组展示。返回的 `apiKey` 始终为脱敏值，编辑表单不得将脱敏值作为新密钥提交；如需更换密钥必须由用户重新输入明文。列表无分页参数，一次性返回当前可见范围全部配置。

## 2. 新增 / 编辑配置

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/ai/config/save` |
| 登录要求 | 是 |
| 允许权限 | `project:aiconfig:update` |
| Content-Type | application/json |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

新增或编辑一条 AI 模型配置。不传 `id` 为新增，传 `id` 为编辑。保存成功后立即清空模型缓存，后续调用按新配置生效；返回值为配置 `id`。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `id` | number | 否 | 不传或传 `null` 表示新增；传入表示编辑该配置。编辑时 `id` 不存在返回「配置不存在」 |
| `projectId` | number/null | 否 | 配置适用范围：`null` = 平台级；非空 = 项目级。**仅新增时生效，由请求体决定，不会被 `X-Project-Id` 自动填充**；编辑时忽略、不会修改 |
| `configName` | string | 否 | 展示名（后端不强制非空，前端表单建议必填） |
| `configType` | string | 是 | `CHAT` / `EMBEDDING`；编辑时即使不修改类型也必须传合法值，否则校验失败 |
| `baseUrl` | string | 是 | OpenAI 兼容端点，不能为空 |
| `apiKey` | string | 新增必填 / 编辑选填 | 明文 API Key。新增时不能为空；编辑时不传、传 `null` 或空串表示保留原密钥；填写则覆盖原密钥 |
| `modelName` | string | 是 | 对话模型名或向量模型名，不能为空 |
| `thinkingMode` | string | 否 | `AUTO` / `DISABLED` / `ENABLED`，仅 CHAT 类有效，可留空 |
| `isDefault` | number | 否 | 仅新增时参考：不传按 `0` 处理；若同 `projectId` + `configType` 范围尚无默认配置，新增后自动置为 `1`；显式传 `1` 也会设为默认，但**不会清除**该范围已有默认配置。编辑时忽略 |
| `remark` | string | 否 | 备注 |

### 请求示例

```http
POST /api/ai/config/save HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

{
  "projectId": 1,
  "configName": "项目-DeepSeek",
  "configType": "CHAT",
  "baseUrl": "https://api.deepseek.com/v1",
  "apiKey": "sk-xxxx",
  "modelName": "deepseek-chat",
  "thinkingMode": "DISABLED",
  "remark": "项目覆盖平台默认"
}
```

### 响应说明

`data` 为配置 `id`（number）：新增返回新生成的 id，编辑原样返回传入 id。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "ok",
  "data": 12
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 请求体为空（`配置不能为空`） |
| 500 | `baseUrl` 为空（`模型端点不能为空`） |
| 500 | `modelName` 为空（`模型名不能为空`） |
| 500 | `configType` 缺失或非 `CHAT`/`EMBEDDING`（`配置类型只支持 CHAT / EMBEDDING`） |
| 500 | 新增（无 `id`）且 `apiKey` 为空（`新增配置必须填写 API Key`） |
| 500 | 编辑的 `id` 不存在（`配置不存在`） |

### 业务限制

编辑仅更新 `configName`、`baseUrl`、`modelName`、`thinkingMode`、`remark`、`apiKey` 六个字段；请求体中的 `projectId`、`configType`、`isDefault` 与审计字段会被忽略，但仍需携带合法 `configType` 以通过校验。需要修改配置类型或适用范围时应新建配置。新增时若显式传 `isDefault=1` 不会清除同范围已有默认，界面切换默认请统一走 4 号「设为默认」；正常新增表单不传 `isDefault`，由后端「范围无默认时自动默认」兜底。保存成功只返回 `id`，弹窗关闭后重新拉取 1 号列表获取完整字段与默认标识。所有写操作后端会同步清空模型缓存，无需额外刷新接口。

## 3. 删除配置

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/ai/config/delete?id={id}` |
| 登录要求 | 是 |
| 允许权限 | `project:aiconfig:update` |
| Content-Type | 无请求体；`id` 走 Query 参数 |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

物理删除一条模型配置。删除后立即清空模型缓存。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `id` | number | 是 | 配置 ID，仅使用列表返回行中的 `id` |

### 请求示例

```http
POST /api/ai/config/delete?id=12 HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

`data` 为 `null`，成功时 `msg` 为 `删除成功`。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "删除成功",
  "data": null
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | `id` 对应配置不存在（`配置不存在`） |

### 业务限制

删除不可恢复。删除当前默认配置后，该范围会暂时没有默认配置且不会自动补位，直到新增下一条配置（范围无默认时自动成为默认）或对既有配置调用 4 号设为默认。

## 4. 设为默认配置

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/ai/config/setDefault?id={id}` |
| 登录要求 | 是 |
| 允许权限 | `project:aiconfig:update` |
| Content-Type | 无请求体；`id` 走 Query 参数 |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

把指定配置设为所在范围（同 `projectId` + 同 `configType`）的默认配置，并清除该范围内其他默认标记。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `id` | number | 是 | 目标配置 ID |

### 请求示例

```http
POST /api/ai/config/setDefault?id=12 HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
```

### 响应说明

`data` 为 `null`，成功时 `msg` 为 `设置成功`。

### 成功响应示例

```json
{
  "code": 200,
  "msg": "设置成功",
  "data": null
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 配置不存在（`配置不存在`） |

### 业务限制

同范围互斥：清除其他同 `projectId` + 同 `configType` 配置的默认标记后把目标置为默认；不同范围（如平台级 CHAT 与项目级 CHAT）各自独立、互不影响。设置为默认后立即清空模型缓存并生效。前端写操作成功后刷新列表即可。

## 5. 连通性测试

### 接口信息

| 项 | 内容 |
|---|---|
| 请求方法 | POST |
| 请求路径 | `/api/ai/config/test` |
| 登录要求 | 是 |
| 允许权限 | `project:aiconfig:update` |
| Content-Type | application/json |
| 响应媒体类型 | application/json，统一响应 |

### 接口用途

用请求体中的表单配置临时构造模型并发起一次真实调用，用于新增/编辑弹窗内的「测试连通性」。不读库、不落库、不走模型缓存，测试的是表单当前值（含未保存的修改）。

### 请求参数

| 参数 | 类型 | 必填 | 含义、默认值与约束 |
|---|---|---|---|
| `configType` | string | 是 | `CHAT` / `EMBEDDING` |
| `baseUrl` | string | 是 | 模型端点，不能为空 |
| `apiKey` | string | 是 | 明文 API Key，不能为空；编辑时密钥输入框留空则必须重新填写后才能测试 |
| `modelName` | string | 是 | 模型名，不能为空 |
| `thinkingMode` | string | 否 | 仅 `CHAT` 有效，可留空 |

请求体中的 `id`、`configName`、`projectId`、`remark` 等字段不参与测试逻辑。

### 请求示例

```http
POST /api/ai/config/test HTTP/1.1
Authorization: {token}
X-Team-Id: 1
X-Project-Id: 1
Content-Type: application/json

{
  "configType": "CHAT",
  "baseUrl": "https://api.deepseek.com/v1",
  "apiKey": "sk-xxxx",
  "modelName": "deepseek-chat",
  "thinkingMode": "DISABLED"
}
```

### 响应说明

`data` 为字符串，按配置类型不同：

| 配置类型 | 成功响应 data |
|---|---|
| `CHAT` | 模型回复文本（发送提示词「请回复：连通」后取回复内容） |
| `EMBEDDING` | 字符串 `向量维度：{N}`，如 `向量维度：1024` |

### 成功响应示例

CHAT：

```json
{
  "code": 200,
  "msg": "ok",
  "data": "连通"
}
```

EMBEDDING：

```json
{
  "code": 200,
  "msg": "ok",
  "data": "向量维度：1024"
}
```

### 错误场景

| code | 场景 |
|---:|---|
| 500 | 请求体为空（`配置不能为空`） |
| 500 | `baseUrl` 为空（`模型端点不能为空`） |
| 500 | `modelName` 为空（`模型名不能为空`） |
| 500 | `configType` 缺失或非 `CHAT`/`EMBEDDING`（`配置类型只支持 CHAT / EMBEDDING`） |
| 500 | `apiKey` 为空（`API Key 不能为空`） |
| 500 | 模型调用失败（`模型调用失败：{底层异常信息}`），常见原因：密钥无效（401）、端点不通、模型名不存在 |

### 业务限制

测试为同步真实调用，建议按钮加 loading 并设置较长超时；编辑场景若密钥留空（表示保存时不改密钥），表单中没有可测密钥，需提示用户重新填写密钥后再测试。失败文案中的底层异常信息可直接展示或折叠展示。测试成功不代表已保存，保存仍需调用 2 号接口。


## 待确认事项

当前无待确认事项。

已裁决并记录（历史）：API Key 明文入参、列表脱敏回显，编辑留空不改密钥；模型配置采用平台级 + 项目级两级回落与 CHAT / EMBEDDING 分型；所有写操作完成后后端同步清空模型缓存。
