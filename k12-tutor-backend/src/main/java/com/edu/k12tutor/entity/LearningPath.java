package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学习路径实体, 对应表 learning_path
 * status: active 当前生效 / archived 已归档(生成新路径时旧路径归档)
 */
@Data
public class LearningPath {

    /** 路径ID */
    private Long id;

    /** 用户ID */
    private Long userId;

    /** 学习目标 */
    private String goal;

    /** 学科(缺省 信息科技) */
    private String subject;

    /** 学段 */
    private Integer stage;

    private String textbook;

    private Long chapterId;

    private Integer gradeNo;

    private String termName;

    private Integer unitNo;

    /** 状态: active/archived */
    private String status;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
