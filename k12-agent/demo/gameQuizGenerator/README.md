# gameQuizGenerator 游戏化出题智能体

- **端口**: 5008
- **接口**: `POST /api/game-quiz/generate`
- **健康检查**: `GET /health`

## 功能

服务于 K12 全学科 AI 陪学助手，为指定学科的知识主题生成游戏化测验题（题目限定在该学科该学段课标范围内，出题侧重按学科适配规则调整），按 stage 调整难度与趣味性：

| stage | 难度/趣味 |
|---|---|
| 1 | 最简单，超短题干、2-3 选项，闯关游戏感最强 |
| 2 | 较简单，规则化例题化，秩序感闯关 |
| 3 | 中等，含一步推理题，解析讲"为什么/怎么想" |
| 4 | 较难，含变式与迁移题，解析归纳题型方法 |

## 入参

```json
{
  "topic": "二进制（必填）",
  "stage": 2,
  "subject": "信息科技",
  "count": 5
}
```

- `subject`: 可选学科（中文，见契约 0.1 节），缺省 `信息科技`（兼容旧调用）
- `count`: 可选，1-20，默认 5

## 出参

```json
{
  "title": "二进制大闯关",
  "questions": [
    {"type": "choice", "question": "题干", "options": ["A", "B"], "answer": "A",
     "explain": "解析", "points": 10, "emoji": "🎯"}
  ],
  "model": "deepseek-chat",
  "usage": {}
}
```

- `type` ∈ `choice`（单选）/ `judge`（判断，options 固定 ["对","错"]）/ `fill`（填空，options 为 []）
- 模型输出先剥离 ```json 围栏再做 JSON 解析；解析失败时返回内置兜底题目（HTTP 仍为 200）

## 错误

- 400：参数校验失败
- 502：无 API Key 或 DeepSeek 调用失败（后端 Java 层负责降级）

## 环境变量

`DEEPSEEK_API_KEY`（必填）、`DEEPSEEK_MODEL`、`DEEPSEEK_API_URL`、`PORT`（默认 5008）、`HOST`、`FLASK_DEBUG`

## 启动

```bash
pip install -r requirements.txt
python app.py
```
