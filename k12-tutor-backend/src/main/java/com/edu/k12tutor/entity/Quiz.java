package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 测验实体, 对应表 quiz
 * 一次生成的测验, 下挂多道 quiz_question
 */
@Data
public class Quiz {

    /** 测验ID */
    private Long id;

    /** 用户ID */
    private Long userId;

    /** 测验标题 */
    private String title;

    /** 主题 */
    private String topic;

    /** 学科(缺省 信息科技) */
    private String subject;

    /** 学段 */
    private Integer stage;

    private String textbook;

    private Long chapterId;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
