import json
import os
import sys
from pathlib import Path
from typing import Any, Dict
from urllib.parse import urljoin

import requests


SCRIPT_DIR = Path(__file__).resolve().parent
SAMPLE_REQUEST_PATH = SCRIPT_DIR / "sample_request.json"
DOWNLOAD_DIR = Path(
    os.getenv("CONTENT_CHECK_DOWNLOAD_DIR", SCRIPT_DIR / "downloads")
)

BASE_URL = os.getenv("CONTENT_CHECK_BASE_URL", "http://127.0.0.1:5000").rstrip("/")
API_KEY = os.getenv("DEEPSEEK_API_KEY", "")


def load_sample_payload() -> Dict[str, Any]:
    with SAMPLE_REQUEST_PATH.open("r", encoding="utf-8") as file:
        return json.load(file)


def print_section(title: str) -> None:
    print("\n" + "=" * 20 + f" {title} " + "=" * 20)


def check_response(resp: requests.Response, name: str) -> Dict[str, Any]:
    print(f"{name} status_code: {resp.status_code}")
    try:
        data = resp.json()
    except ValueError:
        data = None

    if data is not None:
        print(json.dumps(data, ensure_ascii=False, indent=2))
    else:
        print(resp.text)

    resp.raise_for_status()
    return data if data is not None else {}


def ensure_api_key(payload: Dict[str, Any]) -> Dict[str, Any]:
    request_payload = dict(payload)
    if API_KEY:
        request_payload["api_key"] = API_KEY
    return request_payload


def resolve_download_url(download_url: str) -> str:
    if not download_url:
        raise ValueError("接口没有返回 download_url，无法下载审核文件")
    return urljoin(f"{BASE_URL}/", download_url.lstrip("/"))


def download_generated_file(download_url: str) -> Path:
    DOWNLOAD_DIR.mkdir(parents=True, exist_ok=True)

    absolute_url = resolve_download_url(download_url)
    filename = Path(absolute_url.split("?", 1)[0]).name or "generated_content_check.json"
    local_path = DOWNLOAD_DIR / filename

    with requests.get(absolute_url, timeout=180, stream=True) as resp:
        print(f"GET {absolute_url} status_code: {resp.status_code}")
        resp.raise_for_status()
        with local_path.open("wb") as file:
            for chunk in resp.iter_content(chunk_size=8192):
                if chunk:
                    file.write(chunk)

    return local_path


def validate_generated_file(file_path: Path) -> None:
    if not file_path.exists():
        raise FileNotFoundError(f"未找到生成的审核文件: {file_path}")

    file_size = file_path.stat().st_size
    if file_size <= 0:
        raise ValueError(f"审核文件为空: {file_path}")

    data = json.loads(file_path.read_text(encoding="utf-8"))
    if not isinstance(data, dict) or not isinstance(data.get("risk_items"), list):
        raise ValueError(f"审核文件结构异常: {file_path}")

    print(f"\n已下载审核文件: {file_path}")
    print(f"文件大小: {file_size} bytes")
    print(f"风险项数量: {len(data['risk_items'])}")


def test_health() -> None:
    print_section("健康检查")
    resp = requests.get(f"{BASE_URL}/health", timeout=30)
    check_response(resp, "GET /health")


def test_prompt_preview(payload: Dict[str, Any]) -> None:
    print_section("提示词预览")
    resp = requests.post(
        f"{BASE_URL}/api/content-check/prompt-preview",
        json=payload,
        timeout=30,
    )
    data = check_response(resp, "POST /api/content-check/prompt-preview")
    print("\nuser_prompt 预览长度:", len(data.get("user_prompt", "")))


def test_generate(payload: Dict[str, Any]) -> None:
    print_section("生成内容审核")
    resp = requests.post(
        f"{BASE_URL}/api/content-check/generate",
        json=ensure_api_key(payload),
        timeout=120,
    )
    data = check_response(resp, "POST /api/content-check/generate")
    result = data.get("result", "")
    print("\n生成结果前 900 字:\n")
    print(result[:900])


def test_generate_structured(payload: Dict[str, Any]) -> None:
    print_section("生成结构化内容审核")
    resp = requests.post(
        f"{BASE_URL}/api/content-check/generate-structured",
        json=ensure_api_key(payload),
        timeout=180,
    )
    data = check_response(resp, "POST /api/content-check/generate-structured")
    plan = data.get("content_check", {})
    print("\n结构化结果标题:", plan.get("title", ""))


def test_generate_file(payload: Dict[str, Any]) -> None:
    print_section("生成审核文件")
    request_payload = ensure_api_key(payload)
    print("\n本次请求字段:")
    print(json.dumps(request_payload, ensure_ascii=False, indent=2))

    resp = requests.post(
        f"{BASE_URL}/api/content-check/generate-file",
        json=request_payload,
        timeout=180,
    )
    data = check_response(resp, "POST /api/content-check/generate-file")

    print("\n服务端文件路径:")
    print(data.get("file_path", ""))

    local_file = download_generated_file(data.get("download_url", ""))
    validate_generated_file(local_file)


def main() -> int:
    print(f"测试服务地址: {BASE_URL}")
    print(f"示例请求文件: {SAMPLE_REQUEST_PATH}")
    print(f"下载目录: {DOWNLOAD_DIR}")
    payload = load_sample_payload()

    try:
        test_health()
        test_prompt_preview(payload)

        if API_KEY:
            test_generate(payload)
            test_generate_structured(payload)
            test_generate_file(payload)
        else:
            print_section("跳过生成接口")
            print("未检测到环境变量 DEEPSEEK_API_KEY，已跳过真实生成测试。")
            print("如需测试真实生成，请先设置：")
            print('PowerShell: $env:DEEPSEEK_API_KEY="你的密钥"')
    except requests.RequestException as exc:
        print("\n请求失败:", exc)
        return 1
    except FileNotFoundError as exc:
        print(f"\n文件错误: {exc}")
        return 1
    except json.JSONDecodeError as exc:
        print("\nJSON 格式错误:", exc)
        return 1
    except ValueError as exc:
        print("\n结果校验失败:", exc)
        return 1

    print_section("测试完成")
    print("所有已执行测试通过。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
