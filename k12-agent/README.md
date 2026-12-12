# k12-agent — K12 全学科 AI 陪学助手 · Python 智能体群

基于 Flask + DeepSeek 的 9 个独立智能体服务，供后端 Spring Boot(8080) 调用。
接口契约见 `docs/API接口契约.md` 第 2 节，任何一方不得擅自更改字段名。

## 快速开始

```bat
1. 双击 setup_all.bat     :: 创建 .venv 并安装全部依赖 (flask / requests)
2. 编辑 .env              :: 填入 DEEPSEEK_API_KEY=sk-xxxx
3. 双击 start_all.bat     :: 启动全部 9 个智能体 (每个独立 CMD 窗口), 自动做健康检查
4. 双击 stop_all.bat      :: 按端口 5001-5009 停止全部智能体
```

不填 Key 也能启动：voiceCleaner(5009) 走纯规则降级返回 200；其余 8 个智能体返回 502 + 明确 error，由后端 Java 层负责 mock 降级，保证无 Key 也能演示。

## 端口与接口一览

| 端口 | 目录 | 服务 | 核心接口 | 入参要点 | 出参要点 |
|---|---|---|---|---|---|
| 5001 | studyProfile | 学生画像 | POST /api/study-profile/generate | `{student_data}` | `{result}` JSON 字符串(dimensions/summary/interests) |
| 5002 | resourcePlan | 资源规划 | POST /api/resource-planner/generate | `{student_profile,course_name,target_knowledge_points,learning_objectives}` | `{result}` Markdown 规划方案 |
| 5003 | resourceGenerator | 资源生成 | POST /api/resource-generator/generate | `{topic,stage,subject?,resource_type(doc/ppt/video)}` | doc=Markdown；ppt=真实 `.pptx` 文件信息；video=JSON 脚本 |
| 5004 | intelligentTutor | 智能辅导 | POST /api/tutor/chat | `{messages:[{role,content}],stage,subject?,student_profile}` | `{reply,suggestions,actions}` |
| 5005 | effectEvaluation | 效果评估 | POST /api/effect-evaluation/generate | `{study_data}` | `{result}` Markdown 报告 |
| 5006 | storybookGenerator | 绘本生成 | POST /api/storybook/generate | `{topic,stage,subject?}` | `{title,pages:[{pageNo,text,emoji,sceneDesc,bgColor}]}` |
| 5007 | animationGenerator | 教学动画 | POST /api/animation/generate | `{topic,stage,subject?}` | `{title,concept,steps,mediaUrl,durationSeconds,hasAudio,animationKind}` MP4 |
| 5008 | gameQuizGenerator | 游戏化出题 | POST /api/game-quiz/generate | `{topic,stage,subject?,count}` | `{title,questions:[{type,question,options,answer,explain,points,emoji}]}` |
| 5009 | voiceCleaner | 语音清洗 | POST /api/voice-clean/clean | `{raw_text,stage}` | `{clean_text,intent{...},prompt_hint}` |

所有智能体均提供 `GET /health` 健康检查。

`subject?` 为可选学科参数（中文字符串，缺省 `信息科技`，保证旧调用兼容），学科清单见 `docs/API接口契约.md` 第 0.1 节。voiceCleaner 的 `intent.subject` 从全学科清单中识别，本地规则降级时缺省 `未知`。

## 学段(stage)分层讲法（全部智能体统一遵守）

| stage | 学段 | 讲法 |
|---|---|---|
| 1 | 小学低年级(1-3) | 故事化、生活化、图像化；辅导端拟人化短句鼓励式，回复末尾建议小活动 |
| 2 | 小学高年级(4-6) | 规则化、例题化；辅导端引导复述 |
| 3 | 初中 | 概念+例题+推理；辅导端追问拆解、分步引导（为什么/怎么想/还有没有别的办法） |
| 4 | 高中 | 方法+题型+迁移+归纳；辅导端知识梳理、错因分析、题型迁移、方法总结 |

## 学科(subject)适配讲法（生成类/辅导类智能体统一遵守）

内容严格限定在该学科该学段课标范围内、科学准确。讲法侧重：语文重朗读/理解/表达；数学重例题/步骤/变式；英语重情境对话；理科（物理/化学/生物/科学）重实验与现象；文科（历史/地理/道德与法治）重史料与联系生活；信息科技保持原编程/AI 内容。

## 错误与降级约定

- 400：参数校验失败（`{error, details}`）
- 502：无 DEEPSEEK_API_KEY 或 DeepSeek 调用失败（`{error, details}`），**后端 Java 层负责降级**
- 例外：voiceCleaner 无 Key/调用失败时本地纯规则降级，返回 200 且 `degraded=true`
- storybook / animation / quiz：DeepSeek 调用成功但 JSON 解析失败时，返回内置兜底内容（200）
- intelligentTutor：JSON 解析失败时把模型原文放入 `reply`（200）

## 环境变量（.env）

| 变量 | 必填 | 说明 |
|---|---|---|
| DEEPSEEK_API_KEY | 是* | DeepSeek API 密钥（*不填则走上述降级逻辑） |
| DEEPSEEK_API_URL | 否 | 默认 https://api.deepseek.com/chat/completions |
| DEEPSEEK_MODEL | 否 | 默认 deepseek-chat |
| PORT / HOST / FLASK_DEBUG | 否 | 由 start_all.bat 按智能体自动设置 PORT |

## 目录结构

```
k12-agent/
├── .env                  # 公共配置 (API Key)
├── setup_all.bat         # 创建 .venv + 安装依赖
├── start_all.bat         # 启动 9 个智能体 + 健康检查
├── stop_all.bat          # 按端口停止
├── README.md
└── demo/
    ├── studyProfile/         # 5001  app.py / requirements.txt / README.md
    ├── resourcePlan/         # 5002
    ├── resourceGenerator/    # 5003
    ├── intelligentTutor/     # 5004
    ├── effectEvaluation/     # 5005
    ├── storybookGenerator/   # 5006
    ├── animationGenerator/   # 5007
    ├── gameQuizGenerator/    # 5008
    └── voiceCleaner/         # 5009
```
