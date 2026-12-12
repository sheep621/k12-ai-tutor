package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.StudyDTOs.StudyRecordReq;
import com.edu.k12tutor.dto.StudyDTOs.StudySummaryDTO;
import com.edu.k12tutor.service.StudyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ============================================================
 * 学习记录与统计接口控制器 (契约 1.10 前半)
 * ------------------------------------------------------------
 * POST /api/study/record   上报模块学习时长
 * GET  /api/study/summary  学习统计汇总(图表数据)
 * ============================================================
 */
@RestController
@RequestMapping("/api/study")
@RequiredArgsConstructor
public class StudyController {

    private final StudyService studyService;

    /**
     * 上报学习时长: 返回 true
     */
    @PostMapping("/record")
    public R<Boolean> record(@RequestBody StudyRecordReq req) {
        return R.ok(studyService.record(req.getUserId(), req.getModule(), req.getSubject(), req.getSeconds()));
    }

    /**
     * 学习统计: 总时长/今日/近90日/模块分布/答题统计/积分等级
     */
    @GetMapping("/summary")
    public R<StudySummaryDTO> summary(@RequestParam Long userId,
                                      @RequestParam(required = false) String subject) {
        return R.ok(studyService.summary(userId, subject));
    }
}
