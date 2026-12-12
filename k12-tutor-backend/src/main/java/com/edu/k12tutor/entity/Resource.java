package com.edu.k12tutor.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 多模态学习资源实体, 对应表 resource
 * type: doc/ppt/video/storybook/animation/quiz/game/code
 * source: agent-generated(真实智能体)/local-fallback(本地降级)/uploaded(上传)/builtin(内置)
 */
@Data
public class Resource {

    /** 资源ID */
    private Long id;

    /** 归属用户ID(内置资源为NULL) */
    private Long userId;

    /** 标题 */
    private String title;

    /** 资源类型 */
    private String type;

    /** 知识点主题 */
    private String topic;

    /** 学科(语文/数学/英语/物理/化学/信息科技等, 缺省 信息科技) */
    private String subject;

    /** 适用学段 1-4 */
    private Integer stage;

    private String textbook;

    private Long chapterId;

    /** 来源: generated/uploaded/builtin */
    private String source;

    /** 生成内容(markdown 或 JSON 字符串) */
    private String content;

    /** 上传文件访问地址 */
    private String url;

    /** 封面表情(低龄卡片用) */
    private String coverEmoji;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
