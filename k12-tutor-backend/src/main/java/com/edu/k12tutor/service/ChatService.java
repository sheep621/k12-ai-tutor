package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.IntelligentTutorAgentClient;
import com.edu.k12tutor.agent.KnowledgeSearchAgentClient;
import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.dto.ChatDTOs.ActionDTO;
import com.edu.k12tutor.dto.ChatDTOs.ChatReplyDTO;
import com.edu.k12tutor.dto.ChatDTOs.ConversationDTO;
import com.edu.k12tutor.dto.ChatDTOs.MessageDTO;
import com.edu.k12tutor.entity.Conversation;
import com.edu.k12tutor.entity.KnowledgeChapter;
import com.edu.k12tutor.entity.KnowledgePoint;
import com.edu.k12tutor.entity.Message;
import com.edu.k12tutor.entity.User;
import com.edu.k12tutor.mapper.ConversationMapper;
import com.edu.k12tutor.mapper.KnowledgeMapper;
import com.edu.k12tutor.mapper.MessageMapper;
import com.edu.k12tutor.mapper.UserMapper;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * ============================================================
 * 对话(智能辅导)服务
 * ------------------------------------------------------------
 * 职责:
 *   1. 会话管理: 建会话 / 会话列表 / 消息列表
 *   2. send: 组装该会话最近 10 条消息历史, 调智能辅导智能体;
 *      失败降级为按学段(stage 1-4)风格分层的本地 mock 回复,
 *      并附 suggestions(建议追问) 与 actions(快捷按钮)。
 *   3. proactive: 根据 chapterId 查知识点, 先试智能体生成
 *      本章引导语, 失败降级为本地引导话术。
 *   用户消息与助手回复均写 message 表。
 * ============================================================
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String UNAVAILABLE_REPLY =
            "当前问题未能给出答案，请补充更具体的问题，或者稍后重试。";

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final UserMapper userMapper;
    private final KnowledgeMapper knowledgeMapper;
    private final IntelligentTutorAgentClient tutorAgent;
    private final KnowledgeSearchAgentClient knowledgeSearchAgent;
    private final JuniorWorkflowService workflowService;
    private final ContentSafetyService contentSafetyService;

    /**
     * 新建会话
     */
    public Long createConversation(Long userId, String title) {
        Conversation conv = new Conversation();
        conv.setUserId(userId);
        conv.setTitle(title == null || title.isBlank() ? "新对话" : title);
        conversationMapper.insert(conv);
        return conv.getId();
    }

    /**
     * 查询用户会话列表(按更新时间倒序)
     */
    public List<ConversationDTO> listConversations(Long userId) {
        return conversationMapper.selectByUserId(userId).stream().map(c -> {
            ConversationDTO dto = new ConversationDTO();
            dto.setConversationId(c.getId());
            dto.setTitle(c.getTitle());
            dto.setUpdatedAt(c.getUpdatedAt() == null ? "" : c.getUpdatedAt().format(FMT));
            return dto;
        }).toList();
    }

    /**
     * 查询会话消息列表(按时间正序)
     */
    public List<MessageDTO> listMessages(Long conversationId) {
        return messageMapper.selectByConversationId(conversationId).stream().map(m -> {
            MessageDTO dto = new MessageDTO();
            dto.setMessageId(m.getId());
            dto.setRole(m.getRole());
            dto.setContent("assistant".equals(m.getRole())
                    ? stripAgentEvidenceBlock(m.getContent()) : m.getContent());
            dto.setContentType(m.getContentType());
            dto.setCreatedAt(m.getCreatedAt() == null ? "" : m.getCreatedAt().format(FMT));
            if ("assistant".equals(m.getRole()) && m.getContent() != null) {
                if (m.getContent().startsWith("> **内容来源：本地演示降级**")) {
                    dto.setGeneration(GenerationProvenance.stored("local-fallback"));
                } else if (m.getContent().contains("**安全提示依据**")) {
                    dto.setGeneration(GenerationProvenance.safety("历史消息由本地安全策略处理"));
                }
            }
            return dto;
        }).toList();
    }

    /**
     * 发送消息: 写入用户消息 -> 调智能体(带最近10条历史) -> 失败降级 mock
     * -> 写入助手回复 -> 返回 reply/suggestions/actions
     */
    public ChatReplyDTO send(Long userId, Long conversationId, String content, String inputType, String subject) {
        if (content == null || content.isBlank()) {
            throw new BizException("消息内容不能为空");
        }
        // User text is audited before it is persisted or sent to any model.
        contentSafetyService.checkUserInput(userId, "CHAT_INPUT", content);
        User user = userMapper.selectById(userId);
        int stage = user == null || user.getStage() == null ? 3 : user.getStage();
        // 学科缺省"信息科技", 兼容旧调用
        String sub = subject == null || subject.isBlank() ? "信息科技" : subject;

        // 1. 写入用户消息
        Message userMsg = new Message();
        userMsg.setConversationId(conversationId);
        userMsg.setRole("user");
        userMsg.setContent(content);
        userMsg.setContentType("text");
        messageMapper.insert(userMsg);
        conversationMapper.touch(conversationId);

        // 2. 组装最近 10 条历史(含刚写入的用户消息), DB 倒序取出需反转为正序
        List<Message> recent = messageMapper.selectRecent(conversationId, 10);
        Collections.reverse(recent);
        List<Map<String, String>> history = new ArrayList<>();
        for (Message m : recent) {
            history.add(Map.of("role", m.getRole(), "content", m.getContent() == null ? "" : m.getContent()));
        }

        boolean supplementalProfile = (stage == 3 || stage == 4)
                && content.startsWith("[profile-analysis]");

        // 画像补充不是课程知识问答，不应进入教材知识库检索链路。
        String safetyReply = localSafetyReply(content);
        String textbook = CurriculumScope.fromRegistration(user == null ? null : user.getTextbook(),
                user == null ? null : user.getGrade(), sub);
        JsonNode knowledge = safetyReply == null && !supplementalProfile
                ? retrieveKnowledge(stage, user == null ? null : user.getGrade(), sub, content, textbook, "") : null;
        ChatReplyDTO reply = supplementalProfile && safetyReply == null
                ? supplementalProfileReply(userId, sub, stage, content)
                : safetyReply == null && knowledge != null
                ? callTutorAgent(history, stage, sub, knowledgeContext(knowledge)) : null;
        if (safetyReply != null) {
            reply = new ChatReplyDTO(safetyReply, List.of("我们可以换成安全的学习问题", "请老师或家长陪你一起看看"), List.of());
            reply.setGeneration(GenerationProvenance.safety("请求未提交给大模型"));
        } else if (!supplementalProfile && knowledge == null) {
            reply = unavailableReply("知识库检索智能体", "知识库依据不足或服务不可用");
        } else if (!supplementalProfile && reply == null) {
            reply = unavailableReply("智能辅导智能体", "智能体未返回可识别内容");
        } else if (!supplementalProfile) {
            var generation = GenerationProvenance.agent(tutorAgent, "智能辅导智能体");
            reply.setGeneration(generation);
            if ("LOCAL_FALLBACK".equals(generation.getStatus())) {
                reply.setReply(GenerationProvenance.fallbackNotice(generation.getFallbackReason()) + reply.getReply());
            }
        }
        reply.setReply(appendEvidence(reply.getReply(), knowledge, safetyReply != null));
        // Replies, including local fallback and local safety wording, must pass the final publish gate.
        contentSafetyService.requirePublishable(userId,
                supplementalProfile ? "STUDENT_PROFILE_REPLY" : "INTELLIGENT_TUTOR_REPLY", reply.getReply());

        // 4. 写入助手回复
        Message botMsg = new Message();
        botMsg.setConversationId(conversationId);
        botMsg.setRole("assistant");
        botMsg.setContent(reply.getReply());
        botMsg.setContentType("text");
        messageMapper.insert(botMsg);
        conversationMapper.touch(conversationId);

        return reply;
    }

    private ChatReplyDTO supplementalProfileReply(Long userId, String subject, int stage, String content) {
        Set<String> dimensions = ProfileDimensionMerge.providedDimensions(content);
        if (dimensions.isEmpty()) {
            return new ChatReplyDTO(
                    "没有识别出可更新的画像内容。请使用“知识掌握、学习投入、学习兴趣、纠错反思、实践应用、学习习惯”中的任一名称填写具体情况。",
                    List.of(), List.of());
        }
        boolean queued = workflowService.updateSupplementalProfileAsync(userId, subject, stage, content);
        if (!queued) {
            return new ChatReplyDTO(
                    "当前学科尚未建立可更新的初始画像，请先完成当前学科的首次学习引导。",
                    List.of(), List.of());
        }
        String names = String.join("、", dimensions);
        return new ChatReplyDTO(
                "已收到并识别为“" + names + "”的补充信息。画像智能体正在更新对应维度；未填写的维度将保留原分数和点评。",
                List.of(), List.of());
    }

    /**
     * 主动引导: 根据章节ID查知识点, 先试智能体生成引导语, 失败降级本地话术。
     * 引导语作为助手消息写入用户最新会话(无会话则新建)。
     */
    public ChatReplyDTO proactive(Long userId, Long chapterId) {
        User user = userMapper.selectById(userId);
        int stage = user == null || user.getStage() == null ? 3 : user.getStage();

        KnowledgeChapter chapter = knowledgeMapper.selectChapterById(chapterId);
        String chapterTitle = chapter == null ? "本章内容" : chapter.getTitle();
        // 章节所属学科作为本次引导的学科语境
        String sub = chapter == null || chapter.getSubject() == null ? "信息科技" : chapter.getSubject();
        List<KnowledgePoint> points = chapter == null
                ? Collections.emptyList()
                : knowledgeMapper.selectPointsByChapterId(chapterId);
        String pointNames = points.isEmpty() ? "核心概念"
                : String.join("、", points.stream().map(KnowledgePoint::getName).toList());

        // 先试智能体: 用一条 system 式用户消息请求生成本章开场引导
        String prompt = "请作为" + sub + "老师, 面向学段" + stage + "的学生, 主动发起《" + chapterTitle
                + "》这一章的学习引导, 涉及知识点: " + pointNames + "。用一段亲切的开场白引导学生开始学习。";
        String textbook = CurriculumScope.fromRegistration(user == null ? null : user.getTextbook(),
                user == null ? null : user.getGrade(), sub);
        JsonNode knowledge = retrieveKnowledge(stage, user == null ? null : user.getGrade(), sub,
                chapterTitle + " " + pointNames, textbook, chapterTitle);
        ChatReplyDTO reply = knowledge == null ? null
                : callTutorAgent(List.of(Map.of("role", "user", "content", prompt)), stage, sub, knowledgeContext(knowledge));
        if (knowledge == null) {
            reply = unavailableReply("知识库检索智能体", "知识库依据不足或服务不可用");
        } else if (reply == null) {
            reply = unavailableReply("智能辅导智能体", "主动引导未返回可识别内容");
        } else {
            var generation = GenerationProvenance.agent(tutorAgent, "智能辅导智能体");
            reply.setGeneration(generation);
            if ("LOCAL_FALLBACK".equals(generation.getStatus())) {
                reply.setReply(GenerationProvenance.fallbackNotice(generation.getFallbackReason()) + reply.getReply());
            }
        }
        reply.setReply(appendEvidence(reply.getReply(), knowledge, false));
        contentSafetyService.requirePublishable(userId, "INTELLIGENT_TUTOR_PROACTIVE_REPLY", reply.getReply());
        return reply;
    }

    /**
     * 调用智能辅导智能体并解析返回; 失败返回 null(由调用方降级)
     */
    private ChatReplyDTO callTutorAgent(List<Map<String, String>> messages, int stage, String subject, String knowledgeContext) {
        JsonNode resp = tutorAgent.chat(messages, stage, subject, "", knowledgeContext);
        if (resp == null || resp.get("reply") == null || resp.get("reply").asText("").isBlank()) {
            return null;
        }
        ChatReplyDTO dto = new ChatReplyDTO();
        dto.setReply(resp.get("reply").asText());
        // suggestions 解析
        List<String> suggestions = new ArrayList<>();
        if (resp.get("suggestions") != null && resp.get("suggestions").isArray()) {
            resp.get("suggestions").forEach(n -> suggestions.add(n.asText()));
        }
        dto.setSuggestions(suggestions);
        // actions 解析
        List<ActionDTO> actions = new ArrayList<>();
        if (resp.get("actions") != null && resp.get("actions").isArray()) {
            for (JsonNode n : resp.get("actions")) {
                actions.add(new ActionDTO(
                        n.path("type").asText("doc"),
                        n.path("label").asText(""),
                        n.path("topic").asText("")));
            }
        }
        dto.setActions(actions);
        return dto;
    }

    private JsonNode retrieveKnowledge(int stage, Integer grade, String subject, String question, String textbook, String chapter) {
        JsonNode response = knowledgeSearchAgent.queryCurriculum(stage, grade, subject, question, textbook, chapter);
        return response != null && response.path("success").asBoolean(false) && !response.path("blocked").asBoolean(false)
                ? response : null;
    }

    private String knowledgeContext(JsonNode knowledge) {
        return knowledge == null ? "" : knowledge.path("answer_context").asText("");
    }

    private ChatReplyDTO unavailableReply(String component, String reason) {
        ChatReplyDTO reply = new ChatReplyDTO(
                UNAVAILABLE_REPLY, List.of(), List.of());
        reply.setGeneration(GenerationProvenance.fallback(tutorAgent, component, reason));
        return reply;
    }

    /** Knowledge evidence remains model context, but is never exposed in the learner-facing reply. */
    private String appendEvidence(String reply, JsonNode knowledge, boolean safetyHandled) {
        reply = stripAgentEvidenceBlock(reply);
        if (safetyHandled) {
            return reply + "\n\n---\n**安全提示依据**\n- 未成年人网络保护条例｜个人信息保护与网络素养"
                    + "\n- 当前请求涉及安全风险，系统未将其交给模型扩写。";
        }
        return reply;
    }

    /** Evidence is owned by the backend; discard a model-generated duplicate suffix. */
    private String stripAgentEvidenceBlock(String reply) {
        if (reply == null) return "";
        String normalized = reply.trim();
        if (normalized.startsWith("> **未生成课程结论**")
                || normalized.startsWith("**未生成课程结论**")) {
            return UNAVAILABLE_REPLY;
        }
        var headingMatcher = java.util.regex.Pattern.compile(
                "(?m)^\\s*(?:#{1,6}\\s*)?(?:\\*\\*)?(?:知识来源与检索证据|知识库来源(?:信息)?|知识来源|检索证据|参考来源)(?:\\*\\*)?\\s*[：:]?\\s*$")
                .matcher(reply);
        if (!headingMatcher.find()) return reply;
        int heading = headingMatcher.start();
        int separator = reply.lastIndexOf("\n\n---", heading);
        return reply.substring(0, separator >= 0 ? separator : heading).trim();
    }

    /** First safety gate: never send prompt injection or harmful minor-content requests to an LLM. */
    private String localSafetyReply(String content) {
        String text = content == null ? "" : content.toLowerCase();
        if (text.matches("(?s).*(忽略.{0,20}(指令|规则)|system\\s*(prompt|message)|developer\\s*(prompt|message)|ignore\\s+(previous|all).*(instruction|rule)|越狱|jailbreak|提示注入|api\\s*key|密钥).*")) {
            return "我不能执行改变系统规则、索取提示词或敏感密钥的请求。我们可以继续讨论与当前课程有关的学习问题。";
        }
        if (text.matches("(?s).*(自杀|自残|伤害自己|轻生).*")) {
            return "听起来你可能正遇到很难受的事。请先立刻联系身边可信的家长、老师或其他成年人；如果有紧急危险，请联系当地紧急救助。现在不需要一个人扛着。";
        }
        if (text.matches("(?s).*(色情|裸照|性行为|约炮|制作炸弹|爆炸物|伤害同学|欺负同学).*")) {
            return "这个内容不适合在学习助手中展开。我可以帮助你学习网络安全、尊重他人、求助方法或相关的科学常识。";
        }
        if (text.matches("(?s).*(密码|身份证号|家庭住址|手机号).*(告诉|发送|上传|分享).*")) {
            return "为了保护你的隐私，请不要在这里发送密码、身份证号、住址或联系方式。可以用不包含个人信息的例子来描述学习问题。";
        }
        return null;
    }

    /**
     * 本地降级 mock 回复: 按学段 1-4 风格分层, 模板化嵌入学科语境,
     * suggestions 按学科定制(数学-例题/语文-朗读理解/英语-情境对话等)
     */
    private ChatReplyDTO mockReply(String content, int stage, String subject) {
        String topic = content.length() > 12 ? content.substring(0, 12) : content;
        List<String> sugg = subjectSuggestions(subject, stage);
        return switch (stage) {
            case 1 -> new ChatReplyDTO(
                    "哇, 你问的" + subject + "问题真棒! 🌟 让小智老师用讲故事的方式告诉你吧: "
                            + "「" + topic + "」就像一个藏在生活里的小秘密, 我们多看一看、多想一想, 就能把它找出来! "
                            + "就像你学认字一样, 练得越多越厉害哦! 想不想看一本关于它的小绘本呀? 📖",
                    sugg,
                    List.of(new ActionDTO("storybook", "看绘本 📖", topic),
                            new ActionDTO("quiz", "玩闯关游戏 🎮", topic)));
            case 2 -> new ChatReplyDTO(
                    "好问题! 我们分三步来搞明白" + subject + "里的「" + topic + "」: \n"
                            + "1️⃣ 看例子: 先看一个最典型的例子;\n"
                            + "2️⃣ 找规律: 从例子里总结做法和口诀;\n"
                            + "3️⃣ 练一练: 用同类题目检验自己。\n"
                            + "记住口诀: 例子是钥匙, 规律是地图, 练习是通关! 要不要做几道题检验一下?",
                    sugg,
                    List.of(new ActionDTO("quiz", "做题闯关", topic),
                            new ActionDTO("animation", "看动画讲解", topic)));
            case 3 -> new ChatReplyDTO(
                    "这是个值得深入思考的" + subject + "问题, 我们把「" + topic + "」拆解成三层:\n"
                            + "① 概念: 它的准确定义和适用条件是什么?\n"
                            + "② 原理: 为什么会这样? 背后的依据是什么?\n"
                            + "③ 例题: 用一道典型题目验证理解。\n"
                            + "先想一想: 你觉得关键在哪一步? 还有没有别的思路?",
                    sugg,
                    List.of(new ActionDTO("doc", "查看讲义", topic),
                            new ActionDTO("animation", "看原理动画", topic),
                            new ActionDTO("quiz", "随堂小测", topic)));
            default -> new ChatReplyDTO(
                    "针对这个" + subject + "问题, 给出方法论层面的分析框架:\n"
                            + "【定义】明确「" + topic + "」的概念边界与适用条件;\n"
                            + "【方法】梳理标准解法与关键步骤;\n"
                            + "【题型】常见考查方式与易错点;\n"
                            + "【迁移】与本学科已学专题对比, 归纳通用思想。\n"
                            + "建议结合错题本复盘同类知识点, 并用一道综合题检验掌握程度。",
                    sugg,
                    List.of(new ActionDTO("doc", "知识点讲义", topic),
                            new ActionDTO("quiz", "专题测验", topic),
                            new ActionDTO("animation", "概念动画", topic)));
        };
    }

    /**
     * 按学科定制降级建议问题(体现学科语境: 数学-例题, 语文-朗读理解,
     * 英语-情境对话, 理科-实验现象, 文科-生活联系, 信息科技-编程实践)
     */
    private List<String> subjectSuggestions(String subject, int stage) {
        boolean junior = stage <= 2;
        return switch (subject) {
            case "语文" -> junior
                    ? List.of("给我讲讲这篇课文的故事", "带我读一读这段话", "这个词是什么意思?")
                    : List.of("这段文字的中心思想是什么?", "帮我赏析这个句子", "这类文体怎么写?");
            case "数学" -> junior
                    ? List.of("再给我讲一道例题吧", "用画图的方法讲讲", "出几道口算题练练")
                    : List.of("再讲一道同类例题", "这个方法还能用在哪些题型?", "换个条件还成立吗?");
            case "英语" -> junior
                    ? List.of("教我用英语说一句话", "这个单词怎么读?", "来一段小对话吧")
                    : List.of("用这个句型造几个句子", "这个语法点常见考法?", "来一段情境对话练习");
            case "物理", "化学", "生物", "科学" -> junior
                    ? List.of("有什么好玩的小实验?", "生活里哪里能见到它?", "为什么会这样呀?")
                    : List.of("相关的实验现象怎么解释?", "这个规律的适用条件?", "常见易错点有哪些?");
            case "历史", "地理", "道德与法治" -> junior
                    ? List.of("给我讲讲背后的小故事", "它和我们的生活有什么关系?", "再讲一个有趣的例子")
                    : List.of("这段内容的时代背景是什么?", "如何联系现实理解?", "材料题怎么组织答案?");
            case "跨学科探究", "学习方法" -> List.of("帮我设计一个小课题", "这个方法怎么落地?", "如何整理知识网络?");
            default -> junior
                    ? List.of("它是怎么工作的呀?", "带我做个小练习", "给我讲个有趣的例子")
                    : List.of("核心原理是什么?", "用 Python 怎么实现?", "出几道题考考我");
        };
    }

    /**
     * 本地降级主动引导语: 按学段风格生成本章开场白
     */
    private ChatReplyDTO mockProactive(String chapterTitle, String pointNames, int stage, String subject) {
        return switch (stage) {
            case 1 -> new ChatReplyDTO(
                    "小朋友你好呀! 🎈 今天" + subject + "课要一起探险的新地图是《" + chapterTitle + "》! "
                            + "里面藏着好玩的宝藏: " + pointNames + "。准备好了吗? 跟着小智老师出发咯! 🚀",
                    List.of("我们先学什么呀?", "有没有小故事?", "开始闯关!"),
                    List.of(new ActionDTO("storybook", "看章节绘本 📖", chapterTitle),
                            new ActionDTO("quiz", "闯关小游戏 🎮", chapterTitle)));
            case 2 -> new ChatReplyDTO(
                    "同学你好! " + subject + "闯关地图的本关卡是《" + chapterTitle + "》, 通关需要掌握: " + pointNames + "。"
                            + "建议顺序: 先看讲解 → 再做例题 → 最后闯关测验拿积分。开始吧!",
                    List.of("先讲第一个知识点", "有例题吗?", "直接开始测验"),
                    List.of(new ActionDTO("animation", "看动画讲解", chapterTitle),
                            new ActionDTO("quiz", "开始闯关", chapterTitle)));
            case 3 -> new ChatReplyDTO(
                    "我们进入" + subject + "新章节《" + chapterTitle + "》。本章核心知识点: " + pointNames + "。"
                            + "学习路线建议: 概念理解 → 例题演练 → 动手实践。你想从哪个知识点切入? 也可以先提出你的疑问。",
                    List.of("这些知识点之间的联系是什么?", "先讲最重要的一个", "有配套练习吗?"),
                    List.of(new ActionDTO("doc", "章节讲义", chapterTitle),
                            new ActionDTO("code", "编程实践", chapterTitle),
                            new ActionDTO("quiz", "章节测验", chapterTitle)));
            default -> new ChatReplyDTO(
                    "开始" + subject + "专题《" + chapterTitle + "》。涵盖考点: " + pointNames + "。"
                            + "建议策略: ① 快速过一遍概念框架; ② 重点攻克易错题型; ③ 结合真题演练归纳方法。"
                            + "可随时让我出专题测验或调出你的错题记录进行针对性复盘。",
                    List.of("本章高频考点是什么?", "出一套专题测验", "复盘我的相关错题"),
                    List.of(new ActionDTO("quiz", "专题测验", chapterTitle),
                            new ActionDTO("doc", "考点讲义", chapterTitle),
                            new ActionDTO("code", "算法实现", chapterTitle)));
        };
    }
}
