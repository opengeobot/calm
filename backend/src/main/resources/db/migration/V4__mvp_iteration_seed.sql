-- 功能：Calm MVP 第二轮迭代基线数据
-- 时间：2026-05-08
-- 作者：AxeXie

INSERT INTO dictionary_entries (dict_type, dict_key, dict_value, locale, tags, status, version)
VALUES
    ('opc_status', 'PENDING_APPROVAL', '待审批', 'zh-CN', 'opc', 'ACTIVE', 1),
    ('opc_status', 'APPROVED', '已审批', 'zh-CN', 'opc', 'ACTIVE', 1),
    ('opc_status', 'FAILED', '失败', 'zh-CN', 'opc', 'ACTIVE', 1),
    ('opc_status', 'REJECTED', '已拒绝', 'zh-CN', 'opc', 'ACTIVE', 1),
    ('opc_status', 'PENDING_APPROVAL', 'Pending Approval', 'en-US', 'opc', 'ACTIVE', 1),
    ('opc_status', 'APPROVED', 'Approved', 'en-US', 'opc', 'ACTIVE', 1),
    ('opc_status', 'FAILED', 'Failed', 'en-US', 'opc', 'ACTIVE', 1),
    ('opc_status', 'REJECTED', 'Rejected', 'en-US', 'opc', 'ACTIVE', 1)
ON CONFLICT (dict_type, dict_key, locale) DO NOTHING;

INSERT INTO tool_registry (tool_code, tool_name, schema_json, required_role, audit_strategy, enabled)
VALUES
    ('data_quality_tool', 'Data Quality Tool', '{"type":"object","properties":{"rule":{"type":"string"},"dataset":{"type":"string"},"action":{"type":"string"}}}'::jsonb, 'OPERATOR', 'FULL', TRUE),
    ('lineage_tool', 'Lineage Tool', '{"type":"object","properties":{"dataset":{"type":"string"}}}'::jsonb, 'REVIEWER', 'FULL', TRUE)
ON CONFLICT (tool_code) DO NOTHING;

INSERT INTO memory_documents (memory_type, title, content, tags, source, created_by)
VALUES
    ('SOP', '空值修复SOP', '先识别字段空值比例，再根据业务规则回填默认值，最后验证指标恢复。', 'quality,sop,null_check', 'seed', 'system'),
    ('CASE', '客户画像空值案例', '历史案例显示 customer_profile 表 mobile 字段可用脱敏占位符回填。', 'quality,case,customer_profile', 'seed', 'system')
ON CONFLICT DO NOTHING;

INSERT INTO evaluation_rules (
    rule_code, success_rate_min, manual_correction_rate_max, duration_ms_max, quality_improvement_min, risk_events_max, enabled, updated_by
)
VALUES
    ('DEFAULT_RULE', 95, 20, 10000, 20, 0, TRUE, 'system')
ON CONFLICT (rule_code) DO NOTHING;
