package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * ============================================================
 * 学习效果评估智能体客户端 (端口 5005)
 * ------------------------------------------------------------
 * 接口: POST /api/effect-evaluation/generate
 * 入参: {study_data: 学习数据文本描述}
 * 出参: {result: markdown 评估报告}
 * 失败返回 null, 由 EvaluationService 降级为本地 mock 报告。
 * ============================================================
 */
@Component
public class EffectEvaluationAgentClient extends BaseAgentClient {

    private final AgentProperties props;

    public EffectEvaluationAgentClient(RestTemplate restTemplate, AgentProperties props) {
        super(restTemplate);
        this.props = props;
    }

    /**
     * 调用评估智能体生成学习效果评估报告
     *
     * @param studyData 学习数据文本(时长/正确率/错题/模块分布)
     * @return result 字段(markdown); 失败返回 null
     */
    public String generate(String studyData) {
        String url = props.getEffectEvaluation().getBaseUrl() + "/api/effect-evaluation/generate";
        JsonNode resp = postJson(url, Map.of("study_data", studyData));
        return text(resp, "result");
    }
}
