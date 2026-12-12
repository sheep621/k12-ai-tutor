package com.edu.k12tutor.mapper;

import com.edu.k12tutor.entity.ContentSafetyAudit;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;

@Mapper
public interface ContentSafetyAuditMapper {
    @Insert("INSERT INTO content_safety_audit(user_id, module, content_ref_type, content_ref_id, content_hash, " +
            "content_preview, decision, publishable, total_score, risk_level, blocked_categories_json, risk_items_json, audit_json, audit_status) " +
            "VALUES(#{userId}, #{module}, #{contentRefType}, #{contentRefId}, #{contentHash}, #{contentPreview}, " +
            "#{decision}, #{publishable}, #{totalScore}, #{riskLevel}, #{blockedCategoriesJson}, #{riskItemsJson}, #{auditJson}, #{auditStatus})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ContentSafetyAudit audit);
}
