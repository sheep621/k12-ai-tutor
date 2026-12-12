package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.edu.k12tutor.dto.PathDTOs.NodeDTO;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.Map;
import java.util.List;
import com.edu.k12tutor.service.ResourceService.UploadedResourceCandidate;
import com.edu.k12tutor.service.SubjectRules;

/**
 * ============================================================
 * 资源规划智能体客户端 (端口 5002)
 * ------------------------------------------------------------
 * 接口: POST /api/resource-planner/generate
 * 入参: {student_profile, course_name, target_knowledge_points, learning_objectives}
 * 出参: {result: markdown 学习路径规划}
 * 失败返回 null, 由 PathService 降级为按学段章节生成本地路径。
 * ============================================================
 */
@Component
public class ResourcePlanAgentClient extends BaseAgentClient {

    public record JuniorResourceSpec(String type, String topic, String title,
                                     String reason, String difficulty, Integer orderNum,
                                     Double score, String objective, Long pathNodeId,
                                     Long uploadedResourceId, Double uploadedMatchScore,
                                     String codeMode) {
        public JuniorResourceSpec(String type, String topic, String title,
                                  String reason, String difficulty, Integer orderNum,
                                  Double score, String objective) {
            this(type, topic, title, reason, difficulty, orderNum, score, objective, null, null, null, null);
        }
        public JuniorResourceSpec(String type, String topic, String title,
                                  String reason, String difficulty, Integer orderNum,
                                  Double score, String objective, Long pathNodeId) {
            this(type, topic, title, reason, difficulty, orderNum, score, objective, pathNodeId, null, null, null);
        }
        public JuniorResourceSpec(String type, String topic, String title,
                                  String reason, String difficulty, Integer orderNum,
                                  Double score, String objective, Long pathNodeId,
                                  Long uploadedResourceId, Double uploadedMatchScore) {
            this(type, topic, title, reason, difficulty, orderNum, score, objective, pathNodeId,
                    uploadedResourceId, uploadedMatchScore, null);
        }
        public JuniorResourceSpec(String type, String topic, String title) {
            this(type, topic, title, null, null, null, null, null, null, null, null, null);
        }
    }
    public record JuniorPlan(String result, List<JuniorResourceSpec> sequence) { }

    private final AgentProperties props;

    public ResourcePlanAgentClient(RestTemplate restTemplate, AgentProperties props) {
        super(restTemplate);
        this.props = props;
    }

    private JuniorResourceSpec readResourceSpec(JsonNode item) {
        return new JuniorResourceSpec(
                item.path("type").asText(""),
                item.path("topic").asText(""),
                item.path("title").asText(""),
                item.path("reason").asText(null),
                item.path("difficulty").asText(null),
                item.has("order_num") ? item.path("order_num").asInt() : item.path("orderNum").asInt(0),
                item.has("score") ? item.path("score").asDouble() : null,
                item.path("objective").asText(null),
                nullableLong(item, "path_node_id", "pathNodeId"),
                nullableLong(item, "uploaded_resource_id", "uploadedResourceId"),
                nullableDouble(item, "uploaded_match_score", "uploadedMatchScore"),
                item.path("code_mode").asText(item.path("codeMode").asText(null)));
    }

    private Long nullableLong(JsonNode item, String snakeCase, String camelCase) {
        JsonNode value = item.hasNonNull(snakeCase) ? item.get(snakeCase)
                : item.hasNonNull(camelCase) ? item.get(camelCase) : null;
        return value != null && value.isNumber() ? value.longValue() : null;
    }

    private Double nullableDouble(JsonNode item, String snakeCase, String camelCase) {
        JsonNode value = item.hasNonNull(snakeCase) ? item.get(snakeCase)
                : item.hasNonNull(camelCase) ? item.get(camelCase) : null;
        return value != null && value.isNumber() ? value.doubleValue() : null;
    }

    /**
     * 调用资源规划智能体生成学习路径规划
     *
     * @param studentProfile        学生画像描述
     * @param courseName            课程名(学科通识课)
     * @param targetKnowledgePoints 目标知识点
     * @param learningObjectives    学习目标
     * @return result 字段(markdown); 失败返回 null
     */
    public String generate(String studentProfile, String courseName,
                           String targetKnowledgePoints, String learningObjectives) {
        String url = props.getResourcePlan().getBaseUrl() + "/api/resource-planner/generate";
        Map<String, Object> body = new HashMap<>();
        body.put("student_profile", studentProfile);
        body.put("course_name", courseName);
        body.put("target_knowledge_points", targetKnowledgePoints);
        body.put("learning_objectives", learningObjectives);
        JsonNode resp = postJson(url, body);
        return text(resp, "result");
    }

    /** 小学低年级专用规划：明确只允许绘本和练习小游戏。 */
    public JuniorPlan generateJunior(String studentProfile, String courseName,
                                     String targetKnowledgePoints, String learningObjectives,
                                     List<NodeDTO> pathNodes) {
        String url = props.getResourcePlan().getBaseUrl() + "/api/resource-planner/generate";
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("student_profile", studentProfile);
        body.put("course_name", courseName);
        body.put("target_knowledge_points", targetKnowledgePoints);
        body.put("learning_objectives", learningObjectives);
        body.put("stage", 1);
        body.put("preferred_resources", List.of("绘本故事(storybook)", "游戏化测验/练习小游戏(game)"));
        body.put("learning_path_nodes", pathNodes == null ? List.of() : pathNodes);
        body.put("constraints", "小学低年级必须为每个学习路径节点各规划一组资源：先 storybook，后 game；每项必须返回对应 path_node_id。禁止单独绘本，禁止遗漏节点，禁止讲义、PPT、视频、动画、代码和其他资源；内容必须同时包含汉字和拼音，并紧扣该节点知识点。");
        JsonNode resp = postJsonRequired(url, body);
        if (getLastCallTrace() != null && getLastCallTrace().degraded()) {
            throw new IllegalStateException("资源规划智能体返回本地降级结果：" + getLastCallTrace().fallbackReason());
        }
        List<JuniorResourceSpec> sequence = new ArrayList<>();
        JsonNode items = resp.path("resource_sequence");
        if (items.isArray()) {
            items.forEach(item -> sequence.add(readResourceSpec(item)));
        }
        String result = text(resp, "result");
        if (result == null || result.isBlank()) {
            throw new IllegalStateException("资源规划智能体没有返回低年级策划正文");
        }
        return new JuniorPlan(result, sequence);
    }

    /** 小学高年级专用规划：至少三个教学视频后接一个配套练习。 */
    public JuniorPlan generateSenior(String studentProfile, String courseName,
                                     String targetKnowledgePoints, String learningObjectives,
                                     List<NodeDTO> pathNodes) {
        String url = props.getResourcePlan().getBaseUrl() + "/api/resource-planner/generate";
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("student_profile", studentProfile);
        body.put("course_name", courseName);
        body.put("target_knowledge_points", targetKnowledgePoints);
        body.put("learning_objectives", learningObjectives);
        body.put("stage", 2);
        body.put("preferred_resources", List.of("video", "quiz"));
        body.put("learning_path_nodes", pathNodes == null ? List.of() : pathNodes);
        body.put("constraints", "小学高年级必须为每个学习路径节点依次规划一个 video 和一个 quiz，两项使用相同 path_node_id；禁止遗漏节点，禁止绘本、小游戏、文档、PPT、动画及其他类型资源。");
        JsonNode resp = postJsonRequired(url, body);
        if (getLastCallTrace() != null && getLastCallTrace().degraded()) {
            throw new IllegalStateException("资源规划智能体返回本地降级结果：" + getLastCallTrace().fallbackReason());
        }
        List<JuniorResourceSpec> sequence = new ArrayList<>();
        JsonNode items = resp.path("resource_sequence");
        if (items.isArray()) {
            items.forEach(item -> sequence.add(readResourceSpec(item)));
        }
        String result = text(resp, "result");
        if (result == null || result.isBlank()) throw new IllegalStateException("资源规划智能体没有返回高年级策划正文");
        return new JuniorPlan(result, sequence);
    }

    /** 高中专用规划：学习资源进入资源中心，习题和每章编程演试进入练习测试。 */
    public JuniorPlan generateHighSchool(String studentProfile, String courseName,
                                          String targetKnowledgePoints, String learningObjectives,
                                          String subject, List<NodeDTO> pathNodes,
                                          List<UploadedResourceCandidate> uploadedCandidates) {
        String url = props.getResourcePlan().getBaseUrl() + "/api/resource-planner/generate";
        List<String> preferred = new ArrayList<>(List.of("ppt", "mindmap", "video", "animation", "quiz"));
        boolean requiresChapterCode = SubjectRules.requiresChapterCode(subject);
        if (requiresChapterCode) preferred.add("code");
        Map<String, Object> body = new HashMap<>();
        body.put("student_profile", studentProfile);
        body.put("course_name", courseName);
        body.put("target_knowledge_points", targetKnowledgePoints);
        body.put("learning_objectives", learningObjectives);
        body.put("stage", 4);
        body.put("subject", subject);
        body.put("preferred_resources", preferred);
        body.put("learning_path_nodes", pathNodes == null ? List.of() : pathNodes);
        body.put("uploaded_resource_candidates", uploadedCandidates == null ? List.of() : uploadedCandidates);
        body.put("constraints", "高中资源必须围绕当前同一个完整教材章节。资源中心只生成PPT、思维导图、视频、动画；练习测试生成习题。信息科技和人工智能通识每章必须至少规划一个可运行的Python编程演试，即使章节不直接讲编程，也要用简短代码演示本章概念；编程演试关联到最合适的路径节点。习题和编程必须直接检验前述学习资源知识点。若上传资料候选列表非空，只能从该列表选择 uploaded_resource_id，并优先安排在其对应路径节点的学习资源位置；禁止绘本和小游戏。"
                + (requiresChapterCode ? "当前学科必须规划至少一个code资源。" : "当前学科不得规划code资源。"));
        JsonNode resp = postJsonRequired(url, body);
        if (getLastCallTrace() != null && getLastCallTrace().degraded()) {
            throw new IllegalStateException("资源规划智能体返回本地降级结果：" + getLastCallTrace().fallbackReason());
        }
        List<JuniorResourceSpec> sequence = new ArrayList<>();
        JsonNode items = resp.path("resource_sequence");
        if (items.isArray()) {
            items.forEach(item -> sequence.add(readResourceSpec(item)));
        }
        String result = text(resp, "result");
        if (result == null || result.isBlank()) {
            throw new IllegalStateException("资源规划智能体没有返回策划正文");
        }
        return new JuniorPlan(result, sequence);
    }

    public JuniorPlan generateHighSchool(String studentProfile, String courseName,
                                          String targetKnowledgePoints, String learningObjectives,
                                          String subject) {
        return generateHighSchool(studentProfile, courseName, targetKnowledgePoints, learningObjectives, subject, List.of(), List.of());
    }

    public JuniorPlan generateHighSchool(String studentProfile, String courseName,
                                          String targetKnowledgePoints, String learningObjectives,
                                          String subject, List<NodeDTO> pathNodes) {
        return generateHighSchool(studentProfile, courseName, targetKnowledgePoints, learningObjectives, subject, pathNodes, List.of());
    }

    /** 初中专用规划：一个完整章节内依次生成学习资源与练习；每章复用在线Python完成编程演试。 */
    public JuniorPlan generateJuniorHigh(String studentProfile, String courseName,
                                           String targetKnowledgePoints, String learningObjectives,
                                           String subject, List<NodeDTO> pathNodes,
                                           List<UploadedResourceCandidate> uploadedCandidates) {
        String url = props.getResourcePlan().getBaseUrl() + "/api/resource-planner/generate";
        List<String> preferred = new ArrayList<>(List.of("ppt", "mindmap", "video", "animation", "quiz"));
        boolean requiresChapterCode = SubjectRules.requiresChapterCode(subject);
        if (requiresChapterCode) preferred.add("code");
        Map<String, Object> body = new HashMap<>();
        body.put("student_profile", studentProfile);
        body.put("course_name", courseName);
        body.put("target_knowledge_points", targetKnowledgePoints);
        body.put("learning_objectives", learningObjectives);
        body.put("stage", 3);
        body.put("subject", subject);
        body.put("preferred_resources", preferred);
        body.put("curriculum_scope", courseName);
        body.put("learning_path_nodes", pathNodes == null ? List.of() : pathNodes);
        body.put("uploaded_resource_candidates", uploadedCandidates == null ? List.of() : uploadedCandidates);
        body.put("constraints", "必须严格锁定 course_name 中给出的教材、学科、年级、册次和完整章节。只允许围绕当前完整教材章节生成PPT、思维导图、教学视频、无声动画和习题。信息科技和人工智能通识每章必须至少规划一个可运行的Python编程演试，即使章节不直接讲编程，也要用简短代码演示本章概念；编程演试关联到最合适的路径节点。每个资源的标题、topic、正文和练习题都必须引用当前章节知识点。若上传资料候选列表非空，只能从该列表选择 uploaded_resource_id，并优先安排在其对应路径节点的学习资源位置；禁止跨教材、跨章节；禁止绘本、小游戏和其他类型资源。"
                + (requiresChapterCode ? "当前学科必须规划至少一个code资源。" : "当前学科不得规划code资源。"));
        JsonNode resp = postJson(url, body);
        if (resp == null) return null;
        List<JuniorResourceSpec> sequence = new ArrayList<>();
        JsonNode items = resp.path("resource_sequence");
        if (items.isArray()) {
            items.forEach(item -> sequence.add(readResourceSpec(item)));
        }
        return new JuniorPlan(text(resp, "result"), sequence);
    }

    public JuniorPlan generateJuniorHigh(String studentProfile, String courseName,
                                          String targetKnowledgePoints, String learningObjectives,
                                          String subject) {
        return generateJuniorHigh(studentProfile, courseName, targetKnowledgePoints, learningObjectives, subject, List.of(), List.of());
    }

    public JuniorPlan generateJuniorHigh(String studentProfile, String courseName,
                                          String targetKnowledgePoints, String learningObjectives,
                                          String subject, List<NodeDTO> pathNodes) {
        return generateJuniorHigh(studentProfile, courseName, targetKnowledgePoints, learningObjectives, subject, pathNodes, List.of());
    }
}
