package com.edu.k12tutor.dto;

import lombok.Data;

/**
 * 用户信息响应: GET /api/user/info 与登录返回
 * 登录时额外携带 token(演示用简单令牌)
 */
@Data
public class UserInfoDTO {

    /** 用户ID */
    private Long userId;

    /** 登录名 */
    private String username;

    /** 昵称 */
    private String nickname;

    /** 学段 1-4 */
    private Integer stage;

    /** 注册年级: 1-12 */
    private Integer grade;

    /** 注册教材版本 */
    private String textbook;

    /** 头像 */
    private String avatar;

    /** 游戏化积分 */
    private Integer points;

    /** 等级 */
    private Integer level;

    /** 登录令牌(仅登录接口返回) */
    private String token;
}
