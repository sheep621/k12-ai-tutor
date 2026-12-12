package com.edu.k12tutor.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Keeps existing installations compatible with the scoped data model.
 * New installations should still use k12_ai_tutor.sql; these statements are
 * intentionally idempotent so an older demo database can be upgraded in place.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataScopeSchemaInitializer {

    private final DataSource dataSource;

    @PostConstruct
    public void ensureScopedColumns() {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            executeIgnore(statement, "ALTER TABLE `user` ADD COLUMN grade INT NULL AFTER stage");
            executeIgnore(statement, "ALTER TABLE `user` ADD COLUMN textbook VARCHAR(64) NOT NULL DEFAULT '人教版教材' AFTER grade");
            executeIgnore(statement, "UPDATE `user` SET grade = CASE stage WHEN 1 THEN 1 WHEN 2 THEN 4 WHEN 4 THEN 10 ELSE 7 END WHERE grade IS NULL");
            executeIgnore(statement, "UPDATE `user` SET textbook = '人教版教材' WHERE textbook IS NULL OR textbook = ''");

            executeIgnore(statement, "ALTER TABLE student_profile ADD COLUMN stage TINYINT NOT NULL DEFAULT 3 AFTER user_id");
            executeIgnore(statement, "ALTER TABLE student_profile ADD COLUMN subject VARCHAR(32) NOT NULL DEFAULT '信息科技' AFTER stage");
            executeIgnore(statement, "ALTER TABLE student_profile ADD COLUMN textbook VARCHAR(255) NOT NULL DEFAULT '人教版教材' AFTER subject");
            executeIgnore(statement, "UPDATE student_profile p JOIN `user` u ON u.id = p.user_id SET p.stage = COALESCE(u.stage, 3), p.subject = COALESCE(NULLIF(p.subject, ''), '信息科技'), p.textbook = " + scopedTextbook("u", "p.subject") + " WHERE p.textbook IS NULL OR p.textbook = '' OR p.textbook IN ('人教版教材','浙教版教材','苏科版教材')");
            executeIgnore(statement, "ALTER TABLE student_profile DROP INDEX user_id");
            executeIgnore(statement, "ALTER TABLE student_profile ADD UNIQUE KEY uk_student_profile_scope(user_id, stage, subject, textbook)");

            executeIgnore(statement, "ALTER TABLE learning_path ADD COLUMN textbook VARCHAR(255) NOT NULL DEFAULT '人教版教材' AFTER stage");
            executeIgnore(statement, "ALTER TABLE learning_path ADD COLUMN chapter_id BIGINT NULL AFTER textbook");
            executeIgnore(statement, "ALTER TABLE learning_path ADD COLUMN grade_no INT NULL AFTER chapter_id");
            executeIgnore(statement, "ALTER TABLE learning_path ADD COLUMN term_name VARCHAR(16) NULL AFTER grade_no");
            executeIgnore(statement, "ALTER TABLE learning_path ADD COLUMN unit_no INT NULL AFTER term_name");
            executeIgnore(statement, "UPDATE learning_path p JOIN `user` u ON u.id = p.user_id SET p.textbook = " + scopedTextbook("u", "p.subject") + " WHERE p.textbook IS NULL OR p.textbook = '' OR p.textbook IN ('人教版教材','浙教版教材','苏科版教材')");
            executeIgnore(statement, "ALTER TABLE learning_path ADD KEY idx_path_scope(user_id, stage, subject, textbook, status)");

            executeIgnore(statement, "ALTER TABLE resource ADD COLUMN textbook VARCHAR(255) NULL AFTER stage");
            executeIgnore(statement, "ALTER TABLE resource ADD COLUMN chapter_id BIGINT NULL AFTER textbook");
            executeIgnore(statement, "UPDATE resource r JOIN `user` u ON u.id = r.user_id SET r.textbook = " + scopedTextbook("u", "r.subject") + " WHERE r.user_id IS NOT NULL AND (r.textbook IS NULL OR r.textbook = '' OR r.textbook IN ('人教版教材','浙教版教材','苏科版教材'))");
            executeIgnore(statement, "ALTER TABLE resource ADD KEY idx_resource_scope(user_id, stage, subject, textbook)");

            executeIgnore(statement, "ALTER TABLE junior_subject_state ADD COLUMN textbook VARCHAR(255) NOT NULL DEFAULT '人教版教材' AFTER stage");
            executeIgnore(statement, "UPDATE junior_subject_state j JOIN `user` u ON u.id = j.user_id SET j.textbook = " + scopedTextbook("u", "j.subject") + " WHERE j.textbook IS NULL OR j.textbook = '' OR j.textbook IN ('人教版教材','浙教版教材','苏科版教材')");
            executeIgnore(statement, "ALTER TABLE junior_subject_state DROP INDEX uk_junior_user_subject");
            executeIgnore(statement, "ALTER TABLE junior_subject_state ADD UNIQUE KEY uk_junior_user_subject(user_id, subject, stage, textbook)");

            executeIgnore(statement, "ALTER TABLE quiz ADD COLUMN textbook VARCHAR(255) NULL AFTER stage");
            executeIgnore(statement, "ALTER TABLE quiz ADD COLUMN chapter_id BIGINT NULL AFTER textbook");
            executeIgnore(statement, "ALTER TABLE wrong_question ADD COLUMN textbook VARCHAR(255) NULL AFTER subject");
            executeIgnore(statement, "ALTER TABLE study_record ADD COLUMN textbook VARCHAR(255) NULL AFTER subject");
            executeIgnore(statement, "ALTER TABLE evaluation_record ADD COLUMN textbook VARCHAR(255) NULL AFTER subject");
            executeIgnore(statement, "UPDATE quiz q JOIN `user` u ON u.id = q.user_id SET q.textbook = " + scopedTextbook("u", "q.subject") + " WHERE q.textbook IS NULL OR q.textbook = '' OR q.textbook IN ('人教版教材','浙教版教材','苏科版教材')");
            executeIgnore(statement, "UPDATE wrong_question w JOIN `user` u ON u.id = w.user_id SET w.textbook = " + scopedTextbook("u", "w.subject") + " WHERE w.textbook IS NULL OR w.textbook = '' OR w.textbook IN ('人教版教材','浙教版教材','苏科版教材')");
            executeIgnore(statement, "UPDATE study_record s JOIN `user` u ON u.id = s.user_id SET s.textbook = " + scopedTextbook("u", "s.subject") + " WHERE s.textbook IS NULL OR s.textbook = '' OR s.textbook IN ('人教版教材','浙教版教材','苏科版教材')");
            executeIgnore(statement, "UPDATE evaluation_record e JOIN `user` u ON u.id = e.user_id SET e.textbook = " + scopedTextbook("u", "e.subject") + " WHERE e.textbook IS NULL OR e.textbook = '' OR e.textbook IN ('人教版教材','浙教版教材','苏科版教材')");
        } catch (SQLException error) {
            log.warn("Scoped data schema migration was not completed: {}", error.getMessage());
        }
    }

    private void executeIgnore(Statement statement, String sql) {
        try {
            statement.execute(sql);
        } catch (SQLException ignored) {
            log.debug("Schema statement already applied or unavailable: {}", sql);
        }
    }

    private String scopedTextbook(String userAlias, String subjectColumn) {
        String edition = "CASE WHEN " + userAlias + ".textbook LIKE '%浙教版%' THEN '浙教版' "
                + "WHEN " + userAlias + ".textbook LIKE '%苏科版%' OR " + userAlias + ".textbook LIKE '%苏教版%' THEN '苏科版' ELSE '人教版' END";
        String grade = "CASE " + userAlias + ".grade "
                + "WHEN 1 THEN '一年级' WHEN 2 THEN '二年级' WHEN 3 THEN '三年级' "
                + "WHEN 4 THEN '四年级' WHEN 5 THEN '五年级' WHEN 6 THEN '六年级' "
                + "WHEN 7 THEN '七年级' WHEN 8 THEN '八年级' WHEN 9 THEN '九年级' "
                + "WHEN 10 THEN '高一' WHEN 11 THEN '高二' WHEN 12 THEN '高三' ELSE '七年级' END";
        return "CONCAT(" + edition + ", REPLACE(COALESCE(NULLIF(" + subjectColumn
                + ", ''), '信息科技'), '信息技术', '信息科技'), " + grade + ", '上册')";
    }
}
