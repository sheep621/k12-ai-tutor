package com.edu.k12tutor.entity;

import lombok.Data;

/**
 * 学习路径节点(闯关关卡)实体, 对应表 path_node
 * seq 为关卡顺序号, status: pending/doing/done
 */
@Data
public class PathNode {

    /** 节点ID */
    private Long id;

    /** 所属路径ID */
    private Long pathId;

    /** 顺序(闯关关卡号) */
    private Integer seq;

    /** 节点标题 */
    private String title;

    /** 知识点 */
    private String knowledgePoint;

    /** 建议资源类型: doc/storybook/animation/quiz/code 等 */
    private String resourceType;

    /** 状态: pending待学/doing进行中/done完成 */
    private String status;
}
