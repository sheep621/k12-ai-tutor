package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 错题实体, 对应表 wrong_question
 * quiz submit 判分时, 答错的题写入错题本
 */
@Data
public class WrongQuestion {

    /** 错题ID */
    private Long id;

    /** 用户ID */
    private Long userId;

    /** 题目ID */
    private Long questionId;

    /** 题干快照 */
    private String question;

    /** 正确答案 */
    private String rightAnswer;

    /** 我的答案 */
    private String myAnswer;

    /** 解析(表字段 explain_text) */
    private String explainText;

    /** 知识点 */
    private String topic;

    /** 学科(随测验的 subject 落库) */
    private String subject;

    private String textbook;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
