-- 功能：Phase3 图蒸馏基础类型（Job/Pack/Tool/Memory）
-- 时间：2026-05-10
-- 作者：AxeXie

INSERT INTO ontology_types (type_code, display_name, description)
VALUES
    ('opc_job', 'OPC任务', 'OPC 执行任务（用于执行证据与关系蒸馏）'),
    ('capability_pack', '能力包', '能力包版本实体'),
    ('tool', '工具', '平台工具注册实体'),
    ('memory', '记忆', '企业记忆文档实体')
ON CONFLICT (type_code) DO NOTHING;

