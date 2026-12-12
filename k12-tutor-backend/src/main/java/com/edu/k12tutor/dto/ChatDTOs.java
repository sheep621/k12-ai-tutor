package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 对话相关 DTO 集合
 * 包含: 建会话请求 / 发消息请求 / 主动引导请求 / 聊天回复(含建议与快捷动作)
 */
public class ChatDTOs {

    /**
     * 新建会话请求: POST /api/chat/conversation
     */
    @Data
    public static class ConversationCreateReq {
        /** 用户ID */
        private Long userId;
        /** 会话标题 */
        private String title;
    }

    /**
     * 发送消息请求: POST /api/chat/send
     */
    @Data
    public static class ChatSendReq {
        /** 用户ID */
        private Long userId;
        /** 会话ID */
        private Long conversationId;
        /** 消息内容 */
        private String content;
        /** 输入方式: text/voice/image */
        private String inputType;
        /** 当前学科上下文(可选, 缺省 信息科技) */
        private String subject;
    }

    /**
     * 主动引导请求: POST /api/chat/proactive
     */
    @Data
    public static class ProactiveReq {
        /** 用户ID */
        private Long userId;
        /** 章节ID(知识库章节) */
        private Long chapterId;
    }

    /**
     * 聊天回复: send/proactive 共用返回结构
     * reply 正文 + suggestions 建议追问 + actions 快捷按钮
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChatReplyDTO {
        /** 助手回复正文 */
        private String reply;
        /** 建议追问列表 */
        private List<String> suggestions;
        /** 快捷动作按钮 */
        private List<ActionDTO> actions;
        /** 智能体调用或本地降级的可追踪来源。 */
        private GenerationDTOs.GenerationMeta generation;

        public ChatReplyDTO(String reply, List<String> suggestions, List<ActionDTO> actions) {
            this(reply, suggestions, actions, null);
        }
    }

    /**
     * 快捷动作: type ∈ storybook|animation|quiz|code|doc
     * 前端渲染成快捷按钮, 点击后跳对应生成功能
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActionDTO {
        /** 动作类型 */
        private String type;
        /** 按钮文案 */
        private String label;
        /** 关联主题 */
        private String topic;
    }

    /**
     * 消息列表项: GET /api/chat/messages
     */
    @Data
    public static class MessageDTO {
        /** 消息ID */
        private Long messageId;
        /** 角色 user/assistant */
        private String role;
        /** 内容 */
        private String content;
        /** 内容类型 text/storybook/animation/quiz */
        private String contentType;
        /** 创建时间 */
        private String createdAt;
        /** 历史消息可识别的生成来源。 */
        private GenerationDTOs.GenerationMeta generation;
    }

    /**
     * 会话列表项: GET /api/chat/conversations
     */
    @Data
    public static class ConversationDTO {
        /** 会话ID */
        private Long conversationId;
        /** 标题 */
        private String title;
        /** 更新时间 */
        private String updatedAt;
    }
}
