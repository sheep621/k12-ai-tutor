package com.edu.k12tutor.controller;

import com.edu.k12tutor.common.R;
import com.edu.k12tutor.dto.ChatDTOs.ChatReplyDTO;
import com.edu.k12tutor.dto.ChatDTOs.ChatSendReq;
import com.edu.k12tutor.dto.ChatDTOs.ConversationCreateReq;
import com.edu.k12tutor.dto.ChatDTOs.ConversationDTO;
import com.edu.k12tutor.dto.ChatDTOs.MessageDTO;
import com.edu.k12tutor.dto.ChatDTOs.ProactiveReq;
import com.edu.k12tutor.service.ChatService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ============================================================
 * 对话(智能辅导)接口控制器 (契约 1.2)
 * ------------------------------------------------------------
 * POST /api/chat/conversation   新建会话
 * GET  /api/chat/conversations  会话列表
 * GET  /api/chat/messages       消息列表
 * POST /api/chat/send           发送消息(调智能体, 失败降级)
 * POST /api/chat/proactive      章节主动引导
 * ============================================================
 */
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final ObjectMapper objectMapper;

    /**
     * 新建会话: 返回 {conversationId}
     */
    @PostMapping("/conversation")
    public R<Map<String, Long>> createConversation(@RequestBody ConversationCreateReq req) {
        Long id = chatService.createConversation(req.getUserId(), req.getTitle());
        return R.ok(Map.of("conversationId", id));
    }

    /**
     * 会话列表
     */
    @GetMapping("/conversations")
    public R<List<ConversationDTO>> conversations(@RequestParam Long userId) {
        return R.ok(chatService.listConversations(userId));
    }

    /**
     * 消息列表
     */
    @GetMapping("/messages")
    public R<List<MessageDTO>> messages(@RequestParam Long conversationId) {
        return R.ok(chatService.listMessages(conversationId));
    }

    /**
     * 发送消息: 返回 {reply, suggestions, actions}
     */
    @PostMapping("/send")
    public R<ChatReplyDTO> send(@RequestBody ChatSendReq req) {
        return R.ok(chatService.send(req.getUserId(), req.getConversationId(),
                req.getContent(), req.getInputType(), req.getSubject()));
    }

    /**
     * 流式发送消息。模型回复先经过完整内容审核，再按 NDJSON 增量发布；
     * 旧 send 接口保留给兼容调用。
     */
    @PostMapping(value = "/send/stream", produces = "application/x-ndjson")
    public ResponseEntity<StreamingResponseBody> sendStream(@RequestBody ChatSendReq req) {
        StreamingResponseBody body = output -> {
            writeFrame(output, Map.of("type", "start"));
            try {
                ChatReplyDTO reply = chatService.send(req.getUserId(), req.getConversationId(),
                        req.getContent(), req.getInputType(), req.getSubject());
                String content = reply.getReply() == null ? "" : reply.getReply();
                for (String chunk : chunks(content, 12)) {
                    writeFrame(output, Map.of("type", "delta", "content", chunk));
                    // 给浏览器留下重绘窗口，避免所有帧被代理合并后看起来仍是一次性返回。
                    java.util.concurrent.locks.LockSupport.parkNanos(
                            java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(28));
                }
                Map<String, Object> done = new LinkedHashMap<>();
                done.put("type", "done");
                done.put("data", reply);
                writeFrame(output, done);
            } catch (Exception e) {
                writeFrame(output, Map.of(
                        "type", "error",
                        "message", e.getMessage() == null ? "智能体回复失败，请稍后重试" : e.getMessage()));
            }
        };
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/x-ndjson;charset=UTF-8"))
                .body(body);
    }

    private void writeFrame(OutputStream output, Map<String, ?> frame) throws IOException {
        output.write(objectMapper.writeValueAsString(frame).getBytes(StandardCharsets.UTF_8));
        output.write('\n');
        output.flush();
    }

    private List<String> chunks(String text, int codePointsPerChunk) {
        if (text == null || text.isEmpty()) return List.of();
        List<String> result = new java.util.ArrayList<>();
        int offset = 0;
        while (offset < text.length()) {
            int remaining = text.codePointCount(offset, text.length());
            int next = text.offsetByCodePoints(offset, Math.min(codePointsPerChunk, remaining));
            result.add(text.substring(offset, next));
            offset = next;
        }
        return result;
    }

    /**
     * 主动引导: 智能体根据章节知识点发起本章学习引导
     */
    @PostMapping("/proactive")
    public R<ChatReplyDTO> proactive(@RequestBody ProactiveReq req) {
        return R.ok(chatService.proactive(req.getUserId(), req.getChapterId()));
    }
}
