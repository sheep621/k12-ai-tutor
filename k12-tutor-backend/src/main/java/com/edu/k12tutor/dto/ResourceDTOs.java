package com.edu.k12tutor.dto;

import lombok.Data;

/**
 * 多模态资源 DTO 集合 (list/generate/upload/detail)
 */
public class ResourceDTOs {

    /**
     * 资源生成请求: POST /api/resource/generate
     * type: doc/ppt/video
     */
    @Data
    public static class ResourceGenerateReq {
        /** 用户ID */
        private Long userId;
        /** 学段 */
        private Integer stage;
        private String textbook;
        private Long chapterId;
        /** 学科(可选, 缺省 信息科技) */
        private String subject;
        /** 主题 */
        private String topic;
        /** 资源类型 doc/ppt/video */
        private String type;
        /** 编程资源模式：practice=学生完成核心代码，demo=完整可运行演示。 */
        private String codeMode;
        /** 编程题必须完成的路径节点要求。 */
        private String codeRequirement;
        /** 当前编程题所属的完整章节和路径节点上下文。 */
        private String chapterTitle;
        private Long pathNodeId;
        private String pathNodeTitle;
    }

    /**
     * 资源列表项 / 详情响应
     * content: doc 为 markdown, ppt/video/storybook/animation 为 JSON 字符串
     */
    @Data
    public static class ResourceDTO {
        /** 资源ID */
        private Long resourceId;
        /** 标题 */
        private String title;
        /** 类型 */
        private String type;
        /** 主题 */
        private String topic;
        /** 学科 */
        private String subject;
        /** 学段 */
        private Integer stage;
        private String textbook;
        private Long chapterId;
        /** 来源 generated/uploaded/builtin */
        private String source;
        /** 生成内容 */
        private String content;
        /** 上传文件地址 */
        private String url;
        /** 封面表情 */
        private String coverEmoji;
        /** 创建时间 */
        private String createdAt;
        /** 智能体调用、上传或本地降级来源。 */
        private GenerationDTOs.GenerationMeta generation;
    }
}
