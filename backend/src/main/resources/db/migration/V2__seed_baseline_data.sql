-- 功能：Calm Phase1 MVP 基线数据初始化
-- 时间：2026-05-08
-- 作者：AxeXie

INSERT INTO users (username, display_name, role_code, locale)
VALUES
    ('admin', '平台管理员', 'ADMIN', 'zh-CN'),
    ('reviewer', '审批专员', 'REVIEWER', 'zh-CN')
ON CONFLICT (username) DO NOTHING;

INSERT INTO dictionary_entries (dict_type, dict_key, dict_value, locale, tags, status, version)
VALUES
    ('risk_level', 'LOW', '低风险', 'zh-CN', 'governance', 'ACTIVE', 1),
    ('risk_level', 'HIGH', '高风险', 'zh-CN', 'governance', 'ACTIVE', 1),
    ('risk_level', 'LOW', 'Low Risk', 'en-US', 'governance', 'ACTIVE', 1),
    ('risk_level', 'HIGH', 'High Risk', 'en-US', 'governance', 'ACTIVE', 1),
    ('opc_status', 'PENDING', '待执行', 'zh-CN', 'opc', 'ACTIVE', 1),
    ('opc_status', 'RUNNING', '执行中', 'zh-CN', 'opc', 'ACTIVE', 1),
    ('opc_status', 'DONE', '已完成', 'zh-CN', 'opc', 'ACTIVE', 1),
    ('opc_status', 'PENDING', 'Pending', 'en-US', 'opc', 'ACTIVE', 1),
    ('opc_status', 'RUNNING', 'Running', 'en-US', 'opc', 'ACTIVE', 1),
    ('opc_status', 'DONE', 'Done', 'en-US', 'opc', 'ACTIVE', 1)
ON CONFLICT (dict_type, dict_key, locale) DO NOTHING;

INSERT INTO system_configs (config_group, config_key, config_value, env, tenant_id, updated_by)
VALUES
    ('runtime', 'aiRuntimeTimeoutMs', '120000', 'dev', 'default', 'system'),
    ('opc', 'defaultRiskLevel', 'LOW', 'dev', 'default', 'system'),
    ('i18n', 'defaultLocale', 'zh-CN', 'dev', 'default', 'system')
ON CONFLICT (config_group, config_key, env, tenant_id) DO NOTHING;

INSERT INTO capability_packs (pack_code, version, status, gray_percent, description)
VALUES
    ('data-quality-fix', 'v1.0.0', 'published', 100, '数据质量修复基础能力包')
ON CONFLICT (pack_code, version) DO NOTHING;

