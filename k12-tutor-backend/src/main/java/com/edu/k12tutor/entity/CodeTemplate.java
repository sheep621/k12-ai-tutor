package com.edu.k12tutor.entity;

import lombok.Data;

/**
 * 编程模板实体, 对应表 code_template
 * 在线编程环境的预置代码框架, 按学段/主题筛选
 * 注意: 说明字段为 descr(避开 SQL 保留字 desc)
 */
@Data
public class CodeTemplate {

    /** 模板ID */
    private Long id;

    /** 适用学段 */
    private Integer stage;

    /** 学科(缺省 信息科技) */
    private String subject;

    /** 主题 */
    private String topic;

    /** 模板标题 */
    private String title;

    /** 语言(python) */
    private String language;

    /** 预置代码框架 */
    private String code;

    /** 说明(表字段 descr) */
    private String descr;
}
