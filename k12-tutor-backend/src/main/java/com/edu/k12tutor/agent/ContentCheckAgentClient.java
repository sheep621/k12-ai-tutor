package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/** Thin client for the mandatory final content-safety gate. */
@Component
public class ContentCheckAgentClient extends BaseAgentClient {

    private final AgentProperties properties;

    public ContentCheckAgentClient(RestTemplate restTemplate, AgentProperties properties) {
        super(restTemplate);
        this.properties = properties;
    }

    public JsonNode check(String contentType, String content, String referenceBasis, String targetAudience,
                          String reviewFocus, String notes) {
        String baseUrl = properties.getContentCheck().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("content-check agent is not configured");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("content_type", contentType);
        body.put("original_content", content);
        body.put("reference_basis", referenceBasis == null ? "" : referenceBasis);
        body.put("target_audience", targetAudience == null ? "K12 students" : targetAudience);
        body.put("review_focus", reviewFocus == null ? "K12 safety and publishability" : reviewFocus);
        body.put("notes", notes == null ? "" : notes);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String response = restTemplate.postForObject(baseUrl + "/api/content-check/generate-structured",
                new HttpEntity<>(body, headers), String.class);
        try {
            return objectMapper.readTree(response == null ? "{}" : response);
        } catch (Exception e) {
            throw new IllegalStateException("content-check returned invalid response", e);
        }
    }
}
