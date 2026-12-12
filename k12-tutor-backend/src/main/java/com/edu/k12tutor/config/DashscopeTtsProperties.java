package com.edu.k12tutor.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

/** 千问/CosyVoice 在线语音合成配置。 */
@Data
@ConfigurationProperties(prefix = "dashscope.tts")
public class DashscopeTtsProperties {

    private boolean enabled = true;
    private String apiKey = "";
    private String cosyvoiceEndpoint = "wss://dashscope.aliyuncs.com/api-ws/v1/inference";
    private String qwenRealtimeEndpoint = "wss://dashscope.aliyuncs.com/api-ws/v1/realtime";
    private long websocketConnectTimeoutSeconds = 20;
    private long synthesisTimeoutSeconds = 120;
    private long cacheTtlSeconds = 1800;
    private int cacheMaxEntries = 256;
    private int cosyvoiceSampleRate = 22050;
    private int qwenSampleRate = 24000;
    /** 画像引导固定语音的持久化目录；相对路径按后端工作目录解析。 */
    private boolean persistentGuideCacheEnabled = true;
    private String persistentGuideCacheDir = "./data/tts-cache/profile-onboarding";
    private Map<Integer, StageVoice> stages = new HashMap<>();

    @Data
    public static class StageVoice {
        private String model = "";
        private String voice = "";
    }
}
