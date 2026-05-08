-- 功能：Calm Phase1 MVP 核心表结构初始化
-- 时间：2026-05-08
-- 作者：AxeXie

CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    display_name VARCHAR(128) NOT NULL,
    role_code VARCHAR(64) NOT NULL,
    locale VARCHAR(8) NOT NULL DEFAULT 'zh-CN',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE users IS '用户表';
COMMENT ON COLUMN users.username IS '登录用户名';
COMMENT ON COLUMN users.display_name IS '展示名称';
COMMENT ON COLUMN users.role_code IS '角色编码';
COMMENT ON COLUMN users.locale IS '默认语言';

CREATE TABLE IF NOT EXISTS capability_packs (
    id BIGSERIAL PRIMARY KEY,
    pack_code VARCHAR(64) NOT NULL,
    version VARCHAR(32) NOT NULL,
    status VARCHAR(16) NOT NULL,
    gray_percent INTEGER NOT NULL DEFAULT 0,
    rollback_version VARCHAR(32),
    description TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (pack_code, version)
);
COMMENT ON TABLE capability_packs IS '能力包版本表';
COMMENT ON COLUMN capability_packs.pack_code IS '能力包编码';
COMMENT ON COLUMN capability_packs.version IS '版本号';
COMMENT ON COLUMN capability_packs.status IS '状态 draft/published/rolledback';
COMMENT ON COLUMN capability_packs.gray_percent IS '灰度百分比';
COMMENT ON COLUMN capability_packs.rollback_version IS '回滚指向版本';

CREATE TABLE IF NOT EXISTS opc_jobs (
    id BIGSERIAL PRIMARY KEY,
    job_code VARCHAR(64) NOT NULL UNIQUE,
    pack_code VARCHAR(64) NOT NULL,
    pack_version VARCHAR(32) NOT NULL,
    status VARCHAR(16) NOT NULL,
    risk_level VARCHAR(16) NOT NULL,
    input_payload JSONB NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE opc_jobs IS 'OPC 执行任务表';
COMMENT ON COLUMN opc_jobs.job_code IS '任务编码';
COMMENT ON COLUMN opc_jobs.pack_code IS '绑定能力包编码';
COMMENT ON COLUMN opc_jobs.pack_version IS '绑定能力包版本';
COMMENT ON COLUMN opc_jobs.status IS '任务状态';
COMMENT ON COLUMN opc_jobs.risk_level IS '风险等级';
COMMENT ON COLUMN opc_jobs.input_payload IS '输入上下文';

CREATE TABLE IF NOT EXISTS approvals (
    id BIGSERIAL PRIMARY KEY,
    job_code VARCHAR(64) NOT NULL,
    approver VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    reason TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE approvals IS '审批记录表';
COMMENT ON COLUMN approvals.job_code IS '关联任务编码';
COMMENT ON COLUMN approvals.approver IS '审批人';
COMMENT ON COLUMN approvals.status IS '审批状态';

CREATE TABLE IF NOT EXISTS evidence_records (
    id BIGSERIAL PRIMARY KEY,
    job_code VARCHAR(64) NOT NULL,
    step_name VARCHAR(64) NOT NULL,
    tool_name VARCHAR(64),
    result_code VARCHAR(32) NOT NULL,
    detail JSONB NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE evidence_records IS '证据链记录表';
COMMENT ON COLUMN evidence_records.job_code IS '关联任务编码';
COMMENT ON COLUMN evidence_records.step_name IS '步骤名称';
COMMENT ON COLUMN evidence_records.tool_name IS '工具名';
COMMENT ON COLUMN evidence_records.result_code IS '执行结果';
COMMENT ON COLUMN evidence_records.detail IS '详情数据';

CREATE TABLE IF NOT EXISTS evaluation_metrics (
    id BIGSERIAL PRIMARY KEY,
    job_code VARCHAR(64) NOT NULL,
    success_rate NUMERIC(5,2) NOT NULL,
    manual_correction_rate NUMERIC(5,2) NOT NULL,
    duration_ms BIGINT NOT NULL,
    quality_improvement NUMERIC(5,2) NOT NULL,
    risk_events INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE evaluation_metrics IS '评估指标表';
COMMENT ON COLUMN evaluation_metrics.job_code IS '关联任务编码';
COMMENT ON COLUMN evaluation_metrics.success_rate IS '成功率';
COMMENT ON COLUMN evaluation_metrics.manual_correction_rate IS '人工纠正率';
COMMENT ON COLUMN evaluation_metrics.duration_ms IS '耗时毫秒';
COMMENT ON COLUMN evaluation_metrics.quality_improvement IS '质量改善率';
COMMENT ON COLUMN evaluation_metrics.risk_events IS '风险事件数';

CREATE TABLE IF NOT EXISTS dictionary_entries (
    id BIGSERIAL PRIMARY KEY,
    dict_type VARCHAR(64) NOT NULL,
    dict_key VARCHAR(64) NOT NULL,
    dict_value VARCHAR(256) NOT NULL,
    locale VARCHAR(8) NOT NULL DEFAULT 'zh-CN',
    tags VARCHAR(256) NOT NULL DEFAULT '',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    version INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (dict_type, dict_key, locale)
);
COMMENT ON TABLE dictionary_entries IS '统一数据字典表';
COMMENT ON COLUMN dictionary_entries.dict_type IS '字典分类';
COMMENT ON COLUMN dictionary_entries.dict_key IS '字典键';
COMMENT ON COLUMN dictionary_entries.dict_value IS '字典值';
COMMENT ON COLUMN dictionary_entries.locale IS '语言区域';
COMMENT ON COLUMN dictionary_entries.tags IS '标签';
COMMENT ON COLUMN dictionary_entries.status IS '状态';
COMMENT ON COLUMN dictionary_entries.version IS '版本';

CREATE TABLE IF NOT EXISTS system_configs (
    id BIGSERIAL PRIMARY KEY,
    config_group VARCHAR(64) NOT NULL,
    config_key VARCHAR(128) NOT NULL,
    config_value TEXT NOT NULL,
    env VARCHAR(32) NOT NULL DEFAULT 'dev',
    tenant_id VARCHAR(64) NOT NULL DEFAULT 'default',
    updated_by VARCHAR(64) NOT NULL DEFAULT 'system',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (config_group, config_key, env, tenant_id)
);
COMMENT ON TABLE system_configs IS '统一系统配置表';
COMMENT ON COLUMN system_configs.config_group IS '配置分组';
COMMENT ON COLUMN system_configs.config_key IS '配置键';
COMMENT ON COLUMN system_configs.config_value IS '配置值';
COMMENT ON COLUMN system_configs.env IS '环境';
COMMENT ON COLUMN system_configs.tenant_id IS '租户';
COMMENT ON COLUMN system_configs.updated_by IS '更新人';

CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGSERIAL PRIMARY KEY,
    actor VARCHAR(64) NOT NULL,
    action VARCHAR(64) NOT NULL,
    target VARCHAR(128) NOT NULL,
    result VARCHAR(16) NOT NULL,
    trace_id VARCHAR(64) NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE audit_logs IS '审计日志表';
COMMENT ON COLUMN audit_logs.actor IS '操作人';
COMMENT ON COLUMN audit_logs.action IS '动作';
COMMENT ON COLUMN audit_logs.target IS '目标资源';
COMMENT ON COLUMN audit_logs.result IS '结果';
COMMENT ON COLUMN audit_logs.trace_id IS '追踪 ID';
COMMENT ON COLUMN audit_logs.payload IS '上下文';

