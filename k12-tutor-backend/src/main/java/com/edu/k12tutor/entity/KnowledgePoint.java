package com.edu.k12tutor.entity;

import lombok.Data;

/**
 * 知识点实体, 对应表 knowledge_point
 * 注意: 描述字段为 descr(避开 SQL 保留字 desc)
 */
@Data
public class KnowledgePoint {

    /** 知识点ID */
    private Long id;

    /** 所属章节ID */
    private Long chapterId;

    /** 知识点名 */
    private String name;

    /** 知识点描述(表字段 descr) */
    private String descr;
}
