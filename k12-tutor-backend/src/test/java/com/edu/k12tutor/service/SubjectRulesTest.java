package com.edu.k12tutor.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SubjectRulesTest {

    @Test
    void informationTechnologyKeepsLegacyProgrammingAccess() {
        assertTrue(SubjectRules.isProgrammingCourse("信息科技", "任意章节"));
    }

    @Test
    void aiGeneralEducationOnlyCodesInExplicitProgrammingChapters() {
        assertTrue(SubjectRules.isProgrammingCourse("人工智能通识", "Python认识AI数据"));
        assertTrue(SubjectRules.isProgrammingCourse("人工智能通识", "可评测AI应用原型", "核心代码实现"));
        assertTrue(SubjectRules.isProgrammingCourse("人工智能通识", "模型训练接口"));
        assertTrue(SubjectRules.isProgrammingCourse("人工智能通识", "算法评测与测试"));
        assertFalse(SubjectRules.isProgrammingCourse("人工智能通识", "人工智能系统与核心要素"));
        assertFalse(SubjectRules.isProgrammingCourse("语文", "Python主题阅读"));
    }

    @Test
    void aiAndInformationTechnologyRequireOneCodeTaskInEveryChapter() {
        assertTrue(SubjectRules.requiresChapterCode("人工智能通识"));
        assertTrue(SubjectRules.requiresChapterCode("信息科技"));
        assertFalse(SubjectRules.requiresChapterCode("数学"));
    }
}
