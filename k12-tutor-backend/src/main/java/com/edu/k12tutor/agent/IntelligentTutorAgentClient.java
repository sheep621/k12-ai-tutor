package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ============================================================
 * 智能辅导智能体客户端 (端口 5004)
 * ------------------------------------------------------------
 * 接口: POST /api/tutor/chat
 * 入参: {messages:[{role,content}], stage, student_profile}
 * 出参: {reply, suggestions:[..], actions:[{type,label,topic}]}
 * 失败返回 null, 由 ChatService 降级为按学段风格的 mock 回复。
 * ============================================================
 */
@Component
public class IntelligentTutorAgentClient extends BaseAgentClient {

    private final AgentProperties props;

    public IntelligentTutorAgentClient(RestTemplate restTemplate, AgentProperties props) {
        super(restTemplate);
        this.props = props;
    }

    /**
     * 调用辅导智能体进行多轮对话
     *
     * @param messages       消息历史 [{role: user/assistant, content: 文本}]
     * @param stage          学段 1-4 (决定智能体讲法风格)
     * @param subject        当前学科(决定知识语境)
     * @param studentProfile 学生画像摘要(可空字符串)
     * @return 完整返回 JSON(含 reply/suggestions/actions); 失败返回 null
     */
    public JsonNode chat(List<Map<String, String>> messages, Integer stage, String subject, String studentProfile) {
        return chat(messages, stage, subject, studentProfile, "");
    }

    /** Sends retrieved curriculum evidence as read-only context for grounded tutoring. */
    public JsonNode chat(List<Map<String, String>> messages, Integer stage, String subject,
                         String studentProfile, String knowledgeContext) {
        String url = props.getIntelligentTutor().getBaseUrl() + "/api/tutor/chat";
        Map<String, Object> body = new HashMap<>();
        body.put("messages", messages);
        body.put("stage", stage);
        body.put("subject", subject == null || subject.isBlank() ? "信息科技" : subject);
        body.put("student_profile", studentProfile == null ? "" : studentProfile);
        body.put("knowledge_context", knowledgeContext == null ? "" : knowledgeContext);
        return postJson(url, body);
    }
}
