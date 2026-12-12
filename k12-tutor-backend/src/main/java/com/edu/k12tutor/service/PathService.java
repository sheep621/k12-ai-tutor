package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.LearningPathAgentClient;
import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.PathDTOs.NodeDTO;
import com.edu.k12tutor.dto.PathDTOs.PathDTO;
import com.edu.k12tutor.dto.PathDTOs.PathGenerateReq;
import com.edu.k12tutor.dto.GenerationDTOs.GenerationMeta;
import com.edu.k12tutor.entity.KnowledgeChapter;
import com.edu.k12tutor.entity.LearningPath;
import com.edu.k12tutor.entity.PathNode;
import com.edu.k12tutor.entity.KnowledgePoint;
import com.edu.k12tutor.entity.User;
import com.edu.k12tutor.mapper.KnowledgeMapper;
import com.edu.k12tutor.mapper.JuniorStateMapper;
import com.edu.k12tutor.mapper.PathMapper;
import com.edu.k12tutor.mapper.UserMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.edu.k12tutor.dto.JuniorDTOs.ResourceItem;
import com.edu.k12tutor.entity.JuniorSubjectState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ============================================================
 * 学习路径服务(自适应闭环)
 * ------------------------------------------------------------
 * 职责:
 *   1. generate: 将学生画像、教材和当前完整章节交给路径智能体，
 *      由智能体在章节知识点白名单内决定学习顺序和资源类型，节点标题固定为知识点名称；
 *      返回越界或不可用时才回退为教材原始顺序。
 *   2. current: 查询用户当前生效路径(无则返回 null)。
 *   3. progress: 更新节点闯关状态 pending/doing/done。
 * ============================================================
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PathService {

    private final PathMapper pathMapper;
    private final KnowledgeMapper knowledgeMapper;
    private final LearningPathAgentClient learningPathAgent;
    private final UserMapper userMapper;
    private final JuniorStateMapper juniorStateMapper;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    /** Runtime provenance cache; after restart old paths are shown as UNKNOWN rather than claimed as AI output. */
    private final Map<Long, GenerationMeta> pathGeneration = new ConcurrentHashMap<>();

    /**
     * 生成学习路径: 智能体优先, 失败降级本地章节路径
     */
    @Transactional
    public PathDTO generate(PathGenerateReq req) {
        int stage = req.getStage() == null ? 3 : req.getStage();
        // 学科缺省"信息科技", 兼容旧调用
        String subject = req.getSubject() == null || req.getSubject().isBlank()
                ? "信息科技" : req.getSubject();
        String goal = req.getGoal() == null || req.getGoal().isBlank()
                ? "完成本学段" + subject + "通识学习" : req.getGoal();
        req.setTextbook(resolveTextbook(req.getUserId(), subject, req.getTextbook()));

        if ((stage <= 2 || stage == 3 || stage == 4) && req.getChapterId() == null) {
            CurriculumScope scope = CurriculumScope.parse(req.getTextbook(), subject);
            List<KnowledgeChapter> firstChapters = knowledgeMapper.selectChaptersByCurriculum(
                    stage, subject, scope.textbook(), scope.grade(), scope.term(), scope.unit());
            if (firstChapters.isEmpty() && req.getTextbook() != null) {
                KnowledgeChapter mentioned = knowledgeMapper.selectChapterMentionedInTextbook(stage, subject, req.getTextbook(), req.getTextbook());
                if (mentioned != null) firstChapters = List.of(mentioned);
            }
            // Exact textbook rows have priority; legacy subject-only catalogs are
            // still valid for a new subject when the detailed TOC is not imported.
            if (firstChapters.isEmpty()) {
                firstChapters = knowledgeMapper.selectGenericChapters(stage, subject);
            }
            if (!firstChapters.isEmpty()) {
                req.setChapterId(firstChapters.get(0).getId());
                req.setChapterTitle(firstChapters.get(0).getTitle());
            }
        }

        // Every path must belong to one complete, validated textbook chapter.
        KnowledgeChapter currentChapter = knowledgeMapper.selectChapterById(req.getChapterId());
        if (currentChapter == null || !stageEquals(currentChapter, stage)
                || !subject.equals(currentChapter.getSubject())
                || (!isGenericChapter(currentChapter) && !req.getTextbook().equals(currentChapter.getTextbook()))) {
            throw new BizException(422, "当前路径章节不属于所选学段、学科或教材");
        }
        req.setChapterTitle(currentChapter.getTitle());
        List<String> pointNames = knowledgeMapper.selectPointsByChapterId(currentChapter.getId())
                .stream().map(KnowledgePoint::getName).toList();
        List<PathNode> nodes;
        try {
            JsonNode agentPlan = learningPathAgent.generate(req.getStudentProfile(), req.getTextbook(), subject,
                    req.getChapterId(), req.getChapterTitle(), pointNames, stage);
            nodes = personalizedChapterPlan(agentPlan, pointNames, currentChapter.getTitle(), stage, subject);
            if ((nodes == null || nodes.isEmpty()) && !GenerationProvenance.isDegraded(learningPathAgent)) {
                log.warn("学习路径智能体首次结果未通过章节白名单校验，正在请求智能体重新规划");
                agentPlan = learningPathAgent.generate(req.getStudentProfile(), req.getTextbook(), subject,
                        req.getChapterId(), req.getChapterTitle(), pointNames, stage);
                nodes = personalizedChapterPlan(agentPlan, pointNames, currentChapter.getTitle(), stage, subject);
            }
        } catch (Exception e) {
            log.error("学习路径智能体调用失败: {}", e.getMessage());
            throw new BizException(502, "学习路径智能体调用失败，请检查智能体服务后重试");
        }
        if (nodes == null || nodes.isEmpty() || GenerationProvenance.isDegraded(learningPathAgent)) {
            throw new BizException(502, "学习路径智能体未返回有效路径，未生成本地替代路径");
        }

        // 3. 归档旧路径, 落新路径与节点
        pathMapper.archiveActiveByStage(req.getUserId(), subject, stage, req.getTextbook());
        LearningPath path = new LearningPath();
        path.setUserId(req.getUserId());
        path.setGoal(goal);
        path.setSubject(subject);
        path.setStage(stage);
        path.setTextbook(req.getTextbook());
        path.setChapterId(req.getChapterId());
        path.setGradeNo(currentChapter.getGradeNo());
        path.setTermName(currentChapter.getTermName());
        path.setUnitNo(currentChapter.getUnitNo());
        path.setStatus("active");
        pathMapper.insertPath(path);
        int seq = 1;
        for (PathNode node : nodes) {
            node.setPathId(path.getId());
            node.setSeq(seq);
            // 第一关默认进行中, 其余待解锁
            node.setStatus(seq == 1 ? "doing" : "pending");
            pathMapper.insertNode(node);
            seq++;
        }
        PathDTO dto = toDTO(path, nodes);
        dto.setChapterId(req.getChapterId());
        dto.setChapterTitle(req.getChapterTitle());
        dto.setTextbook(req.getTextbook());
        GenerationMeta generation = GenerationProvenance.agent(learningPathAgent, "学习路径规划智能体");
        dto.setGeneration(generation);
        pathGeneration.put(path.getId(), generation);
        return dto;
    }

    /**
     * 查询当前生效路径; 无则返回 null (契约: data=null)
     */
    public PathDTO current(Long userId, String subject) {
        return current(userId, subject, null);
    }

    public PathDTO current(Long userId, String subject, Integer stage) {
        String sub = subject == null || subject.isBlank() ? "信息科技" : subject;
        String textbook = resolveTextbook(userId, sub, null);
        LearningPath path = stage == null
                ? pathMapper.selectActiveByUserId(userId, sub, textbook)
                : pathMapper.selectActiveByUserIdAndStage(userId, sub, stage, textbook);
        if (path == null) {
            return null;
        }
        List<PathNode> nodes = pathMapper.selectNodesByPathId(path.getId());
        PathDTO dto = toDTO(path, nodes);
        dto.setGeneration(pathGeneration.getOrDefault(path.getId(), GenerationProvenance.stored("unknown")));
        return dto;
    }

    private String resolveTextbook(Long userId, String subject, String requested) {
        if (requested != null && !requested.isBlank()
                && !Set.of("人教版教材", "浙教版教材", "苏科版教材").contains(requested.trim())) {
            return CurriculumScope.normalizeTextbook(requested, subject);
        }
        User user = userMapper.selectById(userId);
        return CurriculumScope.fromRegistration(user == null ? requested : user.getTextbook(),
                user == null ? null : user.getGrade(), subject);
    }

    private boolean stageEquals(KnowledgeChapter chapter, int stage) {
        return chapter.getStage() != null && chapter.getStage() == stage;
    }

    private boolean isGenericChapter(KnowledgeChapter chapter) {
        return chapter.getTextbook() == null || chapter.getTextbook().isBlank();
    }

    /**
     * 更新节点闯关状态
     */
    @Transactional
    public boolean updateProgress(Long nodeId, String status) {
        if (!List.of("pending", "doing", "done").contains(status)) {
            throw new BizException("状态取值必须为 pending/doing/done");
        }
        PathNode node = pathMapper.selectNodeById(nodeId);
        if (node == null) {
            throw new BizException("学习路径节点不存在");
        }
        if ("done".equals(status) && pathMapper.countPreviousUndone(node.getPathId(), node.getSeq()) > 0) {
            throw new BizException("请按学习路径顺序完成前面的关卡");
        }
        boolean updated = pathMapper.updateNodeStatus(nodeId, status) > 0;
        if (updated && "done".equals(status)) {
            pathMapper.markNodeDoingBySeq(node.getPathId(), node.getSeq() + 1);
        }
        return updated;
    }

    /** User-facing progress updates cannot bypass junior/senior resource completion rules. */
    @Transactional
    public boolean updateProgress(Long userId, Long nodeId, String status) {
        if ("done".equals(status)) validateResourceCompletion(userId, nodeId);
        return updateProgress(nodeId, status);
    }

    private void validateResourceCompletion(Long userId, Long nodeId) {
        PathNode target = pathMapper.selectNodeById(nodeId);
        if (target == null) throw new BizException("学习路径节点不存在");
        LearningPath path = pathMapper.selectPathById(target.getPathId());
        if (path == null || path.getStage() == null || (path.getStage() != 3 && path.getStage() != 4)) return;
        if (userId == null || !userId.equals(path.getUserId())) throw new BizException("无权更新该学习路径");

        JuniorSubjectState state = juniorStateMapper.select(path.getUserId(), path.getSubject(),
                path.getStage(), path.getTextbook());
        if (state == null || !java.util.Objects.equals(state.getPathId(), path.getId())) {
            throw new BizException("当前路径没有对应的学习资源");
        }
        try {
            List<ResourceItem> resources = objectMapper.readValue(
                    state.getResourcesJson() == null ? "[]" : state.getResourcesJson(),
                    new TypeReference<List<ResourceItem>>() {});
            Map<String, Boolean> progress = objectMapper.readValue(
                    state.getProgressJson() == null ? "{}" : state.getProgressJson(),
                    new TypeReference<Map<String, Boolean>>() {});
            List<PathNode> nodes = pathMapper.selectNodesByPathId(path.getId()).stream()
                    .filter(node -> node.getSeq() <= target.getSeq())
                    .toList();
            for (PathNode node : nodes) {
                List<ResourceItem> nodeItems = resources.stream()
                        .filter(item -> java.util.Objects.equals(node.getId(), item.getPathNodeId()))
                        .toList();
                boolean hasLearning = nodeItems.stream().anyMatch(item -> !isPractice(item));
                boolean hasPractice = nodeItems.stream().anyMatch(this::isPractice);
                boolean completed = hasLearning && hasPractice
                        && nodeItems.stream().allMatch(item -> resourceCompleted(item, progress, resources));
                if (!completed) {
                    String scope = node.getId().equals(target.getId()) ? "当前节点" : "前序节点";
                    throw new BizException(scope + "的学习资源和练习尚未全部完成");
                }
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("学习资源进度校验失败");
        }
    }

    private boolean isPractice(ResourceItem item) {
        return "quiz".equals(item.getKind()) || "code".equals(item.getKind());
    }

    private boolean resourceCompleted(ResourceItem item, Map<String, Boolean> progress,
                                      List<ResourceItem> resources) {
        if (Boolean.TRUE.equals(progress.get(item.getResourceKey()))) return true;
        long sameKind = resources.stream()
                .filter(candidate -> java.util.Objects.equals(candidate.getKind(), item.getKind()))
                .count();
        return sameKind == 1 && Boolean.TRUE.equals(progress.get(item.getKind()));
    }

    /**
     * 将智能体计划收敛为当前教材章节的有效节点。
     * 智能体只能调整章节内知识点的学习顺序和资源形态，不能改写、增加、遗漏或替换知识点。
     */
    private List<PathNode> personalizedChapterPlan(JsonNode agentPlan, List<String> chapterPoints,
                                                   String chapterTitle, int stage, String subject) {
        if (agentPlan == null || !agentPlan.path("nodes").isArray()) {
            return null;
        }

        Set<String> allowedPoints = new HashSet<>(chapterPoints == null ? List.of() : chapterPoints);
        if (allowedPoints.isEmpty()) allowedPoints.add(chapterTitle);
        Set<String> usedPoints = new HashSet<>();
        List<PathNode> nodes = new ArrayList<>();
        for (JsonNode raw : agentPlan.path("nodes")) {
            String point = raw.path("knowledge_point").asText(raw.path("knowledgePoint").asText("")).trim();
            if (point.isBlank() && chapterPoints.isEmpty()) point = chapterTitle;
            String resourceType = raw.path("resource_type").asText(raw.path("resourceType").asText("")).trim().toLowerCase();
            if (!allowedPoints.contains(point) || !usedPoints.add(point)
                    || !isAllowedResourceType(resourceType, stage, subject, chapterTitle)) {
                log.warn("学习路径智能体返回越界节点，拒绝写入路径: point={}, type={}", point, resourceType);
                return null;
            }
            PathNode node = new PathNode();
            // 路径节点展示章节知识点；动画、视频、编程等呈现方式只存入 resourceType。
            node.setTitle(point);
            node.setKnowledgePoint(point);
            node.setResourceType(resourceType);
            nodes.add(node);
        }
        // 确保每个教材知识点恰好进入一个节点，避免智能体跳过章节重点。
        if ((chapterPoints != null && !chapterPoints.isEmpty()
                && (nodes.size() != chapterPoints.size() || !usedPoints.containsAll(allowedPoints)))
                || (chapterPoints == null || chapterPoints.isEmpty()) && nodes.isEmpty()) {
            log.warn("学习路径智能体未覆盖当前章节全部知识点，拒绝写入路径");
            return null;
        }
        return nodes;
    }

    private boolean isAllowedResourceType(String type, int stage, String subject, String chapterTitle) {
        if (type == null || type.isBlank()) return false;
        return switch (stage) {
            case 1 -> Set.of("storybook", "game", "quiz").contains(type);
            case 2 -> Set.of("video", "quiz").contains(type);
            case 3 -> Set.of("ppt", "mindmap", "video", "animation", "quiz").contains(type)
                    || (SubjectRules.requiresChapterCode(subject) && "code".equals(type));
            case 4 -> Set.of("ppt", "mindmap", "video", "animation", "quiz").contains(type)
                    || (SubjectRules.requiresChapterCode(subject) && "code".equals(type));
            default -> false;
        };
    }

    /**
     * 实体 -> DTO
     */
    private PathDTO toDTO(LearningPath path, List<PathNode> nodes) {
        List<NodeDTO> nodeDTOs = nodes.stream()
                .map(n -> {
                    // 兼容历史数据：旧 title 可能含“用动画/编程实现”等资源描述。
                    String title = n.getKnowledgePoint() == null || n.getKnowledgePoint().isBlank()
                            ? n.getTitle() : n.getKnowledgePoint();
                    return new NodeDTO(n.getId(), n.getSeq(), title,
                            n.getKnowledgePoint(), n.getResourceType(), n.getStatus());
                })
                .toList();
        PathDTO dto = new PathDTO(path.getId(), path.getGoal(), path.getSubject(), nodeDTOs,
                path.getChapterId(), null, path.getTextbook());
        dto.setGradeNo(path.getGradeNo());
        dto.setTermName(path.getTermName());
        dto.setUnitNo(path.getUnitNo());
        KnowledgeChapter chapter = path.getChapterId() == null ? null : knowledgeMapper.selectChapterById(path.getChapterId());
        if (chapter != null) dto.setChapterTitle(chapter.getTitle());
        return dto;
    }
}
