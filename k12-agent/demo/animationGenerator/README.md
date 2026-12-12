# animationGenerator 教学动画生成智能体

- **端口**: 5007
- **接口**: `POST /api/animation/generate`
- **媒体下载**: `GET /api/animation/download/<filename>`
- **健康检查**: `GET /health`

## 功能

服务于 K12 全学科 AI 陪学助手。DeepSeek 先生成 5-8 步结构化讲解脚本，Pillow 再根据脚本渲染连续画面，最后由 imageio-ffmpeg 合成为不含音轨的 H.264 MP4。前端直接使用静音的原生 `<video>` 播放，不再把文字步骤冒充动画。

渲染器支持 `binary_search`、`bubble_sort`、`neural_network` 和 `generic` 四种动画类型。二分查找会真实呈现数组、目标值、`low/high/mid` 指针移动、淘汰区间淡出和同步字幕；其他未命中专用类型的主题使用通用连续动画模板。

`builtinKey` 由**本地代码规则**决定（不依赖模型输出，规则不区分学科）：

| 主题包含 | builtinKey |
|---|---|
| "排序" | `bubble_sort` |
| "神经" | `neural_network` |
| 其他（含其他学科主题） | `none`（前端用 steps 分步播放） |

## 入参

```json
{
  "topic": "冒泡排序（必填）",
  "stage": 2,
  "subject": "信息科技"
}
```

- `subject`: 可选学科（中文，见契约 0.1 节），缺省 `信息科技`（兼容旧调用）

## 出参

```json
{
  "title": "冒泡排序大冒险",
  "concept": "一句话核心概念",
  "builtinKey": "bubble_sort",
  "steps": [
    {"stepNo": 1, "narration": "旁白台词", "visual": "画面描述"}
  ],
  "animationKind": "bubble_sort",
  "mediaUrl": "/api/animation/download/xxx.mp4",
  "downloadUrl": "/api/animation/download/xxx.mp4",
  "durationSeconds": 55.53,
  "hasAudio": false,
  "renderEngine": "pillow-motion+ffmpeg",
  "model": "deepseek-chat",
  "usage": {}
}
```

- 模型输出先剥离 ```json 围栏再做 JSON 解析；解析失败时返回内置兜底脚本（HTTP 仍为 200）

## 错误

- 400：参数校验失败
- 502：无 API Key、DeepSeek 调用失败或 MP4 渲染失败。高中动画不会降级为伪动画。

## 环境变量

`DEEPSEEK_API_KEY`（必填）、`DEEPSEEK_MODEL`、`DEEPSEEK_API_URL`、`PORT`（默认 5007）、`HOST`、`FLASK_DEBUG`。FFmpeg 使用 `imageio-ffmpeg` 自带的二进制，不要求系统单独安装。

## 启动

```bash
pip install -r requirements.txt
python app.py
```
