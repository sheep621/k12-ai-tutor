# resourceGenerator 资源生成智能体

- **端口**: 5003
- **接口**: `POST /api/resource-generator/generate`
- **健康检查**: `GET /health`

## 功能

服务于 K12 全学科 AI 陪学助手，按 `resource_type` 切换 prompt，为指定学科主题生成三种教学资源（内容限定在该学科该学段课标范围内，讲法按学科适配：语文重朗读/理解/表达、数学重例题/步骤/变式、英语重情境对话、理科重实验现象、文科重史料与联系生活、信息科技保持原编程/AI 内容）：

| resource_type | 产物 |
|---|---|
| `doc` | Markdown 讲义字符串 |
| `ppt` | 真实 `.pptx` 文件，接口返回 `ppt_file.file_name/file_path/slide_count` |
| `video` | JSON 字符串 `{"script":[{"scene","narration"}]}` |

## 入参

```json
{
  "topic": "分数的加减法（必填）",
  "stage": 2,
  "subject": "数学",
  "resource_type": "doc"
}
```

- `stage`: 必填 1-4，决定讲法分层（1故事化/2规则例题化/3概念例题推理/4方法题型迁移归纳）
- `subject`: 可选学科（中文，见契约 0.1 节），缺省 `信息科技`（兼容旧调用）
- `resource_type`: 必填 `doc` / `ppt` / `video`

## 出参

```json
{
  "message": "资源生成成功",
  "resource_type": "doc",
  "result": "PPTX 文件已生成",
  "ppt_file": {"file_name": "agent_ppt_xxx.pptx", "file_path": "...", "slide_count": 10},
  "model": "deepseek-chat",
  "usage": {}
}
```

## 错误

- 400：参数校验失败
- 502：无 API Key、DeepSeek 调用失败或 PPTX 文件写入失败；PPT 不会降级为 JSON。

## 环境变量

`DEEPSEEK_API_KEY`（必填）、`DEEPSEEK_MODEL`、`DEEPSEEK_API_URL`、`PPT_OUTPUT_DIR`（可选，默认项目 `data/resources`）、`PORT`（默认 5003）、`HOST`、`FLASK_DEBUG`

## 启动

```bash
pip install -r requirements.txt
python app.py
```
