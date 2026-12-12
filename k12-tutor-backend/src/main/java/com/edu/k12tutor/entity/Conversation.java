package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对话会话实体, 对应表 conversation
 * 一个用户可有多个会话, 每个会话下挂多条 message
 */
@Data
public class Conversation {

    /** 会话ID */
    private Long id;

    /** 所属用户ID */
    private Long userId;

    /** 会话标题 */
    private String title;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最近更新时间(发消息时自动刷新) */
    private LocalDateTime updatedAt;
}
