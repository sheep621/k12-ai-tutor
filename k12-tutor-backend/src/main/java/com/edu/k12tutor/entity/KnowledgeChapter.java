package com.edu.k12tutor.entity;

import lombok.Data;

/**
 * 知识章节实体, 对应表 knowledge_chapter
 * 按学段(stage)与学科(subject)组织课程大纲章节
 */
@Data
public class KnowledgeChapter {

    /** 章节ID */
    private Long id;

    /** 学段 1-4 */
    private Integer stage;

    /** 学科(缺省 信息科技) */
    private String subject;

    /** 章节顺序 */
    private Integer seq;

    /** 章节名 */
    private String title;

    /** Optional textbook scope. Null means the legacy generic chapter. */
    private String textbook;

    /** Grade number, for example 8 in 八年级. */
    private Integer gradeNo;

    /** Term name, for example 上册. */
    private String termName;

    /** Unit number within the textbook. */
    private Integer unitNo;
}
