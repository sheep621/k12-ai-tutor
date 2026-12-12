package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.GameQuizAgentClient;
import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.QuizDTOs.AnswerItem;
import com.edu.k12tutor.dto.QuizDTOs.QuestionDTO;
import com.edu.k12tutor.dto.QuizDTOs.QuizDTO;
import com.edu.k12tutor.dto.QuizDTOs.QuizGenerateReq;
import com.edu.k12tutor.dto.QuizDTOs.QuizSubmitReq;
import com.edu.k12tutor.dto.QuizDTOs.QuizSubmitResp;
import com.edu.k12tutor.dto.QuizDTOs.ResultItem;
import com.edu.k12tutor.dto.QuizDTOs.WrongItemDTO;
import com.edu.k12tutor.entity.Quiz;
import com.edu.k12tutor.entity.QuizQuestion;
import com.edu.k12tutor.entity.QuizRecord;
import com.edu.k12tutor.entity.WrongQuestion;
import com.edu.k12tutor.entity.User;
import com.edu.k12tutor.mapper.QuizMapper;
import com.edu.k12tutor.mapper.UserMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ============================================================
 * 游戏化测验服务
 * ------------------------------------------------------------
 * 职责:
 *   1. generate: 调 5008 出题智能体生成题目, 失败降级为按学段
 *      风格的本地 mock 题库; 题目落 quiz/quiz_question 表。
 *      options 在库中存 JSON 字符串, 出参转 List&lt;String&gt;。
 *   2. submit: 自动判分 -> 写 quiz_record -> 错题写 wrong_question
 *      -> 按答对题目的 points 给用户加积分, level=points/100+1
 *      -> 返回按学段风格的鼓励语(低龄"太棒啦!🎉", 高中给正确率与复盘建议)。
 *   3. wrongbook: 错题本查询。
 * ============================================================
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuizService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final QuizMapper quizMapper;
    private final UserMapper userMapper;
    private final GameQuizAgentClient quizAgent;
    private final ContentSafetyService contentSafetyService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /* ============================================================
     * 出题
     * ============================================================ */

    /**
     * 生成测验: 先调智能体, 失败降级 mock; 题目落库并返回
     */
    @Transactional
    public QuizDTO generate(QuizGenerateReq req) {
        return generateInternal(req, null);
    }

    /**
     * 错题分析专用出题入口。它使用错题评估结果作为出题上下文，
     * 生成独立测验，不写入当前学习路径资源链。
     */
    @Transactional
    public QuizDTO generateFromWrongAnalysis(Long userId, Integer stage, String subject,
                                             String textbook, List<WrongQuestion> wrongs,
                                             String analysis, Integer count) {
        if (wrongs == null || wrongs.isEmpty()) throw new BizException("当前学科暂无错题，无法生成错题专项练习");
        String topics = wrongs.stream()
                .map(WrongQuestion::getTopic)
                .filter(value -> value != null && !value.isBlank())
                .distinct()
                .limit(8)
                .reduce((a, b) -> a + "、" + b)
                .orElse(subject + "错题知识点");
        QuizGenerateReq req = new QuizGenerateReq();
        req.setUserId(userId);
        req.setStage(stage);
        req.setSubject(subject);
        req.setTextbook(textbook);
        req.setTopic("错题专项新练习：" + topics);
        req.setCount(count == null || count < 1 ? 8 : Math.min(count, 20));
        StringBuilder context = new StringBuilder("这是独立的错题分析重练流程。请根据错题评估结果生成与原题不同的新题，覆盖相同知识点和错误类型，题目必须可判分。\n");
        context.append("错题评估结果：").append(analysis == null ? "暂无，仍需依据错题快照" : analysis).append("\n错题快照：\n");
        wrongs.stream().limit(20).forEach(w -> context.append("- 知识点:").append(w.getTopic())
                .append("；题目:").append(w.getQuestion()).append("；正确答案:").append(w.getRightAnswer())
                .append("；我的答案:").append(w.getMyAnswer()).append("\n"));
        return generateInternal(req, context.toString());
    }

    private QuizDTO generateInternal(QuizGenerateReq req, String wrongAnalysisContext) {
        int stage = req.getStage() == null ? 3 : req.getStage();
        // 学科缺省"信息科技", 兼容旧调用
        String subject = req.getSubject() == null || req.getSubject().isBlank()
                ? "信息科技" : req.getSubject();
        req.setTextbook(resolveTextbook(req.getUserId(), subject, req.getTextbook()));
        String topic = req.getTopic() == null || req.getTopic().isBlank() ? subject + "基础" : req.getTopic();
        int count = req.getCount() == null || req.getCount() <= 0 ? 5 : Math.min(req.getCount(), 10);

        // 1. 先调出题智能体(带学科语境)
        List<QuizQuestion> questions;
        try {
            String agentTopic = wrongAnalysisContext == null ? topic : topic + "\n" + wrongAnalysisContext;
            questions = parseAgent(quizAgent.generate(agentTopic, stage, subject, count));
        } catch (Exception e) {
            log.warn("出题智能体不可用，使用本地练习降级: {}", e.getMessage());
            questions = null;
        }
        String title = wrongAnalysisContext == null
                ? subject + "·" + topic + (stage <= 2 ? " 闯关挑战" : stage == 3 ? " 随堂测验" : " 专题测验")
                : "错题专项新练习·" + subject;
        // 2. 失败降级本地 mock 题库(信息科技保留原题, 其他学科用学习方法通用题嵌入学科语境)
        boolean degraded = questions == null || questions.isEmpty()
                || GenerationProvenance.isDegraded(quizAgent);
        if (degraded) {
            if (questions == null || questions.isEmpty()) {
                questions = mockQuestions(topic, stage, subject, count);
            }
            title = "[本地降级] " + title;
        }
        // The question body and explanation are checked independently for traceable release decisions.
        try {
            String questionPayload = objectMapper.writeValueAsString(questions.stream().map(q -> Map.of(
                    "question", q.getQuestion(), "options", q.getOptions(), "answer", q.getAnswer())).toList());
            String explanationPayload = objectMapper.writeValueAsString(questions.stream().map(QuizQuestion::getExplainText).toList());
            contentSafetyService.requirePublishable(req.getUserId(), "QUIZ", "QUIZ", null, questionPayload,
                    "K12 quiz questions and answers for " + subject + ": " + topic);
            contentSafetyService.requirePublishable(req.getUserId(), "QUIZ_EXPLANATION", "QUIZ_EXPLANATION", null,
                    explanationPayload, "K12 quiz explanations for " + subject + ": " + topic);
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(503, "习题内容序列化失败，已阻断发布：" + e.getMessage());
        }

        // 3. 落库: quiz + quiz_question
        Quiz quiz = new Quiz();
        quiz.setUserId(req.getUserId());
        quiz.setTitle(title);
        quiz.setTopic(topic);
        quiz.setSubject(subject);
        quiz.setStage(stage);
        quiz.setTextbook(req.getTextbook());
        quiz.setChapterId(req.getChapterId());
        quizMapper.insertQuiz(quiz);
        for (QuizQuestion q : questions) {
            q.setQuizId(quiz.getId());
            quizMapper.insertQuestion(q);
        }

        // 4. 组装出参(options JSON字符串 -> List<String>)
        QuizDTO dto = new QuizDTO();
        dto.setQuizId(quiz.getId());
        dto.setTitle(title);
        dto.setQuestions(questions.stream().map(this::toQuestionDTO).toList());
        dto.setGeneration(degraded
                ? GenerationProvenance.fallback(quizAgent, "游戏化练习生成智能体", "出题智能体不可用或返回格式无效")
                : GenerationProvenance.agent(quizAgent, "游戏化练习生成智能体"));
        return dto;
    }

    /** 查询已经生成的独立测验，供错题专项练习跳转后继续作答。 */
    public QuizDTO get(Long quizId, Long userId) {
        Quiz quiz = quizMapper.selectQuizById(quizId);
        if (quiz == null || (userId != null && !userId.equals(quiz.getUserId()))) {
            throw new BizException("测验不存在");
        }
        List<QuizQuestion> questions = quizMapper.selectQuestionsByQuizId(quizId);
        return new QuizDTO(quiz.getId(), quiz.getTitle(), questions.stream().map(this::toQuestionDTO).toList(),
                GenerationProvenance.stored("quiz-" + quizId));
    }

    /**
     * 解析出题智能体返回 {title, questions:[{type,question,options,answer,explain,points,emoji}]}
     */
    private List<QuizQuestion> parseAgent(JsonNode resp) {
        if (resp == null || resp.get("questions") == null || !resp.get("questions").isArray()
                || resp.get("questions").isEmpty()) {
            return null;
        }
        List<QuizQuestion> list = new ArrayList<>();
        try {
            for (JsonNode n : resp.get("questions")) {
                QuizQuestion q = new QuizQuestion();
                q.setType(n.path("type").asText("choice"));
                q.setQuestion(n.path("question").asText(""));
                // options 可能是数组或字符串, 统一转 JSON 字符串入库
                JsonNode opts = n.get("options");
                if (opts != null && opts.isArray()) {
                    q.setOptions(objectMapper.writeValueAsString(opts));
                } else {
                    q.setOptions("[]");
                }
                q.setAnswer(n.path("answer").asText(""));
                q.setExplainText(n.path("explain").asText(""));
                q.setPoints(n.path("points").asInt(10));
                q.setEmoji(n.path("emoji").asText("⭐"));
                if (!q.getQuestion().isBlank() && !q.getAnswer().isBlank()) {
                    list.add(q);
                }
            }
        } catch (Exception e) {
            log.warn("解析出题智能体返回失败(将降级): {}", e.getMessage());
            return null;
        }
        return list;
    }

    /* ============================================================
     * 判分与游戏化激励
     * ============================================================ */

    /**
     * 交卷判分: 逐题比对答案 -> 落答题记录/错题 -> 加积分升等级 -> 鼓励语
     */
    @Transactional
    public QuizSubmitResp submit(QuizSubmitReq req) {
        Quiz quiz = quizMapper.selectQuizById(req.getQuizId());
        if (quiz == null) {
            throw new BizException("测验不存在");
        }
        List<QuizQuestion> questions = quizMapper.selectQuestionsByQuizId(req.getQuizId());
        if (questions.isEmpty()) {
            throw new BizException("该测验没有题目");
        }
        // 学生答案 map: questionId -> answer
        Map<Long, String> answerMap = new HashMap<>();
        if (req.getAnswers() != null) {
            for (AnswerItem a : req.getAnswers()) {
                answerMap.put(a.getQuestionId(), a.getAnswer());
            }
        }

        int score = 0;          // 得分(按答对题目的 points 累计)
        int total = 0;          // 总分
        int correctCount = 0;   // 答对题数
        int gainedPoints = 0;   // 获得积分 = 答对题目的 points 之和
        List<ResultItem> results = new ArrayList<>();

        for (QuizQuestion q : questions) {
            int pts = q.getPoints() == null ? 10 : q.getPoints();
            total += pts;
            String myAnswer = answerMap.get(q.getId());
            boolean correct = isCorrect(q.getAnswer(), myAnswer);
            if (correct) {
                score += pts;
                gainedPoints += pts;
                correctCount++;
            } else {
                // 错题写入错题本(快照题干与解析)
                WrongQuestion wrong = new WrongQuestion();
                wrong.setUserId(req.getUserId());
                wrong.setQuestionId(q.getId());
                wrong.setQuestion(q.getQuestion());
                wrong.setRightAnswer(q.getAnswer());
                wrong.setMyAnswer(myAnswer == null ? "(未作答)" : myAnswer);
                wrong.setExplainText(q.getExplainText());
                wrong.setTopic(quiz.getTopic());
                // 错题记录当时的学科, 便于按学科复盘
                wrong.setSubject(quiz.getSubject());
                wrong.setTextbook(quiz.getTextbook());
                quizMapper.insertWrong(wrong);
            }
            results.add(new ResultItem(q.getId(), correct, q.getAnswer(), q.getExplainText()));
        }

        // 写答题记录(明细存 JSON)
        QuizRecord record = new QuizRecord();
        record.setQuizId(req.getQuizId());
        record.setUserId(req.getUserId());
        record.setScore(score);
        record.setTotal(total);
        try {
            record.setDetail(objectMapper.writeValueAsString(results));
        } catch (Exception e) {
            record.setDetail("[]");
        }
        quizMapper.insertRecord(record);

        int stage = quiz.getStage() == null ? 3 : quiz.getStage();
        boolean kidsPassed = stage > 2 || correctCount * 100 >= questions.size() * 60;
        // 小学练习低于60%只保留答题结果，不发放积分，避免形成闯关激励。
        if (!kidsPassed) {
            gainedPoints = 0;
        }

        // 游戏化: 达到小学及格线或属于初高中时，加积分并重算等级。
        if (gainedPoints > 0) {
            userMapper.addPoints(req.getUserId(), gainedPoints);
        }

        // 鼓励语按学段风格
        String encourage = !kidsPassed
                ? "请继续学习本节内容后再练习一次"
                : buildEncourage(stage, correctCount, questions.size(), gainedPoints);

        return new QuizSubmitResp(score, total, gainedPoints, results, encourage);
    }

    /**
     * 答案比对: 忽略前后空格与大小写; 判断题兼容 对/错、true/false、A/B
     */
    private boolean isCorrect(String right, String my) {
        if (right == null || my == null) {
            return false;
        }
        String r = normalize(right);
        String m = normalize(my);
        return r.equals(m);
    }

    /** 归一化答案文本 */
    private String normalize(String s) {
        String t = s.trim().toLowerCase();
        // 判断题常见表述归一
        if (t.equals("对") || t.equals("正确") || t.equals("true") || t.equals("t") || t.equals("√")) {
            return "true";
        }
        if (t.equals("错") || t.equals("错误") || t.equals("false") || t.equals("f") || t.equals("×")) {
            return "false";
        }
        return t;
    }

    /**
     * 鼓励语: 低龄热情表扬, 高段给正确率与复盘建议
     */
    private String buildEncourage(int stage, int correct, int totalCount, int gainedPoints) {
        int rate = totalCount == 0 ? 0 : correct * 100 / totalCount;
        return switch (stage) {
            case 1 -> correct == totalCount
                    ? "太棒啦! 🎉 全部答对! 你就是最闪亮的小星星, 获得 " + gainedPoints + " 颗智慧宝石! ⭐"
                    : "真不错哦! 🌈 答对了 " + correct + " 道题, 获得 " + gainedPoints + " 颗智慧宝石! 错的题目我们再一起学一学, 下次一定全对! 💪";
            case 2 -> correct == totalCount
                    ? "满分通关! 🏆 太厉害了, 获得 " + gainedPoints + " 积分! 继续挑战下一关吧!"
                    : "闯关成功! 答对 " + correct + "/" + totalCount + " 题, 获得 " + gainedPoints + " 积分。把错题弄懂, 你就能拿满分通关啦! 加油! 🚀";
            case 3 -> "本次测验答对 " + correct + "/" + totalCount + " 题(正确率 " + rate + "%), 获得 " + gainedPoints
                    + " 积分。" + (rate >= 80 ? "掌握情况良好, 可以进入下一知识点。" : "建议对照解析弄懂错题, 再做一组同类题巩固。");
            default -> "正确率 " + rate + "%, 获得 " + gainedPoints + " 积分。"
                    + (rate >= 80 ? "该知识点掌握扎实, 建议进入下一专题或提高训练。"
                    : "建议复盘错题: 逐题分析错因(概念不清/审题失误/方法欠缺), 并在错题本中标注同类题型。");
        };
    }

    /* ============================================================
     * 错题本
     * ============================================================ */

    /**
     * 查询用户错题本
     */
    public List<WrongItemDTO> wrongbook(Long userId) {
        return wrongbook(userId, null);
    }

    public List<WrongItemDTO> wrongbook(Long userId, String subject) {
        User user = userMapper.selectById(userId);
        String textbook = subject == null || subject.isBlank() ? null
                : CurriculumScope.fromRegistration(user == null ? null : user.getTextbook(),
                user == null ? null : user.getGrade(), subject);
        List<WrongQuestion> wrongs = subject == null || subject.isBlank()
                ? quizMapper.selectWrongByUserId(userId)
                : quizMapper.selectWrongByUserIdAndScope(userId, subject, textbook);
        return wrongs.stream().map(w -> {
            WrongItemDTO dto = new WrongItemDTO();
            dto.setQuestionId(w.getQuestionId());
            dto.setQuestion(w.getQuestion());
            dto.setRightAnswer(w.getRightAnswer());
            dto.setMyAnswer(w.getMyAnswer());
            dto.setExplain(w.getExplainText());
            dto.setTopic(w.getTopic());
            dto.setCreatedAt(w.getCreatedAt() == null ? "" : w.getCreatedAt().format(FMT));
            return dto;
        }).toList();
    }

    /* ============================================================
     * 内部工具与 mock 题库
     * ============================================================ */

    /**
     * 题目实体 -> DTO: options JSON 字符串转 List&lt;String&gt;
     */
    private QuestionDTO toQuestionDTO(QuizQuestion q) {
        List<String> options = new ArrayList<>();
        try {
            if (q.getOptions() != null && !q.getOptions().isBlank()) {
                options = objectMapper.readValue(q.getOptions(), new TypeReference<List<String>>() {});
            }
        } catch (Exception e) {
            log.warn("options JSON 解析失败: {}", e.getMessage());
        }
        return new QuestionDTO(q.getId(), q.getType(), q.getQuestion(), options,
                q.getAnswer(), q.getExplainText(), q.getPoints(), q.getEmoji());
    }

    /**
     * 便捷构造 mock 题目
     */
    private QuizQuestion buildQuestion(String type, String question, List<String> options,
                                       String answer, String explain, int points, String emoji) {
        QuizQuestion q = new QuizQuestion();
        q.setType(type);
        q.setQuestion(question);
        try {
            q.setOptions(objectMapper.writeValueAsString(options));
        } catch (Exception e) {
            q.setOptions("[]");
        }
        q.setAnswer(answer);
        q.setExplainText(explain);
        q.setPoints(points);
        q.setEmoji(emoji);
        return q;
    }

    /**
     * 本地降级 mock 题库: 按学段给出不同风格的中文示例题
     * (低龄趣味判断/选择, 初中概念题, 高中方法与分析题)
     */
    private List<QuizQuestion> mockQuestions(String topic, int stage, String subject, int count) {
        // 非信息科技学科: 无法保证内置题的学科正确性, 用"学习方法+学科语境"通用题降级
        if (!"信息科技".equals(subject)) {
            return genericQuestions(topic, stage, subject, count);
        }
        List<QuizQuestion> pool = new ArrayList<>();
        switch (stage) {
            case 1 -> {
                pool.add(buildQuestion("choice", "小朋友, 下面哪个是人工智能小伙伴呀?",
                        List.of("A. 会说话的语音音箱", "B. 普通的木头椅子", "C. 一块小石头"),
                        "A", "语音音箱能听懂我们说话, 用到了人工智能的本领哦!", 10, "🤖"));
                pool.add(buildQuestion("judge", "扫地机器人会自己认路扫地, 它用到了人工智能。",
                        List.of("对", "错"),
                        "对", "扫地机器人会看路线、躲开障碍物, 是身边的人工智能!", 10, "🧹"));
                pool.add(buildQuestion("choice", "手机是怎么认出你的小脸蛋的?",
                        List.of("A. 用眼睛看的", "B. 用人脸识别技术", "C. 随便猜的"),
                        "B", "手机用人脸识别技术, 记住你脸上的特点, 就能认出你啦!", 10, "😊"));
                pool.add(buildQuestion("judge", "机器学得越多, 就会变得越聪明。",
                        List.of("对", "错"),
                        "对", "就像小朋友多读书会更聪明, 机器多学习数据也会更棒!", 10, "📚"));
                pool.add(buildQuestion("choice", "小智音箱能听懂\"播放儿歌\", 靠的是什么本领?",
                        List.of("A. 语音识别", "B. 跑步", "C. 画画"),
                        "A", "把声音变成文字再理解意思, 这个本领叫语音识别!", 10, "🎵"));
            }
            case 2 -> {
                pool.add(buildQuestion("choice", "人工智能学习的\"课本\"是什么?",
                        List.of("A. 数据", "B. 电池", "C. 屏幕", "D. 键盘"),
                        "A", "数据就是AI的课本, AI从大量数据中总结规律。", 10, "📊"));
                pool.add(buildQuestion("judge", "语音识别的过程是: 先把声音变成文字, 再理解意思。",
                        List.of("对", "错"),
                        "对", "语音识别先把声波转成文字, 之后再做语义理解。", 10, "🎤"));
                pool.add(buildQuestion("choice", "让计算机区分猫和狗的图片, 属于哪类技术?",
                        List.of("A. 图像识别", "B. 语音识别", "C. 文字排版", "D. 视频剪辑"),
                        "A", "识别图片内容属于图像识别(图像分类)技术。", 10, "🐱"));
                pool.add(buildQuestion("choice", "在Scratch中, 我们用什么方式编写程序?",
                        List.of("A. 拖拽积木块", "B. 手写英文代码", "C. 画画", "D. 打字聊天"),
                        "A", "Scratch是积木式编程, 把积木块拖拽拼接就能编程。", 10, "🧩"));
                pool.add(buildQuestion("judge", "AI训练就像做练习题: 做得越多, 总结的规律越准。",
                        List.of("对", "错"),
                        "对", "训练就是让模型反复\"做题\"并修正错误, 从而找准规律。", 10, "✏️"));
            }
            case 3 -> {
                pool.add(buildQuestion("choice", "图灵测试的主要目的是判断什么?",
                        List.of("A. 机器的运算速度", "B. 机器是否表现出与人类相当的智能", "C. 机器的存储容量", "D. 机器的耗电量"),
                        "B", "图灵测试通过对话判断机器能否表现出与人类难以区分的智能。", 10, "🧠"));
                pool.add(buildQuestion("choice", "Python 中用于循环执行的关键字是?",
                        List.of("A. if", "B. for", "C. def", "D. print"),
                        "B", "for 用于循环遍历; if 是条件判断, def 定义函数。", 10, "🐍"));
                pool.add(buildQuestion("judge", "算法是解决问题的明确步骤, 同一个问题可以有多种算法。",
                        List.of("对", "错"),
                        "对", "算法是解题步骤的描述, 同一问题常有多种算法, 效率可能不同。", 10, "🔢"));
                pool.add(buildQuestion("choice", "机器学习的核心思想是?",
                        List.of("A. 人工编写全部规则", "B. 让机器从数据中自动学习规律", "C. 提高屏幕分辨率", "D. 增加内存容量"),
                        "B", "机器学习强调从数据中自动归纳规律, 而非人工穷举规则。", 10, "📈"));
                pool.add(buildQuestion("fill", "Python 中输出内容到屏幕的函数是____。",
                        List.of(),
                        "print", "print() 是 Python 最基础的输出函数。", 10, "💻"));
            }
            default -> {
                pool.add(buildQuestion("choice", "冒泡排序在最坏情况下的时间复杂度是?",
                        List.of("A. O(n)", "B. O(nlogn)", "C. O(n²)", "D. O(logn)"),
                        "C", "冒泡排序双层循环, 最坏与平均时间复杂度均为 O(n²)。", 10, "📉"));
                pool.add(buildQuestion("choice", "神经网络中反向传播算法的作用是?",
                        List.of("A. 初始化网络结构", "B. 根据误差调整权重", "C. 压缩输入数据", "D. 增加网络层数"),
                        "B", "反向传播将输出误差逐层回传, 计算梯度并更新权重。", 10, "🧮"));
                pool.add(buildQuestion("judge", "监督学习的训练数据必须带有标签。",
                        List.of("对", "错"),
                        "对", "监督学习依赖\"输入-标签\"对; 无标签数据对应无监督学习。", 10, "🏷️"));
                pool.add(buildQuestion("choice", "二分查找的前提条件是?",
                        List.of("A. 数据无序", "B. 数据有序", "C. 数据全为正数", "D. 数据不重复"),
                        "B", "二分查找每次折半, 要求查找区间内数据有序。", 10, "🔍"));
                pool.add(buildQuestion("fill", "感知机模型中, 加权求和后需经过____函数决定输出。",
                        List.of(),
                        "激活", "加权求和结果经激活函数(如阶跃/Sigmoid)映射为输出。", 10, "⚡"));
                pool.add(buildQuestion("choice", "关于算法偏见, 下列说法正确的是?",
                        List.of("A. 算法天然公平不会有偏见", "B. 训练数据的偏差可能导致算法歧视", "C. 偏见只存在于人类社会", "D. 增加算力即可消除偏见"),
                        "B", "数据中隐含的偏差会被模型学习并放大, 这是AI伦理的核心议题。", 10, "⚖️"));
            }
        }
        // 按需截取 count 道(不足则全部返回)
        return pool.subList(0, Math.min(count, pool.size()));
    }

    /**
     * 通用学科降级题: 围绕"如何学好该主题"的学习方法题, 模板化嵌入学科与主题,
     * 保证任何学科降级时题目内容依然正确、可判分(智能体可用时会生成真实学科题)
     */
    private List<QuizQuestion> genericQuestions(String topic, int stage, String subject, int count) {
        List<QuizQuestion> pool = new ArrayList<>();
        if (stage <= 2) {
            pool.add(buildQuestion("judge", "学习" + subject + "的「" + topic + "」时, 先看例子再找规律是个好方法。",
                    List.of("对", "错"),
                    "对", "先观察例子、再总结规律, 是学习新知识的好步骤!", 10, "🌟"));
            pool.add(buildQuestion("choice", "遇到「" + topic + "」里不懂的地方, 应该怎么做?",
                    List.of("A. 大胆提问或查一查", "B. 跳过去再也不看", "C. 把书合上去玩"),
                    "A", "不懂就问、就查, 小问号会变成大智慧!", 10, "🙋"));
            pool.add(buildQuestion("judge", "把「" + topic + "」讲给爸爸妈妈听, 能帮助自己记得更牢。",
                    List.of("对", "错"),
                    "对", "能讲出来才是真的学会啦, 这叫「小老师学习法」!", 10, "🎤"));
            pool.add(buildQuestion("choice", "每天学一点" + subject + ", 和考试前一次学很多, 哪个效果更好?",
                    List.of("A. 每天学一点", "B. 考前一次学很多", "C. 都不学"),
                    "A", "少量多次的练习记得更牢, 这是大脑的小秘密!", 10, "📅"));
            pool.add(buildQuestion("judge", "做错了题没关系, 弄懂错在哪里就是进步。",
                    List.of("对", "错"),
                    "对", "错题是最好的老师, 弄懂它就前进了一大步!", 10, "💪"));
        } else {
            pool.add(buildQuestion("choice", "学习" + subject + "「" + topic + "」时, 下列哪种做法最有助于深入理解?",
                    List.of("A. 只背结论不看推导", "B. 理解概念后用例题验证并总结方法", "C. 抄写课本三遍", "D. 只刷难题跳过基础"),
                    "B", "概念→例题→归纳的路径兼顾理解与应用, 优于机械记忆。", 10, "📘"));
            pool.add(buildQuestion("judge", "复习「" + topic + "」时, 把错题按错因分类整理比单纯重做一遍更有效。",
                    List.of("对", "错"),
                    "对", "按错因(概念不清/审题失误/方法欠缺)归类, 能针对性补弱。", 10, "🗂️"));
            pool.add(buildQuestion("choice", "关于「" + topic + "」的知识网络, 下列说法正确的是?",
                    List.of("A. 知识点彼此孤立无需联系", "B. 与已学内容建立联系有助于迁移应用", "C. 只需记住公式即可", "D. 画图整理是浪费时间"),
                    "B", "把新知识挂到已有知识网络上, 迁移与记忆效果都更好。", 10, "🕸️"));
            pool.add(buildQuestion("judge", "向他人讲解「" + topic + "」是检验自己是否真正掌握的有效方式。",
                    List.of("对", "错"),
                    "对", "费曼学习法: 能清晰讲出来才说明真正理解。", 10, "🎓"));
            pool.add(buildQuestion("fill", "学习" + subject + "时, 「概念理解 → 例题演练 → ____ → 综合应用」是常见的进阶路径(填两个字)。",
                    List.of(),
                    "归纳", "例题之后要归纳方法与题型, 才能举一反三。", 10, "🧭"));
        }
        return pool.subList(0, Math.min(count, pool.size()));
    }

    private String resolveTextbook(Long userId, String subject, String requested) {
        if (requested != null && !requested.isBlank()
                && !java.util.Set.of("人教版教材", "浙教版教材", "苏科版教材").contains(requested.trim())) {
            return CurriculumScope.normalizeTextbook(requested, subject);
        }
        User user = userMapper.selectById(userId);
        return CurriculumScope.fromRegistration(user == null ? requested : user.getTextbook(),
                user == null ? null : user.getGrade(), subject);
    }
}
