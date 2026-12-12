package com.edu.k12tutor.service;

import java.util.LinkedHashMap;
import java.util.Map;

/** Converts child-friendly onboarding answers into stable six-dimension evidence. */
final class OnboardingProfileEvidence {
    private static final LinkedHashMap<String, String> DIMENSIONS = new LinkedHashMap<>();

    static {
        DIMENSIONS.put("knowledgeMastery", "知识掌握|既往接触经验、能够独立完成的程度、需要帮助的环节");
        DIMENSIONS.put("learningInvestment", "学习投入|可持续投入时长、任务完成稳定性、是否依赖提醒");
        DIMENSIONS.put("learningInterest", "学习兴趣|感兴趣的主题、偏好的资源形式和活动方式");
        DIMENSIONS.put("errorReflection", "纠错反思|发现错误、解释错因、重试和验证掌握的方法");
        DIMENSIONS.put("practiceApplication", "实践应用|模仿示例、独立迁移、完成作品或真实任务的程度");
        DIMENSIONS.put("learningHabit", "学习习惯|开始时间、专注持续、计划执行和复习行为");
    }

    private OnboardingProfileEvidence() {}

    static String build(Map<String, String> answers, Integer stage, String subject) {
        int normalizedStage = stage == null ? 1 : Math.max(1, Math.min(4, stage));
        String normalizedSubject = subject == null || subject.isBlank() ? "当前学科" : subject.trim();
        StringBuilder result = new StringBuilder();
        result.append("首次画像问答结构化证据\n")
                .append("学科：").append(normalizedSubject).append('\n')
                .append("学段：").append(normalizedStage).append('\n')
                .append("数据性质：首次学习前的学生自述，不是测验成绩。\n")
                .append("解释规则：\n")
                .append("1. 每个回答只映射到下列指定维度，不得串维度、漏维度或改变顺序。\n")
                .append("2. 学生说没有学过、没有接触过或不知道时，表示缺少先验数据；不得直接判定能力差，应采用中性起点并在路径中增加入门诊断和示范。\n")
                .append("3. 低龄学生的口语、简短回答和需要成人提醒属于年龄适配信息，不得按成人表达标准扣分。\n")
                .append("4. 只依据明确回答提取时间、独立程度、兴趣和行为；不得臆造知识点、正确率或学习经历。\n")
                .append("5. 画像用于调整路径难度、讲解方式、资源类型、练习数量和支架强度；教材、年级和章节从注册信息及课程库读取，不从回答推断。\n")
                .append("六维证据：\n");

        for (Map.Entry<String, String> dimension : DIMENSIONS.entrySet()) {
            String value = answers == null ? null : answers.get(dimension.getKey());
            String safeValue = value == null || value.isBlank() ? "未提供有效回答" : sanitize(value);
            result.append("- ").append(dimension.getValue()).append("\n  学生原始回答：").append(safeValue).append('\n');
        }
        result.append("输出要求：固定返回知识掌握、学习投入、学习兴趣、纠错反思、实践应用、学习习惯六项评分和个性化点评；首次自述的评分置信度有限，后续必须用真实学习时长、资源完成情况、练习正确率和错题行为持续校正。\n");
        return result.toString();
    }

    private static String sanitize(String value) {
        return value.replace('\r', ' ').replace('\n', ' ').trim();
    }
}

