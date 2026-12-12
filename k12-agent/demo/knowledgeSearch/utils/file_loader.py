import os
import subprocess
import xml.etree.ElementTree as ET
from zipfile import ZipFile


def load_txt(file_path: str) -> str:
    with open(file_path, "r", encoding="utf-8", errors="ignore") as f:
        return f.read()


def load_pdf(file_path: str) -> str:
    try:
        from pypdf import PdfReader
    except ImportError as exc:
        raise ImportError("请先安装 pypdf，再处理 PDF 文件") from exc

    reader = PdfReader(file_path)
    texts = []

    for page in reader.pages:
        text = page.extract_text()
        if text:
            texts.append(text)

    return "\n".join(texts)


def load_docx(file_path: str) -> str:
    try:
        from docx import Document
    except ImportError as exc:
        raise ImportError("请先安装 python-docx，再处理 DOCX 文件") from exc

    doc = Document(file_path)
    texts = []

    for para in doc.paragraphs:
        if para.text.strip():
            texts.append(para.text.strip())

    return "\n".join(texts)


def load_pptx(file_path: str) -> str:
    """Extract visible text from a PPTX without requiring PowerPoint."""
    texts = []
    with ZipFile(file_path) as archive:
        slide_names = sorted(
            name for name in archive.namelist()
            if name.startswith("ppt/slides/slide") and name.endswith(".xml")
        )
        for index, name in enumerate(slide_names, start=1):
            root = ET.fromstring(archive.read(name))
            slide_text = [node.text.strip() for node in root.iter() if node.tag.endswith("}t") and node.text and node.text.strip()]
            if slide_text:
                texts.append(f"第{index}页：" + "；".join(slide_text))
    return "\n".join(texts)


def load_ppt(file_path: str) -> str:
    """Keep legacy PPT files searchable even when no Office converter is installed."""
    filename = os.path.basename(file_path)
    return (
        f"旧版 PowerPoint 课件：{filename}\n"
        "该文件可作为当前章节的补充课件使用；检索时请结合文件名、课程章节和上传时填写的知识点。"
    )


def load_video(file_path: str) -> str:
    """Index searchable video metadata and sidecar captions when available."""
    base, _ = os.path.splitext(file_path)
    caption_parts = []
    for suffix in (".srt", ".vtt", ".txt", ".md"):
        caption_path = base + suffix
        if os.path.exists(caption_path):
            caption_parts.append(load_txt(caption_path))

    metadata = []
    try:
        result = subprocess.run(
            ["ffprobe", "-v", "quiet", "-show_entries", "format=duration:format_tags=title,comment", "-of", "json", file_path],
            check=False,
            capture_output=True,
            text=True,
            timeout=15,
        )
        if result.stdout.strip():
            metadata.append(result.stdout.strip())
    except (FileNotFoundError, subprocess.SubprocessError):
        metadata.append("未安装 ffprobe，仅按文件名和附带字幕检索。")

    filename = os.path.basename(file_path)
    return "\n".join([f"视频文件：{filename}", *metadata, *caption_parts]).strip()


def load_file(file_path: str) -> str:
    ext = os.path.splitext(file_path)[-1].lower()

    if ext in [".txt", ".md"]:
        return load_txt(file_path)

    if ext == ".pdf":
        return load_pdf(file_path)

    if ext == ".docx":
        return load_docx(file_path)

    if ext == ".pptx":
        return load_pptx(file_path)

    if ext == ".ppt":
        return load_ppt(file_path)

    if ext in [".mp4", ".webm", ".mov", ".m4v", ".avi", ".mkv"]:
        return load_video(file_path)

    raise ValueError(f"暂不支持该文件类型: {ext}")
