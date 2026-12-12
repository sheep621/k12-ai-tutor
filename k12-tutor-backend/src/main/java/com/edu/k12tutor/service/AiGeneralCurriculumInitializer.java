package com.edu.k12tutor.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Set;

/** Seeds the competition-facing AI general education curriculum for grades 1-12. */
@Slf4j
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@RequiredArgsConstructor
public class AiGeneralCurriculumInitializer implements ApplicationRunner {
    public static final String SUBJECT = "人工智能通识";

    private static final List<String> EDITIONS = List.of("人教版", "浙教版", "苏科版");
    private static final Set<String> RETAINED_SUBJECTS = Set.of(SUBJECT, "信息科技", "语文", "数学", "英语");
    private static final List<GradeSeed> GRADES = List.of(
            grade(1,
                    chapter("认识身边的智能物", "人工智能是什么", "生活中的智能设备", "人和机器的区别"),
                    chapter("智能设备怎样感知", "声音输入", "图像输入", "输入与输出"),
                    chapter("与AI助手友好对话", "清楚表达问题", "核对智能回答", "文明使用智能工具"),
                    chapter("个人信息小卫士", "认识个人信息", "不随意透露隐私", "向可信成年人求助"),
                    chapter("特色教育：校园智能发现", "发现校园智能设备", "记录设备用途", "分享观察结果"),
                    chapter("创新培养：我的智能绘本", "设计故事主题", "使用多模态工具", "说明人与AI的分工")),
            grade(2,
                    chapter("AI帮助我们的生活", "智能工具的用途", "选择合适工具", "人负责最终决定"),
                    chapter("声音图像与文字", "认识多种数据", "比较数据特点", "数据来自生活"),
                    chapter("体验简单的分类", "寻找共同特征", "制定分类规则", "检查分类结果"),
                    chapter("网络文明与安全使用", "文明交流", "识别可疑信息", "保护账号安全"),
                    chapter("特色教育：智慧家庭体验", "观察家庭智能设备", "分析便利与风险", "提出改进建议"),
                    chapter("创新培养：设计智能小帮手", "确定帮助对象", "画出交互流程", "展示创意方案")),
            grade(3,
                    chapter("人工智能与信息社会", "人工智能应用领域", "智能技术的影响", "人的责任"),
                    chapter("数据是什么", "文字数字图像声音", "数据收集", "数据整理"),
                    chapter("规则与简单算法", "任务分解", "步骤顺序", "条件规则"),
                    chapter("AI生成内容辨别", "生成内容可能出错", "查找可靠来源", "尊重版权"),
                    chapter("特色教育：校园数据观察", "提出观察问题", "收集非敏感数据", "用图表表达"),
                    chapter("创新培养：图形化智能问答", "设计问题与回答", "搭建交互流程", "测试和改进")),
            grade(4,
                    chapter("人脸语音和图像识别", "模式识别", "识别应用", "识别结果的局限"),
                    chapter("数据收集与整理", "确定数据需求", "规范记录数据", "检查数据质量"),
                    chapter("算法步骤与流程图", "顺序结构", "分支结构", "用流程图表达"),
                    chapter("AI使用规范", "授权与同意", "合理使用生成内容", "保留人工复核"),
                    chapter("特色教育：智慧校园调查", "调查应用场景", "分析真实需求", "形成调查报告"),
                    chapter("创新培养：图形化智能分类", "设置分类特征", "实现分类规则", "用样例测试")),
            grade(5,
                    chapter("人工智能发展与应用", "人工智能发展线索", "典型应用", "技术与社会"),
                    chapter("训练数据与标签", "样例", "特征与标签", "训练数据质量"),
                    chapter("机器学习初体验", "训练与测试", "从样例发现规律", "比较模型结果"),
                    chapter("隐私保护与算法偏见", "最小必要收集", "样本偏差", "公平与监督"),
                    chapter("特色教育：AI与传统文化", "选择文化主题", "核验文化事实", "标注素材来源"),
                    chapter("创新培养：训练简单分类模型", "准备分类样例", "训练模型", "测试并解释误判")),
            grade(6,
                    chapter("智能系统的工作过程", "输入", "处理", "输出与反馈"),
                    chapter("模型训练与测试", "训练集", "测试集", "评价模型表现"),
                    chapter("生成式人工智能初体验", "提示词组成", "多模态生成", "事实核验"),
                    chapter("负责任使用生成式AI", "版权与署名", "识别深度伪造", "承担使用责任"),
                    chapter("特色教育：AI助力社区服务", "发现社区问题", "评估AI适用性", "设计服务方案"),
                    chapter("创新培养：智能创作作品展", "制定创作计划", "记录生成过程", "展示并反思")),
            grade(7,
                    chapter("人工智能系统与核心要素", "数据算法模型与算力", "感知决策与生成", "人类监督", "人工智能系统工作流程", "系统能力与局限"),
                    chapter("数据规则和算法", "数据表示", "算法输入输出", "边界条件", "顺序与分支结构", "算法正确性与效率"),
                    chapter("Python认识AI数据", "Python变量与数据类型", "列表中的样例数据", "运行完整代码并调整参数", "读取与统计样例数据", "条件筛选与结果核对"),
                    chapter("AI安全隐私与版权", "个人信息保护", "数据授权", "生成内容版权", "网络安全风险处置", "引用与来源标注"),
                    chapter("特色教育：智能传感校园观察", "传感数据采集", "数据可视化", "隐私风险分析", "数据准确性与噪声", "基于数据得出观察结论"),
                    chapter("创新培养：Python数据分类与可视化", "运行完整分类代码", "修改分类参数", "解释图表变化", "分类结果与误判分析", "调试数据与代码")),
            grade(8,
                    chapter("机器学习的基本流程", "问题定义", "数据准备", "训练测试与迭代", "特征与标签", "评价指标与改进"),
                    chapter("计算机视觉和语音识别", "图像特征", "语音特征", "识别准确性", "训练样例与特征提取", "识别误差与使用场景"),
                    chapter("Python调用与调试AI示例", "调用模型接口", "阅读完整Python代码", "定位并修正运行错误", "输入输出与参数设置", "异常处理与测试"),
                    chapter("算法偏见与可信AI", "数据偏差", "公平性", "可解释与人工复核", "数据透明与责任", "风险识别与改进措施"),
                    chapter("特色教育：智慧城市应用分析", "选择城市应用", "分析系统流程", "评价公共影响", "数据治理与隐私", "提出优化建议"),
                    chapter("创新培养：Python图像文本分类实验", "运行完整分类程序", "调整训练参数", "比较实验结果", "划分训练集与测试集", "分析典型误判样例")),
            grade(9,
                    chapter("人工智能项目问题定义", "真实需求", "目标用户", "成功标准", "项目约束条件", "解决方案范围"),
                    chapter("数据质量与模型评估", "数据清洗", "准确率与误判", "模型适用边界", "评价标准与指标", "数据和模型改进"),
                    chapter("Python程序修改与补全", "阅读项目代码", "补全核心步骤", "编写测试样例", "函数模块与参数", "版本记录与问题追踪"),
                    chapter("AI伦理法律与社会影响", "伦理风险", "法律责任", "社会影响评估", "知情同意与透明度", "风险缓解方案"),
                    chapter("特色教育：AI助力学科研究", "提出研究问题", "使用AI辅助分析", "核验证据与结论", "研究数据伦理", "表达研究过程与发现"),
                    chapter("创新培养：Python小型AI项目", "搭建项目结构", "实现局部核心功能", "测试与项目复盘", "设计数据与交互界面", "编写项目说明文档")),
            grade(10,
                    chapter("人工智能概念发展与应用", "人工智能概念", "发展历程", "典型应用与影响", "智能系统核心要素", "人机协同与能力边界", "人工智能证据与可信性"),
                    chapter("数据算法与机器学习", "数据特征与标签", "机器学习算法", "训练验证与测试", "监督学习任务", "泛化过拟合与数据伦理", "数据质量与公平使用"),
                    chapter("Python人工智能系统工作流", "数据处理接口", "模型训练接口", "评价代码框架", "程序模块化设计", "实验配置与版本管理", "测试数据与运行日志"),
                    chapter("感知语言智能与伦理", "计算机视觉", "自然语言处理", "伦理与责任", "多模态感知与融合", "偏见安全与人工复核", "人机协同决策"),
                    chapter("特色教育：智能系统应用调研", "行业应用调研", "系统要素分析", "风险收益评价", "数据流与利益相关者", "可行性与伦理评估", "调研结论与证据"),
                    chapter("创新培养：Python校园智能服务原型", "项目目录与接口", "核心功能实现", "测试与展示", "需求分析与数据结构", "性能评估与迭代文档", "安全边界与风险控制")),
            grade(11,
                    chapter("神经网络与深度学习", "神经元与网络结构", "前向传播与训练", "深度学习应用", "损失函数与优化", "过拟合与正则化", "模型可解释性"),
                    chapter("无监督学习与强化学习", "聚类", "奖励与策略", "算法适用场景", "状态动作与环境", "探索利用与效果评价", "算法伦理与社会影响"),
                    chapter("Python大语言模型与智能体", "大语言模型原理", "工具调用与工作流", "智能体项目框架", "提示与上下文工程", "记忆规划与智能体评测", "工具调用安全边界"),
                    chapter("幻觉偏见与模型安全", "模型幻觉", "偏见与歧视", "安全评测与防护", "对抗与数据投毒风险", "红队测试与内容过滤", "安全事件响应"),
                    chapter("特色教育：多模态AI创作与分析", "多模态输入输出", "内容一致性", "来源和版权", "跨模态对齐", "质量评价与使用授权", "创作意图与价值表达"),
                    chapter("创新培养：Python多模态学习助手", "模块接口设计", "实现核心模块", "评价交互效果", "数据与提示词管线", "运行日志与持续改进", "用户反馈与可用性测试")),
            grade(12,
                    chapter("AI发展趋势与可靠性评估", "前沿发展", "可靠性指标", "证据与不确定性", "鲁棒性与安全性", "风险沟通与决策", "评估基准与复现实验"),
                    chapter("Python智能系统设计测试与部署", "系统架构", "自动化测试", "部署监测与回滚", "配置版本管理", "故障诊断与恢复", "安全运维与访问控制"),
                    chapter("人工智能治理与社会责任", "治理框架", "风险分级", "责任与申诉机制", "合规与隐私保护", "算法透明与审计", "治理效果评估"),
                    chapter("Python综合项目式学习", "需求与方案", "核心代码实现", "评测迭代与答辩", "数据与评价基线", "团队协作与版本管理", "项目文档与成果规范"),
                    chapter("特色教育：AI创新课题研究", "课题设计", "实验与数据", "研究伦理", "文献证据与数据分析", "研究表达与成果交流", "研究结论与局限"),
                    chapter("创新培养：可评测AI应用原型", "确定评价基线", "完成应用原型", "形成项目报告", "需求接口与测试方案", "成果展示与反馈迭代", "可用性评测与持续运维"))
    );

    private final DataSource dataSource;

    @Override
    public void run(ApplicationArguments args) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                for (GradeSeed grade : GRADES) seedGrade(connection, grade);
                removeUnlistedCurriculumSubjects(connection);
                connection.commit();
            } catch (Exception e) {
                connection.rollback();
                throw e;
            }
            log.info("人工智能通识课程目录已初始化：12个年级，每个年级6个章节");
        } catch (Exception e) {
            log.warn("人工智能通识课程目录初始化失败: {}", e.getMessage());
        }
    }

    private void seedGrade(Connection connection, GradeSeed grade) throws Exception {
        int stage = stageOf(grade.grade());
        for (String edition : EDITIONS) {
            String textbook = edition + SUBJECT + gradeName(grade.grade()) + "上册";
            for (int index = 0; index < grade.chapters().size(); index++) {
                ChapterSpec chapter = grade.chapters().get(index);
                int sequence = index + 1;
                long chapterId = findOrCreateChapter(connection, stage, textbook, grade.grade(), sequence, chapter.title());
                ensurePoints(connection, chapterId, chapter.title(), chapter.points());
            }
        }
    }

    private long findOrCreateChapter(Connection connection, int stage, String textbook, int grade,
                                     int sequence, String title) throws Exception {
        String select = "SELECT id FROM knowledge_chapter WHERE stage=? AND subject=? AND textbook=? "
                + "AND grade_no=? AND term_name='上册' AND unit_no=? ORDER BY id LIMIT 1";
        try (PreparedStatement statement = connection.prepareStatement(select)) {
            statement.setInt(1, stage);
            statement.setString(2, SUBJECT);
            statement.setString(3, textbook);
            statement.setInt(4, grade);
            statement.setInt(5, sequence);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    long id = result.getLong(1);
                    try (PreparedStatement update = connection.prepareStatement(
                            "UPDATE knowledge_chapter SET seq=?, title=? WHERE id=?")) {
                        update.setInt(1, sequence);
                        update.setString(2, title);
                        update.setLong(3, id);
                        update.executeUpdate();
                    }
                    return id;
                }
            }
        }
        String insert = "INSERT INTO knowledge_chapter(stage,subject,seq,title,textbook,grade_no,term_name,unit_no) "
                + "VALUES(?,?,?,?,?,?,'上册',?)";
        try (PreparedStatement statement = connection.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1, stage);
            statement.setString(2, SUBJECT);
            statement.setInt(3, sequence);
            statement.setString(4, title);
            statement.setString(5, textbook);
            statement.setInt(6, grade);
            statement.setInt(7, sequence);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
            }
        }
        throw new IllegalStateException("无法创建人工智能通识章节: " + textbook + "/" + title);
    }

    private void ensurePoints(Connection connection, long chapterId, String chapterTitle, List<String> points) throws Exception {
        for (String point : points) {
            String description = "围绕“" + chapterTitle + "”理解并实践：" + point + "。";
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE knowledge_point SET descr=? WHERE chapter_id=? AND name=?")) {
                update.setString(1, description);
                update.setLong(2, chapterId);
                update.setString(3, point);
                if (update.executeUpdate() > 0) continue;
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO knowledge_point(chapter_id,name,descr) VALUES(?,?,?)")) {
                insert.setLong(1, chapterId);
                insert.setString(2, point);
                insert.setString(3, description);
                insert.executeUpdate();
            }
        }
        String placeholders = String.join(",", points.stream().map(value -> "?").toList());
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM knowledge_point WHERE chapter_id=? AND name NOT IN (" + placeholders + ")")) {
            delete.setLong(1, chapterId);
            for (int index = 0; index < points.size(); index++) delete.setString(index + 2, points.get(index));
            delete.executeUpdate();
        }
    }

    private void removeUnlistedCurriculumSubjects(Connection connection) throws Exception {
        String placeholders = String.join(",", RETAINED_SUBJECTS.stream().map(value -> "?").toList());
        String chapterFilter = "subject NOT IN (" + placeholders + ")";
        try (PreparedStatement points = connection.prepareStatement(
                "DELETE FROM knowledge_point WHERE chapter_id IN (SELECT id FROM knowledge_chapter WHERE " + chapterFilter + ")")) {
            int index = 1;
            for (String subject : RETAINED_SUBJECTS) points.setString(index++, subject);
            points.executeUpdate();
        }
        try (PreparedStatement chapters = connection.prepareStatement("DELETE FROM knowledge_chapter WHERE " + chapterFilter)) {
            int index = 1;
            for (String subject : RETAINED_SUBJECTS) chapters.setString(index++, subject);
            chapters.executeUpdate();
        }
    }

    private static GradeSeed grade(int grade, ChapterSpec... chapters) {
        return new GradeSeed(grade, List.of(chapters));
    }

    private static ChapterSpec chapter(String title, String... points) {
        return new ChapterSpec(title, List.of(points));
    }

    private static int stageOf(int grade) {
        return grade <= 3 ? 1 : grade <= 6 ? 2 : grade <= 9 ? 3 : 4;
    }

    private static String gradeName(int grade) {
        return switch (grade) {
            case 1 -> "一年级"; case 2 -> "二年级"; case 3 -> "三年级";
            case 4 -> "四年级"; case 5 -> "五年级"; case 6 -> "六年级";
            case 7 -> "七年级"; case 8 -> "八年级"; case 9 -> "九年级";
            case 10 -> "高一"; case 11 -> "高二"; case 12 -> "高三";
            default -> throw new IllegalArgumentException("不支持的年级: " + grade);
        };
    }

    private record GradeSeed(int grade, List<ChapterSpec> chapters) { }
    private record ChapterSpec(String title, List<String> points) { }
}
