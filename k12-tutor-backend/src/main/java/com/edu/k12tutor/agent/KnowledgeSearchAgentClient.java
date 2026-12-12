package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/** Connects uploaded teaching materials to the dynamic knowledge-search agent. */
@Slf4j
@Component
public class KnowledgeSearchAgentClient extends BaseAgentClient {

    private final AgentProperties props;

    public KnowledgeSearchAgentClient(RestTemplate restTemplate, AgentProperties props) {
        super(restTemplate);
        this.props = props;
    }

    public JsonNode indexAndQuery(File file, String kbId, String question,
                                 String courseName, String studentProfile) {
        return indexAndQuery(file, kbId, question, courseName, studentProfile, null, null, "", "", "");
    }

    /** Index uploads with their course scope so later evidence remains attributable and isolated. */
    public JsonNode indexAndQuery(File file, String kbId, String question,
                                  String courseName, String studentProfile, Long userId,
                                  Integer stage, String subject, String textbook, String chapter) {
        String baseUrl = props.getKnowledgeSearch().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank() || file == null || !file.isFile()) return null;
        try {
            MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
            parts.add("file", new FileSystemResource(file));
            parts.add("kb_id", kbId);
            parts.add("overwrite", "false");
            if (userId != null) parts.add("user_id", String.valueOf(userId));
            if (stage != null) parts.add("stage", String.valueOf(stage));
            parts.add("subject", subject == null ? "" : subject);
            parts.add("textbook", textbook == null ? "" : textbook);
            parts.add("chapter", chapter == null ? "" : chapter);
            HttpHeaders uploadHeaders = new HttpHeaders();
            uploadHeaders.setContentType(MediaType.MULTIPART_FORM_DATA);
            String uploadBody = restTemplate.postForObject(
                    baseUrl + "/kb/upload", new HttpEntity<>(parts, uploadHeaders), String.class);
            JsonNode upload = objectMapper.readTree(uploadBody == null ? "{}" : uploadBody);
            if (!upload.path("success").asBoolean(false)) {
                log.warn("knowledgeSearch 知识库上传失败: {}", upload.path("error").asText("unknown"));
                return null;
            }

            Map<String, Object> query = new HashMap<>();
            query.put("kb_id", upload.path("kb_id").asText(kbId));
            query.put("question", question);
            query.put("course_name", courseName);
            query.put("student_profile", studentProfile == null ? "" : studentProfile);
            query.put("top_k", 6);
            query.put("use_llm", true);
            HttpHeaders queryHeaders = new HttpHeaders();
            queryHeaders.setContentType(MediaType.APPLICATION_JSON);
            String queryBody = restTemplate.postForObject(
                    baseUrl + "/agent/knowledge/query", new HttpEntity<>(query, queryHeaders), String.class);
            return objectMapper.readTree(queryBody == null ? "{}" : queryBody);
        } catch (Exception e) {
            log.warn("knowledgeSearch 调用失败，保留上传资源: {}", e.getMessage());
            return null;
        }
    }

    /** Query the reviewed built-in K12 AI curriculum library without requiring a user upload. */
    public JsonNode queryCurriculum(int stage, String subject, String question) {
        return queryCurriculum(stage, null, subject, question, "", "");
    }

    public JsonNode queryCurriculum(int stage, String subject, String question, String textbook, String chapter) {
        return queryCurriculum(stage, null, subject, question, textbook, chapter);
    }

    public JsonNode queryCurriculum(int stage, Integer grade, String subject, String question, String textbook, String chapter) {
        String baseUrl = props.getKnowledgeSearch().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank() || question == null || question.isBlank()) return null;
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("stage", stage);
            if (grade != null) body.put("grade", grade);
            body.put("subject", subject == null ? "" : subject);
            body.put("textbook", textbook == null ? "" : textbook);
            body.put("chapter", chapter == null ? "" : chapter);
            body.put("question", question);
            body.put("top_k", 3);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            String response = restTemplate.postForObject(
                    baseUrl + "/kb/curriculum/query", new HttpEntity<>(body, headers), String.class);
            return objectMapper.readTree(response == null ? "{}" : response);
        } catch (Exception e) {
            log.warn("K12 通识课程知识库检索失败: {}", e.getMessage());
            return null;
        }
    }
}
