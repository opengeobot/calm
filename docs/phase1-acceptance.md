## 0→1（Phase1）完成验收标准（严格锚定 PRD）

### PRD 锚点

- Phase1 MVP 交付项：SQL Agent / Data Quality Agent / Metadata Agent / 首批 OPC 雏形（1~2条流程）  
  [calm-v1.md](file:///home/axe/workspace/opengeobot/calm/docs/calm-v1.md#L903-L917)
- OPC 定义（建议到执行的闭环、按 SOP 编排工具）：  
  [calm-v1.md](file:///home/axe/workspace/opengeobot/calm/docs/calm-v1.md#L80-L89)
- 治理要求（权限、审计、可追溯/可信执行）：  
  [calm-v1.md](file:///home/axe/workspace/opengeobot/calm/docs/calm-v1.md#L812-L845)

---

## 通用验收口径（适用于三类数字员工）

### 交互形态

- 以 OPC Job 为最小执行单元：创建 →（必要时）审批 → 执行 → 证据链/评估落库 → 审计可追溯  
  核心流程：[PlatformController.runJob](file:///home/axe/workspace/opengeobot/calm/backend/src/main/java/com/calm/backend/web/PlatformController.java#L207-L327)

### 输入边界（Input）

- 必填：`jobCode`（由平台生成）、`dataset`、`action`、`toolCode`
- 可选：`rule`（策略/规则标识）、`memoryContext`（平台召回的记忆片段）
- 工具特有字段：
  - SQL：`sql`、`limit`
  - Data Quality：`targetColumn`、`rollbackTargetJobCode`

### 输出边界（Output）

- 必须返回统一指标（用于平台评估与看板）：  
  `status, steps[], successRate, manualCorrectionRate, durationMs, qualityImprovement, riskEvents, generatedAt`
- 必须能被平台落为证据链（runtime_execute/evaluation_gate/distillation 等）

### 约束（Constraints）

- RBAC：工具调用必须满足 `tool_registry.required_role`，并纳入审计  
  [tool_registry](file:///home/axe/workspace/opengeobot/calm/backend/src/main/resources/db/migration/V3__mvp_iteration_extensions.sql#L5-L23)，[runJob 工具权限校验](file:///home/axe/workspace/opengeobot/calm/backend/src/main/java/com/calm/backend/web/PlatformController.java#L224-L233)
- 高风险需审批：风险等级为 HIGH 时，未 APPROVED 禁止执行  
  [runJob 审批门禁](file:///home/axe/workspace/opengeobot/calm/backend/src/main/java/com/calm/backend/web/PlatformController.java#L217-L220)

### 质量指标（Quality Metrics）

- 平台默认评估规则：`evaluation_rules.DEFAULT_RULE`  
  [V4 seed](file:///home/axe/workspace/opengeobot/calm/backend/src/main/resources/db/migration/V4__mvp_iteration_seed.sql#L29-L34)
- 执行后必须写入 `opc_evaluations`（通过 API 可查询到记录）

### 失败分支（Failure）

- 必须有可识别的失败步骤（`steps[].step/result/detail`），且 `status=FAILED` 会导致平台评估门禁 FAIL、任务状态置为 FAILED

### 回滚（Rollback）

- 对“会写数据”的工具，必须提供最小可行回滚能力：  
  “同一 toolCode + action=rollback” 可对上一次修复产生的可识别变更进行补偿。

---

## SQL Agent（Phase1 最小可运行标准）

### 输入

- toolCode：`sql_tool`
- sql：必填（仅允许只读）
- limit：可选（默认 50；若未显式指定 LIMIT 则自动追加）

### 输出

- `result.columns[]` 与 `result.rows[][]`（只读查询结果）
- `steps` 至少包含：`sql_audit`、`execute_query`

### 约束

- 只读强约束：仅允许 `SELECT/WITH/EXPLAIN`，禁止多语句与任何写入/DDL/DCL  
  [SQL 审计](file:///home/axe/workspace/opengeobot/calm/ai-runtime/app/main.py#L95-L146)
- 数据源：PostgreSQL（calm_app schema）

### 质量指标

- `riskEvents=0` 才允许评估通过
- `durationMs` 为实际执行耗时（毫秒）

### 失败分支

- SQL 审计失败：`status=FAILED`，步骤 `sql_audit=DENIED` 且给出原因码

### 回滚

- SQL Agent 不允许写入，回滚为“不适用（N/A）”，通过“只读强约束”保证无需回滚。

---

## Metadata Agent（Phase1 最小可运行标准）

### 输入

- toolCode：`metadata_tool`
- dataset：必填（目标表名）

### 输出

- `metadata`: `schema/table/rowCount/columns/constraints`
- `steps` 至少包含：`discover_table`、`extract_schema`

### 约束

- 只读：仅访问 information_schema 与 COUNT(*)

### 质量指标

- 表存在 → `successRate=100`；表不存在 → `successRate=0`（确保评估门禁可判定）

### 失败分支

- 目标表不存在：`status=FAILED`，并在 `discover_table` 步骤体现失败

### 回滚

- Metadata Agent 只读，回滚为 N/A。

---

## Data Quality Agent（Phase1 最小可运行标准）

### 输入

- toolCode：`data_quality_tool`
- dataset：必填（目标表名）
- targetColumn：可选（默认 `mobile`）
- action：
  - `repair|fix`：执行修复
  - `rollback`：执行回滚（需要 `rollbackTargetJobCode`）
- rollbackTargetJobCode：仅 action=rollback 时必填（指定要回滚的原 jobCode）

### 输出

- `metrics`: `total/nullsBefore/nullsAfter/updated/placeholder`
- `steps` 至少包含：`identify_issue` +（`apply_fix` 或 `rollback_fix`）

### 约束

- 目标校验：目标表与目标列必须存在（否则直接 FAILED）  
  [validate_target](file:///home/axe/workspace/opengeobot/calm/ai-runtime/app/main.py#L273-L314)
- 修复变更必须可识别：使用 `placeholder = MASKED_{jobCode}`，确保回滚可精确定位

### 质量指标

- `qualityImprovement` 基于 nullsBefore → nullsAfter 计算（百分比）
- `manualCorrectionRate` 反映修复后残留空值比例

### 失败分支

- 表/列不存在：`status=FAILED` + `validate_target=FAILED`
- 运行时错误：`status=FAILED` + `runtime_error=FAILED`

### 回滚

- `action=rollback`：将 `targetColumn` 中值为 `MASKED_{rollbackTargetJobCode}` 的记录回滚为 NULL

---

## 启动与验收（必须跑通）

- 启动（full profile）：`infra/docker-compose.yml`  
  [docker-compose.yml](file:///home/axe/workspace/opengeobot/calm/infra/docker-compose.yml)
- 初始化：创建基础字典/配置/能力包草稿  
  [init.sh](file:///home/axe/workspace/opengeobot/calm/infra/scripts/init.sh)，[init.ps1](file:///home/axe/workspace/opengeobot/calm/infra/scripts/init.ps1)
- 验收脚本（必须全部通过）：
  - 数据质量修复 + 回滚 + 证据/评估  
  - SQL 只读执行 + 写入拒绝  
  - Metadata 抽取 + 缺表失败  
  [verify.sh](file:///home/axe/workspace/opengeobot/calm/infra/scripts/verify.sh)，[verify.ps1](file:///home/axe/workspace/opengeobot/calm/infra/scripts/verify.ps1)

