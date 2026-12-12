package com.edu.k12tutor.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CurriculumScopeTest {

    @Test
    void preservesZhejiangEditionWhenParsingConcreteTextbook() {
        CurriculumScope scope = CurriculumScope.parse("浙教版信息科技七年级上册", "信息科技");

        assertEquals("浙教版信息科技七年级上册", scope.textbook());
        assertEquals(7, scope.grade());
        assertEquals("上册", scope.term());
    }

    @Test
    void buildsConcreteTextbookFromRegistrationEdition() {
        assertEquals("人教版信息科技一年级上册",
                CurriculumScope.fromRegistration("人教版教材", 1, "信息科技"));
        assertEquals("苏科版信息科技五年级上册",
                CurriculumScope.fromRegistration("苏科版教材", 5, "信息科技"));
        assertEquals("浙教版信息科技七年级上册",
                CurriculumScope.fromRegistration("浙教版教材", 7, "信息科技"));
    }
}
