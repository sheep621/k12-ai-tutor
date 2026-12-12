# 动态知识库检索 Flask 服务

这是一个可持续复用的知识库检索服务，支持：

1. 上传课程资料并构建向量知识库，返回 `kb_id`
2. 使用 `kb_id + question` 多次检索知识库
3. 调用“知识检索智能体”接口，输出更适合学生阅读和下游智能体衔接的结果
4. 启动时自动构建版本化的 K12 内置课程库；当前版本为 `k12_ai_general_education_v11`，每个片段保存年级、课程标题、课程标准来源、章节、链接和审校日期

## 1. 环境准备

建议使用 Python 3.10 或以上版本。

```bash
python -m venv venv
```

Windows:

```bash
venv\Scripts\activate
```

Linux / macOS:

```bash
source venv/bin/activate
```

安装依赖：

```bash
pip install -r requirements.txt
```

默认使用无需下载模型的持久化关键词检索，可直接启动。如需启用向量语义检索，额外安装：

```bash
pip install -r requirements-semantic.txt
```

## 2. 启动服务

```bash
python app.py
```

默认服务地址：

```text
http://127.0.0.1:5000
```

## 内置通识课程库与引用

`POST /kb/curriculum/query` 按 `stage + grade + subject + textbook + chapter` 和问题检索内置课程库，返回 `evidence`（年级、标题、来源、章节、原文片段、相关度）及可直接传给答疑智能体的只读 `answer_context`。其中 `grade` 可选；辅导智能体会根据注册信息自动传入。该接口拒绝提示注入、索取系统规则或密钥的查询。

课程库会合并 `k12_ai_curriculum_sources.json` 与 `curriculum_sources/*.json`。其中
`record_type: textbook_profile` 是版本配置，不直接作为课程片段索引；服务会将它展开为
`人教版/浙教版/苏科版人工智能通识 + 年级 + 上册` 的精确教材范围。`ai_general_education_dialogue_v1.json`
提供 12 个年级的适龄解释、常见误解、实践提示和安全边界。更新内容时应同步更新来源与
`reviewed_at`，并升级 `CURRICULUM_KB_ID` 触发完整重建。

首次启动或首次上传知识库时，会自动下载 embedding 模型：

```text
BAAI/bge-small-zh-v1.5
```

如果机器不能联网，请提前下载模型，或把 `EMBEDDING_MODEL` 改为本地路径。

## 3. 可选环境变量

```bash
# 修改向量库目录
export VECTOR_DB_DIR=./vector_db

# 修改上传目录
export UPLOAD_DIR=./uploads

# 修改 embedding 模型
export EMBEDDING_MODEL=BAAI/bge-small-zh-v1.5

# 启用接口鉴权；为空则不启用
export API_KEY=your-secret-key

# 启用 DeepSeek，用于“知识检索智能体”接口生成更自然的解释
export DEEPSEEK_API_KEY=your-deepseek-api-key
export DEEPSEEK_BASE_URL=https://api.deepseek.com
export DEEPSEEK_MODEL=deepseek-chat
```

Windows PowerShell：

```powershell
$env:API_KEY="your-secret-key"
$env:DEEPSEEK_API_KEY="your-deepseek-api-key"
$env:DEEPSEEK_MODEL="deepseek-chat"
```

如果启用了 `API_KEY`，请求头需要携带：

```text
X-API-Key: your-secret-key
```

## 4. 健康检查

```bash
curl http://127.0.0.1:5000/health
```

## 5. 上传知识库

支持文件类型：

```text
txt / md / pdf / docx / pptx / mp4 / webm / mov / m4v / avi / mkv

PPTX 会提取每页文字；视频会索引文件名、媒体元数据以及同名的 `.srt`、`.vtt`、`.txt` 或 `.md` 字幕文件。
```

```bash
curl -X POST http://127.0.0.1:5000/kb/upload \
  -F "file=@./test.pdf" \
  -F "kb_id=my_test_kb" \
  -F "chunk_size=600" \
  -F "overlap=100"
```

覆盖同名知识库：

```bash
curl -X POST http://127.0.0.1:5000/kb/upload \
  -F "file=@./test.pdf" \
  -F "kb_id=my_test_kb" \
  -F "overwrite=true"
```

## 6. 基础检索接口

```bash
curl -X POST http://127.0.0.1:5000/kb/query \
  -H "Content-Type: application/json" \
  -d '{
    "kb_id": "my_test_kb",
    "question": "这份文档主要讲了什么？",
    "top_k": 5
  }'
```

这个接口返回原始检索结果，适合做程序级联或调试召回质量。

## 7. 知识检索智能体接口

这是结合 `Coze智能体提示词清单.md` 中“知识检索智能体”要求新增的增强接口。它会：

1. 检索知识库中的相关内容
2. 提炼“检索到的核心内容”
3. 输出“适合学生当前水平的解释”
4. 判断“知识库依据是否充足”
5. 给出“建议交给哪个生成智能体继续处理”

```bash
curl -X POST http://127.0.0.1:5000/agent/knowledge/query \
  -H "Content-Type: application/json" \
  -d '{
    "kb_id": "my_test_kb",
    "question": "请解释知识检索智能体的职责",
    "course_name": "智能体系统设计",
    "preferred_explanation": "适合基础一般的本科生",
    "student_profile": {
      "major": "计算机",
      "level": "本科",
      "foundation": "基础一般"
    },
    "top_k": 5,
    "use_llm": true
  }'
```

返回结果里重点看：

- `agent_result.retrieved_core_content`
- `agent_result.student_friendly_explanation`
- `agent_result.evidence_sufficiency`
- `agent_result.suggested_next_agent`

说明：

- 如果配置了 `DEEPSEEK_API_KEY`，会优先使用 DeepSeek 生成更自然的解释
- 如果没配置，接口仍然可用，会自动退化为“基于检索结果拼装的结构化说明”
- 建议把 DeepSeek Key 放在环境变量里，不要直接写进代码

## 8. 查看知识库列表

```bash
curl http://127.0.0.1:5000/kb/list
```

## 9. 删除知识库

```bash
curl -X POST http://127.0.0.1:5000/kb/delete \
  -H "Content-Type: application/json" \
  -d '{
    "kb_id": "my_test_kb"
  }'
```

## 10. Python 调用示例

参考 [client_example.py](/e:/2026/anzhongyi/软件杯/demo/knowledgeSearch/client_example.py)。

## 11. 后续可继续增强

1. 增加 `user_id`，支持多用户知识库隔离
2. 增加 reranker，提高检索精度
3. 增加总控编排智能体，把知识检索、答疑、题目生成串起来
4. 增加学习画像存储能力
5. 增加异步任务队列，处理大文件上传和索引构建
