package com.edu.k12tutor.agent;

import com.edu.k12tutor.config.AgentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * ============================================================
 * 动画脚本生成智能体客户端 (端口 5007)
 * ------------------------------------------------------------
 * 接口: POST /api/animation/generate
 * 入参: {topic, stage}
 * 出参: {title, concept, builtinKey, steps:[{narration,visual}]}
 * 失败返回 null, 由 AnimationService 降级为本地 mock 动画脚本。
 * ============================================================
 */
@Component
public class AnimationAgentClient extends BaseAgentClient {

    private final AgentProperties props;

    public AnimationAgentClient(RestTemplate restTemplate, AgentProperties props) {
        super(restTemplate);
        this.props = props;
    }

    /**
     * 调用动画智能体生成分步讲解脚本
     *
     * @param topic 主题(如 "冒泡排序")
     * @param stage 学段 1-4
     * @return 完整返回 JSON(title/concept/builtinKey/steps); 失败返回 null
     */
    public JsonNode generate(String topic, Integer stage, String subject) {
        String url = props.getAnimationGenerator().getBaseUrl() + "/api/animation/generate";
        return postJson(url, Map.of("topic", topic, "stage", stage, "subject", subject));
    }

    /** 高中动画必须取得真实 MP4，智能体失败时保留错误供工作流展示。 */
    public JsonNode generateRequired(String topic, Integer stage, String subject) {
        String url = props.getAnimationGenerator().getBaseUrl() + "/api/animation/generate";
        return postJsonRequired(url, Map.of("topic", topic, "stage", stage, "subject", subject));
    }

    /** 小学高年级教学视频使用资源生成智能体已有脚本，不再生成动画资源。 */
    public JsonNode generateTeachingVideoRequired(String topic, Integer stage, String subject, String script) {
        String url = props.getAnimationGenerator().getBaseUrl() + "/api/video/generate";
        Map<String, Object> body = new HashMap<>();
        body.put("topic", topic);
        body.put("stage", stage);
        body.put("subject", subject);
        body.put("script", script);
        return postJsonRequired(url, body);
    }

    /** 下载 5007 已渲染完成的 MP4 文件。 */
    public byte[] downloadRequired(String downloadUrl) {
        if (downloadUrl == null || downloadUrl.isBlank()) {
            throw new IllegalStateException("动画智能体未返回 MP4 下载地址");
        }
        String baseUrl = props.getAnimationGenerator().getBaseUrl().replaceAll("/+$", "");
        String url = downloadUrl.startsWith("http") ? downloadUrl : baseUrl + downloadUrl;
        try {
            byte[] bytes = restTemplate.getForObject(url, byte[].class);
            if (bytes == null || bytes.length < 1024) {
                throw new IllegalStateException("动画智能体返回的 MP4 文件为空");
            }
            return bytes;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("下载动画 MP4 失败：" + e.getMessage(), e);
        }
    }

    public byte[] downloadTeachingVideoRequired(String downloadUrl) {
        try {
            return downloadRequired(downloadUrl);
        } catch (IllegalStateException e) {
            throw new IllegalStateException(e.getMessage().replace("动画智能体", "教学视频服务"), e);
        }
    }
}
