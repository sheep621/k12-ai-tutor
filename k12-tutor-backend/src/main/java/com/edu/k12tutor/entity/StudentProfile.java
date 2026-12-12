package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学生画像实体, 由 user_id + stage + subject + textbook 共同确定
 * dimensions/interests 存 JSON 字符串, DTO 层转结构化对象
 */
@Data
public class StudentProfile {

    /** 主键 */
    private Long id;

    /** 用户ID(唯一) */
    private Long userId;

    /** 学段, 学科和教材共同构成画像作用域。 */
    private Integer stage;

    private String subject;

    private String textbook;

    /** 画像维度JSON: [{name,score,comment}] */
    private String dimensions;

    /** 画像综述 */
    private String summary;

    /** 兴趣标签JSON数组 */
    private String interests;

    /** 更新时间 */
    private LocalDateTime updatedAt;
}
