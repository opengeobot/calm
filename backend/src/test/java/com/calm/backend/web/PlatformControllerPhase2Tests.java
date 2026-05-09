package com.calm.backend.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.calm.backend.repository.CalmRepository;
import com.calm.backend.security.RoleGuard;
import com.calm.backend.service.RuntimeClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.context.MessageSource;
import org.springframework.http.ResponseEntity;

class PlatformControllerPhase2Tests {

    private CalmRepository calmRepository;
    private PlatformController controller;

    @BeforeEach
    void setUp() {
        calmRepository = Mockito.mock(CalmRepository.class);
        RoleGuard roleGuard = new RoleGuard();
        RuntimeClient runtimeClient = Mockito.mock(RuntimeClient.class);
        MessageSource messageSource = Mockito.mock(MessageSource.class);
        controller = new PlatformController(calmRepository, roleGuard, runtimeClient, messageSource);
    }

    @Test
    void shouldReturnPhase2DashboardMetrics() {
        when(calmRepository.getPhase2Dashboard(14)).thenReturn(Map.of("windowDays", 14, "e2eSuccessRate", 88.2));

        Map<String, Object> result = controller.getPhase2Dashboard(14);

        assertEquals(14, result.get("windowDays"));
        assertEquals(88.2, result.get("e2eSuccessRate"));
        verify(calmRepository).getPhase2Dashboard(14);
    }

    @Test
    void shouldReturnStagesReadiness() {
        when(calmRepository.getStageReadiness()).thenReturn(Map.of("phase1Ready", false, "phase2Ready", false, "canStartPhase3", false));

        Map<String, Object> result = controller.getStagesReadiness();

        assertEquals(false, result.get("phase1Ready"));
        assertEquals(false, result.get("phase2Ready"));
        assertEquals(false, result.get("canStartPhase3"));
        verify(calmRepository).getStageReadiness();
    }

    @Test
    void shouldCreatePhase2ActionWhenReviewerRole() {
        Map<String, Object> request = Map.of(
            "actionCode", "ACT-900",
            "title", "phase2 test action",
            "ownerRole", "OPC_OWNER"
        );

        ResponseEntity<Map<String, Object>> response = controller.createPhase2Action(request, "REVIEWER");

        assertEquals(200, response.getStatusCode().value());
        assertEquals(true, response.getBody().get("ok"));
        verify(calmRepository).createPhase2Action(request);
        verify(calmRepository).insertAudit(
            Mockito.argThat(item ->
                "create_phase2_action".equals(item.get("action")) &&
                "ACT-900".equals(item.get("target")) &&
                "SUCCESS".equals(item.get("result"))
            )
        );
    }

    @Test
    void shouldUpdatePhase2ActionStatus() {
        when(calmRepository.updatePhase2ActionStatus(eq("ACT-900"), eq("DONE"), eq("done by test"))).thenReturn(1);

        ResponseEntity<Map<String, Object>> response = controller.updatePhase2ActionStatus(
            "ACT-900",
            Map.of("status", "done", "notes", "done by test"),
            "REVIEWER"
        );

        assertEquals(200, response.getStatusCode().value());
        assertEquals("DONE", response.getBody().get("status"));
        verify(calmRepository).updatePhase2ActionStatus("ACT-900", "DONE", "done by test");
    }

    @Test
    void shouldRejectInvalidPhase2Status() {
        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> controller.updatePhase2ActionStatus(
                "ACT-900",
                Map.of("status", "unknown"),
                "REVIEWER"
            )
        );
        assertEquals("INVALID_STATUS", error.getMessage());
    }

    @Test
    void shouldListPhase2Actions() {
        when(calmRepository.listPhase2Actions()).thenReturn(List.of(Map.of("action_code", "ACT-001", "status", "TODO")));

        List<Map<String, Object>> result = controller.listPhase2Actions();

        assertEquals(1, result.size());
        assertEquals("ACT-001", result.get(0).get("action_code"));
        verify(calmRepository).listPhase2Actions();
    }
}
