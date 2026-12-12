package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 学习时长记录实体, 对应表 study_record
 * 前端各模块定时上报学习秒数, 用于学习统计与效果评估
 */
@Data
public class StudyRecord {

    /** 主键 */
    private Long id;

    /** 用户ID */
    private Long userId;

    /** 模块: chat/storybook/animation/quiz/code/resource */
    private String module;

    /** 学科；低年级按学科隔离学习时长，旧记录允许为空。 */
    private String subject;

    private String textbook;

    /** 学习秒数 */
    private Integer seconds;

    /** 学习日期 */
    private LocalDate studyDate;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
