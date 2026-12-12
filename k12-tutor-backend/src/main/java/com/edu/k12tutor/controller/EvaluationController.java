package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.EvaluationDTOs.EvaluationDTO;
import com.edu.k12tutor.dto.EvaluationDTOs.EvaluationRunReq;
import com.edu.k12tutor.dto.EvaluationDTOs.WrongPracticeDTO;
import com.edu.k12tutor.service.EvaluationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * ============================================================
 * 学习效果评估接口控制器 (契约 1.10 后半)
 * ------------------------------------------------------------
 * POST /api/evaluation/run      执行正式效果评估(落库)
 * POST /api/evaluation/preview  执行临时评估(不落库、不更新画像)
 * GET  /api/evaluation/list     历史评估记录
 * ============================================================
 */
@RestController
@RequestMapping("/api/evaluation")
@RequiredArgsConstructor
public class EvaluationController {

    private final EvaluationService evaluationService;

    /**
     * 执行评估: 返回 {evaluationId,report,suggestions,createdAt}
     */
    @PostMapping("/run")
    public R<EvaluationDTO> run(@RequestBody EvaluationRunReq req) {
        return R.ok(evaluationService.run(req.getUserId(), req.getSubject()));
    }

    /**
     * 临时评估: 返回 {evaluationId=null,report,suggestions,createdAt}, 不写 evaluation_record
     */
    @PostMapping("/preview")
    public R<EvaluationDTO> preview(@RequestBody EvaluationRunReq req) {
        return R.ok(evaluationService.preview(req.getUserId(), req.getMode(), req.getSubject()));
    }

    /** 错题分析专用闭环：评估错题后单独调用习题智能体生成新题。 */
    @PostMapping("/wrong-practice")
    public R<WrongPracticeDTO> wrongPractice(@RequestBody EvaluationRunReq req) {
        return R.ok(evaluationService.wrongPractice(req));
    }

    /**
     * 历史评估列表
     */
    @GetMapping("/list")
    public R<List<EvaluationDTO>> list(@RequestParam Long userId, @RequestParam(required = false) String subject) {
        return R.ok(evaluationService.list(userId, subject));
    }
}
