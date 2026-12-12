package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.PathDTOs.PathDTO;
import com.edu.k12tutor.dto.PathDTOs.PathGenerateReq;
import com.edu.k12tutor.dto.PathDTOs.ProgressUpdateReq;
import com.edu.k12tutor.service.PathService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ============================================================
 * 学习路径接口控制器 (契约 1.8)
 * ------------------------------------------------------------
 * POST /api/path/generate  生成路径(智能体优先, 失败按章节降级)
 * GET  /api/path/current   当前路径(无则 data=null)
 * PUT  /api/path/progress  更新关卡状态
 * ============================================================
 */
@RestController
@RequestMapping("/api/path")
@RequiredArgsConstructor
public class PathController {

    private final PathService pathService;

    /**
     * 生成路径: 返回 {pathId,goal,nodes:[..]}
     */
    @PostMapping("/generate")
    public R<PathDTO> generate(@RequestBody PathGenerateReq req) {
        return R.ok(pathService.generate(req));
    }

    /**
     * 当前路径: 无则 data=null
     */
    @GetMapping("/current")
    public R<PathDTO> current(@RequestParam Long userId, @RequestParam(required = false) String subject,
                              @RequestParam(required = false) Integer stage) {
        return R.ok(pathService.current(userId, subject, stage));
    }

    /**
     * 更新关卡进度: 返回 true
     */
    @PutMapping("/progress")
    public R<Boolean> progress(@RequestBody ProgressUpdateReq req) {
        return R.ok(pathService.updateProgress(req.getUserId(), req.getNodeId(), req.getStatus()));
    }
}
