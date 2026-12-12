package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.StageUpdateReq;
import com.edu.k12tutor.dto.GradeUpdateReq;
import com.edu.k12tutor.dto.UserProfileUpdateReq;
import com.edu.k12tutor.dto.UserInfoDTO;
import com.edu.k12tutor.dto.UserLoginReq;
import com.edu.k12tutor.dto.UserRegisterReq;
import com.edu.k12tutor.dto.PointsRankingDTOs.RankingResp;
import com.edu.k12tutor.service.PointsRankingService;
import com.edu.k12tutor.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * ============================================================
 * 用户接口控制器 (契约 1.1)
 * ------------------------------------------------------------
 * POST /api/user/register  注册
 * POST /api/user/login     登录
 * PUT  /api/user/stage     修改学段
 * GET  /api/user/info      查询用户信息
 * ============================================================
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final PointsRankingService pointsRankingService;

    /**
     * 注册: 返回 {userId}
     */
    @PostMapping("/register")
    public R<Map<String, Long>> register(@RequestBody UserRegisterReq req) {
        Long userId = userService.register(req);
        return R.ok(Map.of("userId", userId));
    }

    /**
     * 登录: 返回 {userId,username,nickname,stage,token}
     */
    @PostMapping("/login")
    public R<UserInfoDTO> login(@RequestBody UserLoginReq req) {
        return R.ok(userService.login(req));
    }

    /**
     * 修改学段: 返回 true
     */
    @PutMapping("/stage")
    public R<Boolean> updateStage(@RequestBody StageUpdateReq req) {
        return R.ok(userService.updateStage(req.getUserId(), req.getStage()));
    }

    /** 更新年级，同时由后端计算所属学段。 */
    @PutMapping("/grade")
    public R<UserInfoDTO> updateGrade(@RequestBody GradeUpdateReq req) {
        return R.ok(userService.updateGrade(req.getUserId(), req.getGrade()));
    }

    /** 更新个人年级与教材版本。 */
    @PutMapping("/profile")
    public R<UserInfoDTO> updateProfile(@RequestBody UserProfileUpdateReq req) {
        return R.ok(userService.updateProfile(req.getUserId(), req.getGrade(), req.getTextbook()));
    }

    /**
     * 查询用户信息(含积分与等级)
     */
    @GetMapping("/info")
    public R<UserInfoDTO> info(@RequestParam Long userId) {
        return R.ok(userService.getInfo(userId));
    }

    /** 初中首页积分排名；keyword 为空时不返回搜索候选。 */
    @GetMapping("/points-ranking")
    public R<RankingResp> pointsRanking(@RequestParam Long userId,
                                       @RequestParam(required = false) String keyword) {
        return R.ok(pointsRankingService.getRanking(userId, keyword));
    }
}
