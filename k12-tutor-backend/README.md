# k12-tutor-backend — K12 全学科 AI 陪学助手 后端服务

Spring Boot 3.2.5 / JDK 17 / MyBatis / MySQL 8，端口 **8080**，统一返回 `{code, msg, data}`（code=0 成功）。

接口契约见 `../docs/API接口契约.md`；数据库初始化脚本见 `../k12_ai_tutor.sql`（库名 `k12_ai_tutor`，root/root）。

## 快速启动

```bash
# 1. 初始化数据库(含演示账号与种子数据, 密码均为 123456)
mysql -uroot -proot < ../k12_ai_tutor.sql

# 2. 启动后端
mvn spring-boot:run
```

Python 智能体（5001~5009）**不启动也能完整演示**：所有智能体调用失败时自动降级为按学段风格的内置 mock 内容。

## 模块说明（包结构 com.edu.k12tutor）

| 包 | 职责 |
|---|---|
| `common` | `R` 统一响应封装、`BizException` 业务异常、`GlobalExceptionHandler` 全局异常处理 |
| `config` | `AgentProperties` 智能体地址配置(agent.*)、`WebMvcConfig`(静态映射 /static/material/**、跨域、RestTemplate) |
| `controller` | 13 组 REST 控制器：user / chat / voice / resource / storybook / animation / quiz / path / profile / study / evaluation / code / knowledge |
| `service` | 业务逻辑：智能体调用 + 失败降级 mock、判分与游戏化积分、路径生成、画像/评估汇总、Python 代码本地执行等 |
| `mapper` | MyBatis 注解 Mapper（下划线自动转驼峰；`explain_text`→`explainText`、`descr`→`descr` 已避开 SQL 保留字） |
| `entity` | 与 16 张表一一对应的实体类 |
| `dto` | 契约请求/响应对象（`options` JSON 字符串 ↔ `List<String>` 由 Jackson 转换；对外字段名 `explain`/`desc` 与契约一致） |
| `agent` | 9 个 Python 智能体 HTTP 客户端（RestTemplate，5001~5009），**任何调用失败一律返回 null 由 Service 降级**，绝不抛 500 |

## 智能体端口约定（application.yml `agent.*`）

| 端口 | 客户端类 | 用途 |
|---|---|---|
| 5001 | StudyProfileAgentClient | 学生画像 |
| 5002 | ResourcePlanAgentClient | 学习路径规划 |
| 5003 | ResourceGeneratorAgentClient | doc/ppt/video 资源生成 |
| 5004 | IntelligentTutorAgentClient | 智能辅导对话 |
| 5005 | EffectEvaluationAgentClient | 学习效果评估 |
| 5006 | StorybookAgentClient | 绘本生成 |
| 5007 | AnimationAgentClient | 动画脚本生成 |
| 5008 | GameQuizAgentClient | 游戏化出题 |
| 5009 | VoiceCleanAgentClient | 语音语义清洗 |

## 关键实现要点

- **游戏化**：`/api/quiz/submit` 自动判分 → 写 `quiz_record` → 错题入 `wrong_question` → 按答对题目的 `points` 给用户加积分，`level = points/100 + 1`；鼓励语按学段风格（低龄 "太棒啦!🎉"，高中给正确率与复盘建议）。
- **对话**：`/api/chat/send` 取该会话最近 10 条消息作为上下文调 5004；用户消息与助手回复均写 `message` 表；`/api/chat/proactive` 按 `chapterId` 查知识点生成本章引导语。
- **在线编程**：`/api/code/run` 用 ProcessBuilder 调本机 `python`（临时文件方式，`-X utf8` + UTF-8 读流），10 秒超时强杀，仅允许 python。
- **文件上传**：`/api/resource/upload` 存 `file.upload-dir`（默认 `D:/aproject/k12-ai-tutor/data/resources/`），通过 `/static/material/**` 直接访问。
- **降级策略**：每个智能体 Client 捕获连接拒绝/超时/解析异常返回 null；Service 按学段 1-4 生成风格分层的中文 mock 内容（绘本页、动画步骤、测验题、辅导回复、画像、评估报告），保证无智能体、无大模型 Key 也能完整演示。

## 编译与打包

```bash
mvn -q compile          # 编译
mvn -q package -DskipTests  # 打包可执行 jar
```
