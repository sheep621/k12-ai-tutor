# -*- coding: utf-8 -*-
"""
animationGenerator 教学动画生成智能体
======================================
端口: 5007
接口: POST /api/animation/generate
入参: { "topic": "主题", "stage": 1-4, 可选 "subject": "学科(缺省 信息科技)" }
出参: { "title", "concept", "steps", "mediaUrl", "downloadUrl",
        "durationSeconds", "hasAudio", "renderEngine", "animationKind" }

说明:
- DeepSeek 生成结构化讲解脚本，Pillow 按脚本连续渲染画面。
- imageio-ffmpeg 合成为不含音轨的 H.264 MP4，动画始终无声播放。
- 二分查找、冒泡排序和神经网络使用专用动态渲染，其余主题使用通用动态渲染。
- builtinKey 保留用于兼容旧前端；新前端优先播放 mediaUrl。
- 模型输出后做 JSON 解析(剥离 ```json 围栏); 解析失败时返回内置兜底脚本(仍为 200)。
- 无 API Key 或 DeepSeek 调用失败时返回 502 + 明确 error, 由后端 Java 层负责降级。
"""
import json
import os
import re
import uuid
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path
from typing import Any, Dict, List

import requests
from flask import Flask, jsonify, request, send_from_directory

from renderer import OUTPUT_DIR, animation_kind, probe_media, render_animation


def load_shared_env() -> None:
    """Load k12-agent/.env when the service is started directly."""
    env_file = Path(__file__).resolve().parents[2] / ".env"
    if not env_file.exists():
        return
    for raw_line in env_file.read_text(encoding="utf-8-sig").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        os.environ.setdefault(key.strip(), value.strip().strip('"').strip("'"))


load_shared_env()


app = Flask(__name__)


DEFAULT_MODEL = os.getenv("DEEPSEEK_MODEL", "deepseek-chat")
DEFAULT_API_URL = os.getenv(
    "DEEPSEEK_API_URL", "https://api.deepseek.com/chat/completions"
)
SEEDREAM_API_URL = os.getenv(
    "DOUBAO_SEEDREAM_API_URL", "https://ark.cn-beijing.volces.com/api/v3/images/generations"
)
SEEDREAM_MODEL = os.getenv("DOUBAO_SEEDREAM_MODEL", "doubao-seedream-4-5-251128")
SEEDREAM_SIZE = os.getenv("DOUBAO_SEEDREAM_SIZE", "2560x1440")
SEEDREAM_TIMEOUT_SECONDS = int(os.getenv("DOUBAO_SEEDREAM_TIMEOUT_SECONDS", "180"))


# 按学段(stage)分层的讲法要求
STAGE_STYLES = {
    1: "小学低年级(1-3年级): 旁白故事化、生活化、图像化, 像讲动画片, 短句亲切, 把知识拟人化。",
    2: "小学高年级(4-6年级): 旁白规则化、例题化, 一步一步演示规则, 有秩序感。",
    3: "初中: 旁白结合概念+例题+推理, 先讲概念再演示再引导观众思考为什么。",
    4: "高中: 旁白落到方法+题型+迁移+归纳, 讲清方法本质, 结尾总结迁移。",
}


# subject 缺省学科(兼容旧调用)
DEFAULT_SUBJECT = "信息科技"

# 所有学科通用的"学科适配规则", 拼接进 system prompt
SUBJECT_ADAPT_RULE = """
学科适配规则（必须遵守）：
1. 脚本内容必须严格限定在指定学科、指定学段的国家课程标准范围内，科学准确、不超纲、不编造事实
2. 不同学科讲法侧重不同（与学段分层叠加使用，学段决定旁白风格，学科决定内容侧重）：
   - 语文：重朗读、文本理解与表达运用，画面配合品词析句与情境想象
   - 数学：重例题、解题步骤与变式，画面逐步演示每一步运算/推理
   - 英语：重情境对话，画面呈现真实生活对话场景
   - 物理/化学/生物/科学等理科：重实验与现象，画面演示实验过程与现象变化
   - 历史/地理/道德与法治等文科：重史料/地图/材料呈现，并联系生活实际
   - 信息科技：保持原有编程与 AI 内容讲法，画面演示程序执行/数据流动
   - 其他学科（艺术/劳动/体育等）：结合学科特点，重动作示范与实践体验
"""

SYSTEM_PROMPT = """你是"动画脚本生成智能体"，服务于 K12 全学科 AI 陪学助手，负责为指定学科的知识主题生成分步动画讲解脚本。

创作规则（必须遵守）：
1. 脚本共 5-8 步（steps），从引入到演示到总结，一步一个画面
2. 每步包含 narration（旁白台词，1-2 句话）和 visual（画面/动画效果的中文描述，要具体可实现，如"5 个不同高度的柱子并排站好，相邻两根比较时高亮闪烁"）
3. concept 用一句话概括本动画讲解的核心概念

学段讲法分层（必须遵守，决定旁白风格）：
- stage=1 小学低年级：故事化、生活化、图像化，拟人短句
- stage=2 小学高年级：规则化、例题化，分步演示
- stage=3 初中：概念+例题+推理，引导思考
- stage=4 高中：方法+题型+迁移+归纳，总结方法
""" + SUBJECT_ADAPT_RULE + """
输出格式要求（非常重要）：
1. 只输出一个合法 JSON 对象，不要输出任何多余文字，不要用 ```json 代码块包裹
2. JSON 结构严格为：
{
  "title": "动画标题",
  "concept": "一句话核心概念",
  "steps": [
    {"stepNo": 1, "narration": "旁白台词", "visual": "画面描述"}
  ]
}
"""


def decide_builtin_key(topic: str) -> str:
    """
    根据主题决定前端内置交互动画的 key(本地规则, 不依赖模型):
    - 主题含"排序" → bubble_sort
    - 主题含"神经" → neural_network
    - 其他          → none
    """
    if "排序" in topic:
        return "bubble_sort"
    if "神经" in topic:
        return "neural_network"
    return "none"


def build_fallback_animation(topic: str) -> Dict[str, Any]:
    """模型输出解析失败时的内置兜底脚本"""
    return {
        "title": f"《{topic}》动画讲解",
        "concept": f"通过分步画面直观理解「{topic}」的核心思想。",
        "steps": [
            {"stepNo": 1, "narration": f"今天我们一起来看看「{topic}」是怎么回事。", "visual": "标题文字从中间弹出，周围飘着小星星"},
            {"stepNo": 2, "narration": "先从一个身边的小例子开始。", "visual": "画面切换到生活场景插图，主角人物登场"},
            {"stepNo": 3, "narration": "看，问题就藏在这里，我们把它拆开一步步看。", "visual": "问题元素被拆成几个方块，依次排开并编号"},
            {"stepNo": 4, "narration": "按照这个方法，一步一步就能解决它。", "visual": "方块按顺序高亮移动，展示解决过程"},
            {"stepNo": 5, "narration": "最后我们回顾一下今天学到的要点。", "visual": "关键要点以清单形式逐条打勾出现"},
        ],
        "_degraded": True,
        "_fallback_reason": "模型返回的动画分镜格式无效，已使用本地分镜模板",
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
    stage_hint = STAGE_STYLES[stage]
    renderer_constraint = ""
    if animation_kind(topic) == "binary_search":
        renderer_constraint = """

程序化动画约束（必须严格采用，保证画面和旁白同步）：
- 演示数组固定为 [2,5,8,12,16,19,23,27,31,38]，目标值固定为 23
- 必须完整演示 low=0/high=9/mid=4 → low=5/high=9/mid=7 → low=5/high=6/mid=5 → low=6/high=6/mid=6
- 每一步 narration 和 visual 都要写明当前 low、high、mid、比较值以及更新后的边界
- 不得换用其他数组或目标值，不得让目标值在第一次比较时就被找到
"""

    prompt = f"""请为以下学科主题创作分步动画讲解脚本 JSON。

学科：{subject}
主题：{topic}
学段：stage={stage}
学段讲法要求：{stage_hint}

请严格按照 system 中的 JSON 结构输出，内容必须限定在「{subject}」学科该学段课标范围内且科学准确，讲法侧重遵循学科适配规则，只输出 JSON 本身。
{renderer_constraint}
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
    max_tokens = payload.get("max_tokens", 2000)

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


def parse_animation(content: str, topic: str) -> Dict[str, Any]:
    """
    解析模型输出为动画脚本 JSON, 并规范化 steps 字段。
    解析失败时返回内置兜底脚本。
    """
    try:
        parsed = json.loads(strip_code_fence(content))
        if not isinstance(parsed, dict):
            raise ValueError("not a dict")

        title = parsed.get("title")
        concept = parsed.get("concept")
        steps_raw = parsed.get("steps")
        if not isinstance(title, str) or not title.strip():
            raise ValueError("title missing")
        if not isinstance(steps_raw, list) or not steps_raw:
            raise ValueError("steps missing")

        steps = []
        for i, step in enumerate(steps_raw):
            if not isinstance(step, dict):
                raise ValueError(f"steps[{i}] not a dict")
            narration = step.get("narration")
            if not isinstance(narration, str) or not narration.strip():
                raise ValueError(f"steps[{i}].narration missing")
            steps.append(
                {
                    "stepNo": i + 1,
                    "narration": narration.strip(),
                    "visual": str(step.get("visual", "")),
                }
            )

        return {
            "title": title.strip(),
            "concept": str(concept or "").strip(),
            "steps": steps,
            "_degraded": False,
        }
    except (json.JSONDecodeError, ValueError, TypeError):
        # 解析失败: 返回内置兜底脚本
        return build_fallback_animation(topic)


def parse_teaching_video_script(payload: Dict[str, Any]) -> Dict[str, Any]:
    """Convert the resource generator's video script into renderer scenes."""
    raw_script = payload.get("script")
    if isinstance(raw_script, str):
        try:
            parsed = json.loads(raw_script)
        except json.JSONDecodeError as exc:
            raise ValueError("教学视频脚本不是有效 JSON") from exc
    elif isinstance(raw_script, dict):
        parsed = raw_script
    else:
        raise ValueError("script 为必填的教学视频脚本")

    scenes = parsed.get("script") or parsed.get("scenes") or parsed.get("slides")
    if not isinstance(scenes, list) or not scenes:
        raise ValueError("教学视频脚本缺少有效场景")

    steps = []
    for index, scene in enumerate(scenes):
        if not isinstance(scene, dict):
            continue
        narration = str(scene.get("narration") or scene.get("content") or scene.get("text") or "").strip()
        if not narration:
            continue
        scene_title = str(scene.get("scene") or scene.get("title") or f"知识讲解 {index + 1}").strip()
        steps.append({"stepNo": len(steps) + 1, "narration": narration, "visual": scene_title})

    if not steps:
        raise ValueError("教学视频脚本没有可播放的讲解内容")
    topic = str(payload.get("topic") or "课程内容").strip()
    return {
        "title": f"{topic} - 教学视频",
        "concept": str(parsed.get("concept") or topic).strip(),
        "steps": steps,
        "_degraded": False,
    }


def seedream_api_key() -> str:
    return (
        os.getenv("DOUBAO_SEEDREAM_API_KEY")
        or os.getenv("ARK_API_KEY")
        or os.getenv("VOLCENGINE_ARK_API_KEY")
        or os.getenv("DOUBAO_API_KEY")
        or ""
    )


def extract_seedream_url(data: Dict[str, Any]) -> str:
    images = data.get("data") or data.get("images") or data.get("output", {}).get("images") or []
    if isinstance(images, list) and images and isinstance(images[0], dict):
        return str(images[0].get("url") or "")
    return ""


def generate_teaching_still(prompt: str, output_path: Path) -> str:
    api_key = seedream_api_key()
    if not api_key:
        raise ValueError("缺少写实教学视频所需的 Seedream API Key")
    full_prompt = (
        f"{prompt}. Photorealistic documentary education footage, real people and real objects, "
        "natural classroom or daily-life lighting, landscape 16:9, age-appropriate for upper-primary students. "
        "No illustration, no cartoon, no animation, no 3D render, no infographic, no diagram, "
        "no readable text, no letters, no numbers, no logo, no watermark."
    )
    body = {
        "model": SEEDREAM_MODEL,
        "prompt": full_prompt,
        "size": SEEDREAM_SIZE,
        "response_format": "url",
        "watermark": False,
    }
    response = requests.post(
        SEEDREAM_API_URL,
        headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
        json=body,
        timeout=SEEDREAM_TIMEOUT_SECONDS,
    )
    if response.status_code == 400:
        body.pop("watermark", None)
        response = requests.post(
            SEEDREAM_API_URL,
            headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
            json=body,
            timeout=SEEDREAM_TIMEOUT_SECONDS,
        )
    response.raise_for_status()
    image_url = extract_seedream_url(response.json())
    if not image_url:
        raise ValueError("Seedream 未返回写实场景图片")
    image_response = requests.get(image_url, timeout=SEEDREAM_TIMEOUT_SECONDS)
    image_response.raise_for_status()
    if len(image_response.content) < 4096:
        raise ValueError("写实场景图片文件为空")
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_bytes(image_response.content)
    return str(output_path)


def attach_teaching_video_stills(video: Dict[str, Any], subject: str, topic: str) -> None:
    """Attach four photorealistic scene stills; never fall back to drawn animation."""
    steps = video["steps"]
    still_count = min(4, len(steps))
    selected = sorted({round(i * (len(steps) - 1) / max(1, still_count - 1)) for i in range(still_count)})
    safe_topic = re.sub(r"[^\w\u4e00-\u9fff-]+", "_", topic).strip("_")[:28] or "teaching_video"
    still_dir = OUTPUT_DIR / "teaching_stills"
    generated: Dict[int, str] = {}
    with ThreadPoolExecutor(max_workers=min(2, len(selected))) as executor:
        futures = {}
        for index in selected:
            step = steps[index]
            prompt = (
                f"Chinese upper-primary artificial intelligence general education lesson about {topic}; "
                f"scene: {step.get('visual', '')}; narration context: {step.get('narration', '')[:120]}; "
                f"subject context: {subject}"
            )
            output_path = still_dir / f"{safe_topic}_{uuid.uuid4().hex[:10]}_{index + 1}.jpg"
            futures[executor.submit(generate_teaching_still, prompt, output_path)] = index
        for future in as_completed(futures):
            index = futures[future]
            generated[index] = future.result()

    if len(generated) != len(selected):
        raise ValueError("写实教学视频场景生成不完整")
    for index, step in enumerate(steps):
        nearest = min(selected, key=lambda selected_index: abs(selected_index - index))
        step["backgroundImage"] = generated[nearest]


@app.get("/health")
def health() -> Any:
    """健康检查接口"""
    media = probe_media()
    return jsonify(
        {
            "status": "ok",
            "service": "animation-generator-agent",
            "port": int(os.getenv("PORT", "5007")),
            "model": DEFAULT_MODEL,
            "api_key_configured": bool(os.getenv("DEEPSEEK_API_KEY")),
            "render_engine": "pillow-motion+ffmpeg",
            **media,
            "builtin_keys": ["bubble_sort", "neural_network", "none"],
            "animation_kinds": [
                "binary_search",
                "bubble_sort",
                "neural_network",
                "generic",
            ],
        }
    )


@app.post("/api/animation/generate")
def generate_animation() -> Any:
    """Generate the teaching script and render it into a playable MP4."""
    payload = request.get_json(silent=True) or {}
    errors = validate_payload(payload)
    if errors:
        return jsonify({"error": "参数校验失败", "details": errors}), 400

    topic = payload["topic"].strip()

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

    animation = parse_animation(result["content"], topic)

    try:
        media = render_animation(animation, get_subject(payload), topic)
    except Exception as exc:
        return (
            jsonify({"error": "教学动画 MP4 渲染失败", "details": str(exc)}),
            502,
        )

    download_url = f"/api/animation/download/{media['filename']}"

    return jsonify(
        {
            "title": animation["title"],
            "concept": animation["concept"],
            # builtinKey 由本地规则决定, 与模型输出无关
            "builtinKey": decide_builtin_key(topic),
            "steps": animation["steps"],
            "animationKind": media["animationKind"],
            "mediaUrl": download_url,
            "downloadUrl": download_url,
            "durationSeconds": media["durationSeconds"],
            "hasAudio": media["hasAudio"],
            "renderEngine": media["renderEngine"],
            "model": result["model"],
            "usage": result["usage"],
            "degraded": bool(animation.get("_degraded", False)),
            "fallback_reason": str(animation.get("_fallback_reason", "")),
        }
    )


@app.post("/api/video/generate")
def generate_teaching_video() -> Any:
    """Render a stage-2 teaching video without using animation resource semantics."""
    payload = request.get_json(silent=True) or {}
    errors = validate_payload(payload)
    if errors:
        return jsonify({"error": "参数校验失败", "details": errors}), 400

    topic = payload["topic"].strip()
    try:
        video = parse_teaching_video_script(payload)
        attach_teaching_video_stills(video, get_subject(payload), topic)
        media = render_animation(
            video, get_subject(payload), topic, media_type="teaching_video"
        )
    except ValueError as exc:
        return jsonify({"error": "教学视频脚本无效", "details": str(exc)}), 400
    except Exception as exc:
        return jsonify({"error": "教学视频 MP4 渲染失败", "details": str(exc)}), 502

    download_url = f"/api/animation/download/{media['filename']}"
    return jsonify(
        {
            "title": video["title"],
            "concept": video["concept"],
            "steps": video["steps"],
            "mediaType": "photorealistic_teaching_video",
            "mediaUrl": download_url,
            "downloadUrl": download_url,
            "durationSeconds": media["durationSeconds"],
            "hasAudio": media["hasAudio"],
            "renderEngine": media["renderEngine"],
            "degraded": False,
        }
    )


@app.get("/api/animation/download/<path:filename>")
def download_animation(filename: str) -> Any:
    """Download or stream a rendered MP4."""
    return send_from_directory(OUTPUT_DIR, filename, as_attachment=False, mimetype="video/mp4")


if __name__ == "__main__":
    host = os.getenv("HOST", "0.0.0.0")
    port = int(os.getenv("PORT", "5007"))
    debug = os.getenv("FLASK_DEBUG", "false").lower() == "true"
    app.run(host=host, port=port, debug=debug)
