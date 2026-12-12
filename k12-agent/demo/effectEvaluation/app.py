# -*- coding: utf-8 -*-
"""
effectEvaluation 学习效果评估智能体
====================================
端口: 5005
接口: POST /api/effect-evaluation/generate
入参: { "study_data": "学习数据(字符串)", 可选 "stage": 1-4 }
出参: { "result": "Markdown 评估报告", "model": ..., "usage": ... }

说明:
- 根据学习时长、测验成绩、错题分布等数据, 生成学习效果评估报告(Markdown)。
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


DEFAULT_MODEL = os.getenv("DEEPSEEK_MODEL", "deepseek-chat")
DEFAULT_API_URL = os.getenv(
    "DEEPSEEK_API_URL", "https://api.deepseek.com/chat/completions"
)


# 按学段(stage)分层的讲法要求
STAGE_STYLES = {
    1: "小学低年级(1-3年级): 报告要故事化、生活化、图像化, 用亲切鼓励的短句, 多用表情符号, 让孩子和家长看得开心。",
    2: "小学高年级(4-6年级): 报告要规则化、例题化, 结论有条理, 建议落到具体可执行的学习步骤。",
    3: "初中: 报告要结合概念+例题+推理, 分析知识掌握与思维过程, 语言理性具体。",
    4: "高中: 报告要落到方法+题型+迁移+归纳, 突出薄弱题型、错因归类、复习优先级和提分策略。",
}


SYSTEM_PROMPT = """你是"学习效果评估智能体"，服务于 K12 全学科 AI 陪学助手，负责根据学生跨学科的学习数据生成学习效果评估报告。

你的职责：
1. 输入学生的学习数据（各学科学习时长、每日分布、模块使用、测验成绩、正确率、错题分布、积分等级等）
2. 综合分析学习投入、各学科知识掌握、进步趋势和存在的问题；数据中若体现学科差异，必须分学科评估掌握情况并明确指出强弱科
3. 给出有针对性、可执行的改进建议，建议要覆盖多学科表现（如弱科补差、强科拓展的时间分配）

学段讲法分层（必须遵守，决定报告语言风格）：
- stage=1 小学低年级：故事化、生活化、图像化，亲切鼓励短句
- stage=2 小学高年级：规则化、例题化，建议具体可执行
- stage=3 初中：概念+例题+推理，理性分析思维过程
- stage=4 高中：方法+题型+迁移+归纳，聚焦错因与提分策略

输出要求：
1. 直接输出 Markdown 报告正文，不要输出任何解释性文字，不要用 ``` 代码块包裹整篇报告
2. 报告结构建议（Markdown 标题）：
## 学习投入分析
## 知识掌握情况
## 进步与亮点
## 存在的问题
## 改进建议（3-5 条，具体可执行）
## 一句话总评
3. 所有结论必须基于给出的数据，禁止编造数据；数据不足处如实说明
4. 篇幅 400-800 字，语言风格必须符合指定学段
"""


def build_user_prompt(payload: Dict[str, Any]) -> str:
    """根据入参拼接 user prompt"""
    study_data = payload["study_data"].strip()
    stage = payload.get("stage")
    stage_hint = STAGE_STYLES.get(stage, "学段未知，请使用适中的语言风格。")

    prompt = f"""请根据以下学习数据生成学习效果评估报告（Markdown）。

学段要求：
{stage_hint}

学生学习数据：
{study_data}

请注意：
1. 直接输出 Markdown 报告，不要有其他文字。
2. 结论必须紧扣数据，建议必须具体可执行。
"""
    return prompt


def validate_payload(payload: Dict[str, Any]) -> List[str]:
    """校验入参, 返回错误列表(为空表示通过)"""
    errors = []
    value = payload.get("study_data")
    if not isinstance(value, str) or not value.strip():
        errors.append("study_data 为必填字符串")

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
    max_tokens = payload.get("max_tokens", 1800)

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
            "service": "effect-evaluation-agent",
            "port": int(os.getenv("PORT", "5005")),
            "model": DEFAULT_MODEL,
        }
    )


@app.post("/api/effect-evaluation/generate")
def generate_evaluation() -> Any:
    """生成学习效果评估报告"""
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
            "message": "学习效果评估报告生成成功",
            "result": result["content"],
            "model": result["model"],
            "usage": result["usage"],
        }
    )


if __name__ == "__main__":
    host = os.getenv("HOST", "0.0.0.0")
    port = int(os.getenv("PORT", "5005"))
    debug = os.getenv("FLASK_DEBUG", "false").lower() == "true"
    app.run(host=host, port=port, debug=debug)
