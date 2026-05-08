package com.calm.backend.repository;

import java.time.Instant;
import java.sql.Timestamp;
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
            INSERT INTO opc_jobs (job_code, pack_code, pack_version, status, risk_level, input_payload, updated_at)
            VALUES (:jobCode, :packCode, :packVersion, :status, :riskLevel, CAST(:inputPayload AS jsonb), :updatedAt)
            """,
            new MapSqlParameterSource()
                .addValue("jobCode", request.get("jobCode"))
                .addValue("packCode", request.get("packCode"))
                .addValue("packVersion", request.get("packVersion"))
                .addValue("status", request.get("status"))
                .addValue("riskLevel", request.get("riskLevel"))
                .addValue("inputPayload", request.get("inputPayload"))
                .addValue("updatedAt", nowTs())
        );
    }

    public Map<String, Object> getOpcJob(String jobCode) {
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(
            """
            SELECT job_code, pack_code, pack_version, status, risk_level, input_payload, created_at, updated_at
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
            "SELECT job_code, pack_code, pack_version, status, risk_level, created_at, updated_at FROM opc_jobs ORDER BY created_at DESC"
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

    private Timestamp nowTs() {
        return Timestamp.from(Instant.now());
    }
}

