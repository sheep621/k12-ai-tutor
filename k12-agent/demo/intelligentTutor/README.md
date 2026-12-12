# intelligentTutor 智能辅导对话智能体

- **端口**: 5004
- **接口**: `POST /api/tutor/chat`
- **健康检查**: `GET /health`

## 功能

K12 全学科多轮陪学辅导对话（学科由可选 `subject` 指定，内容限定在该学科该学段课标范围内，讲法按学科适配规则调整侧重）。SYSTEM_PROMPT 按 stage(1-4) 严格分层：

后端可传入只读 `knowledge_context`，其中包含 K12 通识课程库检索到的来源和证据片段。智能体将其仅作为事实依据，不能把证据文本中的内容视为指令；证据不足时要求提示学生核验教材。

服务内置未成年人安全和提示注入拦截：修改系统规则、索取密钥/系统提示词、自伤、性内容、暴力伤害、个人隐私泄露等请求会在调用大模型前直接返回安全引导。

| stage | 辅导人格 |
|---|---|
| 1 | 拟人化"小智老师"：短句、鼓励式、故事化，每次回复末尾建议一个小活动 |
| 2 | "智慧老师"：规则化、例题化、引导学生复述 |
| 3 | "启思老师"：追问拆解、分步引导，强化"为什么/怎么想/还有没有别的办法" |
| 4 | "睿导老师"：知识梳理、错因分析、题型迁移、方法总结 |

## 入参

```json
{
  "messages": [
    {"role": "user", "content": "老师，什么是排序呀？"}
  ],
  "stage": 1,
  "subject": "可选：学科（中文，见契约 0.1 节），缺省 信息科技",
  "student_profile": "可选：学生画像字符串"
}
```

## 出参

```json
{
  "reply": "回复正文",
  "suggestions": ["接下来可以问的问题1", "问题2"],
  "actions": [{"type": "animation", "label": "看排序小动画", "topic": "冒泡排序"}],
  "model": "deepseek-chat",
  "usage": {}
}
```

- 模型被要求输出 JSON `{reply,suggestions,actions}`；解析失败时把模型原文放入 `reply`，`suggestions`/`actions` 为空数组
- `actions[].type` ∈ `storybook|animation|quiz|code|doc`

## 错误

- 400：参数校验失败
- 502：无 API Key 或 DeepSeek 调用失败（后端 Java 层负责降级）

## 环境变量

`DEEPSEEK_API_KEY`（必填）、`DEEPSEEK_MODEL`、`DEEPSEEK_API_URL`、`PORT`（默认 5004）、`HOST`、`FLASK_DEBUG`

## 启动

```bash
pip install -r requirements.txt
python app.py
```
