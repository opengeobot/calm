package com.calm.backend.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

class PlatformControllerPhase3OntologyTests {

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
    void shouldListOntologyTypes() {
        when(calmRepository.listOntologyTypes()).thenReturn(List.of(Map.of("type_code", "dataset")));

        List<Map<String, Object>> result = controller.listOntologyTypes();

        assertEquals(1, result.size());
        assertEquals("dataset", result.get(0).get("type_code"));
        verify(calmRepository).listOntologyTypes();
    }

    @Test
    void shouldUpsertOntologyTypeWhenAdmin() {
        ResponseEntity<Map<String, Object>> response = controller.upsertOntologyType(
            Map.of("typeCode", "dataset", "displayName", "数据集"),
            "ADMIN"
        );

        assertEquals(200, response.getStatusCode().value());
        verify(calmRepository).upsertOntologyType(Mockito.anyMap());
        verify(calmRepository).insertAudit(Mockito.argThat(item -> "upsert_ontology_type".equals(item.get("action"))));
    }

    @Test
    void shouldRejectOntologyTypeUpsertWithoutAdmin() {
        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> controller.upsertOntologyType(Map.of("typeCode", "dataset", "displayName", "数据集"), "OPERATOR")
        );
        assertEquals("FORBIDDEN", error.getMessage());
    }

    @Test
    void shouldUpsertOntologyEntityWhenOperator() {
        ResponseEntity<Map<String, Object>> response = controller.upsertOntologyEntity(
            Map.of("entityCode", "dataset:customer_profile", "typeCode", "dataset", "name", "customer_profile"),
            "OPERATOR"
        );

        assertEquals(200, response.getStatusCode().value());
        verify(calmRepository).upsertOntologyEntity(Mockito.anyMap());
    }

    @Test
    void shouldUpsertSemanticRelation() {
        ResponseEntity<Map<String, Object>> response = controller.upsertSemanticRelation(
            Map.of(
                "fromEntityCode", "dataset:customer_profile",
                "toEntityCode", "metric:customer_profile_null_rate",
                "relationType", "HAS_METRIC",
                "weight", 1.0
            ),
            "OPERATOR"
        );

        assertEquals(200, response.getStatusCode().value());
        verify(calmRepository).upsertSemanticRelation(Mockito.anyMap());
    }

    @Test
    void shouldListNeighbors() {
        when(calmRepository.listNeighbors("dataset:customer_profile", 50))
            .thenReturn(List.of(Map.of("neighbor_entity_code", "metric:customer_profile_null_rate")));

        List<Map<String, Object>> result = controller.listNeighbors("dataset:customer_profile", 50);

        assertEquals(1, result.size());
        verify(calmRepository).listNeighbors("dataset:customer_profile", 50);
    }
}

