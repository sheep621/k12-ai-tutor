package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 语音语义清洗 DTO 集合: POST /api/voice/clean
 * 将口语化原始文本清洗为规范提问, 并抽取学习意图
 */
public class VoiceDTOs {

    /** 文本朗读请求；语速、音调和音量沿用当前前端调用参数。 */
    @Data
    public static class TtsReq {
        private String text;
        /** 1 小学低年级，2 小学高年级，3 初中，4 高中。 */
        private Integer stage;
        private Double rate;
        private Double pitch;
        private Double volume;
        /** profile_onboarding 表示引导页固定文案，后端会持久化音频缓存。 */
        private String scene;
    }

    /**
     * 清洗请求
     */
    @Data
    public static class VoiceCleanReq {
        /** 用户ID */
        private Long userId;
        /** 语音识别原始文本 */
        private String rawText;
        /** 使用场景：chat 或 profile_onboarding。 */
        private String scene;
        /** 当前画像问题，帮助智能体保持回答语义。 */
        private String question;
    }

    /**
     * 清洗结果: 规范文本 + 意图 + 提示词提示
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VoiceCleanResp {
        /** 清洗后的规范提问 */
        private String cleanText;
        /** 学习意图 */
        private IntentDTO intent;
        /** 供下游智能体使用的提示词提示 */
        private String promptHint;
        /** 语音清洗智能体调用或本地规则降级来源。 */
        private GenerationDTOs.GenerationMeta generation;

        public VoiceCleanResp(String cleanText, IntentDTO intent, String promptHint) {
            this(cleanText, intent, promptHint, null);
        }
    }

    /**
     * 学习意图结构
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IntentDTO {
        /** 学科 */
        private String subject;
        /** 年级 */
        private String grade;
        /** 知识点 */
        private String knowledgePoint;
        /** 问题类型 */
        private String questionType;
        /** 情绪 */
        private String emotion;
        /** 需求列表 */
        private List<String> needs;
    }
}
