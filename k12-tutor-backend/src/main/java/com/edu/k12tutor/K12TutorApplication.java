package com.edu.k12tutor;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * ============================================================
 * K12 全学科 AI 陪学助手 - 后端启动类
 * ------------------------------------------------------------
 * 职责:
 *   1. Spring Boot 应用入口 (端口 8080, 见 application.yml)
 *   2. 扫描 mapper 包下所有 MyBatis Mapper 接口
 *   3. 开启 @ConfigurationProperties 扫描 (智能体地址等配置)
 * ============================================================
 */
@SpringBootApplication
@MapperScan("com.edu.k12tutor.mapper")
@ConfigurationPropertiesScan
public class K12TutorApplication {

    /**
     * 应用主入口
     */
    public static void main(String[] args) {
        SpringApplication.run(K12TutorApplication.class, args);
    }
}
