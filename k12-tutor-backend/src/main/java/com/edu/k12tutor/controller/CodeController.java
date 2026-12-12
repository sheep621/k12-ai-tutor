package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.CodeDTOs.CodeRunReq;
import com.edu.k12tutor.dto.CodeDTOs.CodeRunResp;
import com.edu.k12tutor.dto.CodeDTOs.CodeTestBatchReq;
import com.edu.k12tutor.dto.CodeDTOs.CodeTestResultResp;
import com.edu.k12tutor.dto.CodeDTOs.TemplateDTO;
import com.edu.k12tutor.service.CodeService;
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
 * 在线编程接口控制器 (契约 1.11)
 * ------------------------------------------------------------
 * POST /api/code/run        本地执行 Python 代码(10秒超时强杀)
 * GET  /api/code/templates  编程模板列表
 * ============================================================
 */
@RestController
@RequestMapping("/api/code")
@RequiredArgsConstructor
public class CodeController {

    private final CodeService codeService;

    /**
     * 运行代码: 返回 {stdout,stderr,exitCode,timeMs}
     */
    @PostMapping("/run")
    public R<CodeRunResp> run(@RequestBody CodeRunReq req) {
        return R.ok(codeService.run(req.getLanguage(), req.getCode(), req.getStdin()));
    }

    /** 批量运行标准测试。 */
    @PostMapping("/run-tests")
    public R<List<CodeTestResultResp>> runTests(@RequestBody CodeTestBatchReq req) {
        return R.ok(codeService.runTests(req.getLanguage(), req.getCode(), req.getTests()));
    }

    /**
     * 模板列表: 可按 stage/topic/subject 过滤
     */
    @GetMapping("/templates")
    public R<List<TemplateDTO>> templates(@RequestParam(required = false) Integer stage,
                                          @RequestParam(required = false) String topic,
                                          @RequestParam(required = false) String subject) {
        return R.ok(codeService.templates(stage, topic, subject));
    }
}
