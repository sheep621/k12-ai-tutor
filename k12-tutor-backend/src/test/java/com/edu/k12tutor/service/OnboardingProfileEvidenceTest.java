package com.edu.k12tutor.service;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OnboardingProfileEvidenceTest {
    @Test
    void mapsChildFriendlyAnswersToTheFixedSixDimensionsInOrder() {
        Map<String, String> answers = new LinkedHashMap<>();
        answers.put("learningHabit", "晚上学习，学完会再看一次");
        answers.put("knowledgeMastery", "以前还没有学过");
        answers.put("practiceApplication", "跟着做一遍后愿意自己试");
        answers.put("errorReflection", "看哪里错了再试一次");
        answers.put("learningInterest", "喜欢机器人和动画");
        answers.put("learningInvestment", "每天十五分钟，需要提醒");

        String evidence = OnboardingProfileEvidence.build(answers, 1, "人工智能通识");

        assertThat(evidence).contains("数据性质：首次学习前的学生自述，不是测验成绩")
                .contains("没有学过、没有接触过或不知道时，表示缺少先验数据")
                .contains("教材、年级和章节从注册信息及课程库读取，不从回答推断");
        assertThat(evidence.indexOf("知识掌握|")).isLessThan(evidence.indexOf("学习投入|"));
        assertThat(evidence.indexOf("学习投入|")).isLessThan(evidence.indexOf("学习兴趣|"));
        assertThat(evidence.indexOf("学习兴趣|")).isLessThan(evidence.indexOf("纠错反思|"));
        assertThat(evidence.indexOf("纠错反思|")).isLessThan(evidence.indexOf("实践应用|"));
        assertThat(evidence.indexOf("实践应用|")).isLessThan(evidence.indexOf("学习习惯|"));
    }

    @Test
    void marksMissingAnswersAndKeepsEachAnswerOnOneLine() {
        String evidence = OnboardingProfileEvidence.build(
                Map.of("knowledgeMastery", "接触过语音助手\r\n还不会解释原理"), 4, "人工智能通识");

        assertThat(evidence).contains("学生原始回答：接触过语音助手  还不会解释原理")
                .contains("学生原始回答：未提供有效回答");
    }
}

