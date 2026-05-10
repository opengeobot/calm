DO $$
BEGIN
  IF EXISTS (
    SELECT 1
    FROM information_schema.columns
    WHERE table_name = 'market_items' AND column_name = 'item_type'
  ) THEN
    IF NOT EXISTS (
      SELECT 1
      FROM information_schema.columns
      WHERE table_name = 'market_items' AND column_name = 'kind'
    ) THEN
      ALTER TABLE market_items ADD COLUMN kind VARCHAR(32);
    END IF;
    UPDATE market_items
    SET kind = CASE
      WHEN item_type = 'PACK' THEN 'CAPABILITY_PACK'
      WHEN item_type = 'TOOL' THEN 'TOOL'
      ELSE COALESCE(kind, item_type)
    END
    WHERE kind IS NULL OR kind = '';

    IF NOT EXISTS (
      SELECT 1
      FROM information_schema.columns
      WHERE table_name = 'market_items' AND column_name = 'org_code'
    ) THEN
      ALTER TABLE market_items ADD COLUMN org_code VARCHAR(64);
    END IF;

    IF NOT EXISTS (
      SELECT 1
      FROM information_schema.columns
      WHERE table_name = 'market_items' AND column_name = 'current_version'
    ) THEN
      ALTER TABLE market_items ADD COLUMN current_version VARCHAR(32) NOT NULL DEFAULT '';
    END IF;
    UPDATE market_items
    SET current_version = COALESCE(latest_version, '')
    WHERE (current_version IS NULL OR current_version = '') AND latest_version IS NOT NULL;
  END IF;
END
$$;

DO $$
BEGIN
  IF EXISTS (
    SELECT 1
    FROM information_schema.tables
    WHERE table_name = 'market_releases'
  ) THEN
    IF NOT EXISTS (
      SELECT 1
      FROM information_schema.columns
      WHERE table_name = 'market_releases' AND column_name = 'artifacts'
    ) THEN
      ALTER TABLE market_releases ADD COLUMN artifacts JSONB NOT NULL DEFAULT '{}'::jsonb;
    END IF;
    IF EXISTS (
      SELECT 1
      FROM information_schema.columns
      WHERE table_name = 'market_releases' AND column_name = 'artifact_url'
    ) THEN
      UPDATE market_releases
      SET artifacts = CASE
        WHEN artifacts = '{}'::jsonb THEN jsonb_build_object('url', artifact_url)
        ELSE artifacts
      END;
    END IF;

    IF NOT EXISTS (
      SELECT 1
      FROM information_schema.columns
      WHERE table_name = 'market_releases' AND column_name = 'hash'
    ) THEN
      ALTER TABLE market_releases ADD COLUMN hash VARCHAR(128) NOT NULL DEFAULT '';
    END IF;
    IF EXISTS (
      SELECT 1
      FROM information_schema.columns
      WHERE table_name = 'market_releases' AND column_name = 'artifact_hash'
    ) THEN
      UPDATE market_releases
      SET hash = CASE
        WHEN hash = '' THEN COALESCE(artifact_hash, '')
        ELSE hash
      END;
    END IF;

    IF NOT EXISTS (
      SELECT 1
      FROM information_schema.columns
      WHERE table_name = 'market_releases' AND column_name = 'signature'
    ) THEN
      ALTER TABLE market_releases ADD COLUMN signature TEXT NOT NULL DEFAULT '';
    END IF;
  END IF;
END
$$;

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

DO $$
BEGIN
  IF EXISTS (
    SELECT 1
    FROM information_schema.tables
    WHERE table_name = 'market_installations'
  ) THEN
    INSERT INTO market_installs (item_code, org_code, installed_version, status, installed_by, installed_at, updated_at)
    SELECT item_code, org_code, version, status, installed_by, installed_at, updated_at
    FROM market_installations
    ON CONFLICT (item_code, org_code) DO NOTHING;
  END IF;
END
$$;

CREATE INDEX IF NOT EXISTS idx_market_items_kind ON market_items(kind);
CREATE INDEX IF NOT EXISTS idx_market_items_status ON market_items(status);
CREATE INDEX IF NOT EXISTS idx_market_items_org_code ON market_items(org_code);
CREATE INDEX IF NOT EXISTS idx_market_releases_item_code ON market_releases(item_code);
CREATE INDEX IF NOT EXISTS idx_market_releases_status ON market_releases(status);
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
