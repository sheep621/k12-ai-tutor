# 内容安全审核智能体 Flask 服务

这是一个基于 Flask 封装的“安全审核智能体”服务，使用 DeepSeek 大模型根据待审核内容、相关依据和教学场景生成审核结论，也支持输出结构化 JSON 并保存到本地。

## 功能说明

- 接收内容类型、待审核内容、相关依据、目标受众和审核重点等信息
- 生成适合教学场景的内容审核文本结果
- 生成结构化审核 JSON，包含审核结论、风险点、修订建议和可直接输出版本
- 将结构化结果直接保存为本地 `.json` 文件
- 提供提示词预览接口，方便联调和上层系统接入

## 安装依赖

```powershell
pip install -r requirements.txt
```

## 环境变量

```powershell
$env:DEEPSEEK_API_KEY="your_deepseek_api_key_here"
$env:DEEPSEEK_MODEL="deepseek-v4-pro"
```

可选：

```powershell
$env:DEEPSEEK_API_URL="https://api.deepseek.com/chat/completions"
$env:PORT="5000"
$env:CONTENT_CHECK_OUTPUT_DIR="./output"
```

## 启动服务

```powershell
python app.py
```

默认地址：

```text
http://127.0.0.1:5000
```

## 接口列表

### 1. 健康检查

`GET /health`

### 2. 提示词预览

`POST /api/content-check/prompt-preview`

### 3. 生成内容审核

`POST /api/content-check/generate`

### 4. 生成结构化内容审核

`POST /api/content-check/generate-structured`

### 5. 直接生成审核文件

`POST /api/content-check/generate-file`

成功后会返回：

- `file_path`：本地生成的 `.json` 文件路径
- `download_url`：可下载该文件的接口路径

### 6. 下载已生成的审核文件

`GET /api/content-check/download/<filename>`

## 测试脚本

```powershell
python test_content_check.py
```

如果没有设置 `DEEPSEEK_API_KEY`，测试脚本会自动跳过真实生成接口，只测试 `/health` 和 `/prompt-preview`。
