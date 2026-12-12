package com.edu.k12tutor.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;
import java.util.UUID;

/**
 * ============================================================
 * 智能体 HTTP 客户端基类
 * ------------------------------------------------------------
 * 职责:
 *   1. 封装统一的 POST JSON 调用逻辑 (RestTemplate)
 *   2. 【核心约定】任何异常(连接拒绝/超时/非200/解析失败)一律
 *      捕获并返回 null —— 由 Service 层降级为内置 mock 内容,
 *      绝不因智能体未启动而向前端抛 500。
 * ============================================================
 */
@Slf4j
public abstract class BaseAgentClient {

    /** HTTP 客户端(全局共享, 超时见 WebMvcConfig) */
    protected final RestTemplate restTemplate;

    /** JSON 工具, 解析智能体返回体 */
    protected final ObjectMapper objectMapper = new ObjectMapper();

    /** Per-request trace. ThreadLocal keeps singleton clients safe under concurrent calls. */
    private final ThreadLocal<AgentCallTrace> lastCallTrace = new ThreadLocal<>();

    protected BaseAgentClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    /**
     * 统一 POST JSON 调用
     *
     * @param url  完整接口地址
     * @param body 请求体(Map 序列化为 JSON)
     * @return 智能体返回的 JSON 树; 任何失败返回 null(由调用方降级)
     */
    protected JsonNode postJson(String url, Map<String, Object> body) {
        String requestId = UUID.randomUUID().toString();
        long startedAt = System.currentTimeMillis();
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
            String resp = restTemplate.postForObject(url, entity, String.class);
            if (resp == null || resp.isBlank()) {
                log.warn("智能体返回为空: {}", url);
                recordTrace(requestId, url, false, "", "智能体返回为空", startedAt);
                return null;
            }
            JsonNode parsed = objectMapper.readTree(resp);
            ResponseClassification classification = classifyResponse(parsed);
            recordTrace(requestId, url, true, detectModel(parsed), "", startedAt,
                    classification.degraded(), classification.safetyBlocked(), classification.reason());
            return parsed;
        } catch (Exception e) {
            // 连接拒绝/超时/JSON解析失败等, 一律降级
            log.warn("智能体调用失败(将降级为本地mock): {} -> {}", url, e.getMessage());
            recordTrace(requestId, url, false, "", safeError(e), startedAt);
            return null;
        }
    }

    /** 必须取得真实智能体结果的调用；失败时保留错误并交给业务层处理。 */
    protected JsonNode postJsonRequired(String url, Map<String, Object> body) {
        String requestId = UUID.randomUUID().toString();
        long startedAt = System.currentTimeMillis();
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
            String resp = restTemplate.postForObject(url, entity, String.class);
            if (resp == null || resp.isBlank()) throw new IllegalStateException("智能体返回为空");
            JsonNode parsed = objectMapper.readTree(resp);
            ResponseClassification classification = classifyResponse(parsed);
            recordTrace(requestId, url, true, detectModel(parsed), "", startedAt,
                    classification.degraded(), classification.safetyBlocked(), classification.reason());
            return parsed;
        } catch (RestClientResponseException e) {
            String detail = e.getResponseBodyAsString();
            recordTrace(requestId, url, false, "", detail == null || detail.isBlank() ? safeError(e) : detail, startedAt);
            throw new IllegalStateException(detail == null || detail.isBlank() ? e.getMessage() : detail, e);
        } catch (IllegalStateException e) {
            recordTrace(requestId, url, false, "", safeError(e), startedAt);
            throw e;
        } catch (Exception e) {
            recordTrace(requestId, url, false, "", safeError(e), startedAt);
            throw new IllegalStateException("智能体调用失败：" + e.getMessage(), e);
        }
    }

    public AgentCallTrace getLastCallTrace() {
        return lastCallTrace.get();
    }

    private void recordTrace(String requestId, String url, boolean success, String model,
                             String error, long startedAt) {
        recordTrace(requestId, url, success, model, error, startedAt, false, false, "");
    }

    private void recordTrace(String requestId, String url, boolean success, String model,
                             String error, long startedAt, boolean degraded,
                             boolean safetyBlocked, String fallbackReason) {
        lastCallTrace.set(new AgentCallTrace(requestId, url, success, model,
                trim(error, 240), Math.max(0, System.currentTimeMillis() - startedAt),
                degraded, safetyBlocked, trim(fallbackReason, 240)));
    }

    private String detectModel(JsonNode node) {
        if (node == null) return "";
        String model = node.path("model").asText("");
        if (model.isBlank()) model = node.path("result").path("model").asText("");
        if (model.isBlank()) model = node.path("agent_result").path("model").asText("");
        return model;
    }

    /**
     * HTTP 200 only means that the agent process answered. Some demo agents can
     * still return a local fallback in that response, so classify the payload
     * before any service is allowed to call it genuine model output.
     */
    private ResponseClassification classifyResponse(JsonNode node) {
        if (node == null) return new ResponseClassification(false, false, "");
        JsonNode[] candidates = {
                node,
                node.path("result"),
                node.path("agent_result"),
                node.path("generation"),
                node.path("metadata")
        };
        boolean degraded = false;
        boolean safetyBlocked = false;
        String reason = "";
        for (JsonNode candidate : candidates) {
            if (candidate == null || !candidate.isObject()) continue;
            degraded |= candidate.path("degraded").asBoolean(false);
            safetyBlocked |= candidate.path("safety_blocked").asBoolean(false)
                    || candidate.path("safetyBlocked").asBoolean(false);
            if (reason.isBlank()) reason = firstText(candidate,
                    "fallback_reason", "fallbackReason", "fallback", "warning", "reason");
            String status = candidate.path("status").asText("").toLowerCase();
            degraded |= status.contains("fallback") || status.contains("degraded") || status.contains("mock");
            safetyBlocked |= status.contains("safety_blocked") || status.contains("safety-blocked");
        }
        String model = detectModel(node).toLowerCase();
        boolean localModel = model.contains("local") || model.contains("fallback")
                || model.contains("mock") || model.contains("rule-based") || model.contains("rule_based");
        degraded |= localModel || safetyBlocked;
        if (reason.isBlank() && safetyBlocked) reason = "请求由智能体本地安全策略处理";
        if (reason.isBlank() && localModel) reason = "智能体返回了本地降级模型结果（" + model + "）";
        if (reason.isBlank() && degraded) reason = "智能体响应已标记为降级内容";
        return new ResponseClassification(degraded, safetyBlocked, reason);
    }

    private String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode value = node.get(field);
            if (value == null || value.isNull()) continue;
            String text = value.isTextual() ? value.asText("") : value.toString();
            if (!text.isBlank() && !"false".equalsIgnoreCase(text) && !"null".equalsIgnoreCase(text)) {
                return text;
            }
        }
        return "";
    }

    private String safeError(Exception e) {
        return e == null || e.getMessage() == null ? "智能体调用失败" : e.getMessage();
    }

    private String trim(String value, int max) {
        if (value == null) return "";
        String clean = value.replaceAll("(?i)(api[_-]?key|authorization|bearer)\\s*[:=]?\\s*[^\\s,}]+", "$1=[REDACTED]");
        return clean.length() <= max ? clean : clean.substring(0, max) + "...";
    }

    public record AgentCallTrace(String requestId, String url, boolean success,
                                 String model, String error, long elapsedMs,
                                 boolean degraded, boolean safetyBlocked,
                                 String fallbackReason) {}

    private record ResponseClassification(boolean degraded, boolean safetyBlocked, String reason) {}

    /**
     * 安全取文本字段: 节点缺失时返回 null
     */
    protected String text(JsonNode node, String field) {
        if (node == null || node.get(field) == null || node.get(field).isNull()) {
            return null;
        }
        return node.get(field).asText();
    }
}
