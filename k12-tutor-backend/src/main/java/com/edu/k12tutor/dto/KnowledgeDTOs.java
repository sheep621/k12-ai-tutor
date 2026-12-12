package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 知识库 DTO 集合: GET /api/knowledge/chapters
 */
public class KnowledgeDTOs {

    /**
     * 章节(含知识点列表)
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChapterDTO {
        /** 章节ID */
        private Long chapterId;
        /** 学科 */
        private String subject;
        /** 章节名 */
        private String title;
        /** 知识点列表 */
        private List<PointDTO> points;
    }

    /**
     * 知识点
     * 契约字段名为 desc, 数据库字段为 descr, Service 负责转换
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PointDTO {
        /** 知识点ID */
        private Long pointId;
        /** 知识点名 */
        private String name;
        /** 描述(契约字段名 desc) */
        private String desc;
    }
}
