# -*- coding: utf-8 -*-
"""
voiceCleaner 低龄语音清洗智能体
================================
端口: 5009
接口: POST /api/voice-clean/clean
入参: { "raw_text": "语音识别原始文本", "stage": 1-4 }
出参: { "clean_text": "清洗后的文本",
        "intent": { "subject", "grade", "knowledge_point", "question_type", "emotion", "needs": [..] },
        "prompt_hint": "给下游辅导智能体的提示词提示",
        "degraded": true/false (是否走了纯规则降级) }

处理流程:
1. 先本地规则清洗: 去掉"嗯""那个"等口语填充词、去重复词、合并断句。
2. 再调用大模型做意图识别 + 要素抽取(学科/年级/知识点/问题类型/情绪/需求)。
3. 无 API Key 或调用失败时【纯规则降级, 仍返回 200】:
   clean_text = 规则清洗结果, intent 给默认值, degraded=true。
   (本服务是全部智能体中唯一本地降级返回 200 的。)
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


# ---------- 本地规则清洗 ----------

# 口语填充词(按长度降序排列, 避免"那个"被"那"截断之类的问题)
FILLER_WORDS = [
    "嗯嗯嗯", "嗯嗯", "嗯",
    "呃呃", "呃",
    "啊啊", "唉",
    "那个那个", "那个",
    "这个这个",
    "就是说", "就是那种",
    "然后然后",
    "反正就是",
    "怎么说呢",
    "你知道吧", "你知道吗",
]

# 按学段(stage)分层的默认语言理解提示(用于 prompt_hint 与大模型抽取)
STAGE_STYLES = {
    1: "小学低年级(1-3年级): 孩子表达零碎、口语多, 回答时要故事化、生活化、图像化, 用亲切短句。",
    2: "小学高年级(4-6年级): 表达渐有条理, 回答时要规则化、例题化。",
    3: "初中: 表达较完整, 回答时要概念+例题+推理, 分步引导。",
    4: "高中: 表达成熟, 回答时要方法+题型+迁移+归纳。",
}


def rule_clean(raw_text: str) -> str:
    """
    本地规则清洗:
    1. 去掉口语填充词("嗯""那个"等)
    2. 合并连续重复的字/词(如"我我我想问" → "我想问")
    3. 合并断句: 把零散的逗号/空格断句规整
    """
    text = raw_text.strip()

    # 1) 去掉口语填充词
    for w in FILLER_WORDS:
        text = text.replace(w, "")

    # 2) 合并连续重复的单字(汉字重复 2 次以上压缩为 1 次, 如 "我我我" → "我")
    text = re.sub(r"([一-龥])\1{1,}", r"\1", text)
    # 合并连续重复的双字词(如 "为什么为什么" → "为什么")
    text = re.sub(r"([一-龥]{2,4})\1{1,}", r"\1", text)

    # 3) 合并断句: 多个连续标点/空格压缩
    text = re.sub(r"[，,]{2,}", "，", text)
    text = re.sub(r"[。.]{2,}", "。", text)
    text = re.sub(r"\s+", "", text)
    # 去掉开头结尾多余标点
    text = text.strip("，,、 ")

    # 清洗后为空则退回原文本(避免全被删光)
    return text if text else raw_text.strip()


# 全学科候选清单(与接口契约 0.1 节学科编码一致, 按学段区分)
SUBJECT_CANDIDATES = {
    1: ["语文", "数学", "英语", "科学", "信息科技", "道德与法治", "艺术", "劳动", "体育"],
    2: ["语文", "数学", "英语", "科学", "信息科技", "道德与法治", "艺术", "劳动", "体育"],
    3: ["语文", "数学", "英语", "物理", "化学", "生物", "历史", "地理", "道德与法治", "信息科技"],
    4: ["语文", "数学", "英语", "物理", "化学", "生物", "信息科技", "跨学科探究", "学习方法"],
}


def default_intent(stage: int, scene: str = "chat") -> Dict[str, Any]:
    """纯规则降级时的默认 intent(本地规则无法可靠判断学科, subject 缺省"未知")"""
    grade_map = {1: "小学低年级", 2: "小学高年级", 3: "初中", 4: "高中"}
    return {
        "subject": "未知",
        "grade": grade_map.get(stage, "未知"),
        "knowledge_point": "",
        "question_type": "画像回答" if scene == "profile_onboarding" else "提问",
        "emotion": "平静",
        "needs": ["讲解"],
    }


# ---------- 大模型意图识别 ----------

SYSTEM_PROMPT = """你是"低龄语音语义清洗智能体"，服务于 K12 全学科 AI 陪学助手。孩子通过语音提问，语音识别的文本往往口语化、零碎、有重复。你的任务：
1. 在已做基础规则清洗的文本上，进一步整理成一句通顺、完整、保留原意的书面化提问（clean_text）
2. 识别意图并抽取要素（intent）：
   - subject: 学科，必须从以下全学科清单中选择最贴切的一项（各学段候选见 user 消息；无法判断时给"未知"）：
     小学(1/2)：语文/数学/英语/科学/信息科技/道德与法治/艺术/劳动/体育
     初中(3)：语文/数学/英语/物理/化学/生物/历史/地理/道德与法治/信息科技
     高中(4)：语文/数学/英语/物理/化学/生物/信息科技/跨学科探究/学习方法
   - grade: 年级或学段描述
   - knowledge_point: 涉及的知识点（无法判断则给空字符串）
   - question_type: 问题类型（讲解/解题/检查作业/闲聊/求鼓励/复习 等）
   - emotion: 孩子情绪（开心/着急/沮丧/好奇/平静 等）
   - needs: 需求列表（如 ["讲解","举例子","出题练习"]）
3. 生成 prompt_hint：一句给下游辅导智能体的提示，说明该怎么回答这个孩子（结合学段讲法：1故事化生活化图像化/2规则化例题化/3概念+例题+推理/4方法+题型+迁移+归纳）

输出格式要求（非常重要）：
1. 只输出一个合法 JSON 对象，不要输出任何多余文字，不要用 ```json 代码块包裹
2. JSON 结构严格为：
{
  "clean_text": "清洗后的提问",
  "intent": {
    "subject": "...", "grade": "...", "knowledge_point": "...",
    "question_type": "...", "emotion": "...", "needs": ["..."]
  },
  "prompt_hint": "给下游智能体的一句提示"
}
"""


def build_user_prompt(
    raw_text: str, rule_cleaned: str, stage: int, payload: Dict[str, Any]
) -> str:
    """根据入参拼接 user prompt"""
    stage_hint = STAGE_STYLES.get(stage, "学段未知。")
    subject_candidates = "、".join(SUBJECT_CANDIDATES.get(stage, SUBJECT_CANDIDATES[1]))
    scene = str(payload.get("scene", "chat")).strip() or "chat"
    question = str(payload.get("question", "")).strip()
    scene_instruction = ""
    if scene == "profile_onboarding":
        scene_instruction = f"""
当前场景：首次学习画像问答
当前问题：{question or '未提供'}
请把 clean_text 整理为孩子对该问题的简洁陈述性回答，不要改写成提问，
不要补充孩子没有表达的信息，也不要改变学习偏好、基础或时间等关键事实。
intent.question_type 固定为“画像回答”，needs 填写从回答中能直接判断出的学习偏好。
"""
    prompt = f"""请对以下孩子的语音识别文本做语义清洗和意图识别。

学段：stage={stage}（{stage_hint}）
该学段候选学科（subject 必须从中选择，无法判断时给"未知"）：{subject_candidates}
{scene_instruction}

语音识别原始文本：
{raw_text}

规则清洗后的文本（供参考，你可以在此基础上进一步润色）：
{rule_cleaned}

请严格按照 system 中的 JSON 结构输出，只输出 JSON 本身。
"""
    return prompt


def validate_payload(payload: Dict[str, Any]) -> List[str]:
    """校验入参, 返回错误列表(为空表示通过)"""
    errors = []
    raw_text = payload.get("raw_text")
    if not isinstance(raw_text, str) or not raw_text.strip():
        errors.append("raw_text 为必填字符串")

    stage = payload.get("stage")
    if stage not in (1, 2, 3, 4):
        errors.append("stage 必须是 1-4 的整数")
    return errors


def call_deepseek(raw_text: str, rule_cleaned: str, stage: int, payload: Dict[str, Any]) -> str:
    """调用 DeepSeek 做意图识别, 返回模型输出文本; 失败时抛出异常"""
    api_key = payload.get("api_key") or os.getenv("DEEPSEEK_API_KEY")
    if not api_key:
        raise ValueError("缺少 DeepSeek API Key")

    model = payload.get("model") or DEFAULT_MODEL

    body = {
        "model": model,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": build_user_prompt(raw_text, rule_cleaned, stage, payload)},
        ],
        "temperature": 0.3,
        "max_tokens": 800,
        "stream": False,
    }

    response = requests.post(
        DEFAULT_API_URL,
        headers={
            "Authorization": f"Bearer {api_key}",
            "Content-Type": "application/json",
        },
        json=body,
        timeout=60,
    )
    response.raise_for_status()
    data = response.json()

    choice = (data.get("choices") or [{}])[0]
    message = choice.get("message") or {}
    return message.get("content", "")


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


def parse_llm_result(content: str, rule_cleaned: str, stage: int) -> Dict[str, Any]:
    """
    解析大模型输出的 JSON。解析失败时抛出异常, 由上层走纯规则降级。
    """
    parsed = json.loads(strip_code_fence(content))
    if not isinstance(parsed, dict):
        raise ValueError("not a dict")

    clean_text = parsed.get("clean_text")
    if not isinstance(clean_text, str) or not clean_text.strip():
        clean_text = rule_cleaned

    intent_raw = parsed.get("intent")
    intent = default_intent(stage)
    if isinstance(intent_raw, dict):
        for key in ("subject", "grade", "knowledge_point", "question_type", "emotion"):
            value = intent_raw.get(key)
            if isinstance(value, str) and value.strip():
                intent[key] = value.strip()
        needs = intent_raw.get("needs")
        if isinstance(needs, list):
            needs = [n for n in needs if isinstance(n, str) and n.strip()]
            if needs:
                intent["needs"] = needs

    prompt_hint = parsed.get("prompt_hint")
    if not isinstance(prompt_hint, str) or not prompt_hint.strip():
        prompt_hint = STAGE_STYLES.get(stage, "")

    return {
        "clean_text": clean_text.strip(),
        "intent": intent,
        "prompt_hint": prompt_hint.strip(),
    }


@app.get("/health")
def health() -> Any:
    """健康检查接口"""
    return jsonify(
        {
            "status": "ok",
            "service": "voice-cleaner-agent",
            "port": int(os.getenv("PORT", "5009")),
            "model": DEFAULT_MODEL,
            "fallback": "rule-based",
        }
    )


@app.post("/api/voice-clean/clean")
def voice_clean() -> Any:
    """
    低龄语音清洗:
    - 先本地规则清洗, 再调大模型意图识别
    - 无 Key / 调用失败 / 解析失败时纯规则降级(仍返回 200, degraded=true)
    """
    payload = request.get_json(silent=True) or {}
    errors = validate_payload(payload)
    if errors:
        return jsonify({"error": "参数校验失败", "details": errors}), 400

    raw_text = payload["raw_text"]
    stage = payload["stage"]

    # 第一步: 本地规则清洗(无论如何都会执行)
    rule_cleaned = rule_clean(raw_text)

    # 第二步: 尝试调用大模型做意图识别 + 要素抽取
    try:
        content = call_deepseek(raw_text, rule_cleaned, stage, payload)
        result = parse_llm_result(content, rule_cleaned, stage)
        return jsonify(
            {
                "clean_text": result["clean_text"],
                "intent": result["intent"],
                "prompt_hint": result["prompt_hint"],
                "degraded": False,
                "model": payload.get("model") or DEFAULT_MODEL,
            }
        )
    except (ValueError, TypeError, KeyError,
            json.JSONDecodeError, requests.RequestException):
        # 纯规则降级: 无 Key / 网络失败 / HTTP 错误 / JSON 解析失败, 均返回 200
        scene = str(payload.get("scene", "chat")).strip() or "chat"
        return jsonify(
            {
                "clean_text": rule_cleaned,
                "intent": default_intent(stage, scene),
                "prompt_hint": "保留孩子对画像问题的原意，整理为简洁陈述。" if scene == "profile_onboarding" else STAGE_STYLES.get(stage, ""),
                "degraded": True,
                "model": "local-rule-based-fallback",
                "fallback_reason": "语音清洗模型不可用或返回格式无效，已使用本地规则清洗",
            }
        )


if __name__ == "__main__":
    host = os.getenv("HOST", "0.0.0.0")
    port = int(os.getenv("PORT", "5009"))
    debug = os.getenv("FLASK_DEBUG", "false").lower() == "true"
    app.run(host=host, port=port, debug=debug)
