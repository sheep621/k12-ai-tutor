package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 学习路径 DTO 集合 (generate/current/progress)
 */
public class PathDTOs {

    /**
     * 路径生成请求: POST /api/path/generate
     */
    @Data
    public static class PathGenerateReq {
        /** 用户ID */
        private Long userId;
        /** 学段 */
        private Integer stage;
        /** 学科(可选, 缺省 信息科技) */
        private String subject;
        /** 学习目标 */
        private String goal;
        /** 当前完整章节，低年级路径必须只服务这一章节 */
        private Long chapterId;
        private String chapterTitle;
        private String textbook;
        private Integer gradeNo;
        private String termName;
        private Integer unitNo;
        private String studentProfile;
    }

    /**
     * 进度更新请求: PUT /api/path/progress
     */
    @Data
    public static class ProgressUpdateReq {
        /** 用户ID */
        private Long userId;
        /** 节点ID */
        private Long nodeId;
        /** 新状态 pending/doing/done */
        private String status;
    }

    /**
     * 路径响应: 路径ID + 目标 + 学科 + 关卡节点列表
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PathDTO {
        /** 路径ID */
        private Long pathId;
        /** 学习目标 */
        private String goal;
        /** 学科 */
        private String subject;
        /** 关卡节点 */
        private List<NodeDTO> nodes;
        private Long chapterId;
        private String chapterTitle;
        private String textbook;
        private Integer gradeNo;
        private String termName;
        private Integer unitNo;
        /** 路径智能体调用或教材顺序降级来源。 */
        private GenerationDTOs.GenerationMeta generation;

        public PathDTO(Long pathId, String goal, String subject, List<NodeDTO> nodes,
                       Long chapterId, String chapterTitle, String textbook) {
            this(pathId, goal, subject, nodes, chapterId, chapterTitle, textbook,
                    null, null, null, null);
        }
    }

    /**
     * 路径节点(闯关关卡)
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NodeDTO {
        /** 节点ID */
        private Long nodeId;
        /** 关卡顺序 */
        private Integer seq;
        /** 标题 */
        private String title;
        /** 知识点 */
        private String knowledgePoint;
        /** 建议资源类型 */
        private String resourceType;
        /** 状态 pending/doing/done */
        private String status;
    }
}
