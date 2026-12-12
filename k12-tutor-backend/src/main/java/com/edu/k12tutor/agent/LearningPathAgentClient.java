package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 基于学生画像和当前完整教材章节生成路径节点的智能体客户端。 */
@Component
public class LearningPathAgentClient extends BaseAgentClient {
    private final AgentProperties props;

    public LearningPathAgentClient(RestTemplate restTemplate, AgentProperties props) {
        super(restTemplate);
        this.props = props;
    }

    public JsonNode generate(String studentProfile, String textbook, String subject,
                             Long chapterId, String chapterTitle, List<String> knowledgePoints) {
        return generate(studentProfile, textbook, subject, chapterId, chapterTitle, knowledgePoints, 1);
    }

    public JsonNode generate(String studentProfile, String textbook, String subject,
                             Long chapterId, String chapterTitle, List<String> knowledgePoints, int stage) {
        String url = props.getResourcePlan().getBaseUrl() + "/api/learning-path/generate";
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("stage", stage);
        body.put("student_profile", studentProfile == null ? "" : studentProfile);
        body.put("textbook", textbook == null || textbook.isBlank() ? "人教版教材" : textbook);
        body.put("subject", subject);
        body.put("chapter_id", chapterId);
        body.put("chapter_title", chapterTitle);
        body.put("knowledge_points", knowledgePoints == null ? List.of() : knowledgePoints);
        return postJson(url, body);
    }
}
