package com.edu.k12tutor.dto;

import lombok.Data;

/**
 * 用户登录请求体: POST /api/user/login
 */
@Data
public class UserLoginReq {

    /** 登录名 */
    private String username;

    /** 密码 */
    private String password;
}
