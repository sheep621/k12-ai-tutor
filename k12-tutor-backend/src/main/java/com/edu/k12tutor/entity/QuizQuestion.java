package com.edu.k12tutor.entity;

import lombok.Data;

/**
 * 测验题目实体, 对应表 quiz_question
 * 注意: 解析字段为 explain_text(避开 SQL 保留字 explain),
 * 实体属性 explainText 由 MyBatis 下划线转驼峰自动映射。
 * options 存 JSON 字符串, DTO 层用 Jackson 转 List&lt;String&gt;。
 */
@Data
public class QuizQuestion {

    /** 题目ID */
    private Long id;

    /** 所属测验ID */
    private Long quizId;

    /** 题型: choice选择/judge判断/fill填空 */
    private String type;

    /** 题干 */
    private String question;

    /** 选项JSON数组字符串, 如 ["A. xx","B. xx"] */
    private String options;

    /** 正确答案 */
    private String answer;

    /** 解析(表字段 explain_text) */
    private String explainText;

    /** 分值/可得积分 */
    private Integer points;

    /** 题目表情(低龄趣味化) */
    private String emoji;
}
