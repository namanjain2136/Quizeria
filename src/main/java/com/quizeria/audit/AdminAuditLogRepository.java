package com.quizeria.audit;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AdminAuditLogRepository extends JpaRepository<AdminAuditLog, Long> {
    @Query("SELECT l FROM AdminAuditLog l JOIN FETCH l.actor ORDER BY l.createdAt DESC")
    List<AdminAuditLog> findRecentWithActor(Pageable pageable);
}
