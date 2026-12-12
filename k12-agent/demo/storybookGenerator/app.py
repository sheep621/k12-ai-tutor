# -*- coding: utf-8 -*-
"""Generate illustrated, laid-out K12 storybooks for the tutor application."""
import copy
import json
import os
import re
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path
from typing import Any, Dict, List, Optional

import requests
from flask import Flask, jsonify, request


app = Flask(__name__)


def load_agent_env() -> None:
    """Allow this single Flask service to be started without the batch launcher."""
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
DEFAULT_API_URL = os.getenv("DEEPSEEK_API_URL", "https://api.deepseek.com/chat/completions")
DEFAULT_SUBJECT = "信息科技"
DOUBAO_SEEDREAM_API_URL = os.getenv(
    "DOUBAO_SEEDREAM_API_URL", "https://ark.cn-beijing.volces.com/api/v3/images/generations"
)
# This is the public model id. A console-created Ark endpoint id can override it in .env.
DOUBAO_SEEDREAM_MODEL = os.getenv("DOUBAO_SEEDREAM_MODEL", "doubao-seedream-4-5-251128")
# Seedream 4.5 requires at least 3,686,400 pixels. 2560x1440 is a 16:9
# canvas that meets this threshold and fits the reader's landscape spread.
DOUBAO_SEEDREAM_SIZE = os.getenv("DOUBAO_SEEDREAM_SIZE", "2560x1440")
DOUBAO_SEEDREAM_TIMEOUT_SECONDS = int(os.getenv("DOUBAO_SEEDREAM_TIMEOUT_SECONDS", "120"))
# A published storybook must be fully illustrated. Eight covers the complete
# supported 6-8 page range instead of leaving layout placeholders.
MAX_ILLUSTRATIONS = 8

SOFT_PALETTE = [
    "#FFF3E0", "#E3F2FD", "#E8F5E9", "#FCE4EC",
    "#FFF9C4", "#F3E5F5", "#E0F7FA", "#FBE9E7",
]
LAYOUTS = [
    {"template": "fullBleed", "textPosition": "bottom", "textAlign": "center", "textPanel": "paper"},
    {"template": "split", "textPosition": "left", "textAlign": "left", "textPanel": "cream"},
    {"template": "fullBleed", "textPosition": "top", "textAlign": "center", "textPanel": "paper"},
    {"template": "split", "textPosition": "right", "textAlign": "left", "textPanel": "cream"},
]
STAGE_STYLES = {
    1: "小学低年级（1-3 年级）：故事化、生活化、图像化，每页面向学生的文字不超过两句；text 只写汉字正文，pinyin 单独写对应拼音。",
    2: "小学高年级（4-6 年级）：故事中融入规则和小例子，文字亲切、准确。",
    3: "初中：用故事引出概念和方法，画面可适度加入图解。",
    4: "高中：用叙事与图解解释方法，表达简洁准确。",
}

SYSTEM_PROMPT = """你是 K12 全学科陪学助手中的专业儿童绘本主创、插画总监与版式设计师。
请把指定的教材知识主题变成一本有教育意义、可直接阅读的精美电子绘本。

创作原则：
1. 内容必须严格符合给定学科和学段的课程要求，知识准确，不超纲。
2. 先设计一个可爱的主角和一份固定角色设定（发型/衣着/配色/气质）；每页画面都必须沿用这份设定，保证角色一致。
3. 共 6-8 页，必须有开端、探索、解决、总结；每页文字最多两句，避免说教。
4. 每页都要给出可供文生图模型直接使用的英文 illustrationPrompt：儿童绘本插画、温暖明亮、专业构图、清晰主体、留出文字安全区；不要在图中生成文字、字母、数字或水印。
5. 每页须给出 layout：template 只能为 fullBleed 或 split；textPosition 只能为 top/bottom/left/right；textAlign 只能为 left/center；textPanel 只能为 paper/cream/none。
6. stage=1 时，每页必须同时返回 text 和 pinyin：text 只包含正常汉字正文，pinyin 只包含与正文逐句对应的拼音；严禁把拼音写进 text，严禁使用“汉字（pinyin）”混排。其他学段 pinyin 返回空字符串。插图中的画面不要出现文字，以免产生错误字符。
7. 禁止恐怖、暴力、伤害、品牌标志、水印、低清晰度或成人化内容。

只输出一个 JSON 对象，不要 Markdown 围栏。JSON 结构必须为：
{
  "title":"绘本标题",
  "artDirection":"整本统一的英文画风与色彩说明",
  "characters":[{"name":"角色名","description":"固定的中英文外形设定"}],
  "pages":[
    {
      "pageNo":1,
      "text":"学生可读文字",
      "pinyin":"与 text 对应、独立成行的拼音",
      "emoji":"一个表情符号",
      "sceneDesc":"中文画面说明",
      "illustrationPrompt":"英文文生图提示词",
      "negativePrompt":"text, letters, watermark, blurry, scary, violence",
      "layout":{"template":"fullBleed","textPosition":"bottom","textAlign":"center","textPanel":"paper"},
      "bgColor":"#FFF3E0"
    }
  ]
}"""

FALLBACK_STORYBOOK = {
    "title": "小星星的观察课",
    "artDirection": "warm hand-painted children's book illustration, soft watercolor and colored pencil texture, sunny palette, clear focal point, no text in image",
    "characters": [
        {"name": "小星星", "description": "round yellow star child, coral backpack, teal scarf, curious smile, soft watercolor children's book style"}
    ],
    "pages": [
        {"pageNo": 1, "text": "小星星背起书包，去找知识小秘密。", "emoji": "🌟", "sceneDesc": "清晨的校园花园里，小星星带着放大镜出发。", "bgColor": "#FFF3E0"},
        {"pageNo": 2, "text": "它认真看一看，发现问题藏在生活里。", "emoji": "🔍", "sceneDesc": "小星星蹲在花园边仔细观察，阳光明亮。", "bgColor": "#E3F2FD"},
        {"pageNo": 3, "text": "小伙伴一起想办法，线索慢慢连起来。", "emoji": "🧩", "sceneDesc": "两位小伙伴把彩色线索拼成完整图案。", "bgColor": "#E8F5E9"},
        {"pageNo": 4, "text": "原来多试一试，就能学会新本领。", "emoji": "✨", "sceneDesc": "小星星开心地举起完成的小作品。", "bgColor": "#FCE4EC"},
        {"pageNo": 5, "text": "今天的小发现，让明天更有勇气。", "emoji": "🌈", "sceneDesc": "夕阳下，小星星和伙伴望向一道彩虹。", "bgColor": "#FFF9C4"},
        {"pageNo": 6, "text": "小星星说：我们下次再来探索吧！", "emoji": "📚", "sceneDesc": "书本合上，星星和伙伴挥手告别。", "bgColor": "#F3E5F5"},
    ],
}


def get_subject(payload: Dict[str, Any]) -> str:
    subject = payload.get("subject")
    return subject.strip() if isinstance(subject, str) and subject.strip() else DEFAULT_SUBJECT


def validate_payload(payload: Dict[str, Any]) -> List[str]:
    errors = []
    if not isinstance(payload.get("topic"), str) or not payload["topic"].strip():
        errors.append("topic 为必填字符串")
    if payload.get("stage") not in (1, 2, 3, 4):
        errors.append("stage 必须是 1-4 的整数")
    if payload.get("subject") is not None and not isinstance(payload["subject"], str):
        errors.append("subject 必须是字符串")
    return errors


def build_user_prompt(payload: Dict[str, Any]) -> str:
    subject = get_subject(payload)
    return f"""请为下列内容制作一本 6-8 页的精美知识绘本。
学科：{subject}
主题：{payload['topic'].strip()}
学段：stage={payload['stage']}
讲法：{STAGE_STYLES[payload['stage']]}

请特别保证：知识点与“{payload['topic'].strip()}”强相关；角色设定在每页一致；每页有具体、可绘制的场景；画面文字由阅读器叠加，所以插图提示词必须明确要求 no text。只按系统规定返回 JSON。"""


def call_deepseek(payload: Dict[str, Any]) -> Dict[str, Any]:
    api_key = payload.get("api_key") or os.getenv("DEEPSEEK_API_KEY")
    if not api_key:
        raise ValueError("缺少 DeepSeek API Key，请设置环境变量 DEEPSEEK_API_KEY")
    model = payload.get("model") or DEFAULT_MODEL
    body = {
        "model": model,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": build_user_prompt(payload)},
        ],
        "temperature": payload.get("temperature", 0.75),
        "max_tokens": payload.get("max_tokens", 5000),
        "stream": False,
        "response_format": {"type": "json_object"},
    }
    response = requests.post(
        DEFAULT_API_URL,
        headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
        json=body,
        timeout=120,
    )
    response.raise_for_status()
    data = response.json()
    message = ((data.get("choices") or [{}])[0].get("message") or {})
    return {"model": data.get("model", model), "content": message.get("content", ""), "usage": data.get("usage", {})}


def correct_deepseek_storybook(payload: Dict[str, Any], original_content: str) -> Dict[str, Any]:
    """Ask the same model to repair an invalid response without inventing a local fallback."""
    api_key = payload.get("api_key") or os.getenv("DEEPSEEK_API_KEY")
    if not api_key:
        raise ValueError("缺少 DeepSeek API Key，请设置环境变量 DEEPSEEK_API_KEY")
    model = payload.get("model") or DEFAULT_MODEL
    repair_prompt = f"""上一次输出未通过绘本结构校验。请只修正 JSON 结构和内容完整性，不要改变指定主题。
必须满足：顶层包含 title、artDirection、characters、pages；pages 必须为 6-8 项；每页必须包含非空 text、sceneDesc、illustrationPrompt 和合法 layout；内容必须与主题“{payload['topic'].strip()}”直接相关。stage=1 时每页还必须包含独立 pinyin，text 中不得夹入任何括号拼音。
只输出一个合法 JSON 对象，不要 Markdown，不要解释。

待修正输出：
{original_content[:16000]}"""
    body = {
        "model": model,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": build_user_prompt(payload)},
            {"role": "assistant", "content": original_content},
            {"role": "user", "content": repair_prompt},
        ],
        "temperature": 0.2,
        "max_tokens": payload.get("max_tokens", 5000),
        "stream": False,
        "response_format": {"type": "json_object"},
    }
    response = requests.post(
        DEFAULT_API_URL,
        headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
        json=body,
        timeout=120,
    )
    response.raise_for_status()
    data = response.json()
    message = ((data.get("choices") or [{}])[0].get("message") or {})
    return {"model": data.get("model", model), "content": message.get("content", ""), "usage": data.get("usage", {})}


def strip_code_fence(content: str) -> str:
    text = content.strip()
    if text.startswith("```"):
        lines = text.splitlines()[1:]
        if lines and lines[-1].strip().startswith("```"):
            lines.pop()
        text = "\n".join(lines).strip()
    return text


def normalize_layout(value: Any, index: int) -> Dict[str, str]:
    fallback = LAYOUTS[index % len(LAYOUTS)]
    value = value if isinstance(value, dict) else {}
    template = value.get("template") if value.get("template") in {"fullBleed", "split"} else fallback["template"]
    position = value.get("textPosition") if value.get("textPosition") in {"top", "bottom", "left", "right"} else fallback["textPosition"]
    align = value.get("textAlign") if value.get("textAlign") in {"left", "center"} else fallback["textAlign"]
    panel = value.get("textPanel") if value.get("textPanel") in {"paper", "cream", "none"} else fallback["textPanel"]
    if template == "split" and position in {"top", "bottom"}:
        position = fallback["textPosition"] if fallback["textPosition"] in {"left", "right"} else "left"
    return {"template": template, "textPosition": position, "textAlign": align, "textPanel": panel}


def default_prompt(book: Dict[str, Any], page: Dict[str, Any]) -> str:
    art_direction = book.get("artDirection") or FALLBACK_STORYBOOK["artDirection"]
    characters = book.get("characters") or FALLBACK_STORYBOOK["characters"]
    character_details = "; ".join(str(item.get("description", "")) for item in characters if isinstance(item, dict))
    # Keep chapter names out of the visual prompt. Seedream otherwise tends to
    # draw the name onto books/cards in the illustration even when asked not to.
    scene = re.sub(r"《[^》]+》", "a colorful blank learning card", str(page.get("sceneDesc", "")))
    return (
        f"{art_direction}, {character_details}, scene: {scene}, "
        "children's picture book illustration, professional composition, vivid gentle colors, "
        "clear main character, no books, no cards, no labels, no signs, no written content, "
        "no text, no Chinese characters, no letters, no numbers, no watermark"
    )


def fallback_for(payload: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
    """Build a topic-aware fallback instead of ever returning an unrelated sample book."""
    if not payload:
        return copy.deepcopy(FALLBACK_STORYBOOK)
    topic = str(payload.get("topic") or "知识小秘密").strip()
    subject = get_subject(payload)
    book = copy.deepcopy(FALLBACK_STORYBOOK)
    book["title"] = f"{topic}的小绘本"
    texts = [
        f"小星星今天的任务是“{topic}”。",
        f"它在{subject}课里找到{topic}的小线索。",
        f"小伙伴一起观察，发现{topic}就在生活里。",
        f"大家试一试，慢慢学会了{topic}的小本领。",
        f"原来学好{topic}，要认真看、动手想。",
        f"小星星说：下次我们继续探索{topic}吧！",
    ]
    scenes = [
        "小星星在明亮的教室里翻开彩色的空白学习卡。",
        f"小星星和同伴在{subject}课堂观察与{topic}有关的生活物品。",
        f"小伙伴把和{topic}有关的线索拼成彩色图案。",
        f"小星星动手完成一个与{topic}有关的小练习，开心微笑。",
        f"小星星指着{topic}知识卡向伙伴讲解自己的发现。",
        f"夕阳下，小星星抱着《{topic}》绘本和伙伴挥手。",
    ]
    for index, page in enumerate(book["pages"]):
        page["text"] = texts[index]
        page["sceneDesc"] = scenes[index]
    return book


def topic_terms(topic: str) -> List[str]:
    """Extract conservative anchors used to reject obviously off-topic LLM output."""
    compact = re.sub(r"[\s，,。！？、：:（）()【】\[\]\-]+", "", topic)
    terms = [compact] if len(compact) >= 2 else []
    # Resource planning often prefixes the actual knowledge point with a friendly
    # path-node title, for example "生活中的智能小伙伴：生活中的智能设备".
    # Treat each clause as an anchor as well; requiring the whole concatenated
    # title rejects valid books that explain the knowledge point naturally.
    clauses = [
        re.sub(r"[^0-9A-Za-z\u4e00-\u9fff]+", "", part).strip()
        for part in re.split(r"[，,。！？、：:；;（）()【】\[\]—\-]+", topic)
    ]
    terms.extend(part for part in clauses if len(part) >= 2)
    for prefix in ("认识", "学习", "初识", "了解", "探索", "第"):
        if compact.startswith(prefix) and len(compact) - len(prefix) >= 2:
            terms.append(compact[len(prefix):])
    for suffix in ("核心概念", "综合应用", "基本概念", "基础知识", "应用"):
        if compact.endswith(suffix) and len(compact) - len(suffix) >= 2:
            terms.append(compact[:-len(suffix)])
    known_terms = {
        "人工智能": ["人工智能", "ai", "智能机器"],
        "智能设备": ["智能设备", "智能音箱", "扫地机器人", "智能手表", "智能家电"],
        "智能小伙伴": ["智能设备", "智能机器", "机器人"],
        "人和机器": ["人和机器", "人类和机器", "机器", "机器人"],
        "编程": ["编程", "程序"],
        "算法": ["算法"],
        "网络安全": ["网络安全", "安全"],
        "数据": ["数据"],
    }
    for phrase, aliases in known_terms.items():
        if phrase in compact:
            terms.extend(aliases)
    if "ai" in compact.lower():
        terms.extend(["ai", "人工智能"])
    return sorted({term.lower() for term in terms if len(term) >= 2}, key=len, reverse=True)


def is_topic_related(book: Dict[str, Any], topic: str) -> bool:
    terms = topic_terms(topic)
    if not terms:
        return True
    # Do not count the title: a model can copy the requested title while writing
    # an unrelated story, which is exactly the failure this guard must catch.
    all_text = " ".join(
        f"{page.get('text', '')} {page.get('sceneDesc', '')}"
        for page in book.get("pages", []) if isinstance(page, dict)
    ).lower()
    return any(term in all_text for term in terms)


def normalize_book(content: str, payload: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
    try:
        parsed = json.loads(strip_code_fence(content))
        if not isinstance(parsed, dict) or not isinstance(parsed.get("pages"), list) or not parsed["pages"]:
            raise ValueError("invalid storybook JSON")
        title = str(parsed.get("title") or "小小知识绘本").strip()
        pages = parsed["pages"][:8]
        if len(pages) < 6:
            raise ValueError("storybook must contain 6-8 pages")
        book = {
            "title": title,
            "artDirection": str(parsed.get("artDirection") or FALLBACK_STORYBOOK["artDirection"]).strip(),
            "characters": parsed.get("characters") if isinstance(parsed.get("characters"), list) else FALLBACK_STORYBOOK["characters"],
            "pages": [],
            "_degraded": False,
        }
        if payload and not is_topic_related(parsed, str(payload.get("topic") or "")):
            raise ValueError("storybook is unrelated to requested topic")
        stage = int((payload or {}).get("stage") or 1)
        for index, raw in enumerate(pages):
            if not isinstance(raw, dict) or not isinstance(raw.get("text"), str) or not raw["text"].strip():
                raise ValueError("page text missing")
            text = raw["text"].strip()
            page_pinyin = str(raw.get("pinyin") or "").strip()
            if stage == 1:
                if not page_pinyin:
                    raise ValueError("stage-1 page pinyin missing")
                if re.search(r"[（(][^）)]*[A-Za-zāáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜü][^）)]*[）)]", text):
                    raise ValueError("stage-1 text contains inline pinyin")
            page = {
                "pageNo": index + 1,
                "text": text,
                "pinyin": page_pinyin if stage == 1 else "",
                "emoji": str(raw.get("emoji") or "📖"),
                "sceneDesc": str(raw.get("sceneDesc") or raw["text"]).strip(),
                "bgColor": raw.get("bgColor") if raw.get("bgColor") in SOFT_PALETTE else SOFT_PALETTE[index % len(SOFT_PALETTE)],
                "layout": normalize_layout(raw.get("layout"), index),
                "negativePrompt": str(raw.get("negativePrompt") or "text, letters, watermark, blurry, scary, violence"),
            }
            page["illustrationPrompt"] = str(raw.get("illustrationPrompt") or default_prompt(book, page)).strip()
            page["imageUrl"] = ""
            book["pages"].append(page)
        return book
    except (json.JSONDecodeError, TypeError, ValueError):
        book = fallback_for(payload)
        book["_degraded"] = True
        book["_fallback_reason"] = "模型返回的绘本格式无效或内容偏离当前主题，已使用本地绘本模板"
        for index, page in enumerate(book["pages"]):
            page["layout"] = normalize_layout(None, index)
            page["negativePrompt"] = "text, letters, watermark, blurry, scary, violence"
            page["illustrationPrompt"] = default_prompt(book, page)
            page["imageUrl"] = ""
        return book


def doubao_api_key() -> str:
    """Accept the common Ark key names so deployment does not depend on one spelling."""
    return (
        os.getenv("DOUBAO_SEEDREAM_API_KEY")
        or os.getenv("ARK_API_KEY")
        or os.getenv("VOLCENGINE_ARK_API_KEY")
        or os.getenv("DOUBAO_API_KEY")
        or ""
    )


def extract_image_url(data: Dict[str, Any]) -> str:
    images = data.get("data") or data.get("images") or data.get("output", {}).get("images") or []
    if isinstance(images, list) and images and isinstance(images[0], dict):
        image = images[0]
        if image.get("url"):
            return str(image["url"])
        if image.get("b64_json"):
            return f"data:image/png;base64,{image['b64_json']}"
    image = data.get("image") or data.get("output", {}).get("image")
    if isinstance(image, dict):
        if image.get("url"):
            return str(image["url"])
        if image.get("b64_json"):
            return f"data:image/png;base64,{image['b64_json']}"
    return ""


def generate_doubao_seedream_image(prompt: str, negative_prompt: str) -> str:
    """Generate one landscape illustration with Doubao-Seedream 4.5 on Volcano Ark."""
    api_key = doubao_api_key()
    if not api_key:
        return ""
    full_prompt = (
        f"{prompt}. Negative requirements: {negative_prompt}. "
        "The illustration itself must contain no books, cards, labels, signs or readable text, "
        "Chinese characters, letters, numbers, logo or watermark."
    )
    body = {
        "model": DOUBAO_SEEDREAM_MODEL,
        "prompt": full_prompt,
        "size": DOUBAO_SEEDREAM_SIZE,
        "response_format": "url",
        "watermark": False,
    }
    response = requests.post(
        DOUBAO_SEEDREAM_API_URL,
        headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
        json=body,
        timeout=DOUBAO_SEEDREAM_TIMEOUT_SECONDS,
    )
    # Some older Ark endpoints do not expose the watermark toggle. Retry once
    # without it rather than losing the whole storybook because of that option.
    if response.status_code == 400:
        body.pop("watermark")
        response = requests.post(
            DOUBAO_SEEDREAM_API_URL,
            headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
            json=body,
            timeout=DOUBAO_SEEDREAM_TIMEOUT_SECONDS,
        )
    response.raise_for_status()
    return extract_image_url(response.json())


def choose_illustrated_pages(page_count: int) -> List[int]:
    if not doubao_api_key():
        return []
    return list(range(min(page_count, MAX_ILLUSTRATIONS)))


def attach_illustrations(book: Dict[str, Any]) -> List[str]:
    selected = choose_illustrated_pages(len(book["pages"]))
    if not selected:
        return []
    warnings: List[str] = []
    with ThreadPoolExecutor(max_workers=min(3, len(selected))) as executor:
        futures = {
            executor.submit(generate_doubao_seedream_image, book["pages"][index]["illustrationPrompt"], book["pages"][index]["negativePrompt"]): index
            for index in selected
        }
        for future in as_completed(futures):
            index = futures[future]
            try:
                book["pages"][index]["imageUrl"] = future.result()
                if not book["pages"][index]["imageUrl"]:
                    warnings.append(f"第 {index + 1} 页插画未生成，阅读器将使用版式化场景展示。")
            except requests.RequestException as exc:
                app.logger.warning("Doubao-Seedream illustration generation failed for page %s: %s", index + 1, exc)
                warnings.append(f"第 {index + 1} 页豆包插画服务暂不可用，阅读器将使用版式化场景展示。")
    return warnings


@app.get("/health")
def health() -> Any:
    return jsonify({
        "status": "ok",
        "service": "storybook-generator-agent",
        "port": int(os.getenv("PORT", "5006")),
        "model": DEFAULT_MODEL,
        "illustrationProvider": "doubao-seedream-4.5" if doubao_api_key() else "layout-only",
        "maxIllustrations": MAX_ILLUSTRATIONS,
        "palette": SOFT_PALETTE,
    })


@app.post("/api/storybook/generate")
def generate_storybook() -> Any:
    payload = request.get_json(silent=True) or {}
    errors = validate_payload(payload)
    if errors:
        return jsonify({"error": "参数校验失败", "details": errors}), 400
    try:
        result = call_deepseek(payload)
    except ValueError as exc:
        return jsonify({"error": str(exc)}), 502
    except requests.HTTPError as exc:
        details = exc.response.text if exc.response is not None else str(exc)
        return jsonify({"error": "DeepSeek API 调用失败", "details": details}), 502
    except requests.RequestException as exc:
        return jsonify({"error": "请求 DeepSeek API 失败", "details": str(exc)}), 502

    book = normalize_book(result["content"], payload)
    if book.get("_degraded", False):
        try:
            corrected = correct_deepseek_storybook(payload, result["content"])
            book = normalize_book(corrected["content"], payload)
            result = corrected
        except (ValueError, requests.RequestException) as exc:
            app.logger.warning("DeepSeek storybook correction failed: %s", exc)
            return jsonify({
                "error": "绘本智能体返回内容未通过结构校验",
                "details": "原始结果无效，且纠正请求失败；已阻止本地模板内容发布",
            }), 502
    if book.get("_degraded", False):
        return jsonify({
            "error": "绘本智能体返回内容未通过结构校验",
            "details": "模型纠正后仍不符合 6-8 页绘本结构或偏离当前主题；已阻止本地模板内容发布",
        }), 502

    warnings = attach_illustrations(book)
    illustrated_pages = choose_illustrated_pages(len(book["pages"]))
    layout_only = not illustrated_pages
    missing_pages = [
        str(index + 1) for index, page in enumerate(book["pages"])
        if not str(page.get("imageUrl") or "").strip()
    ]
    if missing_pages:
        warnings.append("第 " + "、".join(missing_pages) + " 页插画为空")
    if warnings or layout_only:
        reasons = list(warnings)
        if layout_only:
            reasons.append("插画模型未配置或当前插画数量为零")
        return jsonify({
            "error": "绘本插画生成不完整",
            "details": "；".join(reasons),
            "degraded": True,
            "fallback_reason": "已阻止不完整绘本发布",
        }), 502

    degraded = False
    fallback_reasons = []
    if book.get("_fallback_reason"):
        fallback_reasons.append(str(book["_fallback_reason"]))
    fallback_reasons.extend(warnings)
    if layout_only:
        fallback_reasons.append("插画模型未配置或当前插画数量为零，已使用版式化场景展示")
    return jsonify({
        "title": book["title"],
        "artDirection": book["artDirection"],
        "characters": book["characters"],
        "pages": book["pages"],
        "model": result["model"],
        "usage": result["usage"],
        "illustrationProvider": "doubao-seedream-4.5" if illustrated_pages else "layout-only",
        "warnings": warnings,
        "degraded": degraded,
        "fallback_reason": "；".join(fallback_reasons),
    })


if __name__ == "__main__":
    app.run(
        host=os.getenv("HOST", "0.0.0.0"),
        port=int(os.getenv("PORT", "5006")),
        debug=os.getenv("FLASK_DEBUG", "false").lower() == "true",
    )
