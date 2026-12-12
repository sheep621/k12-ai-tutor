package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ============================================================
 * 资源生成智能体客户端 (端口 5003)
 * ------------------------------------------------------------
 * 接口: POST /api/resource-generator/generate
 * 入参: {topic, stage, resource_type(doc/ppt/video)}
 * 出参: {result: doc→markdown, ppt/video→JSON 字符串}
 * 失败返回 null, 由 ResourceService 降级为本地 mock 内容。
 * ============================================================
 */
@Component
public class ResourceGeneratorAgentClient extends BaseAgentClient {

    private static final String NOWCODER_REFERENCE_URL = "https://www.nowcoder.com/practice/75e878df47f24fdc9dc3e400ec6058ca?tpId=295&tqId=23286&sourceUrl=%2Fexam%2Foj";

    private final AgentProperties props;

    public ResourceGeneratorAgentClient(RestTemplate restTemplate, AgentProperties props) {
        super(restTemplate);
        this.props = props;
    }

    /**
     * 调用资源生成智能体生成 doc/ppt/video 内容
     *
     * @param topic        主题
     * @param stage        学段 1-4
     * @param resourceType 资源类型 doc/ppt/video
     * @return result 字段内容; 失败返回 null
     */
    public String generate(String topic, Integer stage, String subject, String resourceType) {
        String url = props.getResourceGenerator().getBaseUrl() + "/api/resource-generator/generate";
        JsonNode resp = postJson(url, Map.of(
                "topic", topic,
                "stage", stage,
                "subject", subject,
                "resource_type", resourceType));
        return text(resp, "result");
    }

    /** 兼容旧调用：未提供路径上下文时只生成安全的完整演示题。 */
    public String generateCode(String topic, Integer stage, String subject, String textbook) {
        return generateCode(topic, stage, subject, textbook, "demo", "当前章节概念演示",
                topic, topic, null);
    }

    /**
     * Generate code using the mode selected by the path node. The generator is
     * never allowed to infer practice/demo from a free-form topic title.
     */
    public String generateCode(String topic, Integer stage, String subject, String textbook,
                               String codeMode, String codeRequirement, String chapterTitle,
                               String pathNodeTitle, Long pathNodeId) {
        Map<String, Object> body = new HashMap<>();
        body.put("topic", topic);
        body.put("stage", stage);
        body.put("subject", subject);
        body.put("textbook", textbook == null ? "人教版教材" : textbook);
        body.put("resource_type", "code");
        body.put("code_mode", codeMode);
        body.put("code_requirement", codeRequirement);
        body.put("chapter_title", chapterTitle);
        body.put("path_node_title", pathNodeTitle);
        body.put("path_node_id", pathNodeId);
        body.put("reference_problem_url", NOWCODER_REFERENCE_URL);
        JsonNode resp = postJson(props.getResourceGenerator().getBaseUrl() + "/api/resource-generator/generate", body);
        return text(resp, "result");
    }

    /**
     * Generates a real PPTX artifact. A PPT response without a generated file is
     * rejected so callers can never persist JSON slide data as a PPT resource.
     */
    public GeneratedPpt generatePpt(String topic, Integer stage, String subject) {
        String url = props.getResourceGenerator().getBaseUrl() + "/api/resource-generator/generate";
        JsonNode resp = postJsonRequired(url, Map.of(
                "topic", topic,
                "stage", stage,
                "subject", subject,
                "resource_type", "ppt"));
        JsonNode artifact = resp.path("ppt_file");
        String fileName = text(artifact, "file_name");
        String filePath = text(artifact, "file_path");
        if (fileName == null || fileName.isBlank() || filePath == null || filePath.isBlank()) {
            throw new IllegalStateException("资源生成智能体未返回真实PPTX文件");
        }
        List<String> outline = new ArrayList<>();
        JsonNode outlineNode = artifact.path("outline");
        if (outlineNode.isArray()) {
            outlineNode.forEach(node -> {
                String value = node.asText("").trim();
                if (!value.isBlank()) outline.add(value);
            });
        }
        return new GeneratedPpt(fileName, filePath, artifact.path("slide_count").asInt(0), outline);
    }

    public record GeneratedPpt(String fileName, String filePath, int slideCount, List<String> outline) {}
}
