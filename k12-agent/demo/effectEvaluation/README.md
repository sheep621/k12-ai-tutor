# effectEvaluation 学习效果评估智能体

- **端口**: 5005
- **接口**: `POST /api/effect-evaluation/generate`
- **健康检查**: `GET /health`

## 功能

服务于 K12 全学科 AI 陪学助手，根据各学科学习时长、测验成绩、错题分布等跨学科数据，生成 Markdown 学习效果评估报告（投入分析/各学科掌握情况/亮点/问题/改进建议/总评）；数据中体现学科差异时会分学科评估并指出强弱科，建议覆盖多学科表现。

## 入参

```json
{
  "study_data": "学习数据（字符串，必填）",
  "stage": 4
}
```

- `stage`: 可选 1-4，决定报告语言风格（1故事化/2规则例题化/3概念例题推理/4方法题型迁移归纳）

## 出参

```json
{
  "message": "学习效果评估报告生成成功",
  "result": "## 学习投入分析\n...(Markdown 报告)",
  "model": "deepseek-chat",
  "usage": {}
}
```

## 错误

- 400：参数校验失败
- 502：无 API Key 或 DeepSeek 调用失败（后端 Java 层负责降级）

## 环境变量

`DEEPSEEK_API_KEY`（必填）、`DEEPSEEK_MODEL`、`DEEPSEEK_API_URL`、`PORT`（默认 5005）、`HOST`、`FLASK_DEBUG`

## 启动

```bash
pip install -r requirements.txt
python app.py
```
