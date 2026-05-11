# Phase4（100→1000）实施进度（执行版）

本文档用于把 PRD 12.4 的“数字劳动力生态”落到可执行的实施清单与进度跟踪口径，并持续更新。PRD 参考：[calm-v1.md](file:///home/axe/workspace/opengeobot/calm/docs/calm-v1.md#L954-L967)

## 0. 当前基线（截至本文档创建）

**已具备（Phase1~Phase3 基座）**
- OPC 闭环：创建/审批/执行/证据/评估/回放/回滚（能力包生命周期）已可用
- 轻量认知层：Ontology + Semantic Graph（表模拟图谱）+ 关系召回 + 影响分析
- 自治闭环：血缘事件 → action item → impact 报告 → remediation job → 自动闭环 DONE
- 治理：审计日志、角色门禁、工具级 required_role、风险审批
- 部署：Docker Compose 可拉起 full 环境，脚本可验收 Phase1/Phase3

**Phase4 关键缺口（阻塞“生态化”）**
- Agent Marketplace：缺少“发布/搜索/安装/版本/依赖/评分/签名/合规”的统一模型与 UI
- 能力交易与治理：缺少合规审计、质量分级、组织级 SLA、计费/用量/结果度量的闭环
- 规模化运营：缺少多租户/组织隔离、成本与资源配额、灰度发布、升级策略、观测与告警
- 数据接入：SeaTunnel/Connector 管理未落地（无法支撑生态的大规模数据源接入与资产沉淀）
- 图与向量：Apache AGE / pgvector 仅在 PRD 中定义，尚未形成“可索引/可推理/可复用”的统一检索层

## 1. Phase4 目标与范围

**目标（对齐 PRD 12.4）**
- Agent Marketplace：可发现、可安装、可升级、可审计的数字员工/能力包市场
- 数字员工市场：面向组织/岗位的“可交付产品化数字员工”目录（能力边界、SLA、价格、合规）
- AI 部门外包：通过 marketplace + SLA + 计费，把“流程执行”交付为可订阅服务
- 能力交易与治理：能力包合规审计、质量分级、组织级 SLA、交易与用量度量

**非目标（Phase4 不做/暂缓）**
- 不引入重型微服务治理与复杂消息队列为前置条件
- 不以替换业务系统为目标，仍以连接器/工具调用增强现有系统

## 2. 里程碑与进度口径

进度口径统一使用：
- DONE：已合并 + docker 环境验证脚本覆盖 + 文档更新
- IN_PROGRESS：已有接口/表/脚本雏形，但未完成验收闭环
- TODO：未开始或仅在设计阶段

## 3. Epic 拆解（Phase4 核心增量）

### Epic A：Marketplace 核心模型与 API（基础设施）

**A1. 市场实体模型（DB + API）**（DONE）
- 输入：market package（agent/pack/tool/workflow）元信息
- 输出：可查询的列表/详情、版本、依赖、兼容矩阵
- 约束：不可篡改的发布记录；支持下架/禁用；支持组织可见性
- 指标：可用性（发布/安装成功率）、安装耗时、版本回滚次数
- 失败分支：签名校验失败/依赖缺失/权限不足/兼容不满足
- 回滚：回滚到上一个已安装版本（与能力包 rollback 联动）

**A2. 发布/签名/校验链**（IN_PROGRESS）
- 输入：发布者上传包（manifest + artifacts）
- 输出：签名、hash、SBOM（最小可用）
- 约束：禁止未签名进入“可安装”状态；记录审计链
- 指标：校验失败率、违规率
- 失败分支：签名无效/manifest 不合规/敏感权限超标
- 回滚：撤销发布/强制下架（生成动作项）
  - 当前实现：`status=PUBLISHED` 时，后端强制要求 `hash/signature`；缺失将拒绝发布并写审计拒绝事件

### Epic B：安装与运行时集成（从“市场”到“可用”）

**B1. 安装（install）与依赖解析**（DONE）
- 输入：market item + target org/environment
- 输出：安装记录、启用状态、回滚点
- 约束：最小授权；工具 required_role/权限声明必须匹配
- 指标：安装成功率、失败原因分布
- 失败分支：依赖冲突/DB schema 不兼容/权限不足
- 回滚：卸载/回滚到上一版本（保持审计与证据链）
  - 当前实现：支持 market_install rollback；PACK 按 `itemCode + version` 精确解析 release 依赖；依赖缺失会生成 action item；可通过 phase4.enforceMarketplacePacks 启用“创建 job 前必须已安装 pack”的门禁；安装/卸载/回滚已联动 capability_packs 版本状态

**B2. “市场 Agent”与 OPC 交付协同**（TODO）
- 输入：用户选择 market item → 生成 OPC 模板/能力包
- 输出：可运行的 OPC job（含工具、SOP、验收规则）
- 约束：每次运行可回放；证据链完备
- 指标：交付周期、闭环成功率
- 失败分支：模板生成失败/工具不可用/数据源不可达
- 回滚：禁用该 market item 或回退模板版本

### Epic C：交易、计费、SLA 与治理（生态化的“商业闭环”）

**C1. 用量与结果度量（Usage + Result）**（IN_PROGRESS）
- 输入：运行记录（job/evidence/eval/audit）
- 输出：按 org/market item 聚合的用量与结果指标
- 约束：不可抵赖；可审计
- 指标：Token/执行量/扫描量/ROI 等
- 失败分支：缺失运行数据/指标口径不一致
- 回滚：口径变更需版本化与追溯
  - 当前实现：新增 `GET /api/v1/phase4/dashboard`，提供发布率、安装活跃率、依赖失败率、回滚次数等最小运营指标

**C2. 质量分级与合规审计（Quality & Compliance）**（TODO）
- 输入：评估规则、审计策略、失败/回滚事件、人工复核
- 输出：质量等级、合规评级、禁用/灰度策略
- 约束：高风险能力必须走审批；敏感权限必须最小化
- 指标：事故率、回滚率、违规率、审批命中率
- 失败分支：评级不通过 → 自动生成 action item 并阻断安装
- 回滚：降级/下架/强制回退版本

**C3. 组织级 SLA**（TODO）
- 输入：服务窗口、目标成功率/时延、恢复目标（RTO/RPO）
- 输出：SLA 定义与达标报告
- 约束：SLA 绑定到 market item + org；违约触发治理动作
- 指标：SLA 达标率、MTTR
- 失败分支：持续不达标 → 自动降级/切换版本
- 回滚：切换到稳定版本/禁用高风险路径

### Epic D：规模化与运维（100→1000 的可运营能力）

**D1. 多租户/组织隔离（Tenant/Org isolation）**（TODO）
- 输入：tenant/org 维度标识
- 输出：数据隔离、权限隔离、审计隔离
- 约束：默认隔离，跨租户必须显式授权

**D2. 灰度发布与回滚策略（Release & Rollback）**（TODO）
- 输入：灰度比例、目标组织、版本策略
- 输出：灰度结果、自动回滚决策
- 约束：可观测；可回放；有明确回滚触发阈值

**D3. 观测与告警（Metrics/Logs/Tracing）**（TODO）
- 输入：运行指标、错误与告警、成本指标
- 输出：看板、告警规则、追踪链路

## 4. Phase4 进度跟踪表（当前）

| Epic | 子项 | 状态 | 备注 |
| --- | --- | --- | --- |
| A | A1 市场实体模型 | DONE | 已落库 market_items/market_releases/market_installs + 后端 API + verify_phase4.sh/verify_phase4.ps1 |
| A | A2 签名/校验链 | IN_PROGRESS | 发布门禁已要求 hash+signature；完整验签链（签名算法/SBOM）待补齐 |
| B | B1 安装/依赖解析 | DONE | 已实现 install/uninstall/rollback 记录；TOOL 安装联动 tool_registry.enabled；PACK 依赖按 item+version 校验并生成 action item；pack 门禁由 phase4.enforceMarketplacePacks 控制；capability_packs 映射已补齐 |
| B | B2 市场到 OPC 交付 | TODO | 生成可运行的 job/pack 模板 |
| C | C1 用量/结果度量 | IN_PROGRESS | 已上线 phase4 dashboard 最小指标（发布/安装/失败/回滚）；计费口径待补齐 |
| C | C2 质量分级/合规 | TODO | 优先做“阻断安装”的硬闸门 |
| C | C3 组织级 SLA | TODO | 需要最小 SLA 模型与报表 |
| D | D1 多租户/组织隔离 | TODO | 目前仅 org_code 字段，不足以隔离 |
| D | D2 灰度/回滚策略 | TODO | 复用 capability_packs.gray_percent + 扩展策略 |
| D | D3 观测告警 | TODO | 先做关键指标与错误告警 |
| UX | 对话主入口 + 审核辅助 | IN_PROGRESS | 前端已切换语义对话主入口，管理员模式承载审批与 marketplace 运维；交互细化持续迭代 |

## 5. 下一步建议（Phase4 第一周的最小闭环）

1) 完善 A2：补齐签名算法校验、发布物 hash 计算、SBOM 入库与审计追踪  
2) 推进 C1：从最小 phase4 dashboard 扩展到组织维度用量/结果报表  
3) 打磨 UX：对话意图识别、执行解释卡片、管理员审核策略模板
