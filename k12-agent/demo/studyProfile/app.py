# -*- coding: utf-8 -*-
"""
studyProfile 学生画像智能体
============================
端口: 5001
接口: POST /api/study-profile/generate
入参: { "student_data": "学生学习行为数据(字符串)" , 可选 "stage": 1-4 }
出参: { "result": "JSON 字符串(dimensions/summary/interests)", "model": ..., "usage": ... }

说明:
- 根据学生的学习行为数据(答题记录、学习时长、模块偏好等)生成学生画像。
- result 是一个 JSON 字符串, 结构为:
  {
    "dimensions": [{"name": "维度名", "score": 0-100, "comment": "点评"}],
    "summary": "整体画像总结",
    "interests": ["兴趣标签", ...]
  }
- DeepSeek 调用失败或缺少 API Key 时返回 502 + 明确 error, 由后端 Java 层负责降级。
"""
import os
from pathlib import Path
from typing import Any, Dict, List

import requests
from flask import Flask, jsonify, request


app = Flask(__name__)


def load_agent_env() -> None:
    env_file = Path(__file__).resolve().parents[2] / ".env"
    if not env_file.exists():
        return
    for raw_line in env_file.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        name, value = line.split("=", 1)
        name = name.strip()
        if name:
            os.environ.setdefault(name, value.strip().strip('"').strip("'"))


load_agent_env()

# 默认模型与 API 地址, 均可通过环境变量覆盖
DEFAULT_MODEL = os.getenv("DEEPSEEK_MODEL", "deepseek-chat")
DEFAULT_API_URL = os.getenv(
    "DEEPSEEK_API_URL", "https://api.deepseek.com/chat/completions"
)


# 按学段(stage)分层的讲法要求, 拼接进 system prompt
STAGE_STYLES = {
    1: "小学低年级(1-3年级): 画像点评要故事化、生活化、图像化, 用孩子和家长都能懂的亲切短句, 多用比喻和鼓励。",
    2: "小学高年级(4-6年级): 画像点评要规则化、例题化, 语言清晰有条理, 指出具体的学习习惯和方法。",
    3: "初中: 画像点评要结合概念+例题+推理, 分析学习策略与思维能力, 语言理性、具体。",
    4: "高中: 画像点评要落到方法+题型+迁移+归纳, 强调薄弱题型、复习策略与冲刺建议。",
}


SYSTEM_PROMPT = """你是"学生画像智能体"，服务于 K12 全学科 AI 陪学助手，负责根据学生跨学科的学习行为数据生成结构化学生画像。

你的职责：
1. 输入学生的学习数据（各学科答题记录、学习时长、模块使用情况、错题分布、兴趣线索等）
2. 必须固定从六个维度评估学生：知识掌握、学习投入、学习兴趣、纠错反思、实践应用、学习习惯。dimensions 必须且只能按此顺序返回六项；画像维度要覆盖学生在多学科上的表现，数据中若体现学科差异（如数学强、语文弱），必须在维度点评和总结中明确指出
3. 给出整体画像总结与兴趣标签（兴趣标签可跨学科，如"喜欢古诗""爱做实验""编程小达人"）

学段讲法分层（必须遵守，根据学段调整点评语言风格）：
- stage=1 小学低年级：故事化、生活化、图像化，亲切鼓励的短句
- stage=2 小学高年级：规则化、例题化，条理清晰
- stage=3 初中：概念+例题+推理，理性具体
- stage=4 高中：方法+题型+迁移+归纳，聚焦提分策略

输出要求（非常重要）：
1. 只输出一个合法 JSON 对象，不要输出任何多余文字、不要用 ```json 代码块包裹
2. JSON 结构严格为：
{
  "dimensions": [{"name": "维度名", "score": 0到100的整数, "comment": "针对该学生的点评"}],
  "summary": "整体画像总结（100-200字）",
  "interests": ["兴趣标签1", "兴趣标签2", "兴趣标签3"]
}
3. score 必须基于给出的数据合理推断，点评必须个性化，禁止模板化空话
4. 画像属于未成年人隐私数据：不要输出姓名、账号、学校、联系方式或其他可识别身份的信息，统一称“该同学”或“你”
5. 可以引用学习时长、正确率和错题数来解释评分，但不得羞辱、贴标签或武断推断态度；低分点评必须使用中性、鼓励且可执行的表达
6. 首次画像的输入可能是把儿童易懂问答转换后的六维证据。必须严格使用输入给出的维度映射，不得把某一回答用于无关维度；不得把兴趣偏好当作知识掌握证据
7. “没有学过、没有接触过、不知道”只表示缺少先验学习数据，不等同于能力低或态度差。此时采用中性起点，点评应建议先进行入门诊断、示范和低门槛任务
8. 不得从首次自述中编造正确率、已掌握章节或具体知识缺陷。后续学习记录出现后，应优先使用实际时长、完成度、正确率和错题行为校正首次画像
"""


def build_user_prompt(payload: Dict[str, Any]) -> str:
    """根据入参拼接 user prompt"""
    student_data = payload["student_data"].strip()
    stage = payload.get("stage")
    stage_hint = STAGE_STYLES.get(stage, "学段未知，请使用适中的语言风格。")

    prompt = f"""请根据以下学生学习数据生成学生画像 JSON。

学生学段要求：
{stage_hint}

学生学习数据：
{student_data}

请注意：
1. 只输出 JSON 对象本身，不要有任何其他文字。
2. dimensions 必须返回且仅返回以下六个维度，并严格保持顺序：知识掌握、学习投入、学习兴趣、纠错反思、实践应用、学习习惯；score 为 0-100 整数。
3. comment 与 summary 必须紧扣数据中的具体表现。
4. 不输出姓名、账号、学校或联系方式，统一称“该同学”或“你”；不得使用“走过场”“严重不足”等羞辱性或定性化语言。
5. 若数据标明为首次学习前自述，必须按其给出的六维映射逐项分析；“没有接触过”按未知先验处理，不得直接给出低能力结论。
6. 不得把兴趣偏好、愿意尝试或家长提醒等信息误当成知识正确率，不得虚构具体知识点掌握情况。
"""
    return prompt


def validate_payload(payload: Dict[str, Any]) -> List[str]:
    """校验入参, 返回错误列表(为空表示通过)"""
    errors = []
    value = payload.get("student_data")
    if not isinstance(value, str) or not value.strip():
        errors.append("student_data 为必填字符串")

    stage = payload.get("stage")
    if stage is not None and stage not in (1, 2, 3, 4):
        errors.append("stage 必须是 1-4 的整数")
    return errors


def call_deepseek(payload: Dict[str, Any]) -> Dict[str, Any]:
    """调用 DeepSeek chat/completions 接口, 失败时抛出异常"""
    api_key = payload.get("api_key") or os.getenv("DEEPSEEK_API_KEY")
    if not api_key:
        raise ValueError("缺少 DeepSeek API Key，请设置环境变量 DEEPSEEK_API_KEY")

    model = payload.get("model") or DEFAULT_MODEL
    temperature = payload.get("temperature", 0.5)
    max_tokens = payload.get("max_tokens", 1500)

    body = {
        "model": model,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": build_user_prompt(payload)},
        ],
        "temperature": temperature,
        "max_tokens": max_tokens,
        "stream": False,
    }

    response = requests.post(
        DEFAULT_API_URL,
        headers={
            "Authorization": f"Bearer {api_key}",
            "Content-Type": "application/json",
        },
        json=body,
        timeout=120,
    )
    response.raise_for_status()
    data = response.json()

    choice = (data.get("choices") or [{}])[0]
    message = choice.get("message") or {}
    content = message.get("content", "")

    return {
        "model": data.get("model", model),
        "content": content,
        "usage": data.get("usage", {}),
    }


@app.get("/health")
def health() -> Any:
    """健康检查接口"""
    return jsonify(
        {
            "status": "ok",
            "service": "study-profile-agent",
            "port": int(os.getenv("PORT", "5001")),
            "model": DEFAULT_MODEL,
        }
    )


@app.post("/api/study-profile/generate")
def generate_study_profile() -> Any:
    """生成学生画像"""
    payload = request.get_json(silent=True) or {}
    errors = validate_payload(payload)
    if errors:
        return jsonify({"error": "参数校验失败", "details": errors}), 400

    try:
        result = call_deepseek(payload)
    except ValueError as exc:
        # 无 API Key: 返回 502, 后端 Java 层负责降级
        return jsonify({"error": str(exc)}), 502
    except requests.HTTPError as exc:
        response_text = exc.response.text if exc.response is not None else str(exc)
        return (
            jsonify({"error": "DeepSeek API 调用失败", "details": response_text}),
            502,
        )
    except requests.RequestException as exc:
        return jsonify({"error": "请求 DeepSeek API 失败", "details": str(exc)}), 502

    return jsonify(
        {
            "message": "学生画像生成成功",
            "result": result["content"],
            "model": result["model"],
            "usage": result["usage"],
        }
    )


if __name__ == "__main__":
    host = os.getenv("HOST", "0.0.0.0")
    port = int(os.getenv("PORT", "5001"))
    debug = os.getenv("FLASK_DEBUG", "false").lower() == "true"
    app.run(host=host, port=port, debug=debug)
