package com.edu.k12tutor.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 在线编程 DTO 集合 (run/templates)
 */
public class CodeDTOs {

    /**
     * 代码运行请求: POST /api/code/run
     * 仅支持 Python; stdin 可为空
     */
    @Data
    public static class CodeRunReq {
        /** 语言, 仅支持 "python" */
        private String language;
        /** 用户代码 */
        private String code;
        /** 标准输入(可空) */
        private String stdin;
    }

    /**
     * 代码运行结果
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CodeRunResp {
        /** 标准输出 */
        private String stdout;
        /** 标准错误 */
        private String stderr;
        /** 进程退出码(超时被强杀为 -1) */
        private Integer exitCode;
        /** 运行耗时(毫秒) */
        private Long timeMs;
    }

    /** 批量测试请求: 同一份代码分别执行各标准输入。 */
    @Data
    public static class CodeTestBatchReq {
        private String language;
        private String code;
        private List<CodeTestCaseReq> tests;
    }

    @Data
    public static class CodeTestCaseReq {
        private String name;
        private String stdin;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CodeTestResultResp {
        private String name;
        private CodeRunResp result;
    }

    /**
     * 编程模板列表项: GET /api/code/templates
     * 契约字段名为 desc, 数据库字段为 descr, Service 负责转换
     */
    @Data
    public static class TemplateDTO {
        /** 模板ID */
        private Long templateId;
        /** 标题 */
        private String title;
        /** 语言 */
        private String language;
        /** 预置代码 */
        private String code;
        /** 说明(契约字段名 desc) */
        private String desc;
    }
}
