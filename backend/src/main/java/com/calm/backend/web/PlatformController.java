package com.calm.backend.web;

import com.calm.backend.repository.CalmRepository;
import com.calm.backend.security.RoleGuard;
import com.calm.backend.service.RuntimeClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.context.MessageSource;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class PlatformController {

    private static final Set<String> RUNNABLE_STATUSES = Set.of("PENDING", "APPROVED");
    private static final Set<String> ACTION_STATUSES = Set.of("TODO", "DOING", "DONE", "BLOCKED");
    private final CalmRepository calmRepository;
    private final RoleGuard roleGuard;
    private final RuntimeClient runtimeClient;
    private final MessageSource messageSource;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PlatformController(
        CalmRepository calmRepository,
        RoleGuard roleGuard,
        RuntimeClient runtimeClient,
        MessageSource messageSource
    ) {
        this.calmRepository = calmRepository;
        this.roleGuard = roleGuard;
        this.runtimeClient = runtimeClient;
        this.messageSource = messageSource;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "service", "calm-backend", "time", Instant.now().toString());
    }

    @GetMapping("/dictionary/{dictType}")
    public List<Map<String, Object>> listDictionary(
        @PathVariable String dictType,
        @RequestParam(defaultValue = "zh-CN") String locale
    ) {
        return calmRepository.listDictionary(dictType, locale);
    }

    @PostMapping("/dictionary")
    public ResponseEntity<Map<String, Object>> upsertDictionary(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN");
        validateRequired(request, "dictType", "dictKey", "dictValue", "locale");
        calmRepository.upsertDictionary(request);
        insertAudit("upsert_dictionary", "dictionary", role, "SUCCESS", request);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/configs")
    public List<Map<String, Object>> listConfigs(
        @RequestParam(defaultValue = "dev") String env,
        @RequestParam(defaultValue = "default") String tenantId
    ) {
        return calmRepository.listConfigs(env, tenantId);
    }

    @PostMapping("/configs")
    public ResponseEntity<Map<String, Object>> upsertConfig(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN");
        validateRequired(request, "configGroup", "configKey", "configValue");
        calmRepository.upsertConfig(request);
        insertAudit("upsert_config", "system_config", role, "SUCCESS", request);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/packs")
    public List<Map<String, Object>> listPacks() {
        return calmRepository.listPacks();
    }

    @PostMapping("/packs")
    public ResponseEntity<Map<String, Object>> createPack(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN");
        validateRequired(request, "packCode", "version");
        calmRepository.createPack(request);
        insertAudit("create_pack", "capability_pack", role, "SUCCESS", request);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @PostMapping("/packs/{packCode}/{version}/publish")
    public ResponseEntity<Map<String, Object>> publishPack(
        @PathVariable String packCode,
        @PathVariable String version,
        @RequestParam(defaultValue = "100") Integer grayPercent,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN");
        calmRepository.updatePackStatus(packCode, version, "published", grayPercent, null);
        insertAudit("publish_pack", packCode + ":" + version, role, "SUCCESS", Map.of("grayPercent", grayPercent));
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @PostMapping("/packs/{packCode}/{version}/rollback")
    public ResponseEntity<Map<String, Object>> rollbackPack(
        @PathVariable String packCode,
        @PathVariable String version,
        @RequestParam String rollbackVersion,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN");
        calmRepository.updatePackStatus(packCode, version, "rolledback", 0, rollbackVersion);
        insertAudit("rollback_pack", packCode + ":" + version, role, "SUCCESS", Map.of("rollbackVersion", rollbackVersion));
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/opc/jobs")
    public List<Map<String, Object>> listJobs() {
        return calmRepository.listOpcJobs();
    }

    @PostMapping("/opc/jobs")
    public ResponseEntity<Map<String, Object>> createJob(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role,
        Locale locale
    ) {
        roleGuard.requireRole(role, "ADMIN", "OPERATOR");
        validateRequired(request, "packCode", "packVersion", "riskLevel", "inputPayload");
        String packCode = String.valueOf(request.get("packCode"));
        String packVersion = String.valueOf(request.get("packVersion"));
        String orgCode = String.valueOf(request.getOrDefault("orgCode", "default"));
        String enforce = calmRepository.getConfigValue("phase4", "enforceMarketplacePacks", "dev", "default");
        boolean enforceMarketplace = "true".equalsIgnoreCase(enforce);
        if (enforceMarketplace) {
            Map<String, Object> marketItem = calmRepository.getMarketItem("pack:" + packCode);
            if (marketItem != null && "CAPABILITY_PACK".equalsIgnoreCase(String.valueOf(marketItem.getOrDefault("kind", "")))) {
                Map<String, Object> installed = calmRepository.getMarketInstall("pack:" + packCode, orgCode);
                if (installed == null
                    || !"INSTALLED".equalsIgnoreCase(String.valueOf(installed.getOrDefault("status", "")))
                    || !packVersion.equalsIgnoreCase(String.valueOf(installed.getOrDefault("installed_version", "")))) {
                    insertAudit(
                        "create_job",
                        packCode + ":" + packVersion + "@" + orgCode,
                        role,
                        "DENIED",
                        Map.of("reason", "pack_not_installed", "itemCode", "pack:" + packCode, "orgCode", orgCode)
                    );
                    throw new IllegalArgumentException("FORBIDDEN");
                }
            }
        }
        String jobCode = "JOB-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Map<String, Object> model = new LinkedHashMap<>(request);
        model.put("jobCode", jobCode);
        String riskLevel = String.valueOf(request.get("riskLevel"));
        boolean highRisk = "HIGH".equalsIgnoreCase(riskLevel);
        model.put("status", highRisk ? "PENDING_APPROVAL" : "PENDING");
        calmRepository.createOpcJob(model);
        calmRepository.appendEvidence(
            Map.of(
                "jobCode", jobCode,
                "stepName", "job_created",
                "resultCode", "SUCCESS",
                "detail", toJson(Map.of("message", "opc created", "input", request, "riskLevel", riskLevel))
            )
        );
        insertAudit("create_job", jobCode, role, "SUCCESS", model);

        if (highRisk) {
            String message = messageSource.getMessage("approval.required", null, locale);
            return ResponseEntity.ok(Map.of("jobCode", jobCode, "status", "PENDING_APPROVAL", "message", message));
        }
        return ResponseEntity.ok(Map.of("jobCode", jobCode, "status", "PENDING"));
    }

    @PostMapping("/opc/jobs/{jobCode}/approve")
    public ResponseEntity<Map<String, Object>> approveJob(
        @PathVariable String jobCode,
        @RequestBody(required = false) Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "REVIEWER");
        Map<String, Object> job = getJobOrThrow(jobCode);
        String currentStatus = String.valueOf(job.get("status"));
        if (!"PENDING_APPROVAL".equalsIgnoreCase(currentStatus)) {
            throw new IllegalArgumentException("INVALID_STATUS");
        }
        String approver = request == null ? "reviewer" : String.valueOf(request.getOrDefault("approver", "reviewer"));
        String status = request == null ? "APPROVED" : String.valueOf(request.getOrDefault("status", "APPROVED"));
        String reason = request == null ? "" : String.valueOf(request.getOrDefault("reason", ""));
        calmRepository.createApproval(Map.of("jobCode", jobCode, "approver", approver, "status", status, "reason", reason));
        String normalizedStatus = "APPROVED".equalsIgnoreCase(status) ? "APPROVED" : "REJECTED";
        calmRepository.updateOpcStatus(jobCode, normalizedStatus);
        calmRepository.appendEvidence(
            Map.of(
                "jobCode", jobCode,
                "stepName", "approval",
                "resultCode", normalizedStatus,
                "detail", toJson(Map.of("approver", approver, "status", normalizedStatus, "reason", reason))
            )
        );
        insertAudit("approve_job", jobCode, role, "SUCCESS", Map.of("approver", approver, "status", normalizedStatus));
        return ResponseEntity.ok(Map.of("ok", true, "jobCode", jobCode, "status", normalizedStatus));
    }

    @PostMapping("/opc/jobs/{jobCode}/run")
    public ResponseEntity<Map<String, Object>> runJob(
        @PathVariable String jobCode,
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "OPERATOR");
        Map<String, Object> job = getJobOrThrow(jobCode);
        String jobStatus = String.valueOf(job.get("status"));
        String riskLevel = String.valueOf(job.get("risk_level"));
        if ("HIGH".equalsIgnoreCase(riskLevel) && !"APPROVED".equalsIgnoreCase(jobStatus)) {
            insertAudit("run_job", jobCode, role, "DENIED", Map.of("reason", "approval_required", "status", jobStatus));
            throw new IllegalArgumentException("APPROVAL_REQUIRED");
        }
        if (!RUNNABLE_STATUSES.contains(jobStatus.toUpperCase(Locale.ROOT))) {
            throw new IllegalArgumentException("INVALID_STATUS");
        }
        String toolCode = String.valueOf(request.getOrDefault("toolCode", "data_quality_tool"));
        Map<String, Object> tool = getToolOrThrow(toolCode);
        if (!Boolean.TRUE.equals(tool.get("enabled"))) {
            throw new IllegalArgumentException("FORBIDDEN");
        }
        String requiredRole = String.valueOf(tool.getOrDefault("required_role", "OPERATOR"));
        if (!roleGuard.hasRole(role, requiredRole, "ADMIN")) {
            throw new IllegalArgumentException("FORBIDDEN");
        }

        String dataset = String.valueOf(request.getOrDefault("dataset", "customer_profile"));
        String memoryKeyword = String.valueOf(request.getOrDefault("memoryKeyword", dataset));
        List<Map<String, Object>> memoryHits = calmRepository.searchMemory(memoryKeyword, 3);

        String packCode = String.valueOf(job.get("pack_code"));
        String packVersion = String.valueOf(job.get("pack_version"));
        String orgCode = String.valueOf(job.getOrDefault("org_code", "default"));
        String jobEntityCode = "job:" + jobCode;
        String packEntityCode = "pack:" + packCode + ":" + packVersion;
        String toolEntityCode = "tool:" + toolCode;
        String datasetEntityCode = "dataset:" + dataset;

        String targetColumn = String.valueOf(request.getOrDefault("targetColumn", "mobile"));
        String metricEntityCode = "metric:" + dataset + "." + targetColumn + ".null_rate";

        upsertEntityInternal(
            jobEntityCode,
            "opc_job",
            jobCode,
            Map.of("jobCode", jobCode, "riskLevel", riskLevel, "orgCode", orgCode),
            "auto"
        );
        upsertEntityInternal(
            packEntityCode,
            "capability_pack",
            packCode + ":" + packVersion,
            Map.of("packCode", packCode, "version", packVersion),
            "auto"
        );
        upsertEntityInternal(toolEntityCode, "tool", toolCode, Map.of("toolCode", toolCode), "auto");
        upsertEntityInternal(datasetEntityCode, "dataset", dataset, Map.of("dataset", dataset), "auto");
        if ("data_quality_tool".equalsIgnoreCase(toolCode)) {
            upsertEntityInternal(
                metricEntityCode,
                "metric",
                dataset + "." + targetColumn + ".null_rate",
                Map.of("dataset", dataset, "column", targetColumn, "metricType", "null_rate"),
                "auto"
            );
            upsertRelationInternal(datasetEntityCode, metricEntityCode, "HAS_METRIC", 1.0, Map.of("source", "auto_distill", "jobCode", jobCode));
            upsertRelationInternal(jobEntityCode, metricEntityCode, "JOB_UPDATES_METRIC", 1.0, Map.of("source", "auto_distill", "jobCode", jobCode));
        }
        upsertRelationInternal(jobEntityCode, packEntityCode, "JOB_USES_PACK", 1.0, Map.of("source", "auto_distill", "jobCode", jobCode));
        upsertRelationInternal(jobEntityCode, toolEntityCode, "JOB_USES_TOOL", 1.0, Map.of("source", "auto_distill", "jobCode", jobCode));
        upsertRelationInternal(jobEntityCode, datasetEntityCode, "JOB_TARGETS_DATASET", 1.0, Map.of("source", "auto_distill", "jobCode", jobCode));
        upsertRelationInternal(packEntityCode, toolEntityCode, "PACK_USES_TOOL", 1.0, Map.of("source", "auto_distill", "jobCode", jobCode));
        upsertRelationInternal(packEntityCode, datasetEntityCode, "PACK_TARGETS_DATASET", 1.0, Map.of("source", "auto_distill", "jobCode", jobCode));

        int lineageTables = 0;
        if ("sql_tool".equalsIgnoreCase(toolCode) && request.containsKey("sql")) {
            String rawSql = String.valueOf(request.get("sql"));
            LinkedHashSet<String> tables = extractSqlTables(rawSql);
            lineageTables = tables.size();
            for (String t : tables) {
                if (!StringUtils.hasText(t)) {
                    continue;
                }
                String refDatasetEntity = "dataset:" + t;
                upsertEntityInternal(refDatasetEntity, "dataset", t, Map.of("dataset", t), "auto");
                upsertRelationInternal(jobEntityCode, refDatasetEntity, "JOB_READS_DATASET", 1.0, Map.of("source", "sql_lineage", "jobCode", jobCode));
                if (!refDatasetEntity.equals(datasetEntityCode)) {
                    upsertRelationInternal(
                        datasetEntityCode,
                        refDatasetEntity,
                        "DEPENDS_ON",
                        1.0,
                        Map.of("source", "sql_lineage", "jobCode", jobCode)
                    );
                }
            }
        }

        int memoryLinked = 0;
        for (Map<String, Object> hit : memoryHits) {
            Object id = hit.get("id");
            if (id == null) {
                continue;
            }
            String memoryEntityCode = "memory:" + String.valueOf(id);
            String title = String.valueOf(hit.getOrDefault("title", memoryEntityCode));
            upsertEntityInternal(memoryEntityCode, "memory", title, Map.of("memoryId", id, "title", title), "auto");
            upsertRelationInternal(jobEntityCode, memoryEntityCode, "JOB_RECALLS_MEMORY", 1.0, Map.of("source", "auto_distill", "jobCode", jobCode));
            upsertRelationInternal(memoryEntityCode, datasetEntityCode, "MEMORY_REFERS_TO_DATASET", 0.8, Map.of("source", "auto_distill", "jobCode", jobCode));
            memoryLinked += 1;
        }

        List<Map<String, Object>> datasetNeighbors = calmRepository.listNeighbors(datasetEntityCode, 30);
        List<Map<String, Object>> packNeighbors = calmRepository.listNeighbors(packEntityCode, 30);
        List<Map<String, Object>> toolNeighbors = calmRepository.listNeighbors(toolEntityCode, 30);

        int autonomyCreated = 0;
        String autonomyActionCode = "";
        if ("sql_tool".equalsIgnoreCase(toolCode) && lineageTables >= 2) {
            autonomyActionCode = "AUTO-P3-LINEAGE-" + jobCode;
            int inserted = calmRepository.createPhase3ActionIfAbsent(
                Map.of(
                    "actionCode", autonomyActionCode,
                    "title", "校验SQL血缘与影响分析：" + dataset,
                    "actionType", "自治-血缘",
                    "priority", "P1",
                    "ownerRole", "PLATFORM_ENGINEER",
                    "status", "TODO",
                    "acceptanceCriteria", "确认依赖关系正确，并输出影响分析结果与回放证据。",
                    "notes", "lineageTables=" + lineageTables + ", dataset=" + dataset + ", jobCode=" + jobCode
                )
            );
            if (inserted > 0) {
                autonomyCreated += 1;
            }
        }

        calmRepository.updateOpcStatus(jobCode, "RUNNING");
        calmRepository.appendEvidence(
            Map.of(
                "jobCode", jobCode,
                "stepName", "input_snapshot",
                "resultCode", "SUCCESS",
                "detail", toJson(Map.of("request", request, "jobInput", job.get("input_payload")))
            )
        );
        calmRepository.appendEvidence(
            Map.of(
                "jobCode", jobCode,
                "stepName", "memory_recall",
                "toolName", "memory_search",
                "resultCode", "SUCCESS",
                "detail", toJson(Map.of("keyword", memoryKeyword, "hits", memoryHits.size()))
            )
        );
        calmRepository.appendEvidence(
            Map.of(
                "jobCode", jobCode,
                "stepName", "graph_recall",
                "toolName", "semantic_graph",
                "resultCode", "SUCCESS",
                "detail",
                toJson(
                    Map.of(
                        "datasetEntityCode", datasetEntityCode,
                        "packEntityCode", packEntityCode,
                        "toolEntityCode", toolEntityCode,
                        "datasetNeighbors", datasetNeighbors.size(),
                        "packNeighbors", packNeighbors.size(),
                        "toolNeighbors", toolNeighbors.size(),
                        "memoryLinked", memoryLinked,
                        "lineageTables", lineageTables,
                        "autonomyActionsCreated", autonomyCreated
                    )
                )
            )
        );

        if (autonomyCreated > 0 && StringUtils.hasText(autonomyActionCode)) {
            Map<String, Object> impact = buildImpactReport(datasetEntityCode, 3, 800, Set.of("DEPENDS_ON"));
            String impactTitle = "AUTO-IMPACT-" + jobCode;
            calmRepository.createMemory(
                Map.of(
                    "memoryType", "DOC",
                    "title", impactTitle,
                    "content", toJson(impact),
                    "tags", "phase3,autonomy,impact,lineage",
                    "source", "auto",
                    "createdBy", role
                )
            );
            String remediationJobCode = "AUTO-REMEDIATE-" + jobCode;
            Map<String, Object> remediationPayload = new LinkedHashMap<>();
            remediationPayload.put("kind", "autonomy_remediation");
            remediationPayload.put("actionCode", autonomyActionCode);
            remediationPayload.put("rootDatasetEntity", datasetEntityCode);
            remediationPayload.put("impactTitle", impactTitle);
            remediationPayload.put("recommended", Map.of("endpoint", "/api/v1/graph/impact/" + datasetEntityCode + "?depth=3&direction=BOTH&relationTypes=DEPENDS_ON"));
            calmRepository.createOpcJobIfAbsent(
                Map.of(
                    "jobCode", remediationJobCode,
                    "packCode", "sql-governance",
                    "packVersion", "v1.0.0",
                    "status", "PENDING",
                    "riskLevel", "LOW",
                    "orgCode", orgCode,
                    "inputPayload", toJson(remediationPayload)
                )
            );
            calmRepository.appendPhase3ActionNotes(
                autonomyActionCode,
                "impact=" + impactTitle + ", remediationJob=" + remediationJobCode
            );
            String actionEntityCode = "action:" + autonomyActionCode;
            upsertEntityInternal(actionEntityCode, "action_item", autonomyActionCode, Map.of("actionCode", autonomyActionCode), "auto");
            upsertRelationInternal(actionEntityCode, datasetEntityCode, "ACTION_ADDRESSES_DATASET", 1.0, Map.of("source", "autonomy", "jobCode", jobCode));
            upsertRelationInternal(actionEntityCode, jobEntityCode, "ACTION_TRIGGERED_BY_JOB", 1.0, Map.of("source", "autonomy", "jobCode", jobCode));
            upsertRelationInternal(actionEntityCode, "job:" + remediationJobCode, "ACTION_HAS_REMEDIATION_JOB", 1.0, Map.of("source", "autonomy", "jobCode", jobCode));

            Map<String, Object> remediation = autoRunLineageRemediation(remediationJobCode, datasetEntityCode);
            boolean remediationPass = Boolean.TRUE.equals(remediation.get("pass"));
            if (remediationPass) {
                calmRepository.updatePhase3ActionStatus(autonomyActionCode, "DONE", "autonomy_closed_loop");
            } else {
                calmRepository.appendPhase3ActionNotes(autonomyActionCode, "autonomy_remediation_failed");
            }
            calmRepository.appendEvidence(
                Map.of(
                    "jobCode", jobCode,
                    "stepName", "autonomy_created",
                    "toolName", "autonomy",
                    "resultCode", "SUCCESS",
                    "detail",
                    toJson(
                        Map.of(
                            "actionCode", autonomyActionCode,
                            "impactTitle", impactTitle,
                            "remediationJobCode", remediationJobCode,
                            "remediationPass", remediationPass
                        )
                    )
                )
            );
            calmRepository.appendEvidence(
                Map.of(
                    "jobCode", jobCode,
                    "stepName", "autonomy_closed_loop",
                    "toolName", "autonomy",
                    "resultCode", remediationPass ? "DONE" : "BLOCKED",
                    "detail", toJson(Map.of("actionCode", autonomyActionCode, "remediationJobCode", remediationJobCode, "status", remediationPass ? "DONE" : "BLOCKED"))
                )
            );
        }

        Map<String, Object> runtimePayload = new LinkedHashMap<>();
        runtimePayload.put("jobCode", jobCode);
        runtimePayload.put("rule", request.getOrDefault("rule", "null_check"));
        runtimePayload.put("dataset", dataset);
        runtimePayload.put("action", request.getOrDefault("action", "repair"));
        runtimePayload.put("toolCode", toolCode);
        if (request.containsKey("sql")) {
            runtimePayload.put("sql", request.get("sql"));
        }
        if (request.containsKey("targetColumn")) {
            runtimePayload.put("targetColumn", request.get("targetColumn"));
        }
        if (request.containsKey("limit")) {
            runtimePayload.put("limit", request.get("limit"));
        }
        if (request.containsKey("rollbackTargetJobCode")) {
            runtimePayload.put("rollbackTargetJobCode", request.get("rollbackTargetJobCode"));
        }
        runtimePayload.put("memoryContext", memoryHits);
        runtimePayload.put(
            "graphContext",
            Map.of(
                "dataset", datasetNeighbors,
                "pack", packNeighbors,
                "tool", toolNeighbors
            )
        );
        Map<String, Object> runtimeResult = runtimeClient.run(runtimePayload);

        calmRepository.appendEvidence(
            Map.of(
                "jobCode", jobCode,
                "stepName", "runtime_execute",
                "toolName", toolCode,
                "resultCode", String.valueOf(runtimeResult.getOrDefault("status", "SUCCESS")),
                "detail", toJson(runtimeResult)
            )
        );
        String chainMode = String.valueOf(request.getOrDefault("chainMode", ""));
        boolean crossDept = "cross_dept".equalsIgnoreCase(chainMode);
        if (!crossDept && !"default".equalsIgnoreCase(orgCode)) {
            crossDept = true;
        }
        if (crossDept) {
            calmRepository.appendEvidence(
                Map.of(
                    "jobCode", jobCode,
                    "stepName", "cross_dept_chain_completed",
                    "toolName", "routing",
                    "resultCode", "SUCCESS",
                    "detail", toJson(Map.of("orgCode", orgCode, "packCode", packCode, "dataset", dataset))
                )
            );
        }
        calmRepository.upsertEvaluation(
            Map.of(
                "jobCode", jobCode,
                "successRate", runtimeResult.getOrDefault("successRate", 100),
                "manualCorrectionRate", runtimeResult.getOrDefault("manualCorrectionRate", 10),
                "durationMs", runtimeResult.getOrDefault("durationMs", 1000),
                "qualityImprovement", runtimeResult.getOrDefault("qualityImprovement", 30),
                "riskEvents", runtimeResult.getOrDefault("riskEvents", 0)
            )
        );
        Map<String, Object> rule = calmRepository.getDefaultEvaluationRule();
        boolean pass = evaluateByRule(runtimeResult, rule);
        calmRepository.appendEvidence(
            Map.of(
                "jobCode", jobCode,
                "stepName", "evaluation_gate",
                "resultCode", pass ? "PASS" : "FAIL",
                "detail", toJson(Map.of("rule", rule, "metrics", runtimeResult))
            )
        );
        if (!pass) {
            calmRepository.updateOpcStatus(jobCode, "FAILED");
            insertAudit("run_job", jobCode, role, "FAILED", runtimeResult);
            return ResponseEntity.ok(Map.of("jobCode", jobCode, "status", "FAILED", "result", runtimeResult));
        }

        calmRepository.updateOpcStatus(jobCode, "DONE");
        String baseVersion = String.valueOf(job.get("pack_version"));
        String suggestedVersion = nextVersion(baseVersion);
        String suggestionSummary = "根据执行证据与评估结果，建议优化规则参数并生成新版本草稿。";
        calmRepository.createDistillationSuggestion(
            Map.of(
                "jobCode", jobCode,
                "packCode", String.valueOf(job.get("pack_code")),
                "baseVersion", baseVersion,
                "suggestedVersion", suggestedVersion,
                "summary", suggestionSummary,
                "confidence", runtimeResult.getOrDefault("qualityImprovement", 50),
                "status", "PENDING",
                "createdBy", role
            )
        );
        calmRepository.appendEvidence(
            Map.of(
                "jobCode", jobCode,
                "stepName", "distillation",
                "resultCode", "CREATED",
                "detail", toJson(Map.of("suggestedVersion", suggestedVersion, "summary", suggestionSummary))
            )
        );
        insertAudit("run_job", jobCode, role, "SUCCESS", runtimeResult);
        return ResponseEntity.ok(Map.of("jobCode", jobCode, "status", "DONE", "result", runtimeResult));
    }

    @GetMapping("/graph/recall")
    public Map<String, Object> graphRecall(
        @RequestParam(required = false) String dataset,
        @RequestParam(required = false) String packCode,
        @RequestParam(required = false) String packVersion,
        @RequestParam(required = false) String toolCode,
        @RequestParam(defaultValue = "30") Integer limit
    ) {
        int safeLimit = limit == null ? 30 : Math.max(1, Math.min(limit, 100));
        String datasetEntityCode = dataset == null || dataset.isBlank() ? "" : "dataset:" + dataset;
        String packEntityCode = packCode == null || packCode.isBlank()
            ? ""
            : "pack:" + packCode + ":" + (packVersion == null || packVersion.isBlank() ? "v1.0.0" : packVersion);
        String toolEntityCode = toolCode == null || toolCode.isBlank() ? "" : "tool:" + toolCode;

        List<Map<String, Object>> datasetNeighbors = datasetEntityCode.isBlank()
            ? List.of()
            : calmRepository.listNeighbors(datasetEntityCode, safeLimit);
        List<Map<String, Object>> packNeighbors = packEntityCode.isBlank()
            ? List.of()
            : calmRepository.listNeighbors(packEntityCode, safeLimit);
        List<Map<String, Object>> toolNeighbors = toolEntityCode.isBlank()
            ? List.of()
            : calmRepository.listNeighbors(toolEntityCode, safeLimit);

        List<Map<String, Object>> suggestedMetrics = new ArrayList<>();
        for (Map<String, Object> item : datasetNeighbors) {
            if ("metric".equals(String.valueOf(item.get("neighbor_type_code"))) && "HAS_METRIC".equals(String.valueOf(item.get("relation_type")))) {
                suggestedMetrics.add(item);
            }
        }

        return Map.of(
            "datasetEntityCode", datasetEntityCode,
            "packEntityCode", packEntityCode,
            "toolEntityCode", toolEntityCode,
            "datasetNeighbors", datasetNeighbors,
            "packNeighbors", packNeighbors,
            "toolNeighbors", toolNeighbors,
            "suggestedMetrics", suggestedMetrics
        );
    }

    @GetMapping("/graph/impact/{entityCode}")
    public Map<String, Object> graphImpact(
        @PathVariable String entityCode,
        @RequestParam(defaultValue = "2") Integer depth,
        @RequestParam(defaultValue = "BOTH") String direction,
        @RequestParam(required = false) String relationTypes,
        @RequestParam(defaultValue = "200") Integer limit
    ) {
        int safeDepth = depth == null ? 2 : Math.max(1, Math.min(depth, 5));
        int safeLimit = limit == null ? 200 : Math.max(10, Math.min(limit, 2000));
        String dir = direction == null ? "BOTH" : direction.trim().toUpperCase(Locale.ROOT);
        Set<String> allowedDir = Set.of("IN", "OUT", "BOTH");
        if (!allowedDir.contains(dir)) {
            throw new IllegalArgumentException("BAD_REQUEST");
        }

        Set<String> relationTypeFilter = new java.util.HashSet<>();
        if (relationTypes != null && !relationTypes.isBlank()) {
            for (String item : relationTypes.split(",")) {
                String t = item.trim();
                if (!t.isBlank()) {
                    relationTypeFilter.add(t);
                }
            }
        }

        java.util.LinkedHashSet<String> visitedNodes = new java.util.LinkedHashSet<>();
        java.util.LinkedHashSet<String> frontier = new java.util.LinkedHashSet<>();
        visitedNodes.add(entityCode);
        frontier.add(entityCode);

        List<Map<String, Object>> edges = new ArrayList<>();
        java.util.HashSet<String> visitedEdges = new java.util.HashSet<>();

        for (int hop = 1; hop <= safeDepth && !frontier.isEmpty(); hop++) {
            List<String> frontierList = new ArrayList<>(frontier);
            frontier.clear();
            List<Map<String, Object>> relations = calmRepository.listSemanticRelationsByEntities(frontierList, safeLimit);
            for (Map<String, Object> r : relations) {
                String from = String.valueOf(r.get("from_entity_code"));
                String to = String.valueOf(r.get("to_entity_code"));
                String type = String.valueOf(r.get("relation_type"));
                if (!relationTypeFilter.isEmpty() && !relationTypeFilter.contains(type)) {
                    continue;
                }

                boolean connects = frontierList.contains(from) || frontierList.contains(to);
                if (!connects) {
                    continue;
                }

                String key = from + "|" + type + "|" + to;
                if (!visitedEdges.add(key)) {
                    continue;
                }

                boolean allow = "BOTH".equals(dir);
                if (!allow && "OUT".equals(dir)) {
                    allow = frontierList.contains(from);
                }
                if (!allow && "IN".equals(dir)) {
                    allow = frontierList.contains(to);
                }
                if (!allow) {
                    continue;
                }

                edges.add(Map.of("from", from, "to", to, "type", type, "weight", r.get("weight"), "createdAt", r.get("created_at")));
                if (visitedNodes.add(from)) {
                    frontier.add(from);
                }
                if (visitedNodes.add(to)) {
                    frontier.add(to);
                }
            }
        }

        List<Map<String, Object>> nodeRows = calmRepository.getOntologyEntitiesByCodes(new ArrayList<>(visitedNodes));
        List<Map<String, Object>> nodes = new ArrayList<>();
        java.util.HashSet<String> present = new java.util.HashSet<>();
        for (Map<String, Object> row : nodeRows) {
            nodes.add(
                Map.of(
                    "entityCode", row.get("entity_code"),
                    "typeCode", row.get("type_code"),
                    "name", row.get("name"),
                    "updatedAt", row.get("updated_at")
                )
            );
            present.add(String.valueOf(row.get("entity_code")));
        }
        for (String code : visitedNodes) {
            if (!present.contains(code)) {
                nodes.add(Map.of("entityCode", code, "typeCode", "unknown", "name", code, "updatedAt", ""));
            }
        }

        return Map.of(
            "root", entityCode,
            "depth", safeDepth,
            "direction", dir,
            "nodes", nodes,
            "edges", edges
        );
    }

    @GetMapping("/phase3/routing/recommend")
    public Map<String, Object> recommendRouting(
        @RequestParam(required = false) String dataset,
        @RequestParam(required = false) String packCode,
        @RequestParam(required = false) String toolCode
    ) {
        String datasetEntityCode = dataset == null || dataset.isBlank() ? "" : "dataset:" + dataset;
        String packEntityCode = packCode == null || packCode.isBlank() ? "" : "pack:" + packCode + ":v1.0.0";
        String toolEntityCode = toolCode == null || toolCode.isBlank() ? "" : "tool:" + toolCode;
        List<Map<String, Object>> datasetNeighbors = datasetEntityCode.isBlank()
            ? List.of()
            : calmRepository.listNeighbors(datasetEntityCode, 50);
        List<Map<String, Object>> packNeighbors = packEntityCode.isBlank()
            ? List.of()
            : calmRepository.listNeighbors(packEntityCode, 50);
        List<Map<String, Object>> toolNeighbors = toolEntityCode.isBlank()
            ? List.of()
            : calmRepository.listNeighbors(toolEntityCode, 50);

        String recommendedOrg = "DATA";
        if (toolCode != null && toolCode.equalsIgnoreCase("data_quality_tool")) {
            recommendedOrg = "OPS";
        }
        if (toolCode != null && toolCode.equalsIgnoreCase("sql_tool")) {
            recommendedOrg = "DATA";
        }
        if (toolCode != null && toolCode.equalsIgnoreCase("metadata_tool")) {
            recommendedOrg = "DATA";
        }

        return Map.of(
            "datasetEntityCode", datasetEntityCode,
            "packEntityCode", packEntityCode,
            "toolEntityCode", toolEntityCode,
            "recommendedOrgCode", recommendedOrg,
            "datasetNeighbors", datasetNeighbors,
            "packNeighbors", packNeighbors,
            "toolNeighbors", toolNeighbors
        );
    }

    @GetMapping("/phase3/recommendations/reuse")
    public Map<String, Object> recommendReuse(
        @RequestParam(defaultValue = "28") Integer days,
        @RequestParam(defaultValue = "10") Integer limit
    ) {
        int safeDays = days == null ? 28 : Math.max(1, Math.min(days, 180));
        int safeLimit = limit == null ? 10 : Math.max(1, Math.min(limit, 50));
        List<Map<String, Object>> reusedPacks = calmRepository.listTopReusedPacksByOrg(safeDays, safeLimit);
        return Map.of("windowDays", safeDays, "reusedPacks", reusedPacks);
    }

    @PostMapping("/phase3/review/monthly")
    public ResponseEntity<Map<String, Object>> createMonthlyReview(
        @RequestParam(defaultValue = "30") Integer days,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "REVIEWER");
        int windowDays = days == null ? 30 : Math.max(1, Math.min(days, 180));
        Map<String, Object> dashboard = calmRepository.getPhase3Dashboard(windowDays);
        Map<String, Object> readiness = calmRepository.getPhase3Readiness();
        List<Map<String, Object>> reusedPacks = calmRepository.listTopReusedPacksByOrg(windowDays, 10);
        List<Map<String, Object>> lineageDatasets = calmRepository.listRecentDatasetsByLineage(windowDays, 10);

        String reportCode = "P3-REVIEW-" + LocalDate.now().toString().replace("-", "");
        String summary = "Phase3月度评审：成功率/协作/复用/治理/血缘概览。";
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("windowDays", windowDays);
        payload.put("dashboard", dashboard);
        payload.put("readiness", readiness);
        payload.put("reusedPacks", reusedPacks);
        payload.put("lineageDatasets", lineageDatasets);

        calmRepository.createPhase3ReviewReport(
            Map.of(
                "reportCode", reportCode,
                "windowDays", windowDays,
                "status", "CREATED",
                "summary", summary,
                "payload", toJson(payload),
                "createdBy", role
            )
        );
        calmRepository.createMemory(
            Map.of(
                "memoryType", "DOC",
                "title", reportCode,
                "content", toJson(payload),
                "tags", "phase3,review,monthly",
                "source", "auto",
                "createdBy", role
            )
        );
        calmRepository.createPhase3ActionIfAbsent(
            Map.of(
                "actionCode", "AUTO-P3-REVIEW-" + reportCode,
                "title", "月度评审包产出与跟进：" + reportCode,
                "actionType", "自治-评审",
                "priority", "P1",
                "ownerRole", "SECURITY_AUDITOR",
                "status", "TODO",
                "acceptanceCriteria", "评审包可追溯、可回放，问题项形成动作闭环。",
                "notes", "reportCode=" + reportCode + ", windowDays=" + windowDays
            )
        );
        insertAudit("create_phase3_review", reportCode, role, "SUCCESS", payload);
        return ResponseEntity.ok(Map.of("ok", true, "reportCode", reportCode));
    }

    @GetMapping("/phase3/review/reports")
    public List<Map<String, Object>> listMonthlyReviews(@RequestParam(defaultValue = "10") Integer limit) {
        int safeLimit = limit == null ? 10 : Math.max(1, Math.min(limit, 50));
        return calmRepository.listPhase3ReviewReports(safeLimit);
    }

    @GetMapping("/opc/jobs/{jobCode}/approvals")
    public List<Map<String, Object>> listApprovals(@PathVariable String jobCode) {
        return calmRepository.listApprovals(jobCode);
    }

    @GetMapping("/opc/jobs/{jobCode}/evidence")
    public List<Map<String, Object>> listEvidence(@PathVariable String jobCode) {
        return calmRepository.listEvidence(jobCode);
    }

    @GetMapping("/opc/jobs/{jobCode}/evaluation")
    public List<Map<String, Object>> listEvaluation(@PathVariable String jobCode) {
        return calmRepository.listEvaluation(jobCode);
    }

    @GetMapping("/opc/jobs/{jobCode}/replays")
    public List<Map<String, Object>> listReplayRuns(@PathVariable String jobCode) {
        return calmRepository.listReplayRuns(jobCode);
    }

    @PostMapping("/opc/jobs/{jobCode}/replay")
    public ResponseEntity<Map<String, Object>> replayJob(
        @PathVariable String jobCode,
        @RequestBody(required = false) Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "OPERATOR");
        Map<String, Object> job = getJobOrThrow(jobCode);
        String replayVersion = request == null
            ? String.valueOf(job.get("pack_version"))
            : String.valueOf(request.getOrDefault("packVersion", job.get("pack_version")));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("jobCode", jobCode + "-REPLAY-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        payload.put("rule", request == null ? "null_check" : String.valueOf(request.getOrDefault("rule", "null_check")));
        payload.put("dataset", request == null ? "customer_profile" : String.valueOf(request.getOrDefault("dataset", "customer_profile")));
        payload.put("action", request == null ? "replay" : String.valueOf(request.getOrDefault("action", "replay")));
        if (request != null && request.containsKey("toolCode")) {
            payload.put("toolCode", request.get("toolCode"));
        }
        if (request != null && request.containsKey("sql")) {
            payload.put("sql", request.get("sql"));
        }
        if (request != null && request.containsKey("targetColumn")) {
            payload.put("targetColumn", request.get("targetColumn"));
        }
        if (request != null && request.containsKey("limit")) {
            payload.put("limit", request.get("limit"));
        }
        Map<String, Object> replayResult = runtimeClient.run(payload);
        calmRepository.createReplayRun(
            Map.of(
                "jobCode", jobCode,
                "packCode", String.valueOf(job.get("pack_code")),
                "packVersion", replayVersion,
                "result", toJson(replayResult)
            )
        );
        insertAudit("replay_job", jobCode, role, "SUCCESS", replayResult);
        return ResponseEntity.ok(Map.of("ok", true, "jobCode", jobCode, "packVersion", replayVersion, "result", replayResult));
    }

    @GetMapping("/tools")
    public List<Map<String, Object>> listTools() {
        return calmRepository.listTools();
    }

    @PostMapping("/tools")
    public ResponseEntity<Map<String, Object>> upsertTool(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN");
        validateRequired(request, "toolCode", "toolName", "schemaJson");
        calmRepository.upsertTool(request);
        insertAudit("upsert_tool", String.valueOf(request.get("toolCode")), role, "SUCCESS", request);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/market/items")
    public List<Map<String, Object>> listMarketItems(
        @RequestParam(required = false) String kind,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String visibility,
        @RequestParam(required = false) String orgCode,
        @RequestParam(required = false) String keyword,
        @RequestParam(defaultValue = "50") Integer limit
    ) {
        return calmRepository.listMarketItems(kind, status, visibility, orgCode, keyword, limit == null ? 50 : limit);
    }

    @GetMapping("/market/items/{itemCode}")
    public Map<String, Object> getMarketItem(@PathVariable String itemCode) {
        Map<String, Object> item = calmRepository.getMarketItem(itemCode);
        if (item == null) {
            throw new IllegalArgumentException("NOT_FOUND");
        }
        return item;
    }

    @GetMapping("/market/items/{itemCode}/releases")
    public List<Map<String, Object>> listMarketReleases(
        @PathVariable String itemCode,
        @RequestParam(defaultValue = "20") Integer limit
    ) {
        return calmRepository.listMarketReleases(itemCode, limit == null ? 20 : limit);
    }

    @PostMapping("/market/items/{itemCode}/releases")
    public ResponseEntity<Map<String, Object>> publishMarketRelease(
        @PathVariable String itemCode,
        @RequestBody(required = false) Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN");
        Map<String, Object> item = calmRepository.getMarketItem(itemCode);
        if (item == null) {
            throw new IllegalArgumentException("NOT_FOUND");
        }
        Map<String, Object> input = request == null ? Map.of() : request;
        String baseVersion = String.valueOf(item.getOrDefault("current_version", ""));
        String version = String.valueOf(input.getOrDefault("version", nextVersion(baseVersion)));
        Object manifest = input.getOrDefault("manifest", Map.of());
        Object artifacts = input.getOrDefault("artifacts", Map.of());
        String manifestJson = manifest instanceof String ? String.valueOf(manifest) : toJson(manifest);
        String artifactsJson = artifacts instanceof String ? String.valueOf(artifacts) : toJson(artifacts);
        String status = String.valueOf(input.getOrDefault("status", "PUBLISHED")).toUpperCase(Locale.ROOT);
        String hash = String.valueOf(input.getOrDefault("hash", ""));
        String signature = String.valueOf(input.getOrDefault("signature", ""));
        if ("PUBLISHED".equalsIgnoreCase(status) && (!StringUtils.hasText(hash) || !StringUtils.hasText(signature))) {
            insertAudit(
                "publish_market_release",
                itemCode + ":" + version,
                role,
                "DENIED",
                Map.of("reason", "missing_signature", "status", status)
            );
            throw new IllegalArgumentException("missing field: hash/signature");
        }
        calmRepository.upsertMarketRelease(
            Map.of(
                "itemCode", itemCode,
                "version", version,
                "manifest", manifestJson,
                "artifacts", artifactsJson,
                "hash", hash,
                "signature", signature,
                "status", status,
                "createdBy", role
            )
        );
        if ("PUBLISHED".equalsIgnoreCase(status)) {
            calmRepository.upsertMarketItemCurrentVersion(itemCode, version);
        }
        insertAudit(
            "publish_market_release",
            itemCode + ":" + version,
            role,
            "SUCCESS",
            Map.of("status", status)
        );
        return ResponseEntity.ok(Map.of("ok", true, "itemCode", itemCode, "version", version, "status", status));
    }

    @PostMapping("/market/install")
    public ResponseEntity<Map<String, Object>> installMarketItem(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "OPERATOR");
        validateRequired(request, "itemCode", "orgCode");
        String itemCode = String.valueOf(request.get("itemCode"));
        String orgCode = String.valueOf(request.get("orgCode"));
        Map<String, Object> item = calmRepository.getMarketItem(itemCode);
        if (item == null) {
            throw new IllegalArgumentException("NOT_FOUND");
        }
        String kind = String.valueOf(item.getOrDefault("kind", ""));
        Map<String, Object> existing = calmRepository.getMarketInstall(itemCode, orgCode);
        String version = String.valueOf(request.getOrDefault("version", item.getOrDefault("current_version", "")));
        if (!StringUtils.hasText(version)) {
            version = "v1.0.0";
        }
        String previousVersion = existing == null ? "" : String.valueOf(existing.getOrDefault("installed_version", ""));
        if (previousVersion.equalsIgnoreCase(version)) {
            previousVersion = existing == null ? "" : String.valueOf(existing.getOrDefault("previous_version", ""));
        }
        if ("CAPABILITY_PACK".equalsIgnoreCase(kind)) {
            Map<String, Object> release = calmRepository.getMarketRelease(itemCode, version);
            if (release == null) {
                insertAudit(
                    "install_market_item",
                    itemCode + "@" + orgCode,
                    role,
                    "DENIED",
                    Map.of("reason", "release_not_found", "itemCode", itemCode, "orgCode", orgCode, "version", version)
                );
                throw new IllegalArgumentException("NOT_FOUND");
            }
            List<String> requiredTools = extractRequiredTools(release.get("manifest"));
            if (!requiredTools.isEmpty()) {
                for (String toolCode : requiredTools) {
                    Map<String, Object> tool = calmRepository.getTool(toolCode);
                    if (tool == null || !Boolean.TRUE.equals(tool.get("enabled"))) {
                        String actionCode = marketplaceActionCode("INSTALL_FAIL", itemCode, orgCode);
                        String title = "Marketplace install failed: " + itemCode + "@" + orgCode;
                        calmRepository.createPhase3ActionIfAbsent(
                            Map.of(
                                "actionCode", actionCode,
                                "title", title,
                                "actionType", "Phase4 Marketplace",
                                "priority", "P1",
                                "ownerRole", "PLATFORM_ENGINEER",
                                "status", "TODO",
                                "acceptanceCriteria", "Enable required tool(s) and retry install",
                                "notes", "missingOrDisabledTool=" + toolCode + ", targetVersion=" + version
                            )
                        );
                        insertAudit(
                            "install_market_item",
                            itemCode + "@" + orgCode,
                            role,
                            "DENIED",
                            Map.of("reason", "dependency_missing", "toolCode", toolCode, "itemCode", itemCode, "orgCode", orgCode)
                        );
                        throw new IllegalArgumentException("FORBIDDEN");
                    }
                }
            }
        }
        calmRepository.upsertMarketInstall(
            Map.of(
                "itemCode", itemCode,
                "orgCode", orgCode,
                "installedVersion", version,
                "previousVersion", previousVersion == null ? "" : previousVersion,
                "status", "INSTALLED",
                "installedBy", role
            )
        );
        if ("TOOL".equalsIgnoreCase(kind)) {
            String toolCode = itemCode.startsWith("tool:") ? itemCode.substring("tool:".length()) : itemCode;
            calmRepository.updateToolEnabled(toolCode, true);
            calmRepository.updateMarketItemStatus(itemCode, "ACTIVE");
        }
        syncCapabilityPackVersion(itemCode, version, previousVersion, "INSTALLED");
        insertAudit(
            "install_market_item",
            itemCode + "@" + orgCode,
            role,
            "SUCCESS",
            Map.of("version", version, "kind", kind)
        );
        return ResponseEntity.ok(Map.of("ok", true, "itemCode", itemCode, "orgCode", orgCode, "version", version));
    }

    @PostMapping("/market/uninstall")
    public ResponseEntity<Map<String, Object>> uninstallMarketItem(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "OPERATOR");
        validateRequired(request, "itemCode", "orgCode");
        String itemCode = String.valueOf(request.get("itemCode"));
        String orgCode = String.valueOf(request.get("orgCode"));
        Map<String, Object> item = calmRepository.getMarketItem(itemCode);
        if (item == null) {
            throw new IllegalArgumentException("NOT_FOUND");
        }
        String kind = String.valueOf(item.getOrDefault("kind", ""));
        Map<String, Object> existing = calmRepository.getMarketInstall(itemCode, orgCode);
        String existingVersion = existing == null ? "" : String.valueOf(existing.getOrDefault("installed_version", ""));
        String version = StringUtils.hasText(existingVersion)
            ? existingVersion
            : String.valueOf(request.getOrDefault("version", item.getOrDefault("current_version", "v1.0.0")));
        String previousVersion = existing == null ? "" : String.valueOf(existing.getOrDefault("installed_version", ""));
        calmRepository.upsertMarketInstall(
            Map.of(
                "itemCode", itemCode,
                "orgCode", orgCode,
                "installedVersion", version,
                "previousVersion", previousVersion == null ? "" : previousVersion,
                "status", "UNINSTALLED",
                "installedBy", role
            )
        );
        if ("TOOL".equalsIgnoreCase(kind)) {
            String toolCode = itemCode.startsWith("tool:") ? itemCode.substring("tool:".length()) : itemCode;
            calmRepository.updateToolEnabled(toolCode, false);
            calmRepository.updateMarketItemStatus(itemCode, "DISABLED");
        }
        syncCapabilityPackVersion(itemCode, version, previousVersion, "UNINSTALLED");
        insertAudit(
            "uninstall_market_item",
            itemCode + "@" + orgCode,
            role,
            "SUCCESS",
            Map.of("version", version, "kind", kind)
        );
        return ResponseEntity.ok(Map.of("ok", true, "itemCode", itemCode, "orgCode", orgCode, "version", version));
    }

    @PostMapping("/market/rollback")
    public ResponseEntity<Map<String, Object>> rollbackMarketInstall(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "OPERATOR");
        validateRequired(request, "itemCode", "orgCode");
        String itemCode = String.valueOf(request.get("itemCode"));
        String orgCode = String.valueOf(request.get("orgCode"));
        Map<String, Object> item = calmRepository.getMarketItem(itemCode);
        if (item == null) {
            throw new IllegalArgumentException("NOT_FOUND");
        }
        Map<String, Object> existing = calmRepository.getMarketInstall(itemCode, orgCode);
        if (existing == null) {
            throw new IllegalArgumentException("NOT_FOUND");
        }
        String kind = String.valueOf(item.getOrDefault("kind", ""));
        String explicitRollback = String.valueOf(request.getOrDefault("rollbackVersion", ""));
        String previousVersion = String.valueOf(existing.getOrDefault("previous_version", ""));
        String currentVersion = String.valueOf(existing.getOrDefault("installed_version", ""));
        String rollbackVersion = StringUtils.hasText(explicitRollback)
            ? explicitRollback
            : (StringUtils.hasText(previousVersion) ? previousVersion : currentVersion);
        if (!StringUtils.hasText(rollbackVersion)) {
            throw new IllegalArgumentException("INVALID_STATUS");
        }
        calmRepository.upsertMarketInstall(
            Map.of(
                "itemCode", itemCode,
                "orgCode", orgCode,
                "installedVersion", rollbackVersion,
                "previousVersion", currentVersion == null ? "" : currentVersion,
                "status", "INSTALLED",
                "installedBy", role
            )
        );
        if ("TOOL".equalsIgnoreCase(kind)) {
            String toolCode = itemCode.startsWith("tool:") ? itemCode.substring("tool:".length()) : itemCode;
            calmRepository.updateToolEnabled(toolCode, true);
            calmRepository.updateMarketItemStatus(itemCode, "ACTIVE");
        }
        syncCapabilityPackVersion(itemCode, rollbackVersion, currentVersion, "ROLLED_BACK");
        insertAudit(
            "rollback_market_install",
            itemCode + "@" + orgCode,
            role,
            "SUCCESS",
            Map.of("from", currentVersion, "to", rollbackVersion, "kind", kind)
        );
        return ResponseEntity.ok(Map.of("ok", true, "itemCode", itemCode, "orgCode", orgCode, "from", currentVersion, "to", rollbackVersion));
    }

    @GetMapping("/market/installs")
    public List<Map<String, Object>> listMarketInstalls(
        @RequestParam String orgCode,
        @RequestParam(defaultValue = "50") Integer limit
    ) {
        return calmRepository.listMarketInstalls(orgCode, limit == null ? 50 : limit);
    }

    @GetMapping("/memory/search")
    public List<Map<String, Object>> searchMemory(
        @RequestParam String keyword,
        @RequestParam(defaultValue = "5") Integer limit
    ) {
        return calmRepository.searchMemory(keyword, limit);
    }

    @PostMapping("/memory")
    public ResponseEntity<Map<String, Object>> createMemory(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "OPERATOR");
        validateRequired(request, "title", "content");
        calmRepository.createMemory(request);
        insertAudit("create_memory", String.valueOf(request.get("title")), role, "SUCCESS", request);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/ontology/types")
    public List<Map<String, Object>> listOntologyTypes() {
        return calmRepository.listOntologyTypes();
    }

    @PostMapping("/ontology/types")
    public ResponseEntity<Map<String, Object>> upsertOntologyType(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN");
        validateRequired(request, "typeCode", "displayName");
        calmRepository.upsertOntologyType(request);
        insertAudit("upsert_ontology_type", String.valueOf(request.get("typeCode")), role, "SUCCESS", request);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/ontology/entities")
    public List<Map<String, Object>> listOntologyEntities(@RequestParam(required = false) String typeCode) {
        return calmRepository.listOntologyEntities(typeCode);
    }

    @PostMapping("/ontology/entities")
    public ResponseEntity<Map<String, Object>> upsertOntologyEntity(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "OPERATOR");
        validateRequired(request, "entityCode", "typeCode", "name");
        Object attributes = request.getOrDefault("attributes", Map.of());
        Map<String, Object> model = new LinkedHashMap<>(request);
        model.put("attributesJson", toJson(attributes));
        calmRepository.upsertOntologyEntity(model);
        insertAudit("upsert_ontology_entity", String.valueOf(request.get("entityCode")), role, "SUCCESS", request);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/graph/relations")
    public List<Map<String, Object>> listSemanticRelations(@RequestParam(required = false) String entityCode) {
        return calmRepository.listSemanticRelations(entityCode);
    }

    @PostMapping("/graph/relations")
    public ResponseEntity<Map<String, Object>> upsertSemanticRelation(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "OPERATOR");
        validateRequired(request, "fromEntityCode", "toEntityCode", "relationType");
        Object evidence = request.getOrDefault("evidence", Map.of());
        Map<String, Object> model = new LinkedHashMap<>(request);
        model.put("evidenceJson", toJson(evidence));
        calmRepository.upsertSemanticRelation(model);
        insertAudit("upsert_semantic_relation", String.valueOf(request.get("relationType")), role, "SUCCESS", request);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/graph/neighbors/{entityCode}")
    public List<Map<String, Object>> listNeighbors(
        @PathVariable String entityCode,
        @RequestParam(defaultValue = "50") Integer limit
    ) {
        return calmRepository.listNeighbors(entityCode, limit == null ? 50 : limit);
    }

    @GetMapping("/evaluation/rules")
    public List<Map<String, Object>> listEvaluationRules() {
        return calmRepository.listEvaluationRules();
    }

    @PostMapping("/evaluation/rules")
    public ResponseEntity<Map<String, Object>> upsertEvaluationRule(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN");
        validateRequired(
            request,
            "ruleCode",
            "successRateMin",
            "manualCorrectionRateMax",
            "durationMsMax",
            "qualityImprovementMin",
            "riskEventsMax"
        );
        calmRepository.upsertEvaluationRule(request);
        insertAudit("upsert_evaluation_rule", String.valueOf(request.get("ruleCode")), role, "SUCCESS", request);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/distillation/suggestions")
    public List<Map<String, Object>> listDistillationSuggestions() {
        return calmRepository.listDistillationSuggestions();
    }

    @PostMapping("/distillation/suggestions/{suggestionId}/adopt")
    public ResponseEntity<Map<String, Object>> adoptSuggestion(
        @PathVariable Long suggestionId,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN");
        Map<String, Object> suggestion = calmRepository.getDistillationSuggestion(suggestionId);
        if (suggestion == null) {
            throw new IllegalArgumentException("NOT_FOUND");
        }
        String packCode = String.valueOf(suggestion.get("pack_code"));
        String suggestedVersion = String.valueOf(suggestion.get("suggested_version"));
        calmRepository.createPack(
            Map.of(
                "packCode", packCode,
                "version", suggestedVersion,
                "status", "draft",
                "grayPercent", 0,
                "description", "From distillation suggestion #" + suggestionId
            )
        );
        calmRepository.updateDistillationStatus(suggestionId, "ADOPTED");
        insertAudit("adopt_suggestion", packCode + ":" + suggestedVersion, role, "SUCCESS", suggestion);
        return ResponseEntity.ok(Map.of("ok", true, "packCode", packCode, "version", suggestedVersion));
    }

    @GetMapping("/audit")
    public List<Map<String, Object>> listAudit() {
        return calmRepository.listAudit();
    }

    @GetMapping("/phase2/dashboard")
    public Map<String, Object> getPhase2Dashboard(@RequestParam(defaultValue = "14") Integer days) {
        return calmRepository.getPhase2Dashboard(days);
    }

    @GetMapping("/stages/readiness")
    public Map<String, Object> getStagesReadiness() {
        return calmRepository.getStageReadiness();
    }

    @GetMapping("/phase2/actions")
    public List<Map<String, Object>> listPhase2Actions() {
        return calmRepository.listPhase2Actions();
    }

    @PostMapping("/phase2/actions")
    public ResponseEntity<Map<String, Object>> createPhase2Action(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "REVIEWER");
        validateRequired(request, "actionCode", "title", "ownerRole");
        calmRepository.createPhase2Action(request);
        insertAudit("create_phase2_action", String.valueOf(request.get("actionCode")), role, "SUCCESS", request);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @PostMapping("/phase2/actions/{actionCode}/status")
    public ResponseEntity<Map<String, Object>> updatePhase2ActionStatus(
        @PathVariable String actionCode,
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "REVIEWER");
        validateRequired(request, "status");
        String status = String.valueOf(request.get("status")).toUpperCase(Locale.ROOT);
        if (!ACTION_STATUSES.contains(status)) {
            throw new IllegalArgumentException("INVALID_STATUS");
        }
        String notes = String.valueOf(request.getOrDefault("notes", ""));
        int updated = calmRepository.updatePhase2ActionStatus(actionCode, status, notes);
        if (updated <= 0) {
            throw new IllegalArgumentException("NOT_FOUND");
        }
        insertAudit(
            "update_phase2_action_status",
            actionCode,
            role,
            "SUCCESS",
            Map.of("status", status, "notes", notes)
        );
        return ResponseEntity.ok(Map.of("ok", true, "actionCode", actionCode, "status", status));
    }

    @GetMapping("/phase3/dashboard")
    public Map<String, Object> getPhase3Dashboard(@RequestParam(defaultValue = "28") Integer days) {
        return calmRepository.getPhase3Dashboard(days);
    }

    @GetMapping("/phase4/dashboard")
    public Map<String, Object> getPhase4Dashboard(@RequestParam(defaultValue = "14") Integer days) {
        return calmRepository.getPhase4Dashboard(days);
    }

    @GetMapping("/phase3/readiness")
    public Map<String, Object> getPhase3Readiness() {
        return calmRepository.getPhase3Readiness();
    }

    @GetMapping("/phase3/actions")
    public List<Map<String, Object>> listPhase3Actions() {
        return calmRepository.listPhase3Actions();
    }

    @PostMapping("/phase3/actions")
    public ResponseEntity<Map<String, Object>> createPhase3Action(
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "REVIEWER");
        validateRequired(request, "actionCode", "title", "ownerRole");
        calmRepository.createPhase3Action(request);
        insertAudit("create_phase3_action", String.valueOf(request.get("actionCode")), role, "SUCCESS", request);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @PostMapping("/phase3/actions/{actionCode}/status")
    public ResponseEntity<Map<String, Object>> updatePhase3ActionStatus(
        @PathVariable String actionCode,
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "REVIEWER");
        validateRequired(request, "status");
        String status = String.valueOf(request.get("status")).toUpperCase(Locale.ROOT);
        if (!ACTION_STATUSES.contains(status)) {
            throw new IllegalArgumentException("INVALID_STATUS");
        }
        String notes = String.valueOf(request.getOrDefault("notes", ""));
        int updated = calmRepository.updatePhase3ActionStatus(actionCode, status, notes);
        if (updated <= 0) {
            throw new IllegalArgumentException("NOT_FOUND");
        }
        insertAudit(
            "update_phase3_action_status",
            actionCode,
            role,
            "SUCCESS",
            Map.of("status", status, "notes", notes)
        );
        return ResponseEntity.ok(Map.of("ok", true, "actionCode", actionCode, "status", status));
    }

    private void validateRequired(Map<String, Object> request, String... keys) {
        for (String key : keys) {
            Object value = request.get(key);
            if (value == null || !StringUtils.hasText(String.valueOf(value))) {
                throw new IllegalArgumentException("missing field: " + key);
            }
        }
    }

    private void insertAudit(String action, String target, String actor, String result, Map<String, Object> payload) {
        calmRepository.insertAudit(
            Map.of(
                "actor", actor,
                "action", action,
                "target", target,
                "result", result,
                "traceId", UUID.randomUUID().toString(),
                "payload", toJson(payload)
            )
        );
    }

    private Map<String, Object> getJobOrThrow(String jobCode) {
        Map<String, Object> job = calmRepository.getOpcJob(jobCode);
        if (job == null) {
            throw new IllegalArgumentException("NOT_FOUND");
        }
        return job;
    }

    private Map<String, Object> getToolOrThrow(String toolCode) {
        Map<String, Object> tool = calmRepository.getTool(toolCode);
        if (tool == null) {
            throw new IllegalArgumentException("NOT_FOUND");
        }
        return tool;
    }

    private boolean evaluateByRule(Map<String, Object> runtimeResult, Map<String, Object> rule) {
        if (rule == null) {
            return true;
        }
        double successRate = toDouble(runtimeResult.getOrDefault("successRate", 0));
        double manualCorrectionRate = toDouble(runtimeResult.getOrDefault("manualCorrectionRate", 100));
        long durationMs = toLong(runtimeResult.getOrDefault("durationMs", Long.MAX_VALUE));
        double qualityImprovement = toDouble(runtimeResult.getOrDefault("qualityImprovement", 0));
        int riskEvents = (int) toLong(runtimeResult.getOrDefault("riskEvents", 1));
        return successRate >= toDouble(rule.get("success_rate_min"))
            && manualCorrectionRate <= toDouble(rule.get("manual_correction_rate_max"))
            && durationMs <= toLong(rule.get("duration_ms_max"))
            && qualityImprovement >= toDouble(rule.get("quality_improvement_min"))
            && riskEvents <= toLong(rule.get("risk_events_max"));
    }

    private double toDouble(Object value) {
        return Double.parseDouble(String.valueOf(value));
    }

    private long toLong(Object value) {
        return Long.parseLong(String.valueOf(value));
    }

    private String nextVersion(String baseVersion) {
        if (!StringUtils.hasText(baseVersion)) {
            return "v1.0.1";
        }
        String normalized = baseVersion.startsWith("v") ? baseVersion.substring(1) : baseVersion;
        String[] parts = normalized.split("\\.");
        List<Integer> numbers = new ArrayList<>();
        for (String part : parts) {
            numbers.add(Integer.parseInt(part));
        }
        while (numbers.size() < 3) {
            numbers.add(0);
        }
        numbers.set(2, numbers.get(2) + 1);
        return "v" + numbers.get(0) + "." + numbers.get(1) + "." + numbers.get(2);
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("invalid audit payload");
        }
    }

    private Map<String, Object> jsonObjectToMap(Object value) {
        if (value == null) {
            return Map.of();
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() == null) {
                    continue;
                }
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        }
        String raw = String.valueOf(value);
        if (!StringUtils.hasText(raw)) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(raw, new TypeReference<Map<String, Object>>() {});
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private List<String> extractRequiredTools(Object manifestValue) {
        Map<String, Object> manifest = jsonObjectToMap(manifestValue);
        if (manifest.isEmpty()) {
            return List.of();
        }
        Map<String, Object> deps = jsonObjectToMap(manifest.get("dependencies"));
        Object tools = deps.get("tools");
        if (tools instanceof List<?> list) {
            List<String> result = new ArrayList<>();
            for (Object item : list) {
                if (item == null) {
                    continue;
                }
                String toolCode = String.valueOf(item).trim();
                if (StringUtils.hasText(toolCode)) {
                    result.add(toolCode);
                }
            }
            return result;
        }
        return List.of();
    }

    private String marketplaceActionCode(String prefix, String itemCode, String orgCode) {
        String seed = prefix + "|" + itemCode + "|" + orgCode;
        String shortId = UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
        return ("P4-MKT-" + shortId.substring(0, 10).toUpperCase(Locale.ROOT));
    }

    private void syncCapabilityPackVersion(String itemCode, String version, String previousVersion, String lifecycleStatus) {
        if (!itemCode.startsWith("pack:")) {
            return;
        }
        String packCode = itemCode.substring("pack:".length());
        if (!StringUtils.hasText(packCode) || !StringUtils.hasText(version)) {
            return;
        }
        Map<String, Object> targetPack = calmRepository.getPack(packCode, version);
        if (targetPack == null) {
            calmRepository.createPack(
                Map.of(
                    "packCode", packCode,
                    "version", version,
                    "status", "draft",
                    "grayPercent", 0,
                    "description", "Synced from marketplace install lifecycle"
                )
            );
        }
        if ("UNINSTALLED".equalsIgnoreCase(lifecycleStatus)) {
            calmRepository.updatePackStatus(packCode, version, "draft", 0, null);
            return;
        }
        if ("ROLLED_BACK".equalsIgnoreCase(lifecycleStatus) && StringUtils.hasText(previousVersion) && !previousVersion.equalsIgnoreCase(version)) {
            Map<String, Object> previousPack = calmRepository.getPack(packCode, previousVersion);
            if (previousPack != null) {
                calmRepository.updatePackStatus(packCode, previousVersion, "rolledback", 0, version);
            }
        }
        calmRepository.updatePackStatus(packCode, version, "published", 100, null);
    }

    private void upsertEntityInternal(
        String entityCode,
        String typeCode,
        String name,
        Map<String, Object> attributes,
        String source
    ) {
        calmRepository.upsertOntologyEntity(
            Map.of(
                "entityCode", entityCode,
                "typeCode", typeCode,
                "name", name,
                "attributesJson", toJson(attributes == null ? Map.of() : attributes),
                "source", source == null ? "auto" : source
            )
        );
    }

    private void upsertRelationInternal(
        String fromEntityCode,
        String toEntityCode,
        String relationType,
        double weight,
        Map<String, Object> evidence
    ) {
        calmRepository.upsertSemanticRelation(
            Map.of(
                "fromEntityCode", fromEntityCode,
                "toEntityCode", toEntityCode,
                "relationType", relationType,
                "weight", weight,
                "evidenceJson", toJson(evidence == null ? Map.of() : evidence)
            )
        );
    }

    private static final Pattern SQL_COMMENT_BLOCK = Pattern.compile("/\\*[\\s\\S]*?\\*/");
    private static final Pattern SQL_COMMENT_LINE = Pattern.compile("(?m)--.*$");
    private static final Pattern SQL_FROM_JOIN = Pattern.compile("(?i)\\b(from|join)\\s+([a-zA-Z0-9_\\.\\\"]+)");

    private LinkedHashSet<String> extractSqlTables(String sql) {
        if (!StringUtils.hasText(sql)) {
            return new LinkedHashSet<>();
        }
        String cleaned = SQL_COMMENT_BLOCK.matcher(sql).replaceAll(" ");
        cleaned = SQL_COMMENT_LINE.matcher(cleaned).replaceAll(" ");
        Matcher matcher = SQL_FROM_JOIN.matcher(cleaned);
        LinkedHashSet<String> tables = new LinkedHashSet<>();
        while (matcher.find()) {
            String token = matcher.group(2);
            if (!StringUtils.hasText(token)) {
                continue;
            }
            token = token.trim();
            if (token.startsWith("(")) {
                continue;
            }
            token = token.replace("\"", "");
            String[] parts = token.split("\\.");
            String table = parts.length == 0 ? token : parts[parts.length - 1];
            table = table.trim();
            if (!StringUtils.hasText(table)) {
                continue;
            }
            if (table.equalsIgnoreCase("select")) {
                continue;
            }
            tables.add(table);
        }
        return tables;
    }

    private Map<String, Object> buildImpactReport(String rootEntityCode, int depth, int limit, Set<String> relationTypes) {
        int safeDepth = Math.max(1, Math.min(depth, 5));
        int safeLimit = Math.max(10, Math.min(limit, 2000));
        Set<String> relFilter = relationTypes == null ? Set.of() : relationTypes;

        LinkedHashSet<String> visitedNodes = new LinkedHashSet<>();
        LinkedHashSet<String> frontier = new LinkedHashSet<>();
        visitedNodes.add(rootEntityCode);
        frontier.add(rootEntityCode);

        List<Map<String, Object>> edges = new ArrayList<>();
        java.util.HashSet<String> visitedEdges = new java.util.HashSet<>();

        for (int hop = 1; hop <= safeDepth && !frontier.isEmpty(); hop++) {
            List<String> frontierList = new ArrayList<>(frontier);
            frontier.clear();
            List<Map<String, Object>> relations = calmRepository.listSemanticRelationsByEntities(frontierList, safeLimit);
            for (Map<String, Object> r : relations) {
                String from = String.valueOf(r.get("from_entity_code"));
                String to = String.valueOf(r.get("to_entity_code"));
                String type = String.valueOf(r.get("relation_type"));
                if (!relFilter.isEmpty() && !relFilter.contains(type)) {
                    continue;
                }
                boolean connects = frontierList.contains(from) || frontierList.contains(to);
                if (!connects) {
                    continue;
                }
                String key = from + "|" + type + "|" + to;
                if (!visitedEdges.add(key)) {
                    continue;
                }
                edges.add(Map.of("from", from, "to", to, "type", type, "createdAt", r.get("created_at")));
                if (visitedNodes.add(from)) {
                    frontier.add(from);
                }
                if (visitedNodes.add(to)) {
                    frontier.add(to);
                }
            }
        }

        List<Map<String, Object>> nodeRows = calmRepository.getOntologyEntitiesByCodes(new ArrayList<>(visitedNodes));
        java.util.HashMap<String, Map<String, Object>> nodeByCode = new java.util.HashMap<>();
        for (Map<String, Object> row : nodeRows) {
            nodeByCode.put(
                String.valueOf(row.get("entity_code")),
                Map.of(
                    "entityCode", row.get("entity_code"),
                    "typeCode", row.get("type_code"),
                    "name", row.get("name")
                )
            );
        }
        List<Map<String, Object>> nodes = new ArrayList<>();
        java.util.HashMap<String, Integer> typeCounts = new java.util.HashMap<>();
        for (String code : visitedNodes) {
            Map<String, Object> n = nodeByCode.getOrDefault(code, Map.of("entityCode", code, "typeCode", "unknown", "name", code));
            nodes.add(n);
            String t = String.valueOf(n.get("typeCode"));
            typeCounts.put(t, typeCounts.getOrDefault(t, 0) + 1);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("root", rootEntityCode);
        summary.put("depth", safeDepth);
        summary.put("relationTypes", relFilter);
        summary.put("nodeCount", nodes.size());
        summary.put("edgeCount", edges.size());
        summary.put("typeCounts", typeCounts);

        return Map.of("summary", summary, "nodes", nodes, "edges", edges);
    }

    private Map<String, Object> autoRunLineageRemediation(String remediationJobCode, String rootDatasetEntityCode) {
        List<Map<String, Object>> neighbors = calmRepository.listNeighbors(rootDatasetEntityCode, 50);
        String depDatasetEntityCode = "";
        for (Map<String, Object> n : neighbors) {
            if (!"OUT".equals(String.valueOf(n.get("direction")))) {
                continue;
            }
            if (!"DEPENDS_ON".equals(String.valueOf(n.get("relation_type")))) {
                continue;
            }
            if (!"dataset".equals(String.valueOf(n.get("neighbor_type_code")))) {
                continue;
            }
            depDatasetEntityCode = String.valueOf(n.get("neighbor_entity_code"));
            break;
        }
        if (!StringUtils.hasText(depDatasetEntityCode)) {
            calmRepository.appendEvidence(
                Map.of(
                    "jobCode", remediationJobCode,
                    "stepName", "autonomy_execute",
                    "toolName", "autonomy",
                    "resultCode", "SKIPPED",
                    "detail", toJson(Map.of("reason", "no_depends_on_edge", "root", rootDatasetEntityCode))
                )
            );
            calmRepository.updateOpcStatus(remediationJobCode, "FAILED");
            return Map.of("pass", false, "reason", "no_depends_on_edge");
        }

        String root = rootDatasetEntityCode.startsWith("dataset:") ? rootDatasetEntityCode.substring("dataset:".length()) : rootDatasetEntityCode;
        String dep = depDatasetEntityCode.startsWith("dataset:") ? depDatasetEntityCode.substring("dataset:".length()) : depDatasetEntityCode;
        String sql = "SELECT 1 FROM " + root + " a JOIN " + dep + " b ON 1=1 LIMIT 1";

        calmRepository.updateOpcStatus(remediationJobCode, "RUNNING");
        calmRepository.appendEvidence(
            Map.of(
                "jobCode", remediationJobCode,
                "stepName", "input_snapshot",
                "resultCode", "SUCCESS",
                "detail", toJson(Map.of("dataset", root, "depDataset", dep, "sql", sql))
            )
        );
        Map<String, Object> runtimePayload = new LinkedHashMap<>();
        runtimePayload.put("jobCode", remediationJobCode);
        runtimePayload.put("rule", "sql_lineage_validation");
        runtimePayload.put("dataset", root);
        runtimePayload.put("action", "query");
        runtimePayload.put("toolCode", "sql_tool");
        runtimePayload.put("sql", sql);
        runtimePayload.put("limit", 1);
        runtimePayload.put("memoryContext", List.of());
        runtimePayload.put("graphContext", Map.of("root", rootDatasetEntityCode, "dep", depDatasetEntityCode));
        Map<String, Object> runtimeResult = runtimeClient.run(runtimePayload);
        calmRepository.appendEvidence(
            Map.of(
                "jobCode", remediationJobCode,
                "stepName", "runtime_execute",
                "toolName", "sql_tool",
                "resultCode", String.valueOf(runtimeResult.getOrDefault("status", "SUCCESS")),
                "detail", toJson(runtimeResult)
            )
        );
        calmRepository.upsertEvaluation(
            Map.of(
                "jobCode", remediationJobCode,
                "successRate", runtimeResult.getOrDefault("successRate", 100),
                "manualCorrectionRate", runtimeResult.getOrDefault("manualCorrectionRate", 0),
                "durationMs", runtimeResult.getOrDefault("durationMs", 1000),
                "qualityImprovement", runtimeResult.getOrDefault("qualityImprovement", 0),
                "riskEvents", runtimeResult.getOrDefault("riskEvents", 0)
            )
        );
        Map<String, Object> rule = calmRepository.getDefaultEvaluationRule();
        boolean pass = evaluateByRule(runtimeResult, rule);
        calmRepository.appendEvidence(
            Map.of(
                "jobCode", remediationJobCode,
                "stepName", "evaluation_gate",
                "resultCode", pass ? "PASS" : "FAIL",
                "detail", toJson(Map.of("rule", rule, "metrics", runtimeResult))
            )
        );
        calmRepository.updateOpcStatus(remediationJobCode, pass ? "DONE" : "FAILED");
        return Map.of("pass", pass, "root", rootDatasetEntityCode, "dep", depDatasetEntityCode);
    }
}
