package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * ============================================================
 * 绘本生成智能体客户端 (端口 5006)
 * ------------------------------------------------------------
 * 接口: POST /api/storybook/generate
 * 入参: {topic, stage}
 * 出参: {title, pages:[{text,emoji,sceneDesc,bgColor}]}
 * 失败时抛出明确异常，禁止由业务层伪造本地绘本。
 * ============================================================
 */
@Component
public class StorybookAgentClient extends BaseAgentClient {

    private final AgentProperties props;

    public StorybookAgentClient(RestTemplate restTemplate, AgentProperties props) {
        super(restTemplate);
        this.props = props;
    }

    /**
     * 调用绘本智能体生成教育绘本
     *
     * @param topic 主题(如 "认识人工智能")
     * @param stage 学段 1-4
     * @return 完整返回 JSON(title/pages)
     */
    public JsonNode generate(String topic, Integer stage, String subject) {
        String url = props.getStorybookGenerator().getBaseUrl() + "/api/storybook/generate";
        return postJsonRequired(url, Map.of("topic", topic, "stage", stage, "subject", subject));
    }
}
