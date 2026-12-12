package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * ============================================================
 * 学生画像智能体客户端 (端口 5001)
 * ------------------------------------------------------------
 * 接口: POST /api/study-profile/generate
 * 入参: {student_data: 学习行为数据的文本描述}
 * 出参: {result: JSON 字符串, 含 dimensions/summary/interests}
 * 失败返回 null, 由 ProfileService 降级为本地 mock 画像。
 * ============================================================
 */
@Component
public class StudyProfileAgentClient extends BaseAgentClient {

    private final AgentProperties props;

    public StudyProfileAgentClient(RestTemplate restTemplate, AgentProperties props) {
        super(restTemplate);
        this.props = props;
    }

    /**
     * 调用画像智能体生成学生画像
     *
     * @param studentData 学生学习行为数据文本(学习时长/答题正确率/错题分布等)
     * @return result 字段内容(JSON 字符串); 失败返回 null
     */
    public String generate(String studentData) {
        return generate(studentData, null);
    }

    public String generate(String studentData, Integer stage) {
        String url = props.getStudyProfile().getBaseUrl() + "/api/study-profile/generate";
        Map<String, Object> body = stage == null
                ? Map.of("student_data", studentData)
                : Map.of("student_data", studentData, "stage", stage);
        JsonNode resp = postJson(url, body);
        return text(resp, "result");
    }
}
