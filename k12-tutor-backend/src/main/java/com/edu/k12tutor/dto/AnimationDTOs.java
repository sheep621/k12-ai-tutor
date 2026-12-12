package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 动画讲解 DTO 集合: POST /api/animation/generate
 * builtinKey: bubble_sort|neural_network|none
 * 前端对内置 key 有交互动画组件, none 时用 steps 逐步播放
 */
public class AnimationDTOs {

    /**
     * 动画生成请求
     */
    @Data
    public static class AnimationGenerateReq {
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
     * 动画响应: 概念 + 内置动画键 + 步骤脚本
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AnimationDTO {
        /** 落库后的资源ID */
        private Long resourceId;
        /** 标题 */
        private String title;
        /** 讲解概念 */
        private String concept;
        /** 内置动画键 bubble_sort/neural_network/none */
        private String builtinKey;
        /** 分步讲解脚本 */
        private List<StepDTO> steps;
        /** 后端本地保存后的可播放 MP4 URL */
        private String mediaUrl;
        /** 动画时长（秒） */
        private Double durationSeconds;
        /** 程序化渲染器类型 */
        private String renderEngine;
        /** MP4 是否包含旁白音轨 */
        private Boolean hasAudio;
        /** binary_search/bubble_sort/neural_network/generic */
        private String animationKind;
        /** 智能体调用或本地降级来源。 */
        private GenerationDTOs.GenerationMeta generation;
    }

    /**
     * 动画单步: 旁白 + 画面
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StepDTO {
        /** 步骤号 */
        private Integer stepNo;
        /** 旁白文本 */
        private String narration;
        /** 画面描述 */
        private String visual;
    }
}
