package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.AnimationAgentClient;
import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.AnimationDTOs.AnimationDTO;
import com.edu.k12tutor.dto.AnimationDTOs.StepDTO;
import com.edu.k12tutor.entity.Resource;
import com.edu.k12tutor.mapper.ResourceMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * ============================================================
 * 动画讲解服务
 * ------------------------------------------------------------
 * 职责: 调 5007 动画脚本智能体生成分步讲解脚本, 失败降级为
 *       按学段风格的本地 mock 脚本; 结果落 resource 表
 *       (type=animation)。
 * builtinKey 约定: 主题命中 冒泡排序/神经网络 时返回对应内置
 *       交互动画键, 否则 none(前端用 steps 逐步播放)。
 * ============================================================
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnimationService {

    private final AnimationAgentClient animationAgent;
    private final ResourceMapper resourceMapper;
    private final ContentSafetyService contentSafetyService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${file.upload-dir}")
    private String uploadDir;

    @Value("${file.url-prefix}")
    private String urlPrefix;

    /**
     * 生成动画脚本: 先调智能体, 失败降级 mock, 并落库
     */
    public AnimationDTO generate(Long userId, String topic, Integer stage, String subject) {
        return generate(userId, topic, stage, subject, null, null);
    }

    /** 按教材和章节范围生成动画，供学习工作流进行严格课程隔离。 */
    public AnimationDTO generate(Long userId, String topic, Integer stage, String subject,
                                 String textbook, Long chapterId) {
        int st = stage == null ? 3 : stage;
        // 学科缺省"信息科技", 兼容旧调用
        String sub = subject == null || subject.isBlank() ? "信息科技" : subject;
        String tp = topic == null || topic.isBlank() ? sub + "基础概念" : topic;

        AnimationDTO anim;
        boolean degraded = false;
        try {
            JsonNode agentResult = st == 4
                    ? animationAgent.generateRequired(tp, st, sub)
                    : animationAgent.generate(tp, st, sub);
            anim = parseAgent(agentResult);
            if (anim == null) throw new IllegalStateException("动画智能体没有返回有效分镜");
            degraded = GenerationProvenance.isDegraded(animationAgent);
            if (degraded && st == 4) {
                throw new IllegalStateException("动画智能体返回的是本地降级内容");
            }
            String remoteUrl = agentResult.path("downloadUrl").asText(agentResult.path("mediaUrl").asText(""));
            if (!remoteUrl.isBlank()) {
                anim.setMediaUrl(saveMedia(animationAgent.downloadRequired(remoteUrl), tp));
            }
            if (st == 4 && (anim.getMediaUrl() == null || anim.getMediaUrl().isBlank())) {
                throw new IllegalStateException("动画智能体没有生成可播放的 MP4");
            }
        } catch (Exception e) {
            if (st == 4) {
                throw new BizException(502, "真实教学动画生成失败：" + e.getMessage());
            }
            log.warn("动画 MP4 生成失败，保留分镜降级内容: {}", e.getMessage());
            degraded = true;
            anim = mockAnimation(tp, st, sub);
        }
        anim.setGeneration(degraded
                ? GenerationProvenance.fallback(animationAgent, "教学动画生成智能体", "动画或分镜结果不可用")
                : GenerationProvenance.agent(animationAgent, "教学动画生成智能体"));

        // MP4 已保存到本地静态资源目录后再落库。
        try {
            Resource resource = new Resource();
            resource.setUserId(userId);
            resource.setTitle(anim.getTitle());
            resource.setType("animation");
            resource.setTopic(tp);
            resource.setSubject(sub);
            resource.setStage(st);
            resource.setTextbook(textbook);
            resource.setChapterId(chapterId);
            resource.setSource(degraded ? "local-fallback" : "agent-generated");
            resource.setContent(objectMapper.writeValueAsString(anim));
            resource.setUrl(anim.getMediaUrl() == null ? "" : anim.getMediaUrl());
            resource.setCoverEmoji("🎬");
            contentSafetyService.requirePublishable(userId, "ANIMATION", "RESOURCE", null,
                    resource.getTitle() + "\n" + resource.getContent(), "K12 animation storyboard and narration");
            resourceMapper.insert(resource);
            anim.setResourceId(resource.getId());
        } catch (Exception e) {
            log.warn("动画脚本落库失败(不影响返回): {}", e.getMessage());
        }
        return anim;
    }

    private String saveMedia(byte[] bytes, String topic) throws Exception {
        if (bytes == null || bytes.length < 1024) throw new IllegalStateException("动画 MP4 文件为空");
        String safeTopic = topic.replaceAll("[^\\p{IsHan}A-Za-z0-9_-]", "_");
        if (safeTopic.length() > 28) safeTopic = safeTopic.substring(0, 28);
        String filename = safeTopic + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10) + ".mp4";
        Path directory = Path.of(uploadDir, "generated", "animation");
        Files.createDirectories(directory);
        Files.write(directory.resolve(filename), bytes);
        String prefix = urlPrefix.endsWith("/") ? urlPrefix : urlPrefix + "/";
        return prefix + "generated/animation/" + filename;
    }

    /**
     * 解析智能体返回 {title, concept, builtinKey, steps:[{narration,visual}]}
     */
    private AnimationDTO parseAgent(JsonNode resp) {
        if (resp == null || resp.get("steps") == null || !resp.get("steps").isArray()
                || resp.get("steps").isEmpty()) {
            return null;
        }
        AnimationDTO anim = new AnimationDTO();
        anim.setTitle(resp.path("title").asText("动画讲解"));
        anim.setConcept(resp.path("concept").asText(""));
        anim.setBuiltinKey(resp.path("builtinKey").asText("none"));
        anim.setDurationSeconds(resp.has("durationSeconds") ? resp.path("durationSeconds").asDouble() : null);
        anim.setRenderEngine(resp.path("renderEngine").asText(""));
        anim.setHasAudio(resp.has("hasAudio") ? resp.path("hasAudio").asBoolean() : null);
        anim.setAnimationKind(resp.path("animationKind").asText("generic"));
        List<StepDTO> steps = new ArrayList<>();
        int no = 1;
        for (JsonNode s : resp.get("steps")) {
            steps.add(new StepDTO(
                    s.path("stepNo").asInt(no),
                    s.path("narration").asText(""),
                    s.path("visual").asText("")));
            no++;
        }
        anim.setSteps(steps);
        return anim;
    }

    /**
     * 判断主题是否命中前端内置交互动画
     */
    private String resolveBuiltinKey(String topic) {
        if (topic.contains("冒泡") || topic.toLowerCase().contains("bubble")) {
            return "bubble_sort";
        }
        if (topic.contains("神经网络") || topic.contains("深度学习")) {
            return "neural_network";
        }
        return "none";
    }

    /**
     * 本地降级 mock 动画脚本: 按学段调整旁白语气与深度
     */
    private AnimationDTO mockAnimation(String topic, int stage, String subject) {
        String builtinKey = resolveBuiltinKey(topic);
        List<StepDTO> steps = new ArrayList<>();
        if ("bubble_sort".equals(builtinKey)) {
            // 冒泡排序: 分学段旁白
            if (stage <= 2) {
                steps.add(new StepDTO(1, "看! 一排数字小朋友站队, 高矮不齐, 我们来帮它们排排队!", "乱序数字队列, 卡通形象"));
                steps.add(new StepDTO(2, "两个两个比一比, 前面的比后面的高, 就交换位置!", "相邻两数高亮并交换"));
                steps.add(new StepDTO(3, "一轮下来, 最高的小朋友站到了最后面, 像泡泡浮上来一样!", "最大数移到队尾并发光"));
                steps.add(new StepDTO(4, "再来几轮, 大家就都排好队啦! 这就是冒泡排序!", "全部有序, 撒花庆祝"));
            } else {
                steps.add(new StepDTO(1, "冒泡排序: 通过相邻元素比较交换, 每轮将当前最大值\"冒泡\"至末尾。", "展示乱序数组"));
                steps.add(new StepDTO(2, "内层循环: 依次比较 nums[j] 与 nums[j+1], 逆序则交换。", "高亮比较对与交换动作"));
                steps.add(new StepDTO(3, "外层循环: 共执行 n-1 轮, 每轮已排序区间扩大一格。", "已排序区间用不同颜色标记"));
                steps.add(new StepDTO(4, "复杂度分析: 最坏 O(n²), 最好(已有序+提前退出优化) O(n)。", "复杂度对比表"));
            }
        } else if ("neural_network".equals(builtinKey)) {
            if (stage <= 2) {
                steps.add(new StepDTO(1, "神经网络就像很多小灯泡连成的网, 信号在里面跑来跑去!", "三层小灯泡网络"));
                steps.add(new StepDTO(2, "每个小灯泡收到信号, 想一想, 再决定要不要亮起来。", "信号流动, 灯泡亮起"));
                steps.add(new StepDTO(3, "看得多了, 小灯泡们越来越会配合, 就能认出图片啦!", "网络输出正确答案"));
            } else {
                steps.add(new StepDTO(1, "神经网络由输入层、隐藏层、输出层组成, 层间全连接。", "三层网络结构图"));
                steps.add(new StepDTO(2, "前向传播: 每个神经元对输入加权求和, 经激活函数输出。", "信号沿连线流动并计算"));
                steps.add(new StepDTO(3, "反向传播: 根据输出误差, 逐层回传梯度并更新权重。", "误差反向流动, 权重数值变化"));
                steps.add(new StepDTO(4, "多轮迭代后损失下降, 网络具备识别/预测能力。", "损失曲线下降, 识别成功示例"));
            }
        } else {
            // 通用主题: 概念 -> 要点 -> 应用 三段式(嵌入学科语境)
            String tone = stage <= 2 ? "生动比喻" : stage == 3 ? "分步推理" : "方法归纳";
            steps.add(new StepDTO(1, "(" + tone + ") 引入" + subject + "主题: " + topic + "是什么? 先看一个身边的例子。", "生活场景引入画面"));
            steps.add(new StepDTO(2, "拆解要点: " + topic + "的关键内容, 一步一步展开。", "分步展开动画"));
            steps.add(new StepDTO(3, "动态演示: 跟随演示画面, 观察每一步发生了什么变化。", "过程高亮演示"));
            steps.add(new StepDTO(4, "总结应用: " + topic + "在" + subject + "学习中的典型应用场景。", "应用场景拼图"));
        }
        AnimationDTO animation = new AnimationDTO();
        animation.setTitle(topic + " 动画讲解");
        animation.setConcept(topic);
        animation.setBuiltinKey(builtinKey);
        animation.setSteps(steps);
        animation.setRenderEngine("frontend-fallback");
        animation.setHasAudio(false);
        animation.setAnimationKind(resolveBuiltinKey(topic));
        return animation;
    }
}
