package com.quizeria.audit;

import com.quizeria.user.User;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuditService {

    private final AdminAuditLogRepository auditLogRepository;

    public AuditService(AdminAuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public void log(User actor,
                    String actionType,
                    String entityType,
                    Long entityId,
                    String beforeMetadata,
                    String afterMetadata,
                    String reason) {
        AdminAuditLog entry = new AdminAuditLog();
        entry.setActor(actor);
        entry.setActionType(actionType);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setBeforeMetadata(beforeMetadata);
        entry.setAfterMetadata(afterMetadata);
        entry.setReason(reason);
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public List<AdminAuditLog> findRecent(int limit) {
        return auditLogRepository.findRecentWithActor(PageRequest.of(0, Math.max(1, limit)));
    }
}
