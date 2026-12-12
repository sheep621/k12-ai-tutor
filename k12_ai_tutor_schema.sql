-- K12 AI 陪学助手 —— 数据库表结构（仅结构，不含数据）
-- 由 k12_ai_tutor_full_export.sql 提取生成，演示数据未随仓库公开
-- 用法：mysql -uroot -p < k12_ai_tutor_schema.sql

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

CREATE TABLE `code_template` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `stage` tinyint NOT NULL DEFAULT '3' COMMENT '适用学段',
  `subject` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '信息科技' COMMENT '学科',
  `topic` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '主题',
  `title` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模板标题',
  `language` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT 'python' COMMENT '语言',
  `code` text COLLATE utf8mb4_unicode_ci COMMENT '预置代码框架',
  `descr` text COLLATE utf8mb4_unicode_ci COMMENT '说明',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='编程模板表';

CREATE TABLE `content_safety_audit` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint DEFAULT NULL,
  `module` varchar(64) NOT NULL,
  `content_ref_type` varchar(64) NOT NULL,
  `content_ref_id` bigint DEFAULT NULL,
  `content_hash` char(64) NOT NULL,
  `content_preview` varchar(600) NOT NULL,
  `decision` varchar(16) NOT NULL,
  `publishable` tinyint(1) NOT NULL,
  `total_score` int DEFAULT NULL,
  `risk_level` varchar(16) NOT NULL,
  `blocked_categories_json` text,
  `risk_items_json` text,
  `audit_json` mediumtext,
  `audit_status` varchar(32) NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_content_safety_user_created` (`user_id`,`created_at`),
  KEY `idx_content_safety_module_created` (`module`,`created_at`)
) ENGINE=InnoDB AUTO_INCREMENT=586 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `conversation` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '会话ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `title` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT '新对话' COMMENT '会话标题',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=57 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='对话会话表';

CREATE TABLE `evaluation_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `subject` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `textbook` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `report` mediumtext COLLATE utf8mb4_unicode_ci COMMENT '评估报告(markdown)',
  `suggestions` text COLLATE utf8mb4_unicode_ci COMMENT '建议JSON数组',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=23 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学习效果评估记录表';

CREATE TABLE `junior_subject_state` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `subject` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL,
  `stage` tinyint NOT NULL DEFAULT '1',
  `textbook` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '人教版教材',
  `onboarding_completed` tinyint NOT NULL DEFAULT '0',
  `profile_json` mediumtext COLLATE utf8mb4_unicode_ci,
  `workflow_stage` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ONBOARDING',
  `workflow_message` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `chapter_seq` int NOT NULL DEFAULT '1',
  `chapter_id` bigint DEFAULT NULL,
  `chapter_title` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `chapter_pinyin` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `chapter_card_json` mediumtext COLLATE utf8mb4_unicode_ci,
  `path_id` bigint DEFAULT NULL,
  `resource_plan_json` mediumtext COLLATE utf8mb4_unicode_ci,
  `resources_json` mediumtext COLLATE utf8mb4_unicode_ci,
  `resource_history_json` mediumtext COLLATE utf8mb4_unicode_ci,
  `progress_json` text COLLATE utf8mb4_unicode_ci,
  `evaluation_json` mediumtext COLLATE utf8mb4_unicode_ci,
  `updated_at` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_junior_user_subject` (`user_id`,`subject`,`stage`,`textbook`)
) ENGINE=InnoDB AUTO_INCREMENT=98 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `knowledge_chapter` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `stage` tinyint NOT NULL COMMENT '学段',
  `subject` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '信息科技' COMMENT '学科',
  `seq` int DEFAULT '0' COMMENT '章节顺序',
  `title` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '章节名',
  `textbook` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `grade_no` int DEFAULT NULL,
  `term_name` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `unit_no` int DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=541 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识章节表';

CREATE TABLE `knowledge_point` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `chapter_id` bigint NOT NULL,
  `name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '知识点名',
  `descr` text COLLATE utf8mb4_unicode_ci COMMENT '知识点描述',
  PRIMARY KEY (`id`),
  KEY `idx_chapter` (`chapter_id`)
) ENGINE=InnoDB AUTO_INCREMENT=1668 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识点表';

CREATE TABLE `learning_path` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '路径ID',
  `user_id` bigint NOT NULL,
  `goal` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '学习目标',
  `subject` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '信息科技' COMMENT '学科',
  `stage` tinyint DEFAULT '3',
  `textbook` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '人教版教材',
  `chapter_id` bigint DEFAULT NULL,
  `grade_no` int DEFAULT NULL,
  `term_name` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `unit_no` int DEFAULT NULL,
  `status` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT 'active' COMMENT 'active/archived',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`),
  KEY `idx_path_scope` (`user_id`,`stage`,`subject`,`textbook`,`status`)
) ENGINE=InnoDB AUTO_INCREMENT=94 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学习路径表';

CREATE TABLE `message` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '消息ID',
  `conversation_id` bigint NOT NULL COMMENT '会话ID',
  `role` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'user/assistant',
  `content` mediumtext COLLATE utf8mb4_unicode_ci COMMENT '消息内容',
  `content_type` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT 'text' COMMENT 'text/storybook/animation/quiz',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_conv` (`conversation_id`)
) ENGINE=InnoDB AUTO_INCREMENT=121 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='对话消息表';

CREATE TABLE `path_node` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '节点ID',
  `path_id` bigint NOT NULL,
  `seq` int NOT NULL COMMENT '顺序(闯关关卡号)',
  `title` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '节点标题',
  `knowledge_point` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '知识点',
  `resource_type` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT 'doc' COMMENT '建议资源类型',
  `status` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT 'pending' COMMENT 'pending/doing/done',
  PRIMARY KEY (`id`),
  KEY `idx_path` (`path_id`)
) ENGINE=InnoDB AUTO_INCREMENT=291 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学习路径节点(闯关关卡)表';

CREATE TABLE `quiz` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '测验ID',
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `title` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '测验标题',
  `topic` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '主题',
  `subject` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '信息科技' COMMENT '学科',
  `stage` tinyint DEFAULT '3' COMMENT '学段',
  `textbook` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `chapter_id` bigint DEFAULT NULL,
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=166 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='测验表';

CREATE TABLE `quiz_question` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '题目ID',
  `quiz_id` bigint NOT NULL COMMENT '测验ID',
  `type` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'choice' COMMENT 'choice选择/judge判断/fill填空',
  `question` text COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '题干',
  `options` text COLLATE utf8mb4_unicode_ci COMMENT '选项JSON数组',
  `answer` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '正确答案',
  `explain_text` text COLLATE utf8mb4_unicode_ci COMMENT '解析',
  `points` int DEFAULT '10' COMMENT '分值/可得积分',
  `emoji` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT '⭐' COMMENT '题目表情(低龄趣味化)',
  PRIMARY KEY (`id`),
  KEY `idx_quiz` (`quiz_id`)
) ENGINE=InnoDB AUTO_INCREMENT=1031 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='测验题目表';

CREATE TABLE `quiz_record` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '答题记录ID',
  `quiz_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  `score` int DEFAULT '0' COMMENT '得分',
  `total` int DEFAULT '0' COMMENT '总分',
  `detail` text COLLATE utf8mb4_unicode_ci COMMENT '答题明细JSON',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=55 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='答题记录表';

CREATE TABLE `resource` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '资源ID',
  `user_id` bigint DEFAULT NULL COMMENT '归属用户(内置资源为NULL)',
  `title` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '标题',
  `type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'doc/ppt/video/storybook/animation/quiz/game/code',
  `topic` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '知识点主题',
  `subject` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '信息科技' COMMENT '学科(语文/数学/英语/科学/物理/化学/生物/历史/地理/道德与法治/信息科技/艺术/劳动/体育/跨学科探究/学习方法)',
  `stage` tinyint NOT NULL DEFAULT '3' COMMENT '适用学段',
  `textbook` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `chapter_id` bigint DEFAULT NULL,
  `source` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'generated' COMMENT 'generated/uploaded/builtin',
  `content` mediumtext COLLATE utf8mb4_unicode_ci COMMENT '生成内容(markdown或JSON)',
  `url` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '上传文件地址',
  `cover_emoji` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT '?' COMMENT '封面表情(低龄卡片用)',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_type` (`user_id`,`type`),
  KEY `idx_stage` (`stage`),
  KEY `idx_resource_scope` (`user_id`,`stage`,`subject`,`textbook`)
) ENGINE=InnoDB AUTO_INCREMENT=339 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='多模态学习资源表';

CREATE TABLE `student_profile` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL COMMENT '用户ID',
  `stage` tinyint NOT NULL DEFAULT '3',
  `subject` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '信息科技',
  `textbook` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '人教版教材',
  `dimensions` text COLLATE utf8mb4_unicode_ci COMMENT '画像维度JSON:[{name,score,comment}]',
  `summary` text COLLATE utf8mb4_unicode_ci COMMENT '画像综述',
  `interests` text COLLATE utf8mb4_unicode_ci COMMENT '兴趣标签JSON数组',
  `updated_at` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_student_profile_scope` (`user_id`,`stage`,`subject`,`textbook`)
) ENGINE=InnoDB AUTO_INCREMENT=22 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学生画像表';

CREATE TABLE `study_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `module` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模块:chat/storybook/animation/quiz/code/resource',
  `subject` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `textbook` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `seconds` int NOT NULL DEFAULT '0' COMMENT '学习秒数',
  `study_date` date NOT NULL COMMENT '学习日期',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_date` (`user_id`,`study_date`)
) ENGINE=InnoDB AUTO_INCREMENT=517 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学习时长记录表';

CREATE TABLE `user` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  `username` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '登录名',
  `password` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '密码(演示用明文,生产请加密)',
  `nickname` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '昵称',
  `stage` tinyint NOT NULL DEFAULT '3' COMMENT '学段:1小学低年级 2小学高年级 3初中 4高中',
  `grade` int DEFAULT NULL,
  `textbook` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '人教版教材',
  `avatar` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '头像',
  `points` int NOT NULL DEFAULT '0' COMMENT '游戏化积分',
  `level` int NOT NULL DEFAULT '1' COMMENT '等级',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `username` (`username`)
) ENGINE=InnoDB AUTO_INCREMENT=27 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学生用户表';

CREATE TABLE `wrong_question` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '错题ID',
  `user_id` bigint NOT NULL,
  `question_id` bigint NOT NULL COMMENT '题目ID',
  `question` text COLLATE utf8mb4_unicode_ci COMMENT '题干快照',
  `right_answer` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '正确答案',
  `my_answer` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '我的答案',
  `explain_text` text COLLATE utf8mb4_unicode_ci COMMENT '解析',
  `topic` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '知识点',
  `subject` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT '信息科技' COMMENT '学科',
  `textbook` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=100 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='错题本';

SET FOREIGN_KEY_CHECKS = 1;
