# studyProfile 学生画像智能体

- **端口**: 5001
- **接口**: `POST /api/study-profile/generate`
- **健康检查**: `GET /health`

## 功能

服务于 K12 全学科 AI 陪学助手，根据学生跨学科的学习行为数据（各学科答题记录、学习时长、模块偏好等），调用 DeepSeek 生成结构化学生画像。画像维度覆盖多学科表现，数据中体现学科差异时会在点评与总结中明确指出强弱科。

## 入参

```json
{
  "student_data": "学生学习数据（字符串，必填）",
  "stage": 2
}
```

- `student_data`: 必填字符串
- `stage`: 可选，1-4 学段（1小低/2小高/3初中/4高中），决定点评语言风格

## 出参

```json
{
  "message": "学生画像生成成功",
  "result": "{\"dimensions\":[{\"name\":\"...\",\"score\":80,\"comment\":\"...\"}],\"summary\":\"...\",\"interests\":[\"...\"]}",
  "model": "deepseek-chat",
  "usage": {}
}
```

- `result` 为 JSON 字符串：`dimensions`（4-6 个维度评分）/ `summary` / `interests`

## 错误

- 400：参数校验失败
- 502：无 API Key 或 DeepSeek 调用失败（后端 Java 层负责降级）

## 环境变量

`DEEPSEEK_API_KEY`（必填）、`DEEPSEEK_MODEL`、`DEEPSEEK_API_URL`、`PORT`（默认 5001）、`HOST`、`FLASK_DEBUG`

## 启动

```bash
pip install -r requirements.txt
python app.py
```
