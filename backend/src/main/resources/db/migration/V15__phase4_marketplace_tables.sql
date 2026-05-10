CREATE TABLE IF NOT EXISTS market_items (
    item_code VARCHAR(96) PRIMARY KEY,
    kind VARCHAR(32) NOT NULL,
    name VARCHAR(256) NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    visibility VARCHAR(16) NOT NULL DEFAULT 'PUBLIC',
    org_code VARCHAR(64),
    current_version VARCHAR(32) NOT NULL DEFAULT '',
    created_by VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_market_items_kind ON market_items(kind);
CREATE INDEX IF NOT EXISTS idx_market_items_status ON market_items(status);
CREATE INDEX IF NOT EXISTS idx_market_items_org_code ON market_items(org_code);

CREATE TABLE IF NOT EXISTS market_releases (
    id BIGSERIAL PRIMARY KEY,
    item_code VARCHAR(96) NOT NULL,
    version VARCHAR(32) NOT NULL,
    manifest JSONB NOT NULL DEFAULT '{}'::jsonb,
    artifacts JSONB NOT NULL DEFAULT '{}'::jsonb,
    hash VARCHAR(128) NOT NULL DEFAULT '',
    signature TEXT NOT NULL DEFAULT '',
    status VARCHAR(16) NOT NULL DEFAULT 'PUBLISHED',
    created_by VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (item_code, version)
);

CREATE INDEX IF NOT EXISTS idx_market_releases_item_code ON market_releases(item_code);
CREATE INDEX IF NOT EXISTS idx_market_releases_status ON market_releases(status);

CREATE TABLE IF NOT EXISTS market_installs (
    id BIGSERIAL PRIMARY KEY,
    item_code VARCHAR(96) NOT NULL,
    org_code VARCHAR(64) NOT NULL,
    installed_version VARCHAR(32) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'INSTALLED',
    installed_by VARCHAR(64) NOT NULL DEFAULT 'system',
    installed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (item_code, org_code)
);

CREATE INDEX IF NOT EXISTS idx_market_installs_org_code ON market_installs(org_code);
CREATE INDEX IF NOT EXISTS idx_market_installs_item_code ON market_installs(item_code);

INSERT INTO market_items (item_code, kind, name, description, status, visibility, org_code, current_version, created_by)
SELECT
    'pack:' || pack_code AS item_code,
    'CAPABILITY_PACK' AS kind,
    pack_code AS name,
    COALESCE(description, '') AS description,
    'ACTIVE' AS status,
    'PUBLIC' AS visibility,
    NULL AS org_code,
    version AS current_version,
    'seed' AS created_by
FROM capability_packs
ON CONFLICT (item_code) DO NOTHING;

INSERT INTO market_items (item_code, kind, name, description, status, visibility, org_code, current_version, created_by)
SELECT
    'tool:' || tool_code AS item_code,
    'TOOL' AS kind,
    tool_name AS name,
    '' AS description,
    CASE WHEN enabled THEN 'ACTIVE' ELSE 'DISABLED' END AS status,
    'PUBLIC' AS visibility,
    NULL AS org_code,
    '' AS current_version,
    'seed' AS created_by
FROM tool_registry
ON CONFLICT (item_code) DO NOTHING;

