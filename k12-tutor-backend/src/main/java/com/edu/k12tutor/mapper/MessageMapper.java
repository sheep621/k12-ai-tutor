package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.Message;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 对话消息表 Mapper
 */
@Mapper
public interface MessageMapper {

    /** 写入一条消息(用户或助手) */
    @Insert("INSERT INTO message(conversation_id, role, content, content_type) " +
            "VALUES(#{conversationId}, #{role}, #{content}, #{contentType})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Message message);

    /** 查询会话全部消息, 按时间正序 */
    @Select("SELECT * FROM message WHERE conversation_id = #{conversationId} ORDER BY id ASC")
    List<Message> selectByConversationId(@Param("conversationId") Long conversationId);

    /** 查询会话最近 N 条消息(倒序取再由调用方反转), 用于组装智能体上下文 */
    @Select("SELECT * FROM message WHERE conversation_id = #{conversationId} " +
            "ORDER BY id DESC LIMIT #{limit}")
    List<Message> selectRecent(@Param("conversationId") Long conversationId, @Param("limit") int limit);
}
