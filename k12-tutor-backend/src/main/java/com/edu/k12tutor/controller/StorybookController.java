package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.StorybookDTOs.StorybookDTO;
import com.edu.k12tutor.dto.StorybookDTOs.StorybookGenerateReq;
import com.edu.k12tutor.service.StorybookService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * ============================================================
 * 绘本接口控制器 (契约 1.5)
 * ------------------------------------------------------------
 * POST /api/storybook/generate  生成教育绘本(分页文本+emoji+背景色)
 * ============================================================
 */
@RestController
@RequestMapping("/api/storybook")
@RequiredArgsConstructor
public class StorybookController {

    private final StorybookService storybookService;

    /**
     * 生成绘本: 返回 {resourceId, title, pages:[..]}
     */
    @PostMapping("/generate")
    public R<StorybookDTO> generate(@RequestBody StorybookGenerateReq req) {
        return R.ok(storybookService.generate(req.getUserId(), req.getTopic(), req.getStage(), req.getSubject()));
    }
}
