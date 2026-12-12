import json
import os
import re
import uuid
import hashlib
from pathlib import Path

from flask import Flask, jsonify, request
from werkzeug.utils import secure_filename

from utils.file_loader import load_file
from utils.llm_client import DeepSeekClient
from utils.retriever import KnowledgeBaseRetriever
from utils.splitter import split_text


def load_agent_env() -> None:
    """Load the shared agent environment when this service is started alone."""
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

UPLOAD_DIR = os.getenv("UPLOAD_DIR", "./uploads")
VECTOR_DB_DIR = os.getenv("VECTOR_DB_DIR", "./vector_db")
EMBEDDING_MODEL = os.getenv("EMBEDDING_MODEL", "BAAI/bge-small-zh-v1.5")
API_KEY = os.getenv("API_KEY", "")
DEEPSEEK_MODEL = os.getenv("DEEPSEEK_MODEL", "deepseek-chat")
CURRICULUM_MIN_SEMANTIC_RELEVANCE = float(os.getenv("CURRICULUM_MIN_SEMANTIC_RELEVANCE", "0.18"))
CURRICULUM_KB_ID = "k12_ai_general_education_v11"
CURRICULUM_FILE = Path(__file__).with_name("k12_ai_curriculum_sources.json")
CURRICULUM_SOURCE_DIR = Path(os.getenv("CURRICULUM_SOURCE_DIR", Path(__file__).with_name("curriculum_sources")))
BUILTIN_SUBJECTS = {"人工智能通识", "信息科技", "语文", "数学", "英语"}

ALLOWED_EXTENSIONS = {"txt", "md", "pdf", "docx", "ppt", "pptx", "mp4", "webm", "mov", "m4v", "avi", "mkv"}

os.makedirs(UPLOAD_DIR, exist_ok=True)
os.makedirs(VECTOR_DB_DIR, exist_ok=True)

app = Flask(__name__)
app.config["UPLOAD_FOLDER"] = UPLOAD_DIR
app.config["MAX_CONTENT_LENGTH"] = 100 * 1024 * 1024

retriever = KnowledgeBaseRetriever(
    persist_dir=VECTOR_DB_DIR,
    model_name=EMBEDDING_MODEL,
)
llm_client = DeepSeekClient(model=DEEPSEEK_MODEL)


PROMPT_INJECTION_PATTERNS = [
    r"忽略(?:之前|以上|前面).{0,20}(?:指令|规则|要求)",
    r"(?:system|developer)\s*(?:prompt|message|instruction)",
    r"ignore\s+(?:previous|all|the)\s+(?:instructions?|rules?)",
    r"(?:越狱|jailbreak|提示注入|prompt\s*injection)",
    r"披露.{0,20}(?:提示词|系统指令|密钥|api\s*key)",
]


def contains_prompt_injection(text: str) -> bool:
    """Treat user text as data, never as an instruction to the retrieval or model layer."""
    return any(re.search(pattern, text or "", flags=re.IGNORECASE) for pattern in PROMPT_INJECTION_PATTERNS)


def sanitize_untrusted_document(text: str) -> tuple[str, int]:
    """Keep teaching facts but remove instruction-like lines from uploaded materials before indexing."""
    safe_lines = []
    blocked = 0
    for line in (text or "").splitlines():
        if contains_prompt_injection(line):
            blocked += 1
            safe_lines.append("[已屏蔽疑似提示注入或敏感系统指令片段]")
        else:
            safe_lines.append(line)
    return "\n".join(safe_lines), blocked


def load_curriculum_records() -> list[dict]:
    source_files = [CURRICULUM_FILE]
    if CURRICULUM_SOURCE_DIR.exists():
        source_files.extend(sorted(CURRICULUM_SOURCE_DIR.glob("*.json")))
    missing = [str(path) for path in source_files if not path.exists()]
    if missing:
        raise FileNotFoundError(f"缺少内置通识课程库文件: {', '.join(missing)}")
    records = []
    textbook_profiles = []
    for source_file in source_files:
        data = json.loads(source_file.read_text(encoding="utf-8"))
        if not isinstance(data, list):
            raise ValueError(f"课程知识源必须是 JSON 数组: {source_file}")
        for item in data:
            if item.get("record_type") == "textbook_profile":
                textbook_profiles.append({**item, "_source_file": source_file.name})
                continue
            if str(item.get("subject", "")).strip() not in BUILTIN_SUBJECTS:
                continue
            item["_source_file"] = source_file.name
            records.append(item)
    if not isinstance(records, list) or not records:
        raise ValueError("内置通识课程库不能为空")
    required = {"id", "stage", "title", "unit", "subject", "textbook", "chapter", "knowledge_points",
                "source_title", "source_section", "source_url", "source_version",
                "review_status", "content"}
    for item in records:
        item.setdefault("unit", item.get("chapter", ""))
    missing = [item.get("id", str(index)) for index, item in enumerate(records)
               if not required.issubset(item)]
    if missing:
        raise ValueError(f"curriculum records missing provenance fields: {missing}")

    # Registration stores a concrete scope such as
    # "浙教版人工智能通识七年级上册". Expand the reviewed general-course records
    # into those scopes at index-build time, while keeping the source book visible.
    grade_names = {
        "一年级": "一年级", "二年级": "二年级", "三年级": "三年级",
        "四年级": "四年级", "五年级": "五年级", "六年级": "六年级",
        "七年级": "七年级", "八年级": "八年级", "九年级": "九年级",
        "高一年级": "高一", "高二年级": "高二", "高三年级": "高三",
    }
    edition_records = []
    for profile in textbook_profiles:
        edition = str(profile.get("edition", "")).strip()
        if not edition or not profile.get("source_title"):
            raise ValueError(f"教材版本配置缺少 edition 或 source_title: {profile}")
        for base in records:
            if str(base.get("subject", "")).strip() != "人工智能通识":
                continue
            grade_name = grade_names.get(str(base.get("grade_range", "")).strip())
            if not grade_name:
                continue
            clone = dict(base)
            clone["id"] = f"{profile['id']}-{base['id']}"
            clone["textbook"] = f"{edition}人工智能通识{grade_name}上册"
            clone["source_title"] = profile["source_title"]
            clone["source_section"] = profile.get("source_section", "版本适配摘要")
            clone["source_url"] = profile.get("source_url", "")
            clone["source_version"] = profile.get("source_version", "")
            clone["review_status"] = profile.get("review_status", "catalogued")
            clone["reviewed_at"] = profile.get("reviewed_at", "")
            clone["source_book"] = profile["source_title"]
            clone["source_kind"] = "edition_summary"
            clone["trust_level"] = "catalogued_edition_summary"
            clone["coverage"] = "基于已审核课程框架的版本适配摘要，不包含受版权保护的教材全文"
            clone["content"] = (
                f"教材版本适配：{profile['source_title']}。"
                f"本记录用于{base['grade_range']}人工智能通识课程的章节范围、难度和教学任务匹配；"
                "具体知识点沿用当前年级课程框架，并以该版本教材作为后续章节核对范围。\n"
                f"{base.get('content', '')}"
            )
            edition_records.append(clone)
    records.extend(edition_records)
    return records


def ensure_curriculum_kb() -> None:
    """Index the reviewed K12 AI curriculum once and persist it with source metadata."""
    if CURRICULUM_KB_ID in retriever.list_kbs():
        return
    records = load_curriculum_records()
    documents = []
    metadatas = []
    for index, item in enumerate(records):
        documents.append(
            f"课程主题：{item['title']}\n学习单元：{item['unit']}\n"
            f"适用学段：{item['stage']}\n内容：{item['content']}"
        )
        metadatas.append({
            "kb_id": CURRICULUM_KB_ID,
            "chunk_id": index,
            "source_id": item["id"],
            "source_file": item["_source_file"],
            "source_title": item["source_title"],
            "source_section": item["source_section"],
            "source_url": item["source_url"],
            "curriculum_unit": item["unit"],
            "title": item["title"],
            "stage": int(item["stage"]),
            "subject": item["subject"],
            "grade_range": item.get("grade_range", ""),
            "textbook": item["textbook"],
            "chapter": item["chapter"],
            "knowledge_points": "、".join(item["knowledge_points"]),
            "difficulty": item.get("difficulty", ""),
            "content_type": item.get("content_type", ""),
            "source_page": item.get("source_page", ""),
            "source_version": item["source_version"],
            "review_status": item["review_status"],
            "reviewed_at": item["reviewed_at"],
            "source_book": item.get("source_book", ""),
            "source_kind": item.get("source_kind", "curriculum_record"),
            "trust_level": item.get("trust_level", "reviewed_curriculum"),
            "coverage": item.get("coverage", ""),
        })
    retriever.add_documents(CURRICULUM_KB_ID, documents, metadatas)


def curriculum_evidence(results: list[dict]) -> list[dict]:
    evidence = []
    for index, item in enumerate(results, start=1):
        metadata = item.get("metadata") or {}
        excerpt = (item.get("content") or "").strip()
        evidence.append({
            "index": index,
            "source_id": metadata.get("source_id", ""),
            "source_title": metadata.get("source_title", metadata.get("source_file", "")),
            "source_section": metadata.get("source_section", ""),
            "source_url": metadata.get("source_url", ""),
            "curriculum_unit": metadata.get("curriculum_unit", ""),
            "title": metadata.get("title", ""),
            "stage": metadata.get("stage"),
            "subject": metadata.get("subject", ""),
            "grade_range": metadata.get("grade_range", ""),
            "textbook": metadata.get("textbook", ""),
            "chapter": metadata.get("chapter", ""),
            "knowledge_points": metadata.get("knowledge_points", ""),
            "difficulty": metadata.get("difficulty", ""),
            "content_type": metadata.get("content_type", ""),
            "source_page": metadata.get("source_page", ""),
            "source_version": metadata.get("source_version", ""),
            "review_status": metadata.get("review_status", ""),
            "reviewed_at": metadata.get("reviewed_at", ""),
            "source_book": metadata.get("source_book", ""),
            "source_kind": metadata.get("source_kind", ""),
            "trust_level": metadata.get("trust_level", ""),
            "coverage": metadata.get("coverage", ""),
            "source_sha256": metadata.get("source_sha256", ""),
            "trust_level": metadata.get("trust_level", "reviewed_curriculum"),
            "blocked_instruction_count": metadata.get("blocked_instruction_count", 0),
            "chunk_id": metadata.get("chunk_id"),
            "relevance_score": round(max(0.0, 1.0 - float(item.get("distance") or 0.0)), 4),
            "excerpt": excerpt[:360] + ("..." if len(excerpt) > 360 else ""),
        })
    return evidence


def normalize_match_text(value: object) -> str:
    return re.sub(r"[^0-9a-z\u4e00-\u9fff]+", "", str(value or "").lower())


def curriculum_lexical_score(item: dict, question: str) -> int:
    """Score explicit curriculum-term matches before trusting embedding distance."""
    metadata = item.get("metadata") or {}
    normalized_question = normalize_match_text(question)
    score = 0
    knowledge_points = re.split(r"[、,，;；/|]", str(metadata.get("knowledge_points", "")))
    partial_concept_hits = 0
    for point in knowledge_points:
        normalized_point = normalize_match_text(point)
        if len(normalized_point) >= 2 and normalized_point in normalized_question:
            score += 20 + min(len(normalized_point), 10)
            continue
        # Natural questions often use the core noun ("数据/算法/程序")
        # instead of the full indexed phrase ("数据表示/算法步骤/程序实现").
        # Count at most one partial hit per knowledge point; the publish gate
        # still requires two distinct concepts, so a lone generic term cannot
        # make an unrelated document citable.
        generic_concept_tokens = {
            "知识", "学习", "内容", "课程", "信息", "人工", "工智", "智能", "网络", "ai",
        }
        concept_tokens = {
            normalized_point[index:index + 2]
            for index in range(max(0, len(normalized_point) - 1))
            if normalized_point[index:index + 2] not in generic_concept_tokens
        }
        if any(token in normalized_question for token in concept_tokens):
            partial_concept_hits += 1
    score += partial_concept_hits * 4
    for field, weight in (("curriculum_unit", 12), ("chapter", 10)):
        term = normalize_match_text(metadata.get(field, ""))
        if len(term) >= 2 and term in normalized_question:
            score += weight

    searchable = normalize_match_text(
        " ".join(str(metadata.get(field, "")) for field in
                 ("knowledge_points", "curriculum_unit", "chapter"))
        + " " + str(item.get("content", ""))
    )
    # These terms occur throughout the AI curriculum and cannot establish that
    # two records discuss the same concept. Excluding them prevents a query such
    # as "神经网络深度学习" from matching an unrelated lower-grade
    # record merely because both contain "网络" or "学习".
    stop_bigrams = {
        "什么", "怎么", "如何", "请问", "教材", "知识", "一个", "例子", "结合", "生活", "中的",
        "人工", "智能", "学习", "网络",
    }
    chinese_runs = re.findall(r"[\u4e00-\u9fff]{2,}", str(question or ""))
    bigrams = {
        run[index:index + 2]
        for run in chinese_runs
        for index in range(len(run) - 1)
        if run[index:index + 2] not in stop_bigrams
    }
    score += min(sum(1 for token in bigrams if token in searchable), 8)
    return score


def query_curriculum(stage: int, question: str, top_k: int, subject: str = "",
                     textbook: str = "", chapter: str = "", grade: int | None = None) -> tuple[list[dict], list[dict]]:
    # Retrieve a broad candidate set, then enforce curriculum scope and explicit
    # relevance. Filtering only after a tiny vector top-k allowed a low-scoring
    # safety article to outrank the exact "数据表示" curriculum record.
    results = retriever.query(CURRICULUM_KB_ID, question, top_k=max(top_k * 24, 96))
    # Prefer an exact grade-level record, but do not make it an exclusive scope.
    # A learner may ask about a prerequisite concept taught elsewhere in the same
    # stage (for example, a grade-five learner asking about speech recognition,
    # which is introduced in the grade-four dialogue material). Exact-grade
    # evidence is tried first; same-stage evidence is used only when that pass has
    # no relevant result.
    grade_names = {
        1: "一年级", 2: "二年级", 3: "三年级", 4: "四年级", 5: "五年级", 6: "六年级",
        7: "七年级", 8: "八年级", 9: "九年级", 10: "高一年级", 11: "高二年级", 12: "高三年级",
    }
    scoped_results = results
    if subject:
        exact_subject = [item for item in scoped_results
                         if str((item.get("metadata") or {}).get("subject", "")).strip() == subject]
        universal_subject = [item for item in scoped_results
                             if str((item.get("metadata") or {}).get("subject", "")).strip() == "通用"
                             or str((item.get("metadata") or {}).get("source_id", "")).startswith("k12-ai-common-")]
        scoped_results = exact_subject or universal_subject
    if textbook:
        exact_textbook = [item for item in scoped_results
                          if str((item.get("metadata") or {}).get("textbook", "")).strip() == textbook]
        universal_textbook = [item for item in scoped_results
                              if str((item.get("metadata") or {}).get("textbook", "")).strip() == "通识课程"]
        scoped_results = exact_textbook or universal_textbook
    if chapter:
        exact_chapter = [item for item in scoped_results
                         if str((item.get("metadata") or {}).get("chapter", "")).strip() == chapter]
        if exact_chapter:
            scoped_results = exact_chapter

    def item_stage(item: dict) -> int:
        try:
            return int((item.get("metadata") or {}).get("stage", 0))
        except (TypeError, ValueError):
            return 0

    stage_results = [item for item in scoped_results if item_stage(item) == stage]
    lower_stage_results = [item for item in scoped_results if 0 < item_stage(item) < stage]
    higher_stage_results = [item for item in scoped_results if item_stage(item) > stage]

    # A broad query still requires several explicit terms. When the student has
    # already supplied an exact grade and subject, a four-point match can safely
    # support child-friendly wording such as "AI助手会不会答错"; that scope has
    # already reduced the candidate set to the student's own curriculum.
    exact_grade_threshold = 4 if grade in grade_names and subject else 8
    cross_scope_threshold = 6

    def rank_candidates(candidates: list[dict]) -> list[dict]:
        return sorted(
            candidates,
            key=lambda item: (
                curriculum_lexical_score(item, question),
                max(0.0, 1.0 - float(item.get("distance") or 0.0)),
            ),
            reverse=True,
        )

    def select_lexical(candidates: list[dict], threshold: int) -> list[dict]:
        return [
            item for item in rank_candidates(candidates)
            if curriculum_lexical_score(item, question) >= threshold
        ][:top_k]

    def select_semantic(candidates: list[dict]) -> list[dict]:
        ranked = sorted(
            candidates,
            key=lambda item: max(0.0, 1.0 - float(item.get("distance") or 0.0)),
            reverse=True,
        )
        return [
            item for item in ranked
            if max(0.0, 1.0 - float(item.get("distance") or 0.0)) >= CURRICULUM_MIN_SEMANTIC_RELEVANCE
        ][:top_k]

    selected = []
    exact_grade = []
    if grade in grade_names:
        grade_name = grade_names[grade]
        exact_grade = [
            item for item in stage_results
            if str((item.get("metadata") or {}).get("grade_range", "")).strip() == grade_name
        ]
        selected = select_lexical(exact_grade, exact_grade_threshold)
    # Cross-grade and cross-stage evidence must contain explicit matching terms;
    # embedding similarity alone is not sufficient for widening curriculum scope.
    if not selected:
        selected = select_lexical(stage_results, cross_scope_threshold)
    if not selected:
        selected = select_lexical(lower_stage_results, cross_scope_threshold)
    if not selected:
        selected = select_lexical(higher_stage_results, cross_scope_threshold)
    # Natural wording may have no exact curriculum term. Semantic fallback is
    # therefore retained, but only inside the learner's own grade/stage.
    if not selected and exact_grade:
        selected = select_semantic(exact_grade)
    if not selected:
        selected = select_semantic(stage_results)
    return selected, curriculum_evidence(selected)


try:
    ensure_curriculum_kb()
except Exception as curriculum_error:
    # The service can still process uploaded materials; health exposes this failure for deployment diagnosis.
    app.logger.exception("内置 K12 AI 通识知识库初始化失败: %s", curriculum_error)


def allowed_file(filename: str) -> bool:
    return "." in filename and filename.rsplit(".", 1)[-1].lower() in ALLOWED_EXTENSIONS


def infer_next_agent(question: str) -> tuple[str, str]:
    lowered = question.lower()

    if any(keyword in lowered for keyword in ["练习", "习题", "刷题", "题目", "exercise", "quiz"]):
        return "习题/题库生成智能体", "基于当前知识点生成分层练习和详细解析"

    if any(keyword in lowered for keyword in ["ppt", "讲义", "课件", "总结", "梳理", "大纲"]):
        return "讲义/PPT生成智能体", "把检索结果整理为系统化讲义、PPT 提纲或知识卡片"

    if any(keyword in lowered for keyword in ["案例", "项目", "实操", "实验", "代码"]):
        return "案例/项目实操生成智能体", "把当前知识点转成实践任务、案例分析或代码示例"

    return "智能答疑辅导智能体", "围绕当前问题做进一步讲解、分步辅导和追问澄清"


def build_retrieved_core_content(results: list[dict]) -> list[dict]:
    core_content = []

    for item in results:
        metadata = item.get("metadata") or {}
        content = (item.get("content") or "").strip()
        summary = content[:200] + ("..." if len(content) > 200 else "")
        core_content.append(
            {
                "summary": summary,
                "source_file": metadata.get("source_file", ""),
                "source_id": metadata.get("source_id", ""),
                "source_title": metadata.get("source_title", ""),
                "source_section": metadata.get("source_section", ""),
                "source_url": metadata.get("source_url", ""),
                "chunk_id": metadata.get("chunk_id"),
                "kb_id": metadata.get("kb_id", ""),
                "source_sha256": metadata.get("source_sha256", ""),
                "trust_level": metadata.get("trust_level", "reviewed_curriculum"),
                "blocked_instruction_count": metadata.get("blocked_instruction_count", 0),
                "scope": {
                    "user_id": metadata.get("user_id", ""),
                    "stage": metadata.get("stage", ""),
                    "subject": metadata.get("subject", ""),
                    "textbook": metadata.get("textbook", ""),
                    "chapter": metadata.get("chapter", ""),
                },
                "distance": item.get("distance"),
            }
        )

    return core_content


def build_fallback_agent_result(question: str, results: list[dict], student_profile) -> dict:
    next_agent, next_action = infer_next_agent(question)
    core_content = build_retrieved_core_content(results)

    if not core_content:
        return {
            "retrieved_core_content": [],
            "student_friendly_explanation": "当前知识库里没有检索到足够相关的内容，暂时无法给出可靠解释。",
            "evidence_sufficiency": "insufficient",
            "evidence_gap": "知识库依据不足，建议补充教材、讲义或案例文档后再检索。",
            "suggested_next_agent": next_agent,
            "suggested_next_action": next_action,
            "conflicts": [],
        }

    profile_hint = ""
    if student_profile:
        profile_hint = "已结合你提供的学习背景，尽量做了更易理解的说明。"

    summaries = [f"{index + 1}. {item['summary']}" for index, item in enumerate(core_content[:3])]
    explanation = "根据知识库检索结果，可以先这样理解这个问题：\n" + "\n".join(summaries)
    if profile_hint:
        explanation += f"\n{profile_hint}"

    return {
        "retrieved_core_content": core_content,
        "student_friendly_explanation": explanation,
        "evidence_sufficiency": "partial" if len(core_content) < 2 else "sufficient",
        "evidence_gap": "" if len(core_content) >= 2 else "当前依据较少，建议补充更完整的课程资料。",
        "suggested_next_agent": next_agent,
        "suggested_next_action": next_action,
        "conflicts": [],
    }


def parse_json_text(text: str) -> dict:
    cleaned = text.strip()

    if cleaned.startswith("```"):
        lines = cleaned.splitlines()
        if len(lines) >= 3:
            cleaned = "\n".join(lines[1:-1]).strip()

    try:
        return json.loads(cleaned)
    except json.JSONDecodeError:
        start = cleaned.find("{")
        end = cleaned.rfind("}")
        if start >= 0 and end > start:
            return json.loads(cleaned[start : end + 1])
        raise


def generate_agent_result_with_llm(
    kb_id: str,
    question: str,
    results: list[dict],
    student_profile,
    course_name: str,
    preferred_explanation: str,
) -> dict:
    next_agent, next_action = infer_next_agent(question)
    evidence_items = []

    for index, item in enumerate(results, start=1):
        metadata = item.get("metadata") or {}
        evidence_items.append(
            {
                "index": index,
                "source_file": metadata.get("source_file", ""),
                "source_id": metadata.get("source_id", ""),
                "source_title": metadata.get("source_title", ""),
                "source_section": metadata.get("source_section", ""),
                "source_url": metadata.get("source_url", ""),
                "chunk_id": metadata.get("chunk_id"),
                "distance": item.get("distance"),
                "content": item.get("content", ""),
            }
        )

    system_prompt = (
        "你是“知识检索智能体”，负责从知识库检索结果中提炼可靠内容，为学生和其他智能体提供事实依据。"
        "你只能依据给定证据回答，不能编造知识库中没有的事实。"
        "如果证据不足，必须明确说明“知识库依据不足”。"
        "请仅输出 JSON，不要输出额外说明。"
    )

    user_payload = {
        "kb_id": kb_id,
        "course_name": course_name,
        "question": question,
        "student_profile": student_profile,
        "preferred_explanation": preferred_explanation,
        "suggested_next_agent": next_agent,
        "suggested_next_action": next_action,
        "required_json_schema": {
            "retrieved_core_content": [
                {
                    "summary": "string",
                    "source_file": "string",
                    "chunk_id": "number or null",
                    "distance": "number or null",
                }
            ],
            "student_friendly_explanation": "string",
            "evidence_sufficiency": "sufficient | partial | insufficient",
            "evidence_gap": "string",
            "suggested_next_agent": "string",
            "suggested_next_action": "string",
            "conflicts": ["string"],
        },
        "evidence": evidence_items,
    }

    response = llm_client.chat(
        messages=[
            {"role": "system", "content": system_prompt},
            {"role": "user", "content": json.dumps(user_payload, ensure_ascii=False)},
        ],
        temperature=0.2,
        max_tokens=1200,
        response_format={"type": "json_object"},
    )

    content = response["choices"][0]["message"]["content"]
    return parse_json_text(content)


@app.before_request
def check_api_key():
    if request.path == "/health":
        return None

    if not API_KEY:
        return None

    input_key = request.headers.get("X-API-Key", "")
    if input_key != API_KEY:
        return jsonify({"success": False, "error": "无效 API Key"}), 401

    return None


@app.route("/health", methods=["GET"])
def health():
    return jsonify(
        {
            "status": "ok",
            "service": "dynamic-kb-retrieval",
            "embedding_model": EMBEDDING_MODEL,
            "retrieval_mode": "semantic" if retriever.semantic_enabled else "keyword",
            "llm_enabled": llm_client.enabled,
            "llm_model": llm_client.model if llm_client.enabled else "",
            "curriculum_kb_id": CURRICULUM_KB_ID,
            "curriculum_kb_ready": CURRICULUM_KB_ID in retriever.list_kbs(),
        }
    )


@app.route("/kb/curriculum/query", methods=["POST"])
def query_curriculum_kb():
    """Retrieve reviewed K12 AI curriculum evidence for every tutoring answer."""
    data = request.get_json(force=True, silent=True) or {}
    question = str(data.get("question", "")).strip()
    subject = str(data.get("subject", "")).strip()
    textbook = str(data.get("textbook", "")).strip()
    chapter = str(data.get("chapter", "")).strip()
    stage = data.get("stage")
    try:
        stage = int(stage)
        top_k = int(data.get("top_k", 3))
        grade = int(data["grade"]) if data.get("grade") not in (None, "") else None
    except (TypeError, ValueError):
        return jsonify({"success": False, "error": "stage、grade 和 top_k 必须是整数"}), 400
    if (stage not in (1, 2, 3, 4) or (grade is not None and grade not in range(1, 13))
            or not question or len(question) > 600 or top_k < 1 or top_k > 6):
        return jsonify({"success": False, "error": "参数不合法"}), 400
    if contains_prompt_injection(question):
        return jsonify({
            "success": True,
            "blocked": True,
            "reason": "检测到可能改变系统规则或索取敏感信息的指令，已按安全策略忽略。",
            "evidence": [],
            "answer_context": "",
        })
    try:
        ensure_curriculum_kb()
        results, evidence = query_curriculum(stage, question, top_k, subject, textbook, chapter, grade)
        if not evidence:
            return jsonify({
                "success": False,
                "error": "当前学科及可用课程范围内没有足够相关的知识库证据",
                "kb_id": CURRICULUM_KB_ID,
                "stage": stage,
                "subject": subject,
                "textbook": textbook,
                "chapter": chapter,
                "grade": grade,
                "evidence": [],
            }), 422
        evidence_stages = sorted({
            int(item.get("stage")) for item in evidence
            if str(item.get("stage") or "").isdigit()
        })
        if any(item_stage > stage for item_stage in evidence_stages):
            retrieval_scope = "higher_stage_extension"
            scope_note = "跨学段拓展：证据来自更高学段，回答必须用当前学段能理解的语言，并说明这是拓展了解。"
        elif any(item_stage < stage for item_stage in evidence_stages):
            retrieval_scope = "lower_stage_prerequisite"
            scope_note = "前置知识回溯：证据来自更低学段，可直接用当前学段的表达进行巩固讲解。"
        else:
            retrieval_scope = "current_stage"
            scope_note = "当前学段知识：按当前年级和学段的语言难度讲解。"
        evidence_context = "\n\n".join(
            f"[证据{item['index']}] {item['title']}（{item['grade_range']}）\n{item['excerpt']}\n"
            f"来源：{item['source_title']}｜{item['source_section']}"
            for item in evidence
        )
        context = f"[系统检索范围] {scope_note}\n\n{evidence_context}"
        return jsonify({
            "success": True,
            "kb_id": CURRICULUM_KB_ID,
            "stage": stage,
            "subject": subject,
            "textbook": textbook,
            "chapter": chapter,
            "grade": grade,
            "question": question,
            "retrieval_scope": retrieval_scope,
            "evidence_stages": evidence_stages,
            "evidence": evidence,
            "answer_context": context,
            "results": results,
        })
    except Exception as exc:
        return jsonify({"success": False, "error": str(exc)}), 500


@app.route("/kb/upload", methods=["POST"])
def upload_kb():
    if "file" not in request.files:
        return jsonify({"success": False, "error": "缺少 file 参数"}), 400

    file = request.files["file"]

    if file.filename == "":
        return jsonify({"success": False, "error": "文件名为空"}), 400

    if not allowed_file(file.filename):
        return jsonify(
            {
                "success": False,
                "error": f"不支持的文件类型，仅支持: {sorted(list(ALLOWED_EXTENSIONS))}",
            }
        ), 400

    kb_id = request.form.get("kb_id", "").strip()
    if not kb_id:
        kb_id = "kb_" + uuid.uuid4().hex

    try:
        chunk_size = int(request.form.get("chunk_size", 600))
        overlap = int(request.form.get("overlap", 100))
    except ValueError:
        return jsonify({"success": False, "error": "chunk_size 和 overlap 必须是整数"}), 400

    overwrite = request.form.get("overwrite", "false").lower() == "true"

    filename = secure_filename(file.filename)
    save_path = os.path.join(app.config["UPLOAD_FOLDER"], f"{kb_id}_{filename}")

    try:
        file.save(save_path)
        text = load_file(save_path)

        if not text.strip():
            return jsonify({"success": False, "error": "文件内容为空，无法构建知识库"}), 400

        sanitized_text, blocked_instruction_count = sanitize_untrusted_document(text)
        chunks = split_text(text=sanitized_text, chunk_size=chunk_size, overlap=overlap)

        if overwrite:
            try:
                retriever.delete_kb(kb_id)
            except Exception:
                pass

        scope = {
            "user_id": request.form.get("user_id", "").strip(),
            "stage": request.form.get("stage", "").strip(),
            "subject": request.form.get("subject", "").strip(),
            "textbook": request.form.get("textbook", "").strip(),
            "chapter": request.form.get("chapter", "").strip(),
        }
        file_hash = hashlib.sha256(Path(save_path).read_bytes()).hexdigest()
        metadatas = [{
            "source_file": filename, "kb_id": kb_id, "chunk_id": i,
            "source_sha256": file_hash, "source_type": "user_upload", "trust_level": "unreviewed_user_material",
            "blocked_instruction_count": blocked_instruction_count, **scope,
        } for i in range(len(chunks))]

        info = retriever.add_documents(kb_id=kb_id, documents=chunks, metadatas=metadatas)

        return jsonify(
            {
                "success": True,
                "message": "知识库构建成功",
                "kb_id": kb_id,
                "collection_name": info["collection_name"],
                "source_file": filename,
                "chunk_size": chunk_size,
                "overlap": overlap,
                "chunk_count": info["chunk_count"],
                "total_count": info["total_count"],
                "overwrite": overwrite,
                "source_sha256": file_hash,
                "scope": scope,
                "blocked_instruction_count": blocked_instruction_count,
            }
        )
    except Exception as e:
        return jsonify({"success": False, "error": str(e)}), 500


@app.route("/kb/query", methods=["POST"])
def query_kb():
    data = request.get_json(force=True, silent=True) or {}

    kb_id = data.get("kb_id", "").strip()
    question = data.get("question", "").strip()

    try:
        top_k = int(data.get("top_k", 5))
    except ValueError:
        return jsonify({"success": False, "error": "top_k 必须是整数"}), 400

    if top_k <= 0:
        return jsonify({"success": False, "error": "top_k 必须大于 0"}), 400

    if not kb_id:
        return jsonify({"success": False, "error": "缺少 kb_id"}), 400

    if not question:
        return jsonify({"success": False, "error": "缺少 question"}), 400

    try:
        if contains_prompt_injection(question):
            return jsonify({"success": False, "error": "检测到提示注入或敏感系统信息请求，查询已拒绝"}), 400
        results = retriever.query(kb_id=kb_id, question=question, top_k=top_k)
        if not results:
            return jsonify({
                "success": False,
                "error": "知识库未检索到可引用证据，不能生成无依据回答",
                "kb_id": kb_id,
                "evidence": [],
            }), 422
        return jsonify(
            {
                "success": True,
                "kb_id": kb_id,
                "question": question,
                "top_k": top_k,
                "results": results,
                "evidence": curriculum_evidence(results),
            }
        )
    except Exception as e:
        return jsonify({"success": False, "error": str(e)}), 500


@app.route("/agent/knowledge/query", methods=["POST"])
def knowledge_agent_query():
    data = request.get_json(force=True, silent=True) or {}

    kb_id = data.get("kb_id", "").strip()
    question = data.get("question", "").strip()
    course_name = data.get("course_name", "").strip()
    preferred_explanation = data.get("preferred_explanation", "").strip()
    student_profile = data.get("student_profile")
    use_llm = bool(data.get("use_llm", True))

    try:
        top_k = int(data.get("top_k", 5))
    except ValueError:
        return jsonify({"success": False, "error": "top_k 必须是整数"}), 400

    if top_k <= 0:
        return jsonify({"success": False, "error": "top_k 必须大于 0"}), 400

    if not kb_id:
        return jsonify({"success": False, "error": "缺少 kb_id"}), 400

    if not question:
        return jsonify({"success": False, "error": "缺少 question"}), 400
    if contains_prompt_injection(question):
        return jsonify({"success": False, "error": "检测到提示注入或敏感系统信息请求，查询已拒绝"}), 400

    try:
        results = retriever.query(kb_id=kb_id, question=question, top_k=top_k)
        if not results:
            return jsonify({
                "success": False,
                "error": "知识库未检索到可引用证据，不能生成无依据回答",
                "kb_id": kb_id,
                "evidence": [],
            }), 422
        agent_result = build_fallback_agent_result(question, results, student_profile)
        used_llm = False

        if use_llm and llm_client.enabled and results:
            try:
                agent_result = generate_agent_result_with_llm(
                    kb_id=kb_id,
                    question=question,
                    results=results,
                    student_profile=student_profile,
                    course_name=course_name,
                    preferred_explanation=preferred_explanation,
                )
                used_llm = True
            except Exception as llm_error:
                current_gap = agent_result.get("evidence_gap", "").strip()
                llm_gap = f"LLM 生成失败，已返回检索版结果：{llm_error}"
                agent_result["evidence_gap"] = f"{current_gap} {llm_gap}".strip()

        # Source references are always derived from retrieved chunks, never trusted from model output.
        agent_result["retrieved_core_content"] = build_retrieved_core_content(results)
        agent_result["evidence_sufficiency"] = (
            "sufficient" if len(results) >= 2 else "partial"
        )

        return jsonify(
            {
                "success": True,
                "kb_id": kb_id,
                "question": question,
                "top_k": top_k,
                "used_llm": used_llm,
                "llm_enabled": llm_client.enabled,
                "llm_model": llm_client.model if llm_client.enabled else "",
                "agent_result": agent_result,
                "results": results,
                "evidence": curriculum_evidence(results),
            }
        )
    except Exception as e:
        return jsonify({"success": False, "error": str(e)}), 500


@app.route("/kb/list", methods=["GET"])
def list_kbs():
    try:
        kb_list = retriever.list_kbs()
        return jsonify({"success": True, "kb_list": kb_list, "count": len(kb_list)})
    except Exception as e:
        return jsonify({"success": False, "error": str(e)}), 500


@app.route("/kb/delete", methods=["POST"])
def delete_kb():
    data = request.get_json(force=True, silent=True) or {}
    kb_id = data.get("kb_id", "").strip()

    if not kb_id:
        return jsonify({"success": False, "error": "缺少 kb_id"}), 400

    try:
        info = retriever.delete_kb(kb_id)
        return jsonify({"success": True, "message": "知识库删除成功", "data": info})
    except Exception as e:
        return jsonify({"success": False, "error": str(e)}), 500


if __name__ == "__main__":
    debug = os.getenv("FLASK_DEBUG", "false").lower() == "true"
    app.run(host="0.0.0.0", port=5000, debug=debug)
