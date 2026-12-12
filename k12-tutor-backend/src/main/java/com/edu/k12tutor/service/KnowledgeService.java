package com.edu.k12tutor.service;

import com.edu.k12tutor.dto.KnowledgeDTOs.ChapterDTO;
import com.edu.k12tutor.dto.KnowledgeDTOs.PointDTO;
import com.edu.k12tutor.entity.KnowledgeChapter;
import com.edu.k12tutor.mapper.KnowledgeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * ============================================================
 * 知识库服务
 * ------------------------------------------------------------
 * 职责: 按学段×学科查询通识课章节与知识点树(全学科陪学)
 * 注意: 数据库字段 descr(避开保留字 desc), 契约字段 desc,
 *       在此完成转换。
 * ============================================================
 */
@Service
@RequiredArgsConstructor
public class KnowledgeService {

    private final KnowledgeMapper knowledgeMapper;

    /**
     * 按学段(+可选学科)查询章节树(章节 + 知识点)
     *
     * @param subject 学科, 为空则返回该学段全部学科章节
     */
    public List<ChapterDTO> listChapters(Integer stage, String subject, String textbook, Integer grade) {
        String effectiveSubject = subject == null || subject.isBlank() ? null : subject.trim();
        String effectiveTextbook = textbook;
        if (effectiveSubject != null && grade != null) {
            effectiveTextbook = CurriculumScope.fromRegistration(textbook, grade, effectiveSubject);
        }
        List<KnowledgeChapter> chapters;
        if (effectiveSubject != null && effectiveTextbook != null && !effectiveTextbook.isBlank()
                && !"人教版教材".equals(effectiveTextbook)) {
            CurriculumScope scope = CurriculumScope.parse(effectiveTextbook, effectiveSubject);
            chapters = knowledgeMapper.selectChaptersByCurriculum(stage, effectiveSubject, scope.textbook(),
                    scope.grade(), scope.term(), scope.unit());
        } else {
            chapters = knowledgeMapper.selectChaptersByStage(stage, effectiveSubject);
        }
        List<ChapterDTO> result = new ArrayList<>();
        for (KnowledgeChapter chapter : chapters) {
            List<PointDTO> points = knowledgeMapper.selectPointsByChapterId(chapter.getId()).stream()
                    .map(p -> new PointDTO(p.getId(), p.getName(), p.getDescr()))
                    .toList();
            result.add(new ChapterDTO(chapter.getId(), chapter.getSubject(), chapter.getTitle(), points));
        }
        return result;
    }
}
