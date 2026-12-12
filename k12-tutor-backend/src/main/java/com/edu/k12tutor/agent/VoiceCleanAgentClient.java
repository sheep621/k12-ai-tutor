package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * ============================================================
 * 语音语义清洗智能体客户端 (端口 5009)
 * ------------------------------------------------------------
 * 接口: POST /api/voice-clean/clean
 * 入参: {raw_text, stage}
 * 出参: {clean_text, intent{subject,grade,...}, prompt_hint}
 * 失败返回 null, 由 VoiceService 降级为本地规则清洗。
 * ============================================================
 */
@Component
public class VoiceCleanAgentClient extends BaseAgentClient {

    private final AgentProperties props;

    public VoiceCleanAgentClient(RestTemplate restTemplate, AgentProperties props) {
        super(restTemplate);
        this.props = props;
    }

    /**
     * 调用语音清洗智能体, 将口语原始文本转为规范提问并抽取意图
     *
     * @param rawText 语音识别原始文本
     * @param stage   学段 1-4
     * @return 完整返回 JSON(clean_text/intent/prompt_hint); 失败返回 null
     */
    public JsonNode clean(String rawText, Integer stage, String scene, String question) {
        String url = props.getVoiceCleaner().getBaseUrl() + "/api/voice-clean/clean";
        Map<String, Object> body = new HashMap<>();
        body.put("raw_text", rawText);
        body.put("stage", stage);
        if (scene != null && !scene.isBlank()) body.put("scene", scene);
        if (question != null && !question.isBlank()) body.put("question", question);
        return postJson(url, body);
    }
}
