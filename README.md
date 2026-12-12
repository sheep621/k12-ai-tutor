# 多模态 K12 全学科 AI 陪学助手

面向 K12 阶段（小学至高中）**全学科**的陪学对话智能体平台 —— "7×24 小时在线 AI 陪学伙伴"。

覆盖学科：小学（语文、数学、英语、科学、信息科技、道德与法治、艺术、劳动、体育）；初中（语数英、物理、化学、生物、历史、地理、道法、信息科技）；高中（基础学科通识强化、学科衔接、跨学科探究、学习方法与能力训练）。

## 核心能力

- **学段×学科双维自适应**：学段（小学低/高年级、初中、高中）决定界面主题、交互方式、讲法与难度；学科（全学科可切换）决定知识语境、示例与练习内容
- **多模态交互（6 种）**：对话问答、教学资源生成与上传（文档/PPT/视频脚本）、动画讲解（冒泡排序/神经网络内置交互动画）、互动绘本、在线编程环境、游戏化练习（自动批改+积分）
- **个性化闭环**：学生画像 → 学习路径（低龄呈现为游戏闯关地图）→ 资源规划与生成 → 智能辅导 → 练习反馈 → 效果评估
- **低龄语音链路**：浏览器 ASR → 语义清洗智能体（去口语词/意图识别/要素抽取）→ 辅导智能体 → TTS 朗读
- **透明降级**：允许降级的流程在智能体不可用时返回明确标注的本地演示内容；要求真实生成的流程直接报错，不伪装成功

## 生成内容来源标识

所有智能体相关接口都会返回 `generation` 元数据，前端据此明确展示内容来源：

- `AGENT_GENERATED`：智能体与真实模型正常返回。
- `LOCAL_FALLBACK`：智能体不可用、格式校验失败或内部改用本地模板；不得表述为 AI 真实生成。
- `SAFETY_BLOCKED`：由本地未成年人内容安全策略处理，未提交给大模型。
- `UPLOADED` / `BUILTIN`：用户上传或系统内置内容。
- `UNKNOWN`：历史记录没有可靠调用证据，不推断为智能体生成。

后端不仅检查 HTTP 状态，还会识别响应中的 `degraded`、`fallback_reason`、`warning`、安全拦截标记，以及包含 `local`、`fallback`、`mock`、`rule-based` 的模型名。允许降级的流程会显示醒目的本地降级提示并保存 `source=local-fallback`；要求真实生成的高中资源流程遇到降级结果会停止入库并返回明确错误。

## 技术栈

| 模块 | 技术 | 端口 |
|---|---|---|
| 前端 k12-tutor-frontend | Vue3 + Vite + Pinia + Element Plus + ECharts | 5173 |
| 后端 k12-tutor-backend | Spring Boot 3.2 + MyBatis + MySQL 8 | 8080 |
| 智能体 k12-agent | Python Flask × 11 + DeepSeek API | 5000~5010 |

## 快速开始

```bash
# 1. 初始化数据库
mysql -uroot -p < k12_ai_tutor_schema.sql   # 仅表结构，演示数据需自行准备

# 2. 启动后端
cd k12-tutor-backend && mvn spring-boot:run

# 3. 启动前端
cd k12-tutor-frontend && npm install && npm run dev

# 4. (可选) 启动智能体：cd k12-agent → 复制 .env.example 为 .env 并填入 DEEPSEEK_API_KEY → setup_all.bat → start_all.bat
```

浏览器打开 http://localhost:5173 。开发期测试账号为 `xiaoming` / `xiaohong` / `zhangsan` / `lisi`（密码均 `123456`，对应四个学段）；由于公开版本不含演示数据，需自行注册或导入数据后才能登录。

## 文档

- [详细设计文档](docs/详细设计文档.md)
- [API 接口契约](docs/API接口契约.md)
- [上传资料参与资源规划规则](docs/上传资料参与资源规划规则.md)
- [数据库导出与 Navicat 执行说明](docs/k12_ai_tutor_数据库导出与Navicat执行说明.md)
- [整体功能测试报告（2026-08-17）](docs/整体功能测试报告_2026-08-17.md)


## 配置说明

本仓库不包含任何真实密钥，运行前需自行配置：

| 模块 | 配置项 | 方式 |
|---|---|---|
| 智能体 k12-agent | `DEEPSEEK_API_KEY` | 复制 `k12-agent/.env.example` 为 `.env` 后填入 |
| 后端 | `DB_PASSWORD` | 环境变量，或直接修改 `application.yml` |
| 后端 | `DEEPSEEK_API_KEY` | 环境变量，或直接修改 `application.yml` |

## 开源范围说明

为避免泄露密钥与个人信息，以下内容**未随仓库公开**，需要时自行准备：

- `k12-agent/.env` —— 含真实 API Key，已用 `.env.example` 替代
- `k12_ai_tutor_full_export.sql` —— 完整数据导出（含演示账号与测试数据），仓库只提供表结构 `k12_ai_tutor_schema.sql`
- `data/`、`uploads/`、`vector_db/` —— 运行期产生的课件、向量库与上传文件
- `test-artifacts/` —— 测试产物
- 各模块 `dist/`、`target/`、`node_modules/` —— 构建产物与依赖

## 免责声明

本项目为学习与竞赛用途的演示系统，面向 K12 场景设计，不用于真实教学交付。系统内置未成年人内容安全策略，但不等同于专业教育或心理辅导服务。

## License

MIT，详见 [LICENSE](LICENSE)。
