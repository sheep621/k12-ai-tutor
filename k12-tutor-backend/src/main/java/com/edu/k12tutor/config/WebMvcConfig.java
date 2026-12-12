package com.edu.k12tutor.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * ============================================================
 * Web MVC 配置
 * ------------------------------------------------------------
 * 职责:
 *   1. 静态资源映射: /static/material/** -> 本地上传目录
 *      (file.upload-dir), 上传文件可直接通过 URL 访问
 *   2. 跨域配置: 允许前端 5173 开发服务器访问
 *   3. RestTemplate Bean: 供 agent 包各智能体客户端使用,
 *      设置连接/读取超时, 避免智能体未启动时长时间阻塞
 * ============================================================
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    /** 上传文件本地存放目录, 见 application.yml file.upload-dir */
    @Value("${file.upload-dir}")
    private String uploadDir;

    /**
     * 静态资源映射: /static/material/** -> 上传目录
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Windows 路径需要 file: 前缀; 确保以 / 结尾
        String location = "file:" + (uploadDir.endsWith("/") || uploadDir.endsWith("\\")
                ? uploadDir : uploadDir + "/");
        registry.addResourceHandler("/static/material/**")
                .addResourceLocations(location);
    }

    /**
     * 全局跨域: 开发期放开所有来源, 便于前端联调
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(3600);
    }

    /**
     * RestTemplate: 智能体 HTTP 调用客户端
     * 连接超时 3 秒 —— 智能体未启动时快速失败, 走本地降级
     * 读取超时 60 秒 —— 大模型生成内容较慢
     */
    @Bean
    public RestTemplate restTemplate(AgentProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.getConnectTimeoutMs());
        factory.setReadTimeout(props.getReadTimeoutMs());
        return new RestTemplate(factory);
    }
}
