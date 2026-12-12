package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.ResourcePlanAgentClient;
import com.edu.k12tutor.agent.ResourcePlanAgentClient.JuniorPlan;
import com.edu.k12tutor.agent.ResourcePlanAgentClient.JuniorResourceSpec;
import com.edu.k12tutor.agent.StudyProfileAgentClient;
import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.JuniorDTOs.OnboardingReq;
import com.edu.k12tutor.dto.JuniorDTOs.ProgressReq;
import com.edu.k12tutor.dto.JuniorDTOs.ResourceHistoryBatch;
import com.edu.k12tutor.dto.JuniorDTOs.ResourceItem;
import com.edu.k12tutor.dto.JuniorDTOs.ResourcePlanDTO;
import com.edu.k12tutor.dto.JuniorDTOs.ResourcePlanItem;
import com.edu.k12tutor.dto.JuniorDTOs.StateDTO;
import com.edu.k12tutor.dto.ResourceDTOs.ResourceDTO;
import com.edu.k12tutor.dto.ResourceDTOs.ResourceGenerateReq;
import com.edu.k12tutor.dto.PathDTOs.PathDTO;
import com.edu.k12tutor.dto.PathDTOs.PathGenerateReq;
import com.edu.k12tutor.dto.PathDTOs.NodeDTO;
import com.edu.k12tutor.dto.QuizDTOs.QuizDTO;
import com.edu.k12tutor.dto.QuizDTOs.QuizGenerateReq;
import com.edu.k12tutor.dto.StorybookDTOs.StorybookDTO;
import com.edu.k12tutor.dto.AnimationDTOs.AnimationDTO;
import com.edu.k12tutor.entity.JuniorSubjectState;
import com.edu.k12tutor.entity.KnowledgeChapter;
import com.edu.k12tutor.mapper.JuniorStateMapper;
import com.edu.k12tutor.mapper.KnowledgeMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Qualifier;

/** 小学低年级后台编排器：前一步完成后自动触发下一步。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JuniorWorkflowService {
    private static final List<String> LEARNING_RESOURCE_TYPES = List.of("ppt", "mindmap", "video", "animation");
    private final JuniorStateService stateService;
    private final JuniorStateMapper stateMapper;
    private final KnowledgeMapper knowledgeMapper;
    private final StudyProfileAgentClient profileAgent;
    private final ContentSafetyService contentSafetyService;
    private final ResourcePlanAgentClient resourcePlanAgent;
    private final StorybookService storybookService;
    private final QuizService quizService;
    private final ResourceService resourceService;
    private final AnimationService animationService;
    private final PathService pathService;
    private final EvaluationService evaluationService;
    private final ProfileService profileService;
    @Qualifier("juniorTaskExecutor")
    private final Executor juniorTaskExecutor;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private final Set<String> activeResourcePlans = ConcurrentHashMap.newKeySet();

    public StateDTO submitOnboarding(OnboardingReq req) {
        String subject = stateService.normalizeSubject(req.getSubject());
        String input = buildAnswers(req);
        JuniorSubjectState state = stateService.beginOnboarding(req, input);
        Long userId = state.getUserId();
        int stage = req.getStage() == null ? 1 : req.getStage();
        juniorTaskExecutor.execute(() -> runWorkflow(userId, subject, stage, input));
        return stateService.toDTO(state);
    }

    public StateDTO restartFailedOnboarding(OnboardingReq req) {
        if (req.getUserId() == null) throw new BizException("缺少用户信息");
        int stage = req.getStage() == null ? 1 : req.getStage();
        String subject = stateService.normalizeSubject(req.getSubject());
        JuniorSubjectState state = stateService.find(req.getUserId(), subject, stage);
        return stateService.toDTO(stateService.restartFailedOnboarding(state));
    }

    public void runAsync(Long userId, String subject, int stage, String answers) {
        juniorTaskExecutor.execute(() -> runWorkflow(userId, subject, stage, answers));
    }

    public boolean updateSupplementalProfileAsync(Long userId, String subject, int stage, String answers) {
        Set<String> provided = ProfileDimensionMerge.providedDimensions(answers);
        if (provided.isEmpty()) return false;
        JuniorSubjectState state = stateService.find(userId, subject, stage);
        if (state == null || state.getProfileJson() == null || state.getProfileJson().isBlank()) return false;
        juniorTaskExecutor.execute(() -> updateSupplementalProfile(userId, subject, stage, answers));
        return true;
    }

    /** Resume a confirmed plan after an application restart without regenerating completed items. */
    public void recoverInterruptedResourceGeneration(Long userId, String subject, int stage) {
        if (stage != 3 && stage != 4) return;
        String normalizedSubject = stateService.normalizeSubject(subject);
        JuniorSubjectState state = stateService.find(userId, normalizedSubject, stage);
        if (state == null || !"RESOURCE_GENERATING".equals(state.getWorkflowStage())) return;
        ResourcePlanDTO plan = stateService.resourcePlan(state);
        if (plan == null || !"CONFIRMED".equals(plan.getStatus()) || plan.getPlanId() == null) return;
        if (activeResourcePlans.contains(resourceTaskKey(userId, normalizedSubject, stage, plan.getPlanId()))) return;
        ensureRecommendationScores(plan);
        state.setResourcePlanJson(stateService.write(plan));
        state.setWorkflowMessage("检测到上次生成被中断，正在从未完成的资源继续生成");
        stateService.save(state);
        scheduleConfirmedResourceGeneration(userId, normalizedSubject, stage, plan.getPlanId());
    }

    private void updateSupplementalProfile(Long userId, String subject, int stage, String answers) {
        Set<String> provided = ProfileDimensionMerge.providedDimensions(answers);
        if (provided.isEmpty()) {
            log.info("补充画像未包含非空的标准维度，保留原画像 userId={} subject={}", userId, subject);
            return;
        }
        JuniorSubjectState state = stateService.find(userId, subject, stage);
        if (state == null || state.getProfileJson() == null || state.getProfileJson().isBlank()) return;
        try {
            String stageLabel = stage == 4 ? "高中" : "初中";
            String prompt = "这是一次已有画像的补充更新。\n学段：" + stageLabel
                    + "\n学科：" + subject
                    + "\n原画像：\n" + state.getProfileJson()
                    + "\n本次补充：\n" + answers
                    + "\n仅依据本次非空维度修正对应分数和点评；其他维度必须沿用原画像，不得重新评判。";
            String generated = profileAgent.generate(prompt, stage);
            if (generated == null || generated.isBlank() || GenerationProvenance.isDegraded(profileAgent)) {
                log.warn("补充画像智能体未返回可用结果，保留原画像 userId={} subject={}", userId, subject);
                return;
            }
            String merged = ProfileDimensionMerge.merge(
                    objectMapper, state.getProfileJson(), generated, provided);
            contentSafetyService.requirePublishable(userId, "STUDENT_PROFILE", "STUDENT_PROFILE", null, merged,
                    "Partial K12 profile update; blank dimensions retain their previous scores");
            state.setProfileJson(merged);
            stateService.save(state);
            log.info("补充画像更新完成 userId={} subject={} dimensions={}", userId, subject, provided);
        } catch (Exception e) {
            log.error("补充画像更新失败，已保留原画像 userId={} subject={}", userId, subject, e);
        }
    }

    public StateDTO regenerateHighSchool(OnboardingReq req) {
        int stage = req.getStage() == null ? 4 : req.getStage();
        if (stage == 3) {
            String subject = stateService.normalizeSubject(req.getSubject());
            JuniorSubjectState state = stateService.find(req.getUserId(), subject, stage);
            if (state == null) throw new BizException("当前学科状态不存在");
            state.setWorkflowStage("PROFILE_GENERATING");
            state.setWorkflowMessage("正在重新调用初中学习画像、路径和资源智能体");
            stateService.save(state);
            runAsync(req.getUserId(), subject, stage, state.getProfileJson() == null ? "" : state.getProfileJson());
            return stateService.toDTO(state);
        }
        return planHighSchoolResources(req);
    }

    /** 参考 ai-tutor：只生成待确认的资源策划方案，不改画像、路径或现有资源。 */
    public StateDTO planHighSchoolResources(OnboardingReq req) {
        if (req.getUserId() == null) throw new BizException("缺少用户信息");
        int stage = req.getStage() == null ? 4 : req.getStage();
        if (stage != 3 && stage != 4) throw new BizException("该操作仅用于初中或高中资源生成");
        String subject = stateService.normalizeSubject(req.getSubject());
        JuniorSubjectState state = stateService.find(req.getUserId(), subject, stage);
        if (state == null || state.getOnboardingCompleted() == null || state.getOnboardingCompleted() != 1) {
            throw new BizException("请先完成当前学科的首次学习画像引导");
        }
        if (List.of("PROFILE_GENERATING", "PATH_GENERATING", "RESOURCE_PLANNING", "RESOURCE_GENERATING").contains(state.getWorkflowStage())) {
            throw new BizException("智能体正在生成当前章节方案，请稍候");
        }
        if (state.getChapterId() == null || state.getChapterTitle() == null || state.getPathId() == null) {
            throw new BizException("当前章节学习路径尚未生成，请先完成首次引导");
        }
        String previousStage = state.getWorkflowStage();
        String previousMessage = state.getWorkflowMessage();
        state.setWorkflowStage("RESOURCE_PLANNING");
        state.setWorkflowMessage("正在根据当前画像和学习路径策划新资源方案");
        stateService.save(state);
        try {
            KnowledgeChapter chapter = knowledgeMapper.selectChapterById(state.getChapterId());
            if (chapter == null) throw new BizException("当前教材章节不存在");
            String points = highSchoolKnowledgePoints(chapter);
            String profile = state.getProfileJson() == null ? "" : state.getProfileJson();
            CurriculumScope scope = CurriculumScope.parse(state.getTextbook(), subject);
            String textbook = scope.textbook();
            if (!textbook.equals(state.getTextbook())) {
                state.setTextbook(textbook);
                stateService.save(state);
            }
            String uploadedContext = resourceService.uploadedKnowledgeContext(
                    req.getUserId(), stage, subject, chapter.getTitle(), points);
            List<ResourceService.UploadedResourceCandidate> uploadedCandidates = resourceService.uploadedPlanningCandidates(
                    req.getUserId(), stage, subject, chapter.getTitle(), points);
            PathDTO currentPath = pathService.current(req.getUserId(), subject, stage);
            if (currentPath == null || currentPath.getNodes() == null || currentPath.getNodes().isEmpty()) {
                throw new BizException("当前章节学习路径不存在，无法生成节点资源");
            }
            String planProfile = profile + "\n当前教材：" + textbook + "\n当前完整章节：" + chapter.getTitle() + "\n章节知识点：" + points
                    + (uploadedContext.isBlank() ? "" : "\n上传资料知识库检索依据（必须优先融入资源规划）：\n" + uploadedContext);
            JuniorPlan agentPlan = stage == 3
                    ? resourcePlanAgent.generateJuniorHigh(planProfile, textbook + " / " + subject + " / " + chapter.getTitle(), points,
                    "完成当前完整章节的学习、练习与评估", subject, currentPath.getNodes(), uploadedCandidates)
                    : resourcePlanAgent.generateHighSchool(planProfile, textbook + " / " + subject + " / " + chapter.getTitle(), points,
                    "完成当前完整章节的学习、练习与评估", subject, currentPath.getNodes(), uploadedCandidates);
            if (stage == 4) requireHighSchoolAgentPlan(agentPlan, subject);
            List<JuniorResourceSpec> specs = stage == 3
                    ? normalizeJuniorHighResourceSequence(agentPlan, chapter.getTitle(), points, subject)
                    : normalizeHighSchoolResourceSequence(agentPlan, chapter.getTitle(), subject, points);
            specs = appendSelectedUploadedSpecs(specs, agentPlan, uploadedCandidates);
            specs = bindSpecsToPath(specs, currentPath, chapter.getTitle(), subject);
            boolean degradedPlan = agentPlan == null || GenerationProvenance.isDegraded(resourcePlanAgent);
            JuniorPlan safePlan = degradedPlan
                    ? new JuniorPlan(GenerationProvenance.fallbackNotice(
                            GenerationProvenance.fallback(resourcePlanAgent, "学习资源规划智能体", "").getFallbackReason())
                            + "本地章节资源兜底方案", specs)
                    : agentPlan;
            ResourcePlanDTO plan = buildHighSchoolPlan(safePlan, specs, textbook, subject, chapter.getTitle(), points, "DRAFT");
            plan.setGeneration(degradedPlan
                    ? GenerationProvenance.fallback(resourcePlanAgent, "学习资源规划智能体", "")
                    : GenerationProvenance.agent(resourcePlanAgent, "学习资源规划智能体"));
            state.setResourcePlanJson(objectMapper.writeValueAsString(plan));
            state.setWorkflowStage("PLAN_READY");
            state.setWorkflowMessage((stage == 3 ? "初中" : "高中") + "资源策划方案已生成，请确认后生成新资源");
            stateService.save(state);
            return stateService.toDTO(state);
        } catch (BizException e) {
            state.setWorkflowStage(previousStage);
            state.setWorkflowMessage(previousMessage);
            stateService.save(state);
            throw e;
        } catch (Exception e) {
            log.error("高中资源策划失败 userId={} subject={}", req.getUserId(), subject, e);
            state.setWorkflowStage(previousStage);
            state.setWorkflowMessage(previousMessage);
            stateService.save(state);
            throw new BizException(502, "资源策划失败：" + e.getMessage());
        }
    }

    /** 确认 DRAFT 方案后立即返回，资源在后台生成，旧批次仅在成功切换时归档。 */
    public StateDTO confirmHighSchoolResourcePlan(OnboardingReq req) {
        if (req.getUserId() == null) throw new BizException("缺少用户信息");
        String subject = stateService.normalizeSubject(req.getSubject());
        int stage = req.getStage() == null ? 4 : req.getStage();
        if (stage != 3 && stage != 4) throw new BizException("该操作仅用于初中或高中资源生成");
        JuniorSubjectState state = stateService.find(req.getUserId(), subject, stage);
        if (state == null) throw new BizException("当前学科状态不存在");
        ResourcePlanDTO plan = stateService.resourcePlan(state);
        if (plan == null || !"DRAFT".equals(plan.getStatus())) {
            throw new BizException("当前没有等待确认的资源策划方案");
        }
        if (plan.getItems() == null || plan.getItems().isEmpty()) throw new BizException("资源策划方案为空，请重新策划");
        plan.setStatus("CONFIRMED");
        plan.setConfirmedAt(LocalDateTime.now());
        ensureRecommendationScores(plan);
        prepareGenerationCalls(plan);
        state.setResourcePlanJson(stateService.write(plan));
        state.setWorkflowStage("RESOURCE_GENERATING");
        state.setWorkflowMessage("方案已确认，正在后台生成新的完整资源包。学习资源生成时间较长，大概要十分钟以上，请耐心等待");
        stateService.save(state);
        Long userId = state.getUserId();
        String planId = plan.getPlanId();
        scheduleConfirmedResourceGeneration(userId, subject, stage, planId);
        return stateService.toDTO(state);
    }

    private void scheduleConfirmedResourceGeneration(Long userId, String subject, int stage, String planId) {
        String taskKey = resourceTaskKey(userId, subject, stage, planId);
        if (!activeResourcePlans.add(taskKey)) return;
        juniorTaskExecutor.execute(() -> {
            try {
                generateConfirmedHighSchoolResources(userId, subject, stage, planId);
            } finally {
                activeResourcePlans.remove(taskKey);
            }
        });
    }

    private String resourceTaskKey(Long userId, String subject, int stage, String planId) {
        return userId + "|" + stage + "|" + subject + "|" + planId;
    }

    /** 将旧版不足四个节点的高年级路径在后台自动升级，不要求学生重新完成画像问答。 */
    public StateDTO ensureSeniorMinimumResources(Long userId, String subject) {
        String normalizedSubject = stateService.normalizeSubject(subject);
        JuniorSubjectState state = stateService.find(userId, normalizedSubject, 2);
        if (state == null || state.getOnboardingCompleted() == null || state.getOnboardingCompleted() != 1) {
            return state == null ? null : stateService.toDTO(state);
        }
        List<ResourceItem> current = stateService.resources(state);
        boolean canRegenerate = "READY".equals(state.getWorkflowStage()) || "FAILED".equals(state.getWorkflowStage());
        if (current.size() >= 4 || !canRegenerate) return stateService.toDTO(state);

        String profileInput = state.getProfileJson() == null ? "" : state.getProfileJson();
        state.setWorkflowStage("RESOURCE_GENERATING");
        state.setWorkflowMessage("正在将本章节学习资源补充到至少4个");
        stateService.save(state);
        juniorTaskExecutor.execute(() -> runSeniorWorkflow(userId, normalizedSubject, profileInput));
        return stateService.toDTO(state);
    }

    private void runWorkflow(Long userId, String subject, int stage, String answers) {
        JuniorSubjectState state = stateService.find(userId, subject, stage);
        if (state == null) return;
        if (stage == 2) {
            runSeniorWorkflow(userId, subject, answers);
            return;
        }
        if (stage == 4) {
            runHighSchoolWorkflow(userId, subject, answers);
            return;
        }
        if (stage == 3) {
            runJuniorHighWorkflow(userId, subject, answers);
            return;
        }
        try {
            String profileJson = profileAgent.generate("学段: 小学低年级\n学科: " + subject + "\n教材: " + state.getTextbook() + "\n" + answers, 1);
            if (profileJson == null || profileJson.isBlank()) profileJson = fallbackProfile(answers);
            contentSafetyService.requirePublishable(userId, "STUDENT_PROFILE", "STUDENT_PROFILE", null, profileJson,
                    "K12 student profile generated from onboarding answers");
            state.setProfileJson(profileJson);
            state.setWorkflowStage("PATH_GENERATING");
            state.setWorkflowMessage("正在根据画像和教材章节规划学习路径");
            stateService.save(state);

            List<KnowledgeChapter> chapters = curriculumChapters(stage, subject,
                    CurriculumScope.parse(state.getTextbook(), subject), answers);
            if (chapters.isEmpty()) throw new IllegalStateException("没有可用教材章节");
            int chapterIndex = Math.max(0, (state.getChapterSeq() == null ? 1 : state.getChapterSeq()) - 1);
            if (chapterIndex >= chapters.size()) {
                state.setWorkflowStage("COMPLETED");
                state.setWorkflowMessage("本学科教材章节已全部学习完成");
                state.setResourcesJson("[]");
                state.setProgressJson("{}");
                stateService.save(state);
                return;
            }
            KnowledgeChapter chapter = chapters.get(chapterIndex);
            state.setChapterId(chapter.getId());
            state.setChapterTitle(chapter.getTitle());
            String points = knowledgeMapper.selectPointsByChapterId(chapter.getId()).stream().map(p -> p.getName()).reduce((a, b) -> a + "、" + b).orElse(chapter.getTitle());
            String planProfile = state.getProfileJson() + "\n当前教材章节: " + state.getTextbook() + " / " + chapter.getTitle();

            // 严格串行：画像完成后先规划当前完整章节的学习路径。
            PathGenerateReq pathReq = new PathGenerateReq();
            pathReq.setUserId(userId); pathReq.setStage(stage); pathReq.setSubject(subject); pathReq.setGoal(chapter.getTitle());
            pathReq.setChapterId(chapter.getId()); pathReq.setChapterTitle(chapter.getTitle()); pathReq.setTextbook(state.getTextbook()); pathReq.setStudentProfile(planProfile);
            PathDTO path = pathService.generate(pathReq);
            state.setPathId(path.getPathId()); state.setWorkflowStage("RESOURCE_PLANNING"); state.setWorkflowMessage("学习路径已完成，正在规划本章节资源"); stateService.save(state);

            // 路径规划完成后再调用资源规划智能体，结果只允许决定 storybook/game 两种资源。
            JuniorPlan resourcePlan = resourcePlanAgent.generateJunior(
                    planProfile,
                    state.getTextbook() + "·" + subject + "·" + chapter.getTitle(),
                    points,
                    "为当前学习路径的每个节点生成一组绘本和练习小游戏，完成后才能结束该节点",
                    path.getNodes());
            state.setWorkflowStage("RESOURCE_GENERATING");
            state.setWorkflowMessage("资源规划已完成，正在按顺序生成绘本和练习小游戏学习链");
            stateService.save(state);

            List<JuniorResourceSpec> specs = bindLowGradeSpecsToPath(resourcePlan, path, chapter.getTitle());
            List<ResourceItem> resources = new ArrayList<>();
            for (int i = 0; i < specs.size(); i += 2) {
                int pairIndex = (i / 2) + 1;
                NodeDTO node = path.getNodes().get(i / 2);
                ResourceItem book = generateStorybook(userId, stage, subject, chapter, specs.get(i), i + 1, pairIndex);
                ResourceItem game = generateGame(userId, stage, subject, chapter, specs.get(i + 1), i + 2, pairIndex);
                attachPathNode(book, node);
                attachPathNode(game, node);
                resources.add(book);
                resources.add(game);
            }
            state.setResourcesJson(objectMapper.writeValueAsString(resources));
            state.setProgressJson("{}");
            state.setChapterPinyin(JuniorPinyinService.toPinyin(chapter.getTitle()));
            state.setChapterCardJson(objectMapper.writeValueAsString(JuniorChapterCardService.create(chapter.getTitle(), state.getChapterPinyin(), subject)));
            state.setWorkflowStage("READY"); state.setWorkflowMessage("本章节学习资源已准备好"); stateService.save(state);
        } catch (Exception e) {
            log.error("小学低年级后台编排失败 userId={} subject={}", userId, subject, e);
            state.setWorkflowStage("FAILED"); state.setWorkflowMessage(failureMessage("小学低年级", state, e)); stateService.save(state);
        }
    }

    private List<KnowledgeChapter> curriculumChapters(int stage, String subject, CurriculumScope scope, String answer) {
        if (scope == null || scope.textbook() == null || scope.textbook().isBlank()) {
            return knowledgeMapper.selectGenericChapters(stage, subject);
        }
        List<KnowledgeChapter> scoped = knowledgeMapper.selectChaptersByCurriculum(
                stage, subject, scope.textbook(), scope.grade(), scope.term(), scope.unit());
        if (!scoped.isEmpty()) return scoped;
        if (answer != null && !answer.isBlank()) {
            KnowledgeChapter mentioned = knowledgeMapper.selectChapterMentionedInTextbook(
                    stage, subject, scope.textbook(), answer);
            if (mentioned != null) return List.of(mentioned);
        }
        // Exact textbook rows above always win. Generic rows keep onboarding
        // usable for subjects whose detailed textbook TOC is not imported yet.
        return knowledgeMapper.selectGenericChapters(stage, subject);
    }

    private void runSeniorWorkflow(Long userId, String subject, String answers) {
        JuniorSubjectState state = stateService.find(userId, subject, 2);
        if (state == null) return;
        try {
            CurriculumScope scope = CurriculumScope.parse(state.getTextbook(), subject);
            String textbook = scope.textbook();
            if (!textbook.equals(state.getTextbook())) {
                state.setTextbook(textbook);
                stateService.save(state);
            }
            String profileJson;
            try {
                profileJson = profileAgent.generate("学段：小学高年级\n学科：" + subject + "\n教材：" + textbook + "\n" + answers, 2);
            } catch (Exception e) {
                log.warn("高年级画像智能体不可用，使用问答原文作为画像输入: {}", e.getMessage());
                profileJson = null;
            }
            if (profileJson == null || profileJson.isBlank()) profileJson = fallbackProfile(answers);
            contentSafetyService.requirePublishable(userId, "STUDENT_PROFILE", "STUDENT_PROFILE", null, profileJson,
                    "K12 student profile generated from onboarding answers");
            state.setProfileJson(profileJson);
            state.setWorkflowStage("PATH_GENERATING");
            state.setWorkflowMessage("正在根据当前学习画像和教材章节规划学习路径");
            stateService.save(state);

            List<KnowledgeChapter> chapters = curriculumChapters(2, subject, scope, answers);
            if (chapters.isEmpty()) throw new IllegalStateException("没有可用教材章节");
            int chapterIndex = Math.max(0, (state.getChapterSeq() == null ? 1 : state.getChapterSeq()) - 1);
            if (chapterIndex >= chapters.size()) {
                state.setWorkflowStage("COMPLETED");
                state.setWorkflowMessage("本学科教材章节已全部学习完成");
                state.setResourcesJson("[]");
                stateService.save(state);
                return;
            }
            KnowledgeChapter chapter = chapters.get(chapterIndex);
            state.setChapterId(chapter.getId());
            state.setChapterTitle(chapter.getTitle());
            String points = highSchoolKnowledgePoints(chapter);
            String planProfile = profileJson + "\n当前教材章节：" + textbook + " / " + chapter.getTitle();

            PathGenerateReq pathReq = new PathGenerateReq();
            pathReq.setUserId(userId); pathReq.setStage(2); pathReq.setSubject(subject); pathReq.setGoal(chapter.getTitle());
            pathReq.setChapterId(chapter.getId()); pathReq.setChapterTitle(chapter.getTitle()); pathReq.setTextbook(textbook); pathReq.setStudentProfile(planProfile);
            PathDTO path = pathService.generate(pathReq);
            state.setPathId(path.getPathId());
            state.setWorkflowStage("RESOURCE_PLANNING");
            state.setWorkflowMessage("学习路径已完成，正在规划本章节视频和配套练习");
            stateService.save(state);

            JuniorPlan resourcePlan = resourcePlanAgent.generateSenior(planProfile,
                    textbook + " / " + subject + " / " + chapter.getTitle(), points,
                    "为每个学习路径节点生成教学视频和配套练习", path.getNodes());
            List<JuniorResourceSpec> specs = bindSeniorSpecsToPath(resourcePlan, path, chapter.getTitle());
            state.setWorkflowStage("RESOURCE_GENERATING");
            state.setWorkflowMessage("正在按学习路径节点生成教学视频和配套练习");
            stateService.save(state);
            List<ResourceItem> resources = new ArrayList<>();
            int sequence = 1;
            for (int i = 0; i < specs.size(); i += 2) {
                NodeDTO node = path.getNodes().get(i / 2);
                JuniorResourceSpec videoSpec = specs.get(i);
                JuniorResourceSpec quizSpec = specs.get(i + 1);
                String videoTopic = videoSpec.topic();
                ResourceGenerateReq req = new ResourceGenerateReq();
                req.setUserId(userId); req.setStage(2); req.setSubject(subject); req.setTopic(videoTopic); req.setType("video");
                ResourceDTO video = generateWithSafetyRetry("教学视频", () -> resourceService.generate(req));
                ResourceItem videoItem = baseResource(chapter, "video", videoTopic, sequence++, i / 2 + 1);
                videoItem.setResourceId(video.getResourceId()); videoItem.setTitle(cleanSectionTitle(video.getTitle())); videoItem.setData(video);
                attachPathNode(videoItem, node);
                resources.add(videoItem);

                QuizGenerateReq quizReq = new QuizGenerateReq(); quizReq.setUserId(userId); quizReq.setStage(2);
                quizReq.setSubject(subject); quizReq.setTextbook(textbook); quizReq.setChapterId(chapter.getId());
                quizReq.setTopic(quizSpec.topic()); quizReq.setCount(5);
                QuizDTO quiz = generateWithSafetyRetry("配套练习", () -> quizService.generate(quizReq));
                ResourceItem quizItem = baseResource(chapter, "quiz", quizSpec.topic(), sequence++, i / 2 + 1);
                quizItem.setQuizId(quiz.getQuizId()); quizItem.setTitle(cleanSectionTitle(quiz.getTitle())); quizItem.setData(quiz);
                attachPathNode(quizItem, node);
                resources.add(quizItem);
            }
            // 先持久化已生成的视频和练习，后续卡片生成异常时也不丢资源。
            state.setResourcesJson(objectMapper.writeValueAsString(resources));
            state.setProgressJson("{}");
            stateService.save(state);
            state.setChapterPinyin("");
            state.setChapterCardJson(objectMapper.writeValueAsString(JuniorChapterCardService.create(chapter.getTitle(), "", subject)));
            state.setWorkflowStage("READY");
            state.setWorkflowMessage("本章节学习资源已准备好");
            stateService.save(state);
        } catch (Exception e) {
            log.error("小学高年级后台编排失败 userId={} subject={}", userId, subject, e);
            state.setWorkflowStage("FAILED");
            state.setWorkflowMessage("生成暂时失败，请刷新后重试");
            stateService.save(state);
        }
    }

    private String highSchoolKnowledgePoints(KnowledgeChapter chapter) {
        List<String> names = knowledgeMapper.selectPointsByChapterId(chapter.getId()).stream().map(p -> p.getName()).toList();
        return names.isEmpty() ? chapter.getTitle() : String.join("、", names);
    }

    private ResourcePlanDTO buildHighSchoolPlan(JuniorPlan agentPlan, List<JuniorResourceSpec> specs,
                                                 String textbook, String subject, String chapterTitle,
                                                 String points, String status) {
        ResourcePlanDTO plan = new ResourcePlanDTO();
        plan.setPlanId(UUID.randomUUID().toString());
        plan.setStatus(status);
        plan.setCourseName(textbook + " / " + subject + " / " + chapterTitle);
        plan.setTargetKnowledgePoints(points);
        plan.setLearningObjectives("完成当前完整章节的学习、练习与评估");
        plan.setRawResult(agentPlan.result());
        plan.setGeneration(GenerationProvenance.agent(resourcePlanAgent, "学习资源规划智能体"));
        List<ResourcePlanItem> items = new ArrayList<>();
        for (int index = 0; index < specs.size(); index++) {
            JuniorResourceSpec spec = specs.get(index);
            ResourcePlanItem item = new ResourcePlanItem();
            item.setPathNodeId(spec.pathNodeId());
            item.setNodeRole(isPracticeType(spec.type()) ? "practice" : "learning");
            item.setType(spec.type());
            item.setTopic(spec.topic());
            item.setTitle(cleanSectionTitle(spec.title()));
            item.setReason(spec.reason());
            item.setDifficulty(spec.difficulty());
            item.setOrderNum(spec.orderNum());
            item.setScore(recommendationScore(spec.score(), index / 2, isPracticeType(spec.type())));
            item.setUploadedResourceId(spec.uploadedResourceId());
            item.setUploadedMatchScore(spec.uploadedMatchScore());
            item.setSource(spec.uploadedResourceId() == null ? "agent-generated" : "uploaded");
            item.setObjective(spec.objective());
            item.setCodeMode(spec.codeMode());
            item.setDestination(List.of("quiz", "code").contains(spec.type()) ? "练习测试" : "资源中心");
            items.add(item);
        }
        plan.setItems(items);
        plan.setCreatedAt(LocalDateTime.now());
        return plan;
    }

    private void ensureRecommendationScores(ResourcePlanDTO plan) {
        if (plan == null || plan.getItems() == null) return;
        for (int index = 0; index < plan.getItems().size(); index++) {
            ResourcePlanItem item = plan.getItems().get(index);
            Double score = item.getScore();
            if (score == null || !Double.isFinite(score) || score <= 0) {
                item.setScore(recommendationScore(null, index / 2, isPracticeType(item.getType())));
            } else {
                item.setScore(Math.max(0, Math.min(1, score)));
            }
        }
    }

    private boolean isPracticeType(String type) {
        return "quiz".equals(type) || "code".equals(type);
    }

    private List<JuniorResourceSpec> planSpecs(ResourcePlanDTO plan) {
        List<JuniorResourceSpec> specs = new ArrayList<>();
        if (plan != null && plan.getItems() != null) {
            for (ResourcePlanItem item : plan.getItems()) {
                specs.add(new JuniorResourceSpec(item.getType(), item.getTopic(), item.getTitle(),
                        item.getReason(), item.getDifficulty(), item.getOrderNum(), item.getScore(), item.getObjective(), item.getPathNodeId(),
                        item.getUploadedResourceId(), item.getUploadedMatchScore()));
            }
        }
        return specs;
    }

    private List<ResourceItem> generateHighSchoolResources(Long userId, String subject, KnowledgeChapter chapter,
                                                            String points, List<JuniorResourceSpec> specs, String planId,
                                                            ResourcePlanDTO plan, JuniorSubjectState state) {
        List<ResourceItem> resources = new ArrayList<>();
        int stage = state.getStage() == null ? 4 : state.getStage();
        int sequence = 1;
        for (JuniorResourceSpec spec : specs) {
            String kind = spec.type();
            String topic = spec.topic() == null || spec.topic().isBlank() ? chapter.getTitle() : spec.topic();
            ResourcePlanItem call = plan.getItems().get(sequence - 1);
            ResourceItem resumed = restoreCompletedPlanItem(userId, chapter, planId, sequence, kind, topic, call);
            if (resumed != null) {
                resources.add(resumed);
                sequence++;
                continue;
            }
            call.setGenerationStatus("RUNNING");
            call.setGenerationMessage("正在调用" + call.getAgentName());
            call.setStartedAt(LocalDateTime.now());
            state.setResourcePlanJson(stateService.write(plan));
            state.setWorkflowMessage("正在生成第 " + sequence + "/" + specs.size() + " 项：" + call.getTitle());
            stateService.save(state);
            ResourceItem item;
            try {
                if (spec.uploadedResourceId() != null) {
                    ResourceDTO uploaded = resourceService.selectedUploadedResource(spec.uploadedResourceId(), userId, stage,
                            subject, state.getTextbook());
                    if (!kind.equals(uploaded.getType())) {
                        throw new IllegalStateException("规划上传资料类型与资源类型不一致");
                    }
                    item = baseResource(chapter, kind, topic, sequence, 1);
                    item.setResourceId(uploaded.getResourceId()); item.setTitle(cleanSectionTitle(uploaded.getTitle())); item.setData(uploaded);
                } else if ("quiz".equals(kind)) {
                    QuizGenerateReq quizReq = new QuizGenerateReq();
                    quizReq.setUserId(userId); quizReq.setStage(stage); quizReq.setSubject(subject); quizReq.setTextbook(state.getTextbook()); quizReq.setChapterId(chapter.getId());
                    quizReq.setTopic(chapter.getTitle() + "：" + points); quizReq.setCount(8);
                    QuizDTO quiz = generateWithSafetyRetry("节点练习", () -> quizService.generate(quizReq));
                    item = baseResource(chapter, kind, topic, sequence, 1);
                    item.setQuizId(quiz.getQuizId()); item.setTitle(cleanSectionTitle(quiz.getTitle())); item.setData(quiz);
                } else if ("animation".equals(kind)) {
                    AnimationDTO animation = generateWithSafetyRetry("教学动画",
                            () -> animationService.generate(userId, topic, stage, subject,
                                    state.getTextbook(), chapter.getId()));
                    item = baseResource(chapter, kind, topic, sequence, 1);
                    item.setResourceId(animation.getResourceId()); item.setTitle(cleanSectionTitle(animation.getTitle())); item.setData(animation);
                } else {
                    ResourceGenerateReq req = new ResourceGenerateReq();
                    req.setUserId(userId); req.setStage(stage); req.setSubject(subject); req.setTextbook(state.getTextbook());
                    req.setChapterId(chapter.getId()); req.setTopic(topic); req.setType(kind);
                    if ("code".equals(kind)) {
                        req.setCodeMode(spec.codeMode() == null || spec.codeMode().isBlank() ? "demo" : spec.codeMode());
                        req.setCodeRequirement(spec.objective() == null || spec.objective().isBlank()
                                ? "完成当前路径节点对应的核心编程任务" : spec.objective());
                        req.setChapterTitle(chapter.getTitle());
                        req.setPathNodeId(call.getPathNodeId());
                        req.setPathNodeTitle(call.getPathNodeTitle());
                    }
                    ResourceDTO generated = generateWithSafetyRetry("学习资源", () -> resourceService.generate(req));
                    item = baseResource(chapter, kind, topic, sequence, 1);
                    item.setResourceId(generated.getResourceId()); item.setTitle(cleanSectionTitle(generated.getTitle())); item.setData(generated);
                }
            } catch (Exception e) {
                call.setGenerationStatus("FAILED");
                call.setGenerationMessage(e.getMessage());
                call.setCompletedAt(LocalDateTime.now());
                state.setResourcePlanJson(stateService.write(plan));
                stateService.save(state);
                throw new IllegalStateException(e.getMessage(), e);
            }
            item.setResourceKey("plan-" + planId + "-" + sequence + "-" + kind);
            item.setPathNodeId(call.getPathNodeId());
            item.setPathNodeTitle(call.getPathNodeTitle());
            item.setNodeRole(call.getNodeRole());
            resources.add(item);
            call.setResourceId(item.getResourceId());
            call.setQuizId(item.getQuizId());
            call.setGenerationStatus(spec.uploadedResourceId() == null ? "COMPLETED" : "REUSED");
            call.setGenerationMessage(spec.uploadedResourceId() == null
                    ? "调用成功，已生成" + (item.getResourceId() != null ? "资源 #" + item.getResourceId() : "习题 #" + item.getQuizId())
                    : "已优先纳入用户上传资料 #" + item.getResourceId() + "（匹配分 " + spec.uploadedMatchScore() + "）");
            call.setCompletedAt(LocalDateTime.now());
            state.setResourcePlanJson(stateService.write(plan));
            stateService.save(state);
            sequence++;
        }
        return resources;
    }

    private ResourceItem restoreCompletedPlanItem(Long userId, KnowledgeChapter chapter, String planId,
                                                   int sequence, String kind, String topic, ResourcePlanItem call) {
        if (!List.of("COMPLETED", "REUSED").contains(call.getGenerationStatus())) return null;
        try {
            ResourceItem item = baseResource(chapter, kind, topic, sequence, 1);
            if (call.getQuizId() != null) {
                QuizDTO quiz = quizService.get(call.getQuizId(), userId);
                item.setQuizId(quiz.getQuizId());
                item.setTitle(cleanSectionTitle(quiz.getTitle()));
                item.setData(quiz);
            } else if (call.getResourceId() != null) {
                ResourceDTO resource = resourceService.detail(call.getResourceId());
                item.setResourceId(resource.getResourceId());
                item.setTitle(cleanSectionTitle(resource.getTitle()));
                item.setData(resource);
            } else {
                return null;
            }
            item.setResourceKey("plan-" + planId + "-" + sequence + "-" + kind);
            item.setPathNodeId(call.getPathNodeId());
            item.setPathNodeTitle(call.getPathNodeTitle());
            item.setNodeRole(call.getNodeRole());
            return item;
        } catch (Exception e) {
            log.warn("已完成资源恢复失败，将重新生成 planId={} order={} reason={}",
                    planId, sequence, e.getMessage());
            return null;
        }
    }

    private void prepareGenerationCalls(ResourcePlanDTO plan) {
        if (plan.getItems() == null) return;
        for (ResourcePlanItem item : plan.getItems()) {
            boolean uploaded = item.getUploadedResourceId() != null;
            item.setAgentName(uploaded ? "用户上传资料" : agentNameFor(item.getType()));
            item.setGenerationStatus(uploaded ? "PLANNED" : "QUEUED");
            item.setGenerationMessage(uploaded ? "已通过匹配评分，等待优先纳入当前节点" : "等待前一项智能体完成");
            item.setResourceId(null);
            item.setQuizId(null);
            item.setStartedAt(null);
            item.setCompletedAt(null);
        }
    }

    private String agentNameFor(String kind) {
        if ("animation".equals(kind)) return "动画生成智能体（5007）";
        if ("quiz".equals(kind)) return "习题生成智能体（5008）";
        return "资源生成智能体（5003）";
    }

    private void archiveCurrentResourceBatch(JuniorSubjectState state) throws Exception {
        List<ResourceItem> previous = stateService.toDTO(state).getResources();
        if (previous == null || previous.isEmpty()) return;
        List<ResourceHistoryBatch> history = stateService.resourceHistory(state);
        ResourceHistoryBatch batch = new ResourceHistoryBatch();
        batch.setBatchId("history-" + UUID.randomUUID());
        batch.setChapterTitle(state.getChapterTitle());
        batch.setGeneratedAt(state.getUpdatedAt());
        batch.setArchivedAt(LocalDateTime.now());
        batch.setResources(previous);
        history.add(0, batch);
        state.setResourceHistoryJson(objectMapper.writeValueAsString(history));
    }

    private void generateConfirmedHighSchoolResources(Long userId, String subject, int stage, String expectedPlanId) {
        JuniorSubjectState state = stateService.find(userId, subject, stage);
        if (state == null) return;
        ResourcePlanDTO plan = stateService.resourcePlan(state);
        if (plan == null || !expectedPlanId.equals(plan.getPlanId()) || !"CONFIRMED".equals(plan.getStatus())) return;
        try {
            KnowledgeChapter chapter = knowledgeMapper.selectChapterById(state.getChapterId());
            if (chapter == null) throw new IllegalStateException("当前教材章节不存在");
            String points = highSchoolKnowledgePoints(chapter);
            JuniorPlan planned = new JuniorPlan(plan.getRawResult(), planSpecs(plan));
            // DRAFT items have already been scope-checked and bound to path nodes. Re-normalizing here
            // would collapse repeated node types and could discard a selected uploaded PPT/video.
            List<JuniorResourceSpec> specs = planned.sequence();
            if (specs == null || specs.isEmpty()) throw new IllegalStateException("已确认的资源方案为空");
            if (plan.getItems().stream().allMatch(item -> item.getGenerationStatus() == null)) prepareGenerationCalls(plan);
            List<ResourceItem> generated = generateHighSchoolResources(userId, subject, chapter, points, specs, plan.getPlanId(), plan, state);
            if (generated.isEmpty()) throw new IllegalStateException("高中资源生成结果为空");

            archiveCurrentResourceBatch(state);
            plan.setStatus("COMPLETED");
            plan.setCompletedAt(LocalDateTime.now());
            plan.setErrorMessage(null);
            state.setResourcesJson(objectMapper.writeValueAsString(generated));
            state.setProgressJson("{}");
            state.setResourcePlanJson(objectMapper.writeValueAsString(plan));
            state.setWorkflowStage("READY");
            state.setWorkflowMessage("新资源已生成，原资源已归入历史资源");
            stateService.save(state);
            log.info("高中资源新批次生成完成 userId={} subject={} planId={} count={}", userId, subject, expectedPlanId, generated.size());
        } catch (Exception e) {
            log.error("高中确认方案后生成资源失败 userId={} subject={} planId={}", userId, subject, expectedPlanId, e);
            plan.setStatus("FAILED");
            plan.setErrorMessage(e.getMessage());
            state.setResourcePlanJson(stateService.write(plan));
            boolean hasCurrent = state.getResourcesJson() != null && !"[]".equals(state.getResourcesJson().trim());
            state.setWorkflowStage(hasCurrent ? "READY" : "FAILED");
            state.setWorkflowMessage(hasCurrent ? "新资源生成失败，当前资源已保留，请重新策划" : "资源生成失败，请重新策划");
            stateService.save(state);
        }
    }

    /** 高中后台串行编排：画像 -> 当前完整章节路径 -> 资源规划 -> 资源生成。 */
    private void runHighSchoolWorkflow(Long userId, String subject, String answers) {
        JuniorSubjectState state = stateService.find(userId, subject, 4);
        if (state == null) return;
        try {
            CurriculumScope scope = CurriculumScope.parse(state.getTextbook(), subject);
            String textbook = scope.textbook();
            if (!textbook.equals(state.getTextbook())) {
                state.setTextbook(textbook);
                stateService.save(state);
            }
            String profileJson;
            try {
                profileJson = profileAgent.generate("学段：高中\n学科：" + subject + "\n教材：" + textbook + "\n" + answers, 4);
            } catch (Exception e) {
                log.warn("高中画像智能体不可用，保留原始画像问答: {}", e.getMessage());
                profileJson = null;
            }
            if (profileJson == null || profileJson.isBlank()) profileJson = fallbackProfile(answers, "高中学习者");
            contentSafetyService.requirePublishable(userId, "STUDENT_PROFILE", "STUDENT_PROFILE", null, profileJson,
                    "K12 student profile generated from onboarding answers");
            state.setProfileJson(profileJson);
            state.setWorkflowStage("PATH_GENERATING");
            state.setWorkflowMessage("正在根据当前学科画像和教材章节规划学习路径");
            stateService.save(state);

            List<KnowledgeChapter> chapters = curriculumChapters(4, subject, scope, answers);
            if (chapters.isEmpty()) throw new IllegalStateException("没有可用的高中" + subject + "教材章节");
            int chapterIndex = Math.max(0, (state.getChapterSeq() == null ? 1 : state.getChapterSeq()) - 1);
            if (chapterIndex >= chapters.size()) {
                state.setWorkflowStage("COMPLETED");
                state.setWorkflowMessage("本学科教材章节已全部学习并评估完成");
                state.setResourcesJson("[]");
                state.setProgressJson("{}");
                stateService.save(state);
                return;
            }

            KnowledgeChapter chapter = chapters.get(chapterIndex);
            state.setChapterId(chapter.getId());
            state.setChapterTitle(chapter.getTitle());
            List<String> pointNames = knowledgeMapper.selectPointsByChapterId(chapter.getId()).stream().map(p -> p.getName()).toList();
            String points = pointNames.isEmpty() ? chapter.getTitle() : String.join("、", pointNames);
            String uploadedContext = resourceService.uploadedKnowledgeContext(
                    userId, 4, subject, chapter.getTitle(), points);
            List<ResourceService.UploadedResourceCandidate> uploadedCandidates = resourceService.uploadedPlanningCandidates(
                    userId, 4, subject, chapter.getTitle(), points);
            String planProfile = profileJson + "\n当前教材：" + textbook + "\n当前完整章节：" + chapter.getTitle() + "\n章节知识点：" + points
                    + (uploadedContext.isBlank() ? "" : "\n上传资料知识库检索依据（必须优先融入资源规划）：\n" + uploadedContext);

            PathGenerateReq pathReq = new PathGenerateReq();
            pathReq.setUserId(userId); pathReq.setStage(4); pathReq.setSubject(subject); pathReq.setGoal(chapter.getTitle());
            pathReq.setChapterId(chapter.getId()); pathReq.setChapterTitle(chapter.getTitle());
            pathReq.setTextbook(textbook); pathReq.setStudentProfile(planProfile);
            PathDTO path = pathService.generate(pathReq);
            state.setPathId(path.getPathId());
            state.setWorkflowStage("RESOURCE_PLANNING");
            state.setWorkflowMessage("学习路径已完成，正在规划本章节学习与练习资源");
            stateService.save(state);

            JuniorPlan plan = resourcePlanAgent.generateHighSchool(planProfile,
                    textbook + " / " + subject + " / " + chapter.getTitle(), points,
                    "完成当前完整章节的学习、练习与评估", subject, path.getNodes(), uploadedCandidates);
            requireHighSchoolAgentPlan(plan, subject);
            List<JuniorResourceSpec> specs = normalizeHighSchoolResourceSequence(plan, chapter.getTitle(), subject, points);
            specs = appendSelectedUploadedSpecs(specs, plan, uploadedCandidates);
            specs = bindSpecsToPath(specs, path, chapter.getTitle(), subject);
            ResourcePlanDTO savedPlan = buildHighSchoolPlan(plan, specs, textbook, subject, chapter.getTitle(), points, "CONFIRMED");
            savedPlan.setConfirmedAt(LocalDateTime.now());
            prepareGenerationCalls(savedPlan);
            state.setResourcePlanJson(objectMapper.writeValueAsString(savedPlan));
            state.setWorkflowStage("RESOURCE_GENERATING");
            state.setWorkflowMessage("资源规划已完成，正在后台生成PPT、思维导图、视频、动画和练习。学习资源生成时间较长，大概要十分钟以上，请耐心等待");
            stateService.save(state);

            List<ResourceItem> resources = generateHighSchoolResources(userId, subject, chapter, points, specs, savedPlan.getPlanId(), savedPlan, state);
            if (resources.isEmpty()) throw new IllegalStateException("高中资源生成结果为空");
            savedPlan.setStatus("COMPLETED");
            savedPlan.setCompletedAt(LocalDateTime.now());
            state.setResourcePlanJson(objectMapper.writeValueAsString(savedPlan));
            state.setResourcesJson(objectMapper.writeValueAsString(resources));
            state.setProgressJson("{}");
            state.setChapterPinyin("");
            state.setChapterCardJson(null);
            state.setWorkflowStage("READY");
            state.setWorkflowMessage("本章节学习与练习已全部开放，路径节点将按知识点顺序完成结算");
            stateService.save(state);
        } catch (Exception e) {
            log.error("高中后台编排失败 userId={} subject={}", userId, subject, e);
            state.setWorkflowStage("FAILED");
            state.setWorkflowMessage(failureMessage("高中", state, e));
            stateService.save(state);
        }
    }

    /** 初中后台串行编排：画像 -> 当前完整章节路径 -> 资源策划 -> 资源生成。 */
    private void runJuniorHighWorkflow(Long userId, String subject, String answers) {
        final int stage = 3;
        JuniorSubjectState state = stateService.find(userId, subject, stage);
        if (state == null) return;
        try {
            CurriculumScope scope = CurriculumScope.parse(state.getTextbook(), subject);
            String textbook = scope.textbook();
            if (!textbook.equals(state.getTextbook())) {
                state.setTextbook(textbook);
                stateService.save(state);
            }
            String profileJson;
            try {
                profileJson = profileAgent.generate("学段：初中\n学科：" + subject + "\n教材：" + textbook + "\n" + answers, 3);
            } catch (Exception e) {
                log.warn("初中画像智能体不可用，保留原始画像问答: {}", e.getMessage());
                profileJson = null;
            }
            if (profileJson == null || profileJson.isBlank()) profileJson = fallbackProfile(answers, "初中学习者");
            contentSafetyService.requirePublishable(userId, "STUDENT_PROFILE", "STUDENT_PROFILE", null, profileJson,
                    "K12 student profile generated from onboarding answers");
            state.setProfileJson(profileJson);
            state.setWorkflowStage("PATH_GENERATING");
            state.setWorkflowMessage("正在根据当前学科画像和教材章节规划学习路径");
            stateService.save(state);

            List<KnowledgeChapter> chapters = curriculumChapters(stage, subject, scope, answers);
            if (chapters.isEmpty()) throw new IllegalStateException("没有可用的初中教材章节");
            int chapterIndex = Math.max(0, (state.getChapterSeq() == null ? 1 : state.getChapterSeq()) - 1);
            if (chapterIndex >= chapters.size()) {
                state.setWorkflowStage("COMPLETED");
                state.setWorkflowMessage("本学科教材章节已全部学习并评估完成");
                state.setResourcesJson("[]");
                state.setProgressJson("{}");
                stateService.save(state);
                return;
            }

            KnowledgeChapter chapter = chapters.get(chapterIndex);
            state.setChapterId(chapter.getId());
            state.setChapterTitle(chapter.getTitle());
            String points = highSchoolKnowledgePoints(chapter);
            String uploadedContext = resourceService.uploadedKnowledgeContext(
                    userId, stage, subject, chapter.getTitle(), points);
            List<ResourceService.UploadedResourceCandidate> uploadedCandidates = resourceService.uploadedPlanningCandidates(
                    userId, stage, subject, chapter.getTitle(), points);
            String planProfile = profileJson + "\n当前教材：" + textbook + "\n当前完整章节：" + chapter.getTitle() + "\n章节知识点：" + points
                    + (uploadedContext.isBlank() ? "" : "\n上传资料知识库检索依据（必须优先融入路径与资源规划）：\n" + uploadedContext);

            PathGenerateReq pathReq = new PathGenerateReq();
            pathReq.setUserId(userId); pathReq.setStage(stage); pathReq.setSubject(subject); pathReq.setGoal(chapter.getTitle());
            pathReq.setChapterId(chapter.getId()); pathReq.setChapterTitle(chapter.getTitle());
            pathReq.setTextbook(textbook); pathReq.setStudentProfile(planProfile);
            PathDTO path = pathService.generate(pathReq);
            state.setPathId(path.getPathId());
            state.setWorkflowStage("RESOURCE_PLANNING");
            state.setWorkflowMessage("学习路径已完成，正在规划本章节学习资源和练习");
            stateService.save(state);

            JuniorPlan plan;
            try {
                plan = resourcePlanAgent.generateJuniorHigh(planProfile,
                        textbook + " / " + subject + " / " + chapter.getTitle(), points,
                        "完成当前完整章节的学习、练习与评估", subject, path.getNodes(), uploadedCandidates);
            } catch (Exception e) {
                log.warn("初中资源规划智能体不可用，使用本地章节资源序列: {}", e.getMessage());
                plan = null;
            }
            List<JuniorResourceSpec> specs = normalizeJuniorHighResourceSequence(plan, chapter.getTitle(), points, subject);
            specs = appendSelectedUploadedSpecs(specs, plan, uploadedCandidates);
            specs = bindSpecsToPath(specs, path, chapter.getTitle(), subject);
            ResourcePlanDTO savedPlan = buildHighSchoolPlan(
                    plan == null ? new JuniorPlan("初中章节资源本地兜底方案", specs) : plan,
                    specs, textbook, subject, chapter.getTitle(), points, "CONFIRMED");
            savedPlan.setConfirmedAt(LocalDateTime.now());
            prepareGenerationCalls(savedPlan);
            state.setResourcePlanJson(objectMapper.writeValueAsString(savedPlan));
            state.setWorkflowStage("RESOURCE_GENERATING");
            state.setWorkflowMessage("资源规划已完成，正在后台生成PPT、思维导图、视频、动画和练习。学习资源生成时间较长，大概要十分钟以上，请耐心等待");
            stateService.save(state);

            List<ResourceItem> resources = generateHighSchoolResources(userId, subject, chapter, points, specs,
                    savedPlan.getPlanId(), savedPlan, state);
            if (resources.isEmpty()) throw new IllegalStateException("初中资源生成结果为空");
            savedPlan.setStatus("COMPLETED");
            savedPlan.setCompletedAt(LocalDateTime.now());
            state.setResourcePlanJson(objectMapper.writeValueAsString(savedPlan));
            state.setResourcesJson(objectMapper.writeValueAsString(resources));
            state.setProgressJson("{}");
            state.setChapterPinyin("");
            state.setChapterCardJson(objectMapper.writeValueAsString(JuniorChapterCardService.create(chapter.getTitle(), "", subject)));
            state.setWorkflowStage("READY");
            state.setWorkflowMessage("本章节学习与练习已全部开放，路径节点将按知识点顺序完成结算");
            stateService.save(state);
        } catch (Exception e) {
            log.error("初中后台编排失败 userId={} subject={}", userId, subject, e);
            state.setWorkflowStage("FAILED");
            state.setWorkflowMessage(failureMessage("初中", state, e));
            stateService.save(state);
        }
    }

    private List<JuniorResourceSpec> normalizeHighSchoolResourceSequence(JuniorPlan plan, String chapterTitle, String subject) {
        List<JuniorResourceSpec> fallback = new ArrayList<>(List.of(
                new JuniorResourceSpec("ppt", chapterTitle, chapterTitle + "重点课件"),
                new JuniorResourceSpec("mindmap", chapterTitle, chapterTitle + "思维导图"),
                new JuniorResourceSpec("video", chapterTitle, chapterTitle + "教学视频"),
                new JuniorResourceSpec("animation", chapterTitle, chapterTitle + "过程动画"),
                new JuniorResourceSpec("quiz", chapterTitle, chapterTitle + "综合练习")));
        if (SubjectRules.requiresChapterCode(subject)) {
            fallback.add(new JuniorResourceSpec("code", chapterTitle, chapterTitle + "编程演试"));
        }
        if (plan == null || plan.sequence() == null || plan.sequence().isEmpty()) return fallback;
        List<String> allowed = new ArrayList<>(List.of("ppt", "mindmap", "video", "animation", "quiz"));
        if (SubjectRules.requiresChapterCode(subject)) allowed.add("code");
        List<JuniorResourceSpec> normalized = new ArrayList<>();
        for (JuniorResourceSpec spec : plan.sequence()) {
            if (spec == null || !allowed.contains(spec.type()) || spec.topic() == null || spec.topic().isBlank()) {
                return fallback;
            }
            normalized.add(spec);
        }
        boolean hasLearning = normalized.stream().anyMatch(spec -> LEARNING_RESOURCE_TYPES.contains(spec.type()));
        boolean hasPractice = normalized.stream().anyMatch(spec -> isPracticeType(spec.type()));
        return hasLearning && hasPractice ? normalized : fallback;
    }

    private List<JuniorResourceSpec> normalizeHighSchoolResourceSequence(JuniorPlan plan, String chapterTitle,
                                                                           String subject, String points) {
        List<JuniorResourceSpec> normalized = normalizeHighSchoolResourceSequence(plan, chapterTitle, subject);
        if (plan == null || normalized.isEmpty()) return normalized;
        for (JuniorResourceSpec spec : normalized) {
            String topic = spec.topic() == null ? "" : spec.topic();
            boolean inScope = topic.contains(chapterTitle);
            if (!inScope && points != null) {
                for (String point : points.split("、")) {
                    if (point.length() >= 2 && topic.contains(point.trim())) { inScope = true; break; }
                }
            }
            if (!inScope) {
                return normalizeHighSchoolResourceSequence(null, chapterTitle, subject);
            }
        }
        return normalized;
    }

    /** Keeps agent output inside the selected textbook chapter instead of trusting an unrelated topic. */
    private List<JuniorResourceSpec> normalizeJuniorHighResourceSequence(JuniorPlan plan, String chapterTitle,
                                                                            String points, String subject) {
        List<JuniorResourceSpec> fallback = new ArrayList<>(List.of(
                new JuniorResourceSpec("ppt", chapterTitle + "：" + points, chapterTitle + "重点课件"),
                new JuniorResourceSpec("mindmap", chapterTitle + "：" + points, chapterTitle + "思维导图"),
                new JuniorResourceSpec("video", chapterTitle + "：" + points, chapterTitle + "教学视频"),
                new JuniorResourceSpec("animation", chapterTitle + "：" + points, chapterTitle + "无声动画"),
                new JuniorResourceSpec("quiz", chapterTitle + "：" + points, chapterTitle + "综合练习")));
        if (SubjectRules.requiresChapterCode(subject)) {
            fallback.add(new JuniorResourceSpec("code", chapterTitle + "：" + points, chapterTitle + "编程演试"));
        }
        if (plan == null || plan.sequence() == null || plan.sequence().isEmpty()) return fallback;
        List<String> allowed = new ArrayList<>(List.of("ppt", "mindmap", "video", "animation", "quiz"));
        if (SubjectRules.requiresChapterCode(subject)) allowed.add("code");
        List<JuniorResourceSpec> normalized = new ArrayList<>();
        for (JuniorResourceSpec spec : plan.sequence()) {
            if (spec == null || !allowed.contains(spec.type())) return fallback;
            String topic = spec.topic() == null ? "" : spec.topic();
            boolean inScope = topic.contains(chapterTitle);
            if (!inScope && points != null) {
                for (String point : points.split("、")) {
                    if (point.length() >= 2 && topic.contains(point.trim())) { inScope = true; break; }
                }
            }
            if (!inScope) return fallback;
            normalized.add(new JuniorResourceSpec(spec.type(), topic, spec.title(),
                    spec.reason(), spec.difficulty(), spec.orderNum(), spec.score(), spec.objective(), spec.pathNodeId(),
                    spec.uploadedResourceId(), spec.uploadedMatchScore(), spec.codeMode()));
        }
        boolean hasLearning = normalized.stream().anyMatch(spec -> LEARNING_RESOURCE_TYPES.contains(spec.type()));
        boolean hasPractice = normalized.stream().anyMatch(spec -> isPracticeType(spec.type()));
        return hasLearning && hasPractice ? normalized : fallback;
    }

    /**
     * Makes the path-resource contract explicit: every path node owns one learning
     * resource and one assessment resource. Agent choices are retained whenever
     * they point at that node; missing or ambiguous choices are filled with the
     * node's recommended resource type and a matching assessment.
     */
    List<JuniorResourceSpec> bindSpecsToPath(List<JuniorResourceSpec> planned, PathDTO path,
                                               String chapterTitle, String subject) {
        if (path == null || path.getNodes() == null || path.getNodes().isEmpty()) {
            throw new IllegalStateException("当前章节学习路径为空，不能生成节点资源");
        }
        List<JuniorResourceSpec> source = planned == null ? List.of() : planned;
        List<JuniorResourceSpec> selectedLearning = new ArrayList<>();
        List<String> selectedLearningTypes = new ArrayList<>();
        for (NodeDTO node : path.getNodes()) {
            JuniorResourceSpec learning = findLearningSpec(source, node);
            selectedLearning.add(learning);
            selectedLearningTypes.add(learning == null ? learningTypeForNode(node) : learning.type());
        }
        diversifyLearningTypes(selectedLearningTypes);
        int chapterCodeNodeIndex = chapterCodeNodeIndex(source, path.getNodes(), subject);

        List<JuniorResourceSpec> bound = new ArrayList<>();
        int order = 1;
        for (int nodeIndex = 0; nodeIndex < path.getNodes().size(); nodeIndex++) {
            NodeDTO node = path.getNodes().get(nodeIndex);
            String requiredPracticeType = nodeIndex == chapterCodeNodeIndex
                    ? "code" : practiceTypeForNode(node, subject);
            String learningType = selectedLearningTypes.get(nodeIndex);
            JuniorResourceSpec learning = selectedLearning.get(nodeIndex);
            if (learning == null || !learningType.equals(learning.type())) {
                learning = findLearningSpec(source, node, learningType);
            }
            JuniorResourceSpec practice = findPracticeSpec(source, node, requiredPracticeType);
            String topic = node.getKnowledgePoint() == null || node.getKnowledgePoint().isBlank()
                    ? chapterTitle : node.getKnowledgePoint();
            String learningTitle = learning == null || learning.title() == null || learning.title().isBlank()
                    ? nodeTitle(node, topic) + learningTypeSuffix(learningType) : learning.title();
            bound.add(new JuniorResourceSpec(learningType, topic, learningTitle,
                    learning == null ? "围绕当前路径节点建立知识理解" : learning.reason(),
                    learning == null ? "medium" : learning.difficulty(), order++,
                    recommendationScore(learning == null ? null : learning.score(), nodeIndex, false),
                    learning == null ? "完成节点知识学习" : learning.objective(), node.getNodeId(),
                    learning == null ? null : learning.uploadedResourceId(),
                    learning == null ? null : learning.uploadedMatchScore()));

            String practiceType = "code".equals(requiredPracticeType)
                    ? "code" : practice == null ? requiredPracticeType : practice.type();
            String codeMode = "code".equals(practiceType) ? codeModeForNode(node, subject) : null;
            String practiceTitle = practice == null || practice.title() == null || practice.title().isBlank()
                    ? nodeTitle(node, topic) + ("code".equals(practiceType)
                    ? ("practice".equals(codeMode) ? "编程练习" : "编程演试") : "配套练习") : practice.title();
            bound.add(new JuniorResourceSpec(practiceType, topic, practiceTitle,
                    practice == null ? "检验当前路径节点掌握情况" : practice.reason(),
                    practice == null ? "medium" : practice.difficulty(), order++,
                    recommendationScore(practice == null ? null : practice.score(), nodeIndex, true),
                    practice == null ? ("practice".equals(codeMode)
                            ? "完成当前路径要求的核心Python代码" : "运行并观察与当前知识点相关的Python演示")
                            : practice.objective(), node.getNodeId(), null, null, codeMode));
        }
        return bound;
    }

    private JuniorResourceSpec findLearningSpec(List<JuniorResourceSpec> source, NodeDTO node) {
        return source.stream()
                .filter(spec -> spec != null && spec.pathNodeId() != null && spec.pathNodeId().equals(node.getNodeId()))
                .filter(spec -> LEARNING_RESOURCE_TYPES.contains(spec.type()))
                .sorted(java.util.Comparator.comparing((JuniorResourceSpec spec) -> spec.uploadedResourceId() == null))
                .findFirst()
                .orElseGet(() -> source.stream()
                        .filter(spec -> matchesNode(spec, node))
                        .filter(spec -> LEARNING_RESOURCE_TYPES.contains(spec.type()))
                        .sorted(java.util.Comparator.comparing((JuniorResourceSpec spec) -> spec.uploadedResourceId() == null))
                        .findFirst().orElse(null));
    }

    private JuniorResourceSpec findLearningSpec(List<JuniorResourceSpec> source, NodeDTO node, String type) {
        return source.stream()
                .filter(spec -> spec != null && type.equals(spec.type()))
                .filter(spec -> matchesNode(spec, node))
                .sorted(java.util.Comparator.comparing((JuniorResourceSpec spec) -> spec.uploadedResourceId() == null))
                .findFirst().orElse(null);
    }

    private JuniorResourceSpec findPracticeSpec(List<JuniorResourceSpec> source, NodeDTO node, String requiredType) {
        JuniorResourceSpec exact = source.stream()
                .filter(spec -> spec != null && spec.pathNodeId() != null && spec.pathNodeId().equals(node.getNodeId()))
                .filter(spec -> isPracticeType(spec.type()))
                .filter(spec -> !"code".equals(requiredType) || "code".equals(spec.type()))
                .findFirst().orElse(null);
        if (exact != null) return exact;
        return source.stream()
                .filter(spec -> matchesNode(spec, node))
                .filter(spec -> isPracticeType(spec.type()))
                .filter(spec -> !"code".equals(requiredType) || "code".equals(spec.type()))
                .findFirst().orElse(null);
    }

    private int chapterCodeNodeIndex(List<JuniorResourceSpec> source, List<NodeDTO> nodes, String subject) {
        if (!SubjectRules.requiresChapterCode(subject) || nodes == null || nodes.isEmpty()) return -1;
        // Prefer a programming requirement declared by the path itself. A
        // planner-produced code item alone must not turn a normal node into a
        // student programming practice task.
        for (int index = 0; index < nodes.size(); index++) {
            if (codePathNode(subject, nodes.get(index))) return index;
        }
        for (int index = 0; index < nodes.size(); index++) {
            if (findPracticeSpec(source, nodes.get(index), "code") != null) return index;
        }
        for (int index = 0; index < nodes.size(); index++) {
            if ("code".equals(nodes.get(index).getResourceType())) return index;
        }
        return nodes.size() - 1;
    }

    private boolean codePathNode(String subject, NodeDTO node) {
        if (!SubjectRules.supportsProgramming(subject) || node == null) return false;
        // resourceType=code can be the mandatory chapter demonstration itself;
        // only curriculum wording may upgrade it to student core-code practice.
        return SubjectRules.isProgrammingCourse(subject, node.getTitle(), node.getKnowledgePoint());
    }

    private String codeModeForNode(NodeDTO node, String subject) {
        return codePathNode(subject, node) ? "practice" : "demo";
    }

    private void diversifyLearningTypes(List<String> types) {
        if (types.size() < 2 || new java.util.HashSet<>(types).size() > 1) return;
        int start = LEARNING_RESOURCE_TYPES.indexOf(types.get(0));
        if (start < 0) start = 0;
        for (int index = 1; index < types.size(); index++) {
            types.set(index, LEARNING_RESOURCE_TYPES.get((start + index) % LEARNING_RESOURCE_TYPES.size()));
        }
    }

    private double recommendationScore(Double score, int nodeIndex, boolean practice) {
        if (score != null && Double.isFinite(score)) return Math.max(0, Math.min(1, score));
        double fallback = 0.92 - Math.min(nodeIndex, 4) * 0.03 - (practice ? 0.04 : 0);
        return Math.max(0.72, fallback);
    }

    private String nodeTitle(NodeDTO node, String fallback) {
        return node.getTitle() == null || node.getTitle().isBlank() ? fallback : node.getTitle();
    }

    private String learningTypeSuffix(String type) {
        return switch (type) {
            case "mindmap" -> "思维导图";
            case "video" -> "教学视频";
            case "animation" -> "无声动画";
            default -> "重点课件";
        };
    }

    /** Preserve only agent selections which were offered by the server-scored candidate list. */
    private List<JuniorResourceSpec> appendSelectedUploadedSpecs(List<JuniorResourceSpec> normalized,
                                                                   JuniorPlan agentPlan,
                                                                   List<ResourceService.UploadedResourceCandidate> candidates) {
        List<JuniorResourceSpec> result = new ArrayList<>(normalized == null ? List.of() : normalized);
        if (agentPlan == null || agentPlan.sequence() == null || candidates == null || candidates.isEmpty()) return result;
        Map<Long, ResourceService.UploadedResourceCandidate> allowed = candidates.stream()
                .collect(java.util.stream.Collectors.toMap(ResourceService.UploadedResourceCandidate::resourceId, candidate -> candidate));
        Set<Long> selectedIds = new java.util.HashSet<>();
        for (JuniorResourceSpec spec : agentPlan.sequence()) {
            if (spec == null || spec.uploadedResourceId() == null || selectedIds.contains(spec.uploadedResourceId())) continue;
            ResourceService.UploadedResourceCandidate candidate = allowed.get(spec.uploadedResourceId());
            if (candidate == null || !candidate.type().equals(spec.type())) continue;
            selectedIds.add(candidate.resourceId());
            boolean alreadyRetained = result.stream().anyMatch(existing -> candidate.resourceId().equals(existing.uploadedResourceId()));
                JuniorResourceSpec safe = new JuniorResourceSpec(spec.type(), spec.topic(), spec.title(), spec.reason(),
                        spec.difficulty(), spec.orderNum(), spec.score(), spec.objective(), spec.pathNodeId(),
                        candidate.resourceId(), candidate.matchScore(), spec.codeMode());
            if (alreadyRetained) {
                result.replaceAll(existing -> candidate.resourceId().equals(existing.uploadedResourceId()) ? safe : existing);
            } else {
                // The selected upload replaces the generated placeholder of the
                // same type. Appending it after fallback specs lets bindSpecsToPath
                // pick the placeholder first and silently loses the agent's choice.
                int replacementIndex = -1;
                for (int index = 0; index < result.size(); index++) {
                    JuniorResourceSpec existing = result.get(index);
                    if (!candidate.type().equals(existing.type()) || existing.uploadedResourceId() != null) continue;
                    if (existing.pathNodeId() == null || java.util.Objects.equals(existing.pathNodeId(), spec.pathNodeId())) {
                        replacementIndex = index;
                        break;
                    }
                }
                if (replacementIndex >= 0) result.set(replacementIndex, safe);
                else result.add(0, safe);
            }
        }
        return result;
    }

    private boolean matchesNode(JuniorResourceSpec spec, NodeDTO node) {
        if (spec == null) return false;
        if (spec.pathNodeId() != null && spec.pathNodeId().equals(node.getNodeId())) return true;
        String target = (node.getKnowledgePoint() == null ? "" : node.getKnowledgePoint()).trim();
        String topic = spec.topic() == null ? "" : spec.topic();
        String title = spec.title() == null ? "" : spec.title();
        return !target.isBlank() && (topic.contains(target) || title.contains(target));
    }

    private String learningTypeForNode(NodeDTO node) {
        String type = node.getResourceType() == null ? "" : node.getResourceType().trim().toLowerCase();
        return List.of("ppt", "mindmap", "video", "animation").contains(type) ? type : "ppt";
    }

    private String practiceTypeForNode(NodeDTO node, String subject) {
        if (SubjectRules.supportsProgramming(subject) && "code".equals(node.getResourceType())) return "code";
        return "quiz";
    }

    private void requireHighSchoolAgentPlan(JuniorPlan plan, String subject) {
        if (plan == null || plan.result() == null || plan.result().isBlank()) {
            throw new IllegalStateException("资源规划智能体没有返回策划正文");
        }
        if (plan.sequence() == null || plan.sequence().isEmpty()) {
            throw new IllegalStateException("资源规划智能体没有返回节点资源方案");
        }
        List<String> allowed = new ArrayList<>(List.of("ppt", "mindmap", "video", "animation", "quiz"));
        if (SubjectRules.supportsProgramming(subject)) allowed.add("code");
        if (plan.sequence().stream().anyMatch(item -> item == null || !allowed.contains(item.type()))) {
            throw new IllegalStateException("资源规划智能体返回了不支持的资源类型");
        }
    }

    private List<JuniorResourceSpec> normalizeSeniorResourceSequence(JuniorPlan plan, String chapterTitle, String points) {
        List<JuniorResourceSpec> fallback = List.of(
                new JuniorResourceSpec("video", chapterTitle + " 概念导入", chapterTitle + "概念导入视频"),
                new JuniorResourceSpec("video", chapterTitle + " 核心知识", chapterTitle + "核心知识视频"),
                new JuniorResourceSpec("video", chapterTitle + " 应用实践", chapterTitle + "应用实践视频"),
                new JuniorResourceSpec("quiz", chapterTitle, chapterTitle + "综合练习"));
        if (plan == null || plan.sequence() == null || plan.sequence().size() < 4 || plan.sequence().size() > 6) return fallback;
        List<JuniorResourceSpec> sequence = plan.sequence();
        for (int i = 0; i < sequence.size(); i++) {
            JuniorResourceSpec spec = sequence.get(i);
            String expected = i == sequence.size() - 1 ? "quiz" : "video";
            if (spec == null || !expected.equals(spec.type()) || spec.topic() == null || spec.topic().isBlank()) return fallback;
            boolean inScope = spec.topic().contains(chapterTitle);
            if (!inScope && points != null) {
                for (String point : points.split("、")) {
                    if (point.length() >= 2 && spec.topic().contains(point.trim())) { inScope = true; break; }
                }
            }
            if (!inScope) return fallback;
        }
        return sequence;
    }

    private List<JuniorResourceSpec> normalizeResourceSequence(JuniorPlan plan, String chapterTitle) {
        List<JuniorResourceSpec> fallback = List.of(
                new JuniorResourceSpec("storybook", chapterTitle, chapterTitle + "绘本"),
                new JuniorResourceSpec("game", chapterTitle, chapterTitle + "练习小游戏"));
        if (plan == null || plan.sequence() == null || plan.sequence().isEmpty()) return fallback;
        List<JuniorResourceSpec> sequence = plan.sequence();
        if (sequence.size() == 1 && "storybook".equals(sequence.get(0).type())) return sequence;
        if (sequence.size() < 2 || sequence.size() > 8 || sequence.size() % 2 != 0) return fallback;
        for (int i = 0; i < sequence.size(); i++) {
            String expected = i % 2 == 0 ? "storybook" : "game";
            JuniorResourceSpec spec = sequence.get(i);
            if (spec == null || !expected.equals(spec.type()) || spec.topic() == null || spec.topic().isBlank()) return fallback;
        }
        return sequence;
    }

    private List<JuniorResourceSpec> bindLowGradeSpecsToPath(JuniorPlan plan, PathDTO path, String chapterTitle) {
        if (plan == null || plan.sequence() == null || path == null
                || path.getNodes() == null || path.getNodes().isEmpty()) {
            throw new IllegalStateException("低年级资源规划智能体没有返回完整的路径节点方案");
        }
        List<JuniorResourceSpec> bound = new ArrayList<>();
        int order = 1;
        for (NodeDTO node : path.getNodes()) {
            JuniorResourceSpec storybook = plan.sequence().stream()
                    .filter(spec -> "storybook".equals(spec.type()) && matchesNode(spec, node))
                    .findFirst().orElseThrow(() -> new IllegalStateException("路径节点缺少绘本资源：" + node.getTitle()));
            JuniorResourceSpec game = plan.sequence().stream()
                    .filter(spec -> "game".equals(spec.type()) && matchesNode(spec, node))
                    .findFirst().orElseThrow(() -> new IllegalStateException("路径节点缺少游戏练习：" + node.getTitle()));
            String nodeTopic = node.getTitle() == null || node.getTitle().isBlank() ? chapterTitle : node.getTitle();
            nodeTopic = nodeTopic.replaceAll("（[^）]*）", "").replaceFirst("[—-].*$", "").trim();
            String storybookTopic = storybook.topic() == null || storybook.topic().isBlank()
                    ? nodeTopic : nodeTopic + "：" + storybook.topic();
            String gameTopic = game.topic() == null || game.topic().isBlank()
                    ? nodeTopic : nodeTopic + "：" + game.topic();
            bound.add(new JuniorResourceSpec("storybook", storybookTopic, storybook.title(), storybook.reason(),
                    storybook.difficulty(), order++, storybook.score(), storybook.objective(), node.getNodeId(), null, null));
            bound.add(new JuniorResourceSpec("game", gameTopic, game.title(), game.reason(),
                    game.difficulty(), order++, game.score(), game.objective(), node.getNodeId(), null, null));
        }
        return bound;
    }

    private List<JuniorResourceSpec> bindSeniorSpecsToPath(JuniorPlan plan, PathDTO path, String chapterTitle) {
        if (plan == null || plan.sequence() == null || path == null
                || path.getNodes() == null || path.getNodes().isEmpty()) {
            throw new IllegalStateException("高年级资源规划智能体没有返回完整的路径节点方案");
        }
        List<JuniorResourceSpec> bound = new ArrayList<>();
        int order = 1;
        for (NodeDTO node : path.getNodes()) {
            JuniorResourceSpec video = plan.sequence().stream()
                    .filter(spec -> "video".equals(spec.type()) && matchesNode(spec, node))
                    .findFirst().orElseThrow(() -> new IllegalStateException("路径节点缺少教学视频：" + node.getTitle()));
            JuniorResourceSpec quiz = plan.sequence().stream()
                    .filter(spec -> "quiz".equals(spec.type()) && matchesNode(spec, node))
                    .findFirst().orElseThrow(() -> new IllegalStateException("路径节点缺少配套练习：" + node.getTitle()));
            String topic = node.getKnowledgePoint() == null || node.getKnowledgePoint().isBlank()
                    ? chapterTitle : node.getKnowledgePoint();
            bound.add(new JuniorResourceSpec("video", topic, video.title(), video.reason(), video.difficulty(),
                    order++, video.score(), video.objective(), node.getNodeId(), null, null));
            bound.add(new JuniorResourceSpec("quiz", topic, quiz.title(), quiz.reason(), quiz.difficulty(),
                    order++, quiz.score(), quiz.objective(), node.getNodeId(), null, null));
        }
        return bound;
    }

    private void attachPathNode(ResourceItem item, NodeDTO node) {
        item.setPathNodeId(node.getNodeId());
        item.setPathNodeTitle(node.getTitle());
        item.setNodeRole("PATH_NODE_RESOURCE");
    }

    private ResourceItem generateStorybook(Long userId, int stage, String subject, KnowledgeChapter chapter,
                                           JuniorResourceSpec spec, int sequence, int pairIndex) {
        String topic = spec.topic() == null || spec.topic().isBlank() ? chapter.getTitle() : spec.topic();
        StorybookDTO book = generateWithSafetyRetry("绘本", () -> storybookService.generate(userId, topic, stage, subject));
        ResourceItem item = baseResource(chapter, "storybook", topic, sequence, pairIndex);
        item.setResourceId(book.getResourceId()); item.setTitle(cleanSectionTitle(book.getTitle())); item.setData(book);
        return item;
    }

    private ResourceItem generateGame(Long userId, int stage, String subject, KnowledgeChapter chapter,
                                      JuniorResourceSpec spec, int sequence, int pairIndex) {
        String topic = spec.topic() == null || spec.topic().isBlank() ? chapter.getTitle() : spec.topic();
        QuizGenerateReq quizReq = new QuizGenerateReq(); quizReq.setUserId(userId); quizReq.setStage(stage);
        quizReq.setSubject(subject); quizReq.setTextbook(chapter.getTextbook()); quizReq.setChapterId(chapter.getId()); quizReq.setTopic(topic); quizReq.setCount(3);
        QuizDTO quiz = generateWithSafetyRetry("练习游戏", () -> quizService.generate(quizReq));
        ResourceItem item = baseResource(chapter, "game", topic, sequence, pairIndex);
        item.setQuizId(quiz.getQuizId()); item.setTitle(cleanSectionTitle(quiz.getTitle())); item.setData(quiz);
        return item;
    }

    private ResourceItem baseResource(KnowledgeChapter chapter, String kind, String topic, int sequence, int pairIndex) {
        ResourceItem item = new ResourceItem();
        item.setResourceKey("chapter-" + chapter.getId() + "-" + sequence + "-" + kind);
        item.setSequence(sequence); item.setPairIndex(pairIndex); item.setKind(kind); item.setTopic(cleanSectionTitle(topic));
        item.setCompleted(false); item.setUnlocked(sequence == 1);
        return item;
    }

    /** 仅清理显示标题中的小节编号，生成依据仍使用完整章节与知识点。 */
    private String cleanSectionTitle(String value) {
        if (value == null || value.isBlank()) return "未命名资源";
        return value.trim().replaceFirst("\\s*[：:]\\s*(?=\\d+(?:\\.\\d+)*\\b).*", "").trim();
    }

    public StateDTO markProgress(ProgressReq req) {
        int stage = req.getStage() == null ? 1 : req.getStage();
        List<String> allowedKinds = stage == 3 || stage == 4
                ? List.of("ppt", "mindmap", "video", "animation", "quiz", "code")
                : stage == 2 ? List.of("video", "quiz") : List.of("storybook", "game");
        if (req.getKind() == null || !allowedKinds.contains(req.getKind())) {
            throw new BizException(stage == 3 ? "初中资源类型不符合当前流程" : stage == 4 ? "高中资源类型不符合当前流程"
                    : stage == 2 ? "高年级资源类型只能是 video 或 quiz" : "低年级资源类型只能是 storybook 或 game");
        }
        if ((stage == 3 || stage == 4) && "code".equals(req.getKind())
                && !SubjectRules.supportsProgramming(req.getSubject())) {
            throw new BizException("编程资源只在信息科技或人工智能通识章节开放");
        }
        JuniorSubjectState state = stateService.find(req.getUserId(), stateService.normalizeSubject(req.getSubject()), stage);
        if (state == null) return null;
        List<ResourceItem> resources = stateService.resources(state);
        Map<String, Boolean> progress = stateService.progress(state);
        int targetIndex = -1;
        for (int i = 0; i < resources.size(); i++) {
            ResourceItem item = resources.get(i);
            if (req.getResourceKey() != null && req.getResourceKey().equals(item.getResourceKey())) {
                targetIndex = i;
                break;
            }
        }
        if (targetIndex < 0 && (req.getResourceKey() == null || req.getResourceKey().isBlank())) {
            for (int i = 0; i < resources.size(); i++) {
                ResourceItem item = resources.get(i);
                if (req.getKind().equals(item.getKind()) && !stateService.isCompleted(item, progress, resources)) {
                    targetIndex = i;
                    break;
                }
            }
        }
        if (targetIndex < 0 || !req.getKind().equals(resources.get(targetIndex).getKind())) {
            throw new BizException("未找到对应的学习资源");
        }
        if (stage <= 2) {
            for (int i = 0; i < targetIndex; i++) {
                if (!stateService.isCompleted(resources.get(i), progress, resources)) {
                    throw new BizException("请先按学习路径顺序完成前面的资源");
                }
            }
        }
        progress.put(resources.get(targetIndex).getResourceKey(), true);
        state.setProgressJson(stateService.write(progress));
        stateService.save(state);
        boolean pathNodesDone = stage <= 2 || reconcilePathProgress(state, resources, progress);
        boolean allResourcesDone = !resources.isEmpty()
                && resources.stream().allMatch(item -> stateService.isCompleted(item, progress, resources));
        if (allResourcesDone && pathNodesDone && "READY".equals(state.getWorkflowStage())) {
            state.setWorkflowStage("EVALUATING"); state.setWorkflowMessage("本章节已学完，正在进行学习评估"); stateService.save(state);
            Long userId = state.getUserId(); String subject = state.getSubject(); Integer stateStage = state.getStage();
            juniorTaskExecutor.execute(() -> advance(userId, subject, stateStage));
        }
        return stateService.toDTO(state);
    }

    /**
     * 初高中资源允许任意顺序学习，但路径状态只能形成连续完成前缀。
     * 每个节点必须同时具备并完成学习资源与练习资源。
     */
    boolean reconcilePathProgress(JuniorSubjectState state, List<ResourceItem> resources,
                                  Map<String, Boolean> progress) {
        PathDTO path = pathService.current(state.getUserId(), state.getSubject(), state.getStage());
        if (path == null || path.getNodes() == null || path.getNodes().isEmpty()
                || !java.util.Objects.equals(path.getPathId(), state.getPathId())) {
            return false;
        }
        boolean precedingNodesDone = true;
        boolean activeNodeAssigned = false;
        for (NodeDTO node : path.getNodes().stream()
                .sorted(java.util.Comparator.comparing(NodeDTO::getSeq,
                        java.util.Comparator.nullsLast(Integer::compareTo)))
                .toList()) {
            List<ResourceItem> nodeItems = resources.stream()
                    .filter(item -> java.util.Objects.equals(node.getNodeId(), item.getPathNodeId()))
                    .toList();
            boolean hasLearning = nodeItems.stream().anyMatch(item -> !isPracticeType(item.getKind()));
            boolean hasPractice = nodeItems.stream().anyMatch(item -> isPracticeType(item.getKind()));
            boolean currentNodeDone = hasLearning && hasPractice && nodeItems.stream()
                    .allMatch(item -> stateService.isCompleted(item, progress, resources));

            String desiredStatus;
            if (precedingNodesDone && currentNodeDone) {
                desiredStatus = "done";
            } else if (!activeNodeAssigned) {
                desiredStatus = "doing";
                activeNodeAssigned = true;
            } else {
                desiredStatus = "pending";
            }
            if (!desiredStatus.equals(node.getStatus())) {
                pathService.updateProgress(node.getNodeId(), desiredStatus);
            }
            precedingNodesDone = precedingNodesDone && currentNodeDone;
        }
        return precedingNodesDone;
    }

    public void advance(Long userId, String subject, Integer stage) {
        JuniorSubjectState state = stateService.find(userId, subject, stage == null ? 1 : stage);
        if (state == null) return;
        try {
            var evaluation = evaluationService.run(userId, subject);
            state.setEvaluationJson(objectMapper.writeValueAsString(evaluation));
            profileService.refresh(userId, subject, state.getProfileJson());
            archiveCurrentResourceBatch(state);
            boolean passed = Boolean.TRUE.equals(evaluation.getPassed());
            int currentChapterSeq = state.getChapterSeq() == null ? 1 : state.getChapterSeq();
            if (passed) {
                state.setChapterSeq(currentChapterSeq + 1);
                state.setWorkflowMessage("评估达到80分，正在准备下一完整章节");
            } else {
                // 当前章节评估未达标：保留同一章节序号，重新规划该章节的学习内容。
                state.setChapterSeq(currentChapterSeq);
                state.setWorkflowMessage("当前章节评估低于80分，正在重新规划本章节学习内容");
            }
            state.setResourcePlanJson(null); state.setResourcesJson("[]"); state.setProgressJson("{}");
            state.setWorkflowStage("PATH_GENERATING"); stateService.save(state);
            runWorkflow(userId, subject, stage == null ? 1 : stage, state.getProfileJson() == null ? "" : state.getProfileJson());
        } catch (Exception e) {
            state.setWorkflowStage("FAILED"); state.setWorkflowMessage("评估或下一章节生成失败，请刷新重试"); stateService.save(state);
        }
    }

    private String buildAnswers(OnboardingReq req) {
        return OnboardingProfileEvidence.build(req.getAnswers(), req.getStage(), req.getSubject());
    }

    private <T> T generateWithSafetyRetry(String label, Supplier<T> generation) {
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                return generation.get();
            } catch (BizException e) {
                if (e.getCode() != 422 || attempt == 2) throw e;
                log.warn("{}第 {} 次生成未通过内容审核，正在调用原智能体重新生成", label, attempt);
            }
        }
        throw new IllegalStateException(label + "重新生成失败");
    }

    private String fallbackProfile(String answers) { return fallbackProfile(answers, "小学低年级学习者"); }

    private String fallbackProfile(String answers, String summary) {
        return "{\"dimensions\":["
                + "{\"name\":\"知识掌握\",\"score\":60,\"comment\":\"等待学习记录补充后评估\"},"
                + "{\"name\":\"学习投入\",\"score\":60,\"comment\":\"等待学习时长补充后评估\"},"
                + "{\"name\":\"学习兴趣\",\"score\":70,\"comment\":\"等待学习偏好补充后评估\"},"
                + "{\"name\":\"纠错反思\",\"score\":60,\"comment\":\"等待错题复盘记录补充后评估\"},"
                + "{\"name\":\"实践应用\",\"score\":60,\"comment\":\"等待实践任务记录补充后评估\"},"
                + "{\"name\":\"学习习惯\",\"score\":60,\"comment\":\"等待持续学习记录补充后评估\"}],"
                + "\"summary\":\"[本地降级画像] " + summary + "\",\"source\":\""
                + answers.replace("\\", "\\\\").replace("\"", "\\\"")
                + "\",\"_generationStatus\":\"LOCAL_FALLBACK\"}";
    }

    private String failureMessage(String stageName, JuniorSubjectState state, Exception error) {
        String workflowStage = state.getWorkflowStage() == null ? "" : state.getWorkflowStage();
        String step = switch (workflowStage) {
            case "PROFILE_GENERATING" -> "学习画像生成";
            case "PATH_GENERATING" -> "学习路径规划";
            case "RESOURCE_PLANNING" -> "学习资源规划";
            case "RESOURCE_GENERATING" -> "学习资源生成";
            default -> "学习方案生成";
        };
        String detail = error == null || error.getMessage() == null
                ? "请检查对应智能体服务"
                : error.getMessage().trim();
        if (detail.isBlank()) detail = "请检查对应智能体服务";
        if (detail.length() > 160) detail = detail.substring(0, 160) + "...";
        return stageName + step + "失败：" + detail + "。请修复智能体服务后重试";
    }

}
