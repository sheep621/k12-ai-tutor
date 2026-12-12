package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.StudyRecord;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 学习时长记录表 Mapper
 * summary 相关统计: 总时长/今日时长/近90日按天/按模块聚合
 */
@Mapper
public interface StudyRecordMapper {

    /** 写入一条学习时长记录 */
    @Insert("INSERT INTO study_record(user_id, module, subject, textbook, seconds, study_date) " +
            "VALUES(#{userId}, #{module}, #{subject}, #{textbook}, #{seconds}, #{studyDate})")
    int insert(StudyRecord record);

    /** 用户总学习秒数 */
    @Select("SELECT COALESCE(SUM(seconds), 0) FROM study_record WHERE user_id = #{userId}")
    long sumTotalSeconds(@Param("userId") Long userId);

    @Select("SELECT COALESCE(SUM(seconds), 0) FROM study_record WHERE user_id = #{userId} AND subject = #{subject}")
    long sumTotalSecondsBySubject(@Param("userId") Long userId, @Param("subject") String subject);

    @Select("SELECT COALESCE(SUM(seconds), 0) FROM study_record WHERE user_id = #{userId} AND subject = #{subject} AND textbook = #{textbook}")
    long sumTotalSecondsByScope(@Param("userId") Long userId, @Param("subject") String subject,
                                @Param("textbook") String textbook);

    /** 用户今日学习秒数 */
    @Select("SELECT COALESCE(SUM(seconds), 0) FROM study_record " +
            "WHERE user_id = #{userId} AND study_date = CURDATE()")
    long sumTodaySeconds(@Param("userId") Long userId);

    @Select("SELECT COALESCE(SUM(seconds), 0) FROM study_record " +
            "WHERE user_id = #{userId} AND subject = #{subject} AND study_date = CURDATE()")
    long sumTodaySecondsBySubject(@Param("userId") Long userId, @Param("subject") String subject);

    @Select("SELECT COALESCE(SUM(seconds), 0) FROM study_record WHERE user_id = #{userId} AND subject = #{subject} AND textbook = #{textbook} AND study_date = CURDATE()")
    long sumTodaySecondsByScope(@Param("userId") Long userId, @Param("subject") String subject,
                                @Param("textbook") String textbook);

    /** 近90日每日学习秒数: [{date, seconds}] */
    @Select("SELECT DATE_FORMAT(study_date, '%Y-%m-%d') AS date, SUM(seconds) AS seconds " +
            "FROM study_record WHERE user_id = #{userId} " +
            "AND study_date >= DATE_SUB(CURDATE(), INTERVAL 89 DAY) " +
            "GROUP BY study_date ORDER BY study_date ASC")
    List<Map<String, Object>> sumDaily(@Param("userId") Long userId);

    @Select("SELECT DATE_FORMAT(study_date, '%Y-%m-%d') AS date, SUM(seconds) AS seconds " +
            "FROM study_record WHERE user_id = #{userId} AND subject = #{subject} " +
            "AND study_date >= DATE_SUB(CURDATE(), INTERVAL 89 DAY) " +
            "GROUP BY study_date ORDER BY study_date ASC")
    List<Map<String, Object>> sumDailyBySubject(@Param("userId") Long userId, @Param("subject") String subject);

    @Select("SELECT DATE_FORMAT(study_date, '%Y-%m-%d') AS date, SUM(seconds) AS seconds FROM study_record " +
            "WHERE user_id = #{userId} AND subject = #{subject} AND textbook = #{textbook} " +
            "AND study_date >= DATE_SUB(CURDATE(), INTERVAL 89 DAY) GROUP BY study_date ORDER BY study_date ASC")
    List<Map<String, Object>> sumDailyByScope(@Param("userId") Long userId, @Param("subject") String subject,
                                              @Param("textbook") String textbook);

    /** 按模块聚合学习秒数: [{module, seconds}] */
    @Select("SELECT module, SUM(seconds) AS seconds FROM study_record " +
            "WHERE user_id = #{userId} GROUP BY module ORDER BY seconds DESC")
    List<Map<String, Object>> sumByModule(@Param("userId") Long userId);

    @Select("SELECT module, SUM(seconds) AS seconds FROM study_record " +
            "WHERE user_id = #{userId} AND subject = #{subject} GROUP BY module ORDER BY seconds DESC")
    List<Map<String, Object>> sumByModuleBySubject(@Param("userId") Long userId, @Param("subject") String subject);

    @Select("SELECT module, SUM(seconds) AS seconds FROM study_record WHERE user_id = #{userId} " +
            "AND subject = #{subject} AND textbook = #{textbook} GROUP BY module ORDER BY seconds DESC")
    List<Map<String, Object>> sumByModuleByScope(@Param("userId") Long userId, @Param("subject") String subject,
                                                 @Param("textbook") String textbook);
}
