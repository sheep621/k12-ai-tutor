package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/** 按用户+学科保存小学低年级的画像、章节编排和资源进度。 */
@Data
public class JuniorSubjectState {
    private Long id;
    private Long userId;
    private String subject;
    private Integer stage;
    private String textbook;
    private Integer onboardingCompleted;
    private String profileJson;
    private String workflowStage;
    private String workflowMessage;
    private Integer chapterSeq;
    private Long chapterId;
    private String chapterTitle;
    private String chapterPinyin;
    private String chapterCardJson;
    private Long pathId;
    private String resourcePlanJson;
    private String resourcesJson;
    private String resourceHistoryJson;
    private String progressJson;
    private String evaluationJson;
    private LocalDateTime updatedAt;
}
