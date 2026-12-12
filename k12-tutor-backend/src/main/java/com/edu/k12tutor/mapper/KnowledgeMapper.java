package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.KnowledgeChapter;
import com.edu.k12tutor.entity.KnowledgePoint;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 知识库 Mapper (knowledge_chapter / knowledge_point)
 */
@Mapper
public interface KnowledgeMapper {

    /** 按学段查询章节, 可选按学科(subject)过滤, 按顺序号排序 */
    @Select("<script>" +
            "SELECT * FROM knowledge_chapter WHERE stage = #{stage} AND textbook IS NOT NULL" +
            "<if test='subject != null and subject != \"\"'> AND subject = #{subject}</if>" +
            " ORDER BY seq ASC" +
            "</script>")
    List<KnowledgeChapter> selectChaptersByStage(@Param("stage") Integer stage,
                                                 @Param("subject") String subject);

    /** Selects chapters from the exact textbook/grade/term/unit scope. */
    @Select("<script>SELECT * FROM knowledge_chapter WHERE stage = #{stage} AND subject = #{subject} " +
            "AND textbook = #{textbook} " +
            "<if test='gradeNo != null'> AND grade_no = #{gradeNo}</if>" +
            "<if test='termName != null and termName != \"\"'> AND term_name = #{termName}</if>" +
            "<if test='unitNo != null'> AND unit_no = #{unitNo}</if>" +
            " ORDER BY seq ASC</script>")
    List<KnowledgeChapter> selectChaptersByCurriculum(@Param("stage") Integer stage,
                                                       @Param("subject") String subject,
                                                       @Param("textbook") String textbook,
                                                       @Param("gradeNo") Integer gradeNo,
                                                       @Param("termName") String termName,
                                                       @Param("unitNo") Integer unitNo);

    /** Returns generic subject chapters when an exact textbook scope is not imported yet. */
    @Select("SELECT * FROM knowledge_chapter WHERE stage = #{stage} AND subject = #{subject} " +
            "AND (textbook IS NULL OR textbook = '') ORDER BY seq ASC, id ASC")
    List<KnowledgeChapter> selectGenericChapters(@Param("stage") Integer stage,
                                                  @Param("subject") String subject);

    /** Finds a chapter explicitly mentioned in the student's textbook answer. */
    @Select("SELECT * FROM knowledge_chapter WHERE stage = #{stage} AND subject = #{subject} " +
            "AND #{answer} LIKE CONCAT('%', title, '%') ORDER BY seq ASC, id ASC LIMIT 1")
    KnowledgeChapter selectChapterMentionedInAnswer(@Param("stage") Integer stage,
                                                     @Param("subject") String subject,
                                                     @Param("answer") String answer);

    @Select("SELECT * FROM knowledge_chapter WHERE stage = #{stage} AND subject = #{subject} " +
            "AND textbook = #{textbook} AND #{answer} LIKE CONCAT('%', title, '%') " +
            "ORDER BY seq ASC, id ASC LIMIT 1")
    KnowledgeChapter selectChapterMentionedInTextbook(@Param("stage") Integer stage,
                                                       @Param("subject") String subject,
                                                       @Param("textbook") String textbook,
                                                       @Param("answer") String answer);

    /** 按章节ID查询知识点 */
    @Select("SELECT * FROM knowledge_point WHERE chapter_id = #{chapterId} ORDER BY id ASC")
    List<KnowledgePoint> selectPointsByChapterId(@Param("chapterId") Long chapterId);

    /** 按ID查询章节 */
    @Select("SELECT * FROM knowledge_chapter WHERE id = #{id}")
    KnowledgeChapter selectChapterById(@Param("id") Long id);
}
