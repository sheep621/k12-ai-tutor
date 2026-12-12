package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学习效果评估记录实体, 对应表 evaluation_record
 * 每次评估生成一行, report 为 markdown 报告, suggestions 为 JSON 数组
 */
@Data
public class EvaluationRecord {

    /** 评估ID */
    private Long id;

    /** 用户ID */
    private Long userId;

    /** 学科；低年级评估按学科独立保存，旧记录允许为空。 */
    private String subject;

    private String textbook;

    /** 评估报告(markdown) */
    private String report;

    /** 建议JSON数组 */
    private String suggestions;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
