package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.Quiz;
import com.edu.k12tutor.entity.QuizQuestion;
import com.edu.k12tutor.entity.QuizRecord;
import com.edu.k12tutor.entity.WrongQuestion;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 游戏化测验相关 Mapper (quiz / quiz_question / quiz_record / wrong_question)
 * 四张表操作聚合在一个接口里, 便于 QuizService 使用
 */
@Mapper
public interface QuizMapper {

    /* ================= quiz ================= */

    /** 新增测验, 回填自增ID (subject 学科列一并写入) */
    @Insert("INSERT INTO quiz(user_id, title, topic, subject, stage, textbook, chapter_id) " +
            "VALUES(#{userId}, #{title}, #{topic}, #{subject}, #{stage}, #{textbook}, #{chapterId})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertQuiz(Quiz quiz);

    /** 按ID查询测验 */
    @Select("SELECT * FROM quiz WHERE id = #{id}")
    Quiz selectQuizById(@Param("id") Long id);

    /* ================= quiz_question ================= */

    /** 新增题目, 回填自增ID (explain_text 避开保留字 explain) */
    @Insert("INSERT INTO quiz_question(quiz_id, type, question, options, answer, explain_text, points, emoji) " +
            "VALUES(#{quizId}, #{type}, #{question}, #{options}, #{answer}, #{explainText}, #{points}, #{emoji})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertQuestion(QuizQuestion question);

    /** 查询测验下全部题目 */
    @Select("SELECT * FROM quiz_question WHERE quiz_id = #{quizId} ORDER BY id ASC")
    List<QuizQuestion> selectQuestionsByQuizId(@Param("quizId") Long quizId);

    /* ================= quiz_record ================= */

    /** 写入答题记录 */
    @Insert("INSERT INTO quiz_record(quiz_id, user_id, score, total, detail) " +
            "VALUES(#{quizId}, #{userId}, #{score}, #{total}, #{detail})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertRecord(QuizRecord record);

    /** 用户答题记录统计: 总题数与正确数(从 detail JSON 之外的 score/total 汇总) */
    @Select("SELECT COALESCE(SUM(total), 0) FROM quiz_record WHERE user_id = #{userId}")
    int sumTotal(@Param("userId") Long userId);

    @Select("SELECT COALESCE(SUM(qr.total), 0) FROM quiz_record qr JOIN quiz q ON q.id = qr.quiz_id " +
            "WHERE qr.user_id = #{userId} AND q.subject = #{subject}")
    int sumTotalBySubject(@Param("userId") Long userId, @Param("subject") String subject);

    @Select("SELECT COALESCE(SUM(qr.total), 0) FROM quiz_record qr JOIN quiz q ON q.id = qr.quiz_id " +
            "WHERE qr.user_id = #{userId} AND q.subject = #{subject} AND q.textbook = #{textbook}")
    int sumTotalByScope(@Param("userId") Long userId, @Param("subject") String subject,
                        @Param("textbook") String textbook);

    /** 用户累计得分 */
    @Select("SELECT COALESCE(SUM(score), 0) FROM quiz_record WHERE user_id = #{userId}")
    int sumScore(@Param("userId") Long userId);

    @Select("SELECT COALESCE(SUM(qr.score), 0) FROM quiz_record qr JOIN quiz q ON q.id = qr.quiz_id " +
            "WHERE qr.user_id = #{userId} AND q.subject = #{subject}")
    int sumScoreBySubject(@Param("userId") Long userId, @Param("subject") String subject);

    @Select("SELECT COALESCE(SUM(qr.score), 0) FROM quiz_record qr JOIN quiz q ON q.id = qr.quiz_id " +
            "WHERE qr.user_id = #{userId} AND q.subject = #{subject} AND q.textbook = #{textbook}")
    int sumScoreByScope(@Param("userId") Long userId, @Param("subject") String subject,
                        @Param("textbook") String textbook);

    /** 用户答题次数 */
    @Select("SELECT COUNT(*) FROM quiz_record WHERE user_id = #{userId}")
    int countRecords(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM quiz_record qr JOIN quiz q ON q.id = qr.quiz_id " +
            "WHERE qr.user_id = #{userId} AND q.subject = #{subject}")
    int countRecordsBySubject(@Param("userId") Long userId, @Param("subject") String subject);

    @Select("SELECT COUNT(*) FROM quiz_record qr JOIN quiz q ON q.id = qr.quiz_id " +
            "WHERE qr.user_id = #{userId} AND q.subject = #{subject} AND q.textbook = #{textbook}")
    int countRecordsByScope(@Param("userId") Long userId, @Param("subject") String subject,
                            @Param("textbook") String textbook);

    /** 当前完整教材章节的答题统计，用于当前学习路径评分。 */
    @Select("SELECT COALESCE(SUM(qr.total), 0) FROM quiz_record qr JOIN quiz q ON q.id = qr.quiz_id " +
            "WHERE qr.user_id = #{userId} AND q.chapter_id = #{chapterId}")
    int sumTotalByChapter(@Param("userId") Long userId, @Param("chapterId") Long chapterId);

    @Select("SELECT COALESCE(SUM(qr.score), 0) FROM quiz_record qr JOIN quiz q ON q.id = qr.quiz_id " +
            "WHERE qr.user_id = #{userId} AND q.chapter_id = #{chapterId}")
    int sumScoreByChapter(@Param("userId") Long userId, @Param("chapterId") Long chapterId);

    @Select("SELECT COUNT(*) FROM wrong_question w JOIN quiz_question qq ON qq.id = w.question_id " +
            "JOIN quiz q ON q.id = qq.quiz_id WHERE w.user_id = #{userId} AND q.chapter_id = #{chapterId}")
    int countWrongByChapter(@Param("userId") Long userId, @Param("chapterId") Long chapterId);

    /** 兼容旧测验未写 chapter_id 的历史数据，仅在精确章节统计为空时使用。 */
    @Select("SELECT COALESCE(SUM(qr.total), 0) FROM quiz_record qr JOIN quiz q ON q.id = qr.quiz_id " +
            "WHERE qr.user_id = #{userId} AND q.subject = #{subject} AND q.textbook = #{textbook} " +
            "AND (q.chapter_id = #{chapterId} OR q.topic LIKE CONCAT('%', #{chapterTitle}, '%'))")
    int sumTotalByChapterScopeOrTitle(@Param("userId") Long userId, @Param("subject") String subject,
                                      @Param("textbook") String textbook, @Param("chapterId") Long chapterId,
                                      @Param("chapterTitle") String chapterTitle);

    @Select("SELECT COALESCE(SUM(qr.score), 0) FROM quiz_record qr JOIN quiz q ON q.id = qr.quiz_id " +
            "WHERE qr.user_id = #{userId} AND q.subject = #{subject} AND q.textbook = #{textbook} " +
            "AND (q.chapter_id = #{chapterId} OR q.topic LIKE CONCAT('%', #{chapterTitle}, '%'))")
    int sumScoreByChapterScopeOrTitle(@Param("userId") Long userId, @Param("subject") String subject,
                                      @Param("textbook") String textbook, @Param("chapterId") Long chapterId,
                                      @Param("chapterTitle") String chapterTitle);

    @Select("SELECT COUNT(*) FROM wrong_question w JOIN quiz_question qq ON qq.id = w.question_id " +
            "JOIN quiz q ON q.id = qq.quiz_id WHERE w.user_id = #{userId} AND q.subject = #{subject} " +
            "AND q.textbook = #{textbook} AND (q.chapter_id = #{chapterId} OR q.topic LIKE CONCAT('%', #{chapterTitle}, '%'))")
    int countWrongByChapterScopeOrTitle(@Param("userId") Long userId, @Param("subject") String subject,
                                        @Param("textbook") String textbook, @Param("chapterId") Long chapterId,
                                        @Param("chapterTitle") String chapterTitle);

    /** Current-path scoring: only the latest submission of each bound quiz counts. */
    @Select({"<script>",
            "SELECT COALESCE(SUM(qr.total), 0) FROM quiz_record qr JOIN (",
            "SELECT quiz_id, MAX(id) latest_id FROM quiz_record WHERE user_id = #{userId} AND quiz_id IN",
            "<foreach collection='quizIds' item='quizId' open='(' separator=',' close=')'>#{quizId}</foreach>",
            "GROUP BY quiz_id) latest ON latest.latest_id = qr.id",
            "</script>"})
    int sumLatestTotalByQuizIds(@Param("userId") Long userId, @Param("quizIds") List<Long> quizIds);

    @Select({"<script>",
            "SELECT COALESCE(SUM(qr.score), 0) FROM quiz_record qr JOIN (",
            "SELECT quiz_id, MAX(id) latest_id FROM quiz_record WHERE user_id = #{userId} AND quiz_id IN",
            "<foreach collection='quizIds' item='quizId' open='(' separator=',' close=')'>#{quizId}</foreach>",
            "GROUP BY quiz_id) latest ON latest.latest_id = qr.id",
            "</script>"})
    int sumLatestScoreByQuizIds(@Param("userId") Long userId, @Param("quizIds") List<Long> quizIds);

    @Select({"<script>",
            "SELECT COUNT(DISTINCT w.question_id) FROM wrong_question w JOIN quiz_question qq ON qq.id = w.question_id",
            "WHERE w.user_id = #{userId} AND qq.quiz_id IN",
            "<foreach collection='quizIds' item='quizId' open='(' separator=',' close=')'>#{quizId}</foreach>",
            "</script>"})
    int countWrongByQuizIds(@Param("userId") Long userId, @Param("quizIds") List<Long> quizIds);

    /* ================= wrong_question ================= */

    /** 写入错题 (subject 记录该题所属学科) */
    @Insert("INSERT INTO wrong_question(user_id, question_id, question, right_answer, my_answer, explain_text, topic, subject, textbook) " +
            "VALUES(#{userId}, #{questionId}, #{question}, #{rightAnswer}, #{myAnswer}, #{explainText}, #{topic}, #{subject}, #{textbook})")
    int insertWrong(WrongQuestion wrong);

    /** 查询用户错题本, 按时间倒序 */
    @Select("SELECT * FROM wrong_question WHERE user_id = #{userId} ORDER BY created_at DESC")
    List<WrongQuestion> selectWrongByUserId(@Param("userId") Long userId);

    /** 用户错题数量(用于评估) */
    @Select("SELECT COUNT(*) FROM wrong_question WHERE user_id = #{userId}")
    int countWrong(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM wrong_question WHERE user_id = #{userId} AND subject = #{subject}")
    int countWrongBySubject(@Param("userId") Long userId, @Param("subject") String subject);

    @Select("SELECT COUNT(*) FROM wrong_question WHERE user_id = #{userId} AND subject = #{subject} AND textbook = #{textbook}")
    int countWrongByScope(@Param("userId") Long userId, @Param("subject") String subject,
                          @Param("textbook") String textbook);

    @Select("SELECT * FROM wrong_question WHERE user_id = #{userId} AND subject = #{subject} ORDER BY created_at DESC")
    List<WrongQuestion> selectWrongByUserIdAndSubject(@Param("userId") Long userId, @Param("subject") String subject);

    @Select("SELECT * FROM wrong_question WHERE user_id = #{userId} AND subject = #{subject} AND textbook = #{textbook} ORDER BY created_at DESC")
    List<WrongQuestion> selectWrongByUserIdAndScope(@Param("userId") Long userId, @Param("subject") String subject,
                                                    @Param("textbook") String textbook);
}
