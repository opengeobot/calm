package com.calm.backend.web;

import com.calm.backend.repository.CalmRepository;
import com.calm.backend.security.RoleGuard;
import com.calm.backend.service.RuntimeClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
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
        String jobCode = "JOB-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Map<String, Object> model = new LinkedHashMap<>(request);
        model.put("jobCode", jobCode);
        model.put("status", "PENDING");
        calmRepository.createOpcJob(model);
        calmRepository.appendEvidence(
            Map.of(
                "jobCode", jobCode,
                "stepName", "job_created",
                "resultCode", "SUCCESS",
                "detail", "{\"message\":\"opc created\"}"
            )
        );
        insertAudit("create_job", jobCode, role, "SUCCESS", model);

        if ("HIGH".equalsIgnoreCase(String.valueOf(request.get("riskLevel")))) {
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
        String approver = request == null ? "reviewer" : String.valueOf(request.getOrDefault("approver", "reviewer"));
        String status = request == null ? "APPROVED" : String.valueOf(request.getOrDefault("status", "APPROVED"));
        String reason = request == null ? "" : String.valueOf(request.getOrDefault("reason", ""));
        calmRepository.createApproval(Map.of("jobCode", jobCode, "approver", approver, "status", status, "reason", reason));
        calmRepository.updateOpcStatus(jobCode, "APPROVED");
        calmRepository.appendEvidence(
            Map.of("jobCode", jobCode, "stepName", "approval", "resultCode", status, "detail", "{\"approver\":\"" + approver + "\"}")
        );
        insertAudit("approve_job", jobCode, role, "SUCCESS", Map.of("approver", approver, "status", status));
        return ResponseEntity.ok(Map.of("ok", true, "jobCode", jobCode));
    }

    @PostMapping("/opc/jobs/{jobCode}/run")
    public ResponseEntity<Map<String, Object>> runJob(
        @PathVariable String jobCode,
        @RequestBody Map<String, Object> request,
        @RequestHeader(name = "X-Role", defaultValue = "VIEWER") String role
    ) {
        roleGuard.requireRole(role, "ADMIN", "OPERATOR");
        calmRepository.updateOpcStatus(jobCode, "RUNNING");
        Map<String, Object> runtimePayload = new LinkedHashMap<>();
        runtimePayload.put("jobCode", jobCode);
        runtimePayload.put("rule", request.getOrDefault("rule", "null_check"));
        runtimePayload.put("dataset", request.getOrDefault("dataset", "customer_profile"));
        runtimePayload.put("action", request.getOrDefault("action", "repair"));
        Map<String, Object> runtimeResult = runtimeClient.run(runtimePayload);

        calmRepository.appendEvidence(
            Map.of(
                "jobCode", jobCode,
                "stepName", "runtime_execute",
                "toolName", "dataQualityTool",
                "resultCode", String.valueOf(runtimeResult.getOrDefault("status", "SUCCESS")),
                "detail", toJson(runtimeResult)
            )
        );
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
        calmRepository.updateOpcStatus(jobCode, "DONE");
        insertAudit("run_job", jobCode, role, "SUCCESS", runtimeResult);
        return ResponseEntity.ok(runtimeResult);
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

    @GetMapping("/audit")
    public List<Map<String, Object>> listAudit() {
        return calmRepository.listAudit();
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

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("invalid audit payload");
        }
    }
}

