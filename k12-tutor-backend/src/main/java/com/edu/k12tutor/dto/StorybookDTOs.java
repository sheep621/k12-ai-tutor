package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.List;

/**
 * 绘本生成 DTO 集合: POST /api/storybook/generate
 */
public class StorybookDTOs {

    /**
     * 绘本生成请求
     */
    @Data
    public static class StorybookGenerateReq {
        /** 用户ID */
        private Long userId;
        /** 主题 */
        private String topic;
        /** 学段 */
        private Integer stage;
        /** 学科(可选, 缺省 信息科技) */
        private String subject;
    }

    /**
     * 绘本响应: 标题 + 分页内容
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StorybookDTO {
        /** 落库后的资源ID */
        private Long resourceId;
        /** 绘本标题 */
        private String title;
        /** 绘本分页 */
        private List<PageDTO> pages;
        /** 智能体调用或本地降级来源。 */
        private GenerationDTOs.GenerationMeta generation;

        public StorybookDTO(Long resourceId, String title, List<PageDTO> pages) {
            this(resourceId, title, pages, null);
        }
    }

    /**
     * 绘本单页: 文本、场景、插画地址和排版信息。
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PageDTO {
        /** 页码 */
        private Integer pageNo;
        /** 页面文本 */
        private String text;
        /** 与正文分开渲染的拼音；低年级绘本使用。 */
        private String pinyin;
        /** 大表情(画面主体) */
        private String emoji;
        /** 场景描述 */
        private String sceneDesc;
        /** 背景色(如 #FFF3E0) */
        private String bgColor;
        /** AI 插画远程地址；未配置插画服务时为空。 */
        private String imageUrl;
        /** 该页插画的可复用提示词。 */
        private String illustrationPrompt;
        /** 阅读器排版：template/textPosition/textAlign/textPanel。 */
        private Map<String, String> layout;

        /**
         * 保留旧的五字段构造方式，兼容本地降级绘本和既有调用。
         */
        public PageDTO(Integer pageNo, String text, String emoji, String sceneDesc, String bgColor) {
            this(pageNo, text, "", emoji, sceneDesc, bgColor, "", "", Map.of());
        }
    }
}
