import json
import unittest
from unittest.mock import patch

import app


def payload(stage=3, subject="人工智能通识", course_name="人工智能系统与核心要素"):
    return {
        "student_profile": "喜欢动手实践",
        "course_name": course_name,
        "target_knowledge_points": "数据、算法、模型",
        "learning_objectives": "完成章节学习",
        "stage": stage,
        "subject": subject,
        "preferred_resources": ["ppt", "mindmap", "video", "animation", "quiz", "code"],
        "learning_path_nodes": [
            {"nodeId": 1, "knowledgePoint": "数据", "resourceType": "ppt"}
        ],
    }


class ResourceTypeContractTest(unittest.TestCase):
    def test_junior_ai_non_programming_chapter_still_requires_code(self):
        allowed = app.allowed_resource_types(payload())
        self.assertEqual(("ppt", "mindmap", "video", "animation", "quiz", "code"), allowed)
        self.assertNotIn("doc", allowed)
        self.assertIn("code", allowed)

    def test_junior_programming_chapter_allows_code(self):
        data = payload(course_name="Python 编程基础")
        data["preferred_resources"].append("code")
        self.assertIn("code", app.allowed_resource_types(data))
        self.assertEqual([], app.validate_payload(data))

    def test_senior_ai_non_programming_whitelist_allows_code_but_rejects_doc(self):
        data = payload(stage=4, course_name="人工智能概念与发展")
        self.assertEqual(("ppt", "mindmap", "video", "animation", "quiz", "code"), app.allowed_resource_types(data))
        data["preferred_resources"] = ["ppt", "doc", "code"]
        errors = app.validate_payload(data)
        self.assertTrue(any("高中资源类型只能是" in error for error in errors))

    def test_senior_missing_learning_resource_is_repaired_inside_same_node(self):
        data = payload(stage=4, course_name="神经网络与深度学习")
        data["learning_path_nodes"] = [
            {"nodeId": 1, "knowledgePoint": "模型可解释性", "resourceType": "quiz"}
        ]
        content = json.dumps({"resource_sequence": [
            {"path_node_id": 1, "type": "quiz", "topic": "模型可解释性", "title": "模型可解释性测试"},
            {"path_node_id": 1, "type": "code", "topic": "模型可解释性", "title": "特征重要性演试"},
        ]}, ensure_ascii=False)

        sequence = app.normalize_stage4_sequence(content, data)

        self.assertTrue(sequence)
        self.assertTrue(any(item["path_node_id"] == 1 and item["type"] in {
            "ppt", "mindmap", "video", "animation"
        } for item in sequence))
        self.assertTrue(all(item["path_node_id"] == 1 for item in sequence))

    def test_senior_repair_does_not_allow_illegal_resource_type(self):
        data = payload(stage=4, course_name="神经网络与深度学习")
        content = json.dumps({"resource_sequence": [
            {"path_node_id": 1, "type": "doc", "topic": "数据", "title": "讲义"},
            {"path_node_id": 1, "type": "quiz", "topic": "数据", "title": "练习"},
        ]}, ensure_ascii=False)
        self.assertEqual([], app.normalize_stage4_sequence(content, data))

    def test_junior_sequence_rejects_doc(self):
        content = json.dumps({"resource_sequence": [
            {"type": "doc", "topic": "数据", "title": "讲义", "score": 0.9}
        ]}, ensure_ascii=False)
        self.assertEqual([], app.normalize_stage3_sequence(content, payload()))

    def test_junior_sequence_accepts_allowed_types(self):
        content = json.dumps({"resource_sequence": [
            {"path_node_id": 1, "type": "ppt", "topic": "数据", "title": "课件", "score": 0.9},
            {"path_node_id": 1, "type": "quiz", "topic": "数据", "title": "练习", "score": 0.85},
            {"path_node_id": 1, "type": "code", "topic": "数据", "title": "编程演试", "score": 0.82},
        ]}, ensure_ascii=False)
        sequence = app.normalize_stage3_sequence(content, payload())
        self.assertEqual(["ppt", "quiz", "code"], [item["type"] for item in sequence])
        self.assertEqual("demo", sequence[-1]["code_mode"])

    def test_ai_programming_node_marks_code_as_practice(self):
        data = payload(course_name="Python人工智能实践")
        data["learning_path_nodes"] = [
            {"nodeId": 1, "knowledgePoint": "Python数据处理", "resourceType": "code"}
        ]
        content = json.dumps({"resource_sequence": [
            {"path_node_id": 1, "type": "ppt", "topic": "Python数据处理", "title": "课件"},
            {"path_node_id": 1, "type": "code", "topic": "Python数据处理", "title": "编程练习"},
        ]}, ensure_ascii=False)
        sequence = app.normalize_stage3_sequence(content, data)
        self.assertEqual("practice", sequence[-1]["code_mode"])

    def test_path_plan_rejects_disallowed_resource_type(self):
        data = payload()
        data["chapter_title"] = "人工智能系统与核心要素"
        data["knowledge_points"] = ["数据"]
        error = app.validate_path_plan({"nodes": [
            {"title": "数据", "knowledge_point": "数据", "resource_type": "doc"}
        ]}, data)
        self.assertIn("resource_type 只能是", error)

    def test_junior_endpoint_retries_illegal_model_type(self):
        illegal = json.dumps({"resource_sequence": [
            {"type": "doc", "topic": "数据", "title": "讲义", "score": 0.9}
        ]}, ensure_ascii=False)
        corrected = json.dumps({"resource_sequence": [
            {"path_node_id": 1, "type": "ppt", "topic": "数据", "title": "课件", "score": 0.9},
            {"path_node_id": 1, "type": "quiz", "topic": "数据", "title": "练习", "score": 0.85},
            {"path_node_id": 1, "type": "code", "topic": "数据", "title": "编程演试", "score": 0.82},
        ]}, ensure_ascii=False)
        model_results = [
            {"content": illegal, "model": "test-model", "usage": {}},
            {"content": corrected, "model": "test-model", "usage": {}},
        ]
        with patch("app.call_deepseek", side_effect=model_results) as model_call:
            response = app.app.test_client().post("/api/resource-planner/generate", json=payload())
        self.assertEqual(200, response.status_code)
        self.assertEqual(2, model_call.call_count)
        self.assertEqual(["ppt", "quiz", "code"], [
            item["type"] for item in response.get_json()["resource_sequence"]
        ])

    def test_multiple_nodes_reject_single_learning_resource_type(self):
        data = payload()
        data["learning_path_nodes"] = [
            {"nodeId": 1, "knowledgePoint": "数据", "resourceType": "ppt"},
            {"nodeId": 2, "knowledgePoint": "算法", "resourceType": "ppt"},
        ]
        content = json.dumps({"resource_sequence": [
            {"path_node_id": 1, "type": "ppt", "topic": "数据", "title": "数据课件", "score": 0.9},
            {"path_node_id": 1, "type": "quiz", "topic": "数据", "title": "数据练习", "score": 0.85},
            {"path_node_id": 2, "type": "ppt", "topic": "算法", "title": "算法课件", "score": 0.88},
            {"path_node_id": 2, "type": "quiz", "topic": "算法", "title": "算法练习", "score": 0.82},
            {"path_node_id": 2, "type": "code", "topic": "算法", "title": "算法编程演试", "score": 0.8},
        ]}, ensure_ascii=False)
        self.assertEqual([], app.normalize_stage3_sequence(content, data))

    def test_multiple_nodes_accept_diverse_learning_resource_types(self):
        data = payload()
        data["learning_path_nodes"] = [
            {"nodeId": 1, "knowledgePoint": "数据", "resourceType": "ppt"},
            {"nodeId": 2, "knowledgePoint": "算法", "resourceType": "video"},
        ]
        content = json.dumps({"resource_sequence": [
            {"path_node_id": 1, "type": "ppt", "topic": "数据", "title": "数据课件", "score": 0.9},
            {"path_node_id": 1, "type": "quiz", "topic": "数据", "title": "数据练习", "score": 0.85},
            {"path_node_id": 2, "type": "video", "topic": "算法", "title": "算法视频", "score": 0.88},
            {"path_node_id": 2, "type": "quiz", "topic": "算法", "title": "算法练习", "score": 0.82},
            {"path_node_id": 2, "type": "code", "topic": "算法", "title": "算法编程演试", "score": 0.8},
        ]}, ensure_ascii=False)
        sequence = app.normalize_stage3_sequence(content, data)
        self.assertEqual(["ppt", "quiz", "video", "quiz", "code"], [item["type"] for item in sequence])

    def test_ai_chapter_rejects_plan_without_code_demo(self):
        content = json.dumps({"resource_sequence": [
            {"path_node_id": 1, "type": "ppt", "topic": "数据", "title": "课件", "score": 0.9},
            {"path_node_id": 1, "type": "quiz", "topic": "数据", "title": "练习", "score": 0.85},
        ]}, ensure_ascii=False)
        self.assertEqual([], app.normalize_stage3_sequence(content, payload()))


if __name__ == "__main__":
    unittest.main()
