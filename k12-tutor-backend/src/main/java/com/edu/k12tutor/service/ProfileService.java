package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.StudyProfileAgentClient;
import com.edu.k12tutor.dto.ProfileDTOs.DimensionDTO;
import com.edu.k12tutor.dto.ProfileDTOs.ProfileDTO;
import com.edu.k12tutor.entity.StudentProfile;
import com.edu.k12tutor.entity.User;
import com.edu.k12tutor.mapper.QuizMapper;
import com.edu.k12tutor.mapper.StudentProfileMapper;
import com.edu.k12tutor.mapper.StudyRecordMapper;
import com.edu.k12tutor.mapper.UserMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * ============================================================
 * 学生画像服务
 * ------------------------------------------------------------
 * 职责:
 *   1. get: 查询画像, 无记录时自动生成一份并落库
 *   2. refresh: 汇总学习数据(时长/答题/错题) -> 调 5001 画像
 *      智能体重算; 失败降级为基于真实统计数据的本地画像。
 *   dimensions/interests 在库中存 JSON 字符串, 出参转结构化。
 * ============================================================
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final StudentProfileMapper profileMapper;
    private final UserMapper userMapper;
    private final StudyRecordMapper studyRecordMapper;
    private final QuizMapper quizMapper;
    private final StudyProfileAgentClient profileAgent;
    private final JuniorStateService juniorStateService;
    private final ContentSafetyService contentSafetyService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 查询画像: 无记录时先生成一份
     */
    public ProfileDTO get(Long userId) {
        return get(userId, null);
    }

    public ProfileDTO get(Long userId, String subject) {
        User user = userMapper.selectById(userId);
        ProfileScope scope = profileScope(user, subject);
        if (user != null && user.getStage() != null && (user.getStage() <= 2 || user.getStage() == 4) && subject != null && !subject.isBlank()) {
            var state = juniorStateService.find(userId, subject, user.getStage());
            if (state != null && state.getProfileJson() != null && !state.getProfileJson().isBlank()) {
                ProfileDTO dto = fromAgentJson(userId, state.getProfileJson());
                setScope(dto, scope);
                return dto;
            }
        }
        StudentProfile profile = profileMapper.selectByScope(userId, scope.stage(), scope.subject(), scope.textbook());
        if (profile == null) {
            return refresh(userId, subject, null);
        }
        return toDTO(profile);
    }

    /**
     * 刷新画像: 智能体优先, 失败降级本地画像; 结果 upsert 落库
     */
    public ProfileDTO refresh(Long userId) {
        return refresh(userId, null, null);
    }

    public ProfileDTO refresh(Long userId, String subject, String suppliedData) {
        User user = userMapper.selectById(userId);
        int stage = user == null || user.getStage() == null ? 3 : user.getStage();
        ProfileScope scope = profileScope(user, subject);
        String effectiveSubject = scope.subject();

        if ((stage <= 2 || stage == 4) && subject != null && !subject.isBlank()) {
            var state = juniorStateService.find(userId, subject, stage);
            if (state != null) {
                String data = suppliedData == null || suppliedData.isBlank() ? state.getProfileJson() : suppliedData;
                String stageLabel = stage == 4 ? "高中" : stage == 2 ? "小学高年级" : "小学低年级";
                String result = profileAgent.generate(stageLabel + "学科画像\n学科: " + subject + "\n" + (data == null ? "" : data), stage);
                if (result != null && !result.isBlank() && !GenerationProvenance.isDegraded(profileAgent)) {
                    contentSafetyService.requirePublishable(userId, "STUDENT_PROFILE", "STUDENT_PROFILE", null, result,
                            "K12 subject profile refresh");
                    state.setProfileJson(result);
                    juniorStateService.save(state);
                    ProfileDTO dto = fromAgentJson(userId, result);
                    setScope(dto, scope);
                    dto.setGeneration(GenerationProvenance.agent(profileAgent, "学生画像智能体"));
                    return dto;
                }
                if (state.getProfileJson() != null) {
                    ProfileDTO dto = fromAgentJson(userId, state.getProfileJson());
                    setScope(dto, scope);
                    dto.setGeneration(GenerationProvenance.stored("unknown"));
                    return dto;
                }
            }
        }

        // 汇总真实学习数据作为画像依据
        long totalSeconds = studyRecordMapper.sumTotalSecondsByScope(userId, effectiveSubject, scope.textbook());
        int quizTotal = quizMapper.sumTotalByScope(userId, effectiveSubject, scope.textbook());
        int quizScore = quizMapper.sumScoreByScope(userId, effectiveSubject, scope.textbook());
        int wrongCount = quizMapper.countWrongByScope(userId, effectiveSubject, scope.textbook());
        int correctRate = quizTotal == 0 ? 0 : (int) Math.round(quizScore * 100.0 / quizTotal);
        String studentData = "学段: " + stage + "; 学科: " + effectiveSubject + "; 教材: " + scope.textbook() + "; 累计学习时长: " + (totalSeconds / 60) + "分钟; "
                + "测验累计得分率: " + correctRate + "%; 错题数: " + wrongCount + "; "
                + "隐私要求: 不包含姓名、账号等身份信息，统一称该同学或你";

        // 1. 先调画像智能体
        String dimensionsJson = null;
        String summary = null;
        String interestsJson = null;
        String result = profileAgent.generate(studentData, stage);
        if (result != null && !result.isBlank()) {
            contentSafetyService.requirePublishable(userId, "STUDENT_PROFILE", "STUDENT_PROFILE", null, result,
                    "Private authenticated K12 learner profile; learning statistics are expected, identity data must be absent");
            try {
                JsonNode node = objectMapper.readTree(result);
                if (node.get("dimensions") != null && node.get("dimensions").isArray()) {
                    dimensionsJson = objectMapper.writeValueAsString(node.get("dimensions"));
                    summary = node.path("summary").asText("");
                    interestsJson = node.get("interests") != null
                            ? objectMapper.writeValueAsString(node.get("interests")) : "[]";
                }
            } catch (Exception e) {
                log.warn("画像智能体返回解析失败(将降级): {}", e.getMessage());
            }
        }

        // 2. 失败降级: 基于真实统计生成本地画像
        boolean degraded = dimensionsJson == null || GenerationProvenance.isDegraded(profileAgent);
        if (degraded) {
            try {
                List<DimensionDTO> dims = mockDimensions(stage, totalSeconds, correctRate, wrongCount);
                dimensionsJson = objectMapper.writeValueAsString(dims);
                summary = "[本地统计降级画像] " + mockSummary(stage, totalSeconds, correctRate);
                interestsJson = objectMapper.writeValueAsString(mockInterests(stage));
            } catch (Exception e) {
                // 理论上不会发生, 兜底空画像
                dimensionsJson = "[]";
                summary = "暂无画像数据";
                interestsJson = "[]";
            }
        }

        // Local statistical fallbacks are also publishable student-profile content and cannot bypass review.
        contentSafetyService.requirePublishable(userId, "STUDENT_PROFILE", "STUDENT_PROFILE", null,
                (summary == null ? "" : summary) + "\n" + dimensionsJson + "\n" + interestsJson,
                "Private authenticated K12 learner profile; learning statistics are expected, identity data must be absent");

        // 3. upsert 落库
        StudentProfile profile = profileMapper.selectByScope(userId, scope.stage(), scope.subject(), scope.textbook());
        if (profile == null) {
            profile = new StudentProfile();
            profile.setUserId(userId);
            profile.setStage(scope.stage());
            profile.setSubject(scope.subject());
            profile.setTextbook(scope.textbook());
            profile.setDimensions(dimensionsJson);
            profile.setSummary(summary);
            profile.setInterests(interestsJson);
            profileMapper.insert(profile);
        } else {
            profile.setDimensions(dimensionsJson);
            profile.setSummary(summary);
            profile.setInterests(interestsJson);
            profileMapper.updateByScope(profile);
        }
        // 重新查询拿到 updated_at
        ProfileDTO dto = toDTO(profileMapper.selectByScope(userId, scope.stage(), scope.subject(), scope.textbook()));
        dto.setGeneration(degraded
                ? GenerationProvenance.fallback(profileAgent, "学生画像智能体", "画像智能体不可用或返回格式无效")
                : GenerationProvenance.agent(profileAgent, "学生画像智能体"));
        return dto;
    }

    private ProfileScope profileScope(User user, String subject) {
        int stage = user == null || user.getStage() == null ? 3 : user.getStage();
        String effectiveSubject = subject == null || subject.isBlank() ? "信息科技" : subject.trim();
        Integer grade = user == null ? null : user.getGrade();
        String textbook = CurriculumScope.fromRegistration(user == null ? null : user.getTextbook(), grade, effectiveSubject);
        return new ProfileScope(stage, effectiveSubject, textbook);
    }

    private record ProfileScope(Integer stage, String subject, String textbook) {}

    /**
     * 实体 -> DTO: JSON 字符串转结构化
     */
    private ProfileDTO toDTO(StudentProfile profile) {
        ProfileDTO dto = new ProfileDTO();
        dto.setUserId(profile.getUserId());
        dto.setStage(profile.getStage());
        dto.setSubject(profile.getSubject());
        dto.setTextbook(profile.getTextbook());
        try {
            dto.setDimensions(profile.getDimensions() == null ? List.of()
                    : objectMapper.readValue(profile.getDimensions(), new TypeReference<List<DimensionDTO>>() {}));
        } catch (Exception e) {
            dto.setDimensions(List.of());
        }
        dto.setSummary(profile.getSummary());
        try {
            dto.setInterests(profile.getInterests() == null ? List.of()
                    : objectMapper.readValue(profile.getInterests(), new TypeReference<List<String>>() {}));
        } catch (Exception e) {
            dto.setInterests(List.of());
        }
        dto.setUpdatedAt(profile.getUpdatedAt() == null ? "" : profile.getUpdatedAt().format(FMT));
        dto.setGeneration(profile.getSummary() != null && profile.getSummary().startsWith("[本地统计降级画像]")
                ? GenerationProvenance.stored("local-fallback")
                : GenerationProvenance.stored("unknown"));
        return dto;
    }

    private ProfileDTO fromAgentJson(Long userId, String raw) {
        try {
            JsonNode node = objectMapper.readTree(raw);
            ProfileDTO dto = new ProfileDTO(); dto.setUserId(userId);
            if (node.path("dimensions").isArray()) dto.setDimensions(objectMapper.convertValue(node.path("dimensions"), new TypeReference<List<DimensionDTO>>() {})); else dto.setDimensions(List.of());
            dto.setSummary(node.path("summary").asText(""));
            dto.setInterests(node.path("interests").isArray() ? objectMapper.convertValue(node.path("interests"), new TypeReference<List<String>>() {}) : List.of());
            dto.setUpdatedAt(java.time.LocalDateTime.now().format(FMT));
            dto.setGeneration("LOCAL_FALLBACK".equals(node.path("_generationStatus").asText())
                    ? GenerationProvenance.stored("local-fallback") : GenerationProvenance.stored("unknown"));
            return dto;
        } catch (Exception e) {
            ProfileDTO dto = new ProfileDTO(); dto.setUserId(userId); dto.setDimensions(List.of()); dto.setInterests(List.of()); dto.setSummary(raw); dto.setUpdatedAt(java.time.LocalDateTime.now().format(FMT)); dto.setGeneration(GenerationProvenance.stored("unknown")); return dto;
        }
    }

    private void setScope(ProfileDTO dto, ProfileScope scope) {
        dto.setStage(scope.stage());
        dto.setSubject(scope.subject());
        dto.setTextbook(scope.textbook());
    }

    /**
     * 本地画像维度: 结合真实学习统计打分
     */
    private List<DimensionDTO> mockDimensions(int stage, long totalSeconds, int correctRate, int wrongCount) {
        List<DimensionDTO> dims = new ArrayList<>();
        // 知识掌握: 以测验得分率为主
        int knowledge = Math.max(40, Math.min(95, correctRate == 0 ? 60 : correctRate));
        // 学习投入: 按累计时长阶梯打分
        int diligence = totalSeconds >= 7200 ? 90 : totalSeconds >= 1800 ? 75 : 60;
        // 纠错意识: 错题越多说明暴露问题越充分(演示口径)
        int reflection = wrongCount >= 10 ? 80 : wrongCount >= 3 ? 70 : 60;
        dims.add(new DimensionDTO("知识掌握", knowledge,
                correctRate >= 80 ? "知识点掌握扎实" : "基础概念已入门, 部分知识点需巩固"));
        dims.add(new DimensionDTO("学习投入", diligence,
                diligence >= 80 ? "学习时间投入充足, 习惯良好" : "建议保持每天固定的学习时间"));
        dims.add(new DimensionDTO("学习兴趣", stage <= 2 ? 85 : 75,
                stage <= 2 ? "对新鲜事物充满好奇, 喜欢趣味互动" : "对技术原理有探究欲, 可加强项目实践"));
        dims.add(new DimensionDTO("纠错反思", reflection,
                wrongCount > 0 ? "已开始积累错题, 建议定期复盘" : "可多做测验暴露薄弱点"));
        dims.add(new DimensionDTO("实践应用", stage >= 3 ? 70 : 65,
                stage >= 3 ? "具备一定编程基础, 建议多做小项目" : "可从积木编程开始培养动手能力"));
        // Keep local fallback aligned with the six-dimensional profile contract.
        dims.add(new DimensionDTO("学习习惯", diligence >= 80 ? 85 : 68,
                diligence >= 80 ? "能够保持相对稳定的学习节奏" : "建议制定固定的学习计划并按时完成"));
        return dims;
    }

    /**
     * 本地画像综述: 按学段措辞
     */
    private String mockSummary(int stage, long totalSeconds, int correctRate) {
        long minutes = totalSeconds / 60;
        return switch (stage) {
            case 1 -> "这是一位充满好奇心的小探索家! 已经学习了 " + minutes + " 分钟, 最喜欢看绘本和玩闯关游戏。"
                    + "继续保持每天学一点的好习惯, 很快就能成为班里的AI小达人哦!";
            case 2 -> "学习态度认真, 累计学习 " + minutes + " 分钟, 测验正确率约 " + correctRate + "%。"
                    + "对语音识别、图像识别等话题兴趣浓厚, 建议下一步尝试积木编程, 把想法变成作品。";
            case 3 -> "具备良好的概念理解能力, 累计学习 " + minutes + " 分钟, 测验正确率约 " + correctRate + "%。"
                    + "建议在掌握概念后加强 Python 编程练习, 通过\"概念-例题-实践\"闭环加深理解。";
            default -> "学习目标明确, 累计投入 " + minutes + " 分钟, 测验正确率约 " + correctRate + "%。"
                    + "建议围绕高频考点开展专题训练, 坚持错题复盘, 并通过算法编程实践提升迁移能力。";
        };
    }

    /**
     * 本地兴趣标签: 按学段给出典型兴趣
     */
    private List<String> mockInterests(int stage) {
        return switch (stage) {
            case 1 -> List.of("机器人", "小动物识别", "语音故事", "闯关游戏");
            case 2 -> List.of("语音助手", "图像识别", "Scratch编程", "科学实验");
            case 3 -> List.of("Python编程", "机器学习", "算法思维", "科技前沿");
            default -> List.of("算法与数据结构", "神经网络", "编程竞赛", "AI伦理");
        };
    }
}
