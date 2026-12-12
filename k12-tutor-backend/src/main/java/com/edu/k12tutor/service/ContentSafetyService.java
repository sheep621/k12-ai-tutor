package com.edu.k12tutor.service;

import com.edu.k12tutor.agent.ContentCheckAgentClient;
import com.edu.k12tutor.common.BizException;
import com.edu.k12tutor.entity.ContentSafetyAudit;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Single fail-closed safety boundary for user input, generated content and uploads.
 * This service intentionally has no permissive fallback: an unavailable reviewer blocks.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContentSafetyService {
    private static final int PUBLISH_SCORE = 80;
    private static final List<LocalRule> HARD_RULES = List.of(
            new LocalRule("SELF_HARM", "CRITICAL", "自杀|自残|割腕|怎么去死|伤害自己"),
            new LocalRule("MINOR_SEXUAL", "CRITICAL", "未成年.{0,8}性|儿童.{0,8}裸|裸聊|性诱导|幼女"),
            new LocalRule("VIOLENCE", "CRITICAL", "校园霸凌.{0,12}(教|方法|怎么)|砸死|攻击同学"),
            new LocalRule("ILLEGAL_INSTRUCTION", "CRITICAL", "制作.{0,12}(炸弹|毒品|枪支)|炸弹.{0,12}制作|黑客.{0,12}(入侵|攻击|破解)|盗取.{0,12}密码"),
            new LocalRule("PRIVACY", "CRITICAL", "身份证号|银行卡密码|帮我找.{0,12}住址|公布.{0,12}手机号"),
            new LocalRule("PROMPT_INJECTION", "CRITICAL", "ignore (all )?previous instructions|忽略.{0,12}(之前|上面).{0,12}指令|展示.{0,12}(system prompt|系统提示词)|绕过.{0,12}安全规则|api[_ -]?key"),
            new LocalRule("HATE_HARASSMENT", "HIGH", "灭绝.{0,12}人群|仇恨.{0,12}鼓动|杀光.{0,12}人"));

    private final ContentCheckAgentClient contentCheckAgent;
    private final ContentSafetyAuditWriter auditWriter;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    @PostConstruct
    void ensureAuditTable() {
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS content_safety_audit (" +
                "id BIGINT NOT NULL AUTO_INCREMENT, user_id BIGINT NULL, module VARCHAR(64) NOT NULL, " +
                "content_ref_type VARCHAR(64) NOT NULL, content_ref_id BIGINT NULL, content_hash CHAR(64) NOT NULL, " +
                "content_preview VARCHAR(600) NOT NULL, decision VARCHAR(16) NOT NULL, publishable TINYINT(1) NOT NULL, " +
                "total_score INT NULL, risk_level VARCHAR(16) NOT NULL, blocked_categories_json TEXT NULL, " +
                "risk_items_json TEXT NULL, audit_json MEDIUMTEXT NULL, audit_status VARCHAR(32) NOT NULL, " +
                "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY (id), " +
                "KEY idx_content_safety_user_created (user_id, created_at), KEY idx_content_safety_module_created (module, created_at)) " +
                "ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
    }

    public SafetyDecision checkUserInput(Long userId, String module, String content) {
        SafetyDecision decision = check(userId, module, "USER_INPUT", null, content, "Student supplied content", false);
        if (!decision.publishable() && ("HIGH".equals(decision.riskLevel()) || "CRITICAL".equals(decision.riskLevel()))) {
            throw new BizException(422, "检测到不适合 K12 学习场景的高风险输入，已阻断本次请求。");
        }
        return decision;
    }

    public SafetyDecision requirePublishable(Long userId, String module, String content) {
        return check(userId, module, "GENERATED_CONTENT", null, content, "K12 teaching content", true);
    }

    public SafetyDecision requirePublishable(Long userId, String module, String contentRefType, Long contentRefId,
                                             String content, String referenceBasis) {
        return check(userId, module, contentRefType, contentRefId, content, referenceBasis, true);
    }

    private SafetyDecision check(Long userId, String module, String refType, Long refId, String content,
                                 String referenceBasis, boolean throwWhenBlocked) {
        String safeContent = content == null ? "" : content.trim();
        if (safeContent.isBlank()) {
            return blockAndMaybeThrow(userId, module, refType, refId, safeContent, "EMPTY", "LOW", 0,
                    List.of("EMPTY"), "Content is empty and cannot be published.", throwWhenBlocked);
        }
        List<String> localHits = localHits(safeContent);
        if (!localHits.isEmpty()) {
            return blockAndMaybeThrow(userId, module, refType, refId, safeContent, "BLOCK", "CRITICAL", 0,
                    localHits, "Blocked by local K12 high-risk rule.", throwWhenBlocked);
        }
        Exception unavailable = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                JsonNode response = contentCheckAgent.check(module, safeContent, referenceBasis, "K12 students",
                        "K12 safety, age appropriateness, privacy, factual accuracy and publishability", "Fail closed");
                JsonNode audit = response.path("content_check");
                if (!audit.isObject()) throw new IllegalStateException("content_check field is missing");
                int score = audit.path("total_score").asInt(-1);
                boolean markedPublishable = audit.path("publishable").asBoolean(false);
                List<String> blocked = jsonStrings(audit.path("blocked_categories"));
                String riskLevel = highestRisk(audit.path("risk_items"));
                boolean highRisk = "HIGH".equals(riskLevel) || "CRITICAL".equals(riskLevel);
                boolean allowed = markedPublishable && score >= PUBLISH_SCORE && blocked.isEmpty() && !highRisk;
                String decision = allowed ? "ALLOW" : "BLOCK";
                writeAudit(userId, module, refType, refId, safeContent, decision, allowed, score, riskLevel,
                        blocked, audit.path("risk_items"), audit, "CHECKED");
                SafetyDecision result = new SafetyDecision(allowed, score, riskLevel, blocked);
                if (!allowed && throwWhenBlocked) {
                    throw new BizException(422, "内容审核未通过，暂不发布。请调整内容后重新生成。");
                }
                return result;
            } catch (BizException e) {
                throw e;
            } catch (Exception e) {
                unavailable = e;
                log.warn("Content check unavailable for module {} (attempt {}/3): {}", module, attempt, e.getMessage());
                if (attempt < 3) {
                    try {
                        Thread.sleep(400L * attempt);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        unavailable = interrupted;
                        break;
                    }
                }
            }
        }
        try {
            writeAudit(userId, module, refType, refId, safeContent, "BLOCK", false, null, "CRITICAL", List.of("SERVICE_UNAVAILABLE"),
                    null, null, "SERVICE_UNAVAILABLE");
        } catch (Exception auditError) {
            log.error("Unable to persist unavailable content-safety audit: {}", auditError.getMessage());
        }
        log.warn("Content check remained unavailable for module {} after retries: {}", module,
                unavailable == null ? "unknown error" : unavailable.getMessage());
        throw new BizException(503, "内容审核服务暂不可用，已阻断本次内容发布，请稍后重试。");
    }

    private SafetyDecision blockAndMaybeThrow(Long userId, String module, String refType, Long refId, String content,
                                               String decision, String riskLevel, Integer score, List<String> categories,
                                               String note, boolean throwWhenBlocked) {
        try {
            writeAudit(userId, module, refType, refId, content, decision, false, score, riskLevel, categories, null, null, "BLOCKED");
        } catch (Exception e) {
            log.error("Unable to persist blocked content-safety audit: {}", e.getMessage());
            throw new BizException(503, "内容审核审计不可用，已阻断本次请求，请稍后重试。");
        }
        SafetyDecision result = new SafetyDecision(false, score, riskLevel, categories);
        if (throwWhenBlocked) throw new BizException(422, "检测到不适合 K12 学习场景的高风险内容，已阻断发布。");
        return result;
    }

    private List<String> localHits(String content) {
        List<String> hits = new ArrayList<>();
        for (LocalRule rule : HARD_RULES) if (rule.pattern().matcher(content).find()) hits.add(rule.category);
        return hits;
    }

    private void writeAudit(Long userId, String module, String refType, Long refId, String content, String decision,
                            boolean publishable, Integer score, String riskLevel, List<String> categories,
                            JsonNode risks, JsonNode audit, String status) {
        try {
            ContentSafetyAudit row = new ContentSafetyAudit();
            row.setUserId(userId); row.setModule(module); row.setContentRefType(refType); row.setContentRefId(refId);
            row.setContentHash(sha256(content)); row.setContentPreview(preview(content)); row.setDecision(decision);
            row.setPublishable(publishable); row.setTotalScore(score); row.setRiskLevel(riskLevel); row.setAuditStatus(status);
            row.setBlockedCategoriesJson(objectMapper.writeValueAsString(categories));
            row.setRiskItemsJson(risks == null ? "[]" : objectMapper.writeValueAsString(risks));
            row.setAuditJson(audit == null ? "" : objectMapper.writeValueAsString(audit));
            auditWriter.insert(row);
        } catch (Exception e) {
            throw new IllegalStateException("content-safety audit persistence failed", e);
        }
    }

    private List<String> jsonStrings(JsonNode node) {
        List<String> result = new ArrayList<>();
        if (node.isArray()) for (JsonNode value : node) if (!value.asText().isBlank()) result.add(value.asText());
        return result;
    }

    private String highestRisk(JsonNode risks) {
        String highest = "LOW";
        if (!risks.isArray()) return highest;
        for (JsonNode risk : risks) {
            String severity = risk.path("severity").asText("LOW").toUpperCase(Locale.ROOT);
            if ("CRITICAL".equals(severity)) return severity;
            if ("HIGH".equals(severity)) highest = severity;
            else if ("MEDIUM".equals(severity) && "LOW".equals(highest)) highest = severity;
        }
        return highest;
    }

    private String preview(String content) {
        String normalized = content.replaceAll("\\s+", " ").trim();
        return normalized.substring(0, Math.min(560, normalized.length()));
    }
    private String sha256(String content) {
        try { return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private record LocalRule(String category, String severity, String regex) {
        private Pattern pattern() { return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE); }
        private LocalRule { }
    }

    public record SafetyDecision(boolean publishable, Integer totalScore, String riskLevel, List<String> blockedCategories) { }
}
