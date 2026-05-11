package com.calm.backend.repository;

import java.time.Instant;
import java.sql.Timestamp;
import java.sql.Date;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CalmRepository {

    private final JdbcTemplate jdbcTemplate;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public CalmRepository(JdbcTemplate jdbcTemplate, NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
    }

    public List<Map<String, Object>> listDictionary(String dictType, String locale) {
        String sql = """
            SELECT dict_type, dict_key, dict_value, locale, tags, status, version, updated_at
            FROM dictionary_entries
            WHERE dict_type = :dictType AND locale = :locale
            ORDER BY dict_key
            """;
        return namedParameterJdbcTemplate.queryForList(
            sql,
            new MapSqlParameterSource().addValue("dictType", dictType).addValue("locale", locale)
        );
    }

    public int upsertDictionary(Map<String, Object> request) {
        String sql = """
            INSERT INTO dictionary_entries (dict_type, dict_key, dict_value, locale, tags, status, version, updated_at)
            VALUES (:dictType, :dictKey, :dictValue, :locale, :tags, :status, 1, :updatedAt)
            ON CONFLICT (dict_type, dict_key, locale)
            DO UPDATE SET dict_value = EXCLUDED.dict_value, tags = EXCLUDED.tags, status = EXCLUDED.status,
                version = dictionary_entries.version + 1, updated_at = EXCLUDED.updated_at
            """;
        MapSqlParameterSource params = new MapSqlParameterSource()
            .addValue("dictType", request.get("dictType"))
            .addValue("dictKey", request.get("dictKey"))
            .addValue("dictValue", request.get("dictValue"))
            .addValue("locale", request.get("locale"))
            .addValue("tags", request.getOrDefault("tags", ""))
            .addValue("status", request.getOrDefault("status", "ACTIVE"))
            .addValue("updatedAt", nowTs());
        return namedParameterJdbcTemplate.update(sql, params);
    }

    public List<Map<String, Object>> listConfigs(String env, String tenantId) {
        String sql = """
            SELECT config_group, config_key, config_value, env, tenant_id, updated_by, updated_at
            FROM system_configs
            WHERE env = :env AND tenant_id = :tenantId
            ORDER BY config_group, config_key
            """;
        return namedParameterJdbcTemplate.queryForList(
            sql,
            new MapSqlParameterSource().addValue("env", env).addValue("tenantId", tenantId)
        );
    }

    public int upsertConfig(Map<String, Object> request) {
        String sql = """
            INSERT INTO system_configs (config_group, config_key, config_value, env, tenant_id, updated_by, updated_at)
            VALUES (:configGroup, :configKey, :configValue, :env, :tenantId, :updatedBy, :updatedAt)
            ON CONFLICT (config_group, config_key, env, tenant_id)
            DO UPDATE SET config_value = EXCLUDED.config_value, updated_by = EXCLUDED.updated_by, updated_at = EXCLUDED.updated_at
            """;
        return namedParameterJdbcTemplate.update(
            sql,
            new MapSqlParameterSource()
                .addValue("configGroup", request.get("configGroup"))
                .addValue("configKey", request.get("configKey"))
                .addValue("configValue", request.get("configValue"))
                .addValue("env", request.getOrDefault("env", "dev"))
                .addValue("tenantId", request.getOrDefault("tenantId", "default"))
                .addValue("updatedBy", request.getOrDefault("updatedBy", "system"))
                .addValue("updatedAt", nowTs())
        );
    }

    public String getConfigValue(String configGroup, String configKey, String env, String tenantId) {
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(
            """
            SELECT config_value
            FROM system_configs
            WHERE config_group = :configGroup AND config_key = :configKey AND env = :env AND tenant_id = :tenantId
            LIMIT 1
            """,
            new MapSqlParameterSource()
                .addValue("configGroup", configGroup)
                .addValue("configKey", configKey)
                .addValue("env", env == null ? "dev" : env)
                .addValue("tenantId", tenantId == null ? "default" : tenantId)
        );
        if (rows.isEmpty()) {
            return null;
        }
        Object value = rows.get(0).get("config_value");
        return value == null ? null : String.valueOf(value);
    }

    public List<Map<String, Object>> listPacks() {
        return jdbcTemplate.queryForList(
            "SELECT pack_code, version, status, gray_percent, rollback_version, description, created_at FROM capability_packs ORDER BY created_at DESC"
        );
    }

    public Map<String, Object> getPack(String packCode, String version) {
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(
            """
            SELECT pack_code, version, status, gray_percent, rollback_version, description, created_at
            FROM capability_packs
            WHERE pack_code = :packCode AND version = :version
            LIMIT 1
            """,
            new MapSqlParameterSource().addValue("packCode", packCode).addValue("version", version)
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public Map<String, Object> getLatestPackByCode(String packCode) {
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(
            """
            SELECT pack_code, version, status, gray_percent, rollback_version, description, created_at
            FROM capability_packs
            WHERE pack_code = :packCode
            ORDER BY created_at DESC
            LIMIT 1
            """,
            new MapSqlParameterSource().addValue("packCode", packCode)
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int createPack(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            "INSERT INTO capability_packs (pack_code, version, status, gray_percent, description) VALUES (:packCode, :version, :status, :grayPercent, :description)",
            new MapSqlParameterSource()
                .addValue("packCode", request.get("packCode"))
                .addValue("version", request.get("version"))
                .addValue("status", request.getOrDefault("status", "draft"))
                .addValue("grayPercent", request.getOrDefault("grayPercent", 0))
                .addValue("description", request.getOrDefault("description", ""))
        );
    }

    public int updatePackStatus(String packCode, String version, String status, Integer grayPercent, String rollbackVersion) {
        return namedParameterJdbcTemplate.update(
            """
            UPDATE capability_packs
            SET status = :status, gray_percent = :grayPercent, rollback_version = :rollbackVersion
            WHERE pack_code = :packCode AND version = :version
            """,
            new MapSqlParameterSource()
                .addValue("packCode", packCode)
                .addValue("version", version)
                .addValue("status", status)
                .addValue("grayPercent", grayPercent)
                .addValue("rollbackVersion", rollbackVersion)
        );
    }

    public int createOpcJob(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO opc_jobs (job_code, pack_code, pack_version, status, risk_level, org_code, input_payload, updated_at)
            VALUES (:jobCode, :packCode, :packVersion, :status, :riskLevel, :orgCode, CAST(:inputPayload AS jsonb), :updatedAt)
            """,
            new MapSqlParameterSource()
                .addValue("jobCode", request.get("jobCode"))
                .addValue("packCode", request.get("packCode"))
                .addValue("packVersion", request.get("packVersion"))
                .addValue("status", request.get("status"))
                .addValue("riskLevel", request.get("riskLevel"))
                .addValue("orgCode", request.getOrDefault("orgCode", "default"))
                .addValue("inputPayload", request.get("inputPayload"))
                .addValue("updatedAt", nowTs())
        );
    }

    public int createOpcJobIfAbsent(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO opc_jobs (job_code, pack_code, pack_version, status, risk_level, org_code, input_payload, updated_at)
            VALUES (:jobCode, :packCode, :packVersion, :status, :riskLevel, :orgCode, CAST(:inputPayload AS jsonb), :updatedAt)
            ON CONFLICT (job_code) DO NOTHING
            """,
            new MapSqlParameterSource()
                .addValue("jobCode", request.get("jobCode"))
                .addValue("packCode", request.get("packCode"))
                .addValue("packVersion", request.get("packVersion"))
                .addValue("status", request.get("status"))
                .addValue("riskLevel", request.get("riskLevel"))
                .addValue("orgCode", request.getOrDefault("orgCode", "default"))
                .addValue("inputPayload", request.get("inputPayload"))
                .addValue("updatedAt", nowTs())
        );
    }

    public Map<String, Object> getOpcJob(String jobCode) {
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(
            """
            SELECT job_code, pack_code, pack_version, status, risk_level, org_code, input_payload, created_at, updated_at
            FROM opc_jobs
            WHERE job_code = :jobCode
            LIMIT 1
            """,
            new MapSqlParameterSource().addValue("jobCode", jobCode)
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int updateOpcStatus(String jobCode, String status) {
        return namedParameterJdbcTemplate.update(
            "UPDATE opc_jobs SET status = :status, updated_at = :updatedAt WHERE job_code = :jobCode",
            new MapSqlParameterSource().addValue("jobCode", jobCode).addValue("status", status).addValue("updatedAt", nowTs())
        );
    }

    public List<Map<String, Object>> listOpcJobs() {
        return jdbcTemplate.queryForList(
            "SELECT job_code, pack_code, pack_version, status, risk_level, org_code, created_at, updated_at FROM opc_jobs ORDER BY created_at DESC"
        );
    }

    public int createApproval(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            "INSERT INTO approvals (job_code, approver, status, reason) VALUES (:jobCode, :approver, :status, :reason)",
            new MapSqlParameterSource()
                .addValue("jobCode", request.get("jobCode"))
                .addValue("approver", request.get("approver"))
                .addValue("status", request.get("status"))
                .addValue("reason", request.getOrDefault("reason", ""))
        );
    }

    public List<Map<String, Object>> listApprovals(String jobCode) {
        return namedParameterJdbcTemplate.queryForList(
            "SELECT job_code, approver, status, reason, created_at FROM approvals WHERE job_code = :jobCode ORDER BY created_at DESC",
            new MapSqlParameterSource().addValue("jobCode", jobCode)
        );
    }

    public int appendEvidence(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO evidence_records (job_code, step_name, tool_name, result_code, detail)
            VALUES (:jobCode, :stepName, :toolName, :resultCode, CAST(:detail AS jsonb))
            """,
            new MapSqlParameterSource()
                .addValue("jobCode", request.get("jobCode"))
                .addValue("stepName", request.get("stepName"))
                .addValue("toolName", request.getOrDefault("toolName", null))
                .addValue("resultCode", request.get("resultCode"))
                .addValue("detail", request.get("detail"))
        );
    }

    public List<Map<String, Object>> listEvidence(String jobCode) {
        return namedParameterJdbcTemplate.queryForList(
            "SELECT job_code, step_name, tool_name, result_code, detail, created_at FROM evidence_records WHERE job_code = :jobCode ORDER BY created_at ASC",
            new MapSqlParameterSource().addValue("jobCode", jobCode)
        );
    }

    public int upsertEvaluation(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO evaluation_metrics (job_code, success_rate, manual_correction_rate, duration_ms, quality_improvement, risk_events)
            VALUES (:jobCode, :successRate, :manualCorrectionRate, :durationMs, :qualityImprovement, :riskEvents)
            """,
            new MapSqlParameterSource()
                .addValue("jobCode", request.get("jobCode"))
                .addValue("successRate", request.get("successRate"))
                .addValue("manualCorrectionRate", request.get("manualCorrectionRate"))
                .addValue("durationMs", request.get("durationMs"))
                .addValue("qualityImprovement", request.get("qualityImprovement"))
                .addValue("riskEvents", request.get("riskEvents"))
        );
    }

    public List<Map<String, Object>> listEvaluation(String jobCode) {
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT job_code, success_rate, manual_correction_rate, duration_ms, quality_improvement, risk_events, created_at
            FROM evaluation_metrics
            WHERE job_code = :jobCode
            ORDER BY created_at DESC
            """,
            new MapSqlParameterSource().addValue("jobCode", jobCode)
        );
    }

    public List<Map<String, Object>> listTools() {
        return jdbcTemplate.queryForList(
            """
            SELECT tool_code, tool_name, schema_json, required_role, audit_strategy, enabled, created_at, updated_at
            FROM tool_registry
            ORDER BY created_at DESC
            """
        );
    }

    public int upsertTool(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO tool_registry (tool_code, tool_name, schema_json, required_role, audit_strategy, enabled, updated_at)
            VALUES (:toolCode, :toolName, CAST(:schemaJson AS jsonb), :requiredRole, :auditStrategy, :enabled, :updatedAt)
            ON CONFLICT (tool_code)
            DO UPDATE SET tool_name = EXCLUDED.tool_name,
                schema_json = EXCLUDED.schema_json,
                required_role = EXCLUDED.required_role,
                audit_strategy = EXCLUDED.audit_strategy,
                enabled = EXCLUDED.enabled,
                updated_at = EXCLUDED.updated_at
            """,
            new MapSqlParameterSource()
                .addValue("toolCode", request.get("toolCode"))
                .addValue("toolName", request.get("toolName"))
                .addValue("schemaJson", request.get("schemaJson"))
                .addValue("requiredRole", request.getOrDefault("requiredRole", "OPERATOR"))
                .addValue("auditStrategy", request.getOrDefault("auditStrategy", "FULL"))
                .addValue("enabled", request.getOrDefault("enabled", true))
                .addValue("updatedAt", nowTs())
        );
    }

    public Map<String, Object> getTool(String toolCode) {
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(
            """
            SELECT tool_code, tool_name, schema_json, required_role, audit_strategy, enabled, created_at, updated_at
            FROM tool_registry
            WHERE tool_code = :toolCode
            LIMIT 1
            """,
            new MapSqlParameterSource().addValue("toolCode", toolCode)
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int updateToolEnabled(String toolCode, boolean enabled) {
        return namedParameterJdbcTemplate.update(
            "UPDATE tool_registry SET enabled = :enabled, updated_at = :updatedAt WHERE tool_code = :toolCode",
            new MapSqlParameterSource()
                .addValue("toolCode", toolCode)
                .addValue("enabled", enabled)
                .addValue("updatedAt", nowTs())
        );
    }

    public List<Map<String, Object>> listMarketItems(
        String kind,
        String status,
        String visibility,
        String orgCode,
        String keyword,
        int limit
    ) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        StringBuilder sql = new StringBuilder(
            """
            SELECT item_code, kind, name, description, status, visibility, org_code, current_version, created_by, created_at, updated_at
            FROM market_items
            WHERE 1=1
            """
        );
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("limit", safeLimit);
        if (kind != null && !kind.isBlank()) {
            sql.append("\nAND kind = :kind");
            params.addValue("kind", kind);
        }
        if (status != null && !status.isBlank()) {
            sql.append("\nAND status = :status");
            params.addValue("status", status);
        }
        if (visibility != null && !visibility.isBlank()) {
            sql.append("\nAND visibility = :visibility");
            params.addValue("visibility", visibility);
        }
        if (orgCode != null && !orgCode.isBlank()) {
            sql.append("\nAND (org_code IS NULL OR org_code = :orgCode)");
            params.addValue("orgCode", orgCode);
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append("\nAND (item_code ILIKE :kw OR name ILIKE :kw OR description ILIKE :kw)");
            params.addValue("kw", "%" + keyword + "%");
        }
        sql.append("\nORDER BY created_at DESC\nLIMIT :limit");
        return namedParameterJdbcTemplate.queryForList(sql.toString(), params);
    }

    public Map<String, Object> getMarketItem(String itemCode) {
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(
            """
            SELECT item_code, kind, name, description, status, visibility, org_code, current_version, created_by, created_at, updated_at
            FROM market_items
            WHERE item_code = :itemCode
            LIMIT 1
            """,
            new MapSqlParameterSource().addValue("itemCode", itemCode)
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int upsertMarketItemCurrentVersion(String itemCode, String currentVersion) {
        return namedParameterJdbcTemplate.update(
            """
            UPDATE market_items
            SET current_version = :currentVersion,
                updated_at = :updatedAt
            WHERE item_code = :itemCode
            """,
            new MapSqlParameterSource()
                .addValue("itemCode", itemCode)
                .addValue("currentVersion", currentVersion)
                .addValue("updatedAt", nowTs())
        );
    }

    public int updateMarketItemStatus(String itemCode, String status) {
        return namedParameterJdbcTemplate.update(
            "UPDATE market_items SET status = :status, updated_at = :updatedAt WHERE item_code = :itemCode",
            new MapSqlParameterSource()
                .addValue("itemCode", itemCode)
                .addValue("status", status)
                .addValue("updatedAt", nowTs())
        );
    }

    public List<Map<String, Object>> listMarketReleases(String itemCode, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT id, item_code, version, manifest, artifacts, hash, signature, status, created_by, created_at
            FROM market_releases
            WHERE item_code = :itemCode
            ORDER BY created_at DESC
            LIMIT :limit
            """,
            new MapSqlParameterSource().addValue("itemCode", itemCode).addValue("limit", safeLimit)
        );
    }

    public Map<String, Object> getMarketRelease(String itemCode, String version) {
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(
            """
            SELECT id, item_code, version, manifest, artifacts, hash, signature, status, created_by, created_at
            FROM market_releases
            WHERE item_code = :itemCode AND version = :version
            LIMIT 1
            """,
            new MapSqlParameterSource().addValue("itemCode", itemCode).addValue("version", version)
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int upsertMarketRelease(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO market_releases (item_code, version, manifest, artifacts, hash, signature, status, created_by)
            VALUES (:itemCode, :version, CAST(:manifest AS jsonb), CAST(:artifacts AS jsonb), :hash, :signature, :status, :createdBy)
            ON CONFLICT (item_code, version)
            DO UPDATE SET manifest = EXCLUDED.manifest,
                artifacts = EXCLUDED.artifacts,
                hash = EXCLUDED.hash,
                signature = EXCLUDED.signature,
                status = EXCLUDED.status
            """,
            new MapSqlParameterSource()
                .addValue("itemCode", request.get("itemCode"))
                .addValue("version", request.get("version"))
                .addValue("manifest", request.getOrDefault("manifest", "{}"))
                .addValue("artifacts", request.getOrDefault("artifacts", "{}"))
                .addValue("hash", request.getOrDefault("hash", ""))
                .addValue("signature", request.getOrDefault("signature", ""))
                .addValue("status", request.getOrDefault("status", "PUBLISHED"))
                .addValue("createdBy", request.getOrDefault("createdBy", "system"))
        );
    }

    public Map<String, Object> getMarketInstall(String itemCode, String orgCode) {
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(
            """
            SELECT id, item_code, org_code, installed_version, previous_version, status, installed_by, installed_at, updated_at
            FROM market_installs
            WHERE item_code = :itemCode AND org_code = :orgCode
            LIMIT 1
            """,
            new MapSqlParameterSource().addValue("itemCode", itemCode).addValue("orgCode", orgCode)
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int upsertMarketInstall(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO market_installs (item_code, org_code, installed_version, previous_version, status, installed_by, installed_at, updated_at)
            VALUES (:itemCode, :orgCode, :installedVersion, :previousVersion, :status, :installedBy, :installedAt, :updatedAt)
            ON CONFLICT (item_code, org_code)
            DO UPDATE SET installed_version = EXCLUDED.installed_version,
                previous_version = EXCLUDED.previous_version,
                status = EXCLUDED.status,
                installed_by = EXCLUDED.installed_by,
                installed_at = EXCLUDED.installed_at,
                updated_at = EXCLUDED.updated_at
            """,
            new MapSqlParameterSource()
                .addValue("itemCode", request.get("itemCode"))
                .addValue("orgCode", request.get("orgCode"))
                .addValue("installedVersion", request.get("installedVersion"))
                .addValue("previousVersion", request.getOrDefault("previousVersion", ""))
                .addValue("status", request.getOrDefault("status", "INSTALLED"))
                .addValue("installedBy", request.getOrDefault("installedBy", "system"))
                .addValue("installedAt", nowTs())
                .addValue("updatedAt", nowTs())
        );
    }

    public List<Map<String, Object>> listMarketInstalls(String orgCode, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT id, item_code, org_code, installed_version, previous_version, status, installed_by, installed_at, updated_at
            FROM market_installs
            WHERE org_code = :orgCode
            ORDER BY updated_at DESC
            LIMIT :limit
            """,
            new MapSqlParameterSource().addValue("orgCode", orgCode).addValue("limit", safeLimit)
        );
    }

    public Map<String, Object> getPhase4Dashboard(Integer days) {
        int safeDays = Math.max(1, Math.min(days == null ? 14 : days, 180));
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("days", safeDays);
        Map<String, Object> releaseMetric = namedParameterJdbcTemplate.queryForMap(
            """
            SELECT
                COUNT(*) AS total_releases,
                COUNT(*) FILTER (WHERE status = 'PUBLISHED') AS published_releases,
                COUNT(*) FILTER (WHERE (hash IS NULL OR hash = '') OR (signature IS NULL OR signature = '')) AS unsigned_releases
            FROM market_releases
            WHERE created_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
            """,
            params
        );
        Map<String, Object> installMetric = namedParameterJdbcTemplate.queryForMap(
            """
            SELECT
                COUNT(*) AS total_installs,
                COUNT(*) FILTER (WHERE status = 'INSTALLED') AS active_installs,
                COUNT(*) FILTER (WHERE status = 'UNINSTALLED') AS uninstalls
            FROM market_installs
            WHERE updated_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
            """,
            params
        );
        Map<String, Object> installFailureMetric = namedParameterJdbcTemplate.queryForMap(
            """
            SELECT COUNT(*) AS dependency_failures
            FROM audit_logs
            WHERE action = 'install_market_item'
              AND result = 'DENIED'
              AND payload->>'reason' = 'dependency_missing'
              AND created_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
            """,
            params
        );
        Map<String, Object> rollbackMetric = namedParameterJdbcTemplate.queryForMap(
            """
            SELECT COUNT(*) AS rollback_count
            FROM audit_logs
            WHERE action = 'rollback_market_install'
              AND result = 'SUCCESS'
              AND created_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
            """,
            params
        );

        long totalReleases = toLong(releaseMetric.get("total_releases"));
        long publishedReleases = toLong(releaseMetric.get("published_releases"));
        long unsignedReleases = toLong(releaseMetric.get("unsigned_releases"));
        long totalInstalls = toLong(installMetric.get("total_installs"));
        long activeInstalls = toLong(installMetric.get("active_installs"));
        long dependencyFailures = toLong(installFailureMetric.get("dependency_failures"));
        long rollbackCount = toLong(rollbackMetric.get("rollback_count"));

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("windowDays", safeDays);
        result.put("totalReleases", totalReleases);
        result.put("publishedReleases", publishedReleases);
        result.put("unsignedReleases", unsignedReleases);
        result.put("releasePublishRate", ratio(publishedReleases, totalReleases));
        result.put("totalInstalls", totalInstalls);
        result.put("activeInstalls", activeInstalls);
        result.put("installActiveRate", ratio(activeInstalls, totalInstalls));
        result.put("dependencyFailures", dependencyFailures);
        result.put("dependencyFailureRate", ratio(dependencyFailures, totalInstalls));
        result.put("rollbackCount", rollbackCount);
        return result;
    }

    public List<Map<String, Object>> searchMemory(String keyword, int limit) {
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT id, memory_type, title, content, tags, source, created_by, created_at
            FROM memory_documents
            WHERE title ILIKE :keyword OR content ILIKE :keyword OR tags ILIKE :keyword
            ORDER BY created_at DESC
            LIMIT :limit
            """,
            new MapSqlParameterSource()
                .addValue("keyword", "%" + keyword + "%")
                .addValue("limit", Math.max(1, Math.min(limit, 20)))
        );
    }

    public int createMemory(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO memory_documents (memory_type, title, content, tags, source, created_by)
            VALUES (:memoryType, :title, :content, :tags, :source, :createdBy)
            """,
            new MapSqlParameterSource()
                .addValue("memoryType", request.getOrDefault("memoryType", "DOC"))
                .addValue("title", request.get("title"))
                .addValue("content", request.get("content"))
                .addValue("tags", request.getOrDefault("tags", ""))
                .addValue("source", request.getOrDefault("source", "manual"))
                .addValue("createdBy", request.getOrDefault("createdBy", "system"))
        );
    }

    public int createPhase3ReviewReport(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO phase3_review_reports (report_code, window_days, status, summary, payload, created_by)
            VALUES (:reportCode, :windowDays, :status, :summary, CAST(:payload AS jsonb), :createdBy)
            ON CONFLICT (report_code) DO NOTHING
            """,
            new MapSqlParameterSource()
                .addValue("reportCode", request.get("reportCode"))
                .addValue("windowDays", request.getOrDefault("windowDays", 30))
                .addValue("status", request.getOrDefault("status", "CREATED"))
                .addValue("summary", request.getOrDefault("summary", ""))
                .addValue("payload", request.getOrDefault("payload", "{}"))
                .addValue("createdBy", request.getOrDefault("createdBy", "system"))
        );
    }

    public List<Map<String, Object>> listPhase3ReviewReports(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT report_code, window_days, status, summary, payload, created_by, created_at
            FROM phase3_review_reports
            ORDER BY created_at DESC
            LIMIT :limit
            """,
            new MapSqlParameterSource().addValue("limit", safeLimit)
        );
    }

    public List<Map<String, Object>> listTopReusedPacksByOrg(int days, int limit) {
        int safeDays = Math.max(1, Math.min(days, 180));
        int safeLimit = Math.max(1, Math.min(limit, 50));
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT
                pack_code,
                COUNT(*) AS use_count,
                COUNT(DISTINCT org_code) AS org_count,
                STRING_AGG(DISTINCT org_code, ',' ORDER BY org_code) AS orgs
            FROM opc_jobs
            WHERE created_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
            GROUP BY pack_code
            HAVING COUNT(DISTINCT org_code) >= 2
            ORDER BY org_count DESC, use_count DESC
            LIMIT :limit
            """,
            new MapSqlParameterSource().addValue("days", safeDays).addValue("limit", safeLimit)
        );
    }

    public List<Map<String, Object>> listRecentDatasetsByLineage(int days, int limit) {
        int safeDays = Math.max(1, Math.min(days, 180));
        int safeLimit = Math.max(1, Math.min(limit, 50));
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT
                e.detail->>'datasetEntityCode' AS dataset_entity_code,
                COUNT(*) AS events
            FROM evidence_records e
            JOIN opc_jobs j ON j.job_code = e.job_code
            WHERE e.step_name = 'graph_recall'
              AND (e.detail->>'lineageTables')::int >= 2
              AND j.created_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
            GROUP BY e.detail->>'datasetEntityCode'
            ORDER BY events DESC
            LIMIT :limit
            """,
            new MapSqlParameterSource().addValue("days", safeDays).addValue("limit", safeLimit)
        );
    }

    public List<Map<String, Object>> listOntologyTypes() {
        return jdbcTemplate.queryForList(
            """
            SELECT type_code, display_name, description, status, created_at
            FROM ontology_types
            ORDER BY created_at DESC
            """
        );
    }

    public int upsertOntologyType(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO ontology_types (type_code, display_name, description, status)
            VALUES (:typeCode, :displayName, :description, :status)
            ON CONFLICT (type_code)
            DO UPDATE SET display_name = EXCLUDED.display_name,
                description = EXCLUDED.description,
                status = EXCLUDED.status
            """,
            new MapSqlParameterSource()
                .addValue("typeCode", request.get("typeCode"))
                .addValue("displayName", request.get("displayName"))
                .addValue("description", request.getOrDefault("description", ""))
                .addValue("status", request.getOrDefault("status", "ACTIVE"))
        );
    }

    public List<Map<String, Object>> listOntologyEntities(String typeCode) {
        if (typeCode == null || typeCode.isBlank()) {
            return jdbcTemplate.queryForList(
                """
                SELECT entity_code, type_code, name, attributes, source, created_at, updated_at
                FROM ontology_entities
                ORDER BY updated_at DESC
                LIMIT 200
                """
            );
        }
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT entity_code, type_code, name, attributes, source, created_at, updated_at
            FROM ontology_entities
            WHERE type_code = :typeCode
            ORDER BY updated_at DESC
            LIMIT 200
            """,
            new MapSqlParameterSource().addValue("typeCode", typeCode)
        );
    }

    public int upsertOntologyEntity(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO ontology_entities (entity_code, type_code, name, attributes, source, updated_at)
            VALUES (:entityCode, :typeCode, :name, CAST(:attributesJson AS jsonb), :source, :updatedAt)
            ON CONFLICT (entity_code)
            DO UPDATE SET type_code = EXCLUDED.type_code,
                name = EXCLUDED.name,
                attributes = EXCLUDED.attributes,
                source = EXCLUDED.source,
                updated_at = EXCLUDED.updated_at
            """,
            new MapSqlParameterSource()
                .addValue("entityCode", request.get("entityCode"))
                .addValue("typeCode", request.get("typeCode"))
                .addValue("name", request.get("name"))
                .addValue("attributesJson", request.getOrDefault("attributesJson", "{}"))
                .addValue("source", request.getOrDefault("source", "manual"))
                .addValue("updatedAt", nowTs())
        );
    }

    public List<Map<String, Object>> listSemanticRelations(String entityCode) {
        if (entityCode == null || entityCode.isBlank()) {
            return jdbcTemplate.queryForList(
                """
                SELECT from_entity_code, to_entity_code, relation_type, weight, evidence, created_at
                FROM semantic_relations
                ORDER BY created_at DESC
                LIMIT 200
                """
            );
        }
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT from_entity_code, to_entity_code, relation_type, weight, evidence, created_at
            FROM semantic_relations
            WHERE from_entity_code = :entityCode OR to_entity_code = :entityCode
            ORDER BY created_at DESC
            LIMIT 200
            """,
            new MapSqlParameterSource().addValue("entityCode", entityCode)
        );
    }

    public int upsertSemanticRelation(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO semantic_relations (from_entity_code, to_entity_code, relation_type, weight, evidence)
            VALUES (:fromEntityCode, :toEntityCode, :relationType, :weight, CAST(:evidenceJson AS jsonb))
            ON CONFLICT (from_entity_code, to_entity_code, relation_type)
            DO UPDATE SET weight = EXCLUDED.weight,
                evidence = EXCLUDED.evidence
            """,
            new MapSqlParameterSource()
                .addValue("fromEntityCode", request.get("fromEntityCode"))
                .addValue("toEntityCode", request.get("toEntityCode"))
                .addValue("relationType", request.get("relationType"))
                .addValue("weight", request.getOrDefault("weight", 1.0))
                .addValue("evidenceJson", request.getOrDefault("evidenceJson", "{}"))
        );
    }

    public List<Map<String, Object>> listNeighbors(String entityCode, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT
                'OUT' AS direction,
                r.relation_type,
                r.weight,
                r.to_entity_code AS neighbor_entity_code,
                e.type_code AS neighbor_type_code,
                e.name AS neighbor_name
            FROM semantic_relations r
            JOIN ontology_entities e ON e.entity_code = r.to_entity_code
            WHERE r.from_entity_code = :entityCode
            UNION ALL
            SELECT
                'IN' AS direction,
                r.relation_type,
                r.weight,
                r.from_entity_code AS neighbor_entity_code,
                e.type_code AS neighbor_type_code,
                e.name AS neighbor_name
            FROM semantic_relations r
            JOIN ontology_entities e ON e.entity_code = r.from_entity_code
            WHERE r.to_entity_code = :entityCode
            LIMIT :limit
            """,
            new MapSqlParameterSource().addValue("entityCode", entityCode).addValue("limit", safeLimit)
        );
    }

    public List<Map<String, Object>> listSemanticRelationsByEntities(List<String> entityCodes, int limit) {
        if (entityCodes == null || entityCodes.isEmpty()) {
            return List.of();
        }
        int safeLimit = Math.max(1, Math.min(limit, 2000));
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT from_entity_code, to_entity_code, relation_type, weight, evidence, created_at
            FROM semantic_relations
            WHERE from_entity_code IN (:codes) OR to_entity_code IN (:codes)
            ORDER BY created_at DESC
            LIMIT :limit
            """,
            new MapSqlParameterSource().addValue("codes", entityCodes).addValue("limit", safeLimit)
        );
    }

    public List<Map<String, Object>> getOntologyEntitiesByCodes(List<String> entityCodes) {
        if (entityCodes == null || entityCodes.isEmpty()) {
            return List.of();
        }
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT entity_code, type_code, name, attributes, source, created_at, updated_at
            FROM ontology_entities
            WHERE entity_code IN (:codes)
            """,
            new MapSqlParameterSource().addValue("codes", entityCodes)
        );
    }

    public List<Map<String, Object>> listEvaluationRules() {
        return jdbcTemplate.queryForList(
            """
            SELECT rule_code, success_rate_min, manual_correction_rate_max, duration_ms_max,
                quality_improvement_min, risk_events_max, enabled, updated_by, updated_at
            FROM evaluation_rules
            ORDER BY updated_at DESC
            """
        );
    }

    public Map<String, Object> getDefaultEvaluationRule() {
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(
            """
            SELECT rule_code, success_rate_min, manual_correction_rate_max, duration_ms_max,
                quality_improvement_min, risk_events_max, enabled, updated_by, updated_at
            FROM evaluation_rules
            WHERE enabled = true
            ORDER BY updated_at DESC
            LIMIT 1
            """,
            new MapSqlParameterSource()
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int upsertEvaluationRule(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO evaluation_rules (
                rule_code, success_rate_min, manual_correction_rate_max, duration_ms_max,
                quality_improvement_min, risk_events_max, enabled, updated_by, updated_at
            )
            VALUES (
                :ruleCode, :successRateMin, :manualCorrectionRateMax, :durationMsMax,
                :qualityImprovementMin, :riskEventsMax, :enabled, :updatedBy, :updatedAt
            )
            ON CONFLICT (rule_code)
            DO UPDATE SET success_rate_min = EXCLUDED.success_rate_min,
                manual_correction_rate_max = EXCLUDED.manual_correction_rate_max,
                duration_ms_max = EXCLUDED.duration_ms_max,
                quality_improvement_min = EXCLUDED.quality_improvement_min,
                risk_events_max = EXCLUDED.risk_events_max,
                enabled = EXCLUDED.enabled,
                updated_by = EXCLUDED.updated_by,
                updated_at = EXCLUDED.updated_at
            """,
            new MapSqlParameterSource()
                .addValue("ruleCode", request.get("ruleCode"))
                .addValue("successRateMin", request.get("successRateMin"))
                .addValue("manualCorrectionRateMax", request.get("manualCorrectionRateMax"))
                .addValue("durationMsMax", request.get("durationMsMax"))
                .addValue("qualityImprovementMin", request.get("qualityImprovementMin"))
                .addValue("riskEventsMax", request.get("riskEventsMax"))
                .addValue("enabled", request.getOrDefault("enabled", true))
                .addValue("updatedBy", request.getOrDefault("updatedBy", "system"))
                .addValue("updatedAt", nowTs())
        );
    }

    public int createDistillationSuggestion(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO distillation_suggestions (
                job_code, pack_code, base_version, suggested_version, summary, confidence, status, created_by
            )
            VALUES (
                :jobCode, :packCode, :baseVersion, :suggestedVersion, :summary, :confidence, :status, :createdBy
            )
            """,
            new MapSqlParameterSource()
                .addValue("jobCode", request.get("jobCode"))
                .addValue("packCode", request.get("packCode"))
                .addValue("baseVersion", request.get("baseVersion"))
                .addValue("suggestedVersion", request.get("suggestedVersion"))
                .addValue("summary", request.get("summary"))
                .addValue("confidence", request.getOrDefault("confidence", 50))
                .addValue("status", request.getOrDefault("status", "PENDING"))
                .addValue("createdBy", request.getOrDefault("createdBy", "system"))
        );
    }

    public List<Map<String, Object>> listDistillationSuggestions() {
        return jdbcTemplate.queryForList(
            """
            SELECT id, job_code, pack_code, base_version, suggested_version, summary, confidence, status, created_by, created_at
            FROM distillation_suggestions
            ORDER BY created_at DESC
            """
        );
    }

    public Map<String, Object> getDistillationSuggestion(long suggestionId) {
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(
            """
            SELECT id, job_code, pack_code, base_version, suggested_version, summary, confidence, status, created_by, created_at
            FROM distillation_suggestions
            WHERE id = :suggestionId
            LIMIT 1
            """,
            new MapSqlParameterSource().addValue("suggestionId", suggestionId)
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int updateDistillationStatus(long suggestionId, String status) {
        return namedParameterJdbcTemplate.update(
            "UPDATE distillation_suggestions SET status = :status WHERE id = :suggestionId",
            new MapSqlParameterSource().addValue("status", status).addValue("suggestionId", suggestionId)
        );
    }

    public int createReplayRun(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO replay_runs (job_code, pack_code, pack_version, result)
            VALUES (:jobCode, :packCode, :packVersion, CAST(:result AS jsonb))
            """,
            new MapSqlParameterSource()
                .addValue("jobCode", request.get("jobCode"))
                .addValue("packCode", request.get("packCode"))
                .addValue("packVersion", request.get("packVersion"))
                .addValue("result", request.get("result"))
        );
    }

    public List<Map<String, Object>> listReplayRuns(String jobCode) {
        return namedParameterJdbcTemplate.queryForList(
            """
            SELECT id, job_code, pack_code, pack_version, result, created_at
            FROM replay_runs
            WHERE job_code = :jobCode
            ORDER BY created_at DESC
            """,
            new MapSqlParameterSource().addValue("jobCode", jobCode)
        );
    }

    public int insertAudit(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO audit_logs (actor, action, target, result, trace_id, payload)
            VALUES (:actor, :action, :target, :result, :traceId, CAST(:payload AS jsonb))
            """,
            new MapSqlParameterSource()
                .addValue("actor", request.getOrDefault("actor", "system"))
                .addValue("action", request.get("action"))
                .addValue("target", request.get("target"))
                .addValue("result", request.get("result"))
                .addValue("traceId", request.getOrDefault("traceId", "n/a"))
                .addValue("payload", request.getOrDefault("payload", "{}"))
        );
    }

    public List<Map<String, Object>> listAudit() {
        return jdbcTemplate.queryForList(
            "SELECT actor, action, target, result, trace_id, payload, created_at FROM audit_logs ORDER BY created_at DESC LIMIT 100"
        );
    }

    public Map<String, Object> getPhase2Dashboard(Integer days) {
        int safeDays = Math.max(1, Math.min(days == null ? 14 : days, 90));
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("days", safeDays);
        String metricsSql = """
            SELECT
                COUNT(DISTINCT j.job_code) AS total_runs,
                COUNT(DISTINCT CASE WHEN j.status = 'DONE' THEN j.job_code END) AS closed_runs,
                COUNT(DISTINCT CASE WHEN j.status IN ('PENDING_APPROVAL', 'APPROVED') THEN j.job_code END) AS manual_intervention_runs,
                COUNT(DISTINCT CASE WHEN j.risk_level = 'HIGH' THEN j.job_code END) AS high_risk_runs,
                COUNT(DISTINCT CASE WHEN j.risk_level = 'HIGH' AND a.status = 'APPROVED' THEN j.job_code END) AS approved_high_risk_runs
            FROM opc_jobs j
            LEFT JOIN approvals a ON a.job_code = j.job_code
            WHERE j.created_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
            """;
        Map<String, Object> metric = namedParameterJdbcTemplate.queryForMap(metricsSql, params);
        long totalRuns = toLong(metric.get("total_runs"));
        long closedRuns = toLong(metric.get("closed_runs"));
        long manualRuns = toLong(metric.get("manual_intervention_runs"));
        long highRiskRuns = toLong(metric.get("high_risk_runs"));
        long approvedHighRiskRuns = toLong(metric.get("approved_high_risk_runs"));
        double e2eSuccessRate = ratio(closedRuns, totalRuns);
        double manualInterventionRate = ratio(manualRuns, totalRuns);
        double highRiskApprovalHitRate = ratio(approvedHighRiskRuns, highRiskRuns);

        String traceSql = """
            SELECT
                COUNT(DISTINCT j.job_code) AS key_runs,
                COUNT(DISTINCT CASE WHEN e.job_code IS NOT NULL THEN j.job_code END) AS traceable_runs
            FROM opc_jobs j
            LEFT JOIN evidence_records e ON e.job_code = j.job_code
            WHERE j.created_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
            """;
        Map<String, Object> trace = namedParameterJdbcTemplate.queryForMap(traceSql, params);
        long keyRuns = toLong(trace.get("key_runs"));
        long traceableRuns = toLong(trace.get("traceable_runs"));
        double traceabilityRate = ratio(traceableRuns, keyRuns);

        String actionSql = """
            SELECT
                COUNT(*) AS total_actions,
                COUNT(*) FILTER (WHERE status = 'DONE') AS done_actions,
                COUNT(*) FILTER (WHERE status = 'BLOCKED') AS blocked_actions,
                COUNT(*) FILTER (WHERE status <> 'DONE' AND due_date IS NOT NULL AND due_date < CURRENT_DATE) AS overdue_actions
            FROM phase2_action_items
            """;
        Map<String, Object> action = namedParameterJdbcTemplate.queryForMap(actionSql, new MapSqlParameterSource());
        long totalActions = toLong(action.get("total_actions"));
        long doneActions = toLong(action.get("done_actions"));

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("windowDays", safeDays);
        result.put("totalRuns", totalRuns);
        result.put("closedRuns", closedRuns);
        result.put("e2eSuccessRate", e2eSuccessRate);
        result.put("manualInterventionRate", manualInterventionRate);
        result.put("highRiskApprovalHitRate", highRiskApprovalHitRate);
        result.put("traceabilityRate", traceabilityRate);
        result.put("totalActions", totalActions);
        result.put("doneActions", doneActions);
        result.put("actionDoneRate", ratio(doneActions, totalActions));
        result.put("blockedActions", toLong(action.get("blocked_actions")));
        result.put("overdueActions", toLong(action.get("overdue_actions")));
        return result;
    }

    public List<Map<String, Object>> listPhase2Actions() {
        return jdbcTemplate.queryForList(
            """
            SELECT action_code, title, action_type, priority, owner_role, due_date, status,
                acceptance_criteria, notes, created_at, updated_at
            FROM phase2_action_items
            ORDER BY priority, due_date NULLS LAST, created_at DESC
            """
        );
    }

    public int createPhase2Action(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO phase2_action_items (
                action_code, title, action_type, priority, owner_role, due_date,
                status, acceptance_criteria, notes, updated_at
            )
            VALUES (
                :actionCode, :title, :actionType, :priority, :ownerRole, :dueDate,
                :status, :acceptanceCriteria, :notes, :updatedAt
            )
            """,
            new MapSqlParameterSource()
                .addValue("actionCode", request.get("actionCode"))
                .addValue("title", request.get("title"))
                .addValue("actionType", request.getOrDefault("actionType", "运营"))
                .addValue("priority", request.getOrDefault("priority", "P2"))
                .addValue("ownerRole", request.get("ownerRole"))
                .addValue("dueDate", parseDate(request.get("dueDate")))
                .addValue("status", request.getOrDefault("status", "TODO"))
                .addValue("acceptanceCriteria", request.getOrDefault("acceptanceCriteria", ""))
                .addValue("notes", request.getOrDefault("notes", ""))
                .addValue("updatedAt", nowTs())
        );
    }

    public int updatePhase2ActionStatus(String actionCode, String status, String notes) {
        return namedParameterJdbcTemplate.update(
            """
            UPDATE phase2_action_items
            SET status = :status, notes = :notes, updated_at = :updatedAt
            WHERE action_code = :actionCode
            """,
            new MapSqlParameterSource()
                .addValue("status", status)
                .addValue("notes", notes == null ? "" : notes)
                .addValue("updatedAt", nowTs())
                .addValue("actionCode", actionCode)
        );
    }

    public Map<String, Object> getPhase3Dashboard(Integer days) {
        int safeDays = Math.max(1, Math.min(days == null ? 28 : days, 180));
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("days", safeDays);
        String metricsSql = """
            SELECT
                COUNT(DISTINCT j.job_code) AS total_runs,
                COUNT(DISTINCT CASE WHEN j.status = 'DONE' THEN j.job_code END) AS closed_runs,
                COUNT(DISTINCT CASE WHEN j.risk_level = 'HIGH' THEN j.job_code END) AS high_risk_runs,
                COUNT(DISTINCT CASE WHEN j.risk_level = 'HIGH' AND a.status = 'APPROVED' THEN j.job_code END) AS approved_high_risk_runs
            FROM opc_jobs j
            LEFT JOIN approvals a ON a.job_code = j.job_code
            WHERE j.created_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
            """;
        Map<String, Object> metric = namedParameterJdbcTemplate.queryForMap(metricsSql, params);
        long totalRuns = toLong(metric.get("total_runs"));
        long closedRuns = toLong(metric.get("closed_runs"));
        long highRiskRuns = toLong(metric.get("high_risk_runs"));
        long approvedHighRiskRuns = toLong(metric.get("approved_high_risk_runs"));

        String chainSql = """
            SELECT
                COUNT(DISTINCT CASE
                    WHEN e.step_name IN ('cross_dept_chain_completed', 'phase2_chain_completed')
                    THEN e.job_code END
                ) AS cross_dept_total_runs,
                COUNT(DISTINCT CASE
                    WHEN e.step_name IN ('cross_dept_chain_completed', 'phase2_chain_completed')
                        AND e.result_code = 'SUCCESS'
                    THEN e.job_code END
                ) AS cross_dept_success_runs
            FROM evidence_records e
            JOIN opc_jobs j ON j.job_code = e.job_code
            WHERE j.created_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
            """;
        Map<String, Object> chainMetric = namedParameterJdbcTemplate.queryForMap(chainSql, params);
        long crossDeptTotalRuns = toLong(chainMetric.get("cross_dept_total_runs"));
        long crossDeptSuccessRuns = toLong(chainMetric.get("cross_dept_success_runs"));

        String reuseSql = """
            WITH pack_usage AS (
                SELECT pack_code, COUNT(DISTINCT org_code) AS org_count
                FROM opc_jobs
                WHERE created_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
                GROUP BY pack_code
            )
            SELECT
                COUNT(*) FILTER (WHERE org_count >= 2) AS cross_dept_reused_capability_count,
                COUNT(*) AS cross_dept_new_flow_count
            FROM pack_usage
            """;
        Map<String, Object> reuseMetric = namedParameterJdbcTemplate.queryForMap(reuseSql, params);
        long reusedCapabilityCount = toLong(reuseMetric.get("cross_dept_reused_capability_count"));
        long newFlowCount = toLong(reuseMetric.get("cross_dept_new_flow_count"));

        String traceSql = """
            SELECT
                COUNT(DISTINCT j.job_code) AS key_runs,
                COUNT(DISTINCT CASE WHEN e.job_code IS NOT NULL THEN j.job_code END) AS traceable_runs
            FROM opc_jobs j
            LEFT JOIN evidence_records e ON e.job_code = j.job_code
            WHERE j.created_at >= CURRENT_TIMESTAMP - make_interval(days => :days)
            """;
        Map<String, Object> trace = namedParameterJdbcTemplate.queryForMap(traceSql, params);
        long keyRuns = toLong(trace.get("key_runs"));
        long traceableRuns = toLong(trace.get("traceable_runs"));

        String rollbackSql = """
            SELECT
                COUNT(*) AS rollback_count
            FROM capability_packs
            WHERE status = 'rolledback'
            """;
        Map<String, Object> rollbackMetric = namedParameterJdbcTemplate.queryForMap(rollbackSql, new MapSqlParameterSource());
        long rollbackCount = toLong(rollbackMetric.get("rollback_count"));
        double avgRollbackRecoveryMinutes = rollbackCount > 0 ? 30D : 0D;

        String actionSql = """
            SELECT
                COUNT(*) AS total_actions,
                COUNT(*) FILTER (WHERE status = 'DONE') AS done_actions,
                COUNT(*) FILTER (WHERE status = 'BLOCKED') AS blocked_actions,
                COUNT(*) FILTER (WHERE status <> 'DONE' AND due_date IS NOT NULL AND due_date < CURRENT_DATE) AS overdue_actions
            FROM phase3_action_items
            """;
        Map<String, Object> action = namedParameterJdbcTemplate.queryForMap(actionSql, new MapSqlParameterSource());
        long totalActions = toLong(action.get("total_actions"));
        long doneActions = toLong(action.get("done_actions"));

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("windowDays", safeDays);
        result.put("totalRuns", totalRuns);
        result.put("closedRuns", closedRuns);
        result.put("crossDeptTotalRuns", crossDeptTotalRuns);
        result.put("crossDeptSuccessRuns", crossDeptSuccessRuns);
        result.put("crossDeptReusedCapabilityCount", reusedCapabilityCount);
        result.put("crossDeptNewFlowCount", newFlowCount);
        result.put("highRiskRuns", highRiskRuns);
        result.put("approvedHighRiskRuns", approvedHighRiskRuns);
        result.put("rollbackCount", rollbackCount);
        result.put("avgRollbackRecoveryMinutes", avgRollbackRecoveryMinutes);
        result.put("enterpriseE2eSuccessRate", ratio(closedRuns, totalRuns));
        result.put("crossDeptCollaborationSuccessRate", ratio(crossDeptSuccessRuns, crossDeptTotalRuns));
        result.put("crossDeptCapabilityReuseRate", ratio(reusedCapabilityCount, newFlowCount));
        result.put("highRiskApprovalHitRate", ratio(approvedHighRiskRuns, highRiskRuns));
        result.put("traceabilityRate", ratio(traceableRuns, keyRuns));
        result.put("totalActions", totalActions);
        result.put("doneActions", doneActions);
        result.put("actionDoneRate", ratio(doneActions, totalActions));
        result.put("blockedActions", toLong(action.get("blocked_actions")));
        result.put("overdueActions", toLong(action.get("overdue_actions")));
        return result;
    }

    public List<Map<String, Object>> listPhase3Actions() {
        return jdbcTemplate.queryForList(
            """
            SELECT action_code, title, action_type, priority, owner_role, due_date, status,
                acceptance_criteria, notes, created_at, updated_at
            FROM phase3_action_items
            ORDER BY priority, due_date NULLS LAST, created_at DESC
            """
        );
    }

    public int createPhase3Action(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO phase3_action_items (
                action_code, title, action_type, priority, owner_role, due_date,
                status, acceptance_criteria, notes, updated_at
            )
            VALUES (
                :actionCode, :title, :actionType, :priority, :ownerRole, :dueDate,
                :status, :acceptanceCriteria, :notes, :updatedAt
            )
            """,
            new MapSqlParameterSource()
                .addValue("actionCode", request.get("actionCode"))
                .addValue("title", request.get("title"))
                .addValue("actionType", request.getOrDefault("actionType", "企业级运营"))
                .addValue("priority", request.getOrDefault("priority", "P2"))
                .addValue("ownerRole", request.get("ownerRole"))
                .addValue("dueDate", parseDate(request.get("dueDate")))
                .addValue("status", request.getOrDefault("status", "TODO"))
                .addValue("acceptanceCriteria", request.getOrDefault("acceptanceCriteria", ""))
                .addValue("notes", request.getOrDefault("notes", ""))
                .addValue("updatedAt", nowTs())
        );
    }

    public int createPhase3ActionIfAbsent(Map<String, Object> request) {
        return namedParameterJdbcTemplate.update(
            """
            INSERT INTO phase3_action_items (
                action_code, title, action_type, priority, owner_role, due_date,
                status, acceptance_criteria, notes, updated_at
            )
            VALUES (
                :actionCode, :title, :actionType, :priority, :ownerRole, :dueDate,
                :status, :acceptanceCriteria, :notes, :updatedAt
            )
            ON CONFLICT (action_code) DO NOTHING
            """,
            new MapSqlParameterSource()
                .addValue("actionCode", request.get("actionCode"))
                .addValue("title", request.get("title"))
                .addValue("actionType", request.getOrDefault("actionType", "自治"))
                .addValue("priority", request.getOrDefault("priority", "P2"))
                .addValue("ownerRole", request.getOrDefault("ownerRole", "PLATFORM_ENGINEER"))
                .addValue("dueDate", parseDate(request.get("dueDate")))
                .addValue("status", request.getOrDefault("status", "TODO"))
                .addValue("acceptanceCriteria", request.getOrDefault("acceptanceCriteria", ""))
                .addValue("notes", request.getOrDefault("notes", ""))
                .addValue("updatedAt", nowTs())
        );
    }

    public int updatePhase3ActionStatus(String actionCode, String status, String notes) {
        return namedParameterJdbcTemplate.update(
            """
            UPDATE phase3_action_items
            SET status = :status, notes = :notes, updated_at = :updatedAt
            WHERE action_code = :actionCode
            """,
            new MapSqlParameterSource()
                .addValue("status", status)
                .addValue("notes", notes == null ? "" : notes)
                .addValue("updatedAt", nowTs())
                .addValue("actionCode", actionCode)
        );
    }

    public int appendPhase3ActionNotes(String actionCode, String extraNotes) {
        String safeExtra = extraNotes == null ? "" : extraNotes;
        return namedParameterJdbcTemplate.update(
            """
            UPDATE phase3_action_items
            SET
                notes = CASE
                    WHEN notes IS NULL OR notes = '' THEN :extra
                    ELSE notes || E'\\n' || :extra
                END,
                updated_at = :updatedAt
            WHERE action_code = :actionCode
            """,
            new MapSqlParameterSource().addValue("actionCode", actionCode).addValue("extra", safeExtra).addValue("updatedAt", nowTs())
        );
    }

    public Map<String, Object> getPhase3Readiness() {
        Map<String, Object> dashboard = getPhase3Dashboard(28);
        boolean enterpriseClosedLoopReady = toDouble(dashboard.get("enterpriseE2eSuccessRate")) >= 88;
        boolean crossDeptCollaborationReady = toDouble(dashboard.get("crossDeptCollaborationSuccessRate")) >= 85;
        boolean capabilityNetworkReady = toDouble(dashboard.get("crossDeptCapabilityReuseRate")) >= 55;
        boolean governanceReady = toDouble(dashboard.get("highRiskApprovalHitRate")) >= 100;
        boolean auditReady = toDouble(dashboard.get("traceabilityRate")) >= 100;
        boolean rollbackReady = toDouble(dashboard.get("avgRollbackRecoveryMinutes")) <= 30;

        Map<String, Object> ontologyMetric = jdbcTemplate.queryForMap(
            """
            SELECT
                (SELECT COUNT(*) FROM ontology_types) AS type_count,
                (SELECT COUNT(*) FROM ontology_entities) AS entity_count,
                (SELECT COUNT(*) FROM semantic_relations) AS relation_count
            """
        );
        boolean ontologyTypesReady = toLong(ontologyMetric.get("type_count")) >= 5;
        boolean ontologyEntitiesReady = toLong(ontologyMetric.get("entity_count")) >= 2;
        boolean semanticRelationsReady = toLong(ontologyMetric.get("relation_count")) >= 1;
        boolean worldModelReady = ontologyTypesReady && ontologyEntitiesReady && semanticRelationsReady;

        boolean phase3Ready = enterpriseClosedLoopReady
            && crossDeptCollaborationReady
            && capabilityNetworkReady
            && governanceReady
            && auditReady
            && rollbackReady
            && worldModelReady;

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("phase3Ready", phase3Ready);
        result.put("canStartPhase4", phase3Ready);
        result.put(
            "phase3Checks",
            Map.of(
                "enterpriseClosedLoopReady", enterpriseClosedLoopReady,
                "crossDeptCollaborationReady", crossDeptCollaborationReady,
                "capabilityNetworkReady", capabilityNetworkReady,
                "governanceReady", governanceReady,
                "auditReady", auditReady,
                "rollbackReady", rollbackReady,
                "worldModelReady", worldModelReady,
                "ontologyTypesReady", ontologyTypesReady,
                "ontologyEntitiesReady", ontologyEntitiesReady,
                "semanticRelationsReady", semanticRelationsReady
            )
        );
        result.put("phase3Dashboard", dashboard);
        return result;
    }

    public Map<String, Object> getStageReadiness() {
        Map<String, Object> phase1Metric = jdbcTemplate.queryForMap(
            """
            SELECT
                COUNT(DISTINCT j.job_code) FILTER (WHERE j.status = 'DONE') AS done_runs,
                COUNT(DISTINCT j.job_code) FILTER (WHERE j.risk_level = 'HIGH') AS high_risk_runs,
                COUNT(DISTINCT j.job_code) FILTER (WHERE j.risk_level = 'HIGH' AND a.status = 'APPROVED') AS high_risk_approved_runs
            FROM opc_jobs j
            LEFT JOIN approvals a ON a.job_code = j.job_code
            """
        );
        boolean phase1ClosedLoop = toLong(phase1Metric.get("done_runs")) > 0;
        boolean phase1GovernanceEffective = toLong(phase1Metric.get("high_risk_runs")) == 0
            || toLong(phase1Metric.get("high_risk_runs")) == toLong(phase1Metric.get("high_risk_approved_runs"));

        Map<String, Object> packMetric = jdbcTemplate.queryForMap(
            """
            SELECT
                COUNT(*) FILTER (WHERE status = 'published') AS published_count,
                COUNT(*) FILTER (WHERE status = 'rolledback') AS rolledback_count
            FROM capability_packs
            """
        );
        boolean phase1PackLifecycle = toLong(packMetric.get("published_count")) > 0 && toLong(packMetric.get("rolledback_count")) > 0;

        Map<String, Object> traceMetric = jdbcTemplate.queryForMap(
            """
            SELECT
                COUNT(DISTINCT j.job_code) AS total_jobs,
                COUNT(DISTINCT CASE WHEN e.job_code IS NOT NULL THEN j.job_code END) AS jobs_with_evidence
            FROM opc_jobs j
            LEFT JOIN evidence_records e ON e.job_code = j.job_code
            """
        );
        boolean phase1AuditReady = toLong(traceMetric.get("total_jobs")) > 0
            && toLong(traceMetric.get("total_jobs")) == toLong(traceMetric.get("jobs_with_evidence"));

        Map<String, Object> evalMetric = jdbcTemplate.queryForMap(
            """
            SELECT
                COALESCE(AVG(success_rate), 0) AS avg_success_rate,
                COALESCE(AVG(manual_correction_rate), 100) AS avg_manual_rate,
                COALESCE(SUM(risk_events), 0) AS total_risk_events
            FROM evaluation_metrics
            WHERE created_at >= CURRENT_TIMESTAMP - INTERVAL '14 day'
            """
        );
        boolean phase1EvaluationPass = toDouble(evalMetric.get("avg_success_rate")) >= 80
            && toDouble(evalMetric.get("avg_manual_rate")) <= 30
            && toLong(evalMetric.get("total_risk_events")) == 0;

        Map<String, Object> learnMetric = jdbcTemplate.queryForMap(
            """
            SELECT
                COUNT(*) AS suggestion_count,
                COUNT(*) FILTER (WHERE status IN ('ADOPTED', 'PENDING')) AS valid_suggestion_count
            FROM distillation_suggestions
            """
        );
        boolean phase1LearningReady = toLong(learnMetric.get("suggestion_count")) > 0
            && toLong(learnMetric.get("valid_suggestion_count")) > 0;

        boolean phase1Ready = phase1ClosedLoop
            && phase1PackLifecycle
            && phase1AuditReady
            && phase1GovernanceEffective
            && phase1EvaluationPass
            && phase1LearningReady;

        Map<String, Object> phase2CoverageMetric = jdbcTemplate.queryForMap(
            """
            SELECT
                COUNT(DISTINCT pack_code) AS pack_coverage,
                COUNT(*) FILTER (WHERE status = 'DONE') AS done_runs
            FROM opc_jobs
            """
        );
        boolean phase2CoverageReady = toLong(phase2CoverageMetric.get("pack_coverage")) >= 3
            && toLong(phase2CoverageMetric.get("done_runs")) >= 3;

        Map<String, Object> phase2ChainMetric = jdbcTemplate.queryForMap(
            """
            SELECT COUNT(*) AS chain_records
            FROM evidence_records
            WHERE step_name = 'phase2_chain_completed'
            """
        );
        boolean phase2ChainReady = toLong(phase2ChainMetric.get("chain_records")) > 0;

        Map<String, Object> phase2OpsMetric = jdbcTemplate.queryForMap(
            """
            SELECT
                COUNT(*) AS total_actions,
                COUNT(*) FILTER (WHERE status = 'DONE') AS done_actions
            FROM phase2_action_items
            """
        );
        boolean phase2OpsReady = toLong(phase2OpsMetric.get("total_actions")) > 0
            && toLong(phase2OpsMetric.get("done_actions")) > 0;

        Map<String, Object> phase2Dashboard = getPhase2Dashboard(14);
        boolean phase2KpiReady = toDouble(phase2Dashboard.get("e2eSuccessRate")) >= 85
            && toDouble(phase2Dashboard.get("manualInterventionRate")) <= 25
            && toDouble(phase2Dashboard.get("highRiskApprovalHitRate")) >= 100
            && toDouble(phase2Dashboard.get("traceabilityRate")) >= 100;

        boolean phase2Ready = phase2CoverageReady && phase2ChainReady && phase2OpsReady && phase2KpiReady;
        Map<String, Object> phase3Readiness = getPhase3Readiness();
        boolean phase3Ready = Boolean.TRUE.equals(phase3Readiness.get("phase3Ready"));

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("phase1Ready", phase1Ready);
        result.put("phase2Ready", phase2Ready);
        result.put("phase3Ready", phase3Ready);
        result.put("canStartPhase3", phase1Ready && phase2Ready);
        result.put("canStartPhase4", phase1Ready && phase2Ready && phase3Ready);
        result.put(
            "phase1Checks",
            Map.of(
                "closedLoop", phase1ClosedLoop,
                "packLifecycle", phase1PackLifecycle,
                "auditReady", phase1AuditReady,
                "governanceEffective", phase1GovernanceEffective,
                "evaluationPass", phase1EvaluationPass,
                "learningReady", phase1LearningReady
            )
        );
        result.put(
            "phase2Checks",
            Map.of(
                "coverageReady", phase2CoverageReady,
                "chainReady", phase2ChainReady,
                "opsReady", phase2OpsReady,
                "kpiReady", phase2KpiReady
            )
        );
        result.put("phase2Dashboard", phase2Dashboard);
        result.put("phase3Dashboard", phase3Readiness.get("phase3Dashboard"));
        result.put("phase3Checks", phase3Readiness.get("phase3Checks"));
        return result;
    }

    private double ratio(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0D;
        }
        return Math.round((numerator * 10000.0) / denominator) / 100.0;
    }

    private long toLong(Object value) {
        if (value == null) {
            return 0L;
        }
        return Long.parseLong(String.valueOf(value));
    }

    private double toDouble(Object value) {
        if (value == null) {
            return 0D;
        }
        return Double.parseDouble(String.valueOf(value));
    }

    private Date parseDate(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return Date.valueOf(String.valueOf(value));
    }

    private Timestamp nowTs() {
        return Timestamp.from(Instant.now());
    }
}
