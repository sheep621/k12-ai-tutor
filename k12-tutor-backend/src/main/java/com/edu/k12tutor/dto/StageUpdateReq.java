package com.edu.k12tutor.dto;

import lombok.Data;

/**
 * 修改学段请求体: PUT /api/user/stage
 */
@Data
public class StageUpdateReq {

    /** 用户ID */
    private Long userId;

    /** 新学段 1-4 */
    private Integer stage;
}
