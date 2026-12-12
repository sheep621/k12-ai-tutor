# -*- coding: utf-8 -*-
"""K12 learning resource generation agent (port 5003)."""

import json
import os
import uuid
import ast
import re
from pathlib import Path
from typing import Any, Dict, List

import requests
from flask import Flask, jsonify, request
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import PP_ALIGN
from pptx.util import Inches, Pt


def load_shared_env() -> None:
    """Load k12-agent/.env even when this service is started directly."""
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
DEFAULT_API_URL = os.getenv("DEEPSEEK_API_URL", "https://api.deepseek.com/chat/completions")
DEFAULT_SUBJECT = "信息科技"
PPT_OUTPUT_DIR = Path(os.getenv(
    "PPT_OUTPUT_DIR",
    str(Path(__file__).resolve().parents[3] / "data" / "resources")
))

STAGE_STYLES = {
    2: "小学高年级：规则清晰、例题具体、语言简明。",
    3: "初中：概念、例题与推理并重，过程完整。",
    4: "高中：突出方法、典型题型、迁移应用和归纳总结，内容严谨。",
}

COMMON_RULES = """
你是K12学习资源生成智能体。内容必须严格属于指定学科、指定完整教材章节，符合该学段课程标准，
不得跨章节拼接，不得杜撰事实。资源应直接服务于给定知识点，并与后续习题或编程任务形成一致的学习链。
不要输出Markdown代码围栏，不要解释输出格式，也不要在JSON前后添加说明文字。
"""

NOWCODER_REFERENCE_URL = "https://www.nowcoder.com/practice/75e878df47f24fdc9dc3e400ec6058ca?tpId=295&tqId=23286&sourceUrl=%2Fexam%2Foj"
NOWCODER_REFERENCE_PROBLEM = """
牛客参考题 BM1 反转链表：给定单链表头结点 pHead，长度为 n，反转链表后返回新链表表头；
要求空间复杂度 O(1)、时间复杂度 O(n)。输入示例 {1,2,3}，输出 {3,2,1}；空链表输入 {}，输出 {}。
如果当前教材章节是编程练习章节，应保留这种“题目要求、输入输出、约束、示例、核心代码由学生完成”的题面结构，
题目正文必须结合当前教材章节，不得把参考页面当成资源正文或声称已调用牛客评测。
"""

SYSTEM_PROMPTS = {
    "doc": COMMON_RULES + """
生成结构完整的Markdown讲义，包含学习目标、核心概念、方法讲解、典型例题、易错点、总结与随堂练习。
篇幅约1000至1800字。
""",
    "ppt": COMMON_RULES + """
只输出合法JSON：
{"slides":[{"title":"页面标题","subtitle":"可选副标题","points":["完整要点1","完整要点2"],"note":"可选讲解提示"}]}
生成8至12页。第一页是章节封面与学习目标，正文必须覆盖核心概念、方法、典型例题、易错点和迁移应用，
最后一页总结。每页2至5个信息完整、可以直接展示的要点，不能只写栏目名称。
""",
    "video": COMMON_RULES + """
为教学视频检索与配套讲解生成结构化分镜。只输出合法JSON：
{"searchKeywords":["关键词1","关键词2"],"script":[{"scene":"环节标题","narration":"本环节核心教学内容"}]}
searchKeywords给出3组适合在B站检索的精确中文关键词，必须含学段、学科和知识点。
script生成6至10个环节，作为视频学习提要，不要声称分镜脚本本身就是视频。
""",
    "mindmap": COMMON_RULES + """
只输出Markdown层级列表。第一行使用一级标题写当前章节名称，随后用无序列表表达树状层级。
至少包含核心概念、方法体系、典型题型、易错点、知识联系和迁移应用六个一级分支，
每个一级分支至少包含两个有实际知识内容的子节点。
""",
    "code": COMMON_RULES + """
只输出合法JSON：
{"mode":"practice或demo","title":"任务标题","chapter":"当前完整教材章节",
"description":"明确的任务要求和输入输出说明","language":"python",
"problem":{"statement":"题目要求","inputFormat":"输入格式","outputFormat":"输出格式",
"examples":[{"input":"示例输入","output":"示例输出","explanation":"示例说明"}]},
"starterCode":"可直接编辑运行的Python代码；practice模式只保留待学生完成的核心位置，demo模式是完整代码",
"completeCode":"demo模式的完整可运行代码，practice模式可为空",
"tests":[{"name":"测试名称","input":"标准输入，可为空","expectedOutput":"期望标准输出"}],
"hints":["提示1","提示2"],"adjustmentHint":"demo模式下可调整的代码位置与可观察变化","reference":{"title":"参考题来源","url":"参考链接"}}
任务必须与当前章节和路径节点强相关，适用于信息科技或人工智能通识。mode=practice时，题目要求、输入输出、约束和示例必须完整，核心算法留给学生编写；
mode=demo时，starterCode和completeCode必须是完整且可运行的代码，左侧必须给出至少两个可以修改代码观察变化的提示。
starterCode应始终语法有效；
生成2至4个可自动核对标准输出的测试用例，expectedOutput不要包含解释文字。
每个测试输入必须与starterCode的读取方式严格匹配：代码调用N次input()时必须提供N行输入；
不要用缺失行表示空值，末尾空行必须在JSON字符串中显式写成额外的\\n，并确保starterCode可独立通过全部测试。
编程资源只允许使用Python 语言；不得返回 C、C++、Java、JavaScript 或其他语言代码，language 必须严格为 python。
保持现有单文件、标准输入输出、运行和测试通过模式；不得设计多服务、数据库、部署流水线、外部网络调用或需要安装第三方包的复杂项目。
""",
}


# PPT uses a dedicated schema so the model plans a teachable deck before the
# renderer turns it into a real OOXML presentation.  This avoids treating a
# JSON outline as the final learning resource.
PPT_LAYOUTS = (
    "overview", "concept", "process", "compare", "example", "practice", "summary",
)

PPT_SYSTEM_PROMPT = COMMON_RULES + """
你是 K12 教学 PPT 的结构化策划与生成助手。只输出合法 JSON，不要输出 Markdown、代码围栏或任何解释文字。

请为指定教材章节生成一套可直接课堂使用的教学课件。内容必须精准对应当前学段、学科和完整章节；不得编造教材事实、不得跨章节拼接。

要求：
1. 生成 6 至 12 页内容页，系统会额外生成一页封面；内容页依次覆盖导入/目标、核心概念、方法或过程、示例、练习或易错点、总结。
2. 每页有 2 至 5 条简洁要点，每条不超过 40 个汉字；要点要有具体知识内容，不能只写栏目名称。
3. 每页必须指定 layout：overview（总览）、concept（概念）、process（过程）、compare（对比）、example（示例）、practice（练习/易错）、summary（总结）。相邻页面不要使用同一种 layout。
4. 用学生能理解的语言组织内容，突出重点、难点、典型例题与迁移应用；内容范围严格限定为当前教材章节。
5. key_message 是学生本页必须记住的一句话；speaker_notes 是教师讲解备注，可为空字符串。

JSON 结构必须完全符合：
{
  "title": "整套课件标题",
  "subtitle": "适用学段、学科或章节",
  "theme": "课程主题",
  "slides": [
    {
      "title": "页面标题",
      "bullets": ["要点一", "要点二"],
      "layout": "concept",
      "key_message": "学生要记住的一句话",
      "speaker_notes": "教师讲解提示"
    }
  ]
}
"""
SYSTEM_PROMPTS["ppt"] = PPT_SYSTEM_PROMPT


def strip_code_fence(text: str) -> str:
    value = (text or "").strip()
    if not value.startswith("```"):
        return value
    lines = value.splitlines()[1:]
    if lines and lines[-1].strip().startswith("```"):
        lines.pop()
    return "\n".join(lines).strip()


def matches_path_node(evidence: str, node_title: str) -> bool:
    """Accept pedagogical paraphrases while still rejecting unrelated tasks."""
    compact_evidence = re.sub(r"\s+", "", evidence or "").lower()
    compact_node = re.sub(r"\s+", "", node_title or "").lower()
    if not compact_node or compact_node in compact_evidence:
        return True
    ignored = {"人工", "智能", "通识", "学习", "知识", "基础", "实践", "应用", "编程", "程序", "代码", "python"}
    ascii_words = [word for word in re.findall(r"[a-zA-Z][a-zA-Z0-9_]+", compact_node)
                   if word.lower() not in ignored and len(word) >= 3]
    cjk_runs = re.findall(r"[\u4e00-\u9fff]+", compact_node)
    cjk_pairs = {
        run[index:index + 2]
        for run in cjk_runs
        for index in range(max(0, len(run) - 1))
        if run[index:index + 2] not in ignored
    }
    return any(word.lower() in compact_evidence for word in ascii_words) or any(
        pair in compact_evidence for pair in cjk_pairs
    )


def validate_payload(payload: Dict[str, Any]) -> List[str]:
    errors: List[str] = []
    if not isinstance(payload.get("topic"), str) or not payload["topic"].strip():
        errors.append("topic为必填字符串")
    if payload.get("stage") not in (2, 3, 4):
        errors.append("stage必须是2、3或4")
    resource_type = payload.get("resource_type")
    if resource_type not in SYSTEM_PROMPTS:
        errors.append("resource_type必须是doc、ppt、video、mindmap或code")
    if resource_type == "code":
        if str(payload.get("subject", "")).strip() not in {"信息科技", "人工智能通识"}:
            errors.append("code资源只允许信息科技或人工智能通识学科")
        code_mode = str(payload.get("code_mode") or "demo").strip().lower()
        if code_mode not in {"practice", "demo"}:
            errors.append("code_mode只能是practice或demo")
        if not str(payload.get("chapter_title") or "").strip():
            errors.append("code资源必须提供chapter_title，绑定完整章节")
        if not str(payload.get("path_node_title") or "").strip():
            errors.append("code资源必须提供path_node_title，绑定学习路径节点")
    return errors


def build_user_prompt(payload: Dict[str, Any]) -> str:
    subject = str(payload.get("subject") or DEFAULT_SUBJECT).strip()
    stage = int(payload["stage"])
    prompt = (
        f"学段：stage={stage}，{STAGE_STYLES[stage]}\n"
        f"学科：{subject}\n"
        f"当前完整章节或知识主题：{payload['topic'].strip()}\n"
        "请生成可直接保存和展示的完整资源内容。"
    )
    if payload["resource_type"] in ("ppt", "code"):
        optional_context = {
            "教材版本": payload.get("textbook"),
            "编程模式": payload.get("code_mode") if payload["resource_type"] == "code" else None,
            "完整章节": payload.get("chapter_title") if payload["resource_type"] == "code" else None,
            "路径节点": payload.get("path_node_title") if payload["resource_type"] == "code" else None,
            "路径节点要求": payload.get("code_requirement") if payload["resource_type"] == "code" else None,
            "学习目标": payload.get("learning_objectives"),
            "资源规划": payload.get("resource_plan"),
            "学生画像": payload.get("student_profile"),
        }
        for label, value in optional_context.items():
            value = str(value or "").strip()
            if value:
                prompt += f"\n{label}：{value}"
    if payload["resource_type"] == "code":
        prompt += f"\n编程题格式参考来源：{NOWCODER_REFERENCE_URL}\n{NOWCODER_REFERENCE_PROBLEM}"
        if str(payload.get("code_mode") or "demo").strip().lower() == "demo":
            prompt += "\n当前节点没有明确编程要求，本题只能是与该节点知识点相关的简短演示；必须返回完整可运行的starterCode和completeCode，不要要求学生补写核心算法。"
        else:
            prompt += "\n当前节点明确要求编程实践；必须让学生完成核心函数、算法或数据处理步骤，starterCode中保留清晰的TODO/pass待完成位置，不要把完整答案直接放入starterCode。"
        prompt += "\n请只返回JSON，并将 reference.url 设置为上述来源地址。"
    if payload.get("_format_retry"):
        prompt += "\n上一次输出不是合法JSON。本次必须检查所有引号、逗号和括号，确保可被JSON解析器直接解析。"
    return prompt


def call_deepseek(payload: Dict[str, Any]) -> Dict[str, Any]:
    api_key = payload.get("api_key") or os.getenv("DEEPSEEK_API_KEY")
    if not api_key:
        raise ValueError("缺少DeepSeek API Key，请在k12-agent/.env设置DEEPSEEK_API_KEY")
    model = payload.get("model") or DEFAULT_MODEL
    body = {
        "model": model,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPTS[payload["resource_type"]]},
            {"role": "user", "content": build_user_prompt(payload)},
        ],
        "temperature": 0.2 if payload.get("_format_retry") else payload.get("temperature", 0.55),
        "max_tokens": payload.get("max_tokens", 3500),
        "stream": False,
    }
    if payload["resource_type"] in ("ppt", "video", "code"):
        body["response_format"] = {"type": "json_object"}
    response = requests.post(
        DEFAULT_API_URL,
        headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
        json=body,
        timeout=150,
    )
    response.raise_for_status()
    data = response.json()
    content = strip_code_fence(((data.get("choices") or [{}])[0].get("message") or {}).get("content", ""))
    if not content:
        raise ValueError("DeepSeek返回内容为空")
    return {"model": data.get("model", model), "content": content, "usage": data.get("usage", {})}


def _add_textbox(slide: Any, text: str, x: float, y: float, w: float, h: float,
                 size: int, color: RGBColor, bold: bool = False) -> Any:
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    frame = box.text_frame
    frame.clear()
    frame.word_wrap = True
    paragraph = frame.paragraphs[0]
    paragraph.text = text
    paragraph.font.name = "Microsoft YaHei"
    paragraph.font.size = Pt(size)
    paragraph.font.bold = bold
    paragraph.font.color.rgb = color
    return box


def create_pptx(content: str, payload: Dict[str, Any]) -> Dict[str, Any]:
    """Build a real PPTX file from the model's internal slide plan."""
    data = json.loads(content)
    slides = data.get("slides") or []
    if not isinstance(slides, list) or not slides:
        raise ValueError("PPT内容缺少可生成的幻灯片")

    PPT_OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    presentation = Presentation()
    presentation.slide_width = Inches(13.333)
    presentation.slide_height = Inches(7.5)
    blank_layout = presentation.slide_layouts[6]
    title_color = RGBColor(23, 58, 94)
    primary = RGBColor(45, 127, 249)
    body_color = RGBColor(35, 64, 95)
    outline: List[str] = []

    for index, item in enumerate(slides):
        title = str(item.get("title") or f"第 {index + 1} 页").strip()
        subtitle = str(item.get("subtitle") or "").strip()
        points = [str(point).strip() for point in (item.get("points") or []) if str(point).strip()]
        note = str(item.get("note") or "").strip()
        outline.append(title)
        slide = presentation.slides.add_slide(blank_layout)
        slide.background.fill.solid()
        slide.background.fill.fore_color.rgb = RGBColor(247, 251, 255)

        band = slide.shapes.add_shape(MSO_SHAPE.RECTANGLE, Inches(0), Inches(0), Inches(13.333), Inches(1.0))
        band.fill.solid()
        band.fill.fore_color.rgb = RGBColor(215, 233, 255)
        band.line.fill.background()
        marker = slide.shapes.add_shape(MSO_SHAPE.RECTANGLE, Inches(0.42), Inches(0.34), Inches(0.06), Inches(0.45))
        marker.fill.solid()
        marker.fill.fore_color.rgb = primary
        marker.line.fill.background()
        _add_textbox(slide, title, 0.68, 0.26, 10.9, 0.52, 24, title_color, True)
        if subtitle:
            _add_textbox(slide, subtitle, 0.7, 0.94, 9.8, 0.30, 10, RGBColor(94, 124, 154))

        body_box = slide.shapes.add_textbox(Inches(0.85), Inches(1.55), Inches(11.7), Inches(4.95))
        text_frame = body_box.text_frame
        text_frame.clear()
        text_frame.word_wrap = True
        if not points:
            points = [note or "本页暂无补充内容。"]
        for point_index, point in enumerate(points):
            paragraph = text_frame.paragraphs[0] if point_index == 0 else text_frame.add_paragraph()
            paragraph.text = f"• {point}"
            paragraph.level = 0
            paragraph.font.name = "Microsoft YaHei"
            paragraph.font.size = Pt(20)
            paragraph.font.color.rgb = body_color
            paragraph.space_after = Pt(14)
        if note:
            _add_textbox(slide, f"讲解提示：{note}", 0.88, 6.52, 10.8, 0.30, 10, RGBColor(94, 124, 154))
        page_box = _add_textbox(slide, f"{index + 1} / {len(slides)}", 11.65, 7.06, 0.75, 0.22, 9, RGBColor(109, 135, 156))
        page_box.text_frame.paragraphs[0].alignment = PP_ALIGN.RIGHT

    filename = f"agent_ppt_{uuid.uuid4().hex}.pptx"
    target = PPT_OUTPUT_DIR / filename
    presentation.save(target)
    if not target.is_file() or target.stat().st_size < 1024:
        raise ValueError("PPT文件生成失败或文件为空")
    return {
        "file_name": filename,
        "file_path": str(target),
        "slide_count": len(slides),
        "outline": outline,
    }


def _ppt_rgb(hex_value: str) -> RGBColor:
    """Build an RGB color from a six-character hexadecimal value."""
    raw = hex_value.lstrip("#")
    return RGBColor(*bytes.fromhex(raw))


def _ppt_textbox(
    slide: Any, text: str, x: float, y: float, w: float, h: float,
    size: int, color: str, bold: bool = False, align: Any = PP_ALIGN.LEFT,
) -> Any:
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    frame = box.text_frame
    frame.clear()
    frame.word_wrap = True
    frame.margin_left = frame.margin_right = Inches(0.04)
    frame.margin_top = frame.margin_bottom = Inches(0.02)
    paragraph = frame.paragraphs[0]
    paragraph.text = text
    paragraph.alignment = align
    paragraph.font.name = "Microsoft YaHei"
    paragraph.font.size = Pt(size)
    paragraph.font.bold = bold
    paragraph.font.color.rgb = _ppt_rgb(color)
    return box


def _ppt_shape(slide: Any, shape_type: Any, x: float, y: float, w: float, h: float,
               fill: str, line: str | None = None) -> Any:
    shape = slide.shapes.add_shape(shape_type, Inches(x), Inches(y), Inches(w), Inches(h))
    shape.fill.solid()
    shape.fill.fore_color.rgb = _ppt_rgb(fill)
    if line:
        shape.line.color.rgb = _ppt_rgb(line)
    else:
        shape.line.fill.background()
    return shape


def _normalise_ppt_data(content: str, payload: Dict[str, Any]) -> Dict[str, Any]:
    """Accept the current rich schema and upgrade old points/note payloads."""
    raw = json.loads(content)
    if not isinstance(raw, dict):
        raise ValueError("PPT 模型结果必须是 JSON 对象")

    raw_slides = raw.get("slides")
    if not isinstance(raw_slides, list):
        raise ValueError("PPT 模型结果缺少 slides 数组")

    defaults = list(PPT_LAYOUTS)
    slides: List[Dict[str, Any]] = []
    previous_layout = ""
    for index, raw_slide in enumerate(raw_slides):
        if not isinstance(raw_slide, dict):
            raise ValueError(f"第 {index + 1} 页不是对象")
        source_bullets = raw_slide.get("bullets")
        if source_bullets is None:
            source_bullets = raw_slide.get("points")
        if isinstance(source_bullets, str):
            source_bullets = [source_bullets]
        bullets = [str(item).strip() for item in (source_bullets or []) if str(item).strip()]
        layout = str(raw_slide.get("layout") or defaults[index % len(defaults)]).strip().lower()
        if layout not in PPT_LAYOUTS:
            layout = defaults[index % len(defaults)]
        if layout == previous_layout:
            layout = defaults[(defaults.index(layout) + 1) % len(defaults)]
        previous_layout = layout
        slides.append({
            "title": str(raw_slide.get("title") or "").strip(),
            "bullets": bullets,
            "layout": layout,
            "key_message": str(raw_slide.get("key_message") or raw_slide.get("subtitle") or "").strip(),
            "speaker_notes": str(raw_slide.get("speaker_notes") or raw_slide.get("note") or "").strip(),
        })

    subject = str(payload.get("subject") or DEFAULT_SUBJECT).strip()
    return {
        "title": str(raw.get("title") or payload.get("topic") or "").strip(),
        "subtitle": str(raw.get("subtitle") or f"{subject} · {payload.get('topic', '')}").strip(),
        "theme": str(raw.get("theme") or subject).strip(),
        "slides": slides,
    }


def _validate_ppt_data(data: Dict[str, Any]) -> None:
    if not isinstance(data, dict):
        raise ValueError("PPT 结构化结果不是有效对象")
    if not isinstance(data.get("title"), str) or not data["title"].strip():
        raise ValueError("PPT 缺少课件标题")
    slides = data.get("slides")
    if not isinstance(slides, list) or not 6 <= len(slides) <= 12:
        raise ValueError("PPT 必须包含 6 至 12 页内容页")
    previous_layout = ""
    for index, slide in enumerate(slides, start=1):
        if not isinstance(slide, dict) or not str(slide.get("title") or "").strip():
            raise ValueError(f"第 {index} 页缺少标题")
        bullets = slide.get("bullets")
        if not isinstance(bullets, list) or not 2 <= len(bullets) <= 5:
            raise ValueError(f"第 {index} 页必须包含 2 至 5 条要点")
        if any(not isinstance(item, str) or not item.strip() or len(item.strip()) > 56 for item in bullets):
            raise ValueError(f"第 {index} 页要点为空或过长")
        layout = slide.get("layout")
        if layout not in PPT_LAYOUTS:
            raise ValueError(f"第 {index} 页使用了不支持的 layout")
        if layout == previous_layout:
            raise ValueError(f"第 {index} 页与前一页重复使用 {layout} 版式")
        previous_layout = layout


def validate_result(resource_type: str, content: str, expected_mode: str = "",
                    payload: Dict[str, Any] | None = None) -> None:
    if resource_type == "ppt":
        _validate_ppt_data(_normalise_ppt_data(content, {}))
        return
    if resource_type in ("video", "code"):
        data = json.loads(content)
        required = {"video": "script", "code": "starterCode"}[resource_type]
        if not data.get(required):
            raise ValueError(f"模型返回JSON缺少{required}")
        if resource_type == "code":
            if str(data.get("language") or "").strip().lower() != "python":
                raise ValueError("编程资源语言必须严格为python")
            mode = data.get("mode")
            if mode not in ("practice", "demo"):
                raise ValueError("编程资源mode必须是practice或demo")
            if expected_mode and mode != expected_mode:
                raise ValueError(f"编程资源mode必须与当前章节类型一致：应为{expected_mode}")
            try:
                ast.parse(str(data.get("starterCode") or ""))
            except (SyntaxError, ValueError) as exc:
                raise ValueError(f"starterCode不是合法Python代码：{exc}") from exc
            if not isinstance(data.get("problem"), dict):
                raise ValueError("编程资源缺少problem题目结构")
            problem = data["problem"]
            if not str(problem.get("statement") or "").strip():
                raise ValueError("编程资源题目要求不能为空")
            if not isinstance(data.get("hints"), list) or not data.get("hints"):
                raise ValueError("编程资源缺少hints提示")
            if mode == "demo" and not str(data.get("completeCode") or "").strip():
                raise ValueError("demo编程资源缺少completeCode")
            if mode == "demo":
                try:
                    ast.parse(str(data.get("completeCode") or ""))
                except (SyntaxError, ValueError) as exc:
                    raise ValueError(f"completeCode不是合法Python代码：{exc}") from exc
            if mode == "practice" and not re.search(
                    r"(?s)(TODO|待完成|\bpass\b|NotImplementedError|请补充)",
                    str(data.get("starterCode") or "")):
                raise ValueError("实践编程任务必须保留核心代码待学生完成")
            if payload:
                chapter = str(payload.get("chapter_title") or "").strip()
                returned_chapter = str(data.get("chapter") or "").strip()
                if chapter and chapter not in returned_chapter:
                    raise ValueError("编程资源chapter必须与当前完整章节一致")
                node = str(payload.get("path_node_title") or "").strip()
                problem = data.get("problem") if isinstance(data.get("problem"), dict) else {}
                evidence = " ".join(str(data.get(key) or "") for key in ("title", "description"))
                evidence += " " + str(problem.get("statement") or "")
                if node and not matches_path_node(evidence, node):
                    raise ValueError("编程题题面未体现当前学习路径节点")
    elif resource_type == "mindmap" and "-" not in content:
        raise ValueError("思维导图缺少层级节点")


def _ppt_add_card(slide: Any, x: float, y: float, w: float, h: float, label: str,
                  body: str, accent: str, body_size: int = 15) -> None:
    _ppt_shape(slide, MSO_SHAPE.ROUNDED_RECTANGLE, x, y, w, h, "FFFFFF", "DCE5F3")
    _ppt_shape(slide, MSO_SHAPE.RECTANGLE, x, y, 0.08, h, accent)
    _ppt_textbox(slide, label, x + 0.24, y + 0.16, w - 0.42, 0.30, 13, accent, True)
    _ppt_textbox(slide, body, x + 0.24, y + 0.53, w - 0.42, h - 0.67, body_size, "34405F")


def _ppt_page_base(slide: Any, course_label: str, page_number: int, accent: str) -> None:
    slide.background.fill.solid()
    slide.background.fill.fore_color.rgb = _ppt_rgb("F7F9FF")
    _ppt_shape(slide, MSO_SHAPE.RECTANGLE, 0, 0, 13.333, 0.14, accent)
    _ppt_shape(slide, MSO_SHAPE.RECTANGLE, 0.6, 6.93, 12.13, 0.012, "D9E2F0")
    _ppt_textbox(slide, course_label, 0.62, 7.05, 5.4, 0.20, 9, "8A92AD")
    _ppt_textbox(slide, f"{page_number:02d}", 11.85, 7.05, 0.75, 0.20, 9, "8A92AD", False, PP_ALIGN.RIGHT)


def _ppt_add_notes(slide: Any, notes: str) -> None:
    if not notes:
        return
    try:
        slide.notes_slide.notes_text_frame.text = notes
    except Exception:
        # Older python-pptx builds can create the presentation even when notes
        # are unsupported, so never discard the PPTX only for missing notes.
        pass


def create_pptx(content: str, payload: Dict[str, Any]) -> Dict[str, Any]:
    """Render a validated structured plan into a real, multi-layout PPTX."""
    data = _normalise_ppt_data(content, payload)
    _validate_ppt_data(data)
    PPT_OUTPUT_DIR.mkdir(parents=True, exist_ok=True)

    presentation = Presentation()
    presentation.slide_width = Inches(13.333)
    presentation.slide_height = Inches(7.5)
    blank_layout = presentation.slide_layouts[6]
    stage = int(payload.get("stage", 3))
    accent_by_stage = {2: "2DC9C3", 3: "367BF5", 4: "3E57C4"}
    accent = accent_by_stage.get(stage, "367BF5")
    palette = [accent, "2DC9C3", "F39B4A", "E76F93", "6D7FEA"]
    title_text = data["title"]
    subtitle_text = data.get("subtitle") or str(payload.get("topic") or "")
    course_label = f"{payload.get('subject') or DEFAULT_SUBJECT} · {data.get('theme') or '学习课件'}"

    # A dedicated cover makes the returned artifact a presentation, rather
    # than a stack of bullet lists. Content pages follow the cover.
    cover = presentation.slides.add_slide(blank_layout)
    cover.background.fill.solid()
    cover.background.fill.fore_color.rgb = _ppt_rgb("17213F")
    _ppt_shape(cover, MSO_SHAPE.RECTANGLE, 0.72, 0.84, 1.36, 0.11, accent)
    _ppt_textbox(cover, title_text, 0.73, 1.24, 10.7, 1.35, 33, "FFFFFF", True)
    _ppt_textbox(cover, subtitle_text, 0.76, 2.82, 9.2, 0.50, 17, "C8D5FA")
    _ppt_textbox(cover, course_label, 0.76, 5.95, 5.6, 0.30, 12, "B6C3E8")
    for x, y, size, color in (
        (10.25, 1.08, 1.45, accent), (11.55, 2.25, 0.80, "2DC9C3"),
        (9.73, 3.18, 1.02, "F39B4A"), (11.10, 4.30, 0.46, "E76F93"),
    ):
        _ppt_shape(cover, MSO_SHAPE.OVAL, x, y, size, size, color)

    for number, slide_data in enumerate(data["slides"], start=1):
        slide = presentation.slides.add_slide(blank_layout)
        _ppt_page_base(slide, course_label, number, accent)
        title = slide_data["title"]
        bullets = slide_data["bullets"]
        layout = slide_data["layout"]
        key_message = slide_data.get("key_message") or ""
        _ppt_textbox(slide, title, 0.62, 0.43, 11.75, 0.54, 25, "1D2A57", True)
        if key_message:
            _ppt_shape(slide, MSO_SHAPE.ROUNDED_RECTANGLE, 0.64, 1.16, 12.00, 0.48, "EAF0FF")
            _ppt_textbox(slide, key_message, 0.87, 1.27, 11.50, 0.24, 12, "4256A6", True)

        content_y = 1.92 if key_message else 1.35
        if layout == "process":
            step_width = min(2.45, 11.42 / len(bullets))
            gap = 11.42 / len(bullets)
            for index, bullet in enumerate(bullets):
                x = 0.89 + index * gap
                _ppt_shape(slide, MSO_SHAPE.ROUNDED_RECTANGLE, x, content_y + 0.72, step_width - 0.22, 1.56, "FFFFFF", "DCE5F3")
                _ppt_textbox(slide, f"{index + 1:02d}", x + 0.17, content_y + 0.92, step_width - 0.52, 0.25, 12, palette[index % len(palette)], True)
                _ppt_textbox(slide, bullet, x + 0.16, content_y + 1.27, step_width - 0.48, 0.62, 15, "34405F", True, PP_ALIGN.CENTER)
                if index < len(bullets) - 1:
                    _ppt_shape(slide, MSO_SHAPE.CHEVRON, x + step_width - 0.10, content_y + 1.20, 0.38, 0.38, "B8C4D8")
        elif layout == "compare":
            midpoint = (len(bullets) + 1) // 2
            _ppt_add_card(slide, 0.72, content_y, 5.75, 4.55, "对比要点 A", "\n".join(f"• {item}" for item in bullets[:midpoint]), palette[0], 16)
            _ppt_add_card(slide, 6.87, content_y, 5.75, 4.55, "对比要点 B", "\n".join(f"• {item}" for item in bullets[midpoint:]), palette[1], 16)
        elif layout == "example":
            _ppt_shape(slide, MSO_SHAPE.ROUNDED_RECTANGLE, 0.75, content_y, 11.85, 0.55, "EFF5FF")
            _ppt_textbox(slide, "示例解析", 1.01, content_y + 0.15, 2.2, 0.22, 14, accent, True)
            for index, bullet in enumerate(bullets):
                y = content_y + 0.86 + index * 0.93
                _ppt_add_card(slide, 0.88, y, 11.55, 0.72, f"步骤 {index + 1}", bullet, palette[index % len(palette)], 15)
        elif layout == "practice":
            _ppt_shape(slide, MSO_SHAPE.ROUNDED_RECTANGLE, 0.75, content_y, 11.85, 0.62, "FFF6E7")
            _ppt_textbox(slide, "想一想 · 做一做", 1.01, content_y + 0.18, 3.2, 0.22, 14, "C87811", True)
            for index, bullet in enumerate(bullets):
                col = index % 2
                row = index // 2
                _ppt_add_card(slide, 0.80 + col * 6.0, content_y + 0.95 + row * 1.35, 5.55, 1.05,
                              f"练习 {index + 1}", bullet, palette[(index + 2) % len(palette)], 15)
        elif layout == "summary":
            for index, bullet in enumerate(bullets):
                col = index % 3
                row = index // 3
                _ppt_add_card(slide, 0.75 + col * 4.02, content_y + row * 1.72, 3.65, 1.37,
                              f"带走 {index + 1}", bullet, palette[index % len(palette)], 15)
        elif layout == "concept":
            _ppt_shape(slide, MSO_SHAPE.ROUNDED_RECTANGLE, 0.75, content_y, 11.82, 0.76, "EDF4FF")
            _ppt_textbox(slide, key_message or "先理解概念，再建立联系。", 1.04, content_y + 0.23, 11.2, 0.28, 17, accent, True, PP_ALIGN.CENTER)
            for index, bullet in enumerate(bullets):
                col = index % 2
                row = index // 2
                _ppt_add_card(slide, 0.80 + col * 6.0, content_y + 1.12 + row * 1.35, 5.55, 1.08,
                              f"概念 {index + 1}", bullet, palette[index % len(palette)], 15)
        else:  # overview and a safe fallback both use an uncluttered card grid.
            columns = 2 if len(bullets) > 3 else 1
            card_width = 5.72 if columns == 2 else 11.70
            for index, bullet in enumerate(bullets):
                col = index % columns
                row = index // columns
                _ppt_add_card(slide, 0.78 + col * 6.05, content_y + row * 1.25, card_width, 0.97,
                              f"{index + 1:02d}", bullet, palette[index % len(palette)], 15)
        _ppt_add_notes(slide, slide_data.get("speaker_notes") or "")

    filename = f"agent_ppt_{uuid.uuid4().hex}.pptx"
    target = PPT_OUTPUT_DIR / filename
    presentation.save(target)
    if not target.is_file() or target.stat().st_size < 1024:
        raise ValueError("PPT 文件生成失败或文件为空")
    # Reopen the OOXML package before reporting success. This catches corrupt
    # files at the generating agent instead of leaving the resource center with
    # a PPT-shaped but unreadable artifact.
    try:
        generated = Presentation(str(target))
        if len(generated.slides) != len(data["slides"]) + 1:
            raise ValueError("PPT 页数与生成计划不一致")
    except Exception as exc:
        raise ValueError(f"生成的 PPTX 文件无法打开：{exc}") from exc
    return {
        "file_name": filename,
        "file_path": str(target),
        "slide_count": len(data["slides"]) + 1,
        "outline": [title_text] + [slide["title"] for slide in data["slides"]],
    }


@app.get("/health")
def health() -> Any:
    return jsonify({
        "status": "ok",
        "service": "resource-generator-agent",
        "port": int(os.getenv("PORT", "5003")),
        "model": DEFAULT_MODEL,
        "api_key_configured": bool(os.getenv("DEEPSEEK_API_KEY")),
        "resource_types": list(SYSTEM_PROMPTS),
    })


@app.post("/api/resource-generator/generate")
def generate_resource() -> Any:
    payload = request.get_json(silent=True) or {}
    errors = validate_payload(payload)
    if errors:
        return jsonify({"error": "参数校验失败", "details": errors}), 400
    try:
        result = None
        last_format_error = None
        for attempt in range(2):
            payload["_format_retry"] = attempt > 0
            result = call_deepseek(payload)
            try:
                validate_result(
                    payload["resource_type"],
                    result["content"],
                    str(payload.get("code_mode") or "demo").strip().lower(),
                    payload,
                )
                last_format_error = None
                break
            except (ValueError, json.JSONDecodeError) as exc:
                last_format_error = exc
        if last_format_error is not None:
            raise ValueError(f"模型连续两次返回无效格式：{last_format_error}")
        ppt_file = create_pptx(result["content"], payload) if payload["resource_type"] == "ppt" else None
    except ValueError as exc:
        return jsonify({"error": str(exc)}), 502
    except (requests.RequestException, json.JSONDecodeError) as exc:
        details = exc.response.text if isinstance(exc, requests.HTTPError) and exc.response is not None else str(exc)
        return jsonify({"error": "资源生成模型调用失败", "details": details}), 502
    response: Dict[str, Any] = {
        "message": "资源生成成功",
        "resource_type": payload["resource_type"],
        "result": "PPTX 文件已生成" if ppt_file else result["content"],
        "model": result["model"],
        "usage": result["usage"],
    }
    if ppt_file:
        response["ppt_file"] = ppt_file
    return jsonify(response)


if __name__ == "__main__":
    app.run(
        host=os.getenv("HOST", "0.0.0.0"),
        port=int(os.getenv("PORT", "5003")),
        debug=os.getenv("FLASK_DEBUG", "false").lower() == "true",
    )
