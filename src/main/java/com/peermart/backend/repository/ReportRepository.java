package com.peermart.backend.repository;

import com.peermart.backend.entity.Report;
import com.peermart.backend.entity.enums.ReportStatus;
import com.peermart.backend.entity.enums.ReportType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDateTime;

public interface ReportRepository extends JpaRepository<Report, Long>, JpaSpecificationExecutor<Report> {

    boolean existsByReporter_IdAndTypeAndTargetIdAndStatus(
            Long reporterId,
            ReportType type,
            Long targetId,
            ReportStatus status
    );

    long countByStatus(ReportStatus status);

    long countByReporter_IdAndCreatedAtAfter(Long reporterId, LocalDateTime since);
}
