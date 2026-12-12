package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.AnimationDTOs.AnimationDTO;
import com.edu.k12tutor.dto.AnimationDTOs.AnimationGenerateReq;
import com.edu.k12tutor.service.AnimationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * ============================================================
 * 动画讲解接口控制器 (契约 1.6)
 * ------------------------------------------------------------
 * POST /api/animation/generate  生成分步动画讲解脚本
 * builtinKey ∈ bubble_sort|neural_network|none
 * ============================================================
 */
@RestController
@RequestMapping("/api/animation")
@RequiredArgsConstructor
public class AnimationController {

    private final AnimationService animationService;

    /**
     * 生成动画脚本: 返回 {resourceId,title,concept,builtinKey,steps:[..]}
     */
    @PostMapping("/generate")
    public R<AnimationDTO> generate(@RequestBody AnimationGenerateReq req) {
        return R.ok(animationService.generate(req.getUserId(), req.getTopic(), req.getStage(), req.getSubject()));
    }
}
