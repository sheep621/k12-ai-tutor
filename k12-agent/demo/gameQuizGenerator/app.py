# -*- coding: utf-8 -*-
"""
gameQuizGenerator 游戏化出题智能体
====================================
端口: 5008
接口: POST /api/game-quiz/generate
入参: { "topic": "主题", "stage": 1-4, 可选 "count": 题目数量(默认 5, 1-20),
        可选 "subject": "学科(缺省 信息科技)" }
出参: { "title": "测验标题",
        "questions": [{"type", "question", "options", "answer", "explain", "points", "emoji"}] }
  - type ∈ choice(选择) / judge(判断) / fill(填空)

说明:
- 按 stage 调整难度与趣味性: 低学段更游戏化、题目更简单; 高学段更注重题型与迁移。
- 模型输出后做 JSON 解析(剥离 ```json 围栏); 解析失败时返回内置兜底题目(仍为 200)。
- 无 API Key 或 DeepSeek 调用失败时返回 502 + 明确 error, 由后端 Java 层负责降级。
"""
import json
import os
import re
from typing import Any, Dict, List

import requests
from flask import Flask, jsonify, request


app = Flask(__name__)


DEFAULT_MODEL = os.getenv("DEEPSEEK_MODEL", "deepseek-chat")
DEFAULT_API_URL = os.getenv(
    "DEEPSEEK_API_URL", "https://api.deepseek.com/chat/completions"
)


# 按学段(stage)分层: 难度 + 趣味性双维度要求
STAGE_STYLES = {
    1: "小学低年级(1-3年级): 题目故事化、生活化、图像化, 像闯关小游戏。难度最低, 题干超短、选项 2-3 个, 多用判断题和图景化选择题, 每题都带可爱的 emoji 和鼓励语气, 解析像小伙伴击掌庆祝。",
    2: "小学高年级(4-6年级): 只考生活中可观察、可判断的基础概念和简单应用。题干不超过45个汉字，选项2-3个且每项不超过18个汉字；不考年份、人名、法规名称或专业术语记忆，不出现训练集、过拟合、模型参数、神经网络、深度学习等初高中内容。至少80%的题为基础识别、场景判断或一步应用题。",
    3: "初中: 题目结合概念+例题+推理。中等难度, 包含需要一步推理的题目, 解析要讲'为什么'和'怎么想', 趣味性适度(情境化即可)。",
    4: "高中: 题目落到方法+题型+迁移+归纳。难度较高, 包含变式与跨情境迁移题, 解析归纳题型与通用方法, 风格精炼, 趣味性以巧妙设问为主。",
}


# subject 缺省学科(兼容旧调用)
DEFAULT_SUBJECT = "信息科技"

# 所有学科通用的"学科适配规则", 拼接进 system prompt
SUBJECT_ADAPT_RULE = """
学科适配规则（必须遵守）：
1. 题目内容必须严格限定在指定学科、指定学段的国家课程标准范围内，科学准确、答案无争议、不超纲、不编造事实
2. 不同学科出题侧重不同（与学段分层叠加使用，学段决定难度与趣味性，学科决定内容侧重）：
   - 语文：重朗读、文本理解与表达运用，可考字词句理解、课文内容与表达
   - 数学：重例题、解题步骤与变式训练，题目含计算/推理步骤，解析讲清每一步
   - 英语：重情境对话，题目放进真实对话/生活情境中考查语言运用
   - 物理/化学/生物/科学等理科：重实验与现象，从现象出发考查原理与规律
   - 历史/地理/道德与法治等文科：重史料/材料分析，并联系生活实际
   - 信息科技：保持原有编程与 AI 内容出题，重概念理解与动手实践
   - 其他学科（艺术/劳动/体育等）：结合学科特点，重常识、体验与实践方法
"""

SYSTEM_PROMPT = """你是"游戏化出题智能体"，服务于 K12 全学科 AI 陪学助手，负责为指定学科的知识主题生成游戏化测验题目。

出题规则（必须遵守）：
1. 题型 type 只能是：choice（单选）、judge（判断）、fill（填空），一套题中题型尽量多样
2. choice 题 options 给 2-4 个选项（按学段），answer 为正确选项的完整文本
3. judge 题 options 固定为 ["对", "错"]，answer 为 "对" 或 "错"
4. fill 题 options 为空数组 []，answer 为应填写的答案文本
5. 每题必须有 explain（解析）、points（该题积分，简单题 10 分、中等 15 分、难题 20 分）、emoji（一个贴合题目的表情符号）
6. 题目内容必须紧扣主题，答案必须正确无争议

学段难度与趣味性分层（必须遵守）：
- stage=1 小学低年级：故事化、生活化、图像化，最简单，超短题干，游戏闯关感最强
- 当 stage=1 时，题干、选项和解析只返回正常汉字，不得夹入括号拼音；页面会把拼音独立显示在汉字上方。每道题只考查当前章节知识点，题目是练习小游戏风格，不得生成其他资源类型。
- stage=2 小学高年级：只出生活化、直观、一步即可作答的基础题；禁止考年份、人名、法规名称和专业术语记忆；禁止训练集、测试集、过拟合、模型参数、神经网络、深度学习、算法偏见、可解释性等超龄内容；题干不超过45个汉字，choice 仅2-3个短选项
- stage=3 初中：概念+例题+推理，中等难度，解析讲"为什么/怎么想"
- stage=4 高中：方法+题型+迁移+归纳，较难，含变式迁移题
""" + SUBJECT_ADAPT_RULE + """
输出格式要求（非常重要）：
1. 只输出一个合法 JSON 对象，不要输出任何多余文字，不要用 ```json 代码块包裹
2. JSON 结构严格为：
{
  "title": "测验标题（有趣味性，如'XX大闯关'）",
  "questions": [
    {"type": "choice", "question": "题干", "options": ["A选项", "B选项"], "answer": "A选项", "explain": "解析", "points": 10, "emoji": "🎯"}
  ]
}
"""


def build_fallback_quiz(topic: str, count: int) -> Dict[str, Any]:
    """模型输出解析失败时的内置兜底题目"""
    base_questions = [
        {
            "type": "judge",
            "question": f"「{topic}」是我们这节课学习的主题，对吗？",
            "options": ["对", "错"],
            "answer": "对",
            "explain": f"没错！我们正在学习「{topic}」，继续加油！",
            "points": 10,
            "emoji": "🎯",
        },
        {
            "type": "choice",
            "question": f"学习「{topic}」时，下面哪种做法更好？",
            "options": ["遇到不懂就跳过", "先思考再提问", "只背答案"],
            "answer": "先思考再提问",
            "explain": "先自己思考，再带着问题去提问，学得最扎实。",
            "points": 10,
            "emoji": "💡",
        },
        {
            "type": "fill",
            "question": f"我们今天学习的主题是「____」。",
            "options": [],
            "answer": topic,
            "explain": f"答案就是「{topic}」，你记住了吗？",
            "points": 10,
            "emoji": "✏️",
        },
    ]
    questions = [base_questions[i % len(base_questions)] for i in range(max(1, min(count, 3)))]
    return {
        "title": f"{topic}大闯关",
        "questions": questions,
        "_degraded": True,
        "_fallback_reason": "模型返回的题目格式无效，已使用本地题库模板",
    }


def get_subject(payload: Dict[str, Any]) -> str:
    """读取可选 subject 入参, 缺省为 信息科技(兼容旧调用)"""
    subject = payload.get("subject")
    if isinstance(subject, str) and subject.strip():
        return subject.strip()
    return DEFAULT_SUBJECT


def build_user_prompt(payload: Dict[str, Any]) -> str:
    """根据入参拼接 user prompt"""
    topic = payload["topic"].strip()
    stage = payload["stage"]
    subject = get_subject(payload)
    count = payload.get("count") or 5
    stage_hint = STAGE_STYLES[stage]

    prompt = f"""请围绕以下学科主题出一套游戏化测验题 JSON。

学科：{subject}
主题：{topic}
学段：stage={stage}
题目数量：{count} 题
学段难度与趣味性要求：{stage_hint}

请严格按照 system 中的 JSON 结构输出，恰好 {count} 题，题目内容必须限定在「{subject}」学科该学段课标范围内且科学准确，出题侧重遵循学科适配规则，只输出 JSON 本身。
"""
    return prompt


def validate_payload(payload: Dict[str, Any]) -> List[str]:
    """校验入参, 返回错误列表(为空表示通过)"""
    errors = []
    topic = payload.get("topic")
    if not isinstance(topic, str) or not topic.strip():
        errors.append("topic 为必填字符串")

    stage = payload.get("stage")
    if stage not in (1, 2, 3, 4):
        errors.append("stage 必须是 1-4 的整数")

    count = payload.get("count")
    if count is not None and (not isinstance(count, int) or count < 1 or count > 20):
        errors.append("count 必须是 1-20 的整数")

    subject = payload.get("subject")
    if subject is not None and not isinstance(subject, str):
        errors.append("subject 必须是字符串(可选, 缺省 信息科技)")
    return errors


def call_deepseek(payload: Dict[str, Any]) -> Dict[str, Any]:
    """调用 DeepSeek chat/completions 接口, 失败时抛出异常"""
    api_key = payload.get("api_key") or os.getenv("DEEPSEEK_API_KEY")
    if not api_key:
        raise ValueError("缺少 DeepSeek API Key，请设置环境变量 DEEPSEEK_API_KEY")

    model = payload.get("model") or DEFAULT_MODEL
    temperature = payload.get("temperature", 0.8)
    max_tokens = payload.get("max_tokens", 2500)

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


def strip_code_fence(text: str) -> str:
    """剥离模型偶尔输出的 ```json 围栏"""
    stripped = text.strip()
    if stripped.startswith("```"):
        lines = stripped.splitlines()
        lines = lines[1:]
        if lines and lines[-1].strip().startswith("```"):
            lines = lines[:-1]
        stripped = "\n".join(lines).strip()
    return stripped


def parse_quiz(content: str, topic: str, count: int) -> Dict[str, Any]:
    """
    解析模型输出为测验 JSON, 并规范化每题字段。
    解析失败时返回内置兜底题目。
    """
    try:
        parsed = json.loads(strip_code_fence(content))
        if not isinstance(parsed, dict):
            raise ValueError("not a dict")

        title = parsed.get("title")
        questions_raw = parsed.get("questions")
        if not isinstance(title, str) or not title.strip():
            raise ValueError("title missing")
        if not isinstance(questions_raw, list) or not questions_raw:
            raise ValueError("questions missing")

        questions = []
        for i, q in enumerate(questions_raw):
            if not isinstance(q, dict):
                raise ValueError(f"questions[{i}] not a dict")
            q_type = q.get("type")
            if q_type not in ("choice", "judge", "fill"):
                raise ValueError(f"questions[{i}].type invalid")
            question_text = q.get("question")
            if not isinstance(question_text, str) or not question_text.strip():
                raise ValueError(f"questions[{i}].question missing")

            options = q.get("options")
            if not isinstance(options, list):
                options = []
            options = [str(o) for o in options]
            # 判断题选项固定为 对/错
            if q_type == "judge":
                options = ["对", "错"]
            # 填空题不需要选项
            if q_type == "fill":
                options = []

            points = q.get("points")
            if not isinstance(points, int) or points <= 0:
                points = 10

            questions.append(
                {
                    "type": q_type,
                    "question": question_text.strip(),
                    "options": options,
                    "answer": str(q.get("answer", "")),
                    "explain": str(q.get("explain", "")),
                    "points": points,
                    "emoji": str(q.get("emoji", "⭐")),
                }
            )

        return {"title": title.strip(), "questions": questions, "_degraded": False}
    except (json.JSONDecodeError, ValueError, TypeError):
        # 解析失败: 返回内置兜底题目
        return build_fallback_quiz(topic, count)


STAGE2_FORBIDDEN_TERMS = (
    "训练集", "测试集", "过拟合", "模型参数", "神经网络", "深度学习", "反向传播",
    "算法偏见", "可解释性", "置信度", "特征工程", "欧盟", "法案", "年提出", "正式提出",
)


def validate_stage_difficulty(quiz: Dict[str, Any], stage: int) -> List[str]:
    """Reject clearly over-age stage-2 output so it cannot be published as-is."""
    if stage != 2:
        return []
    errors: List[str] = []
    for index, question in enumerate(quiz.get("questions") or []):
        text = " ".join([
            str(question.get("question") or ""),
            *(str(option) for option in question.get("options") or []),
        ])
        matched = [term for term in STAGE2_FORBIDDEN_TERMS if term in text]
        if matched:
            errors.append(f"第{index + 1}题包含超龄内容：{'、'.join(matched)}")
        if re.search(r"(?:19|20)\d{2}年|哪一年|由谁提出|谁提出", text):
            errors.append(f"第{index + 1}题包含年份或人物记忆要求")
        if len(str(question.get("question") or "")) > 55:
            errors.append(f"第{index + 1}题题干过长")
        if question.get("type") == "choice" and len(question.get("options") or []) > 3:
            errors.append(f"第{index + 1}题选项过多")
    return errors


@app.get("/health")
def health() -> Any:
    """健康检查接口"""
    return jsonify(
        {
            "status": "ok",
            "service": "game-quiz-generator-agent",
            "port": int(os.getenv("PORT", "5008")),
            "model": DEFAULT_MODEL,
            "question_types": ["choice", "judge", "fill"],
        }
    )


@app.post("/api/game-quiz/generate")
def generate_quiz() -> Any:
    """游戏化出题: 输出 {title,questions:[{type,question,options,answer,explain,points,emoji}]}"""
    payload = request.get_json(silent=True) or {}
    errors = validate_payload(payload)
    if errors:
        return jsonify({"error": "参数校验失败", "details": errors}), 400

    topic = payload["topic"].strip()
    count = payload.get("count") or 5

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

    quiz = parse_quiz(result["content"], topic, count)
    difficulty_errors = validate_stage_difficulty(quiz, int(payload["stage"]))
    if difficulty_errors:
        retry_payload = dict(payload)
        retry_payload["temperature"] = 0.35
        try:
            result = call_deepseek(retry_payload)
            quiz = parse_quiz(result["content"], topic, count)
            difficulty_errors = validate_stage_difficulty(quiz, int(payload["stage"]))
        except (ValueError, requests.RequestException) as exc:
            difficulty_errors.append(f"难度纠正请求失败：{exc}")
    if difficulty_errors:
        return jsonify({
            "error": "生成题目不符合当前学段难度",
            "details": difficulty_errors,
        }), 502

    return jsonify(
        {
            "title": quiz["title"],
            "questions": quiz["questions"],
            "model": result["model"],
            "usage": result["usage"],
            "degraded": bool(quiz.get("_degraded", False)),
            "fallback_reason": str(quiz.get("_fallback_reason", "")),
        }
    )


if __name__ == "__main__":
    host = os.getenv("HOST", "0.0.0.0")
    port = int(os.getenv("PORT", "5008"))
    debug = os.getenv("FLASK_DEBUG", "false").lower() == "true"
    app.run(host=host, port=port, debug=debug)
