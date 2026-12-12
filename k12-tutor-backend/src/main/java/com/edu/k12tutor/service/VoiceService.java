package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.VoiceCleanAgentClient;
import com.edu.k12tutor.dto.VoiceDTOs.IntentDTO;
import com.edu.k12tutor.dto.VoiceDTOs.VoiceCleanResp;
import com.edu.k12tutor.entity.User;
import com.edu.k12tutor.mapper.UserMapper;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * ============================================================
 * 语音语义清洗服务
 * ------------------------------------------------------------
 * 职责: 将语音识别的口语化原始文本清洗为规范提问, 并抽取
 *       学习意图(学科/年级/知识点/问题类型/情绪/需求)。
 * 策略: 先调 5009 语音清洗智能体, 失败降级为本地规则清洗
 *       (去语气词 + 简单关键词意图识别), 保证演示可用。
 * ============================================================
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VoiceService {

    private final VoiceCleanAgentClient voiceAgent;
    private final UserMapper userMapper;

    /**
     * 清洗语音原始文本
     */
    public VoiceCleanResp clean(Long userId, String rawText) {
        return clean(userId, rawText, "chat", null);
    }

    public VoiceCleanResp clean(Long userId, String rawText, String scene, String question) {
        User user = userMapper.selectById(userId);
        int stage = user == null || user.getStage() == null ? 3 : user.getStage();

        // 1. 先试智能体
        JsonNode resp = voiceAgent.clean(rawText, stage, scene, question);
        if (resp != null && resp.get("clean_text") != null
                && !GenerationProvenance.isDegraded(voiceAgent)) {
            VoiceCleanResp result = parseAgentResp(resp);
            result.setGeneration(GenerationProvenance.agent(voiceAgent, "语音清洗智能体"));
            return result;
        }
        // 2. 降级: 本地规则清洗
        VoiceCleanResp result = resp != null && resp.get("clean_text") != null
                ? parseAgentResp(resp) : localClean(rawText, stage);
        result.setGeneration(GenerationProvenance.fallback(voiceAgent, "语音清洗智能体", "语音清洗智能体未返回可用结果"));
        return result;
    }

    /**
     * 解析智能体返回(snake_case 字段)
     */
    private VoiceCleanResp parseAgentResp(JsonNode resp) {
        VoiceCleanResp result = new VoiceCleanResp();
        result.setCleanText(resp.path("clean_text").asText(""));
        result.setPromptHint(resp.path("prompt_hint").asText(""));
        JsonNode intentNode = resp.path("intent");
        IntentDTO intent = new IntentDTO();
        intent.setSubject(intentNode.path("subject").asText("信息科技"));
        intent.setGrade(intentNode.path("grade").asText(""));
        intent.setKnowledgePoint(intentNode.path("knowledgePoint").asText(
                intentNode.path("knowledge_point").asText("")));
        intent.setQuestionType(intentNode.path("questionType").asText(
                intentNode.path("question_type").asText("")));
        intent.setEmotion(intentNode.path("emotion").asText("平静"));
        List<String> needs = new ArrayList<>();
        if (intentNode.path("needs").isArray()) {
            intentNode.path("needs").forEach(n -> needs.add(n.asText()));
        }
        intent.setNeeds(needs);
        result.setIntent(intent);
        return result;
    }

    /**
     * 本地规则清洗: 去除常见口语语气词, 关键词匹配识别意图
     */
    private VoiceCleanResp localClean(String rawText, int stage) {
        String text = rawText == null ? "" : rawText;
        // 去除常见语气词与口头禅
        String clean = text.replaceAll("(嗯+|啊+|呃+|那个|就是说|然后呢|你知道吧|对吧|哎)", "").trim();
        if (clean.isEmpty()) {
            clean = text.trim();
        }

        // 简单关键词意图识别
        String knowledgePoint = "";
        if (text.contains("排序")) {
            knowledgePoint = "排序算法";
        } else if (text.contains("神经网络") || text.contains("深度学习")) {
            knowledgePoint = "神经网络";
        } else if (text.contains("语音")) {
            knowledgePoint = "语音识别";
        } else if (text.contains("图像") || text.contains("人脸")) {
            knowledgePoint = "图像识别";
        } else if (text.contains("编程") || text.contains("python") || text.contains("Python")) {
            knowledgePoint = "Python编程";
        } else if (text.contains("机器学习")) {
            knowledgePoint = "机器学习";
        } else {
            knowledgePoint = "人工智能基础";
        }

        String questionType = text.contains("为什么") ? "原理探究"
                : text.contains("怎么") || text.contains("如何") ? "方法求助"
                : text.contains("是什么") ? "概念询问" : "一般提问";

        String emotion = text.contains("不懂") || text.contains("难") ? "困惑"
                : text.contains("有意思") || text.contains("好玩") ? "兴奋" : "平静";

        String gradeDesc = switch (stage) {
            case 1 -> "小学低年级";
            case 2 -> "小学高年级";
            case 3 -> "初中";
            default -> "高中";
        };

        IntentDTO intent = new IntentDTO("信息科技", gradeDesc, knowledgePoint,
                questionType, emotion, List.of("讲解知识点", "给出示例"));

        String promptHint = "学生为" + gradeDesc + "学段, 询问关于[" + knowledgePoint + "]的"
                + questionType + ", 情绪" + emotion + ", 请按该学段风格作答。";

        return new VoiceCleanResp(clean, intent, promptHint);
    }
}
