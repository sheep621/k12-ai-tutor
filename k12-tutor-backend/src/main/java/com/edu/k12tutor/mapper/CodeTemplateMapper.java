package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.CodeTemplate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 编程模板表 Mapper
 */
@Mapper
public interface CodeTemplateMapper {

    /**
     * 按学段/主题/学科条件查询模板; stage/topic/subject 传 null/空 表示不过滤
     */
    @Select("<script>" +
            "SELECT * FROM code_template WHERE 1=1" +
            "<if test='stage != null'> AND stage = #{stage}</if>" +
            "<if test='topic != null and topic != \"\"'> AND topic LIKE CONCAT('%', #{topic}, '%')</if>" +
            "<if test='subject != null and subject != \"\"'> AND subject = #{subject}</if>" +
            " ORDER BY id ASC" +
            "</script>")
    List<CodeTemplate> selectList(@Param("stage") Integer stage,
                                  @Param("topic") String topic,
                                  @Param("subject") String subject);
}
