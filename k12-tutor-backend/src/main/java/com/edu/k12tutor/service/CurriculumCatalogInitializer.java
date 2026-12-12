package com.edu.k12tutor.service;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

/**
 * Creates one explicit first-semester chapter for every registered curriculum
 * scope.  The chapter is deliberately keyed by edition, subject, grade and
 * term so a missing catalog entry cannot silently borrow another textbook.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CurriculumCatalogInitializer {
    private static final List<String> EDITIONS = List.of("人教版", "浙教版", "苏科版");
    private static final Map<Integer, List<String>> SUBJECTS = Map.of(
            1, List.of("语文", "数学", "英语", "信息科技"),
            2, List.of("语文", "数学", "英语", "信息科技"),
            3, List.of("语文", "数学", "英语", "信息科技"),
            4, List.of("语文", "数学", "英语", "信息科技")
    );

    private final DataSource dataSource;

    @PostConstruct
    public void ensureCatalog() {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            ensureColumn(statement, "textbook VARCHAR(255) NULL");
            ensureColumn(statement, "grade_no INT NULL");
            ensureColumn(statement, "term_name VARCHAR(16) NULL");
            ensureColumn(statement, "unit_no INT NULL");
            for (int grade = 1; grade <= 12; grade++) {
                int stage = stageOf(grade);
                for (String subject : SUBJECTS.get(stage)) {
                    for (String edition : EDITIONS) {
                        String textbook = edition + subject + gradeName(grade) + "上册";
                        long chapterId = findOrCreateChapter(connection, stage, subject, textbook, grade);
                        if ("信息科技".equals(subject)) {
                            ensureInformationTechnologyPoints(connection, chapterId, stage);
                        } else {
                            ensurePoint(connection, chapterId, "第一单元核心概念", subject + "第一单元的核心概念与基本方法。" );
                            ensurePoint(connection, chapterId, "第一单元综合应用", "结合" + subject + "教材第一单元完成理解、练习与迁移。" );
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("教材作用域章节目录初始化失败: {}", e.getMessage());
        }
    }

    private void ensureColumn(Statement statement, String definition) {
        String name = definition.substring(0, definition.indexOf(' '));
        try {
            statement.execute("ALTER TABLE knowledge_chapter ADD COLUMN " + name + " "
                    + definition.substring(definition.indexOf(' ') + 1));
        } catch (Exception ignored) {
            // Existing installations already have the compatibility columns.
        }
    }

    private long findOrCreateChapter(Connection connection, int stage, String subject,
                                     String textbook, int grade) throws Exception {
        String select = "SELECT id FROM knowledge_chapter WHERE stage=? AND subject=? AND textbook=? "
                + "AND grade_no=? AND term_name='上册' AND unit_no=1 ORDER BY id LIMIT 1";
        try (PreparedStatement statement = connection.prepareStatement(select)) {
            statement.setInt(1, stage);
            statement.setString(2, subject);
            statement.setString(3, textbook);
            statement.setInt(4, grade);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) return result.getLong(1);
            }
        }
        String insert = "INSERT INTO knowledge_chapter(stage, subject, seq, title, textbook, grade_no, term_name, unit_no) "
                + "VALUES(?,?,?,?,?,?,?,1)";
        try (PreparedStatement statement = connection.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1, stage);
            statement.setString(2, subject);
            statement.setInt(3, 1);
            statement.setString(4, "第一单元：" + subject + "基础");
            statement.setString(5, textbook);
            statement.setInt(6, grade);
            statement.setString(7, "上册");
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
        }
        throw new IllegalStateException("无法创建教材章节: " + textbook);
    }

    private void ensurePoint(Connection connection, long chapterId, String name, String description) throws Exception {
        String select = "SELECT id FROM knowledge_point WHERE chapter_id=? AND name=? LIMIT 1";
        try (PreparedStatement statement = connection.prepareStatement(select)) {
            statement.setLong(1, chapterId);
            statement.setString(2, name);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) return;
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO knowledge_point(chapter_id, name, descr) VALUES(?,?,?)")) {
            statement.setLong(1, chapterId);
            statement.setString(2, name);
            statement.setString(3, description);
            statement.executeUpdate();
        }
    }

    private void ensureInformationTechnologyPoints(Connection connection, long chapterId, int stage) throws Exception {
        String genericNames = "'第一单元核心概念','第一单元综合应用'";
        int specificCount;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM knowledge_point WHERE chapter_id=? AND name NOT IN (" + genericNames + ")")) {
            statement.setLong(1, chapterId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                specificCount = result.getInt(1);
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM knowledge_point WHERE chapter_id=? AND name IN (" + genericNames + ")")) {
            statement.setLong(1, chapterId);
            statement.executeUpdate();
        }
        if (specificCount > 0) return;

        List<String[]> points = switch (stage) {
            case 1 -> List.of(
                    new String[]{"人工智能是什么", "从语音助手、扫地机器人等生活场景认识人工智能能够完成感知、判断和生成等任务。"},
                    new String[]{"生活中的智能设备", "辨认常见智能设备的输入、处理与输出，理解智能工具需要数据和人的正确使用。"},
                    new String[]{"人和机器的区别", "知道机器按程序和数据工作，人负责提出目标、核验结果并作出负责任的决定。"});
            case 2 -> List.of(
                    new String[]{"输入数据", "认识文字、图像、声音等输入数据及其质量对智能系统结果的影响。"},
                    new String[]{"算法处理", "理解智能系统依据明确步骤和算法对输入数据进行处理。"},
                    new String[]{"输出结果与核验", "识别分类、预测、推荐等输出，学会核验结果并保护个人信息。"});
            case 3 -> List.of(
                    new String[]{"数据表示", "理解数据对现实对象的记录方式以及文字、图像、声音的数字化表示。"},
                    new String[]{"算法的输入、输出与步骤", "分析解决问题时的输入、输出、有限步骤和边界条件。"},
                    new String[]{"程序实现与测试", "使用适龄的程序表达算法，通过测试样例发现并修正问题。"});
            default -> List.of(
                    new String[]{"数据、算法与模型", "理解数据、算法、模型和算力在人工智能系统中的作用。"},
                    new String[]{"模型输出与评价", "使用适当指标评价模型输出，分析误差、偏差和适用边界。"},
                    new String[]{"人类监督与责任", "在高风险应用中保留人的监督、核验、申诉和责任边界。"});
        };
        for (String[] point : points) ensurePoint(connection, chapterId, point[0], point[1]);
    }

    private int stageOf(int grade) {
        return grade <= 3 ? 1 : grade <= 6 ? 2 : grade <= 9 ? 3 : 4;
    }

    private String gradeName(int grade) {
        return switch (grade) {
            case 1 -> "一年级"; case 2 -> "二年级"; case 3 -> "三年级";
            case 4 -> "四年级"; case 5 -> "五年级"; case 6 -> "六年级";
            case 7 -> "七年级"; case 8 -> "八年级"; case 9 -> "九年级";
            case 10 -> "高一"; case 11 -> "高二"; case 12 -> "高三";
            default -> throw new IllegalArgumentException("不支持的年级: " + grade);
        };
    }
}
