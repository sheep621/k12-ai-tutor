# -*- coding: utf-8 -*-
"""Deterministic teaching-animation renderer: Pillow frames -> H.264 MP4."""

from __future__ import annotations

import math
import os
import re
import subprocess
import threading
import uuid
from functools import lru_cache
from pathlib import Path
from typing import Any, Dict, Iterable, List, Tuple

import imageio_ffmpeg
from PIL import Image, ImageDraw, ImageFont, ImageOps


WIDTH = int(os.getenv("ANIMATION_WIDTH", "960"))
HEIGHT = int(os.getenv("ANIMATION_HEIGHT", "540"))
FPS = int(os.getenv("ANIMATION_FPS", "15"))
OUTPUT_DIR = Path(os.getenv("ANIMATION_OUTPUT_DIR", Path(__file__).parent / "output")).resolve()
FONT_REGULAR = os.getenv("ANIMATION_FONT_PATH", r"C:\Windows\Fonts\msyh.ttc")
FONT_BOLD = os.getenv("ANIMATION_BOLD_FONT_PATH", r"C:\Windows\Fonts\msyhbd.ttc")

_render_lock = threading.Lock()


def _font(size: int, bold: bool = False) -> ImageFont.FreeTypeFont:
    path = FONT_BOLD if bold and Path(FONT_BOLD).exists() else FONT_REGULAR
    try:
        return ImageFont.truetype(path, size)
    except OSError:
        return ImageFont.load_default()


def _ease(value: float) -> float:
    value = max(0.0, min(1.0, value))
    return value * value * (3.0 - 2.0 * value)


def _lerp(start: float, end: float, progress: float) -> float:
    return start + (end - start) * _ease(progress)


def _wrap(draw: ImageDraw.ImageDraw, text: str, font: ImageFont.ImageFont, max_width: int) -> List[str]:
    lines: List[str] = []
    current = ""
    for char in str(text or ""):
        candidate = current + char
        if current and draw.textlength(candidate, font=font) > max_width:
            lines.append(current)
            current = char
        else:
            current = candidate
    if current:
        lines.append(current)
    return lines or [""]


def _rounded(draw: ImageDraw.ImageDraw, box: Tuple[int, int, int, int], radius: int,
             fill: str, outline: str | None = None, width: int = 1) -> None:
    draw.rounded_rectangle(box, radius=radius, fill=fill, outline=outline, width=width)


def _base_frame(title: str, subject: str, step_index: int, step_count: int,
                media_type: str = "animation") -> Tuple[Image.Image, ImageDraw.ImageDraw]:
    image = Image.new("RGB", (WIDTH, HEIGHT), "#eef8ff")
    draw = ImageDraw.Draw(image)
    for x in range(0, WIDTH, 24):
        for y in range(0, HEIGHT, 24):
            draw.ellipse((x, y, x + 2, y + 2), fill="#cfe8f8")
    draw.rectangle((0, 0, WIDTH, 74), fill="#dff1ff")
    draw.line((0, 74, WIDTH, 74), fill="#a8d3f2", width=1)
    draw.text((26, 16), title[:30], font=_font(25, True), fill="#153c5c")
    media_label = "AI 教学视频" if media_type == "teaching_video" else "AI 教学动画"
    subject_text = f"{subject} · {media_label}"
    draw.text((28, 49), subject_text, font=_font(12), fill="#4e7897")
    counter = f"{step_index + 1} / {step_count}"
    counter_width = draw.textlength(counter, font=_font(15, True))
    draw.text((WIDTH - counter_width - 26, 28), counter, font=_font(15, True), fill="#137ed1")
    return image, draw


@lru_cache(maxsize=32)
def _load_teaching_still(path: str) -> Image.Image:
    with Image.open(path) as source:
        image = ImageOps.exif_transpose(source).convert("RGB")
    return ImageOps.fit(image, (WIDTH, HEIGHT), method=Image.Resampling.LANCZOS)


def _teaching_video_frame(animation: Dict[str, Any], subject: str,
                          scene_index: int, scene_count: int) -> Image.Image:
    step = animation["steps"][scene_index]
    background_path = str(step.get("backgroundImage") or "").strip()
    if not background_path or not Path(background_path).is_file():
        raise ValueError("教学视频缺少写实场景图片，禁止回退为动画画面")

    image = _load_teaching_still(background_path).copy().convert("RGBA")
    overlay = Image.new("RGBA", (WIDTH, HEIGHT), (0, 0, 0, 0))
    draw = ImageDraw.Draw(overlay)
    draw.rectangle((0, 0, WIDTH, 86), fill=(7, 35, 55, 202))
    draw.rectangle((0, HEIGHT - 150, WIDTH, HEIGHT), fill=(7, 27, 43, 218))
    draw.text((28, 15), str(animation["title"])[:30], font=_font(25, True), fill="white")
    draw.text((30, 51), f"{subject} · AI 教学视频", font=_font(13), fill="#bfe7ff")
    counter = f"{scene_index + 1} / {scene_count}"
    counter_width = draw.textlength(counter, font=_font(15, True))
    draw.text((WIDTH - counter_width - 28, 29), counter, font=_font(15, True), fill="#8ed5ff")

    scene_title = str(step.get("visual") or "知识讲解").strip()
    scene_lines = _wrap(draw, scene_title, _font(20, True), WIDTH - 80)[:1]
    draw.text((32, HEIGHT - 135), scene_lines[0], font=_font(20, True), fill="#8ed5ff")
    narration_lines = _wrap(draw, str(step.get("narration", "")), _font(16), WIDTH - 64)[:3]
    y = HEIGHT - 101
    for line in narration_lines:
        draw.text((32, y), line, font=_font(16), fill="white")
        y += 25
    return Image.alpha_composite(image, overlay).convert("RGB")


def _draw_subtitle(draw: ImageDraw.ImageDraw, narration: str) -> None:
    box = (24, HEIGHT - 108, WIDTH - 24, HEIGHT - 18)
    _rounded(draw, box, 10, "#ffffff", "#b9dbf2", 1)
    _rounded(draw, (38, HEIGHT - 91, 82, HEIGHT - 65), 5, "#1689ff")
    draw.text((47, HEIGHT - 88), "旁白", font=_font(11, True), fill="white")
    lines = _wrap(draw, narration, _font(15), WIDTH - 150)[:3]
    y = HEIGHT - 94
    for line in lines:
        draw.text((96, y), line, font=_font(15), fill="#355c76")
        y += 24


def _last_number(text: str, pattern: str) -> int | None:
    matches = re.findall(pattern, text, flags=re.IGNORECASE)
    return int(matches[-1]) if matches else None


def _extract_binary_demo(animation: Dict[str, Any]) -> Dict[str, Any]:
    steps = animation["steps"]
    all_text = "\n".join(
        f"{step.get('narration', '')}\n{step.get('visual', '')}" for step in steps
    )
    array_match = re.search(r"[\[【]([\d\s,，+-]+)[\]】]", all_text)
    if not array_match:
        array_match = re.search(
            r"(?:元素(?:为|是)|如|数字(?:列表|序列)?(?:为|是)?)[^\d-]*"
            r"((?:-?\d+\s*[,，]\s*){4,}-?\d+)",
            all_text,
        )
    values = [2, 5, 8, 12, 16, 19, 23, 27, 31, 38]
    if array_match:
        parsed_values = [int(value) for value in re.findall(r"-?\d+", array_match.group(1))]
        if 5 <= len(parsed_values) <= 14:
            values = parsed_values
    target = _last_number(
        all_text,
        r"目标(?:值|数字)\s*(?:是|为|：|:)?(?:数字)?[“\"']?\s*(-?\d+)",
    )
    if target is None:
        target = values[len(values) // 2]

    low, high = 0, len(values) - 1
    mid: int | None = (low + high) // 2
    states: List[Tuple[int, int, int | None, str]] = []
    for scene_index, step in enumerate(steps):
        text = f"{step.get('narration', '')} {step.get('visual', '')}"
        parsed_low = _last_number(text, r"(?:low|left)\s*(?:更新为|保持|=|：|:)\s*(\d+)")
        parsed_high = _last_number(text, r"(?:high|right)\s*(?:更新为|保持|=|：|:)\s*(\d+)")
        parsed_mid = _last_number(text, r"mid\s*=\s*(?:\([^)]*\)\s*/\s*2\s*=\s*)?(\d+)")
        if parsed_low is not None:
            low = parsed_low
        if parsed_high is not None:
            high = parsed_high
        if parsed_mid is not None:
            mid = parsed_mid
        elif "mid" in text.lower() and low <= high:
            mid = (low + high) // 2

        comparison = re.findall(r"(-?\d+)\s*([<>])\s*(-?\d+)", text)
        if comparison and mid is not None and any(word in text for word in ("更新", "缩小", "排除")):
            compared_value, operator, compared_target = comparison[-1]
            if int(compared_target) == target and operator == "<":
                low = max(low, mid + 1)
            elif int(compared_target) == target and operator == ">":
                high = min(high, mid - 1)
        if any(word in text for word in ("查找成功", "找到！", "找到!")) and target in values:
            mid = values.index(target)
            low = mid
            high = mid
        low = max(0, min(low, len(values) - 1))
        high = max(-1, min(high, len(values) - 1))
        if mid is not None:
            mid = max(0, min(mid, len(values) - 1))

        if any(word in text for word in ("查找成功", "找到！", "找到!")):
            status = f"找到目标值 {target}，查找成功"
        elif "O(log n)" in text or "O（log n）" in text:
            status = "折半查找的时间复杂度为 O(log n)"
        elif comparison:
            left, operator, right = comparison[-1]
            status = f"比较 {left} {operator} {right}，继续折半"
        elif scene_index == 0:
            status = "从完整有序区间开始"
        else:
            status = "不断排除不可能包含目标值的一半"
        states.append((low, high, mid, status))
    return {"values": values, "target": target, "states": states}


def _draw_binary(draw: ImageDraw.ImageDraw, demo: Dict[str, Any], scene_index: int,
                 scene_count: int, progress: float) -> None:
    values = demo["values"]
    target = demo["target"]
    states = demo["states"]
    low, high, mid, status = states[scene_index]
    previous = states[max(0, scene_index - 1)]
    prev_low, prev_high, prev_mid, _ = previous
    animated_low = _lerp(prev_low, low, progress)
    animated_high = _lerp(prev_high, high, progress)
    gap = 7
    cell_w = min(70, int((WIDTH - 120 - gap * (len(values) - 1)) / len(values)))
    total = len(values) * cell_w + (len(values) - 1) * gap
    start_x = (WIDTH - total) // 2
    top = 236
    target_label = f"目标值 {target}"
    target_w = draw.textlength(target_label, font=_font(22, True))
    _rounded(draw, (int((WIDTH - target_w) / 2) - 18, 101, int((WIDTH + target_w) / 2) + 18, 146), 8,
             "#fff4e8", "#f1aa5d", 2)
    draw.text(((WIDTH - target_w) / 2, 108), target_label, font=_font(22, True), fill="#c56316")

    range_left = start_x + animated_low * (cell_w + gap) - 7
    range_right = start_x + animated_high * (cell_w + gap) + cell_w + 7
    if high >= low:
        _rounded(draw, (int(range_left), top - 12, int(range_right), top + cell_w + 12), 12,
                 "#dff3ff", "#45a7e9", 2)

    for index, value in enumerate(values):
        x = start_x + index * (cell_w + gap)
        eliminated = index < low or index > high
        active = mid == index
        found = active and value == target and low == high
        fill = "#18a36b" if found else ("#2d79ee" if active else ("#f7fbfe" if not eliminated else "#e9eff3"))
        outline = "#118153" if found else ("#175fe0" if active else ("#8fc8ec" if not eliminated else "#ced9e0"))
        _rounded(draw, (x, top, x + cell_w, top + cell_w), 8, fill, outline, 2)
        text = str(value)
        font = _font(20, True)
        tw = draw.textlength(text, font=font)
        draw.text((x + (cell_w - tw) / 2, top + 20), text, font=font,
                  fill="white" if active else ("#224f70" if not eliminated else "#9baeba"))
        draw.text((x + 29, top + cell_w + 17), str(index), font=_font(10), fill="#6a8ca3")

    pointer_y = top - 61
    pointers: Iterable[Tuple[str, float, str]] = (
        ("low", animated_low, "#1a9d69"),
        ("high", animated_high, "#ee765d"),
    )
    for label, position, color in pointers:
        px = start_x + position * (cell_w + gap) + cell_w / 2
        draw.polygon([(px, top - 5), (px - 7, top - 18), (px + 7, top - 18)], fill=color)
        label_w = draw.textlength(label, font=_font(13, True))
        draw.text((px - label_w / 2, pointer_y), label, font=_font(13, True), fill=color)
    if mid is not None:
        mid_from = prev_mid if prev_mid is not None else mid
        mid_pos = _lerp(mid_from, mid, progress)
        px = start_x + mid_pos * (cell_w + gap) + cell_w / 2
        draw.line((px, top + cell_w + 36, px, top + cell_w + 50), fill="#6c55e8", width=3)
        mid_w = draw.textlength("mid", font=_font(13, True))
        draw.text((px - mid_w / 2, top + cell_w + 52), "mid", font=_font(13, True), fill="#6c55e8")
    status_w = draw.textlength(status, font=_font(17, True))
    draw.text(((WIDTH - status_w) / 2, 382), status, font=_font(17, True), fill="#245a7e")


def _bubble_snapshots(count: int) -> List[Tuple[List[int], Tuple[int, int]]]:
    values = [58, 23, 90, 41, 75, 12, 66, 34]
    snapshots: List[Tuple[List[int], Tuple[int, int]]] = []
    for end in range(len(values) - 1, 0, -1):
        for index in range(end):
            snapshots.append((values[:], (index, index + 1)))
            if values[index] > values[index + 1]:
                values[index], values[index + 1] = values[index + 1], values[index]
                snapshots.append((values[:], (index, index + 1)))
    if not snapshots:
        snapshots.append((values, (0, 1)))
    return [snapshots[round(i * (len(snapshots) - 1) / max(1, count - 1))] for i in range(count)]


def _draw_bubble(draw: ImageDraw.ImageDraw, scene_index: int, scene_count: int, progress: float) -> None:
    snapshots = _bubble_snapshots(scene_count)
    values, hot = snapshots[scene_index]
    previous = snapshots[max(0, scene_index - 1)][0]
    base_y = 396
    bar_w, gap = 62, 22
    total = len(values) * bar_w + (len(values) - 1) * gap
    start_x = (WIDTH - total) // 2
    label = "相邻比较 → 逆序交换 → 最大值逐轮归位"
    lw = draw.textlength(label, font=_font(21, True))
    draw.text(((WIDTH - lw) / 2, 108), label, font=_font(21, True), fill="#225b82")
    for index, value in enumerate(values):
        shown = _lerp(previous[index], value, progress)
        height = shown * 2.5
        x = start_x + index * (bar_w + gap)
        active = index in hot
        color = "#ff8a53" if active else "#2e83ed"
        _rounded(draw, (x, int(base_y - height), x + bar_w, base_y), 7, color)
        text = str(value)
        tw = draw.textlength(text, font=_font(15, True))
        draw.text((x + (bar_w - tw) / 2, base_y + 10), text, font=_font(15, True), fill="#315d79")
        if active:
            draw.ellipse((x + 17, base_y - height - 28, x + 45, base_y - height), outline="#ff8a53", width=3)


def _draw_neural(draw: ImageDraw.ImageDraw, scene_index: int, scene_count: int, progress: float) -> None:
    layers = [[(180, y) for y in (180, 260, 340)], [(470, y) for y in (135, 215, 295, 375)], [(770, y) for y in (215, 310)]]
    links = [(a, b) for left, right in zip(layers, layers[1:]) for a in left for b in right]
    phase = (scene_index + progress) / max(1, scene_count)
    for start, end in links:
        draw.line((*start, *end), fill="#9cc8e8", width=2)
        local = (phase * 4 + (start[1] + end[1]) / 900) % 1
        sx = _lerp(start[0], end[0], local)
        sy = _lerp(start[1], end[1], local)
        draw.ellipse((sx - 5, sy - 5, sx + 5, sy + 5), fill="#ffbd3f")
    for layer_index, layer in enumerate(layers):
        for x, y in layer:
            pulse = 4 * math.sin((phase * 8 + y / 80) * math.pi)
            radius = 22 + max(0, pulse)
            draw.ellipse((x - radius, y - radius, x + radius, y + radius), fill="#347ff0", outline="#d6ecff", width=5)
        text = ("输入层", "隐藏层", "输出层")[layer_index]
        tw = draw.textlength(text, font=_font(17, True))
        draw.text((layer[0][0] - tw / 2, 410), text, font=_font(17, True), fill="#285d81")


def _draw_generic(draw: ImageDraw.ImageDraw, scene_index: int, scene_count: int, progress: float, visual: str) -> None:
    labels = ["观察", "拆解", "推理", "验证", "迁移"]
    active = round(scene_index * (len(labels) - 1) / max(1, scene_count - 1))
    y = 245
    positions = [(130 + i * 175, y) for i in range(len(labels))]
    for index in range(len(positions) - 1):
        x1, y1 = positions[index]
        x2, y2 = positions[index + 1]
        color = "#3193dc" if index < active else "#b7d7eb"
        draw.line((x1 + 42, y1, x2 - 42, y2), fill=color, width=5)
        flow = (progress + index * .17) % 1
        px = _lerp(x1 + 48, x2 - 48, flow)
        draw.ellipse((px - 5, y - 5, px + 5, y + 5), fill="#ffb841")
    for index, (x, node_y) in enumerate(positions):
        selected = index == active
        radius = 48 + (5 * math.sin(progress * math.pi) if selected else 0)
        draw.ellipse((x - radius, node_y - radius, x + radius, node_y + radius),
                     fill="#2d7ff0" if selected else "#f8fcff", outline="#2d8bd2", width=3)
        tw = draw.textlength(labels[index], font=_font(16, True))
        draw.text((x - tw / 2, node_y - 11), labels[index], font=_font(16, True),
                  fill="white" if selected else "#275d82")
    short_visual = re.sub(r"\s+", " ", visual or "知识过程动态演示")
    lines = _wrap(draw, short_visual, _font(16), WIDTH - 180)[:2]
    yy = 345
    for line in lines:
        tw = draw.textlength(line, font=_font(16))
        draw.text(((WIDTH - tw) / 2, yy), line, font=_font(16), fill="#466c86")
        yy += 26


def _scene_duration(narration: str) -> float:
    length = len(re.sub(r"\s+", "", narration or ""))
    return max(4.8, min(8.0, 2.8 + length / 12.0))


def _render_video(animation: Dict[str, Any], subject: str, output_path: Path,
                  media_type: str = "animation") -> float:
    ffmpeg = imageio_ffmpeg.get_ffmpeg_exe()
    steps = animation["steps"]
    durations = [_scene_duration(str(step.get("narration", ""))) for step in steps]
    command = [
        ffmpeg, "-y", "-loglevel", "error", "-f", "rawvideo", "-vcodec", "rawvideo",
        "-pix_fmt", "rgb24", "-s", f"{WIDTH}x{HEIGHT}", "-r", str(FPS), "-i", "-",
        "-an", "-c:v", "libx264", "-preset", "veryfast", "-crf", "22",
        "-pix_fmt", "yuv420p", "-movflags", "+faststart", str(output_path),
    ]
    kind = animation.get("animationKind") or "generic"
    binary_demo = _extract_binary_demo(animation) if kind == "binary_search" else None
    teaching_frames = [
        _teaching_video_frame(animation, subject, index, len(steps))
        for index in range(len(steps))
    ] if media_type == "teaching_video" else []
    process = subprocess.Popen(command, stdin=subprocess.PIPE, stderr=subprocess.PIPE)
    try:
        for scene_index, (step, duration) in enumerate(zip(steps, durations)):
            frame_count = max(1, round(duration * FPS))
            for frame_index in range(frame_count):
                progress = frame_index / max(1, frame_count - 1)
                if media_type == "teaching_video":
                    image = teaching_frames[scene_index]
                else:
                    image, draw = _base_frame(
                        animation["title"], subject, scene_index, len(steps), media_type
                    )
                    if kind == "binary_search":
                        _draw_binary(draw, binary_demo, scene_index, len(steps), progress)
                    elif kind == "bubble_sort":
                        _draw_bubble(draw, scene_index, len(steps), progress)
                    elif kind == "neural_network":
                        _draw_neural(draw, scene_index, len(steps), progress)
                    else:
                        _draw_generic(draw, scene_index, len(steps), progress, str(step.get("visual", "")))
                    _draw_subtitle(draw, str(step.get("narration", "")))
                if process.stdin is None:
                    raise RuntimeError("FFmpeg input stream unavailable")
                process.stdin.write(image.tobytes())
        if process.stdin:
            process.stdin.close()
        error = process.stderr.read().decode("utf-8", errors="replace") if process.stderr else ""
        return_code = process.wait()
        if return_code != 0:
            raise RuntimeError(f"FFmpeg video render failed: {error[-1000:]}")
    except Exception:
        process.kill()
        raise
    return round(sum(durations), 1)


def animation_kind(topic: str) -> str:
    lowered = topic.lower()
    if "二分" in topic or "折半" in topic or "binary" in lowered:
        return "binary_search"
    if "排序" in topic or "bubble" in lowered:
        return "bubble_sort"
    if "神经" in topic or "深度学习" in topic or "neural" in lowered:
        return "neural_network"
    return "generic"


def render_animation(animation: Dict[str, Any], subject: str, topic: str,
                     media_type: str = "animation") -> Dict[str, Any]:
    """Render a silent, playable MP4 and return media metadata."""
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    fallback_name = "teaching_video" if media_type == "teaching_video" else "animation"
    safe_topic = re.sub(r"[^\w\u4e00-\u9fff-]+", "_", topic).strip("_")[:32] or fallback_name
    file_stem = f"{safe_topic}_{uuid.uuid4().hex[:10]}"
    final_path = OUTPUT_DIR / f"{file_stem}.mp4"
    animation["animationKind"] = "teaching_video" if media_type == "teaching_video" else animation_kind(topic)
    with _render_lock:
        duration = _render_video(animation, subject, final_path, media_type)
    return {
        "filePath": str(final_path),
        "filename": final_path.name,
        "durationSeconds": duration,
        "hasAudio": False,
        "renderEngine": "pillow-slides+ffmpeg" if media_type == "teaching_video" else "pillow-motion+ffmpeg",
        "animationKind": animation["animationKind"],
    }


def probe_media() -> Dict[str, Any]:
    try:
        ffmpeg = imageio_ffmpeg.get_ffmpeg_exe()
        return {"ffmpegAvailable": Path(ffmpeg).exists(), "ffmpegPath": ffmpeg}
    except Exception as exc:
        return {"ffmpegAvailable": False, "error": str(exc)}
