package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.QuizDTOs.QuizDTO;
import com.edu.k12tutor.dto.QuizDTOs.QuizGenerateReq;
import com.edu.k12tutor.dto.QuizDTOs.QuizSubmitReq;
import com.edu.k12tutor.dto.QuizDTOs.QuizSubmitResp;
import com.edu.k12tutor.dto.QuizDTOs.WrongItemDTO;
import com.edu.k12tutor.service.QuizService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * ============================================================
 * 游戏化测验接口控制器 (契约 1.7)
 * ------------------------------------------------------------
 * POST /api/quiz/generate   生成测验(智能体优先, 失败降级)
 * POST /api/quiz/submit     交卷判分(写记录/错题/加积分/鼓励语)
 * GET  /api/quiz/wrongbook  错题本
 * ============================================================
 */
@RestController
@RequestMapping("/api/quiz")
@RequiredArgsConstructor
public class QuizController {

    private final QuizService quizService;

    /**
     * 生成测验: 返回 {quizId,title,questions:[..]}
     */
    @PostMapping("/generate")
    public R<QuizDTO> generate(@RequestBody QuizGenerateReq req) {
        return R.ok(quizService.generate(req));
    }

    /**
     * 交卷: 返回 {score,total,gainedPoints,results,encourage}
     */
    @PostMapping("/submit")
    public R<QuizSubmitResp> submit(@RequestBody QuizSubmitReq req) {
        return R.ok(quizService.submit(req));
    }

    /** 查询已经生成的独立测验。 */
    @GetMapping("/{quizId}")
    public R<QuizDTO> get(@PathVariable Long quizId,
                          @RequestParam(required = false) Long userId) {
        return R.ok(quizService.get(quizId, userId));
    }

    /**
     * 错题本
     */
    @GetMapping("/wrongbook")
    public R<List<WrongItemDTO>> wrongbook(@RequestParam Long userId,
                                           @RequestParam(required = false) String subject) {
        return R.ok(quizService.wrongbook(userId, subject));
    }
}
