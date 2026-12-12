package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Generation provenance shared by every agent-generated response. */
public class GenerationDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GenerationMeta {
        /** Unique id for correlating the UI result with backend logs. */
        private String requestId;
        /** AGENT_GENERATED / LOCAL_FALLBACK / SAFETY_BLOCKED / UPLOADED / BUILTIN / UNKNOWN. */
        private String status;
        /** Stable machine-readable source name. */
        private String source;
        /** Agent or local component that produced the result. */
        private String agent;
        /** Model returned by the agent, when available. */
        private String model;
        /** True only when the requested agent result was replaced by local content. */
        private Boolean degraded;
        /** Human-readable reason for the fallback. */
        private String fallbackReason;
        /** Agent HTTP call duration. */
        private Long elapsedMs;
        /** ISO-8601 generation time. */
        private String generatedAt;
    }
}
