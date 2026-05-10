-- 功能：Phase1 完整化（SQL/Metadata Agent 基线 + 样例数据集）
-- 时间：2026-05-10
-- 作者：AxeXie

CREATE TABLE IF NOT EXISTS customer_profile (
    id BIGSERIAL PRIMARY KEY,
    customer_id VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(128) NOT NULL,
    mobile VARCHAR(32),
    age INTEGER,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO customer_profile (customer_id, name, mobile, age)
VALUES
    ('C0001', 'Alice', '13800000001', 28),
    ('C0002', 'Bob', NULL, 32),
    ('C0003', 'Carol', '13800000003', 25),
    ('C0004', 'David', NULL, 41),
    ('C0005', 'Eve', '13800000005', 36)
ON CONFLICT (customer_id) DO NOTHING;

INSERT INTO capability_packs (pack_code, version, status, gray_percent, description)
VALUES
    ('sql-governance', 'v1.0.0', 'published', 100, 'SQL 生成/审计/只读执行（Phase1 最小可运行版）'),
    ('metadata-ingest', 'v1.0.0', 'published', 100, '元数据抽取与描述生成（Phase1 最小可运行版）')
ON CONFLICT (pack_code, version) DO NOTHING;

INSERT INTO tool_registry (tool_code, tool_name, schema_json, required_role, audit_strategy, enabled)
VALUES
    (
        'sql_tool',
        'SQL Tool',
        '{"type":"object","properties":{"sql":{"type":"string"},"limit":{"type":"integer"},"dataset":{"type":"string"},"action":{"type":"string"}}}'::jsonb,
        'OPERATOR',
        'FULL',
        TRUE
    ),
    (
        'metadata_tool',
        'Metadata Tool',
        '{"type":"object","properties":{"dataset":{"type":"string"},"action":{"type":"string"}}}'::jsonb,
        'OPERATOR',
        'FULL',
        TRUE
    ),
    (
        'data_quality_tool',
        'Data Quality Tool',
        '{"type":"object","properties":{"rule":{"type":"string"},"dataset":{"type":"string"},"action":{"type":"string"},"targetColumn":{"type":"string"}}}'::jsonb,
        'OPERATOR',
        'FULL',
        TRUE
    )
ON CONFLICT (tool_code) DO UPDATE
SET
    tool_name = EXCLUDED.tool_name,
    schema_json = EXCLUDED.schema_json,
    required_role = EXCLUDED.required_role,
    audit_strategy = EXCLUDED.audit_strategy,
    enabled = EXCLUDED.enabled,
    updated_at = CURRENT_TIMESTAMP;

