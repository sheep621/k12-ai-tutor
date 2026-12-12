package com.edu.k12tutor.service;

/** Shared subject capabilities used by path, resource planning and generation. */
public final class SubjectRules {
    public static final String AI_GENERAL = "人工智能通识";
    public static final String INFORMATION_TECHNOLOGY = "信息科技";

    private SubjectRules() { }

    public static boolean supportsProgramming(String subject) {
        return INFORMATION_TECHNOLOGY.equals(subject) || AI_GENERAL.equals(subject);
    }

    /** Every junior/senior chapter in these subjects owns at least one code demonstration. */
    public static boolean requiresChapterCode(String subject) {
        return supportsProgramming(subject);
    }

    /** Information technology keeps its legacy behavior; AI only codes in explicitly named programming chapters. */
    public static boolean isProgrammingCourse(String subject, String... scopeParts) {
        if (INFORMATION_TECHNOLOGY.equals(subject)) return true;
        if (!AI_GENERAL.equals(subject)) return false;
        String scope = String.join(" ", scopeParts == null ? new String[0] : scopeParts).toLowerCase();
        return scope.contains("python") || scope.contains("编程") || scope.contains("程序")
                || scope.contains("代码") || scope.contains("项目框架") || scope.contains("应用原型")
                || scope.contains("算法") || scope.contains("模块") || scope.contains("接口")
                || scope.contains("测试") || scope.contains("部署") || scope.contains("训练集");
    }
}
