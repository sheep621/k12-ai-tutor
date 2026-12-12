package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** Immutable audit record for every safety decision, including service failures. */
@Data
public class ContentSafetyAudit {
    private Long id;
    private Long userId;
    private String module;
    private String contentRefType;
    private Long contentRefId;
    private String contentHash;
    private String contentPreview;
    private String decision;
    private Boolean publishable;
    private Integer totalScore;
    private String riskLevel;
    private String blockedCategoriesJson;
    private String riskItemsJson;
    private String auditJson;
    private String auditStatus;
    private LocalDateTime createdAt;
}
