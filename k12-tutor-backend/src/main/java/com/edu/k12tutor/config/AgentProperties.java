package com.edu.k12tutor.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ============================================================
 * 智能体地址配置 (application.yml 的 agent.* 前缀)
 * ------------------------------------------------------------
 * 9 个 Python Flask 智能体, 端口 5001~5009。
 * 每项配置一个 base-url, 后端 agent 包各 Client 据此拼接接口地址。
 * 另含 HTTP 连接/读取超时, 供 RestTemplate 使用。
 * ============================================================
 */
@Data
@ConfigurationProperties(prefix = "agent")
public class AgentProperties {

    /** 5001 学生画像智能体 */
    private Endpoint studyProfile = new Endpoint();

    /** 5002 资源规划智能体 */
    private Endpoint resourcePlan = new Endpoint();

    /** 5003 资源生成智能体 */
    private Endpoint resourceGenerator = new Endpoint();

    /** 5004 智能辅导智能体 */
    private Endpoint intelligentTutor = new Endpoint();

    /** 5005 效果评估智能体 */
    private Endpoint effectEvaluation = new Endpoint();

    /** 5006 绘本生成智能体 */
    private Endpoint storybookGenerator = new Endpoint();

    /** 5007 动画脚本智能体 */
    private Endpoint animationGenerator = new Endpoint();

    /** 5008 游戏化出题智能体 */
    private Endpoint gameQuizGenerator = new Endpoint();

    /** 5009 语音清洗智能体 */
    private Endpoint voiceCleaner = new Endpoint();

    /** 5000 知识库检索智能体 */
    private Endpoint knowledgeSearch = new Endpoint();

    /** 5010 内容安全审核智能体 */
    private Endpoint contentCheck = new Endpoint();

    /** 连接超时(毫秒) */
    private int connectTimeoutMs = 3000;

    /** 读取超时(毫秒), 大模型生成较慢, 默认 60 秒 */
    private int readTimeoutMs = 60000;

    /**
     * 单个智能体端点配置
     */
    @Data
    public static class Endpoint {
        /** 智能体服务基础地址, 如 http://localhost:5004 */
        private String baseUrl = "";
    }
}
