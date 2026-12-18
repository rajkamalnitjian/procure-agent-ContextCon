package com.procureagent.approval;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApprovalTaskRepository extends JpaRepository<ApprovalTask, Long> {
    List<ApprovalTask> findByStatusOrderByIdDesc(String status);

    List<ApprovalTask> findAllByOrderByIdDesc();

    Optional<ApprovalTask> findFirstByOrderIdOrderByIdDesc(Long orderId);
}
