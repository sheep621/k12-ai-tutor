package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.KnowledgeSearchAgentClient;
import com.edu.k12tutor.agent.ResourceGeneratorAgentClient;
import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.ResourceDTOs.ResourceDTO;
import com.edu.k12tutor.dto.ResourceDTOs.ResourceGenerateReq;
import com.edu.k12tutor.entity.Resource;
import com.edu.k12tutor.mapper.ResourceMapper;
import com.edu.k12tutor.mapper.UserMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.UriComponentsBuilder;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * ============================================================
 * 多模态学习资源服务
 * ------------------------------------------------------------
 * 职责:
 *   1. list/detail: 资源列表与详情查询(自己的 + 内置)
 *   2. generate: 调 5003 资源生成智能体生成 doc/ppt/video,
 *      失败降级为按学段风格的本地 mock 内容, 结果落 resource 表
 *   3. upload: MultipartFile 存 file.upload-dir 目录,
 *      URL 走 /static/material/** 静态映射
 * ============================================================
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** 达到该分数才允许资源规划智能体展示或复用用户上传资料。 */
    public static final double UPLOADED_RESOURCE_PLAN_THRESHOLD = 70D;

    /** 给规划智能体的最小、可审计上传资料视图；不传递原始文件内容。 */
    public record UploadedResourceCandidate(Long resourceId, String type, String title, String topic,
                                            Double matchScore, Map<String, Integer> scoreBreakdown,
                                            String evidenceSummary) { }

    private final ResourceMapper resourceMapper;
    private final ResourceGeneratorAgentClient generatorAgent;
    private final KnowledgeSearchAgentClient knowledgeSearchAgent;
    private final UserMapper userMapper;
    private final RestTemplate restTemplate;
    private final ContentSafetyService contentSafetyService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, JsonNode> bilibiliResultCache = new ConcurrentHashMap<>();

    /** 上传文件本地目录 */
    @Value("${file.upload-dir}")
    private String uploadDir;

    /** 静态访问前缀 */
    @Value("${file.url-prefix}")
    private String urlPrefix;

    /**
     * 资源列表: 用户自己的 + 内置资源, 可按 type/stage/subject 过滤
     */
    public List<ResourceDTO> list(Long userId, String type, Integer stage, String subject) {
        String safeSubject = subject == null || subject.isBlank() ? "信息科技" : subject;
        String textbook = resolveTextbook(userId, safeSubject, null);
        return resourceMapper.selectList(userId, type, stage, safeSubject, textbook).stream()
                .peek(this::upgradeLearningVideoUrl)
                .map(this::toDTO).toList();
    }

    /**
     * 资源详情
     */
    public ResourceDTO detail(Long resourceId) {
        Resource resource = resourceMapper.selectById(resourceId);
        if (resource == null) {
            throw new BizException("资源不存在");
        }
        repairUploadedPptContent(resource);
        upgradeLearningVideoUrl(resource);
        if (resource.getStage() != null && resource.getStage() == 2
                && "video".equals(resource.getType())
                && !isStage2RecommendedVideo(resource)) {
            throw new BizException(502, "暂未检索到可播放的B站教学视频，请稍后重新打开");
        }
        return toDTO(resource);
    }

    /**
     * 生成资源：高中必须使用智能体真实返回；其他学段保留演示降级能力。
     */
    public ResourceDTO generate(ResourceGenerateReq req) {
        String type = req.getType() == null ? "doc" : req.getType().trim().toLowerCase(Locale.ROOT);
        int stage = req.getStage() == null ? 3 : req.getStage();
        // Normalize before code validation so AI general education is treated
        // exactly like information technology for the programming whitelist.
        String subject = req.getSubject() == null || req.getSubject().isBlank()
                ? "信息科技" : req.getSubject().trim();
        if (stage == 1 && !List.of("storybook", "game", "quiz").contains(type)) {
            throw new BizException("小学低年级只允许生成绘本和练习小游戏");
        }
        if (stage == 2 && !List.of("video", "quiz").contains(type)) {
            throw new BizException("小学高年级只允许生成教学视频和配套练习");
        }
        if (stage == 3 && !List.of("ppt", "mindmap", "video", "animation", "quiz", "code").contains(type)) {
            throw new BizException("初中只允许生成PPT、思维导图、视频、动画、习题和编程资源");
        }
        if (stage == 3 && "code".equals(type)
                && !SubjectRules.supportsProgramming(subject)) {
            throw new BizException("编程资源只在信息科技或人工智能通识章节开放");
        }
        if (stage == 4 && !List.of("ppt", "mindmap", "video", "animation", "quiz", "code").contains(type)) {
            throw new BizException("高中只允许生成PPT、思维导图、视频、动画、习题和Python编程资源");
        }
        if (stage == 4 && "code".equals(type)
                && !SubjectRules.supportsProgramming(subject)) {
            throw new BizException("编程资源只在信息科技或人工智能通识章节开放");
        }
        req.setTextbook(resolveTextbook(req.getUserId(), subject, req.getTextbook()));
        String topic = req.getTopic() == null ? subject + "基础" : req.getTopic();
        String codeMode = "code".equals(type) ? resolveCodeMode(req, subject, topic) : "";
        if ("code".equals(type)) {
            req.setCodeMode(codeMode);
            if (req.getChapterTitle() == null || req.getChapterTitle().isBlank()) req.setChapterTitle(topic);
            if (req.getPathNodeTitle() == null || req.getPathNodeTitle().isBlank()) req.setPathNodeTitle(topic);
            if (req.getCodeRequirement() == null || req.getCodeRequirement().isBlank()) {
                req.setCodeRequirement("demo".equals(codeMode)
                        ? "用简短可运行Python代码演示当前知识点"
                        : "保留当前知识点的核心代码由学生完成");
            }
        }

        // PPT resources are file artifacts, never JSON slide data or local mock content.
        String content;
        String generatedPptUrl = "";
        boolean degraded = false;
        if ("ppt".equals(type)) {
            try {
                ResourceGeneratorAgentClient.GeneratedPpt ppt = generatorAgent.generatePpt(topic, stage, subject);
                degraded = GenerationProvenance.isDegraded(generatorAgent);
                if (degraded) throw new IllegalStateException("PPT生成智能体返回了降级结果");
                generatedPptUrl = verifyGeneratedPpt(ppt);
                content = buildPptOutline(ppt);
            } catch (Exception e) {
                log.warn("PPT生成智能体未生成真实PPTX文件: {}", e.getMessage());
                throw new BizException(502, "PPT生成失败：未获得可预览的PPTX文件，请检查5003资源生成智能体和DEEPSEEK_API_KEY");
            }
        } else {
            try {
                content = "code".equals(type)
                        ? generatorAgent.generateCode(topic, stage, subject, req.getTextbook(), codeMode,
                        req.getCodeRequirement(), req.getChapterTitle(), req.getPathNodeTitle(), req.getPathNodeId())
                        : generatorAgent.generate(topic, stage, subject, type);
                degraded = GenerationProvenance.isDegraded(generatorAgent);
            } catch (Exception e) {
                log.warn("资源生成智能体不可用，使用本地降级内容: {}", e.getMessage());
                content = null;
            }
            if ("code".equals(type) && (degraded || content == null || content.isBlank())) {
                throw new BizException(502, "编程资源必须由资源生成智能体真实生成，请检查5003服务和DEEPSEEK_API_KEY");
            }
            // 高中资源必须来自生成智能体。失败时中止整批生成，由编排器保留旧批次。
            if (degraded && stage == 4) {
                throw new BizException(502, "资源生成智能体返回的是本地降级内容，不作为高中真实资源入库");
            }
            if (content == null || content.isBlank()) {
                if (stage == 4) {
                    throw new BizException(502, "资源生成智能体未返回内容，请检查5003服务和DEEPSEEK_API_KEY");
                }
                degraded = true;
                content = mockContent(topic, stage, subject, type);
                if (!List.of("video", "code").contains(type)) {
                    content = GenerationProvenance.fallbackNotice(
                            GenerationProvenance.fallback(generatorAgent, "学习资源生成智能体", "").getFallbackReason()) + content;
                }
            } else if (degraded && !List.of("video", "code").contains(type)) {
                content = GenerationProvenance.fallbackNotice(
                        GenerationProvenance.fallback(generatorAgent, "学习资源生成智能体", "").getFallbackReason()) + content;
            }
            validateGeneratedContent(content, type, stage, codeMode);
        }

        String recommendedVideoUrl = "";
        if ("video".equals(type) && stage >= 2) {
            recommendedVideoUrl = resolveBilibiliVideoUrl(topic, subject, req.getUserId(), stage);
            if (stage == 2 && !isBilibiliVideoUrl(recommendedVideoUrl)) {
                throw new BizException(502, "B站教学视频推荐失败：未检索到符合当前知识点的视频");
            }
        }

        // 3. 落库
        Resource resource = new Resource();
        resource.setUserId(req.getUserId());
        resource.setTitle(cleanSectionTitle(topic) + typeSuffix(type));
        resource.setType(type);
        resource.setTopic(topic);
        resource.setSubject(subject);
        resource.setStage(stage);
        resource.setTextbook(req.getTextbook());
        resource.setChapterId(req.getChapterId());
        resource.setSource(degraded ? "local-fallback" : "agent-generated");
        resource.setContent(content);
        resource.setUrl("ppt".equals(type) ? generatedPptUrl
                : "video".equals(type) && stage >= 2 ? recommendedVideoUrl : "");
        resource.setCoverEmoji(typeEmoji(type));
        contentSafetyService.requirePublishable(req.getUserId(), resourceSafetyModule(type), "RESOURCE", null,
                resource.getTitle() + "\n" + content, "Generated K12 resource for " + subject + ": " + topic);
        resourceMapper.insert(resource);
        ResourceDTO dto = toDTO(resource);
        dto.setGeneration(degraded
                ? GenerationProvenance.fallback(generatorAgent, "学习资源生成智能体", "")
                : GenerationProvenance.agent(generatorAgent, "学习资源生成智能体"));
        return dto;
    }

    private void upgradeLearningVideoUrl(Resource resource) {
        if (resource.getStage() == null || (resource.getStage() != 2 && resource.getStage() != 3 && resource.getStage() != 4) || !"video".equals(resource.getType())) return;
        // Uploaded videos already point to the local static file. Never replace them with a Bilibili search result.
        if ("uploaded".equals(resource.getSource())) return;
        String currentUrl = resource.getUrl() == null ? "" : resource.getUrl();
        if (resource.getStage() == 2) {
            if (isBilibiliVideoUrl(currentUrl)) return;
            String resolved = resolveBilibiliVideoUrl(
                    resource.getTopic(), resource.getSubject(), resource.getUserId(), resource.getStage());
            if (isBilibiliVideoUrl(resolved)) {
                resource.setUrl(resolved);
                if (resource.getId() != null) resourceMapper.updateUrl(resource.getId(), resolved);
            } else {
                log.warn("小学高年级未检索到B站教学视频 resourceId={} topic={}", resource.getId(), resource.getTopic());
            }
            return;
        }
        boolean playable = isPlayableLearningVideoUrl(currentUrl);
        playable = currentUrl.matches("(?i).*\\/video\\/BV[0-9A-Za-z]+.*") && currentUrl.contains("from=k12v3");
        boolean duplicate = playable && resource.getId() != null && resource.getUserId() != null
                && resourceMapper.countOtherResourcesWithUrl(resource.getUserId(), resource.getId(), currentUrl) > 0;
        if (playable && !duplicate) return;
        String resolved = resolveBilibiliVideoUrl(resource.getTopic(), resource.getSubject(), resource.getUserId(), resource.getStage());
        if (!resolved.equals(currentUrl) && !resolved.isBlank()) {
            resource.setUrl(resolved);
            if (resource.getId() != null) resourceMapper.updateUrl(resource.getId(), resolved);
        }
    }

    private boolean isPlayableLearningVideoUrl(String url) {
        String value = url == null ? "" : url.trim();
        return value.matches("(?i).*\\/video\\/BV[0-9A-Za-z]+.*")
                || value.matches("(?i).+\\.(mp4|webm|ogg)(?:[?#].*)?$");
    }

    private boolean isBilibiliVideoUrl(String url) {
        return url != null && url.matches("(?i).*\\/video\\/BV[0-9A-Za-z]+.*");
    }

    private boolean isStage2RecommendedVideo(Resource resource) {
        if (resource == null) return false;
        if ("uploaded".equals(resource.getSource())) {
            return isPlayableLearningVideoUrl(resource.getUrl());
        }
        return isBilibiliVideoUrl(resource.getUrl());
    }

    /** 搜索具体 B 站视频并返回带 BV 号的播放页；API 被限流时改查公开搜索页，绝不回退为生成动画。 */
    private String resolveBilibiliVideoUrl(String topic, String subject, Long userId, Integer stage) {
        String stageLabel = stage != null && stage == 4 ? "高中" : stage != null && stage == 3 ? "初中" : "小学";
        String safeTopic = topic == null || topic.isBlank() ? stageLabel + "课程" : topic.trim();
        String safeSubject = subject == null || subject.isBlank() ? "" : subject.trim();
        String[] topicParts = safeTopic.split("\\s+");
        String chapterKeyword = topicParts.length > 1 ? topicParts[0] : safeTopic;
        String focusKeyword = topicParts.length > 1 ? topicParts[topicParts.length - 1] : "";
        String chapterCore = chapterKeyword.replaceFirst("^(什么是|认识|了解|学习)", "")
                .replaceAll("[（(].*?[）)]", "")
                .replaceAll("[^\\p{IsHan}A-Za-z0-9]", "")
                .trim();
        if (List.of("人工智能通识", "人工智能基础").contains(chapterCore)) chapterCore = "人工智能";
        String focusCore = focusKeyword
                .replace("的秘密", "")
                .replace("应用实践", "应用")
                .replace("核心知识", "")
                .replace("概念导入", "")
                .replace("AI的定义", "")
                .trim();
        String keyword = stageLabel + " " + safeSubject + " " + chapterCore + " 教学";
        String searchUrl = "https://search.bilibili.com/all?keyword="
                + java.net.URLEncoder.encode(keyword, java.nio.charset.StandardCharsets.UTF_8);
        Set<String> usedBvids = new HashSet<>();
        if (userId != null) {
            for (String usedUrl : resourceMapper.selectStage2VideoUrls(userId)) {
                java.util.regex.Matcher matcher = java.util.regex.Pattern
                        .compile("(?i)/video/(BV[0-9A-Za-z]+)")
                        .matcher(usedUrl == null ? "" : usedUrl);
                if (matcher.find()) usedBvids.add(matcher.group(1).toUpperCase());
            }
        }
        try {
            JsonNode results = bilibiliResultCache.get(keyword);
            if (results == null) {
                java.net.URI apiUri = UriComponentsBuilder
                        .fromHttpUrl("https://api.bilibili.com/x/web-interface/search/type")
                        .queryParam("search_type", "video")
                        .queryParam("keyword", keyword)
                        .build().encode().toUri();
                HttpHeaders headers = new HttpHeaders();
                headers.set(HttpHeaders.USER_AGENT, "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124 Safari/537.36");
                headers.set(HttpHeaders.REFERER, "https://www.bilibili.com/");
                ResponseEntity<String> response = restTemplate.exchange(apiUri, HttpMethod.GET, new HttpEntity<>(headers), String.class);
                JsonNode responseJson = objectMapper.readTree(response.getBody());
                if (responseJson.path("code").asInt(-1) != 0) {
                    log.warn("B站教学视频检索被拒绝 keyword={} code={} message={}", keyword,
                            responseJson.path("code").asInt(), responseJson.path("message").asText(""));
                }
                results = responseJson.path("data").path("result");
                if (results.isArray() && !results.isEmpty()) bilibiliResultCache.put(keyword, results.deepCopy());
            }
            if (results.isArray()) {
                String bestBvid = "";
                int bestScore = Integer.MIN_VALUE;
                for (JsonNode item : results) {
                    String bvid = item.path("bvid").asText("").trim();
                    if (!bvid.matches("(?i)^BV[0-9A-Za-z]+$") || usedBvids.contains(bvid.toUpperCase())) continue;
                    String title = item.path("title").asText("").replaceAll("<[^>]+>", "");
                    String searchable = title + " " + item.path("description").asText("") + " " + item.path("tag").asText("");
                    int score = scoreBilibiliVideo(title, searchable, item.path("typename").asText(""),
                            safeTopic, chapterCore, focusCore, safeSubject, stageLabel);
                    if (score > bestScore) {
                        bestScore = score;
                        bestBvid = bvid;
                    }
                }
                int minimumScore = stageLabel.equals("小学") ? 15 : 8;
                if (!bestBvid.isBlank() && bestScore >= minimumScore) {
                    return "https://www.bilibili.com/video/" + bestBvid + "?from=k12v3";
                }
            }
        } catch (Exception e) {
            log.warn("B站教学视频API检索失败，改查公开搜索页 topic={}: {}", safeTopic, e.getMessage());
        }

        List<String> pageKeywords = new ArrayList<>();
        if (safeTopic.matches(".*(发展|历史|线索).*")) {
            pageKeywords.add(stageLabel + " 人工智能 发展史 科普");
        } else if (safeTopic.matches(".*(技术与社会|伦理|责任|影响).*")) {
            pageKeywords.add(stageLabel + " 人工智能 社会影响 伦理 科普");
        } else if (safeTopic.matches(".*(应用|场景|案例).*")) {
            pageKeywords.add(stageLabel + " 人工智能 应用 科普");
        }
        pageKeywords.add(stageLabel + " " + safeSubject + " " + safeTopic + " 教学");
        pageKeywords.add(keyword);
        String pageResult = resolveBilibiliFromSearchPages(pageKeywords, usedBvids, safeTopic,
                chapterCore, focusCore, safeSubject, stageLabel);
        if (!pageResult.isBlank()) {
            return pageResult;
        }
        return searchUrl;
    }

    private String resolveBilibiliFromSearchPages(List<String> keywords, Set<String> usedBvids,
                                                   String safeTopic, String chapterCore, String focusCore,
                                                   String safeSubject, String stageLabel) {
        String bestBvid = "";
        int bestScore = Integer.MIN_VALUE;
        java.util.regex.Pattern cardPattern = java.util.regex.Pattern.compile(
                "href=\"//www\\.bilibili\\.com/video/(BV[0-9A-Za-z]+)/\"[\\s\\S]{0,2200}?"
                        + "class=\"bili-video-card__info--tit\" title=\"([^\"]+)\"");
        for (String keyword : new java.util.LinkedHashSet<>(keywords)) {
            try {
                String url = "https://search.bilibili.com/all?keyword="
                        + java.net.URLEncoder.encode(keyword, java.nio.charset.StandardCharsets.UTF_8);
                HttpHeaders headers = new HttpHeaders();
                headers.set(HttpHeaders.USER_AGENT,
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124 Safari/537.36");
                headers.set(HttpHeaders.REFERER, "https://www.bilibili.com/");
                String html = restTemplate.exchange(java.net.URI.create(url), HttpMethod.GET,
                        new HttpEntity<>(headers), String.class).getBody();
                java.util.regex.Matcher matcher = cardPattern.matcher(html == null ? "" : html);
                while (matcher.find()) {
                    String bvid = matcher.group(1);
                    if (usedBvids.contains(bvid.toUpperCase())) continue;
                    String title = org.springframework.web.util.HtmlUtils.htmlUnescape(matcher.group(2));
                    int score = scoreBilibiliVideo(title, title, "", safeTopic, chapterCore,
                            focusCore, safeSubject, stageLabel);
                    if (score > bestScore) {
                        bestScore = score;
                        bestBvid = bvid;
                    }
                }
            } catch (Exception e) {
                log.warn("B站公开搜索页检索失败 keyword={}: {}", keyword, e.getMessage());
            }
        }
        int minimumScore = stageLabel.equals("小学") ? 15 : 8;
        return !bestBvid.isBlank() && bestScore >= minimumScore
                ? "https://www.bilibili.com/video/" + bestBvid + "?from=k12v3"
                : "";
    }

    private int scoreBilibiliVideo(String title, String searchable, String typename,
                                    String safeTopic, String chapterCore, String focusCore,
                                    String safeSubject, String stageLabel) {
        int score = 0;
        if (!chapterCore.isBlank() && searchable.contains(chapterCore)) score += 12;
        if (!focusCore.isBlank() && searchable.contains(focusCore)) score += 12;
        if (!safeSubject.isBlank() && searchable.contains(safeSubject)) score += 4;
        if (searchable.matches(".*(教学|教程|课程|科普|知识|课堂|讲解).*")) score += 5;
        if (safeTopic.matches(".*(发展|历史|线索).*")) {
            if (searchable.matches(".*(发展史|发展历程|历史|图灵|达特茅斯).*")) score += 18;
        } else if (safeTopic.matches(".*(技术与社会|伦理|责任|影响).*")) {
            if (searchable.matches(".*(社会|生活|影响|伦理|责任|安全|隐私|公平).*")) score += 18;
        } else if (safeTopic.matches(".*(应用|场景|案例).*")) {
            if (searchable.matches(".*(应用|生活|场景|案例).*")) score += 18;
        }
        if (stageLabel.equals("高中") && title.matches(".*(高中|高一|高二|高三|高考).*")) score += 24;
        if (stageLabel.equals("高中") && title.matches(".*(小学|小学生|少儿|儿童).*")) score -= 28;
        if (stageLabel.equals("小学") && title.matches(".*(小学|小学生|少儿|儿童).*")) score += 24;
        if (stageLabel.equals("小学") && title.matches(".*(中学|初中|高中|大学|研究生).*")) score -= 28;
        if (title.matches(".*(教师培训|教学实施策略|说课|教学设计|优质课评比|案例分析).*")) score -= 35;
        if (title.matches(".*(考证|职业|训练师|成人|面试|转行|竞赛).*")) score -= 18;
        if (title.matches(".*(平台介绍|产品介绍|宣传|发布会|招生|新闻|资讯).*")) score -= 30;
        if (typename.matches(".*(知识|科技|校园|教育).*")) score += 3;
        return score;
    }

    private String verifyGeneratedPpt(ResourceGeneratorAgentClient.GeneratedPpt ppt) {
        if (ppt == null || ppt.fileName() == null || ppt.filePath() == null) {
            throw new IllegalStateException("PPT生成智能体未返回文件信息");
        }
        Path root = Path.of(uploadDir).toAbsolutePath().normalize();
        Path target = root.resolve(ppt.fileName()).normalize();
        Path reported = Path.of(ppt.filePath()).toAbsolutePath().normalize();
        if (!target.startsWith(root) || !target.equals(reported)
                || !ppt.fileName().toLowerCase(Locale.ROOT).endsWith(".pptx")) {
            throw new IllegalStateException("PPT生成智能体返回了非法文件路径");
        }
        if (!Files.isRegularFile(target)) {
            throw new IllegalStateException("PPT生成智能体未写入PPTX文件: " + target);
        }
        try {
            if (Files.size(target) < 1024) {
                throw new IllegalStateException("PPTX文件为空或不完整");
            }
            int actualSlideCount = validatePptxPackage(target);
            if (actualSlideCount != ppt.slideCount()) {
                throw new IllegalStateException("PPTX页数校验失败：智能体返回 "
                        + ppt.slideCount() + " 页，文件实际包含 " + actualSlideCount + " 页");
            }
        } catch (IOException e) {
            throw new IllegalStateException("无法读取PPTX文件", e);
        }
        return urlPrefix + target.getFileName();
    }

    /**
     * Validate the OOXML package instead of trusting the agent's JSON metadata.
     * A text/JSON file renamed to .pptx must never be persisted as a PPT resource.
     */
    private int validatePptxPackage(Path target) throws IOException {
        try (ZipFile zip = new ZipFile(target.toFile())) {
            String[] requiredEntries = {
                    "[Content_Types].xml",
                    "_rels/.rels",
                    "ppt/presentation.xml",
                    "ppt/_rels/presentation.xml.rels"
            };
            for (String name : requiredEntries) {
                ZipEntry entry = zip.getEntry(name);
                if (entry == null || entry.isDirectory() || entry.getSize() == 0) {
                    throw new IllegalStateException("PPTX缺少有效的OOXML文件：" + name);
                }
            }
            long slideCount = zip.stream()
                    .filter(entry -> entry.getName().matches("ppt/slides/slide\\d+\\.xml"))
                    .count();
            if (slideCount < 1) throw new IllegalStateException("PPTX没有有效页面");
            return Math.toIntExact(slideCount);
        } catch (java.util.zip.ZipException e) {
            throw new IllegalStateException("PPTX不是有效的压缩包格式", e);
        }
    }

    private String buildPptOutline(ResourceGeneratorAgentClient.GeneratedPpt ppt) {
        StringBuilder outline = new StringBuilder();
        for (String title : ppt.outline()) {
            outline.append("# ").append(title).append('\n');
        }
        if (outline.isEmpty()) outline.append("# PPT课件\n");
        outline.append("\n共 ").append(ppt.slideCount()).append(" 页，由资源生成智能体生成真实PPTX文件。");
        return outline.toString();
    }

    private String resolveCodeMode(ResourceGenerateReq req, String subject, String topic) {
        String requested = req.getCodeMode() == null ? "" : req.getCodeMode().trim().toLowerCase(Locale.ROOT);
        if (!requested.isBlank()) {
            if (!Set.of("practice", "demo").contains(requested)) {
                throw new BizException("编程资源codeMode只能是practice或demo");
            }
            return requested;
        }
        // Direct legacy callers get a runnable demo. Workflow callers always
        // provide an explicit mode derived from the path node.
        return SubjectRules.isProgrammingCourse(subject, topic, req.getChapterTitle(), req.getCodeRequirement())
                ? "practice" : "demo";
    }

    private void validateGeneratedContent(String content, String type, int stage, String expectedCodeMode) {
        if (stage != 4 && !"code".equals(type)) return;
        try {
            switch (type) {
                case "video" -> {
                    JsonNode script = objectMapper.readTree(content).path("script");
                    if (!script.isArray() || script.isEmpty()) throw new IllegalArgumentException("视频缺少script");
                }
                case "code" -> {
                    JsonNode code = objectMapper.readTree(content);
                    if (!Set.of("practice", "demo").contains(code.path("mode").asText(""))) {
                        throw new IllegalArgumentException("编程任务mode必须是practice或demo");
                    }
                    if (expectedCodeMode != null && !expectedCodeMode.isBlank()
                            && !expectedCodeMode.equals(code.path("mode").asText(""))) {
                        throw new IllegalArgumentException("编程任务mode与当前路径节点要求不一致，应为" + expectedCodeMode);
                    }
                    if (code.path("starterCode").asText("").isBlank()) throw new IllegalArgumentException("编程任务缺少starterCode");
                    if (!code.path("problem").isObject()) throw new IllegalArgumentException("编程任务缺少problem题目结构");
                    if (!code.path("hints").isArray() || code.path("hints").isEmpty()) throw new IllegalArgumentException("编程任务缺少hints提示");
                    if ("demo".equals(code.path("mode").asText("") ) && code.path("completeCode").asText("").isBlank()) {
                        throw new IllegalArgumentException("演示编程任务缺少completeCode");
                    }
                    if ("practice".equals(code.path("mode").asText(""))
                            && !code.path("starterCode").asText("").matches("(?s).*?(TODO|待完成|pass\\b|NotImplementedError|请补充).*")) {
                        throw new IllegalArgumentException("实践编程任务必须保留核心代码待学生完成");
                    }
                }
                case "mindmap" -> {
                    if (!content.contains("#") && !content.contains("-")) throw new IllegalArgumentException("思维导图层级为空");
                }
                default -> { }
            }
        } catch (Exception e) {
            throw new BizException(502, "资源生成智能体返回格式无效（" + type + "）：" + e.getMessage());
        }
    }

    /**
     * 上传资源文件: 存到 upload-dir, 记录 URL(/static/material/xx)
     */
    public ResourceDTO upload(MultipartFile file, Long userId, String title,
                              String type, String topic, Integer stage, String subject) {
        return upload(file, userId, title, type, topic, stage, subject, null);
    }

    public ResourceDTO upload(MultipartFile file, Long userId, String title,
                              String type, String topic, Integer stage, String subject, String textbook) {
        if (file == null || file.isEmpty()) throw new BizException("上传文件不能为空");
        File dest = null;
        try {
            File dir = new File(uploadDir);
            if (!dir.exists() && !dir.mkdirs()) throw new BizException("上传目录创建失败: " + uploadDir);

            String original = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
            String ext = original.contains(".") ? original.substring(original.lastIndexOf('.')).toLowerCase(Locale.ROOT) : "";
            String safeType = type == null || type.isBlank() ? inferUploadType(ext) : type.toLowerCase(Locale.ROOT);
            int safeStage = stage == null ? 4 : stage;
            if (!List.of(3, 4).contains(safeStage)) throw new BizException("仅初中和高中阶段支持上传学习资源");
            if (!List.of("ppt", "video").contains(safeType)) throw new BizException("初中和高中资源上传仅支持 PPT 或视频");
            if ("ppt".equals(safeType) && !List.of(".ppt", ".pptx").contains(ext)) throw new BizException("PPT 资源必须上传 .ppt 或 .pptx 文件");
            if ("video".equals(safeType) && !List.of(".mp4", ".webm", ".mov", ".m4v", ".avi", ".mkv").contains(ext)) throw new BizException("视频格式不受支持");

            String filename = UUID.randomUUID().toString().replace("-", "") + ext;
            dest = new File(dir, filename);
            file.transferTo(dest);
            String safeSubject = subject == null || subject.isBlank() ? "信息科技" : subject;
            String safeTitle = title == null || title.isBlank() ? original : title;
            String safeTopic = topic == null || topic.isBlank() ? safeTitle : topic;
            String kbId = "upload_" + UUID.randomUUID().toString().replace("-", "");
            String stageLabel = safeStage == 3 ? "初中" : "高中";
            String question = "请从上传资料中检索并提炼与当前学习章节“" + safeTopic
                    + "”相关的事实、概念、例题或操作步骤，用于" + stageLabel + "学习路径、资源规划、课件和练习生成。"
                    + "只返回资料中真实存在且与该章节相关的内容，不得补写无关知识。";
            String resolvedTextbook = resolveTextbook(userId, safeSubject, textbook);
            // Do not index an upload into the knowledge base before its own content has passed review.
            String preliminaryContent = buildUploadedContent(dest, original, safeType, kbId, null);
            contentSafetyService.requirePublishable(userId, "USER_UPLOAD", "UPLOADED_RESOURCE", null,
                    safeTitle + "\n" + safeTopic + "\n" + preliminaryContent,
                    "User-uploaded " + safeType + " teaching material before knowledge-base indexing");
            JsonNode knowledgeSearch = knowledgeSearchAgent.indexAndQuery(dest, kbId, question,
                    safeSubject + " / " + safeTopic, "", userId, safeStage, safeSubject, resolvedTextbook, safeTopic);

            Resource resource = new Resource();
            resource.setUserId(userId);
            resource.setTitle(safeTitle);
            resource.setType(safeType);
            resource.setTopic(safeTopic);
            resource.setSubject(safeSubject);
            resource.setStage(safeStage);
            resource.setTextbook(resolvedTextbook);
            resource.setSource("uploaded");
            String uploadedContent = buildUploadedContent(dest, original, safeType, kbId, knowledgeSearch);
            contentSafetyService.requirePublishable(userId, "USER_UPLOAD_INDEXED", "UPLOADED_RESOURCE", null,
                    safeTitle + "\n" + safeTopic + "\n" + uploadedContent,
                    "User-uploaded " + safeType + " teaching material with knowledge-base extraction");
            resource.setContent(uploadedContent);
            resource.setUrl(urlPrefix + filename);
            resource.setCoverEmoji("ppt".equals(safeType) ? "📊" : "🎬");
            resourceMapper.insert(resource);
            return toDTO(resource);
        } catch (BizException e) {
            if (dest != null) try { Files.deleteIfExists(dest.toPath()); } catch (IOException ignored) { }
            throw e;
        } catch (Exception e) {
            if (dest != null) try { Files.deleteIfExists(dest.toPath()); } catch (IOException ignored) { }
            log.error("文件上传失败", e);
            throw new BizException("文件上传失败: " + e.getMessage());
        }
    }

    private String inferUploadType(String ext) {
        return ".ppt".equals(ext) || ".pptx".equals(ext) ? "ppt" : "video";
    }

    private String resourceSafetyModule(String type) {
        return switch (type) {
            case "ppt" -> "PPT";
            case "video" -> "VIDEO_SCRIPT";
            case "animation" -> "ANIMATION";
            case "mindmap" -> "MINDMAP";
            case "quiz" -> "QUIZ";
            case "code" -> "PROGRAMMING";
            default -> "RESOURCE";
        };
    }

    private String buildUploadedContent(File file, String original, String type, String kbId, JsonNode knowledgeSearch) throws IOException {
        ObjectNode payload = "ppt".equals(type) && file.getName().toLowerCase(Locale.ROOT).endsWith(".pptx") ? extractPptxSlides(file) : objectMapper.createObjectNode();
        if ("ppt".equals(type) && !payload.has("slides")) {
            ObjectNode slide = payload.putArray("slides").addObject();
            slide.put("title", original);
            slide.putArray("points").add("当前为旧版 PPT 文件，可下载原文件查看完整排版。 ");
        }
        payload.put("fileName", original);
        payload.put("knowledgeBaseId", kbId);
        payload.put("knowledgeSearchStatus", knowledgeSearch == null ? "UNAVAILABLE" : "COMPLETED");
        if (knowledgeSearch != null) payload.set("knowledgeSearch", knowledgeSearch);
        if ("video".equals(type)) {
            payload.put("playback", "native");
            payload.put("note", "上传视频直接使用浏览器播放器播放；同名字幕文件会同步进入知识库检索。 ");
        }
        return objectMapper.writeValueAsString(payload);
    }

    private ObjectNode extractPptxSlides(File file) throws IOException {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode slides = root.putArray("slides");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        configureSecureXmlFactory(factory);
        try (ZipFile zip = new ZipFile(file)) {
            List<? extends ZipEntry> entries = zip.stream()
                    .filter(entry -> entry.getName().matches("ppt/slides/slide\\d+\\.xml"))
                    .sorted(Comparator.comparingInt(entry -> slideNumber(entry.getName())))
                    .toList();
            for (ZipEntry entry : entries) {
                List<String> texts = new ArrayList<>();
                try (InputStream input = zip.getInputStream(entry)) {
                    NodeList nodes = factory.newDocumentBuilder().parse(input)
                            .getElementsByTagNameNS("http://schemas.openxmlformats.org/drawingml/2006/main", "t");
                    for (int i = 0; i < nodes.getLength(); i++) {
                        String text = normalizePptText(nodes.item(i).getTextContent());
                        if (!text.isBlank() && (texts.isEmpty() || !text.equals(texts.get(texts.size() - 1)))) texts.add(text);
                    }
                }
                if (texts.isEmpty()) continue;
                ObjectNode slide = slides.addObject();
                String title = texts.get(0);
                slide.put("title", title);
                ArrayNode points = slide.putArray("points");
                for (int i = 1; i < texts.size(); i++) {
                    if (!texts.get(i).equals(title)) points.add(texts.get(i));
                }
            }
        } catch (Exception e) {
            throw new IOException("PPTX 内容解析失败: " + e.getMessage(), e);
        }
        if (slides.isEmpty()) {
            ObjectNode slide = slides.addObject();
            slide.put("title", "上传的 PPT");
            slide.putArray("points").add("当前文件没有提取到可展示的文字，可下载原文件查看。 ");
        }
        return root;
    }

    private void configureSecureXmlFactory(DocumentBuilderFactory factory) {
        try { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); } catch (Exception ignored) {}
        try { factory.setFeature("http://xml.org/sax/features/external-general-entities", false); } catch (Exception ignored) {}
        try { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false); } catch (Exception ignored) {}
        try { factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, ""); } catch (Exception ignored) {}
        try { factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, ""); } catch (Exception ignored) {}
        factory.setExpandEntityReferences(false);
    }

    private int slideNumber(String name) {
        String number = name.replaceFirst(".*slide(\\d+)\\.xml$", "$1");
        try { return Integer.parseInt(number); } catch (NumberFormatException ignored) { return Integer.MAX_VALUE; }
    }

    private String normalizePptText(String value) {
        if (value == null) return "";
        String text = value.replaceAll("\\s+", " ").trim();
        if (text.contains("<a:") || text.contains("<p:") || text.contains("<?xml") || text.length() > 2000) return "";
        return text;
    }

    /** Repairs PPTX records created by the former regex parser without requiring another upload. */
    private void repairUploadedPptContent(Resource resource) {
        if (resource == null || !"uploaded".equals(resource.getSource()) || !"ppt".equals(resource.getType())) return;
        String content = resource.getContent() == null ? "" : resource.getContent();
        String url = resource.getUrl() == null ? "" : resource.getUrl();
        if (!url.toLowerCase(Locale.ROOT).endsWith(".pptx") || (!content.contains("<a:") && !content.contains("<p:"))) return;
        try {
            File source = new File(uploadDir, url.substring(url.lastIndexOf('/') + 1));
            if (!source.isFile()) return;
            ObjectNode repaired = extractPptxSlides(source);
            JsonNode previous = objectMapper.readTree(content);
            if (previous.isObject()) previous.fields().forEachRemaining(entry -> {
                if (!"slides".equals(entry.getKey())) repaired.set(entry.getKey(), entry.getValue());
            });
            String repairedContent = objectMapper.writeValueAsString(repaired);
            resource.setContent(repairedContent);
            resourceMapper.updateContent(resource.getId(), repairedContent);
        } catch (Exception e) {
            log.warn("修复已上传 PPT 内容失败 resourceId={}: {}", resource.getId(), e.getMessage());
        }
    }

    /** Evidence from uploaded materials is appended to the next resource-plan prompt. */
    public String uploadedKnowledgeContext(Long userId, Integer stage, String subject) {
        return uploadedKnowledgeContext(userId, stage, subject, "", "");
    }

    /** Only knowledge matching the active chapter is allowed to influence its path and resource plan. */
    public String uploadedKnowledgeContext(Long userId, Integer stage, String subject, String chapterTitle, String points) {
        StringBuilder context = new StringBuilder();
        String safeSubject = subject == null || subject.isBlank() ? "信息科技" : subject;
        String textbook = resolveTextbook(userId, safeSubject, null);
        for (Resource item : resourceMapper.selectList(userId, null, stage, safeSubject, textbook)) {
            if (!"uploaded".equals(item.getSource())) continue;
            if (!isRelevantUpload(item, chapterTitle, points)) continue;
            context.append("上传资料《").append(item.getTitle()).append("》主题：").append(item.getTopic()).append("\n");
            try {
                JsonNode payload = objectMapper.readTree(item.getContent() == null ? "{}" : item.getContent());
                JsonNode result = payload.path("knowledgeSearch").path("agent_result");
                JsonNode core = result.path("retrieved_core_content");
                if (core.isArray()) for (JsonNode evidence : core) {
                    context.append("- ").append(evidence.path("summary").asText(""))
                            .append("（来源：").append(evidence.path("source_file").asText(item.getTitle())).append("）\n");
                }
                String explanation = result.path("student_friendly_explanation").asText("");
                if (!explanation.isBlank()) context.append("- 检索提炼：").append(explanation).append("\n");
            } catch (Exception ignored) {
                context.append("- 该资料已上传，可结合文件主题使用。\n");
            }
            if (context.length() > 14000) break;
        }
        return context.toString();
    }

    /**
     * 将上传文件转换为可被资源规划智能体选择的候选项。
     * 评分由章节命中 35、知识点覆盖 30、可引用检索证据 20、文件可用性 10、近期上传 5 构成；
     * 低于 70 分不会传给智能体，因此不会在资源列表中展示。
     */
    public List<UploadedResourceCandidate> uploadedPlanningCandidates(Long userId, Integer stage, String subject,
                                                                        String chapterTitle, String points) {
        String safeSubject = subject == null || subject.isBlank() ? "信息科技" : subject;
        String textbook = resolveTextbook(userId, safeSubject, null);
        return resourceMapper.selectList(userId, null, stage, safeSubject, textbook).stream()
                .filter(item -> "uploaded".equals(item.getSource()))
                .filter(item -> List.of("ppt", "video").contains(item.getType()))
                .map(item -> scoreUploadedResource(item, chapterTitle, points))
                .filter(candidate -> candidate.matchScore() >= UPLOADED_RESOURCE_PLAN_THRESHOLD)
                .sorted(Comparator.comparing(UploadedResourceCandidate::matchScore).reversed()
                        .thenComparing(UploadedResourceCandidate::resourceId, Comparator.reverseOrder()))
                .limit(3)
                .toList();
    }

    /** Selected uploads are re-checked at generation time so a forged plan id cannot expose another resource. */
    public ResourceDTO selectedUploadedResource(Long resourceId, Long userId, Integer stage, String subject, String textbook) {
        Resource resource = resourceMapper.selectById(resourceId);
        if (resource == null || !"uploaded".equals(resource.getSource()) || !userId.equals(resource.getUserId())
                || !List.of("ppt", "video").contains(resource.getType())
                || !java.util.Objects.equals(stage, resource.getStage())
                || !java.util.Objects.equals(subject, resource.getSubject())
                || !java.util.Objects.equals(textbook, resource.getTextbook())) {
            throw new BizException("规划中的上传资料已失效或不属于当前课程范围");
        }
        repairUploadedPptContent(resource);
        return toDTO(resource);
    }

    private UploadedResourceCandidate scoreUploadedResource(Resource item, String chapterTitle, String points) {
        String searchable = uploadSearchableText(item);
        String normalizedChapter = normalizeForMatch(chapterTitle);
        String normalizedTitleTopic = normalizeForMatch((item.getTitle() == null ? "" : item.getTitle()) + " "
                + (item.getTopic() == null ? "" : item.getTopic()));
        int chapterScore = !normalizedChapter.isBlank() && normalizedTitleTopic.contains(normalizedChapter) ? 35
                : containsAnyKeyword(normalizedTitleTopic, chapterTitle) ? 25 : 0;
        List<String> pointTokens = splitKnowledgePoints(points);
        long matchedPoints = pointTokens.stream().filter(point -> normalizeForMatch(searchable).contains(normalizeForMatch(point))).count();
        int pointScore = pointTokens.isEmpty() ? 0 : (int) Math.round(30D * matchedPoints / pointTokens.size());
        JsonNode knowledgeSearch = uploadKnowledgeSearch(item);
        int evidenceCount = knowledgeSearch.path("agent_result").path("retrieved_core_content").isArray()
                ? knowledgeSearch.path("agent_result").path("retrieved_core_content").size() : 0;
        int evidenceScore = evidenceCount > 0 ? 20 : (searchable.length() > 80 ? 8 : 0);
        int usabilityScore = item.getUrl() != null && !item.getUrl().isBlank() ? 10 : 0;
        int freshnessScore = item.getCreatedAt() != null && item.getCreatedAt().isAfter(LocalDateTime.now().minusDays(90)) ? 5 : 0;
        Map<String, Integer> breakdown = Map.of(
                "chapterMatch", chapterScore, "knowledgePointCoverage", pointScore,
                "retrievalEvidence", evidenceScore, "fileUsability", usabilityScore, "freshness", freshnessScore);
        int total = chapterScore + pointScore + evidenceScore + usabilityScore + freshnessScore;
        return new UploadedResourceCandidate(item.getId(), item.getType(), cleanSectionTitle(item.getTitle()), item.getTopic(),
                (double) total, breakdown, uploadEvidenceSummary(item, knowledgeSearch));
    }

    private JsonNode uploadKnowledgeSearch(Resource item) {
        try { return objectMapper.readTree(item.getContent() == null ? "{}" : item.getContent()).path("knowledgeSearch"); }
        catch (Exception ignored) { return objectMapper.createObjectNode(); }
    }

    private String uploadSearchableText(Resource item) {
        StringBuilder text = new StringBuilder((item.getTitle() == null ? "" : item.getTitle()) + " "
                + (item.getTopic() == null ? "" : item.getTopic()));
        JsonNode agentResult = uploadKnowledgeSearch(item).path("agent_result");
        JsonNode evidence = agentResult.path("retrieved_core_content");
        if (evidence.isArray()) evidence.forEach(entry -> text.append(' ').append(entry.path("summary").asText("")));
        text.append(' ').append(agentResult.path("student_friendly_explanation").asText(""));
        return text.toString();
    }

    private String uploadEvidenceSummary(Resource item, JsonNode knowledgeSearch) {
        JsonNode evidence = knowledgeSearch.path("agent_result").path("retrieved_core_content");
        if (evidence.isArray() && !evidence.isEmpty()) {
            String summary = evidence.get(0).path("summary").asText("").replaceAll("\\s+", " ").trim();
            return summary.length() > 180 ? summary.substring(0, 180) + "..." : summary;
        }
        return "未提取到可引用正文，仅依据文件名与上传主题评分：" + cleanSectionTitle(item.getTitle());
    }

    private List<String> splitKnowledgePoints(String points) {
        if (points == null || points.isBlank()) return List.of();
        return java.util.Arrays.stream(points.split("[、,，;；/\\n]"))
                .map(String::trim).filter(point -> point.length() >= 2).distinct().toList();
    }

    private boolean containsAnyKeyword(String haystack, String source) {
        return splitKnowledgePoints(source).stream().map(this::normalizeForMatch).anyMatch(token -> haystack.contains(token));
    }

    private String normalizeForMatch(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Punct}，。；：、】【（）()《》]", "");
    }

    private boolean isRelevantUpload(Resource item, String chapterTitle, String points) {
        if (chapterTitle == null || chapterTitle.isBlank()) return true;
        String haystack = ((item.getTitle() == null ? "" : item.getTitle()) + " "
                + (item.getTopic() == null ? "" : item.getTopic())).toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        String chapter = chapterTitle.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        if (haystack.contains(chapter) || (!haystack.isBlank() && chapter.contains(haystack))) return true;
        if (points == null || points.isBlank()) return false;
        for (String point : points.split("[、,，;；/\\n]")) {
            String keyword = point.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
            if (keyword.length() >= 2 && haystack.contains(keyword)) return true;
        }
        return false;
    }

    /**
     * 实体 -> DTO
     */
    private ResourceDTO toDTO(Resource r) {
        ResourceDTO dto = new ResourceDTO();
        dto.setResourceId(r.getId());
        dto.setTitle(cleanSectionTitle(r.getTitle()));
        dto.setType(r.getType());
        dto.setTopic(r.getTopic());
        dto.setSubject(r.getSubject());
        dto.setStage(r.getStage());
        dto.setTextbook(r.getTextbook());
        dto.setChapterId(r.getChapterId());
        dto.setSource(r.getSource());
        dto.setContent(r.getContent());
        dto.setUrl(r.getUrl());
        dto.setCoverEmoji(r.getCoverEmoji());
        dto.setCreatedAt(r.getCreatedAt() == null ? "" : r.getCreatedAt().format(FMT));
        dto.setGeneration(GenerationProvenance.stored(r.getSource()));
        return dto;
    }

    private String resolveTextbook(Long userId, String subject, String requested) {
        if (requested != null && !requested.isBlank()
                && !Set.of("人教版教材", "浙教版教材", "苏科版教材").contains(requested.trim())) {
            return CurriculumScope.normalizeTextbook(requested, subject);
        }
        var user = userMapper.selectById(userId);
        return CurriculumScope.fromRegistration(user == null ? requested : user.getTextbook(),
                user == null ? null : user.getGrade(), subject);
    }

    /** 清理标题中被拼接进去的小节编号，保留完整章节名称。 */
    private String cleanSectionTitle(String value) {
        if (value == null || value.isBlank()) return "未命名资源";
        return value.trim().replaceFirst("\\s*[：:]\\s*(?=\\d+(?:\\.\\d+)*\\b).*", "").trim();
    }

    /** 资源类型 -> 标题后缀 */
    private String typeSuffix(String type) {
        return switch (type) {
            case "ppt" -> " - 课件";
            case "mindmap" -> " - 思维导图";
            case "video" -> " - 教学视频";
            case "code" -> " - 编程实践";
            default -> " - 讲义";
        };
    }

    /** 资源类型 -> 封面表情 */
    private String typeEmoji(String type) {
        return switch (type) {
            case "ppt" -> "📊";
            case "mindmap" -> "🧠";
            case "video" -> "🎬";
            case "code" -> "💻";
            default -> "📘";
        };
    }

    /** Local fallback content for non-PPT resources only. */
    private String mockContent(String topic, int stage, String subject, String type) {
        return switch (type) {
            case "ppt" -> throw new IllegalStateException("PPT资源不允许使用JSON降级内容");
            case "mindmap" -> mockMindmap(topic, subject);
            case "video" -> mockVideo(topic, stage, subject);
            case "code" -> throw new IllegalStateException("编程资源不允许使用本地降级内容");
            default -> mockDoc(topic, stage, subject);
        };
    }

    /** mock 讲义(markdown), 按学段调整讲法、模板化嵌入学科语境 */
    private String mockDoc(String topic, int stage, String subject) {
        return switch (stage) {
            case 1 -> "# " + subject + "小课堂: " + topic + " 🌈\n\n"
                    + "## 今天认识一个新朋友\n\n小朋友, 今天我们在" + subject + "课里认识**" + topic + "**!\n\n"
                    + "## 它是什么呀? 🤔\n\n" + topic + "就像一个有趣的小伙伴, 藏在我们每天的生活里!\n\n"
                    + "## 找一找 🔍\n\n在家里和学校里找一找, 哪里能见到" + topic + "的影子?\n\n"
                    + "## 记住这句话 ⭐\n\n> 多观察多提问, " + subject + "变简单!\n";
            case 2 -> "# " + subject + "讲义: " + topic + "\n\n"
                    + "## 一、是什么\n\n" + topic + "是" + subject + "课的重要内容, 我们先弄清它的规则。\n\n"
                    + "## 二、怎么学(三步法)\n\n1. **看例子**: 先看一个典型例子;\n2. **找规律**: 总结做法和口诀;\n3. **练一练**: 用同类题巩固。\n\n"
                    + "## 三、生活中的联系\n\n想一想, " + topic + "在生活中什么时候用得到?\n\n"
                    + "## 四、练一练\n\n用自己的话把" + topic + "讲给同桌听一遍。\n";
            case 3 -> "# " + subject + "知识讲义: " + topic + "\n\n"
                    + "## 1. 概念定义\n\n" + topic + "是初中" + subject + "的重要知识点, 先准确理解它的定义与适用条件。\n\n"
                    + "## 2. 核心要点\n\n- 是什么: 概念的关键词与边界\n- 为什么: 背后的原理或原因\n- 怎么用: 典型的应用场景\n\n"
                    + "## 3. 典型例题\n\n**例**: 围绕" + topic + "的一道基础题。\n\n**分析**: 先明确已知与所求 → 联系" + topic + "的性质 → 分步推理得到结论。\n\n"
                    + "## 4. 想一想\n\n为什么这样做? 还有没有别的办法? 换个条件结论还成立吗?\n\n"
                    + "## 5. 小结\n\n" + topic + "的学习路线: 概念 → 原理 → 例题 → 变式推理。\n";
            default -> "# " + subject + "专题讲义: " + topic + "\n\n"
                    + "## 一、考点框架\n\n1. 核心概念与定义辨析\n2. 关键方法与解题流程\n3. 典型题型与易错点\n\n"
                    + "## 二、方法剖析\n\n以" + topic + "为例, 解题可归纳为: **审题定位 → 方法选择 → 规范表达** 三个环节, "
                    + "重点掌握每个环节的常见失分点。\n\n"
                    + "## 三、高频题型\n\n- 概念辨析题: 区分相近概念的边界条件\n- 综合应用题: 多知识点组合考查\n- 迁移创新题: 熟悉情境变化下的方法复用\n\n"
                    + "## 四、方法迁移\n\n将" + topic + "与本学科已学专题对比, 归纳通用解题思想, 便于跨题型迁移。\n\n"
                    + "## 五、复盘建议\n\n结合错题本整理本专题易错点, 定期用综合题自测。\n";
        };
    }

    /** mock 视频脚本(JSON: {script:[{scene,narration}]}), 嵌入学科语境 */
    private String mockVideo(String topic, int stage, String subject) {
        String tone = stage <= 2 ? "亲切活泼的" : stage == 3 ? "清晰讲解的" : "严谨归纳的";
        return "{\"script\":["
                + "{\"scene\":\"开场动画\",\"narration\":\"用" + tone + "语气介绍今天" + subject + "课的主题: " + topic + "\"},"
                + "{\"scene\":\"概念演示\",\"narration\":\"通过动画演示" + topic + "的核心概念\"},"
                + "{\"scene\":\"实例演示\",\"narration\":\"展示" + topic + "在" + subject + "学习中的典型应用\"},"
                + "{\"scene\":\"互动提问\",\"narration\":\"暂停视频, 请同学思考一个关键问题\"},"
                + "{\"scene\":\"总结收尾\",\"narration\":\"回顾要点, 布置一个动手小任务\"}]}";
    }

    private String mockMindmap(String topic, String subject) {
        return "# " + subject + "·" + topic + " 思维导图\n\n"
                + "- 核心概念\n  - 定义与条件\n  - 关键性质\n"
                + "- 方法体系\n  - 识别题型\n  - 选择方法\n  - 规范表达\n"
                + "- 易错点\n  - 概念边界\n  - 条件遗漏\n  - 计算与表述\n"
                + "- 迁移应用\n  - 典型例题\n  - 变式训练\n  - 综合应用\n";
    }

}
