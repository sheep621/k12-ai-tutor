package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.Conversation;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 对话会话表 Mapper
 */
@Mapper
public interface ConversationMapper {

    /** 新建会话, 回填自增ID */
    @Insert("INSERT INTO conversation(user_id, title) VALUES(#{userId}, #{title})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Conversation conversation);

    /** 按ID查询 */
    @Select("SELECT * FROM conversation WHERE id = #{id}")
    Conversation selectById(@Param("id") Long id);

    /** 查询用户全部会话, 按更新时间倒序 */
    @Select("SELECT * FROM conversation WHERE user_id = #{userId} ORDER BY updated_at DESC")
    List<Conversation> selectByUserId(@Param("userId") Long userId);

    /** 刷新会话更新时间(发消息时触发) */
    @Update("UPDATE conversation SET updated_at = NOW() WHERE id = #{id}")
    int touch(@Param("id") Long id);
}
