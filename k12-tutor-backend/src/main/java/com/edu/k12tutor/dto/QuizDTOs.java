package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 游戏化测验 DTO 集合 (generate/submit/wrongbook)
 * 注意: 契约字段名为 explain, 数据库字段为 explain_text,
 * DTO 对外输出 explain, Service 负责转换。
 */
public class QuizDTOs {

    /**
     * 出题请求: POST /api/quiz/generate
     */
    @Data
    public static class QuizGenerateReq {
        /** 用户ID */
        private Long userId;
        /** 学段 */
        private Integer stage;
        private String textbook;
        private Long chapterId;
        /** 学科(可选, 缺省 信息科技) */
        private String subject;
        /** 主题 */
        private String topic;
        /** 题目数量 */
        private Integer count;
    }

    /**
     * 测验响应: 测验ID + 标题 + 题目列表
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuizDTO {
        /** 测验ID */
        private Long quizId;
        /** 标题 */
        private String title;
        /** 题目列表 */
        private List<QuestionDTO> questions;
        /** 智能体调用或本地降级来源。 */
        private GenerationDTOs.GenerationMeta generation;

        public QuizDTO(Long quizId, String title, List<QuestionDTO> questions) {
            this(quizId, title, questions, null);
        }
    }

    /**
     * 题目: options 已由 JSON 字符串转为 List
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuestionDTO {
        /** 题目ID */
        private Long questionId;
        /** 题型 choice/judge/fill */
        private String type;
        /** 题干 */
        private String question;
        /** 选项列表 */
        private List<String> options;
        /** 正确答案 */
        private String answer;
        /** 解析(契约字段名 explain) */
        private String explain;
        /** 分值/可得积分 */
        private Integer points;
        /** 题目表情 */
        private String emoji;
    }

    /**
     * 交卷请求: POST /api/quiz/submit
     */
    @Data
    public static class QuizSubmitReq {
        /** 测验ID */
        private Long quizId;
        /** 用户ID */
        private Long userId;
        /** 逐题作答 */
        private List<AnswerItem> answers;
    }

    /**
     * 单题作答
     */
    @Data
    public static class AnswerItem {
        /** 题目ID */
        private Long questionId;
        /** 学生答案 */
        private String answer;
    }

    /**
     * 判分结果: 得分 + 明细 + 鼓励语(按 stage 风格)
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuizSubmitResp {
        /** 得分 */
        private Integer score;
        /** 总分 */
        private Integer total;
        /** 本次获得积分 */
        private Integer gainedPoints;
        /** 逐题判分明细 */
        private List<ResultItem> results;
        /** 鼓励语 */
        private String encourage;
    }

    /**
     * 单题判分明细
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ResultItem {
        /** 题目ID */
        private Long questionId;
        /** 是否答对 */
        private Boolean correct;
        /** 正确答案 */
        private String rightAnswer;
        /** 解析 */
        private String explain;
    }

    /**
     * 错题本条目: GET /api/quiz/wrongbook
     */
    @Data
    public static class WrongItemDTO {
        /** 题目ID */
        private Long questionId;
        /** 题干 */
        private String question;
        /** 正确答案 */
        private String rightAnswer;
        /** 我的答案 */
        private String myAnswer;
        /** 解析 */
        private String explain;
        /** 知识点 */
        private String topic;
        /** 记录时间 */
        private String createdAt;
    }
}
