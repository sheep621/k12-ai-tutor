package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.EffectEvaluationAgentClient;
import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.EvaluationDTOs.WrongPracticeDTO;
import com.edu.k12tutor.dto.EvaluationDTOs.EvaluationDTO;
import com.edu.k12tutor.dto.EvaluationDTOs.EvaluationRunReq;
import com.edu.k12tutor.dto.QuizDTOs.QuizDTO;
import com.edu.k12tutor.entity.EvaluationRecord;
import com.edu.k12tutor.entity.JuniorSubjectState;
import com.edu.k12tutor.entity.LearningPath;
import com.edu.k12tutor.entity.PathNode;
import com.edu.k12tutor.entity.User;
import com.edu.k12tutor.entity.WrongQuestion;
import com.edu.k12tutor.mapper.EvaluationMapper;
import com.edu.k12tutor.mapper.PathMapper;
import com.edu.k12tutor.mapper.QuizMapper;
import com.edu.k12tutor.mapper.StudyRecordMapper;
import com.edu.k12tutor.mapper.UserMapper;
import com.edu.k12tutor.mapper.JuniorStateMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * ============================================================
 * 学习效果评估服务
 * ------------------------------------------------------------
 * 职责:
 *   1. run: 汇总学习数据(时长/正确率/错题) -> 调 5005 评估
 *      智能体生成 markdown 报告; 失败降级为按学段风格的本地
 *      mock 报告; 结果落 evaluation_record 表。
 *   2. list: 历史评估记录查询。
 * ============================================================
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EvaluationService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final EvaluationMapper evaluationMapper;
    private final StudyRecordMapper studyRecordMapper;
    private final QuizMapper quizMapper;
    private final PathMapper pathMapper;
    private final UserMapper userMapper;
    private final EffectEvaluationAgentClient evaluationAgent;
    private final JuniorStateMapper juniorStateMapper;
    private final QuizService quizService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 执行评估: 智能体优先, 失败降级本地报告; 结果落库
     */
    public EvaluationDTO run(Long userId) {
        return run(userId, null);
    }

    public EvaluationDTO run(Long userId, String subject) {
        User user = userMapper.selectById(userId);
        int stage = user == null || user.getStage() == null ? 3 : user.getStage();
        String currentSubject = subject == null || subject.isBlank() ? null : subject;
        String currentTextbook = currentSubject == null ? null
                : CurriculumScope.fromRegistration(user == null ? null : user.getTextbook(),
                user == null ? null : user.getGrade(), currentSubject);

        // 汇总学习数据
        long totalSeconds = currentSubject == null ? studyRecordMapper.sumTotalSeconds(userId) : studyRecordMapper.sumTotalSecondsByScope(userId, currentSubject, currentTextbook);
        int quizTotal = currentSubject == null ? quizMapper.sumTotal(userId) : quizMapper.sumTotalByScope(userId, currentSubject, currentTextbook);
        int quizScore = currentSubject == null ? quizMapper.sumScore(userId) : quizMapper.sumScoreByScope(userId, currentSubject, currentTextbook);
        int wrongCount = currentSubject == null ? quizMapper.countWrong(userId) : quizMapper.countWrongByScope(userId, currentSubject, currentTextbook);
        int recordCount = currentSubject == null ? quizMapper.countRecords(userId) : quizMapper.countRecordsByScope(userId, currentSubject, currentTextbook);
        int correctRate = quizTotal == 0 ? 0 : (int) Math.round(quizScore * 100.0 / quizTotal);
        PathScore pathScore = currentPathScore(userId, currentSubject, stage, currentTextbook);

        String studyData = "学段: " + stage
                + "; 学科: " + (currentSubject == null ? "全学科" : currentSubject)
                + "; 累计学习时长: " + (totalSeconds / 60) + "分钟"
                + "; 测验次数: " + recordCount
                + "; 测验得分率: " + correctRate + "%"
                + "; 错题数: " + wrongCount;
        if (pathScore.chapterId() != null) {
            studyData += "; 当前完整章节学习完成度: " + pathScore.completionScore() + "%"
                    + "; 当前章节题目正确率: " + pathScore.accuracyScore() + "%"
                    + "; 当前学习路径综合分: " + pathScore.pathScore() + "分（80分及格）";
        }

        // 1. 先调评估智能体
        String report = evaluationAgent.generate(studyData);
        List<String> suggestions;
        // 2. 失败降级本地报告
        boolean degraded = report == null || report.isBlank()
                || GenerationProvenance.isDegraded(evaluationAgent);
        if (degraded) {
            report = mockReport(stage, totalSeconds, recordCount, correctRate, wrongCount);
            report = GenerationProvenance.fallbackNotice(
                    GenerationProvenance.fallback(evaluationAgent, "学习效果评估智能体", "").getFallbackReason()) + report;
        }
        suggestions = buildSuggestions(stage, correctRate, wrongCount, totalSeconds);

        // 3. 落库
        EvaluationRecord record = new EvaluationRecord();
        record.setUserId(userId);
        record.setSubject(currentSubject);
        record.setTextbook(currentTextbook);
        record.setReport(report);
        try {
            record.setSuggestions(objectMapper.writeValueAsString(suggestions));
        } catch (Exception e) {
            record.setSuggestions("[]");
        }
        evaluationMapper.insert(record);

        EvaluationDTO dto = new EvaluationDTO();
        dto.setEvaluationId(record.getId());
        dto.setReport(report);
        dto.setSuggestions(suggestions);
        dto.setCreatedAt(java.time.LocalDateTime.now().format(FMT));
        dto.setGeneration(degraded
                ? GenerationProvenance.fallback(evaluationAgent, "学习效果评估智能体", "")
                : GenerationProvenance.agent(evaluationAgent, "学习效果评估智能体"));
        applyPathScore(dto, pathScore);
        return dto;
    }

    /**
     * 错题分析的独立闭环：先由评估智能体分析错题，再把分析结果交给出题智能体。
     * 不落 evaluation_record，不刷新画像，不修改当前章节、路径或资源进度。
     */
    public WrongPracticeDTO wrongPractice(EvaluationRunReq req) {
        Long userId = req.getUserId();
        if (userId == null) throw new BizException("缺少用户信息");
        User user = userMapper.selectById(userId);
        String subject = req.getSubject() == null || req.getSubject().isBlank() ? "信息科技" : req.getSubject();
        int stage = user == null || user.getStage() == null ? 3 : user.getStage();
        String textbook = CurriculumScope.fromRegistration(user == null ? null : user.getTextbook(),
                user == null ? null : user.getGrade(), subject);
        List<WrongQuestion> wrongs = quizMapper.selectWrongByUserIdAndScope(userId, subject, textbook);
        if (wrongs.isEmpty()) throw new BizException("当前学科暂无错题，先完成练习后再进行错题分析");
        String studyData = buildWrongPracticeStudyData(subject, textbook, wrongs);
        String analysis = evaluationAgent.generate(studyData);
        boolean degraded = analysis == null || analysis.isBlank() || GenerationProvenance.isDegraded(evaluationAgent);
        if (degraded) {
            analysis = "当前错题主要集中在：" + wrongs.stream().map(WrongQuestion::getTopic)
                    .filter(value -> value != null && !value.isBlank()).distinct().limit(6)
                    .collect(Collectors.joining("、")) + "。请先理解错题解析，再完成下面的新题。";
        }
        QuizDTO quiz = quizService.generateFromWrongAnalysis(userId, stage, subject, textbook, wrongs,
                analysis, req.getCount());
        return new WrongPracticeDTO(analysis,
                degraded ? GenerationProvenance.fallback(evaluationAgent, "错题分析评估智能体", "")
                        : GenerationProvenance.agent(evaluationAgent, "错题分析评估智能体"),
                quiz, LocalDateTime.now().format(FMT));
    }

    /**
     * 临时评估: 用于进度/错题/差距评估, 不落库, 不更新画像。
     * 复用 effectEvaluation 智能体生成报告; 智能体不可用时降级为本地报告。
     */
    public EvaluationDTO preview(Long userId, String mode, String subject) {
        User user = userMapper.selectById(userId);
        int stage = user == null || user.getStage() == null ? 4 : user.getStage();
        String evalMode = mode == null || mode.isBlank() ? "progress" : mode;
        String currentSubject = subject == null || subject.isBlank() ? "全学科" : subject;
        String scopedSubject = "全学科".equals(currentSubject) ? "信息科技" : currentSubject;
        String currentTextbook = CurriculumScope.fromRegistration(user == null ? null : user.getTextbook(),
                user == null ? null : user.getGrade(), scopedSubject);

        boolean subjectScoped = !"全学科".equals(currentSubject);
        long totalSeconds = subjectScoped ? studyRecordMapper.sumTotalSecondsByScope(userId, currentSubject, currentTextbook) : studyRecordMapper.sumTotalSeconds(userId);
        int quizTotal = subjectScoped ? quizMapper.sumTotalByScope(userId, currentSubject, currentTextbook) : quizMapper.sumTotal(userId);
        int quizScore = subjectScoped ? quizMapper.sumScoreByScope(userId, currentSubject, currentTextbook) : quizMapper.sumScore(userId);
        int wrongCount = subjectScoped ? quizMapper.countWrongByScope(userId, currentSubject, currentTextbook) : quizMapper.countWrong(userId);
        int recordCount = subjectScoped ? quizMapper.countRecordsByScope(userId, currentSubject, currentTextbook) : quizMapper.countRecords(userId);
        int correctRate = quizTotal == 0 ? 0 : (int) Math.round(quizScore * 100.0 / quizTotal);

        LearningPath path = pathMapper.selectActiveByUserIdAndStage(
                userId,
                scopedSubject,
                stage,
                currentTextbook);
        List<PathNode> nodes = path == null ? List.of() : pathMapper.selectNodesByPathId(path.getId());
        List<WrongQuestion> wrongs = subjectScoped
                ? quizMapper.selectWrongByUserIdAndScope(userId, currentSubject, currentTextbook)
                : quizMapper.selectWrongByUserId(userId);

        String studyData = buildPreviewStudyData(evalMode, stage, currentSubject, totalSeconds,
                recordCount, correctRate, wrongCount, path, nodes, wrongs);
        String report = evaluationAgent.generate(studyData);
        boolean degraded = report == null || report.isBlank()
                || GenerationProvenance.isDegraded(evaluationAgent);
        if (degraded) {
            report = mockPreviewReport(evalMode, stage, currentSubject, totalSeconds,
                    recordCount, correctRate, wrongCount, path, nodes, wrongs);
            report = GenerationProvenance.fallbackNotice(
                    GenerationProvenance.fallback(evaluationAgent, "学习效果评估智能体", "").getFallbackReason()) + report;
        }

        EvaluationDTO dto = new EvaluationDTO();
        dto.setEvaluationId(null);
        dto.setReport(report);
        dto.setSuggestions(buildPreviewSuggestions(evalMode, correctRate, wrongCount, nodes));
        dto.setCreatedAt(LocalDateTime.now().format(FMT));
        dto.setGeneration(degraded
                ? GenerationProvenance.fallback(evaluationAgent, "学习效果评估智能体", "")
                : GenerationProvenance.agent(evaluationAgent, "学习效果评估智能体"));
        return dto;
    }

    private void applyPathScore(EvaluationDTO dto, PathScore score) {
        dto.setPathScore(score.pathScore());
        dto.setCompletionScore(score.completionScore());
        dto.setAccuracyScore(score.accuracyScore());
        dto.setPathTotal(score.pathTotal());
        dto.setPathCompleted(score.pathCompleted());
        dto.setPathQuizTotal(score.quizTotal());
        dto.setPathQuizCorrect(score.quizCorrect());
        dto.setPathWrongCount(score.wrongCount());
        dto.setPassed(score.pathScore() >= 80);
        dto.setScoreRule("当前路径综合分=学习完成度×50%+当前章节题目正确率×50%；低于80分时下次仍重新规划当前章节");
    }

    private PathScore currentPathScore(Long userId, String subject, int stage, String textbook) {
        if (subject == null || subject.isBlank() || textbook == null || textbook.isBlank()) {
            return PathScore.empty();
        }
        JuniorSubjectState state = juniorStateMapper.select(userId, subject, stage, textbook);
        if (state == null || state.getChapterId() == null) return PathScore.empty();
        int total = 0;
        int completed = 0;
        List<Long> currentQuizIds = new ArrayList<>();
        try {
            JsonNode resources = objectMapper.readTree(state.getResourcesJson() == null ? "[]" : state.getResourcesJson());
            JsonNode progress = objectMapper.readTree(state.getProgressJson() == null ? "{}" : state.getProgressJson());
            if (resources.isArray()) {
                total = resources.size();
                for (JsonNode item : resources) {
                    String key = item.path("resourceKey").asText("");
                    String kind = item.path("kind").asText("");
                    if (item.hasNonNull("quizId") && item.path("quizId").canConvertToLong()) {
                        long quizId = item.path("quizId").asLong();
                        if (quizId > 0 && !currentQuizIds.contains(quizId)) currentQuizIds.add(quizId);
                    }
                    if (progress.path(key).asBoolean(false) || (!kind.isBlank() && progress.path(kind).asBoolean(false))) completed++;
                }
            }
        } catch (Exception e) {
            log.warn("读取当前路径资源进度失败 userId={} subject={}: {}", userId, subject, e.getMessage());
        }
        // 完整章节闭环结束后工作流会归档并清空临时 resources/progress JSON。
        // 此时以数据库中的当前路径节点为权威来源，避免已完成章节被误算为 0%。
        if (total == 0) {
            LearningPath activePath = pathMapper.selectActiveByUserIdAndStage(userId, subject, stage, textbook);
            if (activePath != null && java.util.Objects.equals(activePath.getChapterId(), state.getChapterId())) {
                List<PathNode> nodes = pathMapper.selectNodesByPathId(activePath.getId());
                total = nodes.size();
                completed = (int) nodes.stream().filter(node -> "done".equalsIgnoreCase(node.getStatus())).count();
            }
        }
        int completion = total == 0 ? 0 : Math.round(completed * 100f / total);
        int quizTotal;
        int quizScore;
        int wrongCount;
        if (!currentQuizIds.isEmpty()) {
            quizTotal = quizMapper.sumLatestTotalByQuizIds(userId, currentQuizIds);
            quizScore = quizMapper.sumLatestScoreByQuizIds(userId, currentQuizIds);
            wrongCount = quizMapper.countWrongByQuizIds(userId, currentQuizIds);
        } else {
            quizTotal = quizMapper.sumTotalByChapter(userId, state.getChapterId());
            quizScore = quizMapper.sumScoreByChapter(userId, state.getChapterId());
            wrongCount = quizMapper.countWrongByChapter(userId, state.getChapterId());
        }
        if (currentQuizIds.isEmpty() && quizTotal == 0 && state.getChapterTitle() != null && !state.getChapterTitle().isBlank()) {
            quizTotal = quizMapper.sumTotalByChapterScopeOrTitle(userId, subject, textbook, state.getChapterId(), state.getChapterTitle());
            quizScore = quizMapper.sumScoreByChapterScopeOrTitle(userId, subject, textbook, state.getChapterId(), state.getChapterTitle());
            wrongCount = quizMapper.countWrongByChapterScopeOrTitle(userId, subject, textbook, state.getChapterId(), state.getChapterTitle());
        }
        int quizCorrect = Math.min(quizTotal, Math.max(0, quizScore));
        int accuracy = quizTotal == 0 ? completion : Math.round(quizScore * 100f / quizTotal);
        int score = Math.round(completion * 0.5f + accuracy * 0.5f);
        return new PathScore(state.getChapterId(), score, completion, accuracy, total, completed,
                quizTotal, quizCorrect, wrongCount);
    }

    private String buildWrongPracticeStudyData(String subject, String textbook, List<WrongQuestion> wrongs) {
        StringBuilder b = new StringBuilder("错题专项分析，不更新学生画像，不推进学习路径。学科: ")
                .append(subject).append("；教材: ").append(textbook).append("\n");
        wrongs.stream().limit(30).forEach(w -> b.append("知识点=").append(w.getTopic())
                .append("；题目=").append(w.getQuestion()).append("；正确答案=").append(w.getRightAnswer())
                .append("；学生答案=").append(w.getMyAnswer()).append("；解析=").append(w.getExplainText()).append("\n"));
        b.append("请归纳知识点覆盖、典型错误模式和新题训练重点；不要修改画像或当前章节状态。");
        return b.toString();
    }

    private record PathScore(Long chapterId, int pathScore, int completionScore, int accuracyScore,
                             int pathTotal, int pathCompleted, int quizTotal, int quizCorrect, int wrongCount) {
        private static PathScore empty() { return new PathScore(null, 0, 0, 0, 0, 0, 0, 0, 0); }
    }

    /**
     * 历史评估列表
     */
    public List<EvaluationDTO> list(Long userId) {
        return list(userId, null);
    }

    public List<EvaluationDTO> list(Long userId, String subject) {
        boolean subjectScoped = subject != null && !subject.isBlank();
        List<EvaluationRecord> records = subjectScoped
                ? evaluationMapper.selectByUserIdAndSubject(userId, subject)
                : evaluationMapper.selectByUserId(userId);
        return records.stream().map(r -> {
            EvaluationDTO dto = new EvaluationDTO();
            dto.setEvaluationId(r.getId());
            dto.setReport(r.getReport());
            try {
                dto.setSuggestions(r.getSuggestions() == null ? List.of()
                        : objectMapper.readValue(r.getSuggestions(), new TypeReference<List<String>>() {}));
            } catch (Exception e) {
                dto.setSuggestions(List.of());
            }
            dto.setCreatedAt(r.getCreatedAt() == null ? "" : r.getCreatedAt().format(FMT));
            dto.setGeneration(r.getReport() != null && r.getReport().startsWith("> **内容来源：本地演示降级**")
                    ? GenerationProvenance.stored("local-fallback")
                    : GenerationProvenance.stored("unknown"));
            return dto;
        }).toList();
    }

    /**
     * 本地降级评估报告(markdown): 按学段调整措辞与侧重点
     */
    private String mockReport(int stage, long totalSeconds, int recordCount, int correctRate, int wrongCount) {
        long minutes = totalSeconds / 60;
        String header = "# 学习效果评估报告\n\n";
        String dataSection = "## 一、学习数据概览\n\n"
                + "| 指标 | 数值 |\n|---|---|\n"
                + "| 累计学习时长 | " + minutes + " 分钟 |\n"
                + "| 测验次数 | " + recordCount + " 次 |\n"
                + "| 测验得分率 | " + correctRate + "% |\n"
                + "| 累计错题 | " + wrongCount + " 道 |\n\n";
        String analysis = switch (stage) {
            case 1 -> "## 二、小星星成长记 🌟\n\n"
                    + "小朋友学习真认真! 已经坚持学习 " + minutes + " 分钟啦。"
                    + (correctRate >= 80 ? "闯关成功率很高, 是个聪明的小探索家!" : "闯关中遇到了一些小怪兽, 没关系, 多练几次就能打败它们!")
                    + "\n\n## 三、老师的悄悄话 💬\n\n继续保持好奇心, 每天和小智一起学一点新本领, 你会越来越棒的!\n";
            case 2 -> "## 二、学习表现分析\n\n"
                    + "学习节奏稳定, 累计投入 " + minutes + " 分钟。"
                    + (correctRate >= 80 ? "测验正确率优秀, 知识掌握牢固。" : "测验正确率还有提升空间, 部分知识点需要再巩固。")
                    + "\n\n## 三、下一步计划\n\n1. 把错题本里的题目重新做一遍;\n2. 尝试用自己的话给同学讲解学过的知识;\n3. 挑战下一关卡, 赢取更多积分!\n";
            case 3 -> "## 二、学习表现分析\n\n"
                    + "**优势**: 保持了规律的学习投入(" + minutes + " 分钟), 概念理解能力良好。\n\n"
                    + "**不足**: " + (correctRate >= 80 ? "整体掌握较好, 可加强综合应用题训练。" : "得分率 " + correctRate + "%, 说明部分概念停留在记忆层面, 缺少推理应用。")
                    + "\n\n## 三、提升建议\n\n1. 对每道错题写出错因分析;\n2. 用 Python 把学过的算法亲手实现一遍;\n3. 每章学完后画知识结构图, 建立概念联系。\n";
            default -> "## 二、学习诊断\n\n"
                    + "**数据解读**: 累计学习 " + minutes + " 分钟, 测验得分率 " + correctRate + "%, 错题 " + wrongCount + " 道。"
                    + (correctRate >= 80 ? "知识体系较为完整, 处于\"熟练-迁移\"阶段。" : "存在薄弱环节, 建议进入\"错题驱动\"的针对性复习阶段。")
                    + "\n\n## 三、备考策略\n\n1. **错题归类**: 按知识点与错因(概念/审题/方法)双维度归类;\n"
                    + "2. **专题突破**: 对正确率低于 70% 的专题集中训练;\n"
                    + "3. **限时训练**: 模拟测验环境, 提升解题速度与稳定性;\n"
                    + "4. **定期复盘**: 每周回顾错题本, 检验同类题是否已掌握。\n";
        };
        return header + dataSection + analysis;
    }

    /**
     * 学习建议列表: 按学段与数据情况生成
     */
    private List<String> buildSuggestions(int stage, int correctRate, int wrongCount, long totalSeconds) {
        return switch (stage) {
            case 1 -> List.of(
                    "每天跟小智学习10分钟, 养成好习惯",
                    "多看看有趣的AI绘本故事",
                    "和爸爸妈妈分享今天学到的新本领");
            case 2 -> List.of(
                    "把错题本里的题目重做一遍",
                    "每学完一课就做一次闯关测验",
                    "试着用Scratch把学到的知识做成小作品");
            case 3 -> List.of(
                    correctRate >= 80 ? "进入下一章节, 保持学习节奏" : "优先复习正确率较低的知识点",
                    "用Python动手实现学过的算法示例",
                    "每章学完绘制一张知识结构图");
            default -> List.of(
                    wrongCount > 5 ? "集中复盘错题本, 按错因分类突破" : "保持错题清零的好习惯",
                    correctRate >= 80 ? "开展专题提高训练与真题演练" : "回归基础概念, 夯实薄弱专题",
                    totalSeconds < 1800 ? "增加每日学习时长至30分钟以上" : "保持当前学习投入, 注意劳逸结合");
        };
    }

    private String buildPreviewStudyData(String mode, int stage, String subject, long totalSeconds,
                                         int recordCount, int correctRate, int wrongCount,
                                         LearningPath path, List<PathNode> nodes, List<WrongQuestion> wrongs) {
        long done = nodes.stream().filter(n -> "done".equalsIgnoreCase(n.getStatus())).count();
        long doing = nodes.stream().filter(n -> "doing".equalsIgnoreCase(n.getStatus())).count();
        long pending = nodes.stream().filter(n -> "pending".equalsIgnoreCase(n.getStatus())).count();
        String nodeText = nodes.stream()
                .map(n -> {
                    String point = n.getKnowledgePoint() == null || n.getKnowledgePoint().isBlank()
                            ? n.getTitle() : n.getKnowledgePoint();
                    return n.getSeq() + "." + point + "(" + n.getStatus() + ")";
                })
                .collect(Collectors.joining("; "));
        String wrongText = wrongs.stream().limit(12)
                .map(w -> "题目:" + w.getQuestion() + "; 我的答案:" + w.getMyAnswer()
                        + "; 正确答案:" + w.getRightAnswer() + "; 主题:" + w.getTopic()
                        + "; 解析:" + w.getExplainText())
                .collect(Collectors.joining("\n"));

        String instruction = switch (mode) {
            case "wrong" -> "请只做错题评估: 分析错题类型、错题原因、后续改进方向。不要给出画像更新结论。";
            case "gap" -> "请只做差距评估: 对比当前学习数据和学习目标之间的差距, 给出优先补强路径。不要给出画像更新结论。";
            default -> "请只做进度评估: 从当前学习路径节点完成情况分析学习进度。不要给出画像更新结论。";
        };

        return "评估类型: " + mode
                + "\n要求: " + instruction
                + "\n学段: " + stage
                + "\n学科: " + subject
                + "\n累计学习时长: " + (totalSeconds / 60) + "分钟"
                + "\n测验次数: " + recordCount
                + "\n测验得分率: " + correctRate + "%"
                + "\n错题数: " + wrongCount
                + "\n学习目标: " + (path == null ? "暂无学习路径" : path.getGoal())
                + "\n路径节点总数: " + nodes.size()
                + "\n已完成节点: " + done
                + "\n进行中节点: " + doing
                + "\n待开始节点: " + pending
                + "\n路径节点详情: " + (nodeText.isBlank() ? "暂无" : nodeText)
                + "\n错题样本:\n" + (wrongText.isBlank() ? "暂无错题" : wrongText);
    }

    private String mockPreviewReport(String mode, int stage, String subject, long totalSeconds,
                                     int recordCount, int correctRate, int wrongCount,
                                     LearningPath path, List<PathNode> nodes, List<WrongQuestion> wrongs) {
        long total = nodes.size();
        long done = nodes.stream().filter(n -> "done".equalsIgnoreCase(n.getStatus())).count();
        long doing = nodes.stream().filter(n -> "doing".equalsIgnoreCase(n.getStatus())).count();
        int progress = total == 0 ? 0 : (int) Math.round(done * 100.0 / total);
        String goal = path == null || path.getGoal() == null ? subject + "阶段目标" : path.getGoal();

        if ("wrong".equals(mode)) {
            String topicSummary = wrongTopicSummary(wrongs);
            return "# 错题评估报告\n\n"
                    + "## 一、错题概览\n\n"
                    + "| 指标 | 数值 |\n|---|---|\n"
                    + "| 当前错题数 | " + wrongCount + " 道 |\n"
                    + "| 测验得分率 | " + correctRate + "% |\n"
                    + "| 高频错题主题 | " + topicSummary + " |\n\n"
                    + "## 二、错题原因判断\n\n"
                    + "当前错题主要集中在 `" + topicSummary + "`。常见原因包括概念边界不清、题干信息提取不完整、解题步骤缺少检查，以及同类题迁移不足。\n\n"
                    + "## 三、后续改进方向\n\n"
                    + "1. 按知识点重新归类错题，不只看答案是否正确。\n"
                    + "2. 每类错题至少补做 3 道同构题，确认不是偶然做对。\n"
                    + "3. 复盘时写清楚“错在哪里、为什么错、下次如何避免”。\n";
        }

        if ("gap".equals(mode)) {
            return "# 差距评估报告\n\n"
                    + "## 一、目标与现状\n\n"
                    + "- 学习目标：" + goal + "\n"
                    + "- 路径完成率：" + progress + "%\n"
                    + "- 测验得分率：" + correctRate + "%\n"
                    + "- 累计学习时长：" + (totalSeconds / 60) + " 分钟\n\n"
                    + "## 二、主要差距\n\n"
                    + (progress < 60 ? "- 路径推进不足，目标拆解后执行还不够稳定。\n" : "- 路径推进基本稳定，需要提高节点完成质量。\n")
                    + (correctRate < 80 ? "- 练习表现距离熟练掌握仍有差距，需要回到薄弱专题做针对训练。\n" : "- 正确率较好，下一步差距主要在综合题迁移和限时稳定性。\n")
                    + (wrongCount > 0 ? "- 错题仍未清零，说明部分知识点没有完成闭环复盘。\n" : "- 错题较少，可以增加更高难度题型检测上限。\n")
                    + "\n## 三、优先补强建议\n\n"
                    + "1. 优先完成正在进行的路径节点。\n"
                    + "2. 把错题主题和路径节点对齐，先补最影响目标达成的知识点。\n"
                    + "3. 每周用一次效果评估确认差距是否缩小。\n";
        }

        return "# 进度评估报告\n\n"
                + "## 一、学习路径进度\n\n"
                + "| 指标 | 数值 |\n|---|---|\n"
                + "| 学习目标 | " + goal + " |\n"
                + "| 节点总数 | " + total + " 个 |\n"
                + "| 已完成节点 | " + done + " 个 |\n"
                + "| 进行中节点 | " + doing + " 个 |\n"
                + "| 完成率 | " + progress + "% |\n\n"
                + "## 二、进度判断\n\n"
                + (total == 0 ? "当前还没有学习路径，请先在学习路径页生成路径。\n\n"
                : progress >= 80 ? "当前路径推进较快，适合进入综合训练和查漏补缺阶段。\n\n"
                : progress >= 40 ? "当前路径推进中等，需要稳定完成正在进行的节点。\n\n"
                : "当前路径推进偏慢，建议先减少并行任务，集中完成 1 个核心节点。\n\n")
                + "## 三、下一步建议\n\n"
                + "1. 优先处理状态为“进行中”的节点。\n"
                + "2. 每完成一个节点后进入资源中心补充资料，再用练习测试验证掌握度。\n"
                + "3. 如果连续两天没有推进，重新生成或调整学习路径。\n";
    }

    private String wrongTopicSummary(List<WrongQuestion> wrongs) {
        if (wrongs == null || wrongs.isEmpty()) return "暂无错题";
        Map<String, Long> counts = wrongs.stream().collect(Collectors.groupingBy(
                w -> w.getTopic() == null || w.getTopic().isBlank() ? "未分类" : w.getTopic(),
                LinkedHashMap::new,
                Collectors.counting()));
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder()))
                .limit(3)
                .map(e -> e.getKey() + "(" + e.getValue() + ")")
                .collect(Collectors.joining(", "));
    }

    private List<String> buildPreviewSuggestions(String mode, int correctRate, int wrongCount, List<PathNode> nodes) {
        if ("wrong".equals(mode)) {
            return List.of(
                    wrongCount > 0 ? "按知识点和错因双维度整理错题" : "当前错题较少，可以增加综合题暴露潜在问题",
                    "每类错题补做同构题，确认真正掌握",
                    "错题复盘只作为临时分析，不写入评估历史");
        }
        if ("gap".equals(mode)) {
            return List.of(
                    correctRate < 80 ? "优先补强低正确率专题" : "增加题型迁移和限时训练",
                    "把学习目标拆回路径节点逐项完成",
                    "差距评估只作为临时分析，不更新画像");
        }
        long doing = nodes.stream().filter(n -> "doing".equalsIgnoreCase(n.getStatus())).count();
        return List.of(
                doing > 0 ? "优先完成正在进行的路径节点" : "先生成或激活一个学习路径节点",
                "完成节点后进入资源中心补充专题资源",
                "进度评估只作为临时分析，不写入评估历史");
    }
}
