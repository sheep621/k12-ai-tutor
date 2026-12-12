# k12_ai_tutor 数据库完整导出与 Navicat 导入说明

## 1. 导出文件

完整导出文件：

D:\aproject\k12-ai-tutor\k12_ai_tutor_full_export.sql

该文件由当前 MySQL 8 数据库直接生成，包含：

- 数据库创建和字符集设置
- 所有表的 CREATE TABLE 语句
- 主键、自增字段、索引、唯一约束和检查约束
- 当前数据库中的全部数据 INSERT 语句
- 触发器、事件、存储过程（当前数据库没有时不会产生对应对象）
- utf8mb4 中文字符集设置
- 导入前的数据库重建语句

导出时使用了单事务快照，因此文件代表导出开始时数据库的完整一致状态。

## 2. 重要提醒

这个文件包含当前数据库的真实数据，包括登录账号、学习记录、资源记录和评估记录。不要将它上传到公共网盘、GitHub 或发送给无关人员。

文件开头包含：

~~~sql
DROP DATABASE IF EXISTS k12_ai_tutor;
CREATE DATABASE k12_ai_tutor ...;
USE k12_ai_tutor;
~~~

因此，在其他机器执行它会先删除同名数据库，再建立完全相同的数据库。目标机器如果已经有同名数据库，里面的数据会被覆盖。

如果目标机器中的数据需要保留，请先在 Navicat 中把数据库改名，或先导出备份，不要直接执行本文件。

## 3. 目标机器的准备条件

目标机器需要安装：

1. MySQL 8.x
2. Navicat Premium 或 Navicat for MySQL
3. 具有创建和删除数据库权限的 MySQL 账号，推荐使用 root
4. 能保存 UTF-8 中文文件的本地目录

目标机器不要求与原机器使用相同的项目路径，因为 SQL 只负责数据库。但是，资源表中的上传资源通常只保存了文件 URL，PPT、视频、图片和动画文件本身不在 SQL 中。

如果还要让资源文件也能在新机器正常播放，请另外复制：

D:\aproject\k12-ai-tutor\data\resources

复制到新机器项目的相同 data\resources 目录，并保持文件名不变。

## 4. 使用 Navicat 导入

### 4.1 启动目标机器 MySQL

1. 按 Win + R。
2. 输入 services.msc。
3. 找到 MySQL80 或当前 MySQL 服务。
4. 确认服务状态为“正在运行”。

### 4.2 建立 Navicat 连接

在 Navicat 中新建 MySQL 连接：

~~~text
主机：127.0.0.1
端口：3306
用户名：root
密码：目标机器 MySQL 的真实密码
~~~

点击“测试连接”，确认连接成功。

### 4.3 执行完整 SQL

推荐方式：

1. 在 Navicat 左侧选中目标 MySQL 连接。
2. 右键连接，选择“运行 SQL 文件”或“Execute SQL File”。
3. 选择：

D:\aproject\k12-ai-tutor\k12_ai_tutor_full_export.sql

4. 文件编码选择 UTF-8。
5. 数据库选择留空，或者选择当前 MySQL 连接。
6. 点击“开始”或“运行”。
7. 等待执行结束。
8. 刷新连接，确认出现数据库 k12_ai_tutor。

因为文件内部已经包含 CREATE DATABASE 和 USE，不需要事先手动建立 k12_ai_tutor 数据库，也不要把文件内容拆成多个部分执行。

### 4.4 如果 Navicat 没有“运行 SQL 文件”

可以使用查询窗口：

1. 右键 MySQL 连接，选择“新建查询”。
2. 使用“文件 -> 打开”打开 k12_ai_tutor_full_export.sql。
3. 确认编辑器编码为 UTF-8。
4. 按 Ctrl + A 全选文件内容。
5. 点击工具栏“运行”，或按 F6。
6. 等待底部输出窗口显示执行完成。

不要只运行当前光标所在的一条语句，必须全选后执行整个文件。

## 5. 导入完成后的验证

### 5.1 验证数据库和表

在 Navicat 新建查询，执行：

~~~sql
USE k12_ai_tutor;

SELECT COUNT(*) AS table_count
FROM information_schema.tables
WHERE table_schema = 'k12_ai_tutor';

SHOW TABLES;
~~~

当前导出时应有 17 张业务表。表名应包括：

~~~text
code_template
conversation
evaluation_record
junior_subject_state
knowledge_chapter
knowledge_point
learning_path
message
path_node
quiz
quiz_question
quiz_record
resource
student_profile
study_record
user
wrong_question
~~~

### 5.2 验证核心数据

执行：

~~~sql
USE k12_ai_tutor;

SELECT COUNT(*) AS user_count FROM user;
SELECT COUNT(*) AS chapter_count FROM knowledge_chapter;
SELECT COUNT(*) AS point_count FROM knowledge_point;
SELECT COUNT(*) AS resource_count FROM resource;
SELECT COUNT(*) AS path_count FROM learning_path;
SELECT COUNT(*) AS node_count FROM path_node;
SELECT COUNT(*) AS quiz_count FROM quiz;
SELECT COUNT(*) AS question_count FROM quiz_question;
SELECT COUNT(*) AS profile_count FROM student_profile;
SELECT COUNT(*) AS study_record_count FROM study_record;
SELECT COUNT(*) AS evaluation_count FROM evaluation_record;
~~~

导出时的业务数据量为：

~~~text
code_template：6
conversation：8
evaluation_record：1
junior_subject_state：14
knowledge_chapter：43
knowledge_point：64
learning_path：30
message：20
path_node：94
quiz：39
quiz_question：224
quiz_record：5
resource：145
student_profile：3
study_record：190
user：4
wrong_question：14
~~~

以上数量是本次导出快照的核对基准。导出完成后，如果源机器继续产生学习记录，源数据库当前数量可能会比这里更多；这不影响本文件代表的导出时刻快照。

### 5.3 验证演示账号

执行：

~~~sql
USE k12_ai_tutor;

SELECT username, nickname, stage, grade, textbook
FROM user
ORDER BY id;
~~~

然后使用以下账号登录：

~~~text
xiaoming / 123456
xiaohong / 123456
zhangsan / 123456
lisi / 123456
~~~

## 6. 导入失败时的处理

### 6.1 权限错误

如果提示没有 DROP DATABASE、CREATE DATABASE 或 CREATE TABLE 权限：

1. 使用 root 账号重新连接。
2. 或让数据库管理员授予目标账号数据库创建权限。
3. 重新执行完整文件。

### 6.2 中文乱码

检查：

- SQL 文件在 Navicat 中以 UTF-8 打开。
- MySQL 版本为 8.x。
- 查询窗口没有强制使用其他编码。
- 导入后执行：

~~~sql
SHOW CREATE DATABASE k12_ai_tutor;
~~~

结果中应看到 utf8mb4。

### 6.3 数据库被占用

先停止正在连接该数据库的 Java 后端、数据库客户端查询和其他导入任务，再重新执行。目标机器不要同时运行多个导入窗口。

### 6.4 执行中断

不要从中间位置继续执行原文件。重新连接目标 MySQL，再完整执行一次。由于文件开头会重建数据库，重复执行可以恢复到同一份导出快照。

## 7. 导入后连接项目后端

如果目标机器也要运行项目：

1. 将项目复制到目标机器。
2. 在后端 application.yml 中修改数据库用户名和密码。
3. 保持数据库名为 k12_ai_tutor。
4. 如果资源文件也复制了，检查 file.upload-dir 是否指向目标机器的 data\resources 目录。
5. 用 IDEA 打开 k12-tutor-backend。
6. 运行 K12TutorApplication。
7. 用浏览器访问前端地址。

注意：SQL 导出不会复制 MySQL 用户账号本身，只复制 k12_ai_tutor 数据库中的业务用户表。目标机器仍需拥有可以连接 MySQL 的数据库账号。

## 8. 本次导出的边界

本文件保证的是 k12_ai_tutor 数据库在导出时刻的 DDL 和 DML 一致性，包括数据库数据和结构。

以下内容不在 SQL 文件中：

- data\resources 下的 PPT、视频、动画、绘本图片等文件
- Python 虚拟环境 .venv
- Node.js 依赖 node_modules
- DeepSeek、Doubao 等 API Key
- MySQL 服务器级账号、权限和其他数据库

若要完整迁移可运行系统，还需要分别复制资源目录、重新安装 Python/Node 依赖，并在目标机器重新配置 .env。
