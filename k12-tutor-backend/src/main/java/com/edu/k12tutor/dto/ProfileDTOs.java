package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 学生画像 DTO 集合 (get/refresh)
 */
public class ProfileDTOs {

    /**
     * 画像刷新请求: POST /api/profile/refresh
     */
    @Data
    public static class ProfileRefreshReq {
        /** 用户ID */
        private Long userId;
        private String subject;
        private String studentData;
    }

    /**
     * 画像响应: 维度雷达 + 综述 + 兴趣标签
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileDTO {
        /** 用户ID */
        private Long userId;
        private Integer stage;
        private String subject;
        private String textbook;
        /** 画像维度 [{name,score,comment}] */
        private List<DimensionDTO> dimensions;
        /** 画像综述 */
        private String summary;
        /** 兴趣标签 */
        private List<String> interests;
        /** 更新时间 */
        private String updatedAt;
        /** 画像智能体调用或本地统计降级来源。 */
        private GenerationDTOs.GenerationMeta generation;
    }

    /**
     * 画像单维度: 名称 + 分数(0-100) + 评语
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DimensionDTO {
        /** 维度名, 如 知识掌握/学习专注 */
        private String name;
        /** 分数 0-100 */
        private Integer score;
        /** 评语 */
        private String comment;
    }
}
