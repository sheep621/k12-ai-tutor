package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 学习记录与统计 DTO 集合 (record/summary)
 */
public class StudyDTOs {

    /**
     * 学习时长上报请求: POST /api/study/record
     */
    @Data
    public static class StudyRecordReq {
        /** 用户ID */
        private Long userId;
        /** 模块: chat/storybook/animation/quiz/code/resource */
        private String module;
        /** 当前学科；低年级切换学科时用于隔离进度统计 */
        private String subject;
        /** 学习秒数 */
        private Integer seconds;
    }

    /**
     * 学习统计响应: GET /api/study/summary
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StudySummaryDTO {
        /** 总学习秒数 */
        private Long totalSeconds;
        /** 今日学习秒数 */
        private Long todaySeconds;
        /** 近90日每日学习秒数 */
        private List<DailyItem> daily;
        /** 各模块学习时长 */
        private List<ModuleItem> moduleStats;
        /** 答题统计 */
        private QuizStats quizStats;
        /** 当前积分 */
        private Integer points;
        /** 当前等级 */
        private Integer level;
    }

    /**
     * 每日学习时长
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyItem {
        /** 日期 yyyy-MM-dd */
        private String date;
        /** 学习秒数 */
        private Long seconds;
    }

    /**
     * 模块学习时长
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ModuleItem {
        /** 模块名 */
        private String module;
        /** 学习秒数 */
        private Long seconds;
    }

    /**
     * 答题统计: 总题数 + 正确率
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuizStats {
        /** 累计作答题数(按总分/记录估算) */
        private Integer total;
        /** 正确率 0-100 */
        private Double correctRate;
    }
}
