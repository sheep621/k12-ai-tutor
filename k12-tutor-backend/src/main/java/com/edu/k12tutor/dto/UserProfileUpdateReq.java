package com.edu.k12tutor.dto;

import lombok.Data;

/** PUT /api/user/profile 的个人基础资料更新请求。 */
@Data
public class UserProfileUpdateReq {
    private Long userId;
    private Integer grade;
    private String textbook;
}
