package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 学习效果评估 DTO 集合 (run/list)
 */
public class EvaluationDTOs {

    /**
     * 评估请求: POST /api/evaluation/run
     */
    @Data
    public static class EvaluationRunReq {
        /** 用户ID */
        private Long userId;
        /** 评估模式: overall/progress/wrong/gap */
        private String mode;
        /** 当前学科 */
        private String subject;
        /** 错题专项练习题量；仅 /wrong-practice 使用。 */
        private Integer count;
    }

    /**
     * 评估响应: 报告 + 建议
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EvaluationDTO {
        /** 评估ID */
        private Long evaluationId;
        /** 评估报告(markdown) */
        private String report;
        /** 学习建议列表 */
        private List<String> suggestions;
        /** 生成时间 */
        private String createdAt;
        /** 评估智能体调用或本地报告降级来源。 */
        private GenerationDTOs.GenerationMeta generation;

        /** 当前完整章节的结构化评分，供章节推进规则使用。 */
        private Integer pathScore;
        private Integer completionScore;
        private Integer accuracyScore;
        private Integer pathTotal;
        private Integer pathCompleted;
        private Integer pathQuizTotal;
        private Integer pathQuizCorrect;
        private Integer pathWrongCount;
        private Boolean passed;
        private String scoreRule;
    }

    /** 错题分析后独立生成的新练习结果。 */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WrongPracticeDTO {
        private String report;
        private GenerationDTOs.GenerationMeta analysisGeneration;
        private QuizDTOs.QuizDTO quiz;
        private String createdAt;
    }
}
