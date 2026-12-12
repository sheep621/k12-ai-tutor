package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.VoiceDTOs.VoiceCleanReq;
import com.edu.k12tutor.dto.VoiceDTOs.VoiceCleanResp;
import com.edu.k12tutor.dto.VoiceDTOs.TtsReq;
import com.edu.k12tutor.service.DashscopeTtsService;
import com.edu.k12tutor.service.VoiceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * ============================================================
 * 语音语义清洗接口控制器 (契约 1.3)
 * ------------------------------------------------------------
 * POST /api/voice/clean  口语文本清洗 + 意图抽取
 * ============================================================
 */
@RestController
@RequestMapping("/api/voice")
@RequiredArgsConstructor
public class VoiceController {

    private final VoiceService voiceService;
    private final DashscopeTtsService dashscopeTtsService;

    /**
     * 清洗: 返回 {cleanText, intent, promptHint}
     */
    @PostMapping("/clean")
    public R<VoiceCleanResp> clean(@RequestBody VoiceCleanReq req) {
        return R.ok(voiceService.clean(req.getUserId(), req.getRawText(), req.getScene(), req.getQuestion()));
    }

    /** 返回在线服务生成的短时音频；全部在线服务失败时前端继续使用浏览器 TTS。 */
    @PostMapping(value = "/tts", produces = {"audio/mpeg", "audio/wav"})
    public ResponseEntity<byte[]> synthesize(@RequestBody TtsReq req) {
        DashscopeTtsService.AudioPayload audio = dashscopeTtsService.synthesize(
                req.getText(), req.getStage(), req.getRate(), req.getPitch(), req.getVolume(), req.getScene());
        boolean persistent = "profile_onboarding".equalsIgnoreCase(req.getScene());
        return ResponseEntity.ok()
                .cacheControl(persistent
                        ? CacheControl.maxAge(java.time.Duration.ofDays(365)).cachePrivate()
                        : CacheControl.noStore())
                .header(HttpHeaders.CONTENT_TYPE, audio.contentType())
                .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(audio.bytes().length))
                .body(audio.bytes());
    }
}
