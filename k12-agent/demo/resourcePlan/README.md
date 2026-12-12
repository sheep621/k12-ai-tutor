# resourcePlan 学习资源规划智能体

- **端口**: 5002
- **接口**: `POST /api/resource-planner/generate`
- **学习路径接口**: `POST /api/learning-path/generate`
- **健康检查**: `GET /health`

## 功能

服务于 K12 全学科 AI 陪学助手，可为语文、数学、英语、理科、文科、信息科技等任意学科课程规划学习资源。根据学生画像、课程名称（含所属学科）、目标知识点和学习目标，规划个性化学习资源组合方案（只做策划与任务分发，不生成完整内容）；资源形态贴合学科特点，并兼顾多学科强弱科的均衡。

学习路径接口以学生画像、教材和一个完整教材章节为输入，输出结构化 `nodes`。每个节点必须对应输入章节的一个知识点；智能体可根据画像调整章节内的学习顺序、节点表达和资源类型，但不能跨章节、增删或替换知识点。后端会再次校验该约束后才保存路径。

## 入参

```json
{
  "student_profile": "学生画像描述（必填）",
  "course_name": "课程名称（必填）",
  "target_knowledge_points": "目标知识点（必填）",
  "learning_objectives": "学习目标（必填）",
  "stage": 3,
  "preferred_resources": ["讲义", "游戏化测验"],
  "constraints": "可选约束",
  "notes": "可选补充"
}
```

## 出参

```json
{
  "message": "资源规划方案生成成功",
  "result": "## 学生当前学习判断\n...(Markdown 规划方案)",
  "model": "deepseek-chat",
  "usage": {}
}
```

## 错误

- 400：参数校验失败
- 502：无 API Key 或 DeepSeek 调用失败（后端 Java 层负责降级）

## 环境变量

`DEEPSEEK_API_KEY`（必填）、`DEEPSEEK_MODEL`、`DEEPSEEK_API_URL`、`PORT`（默认 5002）、`HOST`、`FLASK_DEBUG`

## 启动

```bash
pip install -r requirements.txt
python app.py
```
