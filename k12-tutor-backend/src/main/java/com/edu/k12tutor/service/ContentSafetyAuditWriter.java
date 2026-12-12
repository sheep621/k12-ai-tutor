package com.edu.k12tutor.service;

import com.edu.k12tutor.entity.ContentSafetyAudit;
import com.edu.k12tutor.mapper.ContentSafetyAuditMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Persists safety evidence even when the rejected caller transaction rolls back. */
@Service
@RequiredArgsConstructor
public class ContentSafetyAuditWriter {
    private final ContentSafetyAuditMapper auditMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insert(ContentSafetyAudit audit) {
        auditMapper.insert(audit);
    }
}
