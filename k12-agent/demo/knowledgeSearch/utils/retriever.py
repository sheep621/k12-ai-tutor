import json
import math
import os
import re
from pathlib import Path

try:
    import chromadb
    from sentence_transformers import SentenceTransformer
except ImportError:
    chromadb = None
    SentenceTransformer = None


class KnowledgeBaseRetriever:
    def __init__(
        self,
        persist_dir: str = "./vector_db",
        model_name: str = "BAAI/bge-small-zh-v1.5"
    ):
        """
        persist_dir: ChromaDB 持久化目录
        model_name: embedding 模型名称
        """
        self.persist_dir = Path(persist_dir)
        self.persist_dir.mkdir(parents=True, exist_ok=True)
        self.semantic_enabled = chromadb is not None and SentenceTransformer is not None
        if self.semantic_enabled:
            self.client = chromadb.PersistentClient(path=persist_dir)
            self.model = SentenceTransformer(model_name)
        else:
            self.client = None
            self.model = None

    @staticmethod
    def normalize_collection_name(name: str) -> str:
        """
        Chroma collection 名称需要满足一定规则。
        这里做一个简单兜底处理。
        """
        safe = "".join(ch if ch.isalnum() or ch in ["_", "-"] else "_" for ch in name)
        if len(safe) < 3:
            safe = f"kb_{safe}"
        return safe[:63]

    def create_collection(self, kb_id: str):
        if not self.semantic_enabled:
            return self.normalize_collection_name(kb_id)
        collection_name = self.normalize_collection_name(kb_id)
        return self.client.get_or_create_collection(name=collection_name)

    def _fallback_path(self, kb_id: str) -> Path:
        return self.persist_dir / f"{self.normalize_collection_name(kb_id)}.json"

    @staticmethod
    def _tokens(text: str) -> set[str]:
        lowered = (text or "").lower()
        latin = re.findall(r"[a-z0-9_]+", lowered)
        chinese = re.findall(r"[\u4e00-\u9fff]", lowered)
        chinese_bigrams = ["".join(chinese[i:i + 2]) for i in range(max(0, len(chinese) - 1))]
        return set(latin + chinese + chinese_bigrams)

    def add_documents(
        self,
        kb_id: str,
        documents: list[str],
        metadatas: list[dict] | None = None
    ):
        if not documents:
            raise ValueError("documents 不能为空")

        if metadatas is None:
            metadatas = [{} for _ in documents]

        if not self.semantic_enabled:
            path = self._fallback_path(kb_id)
            records = []
            if path.exists():
                records = json.loads(path.read_text(encoding="utf-8"))
            records.extend(
                {"content": document, "metadata": metadata}
                for document, metadata in zip(documents, metadatas)
            )
            path.write_text(json.dumps(records, ensure_ascii=False), encoding="utf-8")
            return {
                "kb_id": kb_id,
                "collection_name": self.normalize_collection_name(kb_id),
                "chunk_count": len(documents),
                "total_count": len(records),
                "retrieval_mode": "keyword",
            }

        collection = self.create_collection(kb_id)

        embeddings = self.model.encode(
            documents,
            normalize_embeddings=True
        ).tolist()

        collection_name = self.normalize_collection_name(kb_id)
        current_count = collection.count()
        ids = [f"{collection_name}_chunk_{current_count + i}" for i in range(len(documents))]

        collection.add(
            ids=ids,
            documents=documents,
            embeddings=embeddings,
            metadatas=metadatas
        )

        return {
            "kb_id": kb_id,
            "collection_name": collection_name,
            "chunk_count": len(documents),
            "total_count": collection.count()
        }

    def query(
        self,
        kb_id: str,
        question: str,
        top_k: int = 5
    ) -> list[dict]:
        if not self.semantic_enabled:
            path = self._fallback_path(kb_id)
            if not path.exists():
                raise ValueError(f"知识库不存在: {kb_id}")
            records = json.loads(path.read_text(encoding="utf-8"))
            query_tokens = self._tokens(question)
            ranked = []
            for record in records:
                content_tokens = self._tokens(record.get("content", ""))
                overlap = len(query_tokens & content_tokens)
                denominator = math.sqrt(max(1, len(query_tokens)) * max(1, len(content_tokens)))
                score = overlap / denominator
                ranked.append((score, record))
            ranked.sort(key=lambda item: item[0], reverse=True)
            return [
                {
                    "content": record.get("content", ""),
                    "metadata": record.get("metadata") or {},
                    "distance": round(1 - score, 6),
                }
                for score, record in ranked[:max(1, top_k)]
            ]

        collection_name = self.normalize_collection_name(kb_id)
        collection = self.client.get_collection(name=collection_name)

        query_embedding = self.model.encode(
            [question],
            normalize_embeddings=True
        ).tolist()

        results = collection.query(
            query_embeddings=query_embedding,
            n_results=top_k,
            include=["documents", "metadatas", "distances"]
        )

        documents = results.get("documents", [[]])[0]
        metadatas = results.get("metadatas", [[]])[0]
        distances = results.get("distances", [[]])[0]

        output = []

        for doc, meta, distance in zip(documents, metadatas, distances):
            output.append({
                "content": doc,
                "metadata": meta,
                "distance": distance
            })

        return output

    def list_kbs(self) -> list[str]:
        if not self.semantic_enabled:
            return sorted(path.stem for path in self.persist_dir.glob("*.json"))
        collections = self.client.list_collections()
        kb_names = []
        for collection in collections:
            if hasattr(collection, "name"):
                kb_names.append(collection.name)
            else:
                kb_names.append(str(collection))
        return kb_names

    def delete_kb(self, kb_id: str):
        collection_name = self.normalize_collection_name(kb_id)
        if not self.semantic_enabled:
            path = self._fallback_path(kb_id)
            if path.exists():
                path.unlink()
            return {
                "kb_id": kb_id,
                "collection_name": collection_name,
                "deleted": True,
            }
        self.client.delete_collection(name=collection_name)
        return {
            "kb_id": kb_id,
            "collection_name": collection_name,
            "deleted": True
        }
