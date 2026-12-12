import json
import unittest

import app


def payload(mode="demo"):
    return {
        "topic": "人工智能系统与核心要素：数据",
        "stage": 4,
        "subject": "人工智能通识",
        "resource_type": "code",
        "code_mode": mode,
        "chapter_title": "人工智能系统与核心要素",
        "path_node_title": "数据",
        "code_requirement": "用代码演示数据对智能系统的作用",
    }


def code_result(mode="demo", starter="values = [1, 2, 3]\nprint(sum(values))"):
    return json.dumps({
        "mode": mode,
        "title": "数据在人工智能系统中的作用",
        "chapter": "人工智能系统与核心要素",
        "description": "围绕数据节点完成一个简短Python任务",
        "language": "python",
        "problem": {"statement": "使用Python处理数据并输出结果"},
        "starterCode": starter,
        "completeCode": "values = [1, 2, 3]\nprint(sum(values))" if mode == "demo" else "",
        "tests": [{"name": "默认数据", "input": "", "expectedOutput": "6"}],
        "hints": ["观察列表中的数据", "尝试修改列表"],
    }, ensure_ascii=False)


class CodeContractTest(unittest.TestCase):
    def test_ai_general_is_on_python_whitelist(self):
        self.assertEqual([], app.validate_payload(payload()))

    def test_non_whitelist_subject_is_rejected(self):
        data = payload()
        data["subject"] = "数学"
        self.assertTrue(any("只允许信息科技或人工智能通识" in error
                            for error in app.validate_payload(data)))

    def test_demo_requires_complete_runnable_python(self):
        app.validate_result("code", code_result(), "demo", payload())
        invalid = json.loads(code_result())
        invalid["completeCode"] = ""
        with self.assertRaisesRegex(ValueError, "completeCode"):
            app.validate_result("code", json.dumps(invalid, ensure_ascii=False), "demo", payload())

    def test_practice_requires_student_core_code(self):
        data = payload("practice")
        with self.assertRaisesRegex(ValueError, "核心代码"):
            app.validate_result("code", code_result("practice"), "practice", data)
        app.validate_result(
            "code",
            code_result("practice", "def process(values):\n    # TODO: 完成核心数据处理\n    pass\n\nprint(process([1, 2, 3]))"),
            "practice",
            data,
        )

    def test_task_must_name_current_path_node(self):
        data = json.loads(code_result())
        data["title"] = "人工智能系统练习"
        data["description"] = "完成一个简短Python任务"
        data["problem"]["statement"] = "输出结果"
        with self.assertRaisesRegex(ValueError, "路径节点"):
            app.validate_result("code", json.dumps(data, ensure_ascii=False), "demo", payload())


if __name__ == "__main__":
    unittest.main()
