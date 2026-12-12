package com.edu.k12tutor.dto;

import lombok.Data;
import com.edu.k12tutor.dto.GenerationDTOs.GenerationMeta;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 小学低年级首次画像和后台学习编排接口 DTO。 */
public class JuniorDTOs {
    @Data
    public static class OnboardingReq {
        private Long userId;
        private Integer stage;
        private String subject;
        private String textbook;
        private Map<String, String> answers;
    }

    @Data
    public static class ProgressReq {
        private Long userId;
        private Integer stage;
        private String subject;
        private String kind;
        private String resourceKey;
    }

    @Data
    public static class ResourceItem {
        private String resourceKey;
        private Integer sequence;
        private Integer pairIndex;
        private Long pathNodeId;
        private String pathNodeTitle;
        private String nodeRole;
        private String kind;
        private Long resourceId;
        private Long quizId;
        private String title;
        private String topic;
        private Object data;
        private Boolean completed;
        private Boolean unlocked;
    }

    @Data
    public static class ResourcePlanItem {
        private Long pathNodeId;
        private String pathNodeTitle;
        private String nodeRole;
        private String type;
        private String topic;
        private String title;
        private String reason;
        private String difficulty;
        private Integer orderNum;
        private Double score;
        /** 已被规划智能体选中的用户上传资源；为空表示由生成智能体新建。 */
        private Long uploadedResourceId;
        /** 上传资料与当前章节的可审计匹配分（0-100）。 */
        private Double uploadedMatchScore;
        /** agent-generated / uploaded，用于前端明确来源。 */
        private String source;
        private String objective;
        /** code 资源模式，由路径节点决定，不由题目标题猜测。 */
        private String codeMode;
        private String destination;
        private String agentName;
        private String generationStatus;
        private String generationMessage;
        private Long resourceId;
        private Long quizId;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;
    }

    @Data
    public static class ResourcePlanDTO {
        private String planId;
        private String status;
        private String courseName;
        private String targetKnowledgePoints;
        private String learningObjectives;
        private String rawResult;
        private List<ResourcePlanItem> items;
        private LocalDateTime createdAt;
        private LocalDateTime confirmedAt;
        private LocalDateTime completedAt;
        private String errorMessage;
        private GenerationMeta generation;
    }

    @Data
    public static class ResourceHistoryBatch {
        private String batchId;
        private String chapterTitle;
        private LocalDateTime generatedAt;
        private LocalDateTime archivedAt;
        private List<ResourceItem> resources;
    }

    @Data
    public static class StateDTO {
        private Long userId;
        private String subject;
        private Integer stage;
        private String textbook;
        private Boolean onboardingCompleted;
        private String workflowStage;
        private String workflowMessage;
        private Integer chapterSeq;
        private Long chapterId;
        private String chapterTitle;
        private String chapterPinyin;
        private Map<String, Object> chapterCard;
        private Object profile;
        private Long pathId;
        private ResourcePlanDTO resourcePlan;
        private List<ResourceItem> resources;
        private List<ResourceHistoryBatch> resourceHistory;
        private Map<String, Boolean> progress;
        private Object evaluation;
        private LocalDateTime updatedAt;
    }
}
