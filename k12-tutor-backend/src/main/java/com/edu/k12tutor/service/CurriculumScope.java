package com.edu.k12tutor.service;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Normalizes onboarding textbook answers into a stable curriculum scope. */
public record CurriculumScope(String textbook, Integer grade, String term, Integer unit) {
    private static final Pattern GRADE = Pattern.compile("([一二三四五六七八九十0-9]+)年级");
    private static final Pattern UNIT = Pattern.compile("第([一二三四五六七八九十0-9]+)(?:单元|章)");

    public static CurriculumScope parse(String raw, String subject) {
        String value = raw == null ? "" : raw.trim();
        value = value.replaceAll("^(我|我正在|我学习的|学习的|所学的|教材是|使用的教材是|使用的)\\s*", "");
        value = value.replace("信息技术", "信息科技");
        String effectiveSubject = subject == null || subject.isBlank() ? "" : subject.trim().replace("信息技术", "信息科技");

        Matcher gradeMatcher = GRADE.matcher(value);
        Integer grade = gradeMatcher.find() ? chineseNumber(gradeMatcher.group(1)) : null;
        String term = value.contains("下册") ? "下册" : value.contains("上册") ? "上册" : null;
        Matcher unitMatcher = UNIT.matcher(value);
        Integer unit = unitMatcher.find() ? chineseNumber(unitMatcher.group(1)) : null;

        String edition;
        if (value.contains("部编版")) edition = "部编版";
        else if (value.contains("浙教版")) edition = "浙教版";
        else if (value.contains("苏科版") || value.contains("苏教版")) edition = "苏科版";
        else if (value.contains("北师大版")) edition = "北师大版";
        else edition = "人教版";

        String textbook;
        if (grade != null && term != null) {
            textbook = edition + effectiveSubject + chineseGrade(grade) + "年级" + term;
        } else if (value.isBlank() || value.startsWith("人教版教材")) {
            textbook = "人教版教材";
        } else {
            textbook = value;
            if (!textbook.contains(edition)) textbook = edition + textbook;
        }
        return new CurriculumScope(textbook, grade, term, unit);
    }

    public static String normalizeTextbook(String raw, String subject) {
        return parse(raw, subject).textbook();
    }

    /** Builds the concrete first-semester textbook name from registration data. */
    public static String fromRegistration(String rawEdition, Integer grade, String subject) {
        int safeGrade = grade == null ? 0 : grade;
        if (safeGrade < 1 || safeGrade > 12) return "人教版教材";
        String value = rawEdition == null ? "" : rawEdition.trim();
        String edition = value.contains("浙教版") ? "浙教版"
                : value.contains("苏科版") || value.contains("苏教版") ? "苏科版" : "人教版";
        String effectiveSubject = subject == null || subject.isBlank() ? "" : subject.trim().replace("信息技术", "信息科技");
        return edition + effectiveSubject + gradeName(safeGrade) + "上册";
    }

    private static int chineseNumber(String value) {
        if (value == null || value.isBlank()) return 0;
        try { return Integer.parseInt(value); } catch (NumberFormatException ignored) { }
        if ("十".equals(value)) return 10;
        if (value.startsWith("十")) return 10 + chineseDigit(value.charAt(1));
        if (value.endsWith("十")) return chineseDigit(value.charAt(0)) * 10;
        if (value.length() == 2 && value.charAt(0) != '十') return chineseDigit(value.charAt(0)) * 10 + chineseDigit(value.charAt(1));
        return chineseDigit(value.charAt(0));
    }

    private static int chineseDigit(char value) {
        return switch (value) {
            case '一' -> 1; case '二' -> 2; case '三' -> 3; case '四' -> 4; case '五' -> 5;
            case '六' -> 6; case '七' -> 7; case '八' -> 8; case '九' -> 9; case '零' -> 0;
            default -> 0;
        };
    }

    private static String chineseGrade(int value) {
        return switch (value) {
            case 1 -> "一"; case 2 -> "二"; case 3 -> "三"; case 4 -> "四"; case 5 -> "五";
            case 6 -> "六"; case 7 -> "七"; case 8 -> "八"; case 9 -> "九"; case 10 -> "十";
            default -> Integer.toString(value);
        };
    }

    private static String gradeName(int value) {
        return switch (value) {
            case 10 -> "高一";
            case 11 -> "高二";
            case 12 -> "高三";
            default -> chineseGrade(value) + "年级";
        };
    }
}
