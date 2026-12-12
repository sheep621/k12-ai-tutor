package com.edu.k12tutor.service;

import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.config.DashscopeTtsProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** 千问/CosyVoice 在线语音合成，不参与前端播放队列和打断控制。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashscopeTtsService {

    private static final int MAX_TEXT_BYTES = 8000;
    private final DashscopeTtsProperties properties;
    private final ObjectMapper objectMapper;
    private final Map<String, CachedAudio> audioCache = new ConcurrentHashMap<>();

    public AudioPayload synthesize(String text, Integer stage, Double rate, Double pitch, Double volume) {
        return synthesize(text, stage, rate, pitch, volume, null);
    }

    public AudioPayload synthesize(String text, Integer stage, Double rate, Double pitch, Double volume,
                                   String scene) {
        validate(text, stage);
        DashscopeTtsProperties.StageVoice selection = properties.getStages().get(stage);
        String model = selection.getModel().trim();
        String cacheKey = cacheKey(text, stage, selection, rate, pitch, volume, scene);
        boolean persistentGuide = isPersistentGuideScene(scene);
        if (persistentGuide) {
            AudioPayload persisted = readPersistentGuideCache(cacheKey, model);
            if (persisted != null) {
                writeCache(cacheKey, persisted);
                log.debug("引导页固定语音命中磁盘缓存: stage={}, model={}", stage, model);
                return persisted;
            }
        }
        AudioPayload cached = readCache(cacheKey);
        if (cached != null) return cached;

        AudioPayload generated;
        if (model.startsWith("cosyvoice-")) {
            generated = new AudioPayload(
                    synthesizeCosyVoice(text, selection, rate, pitch, volume), "audio/mpeg");
        } else if (model.contains("tts") && model.contains("realtime")) {
            byte[] pcm = synthesizeQwenRealtime(text, selection);
            generated = new AudioPayload(wrapPcmAsWav(pcm, properties.getQwenSampleRate()), "audio/wav");
        } else {
            throw new BizException(503, "学段 " + stage + " 的千问语音模型不受支持");
        }
        writeCache(cacheKey, generated);
        if (persistentGuide) writePersistentGuideCache(cacheKey, model, generated);
        return generated;
    }

    private boolean isPersistentGuideScene(String scene) {
        return properties.isPersistentGuideCacheEnabled()
                && "profile_onboarding".equalsIgnoreCase(scene);
    }

    private AudioPayload readPersistentGuideCache(String key, String model) {
        try {
            Path file = persistentGuidePath(key, model);
            if (!Files.isRegularFile(file) || Files.size(file) == 0) return null;
            String contentType = model.startsWith("cosyvoice-") ? "audio/mpeg" : "audio/wav";
            return new AudioPayload(Files.readAllBytes(file), contentType);
        } catch (Exception e) {
            log.warn("读取引导页固定语音缓存失败: {}", e.getMessage());
            return null;
        }
    }

    private void writePersistentGuideCache(String key, String model, AudioPayload audio) {
        if (audio == null || audio.bytes().length == 0) return;
        try {
            Path file = persistentGuidePath(key, model);
            Files.createDirectories(file.getParent());
            if (Files.isRegularFile(file) && Files.size(file) > 0) return;
            Path temp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
            try {
                Files.write(temp, audio.bytes());
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (Exception e) {
            // 固定缓存写入失败不影响本次在线音频播放。
            log.warn("保存引导页固定语音缓存失败: {}", e.getMessage());
        }
    }

    private Path persistentGuidePath(String key, String model) {
        String suffix = model.startsWith("cosyvoice-") ? ".mp3" : ".wav";
        return Path.of(properties.getPersistentGuideCacheDir()).toAbsolutePath().normalize()
                .resolve(sha256(key) + suffix);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private AudioPayload readCache(String key) {
        CachedAudio cached = audioCache.get(key);
        if (cached == null) return null;
        if (cached.expiresAtMillis() <= System.currentTimeMillis()) {
            audioCache.remove(key, cached);
            return null;
        }
        return new AudioPayload(cached.bytes(), cached.contentType());
    }

    private synchronized void writeCache(String key, AudioPayload audio) {
        long ttlSeconds = properties.getCacheTtlSeconds();
        int maxEntries = properties.getCacheMaxEntries();
        if (ttlSeconds <= 0 || maxEntries <= 0 || audio.bytes().length == 0) return;

        long now = System.currentTimeMillis();
        audioCache.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis() <= now);
        if (audioCache.size() >= maxEntries && !audioCache.containsKey(key)) {
            audioCache.entrySet().stream()
                    .min(Comparator.comparingLong(entry -> entry.getValue().expiresAtMillis()))
                    .map(Map.Entry::getKey)
                    .ifPresent(audioCache::remove);
        }
        audioCache.put(key, new CachedAudio(
                audio.bytes(), audio.contentType(), now + TimeUnit.SECONDS.toMillis(ttlSeconds)));
    }

    private String cacheKey(String text, Integer stage, DashscopeTtsProperties.StageVoice selection,
                            Double rate, Double pitch, Double volume, String scene) {
        return String.join("\u0000",
                String.valueOf(stage),
                selection.getModel().trim(),
                selection.getVoice().trim(),
                String.valueOf(normalizeRate(rate)),
                String.valueOf(normalizePitch(pitch)),
                String.valueOf(normalizeVolume(volume)),
                scene == null ? "" : scene.trim(),
                text);
    }

    private byte[] synthesizeCosyVoice(String text, DashscopeTtsProperties.StageVoice selection,
                                       Double rate, Double pitch, Double volume) {
        WebSocket webSocket = null;
        try {
            CosyVoiceListener listener = new CosyVoiceListener(
                    objectMapper,
                    UUID.randomUUID().toString(),
                    text,
                    selection.getModel().trim(),
                    selection.getVoice().trim(),
                    properties.getCosyvoiceSampleRate(),
                    normalizeRate(rate),
                    normalizePitch(pitch),
                    normalizeVolume(volume));
            webSocket = connect(properties.getCosyvoiceEndpoint(), listener);
            byte[] audio = listener.audioFuture().get(properties.getSynthesisTimeoutSeconds(), TimeUnit.SECONDS);
            if (audio.length == 0) throw new IllegalStateException("CosyVoice 未返回音频数据");
            return audio;
        } catch (Exception e) {
            if (webSocket != null) webSocket.abort();
            throw new IllegalStateException("CosyVoice 合成失败: " + rootMessage(e), e);
        }
    }

    private byte[] synthesizeQwenRealtime(String text, DashscopeTtsProperties.StageVoice selection) {
        WebSocket webSocket = null;
        try {
            String endpoint = properties.getQwenRealtimeEndpoint()
                    + (properties.getQwenRealtimeEndpoint().contains("?") ? "&" : "?")
                    + "model=" + URLEncoder.encode(selection.getModel().trim(), StandardCharsets.UTF_8);
            QwenRealtimeListener listener = new QwenRealtimeListener(
                    objectMapper, text, selection.getVoice().trim(), properties.getQwenSampleRate());
            webSocket = connect(endpoint, listener);
            byte[] audio = listener.audioFuture().get(properties.getSynthesisTimeoutSeconds(), TimeUnit.SECONDS);
            if (audio.length == 0) throw new IllegalStateException("Qwen TTS 未返回音频数据");
            return audio;
        } catch (Exception e) {
            if (webSocket != null) webSocket.abort();
            throw new IllegalStateException("Qwen TTS 合成失败: " + rootMessage(e), e);
        }
    }

    private WebSocket connect(String endpoint, WebSocket.Listener listener) throws Exception {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(properties.getWebsocketConnectTimeoutSeconds()))
                .build();
        return httpClient.newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(properties.getWebsocketConnectTimeoutSeconds()))
                .header("Authorization", "Bearer " + properties.getApiKey().trim())
                .header("X-DashScope-DataInspection", "enable")
                .buildAsync(URI.create(endpoint), listener)
                .get(properties.getWebsocketConnectTimeoutSeconds(), TimeUnit.SECONDS);
    }

    private void validate(String text, Integer stage) {
        if (!properties.isEnabled()) throw new BizException(503, "千问语音合成未启用");
        if (isBlank(properties.getApiKey())) throw new BizException(503, "千问语音合成 API Key 未配置");
        if (isBlank(text)) throw new BizException("朗读文本不能为空");
        if (text.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_BYTES) {
            throw new BizException("朗读文本超过千问单次合成长度限制");
        }
        DashscopeTtsProperties.StageVoice selection = properties.getStages().get(stage);
        if (selection == null || isBlank(selection.getModel()) || isBlank(selection.getVoice())) {
            throw new BizException(503, "学段 " + stage + " 的千问音色未配置");
        }
    }

    private static double normalizeRate(Double rate) {
        return clamp(rate == null ? 1D : rate, 0.5D, 2D);
    }

    private static double normalizePitch(Double pitch) {
        return clamp(pitch == null ? 1D : pitch, 0.5D, 2D);
    }

    private static int normalizeVolume(Double volume) {
        double webVolume = volume == null ? 1D : volume;
        // 前端音量范围是 0..1，预热脚本按同一范围映射到千问的 50..100；
        // 音量 1 必须生成 100，否则会与 profile-onboarding 预生成文件错键。
        return (int) Math.round(clamp(50D + webVolume * 50D, 50D, 100D));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) current = current.getCause();
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    private static byte[] wrapPcmAsWav(byte[] pcm, int sampleRate) {
        int channels = 1;
        int bitsPerSample = 16;
        int byteRate = sampleRate * channels * bitsPerSample / 8;
        int blockAlign = channels * bitsPerSample / 8;
        ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        header.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        header.putInt(36 + pcm.length);
        header.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        header.put("fmt ".getBytes(StandardCharsets.US_ASCII));
        header.putInt(16);
        header.putShort((short) 1);
        header.putShort((short) channels);
        header.putInt(sampleRate);
        header.putInt(byteRate);
        header.putShort((short) blockAlign);
        header.putShort((short) bitsPerSample);
        header.put("data".getBytes(StandardCharsets.US_ASCII));
        header.putInt(pcm.length);
        byte[] wav = new byte[44 + pcm.length];
        System.arraycopy(header.array(), 0, wav, 0, 44);
        System.arraycopy(pcm, 0, wav, 44, pcm.length);
        return wav;
    }

    public record AudioPayload(byte[] bytes, String contentType) {
    }

    private record CachedAudio(byte[] bytes, String contentType, long expiresAtMillis) {
    }

    private abstract static class JsonWebSocketListener implements WebSocket.Listener {
        protected final ObjectMapper objectMapper;
        protected final CompletableFuture<byte[]> audioFuture = new CompletableFuture<>();
        protected final ByteArrayOutputStream audio = new ByteArrayOutputStream();
        private final StringBuilder textBuffer = new StringBuilder();

        private JsonWebSocketListener(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        protected CompletableFuture<byte[]> audioFuture() {
            return audioFuture;
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            textBuffer.append(data);
            if (last) {
                try {
                    JsonNode message = objectMapper.readTree(textBuffer.toString());
                    textBuffer.setLength(0);
                    handleMessage(webSocket, message);
                } catch (Exception e) {
                    audioFuture.completeExceptionally(e);
                }
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
            byte[] chunk = new byte[data.remaining()];
            data.get(chunk);
            audio.writeBytes(chunk);
            webSocket.request(1);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            audioFuture.completeExceptionally(error);
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            if (!audioFuture.isDone()) {
                audioFuture.completeExceptionally(
                        new IllegalStateException("千问语音连接提前关闭: " + statusCode + " " + reason));
            }
            return null;
        }

        protected abstract void handleMessage(WebSocket webSocket, JsonNode message) throws Exception;
    }

    private static final class CosyVoiceListener extends JsonWebSocketListener {
        private final String taskId;
        private final String text;
        private final String model;
        private final String voice;
        private final int sampleRate;
        private final double rate;
        private final double pitch;
        private final int volume;
        private boolean textSent;

        private CosyVoiceListener(ObjectMapper objectMapper, String taskId, String text, String model,
                                  String voice, int sampleRate, double rate, double pitch, int volume) {
            super(objectMapper);
            this.taskId = taskId;
            this.text = text;
            this.model = model;
            this.voice = voice;
            this.sampleRate = sampleRate;
            this.rate = rate;
            this.pitch = pitch;
            this.volume = volume;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
            try {
                webSocket.sendText(objectMapper.writeValueAsString(runTask()), true);
            } catch (Exception e) {
                audioFuture.completeExceptionally(e);
            }
        }

        @Override
        protected void handleMessage(WebSocket webSocket, JsonNode message) throws Exception {
            String event = message.path("header").path("event").asText("");
            if ("task-started".equals(event) && !textSent) {
                textSent = true;
                String continueJson = objectMapper.writeValueAsString(continueTask());
                String finishJson = objectMapper.writeValueAsString(finishTask());
                webSocket.sendText(continueJson, true)
                        .thenCompose(ignored -> webSocket.sendText(finishJson, true));
            } else if ("task-finished".equals(event)) {
                audioFuture.complete(audio.toByteArray());
                webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "done");
            } else if ("task-failed".equals(event)) {
                String code = message.path("header").path("error_code").asText("unknown");
                String detail = message.path("header").path("error_message").asText("未知错误");
                audioFuture.completeExceptionally(new IllegalStateException(code + ": " + detail));
            }
        }

        private ObjectNode runTask() {
            ObjectNode root = command("run-task");
            ObjectNode payload = root.putObject("payload");
            payload.put("task_group", "audio");
            payload.put("task", "tts");
            payload.put("function", "SpeechSynthesizer");
            payload.put("model", model);
            ObjectNode parameters = payload.putObject("parameters");
            parameters.put("text_type", "PlainText");
            parameters.put("voice", voice);
            parameters.put("format", "mp3");
            parameters.put("sample_rate", sampleRate);
            parameters.put("volume", volume);
            parameters.put("rate", rate);
            parameters.put("pitch", pitch);
            parameters.put("enable_ssml", false);
            payload.putObject("input");
            return root;
        }

        private ObjectNode continueTask() {
            ObjectNode root = command("continue-task");
            root.putObject("payload").putObject("input").put("text", text);
            return root;
        }

        private ObjectNode finishTask() {
            ObjectNode root = command("finish-task");
            root.putObject("payload").putObject("input");
            return root;
        }

        private ObjectNode command(String action) {
            ObjectNode root = objectMapper.createObjectNode();
            ObjectNode header = root.putObject("header");
            header.put("action", action);
            header.put("task_id", taskId);
            header.put("streaming", "duplex");
            return root;
        }
    }

    private static final class QwenRealtimeListener extends JsonWebSocketListener {
        private final String text;
        private final String voice;
        private final int sampleRate;
        private boolean textSent;
        private boolean finishSent;
        private boolean audioDone;

        private QwenRealtimeListener(ObjectMapper objectMapper, String text, String voice, int sampleRate) {
            super(objectMapper);
            this.text = text;
            this.voice = voice;
            this.sampleRate = sampleRate;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
            try {
                webSocket.sendText(objectMapper.writeValueAsString(sessionUpdate()), true);
            } catch (Exception e) {
                audioFuture.completeExceptionally(e);
            }
        }

        @Override
        protected void handleMessage(WebSocket webSocket, JsonNode message) throws Exception {
            String type = message.path("type").asText("");
            if (("session.created".equals(type) || "session.updated".equals(type)) && !textSent) {
                textSent = true;
                String appendJson = objectMapper.writeValueAsString(
                        textEvent("input_text_buffer.append", text));
                String commitJson = objectMapper.writeValueAsString(
                        textEvent("input_text_buffer.commit", null));
                String finishJson = objectMapper.writeValueAsString(
                        textEvent("session.finish", null));
                webSocket.sendText(appendJson, true)
                        .thenCompose(ignored -> webSocket.sendText(commitJson, true))
                        // 按千问协议：提交文本后立即声明本次会话不再追加文本，
                        // 服务端才会正常完成 response 并发送 session.finished。
                        .thenCompose(ignored -> webSocket.sendText(finishJson, true));
            } else if ("response.audio.delta".equals(type)) {
                String delta = message.path("delta").asText("");
                if (!delta.isBlank()) audio.writeBytes(Base64.getDecoder().decode(delta));
            } else if ("response.audio.done".equals(type) && audio.size() > 0) {
                audioDone = true;
            } else if ("response.done".equals(type) && !finishSent) {
                finishSent = true;
                // session.finish 已在提交文本后发送，这里只等待 session.finished。
            } else if ("session.finished".equals(type)) {
                if (!audioDone || audio.size() == 0) {
                    audioFuture.completeExceptionally(new IllegalStateException("Qwen TTS 未返回完整音频数据"));
                    webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "empty-audio");
                    return;
                }
                audioFuture.complete(audio.toByteArray());
                webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "done");
            } else if ("error".equals(type)) {
                JsonNode error = message.path("error");
                String code = error.path("code").asText("unknown");
                String detail = error.path("message").asText("未知错误");
                audioFuture.completeExceptionally(new IllegalStateException(code + ": " + detail));
            }
        }

        private ObjectNode sessionUpdate() {
            ObjectNode event = textEvent("session.update", null);
            ObjectNode session = event.putObject("session");
            session.put("mode", "commit");
            session.put("voice", voice);
            session.put("language_type", "Auto");
            session.put("response_format", "pcm");
            session.put("sample_rate", sampleRate);
            return event;
        }

        private ObjectNode textEvent(String type, String value) {
            ObjectNode event = objectMapper.createObjectNode();
            event.put("event_id", "event_" + UUID.randomUUID());
            event.put("type", type);
            if (value != null) event.put("text", value);
            return event;
        }
    }
}
