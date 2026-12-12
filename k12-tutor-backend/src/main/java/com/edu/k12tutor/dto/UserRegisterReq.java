package com.edu.k12tutor.dto;

import lombok.Data;

/**
 * 用户注册请求体: POST /api/user/register
 */
@Data
public class UserRegisterReq {

    /** 登录名 */
    private String username;

    /** 密码 */
    private String password;

    /** 昵称 */
    private String nickname;

    /** 兼容旧客户端的学段字段；新注册以 grade 计算为准 */
    private Integer stage;

    /** 年级: 1-12, 10-12 对应高中 */
    private Integer grade;

    /** 教材版本: 人教版教材 / 浙教版教材 / 苏科版教材 */
    private String textbook;
}
