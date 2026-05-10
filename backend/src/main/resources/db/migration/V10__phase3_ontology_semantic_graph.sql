-- 功能：Phase3 企业认知系统基础（Ontology + Semantic Graph）
-- 时间：2026-05-10
-- 作者：AxeXie

CREATE TABLE IF NOT EXISTS ontology_types (
    type_code VARCHAR(64) PRIMARY KEY,
    display_name VARCHAR(128) NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ontology_entities (
    id BIGSERIAL PRIMARY KEY,
    entity_code VARCHAR(96) NOT NULL UNIQUE,
    type_code VARCHAR(64) NOT NULL,
    name VARCHAR(256) NOT NULL,
    attributes JSONB NOT NULL DEFAULT '{}'::jsonb,
    source VARCHAR(64) NOT NULL DEFAULT 'manual',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_ontology_entities_type_code ON ontology_entities(type_code);

CREATE TABLE IF NOT EXISTS semantic_relations (
    id BIGSERIAL PRIMARY KEY,
    from_entity_code VARCHAR(96) NOT NULL,
    to_entity_code VARCHAR(96) NOT NULL,
    relation_type VARCHAR(64) NOT NULL,
    weight NUMERIC(6,2) NOT NULL DEFAULT 1.0,
    evidence JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (from_entity_code, to_entity_code, relation_type)
);

CREATE INDEX IF NOT EXISTS idx_semantic_relations_from ON semantic_relations(from_entity_code);
CREATE INDEX IF NOT EXISTS idx_semantic_relations_to ON semantic_relations(to_entity_code);
CREATE INDEX IF NOT EXISTS idx_semantic_relations_type ON semantic_relations(relation_type);

INSERT INTO ontology_types (type_code, display_name, description)
VALUES
    ('customer', '客户', '企业核心业务对象：客户'),
    ('contract', '合同', '企业核心业务对象：合同'),
    ('metric', '指标', '企业治理对象：指标'),
    ('dataset', '数据集', '企业数据资产：数据集/表'),
    ('org', '组织', '企业组织结构对象'),
    ('permission', '权限', '企业权限与访问对象'),
    ('asset', '资产', '企业数据资产对象')
ON CONFLICT (type_code) DO NOTHING;

INSERT INTO ontology_entities (entity_code, type_code, name, attributes, source)
VALUES
    ('dataset:customer_profile', 'dataset', 'customer_profile', '{"kind":"table","schema":"calm_app"}'::jsonb, 'seed'),
    ('metric:customer_profile_null_rate', 'metric', 'customer_profile.mobile_null_rate', '{"dataset":"customer_profile","column":"mobile"}'::jsonb, 'seed')
ON CONFLICT (entity_code) DO UPDATE
SET
    type_code = EXCLUDED.type_code,
    name = EXCLUDED.name,
    attributes = EXCLUDED.attributes,
    source = EXCLUDED.source,
    updated_at = CURRENT_TIMESTAMP;

INSERT INTO semantic_relations (from_entity_code, to_entity_code, relation_type, weight, evidence)
VALUES
    ('dataset:customer_profile', 'metric:customer_profile_null_rate', 'HAS_METRIC', 1.0, '{"source":"seed"}'::jsonb)
ON CONFLICT (from_entity_code, to_entity_code, relation_type) DO UPDATE
SET
    weight = EXCLUDED.weight,
    evidence = EXCLUDED.evidence;

