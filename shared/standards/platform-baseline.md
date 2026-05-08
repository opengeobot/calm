# Calm 平台统一能力基线规范

## 1. 统一数据字典

- 数据源：`dictionary_entries` 表
- 唯一键：`(dict_type, dict_key, locale)`
- 版本策略：更新时 `version + 1`
- 访问约束：
  - 业务枚举不得在业务代码中散落硬编码
  - 必须通过后端字典 API 或 SDK 访问

## 2. 统一日志

日志采用 JSON 结构输出，核心字段如下：

- `traceId`
- `spanId`
- `tenantId`
- `orgId`
- `userId`
- `module`
- `eventCode`
- `result`
- `costMs`
- `riskLevel`

要求：

- API 请求入口统一写一条结构化访问日志
- 关键业务动作（创建任务、审批、执行、回滚）必须写审计记录

## 3. 统一系统配置

- 数据源：`system_configs` 表
- 维度：`config_group + config_key + env + tenant_id`
- 覆盖策略：`tenant > env > default`
- 所有配置变更必须记录 `updated_by` 与 `updated_at`

## 4. 国际化（中英）

- 后端消息：`backend/src/main/resources/i18n/messages_zh.properties`、`messages_en.properties`
- 前端文案：`frontend/src/main.js` i18n messages
- 默认语言：`zh-CN`
- 支持语言：`zh-CN`、`en-US`
- 错误码和状态文案应可通过 locale 切换

