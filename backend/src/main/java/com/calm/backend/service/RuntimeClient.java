package com.calm.backend.service;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class RuntimeClient {

    private final RestTemplate restTemplate = new RestTemplate();
    private final String runtimeUrl;

    public RuntimeClient(@Value("${calm.runtime.url}") String runtimeUrl) {
        this.runtimeUrl = runtimeUrl;
    }

    public Map<String, Object> run(Map<String, Object> payload) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);
        return restTemplate.postForObject(runtimeUrl + "/runtime/execute", entity, Map.class);
    }
}

