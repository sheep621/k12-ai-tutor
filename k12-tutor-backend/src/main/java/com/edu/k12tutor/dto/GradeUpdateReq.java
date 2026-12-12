package com.edu.k12tutor.dto;

import lombok.Data;

/** PUT /api/user/grade 的年级更新请求。 */
@Data
public class GradeUpdateReq {
    private Long userId;
    private Integer grade;
}
