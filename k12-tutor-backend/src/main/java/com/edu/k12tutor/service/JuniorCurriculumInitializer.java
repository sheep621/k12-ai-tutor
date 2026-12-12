package com.edu.k12tutor.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import jakarta.annotation.PostConstruct;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

/** Adds the curriculum-scoped junior-high chapters without changing legacy demo data. */
@Slf4j
@Component
@RequiredArgsConstructor
public class JuniorCurriculumInitializer {
    private final DataSource dataSource;

    @PostConstruct
    public void init() {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            addColumn(statement, "textbook VARCHAR(255) NULL");
            addColumn(statement, "grade_no INT NULL");
            addColumn(statement, "term_name VARCHAR(16) NULL");
            addColumn(statement, "unit_no INT NULL");

            long chapterId = findOrCreateChapter(connection);
            addPoint(connection, chapterId, "1.1 认识数字图形图像", "认识数字图形图像的基本概念、常见类型与生活中的应用。");
            addPoint(connection, chapterId, "1.2 图像的存储与压缩", "理解像素、分辨率、文件格式以及图像压缩的基本方法。");
            addPoint(connection, chapterId, "1.3 图形图像的获取与处理", "了解数字图形图像的获取方式，掌握基础处理思路。");
            seedElementaryCatalog(connection);
        } catch (Exception e) {
            log.warn("课程章节初始化失败: {}", e.getMessage());
        }
    }

    private void addColumn(Statement statement, String definition) {
        String name = definition.substring(0, definition.indexOf(' '));
        try { statement.execute("ALTER TABLE knowledge_chapter ADD COLUMN " + name + " " + definition.substring(definition.indexOf(' ') + 1)); }
        catch (Exception ignored) { }
    }

    private long findOrCreateChapter(Connection connection) throws Exception {
        String textbook = "人教版信息科技八年级上册";
        String select = "SELECT id FROM knowledge_chapter WHERE stage=3 AND subject='信息科技' AND textbook=? AND grade_no=8 AND term_name='上册' AND unit_no=1 LIMIT 1";
        try (PreparedStatement ps = connection.prepareStatement(select)) {
            ps.setString(1, textbook);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getLong(1);
            }
        }
        String insert = "INSERT INTO knowledge_chapter(stage,subject,seq,title,textbook,grade_no,term_name,unit_no) VALUES(3,'信息科技',1,'图形图像初步知识',?,?,?,1)";
        try (PreparedStatement ps = connection.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, textbook); ps.setInt(2, 8); ps.setString(3, "上册"); ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) { if (keys.next()) return keys.getLong(1); }
        }
        throw new IllegalStateException("无法创建课程章节");
    }

    private void addPoint(Connection connection, long chapterId, String name, String description) throws Exception {
        String exists = "SELECT id FROM knowledge_point WHERE chapter_id=? AND name=? LIMIT 1";
        try (PreparedStatement ps = connection.prepareStatement(exists)) {
            ps.setLong(1, chapterId); ps.setString(2, name);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return; }
        }
        try (PreparedStatement ps = connection.prepareStatement("INSERT INTO knowledge_point(chapter_id,name,descr) VALUES(?,?,?)")) {
            ps.setLong(1, chapterId); ps.setString(2, name); ps.setString(3, description); ps.executeUpdate();
        }
    }

    private void seedElementaryCatalog(Connection connection) throws Exception {
        List<ElementarySeed> seeds = List.of(
                new ElementarySeed(1, "语文", "拼音王国历险记", "人教版语文一年级上册", 1, "上册", 1),
                new ElementarySeed(1, "数学", "10以内加减法乐园", "人教版数学一年级上册", 1, "上册", 1),
                new ElementarySeed(1, "英语", "我的第一句英语", "人教版英语一年级上册", 1, "上册", 1),
                new ElementarySeed(1, "信息科技", "认识人工智能小伙伴", "人教版信息科技一年级上册", 1, "上册", 1),
                new ElementarySeed(2, "语文", "古诗里的四季", "人教版语文五年级上册", 5, "上册", 1),
                new ElementarySeed(2, "数学", "分数的初步认识", "人教版数学五年级上册", 5, "上册", 1),
                new ElementarySeed(2, "英语", "日常对话小达人", "人教版英语五年级上册", 5, "上册", 1),
                new ElementarySeed(2, "信息科技", "什么是人工智能", "人教版信息科技五年级上册", 5, "上册", 1)
        );
        for (ElementarySeed seed : seeds) {
            long id = findOrCreateElementaryChapter(connection, seed);
            if (seed.stage() == 1 && "语文".equals(seed.subject())) {
                addPoint(connection, id, "声母与韵母", "认识声母、韵母和简单音节。");
            } else if (seed.stage() == 1 && "数学".equals(seed.subject())) {
                addPoint(connection, id, "数一数", "认识数量并完成10以内数的比较。");
                addPoint(connection, id, "加法初体验", "理解合并数量的加法意义。");
            } else if (seed.stage() == 2 && "数学".equals(seed.subject())) {
                addPoint(connection, id, "认识分数", "理解分数表示整体的一部分。");
                addPoint(connection, id, "分数比大小", "比较同分母分数的大小。");
            }
        }
    }

    private long findOrCreateElementaryChapter(Connection connection, ElementarySeed seed) throws Exception {
        String select = "SELECT id FROM knowledge_chapter WHERE stage=? AND subject=? AND textbook=? AND grade_no=? AND term_name=? AND unit_no=? LIMIT 1";
        try (PreparedStatement ps = connection.prepareStatement(select)) {
            ps.setInt(1, seed.stage()); ps.setString(2, seed.subject()); ps.setString(3, seed.textbook());
            ps.setInt(4, seed.grade()); ps.setString(5, seed.term()); ps.setInt(6, seed.unit());
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return rs.getLong(1); }
        }
        String insert = "INSERT INTO knowledge_chapter(stage,subject,seq,title,textbook,grade_no,term_name,unit_no) VALUES(?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = connection.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, seed.stage()); ps.setString(2, seed.subject()); ps.setInt(3, 1); ps.setString(4, seed.title());
            ps.setString(5, seed.textbook()); ps.setInt(6, seed.grade()); ps.setString(7, seed.term()); ps.setInt(8, seed.unit());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) { if (keys.next()) return keys.getLong(1); }
        }
        throw new IllegalStateException("无法创建小学教材章节: " + seed.textbook());
    }

    private record ElementarySeed(int stage, String subject, String title, String textbook,
                                  int grade, String term, int unit) { }
}
