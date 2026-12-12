# storybookGenerator 绘本生成智能体

- **端口**: 5006
- **接口**: `POST /api/storybook/generate`
- **健康检查**: `GET /health`

## 功能

服务于 K12 全学科 AI 陪学助手，把指定学科的知识主题变成 6-8 页电子绘本。智能体先生成完整故事、统一角色设定和插画总风格，再为每页输出可复用的英文插画提示词、负向提示词、文字安全区和版式信息。

配置火山方舟的 `ARK_API_KEY` 后，智能体会通过 **Doubao-Seedream 4.5** 为每一页自动生成插画；默认 6 页绘本生成 6 张图。没有该密钥时，接口仍正常返回完整的图文排版数据，阅读器使用场景化版式和 emoji 降级展示。

## 入参

```json
{
  "topic": "曹冲称象（必填）",
  "stage": 1,
  "subject": "语文"
}
```

- `subject`: 可选学科（中文，见契约 0.1 节），缺省 `信息科技`（兼容旧调用）

## 出参

```json
{
  "title": "小狐狸认识 AI 朋友",
  "pages": [
    {
      "pageNo": 1,
      "text": "森林里住着一只爱提问的小狐狸（sen lin li zhu zhe yi zhi ai ti wen de xiao hu li）。",
      "emoji": "🦊",
      "sceneDesc": "清晨的森林，小狐狸带着放大镜出发。",
      "illustrationPrompt": "warm children's picture book illustration ... no text",
      "negativePrompt": "text, letters, watermark, blurry, scary, violence",
      "imageUrl": "https://...",
      "layout": {"template": "fullBleed", "textPosition": "bottom", "textAlign": "center", "textPanel": "paper"},
      "bgColor": "#FFF3E0"
    }
  ],
  "model": "deepseek-chat",
  "usage": {}
}
```

- 模型输出先剥离 ```json 围栏再做 JSON 解析；**解析失败时返回内置示例绘本**（HTTP 仍为 200）

## 错误

- 400：参数校验失败
- 502：无 API Key 或 DeepSeek 调用失败（后端 Java 层负责降级）

## 环境变量

必填：`DEEPSEEK_API_KEY`

可选：

- `ARK_API_KEY`：火山方舟 API Key，配置后生成真实 AI 插画；也兼容 `VOLCENGINE_ARK_API_KEY`、`DOUBAO_SEEDREAM_API_KEY` 或 `DOUBAO_API_KEY`。
- `DOUBAO_SEEDREAM_MODEL`：默认 `doubao-seedream-4-5-251128`。如方舟控制台显示的是专属推理接入点 ID，请以该 ID 覆盖此项。
- `DOUBAO_SEEDREAM_API_URL`：默认方舟 OpenAI 兼容图片接口 `https://ark.cn-beijing.volces.com/api/v3/images/generations`。
- `DOUBAO_SEEDREAM_SIZE`：默认 `2560x1440`，满足 Seedream 4.5 最低像素要求并适配横向绘本页面。
- `STORYBOOK_MAX_ILLUSTRATIONS`：每本真实插画数量，默认 `6`，可设 `0-8`；建议与绘本页数一致。
- `DOUBAO_SEEDREAM_TIMEOUT_SECONDS`：单张插画最长等待秒数，默认 `120`。
- `DEEPSEEK_MODEL`、`DEEPSEEK_API_URL`、`PORT`（默认 5006）、`HOST`、`FLASK_DEBUG`。

## 启动

```bash
pip install -r requirements.txt
python app.py
```
