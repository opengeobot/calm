-- 功能：Calm MVP 第二轮迭代表结构
-- 时间：2026-05-08
-- 作者：AxeXie

CREATE TABLE IF NOT EXISTS tool_registry (
    id BIGSERIAL PRIMARY KEY,
    tool_code VARCHAR(64) NOT NULL UNIQUE,
    tool_name VARCHAR(128) NOT NULL,
    schema_json JSONB NOT NULL,
    required_role VARCHAR(64) NOT NULL DEFAULT 'OPERATOR',
    audit_strategy VARCHAR(32) NOT NULL DEFAULT 'FULL',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE tool_registry IS '工具注册表';
COMMENT ON COLUMN tool_registry.tool_code IS '工具编码';
COMMENT ON COLUMN tool_registry.tool_name IS '工具名称';
COMMENT ON COLUMN tool_registry.schema_json IS '参数Schema';
COMMENT ON COLUMN tool_registry.required_role IS '调用所需角色';
COMMENT ON COLUMN tool_registry.audit_strategy IS '审计策略';
COMMENT ON COLUMN tool_registry.enabled IS '是否启用';

CREATE TABLE IF NOT EXISTS memory_documents (
    id BIGSERIAL PRIMARY KEY,
    memory_type VARCHAR(32) NOT NULL,
    title VARCHAR(256) NOT NULL,
    content TEXT NOT NULL,
    tags VARCHAR(256) NOT NULL DEFAULT '',
    source VARCHAR(64) NOT NULL DEFAULT 'manual',
    created_by VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE memory_documents IS '企业记忆文档表';
COMMENT ON COLUMN memory_documents.memory_type IS '记忆类型 SOP/CASE/DOC';
COMMENT ON COLUMN memory_documents.title IS '标题';
COMMENT ON COLUMN memory_documents.content IS '正文';
COMMENT ON COLUMN memory_documents.tags IS '标签';
COMMENT ON COLUMN memory_documents.source IS '来源';

CREATE TABLE IF NOT EXISTS evaluation_rules (
    id BIGSERIAL PRIMARY KEY,
    rule_code VARCHAR(64) NOT NULL UNIQUE,
    success_rate_min NUMERIC(5,2) NOT NULL,
    manual_correction_rate_max NUMERIC(5,2) NOT NULL,
    duration_ms_max BIGINT NOT NULL,
    quality_improvement_min NUMERIC(5,2) NOT NULL,
    risk_events_max INTEGER NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_by VARCHAR(64) NOT NULL DEFAULT 'system',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE evaluation_rules IS '评估规则配置表';
COMMENT ON COLUMN evaluation_rules.rule_code IS '规则编码';

CREATE TABLE IF NOT EXISTS distillation_suggestions (
    id BIGSERIAL PRIMARY KEY,
    job_code VARCHAR(64) NOT NULL,
    pack_code VARCHAR(64) NOT NULL,
    base_version VARCHAR(32) NOT NULL,
    suggested_version VARCHAR(32) NOT NULL,
    summary TEXT NOT NULL,
    confidence NUMERIC(5,2) NOT NULL DEFAULT 50,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    created_by VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE distillation_suggestions IS '能力改进线索表';
COMMENT ON COLUMN distillation_suggestions.job_code IS '来源任务编码';
COMMENT ON COLUMN distillation_suggestions.pack_code IS '能力包编码';
COMMENT ON COLUMN distillation_suggestions.base_version IS '基线版本';
COMMENT ON COLUMN distillation_suggestions.suggested_version IS '建议版本';
COMMENT ON COLUMN distillation_suggestions.status IS '状态 PENDING/ADOPTED/REJECTED';

CREATE TABLE IF NOT EXISTS replay_runs (
    id BIGSERIAL PRIMARY KEY,
    job_code VARCHAR(64) NOT NULL,
    pack_code VARCHAR(64) NOT NULL,
    pack_version VARCHAR(32) NOT NULL,
    result JSONB NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE replay_runs IS '样例回放记录表';
COMMENT ON COLUMN replay_runs.job_code IS '任务编码';
COMMENT ON COLUMN replay_runs.pack_code IS '能力包编码';
COMMENT ON COLUMN replay_runs.pack_version IS '能力包版本';
COMMENT ON COLUMN replay_runs.result IS '回放结果';
-- 功能：Calm MVP 第二轮迭代表结构
-- 时间：2026-05-08
-- 作者：AxeXie

CREATE TABLE IF NOT EXISTS tool_registry (
    id BIGSERIAL PRIMARY KEY,
    tool_code VARCHAR(64) NOT NULL UNIQUE,
    tool_name VARCHAR(128) NOT NULL,
    schema_json JSONB NOT NULL,
    required_role VARCHAR(64) NOT NULL DEFAULT 'OPERATOR',
    audit_strategy VARCHAR(32) NOT NULL DEFAULT 'FULL',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE tool_registry IS '工具注册表';
COMMENT ON COLUMN tool_registry.tool_code IS '工具编码';
COMMENT ON COLUMN tool_registry.tool_name IS '工具名称';
COMMENT ON COLUMN tool_registry.schema_json IS '参数Schema';
COMMENT ON COLUMN tool_registry.required_role IS '调用所需角色';
COMMENT ON COLUMN tool_registry.audit_strategy IS '审计策略';
COMMENT ON COLUMN tool_registry.enabled IS '是否启用';

CREATE TABLE IF NOT EXISTS memory_documents (
    id BIGSERIAL PRIMARY KEY,
    memory_type VARCHAR(32) NOT NULL,
    title VARCHAR(256) NOT NULL,
    content TEXT NOT NULL,
    tags VARCHAR(256) NOT NULL DEFAULT '',
    source VARCHAR(64) NOT NULL DEFAULT 'manual',
    created_by VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE memory_documents IS '企业记忆文档表';
COMMENT ON COLUMN memory_documents.memory_type IS '记忆类型 SOP/CASE/DOC';
COMMENT ON COLUMN memory_documents.title IS '标题';
COMMENT ON COLUMN memory_documents.content IS '正文';
COMMENT ON COLUMN memory_documents.tags IS '标签';
COMMENT ON COLUMN memory_documents.source IS '来源';

CREATE TABLE IF NOT EXISTS evaluation_rules (
    id BIGSERIAL PRIMARY KEY,
    rule_code VARCHAR(64) NOT NULL UNIQUE,
    success_rate_min NUMERIC(5,2) NOT NULL,
    manual_correction_rate_max NUMERIC(5,2) NOT NULL,
    duration_ms_max BIGINT NOT NULL,
    quality_improvement_min NUMERIC(5,2) NOT NULL,
    risk_events_max INTEGER NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_by VARCHAR(64) NOT NULL DEFAULT 'system',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE evaluation_rules IS '评估规则配置表';
COMMENT ON COLUMN evaluation_rules.rule_code IS '规则编码';

CREATE TABLE IF NOT EXISTS distillation_suggestions (
    id BIGSERIAL PRIMARY KEY,
    job_code VARCHAR(64) NOT NULL,
    pack_code VARCHAR(64) NOT NULL,
    base_version VARCHAR(32) NOT NULL,
    suggested_version VARCHAR(32) NOT NULL,
    summary TEXT NOT NULL,
    confidence NUMERIC(5,2) NOT NULL DEFAULT 50,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    created_by VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE distillation_suggestions IS '能力改进线索表';
COMMENT ON COLUMN distillation_suggestions.job_code IS '来源任务编码';
COMMENT ON COLUMN distillation_suggestions.pack_code IS '能力包编码';
COMMENT ON COLUMN distillation_suggestions.base_version IS '基线版本';
COMMENT ON COLUMN distillation_suggestions.suggested_version IS '建议版本';
COMMENT ON COLUMN distillation_suggestions.status IS '状态 PENDING/ADOPTED/REJECTED';

CREATE TABLE IF NOT EXISTS replay_runs (
    id BIGSERIAL PRIMARY KEY,
    job_code VARCHAR(64) NOT NULL,
    pack_code VARCHAR(64) NOT NULL,
    pack_version VARCHAR(32) NOT NULL,
    result JSONB NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE replay_runs IS '样例回放记录表';
COMMENT ON COLUMN replay_runs.job_code IS '任务编码';
COMMENT ON COLUMN replay_runs.pack_code IS '能力包编码';
COMMENT ON COLUMN replay_runs.pack_version IS '能力包版本';
COMMENT ON COLUMN replay_runs.result IS '回放结果';
