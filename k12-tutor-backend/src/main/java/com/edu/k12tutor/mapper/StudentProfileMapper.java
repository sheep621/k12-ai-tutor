package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.StudentProfile;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 学生画像表 Mapper (user_id 唯一, 采用 查-有则更新/无则插入 策略)
 */
@Mapper
public interface StudentProfileMapper {

    /** 按用户ID查询画像 */
    @Select("SELECT * FROM student_profile WHERE user_id = #{userId}")
    StudentProfile selectByUserId(@Param("userId") Long userId);

    @Select("SELECT * FROM student_profile WHERE user_id = #{userId} AND stage = #{stage} " +
            "AND subject = #{subject} AND textbook = #{textbook}")
    StudentProfile selectByScope(@Param("userId") Long userId, @Param("stage") Integer stage,
                                 @Param("subject") String subject, @Param("textbook") String textbook);

    /** 新增画像 */
    @Insert("INSERT INTO student_profile(user_id, stage, subject, textbook, dimensions, summary, interests) " +
            "VALUES(#{userId}, #{stage}, #{subject}, #{textbook}, #{dimensions}, #{summary}, #{interests})")
    int insert(StudentProfile profile);

    /** 按用户ID更新画像 */
    @Update("UPDATE student_profile SET dimensions = #{dimensions}, summary = #{summary}, " +
            "interests = #{interests}, updated_at = NOW() WHERE user_id = #{userId}")
    int updateByUserId(StudentProfile profile);

    @Update("UPDATE student_profile SET dimensions = #{dimensions}, summary = #{summary}, interests = #{interests}, " +
            "updated_at = NOW() WHERE user_id = #{userId} AND stage = #{stage} AND subject = #{subject} AND textbook = #{textbook}")
    int updateByScope(StudentProfile profile);
}
