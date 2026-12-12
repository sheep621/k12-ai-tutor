package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.ProfileDTOs.ProfileDTO;
import com.edu.k12tutor.dto.ProfileDTOs.ProfileRefreshReq;
import com.edu.k12tutor.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ============================================================
 * 学生画像接口控制器 (契约 1.9)
 * ------------------------------------------------------------
 * GET  /api/profile/get      查询画像(无则自动生成)
 * POST /api/profile/refresh  调画像智能体重算(失败降级)
 * ============================================================
 */
@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    /**
     * 查询画像: 返回 {userId,dimensions,summary,interests,updatedAt}
     */
    @GetMapping("/get")
    public R<ProfileDTO> get(@RequestParam Long userId, @RequestParam(required = false) String subject) {
        return R.ok(profileService.get(userId, subject));
    }

    /**
     * 刷新画像(重算)
     */
    @PostMapping("/refresh")
    public R<ProfileDTO> refresh(@RequestBody ProfileRefreshReq req) {
        return R.ok(profileService.refresh(req.getUserId(), req.getSubject(), req.getStudentData()));
    }
}
