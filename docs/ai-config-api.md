# AI 模型配置 · 前端对接文档

日期：2026-12-11  状态：可用（后端已实现，前端页面待接入）

对应实现：`backEnd/platform-ai`（Controller/Service/ModelManager）、建表脚本 `backEnd/sql/2026-12-10-ai-config.sql`。

## 概述

管理 AI 模型接入配置，支持两级回落：

- **平台级配置**（`projectId = null`）：所有项目可用的兜底配置
- **项目级配置**：只对所属项目生效，优先级高于平台级

模型分型：`CHAT`（对话模型）与 `EMBEDDING`（向量模型）分开配置、互不替代。

模型解析规则（前端只需理解，不需实现）：调用方优先取「当前项目的默认 CHAT/EMBEDDING 配置」，取不到再回落到「平台级默认配置」。

## 基础约定

| 项 | 约定 |
| --- | --- |
| 基础路径 | `/api/ai/config`（服务 context-path 为 `/api`） |
| 鉴权 | 请求头 `Authorization: {token}` |
| 项目上下文 | 请求头 `X-Project-Id: {projectId}`（影响列表范围与权限解析） |
| 权限编码 | `project:aiconfig:update`（控制器级，五个端点全部需要） |
| 响应信封 | `{ code, msg, data }`，HTTP 状态恒为 200，以 `code` 判断结果 |
| 时间格式 | `yyyy-MM-dd HH:mm:ss` |

权限说明：超级管理员（`super_admin`）与团队管理员默认拥有该权限；普通成员需在团队内授权。

## 响应码

| code | 含义 | msg 示例 |
| --- | --- | --- |
| 200 | 成功 | `ok` / `删除成功` / `设置成功` |
| 403 | 无权限 | `无权执行该操作` |
| 11011 | 未登录 / 登录失效 | 按 sa-token 返回 |
| 500 | 业务校验失败或模型调用失败 | 见下方提示文案表 |

业务失败时 `data` 为 `null`。

## 数据模型（AiConfig）

列表返回的完整字段如下（保存入参字段相同）：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | number | 主键；保存时不传（或传 null）表示新增 |
| projectId | number \| null | `null` = 平台级配置；非空 = 项目级配置 |
| configName | string | 展示名，如「生产-DeepSeek」 |
| configType | string | `CHAT` / `EMBEDDING`，必填 |
| baseUrl | string | OpenAI 兼容端点，必填，如 `https://api.siliconflow.cn/v1` |
| apiKey | string | 入参传明文；列表返回为脱敏值（见下） |
| modelName | string | 模型名，必填，如 `deepseek-chat`、`BAAI/bge-m3` |
| thinkingMode | string | `AUTO` / `DISABLED` / `ENABLED`，仅 CHAT 类有效，可不传 |
| isDefault | number | `1` 默认 / `0` 非默认 |
| remark | string | 备注 |
| createUserId / updateUserId | number | 审计字段，只读 |
| createTime / updateTime | string | 审计字段，只读 |

### apiKey 脱敏规则

列表返回的 `apiKey` 为脱敏值：明文长度 ≤ 4 时返回 `****`，否则返回「前 4 位 + `****`」。前端编辑表单里该字段留空提交即表示「不修改密钥」，不要把脱敏值原样回传（会被当成新密钥覆盖保存）。

### thinkingMode 说明

- `DISABLED`：尝试关闭模型思考。后端按厂商自动注入参数——GLM 系注入 `thinking.type=disabled`，Qwen3 注入 `enable_thinking=false`；reasoner / deepseek-r1 / qwq / o1- / o3- 系列关不掉，仅记录告警。
- `AUTO` / `ENABLED`（或留空）：不做任何额外注入。ENABLED 目前无独立注入参数。

## 列表

`GET /ai/config/list`

无请求参数。返回当前可见范围内的配置：

- 带 `X-Project-Id`：本项目配置 + 平台级配置
- 不带：仅平台级配置

排序：`configType` 升序（CHAT 在 EMBEDDING 前）→ `isDefault` 降序（默认在前）→ `id` 升序。建议前端按 `configType` 分组为「对话模型 / 向量模型」两个区块展示，默认配置加标记。

响应示例：

```json
{
  "code": 200,
  "msg": "ok",
  "data": [
    {
      "id": 1,
      "projectId": null,
      "configName": "平台-测试",
      "configType": "CHAT",
      "baseUrl": "https://api.siliconflow.cn/v1",
      "apiKey": "sk-a****",
      "modelName": "qwen3-14b",
      "thinkingMode": "DISABLED",
      "isDefault": 1,
      "remark": null,
      "createUserId": 1,
      "updateUserId": null,
      "createTime": "2026-12-10 15:20:31",
      "updateTime": "2026-12-10 15:20:31"
    }
  ]
}
```

## 新增 / 编辑

`POST /ai/config/save`，`Content-Type: application/json`，请求体为 AiConfig。

- **不传 `id`**：新增。`apiKey` 必填（明文）。
- **传 `id`**：编辑。仅更新 `configName / baseUrl / modelName / thinkingMode / remark / apiKey` 六个字段；`apiKey` 为空则保留原密钥；`projectId` 与 `configType` 不会被修改（但请求体仍需携带合法的 `configType`，否则校验不通过）。

注意事项：

1. **适用范围由请求体 `projectId` 决定，不会被 `X-Project-Id` 自动填充**。新建平台级配置传 `projectId: null`；新建项目级配置传当前项目 id。
2. 新增时若该范围（同 `projectId` + `configType`）尚无默认配置，会自动把这条设为默认；显式传 `isDefault: 1` 也会设为默认，但**不会**清除该范围已有的其他默认配置。切换默认请统一走「设默认」端点。
3. 编辑时 `isDefault` 被忽略。

请求体示例（新增项目级 CHAT 配置）：

```json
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

响应：`data` 为配置 id（新增返回新 id，编辑原样返回传入 id）。

```json
{ "code": 200, "msg": "ok", "data": 12 }
```

校验失败提示（code 500）：

| 触发条件 | msg |
| --- | --- |
| 请求体为空 | 配置不能为空 |
| baseUrl 为空 | 模型端点不能为空 |
| modelName 为空 | 模型名不能为空 |
| configType 非 CHAT/EMBEDDING | 配置类型只支持 CHAT / EMBEDDING |
| 新增时 apiKey 为空 | 新增配置必须填写 API Key |
| 编辑的 id 不存在 | 配置不存在 |

## 删除

`POST /ai/config/delete?id={id}`（id 走 query 参数）

物理删除。成功 `msg` 为 `删除成功`。删除默认配置后，该范围会暂时没有默认配置（不会自动补位），直到新增下一条或手动设为默认。

前端请只使用列表返回行里的 id。

失败提示：`配置不存在`。

## 设默认

`POST /ai/config/setDefault?id={id}`（id 走 query 参数）

在同 `projectId` + 同 `configType` 范围内互斥：清除其他默认后把目标置为默认。不同范围（如平台级 CHAT 与项目级 CHAT）各自独立、互不影响。成功 `msg` 为 `设置成功`。

失败提示：`配置不存在`。

## 连通性测试

`POST /ai/config/test`，`Content-Type: application/json`，请求体为表单当前值（不走 id、不读库、不落库、不走缓存）：

```json
{
  "configType": "CHAT",
  "baseUrl": "https://api.deepseek.com/v1",
  "apiKey": "sk-xxxx",
  "modelName": "deepseek-chat",
  "thinkingMode": "DISABLED"
}
```

- 新增和编辑弹窗都用表单当前填写的内容直接调用，无需先保存；编辑改了未保存的端点 / 模型名时，测的就是表单里的新值。
- 校验失败（code 500）：`配置不能为空` / `模型端点不能为空` / `模型名不能为空` / `配置类型只支持 CHAT / EMBEDDING` / `API Key 不能为空`。
- `apiKey` 必填明文。编辑时若密钥输入框留空（表示保存时不改密钥），表单里没有可测的密钥，需重新填写密钥后再测试。
- 建议前端按钮加 loading 并设置较长超时。

| 配置类型 | 成功响应 data |
| --- | --- |
| CHAT | 模型回复文本（发送的提示词为「请回复：连通」） |
| EMBEDDING | 字符串 `向量维度：{N}`，如 `向量维度：1024` |

失败时返回 `{ "code": 500, "msg": "模型调用失败：{底层异常信息}" }`，常见原因：密钥无效（401）、端点不通、模型名不存在。`msg` 内为底层报错原文，可直接展示或折叠展示。

## 前端页面建议

- 「适用范围」做成显式选择（平台级 / 当前项目），对应 `projectId` 提交值；默认带入当前项目。
- 按 CHAT / EMBEDDING 两个标签页或两块卡片区分；每块展示配置卡片列表，默认项加「默认」标记，操作列提供 设默认 / 编辑 / 删除。
- 新增 / 编辑弹窗内提供「测试连通性」按钮，提交表单当前值调 `test`。
- 编辑表单中 API Key 占位显示脱敏值，留空表示不变更。
- 任一写操作成功后刷新列表即可（后端会同步清空模型缓存，无额外刷新接口）。

## 自测用例

用管理员账号登录后，按顺序跑一遍：

1. 平台级新增 CHAT → 返回新 id，列表中出现且 `isDefault=1`（该范围首条自动默认）。
2. 同范围再新增一条 → 列表两条均为 `isDefault=1`（已知行为，前端不依赖唯一性展示）；对第二条调 `setDefault` → 仅它 `isDefault=1`。
3. 编辑第 1 条且 `apiKey` 留空 → 列表 `apiKey` 脱敏值不变；填新 key → 脱敏前缀变化。
4. 不带 `X-Project-Id` 调列表 → 只返回平台级；带项目头 → 平台级 + 项目级。
5. `test`（请求体传表单值）：CHAT 返回回复文本；EMBEDDING 返回 `向量维度：N`；错误密钥返回 `模型调用失败：...`；缺 API Key / 模型端点 / 模型名返回对应校验提示。
6. 删除默认配置 → 列表该范围无默认；再新增一条 → 自动成为默认。
7. 普通成员未授权调用任一端点 → `code 403`。
