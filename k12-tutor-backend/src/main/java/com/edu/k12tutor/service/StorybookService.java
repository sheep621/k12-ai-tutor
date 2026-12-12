package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.StorybookAgentClient;
import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.StorybookDTOs.PageDTO;
import com.edu.k12tutor.dto.StorybookDTOs.StorybookDTO;
import com.edu.k12tutor.entity.Resource;
import com.edu.k12tutor.mapper.ResourceMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * ============================================================
 * 绘本生成服务
 * ------------------------------------------------------------
 * 职责: 调 5006 绘本智能体生成教育绘本(分页 文本+emoji+背景色),
 *       仅在智能体返回完整、可发布结果时落 resource 表
 *       (type=storybook), 前端翻页播放并可配合语音朗读。
 * ============================================================
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorybookService {

    private final StorybookAgentClient storybookAgent;
    private final ResourceMapper resourceMapper;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${file.upload-dir}")
    private String uploadDir;

    @Value("${file.url-prefix}")
    private String urlPrefix;

    /**
     * 生成绘本：智能体失败或返回降级内容时阻止发布，不生成本地替代内容。
     */
    public StorybookDTO generate(Long userId, String topic, Integer stage, String subject) {
        int st = stage == null ? 1 : stage;
        // 学科缺省"信息科技", 兼容旧调用
        String sub = subject == null || subject.isBlank() ? "信息科技" : subject;
        String tp = topic == null || topic.isBlank() ? sub + "小知识" : topic;

        // 1. 先调绘本智能体(带学科语境)
        StorybookDTO book = null;
        String failure = "";
        for (int attempt = 1; attempt <= 2 && book == null; attempt++) {
            try {
                StorybookDTO candidate = parseAgent(storybookAgent.generate(tp, st, sub));
                if (candidate != null && !GenerationProvenance.isDegraded(storybookAgent)) {
                    book = candidate;
                } else {
                    failure = "智能体返回为空或已标记为降级";
                }
            } catch (RuntimeException e) {
                failure = e.getMessage() == null ? "智能体调用失败" : e.getMessage();
                if (attempt == 1) log.warn("绘本智能体首次生成失败，正在调用原智能体重试: {}", failure);
            }
        }
        if (book == null) {
            throw new BizException(502, "绘本生成智能体连续两次未返回完整真实绘本，已阻止发布：" + failure);
        }
        cacheIllustrations(book);
        book.setGeneration(GenerationProvenance.agent(storybookAgent, "绘本生成智能体"));

        // 3. 落库为 storybook 资源
        try {
            Resource resource = new Resource();
            resource.setUserId(userId);
            resource.setTitle(book.getTitle());
            resource.setType("storybook");
            resource.setTopic(tp);
            resource.setSubject(sub);
            resource.setStage(st);
            resource.setSource("agent-generated");
            resource.setContent(objectMapper.writeValueAsString(book));
            resource.setUrl("");
            resource.setCoverEmoji("📖");
            resourceMapper.insert(resource);
            book.setResourceId(resource.getId());
        } catch (Exception e) {
            log.warn("绘本落库失败(不影响返回): {}", e.getMessage());
        }
        return book;
    }

    /**
     * 解析智能体返回；插画和版式字段保留到资源内容，供阅读器直接渲染。
     */
    private StorybookDTO parseAgent(JsonNode resp) {
        if (resp == null || resp.get("pages") == null || !resp.get("pages").isArray()
                || resp.get("pages").isEmpty()) {
            return null;
        }
        StorybookDTO book = new StorybookDTO();
        book.setTitle(resp.path("title").asText("小小绘本"));
        List<PageDTO> pages = new ArrayList<>();
        int no = 1;
        for (JsonNode p : resp.get("pages")) {
            PageDTO page = new PageDTO(
                    p.path("pageNo").asInt(no),
                    p.path("text").asText(""),
                    p.path("emoji").asText("✨"),
                    p.path("sceneDesc").asText(""),
                    p.path("bgColor").asText("#FFF8E1"));
            page.setPinyin(p.path("pinyin").asText(""));
            page.setImageUrl(p.path("imageUrl").asText(""));
            page.setIllustrationPrompt(p.path("illustrationPrompt").asText(""));
            page.setLayout(parseLayout(p.path("layout")));
            pages.add(page);
            no++;
        }
        book.setPages(pages);
        if (pages.stream().anyMatch(page -> page.getImageUrl() == null || page.getImageUrl().isBlank())) {
            throw new BizException(502, "绘本存在未生成插画的页面，已阻止发布");
        }
        return book;
    }

    /**
     * Ark image URLs are signed and short-lived. Copy them into the application's
     * static material directory before persisting the book, so a reopened storybook
     * can never depend on an expired third-party URL.
     */
    private void cacheIllustrations(StorybookDTO book) {
        if (book == null || book.getPages() == null) return;
        for (PageDTO page : book.getPages()) {
            String remoteUrl = page.getImageUrl();
            if (remoteUrl == null || remoteUrl.isBlank() || remoteUrl.startsWith(urlPrefix)) continue;
            try {
                String extension = remoteUrl.toLowerCase().contains(".png") ? ".png" : ".jpg";
                String fileName = "storybook_" + UUID.randomUUID().toString().replace("-", "") + extension;
                Path root = Path.of(uploadDir).toAbsolutePath().normalize();
                Path target = root.resolve(fileName).normalize();
                if (!target.startsWith(root)) throw new IllegalStateException("非法绘本插画保存路径");
                Files.createDirectories(root);
                URLConnection connection = java.net.URI.create(remoteUrl).toURL().openConnection();
                connection.setConnectTimeout(15_000);
                connection.setReadTimeout(60_000);
                String contentType = connection.getContentType();
                if (contentType != null && !contentType.startsWith("image/")) {
                    throw new IllegalStateException("插画地址未返回图片内容");
                }
                try (InputStream input = connection.getInputStream()) {
                    Files.copy(input, target);
                }
                if (Files.size(target) < 1024) {
                    Files.deleteIfExists(target);
                    throw new IllegalStateException("插画文件为空或不完整");
                }
                page.setImageUrl(urlPrefix + fileName);
            } catch (Exception e) {
                // Keep the fresh remote URL for the current session; failures are
                // visible in logs and do not discard a complete storybook response.
                log.warn("绘本插画本地化失败，保留当前图片地址: {}", e.getMessage());
            }
        }
    }

    private Map<String, String> parseLayout(JsonNode node) {
        Map<String, String> layout = new HashMap<>();
        if (node == null || !node.isObject()) return layout;
        node.fields().forEachRemaining(field -> {
            if (field.getValue().isValueNode()) {
                layout.put(field.getKey(), field.getValue().asText(""));
            }
        });
        return layout;
    }

    /**
     * 本地降级 mock 绘本: 按学段调整文风(低龄故事化, 高段知识化)
     */
    private StorybookDTO mockStorybook(String topic, int stage, String subject) {
        List<PageDTO> pages = new ArrayList<>();
        if (stage <= 1) {
            // 低龄: 拟人化故事, 短句 + 大表情, 学科语境模板化嵌入
            pages.add(new PageDTO(1, "在一座彩虹城市里, 住着一个爱学习的小精灵, 它最喜欢" + subject + "课啦!", "🧚", "彩虹城市, 小精灵挥手", "#FFF3E0"));
            pages.add(new PageDTO(2, "今天小精灵要探索「" + topic + "」, 它睁大眼睛仔细观察。", "📚", "小精灵捧着书本", "#E3F2FD"));
            pages.add(new PageDTO(3, "小精灵发现: 原来" + topic + "就藏在我们每天的生活里!", "🔍", "小精灵找到线索", "#E8F5E9"));
            pages.add(new PageDTO(4, "多看一看, 多想一想, " + topic + "的小秘密就被解开啦!", "✨", "魔法星星围绕小精灵", "#F3E5F5"));
            pages.add(new PageDTO(5, "小朋友, 你也和小精灵一样, 每天学一点" + subject + ", 就能变成小小智慧星哦!", "🌟", "孩子和小精灵击掌", "#FFFDE7"));
        } else if (stage == 2) {
            // 小学高年级: 探究式情节
            pages.add(new PageDTO(1, subject + "探险小队今天接到新任务: 揭开「" + topic + "」的秘密!", "🕵️", "小队出发调查", "#E1F5FE"));
            pages.add(new PageDTO(2, "第一站: 先弄清楚" + topic + "的基本规则, 就像收集地图碎片。", "📊", "收集线索的场景", "#FFF3E0"));
            pages.add(new PageDTO(3, "第二站: 用一个典型例子练一练, 找出其中的规律。", "🏋️", "做练习找规律", "#E8F5E9"));
            pages.add(new PageDTO(4, "第三站: 用学到的规律解决一个新问题, 成功!", "🎯", "解决新问题", "#F3E5F5"));
            pages.add(new PageDTO(5, "任务完成! 队员们总结口诀: 先看例子, 再找规律, 最后练一练!", "🏆", "小队举起奖杯", "#FFFDE7"));
        } else {
            // 初高中: 知识图解型绘本(仍保留视觉化表达)
            pages.add(new PageDTO(1, "「" + topic + "」概览: 它是" + subject + "学习中的重要知识模块。", "🧠", "知识框架图", "#ECEFF1"));
            pages.add(new PageDTO(2, "核心脉络: 概念理解 → 方法掌握 → 例题演练 → 综合应用。", "🔄", "四步流程图", "#E3F2FD"));
            pages.add(new PageDTO(3, "关键思想: 抓住主要关系与变化规律, 由特例归纳一般结论。", "📉", "规律归纳示意", "#E8F5E9"));
            pages.add(new PageDTO(4, "典型应用: " + topic + "在练习与考试中的常见考查方式。", "🎯", "应用场景拼图", "#FFF3E0"));
            pages.add(new PageDTO(5, "延伸思考: 把" + topic + "与已学内容联系起来, 织成知识网络。", "🕸️", "知识网络图", "#F3E5F5"));
        }
        return new StorybookDTO(null, topic + "的小绘本", pages);
    }

}
