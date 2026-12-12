# voiceCleaner 低龄语音清洗智能体

- **端口**: 5009
- **接口**: `POST /api/voice-clean/clean`
- **健康检查**: `GET /health`

## 功能

清洗孩子语音识别产生的口语化文本，并做意图识别与要素抽取：

1. **本地规则清洗**（无论如何都执行）：去口语填充词（"嗯""那个"等）、压缩重复字词、合并断句
2. **大模型意图识别**：在规则清洗结果上进一步润色，抽取 subject/grade/knowledge_point/question_type/emotion/needs，并生成给下游辅导智能体的 `prompt_hint`。`intent.subject` 从全学科清单（契约 0.1 节，按学段区分：小学 语文/数学/英语/科学/信息科技/道德与法治/艺术/劳动/体育；初中 语文/数学/英语/物理/化学/生物/历史/地理/道德与法治/信息科技；高中 语文/数学/英语/物理/化学/生物/信息科技/跨学科探究/学习方法）中选择，无法判断时给 `未知`
3. **纯规则降级**：无 API Key、调用失败或 JSON 解析失败时，`clean_text`=规则清洗结果，`intent` 给默认值（`subject` 缺省 `未知`），`degraded=true`，**仍返回 200**（本智能体是 9 个中唯一本地降级返回 200 的）

## 入参

```json
{
  "raw_text": "嗯嗯那个那个老师我我想问问为什么为什么天是蓝色的（必填）",
  "stage": 1
}
```

## 出参

```json
{
  "clean_text": "老师我想问为什么天是蓝色的",
  "intent": {
    "subject": "科学",
    "grade": "小学低年级",
    "knowledge_point": "光的散射",
    "question_type": "讲解",
    "emotion": "好奇",
    "needs": ["讲解", "举例子"]
  },
  "prompt_hint": "用故事化生活化的短句给低龄孩子讲光的散射",
  "degraded": false
}
```

## 错误

- 400：参数校验失败
- 其余情况均 200（降级时 `degraded=true`）

## 环境变量

`DEEPSEEK_API_KEY`（可选，无则纯规则降级）、`DEEPSEEK_MODEL`、`DEEPSEEK_API_URL`、`PORT`（默认 5009）、`HOST`、`FLASK_DEBUG`

## 启动

```bash
pip install -r requirements.txt
python app.py
```
