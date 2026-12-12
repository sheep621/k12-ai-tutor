package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 学生用户实体, 对应表 `user`
 * stage: 1 小学低年级 / 2 小学高年级 / 3 初中 / 4 高中
 * points/level 为游戏化激励字段, level = points/100 + 1
 */
@Data
public class User {

    /** 用户ID */
    private Long id;

    /** 登录名(唯一) */
    private String username;

    /** 密码(演示用明文) */
    private String password;

    /** 昵称 */
    private String nickname;

    /** 学段: 1小学低年级 2小学高年级 3初中 4高中 */
    private Integer stage;

    /** 注册年级: 1-12 */
    private Integer grade;

    /** 注册教材版本 */
    private String textbook;

    /** 头像 */
    private String avatar;

    /** 游戏化积分 */
    private Integer points;

    /** 等级 = points/100 + 1 */
    private Integer level;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
