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

/** Ensures retained legacy high-school subjects keep their generic chapters. */
@Slf4j
@Component
@RequiredArgsConstructor
public class HighSchoolKnowledgeInitializer {
    private final DataSource dataSource;

    private static final List<ChapterSeed> CHAPTERS = List.of(
            new ChapterSeed("语文", 1, "议论文写作方法", List.of("论点论据论证")),
            new ChapterSeed("语文", 2, "现代文阅读与信息整合", List.of("筛选关键信息", "概括主旨与结构")),
            new ChapterSeed("数学", 1, "函数与导数方法", List.of("函数单调性", "导数的应用")),
            new ChapterSeed("数学", 2, "数列与递推关系", List.of("等差与等比数列", "递推公式与求和")),
            new ChapterSeed("英语", 1, "英语阅读策略与长难句", List.of("篇章结构分析", "长难句成分拆解")),
            new ChapterSeed("英语", 2, "应用文写作与语法综合", List.of("应用文写作结构", "时态与从句综合运用")),
            new ChapterSeed("信息科技", 1, "经典算法(排序与搜索)", List.of("冒泡排序", "二分查找")),
            new ChapterSeed("信息科技", 2, "数据结构与程序设计", List.of("列表与字典", "模块化程序设计"))
    );

    @PostConstruct
    public void ensureCatalog() {
        try (Connection connection = dataSource.getConnection()) {
            for (ChapterSeed seed : CHAPTERS) {
                long chapterId = findOrCreateChapter(connection, seed);
                ensureKnowledgePoints(connection, chapterId, seed.points());
            }
        } catch (Exception e) {
            log.warn("初始化高中教材章节目录失败: {}", e.getMessage());
        }
    }

    private long findOrCreateChapter(Connection connection, ChapterSeed seed) throws Exception {
        String select = "SELECT id FROM knowledge_chapter WHERE stage=4 AND subject=? AND seq=? ORDER BY id LIMIT 1";
        try (PreparedStatement statement = connection.prepareStatement(select)) {
            statement.setString(1, seed.subject());
            statement.setInt(2, seed.seq());
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) return result.getLong(1);
            }
        }
        String insert = "INSERT INTO knowledge_chapter(stage,subject,seq,title) VALUES(4,?,?,?)";
        try (PreparedStatement statement = connection.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, seed.subject());
            statement.setInt(2, seed.seq());
            statement.setString(3, seed.title());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
        }
        throw new IllegalStateException("未能创建高中教材章节: " + seed.subject() + "/" + seed.title());
    }

    private void ensureKnowledgePoints(Connection connection, long chapterId, List<String> points) throws Exception {
        String exists = "SELECT COUNT(*) FROM knowledge_point WHERE chapter_id=?";
        try (PreparedStatement statement = connection.prepareStatement(exists)) {
            statement.setLong(1, chapterId);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next() && result.getInt(1) > 0) return;
            }
        }
        String insert = "INSERT INTO knowledge_point(chapter_id,name,descr) VALUES(?,?,?)";
        try (PreparedStatement statement = connection.prepareStatement(insert)) {
            for (String point : points) {
                statement.setLong(1, chapterId);
                statement.setString(2, point);
                statement.setString(3, seedDescription(point));
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private String seedDescription(String point) {
        return "人教版高中教材章节核心知识点: " + point;
    }

    private record ChapterSeed(String subject, int seq, String title, List<String> points) { }
}
