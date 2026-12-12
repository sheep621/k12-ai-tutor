import requests


BASE_URL = "http://127.0.0.1:5000"
API_KEY = ""  # 如果服务端设置了 API_KEY，这里填写相同的值

headers = {}
if API_KEY:
    headers["X-API-Key"] = API_KEY


def upload_kb(file_path: str, kb_id: str):
    with open(file_path, "rb") as f:
        response = requests.post(
            f"{BASE_URL}/kb/upload",
            files={"file": f},
            data={
                "kb_id": kb_id,
                "chunk_size": 600,
                "overlap": 100,
                "overwrite": "true",
            },
            headers=headers,
        )
    return response.json()


def query_kb(kb_id: str, question: str, top_k: int = 5):
    response = requests.post(
        f"{BASE_URL}/kb/query",
        json={"kb_id": kb_id, "question": question, "top_k": top_k},
        headers=headers,
    )
    return response.json()


def knowledge_agent_query(
    kb_id: str,
    question: str,
    top_k: int = 5,
    course_name: str = "",
    preferred_explanation: str = "适合基础一般的本科生，尽量讲清概念和步骤",
    student_profile=None,
    use_llm: bool = True,
):
    response = requests.post(
        f"{BASE_URL}/agent/knowledge/query",
        json={
            "kb_id": kb_id,
            "question": question,
            "top_k": top_k,
            "course_name": course_name,
            "preferred_explanation": preferred_explanation,
            "student_profile": student_profile
            or {
                "major": "计算机相关专业",
                "level": "本科",
                "foundation": "基础一般",
            },
            "use_llm": use_llm,
        },
        headers=headers,
    )
    return response.json()


if __name__ == "__main__":
    print(upload_kb("Coze智能体提示词清单.md", "my_test_kb"))
    print(query_kb("my_test_kb", "学习画像智能体的提示词是什么？", top_k=5))
    print(
        knowledge_agent_query(
            "my_test_kb",
            "请解释知识检索智能体的核心职责，并给我后续学习建议",
            top_k=1,
        )
    )
