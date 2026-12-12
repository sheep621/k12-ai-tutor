package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.KnowledgeDTOs.ChapterDTO;
import com.edu.k12tutor.service.KnowledgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * ============================================================
 * 知识库接口控制器 (契约 1.12)
 * ------------------------------------------------------------
 * GET /api/knowledge/chapters  按学段查询章节与知识点树
 * ============================================================
 */
@RestController
@RequestMapping("/api/knowledge")
@RequiredArgsConstructor
public class KnowledgeController {

    private final KnowledgeService knowledgeService;

    /**
     * 章节树: 返回 [{chapterId,subject,title,points:[{pointId,name,desc}]}]
     *
     * @param subject 学科筛选, 不传=该学段全部学科
     */
    @GetMapping("/chapters")
    public R<List<ChapterDTO>> chapters(@RequestParam Integer stage,
                                        @RequestParam(required = false) String subject,
                                        @RequestParam(required = false) String textbook,
                                        @RequestParam(required = false) Integer grade) {
        return R.ok(knowledgeService.listChapters(stage, subject, textbook, grade));
    }
}
