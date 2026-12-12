package com.edu.k12tutor.mapper;

import com.edu.k12tutor.dto.PointsRankingDTOs.UserRow;
import com.edu.k12tutor.entity.User;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 用户表 Mapper (表名 `user` 为保留字, SQL 中用反引号包裹)
 */
@Mapper
public interface UserMapper {

    /** 新增用户, 回填自增ID */
    @Insert("INSERT INTO `user`(username, password, nickname, stage, grade, textbook) " +
            "VALUES(#{username}, #{password}, #{nickname}, #{stage}, #{grade}, #{textbook})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    /** 按ID查询 */
    @Select("SELECT * FROM `user` WHERE id = #{id}")
    User selectById(@Param("id") Long id);

    /** 按用户名查询(登录/重名校验) */
    @Select("SELECT * FROM `user` WHERE username = #{username}")
    User selectByUsername(@Param("username") String username);

    /** 按积分降序生成稳定排名；同分时按用户ID升序。 */
    @Select("SELECT u.id AS userId, u.username, u.nickname, COALESCE(u.points, 0) AS points, " +
            "(SELECT COUNT(*) + 1 FROM `user` higher " +
            " WHERE COALESCE(higher.points, 0) > COALESCE(u.points, 0) " +
            " OR (COALESCE(higher.points, 0) = COALESCE(u.points, 0) AND higher.id < u.id)) AS `rank` " +
            "FROM `user` u ORDER BY COALESCE(u.points, 0) DESC, u.id ASC")
    List<UserRow> selectPointsRanking();

    /** 按登录名检索可添加的积分排名用户。 */
    @Select("SELECT u.id AS userId, u.username, u.nickname, COALESCE(u.points, 0) AS points, " +
            "(SELECT COUNT(*) + 1 FROM `user` higher " +
            " WHERE COALESCE(higher.points, 0) > COALESCE(u.points, 0) " +
            " OR (COALESCE(higher.points, 0) = COALESCE(u.points, 0) AND higher.id < u.id)) AS `rank` " +
            "FROM `user` u WHERE u.username LIKE CONCAT('%', #{keyword}, '%') " +
            "ORDER BY COALESCE(u.points, 0) DESC, u.id ASC LIMIT 20")
    List<UserRow> searchPointsUsers(@Param("keyword") String keyword);

    /** 更新学段 */
    @Update("UPDATE `user` SET stage = #{stage}, grade = #{grade} WHERE id = #{userId}")
    int updateStage(@Param("userId") Long userId, @Param("stage") Integer stage,
                    @Param("grade") Integer grade);

    /** 按年级更新用户，学段由服务层统一换算。 */
    @Update("UPDATE `user` SET stage = #{stage}, grade = #{grade} WHERE id = #{userId}")
    int updateGrade(@Param("userId") Long userId, @Param("stage") Integer stage,
                    @Param("grade") Integer grade);

    /** 更新个人基础资料。 */
    @Update("UPDATE `user` SET stage = #{stage}, grade = #{grade}, textbook = #{textbook} WHERE id = #{userId}")
    int updateProfile(@Param("userId") Long userId, @Param("stage") Integer stage,
                      @Param("grade") Integer grade, @Param("textbook") String textbook);

    /** 加积分并按 points/100+1 重算等级(游戏化) */
    @Update("UPDATE `user` SET points = points + #{gained}, " +
            "level = FLOOR((points) / 100) + 1 WHERE id = #{userId}")
    int addPoints(@Param("userId") Long userId, @Param("gained") Integer gained);
}
