package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * ============================================================
 * 游戏化出题智能体客户端 (端口 5008)
 * ------------------------------------------------------------
 * 接口: POST /api/game-quiz/generate
 * 入参: {topic, stage, count}
 * 出参: {title, questions:[{type,question,options,answer,explain,points,emoji}]}
 * 失败返回 null, 由 QuizService 降级为本地 mock 题库。
 * ============================================================
 */
@Component
public class GameQuizAgentClient extends BaseAgentClient {

    private final AgentProperties props;

    public GameQuizAgentClient(RestTemplate restTemplate, AgentProperties props) {
        super(restTemplate);
        this.props = props;
    }

    /**
     * 调用出题智能体生成游戏化测验题
     *
     * @param topic 主题
     * @param stage 学段 1-4 (决定题目趣味程度)
     * @param count 题目数量
     * @return 完整返回 JSON(title/questions); 失败返回 null
     */
    public JsonNode generate(String topic, Integer stage, String subject, Integer count) {
        String url = props.getGameQuizGenerator().getBaseUrl() + "/api/game-quiz/generate";
        return postJson(url, Map.of("topic", topic, "stage", stage, "subject", subject, "count", count));
    }
}
