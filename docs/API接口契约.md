# K12 全学科 AI 陪学助手 —— 模块间接口契约（内部开发约定）

> 本文件是前端 / 后端 / 智能体三方并行开发的**唯一契约**，任何一方不得擅自更改字段名。
> 所有后端 REST 返回统一包装：`{ "code": 0, "msg": "success", "data": ... }`，code=0 成功，非 0 失败。

## 0. 学段编码（全局统一）

| stage | 含义 | 交互特征 |
|---|---|---|
| 1 | 小学低年级(1-3) | 语音+绘本+大按钮+游戏闯关 |
| 2 | 小学高年级(4-6) | 语音+选项+题卡+闯关(秩序感) |
| 3 | 初中 | 提问+拆解+分步引导，顶部横排菜单 |
| 4 | 高中 | 专题/错题复盘/冲刺，统计图表 |

资源类型 type：`doc` | `ppt` | `video` | `storybook` | `animation` | `quiz` | `game` | `code`

## 0.1 学科编码（subject，全局统一，中文字符串）

| 学段 | 学科列表 |
|---|---|
| 1/2 小学 | 语文、数学、英语、科学、信息科技、道德与法治、艺术、劳动、体育 |
| 3 初中 | 语文、数学、英语、物理、化学、生物、历史、地理、道德与法治、信息科技 |
| 4 高中 | 语文、数学、英语、物理、化学、生物、信息科技、跨学科探究、学习方法 |

约定：所有生成类接口新增可选参数 `subject`（缺省 `信息科技`，保证旧调用兼容）；列表类接口支持 `subject` 筛选（空=全部）。前端学科清单常量见 `config/subjects.js`，与本表一致。

## 1. 后端 REST API（Spring Boot, 端口 8080，前缀 /api）

### 1.1 用户
- `POST /api/user/register`  req `{username,password,nickname,stage}` → data `{userId}`
- `POST /api/user/login`     req `{username,password}` → data `{userId,username,nickname,stage,token}`
- `PUT  /api/user/stage`     req `{userId,stage}` → data `true`
- `GET  /api/user/info?userId=` → data `{userId,username,nickname,stage,avatar,points,level}`

### 1.2 对话（智能辅导）
- `POST /api/chat/conversation` req `{userId,title}` → data `{conversationId}`
- `GET  /api/chat/conversations?userId=` → data `[{conversationId,title,updatedAt}]`
- `GET  /api/chat/messages?conversationId=` → data `[{messageId,role,content,contentType,createdAt}]`
   - role: `user`|`assistant`；contentType: `text`|`storybook`|`animation`|`quiz`
- `POST /api/chat/send` req `{userId,conversationId,content,inputType,subject}`（subject 可选，作为当前学科上下文传给辅导智能体）
   - inputType: `text`|`voice`|`image`
   - → data `{reply, suggestions:[string], actions:[{type,label,topic}]}`
   - actions.type ∈ `storybook|animation|quiz|code|doc`（前端渲染成快捷按钮）
- `POST /api/chat/proactive` req `{userId,chapterId}` → data 同 send（智能体主动发起本章引导）

### 1.3 语音语义清洗
- `POST /api/voice/clean` req `{userId,rawText}` → data
  `{cleanText, intent:{subject,grade,knowledgePoint,questionType,emotion,needs:[string]}, promptHint}`

### 1.4 多模态资源
- `GET  /api/resource/list?userId=&type=&stage=&subject=` → data `[{resourceId,title,type,topic,stage,source,url,coverEmoji,createdAt}]`
   - source: `generated`|`uploaded`|`builtin`
- `POST /api/resource/generate` req `{userId,stage,subject,topic,type}` → data `{resourceId,title,type,content}`
   - content：doc→markdown 字符串；ppt→`{slides:[{title,points:[..]}]}`；video→`{script:[{scene,narration}]}`
- `POST /api/resource/upload` multipart: `file,userId,title,type,topic,stage,subject` → data `{resourceId,url}`
- `GET  /api/resource/detail?resourceId=` → data `{resourceId,title,type,content,url,...}`

### 1.5 绘本
- `POST /api/storybook/generate` req `{userId,topic,stage,subject}` → data
  `{resourceId,title,pages:[{pageNo,text,emoji,sceneDesc,bgColor}]}`

### 1.6 动画讲解
- `POST /api/animation/generate` req `{userId,topic,stage,subject}` → data
  `{resourceId,title,concept,builtinKey,steps:[{stepNo,narration,visual}],url,mediaUrl,durationSeconds,hasAudio,renderEngine,animationKind}`
   - 新生成的高中动画必须包含可播放且不含音轨的 H.264 MP4，`hasAudio` 固定为 `false`；前端优先播放 `url/mediaUrl`，旧数据没有媒体地址时才显示无声步骤视图。
   - `animationKind` ∈ `binary_search|bubble_sort|neural_network|generic`。

### 1.7 游戏化测验
- `POST /api/quiz/generate` req `{userId,stage,subject,topic,count}` → data
  `{quizId,title,questions:[{questionId,type,question,options:[..],answer,explain,points,emoji}]}`
   - type: `choice`|`judge`|`fill`
- `POST /api/quiz/submit` req `{quizId,userId,answers:[{questionId,answer}]}` → data
  `{score,total,gainedPoints,results:[{questionId,correct,rightAnswer,explain}],encourage}`
- `GET  /api/quiz/wrongbook?userId=` → data `[{questionId,question,rightAnswer,myAnswer,explain,topic,createdAt}]`

### 1.8 学习路径
- `POST /api/path/generate` req `{userId,stage,subject,goal}` → data `{pathId,goal,subject,nodes:[{nodeId,seq,title,knowledgePoint,resourceType,status}]}`
- `GET  /api/path/current?userId=` → data 同上（无则 data=null）
- `PUT  /api/path/progress` req `{userId,nodeId,status}` status: `pending|doing|done` → data true

### 1.9 学生画像
- `GET  /api/profile/get?userId=` → data `{userId,dimensions:[{name,score,comment}],summary,interests:[..],updatedAt}`
- `POST /api/profile/refresh` req `{userId}` → data 同上（调用画像智能体重算）

### 1.10 学习记录与效果评估
- `POST /api/study/record` req `{userId,module,seconds}` → data true
- `GET  /api/study/summary?userId=` → data `{totalSeconds,todaySeconds,daily:[{date,seconds}],moduleStats:[{module,seconds}],quizStats:{total,correctRate},points,level}`
- `POST /api/evaluation/run` req `{userId}` → data `{evaluationId,report,suggestions:[..],createdAt}`
- `GET  /api/evaluation/list?userId=` → data `[{evaluationId,report,createdAt}]`

### 1.11 在线编程
- `POST /api/code/run` req `{language:"python",code,stdin}` → data `{stdout,stderr,exitCode,timeMs}`
- `GET  /api/code/templates?stage=&topic=&subject=` → data `[{templateId,title,language,code,desc}]`

### 1.12 知识库
- `GET /api/knowledge/chapters?stage=&subject=` → data `[{chapterId,subject,title,points:[{pointId,name,desc}]}]`

## 2. Python 智能体（Flask，每个独立端口，均有 `GET /health`）

统一请求头无鉴权；DeepSeek Key 从 .env 读取；**后端调用失败时必须本地降级**（backend 内置 mock 内容），保证无 Key 也能演示。

| 端口 | 服务 | 核心接口 | 入参要点 | 出参要点 |
|---|---|---|---|---|
| 5001 | studyProfile 学生画像 | POST /api/study-profile/generate | `{student_data(str)}` | `{result(json str: dimensions/summary/interests)}` |
| 5002 | resourcePlan 资源规划 | POST /api/resource-planner/generate | `{student_profile,course_name,target_knowledge_points,learning_objectives}` | `{result(markdown)}` |
| 5003 | resourceGenerator 资源生成 | POST /api/resource-generator/generate | `{topic,stage,subject,resource_type(doc/ppt/video)}` | doc=Markdown；ppt 返回 `ppt_file` 真实 `.pptx` 文件信息；video=JSON 脚本 |
| 5004 | intelligentTutor 智能辅导 | POST /api/tutor/chat | `{messages:[{role,content}],stage,subject,student_profile}` | `{reply,suggestions,actions}` |
| 5005 | effectEvaluation 效果评估 | POST /api/effect-evaluation/generate | `{study_data(str)}` | `{result(markdown)}` |
| 5006 | storybookGenerator 绘本生成 | POST /api/storybook/generate | `{topic,stage,subject}` | `{title,pages:[{text,emoji,sceneDesc,bgColor}]}` |
| 5007 | animationGenerator 教学动画 | POST /api/animation/generate | `{topic,stage,subject}` | `{title,concept,steps,mediaUrl,durationSeconds,hasAudio,animationKind}` MP4 |
| 5008 | gameQuizGenerator 游戏化出题 | POST /api/game-quiz/generate | `{topic,stage,subject,count}` | `{title,questions:[{type,question,options,answer,explain,points,emoji}]}` |
| 5009 | voiceCleaner 语音清洗 | POST /api/voice-clean/clean | `{raw_text,stage}` | `{clean_text,intent{...},prompt_hint}` |

智能体 prompt 必须结合 subject（学科）语境组织内容，并按 stage 切换讲法：1=故事化生活化图像化；2=规则化例题化；3=概念+例题+推理；4=方法+题型+迁移+归纳。

## 3. 数据库（MySQL 8，库名 `k12_ai_tutor`，utf8mb4）

表：`user, conversation, message, resource, quiz, quiz_question, quiz_record, wrong_question, learning_path, path_node, student_profile, study_record, evaluation_record, knowledge_chapter, knowledge_point, code_template`
（字段以 `k12_ai_tutor.sql` 为准，命名 snake_case，MyBatis map-underscore-to-camel-case=true）

## 4. 前端（Vue3+Vite+Pinia+ElementPlus，端口 5173，/api 代理到 8080）

- 登录/注册页可选学段；登录后 pinia 存 `{userId,stage,...}`，`stage` 决定主题类与路由首页。
- stage 1/2：首页 = 游戏闯关地图（关卡=学习路径节点/章节），大按钮+角色+语音入口（Web Speech API：webkitSpeechRecognition 识别、speechSynthesis 朗读）。
- stage 3：顶部横排菜单；首页=学习资源+对话入口。
- stage 4：顶部横排菜单；首页=高频资源+推荐+易错题入口+ECharts 学习统计。
- 主题：body 上挂 `theme-stage1..4` 类，CSS 变量切换配色/圆角/字号。
