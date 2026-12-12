package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对话消息实体, 对应表 message
 * role: user/assistant; contentType: text/storybook/animation/quiz
 */
@Data
public class Message {

    /** 消息ID */
    private Long id;

    /** 所属会话ID */
    private Long conversationId;

    /** 角色: user 用户 / assistant 智能体 */
    private String role;

    /** 消息内容(文本或JSON) */
    private String content;

    /** 内容类型: text/storybook/animation/quiz */
    private String contentType;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
