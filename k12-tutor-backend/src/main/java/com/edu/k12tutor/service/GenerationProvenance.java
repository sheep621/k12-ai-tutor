package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.BaseAgentClient;
import com.edu.k12tutor.dto.GenerationDTOs.GenerationMeta;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Builds consistent, user-visible provenance metadata for generated content. */
public final class GenerationProvenance {
    private GenerationProvenance() {}

    public static GenerationMeta agent(BaseAgentClient client, String agentName) {
        BaseAgentClient.AgentCallTrace trace = client == null ? null : client.getLastCallTrace();
        if (trace != null && trace.safetyBlocked()) {
            return build(trace, "SAFETY_BLOCKED", "local-safety-policy", "内容安全策略",
                    false, trace.fallbackReason());
        }
        if (trace != null && (!trace.success() || trace.degraded())) {
            String reason = !trace.fallbackReason().isBlank() ? trace.fallbackReason() : trace.error();
            if (reason == null || reason.isBlank()) reason = "智能体未返回真实模型生成内容";
            return build(trace, "LOCAL_FALLBACK", "local-fallback", agentName,
                    true, reason);
        }
        return build(trace, "AGENT_GENERATED", "agent-generated", agentName,
                false, "");
    }

    public static boolean isDegraded(BaseAgentClient client) {
        BaseAgentClient.AgentCallTrace trace = client == null ? null : client.getLastCallTrace();
        return trace != null && (!trace.success() || trace.degraded() || trace.safetyBlocked());
    }

    public static GenerationMeta fallback(BaseAgentClient client, String agentName, String reason) {
        BaseAgentClient.AgentCallTrace trace = client == null ? null : client.getLastCallTrace();
        String detail = reason;
        if ((detail == null || detail.isBlank()) && trace != null) detail = trace.fallbackReason();
        if ((detail == null || detail.isBlank()) && trace != null) detail = trace.error();
        if (detail == null || detail.isBlank()) detail = "智能体未返回可用内容";
        return build(trace, "LOCAL_FALLBACK", "local-fallback", agentName,
                true, detail);
    }

    public static GenerationMeta safety(String reason) {
        return build(null, "SAFETY_BLOCKED", "local-safety-policy", "内容安全策略",
                false, reason == null ? "请求由本地安全策略处理" : reason);
    }

    public static GenerationMeta stored(String source) {
        String normalized = source == null ? "" : source.trim().toLowerCase();
        return switch (normalized) {
            case "agent-generated" -> build(null, "AGENT_GENERATED", normalized, "生成智能体", false, "");
            case "local-fallback" -> build(null, "LOCAL_FALLBACK", normalized, "本地降级生成器", true,
                    "智能体不可用时生成的本地演示内容");
            case "uploaded" -> build(null, "UPLOADED", normalized, "用户上传", false, "");
            case "builtin" -> build(null, "BUILTIN", normalized, "系统内置资源", false, "");
            default -> build(null, "UNKNOWN", normalized.isBlank() ? "unknown" : normalized,
                    "历史数据", false, "该历史内容未保存智能体调用标记");
        };
    }

    public static String fallbackNotice(String reason) {
        String detail = reason == null || reason.isBlank() ? "智能体未返回可用内容" : reason;
        return "> **内容来源：本地演示降级**  本内容不是实时智能体生成结果。原因：" + detail + "\n\n";
    }

    private static GenerationMeta build(BaseAgentClient.AgentCallTrace trace, String status,
                                        String source, String agentName, boolean degraded,
                                        String reason) {
        String requestId = trace == null ? UUID.randomUUID().toString() : trace.requestId();
        String model = trace == null ? "" : trace.model();
        long elapsed = trace == null ? 0L : trace.elapsedMs();
        return new GenerationMeta(requestId, status, source, agentName, model, degraded,
                reason == null ? "" : reason, elapsed, OffsetDateTime.now().toString());
    }
}
