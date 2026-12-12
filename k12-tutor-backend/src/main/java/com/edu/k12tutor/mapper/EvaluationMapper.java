package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.EvaluationRecord;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 学习效果评估记录表 Mapper
 */
@Mapper
public interface EvaluationMapper {

    /** 写入评估记录, 回填自增ID */
    @Insert("INSERT INTO evaluation_record(user_id, subject, textbook, report, suggestions) " +
            "VALUES(#{userId}, #{subject}, #{textbook}, #{report}, #{suggestions})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(EvaluationRecord record);

    /** 查询用户历史评估记录, 按时间倒序 */
    @Select("SELECT * FROM evaluation_record WHERE user_id = #{userId} ORDER BY created_at DESC")
    List<EvaluationRecord> selectByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM evaluation_record WHERE user_id = #{userId} AND subject = #{subject} ORDER BY created_at DESC")
    List<EvaluationRecord> selectByUserIdAndSubject(@Param("userId") Long userId, @Param("subject") String subject);
}
