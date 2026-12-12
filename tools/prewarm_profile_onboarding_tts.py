"""Pre-generate fixed profile-onboarding audio into the backend cache.

The script uses the same cache-key contract as DashscopeTtsService. It is
intended to be run once after changing guide copy or stage voices:

    python tools/prewarm_profile_onboarding_tts.py

Existing files are skipped, so rerunning it is safe and does not synthesize
the same fixed phrase twice.
"""

from __future__ import annotations

import argparse
import asyncio
import base64
import hashlib
import json
import os
import re
import sys
import uuid
from pathlib import Path

import websockets


ROOT = Path(__file__).resolve().parents[1]
BACKEND_YML = ROOT / "k12-tutor-backend" / "src" / "main" / "resources" / "application.yml"
DEFAULT_CACHE = ROOT / "data" / "tts-cache" / "profile-onboarding"
SUBJECTS = ["人工智能通识", "信息科技", "语文", "数学", "英语"]

CONTEXT = {
    "人工智能通识": ("语音助手、图片识别、智能推荐或机器人", "机器人、AI绘画、智能设备、编程或创意设计", "图片识别或智能工具操作小任务", "智能小作品"),
    "信息科技": ("电脑、平板、键盘、文件管理或简单编程", "电脑操作、动画、编程闯关、机器人或创意设计", "电脑操作或编程小任务", "电脑或编程小作品"),
    "语文": ("认字、阅读、写话、古诗或讲故事", "故事、古诗、看图表达、朗读或写作", "阅读、写字或表达任务", "阅读或表达作品"),
    "数学": ("数字、计算、图形、测量或生活中的数学问题", "计算闯关、图形拼搭、推理、生活问题或数学实验", "计算、图形或推理任务", "数学探究任务"),
    "英语": ("字母、单词、英文儿歌、简单对话或英文故事", "英文儿歌、配音、单词游戏、对话或故事", "听读、单词或简单表达任务", "英语听说或表达作品"),
}


def config_text() -> str:
    return BACKEND_YML.read_text(encoding="utf-8")


def yaml_value(text: str, key: str, default: str = "") -> str:
    match = re.search(rf"^\s*{re.escape(key)}:\s*([^#\r\n]+)", text, re.MULTILINE)
    return match.group(1).strip().strip('"\'') if match else default


def stage_voice(config: str, stage: int) -> tuple[str, str]:
    block = re.search(rf"^\s{{6}}{stage}:\s*\r?\n(?P<body>(?:^\s{{8}}.*\r?\n?)+)", config, re.MULTILINE)
    body = block.group("body") if block else ""
    return yaml_value(body, "model"), yaml_value(body, "voice")


def questions(stage: int, subject: str) -> list[str]:
    related, interests, task, project = CONTEXT.get(subject, ("生活、课堂或网络中与这门课有关的内容", "故事、图片、视频、例题、游戏或动手体验", "与这门课有关的小任务", "动手实践作品"))
    if stage <= 2:
        time_example = "每天十到十五分钟，大人提醒后能做完" if stage == 1 else "每天二十分钟，大多数时候能按时完成"
        focus_example = "放学后学习，能专心十分钟，学完愿意再看一次" if stage == 1 else "晚上固定时间学习，能专心二十分钟，学完会简单复习"
        return [
            f"我们准备开始学习{subject}。你以前在生活、故事、游戏或课堂里，接触过{related}吗？你记得自己做过什么？如果没有接触过，也可以直接说“还没有”。",
            f"以后学习{subject}时，你一天愿意学多久？大人提醒以后，你通常能不能把当天的小任务做完？",
            f"学习{subject}时，你更喜欢哪些内容和方法？比如{interests}，也可以说你自己的想法。",
            f"假如你在完成{task}时第一次做错了，你通常会怎么办？",
            f"看过老师示范以后，你愿意自己完成一个{project}吗？你更喜欢自己试、跟着一步一步做，还是需要别人多帮一会儿？",
            "平时学习新东西时，你通常什么时候开始？大约能专心多久？学完以后会不会再看一遍？",
        ]
    time_example = "工作日每天四十五分钟，周末一到两小时，大多数任务能按计划完成" if stage == 4 else "工作日每天三十分钟，周末一小时，大多数任务能完成"
    return [
        f"在正式开始本年级的{subject}学习前，你接触过{related}中的哪些内容？请说说做过什么；如果从未接触过，直接说明即可。",
        f"接下来学习{subject}，你每周大约能安排多少时间？过去一段时间里，你通常能按计划完成学习任务吗？",
        f"学习{subject}时，{interests}中哪些内容更吸引你？你更愿意通过视频、图示、讲解、练习还是动手任务来学习？",
        f"假如你在完成{task}时出现错误，你通常怎样找到原因，并确认自己已经改会了？",
        f"看过一个完整示例后，让你独立完成一个{project}，你通常能做到哪一步？哪些地方可能需要提示？",
        "平时开始一项学习任务时，你怎样安排时间、保持专注并完成复习？",
    ]


def guide_texts(stage: int, subject: str) -> list[str]:
    if stage <= 2:
        welcome = f"你好呀！这是我们第一次一起学习本年级的这门课。我是{subject}学习小助手。回答几个小问题，我就能为你准备专属的学习路线啦！"
    else:
        welcome = f"你好！这是我们第一次一起学习本年级的这门课。我会通过几个容易回答的小问题了解你的学习情况，然后自动准备{subject}当前章节的学习路径与资源。"
    texts = [welcome, *questions(stage, subject)]
    texts.extend([
        "学习资源生成时间较长，大概要十分钟以上，请耐心等待。",
        "您可以现在进入系统，等十分钟左右刷新页面或重新登录，查看学习资源情况，或者耐心等待学习资源生成完成后进入系统。",
        "暂时没有连上智能体，请点击重试。",
        "学习方案生成未完成，请从第一个问题重新开始引导。",
    ])
    # 小学首页 AI 入口提示为固定文案，也使用同一持久缓存目录。
    if stage == 1 and subject == SUBJECTS[0]:
        texts.append("点我说话，问AI小助手")
    if stage == 2 and subject == SUBJECTS[0]:
        texts.append("点我和AI对话，可以进行功课辅导哦！")
    if stage == 1:
        texts.append(f"你好呀，我是你的{subject}AI小助手。你可以点麦克风和我说话，也可以打字问我。")
    if stage in (1, 2):
        texts.extend([
            "当前问题未能给出答案，请补充更具体的问题，或者稍后重试。",
            "这个浏览器暂时不能语音识别，你可以打字问我。",
            "没有听清楚，再试一次吧。",
        ])
    if stage <= 2:
        resource_text = "绘本和练习小游戏" if stage == 1 else "教学视频和配套练习"
        texts.append(f"回答收到了！我正在为你准备专属的学习路线和{resource_text}。")
    else:
        texts.append("收到。我会在后台依次生成画像、规划完整章节路径、规划并生成学习资源。学习资源生成时间较长，大概要十分钟以上，请耐心等待。")
    return list(dict.fromkeys(texts))


def normalized_volume(volume: float = 1.0) -> int:
    return round(max(0.0, min(1.0, volume)) * 50 + 50)


def cache_key(text: str, stage: int, model: str, voice: str, rate: float, pitch: float, volume: float) -> str:
    return "\0".join([str(stage), model.strip(), voice.strip(), str(rate), str(pitch), str(normalized_volume(volume)), "profile_onboarding", text])


def cache_path(cache_dir: Path, key: str, model: str) -> Path:
    suffix = ".mp3" if model.startswith("cosyvoice-") else ".wav"
    return cache_dir / (hashlib.sha256(key.encode("utf-8")).hexdigest() + suffix)


def command(action: str, task_id: str) -> dict:
    return {"header": {"action": action, "task_id": task_id, "streaming": "duplex"}}


async def synthesize_cosy(endpoint: str, api_key: str, text: str, model: str, voice: str, rate: float, pitch: float, volume: float) -> bytes:
    task_id = str(uuid.uuid4())
    params = {"text_type": "PlainText", "voice": voice, "format": "mp3", "sample_rate": 22050, "volume": normalized_volume(volume), "rate": rate, "pitch": pitch, "enable_ssml": False}
    run = command("run-task", task_id)
    run["payload"] = {"task_group": "audio", "task": "tts", "function": "SpeechSynthesizer", "model": model, "parameters": params, "input": {}}
    async with websockets.connect(endpoint, additional_headers={"Authorization": f"Bearer {api_key}", "X-DashScope-DataInspection": "enable"}, open_timeout=30, close_timeout=10, max_size=None) as ws:
        await ws.send(json.dumps(run, ensure_ascii=False))
        audio = bytearray()
        async for message in ws:
            if isinstance(message, bytes):
                audio.extend(message)
                continue
            payload = json.loads(message)
            event = payload.get("header", {}).get("event", "")
            if event == "task-started":
                cont = command("continue-task", task_id)
                cont["payload"] = {"input": {"text": text}}
                finish = command("finish-task", task_id)
                finish["payload"] = {"input": {}}
                await ws.send(json.dumps(cont, ensure_ascii=False))
                await ws.send(json.dumps(finish, ensure_ascii=False))
            elif event == "task-failed":
                raise RuntimeError(payload.get("header", {}).get("error_message", "CosyVoice synthesis failed"))
            elif event == "task-finished":
                if not audio:
                    raise RuntimeError("CosyVoice returned empty audio")
                return bytes(audio)
    raise RuntimeError("CosyVoice connection closed before completion")


def pcm_to_wav(pcm: bytes, sample_rate: int = 24000) -> bytes:
    import struct
    channels, bits = 1, 16
    byte_rate = sample_rate * channels * bits // 8
    block_align = channels * bits // 8
    header = b"RIFF" + struct.pack("<I", 36 + len(pcm)) + b"WAVEfmt " + struct.pack("<IHHIIHH", 16, 1, channels, sample_rate, byte_rate, block_align, bits) + b"data" + struct.pack("<I", len(pcm))
    return header + pcm


async def synthesize_qwen(endpoint: str, api_key: str, text: str, model: str, voice: str) -> bytes:
    task_endpoint = endpoint + ("&" if "?" in endpoint else "?") + "model=" + model
    async with websockets.connect(task_endpoint, additional_headers={"Authorization": f"Bearer {api_key}"}, open_timeout=30, close_timeout=10, max_size=None) as ws:
        event = {"event_id": f"event_{uuid.uuid4()}", "type": "session.update", "session": {"mode": "commit", "voice": voice, "language_type": "Auto", "response_format": "pcm", "sample_rate": 24000}}
        await ws.send(json.dumps(event, ensure_ascii=False))
        audio = bytearray()
        sent = False
        async for message in ws:
            if isinstance(message, bytes):
                continue
            payload = json.loads(message)
            msg_type = payload.get("type", "")
            if msg_type in {"session.created", "session.updated"} and not sent:
                sent = True
                for kind, value in [("input_text_buffer.append", text), ("input_text_buffer.commit", None), ("session.finish", None)]:
                    item = {"event_id": f"event_{uuid.uuid4()}", "type": kind}
                    if value is not None:
                        item["text"] = value
                    await ws.send(json.dumps(item, ensure_ascii=False))
            elif msg_type == "response.audio.delta":
                delta = payload.get("delta", "")
                if delta:
                    audio.extend(base64.b64decode(delta))
            elif msg_type == "session.finished":
                if not audio:
                    raise RuntimeError("Qwen TTS returned empty audio")
                return pcm_to_wav(bytes(audio))
            elif msg_type == "error":
                raise RuntimeError(payload.get("error", {}).get("message", "Qwen TTS synthesis failed"))
    raise RuntimeError("Qwen TTS connection closed before completion")


async def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--subject", action="append", choices=SUBJECTS, help="Only prewarm the selected subject; repeatable")
    parser.add_argument("--stage", type=int, action="append", choices=[1, 2, 3, 4], help="Only prewarm the selected stage; repeatable")
    args = parser.parse_args()
    config = config_text()
    api_key = os.getenv("DASHSCOPE_API_KEY") or yaml_value(config, "api-key")
    if not api_key:
        raise SystemExit("DASHSCOPE_API_KEY is not configured")
    cosy_endpoint = yaml_value(config, "cosyvoice-endpoint", "wss://dashscope.aliyuncs.com/api-ws/v1/inference")
    qwen_endpoint = yaml_value(config, "qwen-realtime-endpoint", "wss://dashscope.aliyuncs.com/api-ws/v1/realtime")
    cache_dir = Path(os.getenv("K12_TTS_GUIDE_CACHE_DIR", str(DEFAULT_CACHE))).resolve()
    cache_dir.mkdir(parents=True, exist_ok=True)
    subjects = args.subject or SUBJECTS
    stages = args.stage or [1, 2, 3, 4]
    jobs = []
    scheduled_targets: set[Path] = set()
    for stage in stages:
        model, voice = stage_voice(config, stage)
        if not model or not voice:
            raise SystemExit(f"stage {stage} voice configuration is incomplete")
        rate, pitch = ((0.9, 1.08) if stage <= 2 else (1.0, 1.0))
        for subject in subjects:
            for text in guide_texts(stage, subject):
                key = cache_key(text, stage, model, voice, rate, pitch, 1.0)
                target = cache_path(cache_dir, key, model)
                if (not target.exists() or target.stat().st_size == 0) and target not in scheduled_targets:
                    jobs.append((stage, model, voice, rate, pitch, text, target))
                    scheduled_targets.add(target)
    print(f"profile_onboarding fixed phrases: {len(jobs)} to synthesize")
    for index, (stage, model, voice, rate, pitch, text, target) in enumerate(jobs, 1):
        try:
            if model.startswith("cosyvoice-"):
                audio = await synthesize_cosy(cosy_endpoint, api_key, text, model, voice, rate, pitch, 1.0)
            elif "tts" in model and "realtime" in model:
                audio = await synthesize_qwen(qwen_endpoint, api_key, text, model, voice)
            else:
                raise RuntimeError(f"unsupported model: {model}")
            temp = target.with_suffix(target.suffix + ".tmp")
            temp.write_bytes(audio)
            temp.replace(target)
            print(f"[{index}/{len(jobs)}] stage={stage} saved={target.name}")
        except Exception as exc:
            print(f"[{index}/{len(jobs)}] stage={stage} failed: {type(exc).__name__}: {exc}", file=sys.stderr)
            return 1
    print(f"prewarm complete: {cache_dir}")
    return 0


if __name__ == "__main__":
    raise SystemExit(asyncio.run(main()))
