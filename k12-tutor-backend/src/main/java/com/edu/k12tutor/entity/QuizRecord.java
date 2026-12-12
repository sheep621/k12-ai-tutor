package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 答题记录实体, 对应表 quiz_record
 * quiz submit 时写入, detail 存答题明细 JSON
 */
@Data
public class QuizRecord {

    /** 答题记录ID */
    private Long id;

    /** 测验ID */
    private Long quizId;

    /** 用户ID */
    private Long userId;

    /** 得分 */
    private Integer score;

    /** 总分 */
    private Integer total;

    /** 答题明细JSON */
    private String detail;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
