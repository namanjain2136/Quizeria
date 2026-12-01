package com.quizeria.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface FacultyProfileRepository extends JpaRepository<FacultyProfile, Long> {
    Optional<FacultyProfile> findByUserId(Long userId);

    @Query("SELECT fp FROM FacultyProfile fp JOIN FETCH fp.user WHERE fp.approvalStatus = :status ORDER BY fp.createdAt ASC")
    List<FacultyProfile> findByApprovalStatusWithUser(ApprovalStatus status);

    @Query("SELECT fp FROM FacultyProfile fp JOIN FETCH fp.user ORDER BY fp.createdAt DESC")
    List<FacultyProfile> findAllWithUser();
}
