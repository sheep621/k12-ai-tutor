package com.edu.k12tutor.service;

import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.JuniorDTOs.OnboardingReq;
import com.edu.k12tutor.dto.JuniorDTOs.ProgressReq;
import com.edu.k12tutor.dto.JuniorDTOs.ResourceItem;
import com.edu.k12tutor.dto.JuniorDTOs.ResourceHistoryBatch;
import com.edu.k12tutor.dto.JuniorDTOs.ResourcePlanDTO;
import com.edu.k12tutor.dto.JuniorDTOs.ResourcePlanItem;
import com.edu.k12tutor.dto.JuniorDTOs.StateDTO;
import com.edu.k12tutor.entity.JuniorSubjectState;
import com.edu.k12tutor.entity.User;
import com.edu.k12tutor.mapper.UserMapper;
import com.edu.k12tutor.mapper.JuniorStateMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 低年级状态仓库，表不存在时自动创建，兼容已有演示数据库。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JuniorStateService {
    private final JuniorStateMapper mapper;
    private final UserMapper userMapper;
    private final DataSource dataSource;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @PostConstruct
    public void ensureTable() {
        String sql = "CREATE TABLE IF NOT EXISTS junior_subject_state (" +
                "id BIGINT PRIMARY KEY AUTO_INCREMENT,user_id BIGINT NOT NULL,subject VARCHAR(32) NOT NULL," +
                "stage TINYINT NOT NULL DEFAULT 1,textbook VARCHAR(255) NOT NULL DEFAULT '人教版教材'," +
                "onboarding_completed TINYINT NOT NULL DEFAULT 0,profile_json MEDIUMTEXT,workflow_stage VARCHAR(32) NOT NULL DEFAULT 'ONBOARDING'," +
                "workflow_message VARCHAR(255),chapter_seq INT NOT NULL DEFAULT 1,chapter_id BIGINT,chapter_title VARCHAR(255),chapter_pinyin VARCHAR(255)," +
                "chapter_card_json MEDIUMTEXT,path_id BIGINT,resource_plan_json MEDIUMTEXT,resources_json MEDIUMTEXT,resource_history_json MEDIUMTEXT,progress_json TEXT,evaluation_json MEDIUMTEXT,updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP," +
                "UNIQUE KEY uk_junior_user_subject(user_id,subject,stage,textbook))";
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.execute(sql);
            // 兼容首次上线前创建的旧表：旧表没有 stage 时先补默认低年级阶段。
            try { s.execute("ALTER TABLE junior_subject_state ADD COLUMN stage TINYINT NOT NULL DEFAULT 1 AFTER subject"); } catch (Exception ignored) { }
            try { s.execute("ALTER TABLE junior_subject_state ADD COLUMN evaluation_json MEDIUMTEXT"); } catch (Exception ignored) { }
            try { s.execute("ALTER TABLE junior_subject_state ADD COLUMN resource_plan_json MEDIUMTEXT AFTER path_id"); } catch (Exception ignored) { }
            try { s.execute("ALTER TABLE junior_subject_state ADD COLUMN resource_history_json MEDIUMTEXT AFTER resources_json"); } catch (Exception ignored) { }
            try { s.execute("ALTER TABLE junior_subject_state DROP INDEX uk_junior_user_subject"); } catch (Exception ignored) { }
            try { s.execute("ALTER TABLE junior_subject_state ADD UNIQUE KEY uk_junior_user_subject(user_id,subject,stage,textbook)"); } catch (Exception ignored) { }
            // 为低年级学科隔离补充历史库字段；字段已存在时忽略异常。
            try { s.execute("ALTER TABLE study_record ADD COLUMN subject VARCHAR(32) NULL AFTER module"); } catch (Exception ignored) { }
            try { s.execute("ALTER TABLE evaluation_record ADD COLUMN subject VARCHAR(32) NULL AFTER user_id"); } catch (Exception ignored) { }
        } catch (Exception e) {
            log.warn("初始化低年级学科状态表失败: {}", e.getMessage());
        }
    }

    public JuniorSubjectState find(Long userId, String subject) {
        return find(userId, subject, 1);
    }

    public JuniorSubjectState find(Long userId, String subject, Integer stage) {
        String sub = normalizeSubject(subject);
        return mapper.select(userId, sub, stage == null ? 1 : stage, registeredTextbook(userId, sub));
    }

    public StateDTO get(Long userId, String subject, Integer stage) {
        String sub = normalizeSubject(subject);
        Integer effectiveStage = stage == null ? 1 : stage;
        String textbook = registeredTextbook(userId, sub);
        JuniorSubjectState state = mapper.select(userId, sub, effectiveStage, textbook);
        if (state == null) {
            state = new JuniorSubjectState();
            state.setUserId(userId);
            state.setSubject(sub);
            state.setStage(effectiveStage);
            state.setTextbook(textbook);
            state.setOnboardingCompleted(0);
            state.setWorkflowStage("ONBOARDING");
            state.setWorkflowMessage("请先完成学习画像引导");
            state.setChapterSeq(1);
            state.setResourcePlanJson(null);
            state.setResourcesJson("[]");
            state.setResourceHistoryJson("[]");
            state.setProgressJson("{}");
            mapper.insert(state);
        } else if (effectiveStage == 2 && needsSeniorRecovery(state)) {
            resetForSeniorOnboarding(state);
            mapper.update(state);
        }
        return toDTO(state);
    }

    public JuniorSubjectState beginOnboarding(OnboardingReq req, String profileInput) {
        String sub = normalizeSubject(req.getSubject());
        Integer effectiveStage = req.getStage() == null ? 1 : req.getStage();
        String resolvedTextbook = resolveOnboardingTextbook(req.getUserId(), req.getTextbook(), sub);
        JuniorSubjectState state = mapper.select(req.getUserId(), sub, effectiveStage, resolvedTextbook);
        if (state == null) {
            state = new JuniorSubjectState();
            state.setUserId(req.getUserId());
            state.setSubject(sub);
            state.setChapterSeq(1);
            state.setResourcePlanJson(null);
            state.setResourcesJson("[]");
            state.setResourceHistoryJson("[]");
            state.setProgressJson("{}");
            state.setOnboardingCompleted(1);
        }
        state.setStage(effectiveStage);
        state.setTextbook(resolvedTextbook);
        state.setOnboardingCompleted(1);
        state.setProfileJson(profileInput);
        state.setChapterSeq(1);
        state.setChapterId(null);
        state.setChapterTitle(null);
        state.setChapterPinyin(null);
        state.setChapterCardJson(null);
        state.setPathId(null);
        state.setResourcePlanJson(null);
        state.setResourcesJson("[]");
        if (state.getResourceHistoryJson() == null || state.getResourceHistoryJson().isBlank()) {
            state.setResourceHistoryJson("[]");
        }
        state.setProgressJson("{}");
        state.setEvaluationJson(null);
        state.setWorkflowStage("PROFILE_GENERATING");
        state.setWorkflowMessage("正在生成你的学习画像");
        if (state.getId() == null) mapper.insert(state); else mapper.update(state);
        return state;
    }

    /** Reset only a failed onboarding run so the next submission replaces its partial state. */
    public JuniorSubjectState restartFailedOnboarding(JuniorSubjectState state) {
        if (state == null) throw new BizException("当前学科状态不存在");
        boolean alreadyReset = "ONBOARDING".equals(state.getWorkflowStage())
                && (state.getOnboardingCompleted() == null || state.getOnboardingCompleted() == 0);
        if (!"FAILED".equals(state.getWorkflowStage()) && !alreadyReset) {
            throw new BizException("当前学习流程没有失败，无需重新开始引导");
        }
        state.setOnboardingCompleted(0);
        state.setProfileJson(null);
        state.setWorkflowStage("ONBOARDING");
        state.setWorkflowMessage("上次生成未完成，请从第一个问题重新开始引导");
        state.setChapterSeq(1);
        state.setChapterId(null);
        state.setChapterTitle(null);
        state.setChapterPinyin(null);
        state.setChapterCardJson(null);
        state.setPathId(null);
        state.setResourcePlanJson(null);
        state.setResourcesJson("[]");
        if (state.getResourceHistoryJson() == null || state.getResourceHistoryJson().isBlank()) {
            state.setResourceHistoryJson("[]");
        }
        state.setProgressJson("{}");
        state.setEvaluationJson(null);
        save(state);
        return state;
    }

    private boolean hasIllegalSeniorResources(JuniorSubjectState state) {
        if (state.getResourcesJson() == null || state.getResourcesJson().isBlank()) return false;
        try {
            List<ResourceItem> items = objectMapper.readValue(state.getResourcesJson(), new TypeReference<List<ResourceItem>>() {});
            return items.stream().anyMatch(item -> item == null || !List.of("video", "quiz").contains(item.getKind()));
        } catch (Exception e) {
            return true;
        }
    }

    private boolean needsSeniorRecovery(JuniorSubjectState state) {
        if (hasIllegalSeniorResources(state)) return true;
        boolean emptyResources = state.getResourcesJson() == null || state.getResourcesJson().isBlank()
                || "[]".equals(state.getResourcesJson().trim());
        return state.getOnboardingCompleted() != null && state.getOnboardingCompleted() == 1
                && emptyResources
                && ("FAILED".equals(state.getWorkflowStage()) || "READY".equals(state.getWorkflowStage()));
    }

    private void resetForSeniorOnboarding(JuniorSubjectState state) {
        state.setOnboardingCompleted(0);
        state.setProfileJson(null);
        state.setWorkflowStage("ONBOARDING");
        state.setWorkflowMessage("高年级资源配置已更新，请重新完成学习画像引导");
        state.setChapterSeq(1);
        state.setChapterId(null);
        state.setChapterTitle(null);
        state.setChapterPinyin(null);
        state.setChapterCardJson(null);
        state.setPathId(null);
        state.setResourcePlanJson(null);
        state.setResourcesJson("[]");
        if (state.getResourceHistoryJson() == null || state.getResourceHistoryJson().isBlank()) {
            state.setResourceHistoryJson("[]");
        }
        state.setProgressJson("{}");
        state.setEvaluationJson(null);
    }

    public void save(JuniorSubjectState state) {
        if (state.getId() == null) mapper.insert(state); else mapper.update(state);
    }

    private String resolveOnboardingTextbook(Long userId, String requested, String subject) {
        // Textbook and grade belong to registration/profile data. Onboarding answers
        // must never create a second subject state with a shorter edition name.
        return registeredTextbook(userId, subject);
    }

    private String registeredTextbook(Long userId, String subject) {
        User user = userMapper.selectById(userId);
        if (user == null) return "人教版教材";
        return CurriculumScope.fromRegistration(user.getTextbook(), user.getGrade(), subject);
    }

    public StateDTO markProgress(Long userId, String subject, String kind) {
        return markProgress(userId, subject, 1, kind);
    }

    public StateDTO markProgress(Long userId, String subject, Integer stage, String kind) {
        String sub = normalizeSubject(subject);
        JuniorSubjectState state = mapper.select(userId, sub, stage == null ? 1 : stage, registeredTextbook(userId, sub));
        if (state == null) return null;
        Map<String, Boolean> progress = parseMap(state.getProgressJson());
        progress.put(kind, true);
        state.setProgressJson(write(progress));
        mapper.update(state);
        return toDTO(state);
    }

    public Map<String, Boolean> progress(JuniorSubjectState state) {
        return parseMap(state.getProgressJson());
    }

    public List<ResourceItem> resources(JuniorSubjectState state) {
        try {
            List<ResourceItem> items = objectMapper.readValue(state.getResourcesJson() == null ? "[]" : state.getResourcesJson(), new TypeReference<List<ResourceItem>>() {});
            for (int i = 0; i < items.size(); i++) {
                ResourceItem item = items.get(i);
                if (item.getSequence() == null) item.setSequence(i + 1);
                if (item.getPairIndex() == null) item.setPairIndex((i / 2) + 1);
                if (item.getResourceKey() == null || item.getResourceKey().isBlank()) {
                    item.setResourceKey("legacy-" + (i + 1) + "-" + item.getKind());
                }
            }
            return items;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public ResourcePlanDTO resourcePlan(JuniorSubjectState state) {
        if (state.getResourcePlanJson() == null || state.getResourcePlanJson().isBlank()) return null;
        try { return objectMapper.readValue(state.getResourcePlanJson(), ResourcePlanDTO.class); }
        catch (Exception e) { return null; }
    }

    public List<ResourceHistoryBatch> resourceHistory(JuniorSubjectState state) {
        try {
            return objectMapper.readValue(state.getResourceHistoryJson() == null ? "[]" : state.getResourceHistoryJson(),
                    new TypeReference<List<ResourceHistoryBatch>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public boolean isCompleted(ResourceItem item, Map<String, Boolean> progress, List<ResourceItem> resources) {
        if (Boolean.TRUE.equals(progress.get(item.getResourceKey()))) return true;
        long sameKind = resources.stream().filter(candidate -> java.util.Objects.equals(candidate.getKind(), item.getKind())).count();
        return sameKind == 1 && Boolean.TRUE.equals(progress.get(item.getKind()));
    }

    public StateDTO toDTO(JuniorSubjectState state) {
        StateDTO dto = new StateDTO();
        dto.setUserId(state.getUserId()); dto.setSubject(state.getSubject()); dto.setStage(state.getStage());
        dto.setTextbook(state.getTextbook()); dto.setOnboardingCompleted(state.getOnboardingCompleted() != null && state.getOnboardingCompleted() == 1);
        dto.setWorkflowStage(state.getWorkflowStage()); dto.setWorkflowMessage(state.getWorkflowMessage()); dto.setChapterSeq(state.getChapterSeq());
        dto.setChapterId(state.getChapterId()); dto.setChapterTitle(state.getChapterTitle()); dto.setChapterPinyin(state.getChapterPinyin());
        try { dto.setProfile(state.getProfileJson() == null ? null : objectMapper.readValue(state.getProfileJson(), Object.class)); }
        catch (Exception e) { dto.setProfile(state.getProfileJson()); }
        List<ResourceHistoryBatch> history = resourceHistory(state);
        List<ResourceItem> resources = resources(state);
        // 完成最后一个章节后，工作流会归档并清空当前批次。接口仍回显最近一批
        // 已完成资源，供首页和资源中心继续复习，不改写已归档的真实状态。
        if (resources.isEmpty()
                && "COMPLETED".equals(state.getWorkflowStage())
                && !history.isEmpty()
                && history.get(0).getResources() != null) {
            resources = new ArrayList<>(history.get(0).getResources());
        }
        Map<String, Boolean> progress = progress(state);
        if (state.getStage() != null && (state.getStage() == 3 || state.getStage() == 4)) {
            resources.sort(java.util.Comparator.comparing(
                    ResourceItem::getSequence,
                    java.util.Comparator.nullsLast(Integer::compareTo)));
        }
        boolean previousDone = true;
        for (ResourceItem item : resources) {
            boolean done = "COMPLETED".equals(state.getWorkflowStage())
                    || isCompleted(item, progress, resources);
            item.setCompleted(done);
            boolean openLearning = state.getStage() != null && (state.getStage() == 3 || state.getStage() == 4);
            item.setUnlocked(openLearning || "COMPLETED".equals(state.getWorkflowStage()) || done || previousDone);
            previousDone = previousDone && done;
        }
        ResourcePlanDTO currentPlan = resourcePlan(state);
        hydrateGenerationCalls(currentPlan, resources, state.getUpdatedAt());
        dto.setPathId(state.getPathId()); dto.setResourcePlan(currentPlan); dto.setResources(resources);
        dto.setResourceHistory(history); dto.setProgress(progress);
        dto.setUpdatedAt(state.getUpdatedAt());
        try { dto.setEvaluation(state.getEvaluationJson() == null ? null : objectMapper.readValue(state.getEvaluationJson(), Object.class)); }
        catch (Exception e) { dto.setEvaluation(null); }
        try { dto.setChapterCard(state.getChapterCardJson() == null ? Map.of() : objectMapper.readValue(state.getChapterCardJson(), new TypeReference<Map<String,Object>>() {})); }
        catch (Exception e) { dto.setChapterCard(Map.of()); }
        return dto;
    }

    private void hydrateGenerationCalls(ResourcePlanDTO plan, List<ResourceItem> resources, java.time.LocalDateTime updatedAt) {
        // While a new plan is being generated, resources still points to the previous batch.
        // Never hydrate the new plan with IDs or completion data from that old batch.
        if (plan == null || !"COMPLETED".equals(plan.getStatus()) || plan.getItems() == null
                || resources == null || resources.isEmpty()) return;
        for (ResourcePlanItem item : plan.getItems()) {
            ResourceItem generated = resources.stream().filter(resource -> item.getType().equals(resource.getKind())).findFirst().orElse(null);
            if (generated == null) continue;
            if (item.getAgentName() == null) {
                item.setAgentName("animation".equals(item.getType()) ? "动画生成智能体（5007）"
                        : "quiz".equals(item.getType()) ? "习题生成智能体（5008）" : "资源生成智能体（5003）");
            }
            if (item.getGenerationStatus() == null) item.setGenerationStatus("COMPLETED");
            if (item.getGenerationMessage() == null) item.setGenerationMessage("调用成功，生成结果已写入当前资源");
            if (item.getResourceId() == null) item.setResourceId(generated.getResourceId());
            if (item.getQuizId() == null) item.setQuizId(generated.getQuizId());
            if (item.getCompletedAt() == null) item.setCompletedAt(plan.getCompletedAt() == null ? updatedAt : plan.getCompletedAt());
        }
    }

    private Map<String, Boolean> parseMap(String json) {
        try { return objectMapper.readValue(json == null ? "{}" : json, new TypeReference<LinkedHashMap<String,Boolean>>() {}); }
        catch (Exception e) { return new LinkedHashMap<>(); }
    }

    public String write(Object value) { try { return objectMapper.writeValueAsString(value); } catch (Exception e) { return "{}"; } }
    public String normalizeSubject(String subject) {
        if (subject == null || subject.isBlank()) return "语文";
        return "信息技术".equals(subject.trim()) ? "信息科技" : subject.trim();
    }
}
